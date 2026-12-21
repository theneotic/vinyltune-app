package com.theneotic.vinyltune.ui.explore

import android.content.Context
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.theneotic.vinyltune.core.database.entity.SongEntity
import com.theneotic.vinyltune.core.database.entity.YouTubeAccountEntity
import com.theneotic.vinyltune.data.model.EntityType
import com.theneotic.vinyltune.data.model.SearchFilter
import com.theneotic.vinyltune.data.model.SearchHistoryEntity
import com.theneotic.vinyltune.data.model.SearchResult
import com.theneotic.vinyltune.data.model.Song
import com.theneotic.vinyltune.data.model.UiState
import com.theneotic.vinyltune.data.remote.online.OnlineMusicRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

private const val SEARCH_HISTORY_PREFS = "vinyltune_search_history_prefs"
private const val KEY_HISTORY = "history_json"

private fun SongEntity.toSearchSong(): Song {
    val durText = if (durationMs > 0L) {
        val sec = durationMs / 1000L
        "%d:%02d".format(sec / 60L, sec % 60L)
    } else null
    return Song(
        videoId = songId,
        title = title,
        artist = artistName,
        thumbnailUrl = coverUrl,
        durationText = durText,
        artistId = artistId,
        fromAutoplay = false,
    )
}

private fun Song.toSongEntity(): SongEntity = SongEntity(
    songId = videoId,
    title = title,
    artistId = artistId,
    artistName = artist,
    albumTitle = null,
    durationMs = 0L,
    coverUrl = thumbnailUrl,
    audioUrl = "https://www.youtube.com/watch?v=$videoId",
)

private fun loadSearchHistory(context: Context): List<SearchHistoryEntity> {
    val raw = context.getSharedPreferences(SEARCH_HISTORY_PREFS, Context.MODE_PRIVATE)
        .getString(KEY_HISTORY, null) ?: return emptyList()
    return runCatching {
        val arr = JSONArray(raw)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            SearchHistoryEntity(
                id = o.optString("id"),
                title = o.optString("title"),
                subtitle = o.optString("subtitle", "Search"),
                artworkUrl = o.optString("artworkUrl").takeIf { it.isNotBlank() },
                entityType = EntityType.OTHER,
            )
        }
    }.getOrDefault(emptyList())
}

private fun saveSearchHistory(context: Context, list: List<SearchHistoryEntity>) {
    val arr = JSONArray().apply {
        list.take(25).forEach { h ->
            put(
                JSONObject().apply {
                    put("id", h.id)
                    put("title", h.title)
                    put("subtitle", h.subtitle)
                    put("artworkUrl", h.artworkUrl.orEmpty())
                }
            )
        }
    }
    context.getSharedPreferences(SEARCH_HISTORY_PREFS, Context.MODE_PRIVATE)
        .edit().putString(KEY_HISTORY, arr.toString()).apply()
}

/**
 * Stateful host connecting the full `SearchScreen` engine (debounced typeahead,
 * filter chips, persistent search history, top-result card, and live playback)
 * into Vinyltune's main navigation shell.
 */
