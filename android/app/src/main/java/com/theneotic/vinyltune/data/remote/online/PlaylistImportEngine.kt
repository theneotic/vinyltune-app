package com.theneotic.vinyltune.data.remote.online

import com.theneotic.vinyltune.core.database.VinyltuneDatabase
import com.theneotic.vinyltune.core.database.entity.PlaylistEntity
import com.theneotic.vinyltune.core.database.entity.PlaylistSongCrossRef
import com.theneotic.vinyltune.core.database.entity.SongEntity
import com.theneotic.vinyltune.data.YtMusicRepository
import com.theneotic.vinyltune.data.model.SearchFilter
import com.theneotic.vinyltune.data.model.SearchResult
import com.theneotic.vinyltune.data.model.Song
import com.theneotic.vinyltune.data.remote.auth.AppleMusicAuthManager
import com.theneotic.vinyltune.data.remote.auth.SpotifyAuthManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.util.Locale
import kotlin.math.abs

enum class ImportSourcePlatform(val label: String) {
    APPLE_MUSIC("Apple Music"),
    SPOTIFY("Spotify"),
    YOUTUBE("YouTube Music"),
    UNKNOWN("Link")
}

enum class ImportPhase {
    IDLE,
    FETCHING_INFO,
    FETCHING_TRACKS,
    RESOLVING,
    REVIEW,
    SAVING,
    DONE,
    ERROR
}

enum class TrackMatchStatus {
    PENDING,
    RESOLVING,
    MATCHED,
    FAILED
}

data class SourceImportTrack(
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val artworkUrl: String = ""
)

data class ScoredCandidate(
    val song: Song,
    val confidence: Double
)

data class ImportTrackEntry(
    val source: SourceImportTrack,
    val status: TrackMatchStatus = TrackMatchStatus.PENDING,
    val selectedCandidate: ScoredCandidate? = null,
    val candidates: List<ScoredCandidate> = emptyList(),
    val included: Boolean = true
)

data class PlaylistImportSummary(
    val id: String,
    val title: String,
    val description: String = "",
    val artworkUrl: String = "",
    val platform: ImportSourcePlatform = ImportSourcePlatform.UNKNOWN,
    val trackCount: Int = 0
)

data class PlaylistImportUiState(
    val phase: ImportPhase = ImportPhase.IDLE,
    val summary: PlaylistImportSummary? = null,
    val entries: List<ImportTrackEntry> = emptyList(),
    val resolvedCount: Int = 0,
    val failedCount: Int = 0,
    val savedCount: Int = 0,
    val savedPlaylistId: String? = null,
    val error: String? = null,
    val urlInput: String = ""
)

/**
 * Staged, interactive playlist importer supporting:
 * - Apple Music library playlists & songs (via [AppleMusicAuthManager])
 * - Spotify library playlists & liked songs (via [SpotifyAuthManager])
 * - Universal pasted URLs (Apple Music playlist/album, Spotify playlist, YouTube Music playlist)
 *
 * Pipeline:
 * 1. Fetch collection summary
 * 2. Fetch paginated source tracks
 * 3. Parallel match against YouTube Music (concurrency = 5, top-5 candidates, confidence scoring)
 * 4. Interactive review (swap candidate, toggle include/exclude, retry failed tracks)
 * 5. Save approved matches to Room
 */
