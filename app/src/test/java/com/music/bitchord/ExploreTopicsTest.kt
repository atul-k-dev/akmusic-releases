package com.music.bitchord

import com.music.bitchord.data.*
import com.music.bitchord.ui.navigation.AppDestination
import com.music.bitchord.ui.navigation.AppNavigator
import com.music.bitchord.ui.navigation.AppRoute
import com.music.bitchord.ui.navigation.frames
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class ExploreTopicsTest {
    private fun parse(sections: String) = NewCatalog.parse(
        """<script id="serialized-server-data">{"data":[{"data":{"sections":[$sections]}}]}</script>"""
    )

    @Test fun directoriesAndEditorialPagesResolveToTheListenersStorefront() {
        val local = exploreMarket(emptyList(), Locale.US, "Asia/Calcutta")
        assertEquals("in", local)
        assertEquals("https://music.apple.com/in/new/top-charts", ExploreTopic.CHARTS.url(local))
        assertEquals("us", exploreMarket(emptyList(), Locale.US, "America/New_York"))
        assertEquals("in", exploreMarket(listOf("Tamil"), Locale.US, "UTC"))
        assertEquals("jp", exploreMarket(listOf("Japanese"), Locale.US, "UTC"))
        assertEquals(7, ExploreTopic.entries.map { it.url(local) }.distinct().size)
        assertEquals(listOf("Browse by Genre", "Decades", "Worldwide", "Moods and Activities"),
            ExploreTopic.entries.filter { it.grid }.map { it.title })
    }

    @Test fun curatorTilesPreserveImagesAndLinksForOddSizedDirectories() {
        val page = parse("""{"itemKind":"squareLockup","items":[{
            "titleLinks":[{"title":"Afrobeats"}],
            "artwork":{"dictionary":{"url":"https://is1-ssl.mzstatic.com/art/{w}x{h}{c}.{f}"}},
            "contentDescriptor":{"kind":"appleCurator","url":"/in/curator/afrobeats/123"}
        }]}""")
        val tile = page.shelves.single().items.single()
        assertEquals("Afrobeats", tile.title)
        assertEquals("appleCurator", tile.kind)
        assertEquals("https://music.apple.com/in/curator/afrobeats/123", tile.url)
        assertTrue(tile.image!!.endsWith("360x360cc.webp"))
    }

    @Test fun chartsKeepDistinctSourceRanksAndUnrankedCityCards() {
        val page = parse("""
            {"itemKind":"trackLockup","items":[{"title":"Track","rankingText":"32",
                "contentDescriptor":{"kind":"song","url":"/in/song/32"}}]},
            {"itemKind":"squareLockup","items":[{"title":"Top 25: Delhi","headline":null,
                "contentDescriptor":{"kind":"playlist","url":"/in/playlist/delhi"}}]},
            {"itemKind":"squareLockup","id":"most-played - 234","items":[
                {"title":"Top album","headline":"7","contentDescriptor":{"kind":"album","url":"/in/album/7"}}]},
            {"itemKind":"verticalVideoLockup","id":"most-played - 456","items":[{"title":"Top video","headline":"9",
                "contentDescriptor":{"kind":"musicVideo","url":"/in/music-video/9"},
                "artwork":{"dictionary":{"url":"https://is2-ssl.mzstatic.com/art/{w}x{h}{c}.{f}"}}}]}
        """)
        assertEquals(listOf("32", null, "7", "9"), page.shelves.flatMap { it.items }.map { it.rank })
        assertEquals(4, page.shelves.first().rows)
        assertEquals(NewLayout.VIDEOS, page.shelves.last().layout)
        assertTrue(page.shelves.last().items.single().image!!.endsWith("480x270bf.webp"))
    }

    @Test fun recommendationsNeverRewriteRanksOrTheSharedCache() {
        val first = NewItem("Indie", url = "a", kind = "playlist")
        val second = first.copy(title = "Bollywood", url = "b")
        val shelf = NewShelf("Picks", NewLayout.COVERS, listOf(first, second))
        val page = NewPage(listOf(shelf, shelf.copy(items = listOf(first.copy(rank = "1"), second.copy(rank = "2")))))
        val hindi = listOf("Hindi")
        for (topic in ExploreTopic.entries.filter { it.grid || it == ExploreTopic.CHARTS }) {
            assertSame(page, page.forListener(topic, hindi))
        }
        val personalized = page.forListener(ExploreTopic.SPATIAL, hindi)
        assertEquals(second, personalized.shelves.first().items.first())
        assertEquals(first, page.shelves.first().items.first())
        assertEquals(page.shelves.last(), personalized.shelves.last())
        assertSame(page, page.forListener(ExploreTopic.VIDEOS, emptyList()))
    }

    @Test fun categoryAndRadioReturnToTheTabThatOpenedThem() {
        var depth = 0
        val navigator = AppNavigator({ depth }, { depth--; true }, { depth = 0 })
        val genres = AppRoute.Explore("Browse by Genre", ExploreTopic.GENRES.url("in"), ExploreTopic.GENRES)
        val category = AppRoute.Explore("Afrobeats", "https://music.apple.com/in/curator/afrobeats/123")
        navigator.push(genres)
        navigator.push(category)
        navigator.push(AppRoute.NewRelease(NewItem("Album", url = "album", kind = "album")))
        assertTrue(navigator.pop())
        assertEquals(category, navigator.visibleRoute())
        assertTrue(navigator.pop())
        assertEquals(genres, navigator.visibleRoute())
        assertTrue(navigator.pop())
        for (tab in listOf(1, 4)) {
            navigator.push(AppRoute.Radio)
            depth++
            assertNull(navigator.visibleRoute())
            assertTrue(navigator.pop())
            assertEquals(AppRoute.Radio, navigator.visibleRoute())
            assertTrue(navigator.pop())
            assertEquals(AppDestination.Tab(tab), navigator.frames(0, tab, null, emptyList()).last().page)
        }
    }
}
