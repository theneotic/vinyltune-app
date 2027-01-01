package com.theneotic.vinyltune.core.download

import android.content.Context
import android.net.Uri
import com.theneotic.vinyltune.core.database.VinyltuneDatabase
import com.theneotic.vinyltune.core.database.entity.DownloadEntity
import com.theneotic.vinyltune.core.logcat.GlobalLog
import com.theneotic.vinyltune.data.Http
import com.theneotic.vinyltune.data.remote.online.OnlineMusicRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * High-speed download manager backed by Vinyltune's shared HTTP/2 OkHttp pool:
 * - Bounded track concurrency (Semaphore) so playlist downloads don't starve sockets
 * - Zero-round-trip `clen` detection for googlevideo URLs + `Range: bytes=0-0` probe fallback
 *   (avoids rejected `HEAD` requests that forced slow single-stream fallbacks)
 * - Adaptive 4..8-way parallel HTTP Range downloads with per-chunk retry & backoff
 * - 256 KiB read + 512 KiB staged sequential FileChannel writes (minimal syscalls on flash)
 * - Smooth 250ms throttled SQLite progress updates + best-effort ID3/MP4/FLAC tagging
 */
class VinyltuneDownloadManager(
    private val context: Context,
    private val database: VinyltuneDatabase
) {
    private val downloadScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val trackSemaphore = Semaphore(MAX_CONCURRENT_TRACKS)
    private val onlineRepo by lazy { OnlineMusicRepository(context) }

    private val httpClient = Http.client.newBuilder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    private val downloadsDir: File
        get() {
            val dir = File(context.getExternalFilesDir(null), "vinyl_downloads")
            if (!dir.exists()) dir.mkdirs()
            return dir
        }

    fun observeDownloads(): Flow<List<DownloadEntity>> =
        database.downloadDao().observeDownloads()

    suspend fun getDownloads(): List<DownloadEntity> = withContext(Dispatchers.IO) {
        database.downloadDao().getDownloads()
    }

    suspend fun getOfflineTrackPath(songId: String): String? = withContext(Dispatchers.IO) {
        val entity = database.downloadDao().getDownload(songId)
        if (entity != null && entity.status == "COMPLETED" && !entity.localFilePath.isNullOrBlank()) {
            val file = File(entity.localFilePath)
            if (file.exists() && file.length() > 0) return@withContext file.absolutePath
        }
        null
    }

    private fun resolveExtension(url: String, mimeType: String?): String = when {
        mimeType?.contains("flac", true) == true || url.contains(".flac", true) -> "flac"
        mimeType?.contains("webm", true) == true || url.contains(".webm", true) || url.contains("mime=audio%2Fwebm", true) -> "webm"
        mimeType?.contains("ogg", true) == true || mimeType?.contains("opus", true) == true -> "opus"
        mimeType?.contains("mpeg", true) == true || url.contains(".mp3", true) -> "mp3"
        else -> "m4a"
    }

    private fun extractQueryParam(url: String, key: String): String? =
        runCatching { Uri.parse(url).getQueryParameter(key) }.getOrNull()

    fun startDownload(
        songId: String,
        audioUrl: String,
        title: String,
        artistName: String,
        albumTitle: String? = null,
        coverUrl: String? = null
    ) {
        val safeId = songId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val job = downloadScope.launch(start = CoroutineStart.LAZY) {
            var tempFile: File? = null
            try {
                // Register queued row immediately so UI reflects intent before semaphore slot opens.
                database.downloadDao().upsertDownload(
                    DownloadEntity(
                        songId = songId,
                        title = title,
                        artistName = artistName,
                        albumTitle = albumTitle,
                        coverUrl = coverUrl,
                        audioUrl = audioUrl.trim(),
                        localFilePath = null,
                        status = "DOWNLOADING",
                        progress = 0f,
                        downloadedBytes = 0L,
                        totalBytes = 0L,
                        downloadedAt = System.currentTimeMillis()
                    )
                )

                trackSemaphore.withPermit {
                    val startNs = System.nanoTime()
                    GlobalLog.append(android.util.Log.INFO, "DownloadManager", "Starting download: $title by $artistName")

                    var effectiveUrl = audioUrl.trim()
                    if (effectiveUrl.isBlank() || effectiveUrl.contains("youtube.com") || effectiveUrl.contains("youtu.be")) {
                        val resolved = onlineRepo.resolveStreamUrl(songId)
                        if (!resolved.isNullOrBlank()) effectiveUrl = resolved
                    }
                    if (effectiveUrl.isBlank()) {
                        throw IllegalStateException("Unable to resolve valid audio stream URL for $songId")
                    }

                    val (supportsRanges, contentLength, contentType) = probeRangeSupport(effectiveUrl)
                    val ext = resolveExtension(effectiveUrl, contentType)
                    val targetFile = File(downloadsDir, "$safeId.$ext")
                    tempFile = File(downloadsDir, "$safeId.$ext.tmp")

                    database.downloadDao().upsertDownload(
                        DownloadEntity(
                            songId = songId,
                            title = title,
                            artistName = artistName,
                            albumTitle = albumTitle,
                            coverUrl = coverUrl,
                            audioUrl = effectiveUrl,
                            localFilePath = null,
                            status = "DOWNLOADING",
                            progress = 0f,
                            downloadedBytes = 0L,
                            totalBytes = contentLength.coerceAtLeast(0L),
                            downloadedAt = System.currentTimeMillis()
                        )
                    )

                    val totalBytes = if (supportsRanges && contentLength >= MIN_PARALLEL_BYTES) {
                        runCatching {
                            downloadParallelRanges(songId, effectiveUrl, tempFile!!, contentLength)
                        }.getOrElse { err ->
                            if (err is CancellationException) throw err
                            GlobalLog.append(android.util.Log.WARN, "DownloadManager", "Parallel fallback for $title: ${err.message}")
                            tempFile?.delete()
                            downloadSingleStream(songId, effectiveUrl, tempFile!!)
                        }
                    } else {
                        downloadSingleStream(songId, effectiveUrl, tempFile!!)
                    }

                    if (!tempFile!!.exists() || tempFile!!.length() <= 0L) {
                        throw IllegalStateException("Downloaded file is empty for $songId")
                    }
                    if (targetFile.exists()) targetFile.delete()
                    if (!tempFile!!.renameTo(targetFile)) {
                        tempFile!!.copyTo(targetFile, overwrite = true)
                        tempFile!!.delete()
                    }

                    // Embed metadata, cover art, and lyrics into supported offline containers (best-effort)
                    if (MediaTagger.carriesTags(ext)) {
                        runCatching {
                            val tagSong = com.theneotic.vinyltune.data.model.Song(
                                videoId = songId,
                                title = title,
                                artist = artistName,
                                thumbnailUrl = coverUrl,
                                fromAutoplay = false,
                            )
                            val artwork = MediaTagger.artworkFor(context, tagSong)
                            val lyrics = LyricsTag.forTrack(tagSong)
                            MediaTagger.embed(
                                context = context,
                                uri = Uri.fromFile(targetFile),
                                track = tagSong,
                                extension = ext,
                                lyrics = lyrics,
                                artwork = artwork,
                            )
                        }
                    }

                    database.downloadDao().updateProgress(
                        songId = songId,
                        status = "COMPLETED",
                        progress = 1.0f,
                        downloadedBytes = totalBytes,
                        totalBytes = totalBytes,
                        localFilePath = targetFile.absolutePath
                    )
                    database.songDao().updateLocalFilePath(songId, targetFile.absolutePath)
                    val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                    val mbps = (totalBytes * 8.0 / 1_000_000.0) / (elapsedMs / 1000.0)
                    GlobalLog.append(
                        android.util.Log.INFO,
                        "DownloadManager",
                        "Download complete: $title (${totalBytes}B in ${elapsedMs}ms, %.2f Mbps)".format(mbps)
                    )
                }
            } catch (e: CancellationException) {
                tempFile?.delete()
                throw e
            } catch (e: Exception) {
                tempFile?.delete()
                GlobalLog.append(android.util.Log.ERROR, "DownloadManager", "Download failed for $title: ${e.message}")
                database.downloadDao().updateProgress(
                    songId = songId,
                    status = "FAILED",
                    progress = 0f,
                    downloadedBytes = 0L,
                    totalBytes = 0L,
                    localFilePath = null
                )
            } finally {
                activeJobs.remove(songId)
            }
        }
        val existing = activeJobs.putIfAbsent(songId, job)
        if (existing != null) {
            job.cancel()
        } else {
            job.start()
        }
    }

    /**
     * Zero-round-trip fast path for googlevideo URLs (`clen` + `mime` query params).
     * Falls back to `GET` with `Range: bytes=0-0` (unlike `HEAD`, supported by CDNs & googlevideo).
     */
    private fun probeRangeSupport(url: String): Triple<Boolean, Long, String?> {
        if (url.contains("googlevideo.com", ignoreCase = true)) {
            val clen = extractQueryParam(url, "clen")?.toLongOrNull()
            val mime = extractQueryParam(url, "mime")
            if (clen != null && clen > 0L) {
                return Triple(true, clen, mime)
            }
        }

        return runCatching {
            val probe = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept-Encoding", "identity")
                .header("Range", "bytes=0-0")
                .build()
            httpClient.newCall(probe).execute().use { resp ->
                val mime = resp.header("Content-Type")
                if (resp.code == 206) {
                    val total = resp.header("Content-Range")
                        ?.substringAfter("/")
                        ?.trim()
                        ?.toLongOrNull() ?: -1L
                    return@runCatching Triple(total > 0L, total, mime)
                }
                if (resp.isSuccessful) {
                    val len = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                    val accepts = resp.header("Accept-Ranges").orEmpty().contains("bytes", ignoreCase = true)
                    return@runCatching Triple(accepts && len > 0L, len, mime)
                }
                Triple(false, -1L, mime)
            }
        }.getOrDefault(Triple(false, -1L, null))
    }

    private fun choosePartCount(totalBytes: Long): Int = when {
        totalBytes >= 16L * 1024L * 1024L -> 8
        totalBytes >= 6L * 1024L * 1024L -> 6
        totalBytes >= 1L * 1024L * 1024L -> 4
        else -> 1
    }

    private suspend fun downloadParallelRanges(
        songId: String,
        url: String,
        targetFile: File,
        totalBytes: Long
    ): Long = coroutineScope {
        RandomAccessFile(targetFile, "rw").use { it.setLength(totalBytes) }
        val parts = choosePartCount(totalBytes)
        val chunkSize = ((totalBytes + parts - 1L) / parts).coerceAtLeast(MIN_CHUNK_BYTES)
        val downloaded = AtomicLong(0L)
        val lastReport = AtomicLong(System.currentTimeMillis())

        val jobs = mutableListOf<kotlinx.coroutines.Deferred<Unit>>()
        var start = 0L
        while (start < totalBytes) {
            val partStart = start
            val partEnd = (partStart + chunkSize - 1L).coerceAtMost(totalBytes - 1L)
            start = partEnd + 1L

            jobs += async(Dispatchers.IO) {
                downloadChunkWithRetry(
                    songId = songId,
                    url = url,
                    targetFile = targetFile,
                    rangeStart = partStart,
                    rangeEnd = partEnd,
                    totalBytes = totalBytes,
                    downloaded = downloaded,
                    lastReport = lastReport,
                )
            }
        }
        jobs.awaitAll()
        totalBytes
    }

    private suspend fun downloadChunkWithRetry(
        songId: String,
        url: String,
        targetFile: File,
        rangeStart: Long,
        rangeEnd: Long,
        totalBytes: Long,
        downloaded: AtomicLong,
        lastReport: AtomicLong,
    ) {
        var position = rangeStart
        var attempt = 0
        val readBuf = ByteArray(IO_BUFFER_BYTES)
        val flushBuf = ByteArray(FLUSH_BUFFER_BYTES)

        while (position <= rangeEnd) {
            currentCoroutineContext().ensureActive()
            try {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", USER_AGENT)
                    .header("Accept-Encoding", "identity")
                    .header("Range", "bytes=$position-$rangeEnd")
                    .build()

                httpClient.newCall(req).execute().use { resp ->
                    if (resp.code != 206) {
                        throw IOException("Expected HTTP 206 for $position-$rangeEnd, got ${resp.code}")
                    }
                    val body = resp.body ?: throw IOException("Empty body on range $position-$rangeEnd")
                    RandomAccessFile(targetFile, "rw").use { raf ->
                        val channel = raf.channel
                        var writePos = position
                        var flushLen = 0

                        body.byteStream().use { input ->
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val read = input.read(readBuf)
                                if (read == -1) break

                                var copied = 0
                                while (copied < read) {
                                    val space = flushBuf.size - flushLen
                                    val toCopy = minOf(space, read - copied)
                                    System.arraycopy(readBuf, copied, flushBuf, flushLen, toCopy)
                                    flushLen += toCopy
                                    copied += toCopy
                                    if (flushLen == flushBuf.size) {
                                        writeFully(channel, ByteBuffer.wrap(flushBuf, 0, flushLen), writePos)
                                        writePos += flushLen
                                        flushLen = 0
                                    }
                                }

                                position += read
                                val totalNow = downloaded.addAndGet(read.toLong())
                                val now = System.currentTimeMillis()
                                val prev = lastReport.get()
                                if (now - prev >= PROGRESS_THROTTLE_MS && lastReport.compareAndSet(prev, now)) {
                                    database.downloadDao().updateProgress(
                                        songId = songId,
                                        status = "DOWNLOADING",
                                        progress = (totalNow.toFloat() / totalBytes).coerceIn(0f, 0.99f),
                                        downloadedBytes = totalNow,
                                        totalBytes = totalBytes,
                                        localFilePath = targetFile.absolutePath
                                    )
                                }
                            }
                        }

                        if (flushLen > 0) {
                            writeFully(channel, ByteBuffer.wrap(flushBuf, 0, flushLen), writePos)
                        }
                    }
                }
                if (position <= rangeEnd) {
                    throw IOException("Range stream ended early at $position/$rangeEnd")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (++attempt > MAX_CHUNK_RETRIES) throw e
                delay(RETRY_BASE_MS shl (attempt - 1))
            }
        }
    }

    private fun writeFully(channel: java.nio.channels.FileChannel, buffer: ByteBuffer, position: Long) {
        var pos = position
        while (buffer.hasRemaining()) {
            pos += channel.write(buffer, pos)
        }
    }

    private suspend fun downloadSingleStream(
        songId: String,
        url: String,
        targetFile: File
    ): Long {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept-Encoding", "identity")
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code}: ${resp.message}")
            }
            val body = resp.body ?: throw IllegalStateException("Empty response body")
            val totalBytes = body.contentLength()
            var downloadedBytes = 0L

            body.byteStream().use { input ->
                BufferedOutputStream(FileOutputStream(targetFile), FLUSH_BUFFER_BYTES).use { output ->
                    val buffer = ByteArray(IO_BUFFER_BYTES)
                    var read: Int
                    var lastProgressUpdate = System.currentTimeMillis()
                    while (input.read(buffer).also { read = it } != -1) {
                        currentCoroutineContext().ensureActive()
                        output.write(buffer, 0, read)
                        downloadedBytes += read
                        val now = System.currentTimeMillis()
                        if (now - lastProgressUpdate >= PROGRESS_THROTTLE_MS) {
                            val progress = if (totalBytes > 0) (downloadedBytes.toFloat() / totalBytes).coerceIn(0f, 0.99f) else 0.5f
                            database.downloadDao().updateProgress(
                                songId = songId,
                                status = "DOWNLOADING",
                                progress = progress,
                                downloadedBytes = downloadedBytes,
                                totalBytes = totalBytes,
                                localFilePath = targetFile.absolutePath
                            )
                            lastProgressUpdate = now
                        }
                    }
                    output.flush()
                }
            }
            return downloadedBytes
        }
    }

    fun pauseDownload(songId: String) {
        activeJobs[songId]?.cancel()
        activeJobs.remove(songId)
        downloadScope.launch {
            val entity = database.downloadDao().getDownload(songId)
            if (entity != null) database.downloadDao().upsertDownload(entity.copy(status = "PAUSED"))
        }
    }

    fun removeDownload(songId: String) {
        activeJobs[songId]?.cancel()
        activeJobs.remove(songId)
        downloadScope.launch {
            val entity = database.downloadDao().getDownload(songId)
            if (entity?.localFilePath != null) {
                val f = File(entity.localFilePath)
                if (f.exists()) f.delete()
            }
            database.downloadDao().deleteDownload(songId)
            GlobalLog.append(android.util.Log.INFO, "DownloadManager", "Removed offline download: $songId")
        }
    }

    suspend fun getStorageUsage(): StorageUsage = withContext(Dispatchers.IO) {
        val files = downloadsDir.listFiles() ?: emptyArray()
        var totalBytes = 0L
        for (f in files) if (f.isFile) totalBytes += f.length()
        val count = database.downloadDao().getDownloads().size
        StorageUsage(totalBytes, count, downloadsDir.absolutePath)
    }

    suspend fun clearAllDownloads(): Unit = withContext(Dispatchers.IO) {
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()
        val files = downloadsDir.listFiles() ?: emptyArray()
        for (f in files) if (f.isFile) f.delete()
        database.downloadDao().getDownloads().forEach { database.downloadDao().deleteDownload(it.songId) }
        GlobalLog.append(android.util.Log.INFO, "DownloadManager", "Cleared all offline downloads cache")
    }

    data class StorageUsage(
        val totalBytes: Long,
        val totalTracks: Int,
        val directoryPath: String
    )

    private companion object {
        const val USER_AGENT = "Mozilla/5.0 (Android 14; Mobile; rv:131.0)"
        const val IO_BUFFER_BYTES = 256 * 1024
        const val FLUSH_BUFFER_BYTES = 512 * 1024
        const val MIN_PARALLEL_BYTES = 1024L * 1024L
        const val MIN_CHUNK_BYTES = 512L * 1024L
        const val MAX_CONCURRENT_TRACKS = 4
        const val MAX_CHUNK_RETRIES = 3
        const val RETRY_BASE_MS = 400L
        const val PROGRESS_THROTTLE_MS = 250L
    }
}
