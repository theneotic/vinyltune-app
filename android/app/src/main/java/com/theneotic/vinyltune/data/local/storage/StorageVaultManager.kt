package com.theneotic.vinyltune.data.local.storage

import android.content.Context
import coil3.imageLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class StorageVaultUsage(
    val audioCacheBytes: Long,
    val imageCacheBytes: Long,
    val databaseBytes: Long,
    val totalBytes: Long,
    val canvasCacheBytes: Long = 0L,
    val downloadsBytes: Long = 0L,
    val lyricsCacheBytes: Long = 0L,
    val otherBytes: Long = 0L,
)

class StorageVaultManager(private val context: Context) {

    val locationRepository: StorageLocationRepository = StorageLocationRepository(context)

    private val audioCacheDir: File
        get() = StorageLocationRepository.cacheDirectory(context, StorageFolderKind.SONG_CACHE)

    private val lyricsCacheDir: File
        get() = StorageLocationRepository.cacheDirectory(context, StorageFolderKind.LYRICS_CACHE)

    private val imageCacheDir: File
        get() = StorageLocationRepository.cacheDirectory(context, StorageFolderKind.IMAGE_CACHE)

    private val downloadsDir: File
        get() = StorageLocationRepository.cacheDirectory(context, StorageFolderKind.DOWNLOADS)

    suspend fun calculateUsage(): StorageVaultUsage = withContext(Dispatchers.IO) {
        val detailed = locationRepository.measureUsage()
        val combinedImageAndLyrics = detailed.imageCacheBytes + detailed.lyricsCacheBytes
        StorageVaultUsage(
            audioCacheBytes = detailed.songCacheBytes,
            imageCacheBytes = combinedImageAndLyrics,
            databaseBytes = detailed.databaseBytes,
            totalBytes = detailed.totalBytes,
            canvasCacheBytes = detailed.canvasCacheBytes,
            downloadsBytes = detailed.downloadsBytes,
            lyricsCacheBytes = detailed.lyricsCacheBytes,
            otherBytes = detailed.otherBytes,
        )
    }

    suspend fun clearAudioCache(): Boolean = withContext(Dispatchers.IO) {
        locationRepository.clearDirectory(
            kind = StorageFolderKind.SONG_CACHE,
            progressKind = StorageCacheKind.SONGS,
        )
    }

    suspend fun clearImageThumbnails(): Boolean = withContext(Dispatchers.IO) {
        try {
            runCatching {
                val loader = context.imageLoader
                loader.memoryCache?.clear()
                loader.diskCache?.clear()
            }
            val imagesCleared = locationRepository.clearDirectory(
                kind = StorageFolderKind.IMAGE_CACHE,
                progressKind = StorageCacheKind.IMAGES,
            )
            val lyricsCleared = locationRepository.clearDirectory(
                kind = StorageFolderKind.LYRICS_CACHE,
                progressKind = StorageCacheKind.LYRICS,
            )
            imagesCleared && lyricsCleared
        } catch (_: Exception) {
            false
        }
    }

