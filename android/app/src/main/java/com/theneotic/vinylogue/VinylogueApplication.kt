package com.theneotic.vinylogue

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import com.theneotic.vinylogue.core.database.VinylogueDatabase
import com.theneotic.vinylogue.core.logcat.GlobalLog
import com.theneotic.vinylogue.core.logcat.GlobalLogTree
import com.theneotic.vinylogue.service.VinyloguePlaybackService
import timber.log.Timber

class VinylogueApplication : Application() {

    lateinit var database: VinylogueDatabase
        private set

    companion object {
        lateinit var instance: VinylogueApplication
            private set

        const val PLAYBACK_CHANNEL_ID = VinyloguePlaybackService.CHANNEL_ID
        const val DOWNLOADS_CHANNEL_ID = "vinylogue_downloads_channel"
        const val RECOGNITION_CHANNEL_ID = "vinylogue_recognition_channel"
    }

    override fun onCreate() {
        super.onCreate()
        instance = this

        // Initialize logging
        try {
            Timber.plant(GlobalLogTree())
            GlobalLog.append(android.util.Log.INFO, "Vinylogue", "Vinylogue Application launching native core...")
        } catch (_: Exception) {}

        // Initialize Room Database
        database = VinylogueDatabase.getInstance(this)

        // Setup notification channels
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            val playbackChannel = NotificationChannel(
                PLAYBACK_CHANNEL_ID,
                "Playback Controls",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Foreground playback notification with album art and audio controls"
                setShowBadge(false)
            }

            val downloadsChannel = NotificationChannel(
                DOWNLOADS_CHANNEL_ID,
                "Offline Downloads",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Offline audio download progress and status notifications"
                setShowBadge(false)
            }

            val recognitionChannel = NotificationChannel(
                RECOGNITION_CHANNEL_ID,
                "Acoustic Recognition",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Acoustic song recognition alerts and matched track cards"
                setShowBadge(true)
            }

            notificationManager.createNotificationChannels(
                listOf(playbackChannel, downloadsChannel, recognitionChannel)
            )
        }
    }
}
