package com.music.bitchord.ui.screens

import com.music.bitchord.data.model.MoodGenre
import com.music.bitchord.data.model.MoodGenreSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchTilesTest {
    @Test fun albumSubtitleKeepsOnlyTypeAndArtist() {
        assertEquals("Album · RAYE", albumSearchSubtitle("Single • RAYE • 2025"))
        assertEquals("Album · RAYE", albumSearchSubtitle("Album · RAYE"))
        assertEquals("Album", albumSearchSubtitle(""))
    }

    @Test fun featuredArtWorksBeforeTheFeedArrives() {
        val tiles = searchTiles(emptyList())
        assertEquals((0..15).toList(), tiles.map { it.art })
        assertTrue(tiles.all { it.category == null })
    }

    @Test fun liveCategoriesKeepTheirOriginalRequestsAcrossSections() {
        val hipHop = MoodGenre("Hip Hop", "browse", "hiphop")
        val chill = MoodGenre("Chill", "browse", "chill")
        val other = MoodGenre("Chill", "browse", "other")
        val tiles = searchTiles(listOf(
            MoodGenreSection("Genres", listOf(hipHop, chill)),
            MoodGenreSection("Moods", listOf(chill, other)),
        ))
        assertEquals(hipHop, tiles.single { it.title == "Hip-Hop" }.category)
        assertEquals(listOf(hipHop, chill, other), tiles.mapNotNull { it.category })
    }

    @Test fun regionalArtworkMatchesByNameIndependentOfFeedOrder() {
        val titles = listOf("Punjabi", "Unknown", "Bollywood")
        val categories = titles.map { MoodGenre(it, it, null) }
        val tiles = searchTiles(listOf(MoodGenreSection("Genres", categories)))
        assertEquals(listOf(25, null, 17), tiles.takeLast(3).map { it.art })
    }
}
