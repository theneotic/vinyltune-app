package com.theneotic.vinyltune.core.download

import com.theneotic.vinyltune.data.model.Song
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface DownloadState {
    data object Queued : DownloadState
    data class Running(val fraction: Float) : DownloadState
    data class Failed(val reason: String) : DownloadState
}

data class DownloadedCollection(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val thumbnailUrl: String? = null,
    val songIds: List<String> = emptyList(),
    val songs: List<Song> = emptyList(),
    val playlist: Boolean = false,
)

object Downloads {
    private val _active = MutableStateFlow<Map<String, DownloadState>>(emptyMap())
    val active: StateFlow<Map<String, DownloadState>> = _active.asStateFlow()

    private val _saved = MutableStateFlow<Map<String, Song>>(emptyMap())
    val saved: StateFlow<Map<String, Song>> = _saved.asStateFlow()

    private val _collections = MutableStateFlow<List<DownloadedCollection>>(emptyList())
    val collections: StateFlow<List<DownloadedCollection>> = _collections.asStateFlow()

    fun pageIdFor(collectionId: String): String = "offline_collection:$collectionId"

    fun updateSaved(songs: List<Song>) {
        _saved.value = songs.associateBy { it.videoId }
    }

    fun updateProgress(videoId: String, state: DownloadState?) {
        val next = _active.value.toMutableMap()
        if (state == null) next.remove(videoId) else next[videoId] = state
        _active.value = next
    }

    fun cancel(videoId: String) {
        updateProgress(videoId, null)
    }
}
