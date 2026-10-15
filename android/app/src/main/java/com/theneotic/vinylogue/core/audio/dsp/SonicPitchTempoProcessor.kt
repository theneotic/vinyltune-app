package com.theneotic.vinylogue.core.audio.dsp

import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer

class SonicPitchTempoProcessor : BaseAudioProcessor() {
    private var speed: Float = 1.0f
    private var pitch: Float = 1.0f

    fun setSpeed(newSpeed: Float) {
        speed = newSpeed.coerceIn(0.25f, 3.0f)
    }

    fun setPitch(newPitch: Float) {
        pitch = newPitch.coerceIn(0.5f, 2.0f)
    }

    fun getSpeed(): Float = speed
    fun getPitch(): Float = pitch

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
        buffer.put(inputBuffer)
    }
}
