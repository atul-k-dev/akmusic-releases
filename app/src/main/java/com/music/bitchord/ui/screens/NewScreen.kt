package com.music.bitchord.ui.screens

import androidx.compose.material.icons.automirrored.rounded.OpenInNew

import com.music.bitchord.ui.components.IosIconButton

import com.music.bitchord.ui.components.IosTextButton

import com.music.bitchord.ui.components.IosButton

import com.music.bitchord.ui.components.IosDropdownMenuItem

import com.music.bitchord.ui.components.IosDropdownMenu

import com.music.bitchord.ui.components.IosAlertDialog
import com.music.bitchord.ui.components.IosAlertButton

import com.music.bitchord.ui.components.coverSource
import com.music.bitchord.ui.components.TabOptions
import com.music.bitchord.ui.components.ShimmerBox
import com.music.bitchord.ui.components.rememberCoverArtwork
import com.music.bitchord.ui.components.coverHero

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.R
import com.music.bitchord.data.*
import com.music.bitchord.data.model.*
import com.music.bitchord.data.sources.TrackMatcher
import com.music.bitchord.ui.navigation.AppRoute
import com.music.bitchord.ui.navigation.LocalPageMotion
import com.music.bitchord.ui.navigation.awaitPageIdle
import com.music.bitchord.ui.awaitFeedTop
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

private val edge = exploreEdge
private val gap = exploreGap
private val secondary @Composable get() = LocalContentColor.current.copy(alpha = .56f)

internal fun Context.openCatalogLink(url: String) {
    runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }.onFailure {
        Toast.makeText(this, R.string.new_unavailable, Toast.LENGTH_SHORT).show()
    }
}

internal fun NewItem.pageColor(): Color {
    val hsv = FloatArray(3)
    val rgb = color?.takeIf { it.length == 6 }?.toIntOrNull(16) ?: 0x393940
    android.graphics.Color.colorToHSV(rgb or 0xff000000.toInt(), hsv)
    if (hsv[1] < .09f) return Color(0xff242427)
    return Color.hsv(hsv[0], (hsv[1] + .2f).coerceAtMost(.98f), .36f)
}

internal class NewActions(
    val discovery: ExploreDiscovery,
    val radio: (Song) -> Unit,
    val openCollection: (BrowseItem) -> Unit,
    val navigate: (AppRoute) -> Unit,
    val play: (List<Song>, String, String) -> Unit,
    val menu: (Song) -> Unit,
    val add: (List<Song>) -> Unit,
    val signIn: (() -> Unit)?,
) {
    var positions by mutableStateOf<ExplorePositions?>(null)
}

private enum class Action { OPEN, MENU, PLAY, SHUFFLE, ADD }
private typealias Select = (NewItem, Action) -> Unit

private suspend fun match(item: NewItem): Song? {
    val video = item.kind == "musicVideo"
    val candidates = YtMusicRepository.search(item.title + " " + item.credit, if (video) SearchFilter.VIDEOS else SearchFilter.SONGS)
        .getOrNull().orEmpty().filterIsInstance<SearchResult.Track>().map { it.song }
        .filter { !video || it.isVideo }
    return TrackMatcher.best(candidates, TrackMatcher.Target(item.title, item.credit, item.duration, item.album, item.explicit, video))
}

