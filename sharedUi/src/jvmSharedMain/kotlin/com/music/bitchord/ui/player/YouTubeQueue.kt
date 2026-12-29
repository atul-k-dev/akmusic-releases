package com.music.bitchord.ui.player

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import coil3.compose.AsyncImage
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.QueueTier
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.ui.components.menuAnchor
import kotlin.math.roundToInt

internal class PlayerQueueActions(
    val songs: List<Song>, val index: Int, val pending: Boolean, val jump: (Int) -> Unit,
    val move: (Int, Int) -> Unit, val dragActive: (Boolean) -> Unit, val menu: (Int, Song) -> Unit,
    val save: (List<Song>) -> Unit,
)

internal fun queueFilters(tracks: QueueTracks, song: Song): Map<String, List<QueueTrack>> {
    val upcoming = tracks.user + tracks.context + tracks.autoplay
    val rows = listOfNotNull(tracks.nowPlaying) + upcoming
    return linkedMapOf(
        "Up next" to rows,
        "Discover" to tracks.autoplay,
        "Added" to tracks.user,
        "Same artist" to upcoming.filter { it.song.artist == song.artist },
        "Videos" to upcoming.filter { it.song.isVideo },
        "History" to tracks.history.asReversed(),
    ).filterValues { it.isNotEmpty() }
}

@Composable
internal fun YouTubeQueuePanel(
    queue: PlayerQueueActions, song: Song, label: String, transport: PlayerTransport,
    expanded: Float, safe: Dp, dragHandle: Modifier, lyrics: () -> Unit,
) {
    val tracks = remember(queue.songs, queue.index) { splitQueue(queue.songs, queue.index, showHistory = true) }
    val filters = remember(tracks, song.artist) { queueFilters(tracks, song) }
    var filter by remember { mutableStateOf("Up next") }
    val selection = filter.takeIf { it in filters } ?: "Up next"
    val rows = filters[selection].orEmpty()
    val state = rememberLazyListState()
    val drag = rememberQueueDrag(state, tracks, queue.move, queue.dragActive)
    DisposableEffect(drag) { onDispose { drag.held?.let { drag.end(it.key) } } }
    LaunchedEffect(selection, song.videoId) { state.scrollToItem(0) }
    val interactive = !queue.pending && !transport.locked
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().height(48.dp).offset(y = (-5).dp).then(dragHandle).padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f).basicMarquee(), color = Color.White, maxLines = 1,
                style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold))
            YouTubeIcon(Icons.AutoMirrored.Rounded.PlaylistAdd, "Save mix to playlist",
                { queue.save(rows.map { it.song }.ifEmpty { listOf(song) }) })
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 5.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (filters.keys + "Lyrics").forEach { name ->
                val active = selection == name
                Text(name, color = Color.White, style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                    modifier = Modifier.clip(RoundedCornerShape(8.dp))
                        .background(Color.White.copy(if (active) .19f else .10f))
                        .clickable { if (name == "Lyrics") lyrics() else filter = name }
                        .padding(horizontal = 11.dp).height(32.dp).wrapContentHeight())
            }
        }
        Box(Modifier.weight(1f).clipToBounds()) {
            LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = PaddingValues(bottom = safe + 16.dp)) {
                items(rows, key = { it.key }) { track ->
                    val current = track == tracks.nowPlaying
                    val section = when {
                        current || !interactive || selection != "Up next" -> null
                        track.song.fromAutoplay -> QueueSection.AUTOPLAY
                        track.song.queueTier == QueueTier.USER_QUEUE -> QueueSection.USER
                        else -> QueueSection.CONTEXT
                    }
                    val menu = { queue.menu(track.timelineIndex, track.song) }
                    QueueLine(track.song, current, expanded, Modifier
                        .alpha(if (drag.held?.key == track.key) 0f else 1f)
                        .menuAnchor().combinedClickable(
                            onClick = {
                                when {
                                    transport.locked -> transport.blocked()
                                    queue.pending -> Unit
                                    current -> transport.toggle()
                                    else -> queue.jump(track.timelineIndex)
                                }
                            },
                            onLongClick = menu,
                        )) {
                        if (section == null) {
                            YouTubeIcon(Icons.Rounded.MoreHoriz, "Track options", menu, Modifier.menuAnchor())
                        } else {
                            Box(Modifier.size(48.dp).pointerInput(track.key, section) {
                                detectDragGestures(
                                    onDragStart = { drag.start(track.key, section) },
                                    onDragEnd = { drag.end(track.key) },
                                    onDragCancel = { drag.end(track.key) },
                                ) { change, delta -> change.consume(); drag.drag(delta.y) }
                            }, contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.DragHandle, "Drag to reorder", Modifier.size(27.dp), tint = Color.White)
                            }
                        }
                    }
                }
            }
            drag.held?.let {
                QueueLine(it.song, false, expanded, Modifier.offset { IntOffset(0, drag.heldTop.roundToInt()) }
                    .background(Color(0xff333333))) {
                    Icon(Icons.Rounded.DragHandle, null, Modifier.size(48.dp).padding(12.dp), tint = Color.White)
                }
            }
        }
    }
}

@Composable
private fun QueueLine(song: Song, current: Boolean, expanded: Float, modifier: Modifier, handle: @Composable () -> Unit) {
    Row(modifier.fillMaxWidth().height(64.dp).background(Color.White.copy(if (current) .07f * expanded else 0f))
        .padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(.09f)),
            contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.MusicNote, null, tint = Color.White.copy(.36f))
            AsyncImage(song.artworkAt(144), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            if (current) Icon(Icons.Rounded.GraphicEq, null, Modifier.align(Alignment.BottomEnd)
                .background(Color.Black.copy(.38f)).size(18.dp), Color.White)
        }
        Column(Modifier.weight(1f).padding(start = 16.dp, end = 6.dp)) {
            Text(song.title, color = Color.White, style = TextStyle(fontWeight = FontWeight.Medium, fontSize = 12.sp,
                lineHeight = 16.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(song.artist, song.durationText).joinToString(" • "), color = Color.White.copy(.65f),
                style = TextStyle(fontSize = 12.sp, lineHeight = 16.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        handle()
    }
}
