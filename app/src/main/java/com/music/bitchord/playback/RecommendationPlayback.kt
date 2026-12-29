package com.music.bitchord.playback

import com.music.bitchord.data.TasteEvent
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.durationMillis
import com.music.bitchord.data.model.usesDeviceLikes

/** Counts audible time, independent of position, seeks and pauses. One event per transition. */
internal class RecommendationPlayback {
    private var song: Song? = null
    private var owner: String? = null
    private var started: Long? = null
    private var played = 0L
    private var duration = 0L
    private var failed = false

    fun playing(track: Song?, length: Long, listener: String?, now: Long) {
        if (track == null || track.isPodcast || track.usesDeviceLikes()) return
        if (song == null) {
            song = track
            owner = listener
        }
        if (track.videoId != song?.videoId || listener != owner) return
        if (length > 0) duration = length
        if (started == null) started = now
    }

    fun pause(now: Long) {
        started?.let { played += (now - it).coerceAtLeast(0) }
        started = null
    }

    fun error() { failed = true }

    fun finish(listener: String?, now: Long, forwardSkip: Boolean, at: Long): TasteEvent? {
        pause(now)
        val previous = song
        val result = if (previous == null || failed || owner != listener) null else TasteEvent.listen(
            previous, played, duration.takeIf { it > 0 } ?: previous.durationMillis(), forwardSkip, at,
        )
        song = null
        owner = null
        played = 0L
        duration = 0L
        failed = false
        return result
    }
}
