package com.music.bitchord

import com.music.bitchord.data.DiscoveryPool
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.FeedFreshness
import com.music.bitchord.ui.refreshedShelves
import org.junit.Assert.*
import org.junit.Test

class FeedRefreshTest {
    private fun row(name: String, id: String) = HomeShelf(name,
        listOf(ShelfItem(id, "", null, videoId = id, browseId = null)))

    @Test fun reopenDuringFreshPeriodDoesNotRefetchAndFailureBacksOff() {
        val clock = FeedFreshness(900_000L)
        assertTrue(clock.due(0))
        clock.start(0)
        clock.success(400)
        assertFalse(clock.due(900_399))
        assertTrue(clock.due(900_400))
        clock.start(900_400)
        assertFalse(clock.due(960_399))
        assertTrue(clock.due(960_400))
    }

    @Test fun refreshKeepsLiveHistoryAndExtraRowsInPlace() {
        val recent = row(YtMusicRepository.RECENT_TITLE, "playing")
        val extra = row("Discover", "extra")
        val fresh = row("Mix", "latest")
        val old = listOf(recent, extra, row("Mix", "old"), row("Expired", "gone"))
        val incoming = listOf(row(recent.title, "stale"), fresh, row("MIX", "duplicate"))
        assertEquals(listOf(recent, extra, fresh),
            refreshedShelves(old, setOf("mix", "expired", recent.title.lowercase()), incoming))
    }

    @Test fun emptyRefreshCannotEraseTheFeed() {
        val shown = listOf(row("Mix", "current"))
        assertSame(shown, refreshedShelves(shown, setOf("mix"), emptyList()))
        assertSame(shown, refreshedShelves(shown, setOf("mix"),
            listOf(HomeShelf("Mix", emptyList()))))
    }

    @Test fun failedDiscoverySourcesKeepPreviousCandidatesForTheSameListener() {
        val song = Song("abcdefghijk", "Track", "Artist", null)
        val old = DiscoveryPool(listOf(song), emptyList(), listOf(song), setOf("heard"), emptySet())
        val failed = DiscoveryPool(emptyList(), emptyList(), emptyList(), emptySet(), emptySet())
        assertEquals(old, failed.retainingMissing(old))
        assertEquals(failed, failed.retainingMissing(null))
        val next = song.copy(videoId = "zyxwvutsrqp")
        val partial = failed.copy(tracks = listOf(next)).retainingMissing(old)
        assertEquals(listOf(next), partial.tracks)
        assertEquals(old.seeds, partial.seeds)
    }
}
