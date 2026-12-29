package com.music.bitchord.ambient

import android.os.SystemClock
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AmbientAssetsTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun shippedCreditsMatchThePlayableCatalog() {
        fun manifest(name: String) = context.assets.open("ambient/$name.json").bufferedReader().use {
            val rows = JSONArray(it.readText())
            (0 until rows.length()).map(rows::getJSONObject).associateBy { row -> row.getString("id") }
        }
        val audio = manifest("audio")
        assertEquals(250, audio.size)
        val art = manifest("art")
        val graphics = manifest("graphics")
        assertEquals(Sound.entries.map { it.id }.toSet(), audio.keys)
        for (sound in Sound.entries) {
            val row = audio.getValue(sound.id)
            assertEquals(sound.audioUrl, row.getString("downloadUrl"))
            assertEquals(sound.section.name, row.getString("category"))
            assertEquals(sound.level, row.getDouble("defaultVolume").toFloat(), .001f)
            if (sound.bpm != null) assertEquals(sound.bpm, row.getInt("bpm"))
            if (sound.key != null) assertEquals(sound.key, row.getString("key"))
            val id = row.getString("artwork")
            if (sound.section == AmbientSection.Noise) {
                assertNull(sound.art)
                assertTrue(id in graphics)
            } else {
                assertEquals(id, sound.art)
                assertEquals(AmbientUrls.art(id), art.getValue(id).getString("downloadUrl"))
            }
        }
        for (scene in AmbientCatalog.scenes) {
            for (id in listOf(scene.art, scene.portrait)) {
                assertEquals(AmbientUrls.art(id), art.getValue(id).getString("downloadUrl"))
            }
            scene.motion?.let {
                assertEquals(AmbientUrls.motion(it), art.getValue(it + "_motion").getString("downloadUrl"))
            }
        }
    }

    @Test fun onlineSamplesAdvanceThroughTheSameStreamingPlayerAsTheMixer() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        // One sample per encoding (Opus and Vorbis) plus a long track. Keep device test traffic bounded.
        for (sound in listOf(Sound.Rain, Sound.Paper, Sound.Blue)) {
            lateinit var player: ExoPlayer
            instrumentation.runOnMainSync {
                player = AmbientStreams.player(context)
                player.setMediaItem(MediaItem.fromUri(sound.audioUrl))
                player.prepare()
                player.play()
            }
            try {
                val deadline = SystemClock.elapsedRealtime() + 30_000
                var advanced = false
                while (!advanced && SystemClock.elapsedRealtime() < deadline) {
                    Thread.sleep(100)
                    instrumentation.runOnMainSync {
                        assertNull(sound.id, player.playerError)
                        advanced = player.isPlaying && player.currentPosition >= 250
                    }
                }
                assertTrue(sound.id, advanced)
                instrumentation.runOnMainSync {
                    assertEquals(0f, player.volume, .001f)
                    assertEquals(Player.REPEAT_MODE_ONE, player.repeatMode)
                }
            } finally {
                instrumentation.runOnMainSync { player.release() }
            }
        }
    }
}
