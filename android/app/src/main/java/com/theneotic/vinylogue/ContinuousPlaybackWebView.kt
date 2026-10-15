package com.theneotic.vinylogue

import android.content.Context
import android.util.AttributeSet
import android.view.View
import com.getcapacitor.CapacitorWebView

/**
 * ContinuousPlaybackWebView overrides window visibility and focus callbacks
 * to prevent the underlying Chromium rendering engine from pausing audio/video
 * decoders, WebWorkers, or JavaScript timers when the app is minimized or the
 * screen is locked.
 */
class ContinuousPlaybackWebView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : CapacitorWebView(context, attrs) {

    override fun onWindowVisibilityChanged(visibility: Int) {
        // Chromium's RenderWidgetHostViewAndroid pauses HTML5 media and iframes
        // whenever visibility is not View.VISIBLE.
        // Always pass View.VISIBLE so background playback continues uninterrupted.
        super.onWindowVisibilityChanged(View.VISIBLE)
    }

    override fun dispatchWindowVisibilityChanged(visibility: Int) {
        super.dispatchWindowVisibilityChanged(View.VISIBLE)
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, View.VISIBLE)
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        // Prevents Chromium from dispatching blur and window pause events
        super.onWindowFocusChanged(true)
    }

    override fun hasWindowFocus(): Boolean = true

    override fun onPause() {
        // Prevent default WebView onPause from freezing active media streams
    }

    override fun pauseTimers() {
        // Prevent JS timers from being frozen in background
    }
}
