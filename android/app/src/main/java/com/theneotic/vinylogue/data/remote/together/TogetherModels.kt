package com.theneotic.vinylogue.data.remote.together

data class JamParticipant(
    val id: String,
    val name: String,
    val isHost: Boolean = false
)

data class JamRoomState(
    val roomCode: String,
    val isConnected: Boolean = false,
    val isHost: Boolean = false,
    val participants: List<JamParticipant> = emptyList(),
    val currentSongId: String? = null,
    val currentPositionMs: Long = 0L,
    val isPlaying: Boolean = false
)

sealed interface JamCommand {
    data class PlayTrack(val songId: String, val title: String, val artist: String, val coverUrl: String?) : JamCommand
    data class SyncPlayback(val positionMs: Long, val isPlaying: Boolean) : JamCommand
    data class UserJoined(val participant: JamParticipant) : JamCommand
    data class UserLeft(val participantId: String) : JamCommand
}
