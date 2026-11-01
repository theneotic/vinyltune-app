package com.theneotic.vinyltune.ui.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.media.MediaMetadataRetriever
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.palette.graphics.Palette
import coil.ImageLoader
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * ArchiveTune-Parity Dynamic Theme Color Extraction System.
 * Extracts vibrant, comfortable Material 3 Monet seed colors from album artwork
 * and app icon assets with tone normalization and saturation balance.
 */
object ColorExtractor {
    private val colorCache = mutableMapOf<String, Color>()
    val DefaultThemeColor = Color(0xFFED5564) // Signature ArchiveTune / Vinyltune vibrant red

    suspend fun extractPrimaryColor(context: Context, url: String?, localFilePath: String? = null): Color? = withContext(Dispatchers.IO) {
        val cacheKey = url ?: localFilePath ?: return@withContext null
        colorCache[cacheKey]?.let { return@withContext it }

        var bitmap: Bitmap? = null

        if (!url.isNullOrBlank()) {
            try {
                val loader = (context.applicationContext as? coil.ImageLoaderFactory)?.newImageLoader() ?: ImageLoader(context)
                val request = ImageRequest.Builder(context)
                    .data(url)
                    .allowHardware(false)
                    .size(128)
                    .build()
                val result = loader.execute(request)
                bitmap = (result.drawable as? BitmapDrawable)?.bitmap
            } catch (_: Exception) {}
        }

        if (bitmap == null && !localFilePath.isNullOrBlank()) {
            try {
                val file = java.io.File(localFilePath)
                if (file.exists()) {
                    val mmr = MediaMetadataRetriever()
                    try {
                        mmr.setDataSource(localFilePath)
                        val artBytes = mmr.embeddedPicture
                        if (artBytes != null) {
                            val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                            bitmap = BitmapFactory.decodeByteArray(artBytes, 0, artBytes.size, opts)
                        }
                    } finally {
                        mmr.release()
                    }
                }
            } catch (_: Exception) {}
        }

        if (bitmap == null) return@withContext null

        try {
            val extractedColor = extractThemeColorFromBitmap(bitmap)
            colorCache[cacheKey] = extractedColor
            extractedColor
        } catch (e: Exception) {
            null
        }
    }

    suspend fun extractPrimaryColorFromUrl(context: Context, url: String?): Color? = extractPrimaryColor(context, url, null)

    fun extractColorFromDrawable(context: Context, resId: Int): Color? {
        if (resId == 0) return null
        return try {
            val drawable = androidx.core.content.ContextCompat.getDrawable(context, resId) ?: return null
            val bitmap = if (drawable is BitmapDrawable && drawable.bitmap != null) {
                drawable.bitmap
            } else {
                val w = drawable.intrinsicWidth.coerceAtLeast(1)
                val h = drawable.intrinsicHeight.coerceAtLeast(1)
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val canvas = android.graphics.Canvas(bmp)
                drawable.setBounds(0, 0, canvas.width, canvas.height)
                drawable.draw(canvas)
                bmp
            }
            extractThemeColorFromBitmap(bitmap)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * ArchiveTune's exact swatch ranking and comfortable Tone 80 normalization
     */
    fun extractThemeColorFromBitmap(bitmap: Bitmap): Color {
        val palette = Palette.from(bitmap)
            .maximumColorCount(24)
            .generate()

        val allSwatches = listOfNotNull(
            palette.vibrantSwatch,
            palette.lightVibrantSwatch,
            palette.darkVibrantSwatch,
            palette.dominantSwatch,
            palette.mutedSwatch,
            palette.lightMutedSwatch,
            palette.darkMutedSwatch
        ).distinctBy { it.rgb }

        val rankedSwatches = allSwatches
            .filter { !isNearGray(it.rgb) }
            .sortedByDescending { calculateColorWeight(it) }

        val chosenSwatch = rankedSwatches.firstOrNull()
            ?: palette.dominantSwatch
            ?: palette.vibrantSwatch

        val rawColor = chosenSwatch?.rgb?.let { Color(it) } ?: DefaultThemeColor
        return ensureComfortableThemeColor(rawColor)
    }

    private fun calculateColorWeight(swatch: Palette.Swatch?): Float {
        if (swatch == null) return 0f
        val population = swatch.population.toFloat()
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(swatch.rgb, hsv)
        val saturation = hsv[1]
        val brightness = hsv[2]
        val vibrancyBonus = if (saturation > 0.3f && brightness in 0.2f..0.9f) 1.35f else 1.0f
        return population * vibrancyBonus
    }

    private fun isNearGray(colorInt: Int): Boolean {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(colorInt, hsv)
        return hsv[1] < 0.14f || hsv[2] < 0.08f
    }

    /**
     * Clamps colors to Material 3 Tone 75-80 range for comfortable dark-mode accents
     * preventing harsh oversaturated swamps or unreadable dark tones.
     */
    fun ensureComfortableThemeColor(color: Color): Color {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(color.toArgb(), hsv)
        hsv[1] = hsv[1].coerceIn(0.35f, 0.82f)
        hsv[2] = hsv[2].coerceIn(0.74f, 0.88f)
        return Color(android.graphics.Color.HSVToColor(hsv))
    }

    /**
     * Prevents blinding white or muddy black album backdrops by strictly clamping HSV channels.
     */
    fun clampToComfortableColor(colorInt: Int): Int {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(colorInt, hsv)
        hsv[1] = hsv[1].coerceAtLeast(0.32f)
        hsv[2] = hsv[2].coerceIn(0.18f, 0.50f)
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
