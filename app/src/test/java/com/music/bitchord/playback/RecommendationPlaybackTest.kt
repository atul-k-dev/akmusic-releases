package com.music.bitchord.playback

import com.music.bitchord.data.model.Song
import org.junit.Assert.*
import org.junit.Test

class RecommendationPlaybackTest {
    private val song = Song("song", "title", "artist", null)
    private val timer = RecommendationPlayback()

    @Test fun pausedTimeDoesNotCountAndResumeDoesNotLoseProgress() {
        timer.playing(song, 100_000, "A", 0)
        timer.pause(46_000)
        timer.playing(song, 100_000, "A", 1_000_000)
        assertEquals(5, timer.finish("A", 1_046_000, false, 0)?.points)
        assertNull(timer.finish("A", 1_047_000, true, 0))
        timer.playing(song, 100_000, "A", 0)
        timer.pause(4_000)
        assertNull(timer.finish("A", 100_000, false, 0))
    }

    @Test fun failuresAndAccountSwitchesDoNotTrainTheListener() {
        timer.playing(song, 100_000, "A", 0)
        timer.error()
        assertNull(timer.finish("A", 5_000, true, 0))
        timer.playing(song, 100_000, "A", 0)
        assertNull(timer.finish("B", 98_000, false, 0))
        timer.playing(song, 100_000, "B", 0)
        assertEquals(-4, timer.finish("B", 5_000, true, 0)?.points)
    }
}
