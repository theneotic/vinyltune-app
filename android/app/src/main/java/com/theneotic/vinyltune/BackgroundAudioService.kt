package com.theneotic.vinyltune

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.media.app.NotificationCompat.MediaStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

class BackgroundAudioService : Service() {

    companion object {
        const val CHANNEL_ID = "vinyltune_audio_playback"
        const val NOTIFICATION_ID = 10101

        const val ACTION_PLAY = "com.theneotic.vinyltune.ACTION_PLAY"
        const val ACTION_STOP = "com.theneotic.vinyltune.ACTION_STOP"
        const val ACTION_UPDATE = "com.theneotic.vinyltune.ACTION_UPDATE"
        const val ACTION_TOGGLE_PLAY = "com.theneotic.vinyltune.ACTION_TOGGLE_PLAY"
        const val ACTION_NEXT = "com.theneotic.vinyltune.ACTION_NEXT"
        const val ACTION_PREV = "com.theneotic.vinyltune.ACTION_PREV"
    }

    private var mediaSession: MediaSessionCompat? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var currentTitle: String = "Vinyltune Music"
    private var currentArtist: String = "Playing"
    private var currentArtwork: String = ""
    private var isPlaying: Boolean = true
    private var cachedArtwork: Bitmap? = null

    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()

