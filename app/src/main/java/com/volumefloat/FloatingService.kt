package com.volumefloat

import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.database.ContentObserver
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
import android.view.animation.DecelerateInterpolator
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat

/**
 * Foreground service hosting the interactive floating volume panel via WindowManager.
 * Handles edge-snap animations, idle alpha fade, configuration/rotation sync,
 * live config updates, and external volume change observation.
 */
class FloatingService : Service() {

    companion object {
        const val ACTION_STOP = "com.volumefloat.ACTION_STOP"
        const val ACTION_UPDATE_CONFIG = "com.volumefloat.ACTION_UPDATE_CONFIG"
        const val ACTION_RESET_POSITION = "com.volumefloat.ACTION_RESET_POSITION"
        const val ACTION_SERVICE_STATE_CHANGED = "com.volumefloat.ACTION_SERVICE_STATE_CHANGED"
        const val ACTION_VOLUME_SYNC = "com.volumefloat.ACTION_VOLUME_SYNC"

        private const val CHANNEL_ID = "volume_float_channel"
        private const val NOTIFICATION_ID = 1001
        private const val SNAP_ANIM_DURATION_MS = 180L

        @Volatile
        var isRunning: Boolean = false
            private set
    }

    private lateinit var windowManager: WindowManager
    private lateinit var floatingView: FloatingView
    private lateinit var layoutParams: WindowManager.LayoutParams
    private lateinit var prefsManager: PrefsManager
    private lateinit var audioController: AudioController
    private lateinit var positionManager: PositionManager

    private var config: PanelConfig = PanelConfig()
    private var currentEdge: SnapCalculator.Edge = SnapCalculator.Edge.RIGHT
    private var currentOffset: Float = 0.5f
    private var lastObservedVolume: Int = -1
    private var density = 1f
    private var snapAnimator: ValueAnimator? = null

    private val handler = Handler(Looper.getMainLooper())

    private val fadeRunnable = Runnable {
        if (::floatingView.isInitialized) {
            floatingView.setIdleState(true)
            layoutParams.alpha = config.idleOpacity
            safeUpdateViewLayout()
        }
    }

