package com.theneotic.vinylogue;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import com.getcapacitor.CapacitorWebView;

/**
 * ContinuousPlaybackWebView overrides window visibility and focus callbacks
 * to prevent the underlying Chromium rendering engine from pausing audio/video
 * decoders, WebWorkers, or JavaScript timers when the app is minimized or the
 * screen is locked.
 */
public class ContinuousPlaybackWebView extends CapacitorWebView {

    public ContinuousPlaybackWebView(Context context) {
        super(context, null);
    }

    public ContinuousPlaybackWebView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public ContinuousPlaybackWebView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs);
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        // Chromium's RenderWidgetHostViewAndroid pauses HTML5 media and iframes
        // whenever visibility is not View.VISIBLE.
        // Always pass View.VISIBLE so background playback continues uninterrupted.
        super.onWindowVisibilityChanged(View.VISIBLE);
    }

    @Override
    public void dispatchWindowVisibilityChanged(int visibility) {
        super.dispatchWindowVisibilityChanged(View.VISIBLE);
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, View.VISIBLE);
    }

    @Override
    public void onWindowFocusChanged(boolean hasWindowFocus) {
        // Prevents Chromium from dispatching blur and window pause events
        super.onWindowFocusChanged(true);
    }

    @Override
    public boolean hasWindowFocus() {
        return true;
    }

    @Override
    public void onPause() {
        // Prevent default WebView onPause from freezing active media streams
    }

    @Override
    public void pauseTimers() {
        // Prevent JS timers from being frozen in background
    }
}
