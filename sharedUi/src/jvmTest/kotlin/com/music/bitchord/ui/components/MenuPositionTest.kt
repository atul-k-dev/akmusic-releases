package com.music.bitchord.ui.components

import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Test

class MenuPositionTest {
    private val window = IntSize(360, 820)
    private val menu = IntSize(278, 232)
    private var pivot = TransformOrigin.Center
    private val position = MenuPosition { pivot = it }

    @Test
    fun opensBelowAndPivotsAtTrigger() {
        val trigger = IntRect(24, 40, 68, 84)
        assertEquals(IntOffset(24, 84), position.calculatePosition(trigger, window, LayoutDirection.Ltr, menu))
        assertEquals(TransformOrigin(22f / 278f, 0f), pivot)
    }

    @Test
    fun opensAboveAndStaysInsideTrailingEdge() {
        val trigger = IntRect(316, 760, 360, 804)
        assertEquals(IntOffset(82, 528), position.calculatePosition(trigger, window, LayoutDirection.Ltr, menu))
        assertEquals(TransformOrigin(256f / 278f, 1f), pivot)
    }

    @Test
    fun rightToLeftUsesTheRightEdgeOfTheAnchor() {
        val trigger = IntRect(276, 40, 320, 84)
        assertEquals(IntOffset(42, 84), position.calculatePosition(trigger, window, LayoutDirection.Rtl, menu))
        assertEquals(TransformOrigin(256f / 278f, 0f), pivot)
    }

    @Test
    fun narrowWindowAndZeroSizeMeasurementAreSafe() {
        val trigger = IntRect(5, 12, 49, 56)
        val small = IntSize(160, 150)
        assertEquals(IntOffset.Zero, position.calculatePosition(trigger, small, LayoutDirection.Ltr, menu))
        position.calculatePosition(trigger, small, LayoutDirection.Ltr, IntSize.Zero)
        assertEquals(TransformOrigin(1f, 0f), pivot)
    }
}
