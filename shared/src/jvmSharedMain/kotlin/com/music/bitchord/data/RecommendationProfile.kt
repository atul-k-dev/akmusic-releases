package com.music.bitchord.data

import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.QueueTier
import com.music.bitchord.data.model.PlaybackSourceType
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.ShelfLayout
import com.music.bitchord.data.model.Song
import com.music.bitchord.playback.QueueBuilder
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs

private const val DAY = 86_400_000L

/** One completed playback interval. Never persist a stream URL, queue or account cookie. */
@Serializable
data class TasteEvent(
    val id: String,
    val artist: String,
    val artistId: String?,
    val at: Long,
    val points: Int,
    val title: String = "",
    val saved: Boolean = false,
) {
    companion object {
        fun listen(song: Song, playedMs: Long, durationMs: Long, forwardSkip: Boolean, at: Long): TasteEvent? {
            if (song.isPodcast || song.videoId.isBlank() || playedMs < 1_000) return null
            val fraction = if (durationMs > 0) playedMs.toDouble() / durationMs else 0.0
            val value = when {
                fraction >= .90 -> 5
                fraction >= .60 -> 3
                forwardSkip && playedMs < 10_000 && fraction < .30 -> -4
                fraction >= .30 || playedMs >= 60_000 -> 1
                else -> return null
            }
            val intentional = song.queueTier != QueueTier.AUTOPLAY && song.radioName == null
            val points = when {
                value < 0 -> value
                !intentional -> (value + 1) / 2
                song.playbackSourceType == PlaybackSourceType.SEARCH -> value + 3
                else -> value
            }
            return TasteEvent(song.videoId, song.artist, song.artistId, at, points, song.title)
        }
    }
}

@Serializable
data class TasteHistory(
    val events: List<TasteEvent> = emptyList(),
    val hidden: Set<String> = emptySet(),
    val disliked: Set<String> = emptySet(),
    val musicLanguages: List<String> = emptyList(),
) {
    fun append(event: TasteEvent): TasteHistory {
        val recent = events.asSequence().filter { event.at - it.at <= 90 * DAY }
            .filterNot { event.saved && it.saved && it.id == event.id }
            .toList().takeLast(1499)
        return copy(events = recent + event)
    }

    fun rate(id: String, rating: LikeStatus) = copy(
        disliked = if (rating == LikeStatus.DISLIKE) disliked + id else disliked - id,
    )
}

