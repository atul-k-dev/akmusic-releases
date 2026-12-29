package com.music.bitchord.ui.screens

import com.music.bitchord.sharedui.resources.*
import org.jetbrains.compose.resources.stringResource
import androidx.compose.foundation.Canvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.imageResource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.MoodGenre
import com.music.bitchord.data.model.MoodGenreSection
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.UiState
import com.music.bitchord.ui.components.MessageState
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.components.ShimmerBox
import com.music.bitchord.ui.components.feedSkeleton


// Prefer a live category over a text search when the catalogue supplies one.
internal data class SearchTile(val title: String, val art: Int?, val category: MoodGenre? = null)

private val featured = listOf(
    "Gunna Live", "Hits", "Pop", "AKMUSIC Live", "AKMUSIC Radio", "New Releases",
    "Spatial Audio", "Hip-Hop", "Country", "Charts", "Singer/Songwriter", "R&B",
    "Latin", "Indie", "Rock", "Dance",
)
private val regional = listOf(
    "bhojpuri", "bollywood", "english", "haryanvi", "indipop", "instagramviralsong",
    "kannada", "malayalam", "marathi", "punjabi", "tamil", "telugu",
    "classical", "party", "focus", "acoustic",
)
private val moodArt = listOf(
    "chill", "commute", "energize", "feelgood", "gaming",
    "romance", "sad", "sleep", "workout", "african",
    "arabic", "bengali", "carnaticclassical", "decades", "desihiphop",
    "devotional", "family", "ghazalsufi", "gujarati", "hindustaniclassical",
    "jpop", "jazz", "kpop", "metal", "monsoon",
)
private val extraArt = mapOf(
    "countryamericana" to 8, "danceelectronic" to 15, "folkacoustic" to 31,
    "hindi" to 17, "indianindie" to 18, "indianpop" to 20, "indiealternative" to 13,
    "rbsoul" to 11, "reggaecaribbean" to 21,
)
private fun String.tileKey() = lowercase().filter(Char::isLetterOrDigit)

internal fun searchTiles(sections: List<MoodGenreSection>): List<SearchTile> {
    val remaining = sections.flatMap { it.items }.distinctBy { it.browseId to it.params }.toMutableList()
    val first = featured.mapIndexed { index, title ->
        val match = remaining.firstOrNull { it.title.tileKey() == title.tileKey() }
        if (match != null) remaining.remove(match)
        SearchTile(title, index, match)
    }
    return first + remaining.map { item ->
        val key = item.title.tileKey()
        val art = regional.indexOf(key).takeIf { it >= 0 }?.plus(16)
            ?: moodArt.indexOf(key).takeIf { it >= 0 }?.plus(32)
            ?: extraArt[key]
        SearchTile(item.title, art, item)
    }
}

