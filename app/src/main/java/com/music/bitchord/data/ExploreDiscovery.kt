package com.music.bitchord.data

import com.music.bitchord.data.model.*
import com.music.bitchord.data.stats.ArtistFacts
import com.music.bitchord.playback.QueueBuilder
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

internal const val DISCOVERY_SOURCE = "explore-discovery"

internal val musicLanguages = linkedMapOf(
    "hi" to "Hindi", "pa" to "Punjabi", "en" to "English", "ta" to "Tamil",
    "te" to "Telugu", "ml" to "Malayalam", "kn" to "Kannada", "mr" to "Marathi",
    "bn" to "Bengali", "gu" to "Gujarati", "bho" to "Bhojpuri", "ur" to "Urdu",
    "or" to "Odia", "as" to "Assamese", "ne" to "Nepali", "ko" to "Korean",
    "es" to "Spanish", "ar" to "Arabic", "ja" to "Japanese", "pt" to "Portuguese",
    "fr" to "French", "de" to "German", "id" to "Indonesian", "tr" to "Turkish",
)

internal val markets = mapOf(
    "Hindi" to "IN", "Punjabi" to "IN", "Tamil" to "IN", "Telugu" to "IN", "Malayalam" to "IN",
    "Kannada" to "IN", "Marathi" to "IN", "Bengali" to "IN", "Gujarati" to "IN", "Bhojpuri" to "IN",
    "Odia" to "IN", "Assamese" to "IN", "Urdu" to "PK", "Nepali" to "NP", "Korean" to "KR",
    "Japanese" to "JP", "Indonesian" to "ID", "Turkish" to "TR",
)

internal fun topicMatches(topic: String, title: String): Boolean {
    val alias = when (topic) {
        "Hindi" -> "Bollywood"
        "Tamil" -> "Kollywood"
        "Telugu" -> "Tollywood"
        "Korean" -> "K-Pop"
        "Japanese" -> "J-Pop"
        "Spanish" -> "Latin Pop"
        else -> null
    }
    return title.contains(topic, ignoreCase = true) || (alias != null && title.contains(alias, ignoreCase = true))
}

internal fun List<ShelfItem>.playlists() = mapNotNull { item ->
    val id = item.browseId ?: return@mapNotNull null
    if (!id.startsWith("VL") || id == "VLLM" || item.isVideo) return@mapNotNull null
    BrowseItem(id, item.title, item.subtitle, item.thumbnailUrl, BrowseType.PLAYLIST)
}.distinctBy { it.browseId }

private val chartTitle = Regex("""\b(charts?|top (?:100|25)|daily top)\b""", RegexOption.IGNORE_CASE)

internal fun NewPage.firstChartIndex(): Int {
    val named = shelves.indexOfFirst { chartTitle.containsMatchIn(it.title) }
    if (named >= 0) return named
    return shelves.indexOfFirst { shelf ->
        shelf.items.any { it.rank != null || (it.kind == "playlist" && chartTitle.containsMatchIn(it.title)) }
    }
}

// The first list item is the New heading. Discovery takes one extra slot, even
// while its content is loading. The editorial shelves keep their catalog order.
internal data class ExplorePositions(val discovery: Int, val charts: Int?)

private val annualSongs = Regex("""\btop songs of \d{4}\b""", RegexOption.IGNORE_CASE)

internal fun NewPage.explorePositions(): ExplorePositions {
    val annual = shelves.indexOfFirst { annualSongs.containsMatchIn(it.title) }
    val before = if (annual >= 0) annual + 1 else shelves.takeWhile { it.layout == NewLayout.FEATURE }.size
    val chart = firstChartIndex().takeIf { it >= 0 }
    return ExplorePositions(1 + before, chart?.let { it + 1 + if (it >= before) 1 else 0 })
}

private fun <T> List<T>.rotate(offset: Int): List<T> {
    if (isEmpty()) return this
    val split = offset % size
    return drop(split) + take(split)
}

internal fun discoveryTopics(selected: List<String>, locale: Locale, round: Int, zone: String): List<String> {
    val choices = selected.distinct().ifEmpty {
        val language = musicLanguages[locale.language]
        when {
            locale.country == "IN" || zone == "Asia/Kolkata" || zone == "Asia/Calcutta" ->
                listOfNotNull(language?.takeUnless { it == "English" }, "Hindi", "Punjabi").distinct()
            language != null -> listOf(language)
            else -> listOf(locale.getDisplayCountry(Locale.ENGLISH)).filter { it.isNotBlank() }
        }
    }
    return choices.rotate(round * 3).take(3)
}

