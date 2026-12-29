package com.music.bitchord.ambient

import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class AmbientTest {
    @Test fun streamingLinksAreDistinctPublicHttpsObjectsWithStableNames() {
        val sounds = Sound.entries
        assertEquals(250, sounds.map { it.audioUrl }.toSet().size)
        for (sound in sounds) {
            val url = java.net.URI(sound.audioUrl)
            assertEquals("https", url.scheme)
            assertNull(url.query)
            assertNull(url.userInfo)
            assertTrue(url.path.endsWith("/audio/ambient_${sound.id}.ogg"))
            assertEquals(sound.section == AmbientSection.Noise, sound.art == null)
            sound.art?.let { assertTrue(AmbientUrls.art(it).endsWith("/art/ambient_$it.webp")) }
        }
        val motion = AmbientCatalog.scenes.mapNotNull { it.motion }
        assertEquals(3, motion.map { AmbientUrls.motion(it) }.distinct().size)
    }

    @Test fun everyLayerIsReachableAndPresetsArePlayable() {
        with(AmbientCatalog) {
            val shelves = listOf(weather, beats, soundtracks, instruments, backgrounds, meditation, noise)
            assertEquals(listOf(60, 50, 30, 40, 30, 25, 15), shelves.map { it.size })
            val available = shelves.flatten()
            assertEquals(250, available.distinctBy { it.id }.size)
            assertEquals(Sound.entries.size, available.size)
            assertEquals(Sound.entries.toSet(), available.toSet())
            for (scene in scenes) {
                assertTrue(scene.mix.layers.size > 1)
                assertTrue(scene.mix.layers.keys.count { it.isTrack } <= 1)
                assertTrue(scene.mix.layers.values.all { it > 0f && it <= 1f })
            }
        }
    }

    @Test fun editorialDestinationsCoverEverySceneAndStayStable() {
        with(AmbientCatalog) {
            assertEquals(scenes.size, scenes.distinctBy { it.id }.size)
            assertEquals(scenes.size, scenes.distinctBy { it.mix.layers.keys }.size)
            assertEquals(scenes.toSet(), (featured(9) + escapes + sleep).toSet())
            assertEquals(3, scenes.count { it.motion != null })
            assertEquals("forest", featured(6).first().id)
            assertEquals("curtains", featured(13).first().id)
            assertEquals("tideline", featured(18).first().id)
            assertEquals("cabin", featured(23).first().id)
            assertEquals(featured(9), featured(10))
            assertTrue(beats.any { (it.bpm ?: 0) >= 75 })
            assertTrue(beats.any { (it.bpm ?: 100) < 75 })
        }
    }

    @Test fun lastVersionDecodesWithNewPreferencesAndNoAutoplay() {
        val old = """{"last":{"layers":{"Rain":0.27,"Amber":0.63},"muted":["Rain"]}}"""
        val library = Json.decodeFromString<AmbientLibrary>(old)
        assertTrue(library.favorites.isEmpty())
        assertFalse(Session(library.last).playing)
        assertEquals(.27f, library.last.mute(Sound.Rain).layers[Sound.Rain])
        assertEquals(.63f, library.last.layers[Sound.Amber])
    }

    @Test fun rememberedMixUsesLatestLevelsAndHonorsHistorySwitch() {
        val original = AmbientCatalog.scenes.first().mix
        val changed = original.volume(Sound.Rain, .12f)
        val first = AmbientLibrary().record(original).record(changed)
        assertEquals(listOf(changed), first.recent)
        val off = AmbientLibrary(rememberRecent = false)
        assertEquals(off, off.record(original))
        assertEquals(5, AmbientCatalog.scenes.fold(first) { lib, s -> lib.record(s.mix) }.recent.size)
    }

    @Test fun decoderBudgetStillAllowsBeatSwapsAndRemoval() {
        val mix = AmbientCatalog.weather.take(7).fold(Mix().toggle(Sound.Paper)) { m, s -> m.toggle(s) }
        assertEquals(mix, mix.toggle(Sound.Violin))
        val swap = mix.toggle(Sound.Indigo)
        assertEquals(8, swap.layers.size)
        assertTrue(Sound.Indigo in swap.layers && Sound.Paper !in swap.layers)
        assertEquals(7, swap.toggle(Sound.Rain).layers.size)
    }

    @Test fun multipleInstrumentsAndNatureStayWhenChangingBeat() {
        val initial = Session().toggle(Sound.Rain).toggle(Sound.Blue)
            .toggle(Sound.Guitar).toggle(Sound.Piano)
        val muted = initial.mix.mute(Sound.Blue).mute(Sound.Rain)
        val switched = initial.select(muted).toggle(Sound.Amber)
        assertTrue(switched.playing)
        assertEquals(setOf(Sound.Rain, Sound.Guitar, Sound.Piano, Sound.Amber), switched.mix.layers.keys)
        assertEquals(setOf(Sound.Rain), switched.mix.muted)
    }

    @Test fun volumeChangesAffectOnlyOneChannelAndUnmuteIt() {
        val mix = Mix().toggle(Sound.Rain).toggle(Sound.Birds).mute(Sound.Birds)
        val updated = mix.volume(Sound.Birds, 1.5f).volume(Sound.Fire, .4f)
        assertEquals(1f, updated.layers[Sound.Birds])
        assertEquals(Sound.Rain.level, updated.layers[Sound.Rain])
        assertFalse(Sound.Fire in updated.layers)
        assertTrue(updated.muted.isEmpty())
        assertEquals(setOf(Sound.Birds), mix.muted)
    }

    @Test fun pausingAndRemovingSoundsNeverResumesPlayback() {
        val active = Session().toggle(Sound.Wind).toggle(Sound.Thunder).copy(endTime = 1234L)
        val paused = active.select(active.mix, false)
        assertNull(paused.endTime)
        assertFalse(paused.toggle(Sound.Wind).playing)
        assertTrue(paused.toggle(Sound.Rain).playing)
        val remaining = active.toggle(Sound.Thunder)
        assertEquals(1234L, remaining.endTime)
        val empty = remaining.toggle(Sound.Wind)
        assertEquals(Session(), empty)
        assertFalse(empty.select(empty.mix, true).playing)
    }

    @Test fun pausingAndResumingAmbientKeepsTheSoundtrackAndLayers() {
        val mixed = Session().toggle(Sound.Rain).shuffle(AmbientSection.Soundtracks)
        val paused = mixed.select(mixed.mix, play = false)
        assertFalse(paused.playing)
        assertEquals(AmbientSection.Soundtracks, paused.mix.track?.section)
        assertEquals(setOf(Sound.Rain, paused.mix.track), paused.mix.layers.keys)
        assertEquals(mixed, paused.select(paused.mix, play = true))
    }

    @Test fun shufflePlaysAFullShelfBeforeRepeatingAndKeepsTheMix() {
        for (section in listOf(AmbientSection.Beats, AmbientSection.Soundtracks)) {
            val songs = AmbientCatalog.tracks(section)
            val first = songs.first()
            val initial = Mix().toggle(Sound.Rain).toggle(first).volume(first, .32f)
                .mute(Sound.Rain).mute(first).copy(master = .58f)
            var session = Session(initial, true, 1234L).shuffle(section)
            val played = mutableSetOf<Sound>()
            assertNotEquals(first, session.mix.track)
            repeat(songs.size) {
                val current = requireNotNull(session.shuffledTrack)
                assertTrue(played.add(current))
                assertEquals(current, session.mix.track)
                assertEquals(setOf(current, Sound.Rain), session.mix.muted)
                assertEquals(mapOf(Sound.Rain to Sound.Rain.level, current to .32f), session.mix.layers)
                assertEquals(.58f, session.mix.master)
                assertEquals(1234L, session.endTime)
                session = session.advance(current)
                assertNotEquals(current, session.mix.track)
                assertEquals(session, session.advance(current))
            }
            assertEquals(songs.toSet(), played)
            assertEquals(songs.size, session.shuffle.size)
        }
    }

    @Test fun manualSelectionAndPauseProtectAgainstLateCompletionEvents() {
        val active = Session().shuffle(AmbientSection.Beats)
        val current = active.shuffle.first()
        val paused = active.select(active.mix, play = false)
        assertEquals(paused, paused.advance(current))
        assertEquals(active, paused.select(paused.mix, play = true))
        assertEquals(active.copy(shuffle = emptyList()), active.shuffle(AmbientSection.Beats))
        val layer = AmbientCatalog.meditation.first { !it.isTrack }
        val music = AmbientCatalog.meditation.first { it.isTrack }
        val mixed = active.toggle(layer)
        assertEquals(active.shuffle, mixed.shuffle)
        val switched = mixed.toggle(music)
        assertTrue(switched.shuffle.isEmpty())
        assertEquals(setOf(layer, music), switched.mix.layers.keys)
        assertEquals(switched, switched.advance(current))
    }

    @Test fun filteredShuffleStaysWithinTheSelectionOverRepeatedCycles() {
        val tracks = AmbientCatalog.beats.filter { (it.bpm ?: 0) in 1..74 }
        assertEquals(Session(), Session().shuffle(AmbientSection.Beats, tracks.take(1)))
        var session = Session().shuffle(AmbientSection.Beats, tracks)
        repeat(3) {
            val played = mutableSetOf<Sound>()
            repeat(tracks.size) {
                val current = requireNotNull(session.shuffledTrack)
                assertTrue(played.add(current))
                session = session.advance(current)
                assertNotEquals(current, session.shuffledTrack)
            }
            assertEquals(tracks.toSet(), played)
        }
    }

    @Test fun shuffleRespectsTheEightPlayerLimit() {
        val layers = AmbientCatalog.weather.take(8).fold(Mix()) { m, sound -> m.toggle(sound) }
        val full = Session(layers, true)
        assertEquals(full, full.shuffle(AmbientSection.Beats))
        val swap = full.toggle(Sound.Rain).toggle(Sound.Amber).shuffle(AmbientSection.Soundtracks)
        assertEquals(8, swap.mix.layers.size)
        assertEquals(AmbientSection.Soundtracks, swap.mix.track?.section)
    }

    @Test fun adjustingTheMixDoesNotDisconnectTheSceneControls() {
        val scene = AmbientCatalog.scenes.first()
        val edited = Session(scene.mix.volume(Sound.Rain, .38f).mute(Sound.Fire), playing = true)
        assertTrue(edited.matches(scene))
        assertFalse(edited.toggle(Sound.Thunder).matches(scene))
        assertFalse(edited.matches(AmbientCatalog.scenes.last()))
    }

    @Test fun mixLibrarySurvivesRestoreWithoutAutoplay() {
        val mix = AmbientCatalog.scenes.first().mix.mute(Sound.Fire)
            .volume(Sound.Rain, .28f).copy(master = .54f)
        val library = AmbientLibrary(mix, listOf(SavedMix("Coffee & rain", mix)))
        val restored = Json.decodeFromString<AmbientLibrary>(Json.encodeToString(library))
        assertEquals(library, restored)
        assertFalse(Session(restored.last).playing)
    }
}
