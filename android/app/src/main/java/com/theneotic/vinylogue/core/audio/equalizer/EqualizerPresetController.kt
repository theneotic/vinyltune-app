package com.theneotic.vinylogue.core.audio.equalizer

import android.media.audiofx.Equalizer
import com.theneotic.vinylogue.core.logcat.GlobalLog

class EqualizerPresetController(private val equalizer: Equalizer?) {

    fun applyPreset(presetName: String) {
        val eq = equalizer ?: return
        if (!eq.enabled) eq.enabled = true

        val numBands = eq.numberOfBands.toInt()
        if (numBands < 5) return

        when (presetName.lowercase()) {
            "vintage_vinyl", "vinyl_tube" -> {
                setBand(eq, 0, 300)    // 60Hz: +3dB
                setBand(eq, 1, 150)    // 230Hz: +1.5dB
                setBand(eq, 2, 0)      // 910Hz: 0dB
                setBand(eq, 3, -100)   // 3.6kHz: -1dB
                setBand(eq, 4, -200)   // 14kHz: -2dB (analog vinyl roll-off)
                GlobalLog.append(android.util.Log.INFO, "AudioFX", "Applied Vintage Vinyl Tube Preset")
            }
            "bass_boost" -> {
                setBand(eq, 0, 600)    // +6dB
                setBand(eq, 1, 400)    // +4dB
                setBand(eq, 2, 0)
                setBand(eq, 3, 100)
                setBand(eq, 4, 100)
                GlobalLog.append(android.util.Log.INFO, "AudioFX", "Applied Deep Bass Boost Preset")
            }
            "vocal_clarity" -> {
                setBand(eq, 0, -100)
                setBand(eq, 1, 0)
                setBand(eq, 2, 400)    // +4dB
                setBand(eq, 3, 500)    // +5dB
                setBand(eq, 4, 200)
                GlobalLog.append(android.util.Log.INFO, "AudioFX", "Applied Vocal Clarity Preset")
            }
            "electronic_punch" -> {
                setBand(eq, 0, 500)    // +5dB
                setBand(eq, 1, 200)
                setBand(eq, 2, -150)
                setBand(eq, 3, 300)
                setBand(eq, 4, 500)    // +5dB
                GlobalLog.append(android.util.Log.INFO, "AudioFX", "Applied Electronic Punch Preset")
            }
            "acoustic" -> {
                setBand(eq, 0, 100)
                setBand(eq, 1, 200)
                setBand(eq, 2, 200)
                setBand(eq, 3, 300)
                setBand(eq, 4, 200)
                GlobalLog.append(android.util.Log.INFO, "AudioFX", "Applied Acoustic Warmth Preset")
            }
            "flat", "neutral" -> {
                for (i in 0 until numBands) {
                    setBand(eq, i, 0)
                }
                GlobalLog.append(android.util.Log.INFO, "AudioFX", "Applied Flat Neutral Reference Preset")
            }
            else -> {
                applyPreset("vintage_vinyl")
            }
        }
    }

    private fun setBand(eq: Equalizer, bandIndex: Int, millibels: Short) {
        if (bandIndex < eq.numberOfBands) {
            val range = eq.bandLevelRange
            val min = range[0]
            val max = range[1]
            val clamped = millibels.coerceIn(min, max)
            eq.setBandLevel(bandIndex.toShort(), clamped)
        }
    }

    private fun setBand(eq: Equalizer, bandIndex: Int, millibels: Int) {
        setBand(eq, bandIndex, millibels.toShort())
    }
}
