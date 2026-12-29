package com.music.bitchord.data

import android.content.Context
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.stats.ArtistFacts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.util.UUID

/** Per-listener, local only. Reads and writes run in order, away from the audio and UI threads. */
object Recommendations {
    private val disk = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val json = Json { ignoreUnknownKeys = true }
    private val current = MutableStateFlow<TasteHistory?>(null)
    val history = current.asStateFlow()
    @Volatile var owner: String? = null
        private set
    private lateinit var app: Context
    private var stored = TasteHistory()

    fun init(context: Context, listener: String?) {
        app = context.applicationContext
        select(listener)
    }

    private fun key(listener: String?) = listener?.let {
        UUID.nameUUIDFromBytes(it.toByteArray()).toString()
    } ?: "guest"

    @Synchronized
    fun select(listener: String?) {
        val id = key(listener)
        if (owner == id) return
        owner = id
        current.value = null
        disk.launch {
            val raw = prefs().getString(id, null)
            stored = raw?.let { runCatching { json.decodeFromString(TasteHistory.serializer(), it) }.getOrNull() }
                ?: TasteHistory()
            publish(id)
        }
    }

    private fun prefs() = app.getSharedPreferences("song_recommendations", Context.MODE_PRIVATE)

    @Synchronized
    private fun publish(id: String) {
        if (id == owner) current.value = stored
    }

    @Synchronized
    private fun edit(id: String?, change: (TasteHistory) -> TasteHistory) {
        if (id == null || id != owner) return
        disk.launch {
            val next = change(stored)
            if (next == stored) return@launch
            stored = next
            publish(id)
            prefs().edit().putString(id, json.encodeToString(TasteHistory.serializer(), next)).apply()
        }
    }

    fun toggleHidden(videoId: String) = edit(owner) {
        it.copy(hidden = if (videoId in it.hidden) it.hidden - videoId else it.hidden + videoId)
    }

    fun setMusicLanguages(listener: String?, languages: List<String>) = edit(listener) {
        it.copy(musicLanguages = languages.distinct())
    }

    fun rate(id: String?, videoId: String, rating: LikeStatus) = edit(id) { it.rate(videoId, rating) }

    fun save(id: String?, songs: List<Song>) = edit(id) { state ->
        val at = System.currentTimeMillis()
        songs.filterNot { it.isPodcast }.fold(state) { result, song ->
            result.append(TasteEvent(song.videoId, song.artist, song.artistId, at, 8, song.title, saved = true))
        }
    }

    fun listen(id: String?, event: TasteEvent) = edit(id) { it.append(event) }

    suspend fun profile(): RecommendationProfile = withContext(Dispatchers.Default) {
        RecommendationProfile(history.filterNotNull().first(), LikeState.overrides.value, genres = ArtistFacts::genresFor)
    }
}
