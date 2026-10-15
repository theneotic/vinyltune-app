package com.theneotic.vinylogue

import android.content.Context
import android.content.Intent
import android.os.Build
import com.getcapacitor.JSArray
import com.getcapacitor.JSObject
import com.getcapacitor.Plugin
import com.getcapacitor.PluginCall
import com.getcapacitor.PluginMethod
import com.getcapacitor.annotation.CapacitorPlugin
import com.theneotic.vinylogue.core.database.VinylogueDatabase
import com.theneotic.vinylogue.core.database.entity.PlaybackEventEntity
import com.theneotic.vinylogue.core.database.entity.SongEntity
import com.theneotic.vinylogue.core.logcat.GlobalLog
import com.theneotic.vinylogue.core.logcat.LogcatRepository
import com.theneotic.vinylogue.data.local.backup.BackupEngine
import com.theneotic.vinylogue.data.local.privacy.IncognitoController
import com.theneotic.vinylogue.service.VinyloguePlaybackService
import com.theneotic.vinylogue.data.remote.scrobbler.OfflineScrobbleManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.theneotic.vinylogue.data.remote.auth.GoogleAuthManager
import com.theneotic.vinylogue.data.remote.auth.SpotifyAuthManager
import com.theneotic.vinylogue.data.remote.lyrics.SyncedLyricsManager
import org.json.JSONObject
import org.json.JSONArray
import java.io.File

@CapacitorPlugin(name = "VinylogueNative")
class VinylogueNativePlugin : Plugin() {

    private val pluginScope = CoroutineScope(Dispatchers.Main)
    private lateinit var database: VinylogueDatabase
    private lateinit var logcatRepo: LogcatRepository
    private lateinit var backupEngine: BackupEngine
    private lateinit var scrobbleManager: OfflineScrobbleManager
    private lateinit var googleAuthManager: GoogleAuthManager
    private lateinit var spotifyAuthManager: SpotifyAuthManager
    private lateinit var lyricsManager: SyncedLyricsManager

    override fun load() {
        super.load()
        database = VinylogueDatabase.getInstance(context)
        logcatRepo = LogcatRepository(context)
        backupEngine = BackupEngine(context)
        scrobbleManager = OfflineScrobbleManager(database.songDao(), database.scrobbleDao())
        googleAuthManager = GoogleAuthManager(context)
        spotifyAuthManager = SpotifyAuthManager(context)
        lyricsManager = SyncedLyricsManager(context)
        GlobalLog.append(android.util.Log.INFO, "VinylogueNative", "Vinylogue native bridge plugin loaded with Google, Spotify & AudioFX engines.")
    }

    private fun ensurePlaybackServiceStarted() {
        val ctx = context
        if (VinyloguePlaybackService.instance == null) {
            val intent = Intent(ctx, VinyloguePlaybackService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ctx.startForegroundService(intent)
            } else {
                ctx.startService(intent)
            }
        }
    }

    @PluginMethod
    fun playTrack(call: PluginCall) {
        val url = call.getString("url")
        if (url.isNullOrBlank()) {
            call.reject("Audio URL is required")
            return
        }
        val title = call.getString("title", "Unknown Track") ?: "Unknown Track"
        val artist = call.getString("artist", "Unknown Artist") ?: "Unknown Artist"

        ensurePlaybackServiceStarted()

        pluginScope.launch {
            // Wait slightly for service instance if starting up
            var attempts = 0
            while (VinyloguePlaybackService.instance == null && attempts < 10) {
                kotlinx.coroutines.delay(50)
                attempts++
            }
            val service = VinyloguePlaybackService.instance
            if (service != null) {
                service.playStream(url, title, artist)
                GlobalLog.append(android.util.Log.INFO, "Playback", "Started playing: $title by $artist")
                val ret = JSObject().apply {
                    put("status", "playing")
                    put("title", title)
                    put("artist", artist)
                }
                call.resolve(ret)
            } else {
                call.reject("Playback service unavailable")
            }
        }
    }

    @PluginMethod
    fun pauseTrack(call: PluginCall) {
        VinyloguePlaybackService.instance?.pause()
        call.resolve(JSObject().apply { put("status", "paused") })
    }

