package com.volumefloat

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.abs

/**
 * Compact floating +/- panel.
 * - Tap: one volume step
 * - Hold (no move): auto-repeat volume
 * - Move past touch-slop: drag the panel
 * - Brief volume number overlay after each change
 */
class FloatingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    interface Listener {
        fun onVolumeUp()
        fun onVolumeDown()
        fun onDragStart()
        fun onDrag(dx: Float, dy: Float)
        fun onDragEnd()
        fun onTouchDown()
    }

    var listener: Listener? = null

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xCC1A1A1A.toInt()
        style = Paint.Style.FILL
    }

    private val symbolPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 3.5f
        strokeCap = Paint.Cap.ROUND
    }

    private val volumePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        textAlign = Paint.Align.CENTER
        style = Paint.Style.FILL
        isFakeBoldText = true
    }

    private val cornerRadius = 12f
    private val rect = RectF()

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val handler = Handler(Looper.getMainLooper())

    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var isDragging = false
    private var isRepeating = false
    private var touchedUpper = false

    /** Current volume level to show briefly; null = hidden */
    private var shownVolume: Int? = null

    companion object {
        /** ~50% of original 56×120 */
        const val WIDTH_DP = 28
        const val HEIGHT_DP = 60

        private const val LONG_PRESS_MS = 400L
        private const val REPEAT_MS = 90L
        private const val VOLUME_HIDE_MS = 1200L
    }

    private val longPressRunnable = Runnable {
        if (!isDragging) {
            isRepeating = true
            fireVolume()
            handler.postDelayed(repeatRunnable, REPEAT_MS)
        }
    }

    private val repeatRunnable = object : Runnable {
        override fun run() {
            if (isRepeating && !isDragging) {
                fireVolume()
                handler.postDelayed(this, REPEAT_MS)
            }
        }
    }

    private val hideVolumeRunnable = Runnable {
        shownVolume = null
        invalidate()
    }

    /** Call from service after volume changes to show the number. */
    fun showVolumeLevel(level: Int) {
        shownVolume = level
        handler.removeCallbacks(hideVolumeRunnable)
        handler.postDelayed(hideVolumeRunnable, VOLUME_HIDE_MS)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        rect.set(0f, 0f, w, h)
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, bgPaint)

        val midY = h / 2f
        val cx = w / 2f

        // Brief volume number overlay
        val vol = shownVolume
        if (vol != null) {
            volumePaint.textSize = h * 0.42f
            val textY = midY - (volumePaint.descent() + volumePaint.ascent()) / 2f
            canvas.drawText(vol.toString(), cx, textY, volumePaint)
            return
        }

        val symbolHalf = w * 0.28f

        // Plus (upper half)
        val plusY = midY / 2f
        canvas.drawLine(cx - symbolHalf, plusY, cx + symbolHalf, plusY, symbolPaint)
        canvas.drawLine(cx, plusY - symbolHalf, cx, plusY + symbolHalf, symbolPaint)

        // Minus (lower half)
        val minusY = midY + midY / 2f
        canvas.drawLine(cx - symbolHalf, minusY, cx + symbolHalf, minusY, symbolPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.rawX
                downY = event.rawY
                lastX = event.rawX
                lastY = event.rawY
                isDragging = false
                isRepeating = false
                touchedUpper = event.y < height / 2f
                listener?.onTouchDown()
                handler.postDelayed(longPressRunnable, LONG_PRESS_MS)
                parent?.requestDisallowInterceptTouchEvent(true)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - downX
                val dy = event.rawY - downY
                if (!isDragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                    // Finger moved → cancel long-press / repeat, start drag
                    cancelRepeat()
                    isDragging = true
                    listener?.onDragStart()
                }
                if (isDragging) {
                    val moveDx = event.rawX - lastX
                    val moveDy = event.rawY - lastY
                    listener?.onDrag(moveDx, moveDy)
                    lastX = event.rawX
                    lastY = event.rawY
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val wasRepeating = isRepeating
                cancelRepeat()
                if (!isDragging) {
                    // Short tap (no long-press fired yet)
                    if (!wasRepeating) {
                        fireVolume()
                    }
                } else {
                    listener?.onDragEnd()
                }
                isDragging = false
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun fireVolume() {
        if (touchedUpper) {
            listener?.onVolumeUp()
        } else {
            listener?.onVolumeDown()
        }
    }

    private fun cancelRepeat() {
        handler.removeCallbacks(longPressRunnable)
        handler.removeCallbacks(repeatRunnable)
        isRepeating = false
    }

    fun setOpaque(opaque: Boolean) {
        bgPaint.color = if (opaque) 0xCC1A1A1A.toInt() else 0x4D1A1A1A.toInt()
        invalidate()
    }

    override fun onDetachedFromWindow() {
        cancelRepeat()
        handler.removeCallbacks(hideVolumeRunnable)
        super.onDetachedFromWindow()
    }
}
