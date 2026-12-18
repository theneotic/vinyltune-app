/*
 * Copyright (C) 2026 Vinyltune Project
 * Silence skipping processor (-60dBFS threshold)
 */
package com.theneotic.vinyltune.core.audio.dsp

import kotlin.math.abs

class SkipSilenceProcessor(
    private val thresholdLinear: Float = 0.001f // ~ -60 dBFS
) : FloatAudioProcessor {
    private var sampleRate: Int = 44100
    private var channelCount: Int = 2
    var isEnabled: Boolean = false

    override fun configure(sampleRate: Int, channelCount: Int) {
        this.sampleRate = sampleRate
        this.channelCount = channelCount
    }

    override fun process(block: AudioBlock) {
        if (!isEnabled) return
        val samples = block.samples
        val count = block.sampleCount
        var maxAmp = 0f
        for (i in 0 until count) {
            val a = abs(samples[i])
            if (a > maxAmp) maxAmp = a
        }
        if (maxAmp < thresholdLinear) {
            block.reset(0) // Drop frame below -60dBFS
        }
    }

    override fun flush() {}
    override fun reset() {}
}
