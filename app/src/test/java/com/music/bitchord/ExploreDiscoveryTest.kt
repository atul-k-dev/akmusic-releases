package com.music.bitchord

import com.music.bitchord.data.*
import com.music.bitchord.data.model.*
import java.util.Locale
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class ExploreDiscoveryTest {
    private fun song(n: Int, artist: String = "Artist $n") =
        Song(n.toString().padStart(11, 'a'), "Track $n", artist, null)

    private fun pool(tracks: List<Song>) = DiscoveryPool(tracks, emptyList(), emptyList(), emptySet(), emptySet())

    @Test fun shortcutLeavesAllChartsAndRanksInPlace() {
        val tracks = (1..100).map {
            NewItem("Song $it", url = "chart/$it", kind = "song", rank = it.toString())
        }
        val intro = NewShelf("Spotlight", NewLayout.FEATURE, emptyList())
        val page = NewPage(listOf(intro,
            NewShelf("City Charts", NewLayout.COVERS, listOf(NewItem("Delhi", url = "city", kind = "playlist")), "cities"),
            NewShelf("Daily Top 100", NewLayout.SONGS, tracks),
            NewShelf("Worldwide", NewLayout.COVERS, listOf(NewItem("Top 100 Global", url = "global", kind = "playlist")))))
        assertEquals(1, page.firstChartIndex())
        val annual = NewShelf("Top Songs of 2026", NewLayout.COVERS, page.shelves.last().items)
        assertEquals(2, NewPage(listOf(annual) + page.shelves).firstChartIndex())
        assertEquals(listOf("Spotlight", "City Charts", "Daily Top 100", "Worldwide"), page.shelves.map { it.title })
        assertEquals("cities", page.shelves[1].room)
        assertEquals((1..100).map { "chart/$it" to it.toString() }, page.shelves[2].items.map { it.url to it.rank })
        assertEquals("global", page.shelves.last().items.single().url)
        assertEquals(0, NewPage(page.shelves.takeLast(1)).firstChartIndex())
        assertEquals(-1, NewPage(listOf(intro)).firstChartIndex())
    }

    @Test fun discoveryFollowsAnnualSongsAndChartJumpAccountsForHeadingAndDiscovery() {
        val banner = NewShelf("", NewLayout.FEATURE, emptyList())
        val annual = NewShelf("The Top Songs of 2026", NewLayout.COVERS, emptyList())
        val best = NewShelf("Best New Songs", NewLayout.SONGS, emptyList())
        val daily = NewShelf("Daily Top 100", NewLayout.COVERS, emptyList())
        val city = NewShelf("City Charts", NewLayout.COVERS, emptyList())
        fun positions(vararg rows: NewShelf) = NewPage(rows.toList()).explorePositions()

        assertEquals(ExplorePositions(3, 5), positions(banner, annual, best, daily, city))
        assertEquals(ExplorePositions(4, 2), positions(banner, daily, annual.copy(title = "Top Songs of 2027")))
        assertEquals(ExplorePositions(2, 4), positions(banner, best, city))
        assertEquals(ExplorePositions(1, 2), positions(daily))
        assertEquals(ExplorePositions(1, null), positions())
    }

    @Test fun allCardsInTheShelfReserveTheSameCreditSpace() {
        val first = NewItem("Hits", credit = "Apple Music", url = "hits", kind = "playlist")
        val other = first.copy(title = "R&B Now", credit = "Apple Music R&B")
        val shelf = NewShelf("Updated Playlists", NewLayout.COVERS, listOf(first, other), rows = 2)
        assertTrue(shelf.showsCredits())
        assertTrue(shelf.copy(items = shelf.items.reversed()).showsCredits())
        assertFalse(shelf.copy(items = listOf(first, first.copy(credit = ""))).showsCredits())
    }

    @Test fun automaticUsesRegionAndExplicitChoicesRotate() {
        val india = Locale.forLanguageTag("en-IN")
        assertEquals(listOf("Hindi", "Punjabi"), discoveryTopics(emptyList(), india, 0, "UTC"))
        assertEquals(listOf("Hindi", "Punjabi"), discoveryTopics(emptyList(), Locale.US, 0, "Asia/Kolkata"))
        assertEquals(listOf("English"), discoveryTopics(emptyList(), Locale.US, 0, "America/Chicago"))
        assertEquals("Tamil", discoveryTopics(emptyList(), Locale.forLanguageTag("ta-IN"), 0, "UTC").first())
        val selected = listOf("English", "Bengali", "Tamil", "Telugu")
        assertEquals(selected.take(3), discoveryTopics(selected, india, 0, "UTC"))
        assertEquals("Telugu", discoveryTopics(selected, india, 1, "UTC").first())
        assertEquals(listOf("Tamil"), discoveryTopics(listOf("Tamil"), Locale.US, 2, "Asia/Kolkata"))
        assertEquals(listOf(1, 2, 3, 4), interleaveDiscovery(listOf(listOf(1, 3, 4), emptyList(), listOf(2))))
    }

    @Test fun localCollectionsRecogniseGenresAndOnlyLinkToPlaylists() {
        assertTrue(topicMatches("Hindi", "Best of Bollywood"))
        assertTrue(topicMatches("Punjabi", "FRESH PUNJABI HITS"))
        assertFalse(topicMatches("Tamil", "Best of Bollywood"))
        val results = listOf("VL123", "MPRE1", "VL123", "UC1", "VLLM", "VLRD345").map {
            ShelfItem(it, "", null, null, it)
        }
        assertEquals(listOf("VL123", "VLRD345"), results.playlists().map { it.browseId })
    }

    @Test fun savedLanguagesAreBackwardCompatible() {
        val old = Json.decodeFromString(TasteHistory.serializer(), """{"hidden":["skip"]}""")
        assertTrue(old.musicLanguages.isEmpty())
        val updated = old.copy(musicLanguages = listOf("Tamil", "Hindi"))
        assertEquals(updated, Json.decodeFromString(TasteHistory.serializer(), Json.encodeToString(TasteHistory.serializer(), updated)))
    }

    @Test fun discoveryAndStationsRespectFeedbackAndTrackType() {
        val now = System.currentTimeMillis()
        val history = TasteHistory(
            events = listOf(TasteEvent(song(3).videoId, "Artist 3", null, now, 5),
                TasteEvent(song(4).videoId, "Artist 4", null, now, -4)),
            hidden = setOf(song(1).videoId), disliked = setOf(song(2).videoId))
        val tracks = (1..6).map { song(it) } + song(7).copy(isVideo = true) + song(8).copy(isPodcast = true)
        val feed = pool(tracks).copy(seeds = tracks, recent = setOf(song(5).videoId)).rank(RecommendationProfile(history))
        assertEquals(listOf(song(6)), feed.songs)
        assertEquals(listOf(song(3), song(5), song(6)), feed.stations)
    }

    @Test fun recommendationsUseArtistAffinityAndPreferUnseenOnRefresh() {
        val history = TasteHistory(events = listOf(TasteEvent(song(1).videoId, "Favourite", null, System.currentTimeMillis(), 8)))
        val profile = RecommendationProfile(history)
        val preferred = song(3, "Favourite")
        val source = pool(listOf(song(2), preferred, preferred, preferred.copy(videoId = song(9).videoId)))
        assertEquals(listOf(preferred, song(2)), source.rank(profile).songs)
        assertEquals(song(2), source.copy(previous = setOf(preferred.videoId)).rank(profile).songs.first())
    }

    @Test fun guestCanDiscoverWithoutHistoryAndOverlappingPlaylistsAreDeduplicated() {
        val playlist = BrowseItem("VL123", "Collection", "", null, BrowseType.PLAYLIST)
        val feed = pool((1..30).map { song(it) }).copy(playlists = listOf(playlist, playlist)).rank(RecommendationProfile())
        assertEquals(16, feed.songs.size)
        assertEquals(10, feed.stations.size)
        assertEquals(listOf(playlist), feed.playlists)
    }
}
