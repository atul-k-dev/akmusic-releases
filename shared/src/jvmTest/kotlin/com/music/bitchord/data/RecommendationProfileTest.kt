package com.music.bitchord.data

import com.music.bitchord.data.model.*
import kotlin.test.*

class RecommendationProfileTest {
    private val now = 1_800_000_000_000L
    private fun song(id: String, artist: String = id) = Song(id, "Title $id", artist, null)
    private fun event(id: String, artist: String, points: Int, age: Long = 0) =
        TasteEvent(id, artist, null, now - age, points, "Title $id")

    @Test fun intentionalAndAutomaticListeningHaveDifferentWeights() {
        val manual = song("one").copy(playbackSourceType = PlaybackSourceType.SEARCH)
        fun weight(song: Song) = TasteEvent.listen(song, 95_000, 100_000, false, now)!!.points
        assertTrue(weight(manual) > weight(manual.copy(queueTier = QueueTier.AUTOPLAY)))
        assertNull(TasteEvent.listen(manual, 5_000, 100_000, false, now))
        assertNull(TasteEvent.listen(manual.copy(isPodcast = true), 95_000, 100_000, false, now))
        assertTrue(TasteEvent.listen(manual, 5_000, 100_000, true, now)!!.points < 0)
    }

    @Test fun repeatsAndSessionTastePromoteRelatedSongsWhileSkipsDemote() {
        val history = TasteHistory(listOf(event("old", "C", 5, 91 * 86_400_000L),
            event("one", "A", 5), event("one", "A", 5), event("skip", "B", -4)))
        val model = RecommendationProfile(history, now = now)
        val ranked = model.rank(listOf(song("skip","B"), song("new","C"), song("next","A")), song("seed"))
        assertEquals(listOf("next","new","skip"), ranked.map { it.videoId })
        assertEquals(2, model.playCount("one"))
        assertFalse(model.heard("old"))
        assertFalse(model.seedAllowed("skip"))
        assertTrue(RecommendationProfile(history.append(event("skip","B",5)), now = now).seedAllowed("skip"))
    }

    @Test fun exclusionsSurviveSparseDiscoveryFallback() {
        val history = TasteHistory(listOf(event("local", "A", 5)), hidden = setOf("hide"), disliked = setOf("bad"))
        val model = RecommendationProfile(history, mapOf("thumb" to LikeStatus.DISLIKE), now)
        val mix = listOf("local","hide","bad","thumb","previous","remote","ok").map { song(it) }
        val result = model.station(mix, listOf(song("other","Seed & Guest")), listOf(song("remote")),
            discovery = true, exclude = listOf("previous"), seedArtist = "Seed")
        assertEquals(listOf("ok"), result.map { it.videoId })
        assertTrue(model.station(mix.dropLast(1), emptyList(), listOf(song("remote")), true, listOf("previous"), null).isEmpty())
        assertFalse(RecommendationProfile(history.rate("bad", LikeStatus.INDIFFERENT)).allows("hide"))
        assertTrue(RecommendationProfile(history.rate("bad", LikeStatus.INDIFFERENT)).allows("bad"))
    }

    @Test fun homeKeepsRecentsAndCatalogOrderAndAvoidsDuplicateRecommendations() {
        fun row(name: String, ids: List<String>) = HomeShelf(name, ids.map { ShelfItem(it, it, null, it, null) },
            layout = ShelfLayout.LIST)
        val recents = row("Recents", listOf("a","b"))
        val chart = row("Chart", listOf("z","y"))
        val rows = listOf(recents, chart, row("Songs", listOf("a","b","c")), row("Mix", listOf("b","d")))
        val profile = RecommendationProfile(TasteHistory(hidden = setOf("a")), mapOf("c" to LikeStatus.LIKE))
        val result = profile.home(rows,"Recents")
        assertEquals(recents, result.first())
        assertEquals(chart, result[1])
        assertEquals(listOf("c","b","d"), result.drop(2).flatMap { it.items }.map { it.videoId })
        assertEquals(3, rows[2].items.size)
    }

    @Test fun personalRowHasUniqueSongsAndKeepsTheRemainingPool() {
        val items = (1..30).map { ShelfItem("Song $it", "Artist $it", null, it.toString(), null) }
        val profile = RecommendationProfile(ratings = mapOf("8" to LikeStatus.LIKE))
        val rows = profile.home(listOf(HomeShelf("Songs", items, layout = ShelfLayout.LIST)), "Recents","For you")
        assertEquals("For you", rows.first().title)
        assertEquals("8", rows.first().items.first().videoId)
        assertEquals(30, rows.flatMap { it.items }.size)
        assertEquals(items.toSet(), rows.flatMap { it.items }.toSet())
    }

    @Test fun liveFeedbackOnlyChangesGeneratedTracks() {
        val model = RecommendationProfile(TasteHistory(listOf(event("skip", "A", -4)), hidden = setOf("bad")), now = now)
        val tail = listOf(song("one","A"), song("two","B"), song("bad")).map { it.copy(queueTier = QueueTier.AUTOPLAY) }
        assertEquals(listOf("two","one"), model.autoplayTail(song("seed"), tail, true).map { it.videoId })
        assertEquals(tail.take(2), model.autoplayTail(song("seed"), tail, false))
        for (tier in listOf(QueueTier.USER_QUEUE, QueueTier.CONTEXT)) {
            val manual = listOf(song("bad").copy(queueTier = tier)) + tail
            assertEquals(manual, model.autoplayTail(song("seed"), manual, true))
        }
    }

    @Test fun stationsSuppressDuplicateRecordingsAndSeparateArtists() {
        val song = song("1", "A")
        val result = RecommendationProfile().station(listOf(song, song.copy(videoId = "video"), song("2","A")),
            listOf(song("3","B")), emptyList(), false, emptyList(), null)
        assertEquals(listOf("A","B","A"), result.map { it.artist })
    }
}
