package com.theneotic.vinyltune.data.remote.together

import android.content.Context
import com.theneotic.vinyltune.BuildConfig

/**
 * Configures the active Listen Together endpoint & wire mode so users can point
 * VinylTune at their own self-hosted Rust `vinyltune-server` (gzip protobuf)
 * or a JSON room server without rebuilding.
 */
object ListenTogetherServerConfig {
    private const val PREFS = "vinyltune_runtime_prefs"
    private const val KEY_URL = "listen_together_server_url"
    private const val KEY_MODE = "listen_together_protocol_mode"

    fun getServerUrl(context: Context): String {
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_URL, null)
            ?.trim()
        return if (!saved.isNullOrBlank()) saved else BuildConfig.LISTEN_TOGETHER_SERVER
    }

    fun setServerUrl(context: Context, url: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_URL, url.trim()).apply()
    }

    fun getProtocolMode(context: Context): ListenTogetherProtocolMode {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_MODE, null)
        return ListenTogetherProtocolMode.entries.firstOrNull { it.name == raw }
            ?: ListenTogetherProtocolMode.METRO_PROTOBUF
    }

    fun setProtocolMode(context: Context, mode: ListenTogetherProtocolMode) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_MODE, mode.name).apply()
    }
}
