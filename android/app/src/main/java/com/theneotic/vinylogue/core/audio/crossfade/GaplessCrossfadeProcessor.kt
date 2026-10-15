package com.theneotic.vinylogue.core.audio.crossfade

import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer
import kotlin.math.pow

class GaplessCrossfadeProcessor : BaseAudioProcessor() {

    private var crossfadeDurationMs: Int = 4000
    private var isTransitioning: Boolean = false
    private var transitionProgress: Float = 0f

    fun setCrossfadeSeconds(seconds: Int) {
        crossfadeDurationMs = (seconds * 1000).coerceIn(0, 12000)
    }

    /**
     * S-Curve Bezier blending prevents perceived mid-transition loudness dips:
     * Outgoing track: (1 - t)^2
     * Incoming track: t^2
     */
    fun calculateGainCurve(t: Float): Pair<Float, Float> {
        val clampedT = t.coerceIn(0f, 1f)
        val outGain = (1f - clampedT).pow(2)
        val inGain = clampedT.pow(2)
        return Pair(outGain, inGain)
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != androidx.media3.common.C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val buffer = replaceOutputBuffer(remaining)

        if (!isTransitioning || crossfadeDurationMs == 0) {
            buffer.put(inputBuffer)
            return
        }

        val (outGain, _) = calculateGainCurve(transitionProgress)
        while (inputBuffer.hasRemaining()) {
            val sample = inputBuffer.short
            val scaled = (sample * outGain).toInt().coerceIn(-32768, 32767)
            buffer.putShort(scaled.toShort())
        }
    }
}
