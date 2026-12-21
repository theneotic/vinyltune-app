package com.theneotic.vinyltune

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import com.theneotic.vinyltune.core.database.VinyltuneDatabase
import com.theneotic.vinyltune.core.download.VinyltuneDownloadManager
import com.theneotic.vinyltune.core.recognition.AcousticMusicRecognitionEngine
import com.theneotic.vinyltune.data.remote.auth.YouTubeSyncManager
import com.theneotic.vinyltune.service.AodDreamService
import com.theneotic.vinyltune.service.FloatingMusicRecognitionService
import com.theneotic.vinyltune.service.VinyltunePlaybackService
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import com.theneotic.vinyltune.ui.aod.AodPlayerScreen
import com.theneotic.vinyltune.ui.VinyltuneApp
import com.theneotic.vinyltune.vinyl.theme.VinylModeManager
import timber.log.Timber

class MainActivity : AppCompatActivity() {

    private var audioManager: AudioManager? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private val showAodOverlay = mutableStateOf(false)

    companion object {
        private const val PERMISSION_REQ_CODE = 4401
        private const val ACTION_START_RECOGNITION = "ACTION_START_RECOGNITION"
        private const val ACTION_OPEN_AOD = "ACTION_OPEN_AOD"
        private const val RUNTIME_PREFS = "vinyltune_runtime_prefs"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        setTheme(R.style.AppTheme_NoActionBar)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }

        // Proactively start native Media3 Playback Service
        runCatching {
            startService(Intent(this, VinyltunePlaybackService::class.java))
        }.onFailure {
            Timber.e(it, "Failed to initialize VinyltunePlaybackService")
        }

        // Pure native Kotlin & Jetpack Compose experience
        val database = VinyltuneDatabase.getInstance(this)
        val downloadManager = VinyltuneDownloadManager(this, database)
        val syncManager = YouTubeSyncManager(this, database)
        val recognitionEngine = AcousticMusicRecognitionEngine(this, database)

        // Show seamlessly over the lockscreen like a native media player without requiring Dream Settings.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        }

        setContent {
            Box(modifier = Modifier.fillMaxSize()) {
                VinyltuneApp(
                    database = database,
                    downloadManager = downloadManager,
                    syncManager = syncManager,
                    recognitionEngine = recognitionEngine
                )
                if (showAodOverlay.value) {
                    val svc = VinyltunePlaybackService.instance
                    AodPlayerScreen(
                        title = svc?.snapshotTitle ?: "Vinyltune",
                        artist = svc?.snapshotArtist ?: "Ready to play",
                        isPlaying = svc?.snapshotIsPlaying ?: false,
                        onDismissAod = { showAodOverlay.value = false },
                        onPlayPause = {
                            val s = VinyltunePlaybackService.instance
                            if (s != null) {
                                if (s.snapshotIsPlaying) s.pause() else s.resume()
                            }
                        },
                        onSkipPrevious = {
                            val s = VinyltunePlaybackService.instance
                            if (s != null && s.exoPlayer.hasPreviousMediaItem()) {
                                s.exoPlayer.seekToPreviousMediaItem()
                            }
                        },
                        onSkipNext = {
                            val s = VinyltunePlaybackService.instance
                            if (s != null && s.exoPlayer.hasNextMediaItem()) {
                                s.exoPlayer.seekToNextMediaItem()
                            }
                        },
                    )
                }
            }
        }

        requestAppPermissions()
        requestContinuousAudioFocus()
        handleLaunchIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent)
    }

    private fun handleLaunchIntent(intent: Intent?) {
        intent ?: return

        val shouldStartRecognition =
            intent.getBooleanExtra(ACTION_START_RECOGNITION, false) ||
                intent.action == ACTION_START_RECOGNITION
        if (shouldStartRecognition) {
            intent.removeExtra(ACTION_START_RECOGNITION)
            if (Settings.canDrawOverlays(this)) {
                val started = FloatingMusicRecognitionService.start(this, autoStartListening = true)
                if (!started) {
                    Toast.makeText(this, "Unable to start music recognition", Toast.LENGTH_SHORT).show()
                }
            } else {
                Toast.makeText(
                    this,
                    "Enable Display over other apps to use floating recognition",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        val shouldOpenAod =
            intent.getBooleanExtra(ACTION_OPEN_AOD, false) ||
                intent.action == ACTION_OPEN_AOD
        if (shouldOpenAod) {
            intent.removeExtra(ACTION_OPEN_AOD)
            // Launch lockscreen AOD overlay immediately without manual Dream Settings.
            showAodOverlay.value = true
        }

        val dataUri = intent.data
        if (dataUri != null &&
            dataUri.scheme.equals("vinyltune", ignoreCase = true) &&
            dataUri.host.equals("deck", ignoreCase = true)
        ) {
            val imported = VinylModeManager.importDeckUri(dataUri.toString())
            Toast.makeText(
                this,
                if (imported) "Custom Vinyl Deck imported" else "Invalid Vinyl Deck link",
                Toast.LENGTH_SHORT
            ).show()
            intent.data = null
        }
    }

    private fun requestContinuousAudioFocus() {
        try {
            audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            audioManager?.let { am ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val playbackAttributes = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()

                    val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                        .setAudioAttributes(playbackAttributes)
                        .setAcceptsDelayedFocusGain(true)
                        .setOnAudioFocusChangeListener { /* maintain continuous playback */ }
                        .build()

                    audioFocusRequest = req
                    am.requestAudioFocus(req)
                } else {
                    @Suppress("DEPRECATION")
                    am.requestAudioFocus(
                        { /* focus change */ },
                        AudioManager.STREAM_MUSIC,
                        AudioManager.AUDIOFOCUS_GAIN
                    )
                }
            }
        } catch (_: Exception) {}
    }

    private fun requestAppPermissions() {
        val needed = mutableListOf<String>()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                needed.add(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                needed.add(Manifest.permission.READ_MEDIA_AUDIO)
            }
        } else {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                needed.add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.RECORD_AUDIO)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                needed.add(Manifest.permission.BLUETOOTH_CONNECT)
            }
        }

        if (needed.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, needed.toTypedArray(), PERMISSION_REQ_CODE)
        }
    }
}