@Composable
fun VinyltuneSearchTab(
    localSongs: List<SongEntity>,
    activeAccount: YouTubeAccountEntity?,
    currentSong: SongEntity?,
    isPlaying: Boolean,
    onSongSelected: (SongEntity) -> Unit,
    onPlayQueue: ((List<SongEntity>, Int) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val onlineRepo = remember { OnlineMusicRepository(context) }
    val listState = rememberLazyListState()

    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(SearchFilter.ALL) }
    var results by remember { mutableStateOf<UiState<List<SearchResult>>?>(null) }
    var typeaheadResults by remember { mutableStateOf<List<SearchResult>>(emptyList()) }
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var history by remember { mutableStateOf(loadSearchHistory(context)) }
    var scrollResetTrigger by remember { mutableIntStateOf(0) }
    var focusRequested by remember { mutableStateOf(false) }

    fun pushHistory(term: String) {
        val clean = term.trim()
        if (clean.isBlank()) return
        val entry = SearchHistoryEntity(
            id = "q_${clean.lowercase()}",
            title = clean,
            subtitle = "Recent search",
            artworkUrl = null,
            entityType = EntityType.OTHER,
        )
        val updated = (listOf(entry) + history.filterNot { it.title.equals(clean, ignoreCase = true) }).take(25)
        history = updated
        saveSearchHistory(context, updated)
    }

    fun executeSearch(term: String = query) {
        val clean = term.trim()
        if (clean.isBlank()) {
            results = null
            return
        }
        pushHistory(clean)
        scrollResetTrigger++
        results = UiState.Loading
        scope.launch {
            runCatching {
                val found = onlineRepo.searchOnline(clean, activeAccount?.cookie)
                    .distinctBy { it.songId }
                    .map { SearchResult.Track(it.toSearchSong()) }
                val localMatches = localSongs
                    .filter { it.title.contains(clean, true) || it.artistName.contains(clean, true) }
                    .distinctBy { it.songId }
                    .map { SearchResult.Track(it.toSearchSong()) }
                val merged = (found + localMatches).distinctBy {
                    (it as SearchResult.Track).song.videoId
                }
                results = UiState.Success(merged)
            }.onFailure { err ->
                results = UiState.Error(err.message ?: "Search failed")
            }
        }
    }

    // 150ms debounced typeahead & autocomplete
    LaunchedEffect(query, activeAccount?.cookie) {
        val clean = query.trim()
        if (clean.length < 2) {
            typeaheadResults = emptyList()
            suggestions = emptyList()
            return@LaunchedEffect
        }
        delay(150L)
        val localQuick = localSongs
            .filter { it.title.contains(clean, true) || it.artistName.contains(clean, true) }
            .take(4)
            .map { it.toSearchSong() }
        val remoteQuick = runCatching {
            onlineRepo.searchOnline(clean, activeAccount?.cookie).take(6).map { it.toSearchSong() }
        }.getOrDefault(emptyList())
        val combined = (remoteQuick + localQuick).distinctBy { it.videoId }.take(6)
        suggestions = listOf(clean) + combined.map { it.title }.distinct().take(4)
        typeaheadResults = combined.map { SearchResult.Track(it) }
    }

    SearchScreen(
        query = query,
        onQueryChange = { query = it },
        filter = filter,
        currentSong = currentSong?.toSearchSong(),
        isPlaying = isPlaying,
        onFilterChange = { next ->
            filter = next
            if (query.isNotBlank()) executeSearch(query)
        },
        results = results,
        loadingMore = false,
        onLoadMore = {},
        listState = listState,
        scrollResetTrigger = scrollResetTrigger,
        focusRequested = focusRequested,
        onFocusHandled = { focusRequested = false },
        onSongClick = { queue, index ->
            val entities = queue.map { it.toSongEntity() }
            onPlayQueue?.invoke(entities, index) ?: onSongSelected(entities[index])
        },
        onSongLongPress = { song -> onSongSelected(song.toSongEntity()) },
        onSongSwipe = { song -> onSongSelected(song.toSongEntity()) },
        onTopResultPlay = { song -> onSongSelected(song.toSongEntity()) },
        onTopResultPlaylist = { song -> onSongSelected(song.toSongEntity()) },
        onBrowseClick = { item ->
            query = item.title
            executeSearch(item.title)
        },
        history = history,
        suggestions = suggestions,
        typeaheadResults = typeaheadResults,
        onSubmit = { executeSearch(query) },
        onSuggestionClick = { term ->
            query = term
            executeSearch(term)
        },
        onHistoryClick = { entity ->
            query = entity.title
            executeSearch(entity.title)
        },
        onHistoryRemove = { id ->
            val updated = history.filterNot { it.id == id }
            history = updated
            saveSearchHistory(context, updated)
        },
        onHistoryClear = {
            history = emptyList()
            saveSearchHistory(context, emptyList())
        },
        modifier = modifier,
        contentPadding = PaddingValues(bottom = 132.dp),
        topPadding = 12.dp,
    )
}
