package com.theneotic.vinyltune.data.settings

import android.content.Context
import android.content.SharedPreferences
import com.theneotic.vinyltune.data.remote.lyrics.LyricsSource
import com.theneotic.vinyltune.ui.theme.ThemeRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class LocalMusicSort {
    TITLE_ASC,
    TITLE_DESC,
    DATE_ADDED,
    DATE_MODIFIED
}

object AppSettings {
    @Volatile
    private var prefs: SharedPreferences? = null

    private val _smbHost = MutableStateFlow("")
    val smbHost: StateFlow<String> = _smbHost.asStateFlow()

    private val _smbShare = MutableStateFlow("")
    val smbShare: StateFlow<String> = _smbShare.asStateFlow()

    private val _smbBasePath = MutableStateFlow("")
    val smbBasePath: StateFlow<String> = _smbBasePath.asStateFlow()

    private val _smbUsername = MutableStateFlow("")
    val smbUsername: StateFlow<String> = _smbUsername.asStateFlow()

    private val _smbPassword = MutableStateFlow("")
    val smbPassword: StateFlow<String> = _smbPassword.asStateFlow()

    private val _webdavUrl = MutableStateFlow("")
    val webdavUrl: StateFlow<String> = _webdavUrl.asStateFlow()

    private val _webdavUsername = MutableStateFlow("")
    val webdavUsername: StateFlow<String> = _webdavUsername.asStateFlow()

    private val _webdavPassword = MutableStateFlow("")
    val webdavPassword: StateFlow<String> = _webdavPassword.asStateFlow()

    private val _canvasOverCellular = MutableStateFlow(false)
    val canvasOverCellular: StateFlow<Boolean> = _canvasOverCellular.asStateFlow()

    private val _prioritizeSpotifyCanvas = MutableStateFlow(false)
    val prioritizeSpotifyCanvas: StateFlow<Boolean> = _prioritizeSpotifyCanvas.asStateFlow()

    private val _spotifyCanvasAutoHide = MutableStateFlow(true)
    val spotifyCanvasAutoHide: StateFlow<Boolean> = _spotifyCanvasAutoHide.asStateFlow()

    private val _spotifySpdcToken = MutableStateFlow("")
    val spotifySpdcToken: StateFlow<String> = _spotifySpdcToken.asStateFlow()

    fun setSpotifySpdcToken(token: String) {
        val clean = token.trim()
        _spotifySpdcToken.value = clean
        prefs?.edit()?.putString("spotify_spdc", clean)?.apply()
    }

    private val _animatedCanvas = MutableStateFlow(true)
    val animatedCanvas: StateFlow<Boolean> = _animatedCanvas.asStateFlow()

    private val _lyricsSources = MutableStateFlow(LyricsSource.entries.toList())
    val lyricsSources: StateFlow<List<LyricsSource>> = _lyricsSources.asStateFlow()

    private val _lyricsSourceOrder = MutableStateFlow(LyricsSource.entries.toList())
    val lyricsSourceOrder: StateFlow<List<LyricsSource>> = _lyricsSourceOrder.asStateFlow()

    private val _syncedLyrics = MutableStateFlow(true)
    val syncedLyrics: StateFlow<Boolean> = _syncedLyrics.asStateFlow()

    private val _lyricsBlur = MutableStateFlow(true)
    val lyricsBlur: StateFlow<Boolean> = _lyricsBlur.asStateFlow()

    private val _lyricsOffsetMs = MutableStateFlow(0)
    val lyricsOffsetMs: StateFlow<Int> = _lyricsOffsetMs.asStateFlow()

    private val _translationLanguage = MutableStateFlow("en")
    val translationLanguage: StateFlow<String> = _translationLanguage.asStateFlow()

    private val _reduceAnimation = MutableStateFlow(false)
    val reduceAnimation: StateFlow<Boolean> = _reduceAnimation.asStateFlow()

    private val _reduceDynamicBlur = MutableStateFlow(false)
    val reduceDynamicBlur: StateFlow<Boolean> = _reduceDynamicBlur.asStateFlow()

    private val _liquidGlass = MutableStateFlow(true)
    val liquidGlass: StateFlow<Boolean> = _liquidGlass.asStateFlow()

    private val _replayGenres = MutableStateFlow(true)
    val replayGenres: StateFlow<Boolean> = _replayGenres.asStateFlow()

    private val _localMusicSort = MutableStateFlow(LocalMusicSort.TITLE_ASC)
    val localMusicSort: StateFlow<LocalMusicSort> = _localMusicSort.asStateFlow()

    private val _downloadedMusicSort = MutableStateFlow(LocalMusicSort.DATE_ADDED)
    val downloadedMusicSort: StateFlow<LocalMusicSort> = _downloadedMusicSort.asStateFlow()

