package com.theneotic.vinyltune.data.local.scanner

import android.content.ContentUris
import android.content.Context
import android.database.Cursor
import android.os.Build
import android.provider.MediaStore
import com.theneotic.vinyltune.core.database.VinyltuneDatabase
import com.theneotic.vinyltune.core.database.entity.SongEntity
import com.theneotic.vinyltune.core.logcat.GlobalLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File

data class ScanSummary(
    val songsFound: Int,
    val songsImported: Int
)

class LocalSongScanner(
    private val context: Context,
    private val database: VinyltuneDatabase
) {
    private val lyricsExtractor = EmbeddedLyricsExtractor(context.contentResolver)

    suspend fun scanLocalMedia(folderPathOverride: String? = null): ScanSummary = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences("vinyltune_local_audio_prefs", Context.MODE_PRIVATE)
        val isScanningEnabled = prefs.getBoolean("enable_local_scan", false)

        // Strict default: do NOT scan local device storage unless user explicitly enabled it
        if (!isScanningEnabled && folderPathOverride == null) {
            GlobalLog.append(android.util.Log.INFO, "LocalScanner", "Local audio scanning is disabled in settings. Skipping device scan.")
            return@withContext ScanSummary(0, 0)
        }

        val targetFolder = folderPathOverride?.trim()?.ifBlank { null }
            ?: prefs.getString("local_audio_folder", "")?.trim()?.ifBlank { null }

        val songEntities = mutableListOf<SongEntity>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.SIZE
        )

        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= 15000"
        val sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC"

        try {
            val cursor: Cursor? = context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                null,
                sortOrder
            )

            cursor?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val durationCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val dataCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                val mimeCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)

                while (c.moveToNext()) {
                    val filePath = c.getString(dataCol)

                    // If a specific folder was chosen by user, strictly limit to that directory
                    if (!targetFolder.isNullOrBlank()) {
                        val folderCanonical = File(targetFolder).canonicalPath.let {
                            if (it.endsWith(File.separator)) it else it + File.separator
                        }
                        if (filePath == null || !File(filePath).canonicalPath.startsWith(folderCanonical)) {
                            continue
                        }
                    }

                    val mediaId = c.getLong(idCol)
                    val title = c.getString(titleCol) ?: "Unknown Track"
                    val artist = c.getString(artistCol) ?: "Unknown Artist"
                    val album = c.getString(albumCol)
                    val durationMs = c.getLong(durationCol)
                    val mimeType = c.getString(mimeCol)

                    val contentUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, mediaId)

                    // Determine format codec accurately from extension/MIME
                    val codec = when {
                        filePath?.endsWith(".flac", ignoreCase = true) == true || mimeType == "audio/flac" -> "FLAC"
                        filePath?.endsWith(".wav", ignoreCase = true) == true -> "WAV"
                        mimeType == "audio/alac" -> "ALAC"
                        filePath?.endsWith(".m4a", ignoreCase = true) == true -> "AAC/M4A"
                        filePath?.endsWith(".opus", ignoreCase = true) == true || mimeType == "audio/opus" -> "Opus"
                        filePath?.endsWith(".ogg", ignoreCase = true) == true -> "Vorbis"
                        filePath?.endsWith(".aac", ignoreCase = true) == true -> "AAC"
                        else -> "MP3"
                    }

                    val songId = "local_$mediaId"
                    songEntities.add(
                        SongEntity(
                            songId = songId,
                            title = title,
                            artistId = null,
                            artistName = if (artist.contains("<unknown>")) "Local Artist" else artist,
                            albumTitle = album,
                            durationMs = durationMs,
                            coverUrl = contentUri.toString(),
                            audioUrl = filePath ?: contentUri.toString(),
                            localFilePath = filePath,
                            isLiked = false,
                            inLibrary = true,
                            codec = codec,
                            bitrate = null,
                            lastPlayedAt = null
                        )
                    )
                }
            }

            if (songEntities.isNotEmpty()) {
                database.songDao().upsertSongsPreservingUserState(songEntities)
                GlobalLog.append(android.util.Log.INFO, "LocalScanner", "Imported ${songEntities.size} local tracks into library (filtered by folder: ${targetFolder ?: "all"})")
            }

            ScanSummary(songsFound = songEntities.size, songsImported = songEntities.size)
        } catch (e: Exception) {
            Timber.e(e, "Error scanning local media")
            GlobalLog.append(android.util.Log.ERROR, "LocalScanner", "Local scan failed: ${e.message}")
            ScanSummary(0, 0)
        }
    }
}
