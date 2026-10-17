package com.theneotic.vinyltune

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.getcapacitor.BridgeActivity
import androidx.activity.compose.setContent
import com.theneotic.vinyltune.core.database.VinyltuneDatabase
import com.theneotic.vinyltune.core.download.VinyltuneDownloadManager
import com.theneotic.vinyltune.core.recognition.AcousticMusicRecognitionEngine
import com.theneotic.vinyltune.data.remote.auth.YouTubeSyncManager
import com.theneotic.vinyltune.ui.VinyltuneApp
import com.theneotic.vinyltune.core.logcat.GlobalLogTree
import timber.log.Timber

import android.content.Intent
import com.theneotic.vinyltune.service.VinyltunePlaybackService

class MainActivity : BridgeActivity() {

    private var audioManager: AudioManager? = null
    private var audioFocusRequest: AudioFocusRequest? = null

    companion object {
        private const val PERMISSION_REQ_CODE = 4401
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        registerPlugin(BackgroundAudioPlugin::class.java)
        registerPlugin(VinyltuneNativePlugin::class.java)

        try {
            Timber.plant(GlobalLogTree())
        } catch (ignored: Exception) {}

        super.onCreate(savedInstanceState)

        // Proactively start Playback MediaSession Service
        try {
            val serviceIntent = Intent(this, VinyltunePlaybackService::class.java)
            startService(serviceIntent)
        } catch (e: Exception) {
            Timber.e(e, "Failed to initialize VinyltunePlaybackService")
        }

        // Native Kotlin & Jetpack Compose Flagship Experience
        val database = VinyltuneDatabase.getInstance(this)
        val downloadManager = VinyltuneDownloadManager(this, database)
        val syncManager = YouTubeSyncManager(this, database)
        val recognitionEngine = AcousticMusicRecognitionEngine(this, database)

        setContent {
            VinyltuneApp(
                database = database,
                downloadManager = downloadManager,
                syncManager = syncManager,
                recognitionEngine = recognitionEngine
            )
        }

        requestAppPermissions()
        requestContinuousAudioFocus()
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
        } catch (ignored: Exception) {}
    }

    private fun requestAppPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val needed = mutableListOf<String>()

            // 1. Notifications & Media Audio (Android 13+)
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

            // 2. Microphone (Record Audio / Audio Visualizer)
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                needed.add(Manifest.permission.RECORD_AUDIO)
            }

            // 3. Nearby Devices (Bluetooth Connect on Android 12+)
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

    override fun onPause() {
        super.onPause()
        keepMediaRunning()
    }

    override fun onStop() {
        super.onStop()
        keepMediaRunning()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        keepMediaRunning()
    }

    private fun keepMediaRunning() {
        try {
            val webView: WebView? = bridge?.webView
            webView?.let {
                it.onResume()
                it.resumeTimers()
            }
        } catch (ignored: Exception) {}
    }
}