        mediaSession = MediaSessionCompat(this, "VinyltuneSession").apply {
            setFlags(MediaSessionCompat.FLAG_HANDLES_MEDIA_BUTTONS or MediaSessionCompat.FLAG_HANDLES_TRANSPORT_CONTROLS)
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() {
                    BackgroundAudioPlugin.dispatchMediaAction("togglePlay")
                }

                override fun onPause() {
                    BackgroundAudioPlugin.dispatchMediaAction("togglePlay")
                }

                override fun onSkipToNext() {
                    BackgroundAudioPlugin.dispatchMediaAction("next")
                }

                override fun onSkipToPrevious() {
                    BackgroundAudioPlugin.dispatchMediaAction("prev")
                }

                override fun onStop() {
                    stopPlaybackService()
                }
            })
            isActive = true
        }

        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        pm?.let {
            wakeLock = it.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Vinyltune::AudioWakeLock").apply {
                setReferenceCounted(false)
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Vinyltune Music Playback",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Background audio controls and playback status"
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) return START_NOT_STICKY

        val action = intent.action
        if (ACTION_STOP == action) {
            stopPlaybackService()
            return START_NOT_STICKY
        } else if (ACTION_TOGGLE_PLAY == action) {
            BackgroundAudioPlugin.dispatchMediaAction("togglePlay")
            return START_NOT_STICKY
        } else if (ACTION_NEXT == action) {
            BackgroundAudioPlugin.dispatchMediaAction("next")
            return START_NOT_STICKY
        } else if (ACTION_PREV == action) {
            BackgroundAudioPlugin.dispatchMediaAction("prev")
            return START_NOT_STICKY
        }

        val newTitle = intent.getStringExtra("title")
        val newArtist = intent.getStringExtra("artist")
        val newArtwork = intent.getStringExtra("artwork")
        if (intent.hasExtra("isPlaying")) {
            isPlaying = intent.getBooleanExtra("isPlaying", true)
        }
        if (newTitle != null) currentTitle = newTitle
        if (newArtist != null) currentArtist = newArtist

        if (isPlaying) {
            wakeLock?.takeIf { !it.isHeld }?.acquire(12 * 60 * 60 * 1000L)
        } else {
            wakeLock?.takeIf { it.isHeld }?.release()
        }

        updateMediaSessionState()

        if (newArtwork != null && newArtwork.isNotBlank() && newArtwork != currentArtwork) {
            currentArtwork = newArtwork
            fetchArtworkAsync(currentArtwork)
        } else {
            postNotification()
        }

        return START_STICKY
    }

    private fun updateMediaSessionState() {
        val session = mediaSession ?: return
        val stateBuilder = PlaybackStateCompat.Builder()
            .setActions(
                PlaybackStateCompat.ACTION_PLAY or
                    PlaybackStateCompat.ACTION_PAUSE or
                    PlaybackStateCompat.ACTION_PLAY_PAUSE or
                    PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
                    PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or
                    PlaybackStateCompat.ACTION_STOP
            )
            .setState(
                if (isPlaying) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED,
                PlaybackStateCompat.PLAYBACK_POSITION_UNKNOWN,
                1.0f
            )
        session.setPlaybackState(stateBuilder.build())

        val metaBuilder = MediaMetadataCompat.Builder()
            .putString(MediaMetadataCompat.METADATA_KEY_TITLE, currentTitle)
            .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, currentArtist)
            .putString(MediaMetadataCompat.METADATA_KEY_ALBUM, "Vinyltune")

        cachedArtwork?.let {
            metaBuilder.putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, it)
            metaBuilder.putBitmap(MediaMetadataCompat.METADATA_KEY_ART, it)
        }

        session.setMetadata(metaBuilder.build())
    }

    private fun fetchArtworkAsync(urlStr: String) {
        serviceScope.launch(Dispatchers.IO) {
            var bmp: Bitmap? = null
            try {
                val url = URL(urlStr)
                val conn = url.openConnection() as HttpURLConnection
                conn.doInput = true
                conn.connectTimeout = 4000
                conn.readTimeout = 4000
                conn.connect()
                val input: InputStream = conn.inputStream
                bmp = BitmapFactory.decodeStream(input)
                input.close()
            } catch (ignored: Exception) {
            }

            withContext(Dispatchers.Main) {
                cachedArtwork = bmp
                updateMediaSessionState()
                postNotification()
            }
        }
    }

    private fun postNotification() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(): Notification {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val contentPendingIntent = PendingIntent.getActivity(this, 0, intent, flags)

        val prevIntent = Intent(this, BackgroundAudioService::class.java).apply { action = ACTION_PREV }
        val prevPending = PendingIntent.getService(this, 1, prevIntent, flags)

        val playIntent = Intent(this, BackgroundAudioService::class.java).apply { action = ACTION_TOGGLE_PLAY }
        val playPending = PendingIntent.getService(this, 2, playIntent, flags)

        val nextIntent = Intent(this, BackgroundAudioService::class.java).apply { action = ACTION_NEXT }
        val nextPending = PendingIntent.getService(this, 3, nextIntent, flags)

        val stopIntent = Intent(this, BackgroundAudioService::class.java).apply { action = ACTION_STOP }
        val stopPending = PendingIntent.getService(this, 4, stopIntent, flags)

        val playPauseIcon = if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        val playPauseTitle = if (isPlaying) "Pause" else "Play"

        val sessionToken = mediaSession?.sessionToken

        val mediaStyle = MediaStyle()
            .setShowActionsInCompactView(0, 1, 2)
            .setShowCancelButton(true)
            .setCancelButtonIntent(stopPending)

        if (sessionToken != null) {
            mediaStyle.setMediaSession(sessionToken)
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(currentTitle)
            .setContentText(currentArtist)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentIntent(contentPendingIntent)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(isPlaying)
            .setStyle(mediaStyle)
            .addAction(android.R.drawable.ic_media_previous, "Previous", prevPending)
            .addAction(playPauseIcon, playPauseTitle, playPending)
            .addAction(android.R.drawable.ic_media_next, "Next", nextPending)

        if (cachedArtwork != null) {
            builder.setLargeIcon(cachedArtwork)
        }

        return builder.build()
    }

    private fun stopPlaybackService() {
        wakeLock?.takeIf { it.isHeld }?.release()
        mediaSession?.isActive = false
        mediaSession?.release()
        mediaSession = null
        stopForeground(true)
        stopSelf()
    }

    override fun onDestroy() {
        serviceScope.cancel()
        wakeLock?.takeIf { it.isHeld }?.release()
        mediaSession?.isActive = false
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
