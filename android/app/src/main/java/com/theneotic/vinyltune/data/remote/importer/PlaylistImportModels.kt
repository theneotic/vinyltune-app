package com.theneotic.vinyltune.data.remote.importer

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import org.json.JSONObject
import timber.log.Timber

enum class ImportSourceType {
    SPOTIFY,
    APPLE_MUSIC,
    DEEZER,
    TIDAL,
    AMAZON_MUSIC,
    YOUTUBE_MUSIC,
    CSV,
    M3U,
    JSON,
    PLAIN_TEXT,
}

enum class ImportErrorKey {
    EmptyInput,
    YouTubeDedicatedFlow,
    InvalidYouTubeUrl,
    NoTracksRecognized,
    NoTracksToImport,
    NoLibraryMatches,
    ResolutionFailed,
    IncompleteSource,
    UnsupportedPlaylistEntries,
    LocalFilesRequireLocalPlaylist,
    FileReadFailed,
    TooManyTracks,
    Generic,
}

class ImportException(
    val errorKey: ImportErrorKey,
    message: String = errorKey.name,
    cause: Throwable? = null,
) : Exception(message, cause)

data class ImportedPlaylistData(
    val title: String,
    val tracks: List<PlaylistImportManager.CsvTrack>,
    val description: String? = null,
    val source: String = "Import",
    val provider: ImportSourceType? = null,
    val csv: CsvPlaylist? = null,
    val sourcePlaylistCount: Int = 1,
    val sourceYouTubePlaylistId: String? = null,
    val coverUrl: String? = null,
)

/**
 * Unified playlist import metadata & URL/file parser registry supporting
 * Spotify, Apple Music, Deezer, Tidal, Amazon Music, CSV, M3U/M3U8, JSON/JSPF, and plain track lists.
 */
object PlaylistImportManager {
    const val MAX_CSV_CHARACTERS = 5_000_000
    const val MAX_PLAYLIST_TRACKS = 10_000

    @Serializable
    data class CsvTrack(
        val title: String,
        val artist: String = "",
        val album: String? = null,
        val durationMs: Long? = null,
        val isrc: String? = null,
        val videoId: String? = null,
        val directReference: String? = null,
        val isResolvedLocalReference: Boolean = false,
        val resolvedLocalReference: String? = null,
        val customTitle: String? = null,
    ) {
        constructor(
            title: String,
            artist: String,
            videoId: String?,
            directReference: String?,
            isResolvedLocalReference: Boolean,
            customTitle: String? = null,
        ) : this(
            title = title,
            artist = artist,
            album = null,
            durationMs = null,
            isrc = null,
            videoId = videoId,
            directReference = directReference,
            isResolvedLocalReference = isResolvedLocalReference || !directReference.isNullOrBlank() && !isLocalReference(directReference),
            resolvedLocalReference = if (isResolvedLocalReference) directReference else null,
            customTitle = customTitle,
        )
    }

    fun isLocalReference(reference: String): Boolean {
        val lower = reference.trim().lowercase()
        return lower.startsWith("/") ||
            lower.startsWith("file://") ||
            lower.startsWith("content://") ||
            Regex("^[a-z]:[\\\\/]").containsMatchIn(lower)
    }

    fun parseCsv(
        text: String,
        resolveLocalReference: (String) -> String? = { null },
    ): List<CsvTrack> {
        val parsed = CsvPlaylist.parse(text)
        val mapping = parsed.guessMapping()
        return parsed.tracks(mapping, resolveLocalReference)
    }

    fun detectSource(input: String): ImportSourceType {
        val trimmed = input.trim().lowercase()
        return when {
            "open.spotify.com" in trimmed || trimmed.startsWith("spotify:") -> ImportSourceType.SPOTIFY
            "music.apple.com" in trimmed -> ImportSourceType.APPLE_MUSIC
            "deezer.com" in trimmed -> ImportSourceType.DEEZER
            "tidal.com" in trimmed || "listen.tidal.com" in trimmed -> ImportSourceType.TIDAL
            "music.amazon." in trimmed -> ImportSourceType.AMAZON_MUSIC
            "music.youtube.com" in trimmed || "youtube.com" in trimmed || "youtu.be" in trimmed -> ImportSourceType.YOUTUBE_MUSIC
            trimmed.startsWith("#extm3u") || trimmed.contains("#extinf:") -> ImportSourceType.M3U
            trimmed.startsWith("{") || trimmed.startsWith("[") -> ImportSourceType.JSON
            trimmed.contains(",") -> ImportSourceType.CSV
            else -> ImportSourceType.PLAIN_TEXT
        }
    }

    suspend fun importFromUrl(url: String, httpClient: HttpClient): ImportedPlaylistData = withContext(Dispatchers.IO) {
        val source = detectSource(url)
        when (source) {
            ImportSourceType.DEEZER -> {
                val id = Regex("playlist/(\\d+)").find(url)?.groupValues?.get(1)
                    ?: throw ImportException(ImportErrorKey.ResolutionFailed, "Invalid Deezer playlist URL")
                val body = httpClient.get("https://api.deezer.com/playlist/$id").bodyAsText()
                val json = JSONObject(body)
                val title = json.optString("title", "Deezer Playlist")
                val tracksJson = json.optJSONObject("tracks")?.optJSONArray("data")
                val list = mutableListOf<CsvTrack>()
                if (tracksJson != null) {
                    for (i in 0 until tracksJson.length()) {
                        val item = tracksJson.optJSONObject(i) ?: continue
                        val artistObj = item.optJSONObject("artist")
                        val albumObj = item.optJSONObject("album")
                        val durationSec = item.optLong("duration", 0L)
                        list += CsvTrack(
                            title = item.optString("title"),
                            artist = artistObj?.optString("name").orEmpty(),
                            album = albumObj?.optString("title"),
                            durationMs = if (durationSec > 0L) durationSec * 1000L else null,
                            isrc = item.optString("isrc").takeIf { it.isNotBlank() },
                        )
                    }
                }
                if (list.isEmpty()) throw ImportException(ImportErrorKey.NoTracksRecognized)
                ImportedPlaylistData(
                    title = title,
                    tracks = list,
                    source = "Deezer",
                    provider = ImportSourceType.DEEZER,
                    coverUrl = json.optString("picture_xl").takeIf { it.isNotBlank() },
                )
            }
            else -> {
                Timber.d("Universal import dispatch for $source: $url")
                val tracks = UniversalPlaylistParser.parseImportable(url)
                if (tracks.isEmpty()) throw ImportException(ImportErrorKey.NoTracksRecognized)
                ImportedPlaylistData(
                    title = "Imported Playlist",
                    tracks = tracks,
                    source = source.name,
                    provider = source,
                )
            }
        }
    }
}
