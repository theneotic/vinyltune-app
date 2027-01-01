package com.theneotic.vinyltune.data.remote.updates

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.theneotic.vinyltune.BuildConfig
import com.theneotic.vinyltune.data.Http
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.util.concurrent.atomic.AtomicLong
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Release channel used when checking GitHub Releases for app updates.
 */
enum class ReleaseChannel {
    STABLE,
    BETA,
}

/**
 * Metadata describing a GitHub release returned by [UpdateChecker.checkForUpdates].
 */
data class AppReleaseInfo(
    val tagName: String,
    val releaseName: String,
    val changelog: String,
    val downloadUrl: String?,
    val isNewerThanCurrent: Boolean,
    val releaseUrl: String = "",
    val apkSha256: String? = null,
    val apkSize: Long? = null,
    val assetName: String? = null,
    val isPrerelease: Boolean = false,
)

/**
 * Live state for an in-app APK download.
 */
sealed interface UpdateDownloadState {
    data object Idle : UpdateDownloadState
    data class Downloading(
        val fraction: Float,
        val bytesDownloaded: Long = 0L,
        val totalBytes: Long? = null,
    ) : UpdateDownloadState
    data object Verifying : UpdateDownloadState
    data class Ready(val file: File) : UpdateDownloadState
    data class Failed(val message: String) : UpdateDownloadState
}

/**
 * Checks GitHub Releases for Vinyltune updates, selects the best matching APK
 * for the running device ABI, streams the APK into app cache with HTTP Range
 * resume and retries, verifies size/SHA-256 when published, and launches the
 * Android package installer via [FileProvider].
 */
