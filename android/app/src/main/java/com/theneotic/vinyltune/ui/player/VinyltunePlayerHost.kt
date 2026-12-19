package com.theneotic.vinyltune.ui.player

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.theneotic.vinyltune.data.model.Song
import com.theneotic.vinyltune.data.remote.canvas.CanvasArtwork
import com.theneotic.vinyltune.data.remote.canvas.CanvasArtworkRepository
import com.theneotic.vinyltune.data.remote.lyrics.LyricLine
import com.theneotic.vinyltune.data.remote.lyrics.LyricsSource
import com.theneotic.vinyltune.data.remote.lyrics.LyricsTranslation
import com.theneotic.vinyltune.data.settings.AppSettings
import com.theneotic.vinyltune.data.settings.AudioQuality
import com.theneotic.vinyltune.data.settings.LastPlayerScreen
import com.theneotic.vinyltune.data.settings.MixBlend
import com.theneotic.vinyltune.data.settings.MixTransitionView
import com.theneotic.vinyltune.data.settings.PlayerTheme
import com.theneotic.vinyltune.data.settings.SmartAnalysis
import com.theneotic.vinyltune.data.settings.TransitionWindow
import com.theneotic.vinyltune.ui.component.AndroidCanvasVideo
import com.theneotic.vinyltune.ui.theme.ThemeRepository
import com.theneotic.vinyltune.ui.theme.VinyltuneAppearance
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.util.concurrent.ConcurrentHashMap

/**
 * Vinyltune's Android implementation of [PlayerHost], installed in
 * [com.theneotic.vinyltune.VinyltuneApplication.onCreate] before any Compose
 * player screen reads [PlayerPlatform.host] or [PlayerSettings].
 */
class VinyltunePlayerHost(context: Context) : PlayerHost {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val canvasRepository = CanvasArtworkRepository()
    private val canvasMemory = ConcurrentHashMap<String, CanvasArtwork>()
    private val playerSettings = VinyltunePlayerSettings(appContext)
    private val systemVolume = AndroidSystemVolume(appContext)

    override val settings: PlayerSettingsSource
        get() = playerSettings

    override fun cachedCanvas(song: Song): CanvasArtwork? =
        canvasMemory[canvasKey(song)]

    override suspend fun canvasFor(song: Song): CanvasArtwork? {
        val key = canvasKey(song)
        canvasMemory[key]?.let { return it }
        return runCatching {
            canvasRepository.resolveCanvas(song.title, song.artist)
        }.getOrNull()?.also { canvasMemory[key] = it }
    }

    @Composable
    override fun CanvasVideo(spec: CanvasVideoSpec, modifier: Modifier) {
        AndroidCanvasVideo(spec = spec, modifier = modifier)
    }

    @Composable
    override fun rememberRemoteArtworkUrl(song: Song?): String? = song?.thumbnailUrl

    override val volume: SystemVolume
        get() = systemVolume

    @Composable
    override fun rememberAudioOutputs(): List<AudioOutputDevice> {
        return remember {
            runCatching {
                val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                    ?: return@runCatching emptyList()
                val seen = HashSet<String>()
                audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).mapNotNull { device ->
                    val kind = device.toOutputKind()
                    val name = device.productName?.toString()?.trim().orEmpty()
                    val key = "${kind.name}:$name"
                    if (!seen.add(key)) return@mapNotNull null
                    AudioOutputDevice(
                        id = device.id,
                        name = name,
                        kind = kind,
                        isActive = kind == AudioOutputKind.PHONE,
                    )
                }
            }.getOrDefault(emptyList())
        }
    }

    @Composable
    override fun rememberOutputPicker(onOpen: () -> Unit): () -> Unit = onOpen

    override fun selectAudioOutput(id: Int?) = Unit

    override val outputFormat: StateFlow<OutputFormatUi> =
        MutableStateFlow(OutputFormatUi()).asStateFlow()

    override val party: StateFlow<PartyUi> =
        com.theneotic.vinyltune.data.remote.together.PartyRuntimeBridge.partyUi

    override suspend fun translateLyrics(
        trackId: String,
        lines: List<LyricLine>,
        targetLanguageTag: String,
    ): LyricsTranslationResult {
        return when (val result = LyricsTranslation.translate(trackId, lines, targetLanguageTag)) {
            is LyricsTranslation.Result.Translated -> LyricsTranslationResult.Translated(result.lines)
            is LyricsTranslation.Result.SameLanguage -> LyricsTranslationResult.SameLanguage(result.language)
            LyricsTranslation.Result.Unavailable -> LyricsTranslationResult.Unavailable
        }
    }

    override suspend fun romanizeLyrics(
        trackId: String,
        lines: List<LyricLine>,
        targetLanguageTag: String,
    ): LyricsRomanizationResult {
        return when (val result = LyricsTranslation.romanize(trackId, lines, targetLanguageTag)) {
            is LyricsTranslation.RomanizationResult.Romanized -> LyricsRomanizationResult.Romanized(result.lines)
            LyricsTranslation.RomanizationResult.AlreadyRomanized -> LyricsRomanizationResult.AlreadyRomanized
            LyricsTranslation.RomanizationResult.Unavailable -> LyricsRomanizationResult.Unavailable
        }
    }

    override fun showMessage(message: String) {
        mainHandler.post {
            Toast.makeText(appContext, message, Toast.LENGTH_SHORT).show()
        }
    }

    @Composable
    override fun AudioPipelineDialog(
        hazeState: HazeState,
        isPlaying: Boolean,
        onDismiss: () -> Unit,
    ) {
        val summary = outputFormat.value.summary.ifBlank { "Standard Android audio output" }
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Audio Pipeline") },
            text = { Text(summary) },
            confirmButton = {
                TextButton(onClick = onDismiss) {
                    Text("Close")
                }
            },
        )
    }

    fun syncFromAppearance(appearance: VinyltuneAppearance) {
        playerSettings.syncFromAppearance(appearance)
    }

    private fun canvasKey(song: Song): String =
        "${song.artist}_${song.title}".lowercase()

    companion object {
        @Volatile
        private var current: VinyltunePlayerHost? = null

        fun install(context: Context): VinyltunePlayerHost {
            current?.let {
                PlayerPlatform.install(it)
                return it
            }
            return synchronized(this) {
                current ?: VinyltunePlayerHost(context).also { host ->
                    current = host
                    PlayerPlatform.install(host)
                }
            }
        }

        fun syncAppearanceIfInstalled(appearance: VinyltuneAppearance) {
            current?.syncFromAppearance(appearance)
        }
    }
}

