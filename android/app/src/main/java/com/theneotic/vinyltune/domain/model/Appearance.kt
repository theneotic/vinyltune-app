package com.theneotic.vinyltune.domain.model

enum class AppThemeMode {
    OLED_BLACK,
    DARK_STUDIO,
    VINTAGE_CREAM
}

enum class AccentPalette {
    VINYL_GOLD,
    NEON_CYAN,
    CRIMSON_RED,
    EMERALD_GREEN,
    SUNSET_ORANGE,
    VELVET_VIOLET
}

enum class ArtworkCornerShape(val cornerRadiusDp: Int) {
    SHARP_SLEEVE(0),
    NEO_BRUTALIST(6),
    SQUIRCLE(16),
    CIRCULAR_DISC(999)
}

data class AppearanceSettings(
    val themeMode: AppThemeMode = AppThemeMode.OLED_BLACK,
    val accentPalette: AccentPalette = AccentPalette.VINYL_GOLD,
    val artworkCornerShape: ArtworkCornerShape = ArtworkCornerShape.SQUIRCLE,
    val dynamicMonetEnabled: Boolean = true
)
