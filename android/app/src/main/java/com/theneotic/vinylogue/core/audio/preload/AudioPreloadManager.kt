package com.theneotic.vinylogue.core.audio.preload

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

    fun preloadTrack(songId: String, audioUrl: String) {
        if (preloadedCache.containsKey(songId)) return

        scope.launch {
            try {
                val targetFile = File(preloadCacheDir, "$songId.part")
                if (targetFile.exists() && targetFile.length() > 512 * 1024) {
                    preloadedCache[songId] = targetFile
                    return@launch
                }

                // Pre-buffer first 1MB of the upcoming song
                val request = Request.Builder()
                    .url(audioUrl)
                    .header("Range", "bytes=0-1048576")
                    .build()

                okHttpClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        response.body?.byteStream()?.use { input ->
                            targetFile.outputStream().use { output ->
                                input.copyTo(output)
                            }
                        }
                        preloadedCache[songId] = targetFile
                        Timber.d("AudioPreloadManager: Preloaded first 1MB for track: $songId")
                    }
                }
            } catch (e: Exception) {
                Timber.w(e, "AudioPreloadManager: Preload failed for $songId")
            }
        }
    }

    fun getPreloadedFile(songId: String): File? {
        val file = preloadedCache[songId]
        return if (file != null && file.exists()) file else null
    }

    fun clearPreloads() {
        scope.launch {
            preloadedCache.clear()
            preloadCacheDir.deleteRecursively()
            preloadCacheDir.mkdirs()
        }
    }
}
