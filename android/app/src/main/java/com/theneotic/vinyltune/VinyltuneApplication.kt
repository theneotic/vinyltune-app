package com.theneotic.vinyltune

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.request.crossfade
import okio.Path.Companion.toOkioPath
import com.theneotic.vinyltune.core.database.VinyltuneDatabase
import com.theneotic.vinyltune.core.logcat.GlobalLog
import com.theneotic.vinyltune.core.logcat.GlobalLogTree
import com.theneotic.vinyltune.service.VinyltunePlaybackService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import timber.log.Timber

typealias BitChordApplication = VinyltuneApplication

class VinyltuneApplication : Application(), SingletonImageLoader.Factory {

    lateinit var database: VinyltuneDatabase
        private set

    companion object {
        lateinit var instance: VinyltuneApplication
            private set

        const val PLAYBACK_CHANNEL_ID = VinyltunePlaybackService.CHANNEL_ID
        const val DOWNLOADS_CHANNEL_ID = "vinyltune_downloads_channel"
        const val RECOGNITION_CHANNEL_ID = "vinyltune_recognition_channel"

        private val _singletonsReady = MutableStateFlow(false)
        /** Emits true once deferred background singletons have finished initializing. */
        val singletonsReady: StateFlow<Boolean> = _singletonsReady.asStateFlow()

        /** Suspends until deferred background singletons have completed startup initialization. */
        suspend fun awaitSingletonsReady() {
            if (!_singletonsReady.value) {
                _singletonsReady.first { it }
            }
        }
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
                val stackTrace = formatFullStackTrace(throwable)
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
                    @Suppress("DEPRECATION")
                    appendLine("Thread: ${thread.name} (id: ${thread.id})")
                    appendLine("Root Exception: ${throwable.javaClass.name}: ${throwable.message}")
                    appendLine("\n--- FULL UNTRUNCATED STACK TRACE (ALL CAUSES & FRAMES) ---")
                    appendLine(stackTrace)
                    if (recentLogs.isNotBlank()) {
                        appendLine("\n--- RECENT LOGCAT ACTIVITY ---")
                        appendLine(recentLogs.takeLast(16000))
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
        // Critical synchronous startup (must be ready before first Compose frame)
        runCatching { com.theneotic.vinyltune.data.settings.AppSettings.init(this) }
            .onFailure { Timber.w(it, "AppSettings init failed") }

        runCatching { com.theneotic.vinyltune.vinyl.theme.VinylModeManager.init(this) }
            .onFailure { Timber.w(it, "VinylModeManager init failed") }

        runCatching { com.theneotic.vinyltune.ui.player.VinyltunePlayerHost.install(this) }
            .onFailure { Timber.e(it, "VinyltunePlayerHost install failed") }

        runCatching { com.theneotic.vinyltune.data.remote.lyrics.LyricsTranslation.cacheDir = cacheDir }
            .onFailure { Timber.w(it, "LyricsTranslation cacheDir init failed") }

        runCatching { com.theneotic.vinyltune.core.audio.LastPlayed.init(this) }
            .onFailure { Timber.w(it, "LastPlayed init failed") }

        runCatching { com.theneotic.vinyltune.data.remote.canvas.SpotifyToken.init(this) }
            .onFailure { Timber.w(it, "SpotifyToken init failed") }

        runCatching { com.theneotic.vinyltune.data.remote.together.PartyPersonalQueueStash.init(this) }
            .onFailure { Timber.w(it, "PartyPersonalQueueStash init failed") }

        runCatching { com.theneotic.vinyltune.core.audio.bitperfect.UsbDirectDevices.init(this) }
            .onFailure { Timber.w(it, "UsbDirectDevices init failed") }

        runCatching { com.theneotic.vinyltune.data.remote.canvas.CanvasCache.init(this) }
            .onFailure { Timber.w(it, "CanvasCache init failed") }

        runCatching { com.theneotic.vinyltune.data.remote.scrobbler.ScrobbleRetry.install(this) }
            .onFailure { Timber.w(it, "ScrobbleRetry install failed") }

        runCatching { com.theneotic.vinyltune.data.innertube.core.NetworkGatekeeperControl.allowConnections() }

        // Defer disk-heavy singleton initialization off main thread for faster cold launch
        kotlinx.coroutines.CoroutineScope(
            kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO
        ).launch {
            try {
                runCatching { com.theneotic.vinyltune.data.OfflinePlaylists.init(this@VinyltuneApplication, "Liked Songs") }
                    .onFailure { Timber.w(it, "OfflinePlaylists init failed") }

                runCatching { com.theneotic.vinyltune.data.remote.together.ListenTogether.init(this@VinyltuneApplication) }
                    .onFailure { Timber.w(it, "ListenTogether init failed") }

                runCatching { com.theneotic.vinyltune.data.remote.together.PartyRuntimeBridge.syncFromConfig(this@VinyltuneApplication) }
                    .onFailure { Timber.w(it, "PartyRuntimeBridge sync failed") }

                runCatching { com.theneotic.vinyltune.data.stats.ArtistFacts.init(this@VinyltuneApplication) }
                    .onFailure { Timber.w(it, "ArtistFacts init failed") }

                runCatching { com.theneotic.vinyltune.data.stats.ListeningStats.init(this@VinyltuneApplication) }
                    .onFailure { Timber.w(it, "ListeningStats init failed") }

                runCatching { com.theneotic.vinyltune.data.stats.PeerListening.init(this@VinyltuneApplication) }
                    .onFailure { Timber.w(it, "PeerListening init failed") }

                runCatching { com.theneotic.vinyltune.data.local.moderation.ContentModerationStore.load(this@VinyltuneApplication) }
                    .onFailure { Timber.w(it, "ContentModerationStore load failed") }
            } finally {
                _singletonsReady.value = true
            }
        }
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

    /**
     * Formats every stack frame of [throwable], every nested cause, and every
     * suppressed exception with zero "... N more" frame elision.
     */
    private fun formatFullStackTrace(throwable: Throwable): String {
        val sb = StringBuilder()
        val visited = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Throwable, Boolean>())
        fun dump(t: Throwable, label: String, indent: String) {
            if (!visited.add(t)) {
                sb.appendLine("${indent}${label}[CIRCULAR REFERENCE: ${t.javaClass.name}: ${t.message}]")
                return
            }
            sb.appendLine("${indent}${label}${t.javaClass.name}: ${t.message}")
            for (frame in t.stackTrace) {
                sb.appendLine("${indent}    at ${frame.className}.${frame.methodName}(${frame.fileName ?: "Unknown"}:${frame.lineNumber})")
            }
            t.suppressed?.forEachIndexed { idx, sup ->
                dump(sup, "Suppressed #${idx + 1}: ", "$indent    ")
            }
            t.cause?.let { cause ->
                dump(cause, "Caused by: ", indent)
            }
        }
        dump(throwable, "", "")
        return sb.toString()
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        return ImageLoader.Builder(context)
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache").toOkioPath())
                    .maxSizeBytes(250L * 1024L * 1024L)
                    .build()
            }
            .crossfade(150)
            .build()
    }
}
