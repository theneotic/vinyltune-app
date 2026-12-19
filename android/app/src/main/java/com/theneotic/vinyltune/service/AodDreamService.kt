package com.theneotic.vinyltune.service

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.dreams.DreamService
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import androidx.compose.ui.platform.ComposeView
import com.theneotic.vinyltune.MainActivity
import com.theneotic.vinyltune.ui.aod.AodPlayerScreen
import com.theneotic.vinyltune.ui.theme.ThemeRepository
import com.theneotic.vinyltune.ui.theme.VinyltuneTheme

/**
 * Android DreamService (Screen Saver / Dock Mode) hosting VinylTune's AMOLED turntable AOD.
 * Honors `aod_enabled` runtime preference from Appearance Studio › Features.
 */
class AodDreamService : DreamService() {
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        val prefs = getSharedPreferences("vinyltune_runtime_prefs", MODE_PRIVATE)
        if (!prefs.getBoolean("aod_enabled", true)) {
            finish()
            return
        }
        val appearance = ThemeRepository.loadAppearance(this)
        val svc = VinyltunePlaybackService.instance
        val view = ComposeView(this).apply {
            setContent {
                VinyltuneTheme(appearance = appearance) {
                    AodPlayerScreen(
                        title = svc?.exoPlayer?.currentMediaItem?.mediaMetadata?.title?.toString() ?: "VinylTune",
                        artist = svc?.exoPlayer?.currentMediaItem?.mediaMetadata?.artist?.toString() ?: "Standby",
                        isPlaying = svc?.isPlaying() ?: false,
                        onDismissAod = { finish() },
                    )
                }
            }
        }
        setContentView(view)
    }
}

/**
 * Quick Settings tile to launch VinylTune's AOD ambient turntable display in one tap.
 */
@RequiresApi(Build.VERSION_CODES.N)
class AodModeTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        val enabled = getSharedPreferences("vinyltune_runtime_prefs", MODE_PRIVATE)
            .getBoolean("aod_enabled", true)
        qsTile?.state = if (enabled) Tile.STATE_INACTIVE else Tile.STATE_UNAVAILABLE
        qsTile?.label = "Turntable AOD"
        qsTile?.updateTile()
    }

    override fun onClick() {
        super.onClick()
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("ACTION_OPEN_AOD", true)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pi = PendingIntent.getActivity(
                this,
                4022,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            startActivityAndCollapse(pi)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