@Composable
fun SearchBrowseScreen(
    state: UiState<List<MoodGenreSection>>,
    listState: LazyListState,
    onCategoryClick: (MoodGenre) -> Unit,
    onSearch: (String) -> Unit,
    onRadio: () -> Unit,
    onRetry: () -> Unit,
    contentPadding: PaddingValues,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = moodColumns(maxWidth)
        val rows = remember(state, columns) {
            searchTiles((state as? UiState.Success)?.data.orEmpty()).chunked(columns)
        }
        LazyColumn(state = listState, contentPadding = tabPadding(contentPadding), modifier = Modifier.fillMaxSize()) {
            item { TabHeading(stringResource(Res.string.search)) }
            items(rows) { row ->
                Row(Modifier.padding(horizontal = 18.dp).padding(bottom = MOOD_SPACING),
                    horizontalArrangement = Arrangement.spacedBy(MOOD_SPACING)) {
                    for (tile in row) {
                        SearchCard(tile, Modifier.weight(1f)) {
                            when {
                                tile.category != null -> onCategoryClick(tile.category)
                                tile.title == "AKMUSIC Radio" -> onRadio()
                                tile.title == "AKMUSIC Live" -> onSearch("Live performances")
                                else -> onSearch(tile.title)
                            }
                        }
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            when (state) {
                UiState.Loading -> item { ExploreSkeletonRows(columns) }
                is UiState.Error -> item {
                    MessageState(state.message, actionLabel = stringResource(Res.string.retry), onAction = onRetry)
                }
                is UiState.Success -> Unit
            }
        }
    }
}

@Composable
private fun SearchCard(tile: SearchTile, modifier: Modifier, onClick: () -> Unit) {
    val tone = remember(tile.category) { tile.category?.let(::moodTone) }
    val scale = 1f / LocalDensity.current.fontScale.coerceAtMost(1f)
    Box(modifier.aspectRatio(16f / 9f).clip(MOOD_CARD_SHAPE)
        .background(tone?.stripe ?: MaterialTheme.colorScheme.surfaceVariant).clickable(onClick = onClick)) {
        if (tile.art != null) {
            // Sheet rows have slightly different heights. Inset by three pixels
            // so bilinear filtering never picks up a neighbouring tile.
            val source = when {
                tile.art >= 32 -> Res.drawable.search_moods
                tile.art >= 16 -> Res.drawable.search_genres
                else -> Res.drawable.search_tiles
            }
            val sheet = imageResource(source)
            val cols = if (tile.art >= 32) 5 else 4
            val index = if (tile.art >= 32) tile.art - 32 else tile.art % 16
            val row = index / cols
            val edges = when (source) {
                Res.drawable.search_moods -> moodEdges
                Res.drawable.search_genres -> genreEdges
                else -> featuredEdges
            }
            val x = index % cols * sheet.width / cols
            val y = edges[row] * sheet.height / 941
            val bottom = edges[row + 1] * sheet.height / 941
            Canvas(Modifier.matchParentSize()) {
                drawImage(sheet, srcOffset = IntOffset(x + 3, y + 3),
                    srcSize = IntSize(sheet.width / cols - 6, bottom - y - 6),
                    dstSize = IntSize(size.width.toInt(), size.height.toInt()))
            }
        } else {
            AsyncImage(tile.category?.thumbnailUrl, null, Modifier.matchParentSize(),
                contentScale = ContentScale.Crop, alignment = Alignment.TopCenter, colorFilter = tone?.duotone)
        }
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            .45f to Color.Transparent, 1f to Color.Black.copy(if (tile.art == null) .36f else .09f))))
        Text(if (tile.title == "AKMUSIC Radio") "AKMUSIC\nRadio" else tile.title, Modifier.align(Alignment.BottomStart).padding(horizontal = 11.dp, vertical = 10.dp),
            color = Color.White, fontSize = (16 * scale).sp, lineHeight = (18 * scale).sp,
            fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleMedium.copy(shadow = Shadow(Color.Black.copy(.24f), Offset(0f, 1f), 5f)))
    }
}

private val featuredEdges = intArrayOf(0, 235, 471, 706, 941)
private val genreEdges = intArrayOf(0, 245, 483, 730, 941)
private val moodEdges = intArrayOf(0, 195, 390, 585, 781, 941)

/**
 * A solid stripe down the left and the category's cover filling the rest,
 * redrawn as a duotone of the stripe's colour so every card reads as one
 * tinted sleeve rather than a photo pasted onto a swatch.
 *
 * Only the artwork: the caller sizes, clips and makes it clickable, which is
 * how the TV app wraps the same sleeve in its own focus treatment.
 */