class UpdateChecker(
    private val client: OkHttpClient = defaultHttpClient(),
) {
    /**
     * Normalized update information exposed via [available].
     */
    data class UpdateInfo(
        val version: String,
        val releaseUrl: String,
        val apkUrl: String?,
        /** SHA-256 digest published by GitHub for the asset, without the `sha256:` prefix. */
        val apkSha256: String? = null,
        val apkSize: Long? = null,
        /** The release's Markdown body, shown as "What's New". */
        val notes: String?,
        val assetName: String? = null,
        val isPrerelease: Boolean = false,
    )

    internal data class UpdateAsset(
        val name: String,
        val url: String,
        val sha256: String?,
        val size: Long?,
    )

    internal data class Candidate(
        val release: JsonObject,
        val version: String,
        val asset: UpdateAsset?,
        val isPrerelease: Boolean,
    )

    companion object {
        val CURRENT_VERSION_NAME: String
            get() = BuildConfig.VERSION_NAME

        const val GITHUB_REPO = "theneotic/vinyltune-app"

        private const val CACHE_SUBDIR = "updates"
        private const val PARTIAL_SUFFIX = ".part"
        private const val MAX_RETRIES = 5
        private const val RETRY_BASE_DELAY_MS = 500L
        private const val DOWNLOAD_BUFFER_BYTES = 256 * 1024
        private const val FLUSH_BUFFER_BYTES = 512 * 1024
        private const val PARALLEL_PARTS = 8
        private const val MIN_PARALLEL_BYTES = 2L * 1024L * 1024L
        private const val PROGRESS_THROTTLE_MS = 150L
        private const val DEFAULT_CHANGELOG = "Bug fixes and performance improvements."

        private val json = Json { ignoreUnknownKeys = true }

        /**
         * Owns background downloads so leaving or recreating an activity does
         * not cancel an in-flight update transfer.
         */
        private val downloadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private var downloadJob: Job? = null

        @Volatile
        private var activeCall: Call? = null
        private val activeCalls = java.util.concurrent.ConcurrentHashMap.newKeySet<Call>()

        @Volatile
        private var downloadCancelled = false

        private val _available = MutableStateFlow<UpdateInfo?>(null)
        val available: StateFlow<UpdateInfo?> = _available.asStateFlow()

        private val _download = MutableStateFlow<UpdateDownloadState>(UpdateDownloadState.Idle)
        val download: StateFlow<UpdateDownloadState> = _download.asStateFlow()

        private fun defaultHttpClient(): OkHttpClient =
            Http.client.newBuilder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .build()

        private fun latestReleaseUrl() = "https://api.github.com/repos/$GITHUB_REPO/releases/latest"
        private fun recentReleasesUrl() = "https://api.github.com/repos/$GITHUB_REPO/releases?per_page=20"

        /**
         * Polls GitHub Releases for the requested [channel] and updates [available]
         * when a newer version than [BuildConfig.VERSION_NAME] is found.
         */
        suspend fun check(
            channel: ReleaseChannel = ReleaseChannel.STABLE,
            client: OkHttpClient = defaultHttpClient(),
        ): UpdateInfo? = withContext(Dispatchers.IO) {
            val checker = UpdateChecker(client)
            val releaseInfo = checker.checkForUpdates(channel) ?: return@withContext null
            if (!releaseInfo.isNewerThanCurrent) return@withContext null
            val info = UpdateInfo(
                version = releaseInfo.tagName,
                releaseUrl = releaseInfo.releaseUrl.ifBlank {
                    "https://github.com/$GITHUB_REPO/releases/tag/v${releaseInfo.tagName}"
                },
                apkUrl = releaseInfo.downloadUrl,
                apkSha256 = releaseInfo.apkSha256,
                apkSize = releaseInfo.apkSize,
                notes = releaseInfo.changelog,
                assetName = releaseInfo.assetName,
                isPrerelease = releaseInfo.isPrerelease,
            )
            _available.value = info
            info
        }

        /**
         * Removes completed APKs left over from previous launches while keeping
         * any in-flight `.part` file so an interrupted transfer can resume.
         */
        suspend fun clearCache(context: Context) = withContext(Dispatchers.IO) {
            if (downloadJob?.isActive == true || _download.value is UpdateDownloadState.Ready) {
                return@withContext
            }
            File(context.cacheDir, CACHE_SUBDIR).listFiles()?.forEach { file ->
                if (!file.name.endsWith(PARTIAL_SUFFIX)) {
                    file.delete()
                }
            }
        }

        /**
         * Starts downloading the release held in [available] on [downloadScope].
         * Does nothing if a download is already active.
         */
        fun startDownload(context: Context) {
            if (downloadJob?.isActive == true) return
            val appContext = context.applicationContext
            val previous = downloadJob
            downloadJob = downloadScope.launch {
                previous?.join()
                downloadAvailableApk(appContext)
            }
        }

        /**
         * Cancels any active APK download and interrupts the in-flight HTTP call.
         * Leaves any partial `.part` file on disk for later resume.
         */
        fun cancelDownload() {
            downloadCancelled = true
            activeCall?.cancel()
            activeCalls.forEach { runCatching { it.cancel() } }
            activeCalls.clear()
            downloadJob?.cancel()
        }

        /** Resets the download state back to [UpdateDownloadState.Idle]. */
        fun resetDownload() {
            _download.value = UpdateDownloadState.Idle
        }

        /**
         * Streams the currently available update APK into the app cache directory,
         * reporting progress through [download].
         */
        suspend fun downloadAvailableApk(
            context: Context,
            client: OkHttpClient = defaultHttpClient(),
        ): Unit = withContext(Dispatchers.IO) {
            val info = _available.value ?: return@withContext
            val url = info.apkUrl ?: run {
                _download.value = UpdateDownloadState.Failed("No APK asset found for this release")
                return@withContext
            }

            val dir = File(context.cacheDir, CACHE_SUBDIR).apply { mkdirs() }
            val target = File(dir, "vinyltune-${info.version}.apk")
            val partial = File(dir, target.name + PARTIAL_SUFFIX)
            dir.listFiles()?.forEach { existing ->
                if (existing != partial && existing != target) existing.delete()
            }

            val checker = UpdateChecker(client)
            checker.downloadWithResume(
                url = url,
                target = target,
                partial = partial,
                expectedSize = info.apkSize,
                expectedSha256 = info.apkSha256,
                updateState = true,
                onProgress = null,
            )
        }

        /**
         * Hands a downloaded APK to the system package installer after verifying
         * install-unknown-apps permission and archive package identity.
         */
        fun installApk(context: Context, apkFile: File) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                    !context.packageManager.canRequestPackageInstalls()
                ) {
                    val settingsIntent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                        data = Uri.parse("package:${context.packageName}")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    val opened = runCatching { context.startActivity(settingsIntent) }.isSuccess
                    if (opened) return
                }

                val archive = runCatching {
                    context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, 0)
                }.getOrNull()
                if (!isExpectedPackage(archive?.packageName, context.packageName)) {
                    apkFile.delete()
                    _download.value = UpdateDownloadState.Failed(
                        "Downloaded APK package does not match ${context.packageName}",
                    )
                    return
                }

                val apkUri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    apkFile,
                )

                val installIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(apkUri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(installIntent)
            } catch (e: Exception) {
                Timber.e(e, "Failed to launch package installer for ${apkFile.absolutePath}")
                _download.value = UpdateDownloadState.Failed(
                    e.message ?: "Failed to open package installer",
                )
            }
        }

        /**
         * Picks the best APK asset for [supportedAbis]: ABI-specific split matching
         * the device first (`arm64-v8a` preferred when supported), then universal APK.
         * Falls back to any uploaded `.apk` asset if none match [prefix].
         */
        internal fun selectUpdateApk(
            release: JsonObject,
            supportedAbis: List<String>,
            prefix: String = BuildConfig.UPDATE_APK_PREFIX,
        ): UpdateAsset? {
            val uploadedApks = release["assets"]?.jsonArray
                ?.mapNotNull { it as? JsonObject }
                ?.mapNotNull { asset ->
                    val name = asset["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                    val url = asset["browser_download_url"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                    val state = asset["state"]?.jsonPrimitive?.contentOrNull
                    val isApk = name.endsWith(".apk", ignoreCase = true) &&
                        (state == null || state == "uploaded")
                    if (!isApk) return@mapNotNull null

                    val digest = asset["digest"]?.jsonPrimitive?.contentOrNull
                        ?.removePrefix("sha256:")
                        ?.trim()
                        ?.takeIf { it.length == 64 }
                    val size = asset["size"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()
                    UpdateAsset(name = name, url = url, sha256 = digest, size = size)
                }
                .orEmpty()

            if (uploadedApks.isEmpty()) return null

            val prefixed = uploadedApks.filter { it.name.startsWith(prefix, ignoreCase = true) }
            val candidates = if (prefixed.isNotEmpty()) prefixed else uploadedApks

            // Prefer arm64-v8a first when supported by the device, followed by remaining ABIs.
            val prioritizedAbis = buildList {
                if (supportedAbis.any { it.equals("arm64-v8a", ignoreCase = true) }) {
                    add("arm64-v8a")
                }
                supportedAbis.forEach { abi ->
                    if (none { it.equals(abi, ignoreCase = true) }) add(abi)
                }
            }

            prioritizedAbis.forEach { abi ->
                candidates.firstOrNull { asset ->
                    val stem = asset.name.substringBeforeLast('.')
                    stem.endsWith("_$abi", ignoreCase = true) ||
                        stem.endsWith("-$abi", ignoreCase = true)
                }?.let { return it }
            }

            // Universal fallback: APK with no known ABI suffix.
            val knownAbiSuffixes = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
            candidates.firstOrNull { asset ->
                val stem = asset.name.substringBeforeLast('.').lowercase(Locale.ROOT)
                knownAbiSuffixes.none { abi -> stem.endsWith("_$abi") || stem.endsWith("-$abi") } &&
                    !stem.contains("universal")
            }?.let { return it }

            candidates.firstOrNull { asset ->
                asset.name.contains("universal", ignoreCase = true)
            }?.let { return it }

            return candidates.firstOrNull()
        }

        /**
         * Verifies a downloaded APK against optional published size and SHA-256 digest.
         * Returns a human-readable error message on mismatch, or `null` when valid.
         */
        internal fun verifyDownload(
            expectedSize: Long?,
            expectedSha256: String?,
            file: File,
        ): String? {
            if (!file.exists() || file.length() <= 0L) {
                return "Downloaded APK is missing or empty"
            }
            if (expectedSize != null && expectedSize > 0L && file.length() != expectedSize) {
                return "Downloaded APK size does not match the release"
            }
            if (!expectedSha256.isNullOrBlank()) {
                val digest = MessageDigest.getInstance("SHA-256")
                file.inputStream().use { input ->
                    val buffer = ByteArray(DOWNLOAD_BUFFER_BYTES)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        digest.update(buffer, 0, read)
                    }
                }
                val actual = digest.digest().joinToString("") { "%02x".format(Locale.ROOT, it) }
                if (!expectedSha256.equals(actual, ignoreCase = true)) {
                    return "Downloaded APK failed SHA-256 verification"
                }
            }
            return null
        }

        internal fun isExpectedPackage(archivePackage: String?, ownPackage: String): Boolean =
            archivePackage != null && archivePackage == ownPackage

        private data class ParsedVersion(
            val parts: List<Int>,
            val preRelease: String?,
        )

        private fun parseVersion(raw: String): ParsedVersion {
            val cleaned = raw.trim().removePrefix("v").removePrefix("V")
            val dash = cleaned.indexOf('-')
            val base = if (dash >= 0) cleaned.substring(0, dash) else cleaned
            val pre = if (dash >= 0) cleaned.substring(dash + 1).ifBlank { null } else null
            val parts = base.split('.').map { it.toIntOrNull() ?: 0 }
            return ParsedVersion(parts = parts, preRelease = pre)
        }

        /**
         * Semantic dotted version comparison where numeric segments compare numerically
         * (`1.10.0` > `1.9.0`) and pre-release suffixes rank below the corresponding
         * stable release (`1.2.0` > `1.2.0-beta2` > `1.2.0-beta1`).
         */
        internal fun isNewer(latest: String, current: String): Boolean {
            val l = parseVersion(latest)
            val c = parseVersion(current)
            val count = maxOf(l.parts.size, c.parts.size)
            for (i in 0 until count) {
                val a = l.parts.getOrElse(i) { 0 }
                val b = c.parts.getOrElse(i) { 0 }
                if (a != b) return a > b
            }
            if (c.preRelease != null && l.preRelease == null) return true
            if (c.preRelease == null && l.preRelease != null) return false
            if (c.preRelease != null && l.preRelease != null) {
                return comparePreRelease(l.preRelease, c.preRelease) > 0
            }
            return false
        }

        private fun comparePreRelease(a: String, b: String): Int {
            val aParts = a.split('.', '-', '_').filter { it.isNotEmpty() }
            val bParts = b.split('.', '-', '_').filter { it.isNotEmpty() }
            val count = maxOf(aParts.size, bParts.size)
            for (i in 0 until count) {
                val left = aParts.getOrNull(i) ?: return -1
                val right = bParts.getOrNull(i) ?: return 1
                val leftNum = left.toIntOrNull()
                val rightNum = right.toIntOrNull()
                val cmp = when {
                    leftNum != null && rightNum != null -> leftNum.compareTo(rightNum)
                    else -> left.compareTo(right, ignoreCase = true)
                }
                if (cmp != 0) return cmp
            }
            return 0
        }

        private fun extractChangelog(rawBody: String?): String {
            val trimmed = rawBody?.trim().orEmpty()
            return trimmed.ifBlank { DEFAULT_CHANGELOG }
        }

        private fun isTransientHttpCode(code: Int): Boolean =
            code == 408 || code == 425 || code == 429 || code >= 500
    }

    /**
     * Checks GitHub Releases for the newest version matching [channel].
     * Kept backward-compatible with existing SettingsScreen callers.
     */
    suspend fun checkForUpdates(
        channel: ReleaseChannel = ReleaseChannel.STABLE,
    ): AppReleaseInfo? = withContext(Dispatchers.IO) {
        try {
            val abis = Build.SUPPORTED_ABIS.toList()
            val candidate = fetchCandidate(channel, abis) ?: return@withContext null
            val release = candidate.release
            val rawTag = release["tag_name"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val version = candidate.version
            val name = release["name"]?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.isNotBlank() } ?: "Vinyltune $rawTag"
            val changelog = extractChangelog(release["body"]?.jsonPrimitive?.contentOrNull)
            val releaseUrl = release["html_url"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val isNewerVersion = isNewer(version, CURRENT_VERSION_NAME)
            val asset = candidate.asset

            val result = AppReleaseInfo(
                tagName = version,
                releaseName = name,
                changelog = changelog,
                downloadUrl = asset?.url,
                isNewerThanCurrent = isNewerVersion,
                releaseUrl = releaseUrl,
                apkSha256 = asset?.sha256,
                apkSize = asset?.size,
                assetName = asset?.name,
                isPrerelease = candidate.isPrerelease,
            )

            if (isNewerVersion) {
                _available.value = UpdateInfo(
                    version = version,
                    releaseUrl = releaseUrl.ifBlank {
                        "https://github.com/$GITHUB_REPO/releases/tag/${rawTag.ifBlank { "v$version" }}"
                    },
                    apkUrl = asset?.url,
                    apkSha256 = asset?.sha256,
                    apkSize = asset?.size,
                    notes = changelog,
                    assetName = asset?.name,
                    isPrerelease = candidate.isPrerelease,
                )
            }

            result
        } catch (e: Exception) {
            Timber.d("GitHub update check failed: ${e.message}")
            null
        }
    }

    private fun fetchCandidate(channel: ReleaseChannel, abis: List<String>): Candidate? {
        val url = when (channel) {
            ReleaseChannel.STABLE -> latestReleaseUrl()
            ReleaseChannel.BETA -> recentReleasesUrl()
        }
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Vinyltune/${BuildConfig.VERSION_NAME}")
            .header("Accept", "application/vnd.github+json")
            .build()

        val body = client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            response.body?.string().orEmpty()
        }
        if (body.isBlank()) return null

        val parsed = json.parseToJsonElement(body)
        return when (channel) {
            ReleaseChannel.STABLE -> {
                val release = parsed as? JsonObject ?: return null
                toCandidate(release, abis)
            }
            ReleaseChannel.BETA -> {
                val releases = parsed as? JsonArray ?: return null
                var best: Candidate? = null
                for (element in releases) {
                    val release = element as? JsonObject ?: continue
                    if (release["draft"]?.jsonPrimitive?.contentOrNull == "true") continue
                    val candidate = toCandidate(release, abis) ?: continue
                    if (best == null || isNewer(candidate.version, best.version)) {
                        best = candidate
                    }
                }
                best
            }
        }
    }

    private fun toCandidate(release: JsonObject, abis: List<String>): Candidate? {
        val tag = release["tag_name"]?.jsonPrimitive?.contentOrNull ?: return null
        val version = tag.trim().removePrefix("v").removePrefix("V")
        if (version.isBlank()) return null
        val isPrerelease = release["prerelease"]?.jsonPrimitive?.contentOrNull == "true"
        val asset = selectUpdateApk(release, abis, BuildConfig.UPDATE_APK_PREFIX)
        return Candidate(
            release = release,
            version = version,
            asset = asset,
            isPrerelease = isPrerelease,
        )
    }

    /**
     * Backward-compatible streaming APK download with Range resume, retry backoff,
     * optional size/SHA-256 verification, and cancellation support.
     */
    suspend fun downloadApk(
        downloadUrl: String,
        destinationFile: File,
        onProgress: (Float) -> Unit,
    ): Boolean = downloadApk(
        downloadUrl = downloadUrl,
        destinationFile = destinationFile,
        expectedSize = null,
        expectedSha256 = null,
        onProgress = onProgress,
    )

    suspend fun downloadApk(
        downloadUrl: String,
        destinationFile: File,
        expectedSize: Long?,
        expectedSha256: String?,
        onProgress: (Float) -> Unit,
    ): Boolean = withContext(Dispatchers.IO) {
        destinationFile.parentFile?.mkdirs()
        val partial = File(destinationFile.parentFile, destinationFile.name + PARTIAL_SUFFIX)
        downloadWithResume(
            url = downloadUrl,
            target = destinationFile,
            partial = partial,
            expectedSize = expectedSize,
            expectedSha256 = expectedSha256,
            updateState = true,
            onProgress = onProgress,
        )
    }

    private suspend fun downloadWithResume(
        url: String,
        target: File,
        partial: File,
        expectedSize: Long?,
        expectedSha256: String?,
        updateState: Boolean,
        onProgress: ((Float) -> Unit)?,
    ): Boolean {
        downloadCancelled = false
        if (updateState) {
            _download.value = UpdateDownloadState.Downloading(0f, partial.length(), expectedSize)
        }

        var attempt = 0
        while (true) {
            try {
                val resolvedSize = expectedSize?.takeIf { it >= MIN_PARALLEL_BYTES }
                    ?: probeContentLengthForRange(url)?.takeIf { it >= MIN_PARALLEL_BYTES }

                val parallelOk = if (resolvedSize != null && !partial.exists()) {
                    runCatching {
                        transferParallel(url, partial, resolvedSize, updateState, onProgress)
                    }.getOrElse { err ->
                        if (err is CancellationException || downloadCancelled) throw err
                        Timber.d("Parallel APK download fallback to single stream: ${err.message}")
                        partial.delete()
                        false
                    }
                } else {
                    false
                }

                if (!parallelOk && !transfer(url, partial, updateState, onProgress)) {
                    if (updateState) _download.value = UpdateDownloadState.Idle
                    return false
                }

                if (updateState) {
                    _download.value = UpdateDownloadState.Verifying
                }
                val verificationError = verifyDownload(expectedSize, expectedSha256, partial)
                if (verificationError != null) {
                    partial.delete()
                    if (updateState) _download.value = UpdateDownloadState.Failed(verificationError)
                    return false
                }

                if (target.exists()) target.delete()
                if (!partial.renameTo(target)) {
                    throw IOException("Couldn't save the downloaded update")
                }

                onProgress?.invoke(1f)
                if (updateState) {
                    _download.value = UpdateDownloadState.Ready(target)
                }
                return true
            } catch (e: CancellationException) {
                if (updateState) _download.value = UpdateDownloadState.Idle
                throw e
            } catch (e: IOException) {
                if (downloadCancelled) {
                    if (updateState) _download.value = UpdateDownloadState.Idle
                    return false
                }
                if (++attempt > MAX_RETRIES) {
                    Timber.e(e, "APK download failed after $MAX_RETRIES retries")
                    if (updateState) {
                        _download.value = UpdateDownloadState.Failed(e.message ?: "Download failed")
                    }
                    return false
                }
                delay(RETRY_BASE_DELAY_MS shl (attempt - 1))
            } catch (e: Exception) {
                Timber.e(e, "APK direct download failed")
                if (updateState) {
                    _download.value = if (downloadCancelled) {
                        UpdateDownloadState.Idle
                    } else {
                        UpdateDownloadState.Failed(e.message ?: "Download failed")
                    }
                }
                return false
            }
        }
    }

    private fun probeContentLengthForRange(url: String): Long? = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Vinyltune/${BuildConfig.VERSION_NAME}")
            .header("Accept-Encoding", "identity")
            .header("Range", "bytes=0-0")
            .build()
        val call = client.newCall(req)
        activeCalls.add(call)
        try {
            call.execute().use { resp ->
                if (resp.code == 206) {
                    resp.header("Content-Range")
                        ?.substringAfter("/")
                        ?.trim()
                        ?.toLongOrNull()
                } else {
                    null
                }
            }
        } finally {
            activeCalls.remove(call)
        }
    }.getOrNull()

    private suspend fun transferParallel(
        url: String,
        partial: File,
        totalBytes: Long,
        updateState: Boolean,
        onProgress: ((Float) -> Unit)?,
    ): Boolean = coroutineScope {
        RandomAccessFile(partial, "rw").use { it.setLength(totalBytes) }
        val chunkSize = (totalBytes + PARALLEL_PARTS - 1L) / PARALLEL_PARTS
        val downloaded = AtomicLong(0L)
        val lastReport = AtomicLong(System.currentTimeMillis())

        val jobs = (0 until PARALLEL_PARTS).mapNotNull { part ->
            val start = part * chunkSize
            if (start >= totalBytes) return@mapNotNull null
            val end = ((part + 1) * chunkSize - 1L).coerceAtMost(totalBytes - 1L)
            async(Dispatchers.IO) {
                var pos = start
                var chunkAttempt = 0
                val readBuf = ByteArray(DOWNLOAD_BUFFER_BYTES)
                val flushBuf = ByteArray(FLUSH_BUFFER_BYTES)

                while (pos <= end) {
                    if (downloadCancelled) return@async false
                    try {
                        val req = Request.Builder()
                            .url(url)
                            .header("User-Agent", "Vinyltune/${BuildConfig.VERSION_NAME}")
                            .header("Accept-Encoding", "identity")
                            .header("Range", "bytes=$pos-$end")
                            .build()
                        val call = client.newCall(req)
                        activeCalls.add(call)
                        try {
                            call.execute().use { resp ->
                                if (resp.code != 206) {
                                    throw IOException("Expected HTTP 206 for $pos-$end, got ${resp.code}")
                                }
                                val body = resp.body ?: throw IOException("Empty chunk body")
                                RandomAccessFile(partial, "rw").use { raf ->
                                    val channel = raf.channel
                                    var writePos = pos
                                    var flushLen = 0
                                    body.byteStream().use { input ->
                                        while (true) {
                                            if (downloadCancelled) return@async false
                                            val read = input.read(readBuf)
                                            if (read == -1) break
                                            var copied = 0
                                            while (copied < read) {
                                                val space = flushBuf.size - flushLen
                                                val n = minOf(space, read - copied)
                                                System.arraycopy(readBuf, copied, flushBuf, flushLen, n)
                                                flushLen += n
                                                copied += n
                                                if (flushLen == flushBuf.size) {
                                                    writeFully(channel, ByteBuffer.wrap(flushBuf, 0, flushLen), writePos)
                                                    writePos += flushLen
                                                    flushLen = 0
                                                }
                                            }
                                            pos += read
                                            val totalNow = downloaded.addAndGet(read.toLong())
                                            val now = System.currentTimeMillis()
                                            val prev = lastReport.get()
                                            if (now - prev >= PROGRESS_THROTTLE_MS && lastReport.compareAndSet(prev, now)) {
                                                val fraction = (totalNow.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                                onProgress?.invoke(fraction)
                                                if (updateState) {
                                                    _download.value = UpdateDownloadState.Downloading(
                                                        fraction = fraction,
                                                        bytesDownloaded = totalNow,
                                                        totalBytes = totalBytes,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    if (flushLen > 0) {
                                        writeFully(channel, ByteBuffer.wrap(flushBuf, 0, flushLen), writePos)
                                    }
                                }
                            }
                        } finally {
                            activeCalls.remove(call)
                        }
                        if (pos <= end) throw IOException("Chunk ended early at $pos/$end")
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        if (downloadCancelled) return@async false
                        if (++chunkAttempt > 4) throw e
                        delay(RETRY_BASE_DELAY_MS shl (chunkAttempt - 1))
                    }
                }
                true
            }
        }
        val results = jobs.awaitAll()
        results.all { it }
    }

    private fun writeFully(channel: FileChannel, buffer: ByteBuffer, position: Long) {
        var pos = position
        while (buffer.hasRemaining()) {
            pos += channel.write(buffer, pos)
        }
    }

    internal fun transfer(
        url: String,
        partial: File,
        updateState: Boolean,
        onProgress: ((Float) -> Unit)?,
    ): Boolean {
        val have = partial.length()
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Vinyltune/${BuildConfig.VERSION_NAME}")
            .header("Accept-Encoding", "identity")
            .apply { if (have > 0) header("Range", "bytes=$have-") }
            .build()

        val call = client.newCall(request)
        activeCall = call
        try {
            if (downloadCancelled) return false
            call.execute().use { response ->
                if (response.code == 416) {
                    val totalSize = response.header("Content-Range")?.substringAfter("/")?.toLongOrNull()
                    if (totalSize == have) return true
                    partial.delete()
                    throw IOException("Download restarted")
                }
                if (isTransientHttpCode(response.code)) {
                    throw IOException("Download failed: HTTP ${response.code}")
                }
                check(response.isSuccessful) { "Download failed: HTTP ${response.code}" }

                val body = response.body ?: throw IOException("Empty download body")
                val resumed = response.code == 206 && have > 0
                if (resumed) {
                    val start = response.header("Content-Range")
                        ?.removePrefix("bytes ")
                        ?.substringBefore("-")
                        ?.toLongOrNull()
                    if (start != have) {
                        partial.delete()
                        throw IOException("Server resumed from an unexpected offset")
                    }
                }

                val offset = if (resumed) have else 0L
                val remaining = body.contentLength().takeIf { it > 0 }
                val total = remaining?.let { it + offset }

                var written = offset
                body.byteStream().use { input ->
                    FileOutputStream(partial, resumed).use { output ->
                        val buffer = ByteArray(DOWNLOAD_BUFFER_BYTES)
                        while (true) {
                            if (downloadCancelled) return false
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            written += read
                            if (total != null && total > 0L) {
                                val fraction = (written.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                                onProgress?.invoke(fraction)
                                if (updateState) {
                                    _download.value = UpdateDownloadState.Downloading(
                                        fraction = fraction,
                                        bytesDownloaded = written,
                                        totalBytes = total,
                                    )
                                }
                            } else if (updateState) {
                                _download.value = UpdateDownloadState.Downloading(
                                    fraction = 0f,
                                    bytesDownloaded = written,
                                    totalBytes = null,
                                )
                            }
                        }
                        output.flush()
                    }
                }

                if (total != null && written != total) {
                    throw IOException("Connection closed early")
                }
            }
        } finally {
            activeCall = null
        }
        return true
    }

    /** Instance delegate to [Companion.installApk] for existing callers. */
    fun installApk(context: Context, apkFile: File) {
        Companion.installApk(context, apkFile)
    }
}
