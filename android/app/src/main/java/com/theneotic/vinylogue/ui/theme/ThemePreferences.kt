package com.theneotic.vinylogue.ui.theme

import androidx.compose.runtime.Composable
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

data class VinylogueAppearance(
    val themeMode: ThemeMode = ThemeMode.OLED_BLACK,
    val accentPalette: AccentPalette = AccentPalette.VINYL_GOLD,
    val artworkShape: ArtworkCornerShape = ArtworkCornerShape.SQUIRCLE,
    val dynamicAlbumColorsEnabled: Boolean = true,
    val wavySeekbarEnabled: Boolean = true
)

val LocalAppearance = compositionLocalOf { VinylogueAppearance() }
