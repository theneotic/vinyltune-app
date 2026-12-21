package com.theneotic.vinyltune.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.theneotic.vinyltune.MainActivity
import com.theneotic.vinyltune.R
import com.theneotic.vinyltune.VinyltuneApplication
import com.theneotic.vinyltune.core.logcat.GlobalLog
import com.theneotic.vinyltune.core.recognition.AcousticMusicRecognitionEngine
import com.theneotic.vinyltune.core.recognition.AcousticMusicRecognitionEngine.RecognitionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Foreground microphone service rendering a compact draggable floating bubble
 * that toggles [AcousticMusicRecognitionEngine] over other apps.
 *
 * Requires `SYSTEM_ALERT_WINDOW` overlay permission; exits cleanly with zero
 * crash when overlay or microphone permissions are unavailable.
 */
class FloatingMusicRecognitionService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private var overlayParams: WindowManager.LayoutParams? = null
    private var iconBadgeView: FrameLayout? = null
    private var iconView: ImageView? = null
    private var statusView: TextView? = null

    private var engine: AcousticMusicRecognitionEngine? = null
    private var stateJob: Job? = null
    private var isStopping = false
    private var isForegroundStarted = false

    private var longPressTriggered = false
    private val longPressRunnable = Runnable {
        longPressTriggered = true
        overlayView?.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        stopCleanly()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as? WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopCleanly()
            return START_NOT_STICKY
        }

        if (!Settings.canDrawOverlays(this)) {
            GlobalLog.append(
                Log.WARN,
                TAG,
                "Overlay permission missing; stopping FloatingMusicRecognitionService cleanly",
            )
            promoteToForeground(buildNotification("Overlay permission required"))
            stopCleanly()
            return START_NOT_STICKY
        }

        val hasMicPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasMicPermission) {
            GlobalLog.append(
                Log.WARN,
                TAG,
                "Microphone permission missing; refusing to start microphone foreground service",
            )
            stopSelf(startId)
            return START_NOT_STICKY
        }

        if (!promoteToForeground(buildNotification("Tap bubble to identify music"))) {
            GlobalLog.append(Log.WARN, TAG, "Could not enter foreground; stopping cleanly")
            stopCleanly()
            return START_NOT_STICKY
        }

        ensureEngine()
        ensureOverlayAttached()
        observeEngineState()

        if (intent?.getBooleanExtra(EXTRA_AUTO_START, false) == true && !isEngineActive()) {
            startRecognition()
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        isStopping = true
        mainHandler.removeCallbacks(longPressRunnable)
        stateJob?.cancel()
        stateJob = null
        engine?.stopListening()
        engine = null
        removeOverlay()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun ensureEngine() {
        if (engine != null) return
        val db = (application as VinyltuneApplication).database
        engine = AcousticMusicRecognitionEngine(applicationContext, db)
    }

    private fun isEngineActive(): Boolean = when (engine?.state?.value) {
        is RecognitionState.Listening,
        RecognitionState.Processing,
        -> true
        else -> false
    }

    private fun toggleRecognition() {
        val current = engine ?: return
        when (current.state.value) {
            is RecognitionState.Listening,
            RecognitionState.Processing,
            -> current.stopListening()
            else -> startRecognition()
        }
    }

    private fun startRecognition() {
        val current = engine ?: return
        current.startListening { result ->
            mainHandler.post {
                if (isStopping) return@post
                if (result != null) {
                    updateNotification("${result.title} · ${result.artist}")
                }
            }
        }
    }

    private fun observeEngineState() {
        val current = engine ?: return
        if (stateJob?.isActive == true) return
        stateJob = serviceScope.launch {
            current.state.collectLatest { state ->
                renderState(state)
            }
        }
    }

    private fun renderState(state: RecognitionState) {
        val status = statusView ?: return
        val badge = iconBadgeView ?: return
        val icon = iconView ?: return

        when (state) {
            RecognitionState.Idle -> {
                status.text = "Identify"
                badge.background = circleDrawable(COLOR_IDLE_BADGE)
                icon.setColorFilter(Color.WHITE)
                icon.alpha = 1f
                updateNotification("Tap bubble to identify music")
            }

            is RecognitionState.Listening -> {
                val pulse = (0.72f + (state.amplitude * 2.5f).coerceIn(0f, 0.28f))
                status.text = "Listening…"
                badge.background = circleDrawable(COLOR_LISTENING_BADGE)
                icon.setColorFilter(Color.WHITE)
                icon.alpha = pulse
                updateNotification("Listening for nearby music…")
            }

            RecognitionState.Processing -> {
                status.text = "Matching…"
                badge.background = circleDrawable(COLOR_PROCESSING_BADGE)
                icon.setColorFilter(Color.WHITE)
                icon.alpha = 0.9f
                updateNotification("Matching acoustic fingerprint…")
            }

            is RecognitionState.Success -> {
                val summary = "${state.track.title} · ${state.track.artist}"
                status.text = summary
                badge.background = circleDrawable(COLOR_SUCCESS_BADGE)
                icon.setColorFilter(Color.WHITE)
                icon.alpha = 1f
                updateNotification("Matched: $summary")
            }

            is RecognitionState.Failed -> {
                status.text = state.reason.ifBlank { "No match" }
                badge.background = circleDrawable(COLOR_ERROR_BADGE)
                icon.setColorFilter(Color.WHITE)
                icon.alpha = 1f
                updateNotification(state.reason.ifBlank { "Recognition failed" })
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun ensureOverlayAttached() {
        if (overlayView != null) return
        val wm = windowManager ?: return
        if (!Settings.canDrawOverlays(this)) {
            stopCleanly()
            return
        }

        val dm = resources.displayMetrics
        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(6), dp(8), dp(6))
            elevation = dp(10).toFloat()
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(28).toFloat()
                setColor(Color.parseColor("#E616161B"))
                setStroke(dp(1), Color.parseColor("#33FFFFFF"))
            }
        }

        val badge = FrameLayout(this).apply {
            background = circleDrawable(COLOR_IDLE_BADGE)
        }
        val icon = ImageView(this).apply {
            setImageResource(R.drawable.ic_vinyl)
            setColorFilter(Color.WHITE)
            setPadding(dp(6), dp(6), dp(6), dp(6))
            contentDescription = "Toggle music recognition"
        }
        badge.addView(
            icon,
            FrameLayout.LayoutParams(dp(34), dp(34), Gravity.CENTER),
        )

        val status = TextView(this).apply {
            text = "Identify"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            maxWidth = dp(172)
            setPadding(dp(8), 0, dp(6), 0)
        }

        val closeButton = TextView(this).apply {
            text = "✕"
            setTextColor(Color.parseColor("#B3FFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            gravity = Gravity.CENTER
            contentDescription = "Close floating recognizer"
            background = circleDrawable(Color.parseColor("#24FFFFFF"))
            setOnClickListener { stopCleanly() }
        }

        container.addView(badge, LinearLayout.LayoutParams(dp(34), dp(34)))
        container.addView(
            status,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ),
        )
        container.addView(
            closeButton,
            LinearLayout.LayoutParams(dp(24), dp(24)).apply {
                leftMargin = dp(2)
            },
        )

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (dm.widthPixels - dp(164)).coerceAtLeast(dp(12))
            y = (dm.heightPixels / 3).coerceAtLeast(dp(72))
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var isDragging = false

        container.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    isDragging = false
                    longPressTriggered = false
                    mainHandler.removeCallbacks(longPressRunnable)
                    mainHandler.postDelayed(
                        longPressRunnable,
                        ViewConfiguration.getLongPressTimeout().toLong(),
                    )
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - initialTouchX
                    val dy = event.rawY - initialTouchY
                    if (!isDragging && hypot(dx.toDouble(), dy.toDouble()) > touchSlop) {
                        isDragging = true
                        mainHandler.removeCallbacks(longPressRunnable)
                    }
                    if (isDragging) {
                        val maxX = (dm.widthPixels - container.width).coerceAtLeast(0)
                        val maxY = (dm.heightPixels - container.height).coerceAtLeast(0)
                        params.x = (initialX + dx.roundToInt()).coerceIn(0, maxX)
                        params.y = (initialY + dy.roundToInt()).coerceIn(0, maxY)
                        runCatching { wm.updateViewLayout(container, params) }
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    mainHandler.removeCallbacks(longPressRunnable)
                    if (!isDragging && !longPressTriggered) {
                        toggleRecognition()
                    }
                    isDragging = false
                    true
                }

                MotionEvent.ACTION_CANCEL -> {
                    mainHandler.removeCallbacks(longPressRunnable)
                    isDragging = false
                    false
                }

                else -> false
            }
        }

        val attached = runCatching {
            wm.addView(container, params)
        }.onFailure { err ->
            GlobalLog.append(Log.ERROR, TAG, "Failed to add floating bubble overlay: ${err.message}")
        }.isSuccess

        if (!attached) {
            stopCleanly()
            return
        }

        overlayView = container
        overlayParams = params
        iconBadgeView = badge
        iconView = icon
        statusView = status
    }

    private fun removeOverlay() {
        val view = overlayView ?: return
        runCatching { windowManager?.removeView(view) }
        overlayView = null
        overlayParams = null
        iconBadgeView = null
        iconView = null
        statusView = null
    }

    private fun promoteToForeground(notification: Notification): Boolean {
        val hasMicPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED

        val started = runCatching {
            if (!hasMicPermission) {
                return false
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }.onFailure { err ->
            GlobalLog.append(Log.WARN, TAG, "startForeground failed: ${err.message}")
        }.isSuccess

        if (started) {
            isForegroundStarted = true
        }
        return started
    }

    private fun updateNotification(contentText: String) {
        if (!isForegroundStarted || isStopping) return
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        runCatching {
            manager.notify(NOTIFICATION_ID, buildNotification(contentText))
        }
    }

    private fun buildNotification(contentText: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            4091,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopIntent = Intent(this, FloatingMusicRecognitionService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            4092,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, VinyltuneApplication.RECOGNITION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_vinyl)
            .setContentTitle("Vinyltune Identify")
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openPending)
            .addAction(0, "Stop", stopPending)
            .build()
    }

    private fun stopCleanly() {
        if (isStopping) return
        isStopping = true
        mainHandler.removeCallbacks(longPressRunnable)
        stateJob?.cancel()
        engine?.stopListening()
        removeOverlay()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        isForegroundStarted = false
        stopSelf()
    }

    private fun circleDrawable(color: Int): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

    companion object {
        private const val TAG = "FloatingRecognizer"
        const val NOTIFICATION_ID = 2409
        const val ACTION_START = "com.theneotic.vinyltune.action.FLOATING_RECOGNITION_START"
        const val ACTION_STOP = "com.theneotic.vinyltune.action.FLOATING_RECOGNITION_STOP"
        const val EXTRA_AUTO_START = "extra_auto_start"

        private val COLOR_IDLE_BADGE = Color.parseColor("#FF3B30")
        private val COLOR_LISTENING_BADGE = Color.parseColor("#FF5E3A")
        private val COLOR_PROCESSING_BADGE = Color.parseColor("#F59E0B")
        private val COLOR_SUCCESS_BADGE = Color.parseColor("#10B981")
        private val COLOR_ERROR_BADGE = Color.parseColor("#DC2626")

        /**
         * Starts the floating recognition bubble if overlay permission is granted.
         * Returns `false` without throwing when `SYSTEM_ALERT_WINDOW` is missing.
         */
        fun start(context: Context, autoStartListening: Boolean = false): Boolean {
            if (!Settings.canDrawOverlays(context)) {
                return false
            }
            val hasMic = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO,
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasMic) {
                return false
            }
            val intent = Intent(context, FloatingMusicRecognitionService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_AUTO_START, autoStartListening)
            }
            return runCatching {
                ContextCompat.startForegroundService(context, intent)
            }.onFailure { err ->
                GlobalLog.append(Log.WARN, TAG, "Unable to start floating recognizer: ${err.message}")
            }.isSuccess
        }

        fun stop(context: Context) {
            val intent = Intent(context, FloatingMusicRecognitionService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.stopService(intent) }
        }
    }
}
