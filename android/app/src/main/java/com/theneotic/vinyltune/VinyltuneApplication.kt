package com.theneotic.vinyltune

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.theneotic.vinyltune.core.database.VinyltuneDatabase
import com.theneotic.vinyltune.core.logcat.GlobalLog
import com.theneotic.vinyltune.core.logcat.GlobalLogTree
import com.theneotic.vinyltune.service.VinyltunePlaybackService
import timber.log.Timber

typealias BitChordApplication = VinyltuneApplication

class VinyltuneApplication : Application(), ImageLoaderFactory {

    lateinit var database: VinyltuneDatabase
        private set

    companion object {
        lateinit var instance: VinyltuneApplication
            private set

        const val PLAYBACK_CHANNEL_ID = VinyltunePlaybackService.CHANNEL_ID
        const val DOWNLOADS_CHANNEL_ID = "vinyltune_downloads_channel"
        const val RECOGNITION_CHANNEL_ID = "vinyltune_recognition_channel"
    }

    override fun onCreate() {
        super.onCreate()
        instance = this

        // Initialize logging
        try {
            Timber.plant(GlobalLogTree())
            GlobalLog.append(android.util.Log.INFO, "Vinyltune", "Vinyltune Application launching native core...")
        } catch (_: Exception) {}

        // Global Uncaught Exception Handler to capture all crash traces & launch copyable CrashReportActivity
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val stackTrace = android.util.Log.getStackTraceString(throwable)
                GlobalLog.append(android.util.Log.ERROR, "CrashDump", "FATAL EXCEPTION on thread ${thread.name}: $stackTrace")
                Timber.e(throwable, "Fatal uncaught crash intercepted on ${thread.name}")

                val recentLogs = GlobalLog.getFormattedLogs()
                val crashReport = buildString {
                    appendLine("==========================================")
                    appendLine("          VINYLTUNE CRASH REPORT          ")
                    appendLine("==========================================")
                    appendLine("App Version: ${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})")
                    appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})")
                    appendLine("Android: Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                    appendLine("Time: ${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", java.util.Locale.getDefault()).format(java.util.Date())}")
                    appendLine("Thread: ${thread.name} (id: ${thread.id})")
                    appendLine("Exception: ${throwable.javaClass.name}: ${throwable.message}")
                    appendLine("\n--- STACK TRACE ---")
                    appendLine(stackTrace)
                    if (recentLogs.isNotBlank()) {
                        appendLine("\n--- RECENT LOGCAT ACTIVITY ---")
                        appendLine(recentLogs.takeLast(4000))
                    }
                    appendLine("==========================================")
                }

                val crashFile = java.io.File(filesDir, "crash_log.txt")
                crashFile.writeText(crashReport)
                val backupFile = java.io.File(filesDir, "last_crash_dump.txt")
                backupFile.writeText(crashReport)

                val intent = android.content.Intent(this, com.theneotic.vinyltune.ui.crash.CrashReportActivity::class.java).apply {
                    putExtra(com.theneotic.vinyltune.ui.crash.CrashReportActivity.EXTRA_CRASH_LOG, crashReport)
                    flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK
                }
                startActivity(intent)

                android.os.Process.killProcess(android.os.Process.myPid())
                kotlin.system.exitProcess(10)
            } catch (_: Exception) {
                defaultHandler?.uncaughtException(thread, throwable)
            }
        }

        // Initialize Room Database
        database = VinyltuneDatabase.getInstance(this)

        // Initialize app-scoped settings, player host, and ported singletons before UI starts
        initCoreSingletons()

        // Setup notification channels
        createNotificationChannels()
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private fun initCoreSingletons() {
        runCatching { com.theneotic.vinyltune.data.settings.AppSettings.init(this) }
            .onFailure { Timber.w(it, "AppSettings init failed") }

        runCatching { com.theneotic.vinyltune.ui.player.VinyltunePlayerHost.install(this) }
            .onFailure { Timber.e(it, "VinyltunePlayerHost install failed") }

        runCatching { com.theneotic.vinyltune.data.remote.lyrics.LyricsTranslation.cacheDir = cacheDir }
            .onFailure { Timber.w(it, "LyricsTranslation cacheDir init failed") }

        runCatching { com.theneotic.vinyltune.core.audio.LastPlayed.init(this) }
            .onFailure { Timber.w(it, "LastPlayed init failed") }

        runCatching { com.theneotic.vinyltune.data.OfflinePlaylists.init(this, "Liked Songs") }
            .onFailure { Timber.w(it, "OfflinePlaylists init failed") }

        runCatching { com.theneotic.vinyltune.data.remote.canvas.CanvasCache.init(this) }
            .onFailure { Timber.w(it, "CanvasCache init failed") }

        runCatching { com.theneotic.vinyltune.data.remote.canvas.SpotifyToken.init(this) }
            .onFailure { Timber.w(it, "SpotifyToken init failed") }

        runCatching { com.theneotic.vinyltune.data.remote.together.ListenTogether.init(this) }
            .onFailure { Timber.w(it, "ListenTogether init failed") }

        runCatching { com.theneotic.vinyltune.data.remote.together.PartyPersonalQueueStash.init(this) }
            .onFailure { Timber.w(it, "PartyPersonalQueueStash init failed") }

        runCatching { com.theneotic.vinyltune.data.stats.ArtistFacts.init(this) }
            .onFailure { Timber.w(it, "ArtistFacts init failed") }

        runCatching { com.theneotic.vinyltune.data.stats.ListeningStats.init(this) }
            .onFailure { Timber.w(it, "ListeningStats init failed") }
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

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(250L * 1024L * 1024L)
                    .build()
            }
            .crossfade(150)
            .respectCacheHeaders(false)
            .build()
    }
}
