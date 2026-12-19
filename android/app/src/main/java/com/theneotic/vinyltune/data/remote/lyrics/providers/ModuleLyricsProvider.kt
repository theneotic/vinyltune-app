package com.theneotic.vinyltune.data.remote.lyrics.providers

import android.content.Context
import com.theneotic.vinyltune.core.modules.ModuleMediaResolver
import com.theneotic.vinyltune.data.remote.lyrics.LyricsSearchResult
import java.util.Locale

/**
 * Thin lyrics adapter bridging installed QuickJS modules ([ModuleMediaResolver]) into
 * [LyricsSearchResult] for [com.theneotic.vinyltune.data.remote.lyrics.SyncedLyricsManager].
 */
object ModuleLyricsProvider {

    private val lrcLineRegex = Regex("""\[\d{2}:\d{2}\.\d{2,3}]""")
    private val wordSyncRegex = Regex("""<\d{2}:\d{2}\.\d{2,3}>""")
    private val xmlTagRegex = Regex("""<[^>]+>""")

    suspend fun fetch(
        context: Context,
        title: String,
        artist: String,
        durationSec: Int = 0,
    ): LyricsSearchResult? {
        if (!ModuleMediaResolver.hasInstalledModules(context)) return null
        val raw = ModuleMediaResolver.resolveLyrics(context, title, artist, durationSec)
            ?.takeIf(String::isNotBlank)
            ?: return null

        val trimmed = raw.trim()
        val isTtml = trimmed.startsWith("<") &&
            (trimmed.contains("<tt", ignoreCase = true) || trimmed.contains("http://www.w3.org/ns/ttml", ignoreCase = true))
        val isWordSynced = wordSyncRegex.containsMatchIn(trimmed) ||
            (isTtml && trimmed.contains("<span", ignoreCase = true))
        val isSynced = isWordSynced || isTtml || lrcLineRegex.containsMatchIn(trimmed)

        val cleanLines = trimmed.lines()
            .map { line ->
                line.replace(lrcLineRegex, "")
                    .replace(wordSyncRegex, "")
                    .let { if (isTtml) it.replace(xmlTagRegex, " ") else it }
                    .trim()
            }
            .filter(String::isNotBlank)

        val id = "module_${artist}_${title}".lowercase(Locale.ROOT).replace(Regex("[^a-z0-9_]+"), "_").trim('_')
        return LyricsSearchResult(
            id = id.ifBlank { "module_lyrics" },
            providerName = "Module",
            trackName = title,
            artistName = artist,
            albumName = null,
            durationSec = durationSec,
            isSynced = isSynced,
            isLineSynced = isSynced,
            isWordSynced = isWordSynced,
            lineCount = cleanLines.size,
            characterCount = cleanLines.sumOf(String::length),
            preview = cleanLines.take(8).joinToString("\n"),
            syncedLyrics = trimmed.takeIf { isSynced },
            plainLyrics = trimmed.takeIf { !isSynced },
        )
    }
}