class PlaylistImportEngine(
    private val appleAuth: AppleMusicAuthManager,
    private val spotifyAuth: SpotifyAuthManager,
    private val db: VinyltuneDatabase
) {
    companion object {
        private const val RESOLUTION_CONCURRENCY = 3
        private const val REQUEST_PACING_MS = 120L
        private const val PER_TRACK_TIMEOUT_MS = 10_000L
        private const val MAX_SEARCH_RETRIES = 2
        private const val MIN_CONFIDENCE = 0.45
        private const val EARLY_ACCEPT_CONFIDENCE = 0.93
        private const val MAX_CANDIDATES = 5

        fun detectPlatform(url: String): ImportSourcePlatform {
            val lower = url.trim().lowercase(Locale.ROOT)
            return when {
                lower.contains("music.apple.com") -> ImportSourcePlatform.APPLE_MUSIC
                lower.contains("spotify.com") || lower.startsWith("spotify:") -> ImportSourcePlatform.SPOTIFY
                lower.contains("youtube.com") || lower.contains("youtu.be") -> ImportSourcePlatform.YOUTUBE
                else -> ImportSourcePlatform.UNKNOWN
            }
        }

        private fun extractYoutubePlaylistId(url: String): String? {
            val trimmed = url.trim()
            val listMatch = Regex("""[?&]list=([A-Za-z0-9_-]+)""").find(trimmed)
            if (listMatch != null) return listMatch.groupValues[1]
            if (trimmed.startsWith("PL") || trimmed.startsWith("VL") || trimmed.startsWith("OLAK")) {
                return trimmed
            }
            return null
        }

        private fun normalize(s: String): String =
            s.lowercase(Locale.ROOT)
                .replace(Regex("""\([^)]*\)|\[[^\]]*]"""), " ")
                .replace(Regex("""[^\p{L}\p{N}\s]"""), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()

        private fun tokenSimilarity(a: String, b: String): Double {
            val na = normalize(a)
            val nb = normalize(b)
            if (na.isBlank() || nb.isBlank()) return 0.0
            if (na == nb) return 1.0
            if (na.contains(nb) || nb.contains(na)) return 0.88
            val ta = na.split(" ").filter { it.isNotBlank() }.toSet()
            val tb = nb.split(" ").filter { it.isNotBlank() }.toSet()
            if (ta.isEmpty() || tb.isEmpty()) return 0.0
            val overlap = ta.intersect(tb).size.toDouble()
            return overlap / ta.union(tb).size.toDouble()
        }

        private fun parseDurationSec(text: String?): Int? {
            if (text.isNullOrBlank()) return null
            val parts = text.trim().split(":").mapNotNull { it.toIntOrNull() }
            return when (parts.size) {
                2 -> parts[0] * 60 + parts[1]
                3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
                else -> null
            }
        }

        fun scoreCandidate(source: SourceImportTrack, candidate: Song): Double {
            val titleScore = tokenSimilarity(source.title, candidate.title)
            val artistScore = if (source.artist.isBlank()) 0.7 else tokenSimilarity(source.artist, candidate.artist)
            val srcSec = (source.durationMs / 1000L).toInt().takeIf { it > 0 }
            val candSec = parseDurationSec(candidate.durationText)
            val durScore = if (srcSec != null && candSec != null) {
                val diff = abs(srcSec - candSec)
                when {
                    diff <= 3 -> 1.0
                    diff <= 10 -> 0.82
                    diff <= 25 -> 0.55
                    diff <= 45 -> 0.25
                    else -> 0.0
                }
            } else {
                0.75
            }
            val raw = titleScore * 0.55 + artistScore * 0.30 + durScore * 0.15
            return raw.coerceIn(0.0, 1.0)
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _state = MutableStateFlow(PlaylistImportUiState())
    val state: StateFlow<PlaylistImportUiState> = _state.asStateFlow()

    private var activeJob: Job? = null
    private var retryAction: (() -> Unit)? = null
    @Volatile
    private var cancelRequested = false

    fun reset() {
        activeJob?.cancel()
        cancelRequested = false
        retryAction = null
        _state.value = PlaylistImportUiState()
    }

    fun updateUrlInput(value: String) {
        _state.update { it.copy(urlInput = value) }
    }

    fun retry() {
        retryAction?.invoke()
    }

    fun cancelResolution() {
        cancelRequested = true
        activeJob?.cancel()
        _state.update { current ->
            if (current.phase == ImportPhase.RESOLVING) {
                val updated = current.entries.map {
                    if (it.status == TrackMatchStatus.PENDING || it.status == TrackMatchStatus.RESOLVING) {
                        it.copy(status = TrackMatchStatus.FAILED, included = false)
                    } else it
                }
                val (res, fail) = recount(updated)
                current.copy(
                    phase = ImportPhase.REVIEW,
                    entries = updated,
                    resolvedCount = res,
                    failedCount = fail
                )
            } else current
        }
    }

    fun toggleTrackIncluded(index: Int) {
        _state.update { current ->
            if (index !in current.entries.indices) return@update current
            val mutable = current.entries.toMutableList()
            val entry = mutable[index]
            mutable[index] = entry.copy(included = !entry.included)
            current.copy(entries = mutable)
        }
    }

    fun selectCandidate(index: Int, candidate: ScoredCandidate) {
        _state.update { current ->
            if (index !in current.entries.indices) return@update current
            val mutable = current.entries.toMutableList()
            mutable[index] = mutable[index].copy(
                selectedCandidate = candidate,
                status = TrackMatchStatus.MATCHED,
                included = true
            )
            val (res, fail) = recount(mutable)
            current.copy(entries = mutable, resolvedCount = res, failedCount = fail)
        }
    }

    fun retryTrack(index: Int) {
        val current = _state.value
        val entry = current.entries.getOrNull(index) ?: return
        scope.launch {
            updateEntry(index) { it.copy(status = TrackMatchStatus.RESOLVING) }
            val resolved = withContext(Dispatchers.IO) { resolveOne(entry.source) }
            updateEntry(index) { resolved }
            recountAndEmit()
        }
    }

    fun retryAllFailed() {
        val current = _state.value
        val failedIndices = current.entries.indices.filter {
            current.entries[it].status == TrackMatchStatus.FAILED || current.entries[it].selectedCandidate == null
        }
        if (failedIndices.isEmpty()) return
        activeJob?.cancel()
        cancelRequested = false
        _state.update { it.copy(phase = ImportPhase.RESOLVING) }
        activeJob = scope.launch {
            val semaphore = Semaphore(RESOLUTION_CONCURRENCY)
            coroutineScope {
                failedIndices.map { idx ->
                    async(Dispatchers.IO) {
                        semaphore.withPermit {
                            if (cancelRequested) return@withPermit
                            val source = _state.value.entries.getOrNull(idx)?.source ?: return@withPermit
                            updateEntry(idx) { it.copy(status = TrackMatchStatus.RESOLVING) }
                            val resolved = resolveOne(source)
                            if (!cancelRequested) {
                                updateEntry(idx) { resolved }
                                recountAndEmit()
                            }
                            kotlinx.coroutines.delay(REQUEST_PACING_MS)
                        }
                    }
                }.awaitAll()
            }
            if (!cancelRequested) recountAndEmit(nextPhase = ImportPhase.REVIEW)
        }
    }

    // ── Entry Points ─────────────────────────────────────────────────────────

    fun startFromUrl(rawUrl: String) {
        val url = rawUrl.trim()
        if (url.isBlank()) {
            _state.update { it.copy(phase = ImportPhase.ERROR, error = "Paste a playlist or album link first.") }
            return
        }
        retryAction = { startFromUrl(url) }
        activeJob?.cancel()
        cancelRequested = false
        val platform = detectPlatform(url)
        _state.value = PlaylistImportUiState(
            phase = ImportPhase.FETCHING_INFO,
            urlInput = url,
            summary = PlaylistImportSummary(id = "", title = "Loading…", platform = platform)
        )

        activeJob = scope.launch {
            try {
                val (summary, tracks) = when (platform) {
                    ImportSourcePlatform.APPLE_MUSIC -> fetchAppleFromUrl(url)
                    ImportSourcePlatform.SPOTIFY -> fetchSpotifyFromUrl(url)
                    ImportSourcePlatform.YOUTUBE -> fetchYoutubeFromUrl(url)
                    ImportSourcePlatform.UNKNOWN -> error("Unsupported link. Paste an Apple Music, Spotify, or YouTube Music playlist URL.")
                }
                if (tracks.isEmpty()) error("No tracks found in that playlist.")
                beginResolution(summary.copy(trackCount = tracks.size), tracks)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _state.update { it.copy(phase = ImportPhase.ERROR, error = e.message ?: "Failed to load playlist.") }
            }
        }
    }

    fun startAppleLibraryPlaylist(playlistId: String, name: String, artworkUrl: String = "", description: String = "") {
        retryAction = { startAppleLibraryPlaylist(playlistId, name, artworkUrl, description) }
        activeJob?.cancel()
        cancelRequested = false
        val summary = PlaylistImportSummary(
            id = "apple_$playlistId",
            title = name,
            description = description,
            artworkUrl = artworkUrl,
            platform = ImportSourcePlatform.APPLE_MUSIC
        )
        _state.value = PlaylistImportUiState(phase = ImportPhase.FETCHING_TRACKS, summary = summary)
        activeJob = scope.launch {
            try {
                val arr = appleAuth.fetchLibraryPlaylistTracks(playlistId)
                val tracks = jsonTracksToList(arr)
                if (tracks.isEmpty()) {
                    error(appleAuth.lastError ?: "No tracks found in this Apple Music playlist.")
                }
                beginResolution(summary.copy(trackCount = tracks.size), tracks)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _state.update { it.copy(phase = ImportPhase.ERROR, error = e.message ?: "Failed to fetch Apple Music tracks.") }
            }
        }
    }

    fun startAppleLibrarySongs() {
        retryAction = { startAppleLibrarySongs() }
        activeJob?.cancel()
        cancelRequested = false
        val summary = PlaylistImportSummary(
            id = "apple_library_songs",
            title = "Apple Music Library",
            description = "Saved songs from your Apple Music library",
            platform = ImportSourcePlatform.APPLE_MUSIC
        )
        _state.value = PlaylistImportUiState(phase = ImportPhase.FETCHING_TRACKS, summary = summary)
        activeJob = scope.launch {
            try {
                val arr = appleAuth.fetchLibrarySongs()
                val tracks = jsonTracksToList(arr)
                if (tracks.isEmpty()) {
                    error(appleAuth.lastError ?: "No saved songs found in your Apple Music library.")
                }
                beginResolution(summary.copy(trackCount = tracks.size), tracks)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _state.update { it.copy(phase = ImportPhase.ERROR, error = e.message ?: "Failed to fetch Apple Music library.") }
            }
        }
    }

    fun startSpotifyLibraryPlaylist(playlistId: String, name: String, artworkUrl: String = "", description: String = "") {
        retryAction = { startSpotifyLibraryPlaylist(playlistId, name, artworkUrl, description) }
        activeJob?.cancel()
        cancelRequested = false
        val summary = PlaylistImportSummary(
            id = "spotify_$playlistId",
            title = name,
            description = description,
            artworkUrl = artworkUrl,
            platform = ImportSourcePlatform.SPOTIFY
        )
        _state.value = PlaylistImportUiState(phase = ImportPhase.FETCHING_TRACKS, summary = summary)
        activeJob = scope.launch {
            try {
                val arr = withContext(Dispatchers.IO) { spotifyAuth.getPlaylistTracks(playlistId) }
                val tracks = jsonTracksToList(arr)
                if (tracks.isEmpty()) {
                    error(spotifyAuth.lastError ?: "No tracks found in this Spotify playlist.")
                }
                beginResolution(summary.copy(trackCount = tracks.size), tracks)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _state.update { it.copy(phase = ImportPhase.ERROR, error = e.message ?: "Failed to fetch Spotify tracks.") }
            }
        }
    }

    fun startSpotifyLikedSongs() {
        retryAction = { startSpotifyLikedSongs() }
        activeJob?.cancel()
        cancelRequested = false
        val summary = PlaylistImportSummary(
            id = "spotify_liked_songs",
            title = "Spotify Liked Songs",
            description = "Saved tracks from your Spotify account",
            platform = ImportSourcePlatform.SPOTIFY
        )
        _state.value = PlaylistImportUiState(phase = ImportPhase.FETCHING_TRACKS, summary = summary)
        activeJob = scope.launch {
            try {
                val arr = withContext(Dispatchers.IO) { spotifyAuth.fetchLikedSongs() }
                val tracks = jsonTracksToList(arr)
                if (tracks.isEmpty()) {
                    error(spotifyAuth.lastError ?: "No liked songs found in your Spotify account.")
                }
                beginResolution(summary.copy(trackCount = tracks.size), tracks)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _state.update { it.copy(phase = ImportPhase.ERROR, error = e.message ?: "Failed to fetch Spotify liked songs.") }
            }
        }
    }

    fun saveToLibrary(onSaved: ((playlistId: String, count: Int) -> Unit)? = null) {
        val current = _state.value
        val summary = current.summary ?: return
        val approved = current.entries.filter { it.included && it.selectedCandidate != null }
        if (approved.isEmpty()) {
            _state.update { it.copy(error = "Select at least one matched track to save.") }
            return
        }
        _state.update { it.copy(phase = ImportPhase.SAVING, error = null) }
        scope.launch {
            try {
                val playlistId = summary.id.ifBlank {
                    "import_${summary.platform.name.lowercase()}_${System.currentTimeMillis()}"
                }
                withContext(Dispatchers.IO) {
                    val songEntities = mutableListOf<SongEntity>()
                    val crossRefs = mutableListOf<PlaylistSongCrossRef>()
                    approved.forEachIndexed { idx, entry ->
                        val song = entry.selectedCandidate!!.song
                        val durationSec = parseDurationSec(song.durationText) ?: (entry.source.durationMs / 1000L).toInt()
                        songEntities.add(
                            SongEntity(
                                songId = song.videoId,
                                title = song.title,
                                artistId = null,
                                artistName = song.artist,
                                albumTitle = song.albumName ?: entry.source.album.takeIf { it.isNotBlank() },
                                durationMs = durationSec * 1000L,
                                coverUrl = song.thumbnailUrl.orEmpty().ifBlank { entry.source.artworkUrl }.takeIf { it.isNotBlank() },
                                inLibrary = true
                            )
                        )
                        crossRefs.add(
                            PlaylistSongCrossRef(
                                playlistId = playlistId,
                                songId = song.videoId,
                                position = idx
                            )
                        )
                    }
                    db.playlistDao().upsertPlaylist(
                        PlaylistEntity(
                            playlistId = playlistId,
                            name = summary.title,
                            description = summary.description.ifBlank {
                                "Imported from ${summary.platform.label} (${songEntities.size} tracks)"
                            },
                            coverUrl = summary.artworkUrl.takeIf { it.isNotBlank() }
                        )
                    )
                    db.songDao().upsertSongsPreservingUserState(songEntities)
                    db.playlistDao().addSongsToPlaylist(crossRefs)
                }
                _state.update {
                    it.copy(
                        phase = ImportPhase.DONE,
                        savedCount = approved.size,
                        savedPlaylistId = playlistId
                    )
                }
                onSaved?.invoke(playlistId, approved.size)
            } catch (e: Exception) {
                _state.update { it.copy(phase = ImportPhase.ERROR, error = "Failed to save playlist: ${e.message}") }
            }
        }
    }

    // ── Fetch helpers ────────────────────────────────────────────────────────

    private suspend fun fetchAppleFromUrl(url: String): Pair<PlaylistImportSummary, List<SourceImportTrack>> {
        val pair = if (url.contains("/album/")) {
            appleAuth.fetchPublicAlbum(url)
        } else {
            appleAuth.fetchPublicPlaylist(url)
        } ?: error(appleAuth.lastError ?: "Could not load Apple Music link.")
        val (info, tracksArr) = pair
        val summary = PlaylistImportSummary(
            id = "apple_${info.optString("id").ifBlank { System.currentTimeMillis().toString() }}",
            title = info.optString("name", "Apple Music Playlist"),
            description = info.optString("description"),
            artworkUrl = info.optString("artworkUrl"),
            platform = ImportSourcePlatform.APPLE_MUSIC
        )
        return summary to jsonTracksToList(tracksArr)
    }

    private suspend fun fetchSpotifyFromUrl(url: String): Pair<PlaylistImportSummary, List<SourceImportTrack>> {
        val id = SpotifyImporter.extractPlaylistId(url)
            ?: error("Invalid Spotify playlist URL.")
        val (title, rawTracks) = SpotifyImporter.fetchPlaylistTracks(id)
        val summary = PlaylistImportSummary(
            id = "spotify_$id",
            title = title,
            platform = ImportSourcePlatform.SPOTIFY
        )
        val tracks = rawTracks.map { SourceImportTrack(title = it.title, artist = it.artist) }
        return summary to tracks
    }

    private suspend fun fetchYoutubeFromUrl(url: String): Pair<PlaylistImportSummary, List<SourceImportTrack>> =
        withContext(Dispatchers.IO) {
            val id = extractYoutubePlaylistId(url)
                ?: error("Invalid YouTube Music playlist URL.")
            val browseId = if (id.startsWith("VL") || id.startsWith("OLAK")) id else "VL$id"
            val entries = YtMusicRepository.playlistEntries(browseId).getOrElse {
                error(it.message ?: "Failed to load YouTube Music playlist.")
            }
            val summary = PlaylistImportSummary(
                id = "yt_$id",
                title = "YouTube Music Playlist",
                artworkUrl = entries.firstOrNull()?.thumbnailUrl.orEmpty(),
                platform = ImportSourcePlatform.YOUTUBE
            )
            val tracks = entries.map { s ->
                SourceImportTrack(
                    title = s.title,
                    artist = s.artist,
                    album = s.albumName.orEmpty(),
                    durationMs = (parseDurationSec(s.durationText) ?: 0) * 1000L,
                    artworkUrl = s.thumbnailUrl.orEmpty()
                )
            }
            summary to tracks
        }

    private fun jsonTracksToList(arr: JSONArray): List<SourceImportTrack> {
        val out = mutableListOf<SourceImportTrack>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val title = o.optString("title").trim()
            if (title.isBlank()) continue
            out.add(
                SourceImportTrack(
                    title = title,
                    artist = o.optString("artist").trim(),
                    album = o.optString("album").trim(),
                    durationMs = o.optLong("durationMs", 0L),
                    artworkUrl = o.optString("artworkUrl").ifBlank { o.optString("coverUrl") }
                )
            )
        }
        return out
    }

    // ── Parallel Matching ────────────────────────────────────────────────────

    private suspend fun beginResolution(summary: PlaylistImportSummary, tracks: List<SourceImportTrack>) {
        val initialEntries = tracks.map { ImportTrackEntry(source = it) }
        _state.update {
            it.copy(
                phase = ImportPhase.RESOLVING,
                summary = summary,
                entries = initialEntries,
                resolvedCount = 0,
                failedCount = 0
            )
        }

        val semaphore = Semaphore(RESOLUTION_CONCURRENCY)
        coroutineScope {
            tracks.indices.map { idx ->
                async(Dispatchers.IO) {
                    semaphore.withPermit {
                        if (cancelRequested) return@withPermit
                        updateEntry(idx) { it.copy(status = TrackMatchStatus.RESOLVING) }
                        val resolved = resolveOne(tracks[idx])
                        if (!cancelRequested) {
                            updateEntry(idx) { resolved }
                            recountAndEmit()
                        }
                        kotlinx.coroutines.delay(REQUEST_PACING_MS)
                    }
                }
            }.awaitAll()
        }

        if (!cancelRequested) {
            recountAndEmit(nextPhase = ImportPhase.REVIEW)
        }
    }

    private suspend fun resolveOne(source: SourceImportTrack): ImportTrackEntry {
        val query = listOf(source.title, source.artist).filter { it.isNotBlank() }.joinToString(" ")
        var songs: List<Song> = emptyList()
        for (attempt in 0..MAX_SEARCH_RETRIES) {
            if (cancelRequested) break
            val fetched = kotlinx.coroutines.withTimeoutOrNull(PER_TRACK_TIMEOUT_MS) {
                runCatching {
                    YtMusicRepository.search(query, SearchFilter.SONGS).getOrNull()
                        ?.filterIsInstance<SearchResult.Track>()
                        ?.map { it.song }
                        .orEmpty()
                }.getOrDefault(emptyList())
            }.orEmpty()
            if (fetched.isNotEmpty()) {
                songs = fetched
                break
            }
            if (attempt < MAX_SEARCH_RETRIES) {
                kotlinx.coroutines.delay(600L * (attempt + 1))
            }
        }

        val scored = songs
            .map { ScoredCandidate(it, scoreCandidate(source, it)) }
            .filter { it.confidence >= MIN_CONFIDENCE || songs.size == 1 }
            .sortedByDescending { it.confidence }
            .take(MAX_CANDIDATES)

        val best = scored.firstOrNull()
        return if (best != null && (best.confidence >= EARLY_ACCEPT_CONFIDENCE || best.confidence >= MIN_CONFIDENCE)) {
            ImportTrackEntry(
                source = source,
                status = TrackMatchStatus.MATCHED,
                selectedCandidate = best,
                candidates = scored,
                included = true
            )
        } else {
            ImportTrackEntry(
                source = source,
                status = TrackMatchStatus.FAILED,
                selectedCandidate = null,
                candidates = songs.take(MAX_CANDIDATES).map { ScoredCandidate(it, scoreCandidate(source, it)) },
                included = false
            )
        }
    }

    private fun updateEntry(index: Int, transform: (ImportTrackEntry) -> ImportTrackEntry) {
        _state.update { current ->
            if (index !in current.entries.indices) return@update current
            val mutable = current.entries.toMutableList()
            mutable[index] = transform(mutable[index])
            current.copy(entries = mutable)
        }
    }

    private fun recount(list: List<ImportTrackEntry>): Pair<Int, Int> {
        var resolved = 0
        var failed = 0
        for (e in list) {
            when (e.status) {
                TrackMatchStatus.MATCHED -> resolved++
                TrackMatchStatus.FAILED -> failed++
                else -> {}
            }
        }
        return resolved to failed
    }

    private fun recountAndEmit(nextPhase: ImportPhase? = null) {
        _state.update { current ->
            val (res, fail) = recount(current.entries)
            current.copy(
                resolvedCount = res,
                failedCount = fail,
                phase = nextPhase ?: current.phase
            )
        }
    }
}
