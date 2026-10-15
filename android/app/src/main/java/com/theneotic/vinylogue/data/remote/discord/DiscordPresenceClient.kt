package com.theneotic.vinylogue.data.remote.discord

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.*
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber

/**
 * DiscordPresenceClient broadcasts rich presence updates (track title, artist, album art, timestamps)
 * to Discord Gateway over WebSockets or local IPC.
 */
class DiscordPresenceClient(
    private val client: OkHttpClient = OkHttpClient()
) {
    private var webSocket: WebSocket? = null
    private var isConnected = false

    fun updatePresence(title: String, artist: String, coverUrl: String?, startEpochSec: Long) {
        val payload = JSONObject().apply {
            put("op", 3)
            put("d", JSONObject().apply {
                put("details", title)
                put("state", "by $artist")
                put("timestamps", JSONObject().apply { put("start", startEpochSec) })
                put("assets", JSONObject().apply {
                    put("large_image", coverUrl ?: "vinylogue_icon")
                    put("large_text", "Vinylogue Studio")
                    put("small_image", "vinyl_disc")
                    put("small_text", "Spinning Vinyl")
                })
                put("name", "Vinylogue")
                put("type", 2) // Listening to
            })
        }

        try {
            webSocket?.send(payload.toString())
        } catch (e: Exception) {
            Timber.w(e, "Discord RPC send failed")
        }
    }

    fun clearPresence() {
        val emptyPayload = JSONObject().apply {
            put("op", 3)
            put("d", JSONObject().apply {
                put("activities", JSONArray())
                put("afk", false)
                put("since", JSONObject.NULL)
                put("status", "online")
            })
        }
        try {
            webSocket?.send(emptyPayload.toString())
        } catch (_: Exception) {}
    }

    fun disconnect() {
        try {
            webSocket?.close(1000, "App closed")
        } catch (_: Exception) {}
        webSocket = null
        isConnected = false
    }
}
