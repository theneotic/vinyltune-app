package com.theneotic.vinyltune.data.local.backup

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.withTransaction
import com.theneotic.vinyltune.core.database.VinyltuneDatabase
import com.theneotic.vinyltune.core.database.entity.*
import com.theneotic.vinyltune.core.logcat.GlobalLog
import com.theneotic.vinyltune.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.*
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class BackupEngine(private val context: Context) {

    suspend fun createBackupZip(outputFile: File) = withContext(Dispatchers.IO) {
        val snapshotFile = File(context.cacheDir, "vinyltune_snapshot_${System.currentTimeMillis()}.db")
        try {
            val db = VinyltuneDatabase.getInstance(context)
            // Consistent atomic SQLite snapshot instead of copying live -wal/-shm files.
            val escaped = snapshotFile.absolutePath.replace("'", "''")
            db.openHelper.writableDatabase.execSQL("VACUUM INTO '$escaped';")
            ZipOutputStream(BufferedOutputStream(FileOutputStream(outputFile))).use { zos ->
                if (snapshotFile.exists()) {
                    zos.putNextEntry(ZipEntry("vinyltune.db"))
                    snapshotFile.inputStream().use { it.copyTo(zos) }
                    zos.closeEntry()
                }
            }
        } finally {
            runCatching { snapshotFile.delete() }
        }
    }

    suspend fun restoreFromArchive(zipFile: File): Boolean = withContext(Dispatchers.IO) {
        val extractDir = File(context.cacheDir, "extracted_backup_${System.currentTimeMillis()}").apply { mkdirs() }
        val maxEntries = 100
        val maxTotalBytes = 250L * 1024L * 1024L
        try {
            // 1. Extract zip contents with zip-bomb and path-traversal guards
            var entryCount = 0
            var totalExtracted = 0L
            ZipInputStream(BufferedInputStream(FileInputStream(zipFile))).use { zis ->
                var entry: ZipEntry? = zis.nextEntry
                val buf = ByteArray(16 * 1024)
                while (entry != null) {
                    if (++entryCount > maxEntries) {
                        throw SecurityException("Backup archive exceeds maximum entry count")
                    }
                    val destFile = File(extractDir, File(entry.name).name)
                    if (!destFile.canonicalPath.startsWith(extractDir.canonicalPath + File.separator)) {
                        throw SecurityException("Blocked zip path traversal entry")
                    }
                    FileOutputStream(destFile).use { fos ->
                        var read: Int
                        while (zis.read(buf).also { read = it } != -1) {
                            totalExtracted += read
                            if (totalExtracted > maxTotalBytes) {
                                throw SecurityException("Backup archive exceeds maximum extracted size")
                            }
                            fos.write(buf, 0, read)
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            val targetDir = context.getDatabasePath("vinyltune.db").parentFile ?: return@withContext false

            // Case A: Archive contains song.db (Universal Studio backup)
            val songDbFile = File(extractDir, "song.db")
            if (songDbFile.exists()) {
                GlobalLog.append(android.util.Log.INFO, "BackupEngine", "Detected universal studio backup (song.db). Importing library...")
                val db = VinyltuneDatabase.getInstance(context)

                var importedSongsCount = 0
                var importedPlaylistsCount = 0
                var importedEventsCount = 0

                // Open SQLite database in read-only mode
                val sourceDb = SQLiteDatabase.openDatabase(songDbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
                try {
                    // Pre-calculate listening events per song for accurate playCounts and stats
                    val eventStats = mutableMapOf<String, Triple<Int, Long, Long>>()
                    try {
                        val statsCursor = sourceDb.rawQuery(
                            "SELECT songId, COUNT(1) as cnt, SUM(playTime) as totalTime, MAX(timestamp) as lastPlayed FROM event GROUP BY songId",
                            null
                        )
                        val colStatSong = statsCursor.getColumnIndex("songId")
                        val colStatCnt = statsCursor.getColumnIndex("cnt")
                        val colStatTime = statsCursor.getColumnIndex("totalTime")
                        val colStatLast = statsCursor.getColumnIndex("lastPlayed")
                        while (statsCursor.moveToNext()) {
                            val sid = statsCursor.getString(colStatSong) ?: continue
                            val cnt = statsCursor.getInt(colStatCnt)
                            val t = statsCursor.getLong(colStatTime)
                            val lp = if (colStatLast != -1 && !statsCursor.isNull(colStatLast)) statsCursor.getLong(colStatLast) else 0L
                            eventStats[sid] = Triple(cnt, t, lp)
                        }
                        statsCursor.close()
                    } catch (e: Exception) {
                        GlobalLog.append(android.util.Log.WARN, "BackupEngine", "Event pre-aggregation warning: ${e.message}")
                    }

                    // Pre-fetch all song IDs associated with playlists
                    val playlistSongIds = mutableSetOf<String>()
                    try {
                        val psmCheck = sourceDb.rawQuery("SELECT DISTINCT songId FROM playlist_song_map", null)
                        val colPsmCheckSong = psmCheck.getColumnIndex("songId")
                        while (psmCheck.moveToNext()) {
                            psmCheck.getString(colPsmCheckSong)?.let { playlistSongIds.add(it) }
                        }
                        psmCheck.close()
                    } catch (e: Exception) {
                        GlobalLog.append(android.util.Log.WARN, "BackupEngine", "Playlist song IDs collection warning: ${e.message}")
                    }

                    db.withTransaction {
                        db.openHelper.writableDatabase.execSQL("PRAGMA foreign_keys = OFF;")
                        try {

                        // Import Songs with primary artist join
                        val songQuery = """
                            SELECT s.id, s.title, s.duration, s.thumbnailUrl, s.albumId, s.albumName, 
                                   COALESCE(a.name, s.albumArtist, 'Unknown Artist') as artistName, 
                                   a.id as artistId, s.liked, s.totalPlayTime, s.inLibrary, s.explicit 
                            FROM song s 
                            LEFT JOIN song_artist_map m ON s.id = m.songId AND m.position = 0 
                            LEFT JOIN artist a ON m.artistId = a.id
                        """.trimIndent()

                        val cursor = sourceDb.rawQuery(songQuery, null)
                        val songBatch = mutableListOf<SongEntity>()

                        val colId = cursor.getColumnIndex("id")
                        val colTitle = cursor.getColumnIndex("title")
                        val colDuration = cursor.getColumnIndex("duration")
                        val colThumb = cursor.getColumnIndex("thumbnailUrl")
                        val colAlbumId = cursor.getColumnIndex("albumId")
                        val colAlbumName = cursor.getColumnIndex("albumName")
                        val colArtistName = cursor.getColumnIndex("artistName")
                        val colArtistId = cursor.getColumnIndex("artistId")
                        val colLiked = cursor.getColumnIndex("liked")
                        val colTotalPlayTime = cursor.getColumnIndex("totalPlayTime")
                        val colInLibrary = cursor.getColumnIndex("inLibrary")
                        val colExplicit = cursor.getColumnIndex("explicit")

                        while (cursor.moveToNext()) {
                            val sId = cursor.getString(colId) ?: continue
                            val title = cursor.getString(colTitle) ?: "Unknown Track"
                            val durSec = cursor.getLong(colDuration)
                            val thumb = cursor.getString(colThumb)
                            val albumId = cursor.getString(colAlbumId)
                            val albumName = cursor.getString(colAlbumName)
                            val artistName = cursor.getString(colArtistName) ?: "Unknown Artist"
                            val artistId = cursor.getString(colArtistId)
                            val isLiked = cursor.getInt(colLiked) == 1
                            val totalPlayTimeDb = cursor.getLong(colTotalPlayTime)

                            val calculatedStats = eventStats[sId]
                            val playCount = calculatedStats?.first ?: if (totalPlayTimeDb > 0) 1 else 0
                            val effectivePlayTime = calculatedStats?.second ?: totalPlayTimeDb
                            val lastPlayed = calculatedStats?.third?.takeIf { it > 0L }
                            val isSongInPlaylist = playlistSongIds.contains(sId)
                            val isSongInHistory = eventStats.containsKey(sId)

                            val inLib = if (colInLibrary == -1) {
                                true
                            } else {
                                (!cursor.isNull(colInLibrary) && cursor.getLong(colInLibrary) > 0L) ||
                                isLiked ||
                                isSongInPlaylist ||
                                isSongInHistory ||
                                totalPlayTimeDb > 0L
                            }
                            val isExp = cursor.getInt(colExplicit) == 1
                            val durationMs = if (durSec > 0) durSec * 1000L else 0L

                            songBatch.add(
                                SongEntity(
                                    songId = sId,
                                    title = title,
                                    artistId = artistId,
                                    artistName = artistName,
                                    albumId = albumId,
                                    albumTitle = albumName,
                                    durationMs = durationMs,
                                    coverUrl = thumb,
                                    audioUrl = null,
                                    isLiked = isLiked,
                                    inLibrary = inLib,
                                    playCount = playCount,
                                    totalPlayTimeMs = effectivePlayTime,
                                    lastPlayedAt = lastPlayed,
                                    isExplicit = isExp
                                )
                            )

                            if (songBatch.size >= 500) {
                                db.songDao().upsertSongs(songBatch)
                                importedSongsCount += songBatch.size
                                songBatch.clear()
                            }
                        }
                        if (songBatch.isNotEmpty()) {
                            db.songDao().upsertSongs(songBatch)
                            importedSongsCount += songBatch.size
                            songBatch.clear()
                        }
                        cursor.close()

                        // Import Playlists
                        try {
                            val plCursor = sourceDb.rawQuery("SELECT id, name, thumbnailUrl, createdAt FROM playlist", null)
                            val colPlId = plCursor.getColumnIndex("id")
                            val colPlName = plCursor.getColumnIndex("name")
                            val colPlThumb = plCursor.getColumnIndex("thumbnailUrl")
                            val colPlCreated = plCursor.getColumnIndex("createdAt")
                            val plBatch = mutableListOf<PlaylistEntity>()

                            while (plCursor.moveToNext()) {
                                val plId = plCursor.getString(colPlId) ?: continue
                                val name = plCursor.getString(colPlName) ?: "Playlist"
                                val thumb = plCursor.getString(colPlThumb)
                                val created = if (colPlCreated != -1 && !plCursor.isNull(colPlCreated)) plCursor.getLong(colPlCreated) else System.currentTimeMillis()

                                plBatch.add(
                                    PlaylistEntity(
                                        playlistId = plId,
                                        name = name,
                                        coverUrl = thumb,
                                        createdAt = created
                                    )
                                )
                                if (plBatch.size >= 200) {
                                    db.playlistDao().upsertPlaylists(plBatch)
                                    importedPlaylistsCount += plBatch.size
                                    plBatch.clear()
                                }
                            }
                            if (plBatch.isNotEmpty()) {
                                db.playlistDao().upsertPlaylists(plBatch)
                                importedPlaylistsCount += plBatch.size
                                plBatch.clear()
                            }
                            plCursor.close()

                            // Import Playlist Song Maps in efficient batches
                            val psmCursor = sourceDb.rawQuery("SELECT playlistId, songId, position FROM playlist_song_map", null)
                            val colPsmPl = psmCursor.getColumnIndex("playlistId")
                            val colPsmSong = psmCursor.getColumnIndex("songId")
                            val colPsmPos = psmCursor.getColumnIndex("position")
                            val psmBatch = mutableListOf<PlaylistSongCrossRef>()

                            while (psmCursor.moveToNext()) {
                                val plId = psmCursor.getString(colPsmPl) ?: continue
                                val sId = psmCursor.getString(colPsmSong) ?: continue
                                val pos = if (colPsmPos != -1 && !psmCursor.isNull(colPsmPos)) psmCursor.getInt(colPsmPos) else 0

                                psmBatch.add(
                                    PlaylistSongCrossRef(
                                        playlistId = plId,
                                        songId = sId,
                                        position = pos
                                    )
                                )
                                if (psmBatch.size >= 500) {
                                    db.playlistDao().addSongsToPlaylist(psmBatch)
                                    psmBatch.clear()
                                }
                            }
                            if (psmBatch.isNotEmpty()) {
                                db.playlistDao().addSongsToPlaylist(psmBatch)
                                psmBatch.clear()
                            }
                            psmCursor.close()
                        } catch (e: Exception) {
                            GlobalLog.append(android.util.Log.WARN, "BackupEngine", "Playlist import warning: ${e.message}")
                        }

                        // Import Listening Events in batches
                        try {
                            val evCursor = sourceDb.rawQuery("SELECT songId, timestamp, playTime FROM event", null)
                            val colEvSong = evCursor.getColumnIndex("songId")
                            val colEvTime = evCursor.getColumnIndex("timestamp")
                            val colEvPlay = evCursor.getColumnIndex("playTime")
                            val evBatch = mutableListOf<PlaybackEventEntity>()

                            while (evCursor.moveToNext()) {
                                val sId = evCursor.getString(colEvSong) ?: continue
                                val ts = evCursor.getLong(colEvTime)
                                val pt = evCursor.getLong(colEvPlay)

                                evBatch.add(
                                    PlaybackEventEntity(
                                        songId = sId,
                                        playedAt = ts,
                                        playTimeMs = pt,
                                        completed = pt > 30000
                                    )
                                )
                                if (evBatch.size >= 500) {
                                    db.playbackEventDao().insertEvents(evBatch)
                                    importedEventsCount += evBatch.size
                                    evBatch.clear()
                                }
                            }
                            if (evBatch.isNotEmpty()) {
                                db.playbackEventDao().insertEvents(evBatch)
                                importedEventsCount += evBatch.size
                                evBatch.clear()
                            }
                            evCursor.close()
                        } catch (e: Exception) {
                            GlobalLog.append(android.util.Log.WARN, "BackupEngine", "Event import warning: ${e.message}")
                        }

                        // Post-import Database Auto-Heal: update playCount and totalPlayTimeMs
                        try {
                            db.openHelper.writableDatabase.execSQL("""
                                UPDATE songs SET 
                                    playCount = (SELECT COUNT(1) FROM playback_events WHERE playback_events.songId = songs.songId)
                                WHERE EXISTS (SELECT 1 FROM playback_events WHERE playback_events.songId = songs.songId);
                            """.trimIndent())
                        } catch (_: Exception) {}

                        } finally {
                            runCatching { db.openHelper.writableDatabase.execSQL("PRAGMA foreign_keys = ON;") }
                        }
                    }
                } finally {
                    sourceDb.close()
                }

                // Parse Settings.xml
                val settingsFile = File(extractDir, "settings.xml")
                if (settingsFile.exists()) {
                    try {
                        parseAndApplySettings(settingsFile, db)
                    } catch (e: Exception) {
                        GlobalLog.append(android.util.Log.WARN, "BackupEngine", "Settings parse warning: ${e.message}")
                    }
                }

                GlobalLog.append(
                    android.util.Log.INFO,
                    "BackupEngine",
                    "Universal backup imported successfully: $importedSongsCount songs, $importedPlaylistsCount playlists, $importedEventsCount events."
                )
                return@withContext true
            }

            // Case B: Native Vinyltune database archive
            val nativeDb = File(extractDir, "vinyltune.db")
            if (nativeDb.exists()) {
                nativeDb.copyTo(File(targetDir, "vinyltune.db"), overwrite = true)
                File(extractDir, "vinyltune.db-wal").takeIf { it.exists() }?.copyTo(File(targetDir, "vinyltune.db-wal"), overwrite = true)
                File(extractDir, "vinyltune.db-shm").takeIf { it.exists() }?.copyTo(File(targetDir, "vinyltune.db-shm"), overwrite = true)
                return@withContext true
            }

            false
        } catch (e: Exception) {
            GlobalLog.append(android.util.Log.ERROR, "BackupEngine", "Restore archive failed: ${e.message}")
            false
        } finally {
            extractDir.deleteRecursively()
        }
    }

    private suspend fun parseAndApplySettings(file: File, db: VinyltuneDatabase) {
        var innerTubeCookie: String? = null
        var accountName: String? = null
        var accountEmail: String? = null
        var visitorData: String? = null
        var dataSyncId: String? = null
        var darkModeStr: String? = null
        var pureBlack = false
        var dynamicTheme = true
        var swipeToSong = true

        val factory = XmlPullParserFactory.newInstance()
        val parser = factory.newPullParser()
        parser.setInput(FileInputStream(file), "UTF-8")

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            if (eventType == XmlPullParser.START_TAG) {
                val name = parser.getAttributeValue(null, "name")
                val value = parser.getAttributeValue(null, "value") ?: parser.nextText()
                when (name) {
                    "innerTubeCookie" -> innerTubeCookie = value
                    "accountName" -> accountName = value
                    "accountEmail" -> accountEmail = value
                    "visitorData" -> visitorData = value
                    "dataSyncId" -> dataSyncId = value
                    "darkMode" -> darkModeStr = value
                    "pureBlack" -> pureBlack = value?.toBooleanStrictOrNull() ?: false
                    "dynamicTheme" -> dynamicTheme = value?.toBooleanStrictOrNull() ?: true
                    "SwipeToSong" -> swipeToSong = value?.toBooleanStrictOrNull() ?: true
                }
            }
            eventType = parser.next()
        }

        // Save account credentials if found
        if (!innerTubeCookie.isNullOrBlank()) {
            db.youtubeAccountDao().upsertAccount(
                YouTubeAccountEntity(
                    email = accountEmail ?: "studio@vinyltune.app",
                    name = accountName ?: "Vinyltune Artist",
                    cookie = innerTubeCookie,
                    visitorData = visitorData,
                    dataSyncId = dataSyncId,
                    isActive = true,
                    lastSyncedAt = System.currentTimeMillis()
                )
            )
        }

        // Apply appearance settings to ThemeRepository
        val themeMode = when {
            pureBlack -> ThemeMode.OLED_BLACK
            darkModeStr == "OFF" -> ThemeMode.LIGHT
            darkModeStr == "ON" -> ThemeMode.DARK
            else -> ThemeMode.DARK
        }

        val currentApp = ThemeRepository.loadAppearance(context)
        val updatedApp = currentApp.copy(
            themeMode = themeMode,
            dynamicAlbumColorsEnabled = dynamicTheme,
            swipeToSkipEnabled = swipeToSong
        )
        ThemeRepository.saveAppearance(context, updatedApp)
    }
}
