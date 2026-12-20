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
import com.theneotic.vinyltune.core.database.entity.SongEntity
import com.theneotic.vinyltune.data.remote.online.OnlineMusicRepository
import com.theneotic.vinyltune.R
import com.theneotic.vinyltune.core.audio.BluetoothA2dpMonitor
import com.theneotic.vinyltune.core.audio.EqualizerProcessor
import com.theneotic.vinyltune.core.audio.PauseOnMuteController
import com.theneotic.vinyltune.core.audio.SpatialAudioProcessor
import com.theneotic.vinyltune.core.audio.TransitionFilterProcessor
import com.theneotic.vinyltune.core.audio.bitperfect.DirectAudioProbe
import com.theneotic.vinyltune.core.audio.bluetooth.BluetoothAudioTracker
import com.theneotic.vinyltune.core.audio.crossfade.GaplessCrossfadeProcessor
import com.theneotic.vinyltune.data.Http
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

    private val spatialAudioProcessor = SpatialAudioProcessor()
    private val equalizerProcessor = EqualizerProcessor()
    private val transitionFilterProcessor = TransitionFilterProcessor()
    private val loudnessProcessor = EbuR128LoudnessProcessor()
    private val crossfadeProcessor = GaplessCrossfadeProcessor()
    private val pauseOnMuteController = PauseOnMuteController()
    private var bluetoothAudioTracker: BluetoothAudioTracker? = null
    private var bluetoothA2dpMonitor: BluetoothA2dpMonitor? = null
    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    var isSponsorBlockEnabled: Boolean = true
    private var activeSponsorSegments: List<SponsorSegment> = emptyList()
    val onlineRepo: OnlineMusicRepository by lazy { OnlineMusicRepository(this) }
    var onTrackChangedListener: ((MediaItem) -> Unit)? = null
    var isAutoMixEnabled: Boolean = true
    private var isExtendingQueue: Boolean = false

    // Thread-safe snapshots mirrored on the main thread for Glance widgets / background readers.
    @Volatile var snapshotTitle: String = "VinylTune"
        private set
    @Volatile var snapshotArtist: String = "Tap to play"
        private set
    @Volatile var snapshotIsPlaying: Boolean = false
        private set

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
            ACTION_NEXT -> {
                if (::exoPlayer.isInitialized && exoPlayer.hasNextMediaItem()) {
                    exoPlayer.seekToNextMediaItem()
                }
            }
            ACTION_PREVIOUS -> {
                if (::exoPlayer.isInitialized && exoPlayer.hasPreviousMediaItem()) {
                    exoPlayer.seekToPreviousMediaItem()
                }
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        createNotificationChannel()
        // Immediately satisfy Android 12-16 startForegroundService() contract.
        runCatching { startForegroundNotification() }

        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .build()

        val httpDataSourceFactory = androidx.media3.datasource.okhttp.OkHttpDataSource.Factory(Http.client)
            .setUserAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36")

        val defaultDataSourceFactory = androidx.media3.datasource.DefaultDataSource.Factory(this, httpDataSourceFactory)

        val resolvingDataSourceFactory = androidx.media3.datasource.ResolvingDataSource.Factory(
            defaultDataSourceFactory
        ) { dataSpec ->
            val uriStr = dataSpec.uri.toString()
            if (uriStr.startsWith("file://") || java.io.File(uriStr).exists()) {
                val f = if (uriStr.startsWith("file://")) java.io.File(android.net.Uri.parse(uriStr).path.orEmpty()) else java.io.File(uriStr)
                if (f.exists() && f.length() > 0) {
                    return@Factory dataSpec.buildUpon().setUri(android.net.Uri.fromFile(f)).build()
                }
            }

            if (uriStr.contains("youtube.com") || uriStr.contains("youtu.be")) {
                val videoId = dataSpec.uri.getQueryParameter("v")
                    ?: dataSpec.key
                    ?: uriStr.substringAfterLast("/")

                // Check offline downloads first
                val downloadDir = java.io.File(getExternalFilesDir(null), "vinyl_downloads")
                val potentialDownloadedFile = java.io.File(downloadDir, "${videoId.replace(Regex("[^a-zA-Z0-9_-]"), "_")}.m4a")
                if (potentialDownloadedFile.exists() && potentialDownloadedFile.length() > 0) {
                    return@Factory dataSpec.buildUpon().setUri(android.net.Uri.fromFile(potentialDownloadedFile)).build()
                }

                val preloaded = try { preloadManager.getPreloadedFile(videoId) } catch (_: Exception) { null }
                if (preloaded != null && preloaded.exists()) {
                    dataSpec.buildUpon().setUri(android.net.Uri.fromFile(preloaded)).build()
                } else {
                    val resolvedUrl = try {
                        runBlocking(Dispatchers.IO) {
                            onlineRepo.resolveStreamUrl(videoId)
                        }
                    } catch (e: Exception) {
                        Timber.w(e, "Failed resolving stream url for $videoId")
                        null
                    }
                    if (!resolvedUrl.isNullOrBlank()) {
                        dataSpec.buildUpon().setUri(android.net.Uri.parse(resolvedUrl)).build()
                    } else {
                        dataSpec
                    }
                }
            } else {
                dataSpec
            }
        }

        val mediaSourceFactory = androidx.media3.exoplayer.source.DefaultMediaSourceFactory(this)
            .setDataSourceFactory(resolvingDataSourceFactory)

        val loadControl = androidx.media3.exoplayer.DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 20000,
                /* maxBufferMs = */ 60000,
                /* bufferForPlaybackMs = */ 500,
                /* bufferForPlaybackAfterRebufferMs = */ 2000
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        bluetoothAudioTracker = runCatching {
            BluetoothAudioTracker(this).also { it.start() }
        }.onFailure { Timber.w(it, "BluetoothAudioTracker unavailable") }.getOrNull()

        bluetoothA2dpMonitor = runCatching {
            BluetoothA2dpMonitor(this) {}
        }.onFailure { Timber.w(it, "BluetoothA2dpMonitor unavailable") }.getOrNull()

        val renderersFactory = object : androidx.media3.exoplayer.DefaultRenderersFactory(this) {
            @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): androidx.media3.exoplayer.audio.AudioSink {
                return androidx.media3.exoplayer.audio.DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(
                        arrayOf(
                            spatialAudioProcessor,
                            equalizerProcessor,
                            transitionFilterProcessor,
                            loudnessProcessor
                        )
                    )
                    .build()
            }
        }
            .setExtensionRendererMode(androidx.media3.exoplayer.DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)

        exoPlayer = ExoPlayer.Builder(this, renderersFactory)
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

        val notificationProvider = VinyltuneMediaNotificationProvider(this, R.drawable.ic_vinyl)
        setMediaNotificationProvider(notificationProvider)

        exoPlayer.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (audioSessionId != C.AUDIO_SESSION_ID_UNSET && audioSessionId != 0) {
                    try {
                        equalizerManager?.release()
                        if (isRuntimeFeatureEnabled("enable_equalizer", true)) {
                            equalizerManager = HardwareEqualizerManager(audioSessionId)
                            equalizerManager?.applyVintageVinylPreset()
                        } else {
                            equalizerManager = null
                        }
                    } catch (e: Exception) {
                        Timber.w(e, "Safe equalizer activation exception for audio session $audioSessionId")
                    }
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                snapshotIsPlaying = isPlaying
                if (isPlaying) {
                    startSponsorBlockWatcher()
                    startStatsTracking()
                } else {
                    sponsorWatcherJob?.cancel()
                    statsTrackingJob?.cancel()
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (mediaItem != null) {
                    currentTitle = mediaItem.mediaMetadata.title?.toString() ?: "Vinyltune"
                    currentArtist = mediaItem.mediaMetadata.artist?.toString() ?: "Turntable Ready"
                    currentCoverUrl = mediaItem.mediaMetadata.artworkUri?.toString()
                    snapshotTitle = currentTitle
                    snapshotArtist = currentArtist
                    onTrackChangedListener?.invoke(mediaItem)

                    val songId = mediaItem.mediaId
                    if (!songId.isNullOrBlank()) {
                        serviceScope.launch {
                            try {
                                activeSponsorSegments = sponsorBlockRepository.getSegments(songId)
                            } catch (_: Exception) {}
                        }
                    }
                    discordClient.updatePresence(currentTitle, currentArtist, currentCoverUrl, System.currentTimeMillis() / 1000)
                    serviceScope.launch(Dispatchers.IO) {
                        try {
                            lastFmManager.updateNowPlaying(currentArtist, currentTitle)
                            listenBrainzManager.updateNowPlaying(currentArtist, currentTitle)
                        } catch (_: Exception) {}
                    }

                    if (isAutoMixEnabled && exoPlayer.mediaItemCount - exoPlayer.currentMediaItemIndex <= 3) {
                        extendQueueWithRadio(songId)
                    }
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    val durationMs = exoPlayer.duration.takeIf { it > 0 } ?: 180000L
                    val endedId = exoPlayer.currentMediaItem?.mediaId?.takeIf { it.isNotBlank() }
                        ?: "${currentTitle}_${currentArtist}"
                    serviceScope.launch(Dispatchers.IO) {
                        try {
                            scrobbleManager.onTrackPlaybackProgress(
                                songId = endedId,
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
    }

    fun getEqualizerProcessor(): EqualizerProcessor = equalizerProcessor
    fun getSpatialAudioProcessor(): SpatialAudioProcessor = spatialAudioProcessor
    fun getTransitionFilterProcessor(): TransitionFilterProcessor = transitionFilterProcessor
    fun getLoudnessProcessor(): EbuR128LoudnessProcessor = loudnessProcessor
    fun getPauseOnMuteController(): PauseOnMuteController = pauseOnMuteController
    fun getBluetoothAudioTracker(): BluetoothAudioTracker? = bluetoothAudioTracker
    internal fun getBluetoothA2dpMonitor(): BluetoothA2dpMonitor? = bluetoothA2dpMonitor
    fun isRuntimeFeatureEnabled(key: String, default: Boolean = true): Boolean =
        getSharedPreferences("vinyltune_runtime_prefs", Context.MODE_PRIVATE).getBoolean(key, default)

    fun probeDirectOutputSupport(sampleRateHz: Int = 48_000, channelCount: Int = 2): DirectAudioProbe.DirectSupport =
        runCatching {
            val am = getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager
            DirectAudioProbe.probeDirectSupport(am, sampleRateHz, channelCount, null)
        }.getOrDefault(DirectAudioProbe.DirectSupport.NONE)

    fun getEqualizerManager(): HardwareEqualizerManager? {
        if (equalizerManager == null && ::exoPlayer.isInitialized) {
            val sessionId = exoPlayer.audioSessionId
            if (sessionId != C.AUDIO_SESSION_ID_UNSET && sessionId != 0) {
                equalizerManager = HardwareEqualizerManager(sessionId)
                equalizerManager?.applyVintageVinylPreset()
            }
        }
        return equalizerManager
    }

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

    fun playSongList(
        songs: List<SongEntity>,
        startIndex: Int = 0,
        playWhenReady: Boolean = true
    ) {
        if (songs.isEmpty()) return
        val safeIndex = startIndex.coerceIn(songs.indices)
        val target = songs[safeIndex]
        currentTitle = target.title
        currentArtist = target.artistName
        currentCoverUrl = target.coverUrl

        val mediaItems = songs.map { song ->
            val downloadDir = java.io.File(getExternalFilesDir(null), "vinyl_downloads")
            val downloadedFile = java.io.File(downloadDir, "${song.songId.replace(Regex("[^a-zA-Z0-9_-]"), "_")}.m4a")
            val isLocal = (!song.localFilePath.isNullOrBlank() && java.io.File(song.localFilePath).exists()) || (downloadedFile.exists() && downloadedFile.length() > 0)
            val uri = if (isLocal) {
                val f = if (!song.localFilePath.isNullOrBlank() && java.io.File(song.localFilePath).exists()) java.io.File(song.localFilePath) else downloadedFile
                android.net.Uri.fromFile(f)
            } else if (!song.audioUrl.isNullOrBlank() && !song.audioUrl.contains("youtube.com") && !song.audioUrl.contains("youtu.be")) {
                android.net.Uri.parse(song.audioUrl)
            } else {
                android.net.Uri.parse("https://www.youtube.com/watch?v=${song.songId}")
            }

            val meta = androidx.media3.common.MediaMetadata.Builder()
                .setTitle(song.title)
                .setArtist(song.artistName)
                .setDisplayTitle(song.title)
                .apply {
                    if (!song.coverUrl.isNullOrBlank()) {
                        setArtworkUri(android.net.Uri.parse(song.coverUrl))
                    }
                    val extras = android.os.Bundle().apply {
                        putString("songId", song.songId)
                        putString("localFilePath", song.localFilePath)
                        putString("albumTitle", song.albumTitle)
                    }
                    setExtras(extras)
                }.build()

            MediaItem.Builder()
                .setMediaId(song.songId)
                .setUri(uri)
                .setMediaMetadata(meta)
                .build()
        }

        exoPlayer.setMediaItems(mediaItems, safeIndex, 0L)
        exoPlayer.prepare()
        startForegroundNotification()
        if (playWhenReady) {
            exoPlayer.play()
        }

        val videoId = target.songId
        if (!videoId.isNullOrBlank()) {
            serviceScope.launch {
                try {
                    activeSponsorSegments = sponsorBlockRepository.getSegments(videoId)
                } catch (_: Exception) {}
            }
        }
        discordClient.updatePresence(target.title, target.artistName, target.coverUrl, System.currentTimeMillis() / 1000)
        serviceScope.launch(Dispatchers.IO) {
            try {
                lastFmManager.updateNowPlaying(target.artistName, target.title)
                listenBrainzManager.updateNowPlaying(target.artistName, target.title)
            } catch (_: Exception) {}
        }
    }

    private fun extendQueueWithRadio(songId: String) {
        if (isExtendingQueue) return
        isExtendingQueue = true
        serviceScope.launch(Dispatchers.IO) {
            try {
                val radioSongs = onlineRepo.fetchRadioQueue(songId)
                if (radioSongs.isNotEmpty()) {
                    val existingIds = withContext(Dispatchers.Main.immediate) {
                        (0 until exoPlayer.mediaItemCount).map { exoPlayer.getMediaItemAt(it).mediaId }.toSet()
                    }
                    val newSongs = radioSongs.filter { it.songId !in existingIds }
                    withContext(Dispatchers.Main.immediate) {
                        newSongs.forEach { song ->
                            val meta = androidx.media3.common.MediaMetadata.Builder()
                                .setTitle(song.title)
                                .setArtist(song.artistName)
                                .setDisplayTitle(song.title)
                                .apply {
                                    if (!song.coverUrl.isNullOrBlank()) {
                                        setArtworkUri(android.net.Uri.parse(song.coverUrl))
                                    }
                                }.build()

                            val item = MediaItem.Builder()
                                .setMediaId(song.songId)
                                .setUri(android.net.Uri.parse("https://www.youtube.com/watch?v=${song.songId}"))
                                .setMediaMetadata(meta)
                                .build()
                            exoPlayer.addMediaItem(item)
                        }
                    }
                }
            } catch (e: Exception) {
                Timber.w(e, "extendQueueWithRadio failed")
            } finally {
                isExtendingQueue = false
            }
        }
    }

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
            .setMediaId(videoId?.takeIf { it.isNotBlank() } ?: url)
            .setMediaMetadata(metadataBuilder.build())
            .build()

        exoPlayer.setMediaItem(mediaItem)
        exoPlayer.prepare()
        exoPlayer.play()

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
        sponsorWatcherJob = serviceScope.launch(Dispatchers.Main.immediate) {
            while (isActive && ::exoPlayer.isInitialized && exoPlayer.isPlaying) {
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

    private var statsTrackingJob: Job? = null
    private fun startStatsTracking() {
        statsTrackingJob?.cancel()
        // Keep ExoPlayer reads on Main.immediate; isolate only Room DB writes onto Dispatchers.IO.
        statsTrackingJob = serviceScope.launch(Dispatchers.Main.immediate) {
            val db = com.theneotic.vinyltune.core.database.VinyltuneDatabase.getInstance(this@VinyltunePlaybackService)
            while (isActive && ::exoPlayer.isInitialized && exoPlayer.isPlaying) {
                delay(10_000L)
                if (!isActive || !::exoPlayer.isInitialized || !exoPlayer.isPlaying) break
                val songId = exoPlayer.currentMediaItem?.mediaId
                if (!songId.isNullOrBlank()) {
                    val now = System.currentTimeMillis()
                    withContext(Dispatchers.IO) {
                        runCatching {
                            db.songDao().recordPlayEvent(songId, 10_000L, now)
                            val event = com.theneotic.vinyltune.core.database.entity.PlaybackEventEntity(
                                songId = songId,
                                playedAt = now,
                                playTimeMs = 10_000L
                            )
                            db.playbackEventDao().insertEvent(event)
                        }.onFailure { Timber.w(it, "Stats tracking write failed") }
                    }
                }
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
        runCatching { bluetoothAudioTracker?.stop() }
        bluetoothAudioTracker = null
        runCatching { bluetoothA2dpMonitor?.close() }
        bluetoothA2dpMonitor = null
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
