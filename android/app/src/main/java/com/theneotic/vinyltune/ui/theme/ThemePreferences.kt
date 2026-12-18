package com.theneotic.vinyltune.ui.theme

import android.content.Context
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

enum class ThemeMode(val displayName: String) {
    OLED_BLACK("OLED Pure Black"),
    DARK("Studio Dark"),
    LIGHT("Daylight Paper"),
    SYSTEM_DYNAMIC("System / Monet")
}

enum class AccentPalette(val displayName: String, val primaryColor: Color) {
    VINYL_GOLD("Champagne Gold", VinylGold),
    NEON_CYAN("Neon Cyan", NeonCyan),
    SUNSET_ORANGE("Sunset Orange", SunsetOrange),
    CRIMSON_VELVET("Crimson Velvet", CrimsonVelvet),
    EMERALD_FOREST("Emerald Forest", EmeraldForest),
    PURPLE_VELVET("Purple Velvet", PurpleVelvet),
    APPLE_RED("Audiophile Red", Color(0xFFFA2D48))
}

enum class ArtworkCornerShape(val displayName: String, val radius: Dp) {
    SQUIRCLE("Squircle", 16.dp),
    ROUNDED("Soft Sleeve", 10.dp),
    SHARP("Sharp Jacket", 2.dp),
    VINYL_DISC("Full Disc", 999.dp)
}

enum class AppFontStyle(val displayName: String) {
    SYSTEM("System Sans"),
    CLEAN_DISPLAY("Clean Display"),
    VAZIRMATN("Vazirmatn Studio"),
    SERIF_EDITORIAL("Vintage Serif"),
    MONOSPACE_TECH("Hi-Fi Mono"),
    CUSTOM_TTF("Custom Font File")
}

enum class PlayerDesignStyle(val displayName: String, val subtitle: String) {
    VINYL_TURNTABLE("Vinyl Turntable", "Rotating platter, tonearm & jacket sleeve"),
    APPLE_SLEEVE("Full-Bleed Sleeve", "Floating cover over blurred atmospheric backdrop"),
    MOTION_CANVAS("Motion Canvas", "Animated Apple/Spotify/Tidal canvas video"),
    AUDIOPHILE_SIGNAL("Signal Chain Focus", "Artwork paired with live DAC & DSP readout"),
    LYRICS_FOCUS("Lyrics Split Stage", "Word-swept synced lyrics front and center")
}

enum class VinylDiscStyle(val displayName: String) {
    CLASSIC_BLACK("Classic Wax"),
    TRANSLUCENT_GOLD("Amber Gold"),
    FROSTED_GLASS("Frosted Acrylic"),
    PICTURE_DISC("Picture Disc")
}

enum class BackdropShaderStyle(val displayName: String) {
    MESH_ORBITING_4NODE("Orbiting 4-Node Mesh"),
    CHROMATIC_WASH_15("Bottom-15% Wash Blend"),
    BLURRED_COVER_GLASS("Frosted Cover Blur"),
    PURE_BLACK_STATIC("Pure Black OLED")
}

enum class ScrubberStyle(val displayName: String) {
    HAIRLINE_SPRING_THIN("Hairline Spring Capsule"),
    WAVY_TURNTABLE("Expressive Wavy Bar"),
    MINIMAL_FLAT("Minimal Precision Line"),
    GLOWING_WAVEFORM("Glowing Waveform Bar")
}

enum class NavBarStyle(val displayName: String) {
    LIQUID_GLASS_PILL("Liquid Glass Lens"),
    FLOATING_M3_DOCK("Floating Pill Dock"),
    COMPACT_EDGE("Compact Docked Bar")
}

enum class MiniPlayerStyle(val displayName: String) {
    FLOATING_TURNTABLE("Floating Spinning Vinyl"),
    COMPACT_BAR("Compact Sleek Bar"),
    MINIMAL_CLEAN("Minimal Chrome")
}

enum class LyricsVisualStyle(val displayName: String) {
    WORD_SWEPT_GLOW("Word-Swept Incandescent Glow"),
    VOCAL_BUBBLE_LANES("Multi-Singer Offset Lanes"),
    CLASSIC_FADE("Classic Timed Fade")
}