internal fun <T> interleaveDiscovery(groups: List<List<T>>): List<T> = buildList {
    repeat(groups.maxOfOrNull { it.size } ?: 0) { index ->
        for (group in groups) if (index < group.size) add(group[index])
    }
}

internal data class DiscoveryFeed(
    val songs: List<Song> = emptyList(),
    val playlists: List<BrowseItem> = emptyList(),
    val stations: List<Song> = emptyList(),
    val loading: Boolean = false,
) {
    val empty get() = songs.isEmpty() && playlists.isEmpty() && stations.isEmpty()
}

private val youtubeId = Regex("[a-zA-Z0-9_-]{11}")
private fun Song.usable() = !isPodcast && !isVideo && title.isNotBlank() && youtubeId.matches(videoId)
private fun Song.lead() = artist.substringBefore(',').substringBefore(" & ").trim().lowercase()

internal data class DiscoveryPool(
    val tracks: List<Song>,
    val playlists: List<BrowseItem>,
    val seeds: List<Song>,
    val recent: Set<String>,
    val previous: Set<String>,
) {
    /** Keep usable sources through a transient failure. Rank them again against current feedback. */
    fun retainingMissing(old: DiscoveryPool?): DiscoveryPool {
        if (old == null) return this
        if (tracks.isEmpty() && playlists.isEmpty()) return old
        return copy(
            tracks = tracks.ifEmpty { old.tracks },
            playlists = playlists.ifEmpty { old.playlists },
            seeds = seeds.ifEmpty { old.seeds },
            recent = recent.ifEmpty { old.recent },
        )
    }

    fun rank(profile: RecommendationProfile): DiscoveryFeed {
        val eligible = tracks.filter { it.usable() && profile.seedAllowed(it.videoId) }
            .distinctBy { it.videoId }
        val fresh = eligible.filterNot { profile.heard(it.videoId) || it.videoId in recent }
        val ranked = profile.rank(fresh, explore = true).sortedBy { it.videoId in previous }
        val songs = QueueBuilder.extend(emptyList(), ranked, 16)
        val shown = songs.mapTo(mutableSetOf()) { it.videoId }
        val stations = (seeds + eligible.sortedBy { it.videoId in shown }).asSequence()
            .filter { it.usable() && profile.seedAllowed(it.videoId) }
            .distinctBy { it.videoId }.distinctBy { it.lead() }.take(10).toList()
        return DiscoveryFeed(songs, playlists.distinctBy { it.browseId }.take(12), stations)
    }
}

private data class Selection(val owner: String, val languages: List<String>)

/** Cache only the current listener's candidates. Feedback re-ranks locally without new requests. */
internal class ExploreDiscovery(private val scope: CoroutineScope) {
    private val feed = MutableStateFlow(DiscoveryFeed(loading = true))
    val state = feed.asStateFlow()
    private var selection: Selection? = null
    private var loadedAt = 0L
    private var lastPool: DiscoveryPool? = null
    private var retrySoon = false
    private var fetching = false
    private var round = 0
    private var job: Job? = null

    fun clear() {
        job?.cancel()
        selection = null
        lastPool = null
        fetching = false
        retrySoon = false
        loadedAt = 0
        round = 0
        feed.value = DiscoveryFeed(loading = true)
    }

    fun hasContentFor(languages: List<String>) = selection?.let {
        it.owner == Recommendations.owner && it.languages == languages && !feed.value.empty
    } == true

    fun load(languages: List<String>, refresh: Boolean = false) {
        val key = Selection(Recommendations.owner ?: return, languages)
        val maxAge = if (retrySoon) 60_000L else 30 * 60_000L
        if (key != selection) clear()
        else if (fetching || (!refresh && android.os.SystemClock.elapsedRealtime() - loadedAt < maxAge)) return
        job?.cancel()
        selection = key
        fetching = true
        val silent = !refresh && !feed.value.empty
        val oldPool = lastPool
        val previous = feed.value.songs.mapTo(mutableSetOf()) { it.videoId }
        if (!silent) feed.value = feed.value.copy(loading = true)
        val turn = round++
        job = scope.launch {
            val results = channelFlow {
                val final = fetch(languages, turn, previous) { if (oldPool == null) send(it to true) }
                send(final to false)
            }.flowOn(Dispatchers.IO).map { (pool, pending) ->
                if (pending) return@map pool to true
                // Only a network result advances the clock. Local likes and plays also
                // trigger combine below and used to postpone refresh indefinitely.
                loadedAt = android.os.SystemClock.elapsedRealtime()
                retrySoon = pool.tracks.isEmpty() && pool.playlists.isEmpty()
                fetching = false
                val next = pool.retainingMissing(oldPool)
                lastPool = next
                next to false
            }
            combine(results, Recommendations.history, LikeState.overrides) { (pool, pending), history, ratings ->
                if (history == null || history.musicLanguages != languages) null
                else withContext(Dispatchers.Default) {
                    pool.rank(RecommendationProfile(history, ratings, genres = ArtistFacts::genresFor))
                        .copy(loading = pending)
                }
            }.collect { result ->
                if (result == null || key.owner != Recommendations.owner) return@collect
                feed.value = result
            }
        }
    }

