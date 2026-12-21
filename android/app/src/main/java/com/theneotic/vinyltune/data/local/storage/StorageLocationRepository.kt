package com.theneotic.vinyltune.data.local.storage

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.compose.runtime.Immutable
import androidx.core.net.toUri
import coil3.imageLoader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

enum class StorageFolderKind(
    val defaultDirectoryName: String,
) {
    SONG_CACHE(defaultDirectoryName = "audio_preload"),
    DOWNLOADS(defaultDirectoryName = "vinyl_downloads"),
    IMAGE_CACHE(defaultDirectoryName = "image_cache"),
    CANVAS_CACHE(defaultDirectoryName = "canvas"),
    LYRICS_CACHE(defaultDirectoryName = "vinyltune_lyrics"),
    ARTWORK_CACHE(defaultDirectoryName = "artwork_cache"),
}

enum class StorageLocationKind {
    INTERNAL,
    REMOVABLE,
    CUSTOM_TREE,
}

@Immutable
data class StorageLocationOption(
    val id: String,
    val kind: StorageLocationKind,
    val volumeLabel: String?,
    val rootPath: String,
    val treeUri: String? = null,
    val availableBytes: Long,
    val totalBytes: Long,
    val isSelected: Boolean,
)

@Immutable
data class StorageLocationOptions(
    val values: List<StorageLocationOption>,
) {
    val size: Int get() = values.size

    operator fun get(index: Int): StorageLocationOption = values[index]

    fun firstOrNull(predicate: (StorageLocationOption) -> Boolean): StorageLocationOption? =
        values.firstOrNull(predicate)

    fun forEach(action: (StorageLocationOption) -> Unit) {
        values.forEach(action)
    }
}

@Immutable
data class StorageFolderSelection(
    val selectedOption: StorageLocationOption,
    val options: StorageLocationOptions,
)

@Immutable
data class StorageUsage(
    val downloadsBytes: Long,
    val songCacheBytes: Long,
    val imageCacheBytes: Long,
    val canvasCacheBytes: Long,
    val lyricsCacheBytes: Long = 0L,
    val databaseBytes: Long = 0L,
    val otherBytes: Long = 0L,
) {
    val totalBytes: Long
        get() = downloadsBytes + songCacheBytes + imageCacheBytes + canvasCacheBytes + lyricsCacheBytes + databaseBytes + otherBytes
}

@Immutable
data class StorageCacheLimits(
    val maxSongCacheMb: Int = DEFAULT_MAX_SONG_CACHE_MB,
    val maxImageCacheMb: Int = DEFAULT_MAX_IMAGE_CACHE_MB,
    val maxCanvasCacheMb: Int = DEFAULT_MAX_CANVAS_CACHE_MB,
    val smartTrimmerEnabled: Boolean = false,
) {
    companion object {
        const val UNLIMITED_MB = -1
        const val DEFAULT_MAX_SONG_CACHE_MB = 1024
        const val DEFAULT_MAX_IMAGE_CACHE_MB = 512
        const val DEFAULT_MAX_CANVAS_CACHE_MB = 150
    }
}

enum class StorageMigrationPhase {
    CACHE,
    DOWNLOADS,
}

@Immutable
data class StorageMigrationProgress(
    val phase: StorageMigrationPhase,
    val percent: Int,
)

enum class StorageCacheKind {
    SONGS,
    DOWNLOADS,
    IMAGES,
    CANVAS,
    LYRICS,
    DATABASE,
}

@Immutable
data class StorageCacheClearProgress(
    val kind: StorageCacheKind,
    val percent: Int,
)

sealed interface StorageFolderUpdateResult {
    data object Success : StorageFolderUpdateResult
    data object InvalidTree : StorageFolderUpdateResult
    data object UnsupportedProvider : StorageFolderUpdateResult
    data object NotWritable : StorageFolderUpdateResult
}

sealed interface StorageCacheClearResult {
    data object Success : StorageCacheClearResult
    data object Failed : StorageCacheClearResult
}

