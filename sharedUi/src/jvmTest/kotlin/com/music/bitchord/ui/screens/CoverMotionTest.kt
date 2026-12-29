package com.music.bitchord.ui.screens

import com.music.bitchord.ui.components.coverTravel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverMotionTest {
    @Test fun coverAndPageSettleBeforeTheHeaderReplacesTheOverlay() {
        var previous = 0f
        for (step in 0..1000) {
            val progress = step / 1000f
            val travel = coverTravel(progress)
            assertTrue(travel in previous..1f)
            if (step <= 880) assertEquals(progress, travel, 1e-6f)
            if (step >= 970) assertEquals(1f, travel, 0f)
            previous = travel
        }
        assertEquals(0f, coverTravel(-1f), 0f)
        assertEquals(1f, coverTravel(1.1f), 0f)
        assertEquals(.001f, coverTravel(.881f) - coverTravel(.88f), .00003f)
        assertEquals(0f, coverTravel(.97f) - coverTravel(.969f), .00004f)
    }
}
