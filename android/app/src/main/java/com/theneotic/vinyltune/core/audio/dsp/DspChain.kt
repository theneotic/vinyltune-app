/*
 * Copyright (C) 2026 Vinyltune Project
 * 32-Bit Float Audio DSP Chain
 */
package com.theneotic.vinyltune.core.audio.dsp

class DspChain {
    private val processors = mutableListOf<FloatAudioProcessor>()
    private var sampleRate: Int = 44100
    private var channelCount: Int = 2
    val limiter = PeakLimiter()

    fun addProcessor(processor: FloatAudioProcessor) {
        processor.configure(sampleRate, channelCount)
        processors.add(processor)
    }

    fun configure(sampleRate: Int, channelCount: Int) {
        this.sampleRate = sampleRate
        this.channelCount = channelCount
        limiter.configure(sampleRate)
        for (proc in processors) {
            proc.configure(sampleRate, channelCount)
        }
    }

    fun process(block: AudioBlock) {
        for (proc in processors) {
            proc.process(block)
        }
        // Headroom limiter protection
        val samples = block.samples
        val count = block.sampleCount
        val channels = block.channelCount
        var i = 0
        while (i < count) {
            var peak = 0f
            for (ch in 0 until channels) {
                val absVal = kotlin.math.abs(samples[i + ch])
                if (absVal > peak) peak = absVal
            }
            val gain = limiter.gainFor(peak)
            if (gain < 1.0f) {
                for (ch in 0 until channels) {
                    samples[i + ch] *= gain
                }
            }
            i += channels
        }
    }

    fun flush() {
        limiter.reset()
        for (proc in processors) {
            proc.flush()
        }
    }

    fun reset() {
        limiter.reset()
        for (proc in processors) {
            proc.reset()
        }
    }
}