enum class AodClockStyle(val displayName: String) {
    DIGITAL("Modern Digital"),
    MINIMAL("Minimal Slim"),
    ANALOG_DIAL("Turntable Dial"),
    HIDDEN("Artwork Only")
}

enum class CustomNavTab(val label: String) {
    HOME("Home"),
    EXPLORE("Explore"),
    SEARCH("Search"),
    LIBRARY("Library"),
    STATS("Replay")
}

enum class UiStylePreset(val title: String, val subtitle: String) {
    VINYLTUNE_SIGNATURE("Vinyltune Signature", "OLED black, spinning vinyl, champagne gold & wavy bar"),
    APPLE_AUDIOPHILE_GLASS("Audiophile Liquid Glass", "Orbiting mesh, hairline spring scrubber & liquid glass pill"),
    METROLUX_EXPRESSIVE("Matugen Expressive", "Dynamic wallpaper palette, vibrant blur & vocal bubbles"),
    MINIMAL_OLED("Pure Minimal Studio", "Zero distraction pure black, reduced motion & slim rail")
}

data class VinyltuneAppearance(
    // Core existing fields (backwards compatible)
    val themeMode: ThemeMode = ThemeMode.OLED_BLACK,
    val accentPalette: AccentPalette = AccentPalette.VINYL_GOLD,
    val customColorHex: String? = null,
    val artworkShape: ArtworkCornerShape = ArtworkCornerShape.SQUIRCLE,
    val dynamicAlbumColorsEnabled: Boolean = true,
    val wavySeekbarEnabled: Boolean = true,
    val miniPlayerGlowEnabled: Boolean = true,
    val swipeToSkipEnabled: Boolean = true,
    val blurStrength: Float = 0.8f,
    val showVolumeBar: Boolean = true,

    // Typography & Scale
    val appFontStyle: AppFontStyle = AppFontStyle.CLEAN_DISPLAY,
    val customFontUri: String? = null,
    val uiScale: Float = 1.0f,
    val customCornerRadiusDp: Int = 16,

    // Player & Visual Backdrop Studio
    val playerDesignStyle: PlayerDesignStyle = PlayerDesignStyle.VINYL_TURNTABLE,
    val vinylDiscStyle: VinylDiscStyle = VinylDiscStyle.CLASSIC_BLACK,
    val showTonearm: Boolean = true,
    val showRpmIndicator: Boolean = true,
    val fullBleedArtwork: Boolean = false,
    val backdropShaderStyle: BackdropShaderStyle = BackdropShaderStyle.MESH_ORBITING_4NODE,
    val meshSaturationBoost: Float = 1.15f,
    val meshAutoFreezeMs: Long = 8_000L,
    val liquidGlassEnabled: Boolean = true,
    val reduceDynamicBlur: Boolean = false,
    val reduceAnimation: Boolean = false,

    // Scrubber, Navigation & Chrome Modularity
    val scrubberStyle: ScrubberStyle = ScrubberStyle.WAVY_TURNTABLE,
    val scrubberBeatPulse: Boolean = true,
    val navBarStyle: NavBarStyle = NavBarStyle.LIQUID_GLASS_PILL,
    val visibleNavTabs: List<CustomNavTab> = listOf(CustomNavTab.HOME, CustomNavTab.EXPLORE, CustomNavTab.LIBRARY),
    val libraryGridColumns: Int = 2,
    val libraryGridPinchEnabled: Boolean = true,
    val miniPlayerStyle: MiniPlayerStyle = MiniPlayerStyle.FLOATING_TURNTABLE,

    // Home Modules ("what should be there")
    val showHomeQuickPicks: Boolean = true,
    val showHomeRecentPlays: Boolean = true,
    val showHomeTopPicksCanvas: Boolean = true,
    val showHomeMoodsGenres: Boolean = true,
    val showHomeInsightsCard: Boolean = true,
    val showHomePodcasts: Boolean = false,

    // Player Buttons & Telemetry Toggles
    val showNerdStatsBadge: Boolean = true,
    val showBestPartBadge: Boolean = true,
    val showListenTogetherButton: Boolean = true,
    val showCastButton: Boolean = true,
    val showLyricsButton: Boolean = true,
    val showQueueButton: Boolean = true,
    val hideStatusBarInPlayer: Boolean = false,
    val blockScreenshots: Boolean = false,

    // Lyrics Visual Studio
    val lyricsVisualStyle: LyricsVisualStyle = LyricsVisualStyle.WORD_SWEPT_GLOW,
    val lyricsFontScale: Float = 1.0f,
    val lyricsLineSpacingDp: Int = 14,
    val lyricsBlurInactive: Boolean = true,
    val lyricsCardShowLogo: Boolean = true,
    val lyricsAutoTranslate: Boolean = false,
    val lyricsAutoRomanize: Boolean = false,

    // AOD Turntable Studio
    val aodEnabled: Boolean = true,
    val aodClockStyle: AodClockStyle = AodClockStyle.DIGITAL,
    val aodShowBattery: Boolean = true,
    val aodShowLyricTicker: Boolean = true,
    val aodPixelShift: Boolean = true,
    val aodProximityBlackout: Boolean = true,
    val aodShakeToUnlock: Boolean = false,
    val aodAutoStartScreenOff: Boolean = false,
    val aodBrightness: Float = 0.45f,

    // Interaction & Performance
    val hapticsEnabled: Boolean = true,
    val highRefreshRate120Hz: Boolean = true,
    val iosHeldContextMenus: Boolean = true,
    val syncGlanceWidgetTheme: Boolean = true,
) {
    fun applyPreset(preset: UiStylePreset): VinyltuneAppearance = when (preset) {
        UiStylePreset.VINYLTUNE_SIGNATURE -> copy(
            themeMode = ThemeMode.OLED_BLACK,
            accentPalette = AccentPalette.VINYL_GOLD,
            customColorHex = null,
            artworkShape = ArtworkCornerShape.SQUIRCLE,
            customCornerRadiusDp = 16,
            dynamicAlbumColorsEnabled = true,
            playerDesignStyle = PlayerDesignStyle.VINYL_TURNTABLE,
            vinylDiscStyle = VinylDiscStyle.CLASSIC_BLACK,
            showTonearm = true,
            backdropShaderStyle = BackdropShaderStyle.CHROMATIC_WASH_15,
            scrubberStyle = ScrubberStyle.WAVY_TURNTABLE,
            wavySeekbarEnabled = true,
            navBarStyle = NavBarStyle.FLOATING_M3_DOCK,
            miniPlayerStyle = MiniPlayerStyle.FLOATING_TURNTABLE,
            miniPlayerGlowEnabled = true,
            liquidGlassEnabled = true,
            reduceAnimation = false,
            reduceDynamicBlur = false,
        )
        UiStylePreset.APPLE_AUDIOPHILE_GLASS -> copy(
            themeMode = ThemeMode.DARK,
            accentPalette = AccentPalette.APPLE_RED,
            customColorHex = null,
            artworkShape = ArtworkCornerShape.ROUNDED,
            customCornerRadiusDp = 12,
            dynamicAlbumColorsEnabled = true,
            fullBleedArtwork = true,
            playerDesignStyle = PlayerDesignStyle.MOTION_CANVAS,
            backdropShaderStyle = BackdropShaderStyle.MESH_ORBITING_4NODE,
            scrubberStyle = ScrubberStyle.HAIRLINE_SPRING_THIN,
            wavySeekbarEnabled = false,
            navBarStyle = NavBarStyle.LIQUID_GLASS_PILL,
            miniPlayerStyle = MiniPlayerStyle.COMPACT_BAR,
            lyricsVisualStyle = LyricsVisualStyle.WORD_SWEPT_GLOW,
            lyricsBlurInactive = true,
            liquidGlassEnabled = true,
            iosHeldContextMenus = true,
            reduceAnimation = false,
            reduceDynamicBlur = false,
        )
        UiStylePreset.METROLUX_EXPRESSIVE -> copy(
            themeMode = ThemeMode.SYSTEM_DYNAMIC,
            accentPalette = AccentPalette.NEON_CYAN,
            customColorHex = null,
            artworkShape = ArtworkCornerShape.SQUIRCLE,
            customCornerRadiusDp = 22,
            dynamicAlbumColorsEnabled = true,
            playerDesignStyle = PlayerDesignStyle.AUDIOPHILE_SIGNAL,
            backdropShaderStyle = BackdropShaderStyle.BLURRED_COVER_GLASS,
            scrubberStyle = ScrubberStyle.GLOWING_WAVEFORM,
            wavySeekbarEnabled = true,
            navBarStyle = NavBarStyle.FLOATING_M3_DOCK,
            miniPlayerStyle = MiniPlayerStyle.FLOATING_TURNTABLE,
            lyricsVisualStyle = LyricsVisualStyle.VOCAL_BUBBLE_LANES,
            liquidGlassEnabled = true,
            reduceAnimation = false,
        )
        UiStylePreset.MINIMAL_OLED -> copy(
            themeMode = ThemeMode.OLED_BLACK,
            accentPalette = AccentPalette.VINYL_GOLD,
            customColorHex = null,
            artworkShape = ArtworkCornerShape.SHARP,
            customCornerRadiusDp = 4,
            dynamicAlbumColorsEnabled = false,
            playerDesignStyle = PlayerDesignStyle.APPLE_SLEEVE,
            backdropShaderStyle = BackdropShaderStyle.PURE_BLACK_STATIC,
            scrubberStyle = ScrubberStyle.MINIMAL_FLAT,
            wavySeekbarEnabled = false,
            navBarStyle = NavBarStyle.COMPACT_EDGE,
            miniPlayerStyle = MiniPlayerStyle.MINIMAL_CLEAN,
            miniPlayerGlowEnabled = false,
            liquidGlassEnabled = false,
            reduceAnimation = true,
            reduceDynamicBlur = true,
            blurStrength = 0f,
        )
    }

    fun exportJson(): String {
        val tabs = JSONArray().apply { visibleNavTabs.forEach { put(it.name) } }
        return JSONObject().apply {
            put("themeMode", themeMode.name)
            put("accentPalette", accentPalette.name)
            put("customColorHex", customColorHex ?: JSONObject.NULL)
            put("artworkShape", artworkShape.name)
            put("dynamicAlbumColorsEnabled", dynamicAlbumColorsEnabled)
            put("wavySeekbarEnabled", wavySeekbarEnabled)
            put("miniPlayerGlowEnabled", miniPlayerGlowEnabled)
            put("swipeToSkipEnabled", swipeToSkipEnabled)
            put("blurStrength", blurStrength.toDouble())
            put("showVolumeBar", showVolumeBar)
            put("appFontStyle", appFontStyle.name)
            put("customFontUri", customFontUri ?: JSONObject.NULL)
            put("uiScale", uiScale.toDouble())
            put("customCornerRadiusDp", customCornerRadiusDp)
            put("playerDesignStyle", playerDesignStyle.name)
            put("vinylDiscStyle", vinylDiscStyle.name)
            put("showTonearm", showTonearm)
            put("showRpmIndicator", showRpmIndicator)
            put("fullBleedArtwork", fullBleedArtwork)
            put("backdropShaderStyle", backdropShaderStyle.name)
            put("meshSaturationBoost", meshSaturationBoost.toDouble())
            put("meshAutoFreezeMs", meshAutoFreezeMs)
            put("liquidGlassEnabled", liquidGlassEnabled)
            put("reduceDynamicBlur", reduceDynamicBlur)
            put("reduceAnimation", reduceAnimation)
            put("scrubberStyle", scrubberStyle.name)
            put("scrubberBeatPulse", scrubberBeatPulse)
            put("navBarStyle", navBarStyle.name)
            put("visibleNavTabs", tabs)
            put("libraryGridColumns", libraryGridColumns)
            put("libraryGridPinchEnabled", libraryGridPinchEnabled)
            put("miniPlayerStyle", miniPlayerStyle.name)
            put("showHomeQuickPicks", showHomeQuickPicks)
            put("showHomeRecentPlays", showHomeRecentPlays)
            put("showHomeTopPicksCanvas", showHomeTopPicksCanvas)
            put("showHomeMoodsGenres", showHomeMoodsGenres)
            put("showHomeInsightsCard", showHomeInsightsCard)
            put("showHomePodcasts", showHomePodcasts)
            put("showNerdStatsBadge", showNerdStatsBadge)
            put("showBestPartBadge", showBestPartBadge)
            put("showListenTogetherButton", showListenTogetherButton)
            put("showCastButton", showCastButton)
            put("showLyricsButton", showLyricsButton)
            put("showQueueButton", showQueueButton)
            put("hideStatusBarInPlayer", hideStatusBarInPlayer)
            put("blockScreenshots", blockScreenshots)
            put("lyricsVisualStyle", lyricsVisualStyle.name)
            put("lyricsFontScale", lyricsFontScale.toDouble())
            put("lyricsLineSpacingDp", lyricsLineSpacingDp)
            put("lyricsBlurInactive", lyricsBlurInactive)
            put("lyricsCardShowLogo", lyricsCardShowLogo)
            put("lyricsAutoTranslate", lyricsAutoTranslate)
            put("lyricsAutoRomanize", lyricsAutoRomanize)
            put("aodEnabled", aodEnabled)
            put("aodClockStyle", aodClockStyle.name)
            put("aodShowBattery", aodShowBattery)
            put("aodShowLyricTicker", aodShowLyricTicker)
            put("aodPixelShift", aodPixelShift)
            put("aodProximityBlackout", aodProximityBlackout)
            put("aodShakeToUnlock", aodShakeToUnlock)
            put("aodAutoStartScreenOff", aodAutoStartScreenOff)
            put("aodBrightness", aodBrightness.toDouble())
            put("hapticsEnabled", hapticsEnabled)
            put("highRefreshRate120Hz", highRefreshRate120Hz)
            put("iosHeldContextMenus", iosHeldContextMenus)
            put("syncGlanceWidgetTheme", syncGlanceWidgetTheme)
        }.toString(2)
    }

    companion object {
        private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
            name?.let { runCatching { enumValueOf<E>(it) }.getOrNull() } ?: default

        fun fromJson(raw: String): VinyltuneAppearance? = runCatching {
            val j = JSONObject(raw)
            val tabsArr = j.optJSONArray("visibleNavTabs")
            val parsedTabs = if (tabsArr != null && tabsArr.length() > 0) {
                (0 until tabsArr.length()).mapNotNull { idx ->
                    runCatching { CustomNavTab.valueOf(tabsArr.getString(idx)) }.getOrNull()
                }.ifEmpty { listOf(CustomNavTab.HOME, CustomNavTab.EXPLORE, CustomNavTab.LIBRARY) }
            } else {
                listOf(CustomNavTab.HOME, CustomNavTab.EXPLORE, CustomNavTab.LIBRARY)
            }
            val colorHex = if (j.isNull("customColorHex")) null else j.optString("customColorHex", "").takeIf { it.isNotBlank() }
            val fontUri = if (j.isNull("customFontUri")) null else j.optString("customFontUri", "").takeIf { it.isNotBlank() }

            VinyltuneAppearance(
                themeMode = enumOr(j.optString("themeMode"), ThemeMode.OLED_BLACK),
                accentPalette = enumOr(j.optString("accentPalette"), AccentPalette.VINYL_GOLD),
                customColorHex = colorHex,
                artworkShape = enumOr(j.optString("artworkShape"), ArtworkCornerShape.SQUIRCLE),
                dynamicAlbumColorsEnabled = j.optBoolean("dynamicAlbumColorsEnabled", true),
                wavySeekbarEnabled = j.optBoolean("wavySeekbarEnabled", true),
                miniPlayerGlowEnabled = j.optBoolean("miniPlayerGlowEnabled", true),
                swipeToSkipEnabled = j.optBoolean("swipeToSkipEnabled", true),
                blurStrength = j.optDouble("blurStrength", 0.8).toFloat().coerceIn(0f, 1f),
                showVolumeBar = j.optBoolean("showVolumeBar", true),
                appFontStyle = enumOr(j.optString("appFontStyle"), AppFontStyle.CLEAN_DISPLAY),
                customFontUri = fontUri,
                uiScale = j.optDouble("uiScale", 1.0).toFloat().coerceIn(0.85f, 1.2f),
                customCornerRadiusDp = j.optInt("customCornerRadiusDp", 16).coerceIn(0, 32),
                playerDesignStyle = enumOr(j.optString("playerDesignStyle"), PlayerDesignStyle.VINYL_TURNTABLE),
                vinylDiscStyle = enumOr(j.optString("vinylDiscStyle"), VinylDiscStyle.CLASSIC_BLACK),
                showTonearm = j.optBoolean("showTonearm", true),
                showRpmIndicator = j.optBoolean("showRpmIndicator", true),
                fullBleedArtwork = j.optBoolean("fullBleedArtwork", false),
                backdropShaderStyle = enumOr(j.optString("backdropShaderStyle"), BackdropShaderStyle.MESH_ORBITING_4NODE),
                meshSaturationBoost = j.optDouble("meshSaturationBoost", 1.15).toFloat().coerceIn(0.5f, 2.0f),
                meshAutoFreezeMs = j.optLong("meshAutoFreezeMs", 8_000L).coerceIn(1_000L, 60_000L),
                liquidGlassEnabled = j.optBoolean("liquidGlassEnabled", true),
                reduceDynamicBlur = j.optBoolean("reduceDynamicBlur", false),
                reduceAnimation = j.optBoolean("reduceAnimation", false),
                scrubberStyle = enumOr(j.optString("scrubberStyle"), ScrubberStyle.WAVY_TURNTABLE),
                scrubberBeatPulse = j.optBoolean("scrubberBeatPulse", true),
                navBarStyle = enumOr(j.optString("navBarStyle"), NavBarStyle.LIQUID_GLASS_PILL),
                visibleNavTabs = parsedTabs,
                libraryGridColumns = j.optInt("libraryGridColumns", 2).coerceIn(1, 4),
                libraryGridPinchEnabled = j.optBoolean("libraryGridPinchEnabled", true),
                miniPlayerStyle = enumOr(j.optString("miniPlayerStyle"), MiniPlayerStyle.FLOATING_TURNTABLE),
                showHomeQuickPicks = j.optBoolean("showHomeQuickPicks", true),
                showHomeRecentPlays = j.optBoolean("showHomeRecentPlays", true),
                showHomeTopPicksCanvas = j.optBoolean("showHomeTopPicksCanvas", true),
                showHomeMoodsGenres = j.optBoolean("showHomeMoodsGenres", true),
                showHomeInsightsCard = j.optBoolean("showHomeInsightsCard", true),
                showHomePodcasts = j.optBoolean("showHomePodcasts", false),
                showNerdStatsBadge = j.optBoolean("showNerdStatsBadge", true),
                showBestPartBadge = j.optBoolean("showBestPartBadge", true),
                showListenTogetherButton = j.optBoolean("showListenTogetherButton", true),
                showCastButton = j.optBoolean("showCastButton", true),
                showLyricsButton = j.optBoolean("showLyricsButton", true),
                showQueueButton = j.optBoolean("showQueueButton", true),
                hideStatusBarInPlayer = j.optBoolean("hideStatusBarInPlayer", false),
                blockScreenshots = j.optBoolean("blockScreenshots", false),
                lyricsVisualStyle = enumOr(j.optString("lyricsVisualStyle"), LyricsVisualStyle.WORD_SWEPT_GLOW),
                lyricsFontScale = j.optDouble("lyricsFontScale", 1.0).toFloat().coerceIn(0.75f, 1.6f),
                lyricsLineSpacingDp = j.optInt("lyricsLineSpacingDp", 14).coerceIn(4, 36),
                lyricsBlurInactive = j.optBoolean("lyricsBlurInactive", true),
                lyricsCardShowLogo = j.optBoolean("lyricsCardShowLogo", true),
                lyricsAutoTranslate = j.optBoolean("lyricsAutoTranslate", false),
                lyricsAutoRomanize = j.optBoolean("lyricsAutoRomanize", false),
                aodEnabled = j.optBoolean("aodEnabled", true),
                aodClockStyle = enumOr(j.optString("aodClockStyle"), AodClockStyle.DIGITAL),
                aodShowBattery = j.optBoolean("aodShowBattery", true),
                aodShowLyricTicker = j.optBoolean("aodShowLyricTicker", true),
                aodPixelShift = j.optBoolean("aodPixelShift", true),
                aodProximityBlackout = j.optBoolean("aodProximityBlackout", true),
                aodShakeToUnlock = j.optBoolean("aodShakeToUnlock", false),
                aodAutoStartScreenOff = j.optBoolean("aodAutoStartScreenOff", false),
                aodBrightness = j.optDouble("aodBrightness", 0.45).toFloat().coerceIn(0.1f, 1.0f),
                hapticsEnabled = j.optBoolean("hapticsEnabled", true),
                highRefreshRate120Hz = j.optBoolean("highRefreshRate120Hz", true),
                iosHeldContextMenus = j.optBoolean("iosHeldContextMenus", true),
                syncGlanceWidgetTheme = j.optBoolean("syncGlanceWidgetTheme", true),
            )
        }.getOrNull()
    }
}

