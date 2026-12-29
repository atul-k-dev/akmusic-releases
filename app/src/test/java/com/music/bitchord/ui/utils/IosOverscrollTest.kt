package com.music.bitchord.ui.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IosOverscrollTest {
    @Test fun pullIsBoundedAtBothEndsAndReturnsToRest() {
        val cap = edgeLimit(1640f, 2f)
        assertEquals(144f, cap, .01f)
        assertEquals(72f, edgeLimit(720f, 2f), .01f)
        assertEquals(0f, rubberBand(0f, cap), .001f)
        assertEquals(cap, rubberBand(10000f, cap), .001f)
        assertEquals(-cap, rubberBand(-10000f, cap), .001f)
        val pull = (0..2000).map { rubberBand(it.toFloat(), cap) }
        assertTrue(pull.zipWithNext().all { (a, b) -> b >= a && b <= cap })
    }
}