@Composable
fun MoodGenreSleeve(
    item: MoodGenre,
    modifier: Modifier = Modifier,
    titleStyle: TextStyle = MaterialTheme.typography.titleMedium,
) {
    val tone = remember(item.stripeColor, item.title) { moodTone(item) }
    Box(modifier = modifier.background(tone.stripe)) {
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .fillMaxWidth(1f - MOOD_STRIPE_FRACTION)
                .background(tone.placeholder),
        ) {
            item.thumbnailUrl?.let { artwork ->
                AsyncImage(
                    model = artwork,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    colorFilter = tone.duotone,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        // Pale stripes (Energize's cream, Feel good's mint) would swallow
        // white type; a soft shade under the title keeps it legible.
        Box(
            Modifier
                .matchParentSize()
                .background(Brush.verticalGradient(0f to Color.Black.copy(alpha = .24f), .62f to Color.Transparent)),
        )
        Text(
            text = item.title,
            style = titleStyle.copy(
                shadow = Shadow(Color.Black.copy(alpha = .35f), offset = Offset(0f, 1f), blurRadius = 6f),
            ),
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(horizontal = 14.dp, vertical = 12.dp),
        )
    }
}

private class MoodTone(val stripe: Color, val placeholder: Color, val duotone: ColorFilter)

private fun moodTone(item: MoodGenre): MoodTone {
    val base = item.stripeColor?.let { Color(it.toInt()) } ?: fallbackMoodColor(item.title)
    // YouTube's palette is already pastel; a touch of black keeps it from
    // glowing against the black page.
    val stripe = lerp(base, Color.Black, .08f)
    val shadow = lerp(base, Color.Black, .68f)
    val highlight = lerp(base, Color.White, .32f)
    return MoodTone(
        stripe = stripe,
        placeholder = lerp(shadow, highlight, .45f),
        duotone = duotone(shadow, highlight),
    )
}

/**
 * Maps each pixel's luminance onto the ramp [shadow] to [highlight]. Offsets
 * are in 0..255, which Compose honours on Skia too (it rescales them).
 */
private fun duotone(shadow: Color, highlight: Color): ColorFilter {
    fun channel(from: Float, to: Float): FloatArray {
        val span = to - from
        return floatArrayOf(span * .299f, span * .587f, span * .114f, 0f, from * 255f)
    }
    return ColorFilter.colorMatrix(
        ColorMatrix(
            channel(shadow.red, highlight.red) +
                channel(shadow.green, highlight.green) +
                channel(shadow.blue, highlight.blue) +
                floatArrayOf(0f, 0f, 0f, 1f, 0f),
        ),
    )
}

/** For a button that came without YouTube's colour: muted, never neon. */
private fun fallbackMoodColor(title: String): Color = when ((title.hashCode() and Int.MAX_VALUE) % 8) {
    0 -> Color(0xFFCC6A55)
    1 -> Color(0xFFC07A92)
    2 -> Color(0xFF9C8AC0)
    3 -> Color(0xFF8090C8)
    4 -> Color(0xFFD0A060)
    5 -> Color(0xFF6A88B0)
    6 -> Color(0xFF7AAED0)
    else -> Color(0xFF86B890)
}

/** Gap between mood cards, in both directions. */
private val MOOD_SPACING = 11.dp

private val MOOD_CARD_SHAPE = RoundedCornerShape(12.dp)

/** Width over height; a two-column phone row lands at about 100dp tall. */
const val MOOD_CARD_ASPECT = 1.72f

/** How much of the card the solid stripe covers before the artwork starts. */
private const val MOOD_STRIPE_FRACTION = .28f

/**
 * The narrowest a mood card is let get before the row drops a column.
 *
 * Pitched so every phone still gets its two (the widest, 448dp, has room for
 * 1.8 of these), while a tablet or a window lays out as many as fit rather
 * than two cards each half a screen wide.
 */
private val MOOD_MIN_CARD_WIDTH = 220.dp

private const val MOOD_MAX_COLUMNS = 6

private fun moodColumns(available: Dp): Int {
    val row = available - PAGE_GUTTER * 2
    return ((row + MOOD_SPACING) / (MOOD_MIN_CARD_WIDTH + MOOD_SPACING)).toInt().coerceIn(2, MOOD_MAX_COLUMNS)
}

@Composable
private fun ExploreSkeletonRows(columns: Int) {
    Column(Modifier.padding(horizontal = PAGE_GUTTER)) {
        repeat(6) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(MOOD_SPACING),
                modifier = Modifier.padding(bottom = MOOD_SPACING),
            ) {
                repeat(columns) {
                    ShimmerBox(Modifier.weight(1f).aspectRatio(16f / 9f), MOOD_CARD_SHAPE)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoodGenrePlaylistsScreen(
    title: String,
    state: UiState<List<HomeShelf>>,
    listState: LazyListState,
    onItemClick: (ShelfItem) -> Unit,
    onRetry: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        state = listState,
        contentPadding = contentPadding,
        modifier = modifier.fillMaxSize(),
    ) {
        item {
            Text(
                text = title,
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = PAGE_GUTTER, vertical = 8.dp),
            )
        }
        when (state) {
            UiState.Loading -> feedSkeleton()
            is UiState.Error -> item {
                MessageState(state.message, actionLabel = stringResource(Res.string.retry), onAction = onRetry)
            }
            is UiState.Success -> items(state.data, key = { it.title }) { shelf ->
                Shelf(shelf = shelf, onItemClick = onItemClick)
            }
        }
    }
}