    @PluginMethod
    fun resumeTrack(call: PluginCall) {
        VinyloguePlaybackService.instance?.resume()
        call.resolve(JSObject().apply { put("status", "resumed") })
    }

    @PluginMethod
    fun seekTrack(call: PluginCall) {
        val pos = call.getLong("positionMs") ?: 0L
        VinyloguePlaybackService.instance?.seekTo(pos)
        call.resolve(JSObject().apply { put("positionMs", pos) })
    }

    @PluginMethod
    fun getPlaybackState(call: PluginCall) {
        val service = VinyloguePlaybackService.instance
        val ret = JSObject().apply {
            put("isPlaying", service?.isPlaying() ?: false)
            put("currentPositionMs", service?.getCurrentPosition() ?: 0L)
            put("durationMs", service?.getDuration() ?: 0L)
        }
        call.resolve(ret)
    }

    @PluginMethod
    fun setVintageEqualizer(call: PluginCall) {
        val enabled = call.getBoolean("enabled", true) ?: true
        VinyloguePlaybackService.instance?.setVintageEqualizer(enabled)
        GlobalLog.append(android.util.Log.INFO, "AudioFX", "Vintage vinyl tube equalizer set to: $enabled")
        call.resolve(JSObject().apply { put("enabled", enabled) })
    }

    @PluginMethod
    fun saveSong(call: PluginCall) {
        val songId = call.getString("songId")
        val title = call.getString("title")
        if (songId.isNullOrBlank() || title.isNullOrBlank()) {
            call.reject("songId and title are required")
            return
        }

        val song = SongEntity(
            songId = songId,
            title = title,
            artistId = call.getString("artistId"),
            artistName = call.getString("artistName", "Unknown Artist") ?: "Unknown Artist",
            albumId = call.getString("albumId"),
            albumTitle = call.getString("albumTitle"),
            durationMs = call.getLong("durationMs") ?: 0L,
            coverUrl = call.getString("coverUrl"),
            audioUrl = call.getString("audioUrl"),
            isLiked = call.getBoolean("isLiked", false) ?: false,
            inLibrary = call.getBoolean("inLibrary", true) ?: true,
            playCount = call.getInt("playCount", 0) ?: 0,
            totalPlayTimeMs = call.getLong("totalPlayTimeMs", 0L) ?: 0L,
            lastPlayedAt = call.getLong("lastPlayedAt")
        )

        pluginScope.launch(Dispatchers.IO) {
            try {
                database.songDao().upsertSong(song)
                withContext(Dispatchers.Main) {
                    call.resolve(JSObject().apply { put("success", true) })
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    call.reject("Failed to save song: ${e.message}")
                }
            }
        }
    }

    @PluginMethod
    fun getLibrarySongs(call: PluginCall) {
        pluginScope.launch(Dispatchers.IO) {
            try {
                val songs = database.songDao().getLibrarySongs()
                val array = JSArray()
                for (s in songs) {
                    val obj = JSObject().apply {
                        put("songId", s.songId)
                        put("title", s.title)
                        put("artistName", s.artistName)
                        put("albumTitle", s.albumTitle)
                        put("durationMs", s.durationMs)
                        put("coverUrl", s.coverUrl)
                        put("isLiked", s.isLiked)
                        put("playCount", s.playCount)
                        put("lastPlayedAt", s.lastPlayedAt)
                    }
                    array.put(obj)
                }
                val ret = JSObject().apply { put("songs", array) }
                withContext(Dispatchers.Main) {
                    call.resolve(ret)
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    call.reject("Failed to fetch library songs: ${e.message}")
                }
            }
        }
    }

