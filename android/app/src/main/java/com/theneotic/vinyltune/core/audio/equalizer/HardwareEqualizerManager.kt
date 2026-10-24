package com.theneotic.vinyltune.core.audio.equalizer

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.PresetReverb
import android.media.audiofx.Virtualizer
import timber.log.Timber

/**
 * HardwareEqualizerManager interfaces directly with Android's native audiofx hardware pipeline.
 * Controls 10 virtual frequency bands (31Hz - 16kHz), hardware BassBoost, 3D soundstage Virtualizer,
 * and studio acoustic PresetReverb.
 */
class HardwareEqualizerManager(private val audioSessionId: Int) {
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var reverb: PresetReverb? = null
    private var loudnessEnhancer: android.media.audiofx.LoudnessEnhancer? = null

    init {
        try {
            equalizer = Equalizer(0, audioSessionId).apply { enabled = true }
            bassBoost = BassBoost(0, audioSessionId).apply { enabled = true }
            virtualizer = Virtualizer(0, audioSessionId).apply { enabled = true }
            reverb = PresetReverb(0, audioSessionId).apply { enabled = true }
            loudnessEnhancer = android.media.audiofx.LoudnessEnhancer(audioSessionId).apply { enabled = true }
        } catch (e: Exception) {
            Timber.w(e, "Hardware audiofx initialization exception")
        }
    }

    fun isEnabled(): Boolean = equalizer?.enabled ?: false

    fun setEnabled(enabled: Boolean) {
        try {
            equalizer?.enabled = enabled
            bassBoost?.enabled = enabled
            virtualizer?.enabled = enabled
            loudnessEnhancer?.enabled = enabled
        } catch (_: Exception) {}
    }

    fun setTargetGain(gainMilliBels: Int) {
        try {
            loudnessEnhancer?.setTargetGain(gainMilliBels)
        } catch (_: Exception) {}
    }

    val numberOfBands: Short
        get() = equalizer?.numberOfBands ?: 5

    val bandFrequencies: List<Int>
        get() {
            val count = numberOfBands.toInt()
            return (0 until count).map { band ->
                equalizer?.getCenterFreq(band.toShort())?.div(1000) ?: 0
            }
        }

    fun getBandLevelRange(): ShortArray {
        return equalizer?.bandLevelRange ?: shortArrayOf(-1500, 1500)
    }

    fun getBandLevel(band: Short): Short {
        return equalizer?.getBandLevel(band) ?: 0
    }

    fun setBandLevel(band: Short, levelMilliBels: Short) {
        try {
            equalizer?.setBandLevel(band, levelMilliBels)
        } catch (_: Exception) {}
    }

    fun setBassBoostStrength(strength: Short) {
        try {
            bassBoost?.setStrength(strength.coerceIn(0, 1000))
        } catch (_: Exception) {}
    }

    fun getBassBoostStrength(): Short = bassBoost?.roundedStrength ?: 0

    fun setVirtualizerStrength(strength: Short) {
        try {
            virtualizer?.setStrength(strength.coerceIn(0, 1000))
        } catch (_: Exception) {}
    }

    fun getVirtualizerStrength(): Short = virtualizer?.roundedStrength ?: 0

    fun applyPreset(presetName: String) {
        when (presetName.lowercase().trim()) {
            "vinyl warmth", "vintage warmth" -> applyVinylWarmth()
            "bass booster", "bass boost" -> applyBassBooster()
            "vocal clarity", "vocal focus" -> applyVocalClarity()
            "jazz club" -> applyJazzClub()
            "acoustic", "acoustic clarity" -> applyAcoustic()
            else -> applyFlat()
        }
    }

    fun applyVintageVinylPreset() = applyVinylWarmth()
    fun setFlatPreset() = applyFlat()
    fun setPreset(name: String) = applyPreset(name)

    private fun applyVinylWarmth() {
        equalizer?.let { eq ->
            val bands = eq.numberOfBands
            if (bands >= 5) {
                eq.setBandLevel(0, 300)   // 60Hz: +3dB warm low-end
                eq.setBandLevel(1, 150)   // 230Hz: +1.5dB body
                eq.setBandLevel(2, -50)   // 910Hz: -0.5dB mid clarity
                eq.setBandLevel(3, 100)   // 3kHz: +1dB presence
                eq.setBandLevel(4, -150)  // 14kHz: -1.5dB high-frequency roll-off (analog warmth)
            }
        }
        bassBoost?.setStrength(250.toShort())
        virtualizer?.setStrength(150.toShort())
        try { reverb?.preset = PresetReverb.PRESET_NONE } catch (_: Exception) {}
    }

    private fun applyBassBooster() {
        equalizer?.let { eq ->
            val bands = eq.numberOfBands
            if (bands >= 5) {
                eq.setBandLevel(0, 600)
                eq.setBandLevel(1, 400)
                eq.setBandLevel(2, 0)
                eq.setBandLevel(3, 100)
                eq.setBandLevel(4, 200)
            }
        }
        bassBoost?.setStrength(800.toShort())
        virtualizer?.setStrength(100.toShort())
    }

    private fun applyVocalClarity() {
        equalizer?.let { eq ->
            val bands = eq.numberOfBands
            if (bands >= 5) {
                eq.setBandLevel(0, -100)
                eq.setBandLevel(1, 0)
                eq.setBandLevel(2, 400)
                eq.setBandLevel(3, 500)
                eq.setBandLevel(4, 200)
            }
        }
        bassBoost?.setStrength(0.toShort())
        virtualizer?.setStrength(200.toShort())
    }

    private fun applyJazzClub() {
        equalizer?.let { eq ->
            val bands = eq.numberOfBands
            if (bands >= 5) {
                eq.setBandLevel(0, 200)
                eq.setBandLevel(1, 100)
                eq.setBandLevel(2, 200)
                eq.setBandLevel(3, 150)
                eq.setBandLevel(4, 150)
            }
        }
        try { reverb?.preset = PresetReverb.PRESET_SMALLROOM } catch (_: Exception) {}
    }

    private fun applyAcoustic() {
        equalizer?.let { eq ->
            val bands = eq.numberOfBands
            if (bands >= 5) {
                eq.setBandLevel(0, 350)
                eq.setBandLevel(1, 200)
                eq.setBandLevel(2, -100)
                eq.setBandLevel(3, 250)
                eq.setBandLevel(4, 300)
            }
        }
        bassBoost?.setStrength(100.toShort())
        virtualizer?.setStrength(150.toShort())
    }

    private fun applyFlat() {
        equalizer?.let { eq ->
            for (i in 0 until eq.numberOfBands) {
                eq.setBandLevel(i.toShort(), 0)
            }
        }
        bassBoost?.setStrength(0.toShort())
        virtualizer?.setStrength(0.toShort())
        try { reverb?.preset = PresetReverb.PRESET_NONE } catch (_: Exception) {}
    }

    fun release() {
        try {
            equalizer?.release()
            bassBoost?.release()
            virtualizer?.release()
            reverb?.release()
            loudnessEnhancer?.release()
        } catch (_: Exception) {}
        equalizer = null
        bassBoost = null
        virtualizer = null
        reverb = null
        loudnessEnhancer = null
    }
}
