package com.theneotic.vinyltune.data.remote.lyrics

/**
 * Self-contained parser & builder for the Metrolist MLX rich lyrics format:
 * supports [meta], [song], [agents], [agentcolors], [lyrics], [romanlyrics],
 * [translatedlyrics], [colors], [songparts], word markers <mm:ss.xx>, and [bg:...].
 */
data class MlxWord(val timeMs: Long, val text: String, val isBackground: Boolean = false)

data class MlxLine(
    val startMs: Long,
    val endMs: Long? = null,
    val agent: String? = null,
    val text: String,
    val words: List<MlxWord> = emptyList(),
    val backgroundText: String? = null,
    val translation: String? = null,
    val romanization: String? = null,
)

data class MlxSongPart(val name: String, val startMs: Long?, val endMs: Long?)

data class MlxDocument(
    val meta: Map<String, String> = emptyMap(),
    val song: Map<String, String> = emptyMap(),
    val agents: Map<String, String> = emptyMap(),
    val agentColors: Map<String, String> = emptyMap(),
    val colors: Map<String, String> = emptyMap(),
    val parts: List<MlxSongPart> = emptyList(),
    val lines: List<MlxLine> = emptyList(),
) {
    fun toLyricsLines(): List<LyricsLine> = lines.map {
        LyricsLine(
            startTimeMs = it.startMs,
            text = it.text,
            translation = it.translation,
            romanization = it.romanization,
        )
    }
}

object MlxFormat {
    private const val MAX_DOCUMENT_CHARS = 8 * 1024 * 1024
    private const val MAX_LINES = 5_000
    private const val MAX_WORD_MARKERS = 20_000

    private val SECTION_HEADER = Regex("""^\[([a-zA-Z_]+)]$""")
    private val SECTION_NAMES = setOf(
        "meta", "song", "agents", "agentcolors", "lyrics",
        "romanlyrics", "roman_lyrics", "translatedlyrics",
        "translated_lyrics", "colors", "songparts", "song_parts",
    )
    private val LINE_HEADER = Regex("""^\[(\d+:\d{2}(?:[.:]\d{1,3})?)(?:~(\d+:\d{2}(?:[.:]\d{1,3})?))?(?:\|([^\]|]+))?](.*)$""")
    private val WORD_TS = Regex("""<(\d+):(\d{2})(?:[.:](\d{1,3}))?>([^<]*)""")
    private val INLINE_BG = Regex("""\s*\[bg:(.*)]$""")

    fun isMlxFormat(text: String): Boolean {
        if (text.isBlank() || text.length > MAX_DOCUMENT_CHARS) return false
        val trimmed = text.trimStart()
        return trimmed.startsWith("[meta]", ignoreCase = true) ||
            text.lineSequence().any { it.trim().equals("[lyrics]", ignoreCase = true) }
    }

