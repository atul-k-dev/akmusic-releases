package com.music.bitchord.ambient

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.widget.Toast
import androidx.media3.common.Player
import com.music.bitchord.R
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.serialization.json.Json

/** Track which service owns audio focus. Each transport controls only its own playback. */
internal object AmbientMusic : Player.Listener {
    private var controller: Player? = null
    val running = MutableStateFlow(false)

    // A live balance for the local queue. Never save it with a scene or change device volume.
    private val level = MutableStateFlow(1f)
    val songLevel = level.asStateFlow()

    fun setSongLevel(value: Float) {
        level.value = value.coerceIn(0f, 1f)
    }

    fun connect(player: Player?) {
        controller?.removeListener(this)
        controller = player
        player?.addListener(this)
        if (player == null) running.value = false else sync(player)
    }

    private fun sync(player: Player) {
        running.value = player.playWhenReady && player.currentMediaItem != null &&
            player.playbackState != Player.STATE_ENDED
    }

    override fun onEvents(player: Player, events: Player.Events) {
        if (events.containsAny(Player.EVENT_PLAY_WHEN_READY_CHANGED,
                Player.EVENT_PLAYBACK_STATE_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION)) sync(player)
    }

    // The music service owns audio focus while any Ambient layers accompany the queue.
    // Follow its interruptions instead of immediately trying to take focus back.
    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        if (!playWhenReady && running.value &&
            (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS ||
                reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY)) {
            AmbientMixer.current?.pause()
        }
    }

    override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
        if (running.value && playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS) {
            AmbientMixer.current?.pause()
        }
    }
}

/** The activity and foreground service share one session, even when the tab leaves composition. */
internal class AmbientMixer private constructor(private val context: Context) {
    private val prefs = context.getSharedPreferences("ambient.v1", Context.MODE_PRIVATE)
    private val library = runCatching {
        Json.decodeFromString<AmbientLibrary>(prefs.getString("library", null).orEmpty())
    }.getOrDefault(AmbientLibrary())

    private val state = MutableStateFlow(Session(library.last))
    val session = state.asStateFlow()
    private val mixes = MutableStateFlow(library.saved)
    val saved = mixes.asStateFlow()
    private val personal = MutableStateFlow(library.copy(last = Mix(), saved = emptyList()))
    val preferences = personal.asStateFlow()
    val sheetVisible = MutableStateFlow(false)
    val resumeAt = mutableMapOf<Sound, Long>()
    private val value get() = state.value
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var write: Job? = null

    private fun persist(immediate: Boolean = false) {
        write?.cancel()
        write = scope.launch {
            if (!immediate) delay(300)
            val snapshot = personal.value.copy(
                last = if (personal.value.rememberRecent) value.mix else Mix(),
                saved = mixes.value,
            )
            withContext(Dispatchers.IO) {
                val json = Json.encodeToString(snapshot)
                ensureActive()
                prefs.edit().putString("library", json).apply()
            }
        }
    }

    fun save(name: String, mix: Mix = value.mix, replacing: SavedMix? = null) {
        val title = name.trim()
        if (title.isBlank() || mix.layers.isEmpty() ||
            mixes.value.any { it != replacing && it.name.equals(title, true) }) return
        mixes.value = listOf(SavedMix(title, mix)) + mixes.value.filterNot { it == replacing }
        persist(immediate = true)
    }

    fun delete(saved: SavedMix) {
        mixes.value -= saved
        persist(immediate = true)
    }

    private fun personalize(transform: AmbientLibrary.() -> AmbientLibrary) {
        personal.value = personal.value.transform()
        persist(immediate = true)
    }

    fun favorite(sound: Sound) = personalize {
        copy(favorites = if (sound in favorites) favorites - sound else favorites + sound)
    }

    fun star(mix: Mix) = personalize {
        copy(starred = if (mix in starred) starred - mix else listOf(mix) + starred)
    }

    fun history(enabled: Boolean) = personalize {
        copy(rememberRecent = enabled, recent = if (enabled) recent else emptyList())
    }

    fun edit(entry: SavedMix) {
        if (entry.mix != value.mix) update(value.select(entry.mix), finishPrevious = true)
    }

    private fun update(next: Session, finishPrevious: Boolean = false) {
        val old = value
        if (next == old) return
        resumeAt.keys.retainAll(next.mix.layers.keys)
        if (next.mix.layers.isEmpty()) AmbientMusic.setSongLevel(1f)
        state.value = next
        // Finish one listening session, without recording intermediate layer selections.
        val finished = old.playing && (finishPrevious || !next.playing)
        if (finished) personal.value = personal.value.record(old.mix)
        if (next.mix != old.mix || finished) persist(immediate = finished || next.mix.layers.isEmpty())
        if (next.playing && !old.playing) {
            try {
                context.startForegroundService(Intent(context, AmbientService::class.java))
            } catch (_: RuntimeException) {
                unavailable()
            }
        }
    }

    fun toggle(sound: Sound) {
        if (!value.mix.canToggle(sound)) {
            Toast.makeText(context, R.string.amb_limit, Toast.LENGTH_SHORT).show()
            return
        }
        update(value.toggle(sound))
    }

    fun play(scene: Scene) {
        // Adjusting levels in the mixer shouldn't turn the scene's pause button into a reset.
        if (value.matches(scene)) togglePlayback()
        else play(scene.mix.copy(master = value.mix.master))
    }

    fun play(mix: Mix) {
        if (mix == value.mix) togglePlayback() else update(value.select(mix, play = true), finishPrevious = true)
    }

    fun togglePlayback() = update(value.select(value.mix, !value.playing))
    fun shuffle(section: AmbientSection, choices: List<Sound>) {
        val next = value.shuffle(section, choices)
        if (next == value) Toast.makeText(context, R.string.amb_limit, Toast.LENGTH_SHORT).show()
        else update(next)
    }
    fun advance(completed: Sound) = update(value.advance(completed))
    fun pause() = update(value.select(value.mix, false))
    fun clear() = update(Session())
    fun mute(sound: Sound) = update(value.copy(mix = value.mix.mute(sound)))
    fun volume(sound: Sound, level: Float) = update(value.copy(mix = value.mix.volume(sound, level)))
    fun master(level: Float) = update(value.copy(mix = value.mix.copy(master = level.coerceIn(0f, 1f))))
    fun timer(minutes: Int?) {
        if (value.playing) update(value.copy(endTime = minutes?.let {
            SystemClock.elapsedRealtime() + it.coerceIn(1, 1440) * 60_000L
        }))
    }

    fun unavailable(sound: Sound? = null) {
        if (sound == null || value.mix.layers.size == 1) pause()
        else if (sound in value.mix.layers) toggle(sound)
        Toast.makeText(context, if (sound == null) R.string.amb_audio_busy else R.string.amb_error, Toast.LENGTH_SHORT).show()
    }

    companion object {
        var current: AmbientMixer? = null
            private set

        fun get(context: Context): AmbientMixer = current ?: AmbientMixer(context.applicationContext)
            .also { current = it }
    }
}
