package com.volumefloat

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.WindowInsets
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat

/**
 * Foreground service that hosts the floating volume panel via WindowManager.
 */
class FloatingService : Service() {

    companion object {
        const val ACTION_STOP = "com.volumefloat.ACTION_STOP"
        private const val CHANNEL_ID = "volume_float_channel"
        private const val NOTIFICATION_ID = 1001
        private const val FADE_DELAY_MS = 3000L

        @Volatile
        var isRunning: Boolean = false
            private set
    }

    private lateinit var windowManager: WindowManager
    private lateinit var floatingView: FloatingView
    private lateinit var layoutParams: WindowManager.LayoutParams
    private lateinit var audioController: AudioController
    private lateinit var positionManager: PositionManager

    private val handler = Handler(Looper.getMainLooper())
    private val fadeRunnable = Runnable {
        floatingView.setOpaque(false)
        // also lower the window alpha for the whole view
        layoutParams.alpha = 0.3f
        try {
            windowManager.updateViewLayout(floatingView, layoutParams)
        } catch (_: Exception) { }
    }

    private var density = 1f

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        audioController = AudioController(this)
        positionManager = PositionManager(this)
        density = resources.displayMetrics.density
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        startAsForeground()
        if (!isRunning) {
            addFloatingView()
            isRunning = true
        }
        return START_STICKY
    }

    private fun startAsForeground() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this, 0, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, FloatingService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this, 1, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.notification_text))
            .setSmallIcon(R.drawable.ic_notification)
            .setContentIntent(openPending)
            .addAction(0, getString(R.string.notification_stop), stopPending)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_desc)
                setShowBadge(false)
                enableVibration(false)
                setSound(null, null)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private fun addFloatingView() {
        floatingView = FloatingView(this)
        val widthPx = (FloatingView.WIDTH_DP * density).toInt()
        val heightPx = (FloatingView.HEIGHT_DP * density).toInt()

        layoutParams = WindowManager.LayoutParams(
            widthPx,
            heightPx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            alpha = 1.0f
        }

        // Restore or default position
        val bounds = getSafeBounds()
        val saved = positionManager.load()
        if (saved != null) {
            val (x, y) = SnapCalculator.restorePosition(
                saved.first, saved.second,
                widthPx, heightPx,
                bounds.left, bounds.top, bounds.right, bounds.bottom
            )
            layoutParams.x = x
            layoutParams.y = y
        } else {
            // Default: right edge, middle
            layoutParams.x = bounds.right - widthPx
            layoutParams.y = (bounds.top + bounds.bottom - heightPx) / 2
        }

        floatingView.listener = object : FloatingView.Listener {
            override fun onVolumeUp() {
                audioController.raiseVolume()
                floatingView.showVolumeLevel(audioController.getCurrentVolume())
                resetFadeTimer()
            }

            override fun onVolumeDown() {
                audioController.lowerVolume()
                floatingView.showVolumeLevel(audioController.getCurrentVolume())
                resetFadeTimer()
            }

            override fun onDragStart() {
                handler.removeCallbacks(fadeRunnable)
                floatingView.setOpaque(true)
                layoutParams.alpha = 1.0f
                try {
                    windowManager.updateViewLayout(floatingView, layoutParams)
                } catch (_: Exception) { }
            }

            override fun onDrag(dx: Float, dy: Float) {
                layoutParams.x = (layoutParams.x + dx).toInt()
                layoutParams.y = (layoutParams.y + dy).toInt()
                try {
                    windowManager.updateViewLayout(floatingView, layoutParams)
                } catch (_: Exception) { }
            }

            override fun onDragEnd() {
                snapToNearestEdge()
                resetFadeTimer()
            }

            override fun onTouchDown() {
                resetFadeTimer()
                floatingView.setOpaque(true)
                layoutParams.alpha = 1.0f
                try {
                    windowManager.updateViewLayout(floatingView, layoutParams)
                } catch (_: Exception) { }
            }
        }

        try {
            windowManager.addView(floatingView, layoutParams)
            resetFadeTimer()
        } catch (e: Exception) {
            stopSelf()
        }
    }

    private fun snapToNearestEdge() {
        val widthPx = floatingView.width
        val heightPx = floatingView.height
        if (widthPx == 0 || heightPx == 0) return

        val bounds = getSafeBounds()
        val result = SnapCalculator.calculateSnap(
            layoutParams.x, layoutParams.y,
            widthPx, heightPx,
            bounds.left, bounds.top, bounds.right, bounds.bottom
        )
        layoutParams.x = result.x
        layoutParams.y = result.y
        try {
            windowManager.updateViewLayout(floatingView, layoutParams)
        } catch (_: Exception) { }
        positionManager.save(result.edge, result.normalizedOffset)
    }

    data class Bounds(val left: Int, val top: Int, val right: Int, val bottom: Int)

    private fun getSafeBounds(): Bounds {
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(metrics)
        var left = 0
        var top = 0
        var right = metrics.widthPixels
        var bottom = metrics.heightPixels

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val insets = windowManager.currentWindowMetrics.windowInsets
            val systemBars = insets.getInsets(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
            )
            left = systemBars.left
            top = systemBars.top
            right = metrics.widthPixels - systemBars.right
            bottom = metrics.heightPixels - systemBars.bottom
        } else {
            // Approximate status bar
            val statusBarId = resources.getIdentifier("status_bar_height", "dimen", "android")
            if (statusBarId > 0) {
                top = resources.getDimensionPixelSize(statusBarId)
            }
            // Navigation bar approx
            val navId = resources.getIdentifier("navigation_bar_height", "dimen", "android")
            if (navId > 0) {
                bottom -= resources.getDimensionPixelSize(navId)
            }
        }
        return Bounds(left, top, right, bottom)
    }

    private fun resetFadeTimer() {
        handler.removeCallbacks(fadeRunnable)
        floatingView.setOpaque(true)
        layoutParams.alpha = 1.0f
        try {
            windowManager.updateViewLayout(floatingView, layoutParams)
        } catch (_: Exception) { }
        handler.postDelayed(fadeRunnable, FADE_DELAY_MS)
    }

    override fun onDestroy() {
        handler.removeCallbacks(fadeRunnable)
        try {
            if (::floatingView.isInitialized) {
                windowManager.removeView(floatingView)
            }
        } catch (_: Exception) { }
        isRunning = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
