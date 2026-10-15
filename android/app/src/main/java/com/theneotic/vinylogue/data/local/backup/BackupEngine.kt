package com.theneotic.vinylogue.data.local.backup

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.*
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class BackupEngine(private val context: Context) {

    suspend fun createBackupZip(outputFile: File) = withContext(Dispatchers.IO) {
        val dbFile = context.getDatabasePath("vinylogue.db")
        val walFile = File(dbFile.parent, "vinylogue.db-wal")
        val shmFile = File(dbFile.parent, "vinylogue.db-shm")

        ZipOutputStream(BufferedOutputStream(FileOutputStream(outputFile))).use { zos ->
            fun addFileToZip(file: File, entryName: String) {
                if (!file.exists()) return
                zos.putNextEntry(ZipEntry(entryName))
                file.inputStream().use { it.copyTo(zos) }
                zos.closeEntry()
            }
            addFileToZip(dbFile, "vinylogue.db")
            addFileToZip(walFile, "vinylogue.db-wal")
            addFileToZip(shmFile, "vinylogue.db-shm")
        }
    }

    suspend fun restoreFromArchive(zipFile: File): Boolean = withContext(Dispatchers.IO) {
        val targetDir = context.getDatabasePath("vinylogue.db").parentFile ?: return@withContext false
        ZipInputStream(BufferedInputStream(FileInputStream(zipFile))).use { zis ->
            var entry: ZipEntry? = zis.nextEntry
            while (entry != null) {
                val fileName = File(entry.name).name
                if (fileName.endsWith(".db") || fileName.endsWith("-wal") || fileName.endsWith("-shm")) {
                    val destFile = File(targetDir, fileName)
                    FileOutputStream(destFile).use { fos ->
                        zis.copyTo(fos)
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        true
    }
}