    fun parse(text: String): MlxDocument {
        if (text.isBlank() || text.length > MAX_DOCUMENT_CHARS) return MlxDocument()
        val sections = mutableMapOf<String, MutableList<String>>()
        var current = "lyrics"
        var lineCount = 0
        for (raw in text.replace("&#x27;", "'").lineSequence()) {
            if (++lineCount > MAX_LINES) break
            val t = raw.trim()
            val header = SECTION_HEADER.matchEntire(t)?.groupValues?.get(1)?.lowercase()
            if (header != null && header in SECTION_NAMES) {
                current = when (header) {
                    "roman_lyrics" -> "romanlyrics"
                    "translated_lyrics" -> "translatedlyrics"
                    "song_parts" -> "songparts"
                    else -> header
                }
                continue
            }
            if (t.isNotEmpty()) sections.getOrPut(current) { mutableListOf() }.add(t)
        }

        fun kvMap(name: String): Map<String, String> =
            sections[name].orEmpty().mapNotNull { line ->
                val idx = line.indexOf('=')
                if (idx <= 0) null else line.substring(0, idx).trim() to line.substring(idx + 1).trim()
            }.toMap()

        val romanByMs = parseTimedTextMap(sections["romanlyrics"].orEmpty())
        val transByMs = parseTimedTextMap(sections["translatedlyrics"].orEmpty())

        var wordCount = 0
        val parsedLines = mutableListOf<MlxLine>()
        for (raw in sections["lyrics"].orEmpty()) {
            val match = LINE_HEADER.matchEntire(raw) ?: continue
            val startMs = parseTimestamp(match.groupValues[1]) ?: continue
            val endMs = match.groupValues[2].takeIf { it.isNotEmpty() }?.let(::parseTimestamp)
            val agent = match.groupValues[3].takeIf { it.isNotBlank() }?.trim()
            var body = match.groupValues[4].trim()

            var bgText: String? = null
            INLINE_BG.find(body)?.let { bg ->
                bgText = bg.groupValues[1].trim()
                body = body.removeRange(bg.range).trim()
            }

            val words = mutableListOf<MlxWord>()
            val plain = if (body.contains('<') && wordCount < MAX_WORD_MARKERS) {
                val sb = StringBuilder()
                for (wm in WORD_TS.findAll(body)) {
                    if (++wordCount > MAX_WORD_MARKERS) break
                    val wt = parseTimestamp("${wm.groupValues[1]}:${wm.groupValues[2]}.${wm.groupValues[3].ifEmpty { "0" }}") ?: startMs
                    val chunk = wm.groupValues[4]
                    if (chunk.isNotEmpty()) {
                        words.add(MlxWord(wt, chunk))
                        sb.append(chunk)
                    }
                }
                sb.toString().trim().ifEmpty { body.replace(WORD_TS, "$4").trim() }
            } else {
                body
            }

            parsedLines.add(
                MlxLine(
                    startMs = startMs,
                    endMs = endMs,
                    agent = agent,
                    text = plain,
                    words = words,
                    backgroundText = bgText,
                    translation = transByMs[startMs],
                    romanization = romanByMs[startMs],
                )
            )
        }

        val parts = sections["songparts"].orEmpty().mapNotNull { line ->
            val m = Regex("""^\[part:?(\d+:\d{2}[.:]\d{1,3})?(?:~(\d+:\d{2}[.:]\d{1,3}))?]\s*(.*)$""", RegexOption.IGNORE_CASE).matchEntire(line)
                ?: return@mapNotNull null
            MlxSongPart(
                name = m.groupValues[3].trim(),
                startMs = m.groupValues[1].takeIf { it.isNotEmpty() }?.let(::parseTimestamp),
                endMs = m.groupValues[2].takeIf { it.isNotEmpty() }?.let(::parseTimestamp),
            )
        }

        return MlxDocument(
            meta = kvMap("meta"),
            song = kvMap("song"),
            agents = kvMap("agents"),
            agentColors = kvMap("agentcolors"),
            colors = kvMap("colors"),
            parts = parts,
            lines = parsedLines.sortedBy { it.startMs },
        )
    }

    fun build(
        lines: List<LyricsLine>,
        title: String? = null,
        artist: String? = null,
        source: String = "VinylTune Editor",
    ): String = buildString {
        appendLine("[meta]")
        appendLine("source=$source")
        if (!title.isNullOrBlank() || !artist.isNullOrBlank()) {
            appendLine("\n[song]")
            if (!title.isNullOrBlank()) appendLine("title=$title")
            if (!artist.isNullOrBlank()) appendLine("artist=$artist")
        }
        appendLine("\n[lyrics]")
        for (line in lines.sortedBy { it.startTimeMs }) {
            appendLine("[${formatTimestamp(line.startTimeMs)}]${line.text}")
        }
        val translations = lines.filter { !it.translation.isNullOrBlank() }
        if (translations.isNotEmpty()) {
            appendLine("\n[translatedlyrics]")
            for (line in translations.sortedBy { it.startTimeMs }) {
                appendLine("[${formatTimestamp(line.startTimeMs)}]${line.translation}")
            }
        }
        val romans = lines.filter { !it.romanization.isNullOrBlank() }
        if (romans.isNotEmpty()) {
            appendLine("\n[romanlyrics]")
            for (line in romans.sortedBy { it.startTimeMs }) {
                appendLine("[${formatTimestamp(line.startTimeMs)}]${line.romanization}")
            }
        }
    }

    private fun parseTimedTextMap(lines: List<String>): Map<Long, String> {
        val map = mutableMapOf<Long, String>()
        for (line in lines) {
            val m = LINE_HEADER.matchEntire(line) ?: continue
            val ms = parseTimestamp(m.groupValues[1]) ?: continue
            val txt = m.groupValues[4].trim()
            if (txt.isNotEmpty()) map[ms] = txt
        }
        return map
    }

    private fun parseTimestamp(raw: String): Long? {
        val m = Regex("""^(\d+):(\d{2})(?:[.:](\d{1,3}))?$""").matchEntire(raw.trim()) ?: return null
        val min = m.groupValues[1].toLongOrNull() ?: return null
        val sec = m.groupValues[2].toLongOrNull() ?: return null
        val fracRaw = m.groupValues[3]
        val ms = when (fracRaw.length) {
            0 -> 0L
            1 -> fracRaw.toLong() * 100L
            2 -> fracRaw.toLong() * 10L
            else -> fracRaw.take(3).toLong()
        }
        return min * 60_000L + sec * 1_000L + ms
    }

    private fun formatTimestamp(ms: Long): String {
        val clamped = ms.coerceAtLeast(0L)
        val min = clamped / 60_000L
        val sec = (clamped % 60_000L) / 1_000L
        val centi = (clamped % 1_000L) / 10L
        return "%02d:%02d.%02d".format(min, sec, centi)
    }
}