    private val _localMusicViewType = MutableStateFlow(LibraryViewType.LIST)
    val localMusicViewType: StateFlow<LibraryViewType> = _localMusicViewType.asStateFlow()

    private val _downloadedMusicViewType = MutableStateFlow(LibraryViewType.LIST)
    val downloadedMusicViewType: StateFlow<LibraryViewType> = _downloadedMusicViewType.asStateFlow()

    private val _swipeToPlayNext = MutableStateFlow(true)
    val swipeToPlayNext: StateFlow<Boolean> = _swipeToPlayNext.asStateFlow()

    private val _listenTogetherServer = MutableStateFlow("https://bitchord-listen-together.onrender.com")
    val listenTogetherServer: StateFlow<String> = _listenTogetherServer.asStateFlow()

    private val _lastfmEnabled = MutableStateFlow(false)
    val lastfmEnabled: StateFlow<Boolean> = _lastfmEnabled.asStateFlow()

    private val _lastfmSessionKey = MutableStateFlow("")
    val lastfmSessionKey: StateFlow<String> = _lastfmSessionKey.asStateFlow()

    private val _lastfmPrimaryArtistOnly = MutableStateFlow(true)
    val lastfmPrimaryArtistOnly: StateFlow<Boolean> = _lastfmPrimaryArtistOnly.asStateFlow()

    private val _listenBrainzEnabled = MutableStateFlow(false)
    val listenBrainzEnabled: StateFlow<Boolean> = _listenBrainzEnabled.asStateFlow()

    private val _listenBrainzToken = MutableStateFlow("")
    val listenBrainzToken: StateFlow<String> = _listenBrainzToken.asStateFlow()

    private val _listenBrainzPrimaryArtistOnly = MutableStateFlow(true)
    val listenBrainzPrimaryArtistOnly: StateFlow<Boolean> = _listenBrainzPrimaryArtistOnly.asStateFlow()

    private val _scrobbleMinDuration = MutableStateFlow(30)
    val scrobbleMinDuration: StateFlow<Int> = _scrobbleMinDuration.asStateFlow()

    private val _scrobbleDelayPercent = MutableStateFlow(50)
    val scrobbleDelayPercent: StateFlow<Int> = _scrobbleDelayPercent.asStateFlow()

    private val _scrobbleDelaySeconds = MutableStateFlow(240)
    val scrobbleDelaySeconds: StateFlow<Int> = _scrobbleDelaySeconds.asStateFlow()

    private val _discordToken = MutableStateFlow("")
    val discordToken: StateFlow<String> = _discordToken.asStateFlow()

    private val _discordRpcEnabled = MutableStateFlow(false)
    val discordRpcEnabled: StateFlow<Boolean> = _discordRpcEnabled.asStateFlow()

    private val _discordShowAudioQuality = MutableStateFlow(true)
    val discordShowAudioQuality: StateFlow<Boolean> = _discordShowAudioQuality.asStateFlow()

    private val _automixPerformanceMode = MutableStateFlow(AutomixPerformanceMode.BALANCED)
    val automixPerformanceMode: StateFlow<AutomixPerformanceMode> = _automixPerformanceMode.asStateFlow()

    private val _pinnedPlaylists = MutableStateFlow<List<String>>(emptyList())
    val pinnedPlaylists: StateFlow<List<String>> = _pinnedPlaylists.asStateFlow()

    private val _librarySort = MutableStateFlow(LibrarySort.DEFAULT)
    val librarySort: StateFlow<LibrarySort> = _librarySort.asStateFlow()

    private val _audioQualityWifi = MutableStateFlow(AudioQuality.HIGH)
    val audioQualityWifi: StateFlow<AudioQuality> = _audioQualityWifi.asStateFlow()

    private val _audioQualityCellular = MutableStateFlow(AudioQuality.MEDIUM)
    val audioQualityCellular: StateFlow<AudioQuality> = _audioQualityCellular.asStateFlow()

    val scrobblingAvailable: Boolean get() = true
    val lastfmScrobbleEnabled: StateFlow<Boolean> get() = lastfmEnabled

    private val _lastfmUsername = MutableStateFlow("")
    val lastfmUsername: StateFlow<String> = _lastfmUsername.asStateFlow()

    private val _meteredConnection = MutableStateFlow(false)
    val meteredConnection: StateFlow<Boolean> = _meteredConnection.asStateFlow()

    private val _autoplay = MutableStateFlow(true)
    val autoplay: StateFlow<Boolean> = _autoplay.asStateFlow()

    private val _disableBlendEffects = MutableStateFlow(false)
    val disableBlendEffects: StateFlow<Boolean> = _disableBlendEffects.asStateFlow()

