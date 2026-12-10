package com.volumefloat

import org.junit.Assert.*
import org.junit.Test

class SnapCalculatorTest {

    private val panelW = 56
    private val panelH = 120
    private val boundsL = 0
    private val boundsT = 24
    private val boundsR = 1080
    private val boundsB = 1920

    @Test
    fun snapToLeftWhenCloserToLeft() {
        val result = SnapCalculator.calculateSnap(
            currentX = 10,
            currentY = 500,
            panelWidth = panelW,
            panelHeight = panelH,
            boundsLeft = boundsL,
            boundsTop = boundsT,
            boundsRight = boundsR,
            boundsBottom = boundsB
        )
        assertEquals(SnapCalculator.Edge.LEFT, result.edge)
        assertEquals(boundsL, result.x)
        assertTrue(result.y in boundsT..(boundsB - panelH))
    }

    @Test
    fun snapToRightWhenCloserToRight() {
        val result = SnapCalculator.calculateSnap(
            currentX = 1000,
            currentY = 800,
            panelWidth = panelW,
            panelHeight = panelH,
            boundsLeft = boundsL,
            boundsTop = boundsT,
            boundsRight = boundsR,
            boundsBottom = boundsB
        )
        assertEquals(SnapCalculator.Edge.RIGHT, result.edge)
        assertEquals(boundsR - panelW, result.x)
    }

    @Test
    fun snapToTopWhenCloserToTop() {
        val result = SnapCalculator.calculateSnap(
            currentX = 400,
            currentY = 30,
            panelWidth = panelW,
            panelHeight = panelH,
            boundsLeft = boundsL,
            boundsTop = boundsT,
            boundsRight = boundsR,
            boundsBottom = boundsB
        )
        assertEquals(SnapCalculator.Edge.TOP, result.edge)
        assertEquals(boundsT, result.y)
    }

    @Test
    fun snapToBottomWhenCloserToBottom() {
        val result = SnapCalculator.calculateSnap(
            currentX = 400,
            currentY = 1800,
            panelWidth = panelW,
            panelHeight = panelH,
            boundsLeft = boundsL,
            boundsTop = boundsT,
            boundsRight = boundsR,
            boundsBottom = boundsB
        )
        assertEquals(SnapCalculator.Edge.BOTTOM, result.edge)
        assertEquals(boundsB - panelH, result.y)
    }

    @Test
    fun restorePositionLeftMatchesSavedOffset() {
        val offset = 0.3f
        val (x, y) = SnapCalculator.restorePosition(
            SnapCalculator.Edge.LEFT, offset,
            panelW, panelH,
            boundsL, boundsT, boundsR, boundsB
        )
        assertEquals(boundsL, x)
        val expectedY = boundsT + ((boundsB - boundsT - panelH) * offset).toInt()
        assertEquals(expectedY, y)
    }

    @Test
    fun restorePositionRightMatchesSavedOffset() {
        val offset = 0.7f
        val (x, y) = SnapCalculator.restorePosition(
            SnapCalculator.Edge.RIGHT, offset,
            panelW, panelH,
            boundsL, boundsT, boundsR, boundsB
        )
        assertEquals(boundsR - panelW, x)
        val expectedY = boundsT + ((boundsB - boundsT - panelH) * offset).toInt()
        assertEquals(expectedY, y)
    }

    @Test
    fun normalizedOffsetIsBetweenZeroAndOne() {
        val result = SnapCalculator.calculateSnap(
            currentX = 0,
            currentY = 100,
            panelWidth = panelW,
            panelHeight = panelH,
            boundsLeft = boundsL,
            boundsTop = boundsT,
            boundsRight = boundsR,
            boundsBottom = boundsB
        )
        assertTrue(result.normalizedOffset in 0f..1f)
    }

    @Test
    fun clampKeepsPanelInsideBounds() {
        val result = SnapCalculator.calculateSnap(
            currentX = -100,
            currentY = -50,
            panelWidth = panelW,
            panelHeight = panelH,
            boundsLeft = boundsL,
            boundsTop = boundsT,
            boundsRight = boundsR,
            boundsBottom = boundsB
        )
        assertTrue(result.x >= boundsL)
        assertTrue(result.y >= boundsT)
        assertTrue(result.x + panelW <= boundsR)
        assertTrue(result.y + panelH <= boundsB)
    }
}
