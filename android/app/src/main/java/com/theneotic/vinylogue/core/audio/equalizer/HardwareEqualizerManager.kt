package com.theneotic.vinylogue.core.audio.equalizer

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer

class HardwareEqualizerManager(private val audioSessionId: Int) {

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null

    init {
        try {
            equalizer = Equalizer(0, audioSessionId).apply { enabled = true }
            bassBoost = BassBoost(0, audioSessionId).apply { enabled = true }
            virtualizer = Virtualizer(0, audioSessionId).apply { enabled = true }
        } catch (_: Exception) {}
    }

    fun applyVintageVinylPreset() {
        equalizer?.let { eq ->
            // Emulate classic warm RIAA equalization curve (boost warm bass, slight mid dip, soft treble roll-off)
            val bands = eq.numberOfBands
            if (bands >= 5) {
                eq.setBandLevel(0, 300)   // 60Hz: +3dB warm low-end
                eq.setBandLevel(1, 150)   // 230Hz: +1.5dB body
                eq.setBandLevel(2, -50)   // 910Hz: -0.5dB mid clarity
                eq.setBandLevel(3, 100)   // 3kHz: +1dB presence
                eq.setBandLevel(4, -150)  // 14kHz: -1.5dB high-frequency roll-off (analog warmth)
            }
        }
        bassBoost?.setStrength(250.toShort()) // Gentle low-end warmth
        virtualizer?.setStrength(150.toShort()) // Subtle acoustic soundstage widening
    }

    fun setPreset(name: String) {
        val controller = EqualizerPresetController(equalizer)
        controller.applyPreset(name)
    }

    fun setFlatPreset() {
        equalizer?.let { eq ->
            val bands = eq.numberOfBands
            for (i in 0 until bands) {
                eq.setBandLevel(i.toShort(), 0)
            }
        }
        bassBoost?.setStrength(0.toShort())
        virtualizer?.setStrength(0.toShort())
    }

    fun release() {
        equalizer?.release()
        bassBoost?.release()
        virtualizer?.release()
    }
}