private class VinyltunePlayerSettings(context: Context) : PlayerSettingsSource {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val initial = ThemeRepository.loadAppearance(context)

    override val animatedCanvas: StateFlow<Boolean> = AppSettings.animatedCanvas
    override val audioQualityCellular: StateFlow<AudioQuality> = AppSettings.audioQualityCellular
    override val audioQualityWifi: StateFlow<AudioQuality> = AppSettings.audioQualityWifi
    override val canvasOverCellular: StateFlow<Boolean> = AppSettings.canvasOverCellular

    private val _fullBleedArtwork = MutableStateFlow(initial.fullBleedArtwork)
    override val fullBleedArtwork: StateFlow<Boolean> = _fullBleedArtwork.asStateFlow()

    private val _showTotalDuration = MutableStateFlow(true)
    override val showTotalDuration: StateFlow<Boolean> = _showTotalDuration.asStateFlow()

    private val _hideSongStatus = MutableStateFlow(false)
    override val hideSongStatus: StateFlow<Boolean> = _hideSongStatus.asStateFlow()

    private val _hideLyricsPreview = MutableStateFlow(false)
    override val hideLyricsPreview: StateFlow<Boolean> = _hideLyricsPreview.asStateFlow()

    private val _showQueueHistory = MutableStateFlow(true)
    override val showQueueHistory: StateFlow<Boolean> = _showQueueHistory.asStateFlow()

    private val _hideVolumeBar = MutableStateFlow(!initial.showVolumeBar)
    override val hideVolumeBar: StateFlow<Boolean> = _hideVolumeBar.asStateFlow()

    private val _hideStatusBar = MutableStateFlow(initial.hideStatusBarInPlayer)
    override val hideStatusBar: StateFlow<Boolean> = _hideStatusBar.asStateFlow()

    private val _lastPlayerScreen = MutableStateFlow(LastPlayerScreen.MAIN)
    override val lastPlayerScreen: StateFlow<LastPlayerScreen> = _lastPlayerScreen.asStateFlow()

    private val _playerTheme = MutableStateFlow(PlayerTheme.DEFAULT)
    override val playerTheme: StateFlow<PlayerTheme> = _playerTheme.asStateFlow()

    override val lyricsBlur: StateFlow<Boolean> = AppSettings.lyricsBlur
    override val lyricsOffsetMs: StateFlow<Int> = AppSettings.lyricsOffsetMs
    override val lyricsSourceOrder: StateFlow<List<LyricsSource>> = AppSettings.lyricsSourceOrder

    override val meteredConnection: StateFlow<Boolean?> =
        AppSettings.meteredConnection
            .map<Boolean, Boolean?> { it }
            .stateIn(scope, SharingStarted.Eagerly, AppSettings.meteredConnection.value)

    override val streamCeilingOverride: StateFlow<AudioQuality?> =
        MutableStateFlow<AudioQuality?>(null).asStateFlow()

    override val preferUsbDac: StateFlow<Boolean> = MutableStateFlow(false).asStateFlow()
    override val disableSpotifyCanvas: StateFlow<Boolean> = MutableStateFlow(false).asStateFlow()
    override val prioritizeSpotifyCanvas: StateFlow<Boolean> = AppSettings.prioritizeSpotifyCanvas
    override val reduceAnimation: StateFlow<Boolean> = AppSettings.reduceAnimation
    override val reduceDynamicBlur: StateFlow<Boolean> = AppSettings.reduceDynamicBlur
    override val disableBlendEffects: StateFlow<Boolean> = AppSettings.disableBlendEffects

