package com.volumefloat

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.abs

/**
 * Minimal custom View that draws a vertical +/- panel and distinguishes
 * tap vs drag. Callbacks are provided by the service.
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
        strokeWidth = 6f
        strokeCap = Paint.Cap.ROUND
    }

    private val cornerRadius = 24f
    private val rect = RectF()

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var isDragging = false
    private var touchedUpper = false

    /** Desired logical size in dp; converted to px by the service when adding the view. */
    companion object {
        const val WIDTH_DP = 56
        const val HEIGHT_DP = 120
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        rect.set(0f, 0f, w, h)
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, bgPaint)

        val midY = h / 2f
        val cx = w / 2f
        val symbolHalf = w * 0.22f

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
                touchedUpper = event.y < height / 2f
                listener?.onTouchDown()
                parent?.requestDisallowInterceptTouchEvent(true)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - downX
                val dy = event.rawY - downY
                if (!isDragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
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
                if (!isDragging) {
                    if (touchedUpper) {
                        listener?.onVolumeUp()
                    } else {
                        listener?.onVolumeDown()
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

    fun setOpaque(opaque: Boolean) {
        bgPaint.color = if (opaque) 0xCC1A1A1A.toInt() else 0x4D1A1A1A.toInt()
        invalidate()
    }
}
