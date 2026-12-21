package com.theneotic.vinyltune.core.audio.dsp

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.pow

class EbuR128LoudnessProcessor : BaseAudioProcessor() {

    @Volatile
    private var targetGainMultiplier: Float = 1.0f
    private val TARGET_LUFS = -14.0f // Standard broadcast streaming target

    fun setTrackLufs(trackLufs: Float) {
        val deltaLufs = TARGET_LUFS - trackLufs
        targetGainMultiplier = 10.0f.pow(deltaLufs / 20.0f).coerceIn(0.2f, 3.0f)
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        // Support 16-bit integer and 32-bit float PCM; pass through all other formats safely.
        return when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT, C.ENCODING_PCM_FLOAT -> inputAudioFormat
            else -> AudioProcessor.AudioFormat.NOT_SET
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val gain = targetGainMultiplier
        val buffer = replaceOutputBuffer(remaining)
        buffer.order(ByteOrder.LITTLE_ENDIAN)

        if (inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT) {
            while (inputBuffer.remaining() >= 4) {
                val sample = inputBuffer.float
                buffer.putFloat((sample * gain).coerceIn(-1.0f, 1.0f))
            }
        } else {
            while (inputBuffer.remaining() >= 2) {
                val sample = inputBuffer.short
                val adjusted = (sample * gain).toInt().coerceIn(-32768, 32767)
                buffer.putShort(adjusted.toShort())
            }
        }
        buffer.flip()
    }
}
