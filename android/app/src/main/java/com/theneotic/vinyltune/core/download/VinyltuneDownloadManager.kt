package com.theneotic.vinyltune.core.download

import android.content.Context
import com.theneotic.vinyltune.core.database.VinyltuneDatabase
import com.theneotic.vinyltune.core.database.entity.DownloadEntity
import com.theneotic.vinyltune.core.logcat.GlobalLog
import com.theneotic.vinyltune.data.Http
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * High-speed download manager backed by VinylTune's shared HTTP/2 OkHttp pool:
 * - SupervisorJob so a failed track never cancels other downloads
 * - 4-way parallel HTTP Range downloads when server supports Accept-Ranges & file >= 1 MiB
 * - 64 KiB buffered I/O fallback with throttled (500ms) SQLite progress updates
 */
class VinyltuneDownloadManager(
    private val context: Context,
    private val database: VinyltuneDatabase
) {
    private val downloadScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val activeJobs = ConcurrentHashMap<String, Job>()

    private val httpClient = Http.client.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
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

    fun startDownload(
        songId: String,
        audioUrl: String,
        title: String,
        artistName: String,
        albumTitle: String? = null,
        coverUrl: String? = null
    ) {
        if (activeJobs.containsKey(songId)) return

        val job = downloadScope.launch {
            try {
                GlobalLog.append(android.util.Log.INFO, "DownloadManager", "Starting download: $title by $artistName")
                val targetFile = File(downloadsDir, "${songId.replace(Regex("[^a-zA-Z0-9_-]"), "_")}.m4a")

                var effectiveUrl = audioUrl.trim()
                if (effectiveUrl.isBlank() || effectiveUrl.contains("youtube.com") || effectiveUrl.contains("youtu.be")) {
                    val repo = com.theneotic.vinyltune.data.remote.online.OnlineMusicRepository(context)
                    val resolved = repo.resolveStreamUrl(songId)
                    if (!resolved.isNullOrBlank()) effectiveUrl = resolved
                }
                if (effectiveUrl.isBlank()) {
                    throw IllegalStateException("Unable to resolve valid audio stream URL for $songId")
                }

                database.downloadDao().upsertDownload(
                    DownloadEntity(
                        songId = songId,
                        title = title,
                        artistName = artistName,
                        albumTitle = albumTitle,
                        coverUrl = coverUrl,
                        audioUrl = effectiveUrl,
                        localFilePath = targetFile.absolutePath,
                        status = "DOWNLOADING",
                        progress = 0f,
                        downloadedBytes = 0L,
                        totalBytes = 0L,
                        downloadedAt = System.currentTimeMillis()
                    )
                )

                val totalBytes = downloadParallelOrSingle(songId, effectiveUrl, targetFile)

                database.downloadDao().updateProgress(
                    songId = songId,
                    status = "COMPLETED",
                    progress = 1.0f,
                    downloadedBytes = totalBytes,
                    totalBytes = totalBytes,
                    localFilePath = targetFile.absolutePath
                )
                database.songDao().updateLocalFilePath(songId, targetFile.absolutePath)
                GlobalLog.append(android.util.Log.INFO, "DownloadManager", "Download complete: $title ($totalBytes bytes)")
            } catch (e: Exception) {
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
        activeJobs[songId] = job
    }

    private suspend fun downloadParallelOrSingle(
        songId: String,
        url: String,
        targetFile: File
    ): Long {
        val (supportsRanges, contentLength) = probeRangeSupport(url)
        if (supportsRanges && contentLength >= MIN_PARALLEL_BYTES) {
            return runCatching {
                downloadParallelRanges(songId, url, targetFile, contentLength)
            }.getOrElse {
                downloadSingleStream(songId, url, targetFile)
            }
        }
        return downloadSingleStream(songId, url, targetFile)
    }

    private fun probeRangeSupport(url: String): Pair<Boolean, Long> = runCatching {
        val head = Request.Builder().url(url).head().header("User-Agent", USER_AGENT).build()
        httpClient.newCall(head).execute().use { resp ->
            if (!resp.isSuccessful) return@runCatching false to -1L
            val accepts = resp.header("Accept-Ranges").orEmpty().contains("bytes", ignoreCase = true)
            val len = resp.header("Content-Length")?.toLongOrNull() ?: -1L
            accepts to len
        }
    }.getOrDefault(false to -1L)

    private suspend fun downloadParallelRanges(
        songId: String,
        url: String,
        targetFile: File,
        totalBytes: Long
    ): Long = coroutineScope {
        RandomAccessFile(targetFile, "rw").use { it.setLength(totalBytes) }
        val downloaded = AtomicLong(0L)
        val lastReport = AtomicLong(System.currentTimeMillis())
        val chunkSize = (totalBytes + PARALLEL_PARTS - 1L) / PARALLEL_PARTS

        val jobs = (0 until PARALLEL_PARTS).mapNotNull { part ->
            val start = part * chunkSize
            if (start >= totalBytes) return@mapNotNull null
            val end = ((part + 1) * chunkSize - 1L).coerceAtMost(totalBytes - 1L)
            async(Dispatchers.IO) {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", USER_AGENT)
                    .header("Range", "bytes=$start-$end")
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.code != 206 && resp.code != 200) {
                        throw IllegalStateException("HTTP ${resp.code} on range $start-$end")
                    }
                    val body = resp.body ?: throw IllegalStateException("Empty body on range $start-$end")
                    RandomAccessFile(targetFile, "rw").use { raf ->
                        raf.seek(start)
                        body.byteStream().use { input ->
                            val buf = ByteArray(IO_BUFFER_BYTES)
                            var read: Int
                            while (input.read(buf).also { read = it } != -1) {
                                raf.write(buf, 0, read)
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
                    }
                }
            }
        }
        jobs.awaitAll()
        totalBytes
    }

    private suspend fun downloadSingleStream(
        songId: String,
        url: String,
        targetFile: File
    ): Long {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code}: ${resp.message}")
            }
            val body = resp.body ?: throw IllegalStateException("Empty response body")
            val totalBytes = body.contentLength()
            var downloadedBytes = 0L

            body.byteStream().use { input ->
                BufferedOutputStream(FileOutputStream(targetFile), IO_BUFFER_BYTES).use { output ->
                    val buffer = ByteArray(IO_BUFFER_BYTES)
                    var read: Int
                    var lastProgressUpdate = System.currentTimeMillis()
                    while (input.read(buffer).also { read = it } != -1) {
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
        const val IO_BUFFER_BYTES = 64 * 1024
        const val MIN_PARALLEL_BYTES = 1024L * 1024L
        const val PARALLEL_PARTS = 4
        const val PROGRESS_THROTTLE_MS = 500L
    }
}