val LocalAppearance = compositionLocalOf { VinyltuneAppearance() }

object ThemeRepository {
    private const val PREFS_NAME = "vinyltune_theme_prefs"
    private const val KEY_JSON = "appearance_studio_json"

    fun loadAppearance(context: Context): VinyltuneAppearance {
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        sp.getString(KEY_JSON, null)?.let { jsonStr ->
            VinyltuneAppearance.fromJson(jsonStr)?.let { return it }
        }
        val modeStr = sp.getString("theme_mode", ThemeMode.OLED_BLACK.name) ?: ThemeMode.OLED_BLACK.name
        val paletteStr = sp.getString("accent_palette", AccentPalette.VINYL_GOLD.name) ?: AccentPalette.VINYL_GOLD.name
        val shapeStr = sp.getString("artwork_shape", ArtworkCornerShape.SQUIRCLE.name) ?: ArtworkCornerShape.SQUIRCLE.name

        return VinyltuneAppearance(
            themeMode = runCatching { ThemeMode.valueOf(modeStr) }.getOrDefault(ThemeMode.OLED_BLACK),
            accentPalette = runCatching { AccentPalette.valueOf(paletteStr) }.getOrDefault(AccentPalette.VINYL_GOLD),
            customColorHex = sp.getString("custom_color_hex", null),
            artworkShape = runCatching { ArtworkCornerShape.valueOf(shapeStr) }.getOrDefault(ArtworkCornerShape.SQUIRCLE),
            dynamicAlbumColorsEnabled = sp.getBoolean("dynamic_colors", true),
            wavySeekbarEnabled = sp.getBoolean("wavy_seekbar", true),
            miniPlayerGlowEnabled = sp.getBoolean("mini_player_glow", true),
            swipeToSkipEnabled = sp.getBoolean("swipe_to_skip", true),
            blurStrength = sp.getFloat("blur_strength", 0.8f),
            showVolumeBar = sp.getBoolean("show_volume_bar", true),
        )
    }

    fun saveAppearance(context: Context, app: VinyltuneAppearance) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_JSON, app.exportJson())
            .putString("theme_mode", app.themeMode.name)
            .putString("accent_palette", app.accentPalette.name)
            .putString("custom_color_hex", app.customColorHex)
            .putString("artwork_shape", app.artworkShape.name)
            .putBoolean("dynamic_colors", app.dynamicAlbumColorsEnabled)
            .putBoolean("wavy_seekbar", app.wavySeekbarEnabled)
            .putBoolean("mini_player_glow", app.miniPlayerGlowEnabled)
            .putBoolean("swipe_to_skip", app.swipeToSkipEnabled)
            .putFloat("blur_strength", app.blurStrength)
            .putBoolean("show_volume_bar", app.showVolumeBar)
            .apply()
        com.theneotic.vinyltune.data.settings.AppSettings.syncFromAppearance(
            reduceAnim = app.reduceAnimation,
            reduceBlur = app.reduceDynamicBlur,
            liquidGlass = app.liquidGlassEnabled,
            lyricsBlur = app.lyricsBlurInactive,
        )
        com.theneotic.vinyltune.ui.player.VinyltunePlayerHost.syncAppearanceIfInstalled(app)
    }
}
