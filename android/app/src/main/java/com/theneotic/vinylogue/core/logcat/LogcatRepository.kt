package com.theneotic.vinylogue.core.logcat

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader

class LogcatRepository(private val context: Context) {

    fun observeEntries(): Flow<List<LogEntry>> =
        combine(GlobalLog.logs, observeSystemLogcat()) { globalEntries, systemEntries ->
            (globalEntries + systemEntries)
                .distinctBy { it.time to it.message }
                .sortedBy { it.time }
        }.flowOn(Dispatchers.Default)

    fun observeSystemLogcat(): Flow<List<LogEntry>> = flow {
        val pid = android.os.Process.myPid()
        try {
            val process = Runtime.getRuntime().exec(arrayOf("logcat", "-d", "-v", "time", "--pid=$pid"))
            val reader = BufferedReader(InputStreamReader(process.inputStream))
            val entries = mutableListOf<LogEntry>()
            var line: String? = reader.readLine()
            while (line != null) {
                entries.add(LogEntry(System.currentTimeMillis(), android.util.Log.DEBUG, "System", line))
                line = reader.readLine()
            }
            emit(entries.takeLast(500))
        } catch (_: Exception) {
            emit(emptyList())
        }
    }.flowOn(Dispatchers.IO)

    suspend fun exportLogs(content: String): Uri = withContext(Dispatchers.IO) {
        val exportDir = File(context.cacheDir, "shared_logs").apply { if (!exists()) mkdirs() }
        val exportFile = File(exportDir, "vinylogue-debug-${System.currentTimeMillis()}.txt")
        exportFile.writeText(content, Charsets.UTF_8)
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", exportFile)
    }
}
