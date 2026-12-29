package com.music.bitchord.ui.player

import androidx.compose.ui.unit.dp
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricWord
import com.music.bitchord.data.model.LikeStatus
import org.junit.Assert.*
import org.junit.Test

class RessoPlayerTest {
    @Test fun footerAndArtFitPortraitScreens() {
        for ((width, height, safe) in listOf(
            Triple(360, 820, 0), Triple(390, 883, 20), Triple(415, 876, 24),
            Triple(346, 750, 16), Triple(320, 540, 48),
        )) {
            val layout = RessoLayout(width.dp, height.dp, 36.dp, safe.dp)
            assertTrue(layout.lyricTop > layout.header + 24.dp)
            assertTrue(layout.coverTop > layout.lyricTop)
            assertTrue(layout.cover > 0.dp && layout.cover <= width.dp)
            assertTrue(layout.title > layout.coverTop + layout.cover - 4.dp)
            assertTrue(layout.actions >= layout.title + 88.dp)
            assertTrue(layout.seek - layout.actions >= 48.dp)
            assertTrue(layout.seek + 24.dp <= height.dp - safe.dp)
        }
    }

    @Test fun usesFullWidthArtAndReservesOneBottomRowOnThePhone() {
        val layout = RessoLayout(360.dp, 820.dp, 36.dp, 0.dp)
        assertEquals(360.dp, layout.cover)
        assertEquals(123.2f, layout.lyricTop.value, .01f)
        assertEquals(233.24f, layout.coverTop.value, .01f)
        assertEquals(629.22f, layout.title.value, .01f)
        assertEquals(776.dp, layout.seek)
        assertEquals(17.28f, layout.inset.value, .01f)
    }

    @Test fun reelMapsBothSwipeDirectionsToAdjacentQueueEntries() {
        val order = ReelOrder(5, repeatAll = false)
        assertEquals(5, order.pages)
        assertEquals(1, order.track(order.page(2) - 1))
        assertEquals(3, order.track(order.page(2) + 1))
        assertEquals(0, order.page(0))
        assertEquals(order.pages - 1, order.page(4))
    }

    @Test fun onlyRepeatAllWrapsAndSingleTracksStayStill() {
        val order = ReelOrder(4, repeatAll = true)
        assertEquals(6, order.pages)
        assertEquals(3, order.track(order.page(0) - 1))
        assertEquals(0, order.track(order.page(3) + 1))
        assertEquals(1, ReelOrder(1, repeatAll = true).pages)
        repeat(4) { assertEquals(it, order.track(order.page(it))) }
    }

    @Test fun automaticAdvanceSlidesOnePageAndManualConfirmationStaysPut() {
        val order = ReelOrder(5, repeatAll = false)
        assertEquals(3, order.transitionPage(from = 2, index = 3))
        assertEquals(3, order.transitionPage(from = 3, index = 3))
        assertEquals(1, order.transitionPage(from = 2, index = 1))
        assertEquals(0, order.transitionPage(from = 9, index = 0))
    }

    @Test fun automaticRepeatMovesThroughTheAdjacentCopyThenRebases() {
        val order = ReelOrder(5, repeatAll = true)
        assertEquals(6, order.transitionPage(from = 5, index = 0))
        assertEquals(1, order.transitionPage(from = 6, index = 0))
        assertEquals(0, order.transitionPage(from = 1, index = 4))
        assertEquals(5, order.transitionPage(from = 0, index = 4))
        assertEquals(3, ReelOrder(2, true).transitionPage(from = 2, index = 0))
    }

    @Test fun doubleTapNeverUnlikesAFavourite() {
        assertTrue(shouldLikeOnDoubleTap(LikeStatus.INDIFFERENT))
        assertTrue(shouldLikeOnDoubleTap(LikeStatus.DISLIKE))
        assertFalse(shouldLikeOnDoubleTap(LikeStatus.LIKE))
    }