@Composable
internal fun NewScreen(
    listState: LazyListState,
    padding: PaddingValues,
    actions: NewActions,
    route: AppRoute? = null,
    active: Boolean = true,
    onPageColor: (Color) -> Unit = {},
) {
    val context = LocalContext.current
    val motion = LocalPageMotion.current
    val shelf = (route as? AppRoute.NewSection)?.shelf
    val release = (route as? AppRoute.NewRelease)?.item
    val explore = route as? AppRoute.Explore
    val grid = explore?.topic?.grid == true
    val charts = explore?.topic == ExploreTopic.CHARTS
    val url = if (shelf != null) shelf.room else release?.url ?: explore?.url ?: NewCatalog.HOME
    var retry by remember { mutableIntStateOf(0) }
    var failed by remember(url) { mutableStateOf(false) }
    var page by remember(url) { mutableStateOf(url?.let(NewCatalog::cached)) }
    LaunchedEffect(url, retry, active) {
        if (url == null || !active) return@LaunchedEffect
        var force = retry > 0
        if (force) failed = false
        do {
            if (page != null && route == null && !force) listState.awaitFeedTop()
            try {
                val result = NewCatalog.load(url, context.cacheDir, refresh = force) { cached ->
                    withContext(Dispatchers.Main.immediate) { page = cached }
                }
                if (result !== page) {
                    motion.awaitPageIdle()
                    if (page != null && (route == null || explore != null)) listState.awaitFeedTop()
                    page = result
                }
                failed = false
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failed = page == null
            }
            if (route != null) break
            force = false
            // NewCatalog serves memory until the chart cache expires.
            delay(if (failed) 60_000L else 5 * 60_000L)
        } while (isActive)
    }
    val positions = remember(page, route) { if (route == null) page?.explorePositions() else null }
    val languages = if (explore != null) Recommendations.history.collectAsStateWithLifecycle().value?.musicLanguages else null
    val sections = remember(page, explore, languages) {
        if (explore != null) page?.forListener(explore.topic, languages.orEmpty())?.shelves.orEmpty()
        else page?.shelves.orEmpty()
    }
    val tiles = remember(sections, grid) { if (grid && sections.isNotEmpty()) sections.flatMap { it.items } else null }
    var extras by remember(actions, explore, languages) { mutableStateOf(ExploreExtras()) }
    if (explore != null && !grid && explore.topic != ExploreTopic.SPATIAL && languages != null) {
        LaunchedEffect(actions, explore, languages, retry) {
            extras = exploreExtras(explore.topic, explore.title, languages)
        }
    }
    if (route == null) {
        SideEffect { actions.positions = positions }
        val history by Recommendations.history.collectAsStateWithLifecycle()
        val languages = history?.musicLanguages
        LaunchedEffect(actions, Recommendations.owner, languages, active) {
            if (!active || languages == null) return@LaunchedEffect
            while (isActive) {
                if (actions.discovery.hasContentFor(languages)) listState.awaitFeedTop()
                actions.discovery.load(languages)
                delay(60_000L)
            }
        }
    }
    val header = page?.header ?: release
    val background by animateColorAsState(header?.pageColor() ?: MaterialTheme.colorScheme.background, label = "New background")
    LaunchedEffect(background) { if (release != null) onPageColor(background) }
    val songs = remember(page) { page?.shelves.orEmpty().filter { it.layout == NewLayout.SONGS }.flatMap { it.items } }
    // A cached chart may already have a hundred tracks. Only the header
    // participates in the zoom. A scrolled return still needs the full list.
    var showTracks by remember(url) {
        mutableStateOf(release == null || listState.firstVisibleItemIndex > 0 ||
            motion == null || motion.currentState == motion.targetState)
    }
    if (!showTracks) LaunchedEffect(url) {
        motion.awaitPageIdle()
        // Let the settled header reach the display before measuring rows.
        withFrameNanos { }
        showTracks = true
    }
    val scope = rememberCoroutineScope()
    var request by remember { mutableStateOf<Job?>(null) }
    var progress by remember { mutableIntStateOf(0) }
    var total by remember { mutableIntStateOf(0) }
    val matches = remember { mutableMapOf<String, Song>() }
    fun resolve(items: List<NewItem>, action: Action) {
        if (items.isEmpty()) return
        request?.cancel()
        total = items.size
        progress = 0
        request = scope.launch {
            try {
                val permits = Semaphore(4)
                val available = items.map { track ->
                    async {
                        permits.withPermit {
                            val song = matches[track.url] ?: match(track)?.also { matches[track.url] = it }
                            progress++
                            song
                        }
                    }
                }.awaitAll().filterNotNull()
                ensureActive()
                if (available.isEmpty()) {
                    Toast.makeText(context, context.getString(R.string.couldnt_find, items.first().title), Toast.LENGTH_SHORT).show()
                    return@launch
                }
                if (available.size < items.size) {
                    Toast.makeText(context, context.getString(R.string.new_partial, available.size, items.size), Toast.LENGTH_SHORT).show()
                }
                when (action) {
                    Action.MENU -> actions.menu(available.first())
                    Action.ADD -> actions.add(available)
                    else -> actions.play(available, (header?.title ?: shelf?.title ?: explore?.title).orEmpty().newPageLabel().ifBlank { context.getString(R.string.new_music_tab) },
                        header?.url ?: url ?: NewCatalog.HOME)
                }
            } finally {
                if (isActive) total = 0
            }
        }
    }
    val select: Select = { item, action ->
        when {
            action == Action.SHUFFLE -> resolve(songs.shuffled(), action)
            action == Action.ADD && actions.signIn != null -> actions.signIn.invoke()
            action == Action.PLAY || action == Action.ADD -> resolve(songs, action)
            item.kind == "song" || item.kind == "musicVideo" -> resolve(listOf(item), action)
            item.kind == "playlist" || item.kind == "album" -> actions.navigate(AppRoute.NewRelease(item))
            item.kind == "appleCurator" || item.kind == "grouping" ->
                actions.navigate(AppRoute.Explore(item.title.newPageLabel(), item.url))
            item.kind == "room" -> actions.navigate(AppRoute.NewSection(NewShelf(item.title, NewLayout.COVERS, emptyList(), item.url)))
            else -> context.openCatalogLink(item.url)
        }
    }

    val top = when {
        release != null -> 0.dp
        explore != null -> padding.calculateTopPadding() + 16.dp
        shelf == null -> tabPadding(padding).calculateTopPadding()
        shelf.layout == NewLayout.SONGS || shelf.layout == NewLayout.EPISODES -> padding.calculateTopPadding()
        else -> padding.calculateTopPadding() + 18.dp
    }
    CompositionLocalProvider(LocalContentColor provides if (release != null) Color.White else MaterialTheme.colorScheme.onBackground) {
        Box(Modifier.fillMaxSize().background(background)) {
            LazyColumn(state = listState, contentPadding = PaddingValues(top = top, bottom = padding.calculateBottomPadding()),
                modifier = Modifier.fillMaxSize()) {
                if (route == null) item("heading") { TabHeading(stringResource(R.string.new_music_tab)) }
                if (explore != null && !grid) item("heading") { ExplorePageTitle(explore.title) }
                if (grid) {
                    if (tiles != null || !failed) exploreGrid(tiles) { select(it, Action.OPEN) }
                } else if (explore != null && page == null && !failed) {
                    if (charts) item { ShelfPlaceholder(tracks = true) }
                    else item { FeaturePlaceholder() }
                    items(2) { ShelfPlaceholder() }
                } else if (route == null && page == null && !failed) {
                    exploreSkeleton(actions)
                } else if (release != null && header != null) {
                    item("release") { ReleaseHero(header, background, songs.isNotEmpty(), select) }
                    if (showTracks) trackList(songs, select, release = true)
                } else if (shelf != null) {
                    val loaded = if (shelf.items.isEmpty()) page?.shelves?.firstOrNull()
                        else page?.shelves?.firstOrNull { it.layout == shelf.layout }
                    val layout = loaded?.layout ?: shelf.layout
                    val all = loaded?.items?.takeIf { it.isNotEmpty() } ?: shelf.items
                    if (all.isEmpty() && !failed) {
                        item { ShelfPlaceholder() }
                    } else if (layout == NewLayout.SONGS || layout == NewLayout.EPISODES) {
                        trackList(all, select, episodes = layout == NewLayout.EPISODES)
                    } else {
                        items((all.size + 1) / 2) { index ->
                            Row(Modifier.fillMaxWidth().padding(horizontal = edge).padding(bottom = 24.dp),
                                horizontalArrangement = Arrangement.spacedBy(gap)) {
                                for (i in 0..1) Box(Modifier.weight(1f)) {
                                    all.getOrNull(index * 2 + i)?.let { Cover(it, layout, select, it.credit.newPageLabel().isNotBlank()) }
                                }
                            }
                        }
                    }
                } else {
                    val insertAt = (positions?.discovery ?: 1) - 1
                    if (route == null && insertAt == 0 && (page != null || failed)) {
                        item("discovery") { DiscoveryRows(actions) }
                    }
                    sections.forEachIndexed { index, section ->
                        if (route == null && section.layout == NewLayout.LINKS &&
                            section.title.equals("More to Explore", ignoreCase = true)) return@forEachIndexed
                        item("shelf:$index") {
                            Shelf(section, select, first = index == 0, subpage = explore != null, charts = charts) {
                                actions.navigate(AppRoute.NewSection(section))
                            }
                        }
                        if (route == null && index + 1 == insertAt) {
                            item("discovery") { DiscoveryRows(actions) }
                        }
                    }
                    if (route == null) item("more") { MoreToExplore(actions) }
                }
                if (extras.playlists.isNotEmpty() || extras.videos.isNotEmpty()) {
                    item("related") { RelatedShelf(extras, actions, charts) }
                }
                if (page == null && !failed && release != null && showTracks) {
                    items(6) { index -> TrackPlaceholder(index, Modifier.padding(horizontal = 16.dp)) }
                }
                if (failed || (release != null && page != null && songs.isEmpty())) item("retry") {
                    Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(if (failed) R.string.new_unavailable else R.string.new_no_tracks))
                        if (failed) IosTextButton(onClick = { retry++ }) { Text(stringResource(R.string.retry)) }
                        if (url != null) IosTextButton(onClick = { context.openCatalogLink(url) }) {
                            Text(stringResource(R.string.new_open_original))
                        }
                    }
                }
            }
            if (total > 0) Surface(Modifier.align(Alignment.BottomCenter).padding(bottom = padding.calculateBottomPadding()),
                shape = CircleShape, shadowElevation = 6.dp, color = MaterialTheme.colorScheme.surfaceVariant) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.padding(horizontal = 14.dp).size(18.dp), strokeWidth = 2.dp)
                    Text(stringResource(R.string.new_matching, progress, total))
                    IosIconButton(onClick = { request?.cancel(); total = 0 }) { Icon(Icons.Rounded.Close, stringResource(android.R.string.cancel)) }
                }
            }
        }
    }
}

