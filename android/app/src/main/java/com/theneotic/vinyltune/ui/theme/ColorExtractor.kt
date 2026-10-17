package com.theneotic.vinyltune.ui.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.ui.graphics.Color
import androidx.palette.graphics.Palette
import coil.ImageLoader
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object ColorExtractor {
    private val colorCache = mutableMapOf<String, Color>()

    suspend fun extractPrimaryColorFromUrl(context: Context, url: String?): Color? = withContext(Dispatchers.IO) {
        if (url.isNullOrBlank()) return@withContext null
        colorCache[url]?.let { return@withContext it }

        try {
            val loader = ImageLoader(context)
            val request = ImageRequest.Builder(context)
                .data(url)
                .allowHardware(false)
                .size(128)
                .build()
            val result = loader.execute(request)
            val bitmap = (result.drawable as? BitmapDrawable)?.bitmap ?: return@withContext null

            val palette = Palette.from(bitmap)
                .maximumColorCount(16)
                .generate()

            val swatch = palette.vibrantSwatch
                ?: palette.dominantSwatch
                ?: palette.mutedSwatch
                ?: palette.lightVibrantSwatch
                ?: palette.darkVibrantSwatch

            val extractedColor = swatch?.rgb?.let { Color(it) }
            if (extractedColor != null) {
                colorCache[url] = extractedColor
            }
            extractedColor
        } catch (e: Exception) {
            null
        }
    }

    private const val MIN_SATURATION = 0.32f
    private const val MIN_BRIGHTNESS = 0.18f
    private const val MAX_BRIGHTNESS = 0.50f

    /**
     * Prevents blinding white or muddy black album backdrops by strictly clamping HSV channels.
     */
    fun clampToComfortableColor(colorInt: Int): Int {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(colorInt, hsv)
        hsv[1] = hsv[1].coerceAtLeast(MIN_SATURATION)
        hsv[2] = hsv[2].coerceIn(MIN_BRIGHTNESS, MAX_BRIGHTNESS)
        return android.graphics.Color.HSVToColor(hsv)
    }

    fun extractAuraColors(bitmap: Bitmap): List<Int> {
        val palette = Palette.from(bitmap).generate()
        val dominant = palette.getDominantColor(android.graphics.Color.DKGRAY)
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
