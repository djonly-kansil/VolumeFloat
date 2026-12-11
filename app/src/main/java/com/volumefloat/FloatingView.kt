package com.volumefloat

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.abs
import kotlin.math.min

/**
 * Lightweight custom-Canvas floating volume pill.
 * - Vertical orientation on LEFT/RIGHT edges (+ top, - bottom)
 * - Horizontal orientation on TOP/BOTTOM edges (- left, + right)
 * - Slim real-time volume bar along the inner edge
 * - Tap +/-, Hold for auto-repeat, Double-tap for quick mute/unmute, Drag to snap
 */
class FloatingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    interface Listener {
        fun onVolumeUp()
        fun onVolumeDown()
        fun onToggleMute()
        fun onDragStart()
        fun onDrag(dx: Float, dy: Float)
        fun onDragEnd()
        fun onTouchDown()
    }

    var listener: Listener? = null

    /** Set false when displaying as a non-interactive preview card. */
    var interactive: Boolean = true

    private var config: PanelConfig = PanelConfig()
    private var snappedEdge: SnapCalculator.Edge = SnapCalculator.Edge.RIGHT
    private var volumeFraction: Float = 0.5f
    private var isMuted: Boolean = false
    private var isIdle: Boolean = false

    private val density = resources.displayMetrics.density

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.2f * density
    }
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val pressHighlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val symbolPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val volumePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        style = Paint.Style.FILL
        isFakeBoldText = true
    }

    private val rect = RectF()
    private val trackRect = RectF()
    private val fillRect = RectF()
    private val highlightRect = RectF()

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val handler = Handler(Looper.getMainLooper())

    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var isTouching = false
    private var isDragging = false
    private var isRepeating = false
    private var touchedIncrease = false

    /** Brief volume number / mute badge overlay; null = show +/- */
    private var shownVolume: Int? = null

    private var hasPendingTap = false
    private var pendingTapIncrease = false

    companion object {
        private const val LONG_PRESS_MS = 360L
        private const val REPEAT_MS = 90L
        private const val DOUBLE_TAP_WINDOW_MS = 185L
        private const val VOLUME_HIDE_MS = 1200L
        private const val MUTED_COLOR = 0xFFEF4444.toInt()
    }

    init {
        applyConfig(PanelConfig())
    }

    private val longPressRunnable = Runnable {
        if (!isDragging && interactive) {
            clearPendingTap()
            isRepeating = true
            fireVolume(touchedIncrease)
            handler.postDelayed(repeatRunnable, REPEAT_MS)
        }
    }

    private val repeatRunnable = object : Runnable {
        override fun run() {
            if (isRepeating && !isDragging && interactive) {
                fireVolume(touchedIncrease)
                handler.postDelayed(this, REPEAT_MS)
            }
        }
    }

    private val singleTapRunnable = Runnable {
        if (hasPendingTap) {
            val inc = pendingTapIncrease
            hasPendingTap = false
            fireVolume(inc)
        }
    }

    private val hideVolumeRunnable = Runnable {
        shownVolume = null
        invalidate()
    }

    fun applyConfig(newConfig: PanelConfig) {
        config = newConfig
        val theme = newConfig.theme
        bgPaint.color = theme.bgColor
        borderPaint.color = theme.borderColor
        trackPaint.color = theme.trackColor
        accentPaint.color = if (isMuted) MUTED_COLOR else theme.accentColor
        symbolPaint.color = theme.fgColor
        volumePaint.color = theme.fgColor
        pressHighlightPaint.color = (theme.fgColor and 0x00FFFFFF) or 0x22000000
        invalidate()
    }

    fun setSnappedEdge(edge: SnapCalculator.Edge) {
        if (snappedEdge != edge) {
            snappedEdge = edge
            invalidate()
        }
    }

    fun updateVolumeState(level: Int, maxLevel: Int, showOverlay: Boolean) {
        val safeMax = maxLevel.coerceAtLeast(1)
        volumeFraction = (level.toFloat() / safeMax.toFloat()).coerceIn(0f, 1f)
        isMuted = level <= 0
        accentPaint.color = if (isMuted) MUTED_COLOR else config.theme.accentColor
        if (showOverlay) {
            shownVolume = level
            handler.removeCallbacks(hideVolumeRunnable)
            handler.postDelayed(hideVolumeRunnable, VOLUME_HIDE_MS)
        }
        invalidate()
    }

    fun setIdleState(idle: Boolean) {
        if (isIdle != idle) {
            isIdle = idle
            invalidate()
        }
    }

    fun triggerHapticTick() {
        if (config.hapticEnabled) {
            performHapticFeedback(
                HapticFeedbackConstants.CLOCK_TICK,
                HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
            )
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val isHorizontal = SnapCalculator.isHorizontalEdge(snappedEdge)
        val shortSide = min(w, h)
        val cornerRadius = shortSide * 0.42f
        val inset = borderPaint.strokeWidth / 2f

        rect.set(inset, inset, w - inset, h - inset)
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, bgPaint)
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, borderPaint)

        // Subtle press half highlight
        if (isTouching && !isDragging) {
            canvas.save()
            val clipPath = android.graphics.Path().apply {
                addRoundRect(rect, cornerRadius, cornerRadius, android.graphics.Path.Direction.CW)
            }
            canvas.clipPath(clipPath)
            if (isHorizontal) {
                if (touchedIncrease) {
                    highlightRect.set(w / 2f, 0f, w, h)
                } else {
                    highlightRect.set(0f, 0f, w / 2f, h)
                }
            } else {
                if (touchedIncrease) {
                    highlightRect.set(0f, 0f, w, h / 2f)
                } else {
                    highlightRect.set(0f, h / 2f, w, h)
                }
            }
            canvas.drawRect(highlightRect, pressHighlightPaint)
            canvas.restore()
        }

        // Slim live volume bar along the inner side facing the screen center
        drawVolumeBar(canvas, w, h, isHorizontal)

        val cx = w / 2f
        val cy = h / 2f

        // Brief volume number or muted glyph
        val vol = shownVolume
        if (vol != null) {
            if (isMuted || vol == 0) {
                drawMutedGlyph(canvas, cx, cy, shortSide * 0.30f)
            } else {
                volumePaint.textSize = shortSide * 0.46f
                val textY = cy - (volumePaint.descent() + volumePaint.ascent()) / 2f
                canvas.drawText(vol.toString(), cx, textY, volumePaint)
            }
            return
        }

        // Crisp + and - symbols shifted slightly away from the volume bar
        val barPad = 3.5f * density
        symbolPaint.strokeWidth = (shortSide * 0.085f).coerceIn(2.2f * density, 3.6f * density)
        val symbolHalf = shortSide * 0.19f

        if (isHorizontal) {
            val contentCenterY = when (snappedEdge) {
                SnapCalculator.Edge.TOP -> cy - barPad * 0.4f
                else -> cy + barPad * 0.4f
            }
            val minusX = w * 0.27f
            val plusX = w * 0.73f

            // Minus (left)
            canvas.drawLine(
                minusX - symbolHalf, contentCenterY,
                minusX + symbolHalf, contentCenterY, symbolPaint
            )
            // Plus (right)
            canvas.drawLine(
                plusX - symbolHalf, contentCenterY,
                plusX + symbolHalf, contentCenterY, symbolPaint
            )
            canvas.drawLine(
                plusX, contentCenterY - symbolHalf,
                plusX, contentCenterY + symbolHalf, symbolPaint
            )
        } else {
            val contentCenterX = when (snappedEdge) {
                SnapCalculator.Edge.LEFT -> cx - barPad * 0.4f
                else -> cx + barPad * 0.4f
            }
            val plusY = h * 0.27f
            val minusY = h * 0.73f

            // Plus (top)
            canvas.drawLine(
                contentCenterX - symbolHalf, plusY,
                contentCenterX + symbolHalf, plusY, symbolPaint
            )
            canvas.drawLine(
                contentCenterX, plusY - symbolHalf,
                contentCenterX, plusY + symbolHalf, symbolPaint
            )
            // Minus (bottom)
            canvas.drawLine(
                contentCenterX - symbolHalf, minusY,
                contentCenterX + symbolHalf, minusY, symbolPaint
            )
        }

        // Small muted dot indicator at center when muted
        if (isMuted) {
            val dotRadius = 2.2f * density
            canvas.drawCircle(cx, cy, dotRadius, accentPaint)
        }
    }

    private fun drawVolumeBar(canvas: Canvas, w: Float, h: Float, isHorizontal: Boolean) {
        val barThickness = 3f * density
        val edgeMargin = 3.5f * density
        val endMargin = min(w, h) * 0.28f
        val barRadius = barThickness / 2f

        if (isHorizontal) {
            val barTop = if (snappedEdge == SnapCalculator.Edge.TOP) {
                h - edgeMargin - barThickness
            } else {
                edgeMargin
            }
            val trackLeft = endMargin
            val trackRight = (w - endMargin).coerceAtLeast(trackLeft + barThickness)
            trackRect.set(trackLeft, barTop, trackRight, barTop + barThickness)
            canvas.drawRoundRect(trackRect, barRadius, barRadius, trackPaint)

            if (volumeFraction > 0f) {
                val fillW = (trackRight - trackLeft) * volumeFraction
                fillRect.set(
                    trackLeft,
                    barTop,
                    (trackLeft + fillW).coerceAtLeast(trackLeft + barThickness),
                    barTop + barThickness
                )
                canvas.drawRoundRect(fillRect, barRadius, barRadius, accentPaint)
            }
        } else {
            val barLeft = if (snappedEdge == SnapCalculator.Edge.LEFT) {
                w - edgeMargin - barThickness
            } else {
                edgeMargin
            }
            val trackTop = endMargin
            val trackBottom = (h - endMargin).coerceAtLeast(trackTop + barThickness)
            trackRect.set(barLeft, trackTop, barLeft + barThickness, trackBottom)
            canvas.drawRoundRect(trackRect, barRadius, barRadius, trackPaint)

            if (volumeFraction > 0f) {
                val fillH = (trackBottom - trackTop) * volumeFraction
                fillRect.set(
                    barLeft,
                    (trackBottom - fillH).coerceAtMost(trackBottom - barThickness),
                    barLeft + barThickness,
                    trackBottom
                )
                canvas.drawRoundRect(fillRect, barRadius, barRadius, accentPaint)
            }
        }
    }

    private fun drawMutedGlyph(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        val prevColor = symbolPaint.color
        val prevWidth = symbolPaint.strokeWidth
        symbolPaint.color = MUTED_COLOR
        symbolPaint.strokeWidth = 2.4f * density

        // Minimalist X-slash over small speaker shape
        canvas.drawCircle(cx, cy, r * 0.72f, symbolPaint)
        canvas.drawLine(cx - r * 0.5f, cy - r * 0.5f, cx + r * 0.5f, cy + r * 0.5f, symbolPaint)

        symbolPaint.color = prevColor
        symbolPaint.strokeWidth = prevWidth
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!interactive) return false

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.rawX
                downY = event.rawY
                lastX = event.rawX
                lastY = event.rawY
                isTouching = true
                isDragging = false
                isRepeating = false

                val isHorizontal = SnapCalculator.isHorizontalEdge(snappedEdge)
                touchedIncrease = if (isHorizontal) {
                    event.x >= width / 2f
                } else {
                    event.y < height / 2f
                }

                listener?.onTouchDown()
                handler.postDelayed(longPressRunnable, LONG_PRESS_MS)
                parent?.requestDisallowInterceptTouchEvent(true)
                invalidate()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - downX
                val dy = event.rawY - downY
                if (!isDragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                    cancelRepeat()
                    clearPendingTap()
                    isDragging = true
                    listener?.onDragStart()
                    invalidate()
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
                val wasDragging = isDragging
                isTouching = false
                cancelRepeat()

                if (!wasDragging) {
                    if (!wasRepeating && event.actionMasked == MotionEvent.ACTION_UP) {
                        handleShortTap(touchedIncrease)
                    }
                } else {
                    listener?.onDragEnd()
                }
                isDragging = false
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun handleShortTap(increase: Boolean) {
        if (!config.doubleTapMuteEnabled) {
            fireVolume(increase)
            return
        }

        if (hasPendingTap) {
            // Second tap arrived within double-tap window -> quick mute/unmute
            clearPendingTap()
            triggerHapticTick()
            listener?.onToggleMute()
        } else {
            hasPendingTap = true
            pendingTapIncrease = increase
            handler.postDelayed(singleTapRunnable, DOUBLE_TAP_WINDOW_MS)
        }
    }

    private fun fireVolume(increase: Boolean) {
        triggerHapticTick()
        if (increase) {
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

    private fun clearPendingTap() {
        handler.removeCallbacks(singleTapRunnable)
        hasPendingTap = false
    }

    override fun onDetachedFromWindow() {
        cancelRepeat()
        clearPendingTap()
        handler.removeCallbacks(hideVolumeRunnable)
        super.onDetachedFromWindow()
    }
}
