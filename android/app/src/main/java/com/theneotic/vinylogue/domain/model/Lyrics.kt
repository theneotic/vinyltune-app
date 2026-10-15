package com.theneotic.vinylogue.domain.model

data class SyllableTiming(
    val text: String,
    val startMs: Long,
    val endMs: Long
)

data class LyricLine(
    val startMs: Long,
    val text: String,
    val translation: String? = null,
    val romanization: String? = null,
    val syllables: List<SyllableTiming> = emptyList()
)

data class Lyrics(
    val trackId: String,
    val isSynced: Boolean,
    val lines: List<LyricLine> = emptyList(),
    val source: String = "LrcLib"
)