    @PluginMethod
    fun recordPlayEvent(call: PluginCall) {
        if (!IncognitoController.shouldRecordHistory()) {
            call.resolve(JSObject().apply { put("recorded", false); put("reason", "incognito") })
            return
        }

        val songId = call.getString("songId")
        if (songId.isNullOrBlank()) {
            call.reject("songId is required")
            return
        }

        val playMs = call.getLong("playMs") ?: 0L
        val completed = call.getBoolean("completed", false) ?: false
        val now = System.currentTimeMillis()

        pluginScope.launch(Dispatchers.IO) {
            try {
                database.songDao().recordPlayEvent(songId, playMs, now)
                database.playbackEventDao().insertEvent(
                    PlaybackEventEntity(
                        songId = songId,
                        playedAt = now,
                        playTimeMs = playMs,
                        completed = completed
                    )
                )
                withContext(Dispatchers.Main) {
                    call.resolve(JSObject().apply { put("recorded", true) })
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    call.reject("Failed to record play event: ${e.message}")
                }
            }
        }
    }

    @PluginMethod
    fun toggleLiked(call: PluginCall) {
        val songId = call.getString("songId")
        if (songId.isNullOrBlank()) {
            call.reject("songId is required")
            return
        }
        val isLiked = call.getBoolean("isLiked", false) ?: false

        pluginScope.launch(Dispatchers.IO) {
            try {
                database.songDao().updateLikedStatus(songId, isLiked)
                withContext(Dispatchers.Main) {
                    call.resolve(JSObject().apply { put("isLiked", isLiked) })
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    call.reject("Failed to update liked status: ${e.message}")
                }
            }
        }
    }

    @PluginMethod
    fun getLogs(call: PluginCall) {
        val logs = GlobalLog.logs.value
        val array = JSArray()
        for (entry in logs) {
            val obj = JSObject().apply {
                put("time", entry.time)
                put("level", entry.level)
                put("tag", entry.tag)
                put("message", entry.message)
                put("formatted", GlobalLog.format(entry))
            }
            array.put(obj)
        }
        val ret = JSObject().apply { put("logs", array) }
        call.resolve(ret)
    }

    @PluginMethod
    fun clearLogs(call: PluginCall) {
        GlobalLog.clear()
        call.resolve(JSObject().apply { put("success", true) })
    }

    @PluginMethod
    fun exportLogs(call: PluginCall) {
        pluginScope.launch(Dispatchers.IO) {
            try {
                val fullLog = GlobalLog.logs.value.joinToString("\n") { GlobalLog.format(it) }
                val uri = logcatRepo.exportLogs(fullLog)
                withContext(Dispatchers.Main) {
                    call.resolve(JSObject().apply {
                        put("uri", uri.toString())
                        put("success", true)
                    })
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    call.reject("Failed to export logs: ${e.message}")
                }
            }
        }
    }

    @PluginMethod
    fun logMessage(call: PluginCall) {
        val level = call.getInt("level", android.util.Log.INFO) ?: android.util.Log.INFO
        val tag = call.getString("tag", "WebClient") ?: "WebClient"
        val message = call.getString("message", "") ?: ""
        GlobalLog.append(level, tag, message)
        call.resolve()
    }

    @PluginMethod
    fun isIncognito(call: PluginCall) {
        val ret = JSObject().apply {
            put("isIncognito", IncognitoController.isIncognito.value)
        }
        call.resolve(ret)
    }

    @PluginMethod
    fun toggleIncognito(call: PluginCall) {
        IncognitoController.toggleIncognito()
        val ret = JSObject().apply {
            put("isIncognito", IncognitoController.isIncognito.value)
        }
        GlobalLog.append(android.util.Log.INFO, "Privacy", "Incognito mode toggled to: ${IncognitoController.isIncognito.value}")
        call.resolve(ret)
    }

    @PluginMethod
    fun createBackup(call: PluginCall) {
        pluginScope.launch(Dispatchers.IO) {
            try {
                val backupFile = File(context.cacheDir, "vinylogue-backup-${System.currentTimeMillis()}.zip")
                backupEngine.createBackupZip(backupFile)
                withContext(Dispatchers.Main) {
                    call.resolve(JSObject().apply {
                        put("success", true)
                        put("filePath", backupFile.absolutePath)
                    })
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    call.reject("Backup creation failed: ${e.message}")
                }
            }
        }
    }

