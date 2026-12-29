package com.music.bitchord.ui.replay

import com.music.bitchord.ui.components.IosTextButton

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.music.bitchord.R
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.data.stats.ArtistFacts
import com.music.bitchord.data.stats.RankedEntry
import com.music.bitchord.data.stats.ReplayPeriod
import com.music.bitchord.data.stats.ReplaySummary
import com.music.bitchord.ui.theme.AccentRed
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val gutter = 20.dp
private val muted @Composable get() = MaterialTheme.colorScheme.onBackground.copy(alpha = .59f)
private val scale @Composable get() = 1f / LocalDensity.current.fontScale.coerceAtMost(1f)
private const val PREVIEW_ROWS = 5

@Composable
fun StatsScreen(
    state: ReplayState,
    onPeriodChange: (ReplayPeriod) -> Unit,
    contentPadding: PaddingValues,
    listState: LazyListState,
    onPlaySong: (Song) -> Unit,
    onOpenArtist: (RankedEntry) -> Unit,
    onOpenAlbum: (RankedEntry) -> Unit,
    onOpenStory: () -> Unit,
) {
    val summary = state.summary
    var allSongs by rememberSaveable(state.period) { mutableStateOf(false) }
    var allArtists by rememberSaveable(state.period) { mutableStateOf(false) }
    var allAlbums by rememberSaveable(state.period) { mutableStateOf(false) }
    var allGenres by rememberSaveable(state.period) { mutableStateOf(false) }
    val songs = remember(summary, allSongs) { summary?.songRows(limit(allSongs)).orEmpty() }
    val artists = remember(summary, allArtists) { summary?.artistRows(limit(allArtists)).orEmpty() }
    val albums = remember(summary, allAlbums) { summary?.albumRows(limit(allAlbums)).orEmpty() }
    val genres = remember(summary, allGenres) { summary?.genreRows(limit(allGenres)).orEmpty() }

    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
        LazyColumn(
            state = listState,
            contentPadding = contentPadding,
            modifier = Modifier.fillMaxSize(),
        ) {
            item("title") {
                Text(stringResource(R.string.stats), Modifier.padding(horizontal = gutter).semantics { heading() },
                    fontSize = (32 * scale).sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-.45f).sp)
                PeriodSelector(state.period, onPeriodChange)
            }
            when {
                summary == null && state.loading -> item {
                    Box(Modifier.fillMaxWidth().height(200.dp), Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(26.dp), color = muted, strokeWidth = 2.dp)
                    }
                }
                summary == null || (summary.isEmpty && summary.totalMs == 0L) -> item {
                    Column(Modifier.fillMaxWidth().padding(horizontal = gutter, vertical = 80.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.BarChart, null, Modifier.size(56.dp), tint = muted)
                        Text(stringResource(R.string.stats_empty), style = MaterialTheme.typography.titleLarge)
                        Text(stringResource(R.string.stats_empty_hint), color = muted, textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 6.dp))
                    }
                }
                else -> {
                    item("summary") { Overview(summary) }
                    ranking(R.string.top_songs, songs, summary.songs.size, { allSongs = !allSongs }) {
                        onPlaySong(summary.songs[it].song)
                    }
                    item("activity") { ListeningActivity(summary) }
                    ranking(R.string.top_artists, artists, summary.artists.size, { allArtists = !allArtists }) {
                        onOpenArtist(summary.artists[it])
                    }
                    ranking(R.string.top_albums, albums, summary.albums.size, { allAlbums = !allAlbums }) {
                        onOpenAlbum(summary.albums[it])
                    }
                    ranking(R.string.top_genres, genres, summary.genres.size, { allGenres = !allGenres })
                    if (genres.isEmpty() && ArtistFacts.genresAvailable) item("pending") {
                        Text(stringResource(R.string.genres_pending), Modifier.padding(horizontal = gutter, vertical = 16.dp),
                            style = MaterialTheme.typography.bodyMedium, color = muted)
                    }
                    if (!summary.isEmpty) item("story") {
                        IosTextButton(onClick = onOpenStory, modifier = Modifier.padding(horizontal = gutter, vertical = 24.dp)
                            .fillMaxWidth().height(48.dp), shape = RoundedCornerShape(13.dp),
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = AccentRed, containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                            Icon(Icons.Rounded.PlayArrow, null)
                            Text(stringResource(R.string.play_your_replay), fontSize = (16 * scale).sp)
                        }
                    }
                }
            }
        }
    }
}