class StorageLocationRepository(
    private val context: Context,
) {
    private val appContext: Context = context.applicationContext
    private val prefs = appContext.getSharedPreferences(STORAGE_PREFS_NAME, Context.MODE_PRIVATE)

    private val _selection = MutableStateFlow(buildSelection())
    val selection: Flow<StorageFolderSelection> = _selection.asStateFlow()

    private val _limits = MutableStateFlow(readLimits())
    val limits: Flow<StorageCacheLimits> = _limits.asStateFlow()

    val usage: Flow<StorageUsage> =
        flow {
            while (true) {
                emit(measureUsage())
                delay(USAGE_REFRESH_INTERVAL_MS)
            }
        }
            .distinctUntilChanged()
            .flowOn(Dispatchers.IO)

    fun currentSelection(): StorageFolderSelection = buildSelection().also { _selection.value = it }

    fun currentLimits(): StorageCacheLimits = readLimits().also { _limits.value = it }

    fun refreshSelection() {
        _selection.value = buildSelection()
    }

    suspend fun measureUsage(): StorageUsage = withContext(Dispatchers.IO) {
        val songCacheBytes = activeDirectory(StorageFolderKind.SONG_CACHE).directorySizeBytes()
        val imageDirBytes = activeDirectory(StorageFolderKind.IMAGE_CACHE).directorySizeBytes()
        val imageCacheBytes =
            runCatching { appContext.imageLoader.diskCache?.size }
                .getOrNull()
                ?.takeIf { it > 0L }
                ?: imageDirBytes
        val canvasCacheBytes = activeDirectory(StorageFolderKind.CANVAS_CACHE).directorySizeBytes()
        val lyricsCacheBytes = activeDirectory(StorageFolderKind.LYRICS_CACHE).directorySizeBytes()
        val downloadsBytes = activeDirectory(StorageFolderKind.DOWNLOADS).directorySizeBytes()
        val databaseBytes = measureDatabaseBytes()
        val knownCacheDirNames = setOf("audio_preload", "image_cache", "canvas", "vinyltune_lyrics", "databases")
        val otherBytes =
            appContext.cacheDir.listFiles()
                ?.filter { it.name !in knownCacheDirNames }
                ?.sumOf { file -> if (file.isDirectory) file.directorySizeBytes() else file.length() }
                ?: 0L

        StorageUsage(
            downloadsBytes = downloadsBytes,
            songCacheBytes = songCacheBytes,
            imageCacheBytes = imageCacheBytes,
            canvasCacheBytes = canvasCacheBytes,
            lyricsCacheBytes = lyricsCacheBytes,
            databaseBytes = databaseBytes,
            otherBytes = otherBytes,
        )
    }

    fun getDownloadsDirectory(): File = activeDirectory(StorageFolderKind.DOWNLOADS).also { it.mkdirs() }

    fun getConfiguredTreeUri(): Uri? =
        prefs.getString(KEY_FOLDER_TREE_URI, null)
            ?.takeIf(String::isNotBlank)
            ?.toUri()

    fun updateCacheLimits(limits: StorageCacheLimits) {
        prefs.edit()
            .putInt(KEY_MAX_SONG_CACHE_MB, limits.maxSongCacheMb)
            .putInt(KEY_MAX_IMAGE_CACHE_MB, limits.maxImageCacheMb)
            .putInt(KEY_MAX_CANVAS_CACHE_MB, limits.maxCanvasCacheMb)
            .putBoolean(KEY_SMART_TRIMMER, limits.smartTrimmerEnabled)
            .apply()
        _limits.value = limits
    }

    fun setMaxSongCacheMb(megabytes: Int) {
        updateCacheLimits(currentLimits().copy(maxSongCacheMb = megabytes))
    }

    fun setMaxImageCacheMb(megabytes: Int) {
        updateCacheLimits(currentLimits().copy(maxImageCacheMb = megabytes))
    }

    fun setMaxCanvasCacheMb(megabytes: Int) {
        updateCacheLimits(currentLimits().copy(maxCanvasCacheMb = megabytes))
    }

    fun setSmartTrimmerEnabled(enabled: Boolean) {
        updateCacheLimits(currentLimits().copy(smartTrimmerEnabled = enabled))
    }

    suspend fun setCustomTreeUri(
        treeUri: Uri,
        displayName: String? = null,
    ): StorageFolderUpdateResult = withContext(Dispatchers.IO) {
        if (!DocumentsContract.isTreeUri(treeUri)) {
            return@withContext StorageFolderUpdateResult.InvalidTree
        }
        val authority = treeUri.authority.orEmpty()
        if (authority.isBlank()) {
            return@withContext StorageFolderUpdateResult.UnsupportedProvider
        }
        val persisted = runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            appContext.contentResolver.takePersistableUriPermission(treeUri, flags)
        }.isSuccess
        if (!persisted) {
            return@withContext StorageFolderUpdateResult.NotWritable
        }
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
        if (docId.isNullOrBlank()) {
            return@withContext StorageFolderUpdateResult.InvalidTree
        }
        val previousUri = prefs.getString(KEY_FOLDER_TREE_URI, null)
        val label = displayName?.takeIf(String::isNotBlank) ?: docId.substringAfterLast(':').ifBlank { "Custom Folder" }
        prefs.edit()
            .putString(KEY_FOLDER_ID, "$CUSTOM_TREE_OPTION_ID_PREFIX$docId")
            .putString(KEY_FOLDER_TREE_URI, treeUri.toString())
            .putString(KEY_FOLDER_DISPLAY_NAME, label)
            .remove(KEY_FOLDER_PATH)
            .apply()
        releasePersistedPermission(previousUri, replacementUri = treeUri.toString())
        refreshSelection()
        StorageFolderUpdateResult.Success
    }

    suspend fun setStorageLocationAndMoveCache(
        optionId: String,
        onProgress: suspend (StorageMigrationProgress) -> Unit = {},
    ): StorageFolderUpdateResult = withContext(Dispatchers.IO) {
        val previousUri = prefs.getString(KEY_FOLDER_TREE_URI, null)
        val options = enumerateOptions()
        val selectedOption = options.firstOrNull { it.id == optionId }
            ?: return@withContext StorageFolderUpdateResult.UnsupportedProvider

        if (selectedOption.kind == StorageLocationKind.INTERNAL) {
            return@withContext resetFolderAndMoveCache(onProgress)
        }
        if (selectedOption.kind == StorageLocationKind.CUSTOM_TREE) {
            return@withContext StorageFolderUpdateResult.Success
        }

        val targetRoot = runCatching { File(selectedOption.rootPath).canonicalFile }.getOrNull()
            ?: return@withContext StorageFolderUpdateResult.NotWritable
        if (!targetRoot.ensureStorageRoot()) {
            return@withContext StorageFolderUpdateResult.NotWritable
        }

        val moved = moveAllDirectories(
            targetDirectory = { kind -> targetRoot.resolve(kind.defaultDirectoryName) },
            onProgress = onProgress,
        )
        if (!moved) {
            return@withContext StorageFolderUpdateResult.NotWritable
        }

        prefs.edit()
            .putString(KEY_FOLDER_ID, selectedOption.id)
            .putString(KEY_FOLDER_PATH, targetRoot.canonicalPath)
            .putString(KEY_FOLDER_DISPLAY_NAME, selectedOption.volumeLabel ?: selectedOption.id)
            .remove(KEY_FOLDER_TREE_URI)
            .apply()
        releasePersistedPermission(previousUri, replacementUri = null)
        refreshSelection()
        StorageFolderUpdateResult.Success
    }

    suspend fun resetFolderAndMoveCache(
        onProgress: suspend (StorageMigrationProgress) -> Unit = {},
    ): StorageFolderUpdateResult = withContext(Dispatchers.IO) {
        val previousUri = prefs.getString(KEY_FOLDER_TREE_URI, null)
        val moved = moveAllDirectories(
            targetDirectory = { kind -> appContext.defaultDirectory(kind) },
            onProgress = onProgress,
        )
        if (!moved) {
            return@withContext StorageFolderUpdateResult.NotWritable
        }

        prefs.edit()
            .remove(KEY_FOLDER_ID)
            .remove(KEY_FOLDER_PATH)
            .remove(KEY_FOLDER_DISPLAY_NAME)
            .remove(KEY_FOLDER_TREE_URI)
            .apply()
        releasePersistedPermission(previousUri, replacementUri = null)
        refreshSelection()
        StorageFolderUpdateResult.Success
    }

    suspend fun clearDirectory(
        kind: StorageFolderKind,
        progressKind: StorageCacheKind,
        onProgress: suspend (StorageCacheClearProgress) -> Unit = {},
    ): Boolean = withContext(Dispatchers.IO) {
        val directory = activeDirectory(kind)
        val parent = directory.parentFile ?: return@withContext false
        val trashDirectory = parent.resolve("${directory.name}.delete-${System.currentTimeMillis()}")
        val cleared = runCatching {
            if (!directory.exists()) return@runCatching true
            val targetToDelete = if (directory.renameTo(trashDirectory)) trashDirectory else directory
            val deleteRoot = targetToDelete == trashDirectory
            targetToDelete.deleteTreeSafely(
                deleteRoot = deleteRoot,
                kind = progressKind,
                onProgress = onProgress,
            )
        }.getOrDefault(false)
        cleared && directory.ensureWritableDirectory() && directory.isDirectoryEmpty()
    }

    private fun readLimits(): StorageCacheLimits =
        StorageCacheLimits(
            maxSongCacheMb = prefs.getInt(KEY_MAX_SONG_CACHE_MB, StorageCacheLimits.DEFAULT_MAX_SONG_CACHE_MB),
            maxImageCacheMb = prefs.getInt(KEY_MAX_IMAGE_CACHE_MB, StorageCacheLimits.DEFAULT_MAX_IMAGE_CACHE_MB),
            maxCanvasCacheMb = prefs.getInt(KEY_MAX_CANVAS_CACHE_MB, StorageCacheLimits.DEFAULT_MAX_CANVAS_CACHE_MB),
            smartTrimmerEnabled = prefs.getBoolean(KEY_SMART_TRIMMER, false),
        )

    private fun activeDirectory(kind: StorageFolderKind): File = cacheDirectory(appContext, kind)

    private fun buildSelection(): StorageFolderSelection {
        val options = enumerateOptions()
        val configuredId = prefs.getString(KEY_FOLDER_ID, null)?.takeIf(String::isNotBlank)
        val selected =
            options.firstOrNull { it.id == configuredId }
                ?: options.firstOrNull { it.isSelected }
                ?: options.firstOrNull { it.kind == StorageLocationKind.INTERNAL }
                ?: StorageLocationOption(
                    id = INTERNAL_OPTION_ID,
                    kind = StorageLocationKind.INTERNAL,
                    volumeLabel = null,
                    rootPath = appContext.filesDir.absolutePath,
                    availableBytes = appContext.filesDir.usableSpace,
                    totalBytes = appContext.filesDir.totalSpace,
                    isSelected = true,
                )
        return StorageFolderSelection(selectedOption = selected, options = options)
    }

    private fun enumerateOptions(): StorageLocationOptions {
        val selectedPath = prefs.getString(KEY_FOLDER_PATH, null)?.takeIf(String::isNotBlank)
        val selectedTreeUri = prefs.getString(KEY_FOLDER_TREE_URI, null)?.takeIf(String::isNotBlank)
        val selectedDisplayName = prefs.getString(KEY_FOLDER_DISPLAY_NAME, null)?.takeIf(String::isNotBlank)
        val appRoot = appContext.filesDir.canonicalFile

        val list = mutableListOf<StorageLocationOption>()
        list += appRoot.toOption(
            id = INTERNAL_OPTION_ID,
            kind = StorageLocationKind.INTERNAL,
            volumeLabel = null,
            selectedPath = if (selectedTreeUri == null) selectedPath else null,
        )

        val externalOptions = appContext.getExternalFilesDirs(null)
            .filterNotNull()
            .mapIndexedNotNull { index, directory ->
                if (directory.isPrimaryExternalStorage()) return@mapIndexedNotNull null
                val candidate = directory.resolve(EXTERNAL_ROOT_DIR_NAME).canonicalFile
                if (!candidate.ensureWritableDirectory()) return@mapIndexedNotNull null
                val volRoot = directory.storageVolumeRootPath().orEmpty().ifBlank { index.toString() }
                candidate.toOption(
                    id = "$EXTERNAL_OPTION_ID_PREFIX$volRoot",
                    kind = StorageLocationKind.REMOVABLE,
                    volumeLabel = directory.storageVolumeLabel(),
                    selectedPath = if (selectedTreeUri == null) selectedPath else null,
                )
            }
            .distinctBy { it.rootPath }
        list += externalOptions

        if (selectedTreeUri != null) {
            list += StorageLocationOption(
                id = prefs.getString(KEY_FOLDER_ID, "$CUSTOM_TREE_OPTION_ID_PREFIX$selectedTreeUri").orEmpty(),
                kind = StorageLocationKind.CUSTOM_TREE,
                volumeLabel = selectedDisplayName ?: "Custom Folder",
                rootPath = selectedTreeUri,
                treeUri = selectedTreeUri,
                availableBytes = appRoot.usableSpace,
                totalBytes = appRoot.totalSpace,
                isSelected = true,
            )
        }

        return StorageLocationOptions(list)
    }

    private fun releasePersistedPermission(previousUri: String?, replacementUri: String?) {
        if (previousUri.isNullOrBlank() || previousUri == replacementUri) return
        runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            appContext.contentResolver.releasePersistableUriPermission(previousUri.toUri(), flags)
        }
    }

    private suspend fun moveAllDirectories(
        targetDirectory: (StorageFolderKind) -> File,
        onProgress: suspend (StorageMigrationProgress) -> Unit,
    ): Boolean = try {
        val cacheKinds = listOf(
            StorageFolderKind.SONG_CACHE,
            StorageFolderKind.IMAGE_CACHE,
            StorageFolderKind.LYRICS_CACHE,
            StorageFolderKind.ARTWORK_CACHE,
        )
        movePhase(
            phase = StorageMigrationPhase.CACHE,
            moves = cacheKinds.map { kind -> activeDirectory(kind) to targetDirectory(kind) },
            onProgress = onProgress,
        )
        movePhase(
            phase = StorageMigrationPhase.DOWNLOADS,
            moves = listOf(activeDirectory(StorageFolderKind.DOWNLOADS) to targetDirectory(StorageFolderKind.DOWNLOADS)),
            onProgress = onProgress,
        )
        true
    } catch (t: Throwable) {
        if (t is CancellationException) throw t
        false
    }

    private suspend fun movePhase(
        phase: StorageMigrationPhase,
        moves: List<Pair<File, File>>,
        onProgress: suspend (StorageMigrationProgress) -> Unit,
    ) {
        val totalBytes = moves.sumOf { (source, target) -> source.migrationByteCount(target) }
        var lastPercent = -1
        suspend fun report(movedBytes: Long) {
            currentCoroutineContext().ensureActive()
            val percent = if (totalBytes <= 0L) 100 else ((movedBytes.coerceIn(0L, totalBytes) * 100L) / totalBytes).toInt()
            if (percent != lastPercent) {
                lastPercent = percent
                onProgress(StorageMigrationProgress(phase = phase, percent = percent))
            }
        }
        report(0L)
        val buffer = ByteArray(COPY_BUFFER_BYTES)
        var movedBytes = 0L
        moves.forEach { (source, target) ->
            val canonicalSource = source.canonicalFile
            val canonicalTarget = target.canonicalFile
            if (canonicalSource == canonicalTarget || !canonicalSource.exists()) {
                canonicalTarget.ensureWritableDirectory()
                return@forEach
            }
            canonicalTarget.deleteRecursively()
            canonicalTarget.parentFile?.mkdirs()
            canonicalSource.walkTopDown()
                .filter { it.isDirectory }
                .forEach { dir -> canonicalTarget.resolve(dir.relativeTo(canonicalSource).path).mkdirs() }
            canonicalSource.walkTopDown()
                .filter { it.isFile }
                .forEach { file ->
                    val dest = canonicalTarget.resolve(file.relativeTo(canonicalSource).path)
                    dest.parentFile?.mkdirs()
                    file.inputStream().use { input ->
                        dest.outputStream().use { output ->
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val read = input.read(buffer)
                                if (read < 0) break
                                output.write(buffer, 0, read)
                                movedBytes += read
                                report(movedBytes)
                            }
                        }
                    }
                }
            canonicalSource.deleteRecursively()
        }
        report(totalBytes)
    }

    private fun measureDatabaseBytes(): Long {
        val db = appContext.getDatabasePath("vinyltune.db")
        val wal = File(db.parent, "vinyltune.db-wal")
        val shm = File(db.parent, "vinyltune.db-shm")
        return (if (db.exists()) db.length() else 0L) +
            (if (wal.exists()) wal.length() else 0L) +
            (if (shm.exists()) shm.length() else 0L)
    }

    companion object {
        private const val STORAGE_PREFS_NAME = "vinyltune_storage_locations"
        private const val KEY_FOLDER_ID = "storage_folder_id"
        private const val KEY_FOLDER_PATH = "storage_folder_path"
        private const val KEY_FOLDER_DISPLAY_NAME = "storage_folder_display_name"
        private const val KEY_FOLDER_TREE_URI = "storage_folder_tree_uri"
        private const val KEY_MAX_SONG_CACHE_MB = "max_song_cache_mb"
        private const val KEY_MAX_IMAGE_CACHE_MB = "max_image_cache_mb"
        private const val KEY_MAX_CANVAS_CACHE_MB = "max_canvas_cache_mb"
        private const val KEY_SMART_TRIMMER = "smart_trimmer_enabled"

        private const val INTERNAL_OPTION_ID = "internal"
        private const val EXTERNAL_OPTION_ID_PREFIX = "external:"
        private const val CUSTOM_TREE_OPTION_ID_PREFIX = "tree:"
        private const val EXTERNAL_ROOT_DIR_NAME = "Vinyltune"
        private const val USAGE_REFRESH_INTERVAL_MS = 1_500L
        private const val COPY_BUFFER_BYTES = 64 * 1024

        fun cacheDirectory(context: Context, kind: StorageFolderKind): File {
            val prefs = context.applicationContext.getSharedPreferences(STORAGE_PREFS_NAME, Context.MODE_PRIVATE)
            val configuredPath = prefs.getString(KEY_FOLDER_PATH, null)?.takeIf(String::isNotBlank)
            val allowedRoot = configuredPath?.let { context.allowedConfiguredStorageRoot(it) }
            val configuredDir = allowedRoot?.resolve(kind.defaultDirectoryName)
            return configuredDir?.takeIf { it.ensureWritableDirectory() }
                ?: context.defaultDirectory(kind)
        }

        fun cacheFile(context: Context, kind: StorageFolderKind, fileName: String): File =
            cacheDirectory(context, kind).resolve(fileName)

        fun formatBytes(bytes: Long): String {
            if (bytes < 1024L) return "$bytes B"
            val kb = bytes / 1024.0
            if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
            val mb = kb / 1024.0
            if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
            val gb = mb / 1024.0
            return String.format(Locale.US, "%.2f GB", gb)
        }
    }
}