    suspend fun clearLyricsCache(): Boolean = withContext(Dispatchers.IO) {
        locationRepository.clearDirectory(
            kind = StorageFolderKind.LYRICS_CACHE,
            progressKind = StorageCacheKind.LYRICS,
        )
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    suspend fun clearCanvasCache(): Boolean = withContext(Dispatchers.IO) {
        try {
            // Evict Canvas clips through SimpleCache API instead of deleting open index files.
            com.theneotic.vinyltune.data.remote.canvas.CanvasCache.clear()
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun clearDownloads(): Boolean = withContext(Dispatchers.IO) {
        try {
            val clearedFiles = locationRepository.clearDirectory(
                kind = StorageFolderKind.DOWNLOADS,
                progressKind = StorageCacheKind.DOWNLOADS,
            )
            runCatching {
                val db = com.theneotic.vinyltune.core.database.VinyltuneDatabase.getInstance(context)
                db.openHelper.writableDatabase.execSQL("DELETE FROM downloads;")
            }
            clearedFiles
        } catch (_: Exception) {
            false
        }
    }

    suspend fun vacuumDatabase(): Boolean = withContext(Dispatchers.IO) {
        try {
            val db = com.theneotic.vinyltune.core.database.VinyltuneDatabase.getInstance(context)
            db.openHelper.writableDatabase.execSQL("PRAGMA wal_checkpoint(TRUNCATE);")
            db.openHelper.writableDatabase.execSQL("VACUUM;")
            true
        } catch (_: Exception) {
            false
        }
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    suspend fun clearAllCache(): Boolean = withContext(Dispatchers.IO) {
        try {
            clearAudioCache()
            clearImageThumbnails()
            // Evict Canvas clips through SimpleCache API instead of deleting open index files.
            runCatching { com.theneotic.vinyltune.data.remote.canvas.CanvasCache.clear() }
            context.cacheDir.listFiles()?.forEach { file ->
                if (file.isDirectory && file.name != "databases" && file.name != "canvas") {
                    file.deleteRecursively()
                } else if (file.isFile) {
                    file.delete()
                }
            }
            vacuumDatabase()
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun clearCategory(
        kind: StorageCacheKind,
        onProgress: suspend (StorageCacheClearProgress) -> Unit = {},
    ): StorageCacheClearResult = withContext(Dispatchers.IO) {
        onProgress(StorageCacheClearProgress(kind = kind, percent = 0))
        val success = when (kind) {
            StorageCacheKind.SONGS -> locationRepository.clearDirectory(StorageFolderKind.SONG_CACHE, kind, onProgress)
            StorageCacheKind.IMAGES -> {
                runCatching {
                    val loader = context.imageLoader
                    loader.memoryCache?.clear()
                    loader.diskCache?.clear()
                }
                val imgOk = locationRepository.clearDirectory(StorageFolderKind.IMAGE_CACHE, kind, onProgress)
                val artOk = locationRepository.clearDirectory(StorageFolderKind.ARTWORK_CACHE, kind)
                imgOk && artOk
            }
            StorageCacheKind.CANVAS -> clearCanvasCache()
            StorageCacheKind.LYRICS -> locationRepository.clearDirectory(StorageFolderKind.LYRICS_CACHE, kind, onProgress)
            StorageCacheKind.DOWNLOADS -> {
                val filesOk = locationRepository.clearDirectory(StorageFolderKind.DOWNLOADS, kind, onProgress)
                runCatching {
                    val db = com.theneotic.vinyltune.core.database.VinyltuneDatabase.getInstance(context)
                    db.openHelper.writableDatabase.execSQL("DELETE FROM downloads;")
                }
                filesOk
            }
            StorageCacheKind.DATABASE -> vacuumDatabase()
        }
        if (success) {
            onProgress(StorageCacheClearProgress(kind = kind, percent = 100))
            StorageCacheClearResult.Success
        } else {
            StorageCacheClearResult.Failed
        }
    }

    suspend fun enforceSmartTrim(): Long = withContext(Dispatchers.IO) {
        val limits = locationRepository.currentLimits()
        if (!limits.smartTrimmerEnabled) return@withContext 0L
        var reclaimedBytes = 0L
        if (limits.maxSongCacheMb > 0) {
            reclaimedBytes += trimOldestFiles(audioCacheDir, limits.maxSongCacheMb.toLong() * 1024L * 1024L)
        }
        if (limits.maxImageCacheMb > 0) {
            reclaimedBytes += trimOldestFiles(imageCacheDir, limits.maxImageCacheMb.toLong() * 1024L * 1024L)
        }
        reclaimedBytes
    }

    fun getCacheLimits(): StorageCacheLimits = locationRepository.currentLimits()

    fun updateCacheLimits(limits: StorageCacheLimits) {
        locationRepository.updateCacheLimits(limits)
    }

    fun formatSize(bytes: Long): String = StorageLocationRepository.formatBytes(bytes)

    private fun trimOldestFiles(dir: File, maxBytes: Long): Long {
        if (!dir.exists() || maxBytes <= 0L) return 0L
        val files = dir.walkTopDown().filter { it.isFile }.sortedBy { it.lastModified() }.toList()
        var currentSize = files.sumOf { it.length() }
        var deletedBytes = 0L
        for (file in files) {
            if (currentSize <= maxBytes) break
            val length = file.length()
            if (file.delete()) {
                currentSize -= length
                deletedBytes += length
            }
        }
        return deletedBytes
    }
}
