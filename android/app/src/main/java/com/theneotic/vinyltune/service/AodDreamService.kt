package com.theneotic.vinyltune.service

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.dreams.DreamService
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.theneotic.vinyltune.MainActivity
import com.theneotic.vinyltune.ui.aod.AodPlayerScreen
import com.theneotic.vinyltune.ui.theme.ThemeRepository
import com.theneotic.vinyltune.ui.theme.VinyltuneTheme

/**
 * Android DreamService (Screen Saver / Dock Mode) hosting VinylTune's AMOLED turntable AOD.
 * Provides synthetic Lifecycle/SavedState/ViewModelStore owners required by ComposeView.
 */
class AodDreamService : DreamService(), LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    private val store = ViewModelStore()

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedStateRegistryController.savedStateRegistry
    override val viewModelStore: ViewModelStore get() = store

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
    }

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
            setViewTreeLifecycleOwner(this@AodDreamService)
            setViewTreeSavedStateRegistryOwner(this@AodDreamService)
            setViewTreeViewModelStoreOwner(this@AodDreamService)
            setContent {
                VinyltuneTheme(appearance = appearance) {
                    AodPlayerScreen(
                        title = svc?.snapshotTitle ?: "VinylTune",
                        artist = svc?.snapshotArtist ?: "Standby",
                        isPlaying = svc?.snapshotIsPlaying ?: false,
                        onDismissAod = { finish() },
                    )
                }
            }
        }
        setContentView(view)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    override fun onDreamingStopped() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        super.onDreamingStopped()
    }

    override fun onDestroy() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
        super.onDestroy()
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