private fun Context.defaultDirectory(kind: StorageFolderKind): File =
    when (kind) {
        StorageFolderKind.DOWNLOADS ->
            File(getExternalFilesDir(null) ?: filesDir, kind.defaultDirectoryName)
        StorageFolderKind.SONG_CACHE,
        StorageFolderKind.IMAGE_CACHE,
        StorageFolderKind.CANVAS_CACHE,
        StorageFolderKind.LYRICS_CACHE,
        StorageFolderKind.ARTWORK_CACHE,
        -> File(cacheDir, kind.defaultDirectoryName)
    }

private fun Context.allowedConfiguredStorageRoot(path: String): File? {
    val configuredRoot = runCatching { File(path).canonicalFile }.getOrNull() ?: return null
    val internalRoot = filesDir.canonicalFile
    if (configuredRoot == internalRoot) return internalRoot
    return getExternalFilesDirs(null)
        .filterNotNull()
        .map { it.resolve("Vinyltune").canonicalFile }
        .firstOrNull { it == configuredRoot }
}

private fun File.toOption(
    id: String,
    kind: StorageLocationKind,
    volumeLabel: String?,
    selectedPath: String?,
): StorageLocationOption = StorageLocationOption(
    id = id,
    kind = kind,
    volumeLabel = volumeLabel,
    rootPath = canonicalPath,
    availableBytes = usableSpace,
    totalBytes = totalSpace,
    isSelected = selectedPath?.let { path ->
        runCatching { File(path).canonicalPath == canonicalPath }.getOrDefault(false)
    } ?: (kind == StorageLocationKind.INTERNAL),
)