private fun limit(showAll: Boolean) = if (showAll) Int.MAX_VALUE else PREVIEW_ROWS

@Composable
private fun PeriodSelector(selected: ReplayPeriod, onSelect: (ReplayPeriod) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < .5f
    val shape = RoundedCornerShape(9.dp)
    BoxWithConstraints(Modifier.padding(horizontal = gutter, vertical = 16.dp).fillMaxWidth()
        .height(36.dp).background(colors.onBackground.copy(.10f), RoundedCornerShape(12.dp)).padding(3.dp)) {
        val width = maxWidth / ReplayPeriod.entries.size
        val x by animateDpAsState(width * selected.ordinal, label = "Stats period")
        Box(Modifier.offset(x = x).width(width).fillMaxHeight().shadow(2.dp, shape)
            .background(if (dark) Color(0xff59595d) else Color.White, shape))
        Row(Modifier.fillMaxSize().selectableGroup()) {
            for (period in ReplayPeriod.entries) {
                val title = when (period) {
                    ReplayPeriod.THIS_WEEK -> R.string.stats_week
                    ReplayPeriod.THIS_MONTH -> R.string.stats_month
                    ReplayPeriod.THIS_YEAR -> R.string.stats_year
                    ReplayPeriod.ALL_TIME -> R.string.stats_all_time
                }
                Box(Modifier.weight(1f).fillMaxHeight().clip(shape)
                    .selectable(period == selected, role = Role.Tab) { if (period != selected) onSelect(period) },
                    contentAlignment = Alignment.Center) {
                    Text(stringResource(title), fontSize = (13 * scale).sp, maxLines = 1,
                        fontWeight = if (period == selected) FontWeight.Bold else FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun Overview(summary: ReplaySummary) {
    val context = LocalContext.current
    val period = if (summary.period == ReplayPeriod.ALL_TIME && summary.since != null) {
        val date = runCatching { YearMonth.parse(summary.since).format(DateTimeFormatter.ofPattern("MMM yyyy")) }
            .getOrDefault(summary.since)
        stringResource(R.string.stats_since, date)
    } else summary.localizedLabel(context)
    val covers = remember(summary) { summary.songs.mapNotNull { it.song.thumbnailUrl }.distinct().take(3) }
    Column(Modifier.padding(horizontal = gutter)) {
        Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.stats_listening_time), fontWeight = FontWeight.Bold,
                    fontSize = (17 * scale).sp)
                Text(duration(summary.totalMs), color = AccentRed, fontWeight = FontWeight.ExtraBold,
                    fontSize = ((if (summary.minutes >= 60) 34 else 42) * scale).sp, letterSpacing = (-.9f).sp)
                Text(period, fontSize = (14 * scale).sp, color = muted)
            }
            if (covers.isNotEmpty()) Box(Modifier.width(116.dp).height(96.dp), contentAlignment = Alignment.CenterEnd) {
                val shape = RoundedCornerShape(9.dp)
                for (i in covers.indices.reversed()) {
                    val angle = (i - (covers.size - 1) / 2f) * 12
                    AsyncImage(model = covers[i].artworkAt(320), contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.offset(x = ((i - covers.lastIndex) * 13 - 5).dp)
                            .size(82.dp).rotate(angle).shadow(6.dp, shape).clip(shape)
                            .background(MaterialTheme.colorScheme.surfaceVariant).border(.5.dp, Color.White.copy(.16f), shape))
                }
            }
        }
        Rule()
        Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            val metrics = listOf(R.string.stats_plays to summary.totalPlays, R.string.songs to summary.distinctSongs,
                R.string.artists to summary.distinctArtists, R.string.albums to summary.distinctAlbums)
            metrics.forEachIndexed { index, (title, count) ->
                if (index > 0) VerticalDivider(Modifier.height(30.dp), thickness = .5.dp, color = muted.copy(.25f))
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(grouped(count.toLong()), fontSize = (21 * scale).sp, fontWeight = FontWeight.ExtraBold)
                    Text(stringResource(title), fontSize = (13 * scale).sp, color = muted)
                }
            }
        }
        Rule()
    }
}