    private val volumeObserver = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) {
            super.onChange(selfChange)
            syncExternalVolumeChange()
        }
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        prefsManager = PrefsManager(this)
        audioController = AudioController(this, prefsManager)
        positionManager = PositionManager(this)
        density = resources.displayMetrics.density
        config = prefsManager.loadConfig()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_UPDATE_CONFIG -> {
                if (isRunning && ::floatingView.isInitialized) {
                    applyConfigLive()
                }
                return START_STICKY
            }
            ACTION_RESET_POSITION -> {
                positionManager.clear()
                if (isRunning && ::floatingView.isInitialized) {
                    currentEdge = SnapCalculator.Edge.RIGHT
                    currentOffset = 0.5f
                    applyEdgeAndPosition(animated = true)
                }
                return START_STICKY
            }
        }

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        startAsForeground()
        if (!isRunning) {
            addFloatingView()
            registerVolumeObserver()
            isRunning = true
            notifyServiceStateChanged()
        } else if (::floatingView.isInitialized) {
            applyConfigLive()
        }
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        density = resources.displayMetrics.density
        if (isRunning && ::floatingView.isInitialized) {
            handler.post {
                if (isRunning && ::floatingView.isInitialized) {
                    applyEdgeAndPosition(animated = false)
                }
            }
        }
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
        config = prefsManager.loadConfig()
        floatingView = FloatingView(this)
        floatingView.applyConfig(config)

        val saved = positionManager.load()
        if (saved != null) {
            currentEdge = saved.first
            currentOffset = saved.second
        } else {
            currentEdge = SnapCalculator.Edge.RIGHT
            currentOffset = 0.5f
        }
        floatingView.setSnappedEdge(currentEdge)

        val (widthPx, heightPx) = getPanelSizePx(currentEdge)
        val bounds = getSafeBounds()
        val (initX, initY) = SnapCalculator.restorePosition(
            currentEdge,
            currentOffset,
            widthPx,
            heightPx,
            bounds.left,
            bounds.top,
            bounds.right,
            bounds.bottom
        )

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
            x = initX
            y = initY
            alpha = 1.0f
        }

        lastObservedVolume = audioController.getCurrentVolume()
        floatingView.updateVolumeState(
            lastObservedVolume,
            audioController.getMaxVolume(),
            showOverlay = false
        )

        floatingView.listener = object : FloatingView.Listener {
            override fun onVolumeUp() {
                val vol = audioController.raiseVolume()
                onInternalVolumeUpdated(vol)
            }

            override fun onVolumeDown() {
                val vol = audioController.lowerVolume()
                onInternalVolumeUpdated(vol)
            }

            override fun onToggleMute() {
                audioController.toggleMute()
                onInternalVolumeUpdated(audioController.getCurrentVolume())
            }

            override fun onDragStart() {
                snapAnimator?.cancel()
                handler.removeCallbacks(fadeRunnable)
                floatingView.setIdleState(false)
                layoutParams.alpha = 1.0f
                safeUpdateViewLayout()
            }

            override fun onDrag(dx: Float, dy: Float) {
                layoutParams.x = (layoutParams.x + dx).toInt()
                layoutParams.y = (layoutParams.y + dy).toInt()
                safeUpdateViewLayout()
            }

            override fun onDragEnd() {
                snapToNearestEdge()
                resetFadeTimer()
            }

            override fun onTouchDown() {
                resetFadeTimer()
            }
        }

        try {
            windowManager.addView(floatingView, layoutParams)
            resetFadeTimer()
        } catch (_: Exception) {
            stopSelf()
        }
    }

    private fun onInternalVolumeUpdated(newLevel: Int) {
        lastObservedVolume = newLevel
        floatingView.updateVolumeState(newLevel, audioController.getMaxVolume(), showOverlay = true)
        resetFadeTimer()
        notifyVolumeSync()
    }

    private fun syncExternalVolumeChange() {
        if (!isRunning || !::floatingView.isInitialized) return
        val current = audioController.getCurrentVolume()
        if (current != lastObservedVolume) {
            lastObservedVolume = current
            floatingView.updateVolumeState(current, audioController.getMaxVolume(), showOverlay = true)
            resetFadeTimer()
            notifyVolumeSync()
        }
    }

    private fun applyConfigLive() {
        config = prefsManager.loadConfig()
        floatingView.applyConfig(config)
        applyEdgeAndPosition(animated = false)
        floatingView.updateVolumeState(
            audioController.getCurrentVolume(),
            audioController.getMaxVolume(),
            showOverlay = false
        )
        resetFadeTimer()
    }

    private fun applyEdgeAndPosition(animated: Boolean) {
        val (wPx, hPx) = getPanelSizePx(currentEdge)
        layoutParams.width = wPx
        layoutParams.height = hPx
        floatingView.setSnappedEdge(currentEdge)

        val bounds = getSafeBounds()
        val (targetX, targetY) = SnapCalculator.restorePosition(
            currentEdge,
            currentOffset,
            wPx,
            hPx,
            bounds.left,
            bounds.top,
            bounds.right,
            bounds.bottom
        )
        if (animated) {
            animateWindowTo(targetX, targetY)
        } else {
            layoutParams.x = targetX
            layoutParams.y = targetY
            safeUpdateViewLayout()
        }
    }

    private fun snapToNearestEdge() {
        val curW = if (floatingView.width > 0) floatingView.width else layoutParams.width
        val curH = if (floatingView.height > 0) floatingView.height else layoutParams.height
        val (vertW, vertH) = getPanelSizePx(SnapCalculator.Edge.RIGHT)
        val (horizW, horizH) = getPanelSizePx(SnapCalculator.Edge.TOP)

        val bounds = getSafeBounds()
        val result = SnapCalculator.calculateAdaptiveSnap(
            currentX = layoutParams.x,
            currentY = layoutParams.y,
            currentWidth = curW,
            currentHeight = curH,
            verticalWidth = vertW,
            verticalHeight = vertH,
            horizontalWidth = horizW,
            horizontalHeight = horizH,
            boundsLeft = bounds.left,
            boundsTop = bounds.top,
            boundsRight = bounds.right,
            boundsBottom = bounds.bottom
        )

        currentEdge = result.edge
        currentOffset = result.normalizedOffset
        positionManager.save(currentEdge, currentOffset)

        val (targetW, targetH) = getPanelSizePx(currentEdge)
        layoutParams.width = targetW
        layoutParams.height = targetH
        floatingView.setSnappedEdge(currentEdge)
        floatingView.triggerHapticTick()
        animateWindowTo(result.x, result.y)
    }

    private fun animateWindowTo(targetX: Int, targetY: Int) {
        snapAnimator?.cancel()
        val startX = layoutParams.x
        val startY = layoutParams.y
        if (startX == targetX && startY == targetY) {
            safeUpdateViewLayout()
            return
        }

        snapAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = SNAP_ANIM_DURATION_MS
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                val f = anim.animatedFraction
                layoutParams.x = (startX + (targetX - startX) * f).toInt()
                layoutParams.y = (startY + (targetY - startY) * f).toInt()
                safeUpdateViewLayout()
            }
            start()
        }
    }

    private fun getPanelSizePx(edge: SnapCalculator.Edge): Pair<Int, Int> {
        val (wDp, hDp) = config.dimensionsDp(SnapCalculator.isHorizontalEdge(edge))
        return (wDp * density).toInt().coerceAtLeast(1) to (hDp * density).toInt().coerceAtLeast(1)
    }

    data class Bounds(val left: Int, val top: Int, val right: Int, val bottom: Int)

    private fun getSafeBounds(): Bounds {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = windowManager.currentWindowMetrics
            val windowBounds = metrics.bounds
            val systemBars = metrics.windowInsets.getInsets(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
            )
            return Bounds(
                left = windowBounds.left + systemBars.left,
                top = windowBounds.top + systemBars.top,
                right = windowBounds.right - systemBars.right,
                bottom = windowBounds.bottom - systemBars.bottom
            )
        } else {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getRealMetrics(metrics)
            var top = 0
            var bottom = metrics.heightPixels
            val statusBarId = resources.getIdentifier("status_bar_height", "dimen", "android")
            if (statusBarId > 0) {
                top = resources.getDimensionPixelSize(statusBarId)
            }
            val navId = resources.getIdentifier("navigation_bar_height", "dimen", "android")
            if (navId > 0) {
                bottom -= resources.getDimensionPixelSize(navId)
            }
            return Bounds(0, top, metrics.widthPixels, bottom)
        }
    }

    private fun resetFadeTimer() {
        handler.removeCallbacks(fadeRunnable)
        if (::floatingView.isInitialized) {
            floatingView.setIdleState(false)
            layoutParams.alpha = 1.0f
            safeUpdateViewLayout()
            handler.postDelayed(fadeRunnable, config.fadeDelayMs)
        }
    }

    private fun safeUpdateViewLayout() {
        try {
            if (::floatingView.isInitialized && floatingView.isAttachedToWindow) {
                windowManager.updateViewLayout(floatingView, layoutParams)
            }
        } catch (_: Exception) { }
    }

    private fun registerVolumeObserver() {
        try {
            contentResolver.registerContentObserver(
                Settings.System.CONTENT_URI,
                true,
                volumeObserver
            )
        } catch (_: Exception) { }
    }

    private fun notifyServiceStateChanged() {
        sendBroadcast(Intent(ACTION_SERVICE_STATE_CHANGED).setPackage(packageName))
    }

    private fun notifyVolumeSync() {
        sendBroadcast(Intent(ACTION_VOLUME_SYNC).setPackage(packageName))
    }

    override fun onDestroy() {
        snapAnimator?.cancel()
        handler.removeCallbacksAndMessages(null)
        try {
            contentResolver.unregisterContentObserver(volumeObserver)
        } catch (_: Exception) { }
        try {
            if (::floatingView.isInitialized) {
                windowManager.removeView(floatingView)
            }
        } catch (_: Exception) { }
        isRunning = false
        notifyServiceStateChanged()
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