private fun File.ensureWritableDirectory(): Boolean = runCatching {
    if (exists() && !isDirectory) return@runCatching false
    if (!exists() && !mkdirs()) return@runCatching false
    val probe = File(this, ".vinyltune-storage-probe")
    probe.writeText("ok")
    probe.delete()
}.isSuccess

private fun File.ensureStorageRoot(): Boolean =
    ensureWritableDirectory() &&
        StorageFolderKind.entries.all { kind ->
            resolve(kind.defaultDirectoryName).ensureWritableDirectory()
        }

private fun File.directorySizeBytes(): Long {
    if (!exists()) return 0L
    if (isFile) return length()
    var total = 0L
    walkTopDown().forEach { file ->
        if (file.isFile) total += file.length()
    }
    return total
}

private fun File.migrationByteCount(target: File): Long {
    val canonicalSource = canonicalFile
    val canonicalTarget = target.canonicalFile
    if (canonicalSource == canonicalTarget || !canonicalSource.exists()) return 0L
    return canonicalSource.directorySizeBytes()
}

private fun File.isDirectoryEmpty(): Boolean = runCatching {
    val children = listFiles() ?: return@runCatching false
    children.isEmpty()
}.getOrDefault(false)

private suspend fun File.deleteTreeSafely(
    deleteRoot: Boolean,
    kind: StorageCacheKind,
    onProgress: suspend (StorageCacheClearProgress) -> Unit,
): Boolean = runCatching {
    if (!exists()) return@runCatching true
    val files = mutableListOf<File>()
    val directories = mutableListOf<File>()
    val stack = ArrayDeque<File>()
    stack.add(this)
    var totalUnits = 0L
    while (stack.isNotEmpty()) {
        val current = stack.removeLast()
        if (current.isDirectory) {
            directories += current
            current.listFiles()?.forEach(stack::add)
        } else {
            files += current
            totalUnits += current.length().coerceAtLeast(1L)
        }
    }
    var deleted = true
    var doneUnits = 0L
    var lastPercent = -1
    files.forEach { file ->
        currentCoroutineContext().ensureActive()
        val unit = file.length().coerceAtLeast(1L)
        if (!runCatching { file.delete() || !file.exists() }.getOrDefault(false)) {
            deleted = false
        }
        doneUnits = (doneUnits + unit).coerceAtMost(totalUnits)
        val percent = if (totalUnits <= 0L) 100 else ((doneUnits * 100L) / totalUnits).toInt()
        if (percent != lastPercent) {
            lastPercent = percent
            onProgress(StorageCacheClearProgress(kind = kind, percent = percent))
        }
    }
    directories.asReversed().forEach { dir ->
        currentCoroutineContext().ensureActive()
        if (deleteRoot || dir != this) {
            if (!runCatching { dir.delete() || !dir.exists() }.getOrDefault(false)) {
                deleted = false
            }
        }
    }
    onProgress(StorageCacheClearProgress(kind = kind, percent = 100))
    deleted
}.getOrDefault(false)

private fun File.isPrimaryExternalStorage(): Boolean = storageVolumeRootPath() == "/storage/emulated/0"

private fun File.storageVolumeLabel(): String? =
    storageVolumeRootPath()
        ?.substringAfterLast('/')
        ?.takeIf { label -> label.isNotBlank() && label != "0" }

private fun File.storageVolumeRootPath(): String? {
    val path = runCatching { canonicalPath }
        .getOrDefault(absolutePath)
        .replace('\\', '/')
        .trimEnd('/')
    val segments = path.trim('/').split('/')
    return when {
        segments.size >= 3 && segments[0] == "mnt" && segments[1] == "media_rw" -> "/storage/${segments[2]}"
        segments.size >= 3 && segments[0] == "storage" && segments[1] == "emulated" -> "/storage/emulated/${segments[2]}"
        segments.size >= 2 && segments[0] == "storage" && segments[1].isNotBlank() -> "/storage/${segments[1]}"
        else -> null
    }
}
