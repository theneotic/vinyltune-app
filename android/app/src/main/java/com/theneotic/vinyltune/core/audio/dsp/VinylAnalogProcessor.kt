package com.theneotic.vinyltune.core.audio.dsp

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.tanh

/**
 * Optional, decoupled analog vinyl audio warmth DSP processor.
 * Disabled by default (`enabled = false`) and controlled independently from visual Vinyl Mode.
 * Supports both `ENCODING_PCM_16BIT` and `ENCODING_PCM_FLOAT` with pass-through for all other formats.
 */
@UnstableApi
class VinylAnalogProcessor : BaseAudioProcessor() {
    @Volatile var enabled: Boolean = false
    @Volatile var warmthAmount: Float = 0.28f
    @Volatile var crackleAmount: Float = 0.14f
    @Volatile var playbackSpeed: Float = 1.0f

    private var rngState: Int = 0x5A3C9E17
    private var lpPrev: Float = 0f

    private fun nextNoise(): Float {
        var x = rngState
        x = x xor (x shl 13)
        x = x xor (x ushr 17)
        x = x xor (x shl 5)
        rngState = x
        return (x.toFloat() / Int.MAX_VALUE.toFloat())
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        return when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT, C.ENCODING_PCM_FLOAT -> inputAudioFormat
            else -> AudioProcessor.AudioFormat.NOT_SET
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return

        val out = replaceOutputBuffer(size)
        if (!enabled) {
            out.put(inputBuffer)
            out.flip()
            return
        }

        val drive = 1.0f + warmthAmount.coerceIn(0f, 1f) * 1.15f
        val crackle = crackleAmount.coerceIn(0f, 1f)
        val speedFactor = playbackSpeed.coerceIn(0f, 2f)
        val channels = inputAudioFormat.channelCount.coerceAtLeast(1)

        when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT -> {
                var ch = 0
                var tickNoise = 0f
                while (inputBuffer.remaining() >= 2) {
                    if (ch == 0) {
                        val r = nextNoise()
                        val dust = r * 0.0045f * crackle * speedFactor
                        val pop = if (r > 0.99945f) 0.14f * crackle * speedFactor else 0f
                        lpPrev = lpPrev * 0.82f + (dust + pop) * 0.18f
                        tickNoise = lpPrev
                    }
                    val sample = inputBuffer.short.toFloat() / 32768f
                    val warm = tanh((sample * drive).toDouble()).toFloat() * 0.96f + tickNoise
                    val outShort = (warm.coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                    out.putShort(outShort)
                    ch = (ch + 1) % channels
                }
            }
            C.ENCODING_PCM_FLOAT -> {
                var ch = 0
                var tickNoise = 0f
                while (inputBuffer.remaining() >= 4) {
                    if (ch == 0) {
                        val r = nextNoise()
                        val dust = r * 0.0045f * crackle * speedFactor
                        val pop = if (r > 0.99945f) 0.14f * crackle * speedFactor else 0f
                        lpPrev = lpPrev * 0.82f + (dust + pop) * 0.18f
                        tickNoise = lpPrev
                    }
                    val sample = inputBuffer.float
                    val warm = tanh((sample * drive).toDouble()).toFloat() * 0.96f + tickNoise
                    out.putFloat(warm.coerceIn(-1f, 1f))
                    ch = (ch + 1) % channels
                }
            }
            else -> out.put(inputBuffer)
        }
        out.flip()
    }
}
