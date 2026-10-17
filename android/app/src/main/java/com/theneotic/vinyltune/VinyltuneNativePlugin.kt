package com.theneotic.vinyltune

import android.content.Context
import android.content.Intent
import android.os.Build
import com.getcapacitor.JSArray
import com.getcapacitor.JSObject
import com.getcapacitor.Plugin
import com.getcapacitor.PluginCall
import com.getcapacitor.PluginMethod
import com.getcapacitor.annotation.CapacitorPlugin
import com.theneotic.vinyltune.core.database.VinyltuneDatabase
import com.theneotic.vinyltune.core.database.entity.PlaybackEventEntity
import com.theneotic.vinyltune.core.database.entity.SongEntity
import com.theneotic.vinyltune.core.logcat.GlobalLog
import com.theneotic.vinyltune.core.logcat.LogcatRepository
import com.theneotic.vinyltune.data.local.backup.BackupEngine
import com.theneotic.vinyltune.data.local.privacy.IncognitoController
import com.theneotic.vinyltune.service.VinyltunePlaybackService
import com.theneotic.vinyltune.data.remote.scrobbler.OfflineScrobbleManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.theneotic.vinyltune.data.remote.auth.GoogleAuthManager
import com.theneotic.vinyltune.data.remote.auth.SpotifyAuthManager
import com.theneotic.vinyltune.data.remote.lyrics.SyncedLyricsManager
import org.json.JSONObject
import org.json.JSONArray
import java.io.File

@CapacitorPlugin(name = "VinyltuneNative")
class VinyltuneNativePlugin : Plugin() {

    private val pluginScope = CoroutineScope(Dispatchers.Main)
    private lateinit var database: VinyltuneDatabase
    private lateinit var logcatRepo: LogcatRepository
    private lateinit var backupEngine: BackupEngine
    private lateinit var scrobbleManager: OfflineScrobbleManager
    private lateinit var googleAuthManager: GoogleAuthManager
    private lateinit var spotifyAuthManager: SpotifyAuthManager
    private lateinit var lyricsManager: SyncedLyricsManager
    private lateinit var downloadManager: com.theneotic.vinyltune.core.download.VinyltuneDownloadManager
    private lateinit var youtubeSyncManager: com.theneotic.vinyltune.data.remote.auth.YouTubeSyncManager
    private lateinit var recognitionEngine: com.theneotic.vinyltune.core.recognition.AcousticMusicRecognitionEngine

    override fun load() {
        super.load()
        database = VinyltuneDatabase.getInstance(context)
        logcatRepo = LogcatRepository(context)
        backupEngine = BackupEngine(context)
        scrobbleManager = OfflineScrobbleManager(database.songDao(), database.scrobbleDao(), context)
        googleAuthManager = GoogleAuthManager(context)
        spotifyAuthManager = SpotifyAuthManager(context)
        lyricsManager = SyncedLyricsManager(context)
        downloadManager = com.theneotic.vinyltune.core.download.VinyltuneDownloadManager(context, database)
        youtubeSyncManager = com.theneotic.vinyltune.data.remote.auth.YouTubeSyncManager(context, database)
        recognitionEngine = com.theneotic.vinyltune.core.recognition.AcousticMusicRecognitionEngine(context, database)
        GlobalLog.append(android.util.Log.INFO, "VinyltuneNative", "Vinyltune native bridge plugin loaded with YouTube Music, Offline Downloads & Acoustic Recognition.")
    }