@Composable
internal fun ExploreMenu(actions: NewActions, listState: LazyListState, onSettings: () -> Unit) {
    val history by Recommendations.history.collectAsStateWithLifecycle()
    val languages = history?.musicLanguages.orEmpty()
    val owner = Recommendations.owner
    val feed by actions.discovery.state.collectAsStateWithLifecycle()
    var choosing by remember(owner) { mutableStateOf(false) }
    fun showDiscovery() {
        actions.positions?.let { listState.requestScrollToItem(it.discovery) }
    }
    if (choosing) LanguagePicker(languages, { choosing = false }) { updated ->
        choosing = false
        if (updated != languages) {
            Recommendations.setMusicLanguages(owner, updated)
            showDiscovery()
        }
    }
    TabOptions(stringResource(R.string.discovery_options), onSettings, filtered = languages.isNotEmpty()) { dismiss ->
        IosDropdownMenuItem(
            text = {
                Column {
                    Text(stringResource(R.string.discovery_languages))
                    val choice = when (languages.size) {
                        0 -> stringResource(R.string.discovery_auto)
                        1 -> languages.first()
                        else -> stringResource(R.string.discovery_more, languages.first(), languages.size - 1)
                    }
                    Text(choice, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            leadingIcon = { Icon(SfIcons.Language, null) },
            enabled = history != null,
            onClick = { dismiss(); choosing = true },
        )
        IosDropdownMenuItem(
            text = { Text(stringResource(R.string.shelf_charts)) },
            leadingIcon = { Icon(SfIcons.BarChart, null) },
            onClick = { dismiss(); actions.openTopic(ExploreTopic.CHARTS) },
        )
        if (actions.positions != null) IosDropdownMenuItem(
            text = { Text(stringResource(R.string.more_to_explore)) },
            leadingIcon = { Icon(SfIcons.Apps, null) },
            onClick = {
                dismiss()
                listState.requestScrollToItem((listState.layoutInfo.totalItemsCount - 1).coerceAtLeast(0))
            },
        )
        IosDropdownMenuItem(
            text = { Text(stringResource(R.string.discovery_refresh)) },
            leadingIcon = {
                if (feed.loading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else Icon(SfIcons.Cached, null)
            },
            enabled = history != null && !feed.loading,
            onClick = {
                dismiss()
                actions.discovery.load(languages, refresh = true)
                showDiscovery()
            },
        )
    }
}

@Composable
private fun DiscoveryRows(actions: NewActions) {
    val feed by actions.discovery.state.collectAsStateWithLifecycle()
    val label = stringResource(R.string.discovery_songs)
    Column(Modifier.fillMaxWidth()) {
        if (!feed.loading && feed.empty) {
            Text(stringResource(R.string.nothing_to_explore), Modifier.padding(horizontal = edge).padding(top = 20.dp), color = secondary)
        }
        if (feed.loading || feed.songs.isNotEmpty()) {
            ExploreSectionTitle(label)
            ExploreRail { width ->
                if (feed.songs.isEmpty()) items(2) {
                    TrackColumnPlaceholder(width * 2 + gap)
                }
                items((feed.songs.size + 3) / 4) { column ->
                    Column(Modifier.width(width * 2 + gap)) {
                        for (i in column * 4 until minOf(column * 4 + 4, feed.songs.size)) {
                            val song = feed.songs[i]
                            CompactTrackRow(song.title, song.artist, song.artworkAt(160),
                                onClick = { actions.play(feed.songs.drop(i), label, DISCOVERY_SOURCE) },
                                onLongPress = { actions.menu(song) })
                        }
                    }
                }
            }
        }
        if (feed.loading || feed.playlists.isNotEmpty()) {
            ExploreSectionTitle(stringResource(R.string.discovery_playlists))
            ExploreRail { width ->
                if (feed.playlists.isEmpty()) items(4) { CoverPlaceholder(width, playlist = true) }
                items(feed.playlists, key = { it.browseId }) { item ->
                    Column(Modifier.width(width).clickable { actions.openCollection(item) }) {
                        Art(item.thumbnailUrl.artworkAt(480), Modifier.fillMaxWidth().aspectRatio(1f))
                        Spacer(Modifier.height(7.dp))
                        Label(item.title, 14, 18, weight = FontWeight.Medium, lines = 2, reserve = true)
                    }
                }
            }
        }
        if (feed.loading || feed.stations.isNotEmpty()) {
            ExploreSectionTitle(stringResource(R.string.discovery_stations))
            ExploreRail { width ->
                if (feed.stations.isEmpty()) items(4) { CoverPlaceholder(width, station = true) }
                items(feed.stations, key = { it.videoId }) { song ->
                    Column(Modifier.width(width).clickable(onClickLabel = stringResource(R.string.start_radio)) { actions.radio(song) }) {
                        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(10.dp))) {
                            val art = song.artworkAt(480)
                            // YouTube's 4:3 fallback embeds a 16:9 image with bars above and below.
                            val fallback = art == null || art.substringBefore('?').endsWith("/hqdefault.jpg")
                            Art(art ?: "https://i.ytimg.com/vi/${song.videoId}/hqdefault.jpg",
                                Modifier.matchParentSize().scale(if (fallback) 4f / 3f else 1f))
                            Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                                0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = .42f))))
                            Icon(SfIcons.Radio, null, Modifier.align(Alignment.BottomEnd).padding(9.dp).size(30.dp)
                                .background(Color.Black.copy(alpha = .64f), CircleShape)
                                .border(.5.dp, Color.White.copy(alpha = .36f), CircleShape).padding(6.dp),
                                tint = Color.White)
                        }
                        Spacer(Modifier.height(7.dp))
                        Label(song.title, 14, 18, weight = FontWeight.Medium, reserve = true)
                        Label(song.artist, 13, 17, secondary, reserve = true)
                    }
                }
            }
        }
    }
}

