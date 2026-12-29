package com.music.bitchord.ui.screens

import com.music.bitchord.data.TopPicks
import com.music.bitchord.data.model.KeyedMix
import com.music.bitchord.data.model.ShelfItem
import kotlin.test.Test
import kotlin.test.assertEquals

class RadioMixesTest {
    @Test
    fun homeAndRadioAgreeOnStationOrderAndKeepMoodMixesSeparate() {
        fun item(name: String, id: String, shown: String = name) =
            KeyedMix(ShelfItem(shown, "", null, null, "VL$id"), name)

        val feed = listOf(
            item("Favoris", "LM"),
            item("Replay Mix", "RDTMAK4"),
            item("Chill Supermix", "RDTMAKmood"),
            item("My Supermix", "RDTMAK1", "Mon Supermix"),
            item("New Release Mix", "RDTMAK3"),
            item("Archive Mix", "RDTMAK5"),
            item("Discover Mix", "RDTMAK2"),
        )
        val radio = groupMixes(feed)
        val home = TopPicks.radioPicks(feed)

        assertEquals(6, radio.stations.size)
        assertEquals(home.map { it.title }, radio.stations.map { it.title })
        assertEquals(home.map { it.watch?.playlistId }, radio.stations.map { it.browseId?.removePrefix("VL") })
        assertEquals("Chill", radio.moods.single().name)
    }
}
