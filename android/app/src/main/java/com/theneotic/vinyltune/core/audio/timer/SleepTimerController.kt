package com.theneotic.vinyltune.core.audio.timer

import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.ln

/**
 * SleepTimerController governs automatic playback cessation with a 30-second
 * logarithmic volume fade-out.
 */
class SleepTimerController(private val player: ExoPlayer) {
    private var timerJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private val _remainingSeconds = MutableStateFlow<Long?>(null)
    val remainingSeconds = _remainingSeconds.asStateFlow()

    fun startTimer(durationMinutes: Int) {
        timerJob?.cancel()
        val totalSeconds = durationMinutes * 60L

        timerJob = scope.launch {
            for (sec in totalSeconds downTo 0) {
                _remainingSeconds.value = sec
                // Gentle logarithmic volume fade-out during final 30 seconds
                if (sec <= 30) {
                    val fadeRatio = (sec.toFloat() / 30f).coerceIn(0.01f, 1f)
                    val logVolume = (ln(fadeRatio * 9 + 1) / ln(10f)).coerceIn(0f, 1f)
                    player.volume = logVolume
                }
                delay(1000)
            }
            player.pause()
            player.volume = 1f
            _remainingSeconds.value = null
        }
    }

    fun startTimerUntilEndOfTrack() {
        timerJob?.cancel()
        val remainingMs = (player.duration - player.currentPosition).coerceAtLeast(0L)
        val durationMinutes = (remainingMs / 60000).toInt().coerceAtLeast(1)
        startTimer(durationMinutes)
    }

    fun cancelTimer() {
        timerJob?.cancel()
        player.volume = 1f
        _remainingSeconds.value = null
    }
}