@Composable
private fun RelatedShelf(extras: ExploreExtras, actions: NewActions, charts: Boolean) {
    Column {
        if (extras.videos.isNotEmpty()) {
            val title = stringResource(R.string.explore_video_picks)
            ExploreSectionTitle(title)
            ExploreRail { width ->
                itemsIndexed(extras.videos, key = { _, song -> song.videoId }) { index, song ->
                    Column(Modifier.width(width).clickable { actions.play(extras.videos.drop(index), title, DISCOVERY_SOURCE) }) {
                        Art(song.artworkAt(480), Modifier.fillMaxWidth().aspectRatio(16f / 9f), 7)
                        Spacer(Modifier.height(7.dp))
                        Label(song.title, 14, 18, weight = FontWeight.Medium, reserve = true)
                        Label(song.artist, 13, 17, secondary, reserve = true)
                    }
                }
            }
        }
        if (extras.playlists.isNotEmpty()) {
            ExploreSectionTitle(stringResource(if (charts) R.string.explore_chart_picks else R.string.discovery_playlists),
                top = if (charts) exploreSectionGap / 2 else exploreSectionGap)
            ExploreRail { width ->
                items(extras.playlists, key = { it.browseId }) { item ->
                    Column(Modifier.width(width).clickable { actions.openCollection(item) }) {
                        Art(item.thumbnailUrl.artworkAt(480), Modifier.fillMaxWidth().aspectRatio(1f), 7)
                        Spacer(Modifier.height(7.dp))
                        Label(item.title, 14, 18, weight = FontWeight.Medium, lines = 2, reserve = true)
                    }
                }
            }
        }
    }
}

