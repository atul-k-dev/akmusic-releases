package com.music.bitchord

import com.music.bitchord.ui.replay.weekListening
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class StatsActivityTest {
    @Test
    fun `week starts on Monday even across year boundaries and ignores future days`() {
        val days = mapOf(
            "2026-12-27" to 500L,
            "2026-12-28" to 600L,
            "2026-12-31" to 700L,
            "2027-01-01" to 800L,
            "2027-01-02" to 900L,
        )
        assertEquals(
            listOf(600L, 0L, 0L, 700L, 800L, 0L, 0L),
            weekListening(days, LocalDate.of(2027, 1, 1)),
        )
    }

    @Test
    fun `Sunday completes the week and keeps missing days at zero`() {
        assertEquals(
            listOf(0L, 0L, 0L, 0L, 0L, 0L, 42L),
            weekListening(mapOf("2026-12-27" to 42L), LocalDate.of(2026, 12, 27)),
        )
    }
}