    private val _glassPerformance = MutableStateFlow(false)
    val glassPerformance: StateFlow<Boolean> = _glassPerformance.asStateFlow()

    private val _prioritizeSyllableSync = MutableStateFlow(true)
    val prioritizeSyllableSync: StateFlow<Boolean> = _prioritizeSyllableSync.asStateFlow()

    var authStore: com.theneotic.vinyltune.auth.AuthStore? = null
        private set

    var equalizerEnabled: Boolean
        get() = prefs?.getBoolean("eq_enabled", false) ?: false
        set(value) { prefs?.edit()?.putBoolean("eq_enabled", value)?.apply() }

    var equalizerProfilesJson: String
        get() = prefs?.getString("eq_profiles_json", "").orEmpty()
        set(value) { prefs?.edit()?.putString("eq_profiles_json", value)?.apply() }

    var equalizerCurrentProfileJson: String
        get() = prefs?.getString("eq_current_profile_json", "").orEmpty()
        set(value) { prefs?.edit()?.putString("eq_current_profile_json", value)?.apply() }

    var equalizerActiveProfileId: String
        get() = prefs?.getString("eq_active_profile_id", "").orEmpty()
        set(value) { prefs?.edit()?.putString("eq_active_profile_id", value)?.apply() }

    var audioBoostDb: Float
        get() = prefs?.getFloat("audio_boost_db", 0f) ?: 0f
        set(value) { prefs?.edit()?.putFloat("audio_boost_db", value)?.apply() }

    fun init(context: Context) {
        val sp = context.getSharedPreferences("vinyltune_app_settings", Context.MODE_PRIVATE)
        prefs = sp
        if (authStore == null) {
            runCatching { authStore = com.theneotic.vinyltune.auth.AuthStore(context.applicationContext) }
        }
        _smbHost.value = sp.getString("smb_host", "").orEmpty()
        _smbShare.value = sp.getString("smb_share", "").orEmpty()
        _webdavUrl.value = sp.getString("webdav_url", "").orEmpty()
        _webdavUsername.value = sp.getString("webdav_user", "").orEmpty()
        _webdavPassword.value = sp.getString("webdav_pass", "").orEmpty()
        _spotifySpdcToken.value = sp.getString("spotify_spdc", "").orEmpty()
        _canvasOverCellular.value = sp.getBoolean("canvas_cellular", false)
        _prioritizeSpotifyCanvas.value = sp.getBoolean("prioritize_spotify_canvas", false)
        val appearance = ThemeRepository.loadAppearance(context)
        _reduceAnimation.value = appearance.reduceAnimation
        _reduceDynamicBlur.value = appearance.reduceDynamicBlur
        _liquidGlass.value = appearance.liquidGlassEnabled
        _lyricsBlur.value = appearance.lyricsBlurInactive
    }

    fun setSmbConfig(host: String, share: String, basePath: String = "", user: String = "", pass: String = "") {
        _smbHost.value = host
        _smbShare.value = share
        _smbBasePath.value = basePath
        _smbUsername.value = user
        _smbPassword.value = pass
        prefs?.edit()
            ?.putString("smb_host", host)
            ?.putString("smb_share", share)
            ?.apply()
    }

    fun setWebDavConfig(url: String, user: String, pass: String) {
        _webdavUrl.value = url
        _webdavUsername.value = user
        _webdavPassword.value = pass
        prefs?.edit()
            ?.putString("webdav_url", url)
            ?.putString("webdav_user", user)
            ?.putString("webdav_pass", pass)
            ?.apply()
    }

    fun setLocalMusicSort(sort: LocalMusicSort) {
        _localMusicSort.value = sort
    }

    fun setDownloadedMusicSort(sort: LocalMusicSort) {
        _downloadedMusicSort.value = sort
    }

    fun setLocalMusicViewType(type: LibraryViewType) {
        _localMusicViewType.value = type
    }

    fun setDownloadedMusicViewType(type: LibraryViewType) {
        _downloadedMusicViewType.value = type
    }

    fun setLyricsOffsetMs(offsetMs: Int) {
        _lyricsOffsetMs.value = offsetMs
    }

    fun setTranslationLanguage(tag: String) {
        _translationLanguage.value = tag
    }

    fun syncFromAppearance(
        reduceAnim: Boolean,
        reduceBlur: Boolean,
        liquidGlass: Boolean,
        lyricsBlur: Boolean,
    ) {
        _reduceAnimation.value = reduceAnim
        _reduceDynamicBlur.value = reduceBlur
        _liquidGlass.value = liquidGlass
        _lyricsBlur.value = lyricsBlur
    }
}