@Composable
private fun LanguagePicker(initial: List<String>, dismiss: () -> Unit, save: (List<String>) -> Unit) {
    var selected by remember(initial) { mutableStateOf(initial) }
    IosAlertDialog(onDismissRequest = dismiss, title = { Text(stringResource(R.string.discovery_languages)) },
        text = {
            LazyColumn(Modifier.heightIn(max = 400.dp)) {
                item {
                    Row(Modifier.fillMaxWidth().clickable { selected = emptyList() }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected.isEmpty(), onClick = null, modifier = Modifier.padding(12.dp))
                        Column {
                            Text(stringResource(R.string.discovery_auto), fontWeight = FontWeight.Bold)
                            Text(stringResource(R.string.discovery_auto_hint), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                items(musicLanguages.values.toList()) { language ->
                    val checked = language in selected
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable {
                        selected = if (checked) selected - language else selected + language
                    }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked, onCheckedChange = null, modifier = Modifier.padding(12.dp))
                        Text(language)
                    }
                }
            }
        },
        confirmButton = { IosAlertButton(onClick = { save(selected) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { IosAlertButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) } })
}

// Match the initial New catalog. Keys and geometry are shared with the loaded
// rows, so a cached or freshly fetched shelf can replace its own placeholder.
private fun LazyListScope.exploreSkeleton(actions: NewActions) {
    item("shelf:0") { FeaturePlaceholder() }
    item("shelf:1") { ShelfPlaceholder(annual = true) }
    item("discovery") { DiscoveryRows(actions) }
    item("shelf:2") { ShelfPlaceholder(tracks = true) }
    item("shelf:3") { ShelfPlaceholder() }
    item("shelf:4") { ShelfPlaceholder() }
    item("shelf:5") { ShelfPlaceholder(rows = 2) }
}

@Composable
private fun FeaturePlaceholder() {
    Column(Modifier.padding(top = 5.dp)) {
        ExploreRail { width ->
            items(2) {
                Column(Modifier.width(width * 2 + gap)) {
                    PlaceholderLine(.40f, 10, 14)
                    PlaceholderLine(.76f, 17, 21)
                    PlaceholderLine(.54f, 17, 21)
                    Spacer(Modifier.height(12.dp))
                    ShimmerBox(Modifier.fillMaxWidth().aspectRatio(1.5f), RoundedCornerShape(14.dp))
                }
            }
        }
    }
}

@Composable
private fun PlaceholderLine(fraction: Float, size: Int, height: Int) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
        Label("", size, height, reserve = true)
        ShimmerBox(Modifier.fillMaxWidth(fraction).height((size * .78f).dp), RoundedCornerShape(4.dp))
    }
}