    @Test fun lyricPreviewSkipsHeadingsAndGapsAndKeepsTiming() {
        val lines = previewLines(listOf(
            LyricLine(0, "(INTRO)"), LyricLine(0, "(Verse 1)"),
            LyricLine(0, "[Intro]"), LyricLine(500, "A"), LyricLine(1000, ""),
            LyricLine(2000, "B"), LyricLine(2000, "C"), LyricLine(3000, "D"),
        ))
        assertEquals(listOf("A", "B", "C", "D"), lines.map { it.text })
        assertEquals(listOf(500L, 2000L, 2000L, 3000L), lines.map { it.timeMs })
    }

    @Test fun realWordTimestampsControlTheHighlightIncludingPauses() {
        val line = LyricLine(100, "abc abc", listOf(LyricWord(100, 400, "abc"), LyricWord(1100, 1700, "abc")))
        val timed = previewTiming(line, 2000)
        assertSame(line, timed)
        assertEquals(1.5f, timed.revealedChars(250), .01f)
        assertEquals(3.5f, timed.revealedChars(750), .01f)
        assertEquals(5.5f, timed.revealedChars(1400), .01f)
    }

    @Test fun estimatedSweepStaysWithinTheProvidedInterval() {
        val line = LyricLine(1000, "a abc abc", sungUntilMs = 2400)
        val timed = previewTiming(line, 3000)
        assertTrue(line.words.isEmpty())
        assertEquals(listOf("a", "abc", "abc"), timed.words.map { it.text })
        assertEquals(1000L, timed.words.first().startMs)
        assertEquals(2400L, timed.endMs)
        assertEquals(2000L, previewTiming(line, 2000).endMs)
        assertTrue(timed.words.zipWithNext().all { (a,b) -> a.endMs == b.startMs })
        assertFalse(previewTiming(LyricLine(0, "abc"), null).isWordSynced)
    }

    @Test fun previewGivesWordsRoomWithoutChangingTheText() {
        val sample = "First next अगला بعد"
        val styled = previewText("  $sample  ")
        assertEquals(sample, styled.text)
        assertEquals(3, styled.spanStyles.size)
        for (span in styled.spanStyles) {
            assertEquals(" ", sample.substring(span.start, span.end))
            assertTrue(span.item.textGeometricTransform!!.scaleX > 1f)
        }
    }

    @Test fun previewTracksThePairAcrossAnIntroSeeksAndUnison() {
        val lines = listOf(LyricLine(500, "A"), LyricLine(2100, "B"),
            LyricLine(2100, "C"), LyricLine(4400, "D"))
        assertEquals(-1, previewFocus(emptyList(), 100))
        assertEquals(0, previewFocus(lines, 0))
        assertEquals(1, previewFocus(lines, 2100))
        assertEquals(1, previewFocus(lines, 2750))
        assertEquals(3, previewFocus(lines, 6000))
        assertEquals(0, previewFocus(lines, 800))
        assertEquals(0, previewFocus(lines.map { it.copy(timeMs = 0) }, 6000))
    }

    @Test fun nextLineMovesFromItsMeasuredPositionToFullSizeAndWhite() {
        val next = previewPose(1, 1f, 24f, 73f)
        assertEquals(next, previewPose(0, 0f, 73f, 36f))
        assertTrue(next.scale < .8f && next.alpha < .5f)
        val middle = previewPose(0, .5f, 73f, 36f)
        assertTrue(middle.y < next.y && middle.scale > next.scale && middle.alpha > next.alpha)
        assertEquals(PreviewPose(0f, 1f, 1f), previewPose(0, 1f, 73f, 36f))
        val bounce = previewPose(0, 1.04f, 73f, 36f)
        assertTrue(bounce.y < 0f && bounce.scale > 1f && bounce.alpha == 1f)
        for (step in 0..105) {
            val visible = (-1..1).count { previewPose(it, step / 100f, 73f, 36f).alpha > 0f }
            assertTrue(visible <= 2)
        }
    }
}