/** A snapshot is cheap to reuse for all the shelves in one feed or all radios in one station. */
class RecommendationProfile(
    history: TasteHistory = TasteHistory(),
    ratings: Map<String, LikeStatus> = emptyMap(),
    now: Long = System.currentTimeMillis(),
    private val genres: (String) -> List<String> = { emptyList() },
) {
    private val excluded = history.hidden + history.disliked + ratings.filterValues { it == LikeStatus.DISLIKE }.keys
    private val liked = ratings.filterValues { it == LikeStatus.LIKE }.keys
    private val tracks = mutableMapOf<String, Double>()
    private val artists = mutableMapOf<String, Double>()
    private val session = mutableMapOf<String, Double>()
    private val genreScores = mutableMapOf<String, Double>()
    private val lastPlayed = mutableMapOf<String, Long>()
    private val skipped = mutableSetOf<String>()
    private val representatives = mutableMapOf<String, TasteEvent>()
    private val plays = mutableMapOf<String, Int>()
    private val clock = now

    init {
        val zone = ZoneId.systemDefault()
        val hour = Instant.ofEpochMilli(now).atZone(zone).hour
        val events = history.events.filter { now - it.at in 0..90 * DAY && allows(it.id) }
        for ((index, e) in events.withIndex()) {
            val age = now - e.at
            val key = artistKey(e.artist)
            val localHour = Instant.ofEpochMilli(e.at).atZone(zone).hour
            val sameTime = abs(localHour - hour).let { it <= 2 || it >= 22 }
            val weight = .45 * (1 - age.toDouble() / (90 * DAY)) + (if (age < 7 * DAY) .35 else 0.0)
            val score = e.points * weight * if (sameTime) 1.12 else 1.0
            tracks.add(e.id, score)
            if (key.isNotEmpty()) {
                artists.add(key, score)
                if (index >= events.size - 8 && age < 45 * 60_000 && !e.saved) session.add(key, e.points.toDouble())
            }
            if (!e.saved) {
                lastPlayed[e.id] = e.at
                if (e.points < 0 && age < 7 * DAY) skipped += e.id else skipped -= e.id
                if (e.points > 0) plays[e.id] = (plays[e.id] ?: 0) + 1
            }
            if (e.points > 0) representatives[e.id] = e
        }
        artists.entries.sortedByDescending { it.value }.take(20).forEach { (name, score) ->
            genres(name).forEach { genreScores.add(it, score) }
        }
    }

    private fun MutableMap<String, Double>.add(id: String, value: Double) {
        this[id] = ((this[id] ?: 0.0) + value).coerceIn(-16.0, 32.0)
    }

    private fun artistKey(name: String) = name.substringBefore(',').substringBefore(" & ").trim().lowercase()

    fun allows(id: String) = id !in excluded
    fun heard(id: String) = id in lastPlayed
    fun seedAllowed(id: String) = allows(id) && id !in skipped
    fun favouriteGenres() = genreScores.filterValues { it > 0 }.entries.sortedByDescending { it.value }.take(3).map { it.key }
    fun playCount(id: String) = plays[id] ?: 0

    fun favourites(): List<Song> = representatives.values.asSequence()
        .filter { seedAllowed(it.id) && (tracks[it.id] ?: 0.0) > 0 }
        .sortedByDescending { (tracks[it.id] ?: 0.0) + if (it.id in liked) 10 else 0 }
        .map { Song(it.id, it.title, it.artist, null, artistId = it.artistId) }
        .toList()

    private fun preference(song: Song, queue: Boolean): Double {
        val key = artistKey(song.artist)
        val id = song.videoId
        val artist = (artists[key] ?: 0.0).coerceIn(-10.0, 12.0)
        val context = (session[key] ?: 0.0).coerceIn(-8.0, 8.0)
        val genre = genres(key).maxOfOrNull { genreScores[it] ?: 0.0 } ?: 0.0
        val recent = lastPlayed[id]?.let { clock - it < 4 * 60 * 60_000 } == true
        return (tracks[id] ?: 0.0).coerceIn(-10.0, 9.0) + artist * .65 +
            context * (if (queue) 1.0 else .4) + genre.coerceIn(-8.0, 8.0) * .35 +
            (if (id in liked) 10 else 0) - (if (id in skipped) 24 else 0) - (if (recent) 9 else 0)
    }

    /** Provider order supplies seed similarity. Only compare candidates from the requested context. */
    fun rank(songs: List<Song>, seed: Song? = null, limit: Int = songs.size, explore: Boolean = false): List<Song> {
        val pool = songs.asSequence().filter { allows(it.videoId) }.distinctBy { it.videoId }
            .mapIndexed { i, song ->
                val artist = artistKey(song.artist)
                val score = preference(song, seed != null) + 12.0 / (1 + i * .10)
                Choice(song, artist, score)
            }.sortedByDescending { it.score }.toMutableList()
        val result = mutableListOf<Song>()
        val seenArtists = mutableMapOf<String, Int>()
        var last = seed?.let { artistKey(it.artist) }
        while (result.size < limit && pool.isNotEmpty()) {
            val discoverySlot = explore && result.size % 10 == 5
            val pick = pool.firstOrNull {
                discoverySlot && it.artist != last && it.artist !in artists && !heard(it.song.videoId)
            } ?: pool.firstOrNull {
                it.artist != last && (seenArtists[it.artist] ?: 0) < 2 && it.song.videoId !in skipped
            } ?: pool.firstOrNull { it.artist != last && it.song.videoId !in skipped } ?: pool.first()
            pool.remove(pick)
            result += pick.song
            last = pick.artist
            seenArtists[pick.artist] = (seenArtists[pick.artist] ?: 0) + 1
        }
        return result
    }

    private data class Choice(val song: Song, val artist: String, val score: Double)

    /** A queue edit is safe only inside the generated tail. Never promote a suggestion over a manual entry. */
    fun autoplayTail(seed: Song, tail: List<Song>, rerank: Boolean): List<Song> {
        if (tail.any { it.queueTier != QueueTier.AUTOPLAY }) return tail
        val eligible = tail.filter { allows(it.videoId) }
        if (!rerank || eligible.size < 2) return eligible
        val next = rank(eligible, seed, limit = 1).first()
        return listOf(next) + eligible.filterNot { it === next }
    }

    /** Keep history chronological and leave album, playlist and chart ordering intact. */
    fun home(shelves: List<HomeShelf>, recents: String, dailyTitle: String? = null): List<HomeShelf> {
        val seen = mutableSetOf<String>()
        val pool = mutableListOf<Song>()
        val items = mutableMapOf<String, ShelfItem>()
        val rows = shelves.mapNotNull { shelf ->
            if (shelf.title == recents) return@mapNotNull shelf
            val eligible = shelf.items.filter { it.videoId?.let(::allows) != false }
            if (eligible.isEmpty()) return@mapNotNull null
            if (shelf.layout != ShelfLayout.LIST || eligible.any { it.videoId == null || it.browseId != null || it.isVideo } ||
                shelf.title.contains("chart", true) || shelf.title.contains("listen again", true)
            ) return@mapNotNull shelf.copy(items = eligible)
            val songs = eligible.filter { seen.add(it.videoId!!) }.map {
                items[it.videoId!!] = it
                Song(it.videoId, it.title, it.subtitle, it.thumbnailUrl)
            }
            if (songs.isEmpty()) return@mapNotNull null
            pool += songs
            shelf.copy(items = rank(songs).map { items.getValue(it.videoId) })
        }
        if (dailyTitle == null || pool.size < 16 || (artists.isEmpty() && liked.isEmpty()) ||
            rows.any { it.title.equals(dailyTitle, true) }) return rows
        val picks = rank(pool, limit = minOf(12, pool.size / 2), explore = true).map { items.getValue(it.videoId) }
        val picked = picks.mapTo(hashSetOf()) { it.videoId }
        val remaining = rows.mapNotNull { row ->
            if (row.title == recents) return@mapNotNull row
            val rest = row.items.filterNot { it.videoId in picked && items[it.videoId] === it }
            if (rest.isEmpty()) null else row.copy(items = rest)
        }.toMutableList()
        remaining.add(if (remaining.firstOrNull()?.title == recents) 1 else 0,
            HomeShelf(dailyTitle, picks, layout = ShelfLayout.LIST))
        return remaining
    }

    /** Filter before limiting and keep a short valid station even when the source pool is small. */
    fun station(mix: List<Song>, radio: List<Song>, history: List<Song>, discovery: Boolean,
                exclude: List<String>, seedArtist: String?): List<Song> {
        val previous = history.mapTo(hashSetOf()) { it.videoId } + exclude
        val avoid = seedArtist?.let(QueueBuilder::artistSet).orEmpty()
        fun eligible(song: Song) = allows(song.videoId) && !song.isPodcast && (!discovery ||
            (song.videoId !in previous && !heard(song.videoId) && QueueBuilder.artistSet(song.artist).none { it in avoid }))
        val core = rank(mix.filter(::eligible), limit = 60)
        val extra = rank(radio.filter(::eligible), limit = 60)
        val blended = core.take(30) + extra + core.drop(30)
        return QueueBuilder.extend(emptyList(), rank(blended, explore = true), 60)
    }
}