    @PluginMethod
    fun restoreBackup(call: PluginCall) {
        val path = call.getString("filePath")
        if (path.isNullOrBlank()) {
            call.reject("filePath is required")
            return
        }
        pluginScope.launch(Dispatchers.IO) {
            try {
                val zipFile = File(path)
                val success = backupEngine.restoreFromArchive(zipFile)
                withContext(Dispatchers.Main) {
                    call.resolve(JSObject().apply { put("success", success) })
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    call.reject("Restore failed: ${e.message}")
                }
            }
        }
    }

    @PluginMethod
    fun onPlaybackProgress(call: PluginCall) {
        val songId = call.getString("songId") ?: return call.resolve()
        val title = call.getString("title", "") ?: ""
        val artist = call.getString("artist", "") ?: ""
        val durationMs = call.getLong("durationMs") ?: 0L
        val currentPlayMs = call.getLong("currentPlayMs") ?: 0L

        pluginScope.launch {
            scrobbleManager.onTrackPlaybackProgress(songId, title, artist, durationMs, currentPlayMs)
            call.resolve()
        }
    }

    @PluginMethod
    fun getPendingScrobbles(call: PluginCall) {
        pluginScope.launch {
            val scrobbles = scrobbleManager.getPendingScrobbles()
            val array = JSArray()
            for (s in scrobbles) {
                val obj = JSObject().apply {
                    put("songId", s.songId)
                    put("trackTitle", s.trackTitle)
                    put("artistName", s.artistName)
                    put("timestamp", s.timestamp)
                    put("durationSec", s.durationSec)
                }
                array.put(obj)
            }
            call.resolve(JSObject().apply { put("scrobbles", array) })
        }
    }