@Composable
private fun duration(ms: Long): String = when {
    ms in 1..59_999 -> stringResource(R.string.seconds_short, (ms / 1_000).coerceAtLeast(1L))
    ms >= 3_600_000 -> stringResource(R.string.hours_minutes_short, ms / 3_600_000, ms / 60_000 % 60)
    else -> stringResource(R.string.minutes_short, ms / 60_000)
}

@Composable
private fun Rule() {
    HorizontalDivider(thickness = .5.dp, color = MaterialTheme.colorScheme.onBackground.copy(.16f))
}

@Composable
private fun SectionName(title: Int, modifier: Modifier = Modifier) {
    Text(stringResource(title), modifier.semantics { heading() }, fontWeight = FontWeight.ExtraBold,
        fontSize = (22 * scale).sp, letterSpacing = (-.2f).sp)
}

private fun LazyListScope.ranking(
    title: Int, rows: List<ReplayRow>, total: Int, toggle: () -> Unit, onOpen: ((Int) -> Unit)? = null,
) {
    if (rows.isEmpty()) return
    item("heading:$title") {
        Row(Modifier.fillMaxWidth().padding(horizontal = gutter).padding(top = 19.dp).heightIn(min = 42.dp),
            verticalAlignment = Alignment.CenterVertically) {
            SectionName(title, Modifier.weight(1f))
            if (total > PREVIEW_ROWS) {
                Text(stringResource(if (rows.size < total) R.string.show_all else R.string.stats_show_less),
                    color = AccentRed, fontSize = (15 * scale).sp,
                    modifier = Modifier.clickable(onClick = toggle).padding(vertical = 11.dp))
            }
        }
    }
    items(rows, key = { "rank:$title:${it.rank}" }, contentType = { title }) { row ->
        val shape = if (title == R.string.top_artists) CircleShape else RoundedCornerShape(6.dp)
        val context = LocalContext.current
        val action = if (onOpen != null) Modifier.clickable { onOpen(row.rank - 1) } else Modifier
        Row(Modifier.fillMaxWidth().then(action).padding(horizontal = gutter).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(row.rank.toString(), Modifier.widthIn(min = 26.dp).padding(end = 6.dp),
                fontWeight = FontWeight.Bold, fontSize = (15 * scale).sp, color = muted)
            if (title != R.string.top_genres) {
                Box(Modifier.size(48.dp).clip(shape).background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center) {
                    if (row.artworkUrl == null) Icon(Icons.Rounded.MusicNote, null, tint = muted)
                    else AsyncImage(row.artworkUrl.artworkAt(ROW_ART_PX), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
                Spacer(Modifier.width(11.dp))
            }
            Column(Modifier.weight(1f).padding(end = 10.dp)) {
                Text(row.title, fontWeight = FontWeight.SemiBold, fontSize = (16 * scale).sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                row.subtitle?.let { Text(it, color = muted, fontSize = (14 * scale).sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(duration(row.ms), fontSize = (14 * scale).sp, fontWeight = FontWeight.SemiBold)
                Text(context.replayCount(row.plays, R.plurals.replay_play_count), fontSize = (12 * scale).sp, color = muted)
            }
        }
        if (row.rank < rows.size) Box(Modifier.padding(start = if (onOpen == null) 46.dp else 105.dp, end = gutter)) { Rule() }
    }
}

@Composable
private fun ListeningActivity(summary: ReplaySummary) {
    val context = LocalContext.current
    val locale = context.resources.configuration.locales[0]
    // Hours are stored by month. A week can cross months, so use the exact
    // per-day values there instead of attributing whole months to that week.
    val weekly = summary.period == ReplayPeriod.THIS_WEEK
    val values = remember(summary) {
        if (weekly) weekListening(summary.dailyMs, LocalDate.now()) else summary.hourOfDay
    }
    val labels = if (weekly) {
        val monday = LocalDate.now().with(java.time.DayOfWeek.MONDAY)
        List(7) { monday.plusDays(it.toLong()).format(DateTimeFormatter.ofPattern("EEE", locale)) }
    } else List(24) { formatHour(context, it) }
    val peak = values.maxOrNull() ?: 0L
    var selection by rememberSaveable(summary.period) { mutableIntStateOf(-1) }
    Column(Modifier.fillMaxWidth().padding(horizontal = gutter).padding(top = 26.dp)) {
        SectionName(R.string.stats_activity)
        if (peak > 0) {
            val selected = if (selection in values.indices) selection else values.indexOf(peak)
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(if (weekly) R.string.stats_daily else R.string.stats_hourly), Modifier.weight(1f), color = muted)
                Text(labels[selected] + " · " + duration(values[selected]), fontWeight = FontWeight.Bold)
            }
            Row(Modifier.fillMaxWidth().height(105.dp).padding(top = 13.dp).selectableGroup()) {
                values.forEachIndexed { i, value ->
                    val fraction by animateFloatAsState(value.toFloat() / peak, label = "Listening bar")
                    val label = labels[i] + ", " + duration(value)
                    Box(Modifier.weight(1f).fillMaxHeight()
                        .semantics { contentDescription = label }.selectable(i == selected) { selection = i }
                        .padding(horizontal = if (weekly) 6.dp else 2.dp), contentAlignment = Alignment.BottomCenter) {
                        Box(Modifier.fillMaxWidth().fillMaxHeight(fraction.coerceIn(.025f, 1f))
                            .background(when {
                                value == 0L -> muted.copy(.32f)
                                i == selected -> AccentRed
                                else -> AccentRed.copy(.5f)
                            }, RoundedCornerShape(3.dp)))
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween) {
                if (weekly) {
                    labels.forEach {
                        Text(it, Modifier.weight(1f), fontSize = (11 * scale).sp, color = muted, textAlign = TextAlign.Center)
                    }
                } else {
                    for (hour in listOf(0, 6, 12, 18, 23)) {
                        val tick = when (hour) {
                            0 -> stringResource(R.string.hour_am, 12)
                            12 -> stringResource(R.string.hour_pm, 12)
                            else -> labels[hour]
                        }
                        Text(tick, fontSize = (11 * scale).sp, color = muted)
                    }
                }
            }
        }
        if (summary.dailyMs.isNotEmpty()) {
            ActivityLine(R.string.stats_active_days, summary.dailyMs.count { it.value > 0 }.toString())
        }
        summary.busiestDay?.let {
            val day = runCatching { LocalDate.parse(it).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)) }
                .getOrDefault(it)
            ActivityLine(R.string.stats_top_day, day + " · " + duration(summary.busiestDayMs))
        }
        summary.peakHour?.let { ActivityLine(R.string.stats_peak_hour, formatHour(context, it)) }
    }
}

@Composable
private fun ActivityLine(label: Int, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(label), Modifier.weight(1f), fontSize = (15 * scale).sp)
        Text(value, color = muted, fontSize = (15 * scale).sp)
    }
    Rule()
}

internal fun weekListening(days: Map<String, Long>, today: LocalDate): List<Long> {
    val monday = today.with(java.time.DayOfWeek.MONDAY)
    return List(7) {
        val date = monday.plusDays(it.toLong())
        if (date > today) 0L else days[date.toString()] ?: 0L
    }
}