@Composable
private fun ShelfPlaceholder(annual: Boolean = false, tracks: Boolean = false, rows: Int = 1) {
    Column(Modifier.fillMaxWidth().padding(top = exploreSectionGap)) {
        Box(Modifier.padding(horizontal = edge).padding(bottom = 12.dp)) {
            PlaceholderLine(if (annual) .68f else .48f, 19, 23)
        }
        ExploreRail { width ->
            items(if (tracks) 2 else 4) {
                if (tracks) TrackColumnPlaceholder(width * 2 + gap, editorial = true)
                else Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                    repeat(rows) { CoverPlaceholder(width, credit = !annual) }
                }
            }
        }
    }
}

@Composable
private fun CoverPlaceholder(width: Dp, playlist: Boolean = false, station: Boolean = false, credit: Boolean = true) {
    Column(Modifier.width(width)) {
        ShimmerBox(Modifier.size(width), RoundedCornerShape(10.dp))
        Spacer(Modifier.height(7.dp))
        if (playlist || station) {
            PlaceholderLine(.82f, 14, 18)
            PlaceholderLine(.53f, if (station) 13 else 14, if (station) 17 else 18)
        } else {
            PlaceholderLine(.78f, 14, 18)
            if (credit) PlaceholderLine(.47f, 13, 17)
        }
    }
}

@Composable
private fun TrackColumnPlaceholder(width: Dp, editorial: Boolean = false) {
    Column(Modifier.width(width)) {
        repeat(4) { index ->
            TrackPlaceholder(index)
            if (editorial && index < 3) Spacer(Modifier.height(.5.dp))
        }
    }
}

@Composable
private fun TrackPlaceholder(index: Int, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        ShimmerBox(Modifier.size(48.dp), RoundedCornerShape(7.dp))
        Spacer(Modifier.width(gap))
        Column(Modifier.weight(1f)) {
            PlaceholderLine(if (index % 2 == 0) .83f else .61f, 14, 20)
            PlaceholderLine(if (index % 2 == 0) .52f else .72f, 12, 18)
        }
        Spacer(Modifier.width(40.dp))
    }
}

@Composable
private fun Shelf(section: NewShelf, select: Select, first: Boolean, subpage: Boolean, charts: Boolean, showAll: () -> Unit) {
    val layout = section.layout
    val feature = layout == NewLayout.FEATURE
    val links = layout == NewLayout.LINKS
    val tracks = layout == NewLayout.SONGS || layout == NewLayout.EPISODES
    // Split the normal inter-section space evenly around chart hairlines.
    val top = when {
        charts || (first && subpage) -> exploreSectionGap / 2
        first -> 5.dp
        else -> exploreSectionGap
    }
    Column(Modifier.fillMaxWidth().padding(top = top)) {
        if (!feature && section.title.isNotBlank()) {
            ExploreSectionTitle(section.title.newPageLabel(), top = 0.dp,
                bottom = if (links) 6.dp else exploreGap, showAll = if (links) null else showAll)
        }
        if (links) {
            section.items.forEachIndexed { index, item ->
                Text(item.title.newPageLabel(), Modifier.clickable { select(item, Action.OPEN) }.fillMaxWidth().padding(horizontal = edge, vertical = 16.dp),
                    fontSize = (15 * exploreScale).sp, lineHeight = (20 * exploreScale).sp)
                if (index < section.items.lastIndex) Hairline(edge)
            }
        } else {
            val columns = remember(section) { section.items.chunked(section.rows) }
            val credits = remember(section) { section.showsCredits() }
            ExploreRail(charts, tracks) { coverWidth ->
                val wide = if (charts) coverWidth * 2 - 20.dp else coverWidth * 2 + gap
                items(columns) { group ->
                    Column(Modifier.width(if (feature || tracks) wide else coverWidth),
                        verticalArrangement = Arrangement.spacedBy(if (tracks) 0.dp else gap)) {
                        group.forEachIndexed { i, item ->
                            when {
                                feature -> Feature(item, select)
                                tracks -> Track(item, select, i < group.lastIndex, layout == NewLayout.EPISODES)
                                else -> Cover(item, layout, select, credits)
                            }
                        }
                    }
                }
            }
        }
        if (charts) {
            Spacer(Modifier.height(exploreSectionGap / 2))
            Hairline(edge)
        }
    }
}

// Keep all the text on square sleeves while the portrait version loads.
private val releaseScale = object : ContentScale {
    override fun computeScaleFactor(srcSize: Size, dstSize: Size) =
        (if (srcSize.width > srcSize.height) ContentScale.Crop else ContentScale.FillWidth)
            .computeScaleFactor(srcSize, dstSize)
}

@Composable
internal fun Modifier.shelfArtworkSurface(shape: Shape): Modifier {
    val ink = LocalContentColor.current
    return background(ink.copy(.09f)).border(.5.dp, ink.copy(.18f), shape)
}

@Composable
internal fun Art(url: String?, modifier: Modifier, radius: Int = 10, source: String? = null) {
    val shape = RoundedCornerShape(radius.dp)
    val coverArt = source?.let { rememberCoverArtwork(url) }
    val cover = modifier.clip(shape)
    val art = if (coverArt == null) cover else cover.coverSource(source, coverArt)
    Box(art.shelfArtworkSurface(shape)) {
        AsyncImage(url, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop, onSuccess = { coverArt?.loaded(it) })
    }
}

