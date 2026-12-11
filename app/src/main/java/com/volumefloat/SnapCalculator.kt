package com.volumefloat

/**
 * Pure logic for snapping a floating panel to the nearest screen edge.
 * Unit-testable without Android framework.
 */
object SnapCalculator {

    enum class Edge {
        LEFT, RIGHT, TOP, BOTTOM
    }

    data class SnapResult(
        val edge: Edge,
        val x: Int,
        val y: Int,
        /** Normalized offset along the edge (0.0 – 1.0) for restore on different screen sizes */
        val normalizedOffset: Float
    )

    /**
     * Compute the nearest edge and the snapped coordinates for a panel of given size
     * inside the available bounds (already excluding system bars / cutouts).
     *
     * @param currentX current left of the panel
     * @param currentY current top of the panel
     * @param panelWidth width of the panel
     * @param panelHeight height of the panel
     * @param boundsLeft leftmost usable x
     * @param boundsTop topmost usable y
     * @param boundsRight rightmost usable x (exclusive)
     * @param boundsBottom bottommost usable y (exclusive)
     */
    fun calculateSnap(
        currentX: Int,
        currentY: Int,
        panelWidth: Int,
        panelHeight: Int,
        boundsLeft: Int,
        boundsTop: Int,
        boundsRight: Int,
        boundsBottom: Int
    ): SnapResult {
        val centerX = currentX + panelWidth / 2f
        val centerY = currentY + panelHeight / 2f

        val distLeft = centerX - boundsLeft
        val distRight = boundsRight - centerX
        val distTop = centerY - boundsTop
        val distBottom = boundsBottom - centerY

        val minDist = minOf(distLeft, distRight, distTop, distBottom)

        return when (minDist) {
            distLeft -> {
                val y = clampY(currentY, panelHeight, boundsTop, boundsBottom)
                val norm = normalizeOffset(y, panelHeight, boundsTop, boundsBottom)
                SnapResult(Edge.LEFT, boundsLeft, y, norm)
            }
            distRight -> {
                val y = clampY(currentY, panelHeight, boundsTop, boundsBottom)
                val norm = normalizeOffset(y, panelHeight, boundsTop, boundsBottom)
                SnapResult(Edge.RIGHT, boundsRight - panelWidth, y, norm)
            }
            distTop -> {
                val x = clampX(currentX, panelWidth, boundsLeft, boundsRight)
                val norm = normalizeOffset(x, panelWidth, boundsLeft, boundsRight)
                SnapResult(Edge.TOP, x, boundsTop, norm)
            }
            else -> {
                val x = clampX(currentX, panelWidth, boundsLeft, boundsRight)
                val norm = normalizeOffset(x, panelWidth, boundsLeft, boundsRight)
                SnapResult(Edge.BOTTOM, x, boundsBottom - panelHeight, norm)
            }
        }
    }

    private fun clampX(x: Int, width: Int, left: Int, right: Int): Int {
        return x.coerceIn(left, right - width)
    }

    private fun clampY(y: Int, height: Int, top: Int, bottom: Int): Int {
        return y.coerceIn(top, bottom - height)
    }

    private fun normalizeOffset(pos: Int, size: Int, start: Int, end: Int): Float {
        val available = (end - start - size).toFloat()
        if (available <= 0f) return 0.5f
        return ((pos - start).toFloat() / available).coerceIn(0f, 1f)
    }

    fun isHorizontalEdge(edge: Edge): Boolean = edge == Edge.TOP || edge == Edge.BOTTOM

    /**
     * Orientation-aware snap calculation: vertical edges (LEFT/RIGHT) use vertical dimensions
     * and horizontal edges (TOP/BOTTOM) use horizontal dimensions.
     */
    fun calculateAdaptiveSnap(
        currentX: Int,
        currentY: Int,
        currentWidth: Int,
        currentHeight: Int,
        verticalWidth: Int,
        verticalHeight: Int,
        horizontalWidth: Int,
        horizontalHeight: Int,
        boundsLeft: Int,
        boundsTop: Int,
        boundsRight: Int,
        boundsBottom: Int
    ): SnapResult {
        val centerX = currentX + currentWidth / 2f
        val centerY = currentY + currentHeight / 2f

        val distLeft = centerX - boundsLeft
        val distRight = boundsRight - centerX
        val distTop = centerY - boundsTop
        val distBottom = boundsBottom - centerY

        val minDist = minOf(distLeft, distRight, distTop, distBottom)

        return when (minDist) {
            distLeft -> {
                val y = clampY(currentY, verticalHeight, boundsTop, boundsBottom)
                val norm = normalizeOffset(y, verticalHeight, boundsTop, boundsBottom)
                SnapResult(Edge.LEFT, boundsLeft, y, norm)
            }
            distRight -> {
                val y = clampY(currentY, verticalHeight, boundsTop, boundsBottom)
                val norm = normalizeOffset(y, verticalHeight, boundsTop, boundsBottom)
                SnapResult(Edge.RIGHT, (boundsRight - verticalWidth).coerceAtLeast(boundsLeft), y, norm)
            }
            distTop -> {
                val x = clampX(currentX, horizontalWidth, boundsLeft, boundsRight)
                val norm = normalizeOffset(x, horizontalWidth, boundsLeft, boundsRight)
                SnapResult(Edge.TOP, x, boundsTop, norm)
            }
            else -> {
                val x = clampX(currentX, horizontalWidth, boundsLeft, boundsRight)
                val norm = normalizeOffset(x, horizontalWidth, boundsLeft, boundsRight)
                SnapResult(Edge.BOTTOM, x, (boundsBottom - horizontalHeight).coerceAtLeast(boundsTop), norm)
            }
        }
    }

    /**
     * Restore absolute position from stored edge + normalized offset.
     */
    fun restorePosition(
        edge: Edge,
        normalizedOffset: Float,
        panelWidth: Int,
        panelHeight: Int,
        boundsLeft: Int,
        boundsTop: Int,
        boundsRight: Int,
        boundsBottom: Int
    ): Pair<Int, Int> {
        val offset = normalizedOffset.coerceIn(0f, 1f)
        return when (edge) {
            Edge.LEFT -> {
                val availY = (boundsBottom - boundsTop - panelHeight).coerceAtLeast(0)
                val y = boundsTop + (availY * offset).toInt()
                Pair(boundsLeft, y)
            }
            Edge.RIGHT -> {
                val availY = (boundsBottom - boundsTop - panelHeight).coerceAtLeast(0)
                val y = boundsTop + (availY * offset).toInt()
                Pair((boundsRight - panelWidth).coerceAtLeast(boundsLeft), y)
            }
            Edge.TOP -> {
                val availX = (boundsRight - boundsLeft - panelWidth).coerceAtLeast(0)
                val x = boundsLeft + (availX * offset).toInt()
                Pair(x, boundsTop)
            }
            Edge.BOTTOM -> {
                val availX = (boundsRight - boundsLeft - panelWidth).coerceAtLeast(0)
                val x = boundsLeft + (availX * offset).toInt()
                Pair(x, (boundsBottom - panelHeight).coerceAtLeast(boundsTop))
            }
        }
    }
}
