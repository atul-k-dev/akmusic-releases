package com.music.bitchord.data

import com.music.bitchord.data.model.ArtistRef
import com.music.bitchord.data.innertube.InnertubeParser
import kotlinx.serialization.json.Json
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.KeyedMix
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.TopPick
import com.music.bitchord.data.model.TopPickKind
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TopPicksTest {

    private fun mix(key: String, id: String?, title: String = key) =
        KeyedMix(ShelfItem(title, "Artists", null, null, id), key)

    @Test
    fun radioPlaylistActionsArePlayableButTrackContextsAreNotMixes() {
        val response = Json.parseToJsonElement("""
            [
              {"musicTwoRowItemRenderer":{"title":{"runs":[{"text":"Replay Mix"}]},
                "navigationEndpoint":{"watchPlaylistEndpoint":{"playlistId":"RDTMAK4"}}}},
              {"musicTwoRowItemRenderer":{"title":{"runs":[{"text":"Song"}]},
                "navigationEndpoint":{"watchEndpoint":{"playlistId":"RDTMAK4","videoId":"track"}}}}
            ]
        """)
        val items = InnertubeParser.parseTwoRowItemsDeep(response)
        assertEquals(listOf("VLRDTMAK4", null), items.map { it.browseId })
        assertEquals("track", items.last().videoId)
    }

    @Test
    fun radioLeadsWithSixInOrderUsingLocalizedTitlesAndPlaylistTargets() {
        val cards = TopPicks.radioPicks(
            listOf(
                mix("Chill Supermix", "VLRDTMAKother"),
                mix("Replay Mix", "VLRDTMAK4"),
                mix(" discover MIX  ", "RDTMAK2", "Découvertes"),
                mix("New Release Mix", "VLRDTMAK3"),
                mix("Archive Mix", "VLRDTMAK5"),
                mix("My Supermix", "VLRDTMAK1"),
                mix("My Supermix", "VLRDTMAKsecond"),
                mix("Mes favoris", "VLLM"),
            ),
        )
        assertEquals(
            listOf("My Supermix", "Découvertes", "New Release Mix", "Replay Mix", "Archive Mix", "Mes favoris"),
            cards.map { it.title },
        )
        assertEquals((1..5).map { "RDTMAK$it" } + "LM", cards.map { it.watch?.playlistId })
        val stored = TopPicks.Stored("listener", "slot", cards)
        assertEquals(stored, TopPicks.decode(TopPicks.encode(stored)))
    }

    @Test
    fun cachedRadioIsOnlyForSignedInUsersAndAnOldStationRowNeedsRebuilding() {
        val guest = TopPicks.Stored(null, "slot", listOf(TopPick(TopPickKind.PERSONAL_STATION)))
        val old = guest.copy(listener = "one", picks = guest.picks + TopPick(TopPickKind.NEW_RELEASE_MIX))
        val current = old.copy(picks = TopPicks.radioPicks(emptyList()) + TopPick(TopPickKind.MOOD))
        assertTrue(guest.matchesLayout(signedIn = false))
        assertTrue(!guest.matchesLayout(signedIn = true))
        assertTrue(!old.matchesLayout(signedIn = true))
        assertTrue(current.matchesLayout(signedIn = true))
        assertTrue(!current.matchesLayout(signedIn = false))
        assertTrue(!current.copy(picks = current.picks.reversed()).matchesLayout(signedIn = true))
    }

    @Test
    fun incompleteRadioUsesHomeThenSameListenerCacheWithoutMistakingMoodMixesForStations() {
        val old = TopPicks.radioPicks(listOf(mix("Replay Mix", "VLRDTMAKcached")))
        val home = HomeShelf("Mixes", listOf(
            mix("My Supermix", "VLRDTMAKhome").item,
            mix("Discover Mix", "VLRDTMAKold").item,
            mix("Archive Mix", "VLunrelated").item,
        ))
        val cards = TopPicks.radioPicks(
            listOf(mix("Discover Mix", "VLRDTMAKfresh"), mix("Archive Mix", null), mix("Workout Supermix", "VLother")),
            listOf(home),
            old,
        )
        assertEquals(listOf("RDTMAKhome", "RDTMAKfresh", null, "RDTMAKcached", null, "LM"),
            cards.map { it.watch?.playlistId })
        assertEquals(TopPickKind.radioMixes, cards.map { it.kind })
        assertEquals("Liked Music", cards.last().title)
    }

    private fun song(title: String, artist: ArtistRef, id: String = "v-$title") = Song(
        videoId = id,
        title = title,
        artist = artist.name,
        thumbnailUrl = null,
        artists = listOf(artist),
    )

    @Test
    fun rankingBlendsHistoryLocalChartAndLearnedAffinity() {
        val ranked = TopPicks.rankArtists(
            history = listOf(
                song("one", ArtistRef("Recent", "UC_recent")),
                song("two", ArtistRef("Older", "UC_older")),
            ),
            local = listOf(ArtistRef("Favourite", "UC_favourite")),
            affinity = mapOf("UC_older" to 100.0),
        )
        val names = ranked.map { it.name }
        // The long memory lifts an artist that only just missed the history.
        assertEquals("Older", names.first())
        assertTrue("Recent" in names)
        assertTrue("Favourite" in names)
    }

    @Test
    fun rankingIgnoresChannelsThatAreNotArtistsAndVariousArtists() {
        val ranked = TopPicks.rankArtists(
            history = listOf(
                song("one", ArtistRef("Various Artists", "UC_various")),
                song("two", ArtistRef("Real", "UC_real")),
                song("three", ArtistRef("No channel", "playlist:123")),
            ),
            local = emptyList(),
        )
        assertEquals(listOf("Real"), ranked.map { it.name })
    }

    @Test
    fun rotationPrefersArtistsTheLastRowDidNotShow() {
        val ranked = (1..6).map { ArtistRef("Artist $it", "UC_$it") }
        val recent = setOf("UC_1", "UC_2", "UC_3")
        val picked = TopPicks.selectArtists(ranked, 3, recent, Random(7))
        assertEquals(3, picked.size)
        assertEquals(3, picked.distinctBy { it.browseId }.size)
        assertTrue(picked.none { it.browseId in recent })
    }

    @Test
    fun rotationFallsBackToFamiliarNamesWhenThereAreTooFewFreshOnes() {
        val ranked = listOf(
            ArtistRef("Fresh", "UC_fresh"),
            ArtistRef("Shown", "UC_shown"),
            ArtistRef("Also shown", "UC_also"),
        )
        val picked = TopPicks.selectArtists(ranked, 3, setOf("UC_shown", "UC_also"), Random(2))
        assertEquals(3, picked.size)
        assertEquals("Fresh", picked.first().name)
        assertEquals(3, picked.distinctBy { it.browseId }.size)
    }

    @Test
    fun affinityDecaysAndLearnsFromHistoryAndPlayCounts() {
        val local = TopPicks.LocalTaste(
            artists = listOf(ArtistRef("Local", "UC_local"), ArtistRef("Small", "UC_small")),
            artistPlays = mapOf("UC_local" to 20, "UC_small" to 1),
        )
        val next = TopPicks.updateAffinity(
            previous = mapOf("UC_old" to 10.0),
            history = listOf(song("played", ArtistRef("Played", "UC_played"))),
            local = local,
        )
        // Yesterday decays but survives a build where the artist isn't heard.
        assertEquals(6.0, next.getValue("UC_old"), 0.001)
        // Today's history and chart both add.
        assertTrue(next.getValue("UC_played") >= 1.0)
        assertTrue(next.getValue("UC_local") > next.getValue("UC_small"))
    }

    @Test
    fun twoBuildsInARowDoNotRepeatArtistsWhileThePoolHasFreshOnes() {
        val ranked = (1..8).map { ArtistRef("Artist $it", "UC_$it") }
        val first = TopPicks.selectArtists(ranked, 3, emptySet(), Random(1))
        val shown = first.mapNotNull { it.browseId }.toSet()
        val second = TopPicks.selectArtists(ranked, 3, shown, Random(1))
        assertTrue(second.none { it.browseId in shown })
    }

    @Test
    fun oneCardPerArtistKeepsTheFirstAndDropsLaterNamesBothCapitalisations() {
        fun pick(kind: TopPickKind, artist: String?) = TopPick(kind = kind, artistName = artist)
        val cards = listOf(
            pick(TopPickKind.ARTIST_AND_SIMILAR, "Adele"),
            pick(TopPickKind.NEW_RELEASE_MIX, null),
            pick(TopPickKind.FEATURED_ARTIST, " adele "),
            pick(TopPickKind.MOOD, null),
            pick(TopPickKind.ARTIST_AND_SIMILAR, "Coldplay"),
        )
        val kept = TopPicks.onePerArtist(cards)
        assertEquals(listOf("Adele", null, null, "Coldplay"), kept.map { it.artistName })
    }

    @Test
    fun theLeadArtistNeverComesBackAsAnotherCard() {
        fun pick(kind: TopPickKind, artist: String?) = TopPick(kind = kind, artistName = artist)
        val kept = TopPicks.onePerArtist(
            cards = listOf(
                pick(TopPickKind.ARTIST_AND_SIMILAR, "Adele"),
                pick(TopPickKind.MOOD, null),
                pick(TopPickKind.ARTIST_AND_SIMILAR, "Coldplay"),
            ),
            preUsed = setOf("adele"),
        )
        assertEquals(listOf(null, "Coldplay"), kept.map { it.artistName })
    }
}
