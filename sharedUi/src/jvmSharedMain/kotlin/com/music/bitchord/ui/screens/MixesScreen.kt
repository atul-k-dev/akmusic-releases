package com.music.bitchord.ui.screens

import com.music.bitchord.ui.components.coverSource
import com.music.bitchord.ui.components.rememberCoverArtwork

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.music.bitchord.data.model.HEADER_ART_PX
import com.music.bitchord.data.model.CARD_ART_PX
import com.music.bitchord.data.model.KeyedMix
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.ic_logo
import com.music.bitchord.sharedui.resources.mixes_none
import com.music.bitchord.sharedui.resources.mixes_yours
import com.music.bitchord.sharedui.resources.retry
import com.music.bitchord.ui.components.MessageState
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.components.SignInBanner
import com.music.bitchord.ui.components.contextClick
import com.music.bitchord.ui.components.feedSkeleton
import com.music.bitchord.ui.components.longPressMenuClickable
import com.music.bitchord.ui.theme.rememberArtworkPalette
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * YouTube Music's "Mixed for you" cards, laid out the way Apple Music lays out
 * its stations rather than as the web player's one undivided grid.
 *
 * The page is a single flat list of mixes, and it sorts itself into three kinds
 * by name (see [groupMixes]): the handful of named mixes everyone gets, the
 * My Mixes made from this listener's taste, and the mood mixes. Each kind gets
 * the shape that suits how many there are and how personal they are — tiles,
 * a feature carousel, and a shelf per mood.
 */
