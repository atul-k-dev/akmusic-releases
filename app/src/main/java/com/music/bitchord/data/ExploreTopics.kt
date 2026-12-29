package com.music.bitchord.data

import com.music.bitchord.data.model.BrowseItem
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Stable destinations even if the storefront omits its footer or sends US chart links. */
enum class ExploreTopic(val title: String, val path: String, val grid: Boolean = false) {
    GENRES("Browse by Genre", "room/6456176470", true),
    CHARTS("Charts", "new/top-charts"),
    DECADES("Decades", "room/6456176471", true),
    WORLDWIDE("Worldwide", "room/6456176473", true),
    MOODS("Moods and Activities", "room/6456176472", true),
    VIDEOS("Music Videos", "grouping/134579"),
    SPATIAL("Spatial Audio", "grouping/188744");

    fun url(market: String) = "https://music.apple.com/$market/$path"
}

internal fun exploreMarket(
    languages: List<String>,
    locale: Locale = Locale.getDefault(),
    zone: String = ZoneId.systemDefault().id,
): String {
    val topics = discoveryTopics(languages, locale, 0, zone)
    return (topics.firstNotNullOfOrNull { markets[it] }
        ?: if (zone == "Asia/Kolkata" || zone == "Asia/Calcutta") "IN"
        else locale.country.takeIf { it.length == 2 } ?: "IN").lowercase(Locale.ROOT)
}

internal data class ExploreExtras(
    val playlists: List<BrowseItem> = emptyList(),
    val videos: List<Song> = emptyList(),
)

// Keep personal recommendations separate from published ranks. Never infer that
// a search result is available in spatial audio.
internal suspend fun exploreExtras(topic: ExploreTopic?, title: String, languages: List<String>): ExploreExtras =
    withContext(Dispatchers.IO) {
        val focus = discoveryTopics(languages, Locale.getDefault(), 0, ZoneId.systemDefault().id).firstOrNull().orEmpty()
        withTimeoutOrNull(9_000) {
            val query = when (topic) {
                ExploreTopic.CHARTS -> "$focus top songs charts"
                null -> "$title music playlists"
                ExploreTopic.VIDEOS -> {
                    val profile = Recommendations.profile()
                    val candidates = YtMusicRepository.search("$focus new music videos", SearchFilter.VIDEOS)
                        .getOrNull().orEmpty().filterIsInstance<SearchResult.Track>().map { it.song }
                        .filter { it.isVideo && !it.isPodcast && profile.seedAllowed(it.videoId) }
                    return@withTimeoutOrNull ExploreExtras(videos = profile.rank(candidates, limit = 12, explore = true))
                }
                else -> return@withTimeoutOrNull ExploreExtras()
            }
            val lists = YtMusicRepository.search(query, SearchFilter.PLAYLISTS).getOrNull().orEmpty()
                .filterIsInstance<SearchResult.Browse>().map { it.item }
                .filter { it.type == BrowseType.PLAYLIST && it.browseId.isNotBlank() && it.title.isNotBlank() }
                .distinctBy { it.browseId }
                .sortedByDescending { item -> languages.any { topicMatches(it, item.title) } }
                .take(12)
            ExploreExtras(playlists = lists)
        } ?: ExploreExtras()
    }

/** Only personalize unranked editorial cards. Keep directories and charts in source order. */
internal fun NewPage.forListener(topic: ExploreTopic?, languages: List<String>): NewPage {
    if (languages.isEmpty() || topic?.grid == true || topic == ExploreTopic.CHARTS) return this
    return copy(shelves = shelves.map { shelf ->
        if (shelf.layout != NewLayout.COVERS || shelf.items.any { it.rank != null }) shelf
        else shelf.copy(items = shelf.items.sortedByDescending { item ->
            languages.any { topicMatches(it, item.title) || topicMatches(it, item.credit) }
        })
    })
}
