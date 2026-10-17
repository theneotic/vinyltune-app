package com.theneotic.vinyltune

import android.content.Context
import android.content.Intent
import android.os.Build
import com.getcapacitor.JSObject
import com.getcapacitor.Plugin
import com.getcapacitor.PluginCall
import com.getcapacitor.PluginMethod
import com.getcapacitor.annotation.CapacitorPlugin

@CapacitorPlugin(name = "BackgroundAudio")
class BackgroundAudioPlugin : Plugin() {

    companion object {
        @JvmStatic
        var instance: BackgroundAudioPlugin? = null
            private set

        @JvmStatic
        fun dispatchMediaAction(action: String) {
            instance?.let {
                val ret = JSObject().apply { put("action", action) }
                it.notifyListeners("mediaAction", ret)
            }
        }
    }

    override fun load() {
        super.load()
        instance = this
    }

    @PluginMethod
    fun start(call: PluginCall) {
        val title = call.getString("title", "Vinyltune Music") ?: "Vinyltune Music"
        val artist = call.getString("artist", "Now Playing") ?: "Now Playing"
        val artwork = call.getString("artwork", "") ?: ""
        val isPlaying = call.getBoolean("isPlaying", true) ?: true

        val ctx: Context = context
        val intent = Intent(ctx, BackgroundAudioService::class.java).apply {
            action = BackgroundAudioService.ACTION_PLAY
            putExtra("title", title)
            putExtra("artist", artist)
            putExtra("artwork", artwork)
            putExtra("isPlaying", isPlaying)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ctx.startForegroundService(intent)
        } else {
            ctx.startService(intent)
        }

        call.resolve()
    }

    @PluginMethod
    fun updateState(call: PluginCall) {
        val isPlaying = call.getBoolean("isPlaying", true) ?: true
        val title = call.getString("title", null)
        val artist = call.getString("artist", null)

        val ctx: Context = context
        val intent = Intent(ctx, BackgroundAudioService::class.java).apply {
            action = BackgroundAudioService.ACTION_UPDATE
            putExtra("isPlaying", isPlaying)
            if (title != null) putExtra("title", title)
            if (artist != null) putExtra("artist", artist)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ctx.startForegroundService(intent)
        } else {
            ctx.startService(intent)
        }

        call.resolve()
    }

    @PluginMethod
    fun stop(call: PluginCall) {
        val ctx: Context = context
        val intent = Intent(ctx, BackgroundAudioService::class.java).apply {
            action = BackgroundAudioService.ACTION_STOP
        }
        ctx.startService(intent)
        call.resolve()
    }
}
