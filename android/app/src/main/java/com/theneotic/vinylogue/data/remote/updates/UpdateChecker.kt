package com.theneotic.vinylogue.data.remote.updates

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import timber.log.Timber
import java.util.concurrent.TimeUnit

data class AppReleaseInfo(
    val tagName: String,
    val releaseName: String,
    val changelog: String,
    val downloadUrl: String?,
    val isNewerThanCurrent: Boolean
)

class UpdateChecker(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()
) {
    companion object {
        const val CURRENT_VERSION_NAME = "11.6.0"
        const val GITHUB_REPO = "theneotic/vinylogue-app"
    }

    suspend fun checkForUpdates(): AppReleaseInfo? = withContext(Dispatchers.IO) {
        try {
            val url = "https://api.github.com/repos/$GITHUB_REPO/releases/latest"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Vinyltune/11.6.0")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return@withContext null

                val json = JSONObject(body)
                val tagName = json.optString("tag_name", "").removePrefix("v")
                val name = json.optString("name", "Vinyltune Update")
                val bodyText = json.optString("body", "Bug fixes and performance improvements.")

                var apkDownloadUrl: String? = null
                val assets = json.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.getJSONObject(i)
                        val assetName = asset.optString("name", "")
                        if (assetName.endsWith(".apk", ignoreCase = true)) {
                            apkDownloadUrl = asset.optString("browser_download_url")
                            break
                        }
                    }
                }

                val isNewer = isVersionNewer(tagName, CURRENT_VERSION_NAME)
                return@withContext AppReleaseInfo(
                    tagName = tagName,
                    releaseName = name,
                    changelog = bodyText,
                    downloadUrl = apkDownloadUrl,
                    isNewerThanCurrent = isNewer
                )
            }
        } catch (e: Exception) {
            Timber.d("GitHub update check failed: ${e.message}")
        }
        null
    }

    private fun isVersionNewer(remote: String, current: String): Boolean {
        val remoteParts = remote.split('.').mapNotNull { it.toIntOrNull() }
        val currentParts = current.split('.').mapNotNull { it.toIntOrNull() }

        val length = Math.max(remoteParts.size, currentParts.size)
        for (i in 0 until length) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }
        return false
    }
}