    private val _showNerdStats = MutableStateFlow(initial.showNerdStatsBadge)
    override val showNerdStats: StateFlow<Boolean> = _showNerdStats.asStateFlow()

    private val _showBestPart = MutableStateFlow(initial.showBestPartBadge)
    override val showBestPart: StateFlow<Boolean> = _showBestPart.asStateFlow()

    private val _showListenTogetherButton = MutableStateFlow(initial.showListenTogetherButton)
    override val showListenTogetherButton: StateFlow<Boolean> = _showListenTogetherButton.asStateFlow()

    override val smartAnalysis: StateFlow<SmartAnalysis> = MutableStateFlow(SmartAnalysis()).asStateFlow()
    override val automixDetail: StateFlow<String?> = MutableStateFlow<String?>(null).asStateFlow()
    override val smartFadeEnabled: StateFlow<Boolean> = MutableStateFlow(false).asStateFlow()
    override val smartMixInProgress: StateFlow<Boolean> = MutableStateFlow(false).asStateFlow()
    override val smartMixBlend: StateFlow<MixBlend?> = MutableStateFlow<MixBlend?>(null).asStateFlow()
    override val smartMixView: StateFlow<MixTransitionView?> = MutableStateFlow<MixTransitionView?>(null).asStateFlow()
    override val smartMixProgress: StateFlow<Float> = MutableStateFlow(0f).asStateFlow()
    override val smartMixPreview: StateFlow<MixTransitionView?> = MutableStateFlow<MixTransitionView?>(null).asStateFlow()
    override val smartTransitionWindow: StateFlow<TransitionWindow?> = MutableStateFlow<TransitionWindow?>(null).asStateFlow()
    override val spotifyCanvasAutoHide: StateFlow<Boolean> = AppSettings.spotifyCanvasAutoHide
    override val syncedLyrics: StateFlow<Boolean> = AppSettings.syncedLyrics
    override val translationLanguage: StateFlow<String> = AppSettings.translationLanguage
    override val versionAlignmentInProgress: StateFlow<Boolean> = MutableStateFlow(false).asStateFlow()

    override fun setLastPlayerScreen(value: LastPlayerScreen) {
        _lastPlayerScreen.value = value
    }

    override fun setLyricsOffsetMs(value: Int) {
        AppSettings.setLyricsOffsetMs(value.coerceIn(MIN_LYRICS_OFFSET_MS, MAX_LYRICS_OFFSET_MS))
    }

    override fun setMixViewOpen(open: Boolean) = Unit

    fun syncFromAppearance(appearance: VinyltuneAppearance) {
        _fullBleedArtwork.value = appearance.fullBleedArtwork
        _hideVolumeBar.value = !appearance.showVolumeBar
        _hideStatusBar.value = appearance.hideStatusBarInPlayer
        _showNerdStats.value = appearance.showNerdStatsBadge
        _showBestPart.value = appearance.showBestPartBadge
        _showListenTogetherButton.value = appearance.showListenTogetherButton
    }
}

private class AndroidSystemVolume(context: Context) : SystemVolume {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val _level = MutableStateFlow(readLevel())
    override val level: StateFlow<Float> = _level.asStateFlow()

    override fun set(level: Float) {
        val manager = audioManager ?: return
        val max = manager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val clamped = level.coerceIn(0f, 1f)
        val target = (clamped * max).toInt().coerceIn(0, max)
        runCatching {
            manager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
        }
        _level.value = readLevel()
    }

    override fun refresh() {
        _level.value = readLevel()
    }

    private fun readLevel(): Float {
        val manager = audioManager ?: return 1f
        val max = manager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val current = manager.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(0, max)
        return current.toFloat() / max.toFloat()
    }
}

private fun AudioDeviceInfo.toOutputKind(): AudioOutputKind = when (type) {
    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
    AudioDeviceInfo.TYPE_BUILTIN_EARPIECE,
    -> AudioOutputKind.PHONE

    AudioDeviceInfo.TYPE_WIRED_HEADSET,
    AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
    AudioDeviceInfo.TYPE_LINE_ANALOG,
    AudioDeviceInfo.TYPE_LINE_DIGITAL,
    -> AudioOutputKind.WIRED

    AudioDeviceInfo.TYPE_USB_DEVICE,
    AudioDeviceInfo.TYPE_USB_ACCESSORY,
    AudioDeviceInfo.TYPE_USB_HEADSET,
    -> AudioOutputKind.USB

    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
    AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
    -> AudioOutputKind.BLUETOOTH

    AudioDeviceInfo.TYPE_HDMI,
    AudioDeviceInfo.TYPE_HDMI_ARC,
    -> AudioOutputKind.HDMI

    else -> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            (type == AudioDeviceInfo.TYPE_BLE_HEADSET || type == AudioDeviceInfo.TYPE_BLE_SPEAKER)
        ) {
            AudioOutputKind.BLUETOOTH
        } else {
            AudioOutputKind.OTHER
        }
    }
}
