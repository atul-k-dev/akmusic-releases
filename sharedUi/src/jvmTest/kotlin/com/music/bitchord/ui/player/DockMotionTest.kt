package com.music.bitchord.ui.player

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class DockMotionTest {
    @Test fun leavingSearchRestoresTabTargetsOnCancelAndResultNavigation() = runBlocking {
        val motion = DockMotion(this, 2f)
        assertEquals(RailMode.Tabs, motion.railTargets)
        motion.search.snapTo(1f)
        assertEquals(RailMode.Expand, motion.railTargets)
        motion.edit.snapTo(1f)
        assertEquals(RailMode.Hidden, motion.railTargets)
        motion.edit.snapTo(0f)
        assertEquals(RailMode.Expand, motion.railTargets)
        motion.search.snapTo(0f)
        assertEquals(RailMode.Tabs, motion.railTargets)

        // A result can open while the keyboard is still on screen.
        motion.search.snapTo(1f)
        motion.edit.snapTo(1f)
        motion.search.snapTo(0f)
        assertEquals(RailMode.Hidden, motion.railTargets)
        motion.edit.snapTo(0f)
        assertEquals(RailMode.Tabs, motion.railTargets)
    }

    @Test fun interruptedSearchAndScrollShareOneExpandTargetUntilLabelsReturn() = runBlocking {
        val motion = DockMotion(this, 2f)
        motion.fold.snapTo(1f)
        assertEquals(RailMode.Expand, motion.railTargets)
        motion.search.snapTo(.4f)
        motion.fold.snapTo(.4f)
        assertEquals(RailMode.Expand, motion.railTargets)
        motion.fold.snapTo(0f)
        assertEquals(RailMode.Tabs, motion.railTargets)
        motion.search.snapTo(1f)
        motion.edit.snapTo(.6f)
        assertEquals(RailMode.Hidden, motion.railTargets)
        motion.edit.snapTo(.2f)
        assertEquals(RailMode.Expand, motion.railTargets)
        motion.search.snapTo(0f)
        assertEquals(RailMode.Tabs, motion.railTargets)
    }

    @Test fun searchFieldYieldsToTheMiniPlayerDuringFoldAndUnfold() = runBlocking {
        val motion = DockMotion(this, 2f)
        motion.search.snapTo(1f)
        val samples = (0..20).map { i ->
            motion.fold.snapTo(i / 20f)
            motion.fieldFraction to motion.playerFold
        }
        assertEquals(1f to 0f, samples.first())
        assertEquals(0f to 1f, samples.last())
        assertTrue(samples.zipWithNext().all { (a, b) -> a.first >= b.first && a.second <= b.second })
        assertTrue(samples.all { (field, player) -> field + player <= 1.001f })
        for (i in 20 downTo 0) {
            motion.fold.snapTo(i / 20f)
            assertEquals(samples[i], motion.fieldFraction to motion.playerFold)
        }
    }

    @Test fun foldingPillsKeepTheirOriginalSizesAndAlignment() {
        val m = Metrics(360.dp, 820.dp, 0.dp, 12.dp, 0.dp, 0.dp)
        assertEquals(m.rail, m.railWidth(0f))
        assertEquals(m.bar, m.pillHeight(0f))
        assertEquals(m.player.value, m.railWidth(1f).value, .001f)
        assertEquals(m.player.value, m.pillHeight(1f).value, .001f)
        assertEquals((m.rail.value + m.player.value) / 2, m.railWidth(.5f).value, .001f)
        assertEquals(m.height.value - m.dockBottom(1f).value - m.player.value, m.miniTop(1f).value, .001f)
    }

    @Test fun dockMatchesReferenceProportionsAndKeepsSearchSeparate() {
        val m = Metrics(402.dp, 874.dp, 0.dp, 0.dp, 0.dp, 0.dp)
        fun pixels(expected: Float, dp: androidx.compose.ui.unit.Dp) = assertEquals(expected, dp.value * 3f, 1f)
        pixels(1080f, m.width)
        pixels(870f, m.rail)
        pixels(184f, m.bar)
        pixels(144f, m.player)
        pixels(228f, m.selectionWidth)
        pixels(160f, m.selectionHeight)
        pixels(2246f, m.miniTop(0f))
        assertEquals(8.dp, m.dockBottom(0f))
        assertEquals(10.dp, m.dockBottom(1f))
        pixels(42f, (m.width - m.miniWidth(1f))/2 - m.player - m.inset)
        assertEquals(m.height - m.dockBottom(1f) - m.player, m.miniTop(1f))
    }

    @Test fun dragFollowsFingerAndCanReverseWithoutWaitingForAnimation() = runBlocking {
        val motion = DockMotion(this, 2f)
        motion.drag(.72f)
        assertEquals(.72f, motion.expansion, 0f)
        motion.drag(.25f)
        assertEquals(.25f, motion.expansion, 0f)
        assertTrue(motion.mounted)
        motion.reduced = true
        motion.release(false, 0f)
        assertEquals(0f, motion.expansion, 0f)
        assertFalse(motion.mounted)
    }

    @Test fun shortPullKeepsTheSameStageAcrossTheFirstTenPercent() = runBlocking {
        assertTrue(startsPull(.4f, -1.6f))
        assertFalse(startsPull(3f, -2f))
        assertFalse(startsPull(0f, .5f))
        val motion = DockMotion(this, 2f)
        motion.drag(.01f)
        assertEquals(.01f, motion.expansion, 0f)
        assertTrue(motion.mounted)
        motion.drag(.06f)
        assertTrue(motion.mounted)
        motion.drag(.01f)
        assertTrue(motion.mounted)
        motion.drag(0f)
        assertTrue(motion.mounted)
        motion.release(false, 0f)
        assertFalse(motion.mounted)
        assertTrue(settleOpen(0f, .1f, 0f))
        assertTrue(settleOpen(0f, .04f, -320f))
    }

    @Test fun releaseTakesVelocityAndStartingSideIntoAccount() {
        assertTrue(settleOpen(0f, .12f, -800f))
        assertFalse(settleOpen(1f, .88f, 800f))
        assertFalse(settleOpen(0f, .08f, 0f))
        assertTrue(settleOpen(1f, .95f, 0f))
        assertFalse(settleOpen(1f, .85f, 0f))
        assertFalse(settleOpen(.78f, .61f, 0f))
        assertTrue(settleOpen(.21f, .42f, 0f))
        assertFalse(skipTrack(60f, 80f, 700f))
        assertTrue(skipTrack(60f, 4f, 700f))
    }

    @Test fun onlyConsumedVerticalMovementFoldsTheDock() {
        val scroll = DockScroll(2f)
        fun drag(x: Float, y: Float) = scroll.onPostScroll(
            Offset(x, y), Offset.Zero, NestedScrollSource.UserInput,
        )
        drag(-500f, 0f)
        assertFalse(scroll.compact)
        drag(0f, -100f)
        assertTrue(scroll.compact)
        drag(100f, 10f)
        assertTrue(scroll.compact)
        drag(0f, 25f)
        assertFalse(scroll.compact)
    }
}
