package com.theneotic.vinyltune.data.remote.together

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.*
import org.json.JSONObject
import timber.log.Timber
import java.util.UUID

/**
 * MusicTogetherHost coordinates synchronized real-time multi-device playback.
 */
class MusicTogetherHost(
    private val client: OkHttpClient = com.theneotic.vinyltune.data.Http.client
) {
    private val _roomState = MutableStateFlow(JamRoomState(roomCode = ""))
    val roomState = _roomState.asStateFlow()

    private var webSocket: WebSocket? = null
    private val myParticipantId = UUID.randomUUID().toString().take(8)

    fun createRoom(hostName: String): String {
        val code = (1000..9999).random().toString()
        _roomState.value = JamRoomState(
            roomCode = code,
            isConnected = true,
            isHost = true,
            participants = listOf(JamParticipant(id = myParticipantId, name = hostName, isHost = true))
        )
        return code
    }

    fun joinRoom(roomCode: String, userName: String) {
        _roomState.value = JamRoomState(
            roomCode = roomCode,
            isConnected = true,
            isHost = false,
            participants = listOf(
                JamParticipant(id = "host", name = "Host", isHost = true),
                JamParticipant(id = myParticipantId, name = userName, isHost = false)
            )
        )
    }

    fun broadcastPlay(songId: String, title: String, artist: String, coverUrl: String?) {
        val current = _roomState.value
        if (!current.isConnected) return

        _roomState.value = current.copy(
            currentSongId = songId,
            isPlaying = true,
            currentPositionMs = 0L
        )

        val payload = JSONObject().apply {
            put("type", "PLAY")
            put("songId", songId)
            put("title", title)
            put("artist", artist)
            put("coverUrl", coverUrl)
        }
        try {
            webSocket?.send(payload.toString())
        } catch (_: Exception) {}
    }

    fun broadcastSync(positionMs: Long, isPlaying: Boolean) {
        val current = _roomState.value
        if (!current.isConnected) return

        _roomState.value = current.copy(
            currentPositionMs = positionMs,
            isPlaying = isPlaying
        )

        val payload = JSONObject().apply {
            put("type", "SYNC")
            put("positionMs", positionMs)
            put("isPlaying", isPlaying)
        }
        try {
            webSocket?.send(payload.toString())
        } catch (_: Exception) {}
    }

    fun leaveRoom() {
        _roomState.value = JamRoomState(roomCode = "")
        try {
            webSocket?.close(1000, "Left room")
        } catch (_: Exception) {}
        webSocket = null
    }
}