@Composable
private fun Feature(item: NewItem, select: Select) {
    Column(Modifier.fillMaxWidth().clickable { select(item, Action.OPEN) }) {
        Label(item.heading, 10, 14, secondary, FontWeight.SemiBold, reserve = true)
        val credit = item.credit.newPageLabel()
        Label(item.title, 17, 21, weight = FontWeight.Medium, lines = if (credit.isEmpty()) 2 else 1, reserve = true)
        if (credit.isNotEmpty()) Label(credit, 17, 21, secondary, reserve = true)
        Spacer(Modifier.height(gap))
        val radius = 14
        Box(Modifier.fillMaxWidth().aspectRatio(1.5f).clip(RoundedCornerShape(radius.dp))) {
            Art(item.image, Modifier.fillMaxSize(), radius, source = item.url)
            if (item.cover != null) Art(item.cover, Modifier.align(Alignment.BottomEnd).padding(12.dp).size(58.dp), 5, source = item.url)
            else if (item.description.isNotEmpty()) {
                Box(Modifier.fillMaxWidth().align(Alignment.BottomCenter)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(.68f))))
                    .padding(start = 12.dp, top = 40.dp, end = 12.dp, bottom = 11.dp)) {
                    Label(item.description, 12, 16, Color.White, lines = 2)
                }
            }
        }
    }
}

// Empty text and fallback fonts can have different intrinsic heights. Round
// once per line, so two one-line labels occupy exactly one two-line slot.
@Composable
private fun Modifier.labelSpace(size: Int, height: Int, lines: Int = 1): Modifier {
    val line = (maxOf(height.toFloat(), size * 1.25f) * exploreScale).sp
    val space = with(LocalDensity.current) { (line.roundToPx() * lines).toDp() }
    return this.height(space).wrapContentHeight(unbounded = true)
}

@Composable
internal fun Label(text: String, size: Int, height: Int, color: Color = LocalContentColor.current,
    weight: FontWeight = FontWeight.Normal, lines: Int = 1, modifier: Modifier = Modifier, reserve: Boolean = false) {
    val label = text.newPageLabel()
    if (!reserve && label.isBlank()) return
    val slot = if (reserve) modifier.labelSpace(size, height, lines) else modifier
    if (label.isBlank()) {
        Spacer(slot)
        return
    }
    Text(label, slot, fontSize = (size * exploreScale).sp, lineHeight = (height * exploreScale).sp,
        fontWeight = weight, color = color, minLines = if (reserve) lines else 1,
        maxLines = lines, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun Cover(item: NewItem, layout: NewLayout, select: Select, reserveCredit: Boolean = true) {
    Column(Modifier.fillMaxWidth().clickable { select(item, Action.OPEN) }) {
        Art(item.cover ?: item.image, Modifier.fillMaxWidth().aspectRatio(if (layout == NewLayout.VIDEOS) 16f/9 else 1f),
            source = item.url)
        Spacer(Modifier.height(7.dp))
        item.rank?.let { Label(it, 17, 21, weight = FontWeight.Bold) }
        Title(item, 14, 18, reserve = true)
        if (reserveCredit) Label(item.credit, 13, 17, secondary, reserve = true)
    }
}

@Composable
private fun Title(item: NewItem, size: Int, height: Int, lines: Int = 1, reserve: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Label(item.title, size, height, weight = FontWeight.Medium, lines = lines, modifier = Modifier.weight(1f, fill = false), reserve = reserve)
        if (item.explicit) Text("E", Modifier.padding(start = 3.dp).background(secondary, RoundedCornerShape(1.dp))
            .padding(horizontal = 2.dp), fontSize = 9.sp, lineHeight = 11.sp, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.background)
    }
}

@Composable
private fun Hairline(start: androidx.compose.ui.unit.Dp) {
    HorizontalDivider(Modifier.padding(start = start), thickness = .5.dp, color = LocalContentColor.current.copy(.22f))
}

private fun LazyListScope.trackList(rows: List<NewItem>, select: Select, episodes: Boolean = false, release: Boolean = false) {
    itemsIndexed(rows) { i, item ->
        Column(Modifier.padding(horizontal = if (release) 16.dp else edge)) {
            Track(item, select, i != rows.lastIndex, episodes, release)
        }
    }
}

@Composable
private fun Track(item: NewItem, select: Select, divider: Boolean, episode: Boolean, release: Boolean = false) {
    val size = if (episode) 102.dp else 48.dp
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val ranked = !item.rank.isNullOrBlank()
    val gutter = if (ranked && !release) 8.dp else gap
    val rankWidth = if (!ranked) 0.dp else if (release) 28.dp else 40.dp
    Row(Modifier.fillMaxWidth().heightIn(min = if (episode) 118.dp else 56.dp)
        .clickable { select(item, Action.OPEN) }, verticalAlignment = Alignment.CenterVertically) {
        Art(item.image, Modifier.size(size), 5)
        Spacer(Modifier.width(gutter))
        if (!item.rank.isNullOrBlank()) {
            Label(item.rank, 15, 18, weight = FontWeight.SemiBold, modifier = Modifier.width(rankWidth))
        }
        Column(Modifier.weight(1f)) {
            if (episode) Label(item.heading, 10, 13, secondary, FontWeight.Bold)
            Title(item, 15, 19, if (episode) 2 else 1)
            Spacer(Modifier.height(1.dp))
            Label(item.credit, if (episode) 13 else 12, if (episode) 17 else 16,
                secondary, lines = if (episode) 2 else 1)
        }
        Box {
            IosIconButton(modifier = Modifier.size(if (release) 32.dp else 44.dp).offset(x = if (release) 8.dp else 0.dp), onClick = {
                if (item.kind == "song" || item.kind == "musicVideo") select(item, Action.MENU) else menu = true
            }) {
                Icon(Icons.Rounded.MoreHoriz, stringResource(R.string.more), Modifier.size(21.dp), tint = secondary)
            }
            if (item.kind != "song") IosDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                IosDropdownMenuItem(leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) },
                    text = { Text(stringResource(R.string.new_open_original)) },
                    onClick = { menu = false; context.openCatalogLink(item.url) })
                IosDropdownMenuItem(leadingIcon = { Icon(SfIcons.Share, null) },
                    text = { Text(stringResource(R.string.share)) },
                    onClick = { menu = false; context.shareCatalogLink(item.title.newPageLabel(), item.url) })
            }
        }
    }
    if (divider) Hairline(size + gutter + rankWidth)
}

