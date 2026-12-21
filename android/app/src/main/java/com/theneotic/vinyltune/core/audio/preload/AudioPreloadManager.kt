package com.theneotic.vinyltune.core.audio.preload

import android.content.Context
import kotlinx.coroutines.*
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * AudioPreloadManager pre-buffers upcoming tracks in queue for zero-gap playback.
 */
class AudioPreloadManager(
    private val context: Context,
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()
) {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val preloadedCache = ConcurrentHashMap<String, File>()
    private val preloadCacheDir = File(context.cacheDir, "audio_preload").apply { mkdirs() }

    private fun sanitizeId(songId: String): String =
        songId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(120)

    fun preloadTrack(songId: String, audioUrl: String) {
        val safeId = sanitizeId(songId)
        if (safeId.isBlank() || preloadedCache.containsKey(safeId)) return

        scope.launch {
            try {
                // Only cache full verified tracks — never hand truncated .part chunks to ExoPlayer.
                val targetFile = File(preloadCacheDir, "$safeId.audio")
                val tempFile = File(preloadCacheDir, "$safeId.tmp")
                if (targetFile.exists() && targetFile.length() > 0) {
                    preloadedCache[safeId] = targetFile
                    return@launch
                }

                val request = Request.Builder()
                    .url(audioUrl)
                    .build()

                okHttpClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        val expectedLength = response.body?.contentLength() ?: -1L
                        if (expectedLength > 25L * 1024L * 1024L) {
                            return@use // skip preloading huge lossless files blindly
                        }
                        response.body?.byteStream()?.use { input ->
                            tempFile.outputStream().use { output ->
                                input.copyTo(output)
                            }
                        }
                        if (tempFile.exists() && tempFile.length() > 0 &&
                            (expectedLength <= 0L || tempFile.length() == expectedLength)
                        ) {
                            if (tempFile.renameTo(targetFile)) {
                                preloadedCache[safeId] = targetFile
                                Timber.d("AudioPreloadManager: Preloaded complete track: $safeId (${targetFile.length()} bytes)")
                            }
                        } else {
                            tempFile.delete()
                        }
                    }
                }
            } catch (e: Exception) {
                Timber.w(e, "AudioPreloadManager: Preload failed for $safeId")
            }
        }
    }

    fun getPreloadedFile(songId: String): File? {
        val safeId = sanitizeId(songId)
        val file = preloadedCache[safeId]
        return if (file != null && file.exists() && file.length() > 0) file else null
    }

    fun release() {
        scope.cancel()
    }

    fun clearPreloads() {
        scope.launch {
            preloadedCache.clear()
            preloadCacheDir.deleteRecursively()
            preloadCacheDir.mkdirs()
        }
    }
}
