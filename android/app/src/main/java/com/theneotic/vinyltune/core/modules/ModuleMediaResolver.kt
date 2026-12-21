package com.theneotic.vinyltune.core.modules

import android.content.Context
import android.util.Log
import com.theneotic.vinyltune.BuildConfig
import com.theneotic.vinyltune.core.logcat.GlobalLog
import com.theneotic.vinyltune.data.Http
import com.theneotic.vinyltune.data.model.Song
import com.theneotic.vinyltune.data.remote.online.TrackMatcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URI
import java.util.Locale

/**
 * Resolves audio streams and lyrics through user-installed `.vinyl` / `.arch` QuickJS modules.
 *
 * Returns `null` when no compatible module is installed, enabled, or matches the requested track.
 * All module IO, QuickJS execution, and network errors are contained safely so callers fall back
 * cleanly to built-in providers.
 */
object ModuleMediaResolver {

    private const val TAG = "ModuleMediaResolver"
    private const val PREFS_NAME = "vinyltune_modules_prefs"
    private const val KEY_INSTALLED = "installed_modules_json"
    private const val MODULES_DIR = "vinyl_modules"
    private const val DEFAULT_ORIGIN = "https://vinyltune.local/"

    private const val MAX_RUNTIMES = 4
    private const val MAX_MODULE_CACHE = 16
    private const val MAX_STREAM_CACHE = 64
    private const val MAX_CANDIDATE_TRACKS = 5
    private const val STREAM_EXPIRY_SAFETY_MS = 30_000L

    /** Resolved playback stream including request headers and metadata from a module. */
    data class ResolvedModuleStream(
        val url: String,
        val headers: Map<String, String> = emptyMap(),
        val mimeType: String = "",
        val expiresAtMs: Long = 0L,
        val moduleId: String = "",
    )