internal fun Context.shareCatalogLink(title: String, url: String) {
    val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url)
    startActivity(Intent.createChooser(intent, title))
}

@Composable
private fun ReleaseHero(item: NewItem, color: Color, available: Boolean, select: Select) {
    val subdued = lerp(color, Color.White, .62f)
    var expanded by remember { mutableStateOf(false) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().aspectRatio(.93f).clipToBounds().background(color)) {
            val alignment = if (item.tallHero) Alignment.TopCenter else Alignment.BottomCenter
            val coverArt = rememberCoverArtwork(item.image, alignment, releaseScale)
            Box(Modifier.matchParentSize().coverHero(coverArt)) {
                AsyncImage(item.image, null, Modifier.matchParentSize(), onSuccess = coverArt::loaded,
                    contentScale = releaseScale, alignment = alignment)
                ReleaseMotionArtwork(item)
            }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(.25f),
                .28f to Color.Transparent, .52f to Color.Transparent, 1f to color)))
            Column(Modifier.align(Alignment.BottomCenter).padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(item.title.newPageLabel(), fontWeight = FontWeight.SemiBold, fontSize = (17 * exploreScale).sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center, lineHeight = (21 * exploreScale).sp)
                Label(item.credit, 17, 21)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally)) {
            val buttons = IconButtonDefaults.filledIconButtonColors(containerColor = Color.White.copy(.1f), contentColor = Color.White)
            IosIconButton({ select(item, Action.SHUFFLE) }, Modifier.size(48.dp), enabled = available, colors = buttons) {
                Icon(Icons.Rounded.Shuffle, stringResource(R.string.shuffle), Modifier.size(21.dp))
            }
            IosButton({ select(item, Action.PLAY) }, Modifier.width(160.dp).height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = color), enabled = available) {
                Icon(Icons.Rounded.PlayArrow, null)
                Spacer(Modifier.width(4.dp))
                Label(stringResource(R.string.play), 16, 20, weight = FontWeight.SemiBold)
            }
            IosIconButton({ select(item, Action.ADD) }, Modifier.size(48.dp), enabled = available, colors = buttons) {
                Icon(Icons.Rounded.Add, stringResource(R.string.add_to_playlist))
            }
        }
        val description = remember(item.description) { item.description.newPageLabel() }
        if (description.isNotBlank()) {
            var overflows by remember(item.description) { mutableStateOf(false) }
            Row(Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(horizontal = 16.dp).padding(bottom = 16.dp),
                verticalAlignment = Alignment.Bottom) {
                Text(description, Modifier.weight(1f), color = subdued, fontSize = (13 * exploreScale).sp,
                    lineHeight = (16 * exploreScale).sp, maxLines = if (expanded) Int.MAX_VALUE else 2,
                    onTextLayout = { if (!expanded) overflows = it.hasVisualOverflow }, overflow = TextOverflow.Ellipsis)
                if (overflows && !expanded) Label(stringResource(R.string.more).uppercase(), 11, 15, weight = FontWeight.Bold)
            }
        }
        HorizontalDivider(Modifier.padding(horizontal = 16.dp), thickness = .5.dp, color = Color.White.copy(.2f))
    }
}
