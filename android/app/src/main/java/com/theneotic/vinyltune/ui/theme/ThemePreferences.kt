package com.theneotic.vinyltune.ui.theme

import android.content.Context
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class ThemeMode {
    OLED_BLACK,
    DARK,
    LIGHT
}

enum class AccentPalette(val displayName: String, val primaryColor: Color) {
    VINYL_GOLD("Champagne Gold", VinylGold),
    NEON_CYAN("Neon Cyan", NeonCyan),
    SUNSET_ORANGE("Sunset Orange", SunsetOrange),
    CRIMSON_VELVET("Crimson Velvet", CrimsonVelvet),
    EMERALD_FOREST("Emerald Forest", EmeraldForest),
    PURPLE_VELVET("Purple Velvet", PurpleVelvet)
}

enum class ArtworkCornerShape(val displayName: String, val radius: Dp) {
    SQUIRCLE("Squircle", 14.dp),
    ROUNDED("Rounded", 8.dp),
    SHARP("Sharp", 2.dp),
    VINYL_DISC("Full Disc", 999.dp)
}

data class VinyltuneAppearance(
    val themeMode: ThemeMode = ThemeMode.OLED_BLACK,
    val accentPalette: AccentPalette = AccentPalette.VINYL_GOLD,
    val customColorHex: String? = null,
    val artworkShape: ArtworkCornerShape = ArtworkCornerShape.SQUIRCLE,
    val dynamicAlbumColorsEnabled: Boolean = true,
    val wavySeekbarEnabled: Boolean = true,
    val miniPlayerGlowEnabled: Boolean = true,
    val swipeToSkipEnabled: Boolean = true,
    val blurStrength: Float = 0.8f,
    val showVolumeBar: Boolean = true
)

val LocalAppearance = compositionLocalOf { VinyltuneAppearance() }

object ThemeRepository {
    private const val PREFS_NAME = "vinyltune_theme_prefs"

    fun loadAppearance(context: Context): VinyltuneAppearance {
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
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
            showVolumeBar = sp.getBoolean("show_volume_bar", true)
        )
    }

    fun saveAppearance(context: Context, app: VinyltuneAppearance) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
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
    }
}