    private val cacheLock = Any()
    private val runtimes = object : LinkedHashMap<String, ModuleRuntime>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ModuleRuntime>?): Boolean =
            size > MAX_RUNTIMES
    }
    private val moduleCache = object : LinkedHashMap<String, CachedModule>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedModule>?): Boolean =
            size > MAX_MODULE_CACHE
    }
    private val streamCache = object : LinkedHashMap<String, ResolvedModuleStream>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ResolvedModuleStream>?): Boolean =
            size > MAX_STREAM_CACHE
    }

    private val lyricsFormatPriority = listOf(
        ModuleLyricsFormat.SYLLABLE,
        ModuleLyricsFormat.TTML,
        ModuleLyricsFormat.LRC,
        ModuleLyricsFormat.PLAIN,
    )

    private data class ModuleRecord(
        val id: String,
        val name: String,
        val fileName: String,
        val enabled: Boolean,
        val proxyOverride: String,
    )

    private data class CachedModule(
        val fileName: String,
        val lastModified: Long,
        val length: Long,
        val source: String,
        val manifest: ModuleManifest,
    )

    /** Fast check for whether at least one enabled module package exists on disk. */
    fun hasInstalledModules(context: Context): Boolean {
        val dir = File(context.filesDir, MODULES_DIR)
        return readRecords(context).any { record ->
            record.enabled && record.fileName.isNotBlank() && resolveSafeModuleFile(dir, record.fileName)?.isFile == true
        }
    }

    /** Clears cached manifest/source and resolved streams for a single module (e.g. after update/disable/remove). */
    fun invalidateModule(moduleId: String) {
        synchronized(cacheLock) {
            moduleCache.remove(moduleId)
            val iterator = streamCache.entries.iterator()
            while (iterator.hasNext()) {
                if (iterator.next().value.moduleId == moduleId) iterator.remove()
            }
        }
    }

    /** Clears all cached modules and resolved streams. */
    fun clearCache() {
        synchronized(cacheLock) {
            moduleCache.clear()
            streamCache.clear()
        }
    }

    /**
     * Searches enabled audio modules for a recording matching [title], [artist], and [durationSec]
     * and returns its resolved HTTP(S) stream URL, or `null` if none match.
     */
    suspend fun resolveStreamUrl(
        context: Context,
        title: String,
        artist: String,
        durationSec: Int = 0,
    ): String? = resolveStream(context, title, artist, durationSec)?.url

    /**
     * Searches enabled audio modules for a recording matching [title], [artist], and [durationSec]
     * and returns the resolved stream URL together with required HTTP headers and metadata.
     * Falls back across ranked track candidates and subsequent enabled modules on stream errors.
     */
    suspend fun resolveStream(
        context: Context,
        title: String,
        artist: String,
        durationSec: Int = 0,
    ): ResolvedModuleStream? = withContext(Dispatchers.IO) {
        if (title.isBlank()) return@withContext null
        val appContext = context.applicationContext
        val records = enabledRecords(appContext)
        if (records.isEmpty()) return@withContext null

        val enabledIds = records.mapTo(HashSet()) { it.id }
        val cacheKey = streamCacheKey(title, artist, durationSec)
        val now = System.currentTimeMillis()
        synchronized(cacheLock) {
            val cached = streamCache[cacheKey]
            if (cached != null &&
                cached.moduleId in enabledIds &&
                (cached.expiresAtMs <= 0L || cached.expiresAtMs - now > STREAM_EXPIRY_SAFETY_MS)
            ) {
                return@withContext cached
            }
            if (cached != null) streamCache.remove(cacheKey)
        }

        val target = TrackMatcher.Target(
            title = title,
            artist = artist,
            durationSec = durationSec.takeIf { it > 0 },
        )
        val queries = TrackMatcher.queries(target).ifEmpty {
            listOf(listOf(title, artist).filter(String::isNotBlank).joinToString(" "))
        }
        val songContext = buildModuleSong(title, artist, durationSec, queries.first())

        for (record in records) {
            val resolved = runCatchingCancellable {
                val runtime = runtimeFor(appContext, record.proxyOverride)
                val loaded = loadModule(appContext, runtime, record) ?: return@runCatchingCancellable null
                if (!loaded.manifest.providesAudio) return@runCatchingCancellable null

                val settings = defaultSettings(loaded.manifest)
                val candidates = findCandidateTracks(runtime, record, loaded.source, settings, target, queries, songContext)
                if (candidates.isEmpty()) return@runCatchingCancellable null

                for (candidate in candidates) {
                    val stream = runCatchingCancellable {
                        runtime.stream(
                            id = record.id,
                            source = loaded.source,
                            origin = DEFAULT_ORIGIN,
                            trackId = candidate.id,
                            settings = settings,
                            metadata = candidate,
                            song = songContext,
                        )
                    }.onFailure { error ->
                        GlobalLog.append(
                            Log.WARN,
                            TAG,
                            "Stream candidate '${candidate.id}' failed for module '${record.id}': ${formatError(error)}",
                        )
                    }.getOrNull() ?: continue

                    if (stream.url.startsWith("https://") || stream.url.startsWith("http://")) {
                        return@runCatchingCancellable ResolvedModuleStream(
                            url = stream.url,
                            headers = stream.headers,
                            mimeType = stream.mimeType,
                            expiresAtMs = stream.expiresAtMs,
                            moduleId = record.id,
                        )
                    }
                }
                null
            }.onFailure { error ->
                GlobalLog.append(Log.WARN, TAG, "Stream resolve failed for module '${record.id}': ${formatError(error)}")
            }.getOrNull()

            if (resolved != null) {
                synchronized(cacheLock) { streamCache[cacheKey] = resolved }
                GlobalLog.append(Log.INFO, TAG, "Resolved stream via module '${record.name.ifBlank { record.id }}' for: $title")
                return@withContext resolved
            }
        }
        null
    }

    /**
     * Queries enabled lyrics-capable modules for [title], [artist], and [durationSec] and returns
     * the highest-fidelity lyrics text (SYLLABLE > TTML > LRC > PLAIN), or `null`.
     */
    suspend fun resolveLyrics(
        context: Context,
        title: String,
        artist: String,
        durationSec: Int = 0,
    ): String? = withContext(Dispatchers.IO) {
        if (title.isBlank()) return@withContext null
        val appContext = context.applicationContext
        val records = enabledRecords(appContext)
        if (records.isEmpty()) return@withContext null

        val query = listOf(title, artist).filter(String::isNotBlank).joinToString(" ")
        val songContext = buildModuleSong(title, artist, durationSec, query)

        for (record in records) {
            val resolved = runCatchingCancellable {
                val runtime = runtimeFor(appContext, record.proxyOverride)
                val loaded = loadModule(appContext, runtime, record) ?: return@runCatchingCancellable null
                if (!loaded.manifest.provides(ModuleCapabilities.LYRICS)) return@runCatchingCancellable null

                val settings = defaultSettings(loaded.manifest)
                val candidates = runtime.lyrics(
                    id = record.id,
                    source = loaded.source,
                    origin = DEFAULT_ORIGIN,
                    settings = settings,
                    song = songContext,
                )
                candidates
                    .filter { it.text.isNotBlank() }
                    .minByOrNull { item ->
                        lyricsFormatPriority.indexOf(item.format).takeIf { it >= 0 } ?: Int.MAX_VALUE
                    }
                    ?.text
            }.onFailure { error ->
                GlobalLog.append(Log.WARN, TAG, "Lyrics resolve failed for module '${record.id}': ${formatError(error)}")
            }.getOrNull()

            if (!resolved.isNullOrBlank()) {
                GlobalLog.append(Log.INFO, TAG, "Resolved lyrics via module '${record.name.ifBlank { record.id }}' for: $title")
                return@withContext resolved
            }
        }
        null
    }

    private suspend fun findCandidateTracks(
        runtime: ModuleRuntime,
        record: ModuleRecord,
        source: String,
        settings: Map<String, String>,
        target: TrackMatcher.Target,
        queries: List<String>,
        song: ModuleSong,
    ): List<ModuleTrack> {
        val rankedById = LinkedHashMap<String, Pair<ModuleTrack, Int>>()

        for (query in queries) {
            val tracks = runCatchingCancellable {
                runtime.search(
                    id = record.id,
                    source = source,
                    origin = DEFAULT_ORIGIN,
                    query = query,
                    settings = settings,
                    song = song,
                )
            }.onFailure { error ->
                GlobalLog.append(Log.WARN, TAG, "Search failed for module '${record.id}' query '$query': ${formatError(error)}")
            }.getOrDefault(emptyList())

            for (track in tracks) {
                val score = TrackMatcher.score(track.toSong(), target) ?: continue
                val existing = rankedById[track.id]
                if (existing == null || score > existing.second) {
                    rankedById[track.id] = track to score
                }
            }
            if (rankedById.isNotEmpty()) break
        }
        return rankedById.values
            .sortedByDescending { it.second }
            .take(MAX_CANDIDATE_TRACKS)
            .map { it.first }
    }

    private suspend fun loadModule(
        context: Context,
        runtime: ModuleRuntime,
        record: ModuleRecord,
    ): CachedModule? {
        val baseDir = File(context.filesDir, MODULES_DIR)
        val file = resolveSafeModuleFile(baseDir, record.fileName) ?: return null
        if (!file.isFile) return null
        val lastModified = file.lastModified()
        val length = file.length()
        synchronized(cacheLock) {
            moduleCache[record.id]?.let { cached ->
                if (cached.fileName == record.fileName && cached.lastModified == lastModified && cached.length == length) {
                    return cached
                }
            }
        }
        val bytes = file.readBytes()
        val source = if (ModulePackageReader.isPackage(bytes)) {
            ModulePackageReader.read(bytes, BuildConfig.VERSION_NAME)
        } else {
            bytes.toString(Charsets.UTF_8)
        }
        val manifest = runtime.inspect(source, DEFAULT_ORIGIN)
        return CachedModule(record.fileName, lastModified, length, source, manifest).also {
            synchronized(cacheLock) { moduleCache[record.id] = it }
        }
    }

    private fun runtimeFor(context: Context, proxyOverride: String): ModuleRuntime {
        val key = proxyOverride.trim()
        synchronized(cacheLock) {
            runtimes[key]?.let { return it }
            val proxy = buildProxy(key)
            val client = if (proxy != null) {
                Http.client.newBuilder().proxy(proxy).build()
            } else {
                Http.client
            }
            return ModuleRuntime(context.applicationContext, ModuleHttpClient(client)).also {
                runtimes[key] = it
            }
        }
    }

    private fun resolveSafeModuleFile(baseDir: File, fileName: String): File? {
        if (fileName.isBlank()) return null
        val file = File(baseDir, fileName)
        return runCatching {
            val baseCanonical = baseDir.canonicalPath + File.separator
            file.takeIf { it.canonicalPath.startsWith(baseCanonical) }
        }.getOrNull()
    }

    private fun buildProxy(raw: String): Proxy? {
        if (raw.isBlank()) return null
        val uri = runCatching { URI(raw) }.getOrNull() ?: return null
        val host = uri.host?.takeIf(String::isNotBlank) ?: return null
        val port = uri.port.takeIf { it in 1..65535 } ?: return null
        val type = when (uri.scheme?.lowercase(Locale.ROOT)) {
            "socks", "socks4", "socks5" -> Proxy.Type.SOCKS
            "http", "https" -> Proxy.Type.HTTP
            else -> return null
        }
        return Proxy(type, InetSocketAddress(host, port))
    }

    private fun enabledRecords(context: Context): List<ModuleRecord> {
        val dir = File(context.filesDir, MODULES_DIR)
        return readRecords(context).filter { record ->
            record.enabled && record.id.isNotBlank() && resolveSafeModuleFile(dir, record.fileName)?.isFile == true
        }
    }

    private fun readRecords(context: Context): List<ModuleRecord> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_INSTALLED, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val obj = array.optJSONObject(index) ?: return@mapNotNull null
                val id = obj.optString("id").trim()
                val fileName = obj.optString("fileName").trim()
                if (id.isEmpty() || fileName.isEmpty()) return@mapNotNull null
                ModuleRecord(
                    id = id,
                    name = obj.optString("name", id),
                    fileName = fileName,
                    enabled = obj.optBoolean("enabled", true),
                    proxyOverride = obj.optString("proxyOverride"),
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun streamCacheKey(title: String, artist: String, durationSec: Int): String =
        "${title.trim().lowercase(Locale.ROOT)}|${artist.trim().lowercase(Locale.ROOT)}|$durationSec"

    private fun formatError(error: Throwable): String =
        (error as? ModuleException)?.let { ex ->
            listOfNotNull(ex.failure.name, ex.stage?.name, ex.diagnosticCode).joinToString(" / ")
        } ?: error.message ?: error::class.java.simpleName

    private fun defaultSettings(manifest: ModuleManifest): Map<String, String> =
        manifest.settings.associate { it.key to it.defaultJson }

    private fun buildModuleSong(
        title: String,
        artist: String,
        durationSec: Int,
        query: String,
    ): ModuleSong {
        val artists = artist.split(",", "&", ";")
            .map(String::trim)
            .filter(String::isNotEmpty)
            .ifEmpty { listOfNotNull(artist.trim().takeIf(String::isNotEmpty)) }
            .map { ModuleSongArtist(name = it, id = null) }
        val syntheticId = "${artist}_${title}".lowercase(Locale.ROOT).replace(Regex("[^a-z0-9_]+"), "_").trim('_')
        return ModuleSong(
            id = syntheticId.ifBlank { "track" },
            title = title,
            artists = artists,
            album = null,
            albumId = null,
            albumArtist = null,
            durationSeconds = durationSec.takeIf { it > 0 },
            explicit = null,
            year = null,
            trackNumber = null,
            discNumber = null,
            thumbnailUrl = null,
            query = query,
        )
    }

    private fun ModuleTrack.toSong(): Song = Song(
        videoId = id,
        title = title,
        artist = artists.joinToString(", "),
        thumbnailUrl = null,
        durationText = durationSeconds?.takeIf { it > 0 }?.let { seconds ->
            val mins = seconds / 60
            val secs = seconds % 60
            String.format(Locale.US, "%d:%02d", mins, secs)
        },
        albumName = album,
        isExplicit = explicit,
    )

    private inline fun <T> runCatchingCancellable(block: () -> T): Result<T> =
        runCatching(block).onFailure { error ->
            if (error is CancellationException) throw error
        }
}
