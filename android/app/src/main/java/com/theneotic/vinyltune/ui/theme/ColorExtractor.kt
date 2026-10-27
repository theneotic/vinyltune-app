package com.theneotic.vinyltune.ui.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.media.MediaMetadataRetriever
import androidx.compose.ui.graphics.Color
import androidx.palette.graphics.Palette
import coil.ImageLoader
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object ColorExtractor {
    private val colorCache = mutableMapOf<String, Color>()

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
                colorCache[cacheKey] = extractedColor
            }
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
            val palette = Palette.from(bitmap).maximumColorCount(16).generate()
            val swatch = palette.vibrantSwatch
                ?: palette.dominantSwatch
                ?: palette.mutedSwatch
                ?: palette.lightVibrantSwatch
            swatch?.rgb?.let { Color(it) }
        } catch (_: Exception) {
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