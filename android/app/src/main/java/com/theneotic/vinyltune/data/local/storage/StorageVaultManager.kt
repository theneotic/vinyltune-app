package com.theneotic.vinyltune.data.local.storage

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class StorageVaultUsage(
    val audioCacheBytes: Long,
    val imageCacheBytes: Long,
    val databaseBytes: Long,
    val totalBytes: Long
)

class StorageVaultManager(private val context: Context) {

    private val audioCacheDir = File(context.cacheDir, "audio_preload")
    private val lyricsCacheDir = File(context.cacheDir, "vinyltune_lyrics")
    private val imageCacheDir = File(context.cacheDir, "image_cache")

    suspend fun calculateUsage(): StorageVaultUsage = withContext(Dispatchers.IO) {
        val audioSize = getFolderSize(audioCacheDir)
        val imageSize = getFolderSize(imageCacheDir) + getFolderSize(lyricsCacheDir)
        val dbSize = getDatabaseSize()

        StorageVaultUsage(
            audioCacheBytes = audioSize,
            imageCacheBytes = imageSize,
            databaseBytes = dbSize,
            totalBytes = audioSize + imageSize + dbSize
        )
    }

    suspend fun clearAudioCache(): Boolean = withContext(Dispatchers.IO) {
        try {
            audioCacheDir.deleteRecursively()
            audioCacheDir.mkdirs()
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun clearImageThumbnails(): Boolean = withContext(Dispatchers.IO) {
        try {
            imageCacheDir.deleteRecursively()
            imageCacheDir.mkdirs()
            lyricsCacheDir.deleteRecursively()
            lyricsCacheDir.mkdirs()
            true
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

    private fun getFolderSize(dir: File): Long {
        if (!dir.exists()) return 0L
        var total = 0L
        dir.walkTopDown().forEach { file ->
            if (file.isFile) total += file.length()
        }
        return total
    }

    private fun getDatabaseSize(): Long {
        val db = context.getDatabasePath("vinyltune.db")
        val wal = File(db.parent, "vinyltune.db-wal")
        val shm = File(db.parent, "vinyltune.db-shm")
        return (if (db.exists()) db.length() else 0L) +
               (if (wal.exists()) wal.length() else 0L) +
               (if (shm.exists()) shm.length() else 0L)
    }
}