    private fun ensurePlaybackServiceStarted() {
        val ctx = context
        if (VinyltunePlaybackService.instance == null) {
            val intent = Intent(ctx, VinyltunePlaybackService::class.java)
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
        val coverUrl = call.getString("coverUrl")
        val songId = call.getString("songId") ?: ""

        ensurePlaybackServiceStarted()

        pluginScope.launch {
            // Check for offline cached file
            val offlinePath = if (songId.isNotBlank()) {
                downloadManager.getOfflineTrackPath(songId)
            } else null

            var attempts = 0
            while (VinyltunePlaybackService.instance == null && attempts < 10) {
                kotlinx.coroutines.delay(50)
                attempts++
            }
            val service = VinyltunePlaybackService.instance
            if (service != null) {
                service.playStream(url, title, artist, coverUrl, offlinePath)
                GlobalLog.append(android.util.Log.INFO, "Playback", "Started playing: $title by $artist (Offline: ${offlinePath != null})")
                val ret = JSObject().apply {
                    put("status", "playing")
                    put("title", title)
                    put("artist", artist)
                    put("isOffline", offlinePath != null)
                }
                call.resolve(ret)
            } else {
                call.reject("Playback service unavailable")
            }
        }
    }


    @PluginMethod
    fun pauseTrack(call: PluginCall) {
        VinyltunePlaybackService.instance?.pause()
        call.resolve(JSObject().apply { put("status", "paused") })
    }

    @PluginMethod
    fun resumeTrack(call: PluginCall) {
        VinyltunePlaybackService.instance?.resume()
        call.resolve(JSObject().apply { put("status", "resumed") })
    }

    @PluginMethod
    fun seekTrack(call: PluginCall) {
        val pos = call.getLong("positionMs") ?: 0L
        VinyltunePlaybackService.instance?.seekTo(pos)
        call.resolve(JSObject().apply { put("positionMs", pos) })
    }

    @PluginMethod
    fun getPlaybackState(call: PluginCall) {
        val service = VinyltunePlaybackService.instance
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
        VinyltunePlaybackService.instance?.setVintageEqualizer(enabled)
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
                val backupFile = File(context.cacheDir, "vinyltune-backup-${System.currentTimeMillis()}.zip")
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

    @PluginMethod
    fun flushPendingScrobbles(call: PluginCall) {
        pluginScope.launch {
            val count = scrobbleManager.flushPendingScrobbles()
            call.resolve(JSObject().apply { put("flushedCount", count) })
        }
    }

    @PluginMethod
    fun getLastFmStatus(call: PluginCall) {
        val lastFm = com.theneotic.vinyltune.data.remote.scrobbler.LastFmManager(context)
        val ret = JSObject().apply {
            put("connected", lastFm.isConnected())
            put("username", lastFm.username)
            put("scrobbleEnabled", lastFm.isScrobbleEnabled)
            put("nowPlayingEnabled", lastFm.isNowPlayingEnabled)
        }
        call.resolve(ret)
    }

    @PluginMethod
    fun getListenBrainzStatus(call: PluginCall) {
        val lb = com.theneotic.vinyltune.data.remote.scrobbler.ListenBrainzManager(context)
        val ret = JSObject().apply {
            put("connected", lb.isConnected())
            put("username", lb.username)
            put("scrobbleEnabled", lb.isScrobbleEnabled)
            put("nowPlayingEnabled", lb.isNowPlayingEnabled)
        }
        call.resolve(ret)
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
        VinyltunePlaybackService.instance?.setEqualizerPreset(preset)
        GlobalLog.append(android.util.Log.INFO, "AudioFX", "Active equalizer preset: $preset")
        call.resolve(JSObject().apply { put("preset", preset) })
    }

    @PluginMethod
    fun setPlaybackSpeed(call: PluginCall) {
        val speed = call.getDouble("speed", 1.0)?.toFloat() ?: 1.0f
        VinyltunePlaybackService.instance?.setPlaybackSpeed(speed)
        call.resolve(JSObject().apply { put("speed", speed.toDouble()) })
    }

    // ══════════════════════════════════════════════════════════════
    // YouTube Music Authentication & Sync Engine
    // ══════════════════════════════════════════════════════════════
    @PluginMethod
    fun loginYouTubeMusic(call: PluginCall) {
        val activity = activity ?: run {
            call.reject("Activity context unavailable")
            return
        }
        googleAuthManager.launchLoginDialog(activity) { success, info ->
            val ret = JSObject()
            ret.put("success", success)
            ret.put("userName", info.optString("userName", ""))
            ret.put("userEmail", info.optString("userEmail", ""))
            ret.put("userAvatar", info.optString("userAvatar", ""))
            ret.put("visitorData", googleAuthManager.getVisitorData() ?: "")
            ret.put("dataSyncId", googleAuthManager.getDataSyncId() ?: "")
            call.resolve(ret)
        }
    }

    @PluginMethod
    fun getYouTubeAccount(call: PluginCall) {
        pluginScope.launch {
            val account = database.youtubeAccountDao().getActiveAccount()
            val info = googleAuthManager.getAccountInfo()
            val ret = JSObject().apply {
                put("isLoggedIn", info.optBoolean("isLoggedIn") || account != null)
                put("name", account?.name ?: info.optString("userName", "Guest Listener"))
                put("email", account?.email ?: info.optString("userEmail", ""))
                put("channelHandle", account?.channelHandle ?: "")
                put("avatarUrl", account?.avatarUrl ?: info.optString("userAvatar", ""))
                put("lastSyncedAt", account?.lastSyncedAt ?: 0L)
            }
            call.resolve(ret)
        }
    }

    @PluginMethod
    fun logoutYouTubeMusic(call: PluginCall) {
        pluginScope.launch {
            googleAuthManager.logout()
            database.youtubeAccountDao().clearAccounts()
            call.resolve(JSObject().apply { put("success", true) })
        }
    }

    @PluginMethod
    fun syncYouTubeLibrary(call: PluginCall) {
        val cookies = call.getString("cookies", googleAuthManager.getCookies() ?: "") ?: (googleAuthManager.getCookies() ?: "")
        val visitorData = call.getString("visitorData", googleAuthManager.getVisitorData())
        val dataSyncId = call.getString("dataSyncId", googleAuthManager.getDataSyncId())

        if (cookies.isBlank()) {
            call.reject("Login session required to sync YouTube library")
            return
        }

        pluginScope.launch {
            val result = youtubeSyncManager.syncLibrary(cookies, visitorData, dataSyncId)
            result.onSuccess { summary ->
                val ret = JSObject().apply {
                    put("success", true)
                    put("accountName", summary.accountName)
                    put("accountEmail", summary.accountEmail)
                    put("likedSongsSynced", summary.likedSongsSynced)
                    put("playlistsSynced", summary.playlistsSynced)
                }
                call.resolve(ret)
            }.onFailure { err ->
                call.reject("Sync failed: ${err.message}")
            }
        }
    }

    // ══════════════════════════════════════════════════════════════
    // Offline Music Download Engine
    // ══════════════════════════════════════════════════════════════
    @PluginMethod
    fun startDownload(call: PluginCall) {
        val songId = call.getString("songId")
        val audioUrl = call.getString("audioUrl")
        val title = call.getString("title", "Unknown Track") ?: "Unknown Track"
        val artist = call.getString("artist", "Unknown Artist") ?: "Unknown Artist"
        val album = call.getString("album")
        val coverUrl = call.getString("coverUrl")

        if (songId.isNullOrBlank() || audioUrl.isNullOrBlank()) {
            call.reject("songId and audioUrl are required")
            return
        }

        downloadManager.startDownload(songId, audioUrl, title, artist, album, coverUrl)
        call.resolve(JSObject().apply {
            put("status", "DOWNLOADING")
            put("songId", songId)
        })
    }

    @PluginMethod
    fun pauseDownload(call: PluginCall) {
        val songId = call.getString("songId") ?: return call.reject("songId required")
        downloadManager.pauseDownload(songId)
        call.resolve(JSObject().apply { put("status", "PAUSED") })
    }

    @PluginMethod
    fun removeDownload(call: PluginCall) {
        val songId = call.getString("songId") ?: return call.reject("songId required")
        downloadManager.removeDownload(songId)
        call.resolve(JSObject().apply { put("status", "REMOVED") })
    }

    @PluginMethod
    fun getDownloads(call: PluginCall) {
        pluginScope.launch {
            val downloads = downloadManager.getDownloads()
            val arr = JSArray()
            for (d in downloads) {
                arr.put(JSObject().apply {
                    put("songId", d.songId)
                    put("title", d.title)
                    put("artistName", d.artistName)
                    put("albumTitle", d.albumTitle ?: "")
                    put("coverUrl", d.coverUrl ?: "")
                    put("audioUrl", d.audioUrl)
                    put("localFilePath", d.localFilePath ?: "")
                    put("status", d.status)
                    put("progress", d.progress.toDouble())
                    put("downloadedBytes", d.downloadedBytes)
                    put("totalBytes", d.totalBytes)
                    put("downloadedAt", d.downloadedAt)
                })
            }
            call.resolve(JSObject().apply { put("downloads", arr) })
        }
    }

    @PluginMethod
    fun getStorageUsage(call: PluginCall) {
        pluginScope.launch {
            val usage = downloadManager.getStorageUsage()
            val ret = JSObject().apply {
                put("totalBytes", usage.totalBytes)
                put("totalMb", (usage.totalBytes / (1024.0 * 1024.0)))
                put("totalTracks", usage.totalTracks)
                put("directoryPath", usage.directoryPath)
            }
            call.resolve(ret)
        }
    }

    @PluginMethod
    fun clearDownloads(call: PluginCall) {
        pluginScope.launch {
            downloadManager.clearAllDownloads()
            call.resolve(JSObject().apply { put("success", true) })
        }
    }

    // ══════════════════════════════════════════════════════════════
    // Acoustic Music Recognition (Microphone Fingerprinting)
    // ══════════════════════════════════════════════════════════════
    @PluginMethod
    fun startMusicRecognition(call: PluginCall) {
        recognitionEngine.startListening { result ->
            if (result != null) {
                val ret = JSObject().apply {
                    put("matched", true)
                    put("title", result.title)
                    put("artist", result.artist)
                    put("album", result.album ?: "")
                    put("coverUrl", result.coverUrl ?: "")
                    put("confidence", result.confidence.toDouble())
                }
                call.resolve(ret)
            } else {
                call.resolve(JSObject().apply { put("matched", false) })
            }
        }
    }

    @PluginMethod
    fun stopMusicRecognition(call: PluginCall) {
        recognitionEngine.stopListening()
        call.resolve(JSObject().apply { put("stopped", true) })
    }

    @PluginMethod
    fun getRecentRecognitions(call: PluginCall) {
        pluginScope.launch {
            val limit = call.getInt("limit", 20) ?: 20
            val list = database.musicRecognitionDao().getRecentRecognitions(limit)
            val arr = JSArray()
            for (r in list) {
                arr.put(JSObject().apply {
                    put("id", r.id)
                    put("title", r.trackTitle)
                    put("artist", r.artistName)
                    put("album", r.albumTitle ?: "")
                    put("coverUrl", r.coverUrl ?: "")
                    put("recognizedAt", r.recognizedAt)
                    put("confidence", r.confidence.toDouble())
                })
            }
            call.resolve(JSObject().apply { put("recognitions", arr) })
        }
    }

    // ══════════════════════════════════════════════════════════════
    // Listening Stats & Analytics
    // ══════════════════════════════════════════════════════════════
    @PluginMethod
    fun getListeningStats(call: PluginCall) {
        pluginScope.launch {
            val totalPlayTimeMs = database.statsDao().getTotalPlayTimeMs() ?: 0L
            val totalPlaybackCount = database.statsDao().getTotalPlaybackCount()
            val topSongs = database.statsDao().getTopPlayedSongs(10)
            val topArtists = database.statsDao().getTopArtists(5)

            val songsArr = JSArray()
            for (s in topSongs) {
                songsArr.put(JSObject().apply {
                    put("songId", s.songId)
                    put("title", s.title)
                    put("artist", s.artistName)
                    put("coverUrl", s.coverUrl ?: "")
                    put("playCount", s.playCount)
                    put("totalPlayTimeMs", s.totalPlayTimeMs)
                })
            }

            val artistsArr = JSArray()
            for (a in topArtists) {
                artistsArr.put(JSObject().apply {
                    put("artistName", a.artistName)
                    put("totalPlays", a.totalPlays)
                    put("totalTimeMs", a.totalTime)
                })
            }

            val ret = JSObject().apply {
                put("totalPlayTimeMs", totalPlayTimeMs)
                put("totalHours", (totalPlayTimeMs / (1000.0 * 60 * 60)))
                put("totalPlaybacks", totalPlaybackCount)
                put("topSongs", songsArr)
                put("topArtists", artistsArr)
            }
            call.resolve(ret)
        }
    }

    // ══════════════════════════════════════════════════════════════
    // Appearance & Customization Studio
    // ══════════════════════════════════════════════════════════════
    @PluginMethod
    fun getAppearanceSettings(call: PluginCall) {
        pluginScope.launch {
            val config = database.appearanceConfigDao().getConfig()
                ?: com.theneotic.vinyltune.core.database.entity.AppearanceConfigEntity()
            val ret = JSObject().apply {
                put("dynamicThemeEnabled", config.dynamicThemeEnabled)
                put("amoledPureBlack", config.amoledPureBlack)
                put("accentColor", config.accentColor)
                put("playerBackdropMode", config.playerBackdropMode)
                put("layoutDensity", config.layoutDensity)
            }
            call.resolve(ret)
        }
    }

    @PluginMethod
    fun saveAppearanceSettings(call: PluginCall) {
        val dynamicTheme = call.getBoolean("dynamicThemeEnabled", true) ?: true
        val amoled = call.getBoolean("amoledPureBlack", true) ?: true
        val accent = call.getString("accentColor", "#D4AF37") ?: "#D4AF37"
        val backdrop = call.getString("playerBackdropMode", "atmospheric_blur") ?: "atmospheric_blur"
        val density = call.getString("layoutDensity", "expressive") ?: "expressive"

        pluginScope.launch {
            database.appearanceConfigDao().saveConfig(
                com.theneotic.vinyltune.core.database.entity.AppearanceConfigEntity(
                    id = "default",
                    dynamicThemeEnabled = dynamicTheme,
                    amoledPureBlack = amoled,
                    accentColor = accent,
                    playerBackdropMode = backdrop,
                    layoutDensity = density
                )
            )
            call.resolve(JSObject().apply { put("success", true) })
        }
    }

    // ══════════════════════════════════════════════════════════════
    // Sleep Timer Controls
    // ══════════════════════════════════════════════════════════════
    @PluginMethod
    fun setSleepTimer(call: PluginCall) {
        val minutes = call.getInt("minutes", 0) ?: 0
        VinyltunePlaybackService.instance?.setSleepTimer(minutes)
        call.resolve(JSObject().apply {
            put("minutes", minutes)
            put("status", if (minutes > 0) "scheduled" else "cancelled")
        })
    }

    @PluginMethod
    fun getSleepTimerRemaining(call: PluginCall) {
        val remainingMs = VinyltunePlaybackService.instance?.getSleepTimerRemainingMs() ?: 0L
        call.resolve(JSObject().apply {
            put("remainingMs", remainingMs)
            put("remainingMinutes", (remainingMs / 60000L).toInt())
            put("isActive", remainingMs > 0L)
        })
    }
}

