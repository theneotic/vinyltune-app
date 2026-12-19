package com.theneotic.vinyltune.data.remote.lyrics

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Built-in Lyrics Editor state controller with 50-step undo/redo, live tap-to-timestamp,
 * batch ±ms shift, split/delete, and LRC/MLX export.
 */
@Stable
class LyricsEditorState(initial: List<LyricsLine>) {
    private val undoStack = ArrayDeque<List<LyricsLine>>()
    private val redoStack = ArrayDeque<List<LyricsLine>>()
    private val maxHistory = 50

    var lines by mutableStateOf(initial.sortedBy { it.startTimeMs })
        private set

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    private fun pushSnapshot(next: List<LyricsLine>) {
        if (undoStack.size >= maxHistory) undoStack.removeFirst()
        undoStack.addLast(lines)
        redoStack.clear()
        lines = next.sortedBy { it.startTimeMs }
    }

    fun undo() {
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(lines)
        lines = prev
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(lines)
        lines = next
    }

    fun updateText(index: Int, text: String) {
        if (index !in lines.indices) return
        val mutable = lines.toMutableList()
        mutable[index] = mutable[index].copy(text = text)
        pushSnapshot(mutable)
    }

    fun stampTime(index: Int, timeMs: Long) {
        if (index !in lines.indices) return
        val mutable = lines.toMutableList()
        mutable[index] = mutable[index].copy(startTimeMs = timeMs.coerceAtLeast(0L))
        pushSnapshot(mutable)
    }

    fun shiftAll(deltaMs: Long) {
        pushSnapshot(lines.map { it.copy(startTimeMs = (it.startTimeMs + deltaMs).coerceAtLeast(0L)) })
    }

    fun deleteLine(index: Int) {
        if (index !in lines.indices) return
        val mutable = lines.toMutableList()
        mutable.removeAt(index)
        pushSnapshot(mutable)
    }

    fun addLine(timeMs: Long, text: String = "") {
        val mutable = lines.toMutableList()
        mutable.add(LyricsLine(startTimeMs = timeMs.coerceAtLeast(0L), text = text))
        pushSnapshot(mutable)
    }

    fun exportLrc(): String = lines.sortedBy { it.startTimeMs }.joinToString("\n") { line ->
        val ms = line.startTimeMs.coerceAtLeast(0L)
        val min = ms / 60_000L
        val sec = (ms % 60_000L) / 1_000L
        val centi = (ms % 1_000L) / 10L
        "[%02d:%02d.%02d]%s".format(min, sec, centi, line.text)
    }

    fun exportMlx(title: String? = null, artist: String? = null): String =
        MlxFormat.build(lines, title = title, artist = artist)
}
