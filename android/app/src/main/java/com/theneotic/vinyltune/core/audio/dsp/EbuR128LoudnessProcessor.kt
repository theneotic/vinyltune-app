package com.theneotic.vinyltune.core.audio.dsp

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.pow

class EbuR128LoudnessProcessor : BaseAudioProcessor() {

    private var targetGainMultiplier: Float = 1.0f
    private val TARGET_LUFS = -14.0f // Standard broadcast streaming target

    fun setTrackLufs(trackLufs: Float) {
        val deltaLufs = TARGET_LUFS - trackLufs
        targetGainMultiplier = 10.0f.pow(deltaLufs / 20.0f).coerceIn(0.2f, 3.0f)
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val buffer = replaceOutputBuffer(remaining)
        buffer.order(ByteOrder.LITTLE_ENDIAN)

        while (inputBuffer.hasRemaining()) {
            val sample = inputBuffer.short
            val adjusted = (sample * targetGainMultiplier).toInt().coerceIn(-32768, 32767)
            buffer.putShort(adjusted.toShort())
        }
    }
}
