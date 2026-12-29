package com.music.bitchord.ui.player

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.model.QueueTier
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class YouTubePlayerTest {
    private val layout = YouTubeLayout(360.dp, 820.dp, 36.dp, 0.dp)

    @Test fun phoneGeometryMatchesTheThreeReferencePositions() {
        assertEquals(320.dp, layout.cover)
        assertEquals(113.5f, layout.coverTop.value, .5f)
        assertEquals(611.5.dp, layout.rail)
        assertEquals(675.5.dp, layout.play)
        assertEquals(746.dp, layout.closed)
        assertEquals(485.5f, layout.half.value, .5f)
        assertEquals(423.5f, layout.halfPlay.value, .5f)
        assertEquals(114.dp, layout.full)
    }

    @Test fun shorterDisplaysReserveSpaceForControlsAndSystemBars() {
        val small = YouTubeLayout(360.dp, 640.dp, 32.dp, 48.dp)
        assertTrue(small.coverTop >= small.header + 24.dp)
        assertTrue(small.coverTop + small.cover < small.title)
        assertTrue(small.play + 36.dp < small.closed)
        assertTrue(small.closed + 50.dp <= 640.dp - 48.dp)
    }

    @Test fun draggingAndBackUseTheSameAnchorsAndClampAtTheEnds() = runBlocking {
        val sheet = YouTubeSheet(layout, Density(2f), this, true)
        assertEquals(0f, sheet.drag(500f))
        sheet.drag(-100f)
        sheet.settle(-1100f)
        assertEquals(SheetStop.Preview, sheet.stop)
        assertEquals(1f, sheet.preview, .0001f)
        sheet.drag(-2000f)
        sheet.settle(0f)
        assertEquals(SheetStop.Expanded, sheet.stop)
        assertEquals(1f, sheet.expanded, .0001f)
        sheet.back()
        assertEquals(SheetStop.Preview, sheet.stop)
        sheet.back()
        assertEquals(SheetStop.Player, sheet.stop)
    }

    @Test fun filteringPreservesRealTimelineIndicesIncludingRepeats() {
        val now = Song("s", "Song", "Artist", null)
        val queue = listOf(now, now, now.copy(queueTier = QueueTier.USER_QUEUE),
            now.copy(artist = "Other", isVideo = true, queueTier = QueueTier.AUTOPLAY))
        val filters = queueFilters(splitQueue(queue, 1, true), now)
        assertEquals(listOf(1, 2, 3), filters.getValue("Up next").map { it.timelineIndex })
        assertEquals(3, filters.getValue("Videos").single().timelineIndex)
        assertEquals(0, filters.getValue("History").single().timelineIndex)
        assertEquals(2, filters.getValue("Same artist").single().timelineIndex)
        assertEquals(3, filters.getValue("Up next").map { it.key }.distinct().size)
    }

    @Test fun tintRetainsHueAndKeepsBrightCoversDark() {
        val red = playerTint(Color.Red)
        assertTrue(red.red > red.green * 3 && red.red < .3f)
        val grey = playerTint(Color.White)
        assertEquals(grey.red, grey.green)
        assertTrue(grey.red < .2f)
    }

    @Test fun pausedRestorationUsesDurationOnlyFromTheMatchingQueueEntry() {
        val song = Song("s", "Song", "Artist", null)
        val entry = song.copy(durationText = "2:42")
        assertEquals(162000L, playerDuration(0L, song, entry))
        assertEquals(161124L, playerDuration(161124L, song, entry))
        assertEquals(0L, playerDuration(0L, song, entry.copy(videoId = "different")))
    }
}
