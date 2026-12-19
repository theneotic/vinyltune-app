package com.theneotic.vinyltune.data.local.backup

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

enum class BackupCadence(val intervalDays: Long, val label: String) {
    OFF(0L, "Off"),
    DAILY(1L, "Daily"),
    WEEKLY(7L, "Weekly"),
    MONTHLY(30L, "Monthly"),
}

/**
 * WorkManager periodic local backup worker wrapping [BackupEngine].
 * Retains the latest 5 rotating backup ZIP archives under app external files.
 */
class ScheduledBackupWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = runCatching {
        val dir = File(applicationContext.getExternalFilesDir(null) ?: applicationContext.filesDir, "vinyltune_backups")
            .apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        val outFile = File(dir, "vinyltune_auto_$stamp.zip")
        BackupEngine(applicationContext).createBackupZip(outFile)
        // Rotate: keep newest 5 automatic archives
        dir.listFiles { f -> f.name.startsWith("vinyltune_auto_") && f.name.endsWith(".zip") }
            ?.sortedByDescending { it.lastModified() }
            ?.drop(5)
            ?.forEach { runCatching { it.delete() } }
        Result.success()
    }.getOrElse { Result.retry() }

    companion object {
        private const val WORK_NAME = "vinyltune_scheduled_backup"

        fun schedule(context: Context, cadence: BackupCadence) {
            val wm = WorkManager.getInstance(context.applicationContext)
            if (cadence == BackupCadence.OFF || cadence.intervalDays <= 0L) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            val request = PeriodicWorkRequestBuilder<ScheduledBackupWorker>(cadence.intervalDays, TimeUnit.DAYS)
                .build()
            wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
        }
    }
}