    // ══════════════════════════════════════════════════════════════
    // Google & YouTube Music Authentication
    // ══════════════════════════════════════════════════════════════
    @PluginMethod
    fun launchGoogleLogin(call: PluginCall) {
        val act = activity
        if (act == null) {
            call.reject("Activity context not available")
            return
        }
        googleAuthManager.launchLoginDialog(act) { success, accountJson ->
            val ret = JSObject()
            val keys = accountJson.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                ret.put(k, accountJson.get(k))
            }
            ret.put("success", success)
            call.resolve(ret)
        }
    }

    @PluginMethod
    fun getGoogleAccount(call: PluginCall) {
        val accountJson = googleAuthManager.getAccountInfo()
        val ret = JSObject()
        val keys = accountJson.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            ret.put(k, accountJson.get(k))
        }
        call.resolve(ret)
    }

    @PluginMethod
    fun logoutGoogle(call: PluginCall) {
        googleAuthManager.logout()
        call.resolve(JSObject().apply { put("success", true) })
    }

    // ══════════════════════════════════════════════════════════════
    // Spotify Authentication & Library Integration
    // ══════════════════════════════════════════════════════════════
    @PluginMethod
    fun launchSpotifyLogin(call: PluginCall) {
        val act = activity
        if (act == null) {
            call.reject("Activity context not available")
            return
        }
        spotifyAuthManager.launchLoginDialog(act) { success, accountJson ->
            val ret = JSObject()
            val keys = accountJson.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = accountJson.get(k)
                if (v is JSONArray) {
                    val arr = JSArray()
                    for (i in 0 until v.length()) {
                        val item = v.getJSONObject(i)
                        val itemObj = JSObject()
                        val itemKeys = item.keys()
                        while (itemKeys.hasNext()) {
                            val ik = itemKeys.next()
                            itemObj.put(ik, item.get(ik))
                        }
                        arr.put(itemObj)
                    }
                    ret.put(k, arr)
                } else {
                    ret.put(k, v)
                }
            }
            ret.put("success", success)
            call.resolve(ret)
        }
    }

    @PluginMethod
    fun getSpotifyAccount(call: PluginCall) {
        val accountJson = spotifyAuthManager.getAccountInfo()
        val ret = JSObject()
        val keys = accountJson.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = accountJson.get(k)
            if (v is JSONArray) {
                val arr = JSArray()
                for (i in 0 until v.length()) {
                    val item = v.getJSONObject(i)
                    val itemObj = JSObject()
                    val itemKeys = item.keys()
                    while (itemKeys.hasNext()) {
                        val ik = itemKeys.next()
                        itemObj.put(ik, item.get(ik))
                    }
                    arr.put(itemObj)
                }
                ret.put(k, arr)
            } else {
                ret.put(k, v)
            }
        }
        call.resolve(ret)
    }

    @PluginMethod
    fun getSpotifyPlaylists(call: PluginCall) {
        pluginScope.launch {
            try {
                val playlists = spotifyAuthManager.fetchSpotifyPlaylists()
                val arr = JSArray()
                for (i in 0 until playlists.length()) {
                    val p = playlists.getJSONObject(i)
                    val obj = JSObject()
                    val keys = p.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        obj.put(k, p.get(k))
                    }
                    arr.put(obj)
                }
                call.resolve(JSObject().apply { put("playlists", arr) })
            } catch (e: Exception) {
                call.reject("Failed to fetch Spotify playlists: ${e.message}")
            }
        }
    }

    @PluginMethod
    fun importSpotifyPlaylist(call: PluginCall) {
        val playlistId = call.getString("playlistId")
        if (playlistId.isNullOrBlank()) {
            call.reject("playlistId is required")
            return
        }
        pluginScope.launch {
            try {
                val tracks = spotifyAuthManager.getPlaylistTracks(playlistId)
                val arr = JSArray()
                for (i in 0 until tracks.length()) {
                    val t = tracks.getJSONObject(i)
                    val obj = JSObject()
                    val keys = t.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        obj.put(k, t.get(k))
                    }
                    arr.put(obj)
                }
                call.resolve(JSObject().apply {
                    put("playlistId", playlistId)
                    put("tracksCount", tracks.length())
                    put("tracks", arr)
                })
            } catch (e: Exception) {
                call.reject("Failed to import Spotify playlist: ${e.message}")
            }
        }
    }

    @PluginMethod
    fun logoutSpotify(call: PluginCall) {
        spotifyAuthManager.logout()
        call.resolve(JSObject().apply { put("success", true) })
    }

    // ══════════════════════════════════════════════════════════════
    // Synced LRC Lyrics & Audio Enhancements
    // ══════════════════════════════════════════════════════════════
    @PluginMethod
    fun getSyncedLyrics(call: PluginCall) {
        val title = call.getString("title") ?: ""
        val artist = call.getString("artist") ?: ""
        val durationSec = call.getInt("durationSec", 0) ?: 0

        pluginScope.launch {
            try {
                val lyricsJson = lyricsManager.getLyrics(title, artist, durationSec)
                val ret = JSObject()
                ret.put("hasSynced", lyricsJson.optBoolean("hasSynced", false))
                ret.put("plain", lyricsJson.optString("plain", ""))
                ret.put("trackName", lyricsJson.optString("trackName", title))
                ret.put("artistName", lyricsJson.optString("artistName", artist))

                val linesJson = lyricsJson.optJSONArray("lines") ?: JSONArray()
                val linesArr = JSArray()
                for (i in 0 until linesJson.length()) {
                    val line = linesJson.getJSONObject(i)
                    linesArr.put(JSObject().apply {
                        put("timeMs", line.optLong("timeMs", 0L))
                        put("text", line.optString("text", ""))
                    })
                }
                ret.put("lines", linesArr)
                call.resolve(ret)
            } catch (e: Exception) {
                call.reject("Failed to fetch lyrics: ${e.message}")
            }
        }
    }

    @PluginMethod
    fun setEqualizerPreset(call: PluginCall) {
        val preset = call.getString("preset", "vintage_vinyl") ?: "vintage_vinyl"
        VinyloguePlaybackService.instance?.setEqualizerPreset(preset)
        GlobalLog.append(android.util.Log.INFO, "AudioFX", "Active equalizer preset: $preset")
        call.resolve(JSObject().apply { put("preset", preset) })
    }

    @PluginMethod
    fun setPlaybackSpeed(call: PluginCall) {
        val speed = call.getDouble("speed", 1.0)?.toFloat() ?: 1.0f
        VinyloguePlaybackService.instance?.setPlaybackSpeed(speed)
        call.resolve(JSObject().apply { put("speed", speed.toDouble()) })
    }
}
