package com.music.bitchord.ui.player

import org.junit.Assert.assertEquals
import org.junit.Test

class VideoFramingTest {
    private fun frame(top: Int, bottom: Int): IntArray = IntArray(96 * 96) {
        if (it / 96 in top until 96 - bottom) 0xff7799aa.toInt() else 0xff030303.toInt()
    }

    @Test fun detectsMatchingBlackBarsDespiteCompressionNoise() {
        val pixels = frame(12, 12)
        pixels[145] = -1
        for (row in 88..91) for (x in 40..56) pixels[row * 96 + x] = -1
        assertEquals(12, letterboxInset(pixels, 96))
    }

    @Test fun leavesUnletterboxedAndDarkScenesAlone() {
        assertEquals(0, letterboxInset(frame(0, 0), 96))
        assertEquals(0, letterboxInset(frame(10, 0), 96))
        assertEquals(0, letterboxInset(frame(8, 13), 96))
        assertEquals(0, letterboxInset(frame(48, 48), 96))
    }
}
