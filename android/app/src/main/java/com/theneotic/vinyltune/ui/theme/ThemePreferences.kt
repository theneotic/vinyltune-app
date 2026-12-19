package com.theneotic.vinyltune.ui.theme

import android.content.Context
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

/** Alias matching the governing VinylTune Master Build Prompt (§3.5). */
typealias AppearanceProfile = VinyltuneAppearance

enum class BaseDesignLanguage(val displayName: String, val subtitle: String) {
    MATERIAL_3_EXPRESSIVE("Material 3 Expressive", "Metrolist & ArchiveTune expressive rounded surfaces"),
    FROSTED_GLASS("Frosted Glass", "BitChord Haze translucent bars & hairline borders"),
    FLAT_MINIMAL("Flat / Minimal", "Direct Instruments calm-minimal, zero blur or elevation")
}

enum class ThemeMode(val displayName: String) {
    OLED_BLACK("OLED Pure Black"),
    DARK("Studio Dark"),
    LIGHT("Daylight Paper"),
    SYSTEM_DYNAMIC("System / Monet"),
    SCHEDULED("Scheduled (Day / Night)")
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

/** Up to 11 selectable Now-Playing layouts (§3.2). */
enum class PlayerDesignStyle(val displayName: String, val subtitle: String) {
    VINYL_TURNTABLE("Vinyl Turntable", "Rotating platter, tonearm & jacket sleeve"),
    CLASSIC_COVER("Classic Cover", "Balanced album cover, title & controls"),
    APPLE_SLEEVE("Full-Bleed Sleeve", "Edge-to-edge art over atmospheric wash"),
    MOTION_CANVAS("Motion Canvas", "Animated Apple/Spotify/Tidal canvas video"),
    COMPACT_MINI_CARD("Compact Mini-Card", "Floating centered cover card with clean controls"),
    LYRICS_FOCUS("Lyrics Split Stage", "Word-swept synced lyrics front and center"),
    QUEUE_FIRST("Queue First", "Live upcoming track queue beside compact controls"),
    AUDIOPHILE_SIGNAL("Stats & Signal Chain", "Live codec, bit depth, DAC & DSP telemetry"),
    MINIMALIST_TEXT("Minimalist Text", "Calm typography-first player with hidden chrome"),
    WAVEFORM_STAGE("Waveform Stage", "Live-animated bar waveform focal deck"),
    LANDSCAPE_SPLIT("Landscape Split", "Dual-pane cover & controls optimized for rotation"),
    AT_V11_EDITORIAL("ArchiveTune V11 Editorial", "HCT tonal sleeve, pill toolbar & expressive frame"),
    AT_V9_MORPH_DECK("ArchiveTune V9 Morph", "Bold rounded deck with morphing play/pause weights"),
    BC_DEFAULT_MESH("BitChord Glass Deck", "Full-bleed art over orbiting mesh & crisp glass controls"),
    ML_MODERN_EXPRESSIVE("Metrolist Expressive", "M3 rounded card with bold modern typography")
}

enum class VinylDiscStyle(val displayName: String) {
    CLASSIC_BLACK("Classic Wax"),
    TRANSLUCENT_GOLD("Amber Gold"),
    FROSTED_GLASS("Frosted Acrylic"),
    PICTURE_DISC("Picture Disc")
}

/** 8 selectable Now-Playing backdrop styles (§3.2). */
enum class BackdropShaderStyle(val displayName: String) {
    MESH_ORBITING_4NODE("Orbiting 4-Node Mesh"),
    CHROMATIC_WASH_15("Bottom-15% Wash Blend"),
    BLURRED_COVER_GLASS("Frosted Cover Blur"),
    PURE_BLACK_STATIC("Pure Black OLED"),
    SOLID_DYNAMIC("Solid Dynamic Color"),
    MOTION_CANVAS_BACKDROP("Animated Album Canvas"),
    STATIC_USER_IMAGE("Custom Static Image"),
    PARTICLE_AMBIENT("Ambient Particle Glow"),
    GRADIENT_DUAL_STOP("Dual-Stop Atmospheric Gradient"),
    GLOW_ORBIT_6NODE("6-Node Slow Glow Orbit")
}

enum class ScrubberStyle(val displayName: String) {
    HAIRLINE_SPRING_THIN("Hairline Spring Capsule"),
    WAVY_TURNTABLE("Expressive Wavy Bar"),
    SQUIGGLY_WAVE("Squiggly Wave (Metrolist)"),
    METRO_RAIL("Metro Train Rail (Metrolist)"),
    MINIMAL_FLAT("Minimal Precision Line"),
    GLOWING_WAVEFORM("Glowing Waveform Bar")
}

enum class NavBarStyle(val displayName: String) {
    LIQUID_GLASS_PILL("Liquid Glass Lens"),
    FLOATING_M3_DOCK("Floating Pill Dock"),
    AT_APPLE_MUSIC_SPLIT("Apple Music Split (+Search)"),
    AT_CONNECTED_MORPH("Connected Dock Morph"),
    COMPACT_EDGE("Compact Docked Bar")
}

/** Independent MiniPlayer styles (§3.2). */
enum class MiniPlayerStyle(val displayName: String) {
    FLOATING_TURNTABLE("Floating Spinning Vinyl"),
    COMPACT_BAR("Compact Sleek Bar"),
    MINIMAL_CLEAN("Minimal Chrome"),
    EXPANDABLE_DRAWER("Expandable Drawer Pill"),
    EDGE_PEEK("Edge-Peek Tab"),
    FULL_WIDTH_WAVEFORM("Full-Width Waveform"),
    BC_GLASS_PILL("BitChord Frosted Pill"),
    AT_CIRCULAR_WAVY("ArchiveTune Circular Ring"),
    ML_EXPRESSIVE_COOKIE("Metrolist Expressive Pill")
}

enum class LyricsVisualStyle(val displayName: String) {
    WORD_SWEPT_GLOW("Word-Swept Incandescent Glow"),
    VOCAL_BUBBLE_LANES("Multi-Singer Offset Lanes"),
    CLASSIC_FADE("Classic Timed Fade")
}

enum class LyricsOverlayPosition(val displayName: String) {
    FULL_SCREEN("Full Screen"),
    SIDE_PANEL("Side Panel"),
    OVER_ART("Over-Art Overlay"),
    BOTTOM_SHEET("Bottom Sheet")
}

enum class HomeSectionId(val label: String) {
    QUICK_PICKS("Quick Picks"),
    RECENTLY_PLAYED("Recently Played"),
    LIKED_SONGS("Liked Songs"),
    CHARTS("Charts & Trending"),
    NEW_RELEASES("New Releases"),
    MOODS_GENRES("Moods & Genres"),
    LISTEN_AGAIN("Listen Again"),
    FROM_LIBRARY("From Your Library"),
    INSIGHTS_CARD("Listening Insights"),
    PODCASTS("Podcasts")
}

enum class HomeGridDensity(val displayName: String) {
    LIST("List"),
    GRID_2COL("2-Column Grid"),
    GRID_3COL("3-Column Grid"),
    LARGE_CAROUSEL("Large Carousel")
}

enum class LibraryDefaultView(val displayName: String) {
    GRID("Grid"),
    LIST("List"),
    COMPACT_ROWS("Compact Rows")
}

enum class SwipeAction(val displayName: String) {
    NONE("Disabled"),
    SKIP_NEXT("Next Track"),
    SKIP_PREV("Previous Track"),
    LIKE("Toggle Like"),
    LYRICS("Open Lyrics"),
    QUEUE("Open Queue"),
    CLOSE("Close Player"),
    VOLUME_UP("Volume Up"),
    VOLUME_DOWN("Volume Down")
}

enum class TransportSlot(val label: String) {
    SHUFFLE("Shuffle"),
    REPEAT("Repeat"),
    LIKE("Like"),
    LYRICS("Lyrics"),
    QUEUE("Queue"),
    CAST("Cast / Output"),
    EQ("Equalizer / DSP"),
    SLEEP_TIMER("Sleep Timer")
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

/** One-tap full style bundles matching each source app (§3.4). */
enum class UiStylePreset(val title: String, val subtitle: String) {
    VINYLTUNE_SIGNATURE("VinylTune Default", "Direct Instruments calm-minimal, turntable & warm champagne gold"),
    APPLE_AUDIOPHILE_GLASS("BitChord Look", "Frosted glass, orbiting 4-node mesh, hairline scrubber & motion canvas"),
    METROLUX_EXPRESSIVE("Metrolist Look", "Material 3 Expressive, dynamic palette, glowing bar & vocal bubbles"),
    MINIMAL_OLED("ArchiveTune Look", "AMOLED pure black, full-bleed sleeve & compact customizable rail")
}

val DEFAULT_HOME_SECTION_ORDER: List<HomeSectionId> = listOf(
    HomeSectionId.QUICK_PICKS,
    HomeSectionId.RECENTLY_PLAYED,
    HomeSectionId.LISTEN_AGAIN,
    HomeSectionId.CHARTS,
    HomeSectionId.MOODS_GENRES,
    HomeSectionId.FROM_LIBRARY,
    HomeSectionId.INSIGHTS_CARD,
)

val DEFAULT_TRANSPORT_SLOTS: List<TransportSlot> = listOf(
    TransportSlot.SHUFFLE,
    TransportSlot.LIKE,
    TransportSlot.LYRICS,
    TransportSlot.QUEUE,
    TransportSlot.REPEAT,
)

val DEFAULT_LYRICS_PROVIDER_ORDER: List<String> = listOf(
    "BETTER_LYRICS",
    "BINIMUM",
    "UNISON",
    "LRCLIB",
    "LRC_RED",
    "YOULY_PLUS",
    "SIMP_MUSIC",
    "KUGOU",
    "GENIUS",
    "MEGALOBIZ",
    "YOUTUBE",
)

data class VinyltuneAppearance(
    // Base Design Language & Core Theme (§3.1)
    val baseDesignLanguage: BaseDesignLanguage = BaseDesignLanguage.FROSTED_GLASS,
    val themeMode: ThemeMode = ThemeMode.OLED_BLACK,
    val scheduledDarkMode: Boolean = false,
    val darkStartHour: Int = 20,
    val darkEndHour: Int = 7,
    val accentPalette: AccentPalette = AccentPalette.VINYL_GOLD,
    val customColorHex: String? = null,
    val artworkShape: ArtworkCornerShape = ArtworkCornerShape.SQUIRCLE,
    val dynamicAlbumColorsEnabled: Boolean = true,
    val wavySeekbarEnabled: Boolean = true,
    val miniPlayerGlowEnabled: Boolean = true,
    val swipeToSkipEnabled: Boolean = true,
    val blurStrength: Float = 0.8f,
    val showVolumeBar: Boolean = true,

    // Typography & Density Scale
    val appFontStyle: AppFontStyle = AppFontStyle.CLEAN_DISPLAY,
    val customFontUri: String? = null,
    val uiScale: Float = 1.0f,
    val customCornerRadiusDp: Int = 16,

    // Player & Backdrop Studio (§3.2)
    val playerDesignStyle: PlayerDesignStyle = PlayerDesignStyle.VINYL_TURNTABLE,
    val vinylDiscStyle: VinylDiscStyle = VinylDiscStyle.CLASSIC_BLACK,
    val showTonearm: Boolean = true,
    val showRpmIndicator: Boolean = true,
    val fullBleedArtwork: Boolean = false,
    val animatedCanvasEnabled: Boolean = true,
    val backdropShaderStyle: BackdropShaderStyle = BackdropShaderStyle.MESH_ORBITING_4NODE,
    val customBackdropImageUri: String? = null,
    val meshSaturationBoost: Float = 1.15f,
    val meshAutoFreezeMs: Long = 8_000L,
    val liquidGlassEnabled: Boolean = true,
    val reduceDynamicBlur: Boolean = false,
    val reduceAnimation: Boolean = false,

    // Gesture & Transport Slot Customization (§3.2)
    val swipeLeftAction: SwipeAction = SwipeAction.SKIP_NEXT,
    val swipeRightAction: SwipeAction = SwipeAction.SKIP_PREV,
    val swipeUpAction: SwipeAction = SwipeAction.LYRICS,
    val swipeDownAction: SwipeAction = SwipeAction.CLOSE,
    val transportSlots: List<TransportSlot> = DEFAULT_TRANSPORT_SLOTS,

    // Scrubber, Navigation & Chrome Modularity (§3.3)
    val scrubberStyle: ScrubberStyle = ScrubberStyle.WAVY_TURNTABLE,
    val scrubberBeatPulse: Boolean = true,
    val navBarStyle: NavBarStyle = NavBarStyle.LIQUID_GLASS_PILL,
    val visibleNavTabs: List<CustomNavTab> = listOf(CustomNavTab.HOME, CustomNavTab.EXPLORE, CustomNavTab.SEARCH, CustomNavTab.LIBRARY),
    val homeSectionOrder: List<HomeSectionId> = DEFAULT_HOME_SECTION_ORDER,
    val homeGridDensity: HomeGridDensity = HomeGridDensity.LARGE_CAROUSEL,
    val libraryDefaultView: LibraryDefaultView = LibraryDefaultView.GRID,
    val libraryGridColumns: Int = 2,
    val libraryGridPinchEnabled: Boolean = true,
    val miniPlayerStyle: MiniPlayerStyle = MiniPlayerStyle.FLOATING_TURNTABLE,

    // Home Modules (legacy bools kept synced cleanly with homeSectionOrder)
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

    // Lyrics Visual Studio (§3.2)
    val lyricsVisualStyle: LyricsVisualStyle = LyricsVisualStyle.WORD_SWEPT_GLOW,
    val lyricsOverlayPosition: LyricsOverlayPosition = LyricsOverlayPosition.BOTTOM_SHEET,
    val lyricsFontScale: Float = 1.0f,
    val lyricsLineSpacingDp: Int = 14,
    val lyricsBlurInactive: Boolean = true,
    val lyricsCardShowLogo: Boolean = true,
    val lyricsAutoTranslate: Boolean = false,
    val lyricsAutoRomanize: Boolean = false,

    // Feature Toggles ("pick what you want", §3.4)
    val enableAutomix: Boolean = false,
    val enableDiscordRpc: Boolean = true,
    val enableSpotifyIntegration: Boolean = true,
    val enableListenTogether: Boolean = true,
    val enableGoogleCast: Boolean = true,
    val enableFCast: Boolean = true,
    val enableDlna: Boolean = true,
    val enableAiTranslation: Boolean = true,
    val enableMusicRecognition: Boolean = true,
    val enableStatsDashboard: Boolean = true,
    val enableCrossfade: Boolean = true,
    val enableEqualizer: Boolean = true,
    val enabledLyricsProviders: List<String> = DEFAULT_LYRICS_PROVIDER_ORDER,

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
            baseDesignLanguage = BaseDesignLanguage.FLAT_MINIMAL,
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
            liquidGlassEnabled = false,
            reduceAnimation = false,
            reduceDynamicBlur = true,
            blurStrength = 0.35f,
        )
        UiStylePreset.APPLE_AUDIOPHILE_GLASS -> copy(
            baseDesignLanguage = BaseDesignLanguage.FROSTED_GLASS,
            themeMode = ThemeMode.DARK,
            accentPalette = AccentPalette.APPLE_RED,
            customColorHex = null,
            artworkShape = ArtworkCornerShape.ROUNDED,
            customCornerRadiusDp = 12,
            dynamicAlbumColorsEnabled = true,
            fullBleedArtwork = true,
            animatedCanvasEnabled = true,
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
            blurStrength = 0.85f,
        )
        UiStylePreset.METROLUX_EXPRESSIVE -> copy(
            baseDesignLanguage = BaseDesignLanguage.MATERIAL_3_EXPRESSIVE,
            themeMode = ThemeMode.SYSTEM_DYNAMIC,
            accentPalette = AccentPalette.NEON_CYAN,
            customColorHex = null,
            artworkShape = ArtworkCornerShape.SQUIRCLE,
            customCornerRadiusDp = 24,
            dynamicAlbumColorsEnabled = true,
            playerDesignStyle = PlayerDesignStyle.CLASSIC_COVER,
            backdropShaderStyle = BackdropShaderStyle.BLURRED_COVER_GLASS,
            scrubberStyle = ScrubberStyle.GLOWING_WAVEFORM,
            wavySeekbarEnabled = true,
            navBarStyle = NavBarStyle.FLOATING_M3_DOCK,
            miniPlayerStyle = MiniPlayerStyle.FULL_WIDTH_WAVEFORM,
            lyricsVisualStyle = LyricsVisualStyle.VOCAL_BUBBLE_LANES,
            liquidGlassEnabled = true,
            reduceAnimation = false,
            reduceDynamicBlur = false,
            blurStrength = 0.7f,
        )
        UiStylePreset.MINIMAL_OLED -> copy(
            baseDesignLanguage = BaseDesignLanguage.FLAT_MINIMAL,
            themeMode = ThemeMode.OLED_BLACK,
            accentPalette = AccentPalette.CRIMSON_VELVET,
            customColorHex = null,
            artworkShape = ArtworkCornerShape.SQUIRCLE,
            customCornerRadiusDp = 14,
            dynamicAlbumColorsEnabled = true,
            fullBleedArtwork = false,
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
        val homeOrder = JSONArray().apply { homeSectionOrder.forEach { put(it.name) } }
        val slots = JSONArray().apply { transportSlots.forEach { put(it.name) } }
        val providers = JSONArray().apply { enabledLyricsProviders.forEach { put(it) } }
        return JSONObject().apply {
            put("baseDesignLanguage", baseDesignLanguage.name)
            put("themeMode", themeMode.name)
            put("scheduledDarkMode", scheduledDarkMode)
            put("darkStartHour", darkStartHour)
            put("darkEndHour", darkEndHour)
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
            put("animatedCanvasEnabled", animatedCanvasEnabled)
            put("backdropShaderStyle", backdropShaderStyle.name)
            put("customBackdropImageUri", customBackdropImageUri ?: JSONObject.NULL)
            put("meshSaturationBoost", meshSaturationBoost.toDouble())
            put("meshAutoFreezeMs", meshAutoFreezeMs)
            put("liquidGlassEnabled", liquidGlassEnabled)
            put("reduceDynamicBlur", reduceDynamicBlur)
            put("reduceAnimation", reduceAnimation)
            put("swipeLeftAction", swipeLeftAction.name)
            put("swipeRightAction", swipeRightAction.name)
            put("swipeUpAction", swipeUpAction.name)
            put("swipeDownAction", swipeDownAction.name)
            put("transportSlots", slots)
            put("scrubberStyle", scrubberStyle.name)
            put("scrubberBeatPulse", scrubberBeatPulse)
            put("navBarStyle", navBarStyle.name)
            put("visibleNavTabs", tabs)
            put("homeSectionOrder", homeOrder)
            put("homeGridDensity", homeGridDensity.name)
            put("libraryDefaultView", libraryDefaultView.name)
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
            put("lyricsOverlayPosition", lyricsOverlayPosition.name)
            put("lyricsFontScale", lyricsFontScale.toDouble())
            put("lyricsLineSpacingDp", lyricsLineSpacingDp)
            put("lyricsBlurInactive", lyricsBlurInactive)
            put("lyricsCardShowLogo", lyricsCardShowLogo)
            put("lyricsAutoTranslate", lyricsAutoTranslate)
            put("lyricsAutoRomanize", lyricsAutoRomanize)
            put("enableAutomix", enableAutomix)
            put("enableDiscordRpc", enableDiscordRpc)
            put("enableSpotifyIntegration", enableSpotifyIntegration)
            put("enableListenTogether", enableListenTogether)
            put("enableGoogleCast", enableGoogleCast)
            put("enableFCast", enableFCast)
            put("enableDlna", enableDlna)
            put("enableAiTranslation", enableAiTranslation)
            put("enableMusicRecognition", enableMusicRecognition)
            put("enableStatsDashboard", enableStatsDashboard)
            put("enableCrossfade", enableCrossfade)
            put("enableEqualizer", enableEqualizer)
            put("enabledLyricsProviders", providers)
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

        private inline fun <reified E : Enum<E>> enumListOr(arr: JSONArray?, default: List<E>): List<E> {
            if (arr == null || arr.length() == 0) return default
            return (0 until arr.length()).mapNotNull { idx ->
                runCatching { enumValueOf<E>(arr.getString(idx)) }.getOrNull()
            }.ifEmpty { default }
        }

        fun fromJson(raw: String): VinyltuneAppearance? = runCatching {
            val j = JSONObject(raw)
            val colorHex = if (j.isNull("customColorHex")) null else j.optString("customColorHex", "").takeIf { it.isNotBlank() }
            val fontUri = if (j.isNull("customFontUri")) null else j.optString("customFontUri", "").takeIf { it.isNotBlank() }
            val backdropUri = if (j.isNull("customBackdropImageUri")) null else j.optString("customBackdropImageUri", "").takeIf { it.isNotBlank() }
            val providersArr = j.optJSONArray("enabledLyricsProviders")
            val parsedProviders = if (providersArr != null && providersArr.length() > 0) {
                (0 until providersArr.length()).mapNotNull { providersArr.optString(it).takeIf(String::isNotBlank) }
                    .ifEmpty { DEFAULT_LYRICS_PROVIDER_ORDER }
            } else DEFAULT_LYRICS_PROVIDER_ORDER

            VinyltuneAppearance(
                baseDesignLanguage = enumOr(j.optString("baseDesignLanguage"), BaseDesignLanguage.FROSTED_GLASS),
                themeMode = enumOr(j.optString("themeMode"), ThemeMode.OLED_BLACK),
                scheduledDarkMode = j.optBoolean("scheduledDarkMode", false),
                darkStartHour = j.optInt("darkStartHour", 20).coerceIn(0, 23),
                darkEndHour = j.optInt("darkEndHour", 7).coerceIn(0, 23),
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
                animatedCanvasEnabled = j.optBoolean("animatedCanvasEnabled", true),
                backdropShaderStyle = enumOr(j.optString("backdropShaderStyle"), BackdropShaderStyle.MESH_ORBITING_4NODE),
                customBackdropImageUri = backdropUri,
                meshSaturationBoost = j.optDouble("meshSaturationBoost", 1.15).toFloat().coerceIn(0.5f, 2.0f),
                meshAutoFreezeMs = j.optLong("meshAutoFreezeMs", 8_000L).coerceIn(1_000L, 60_000L),
                liquidGlassEnabled = j.optBoolean("liquidGlassEnabled", true),
                reduceDynamicBlur = j.optBoolean("reduceDynamicBlur", false),
                reduceAnimation = j.optBoolean("reduceAnimation", false),
                swipeLeftAction = enumOr(j.optString("swipeLeftAction"), SwipeAction.SKIP_NEXT),
                swipeRightAction = enumOr(j.optString("swipeRightAction"), SwipeAction.SKIP_PREV),
                swipeUpAction = enumOr(j.optString("swipeUpAction"), SwipeAction.LYRICS),
                swipeDownAction = enumOr(j.optString("swipeDownAction"), SwipeAction.CLOSE),
                transportSlots = enumListOr(j.optJSONArray("transportSlots"), DEFAULT_TRANSPORT_SLOTS),
                scrubberStyle = enumOr(j.optString("scrubberStyle"), ScrubberStyle.WAVY_TURNTABLE),
                scrubberBeatPulse = j.optBoolean("scrubberBeatPulse", true),
                navBarStyle = enumOr(j.optString("navBarStyle"), NavBarStyle.LIQUID_GLASS_PILL),
                visibleNavTabs = enumListOr(j.optJSONArray("visibleNavTabs"), listOf(CustomNavTab.HOME, CustomNavTab.EXPLORE, CustomNavTab.SEARCH, CustomNavTab.LIBRARY)),
                homeSectionOrder = enumListOr(j.optJSONArray("homeSectionOrder"), DEFAULT_HOME_SECTION_ORDER),
                homeGridDensity = enumOr(j.optString("homeGridDensity"), HomeGridDensity.LARGE_CAROUSEL),
                libraryDefaultView = enumOr(j.optString("libraryDefaultView"), LibraryDefaultView.GRID),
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
                lyricsOverlayPosition = enumOr(j.optString("lyricsOverlayPosition"), LyricsOverlayPosition.BOTTOM_SHEET),
                lyricsFontScale = j.optDouble("lyricsFontScale", 1.0).toFloat().coerceIn(0.75f, 1.6f),
                lyricsLineSpacingDp = j.optInt("lyricsLineSpacingDp", 14).coerceIn(4, 36),
                lyricsBlurInactive = j.optBoolean("lyricsBlurInactive", true),
                lyricsCardShowLogo = j.optBoolean("lyricsCardShowLogo", true),
                lyricsAutoTranslate = j.optBoolean("lyricsAutoTranslate", false),
                lyricsAutoRomanize = j.optBoolean("lyricsAutoRomanize", false),
                enableAutomix = j.optBoolean("enableAutomix", false),
                enableDiscordRpc = j.optBoolean("enableDiscordRpc", true),
                enableSpotifyIntegration = j.optBoolean("enableSpotifyIntegration", true),
                enableListenTogether = j.optBoolean("enableListenTogether", true),
                enableGoogleCast = j.optBoolean("enableGoogleCast", true),
                enableFCast = j.optBoolean("enableFCast", true),
                enableDlna = j.optBoolean("enableDlna", true),
                enableAiTranslation = j.optBoolean("enableAiTranslation", true),
                enableMusicRecognition = j.optBoolean("enableMusicRecognition", true),
                enableStatsDashboard = j.optBoolean("enableStatsDashboard", true),
                enableCrossfade = j.optBoolean("enableCrossfade", true),
                enableEqualizer = j.optBoolean("enableEqualizer", true),
                enabledLyricsProviders = parsedProviders,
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
            reduceAnim = app.reduceAnimation || app.baseDesignLanguage == BaseDesignLanguage.FLAT_MINIMAL,
            reduceBlur = app.reduceDynamicBlur || app.baseDesignLanguage == BaseDesignLanguage.FLAT_MINIMAL,
            liquidGlass = app.liquidGlassEnabled && app.baseDesignLanguage != BaseDesignLanguage.FLAT_MINIMAL,
            lyricsBlur = app.lyricsBlurInactive,
        )
        com.theneotic.vinyltune.ui.player.VinyltunePlayerHost.syncAppearanceIfInstalled(app)
    }
}
