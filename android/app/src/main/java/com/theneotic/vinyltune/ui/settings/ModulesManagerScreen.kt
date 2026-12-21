package com.theneotic.vinyltune.ui.settings

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.theneotic.vinyltune.BuildConfig
import com.theneotic.vinyltune.core.modules.ModuleCatalogEntry
import com.theneotic.vinyltune.core.modules.ModuleCatalogReader
import com.theneotic.vinyltune.core.modules.ModuleException
import com.theneotic.vinyltune.core.modules.ModuleHttpClient
import com.theneotic.vinyltune.core.modules.ModuleMediaResolver
import com.theneotic.vinyltune.core.modules.ModulePackageReader
import com.theneotic.vinyltune.core.modules.ModuleRuntime
import com.theneotic.vinyltune.core.modules.ModuleSourceDecoder
import com.theneotic.vinyltune.data.Http
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URI
import java.security.MessageDigest
import java.util.Locale

private const val DEFAULT_CATALOG_URL =
    "https://raw.githubusercontent.com/rukamori/ArchiveTuneModules/main/registry.json"
private const val DEFAULT_MODULE_ORIGIN = "https://vinyltune.local/"
private const val MODULES_PREFS = "vinyltune_modules_prefs"
private const val KEY_INSTALLED = "installed_modules_json"
private const val KEY_CATALOG_URL = "catalog_url"

private fun formatModuleError(error: Throwable): String =
    (error as? ModuleException)?.let { ex ->
        listOfNotNull(ex.failure.name, ex.stage?.name, ex.diagnosticCode).joinToString(" / ")
    } ?: error.message ?: error::class.java.simpleName

private fun isValidProxyUrl(raw: String): Boolean {
    if (raw.isBlank()) return true
    val uri = runCatching { URI(raw) }.getOrNull() ?: return false
    val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return false
    if (scheme !in setOf("http", "https", "socks", "socks4", "socks5")) return false
    return !uri.host.isNullOrBlank() && uri.port in 1..65535
}

data class InstalledModuleRecord(
    val id: String,
    val name: String,
    val version: String,
    val author: String,
    val description: String,
    val labels: List<String>,
    val capabilities: List<String>,
    val enabled: Boolean = true,
    val sha256: String = "",
    val proxyOverride: String = "",
    val fileName: String = "",
)

private object InstalledModulesStore {
    fun load(context: Context): List<InstalledModuleRecord> {
        val raw = context.getSharedPreferences(MODULES_PREFS, Context.MODE_PRIVATE)
            .getString(KEY_INSTALLED, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                InstalledModuleRecord(
                    id = o.optString("id"),
                    name = o.optString("name"),
                    version = o.optString("version"),
                    author = o.optString("author"),
                    description = o.optString("description"),
                    labels = o.optJSONArray("labels")?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty(),
                    capabilities = o.optJSONArray("capabilities")?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty(),
                    enabled = o.optBoolean("enabled", true),
                    sha256 = o.optString("sha256"),
                    proxyOverride = o.optString("proxyOverride"),
                    fileName = o.optString("fileName"),
                )
            }.distinctBy { it.id }
        }.getOrDefault(emptyList())
    }

    fun save(context: Context, items: List<InstalledModuleRecord>) {
        val arr = JSONArray().apply {
            items.distinctBy { it.id }.forEach { m ->
                put(JSONObject().apply {
                    put("id", m.id)
                    put("name", m.name)
                    put("version", m.version)
                    put("author", m.author)
                    put("description", m.description)
                    put("labels", JSONArray(m.labels))
                    put("capabilities", JSONArray(m.capabilities))
                    put("enabled", m.enabled)
                    put("sha256", m.sha256)
                    put("proxyOverride", m.proxyOverride)
                    put("fileName", m.fileName)
                })
            }
        }
        context.getSharedPreferences(MODULES_PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_INSTALLED, arr.toString()).apply()
    }
}

