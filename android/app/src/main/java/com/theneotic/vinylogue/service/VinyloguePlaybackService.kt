package com.theneotic.vinylogue.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.theneotic.vinylogue.R
import com.theneotic.vinylogue.core.audio.crossfade.GaplessCrossfadeProcessor
import com.theneotic.vinylogue.core.audio.dsp.EbuR128LoudnessProcessor
import com.theneotic.vinylogue.core.audio.equalizer.HardwareEqualizerManager
import kotlinx.coroutines.*

class VinyloguePlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    lateinit var exoPlayer: ExoPlayer
        private set

    private var equalizerManager: HardwareEqualizerManager? = null
    private val loudnessProcessor = EbuR128LoudnessProcessor()
    private val crossfadeProcessor = GaplessCrossfadeProcessor()
    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    companion object {
        const val CHANNEL_ID = "vinylogue_playback_channel"
        const val NOTIFICATION_ID = 2401
        var instance: VinyloguePlaybackService? = null
            private set
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        createNotificationChannel()

        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .build()

        exoPlayer = ExoPlayer.Builder(this)
            .setAudioAttributes(audioAttributes, true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setHandleAudioBecomingNoisy(true)
            .build()

        mediaSession = MediaSession.Builder(this, exoPlayer)
            .setId("VinyloguePlaybackSession")
            .build()

        exoPlayer.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (audioSessionId != C.AUDIO_SESSION_ID_UNSET) {
                    equalizerManager?.release()
                    equalizerManager = HardwareEqualizerManager(audioSessionId)
                    equalizerManager?.applyVintageVinylPreset()
                }
            }
        })

        startForegroundNotification()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Vinylogue Playback",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Foreground playback control for Vinylogue"
                setShowBadge(false)
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    private fun startForegroundNotification() {
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Vinylogue")
            .setContentText("Turntable ready")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        startForeground(NOTIFICATION_ID, notification)
    }

    fun playStream(url: String, title: String, artist: String) {
        val mediaItem = MediaItem.Builder()
            .setUri(url)
            .setMediaId(url)
            .build()
        exoPlayer.setMediaItem(mediaItem)
        exoPlayer.prepare()
        exoPlayer.play()
    }

    fun pause() {
        exoPlayer.pause()
    }

    fun resume() {
        exoPlayer.play()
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
        exoPlayer.setPlaybackSpeed(speed.coerceIn(0.5f, 2.0f))
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onDestroy() {
        instance = null
        serviceScope.cancel()
        equalizerManager?.release()
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }
}