@Composable
fun MixesScreen(
    /** The large heading, drawn where Explore and Library draw theirs; null for none. */
    title: String?,
    state: UiState<List<KeyedMix>>,
    signedIn: Boolean,
    listState: LazyListState,
    onItemClick: (ShelfItem) -> Unit,
    onRetry: () -> Unit,
    onSignIn: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    /** Holding a card: the playlist menu, as on Home. */
    onItemLongPress: ((ShelfItem) -> Unit)? = null,
) {
    val sections = remember(state) { (state as? UiState.Success)?.data?.let(::groupMixes) }
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + if (title != null) 16.dp else 0.dp,
            bottom = contentPadding.calculateBottomPadding(),
        ),
    ) {
        if (title != null) {
            item(key = "title") { ExplorePageTitle(title) }
        }
        // Every mix here is made from an account's listening; signed out
        // there is nothing to show but the way in.
        if (!signedIn) {
            item(key = "sign-in") { SignInBanner(onSignIn = onSignIn) }
            return@LazyColumn
        }
        when (state) {
            is UiState.Loading -> feedSkeleton()
            is UiState.Error -> item(key = "error") {
                MessageState(state.message, actionLabel = stringResource(Res.string.retry), onAction = onRetry)
            }
            is UiState.Success -> {
                if (sections == null || sections.isEmpty) {
                    item(key = "empty") { MessageState(stringResource(Res.string.mixes_none)) }
                } else {
                    if (sections.stations.isNotEmpty()) {
                        item(key = "stations") {
                            StationGrid(sections.stations, onItemClick, onItemLongPress)
                        }
                    }
                    if (sections.yours.isNotEmpty()) {
                        item(key = "yours") {
                            RadioShelf(
                                featured = true,
                                title = stringResource(Res.string.mixes_yours),
                                items = sections.yours,
                                onItemClick = onItemClick,
                                onItemLongPress = onItemLongPress,
                            )
                        }
                    }
                    sections.moods.forEach { mood ->
                        item(key = "mood:${mood.key}") {
                            RadioShelf(
                                title = mood.name,
                                items = mood.items,
                                onItemClick = onItemClick,
                                onItemLongPress = onItemLongPress,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * The named mixes as square tiles, three across (six on a wide screen), the
 * way Apple Music opens with its stations.
 */
@Composable
private fun StationGrid(
    items: List<ShelfItem>,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: ((ShelfItem) -> Unit)?,
) {
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = exploreEdge)
            .padding(top = exploreSectionGap / 2),
    ) {
        val columns = if (maxWidth >= WIDE_GRID_WIDTH) 6 else 3
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            items.chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(exploreGap)) {
                    row.forEach { item ->
                        StationTile(
                            item = item,
                            onClick = { onItemClick(item) },
                            onLongPress = onItemLongPress?.let { { it(item) } },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    // Keeps a short last row's tiles the same size as the rest.
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** The station mark sits on a wash sampled from the mix. Its caption is
 * outside the image so names never compete with cover lettering. */
@Composable
private fun StationTile(
    item: ShelfItem,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val palette = rememberArtworkPalette(item.thumbnailUrl, dark = true)
    val shape = RoundedCornerShape(14.dp)
    val tint = lerp(palette.accent, palette.wash, .28f)
    val base = lerp(palette.accent, palette.background, .72f)
    Column(modifier.longPressMenuClickable(onClick, onLongPress).contextClick(onLongPress),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(shape)
            .background(Brush.linearGradient(listOf(tint, base)))
            .drawBehind {
                // Soft concentric bands radiate from the original station mark.
                for (i in 0..3) drawCircle(Color.White.copy(.048f), size.minDimension * (.27f + i * .105f))
            }
            .border(.5.dp, Color.White.copy(.18f), shape), contentAlignment = Alignment.Center) {
            Icon(painterResource(Res.drawable.ic_logo), null,
                Modifier.fillMaxWidth(.43f).aspectRatio(1f), tint = Color.White)
        }
        Text(item.title, Modifier.padding(top = 7.dp), color = MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold,
            fontSize = (13 * exploreScale).sp, lineHeight = (17 * exploreScale).sp,
            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun RadioShelf(
    title: String,
    items: List<ShelfItem>,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: ((ShelfItem) -> Unit)?,
    featured: Boolean = false,
) {
    Column {
        ExploreSectionTitle(title)
        ExploreRail { width ->
            items(items, key = { it.browseId ?: it.title }) { item ->
                val modifier = Modifier.width(if (featured) width * 1.65f else width)
                    .longPressMenuClickable({ onItemClick(item) }, onItemLongPress?.let { { it(item) } })
                    .contextClick(onItemLongPress?.let { { it(item) } })
                if (featured) {
                    val palette = rememberArtworkPalette(item.thumbnailUrl, artPx = HEADER_ART_PX)
                    val shape = RoundedCornerShape(14.dp)
                    Column(modifier.clip(shape).background(palette.background)
                        .border(.5.dp, palette.divider, shape)) {
                        MixArtwork(item, featured = true)
                        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 9.dp, top = 10.dp, bottom = 11.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                MixCaption(item, palette.onBackground, featured = true)
                            }
                            Icon(BitChordIcons.ChevronRight, null, Modifier.size(20.dp),
                                tint = palette.onBackground.copy(.6f))
                        }
                    }
                } else {
                    Column(modifier) {
                        MixArtwork(item, featured = false)
                        Spacer(Modifier.height(7.dp))
                        MixCaption(item, MaterialTheme.colorScheme.onBackground, featured = false)
                    }
                }
            }
        }
    }
}

@Composable
private fun MixArtwork(item: ShelfItem, featured: Boolean) {
    val art = rememberCoverArtwork(item.thumbnailUrl)
    val color = MaterialTheme.colorScheme.onBackground
    val shape = RoundedCornerShape(10.dp)
    AsyncImage(
        model = item.thumbnailUrl.artworkAt(if (featured) HEADER_ART_PX else CARD_ART_PX),
        contentDescription = null,
        onSuccess = art::loaded,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxWidth().aspectRatio(1f)
            .then(if (featured) Modifier else Modifier.clip(shape).border(.5.dp, color.copy(.18f), shape))
            .coverSource(item.browseId, art).background(color.copy(.09f)),
    )
}

@Composable
private fun MixCaption(item: ShelfItem, color: Color, featured: Boolean) {
    Text(item.title, style = MaterialTheme.typography.bodyMedium,
        fontSize = ((if (featured) 16 else 14) * exploreScale).sp,
        lineHeight = ((if (featured) 21 else 18) * exploreScale).sp,
        fontWeight = if (featured) FontWeight.Bold else FontWeight.Medium,
        color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    val credit = localizeCardSubtitle(item.subtitle)
    if (credit.isNotBlank()) Text(credit, style = MaterialTheme.typography.bodyMedium,
        fontSize = (13 * exploreScale).sp, lineHeight = (17 * exploreScale).sp,
        color = color.copy(if (featured) .72f else .56f), maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/**
 * One mood's mixes: its Supermix first, then the numbered ones in order.
 *
 * @property key the mood's English name, lower-case — stable across languages.
 * @property name the heading, in the language the mixes are shown in.
 */
internal data class MoodMixes(val key: String, val name: String, val items: List<ShelfItem>)

/** The mixes sorted into the page's three kinds; see [groupMixes]. */
internal class MixSections(
    val stations: List<ShelfItem>,
    val yours: List<ShelfItem>,
    val moods: List<MoodMixes>,
) {
    val isEmpty: Boolean get() = stations.isEmpty() && yours.isEmpty() && moods.isEmpty()
}

/**
 * Sorts the "Mixed for you" cards by name, since the page itself lists them in
 * one undivided run.
 *
 * Sorted by each card's English title, which says what kind of mix it is in
 * every language the app is shown in; the cards keep their own titles to show.
 *
 * - The named mixes ([SIGNATURE_MIXES]) become the tiles, in a fixed order.
 * - A mood's mixes — "Feel Good Supermix", "Feel Good Mix 1", "Feel Good Mix
 *   2" — are gathered under the name in front of them, in the order the page
 *   first names each mood; the heading is worked out from the shown titles
 *   (see [moodHeading]).
 * - Everything else is the listener's own: the My Mixes, which YouTube titles
 *   by what they sound like ("Modern Punjabi Beats") rather than by number.
 */
internal fun groupMixes(mixes: List<KeyedMix>): MixSections {
    val unique = mixes.distinctBy { it.item.browseId ?: it.item.title }
    val stations = mutableListOf<Pair<Int, ShelfItem>>()
    val yours = mutableListOf<ShelfItem>()
    // Keyed by the lower-cased English name; the value keeps the English
    // name as the page first spelled it. A Supermix sorts ahead of the
    // numbered mixes, as number zero.
    val moods = LinkedHashMap<String, Pair<String, MutableList<Pair<Int, ShelfItem>>>>()
    fun addMood(name: String, order: Int, item: ShelfItem) {
        moods.getOrPut(name.lowercase()) { name to mutableListOf() }.second += order to item
    }
    unique.forEach { mix ->
        val key = mix.englishTitle.trim()
        val rank = SIGNATURE_MIXES.indexOf(key.lowercase())
        val supermix = MOOD_SUPERMIX.matchEntire(key)
        val numbered = NUMBERED_MIX.matchEntire(key)
        when {
            rank >= 0 -> stations += rank to mix.item
            supermix != null -> addMood(supermix.groupValues[1], 0, mix.item)
            numbered != null && !numbered.groupValues[1].equals("My", ignoreCase = true) ->
                addMood(numbered.groupValues[1], numbered.groupValues[2].toInt(), mix.item)
            else -> yours += mix.item
        }
    }
    val englishByItem = unique.associate { it.item to it.englishTitle.trim() }
    return MixSections(
        stations = stations.sortedBy { it.first }.map { it.second },
        yours = yours,
        moods = moods.map { (key, entry) ->
            val (englishName, members) = entry
            val sorted = members.sortedBy { it.first }
            MoodMixes(
                key = key,
                name = moodHeading(englishName, sorted, englishByItem),
                items = sorted.map { it.second },
            )
        },
    )
}

/**
 * A mood row's heading, in the language its mixes are shown in.
 *
 * Shown in English, it is the mood's own name ("Feel Good"). In any other
 * language there is no word list to look the mood up in, so it is read off
 * the mixes themselves: what their shown titles have in common up to the
 * number — "Chill-Mix 1" and "Chill-Mix 2" give "Chill-Mix", "Mix Détente 1"
 * and "Mix Détente 2" give "Mix Détente". Wherever the language puts the
 * mood's name, the numbered mixes all carry it and differ only in the number.
 * With one numbered mix, its title loses the number; with none, the
 * Supermix's title is the heading as it stands.
 */
private fun moodHeading(
    englishName: String,
    members: List<Pair<Int, ShelfItem>>,
    englishByItem: Map<ShelfItem, String>,
): String {
    val shownInEnglish = members.all { (_, item) -> item.title.trim() == englishByItem[item] }
    if (shownInEnglish) return englishName
    val numbered = members.filter { it.first > 0 }.map { it.second.title.trim() }
    val heading = when {
        numbered.size >= 2 -> numbered.reduce { acc, title -> acc.commonPrefixWith(title) }
        numbered.size == 1 -> numbered.single()
        else -> members.firstOrNull()?.second?.title?.trim().orEmpty()
    }.trimEnd { !it.isLetter() }
    // Too little left to name anything — titles that differ before the
    // number does. The first mix's own title still says which mood it is.
    return heading.takeIf { it.length >= 2 }
        ?: members.firstOrNull()?.second?.title?.trim()
        ?: englishName
}

/** The named mixes' English titles, lower-case, in the order the tiles show them. */
private val SIGNATURE_MIXES = listOf(
    "my supermix", "discover mix", "new release mix", "replay mix", "archive mix", "liked music",
)

/** "Feel Good Supermix" → "Feel Good". "My Supermix" is a tile, matched before this. */
private val MOOD_SUPERMIX = Regex("""^(.+?)\s+supermix$""", RegexOption.IGNORE_CASE)

/** "Feel Good Mix 2" → "Feel Good", 2. */
private val NUMBERED_MIX = Regex("""^(.+?)\s+mix\s*(\d+)$""", RegexOption.IGNORE_CASE)

private val WIDE_GRID_WIDTH = 600.dp
