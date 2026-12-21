package com.theneotic.vinyltune.vinyl.palette

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class VinylPaletteColors(
    val dominant: Color = Color(0xFF9C4D2F),
    val secondary: Color = Color(0xFFD4AF37),
    val glow: Color = Color(0xFFFF6B3D),
    val labelBg: Color = Color(0xFF1F1612),
)

/**
 * Extracts vibrant vinyl pressing colors from album artwork off the main thread
 * with luminance clamping so dark wax never turns invisible or blows out.
 */
object AlbumVinylPalette {
    suspend fun extract(bitmap: Bitmap?): VinylPaletteColors = withContext(Dispatchers.Default) {
        if (bitmap == null || bitmap.isRecycled) return@withContext VinylPaletteColors()
        runCatching {
            val palette = Palette.from(bitmap).maximumColorCount(16).generate()
            val domInt = palette.getVibrantColor(
                palette.getDominantColor(0xFF9C4D2F.toInt())
            )
            val secInt = palette.getLightVibrantColor(
                palette.getMutedColor(0xFFD4AF37.toInt())
            )
            val glowInt = palette.getVibrantColor(domInt)
            val darkInt = palette.getDarkMutedColor(0xFF1F1612.toInt())
            VinylPaletteColors(
                dominant = clampBrightness(Color(domInt), min = 0.22f, max = 0.85f),
                secondary = clampBrightness(Color(secInt), min = 0.30f, max = 0.92f),
                glow = clampBrightness(Color(glowInt), min = 0.42f, max = 0.95f),
                labelBg = clampBrightness(Color(darkInt), min = 0.08f, max = 0.32f),
            )
        }.getOrDefault(VinylPaletteColors())
    }

    private fun clampBrightness(color: Color, min: Float, max: Float): Color {
        val lum = (0.2126f * color.red + 0.7152f * color.green + 0.0722f * color.blue).coerceAtLeast(0.001f)
        val target = lum.coerceIn(min, max)
        val scale = target / lum
        return Color(
            red = (color.red * scale).coerceIn(0f, 1f),
            green = (color.green * scale).coerceIn(0f, 1f),
            blue = (color.blue * scale).coerceIn(0f, 1f),
            alpha = 1f,
        )
    }
}