    private suspend fun fetch(
        languages: List<String>, turn: Int, previous: Set<String>,
        preview: suspend (DiscoveryPool) -> Unit,
    ): DiscoveryPool = coroutineScope {
        val permits = Semaphore(3)
        suspend fun <T> request(block: suspend () -> Result<List<T>>): List<T> =
            permits.withPermit { withTimeoutOrNull(9_000) { block().getOrNull() }.orEmpty() }

        val profile = Recommendations.profile()
        val locale = Locale.getDefault()
        val topics = discoveryTopics(languages, locale, turn, ZoneId.systemDefault().id)
        val automatic = languages.isEmpty()
        val country = topics.firstNotNullOfOrNull { markets[it] } ?: locale.country.takeIf { it.length == 2 }
        val categories = async { request { YtMusicRepository.discoveryCategories(country) } }
        val home = async { request { YtMusicRepository.discoveryCards(country) } }
        val mixes = async { if (automatic) request { YtMusicRepository.mixedForYou() } else emptyList() }
        val recent = request { YtMusicRepository.recentHistory() }.filter { it.usable() }
        val seeds = if (automatic) (profile.favourites() + recent)
            .filter { it.usable() && profile.seedAllowed(it.videoId) }
            .distinctBy { it.lead() }.take(16).rotate(turn) else emptyList()
        val base = DiscoveryPool(emptyList(), emptyList(), seeds, recent.mapTo(mutableSetOf()) { it.videoId }, previous)
        val radios = async {
            seeds.take(2).map { seed ->
                async { request { YtMusicRepository.radio(seed.videoId) }.filterNot { it.videoId == seed.videoId }.take(30) }
            }.awaitAll()
        }

        // Prefer YouTube Music's own curated language shelves. A browse can supply
        // many playlists at once without running a search for each artist.
        val directory = categories.await()
        val regional = home.await().playlists()
        val groups = topics.map { topic ->
            async {
                val category = directory.firstOrNull { topicMatches(topic, it.title) }
                val curated = category?.let { request { YtMusicRepository.discoveryCards(country, it) } }
                    .orEmpty().playlists()
                val related = regional.filter { topicMatches(topic, it.title) }
                (curated + related).distinctBy { it.browseId }.ifEmpty {
                    if (automatic) emptyList()
                    else request { YtMusicRepository.search("New $topic songs", SearchFilter.PLAYLISTS) }
                        .filterIsInstance<SearchResult.Browse>().map { it.item }
                        .filter { it.type == BrowseType.PLAYLIST && it.browseId.isNotBlank() }
                }.take(12).rotate(turn)
            }
        }.awaitAll()
        val taste = seeds.take(6).map { it.lead() }.filter { it.isNotBlank() } + profile.favouriteGenres()
        val extras = if (automatic) regional.sortedByDescending { list ->
            taste.any { list.title.contains(it, ignoreCase = true) }
        } else emptyList()
        val lists = (interleaveDiscovery(groups + listOf(mixes.await().playlists())) + extras)
            .distinctBy { it.browseId }
        val samples = lists.take(if (automatic) 2 else 3).map { list ->
            async {
                request { YtMusicRepository.browseSongs(list.browseId).map { it.songs } }
                    .filter { it.usable() }.take(40)
            }
        }
        // Playlists are final here. Wait for all track sources before showing a ranked song
        // or station, so a later response cannot replace a card under the listener's finger.
        if (lists.isNotEmpty()) preview(base.copy(seeds = emptyList(), playlists = lists))
        base.copy(tracks = interleaveDiscovery(radios.await() + samples.awaitAll()), playlists = lists)
    }
}