private fun sha256Hex(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

@Composable
fun ModulesManagerScreen(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val http = remember { ModuleHttpClient(Http.client) }
    val catalogReader = remember { ModuleCatalogReader(http) }
    val runtime = remember(context) { ModuleRuntime(context.applicationContext, http) }

    var catalogUrl by remember {
        mutableStateOf(
            context.getSharedPreferences(MODULES_PREFS, Context.MODE_PRIVATE)
                .getString(KEY_CATALOG_URL, DEFAULT_CATALOG_URL) ?: DEFAULT_CATALOG_URL
        )
    }
    var installed by remember { mutableStateOf(InstalledModulesStore.load(context)) }
    var catalogEntries by remember { mutableStateOf<List<ModuleCatalogEntry>>(emptyList()) }
    var isLoadingCatalog by remember { mutableStateOf(false) }
    var isInstallingFile by remember { mutableStateOf(false) }
    var installingId by remember { mutableStateOf<String?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isStatusError by remember { mutableStateOf(false) }
    var editingProxyFor by remember { mutableStateOf<InstalledModuleRecord?>(null) }
    var proxyInput by remember { mutableStateOf("") }

    fun setStatus(message: String, isError: Boolean = false) {
        statusMessage = message
        isStatusError = isError
    }

    fun saveInstalled(updated: List<InstalledModuleRecord>) {
        val deduped = updated.distinctBy { it.id.ifBlank { it.fileName } }
        installed = deduped
        InstalledModulesStore.save(context, deduped)
    }

    suspend fun installBytes(
        bytes: ByteArray,
        fallbackName: String,
        expectedSha256: String = "",
        origin: String = DEFAULT_MODULE_ORIGIN,
    ) {
        if (bytes.isEmpty()) throw IllegalStateException("Module package is empty")
        if (bytes.size > ModuleSourceDecoder.MAX_SOURCE_BYTES) {
            throw IllegalStateException("Module package exceeds maximum supported size")
        }
        val digest = sha256Hex(bytes)
        if (expectedSha256.isNotBlank() && !digest.equals(expectedSha256, ignoreCase = true)) {
            throw IllegalStateException("SHA-256 checksum mismatch")
        }
        val source = withContext(Dispatchers.IO) {
            if (ModulePackageReader.isPackage(bytes)) {
                ModulePackageReader.read(bytes, BuildConfig.VERSION_NAME)
            } else {
                bytes.toString(Charsets.UTF_8)
            }
        }
        val manifest = try {
            runtime.inspect(source, origin)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            setStatus("Installed '$fallbackName' with limited metadata (inspection failed: ${formatModuleError(error)})", isError = true)
            null
        }
        val id = manifest?.id?.ifBlank { fallbackName } ?: fallbackName
        val existing = installed.firstOrNull { it.id == id }
        val fileDir = File(context.filesDir, "vinyl_modules").apply { mkdirs() }
        val fileName = "${id.replace(Regex("[^a-zA-Z0-9._-]"), "_")}.vinyl"
        withContext(Dispatchers.IO) {
            File(fileDir, fileName).writeBytes(bytes)
        }
        val rec = InstalledModuleRecord(
            id = id,
            name = manifest?.let { it.displayName.ifBlank { it.name }.ifBlank { id } } ?: fallbackName,
            version = manifest?.version?.ifBlank { "1.0.0" } ?: "1.0.0",
            author = manifest?.author?.ifBlank { "Community" } ?: "Community",
            description = manifest?.description.orEmpty(),
            labels = manifest?.labels.orEmpty(),
            capabilities = manifest?.capabilities.orEmpty(),
            enabled = existing?.enabled ?: true,
            sha256 = digest,
            proxyOverride = existing?.proxyOverride.orEmpty(),
            fileName = fileName,
        )
        runtime.unload(rec.id)
        ModuleMediaResolver.invalidateModule(rec.id)
        saveInstalled(installed.filterNot { it.id == rec.id } + rec)
        if (manifest != null) {
            val actionLabel = if (existing != null) "Updated" else "Installed"
            setStatus("$actionLabel ${rec.name} v${rec.version}", isError = false)
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        isInstallingFile = true
        scope.launch {
            try {
                runCatching {
                    val bytes = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                            ?: error("Unable to read module package")
                    }
                    installBytes(bytes, "local_module")
                }.onSuccess {
                    Toast.makeText(context, "Module installed", Toast.LENGTH_SHORT).show()
                }.onFailure { error ->
                    if (error is CancellationException) throw error
                    setStatus("Install failed: ${formatModuleError(error)}", isError = true)
                }
            } finally {
                isInstallingFile = false
            }
        }
    }

    fun refreshCatalog() {
        val trimmedUrl = catalogUrl.trim()
        if (trimmedUrl.isBlank()) {
            setStatus("Enter a catalog URL", isError = true)
            return
        }
        isLoadingCatalog = true
        statusMessage = null
        isStatusError = false
        context.getSharedPreferences(MODULES_PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_CATALOG_URL, trimmedUrl).apply()
        scope.launch {
            try {
                runCatching {
                    catalogReader.read(trimmedUrl)
                }.onSuccess { doc ->
                    val deduped = doc.entries.filter { it.id.isNotBlank() }.distinctBy { it.id }
                    catalogEntries = deduped
                    setStatus("Loaded ${deduped.size} modules from ${doc.name.ifBlank { "catalog" }}", isError = false)
                }.onFailure { error ->
                    if (error is CancellationException) throw error
                    setStatus("Catalog error: ${formatModuleError(error)}", isError = true)
                }
            } finally {
                isLoadingCatalog = false
            }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 12.dp)
    ) {
        item(key = "header_catalog_card") {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(".vinyl / .arch Module Catalog", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(
                        "Compatible with .vinyl and .arch QuickJS provider packages with SHA-256 verification.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = catalogUrl,
                        onValueChange = { catalogUrl = it },
                        label = { Text("Catalog URL (registry.json)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { refreshCatalog() },
                            enabled = !isLoadingCatalog,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isLoadingCatalog) "Loading..." else "Refresh Catalog", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = { filePicker.launch(arrayOf("*/*")) },
                            enabled = !isInstallingFile && installingId == null,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.UploadFile, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isInstallingFile) "Importing..." else "Import File", fontSize = 12.sp)
                        }
                    }
                    if (!statusMessage.isNullOrBlank()) {
                        Text(
                            statusMessage!!,
                            fontSize = 12.sp,
                            color = if (isStatusError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        if (installed.isNotEmpty()) {
            item(key = "header_installed") {
                Text("Installed Modules (${installed.size})", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
            items(installed, key = { "installed_${it.id}_${it.fileName}" }) { mod ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("${mod.name} v${mod.version}", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text("by ${mod.author}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = mod.enabled,
                                onCheckedChange = { enabled ->
                                    saveInstalled(installed.map { if (it.id == mod.id) it.copy(enabled = enabled) else it })
                                    ModuleMediaResolver.invalidateModule(mod.id)
                                    setStatus("${if (enabled) "Enabled" else "Disabled"} ${mod.name}", isError = false)
                                }
                            )
                        }
                        if (mod.description.isNotBlank()) {
                            Text(mod.description, fontSize = 12.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        }
                        if (mod.labels.isNotEmpty()) {
                            Text(mod.labels.joinToString(" · "), fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = {
                                editingProxyFor = mod
                                proxyInput = mod.proxyOverride
                            }) {
                                Icon(Icons.Rounded.VpnLock, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (mod.proxyOverride.isBlank()) "Proxy" else "Proxy Set", fontSize = 12.sp)
                            }
                            TextButton(onClick = {
                                runCatching {
                                    val baseDir = File(context.filesDir, "vinyl_modules")
                                    val target = File(baseDir, mod.fileName)
                                    if (target.canonicalPath.startsWith(baseDir.canonicalPath + File.separator)) {
                                        target.delete()
                                    }
                                }
                                ModuleMediaResolver.invalidateModule(mod.id)
                                scope.launch { runtime.unload(mod.id) }
                                saveInstalled(installed.filterNot { it.id == mod.id })
                                setStatus("Removed ${mod.name}", isError = false)
                            }) {
                                Icon(Icons.Rounded.DeleteOutline, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Remove", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        if (catalogEntries.isNotEmpty()) {
            item(key = "header_available") {
                Text("Available in Catalog", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
            items(catalogEntries, key = { "catalog_${it.id}" }) { entry ->
                val isInstalled = installed.any { it.id == entry.id }
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("${entry.name} v${entry.version}", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(entry.labels.joinToString(" · ").ifBlank { entry.author }, fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                            }
                            Button(
                                onClick = {
                                    val url = entry.downloadUrl ?: return@Button
                                    installingId = entry.id
                                    scope.launch {
                                        try {
                                            runCatching {
                                                val (bytes, resolvedUrl) = withContext(Dispatchers.IO) { http.source(url) }
                                                installBytes(
                                                    bytes = bytes,
                                                    fallbackName = entry.name,
                                                    expectedSha256 = entry.sha256,
                                                    origin = resolvedUrl.ifBlank { DEFAULT_MODULE_ORIGIN },
                                                )
                                            }.onSuccess {
                                                Toast.makeText(context, "${entry.name} installed", Toast.LENGTH_SHORT).show()
                                            }.onFailure { error ->
                                                if (error is CancellationException) throw error
                                                setStatus("Install failed (${entry.name}): ${formatModuleError(error)}", isError = true)
                                            }
                                        } finally {
                                            installingId = null
                                        }
                                    }
                                },
                                enabled = installingId == null && !isInstallingFile && entry.downloadUrl != null
                            ) {
                                Text(
                                    when {
                                        installingId == entry.id -> "Installing..."
                                        isInstalled -> "Update"
                                        else -> "Install"
                                    },
                                    fontSize = 12.sp
                                )
                            }
                        }
                        if (entry.description.isNotBlank()) {
                            Text(entry.description, fontSize = 12.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }

    if (editingProxyFor != null) {
        val target = editingProxyFor!!
        AlertDialog(
            onDismissRequest = { editingProxyFor = null },
            title = { Text("Proxy Override (${target.name})") },
            text = {
                OutlinedTextField(
                    value = proxyInput,
                    onValueChange = { proxyInput = it },
                    label = { Text("http:// or socks5://host:port (blank = global)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val trimmed = proxyInput.trim()
                    if (!isValidProxyUrl(trimmed)) {
                        setStatus("Invalid proxy URL. Use http://, https://, or socks5://host:port", isError = true)
                    } else {
                        saveInstalled(installed.map { if (it.id == target.id) it.copy(proxyOverride = trimmed) else it })
                        ModuleMediaResolver.invalidateModule(target.id)
                        setStatus(
                            if (trimmed.isBlank()) "Cleared proxy for ${target.name}" else "Updated proxy for ${target.name}",
                            isError = false,
                        )
                        editingProxyFor = null
                    }
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingProxyFor = null }) { Text("Cancel") }
            }
        )
    }
}
