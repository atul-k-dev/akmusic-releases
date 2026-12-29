package com.music.bitchord.ui

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.snapshotFlow
import com.music.bitchord.ui.player.awaitScrollIdle
import kotlinx.coroutines.flow.first
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.withoutRepeatsOf

/** A quiet refresh must never replace a page under a reader partway down the list. */
internal suspend fun LazyListState.awaitFeedTop() {
    do {
        snapshotFlow { !canScrollBackward }.first { it }
        awaitScrollIdle(this, 450L)
    } while (canScrollBackward)
}

/** Elapsed time, so a clock change cannot silence refreshes. */
internal class FeedFreshness(private val lifetime: Long) {
    private var updated: Long? = null
    private var attempted: Long? = null

    fun due(now: Long): Boolean =
        (updated?.let { now - it >= lifetime } ?: true) &&
            (attempted?.let { now - it >= 60_000L } ?: true)

    fun start(now: Long) { attempted = now }
    fun success(now: Long) { updated = now }
}

/** Replace the first page in one emission. Keep independently loaded shelves and their
 * positions, but retire old first-page rows which are no longer in the response. */
internal fun refreshedShelves(
    shown: List<HomeShelf>,
    previousCore: Set<String>,
    incoming: List<HomeShelf>,
): List<HomeShelf> {
    val recent = YtMusicRepository.RECENT_TITLE
    val fresh = incoming.filter { it.items.isNotEmpty() && !it.title.equals(recent, true) }
        .distinctBy { it.title.lowercase() }.withoutRepeatsOf(emptyList())
    if (fresh.isEmpty()) return shown
    val byTitle = fresh.associateBy { it.title.lowercase() }
    val kept = shown.filter {
        it.title.equals(recent, true) || (it.title.lowercase() !in previousCore && it.title.lowercase() !in byTitle)
    }
        .withoutRepeatsOf(fresh)
    val available = (fresh + kept).associateBy { it.title.lowercase() }.toMutableMap()
    return shown.mapNotNull { available.remove(it.title.lowercase()) } + available.values
}
