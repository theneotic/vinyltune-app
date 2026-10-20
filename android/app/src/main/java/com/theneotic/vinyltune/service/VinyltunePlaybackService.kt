package com.theneotic.vinyltune.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.theneotic.vinyltune.R
import com.theneotic.vinyltune.core.audio.crossfade.GaplessCrossfadeProcessor
import com.theneotic.vinyltune.core.audio.dsp.EbuR128LoudnessProcessor
import com.theneotic.vinyltune.core.audio.equalizer.HardwareEqualizerManager
import com.theneotic.vinyltune.core.audio.offload.AudioOutputResolver
import com.theneotic.vinyltune.core.audio.preload.AudioPreloadManager
import com.theneotic.vinyltune.data.remote.discord.DiscordPresenceClient
import com.theneotic.vinyltune.data.remote.scrobbler.LastFmManager
import com.theneotic.vinyltune.data.remote.scrobbler.ListenBrainzManager
import com.theneotic.vinyltune.data.remote.scrobbler.OfflineScrobbleManager
import com.theneotic.vinyltune.data.remote.sponsorblock.SponsorBlockRepository
import com.theneotic.vinyltune.data.remote.sponsorblock.SponsorSegment
import kotlinx.coroutines.*
import timber.log.Timber

class VinyltunePlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    lateinit var exoPlayer: ExoPlayer
        private set

    private var equalizerManager: HardwareEqualizerManager? = null
    val audioOutputResolver: AudioOutputResolver by lazy { AudioOutputResolver(this) }
    val preloadManager: AudioPreloadManager by lazy { AudioPreloadManager(this) }
    val sponsorBlockRepository = SponsorBlockRepository()
    val discordClient = DiscordPresenceClient()
    val lastFmManager: LastFmManager by lazy { LastFmManager(this) }
    val listenBrainzManager: ListenBrainzManager by lazy { ListenBrainzManager(this) }
    val scrobbleManager: OfflineScrobbleManager by lazy {
        val db = com.theneotic.vinyltune.core.database.VinyltuneDatabase.getInstance(this)
        OfflineScrobbleManager(db.songDao(), db.scrobbleDao(), this)
    }

    private val loudnessProcessor = EbuR128LoudnessProcessor()
    private val crossfadeProcessor = GaplessCrossfadeProcessor()
    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    var isSponsorBlockEnabled: Boolean = true
    private var activeSponsorSegments: List<SponsorSegment> = emptyList()

    companion object {
        const val CHANNEL_ID = "vinyltune_playback_channel"
        const val NOTIFICATION_ID = 2401
        const val ACTION_PLAY_PAUSE = "com.theneotic.vinyltune.ACTION_PLAY_PAUSE"
        const val ACTION_NEXT = "com.theneotic.vinyltune.ACTION_NEXT"
        const val ACTION_PREVIOUS = "com.theneotic.vinyltune.ACTION_PREVIOUS"
        var instance: VinyltunePlaybackService? = null
            private set
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PLAY_PAUSE -> {
                if (::exoPlayer.isInitialized) {
                    if (exoPlayer.isPlaying) pause() else resume()
                }
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        createNotificationChannel()

        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .build()

        val httpDataSourceFactory = androidx.media3.datasource.DefaultHttpDataSource.Factory()
            .setUserAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(25000)
            .setReadTimeoutMs(25000)

        val defaultDataSourceFactory = androidx.media3.datasource.DefaultDataSource.Factory(this, httpDataSourceFactory)

        val mediaSourceFactory = androidx.media3.exoplayer.source.DefaultMediaSourceFactory(this)
            .setDataSourceFactory(defaultDataSourceFactory)

        val loadControl = androidx.media3.exoplayer.DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 20000,
                /* maxBufferMs = */ 60000,
                /* bufferForPlaybackMs = */ 500,
                /* bufferForPlaybackAfterRebufferMs = */ 2000
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        exoPlayer = ExoPlayer.Builder(this)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setHandleAudioBecomingNoisy(true)
            .build()

        val sessionActivityIntent = Intent(this, com.theneotic.vinyltune.MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionPendingIntent = android.app.PendingIntent.getActivity(
            this,
            0,
            sessionActivityIntent,
            android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT
        )

        mediaSession = MediaSession.Builder(this, exoPlayer)
            .setId("VinyltunePlaybackSession")
            .setSessionActivity(sessionPendingIntent)
            .build()

        exoPlayer.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (audioSessionId != C.AUDIO_SESSION_ID_UNSET) {
                    equalizerManager?.release()
                    equalizerManager = HardwareEqualizerManager(audioSessionId)
                    equalizerManager?.applyVintageVinylPreset()
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                startForegroundNotification()
                if (isPlaying) {
                    startSponsorBlockWatcher()
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    val durationMs = exoPlayer.duration.takeIf { it > 0 } ?: 180000L
                    serviceScope.launch(Dispatchers.IO) {
                        try {
                            scrobbleManager.onTrackPlaybackProgress(
                                songId = currentTitle + "_" + currentArtist,
                                title = currentTitle,
                                artist = currentArtist,
                                durationMs = durationMs,
                                currentPlayMs = durationMs
                            )
                        } catch (e: Exception) {
                            Timber.w(e, "Error auto-scrobbling on track end")
                        }
                    }
                }
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                Timber.e(error, "ExoPlayer error: ${error.errorCodeName} (${error.message})")
                com.theneotic.vinyltune.core.logcat.GlobalLog.append(
                    android.util.Log.ERROR,
                    "Playback",
                    "Playback error: ${error.errorCodeName} - ${error.message}"
                )
            }
        })

        try {
            startForegroundNotification()
        } catch (e: Exception) {
            Timber.w(e, "Deferred initial foreground notification")
        }
    }

    fun getEqualizerManager(): HardwareEqualizerManager? = equalizerManager

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Vinyltune Playback",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Foreground playback control for Vinyltune"
                setShowBadge(false)
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    private var currentTitle: String = "Vinyltune"
    private var currentArtist: String = "Turntable Ready"
    private var currentCoverUrl: String? = null

    private fun startForegroundNotification() {
        try {
            val contentIntent = android.app.PendingIntent.getActivity(
                this,
                0,
                Intent(this, com.theneotic.vinyltune.MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT
            )

            val playPauseActionIntent = Intent(this, VinyltunePlaybackService::class.java).apply {
                action = ACTION_PLAY_PAUSE
            }
            val playPausePendingIntent = android.app.PendingIntent.getService(
                this,
                1,
                playPauseActionIntent,
                android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT
            )

            val isPlaying = ::exoPlayer.isInitialized && exoPlayer.isPlaying
            val playPauseIcon = if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
            val playPauseTitle = if (isPlaying) "Pause" else "Play"

            val notificationBuilder = NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle(currentTitle)
                .setContentText(currentArtist)
                .setSmallIcon(R.drawable.ic_vinyl)
                .setContentIntent(contentIntent)
                .setOngoing(isPlaying)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .addAction(playPauseIcon, playPauseTitle, playPausePendingIntent)
                .setStyle(
                    androidx.media.app.NotificationCompat.MediaStyle()
                        .setShowActionsInCompactView(0)
                )

            val notification = notificationBuilder.build()

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            Timber.w(e, "Foreground notification start deferred or not permitted in current state")
        }
    }

    fun playAudioUrl(
        url: String,
        title: String,
        artist: String,
        coverUrl: String? = null,
        localFilePath: String? = null,
        videoId: String? = null
    ) = playStream(url, title, artist, coverUrl, localFilePath, videoId)

    fun playStream(
        url: String,
        title: String,
        artist: String,
        coverUrl: String? = null,
        localFilePath: String? = null,
        videoId: String? = null
    ) {
        currentTitle = title
        currentArtist = artist
        currentCoverUrl = coverUrl

        // Check if preloaded in cache
        val preloaded = if (!videoId.isNullOrBlank()) preloadManager.getPreloadedFile(videoId) else null

        val targetUri = if (!localFilePath.isNullOrBlank() && java.io.File(localFilePath).exists()) {
            android.net.Uri.fromFile(java.io.File(localFilePath))
        } else if (preloaded != null && preloaded.exists()) {
            android.net.Uri.fromFile(preloaded)
        } else {
            android.net.Uri.parse(url)
        }

        val metadataBuilder = androidx.media3.common.MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setDisplayTitle(title)
        if (!coverUrl.isNullOrBlank()) {
            metadataBuilder.setArtworkUri(android.net.Uri.parse(coverUrl))
        }

        val mediaItem = MediaItem.Builder()
            .setUri(targetUri)
            .setMediaId(url)
            .setMediaMetadata(metadataBuilder.build())
            .build()

        exoPlayer.setMediaItem(mediaItem)
        exoPlayer.prepare()
        exoPlayer.play()
        startForegroundNotification()

        // Fetch SponsorBlock segments asynchronously
        if (!videoId.isNullOrBlank()) {
            serviceScope.launch {
                try {
                    activeSponsorSegments = sponsorBlockRepository.getSegments(videoId)
                } catch (e: Exception) {
                    Timber.w(e, "Failed to load SponsorBlock segments")
                }
            }
        } else {
            activeSponsorSegments = emptyList()
        }

        // Broadcast to Discord Presence
        discordClient.updatePresence(title, artist, coverUrl, System.currentTimeMillis() / 1000)

        // Broadcast to Last.fm & ListenBrainz Now Playing
        serviceScope.launch(Dispatchers.IO) {
            try {
                lastFmManager.updateNowPlaying(artist, title)
                listenBrainzManager.updateNowPlaying(artist, title)
            } catch (e: Exception) {
                Timber.w(e, "Scrobblers Now Playing error")
            }
        }
    }

    fun preloadUpcoming(songId: String, audioUrl: String) {
        preloadManager.preloadTrack(songId, audioUrl)
    }

    private var sponsorWatcherJob: Job? = null
    private fun startSponsorBlockWatcher() {
        sponsorWatcherJob?.cancel()
        sponsorWatcherJob = serviceScope.launch {
            while (isActive && exoPlayer.isPlaying) {
                if (isSponsorBlockEnabled && activeSponsorSegments.isNotEmpty()) {
                    val currentPos = exoPlayer.currentPosition
                    val matchSegment = activeSponsorSegments.firstOrNull { seg ->
                        currentPos in seg.startMs until (seg.endMs - 300)
                    }
                    if (matchSegment != null) {
                        Timber.i("SponsorBlock: Skipping non-music segment (${matchSegment.category}) to ${matchSegment.endMs}ms")
                        exoPlayer.seekTo(matchSegment.endMs)
                    }
                }
                delay(500)
            }
        }
    }

    fun pause() {
        exoPlayer.pause()
        startForegroundNotification()
    }

    fun resume() {
        exoPlayer.play()
        startForegroundNotification()
    }

    fun seekTo(positionMs: Long) {
        exoPlayer.seekTo(positionMs)
    }

    fun isPlaying(): Boolean = exoPlayer.isPlaying

    fun getCurrentPosition(): Long = exoPlayer.currentPosition

    fun getDuration(): Long = exoPlayer.duration

    fun setVintageEqualizer(enabled: Boolean) {
        if (enabled) {
            equalizerManager?.applyVintageVinylPreset()
        } else {
            equalizerManager?.setFlatPreset()
        }
    }

    fun setEqualizerPreset(name: String) {
        equalizerManager?.setPreset(name)
    }

    fun setPlaybackSpeed(speed: Float) {
        exoPlayer.playbackParameters = PlaybackParameters(speed.coerceIn(0.5f, 2.0f), 1.0f)
    }

    fun setPlaybackSpeedAndPitch(speed: Float, pitch: Float) {
        exoPlayer.playbackParameters = PlaybackParameters(
            speed.coerceIn(0.5f, 2.5f),
            pitch.coerceIn(0.5f, 2.0f)
        )
    }

    fun setShuffleModeEnabled(enabled: Boolean) {
        exoPlayer.shuffleModeEnabled = enabled
    }

    fun isShuffleEnabled(): Boolean = exoPlayer.shuffleModeEnabled

    fun setRepeatMode(mode: Int) {
        exoPlayer.repeatMode = when (mode) {
            1 -> Player.REPEAT_MODE_ALL
            2 -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun getRepeatMode(): Int = when (exoPlayer.repeatMode) {
        Player.REPEAT_MODE_ALL -> 1
        Player.REPEAT_MODE_ONE -> 2
        else -> 0
    }

    // Sleep Timer Engine with smooth logarithmic fade out
    private var sleepTimerJob: Job? = null
    private var sleepTimerTargetMs: Long = 0L

    fun setSleepTimer(minutes: Int) {
        cancelSleepTimer()
        if (minutes <= 0) return
        sleepTimerTargetMs = System.currentTimeMillis() + (minutes * 60 * 1000L)
        sleepTimerJob = serviceScope.launch {
            val totalMs = minutes * 60 * 1000L
            val fadeDurationMs = 30000L.coerceAtMost(totalMs / 2)
            val mainDelay = totalMs - fadeDurationMs

            if (mainDelay > 0) {
                delay(mainDelay)
            }

            // Smooth logarithmic volume fade
            val steps = 30
            val stepDelay = fadeDurationMs / steps
            for (i in 0 until steps) {
                val factor = 1.0f - (i.toFloat() / steps.toFloat())
                exoPlayer.volume = factor * factor
                delay(stepDelay)
            }

            pause()
            exoPlayer.volume = 1.0f
            sleepTimerTargetMs = 0L
        }
    }

    fun getSleepTimerRemainingMs(): Long {
        if (sleepTimerTargetMs <= 0L) return 0L
        val rem = sleepTimerTargetMs - System.currentTimeMillis()
        return if (rem > 0) rem else 0L
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        sleepTimerTargetMs = 0L
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onDestroy() {
        instance = null
        sponsorWatcherJob?.cancel()
        cancelSleepTimer()
        serviceScope.cancel()
        equalizerManager?.release()
        discordClient.clearPresence()
        discordClient.disconnect()
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }
}
