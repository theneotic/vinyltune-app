package com.theneotic.vinyltune.core.logcat

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import java.text.SimpleDateFormat
import java.util.*

data class LogEntry(
    val time: Long,
    val level: Int,
    val tag: String?,
    val message: String
)

object GlobalLog {
    private const val MAX_ENTRIES = 1_000
    private val _logs = MutableStateFlow<List<LogEntry>>(emptyList())
    val logs = _logs.asStateFlow()

    private val timeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault())

    fun append(level: Int, tag: String?, message: String) {
        val entry = LogEntry(System.currentTimeMillis(), level, tag, message)
        val current = _logs.value
        val updated = if (current.size >= MAX_ENTRIES) {
            current.drop(current.size - MAX_ENTRIES + 1) + entry
        } else {
            current + entry
        }
        _logs.value = updated
    }

    fun clear() {
        _logs.value = emptyList()
    }

    fun format(entry: LogEntry): String {
        val ts = timeFormat.format(Date(entry.time))
        val lvl = when (entry.level) {
            android.util.Log.VERBOSE -> "V"
            android.util.Log.DEBUG -> "D"
            android.util.Log.INFO -> "I"
            android.util.Log.WARN -> "W"
            android.util.Log.ERROR -> "E"
            else -> "?"
        }
        val tag = entry.tag ?: "Vinyltune"
        return "[$ts] $lvl/$tag: ${entry.message}"
    }

    fun formatFullStackTrace(throwable: Throwable): String {
        val sb = StringBuilder()
        val visited = Collections.newSetFromMap(IdentityHashMap<Throwable, Boolean>())
        fun dump(t: Throwable, label: String, indent: String) {
            if (!visited.add(t)) {
                sb.appendLine("${indent}${label}[CIRCULAR REFERENCE: ${t.javaClass.name}: ${t.message}]")
                return
            }
            sb.appendLine("${indent}${label}${t.javaClass.name}: ${t.message}")
            for (frame in t.stackTrace) {
                sb.appendLine("${indent}    at ${frame.className}.${frame.methodName}(${frame.fileName ?: "Unknown"}:${frame.lineNumber})")
            }
            t.suppressed?.forEachIndexed { idx, sup ->
                dump(sup, "Suppressed #${idx + 1}: ", "$indent    ")
            }
            t.cause?.let { cause ->
                dump(cause, "Caused by: ", indent)
            }
        }
        dump(throwable, "", "")
        return sb.toString()
    }

    fun getFormattedLogs(): String {
        return _logs.value.joinToString("\n") { format(it) }
    }
}

/** Intercepts all Timber logs and forwards them to the in-memory circular ring buffer */
class GlobalLogTree : Timber.DebugTree() {
    override fun log(priority: Int, tag: String?, message: String, t: Throwable?) {
        try {
            val finalMessage = if (t != null) "$message\n${GlobalLog.formatFullStackTrace(t)}" else message
            GlobalLog.append(priority, tag, finalMessage)
        } catch (_: Exception) {}
    }
}
