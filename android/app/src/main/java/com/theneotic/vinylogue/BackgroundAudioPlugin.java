package com.theneotic.vinylogue;

import android.content.Context;
import android.content.Intent;
import android.os.Build;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

@CapacitorPlugin(name = "BackgroundAudio")
public class BackgroundAudioPlugin extends Plugin {
    private static BackgroundAudioPlugin instance;

    @Override
    public void load() {
        super.load();
        instance = this;
    }

    public static void dispatchMediaAction(String action) {
        if (instance != null) {
            JSObject ret = new JSObject();
            ret.put("action", action);
            instance.notifyListeners("mediaAction", ret);
        }
    }

    @PluginMethod
    public void start(PluginCall call) {
        String title = call.getString("title", "Vinylogue Music");
        String artist = call.getString("artist", "Now Playing");
        String artwork = call.getString("artwork", "");
        boolean isPlaying = call.getBoolean("isPlaying", true);

        Context ctx = getContext();
        Intent intent = new Intent(ctx, BackgroundAudioService.class);
        intent.setAction(BackgroundAudioService.ACTION_PLAY);
        intent.putExtra("title", title);
        intent.putExtra("artist", artist);
        intent.putExtra("artwork", artwork);
        intent.putExtra("isPlaying", isPlaying);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ctx.startForegroundService(intent);
        } else {
            ctx.startService(intent);
        }

        call.resolve();
    }

    @PluginMethod
    public void updateState(PluginCall call) {
        boolean isPlaying = call.getBoolean("isPlaying", true);
        String title = call.getString("title", null);
        String artist = call.getString("artist", null);

        Context ctx = getContext();
        Intent intent = new Intent(ctx, BackgroundAudioService.class);
        intent.setAction(BackgroundAudioService.ACTION_UPDATE);
        intent.putExtra("isPlaying", isPlaying);
        if (title != null) intent.putExtra("title", title);
        if (artist != null) intent.putExtra("artist", artist);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ctx.startForegroundService(intent);
        } else {
            ctx.startService(intent);
        }

        call.resolve();
    }

    @PluginMethod
    public void stop(PluginCall call) {
        Context ctx = getContext();
        Intent intent = new Intent(ctx, BackgroundAudioService.class);
        intent.setAction(BackgroundAudioService.ACTION_STOP);
        ctx.startService(intent);
        call.resolve();
    }
}
