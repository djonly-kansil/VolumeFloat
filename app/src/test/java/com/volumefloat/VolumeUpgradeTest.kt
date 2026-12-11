package com.volumefloat

import org.junit.Assert.*
import org.junit.Test

class VolumeUpgradeTest {

    @Test
    fun adaptiveSnapSwapsDimensionsOnTopEdge() {
        val result = SnapCalculator.calculateAdaptiveSnap(
            currentX = 400,
            currentY = 30,
            currentWidth = 80,
            currentHeight = 192,
            verticalWidth = 80,
            verticalHeight = 192,
            horizontalWidth = 192,
            horizontalHeight = 80,
            boundsLeft = 0,
            boundsTop = 48,
            boundsRight = 1080,
            boundsBottom = 1920
        )
        assertEquals(SnapCalculator.Edge.TOP, result.edge)
        assertEquals(48, result.y)
        assertTrue(result.x in 0..(1080 - 192))
    }

    @Test
    fun adaptiveSnapSwapsDimensionsOnBottomEdge() {
        val result = SnapCalculator.calculateAdaptiveSnap(
            currentX = 950,
            currentY = 1860,
            currentWidth = 80,
            currentHeight = 192,
            verticalWidth = 80,
            verticalHeight = 192,
            horizontalWidth = 192,
            horizontalHeight = 80,
            boundsLeft = 0,
            boundsTop = 48,
            boundsRight = 1080,
            boundsBottom = 1920
        )
        assertEquals(SnapCalculator.Edge.BOTTOM, result.edge)
        assertEquals(1920 - 80, result.y)
        assertTrue(result.x + 192 <= 1080)
    }

    @Test
    fun rotationRestoreKeepsPanelInsideLandscapeBounds() {
        val (x, y) = SnapCalculator.restorePosition(
            edge = SnapCalculator.Edge.RIGHT,
            normalizedOffset = 0.85f,
            panelWidth = 80,
            panelHeight = 192,
            boundsLeft = 48,
            boundsTop = 24,
            boundsRight = 2200,
            boundsBottom = 1020
        )
        assertEquals(2200 - 80, x)
        assertTrue(y in 24..(1020 - 192))
    }

    @Test
    fun muteToggleRestoresSavedLevelOrSensibleDefault() {
        assertEquals(9, MuteToggleLogic.computeRestoreLevel(savedNonZero = 9, maxVolume = 15))
        assertEquals(5, MuteToggleLogic.computeRestoreLevel(savedNonZero = -1, maxVolume = 15))
        assertEquals(15, MuteToggleLogic.computeRestoreLevel(savedNonZero = 20, maxVolume = 15))
        assertEquals(1, MuteToggleLogic.computeRestoreLevel(savedNonZero = 0, maxVolume = 2))
    }

    @Test
    fun panelConfigSwapsWidthAndHeightByOrientation() {
        val config = PanelConfig(size = PanelSize.BALANCED)
        assertEquals(40 to 96, config.dimensionsDp(isHorizontal = false))
        assertEquals(96 to 40, config.dimensionsDp(isHorizontal = true))
    }
}
