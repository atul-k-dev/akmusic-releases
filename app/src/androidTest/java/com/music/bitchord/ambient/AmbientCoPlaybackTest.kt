package com.music.bitchord.ambient

import android.content.Context
import android.content.ContextWrapper
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.SystemClock
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.FutureTask

@RunWith(AndroidJUnit4::class)
class AmbientCoPlaybackTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    private fun <T> main(block: () -> T): T {
        val task = FutureTask<T> { block() }
        instrumentation.runOnMainSync(task)
        return task.get()
    }

    // Count only AudioTracks in this process. A selected layer can still be buffering.
    private fun awaitPlayers(expected: Int) {
        val until = SystemClock.elapsedRealtime() + 30_000L
        val owner = "u/pid:${Process.myUid()}/${Process.myPid()}"
        var count: Int
        do {
            val output = instrumentation.uiAutomation.executeShellCommand("dumpsys audio")
            count = ParcelFileDescriptor.AutoCloseInputStream(output).bufferedReader().useLines { lines ->
                lines.count { owner in it && "state:started" in it }
            }
            if (count == expected) return
            Thread.sleep(250)
        } while (SystemClock.elapsedRealtime() < until)
        assertEquals("Active Android audio players", expected, count)
    }

    @Test fun songAndSoundtrackCanStartInEitherOrderAndPauseIndependently() {
        // Keep test history and the test song separate from the user's mixes and queue.
        val isolated = object : ContextWrapper(context) {
            override fun getApplicationContext(): Context = this
            override fun getSharedPreferences(name: String, mode: Int) =
                super.getSharedPreferences("test-co-playback", mode)
        }
        val mixer = main {
            check(AmbientMixer.current == null) { "Run this test in a fresh instrumentation process" }
            AmbientMixer.get(isolated)
        }
        val song = main {
            ExoPlayer.Builder(context).setAudioAttributes(AudioAttributes.DEFAULT, true).build().apply {
                volume = 0f
                AmbientMusic.connect(this)
                setMediaItem(MediaItem.fromUri(Sound.Blue.audioUrl))
                prepare()
                play()
            }
        }
        val mix = Mix(mapOf(Sound.ScoreSunset to .55f, Sound.Rain to .3f), master = 0f)
        try {
            awaitPlayers(1)
            main { mixer.play(mix) }
            awaitPlayers(3)
            val position = main { song.currentPosition }
            Thread.sleep(600)
            main {
                assertTrue(song.isPlaying && song.currentPosition > position)
                assertEquals(mix, mixer.session.value.mix)
                song.pause()
            }
            awaitPlayers(2)
            main {
                assertTrue(mixer.session.value.playing)
                song.play()
            }
            awaitPlayers(3)
            Thread.sleep(500) // Allow the audio focus handoff to settle.
            main {
                assertTrue(song.isPlaying)
                assertTrue(mixer.session.value.playing)
                assertEquals(mix, mixer.session.value.mix)
                mixer.pause()
            }
            awaitPlayers(1)
            main {
                assertTrue(song.isPlaying)
                mixer.togglePlayback()
            }
            awaitPlayers(3)
            main {
                assertTrue(song.isPlaying)
                assertEquals(mix, mixer.session.value.mix)
            }
        } finally {
            main {
                mixer.clear()
                AmbientMusic.connect(null)
                song.release()
            }
        }
    }
}
