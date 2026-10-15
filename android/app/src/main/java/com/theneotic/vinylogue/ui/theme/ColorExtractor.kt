package com.theneotic.vinylogue.ui.theme

import android.graphics.Bitmap
import android.graphics.Color
import androidx.palette.graphics.Palette

object ColorExtractor {
    private const val MIN_SATURATION = 0.32f
    private const val MIN_BRIGHTNESS = 0.18f
    private const val MAX_BRIGHTNESS = 0.50f

    /**
     * Prevents blinding white or muddy black album backdrops by strictly clamping HSV channels.
     */
    fun clampToComfortableColor(colorInt: Int): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(colorInt, hsv)
        hsv[1] = hsv[1].coerceAtLeast(MIN_SATURATION)
        hsv[2] = hsv[2].coerceIn(MIN_BRIGHTNESS, MAX_BRIGHTNESS)
        return Color.HSVToColor(hsv)
    }

    fun extractAuraColors(bitmap: Bitmap): List<Int> {
        val palette = Palette.from(bitmap).generate()
        val dominant = palette.getDominantColor(Color.DKGRAY)
        val vibrant = palette.getVibrantColor(dominant)
        val muted = palette.getMutedColor(dominant)

        return listOf(
            clampToComfortableColor(dominant),
            clampToComfortableColor(vibrant),
            clampToComfortableColor(muted)
        )
    }

    fun extractAuraHexColors(bitmap: Bitmap): List<String> {
        return extractAuraColors(bitmap).map { String.format("#%06X", 0xFFFFFF and it) }
    }
}
