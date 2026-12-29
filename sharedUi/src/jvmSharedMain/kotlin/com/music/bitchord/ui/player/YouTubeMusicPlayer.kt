package com.music.bitchord.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.components.menuAnchor
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

/** Android actions that are otherwise only available from the track menu. */
class PlayerTrackActions(
    val style: FullScreenPlayerStyle,
    val hideRessoLyrics: Boolean,
    val lyricFontScale: Float,
    val selectTrack: (Int, Song) -> Unit,
    val reelItem: (Song) -> ReelItem,
    val dislike: (() -> Unit)?,
    val share: (() -> Unit)?,
    val download: (() -> Unit)?,
    val downloaded: Boolean,
    val downloading: Boolean,
    val startMix: (() -> Unit)?,
    val bufferedFraction: () -> Float,
)

@Composable
internal fun YouTubeMusicPlayer(
    stage: PlayerStage,
    song: Song,
    actions: PlayerTrackActions,
    transport: PlayerTransport,
    queue: PlayerQueueActions,
    lyrics: PlayerLyricData,
    like: LikeStatus,
    toggleLike: () -> Unit,
    toggleVersion: (() -> Unit)?,
    switching: Boolean,
    missing: Boolean,
    openMenu: () -> Unit,
    openAlbum: (String) -> Unit,
    openArtist: (String?, String) -> Unit,
    menuOpen: () -> Boolean,
    modifier: Modifier,
) {
    val m = stage.m
    val layout = remember(m) { YouTubeLayout(m.screen, m.height, m.top, m.safe) }
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val reduced by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    val hidePreview by PlayerSettings.hideLyricsPreview.collectAsStateWithLifecycle()
    val synced by PlayerSettings.syncedLyrics.collectAsStateWithLifecycle()
    val sheet = remember(layout, density, reduced) { YouTubeSheet(layout, density, scope, reduced) }
    val haze = remember { HazeState() }
    var providers by remember { mutableStateOf(false) }
    val palette = rememberArtworkColors(stage.art.url, null, cachedArtworkPalette(stage.art.url))
    val tint by animateColorAsState(playerTint(palette.colors.first()), tween(if (reduced) 0 else 500))
    val bottom = lerp(Color.Black, tint, .43f)
    val p = sheet.preview
    val e = sheet.expanded
    val open = p > 0f
    val blocked = providers || lyrics.offsetOpen || menuOpen() || MixViewRequest.open
    SideEffect {
        stage.panelOpen = open
        stage.blockPan = blocked || e > .9f
    }
    PlayerBackHandler(stage.motion.mounted && open && !blocked) { sheet.back() }
    PlayerBackHandler(providers) { providers = false }
    PlayerBackHandler(lyrics.offsetOpen, lyrics.dismissOffset)
    val dragState = rememberDraggableState { sheet.drag(it) }
    val drag = Modifier.draggable(dragState, Orientation.Vertical, onDragStopped = { sheet.settle(it) })
    val grip = sheet.grip
    val play = lerp(layout.play, layout.halfPlay, p) - (layout.half - layout.full) * e
    val title = lerp(layout.title, layout.halfTitle, p) - (layout.half - layout.full) * e
    val label = (song.radioName ?: song.title) + " Mix"
    val switchPanel = {
        sheet.lyrics = !sheet.lyrics
        sheet.moveTo(if (e > .5f) SheetStop.Expanded else SheetStop.Preview)
    }

    Box(modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().hazeSource(haze)) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = fadeAt(stage.progress, 0f, .52f) }
                .background(Brush.verticalGradient(listOf(lerp(tint, bottom, e), bottom))))
            // Upward pulls begin inside the player. DockPlayer continues to
            // own downward dismissal from the main player and every mini drag.
            Box(Modifier.fillMaxWidth().height(grip).then(drag))
            YouTubeCover(stage, song, layout, p, e, tint)

            if (e < 1f) {
                Box(Modifier.fillMaxSize().graphicsLayer {
                    alpha = fadeAt(stage.progress, .65f, .93f) * (1f - fadeAt(e, 0f, .5f))
                }) {
                    Row(Modifier.offset(y = layout.header - 24.dp).fillMaxWidth().padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        YouTubeIcon(Icons.Rounded.KeyboardArrowDown, "Minimize player", stage.motion::close, size = 28.dp)
                        VersionSwitch(song.isVideo, switching, toggleVersion?.takeUnless { missing || switching })
                        YouTubeIcon(Icons.Rounded.MoreVert, "More options", openMenu, Modifier.menuAnchor())
                    }
                    if (open && sheet.lyrics) {
                        YouTubeIcon(Icons.AutoMirrored.Rounded.QueueMusic, "Show queue", switchPanel,
                            Modifier.align(Alignment.TopEnd).offset(x = (-56).dp, y = layout.header - 24.dp))
                    }
                    Column(Modifier.offset(y = title).padding(horizontal = 20.dp)) {
                        Row(Modifier.height(26.dp).clickable {
                            song.albumId?.let(openAlbum) ?: openMenu()
                        }, verticalAlignment = Alignment.CenterVertically) {
                            Text(song.title, Modifier.weight(1f, fill = false).basicMarquee(), color = Color.White,
                                style = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Black), maxLines = 1)
                            Icon(Icons.Rounded.ChevronRight, null, Modifier.padding(start = 4.dp).size(24.dp), Color.White.copy(.68f))
                        }
                        ArtistCreditsMarquee(
                            song.artist, remember(song.artist, song.artists, song.artistId) {
                                artistCredits(song.artist, song.artists, song.artistId)
                            }, TextStyle(fontSize = 14.sp), Color.White.copy(.66f), openArtist, Modifier.height(20.dp),
                        )
                    }
                    if (p < .65f) {
                        PlayerActions(actions, like, toggleLike, { sheet.lyrics = true; sheet.moveTo(SheetStop.Preview) },
                            { queue.save(listOf(song)) }, Modifier.offset(y = title + 68.dp)
                                .alpha(1f - fadeAt(p, 0f, .65f)))
                    }
                    SeekRail(song.videoId, transport, actions.bufferedFraction, Modifier.offset(y = play - 80.dp))
                    TransportButtons(transport, Modifier.offset(y = play - 36.dp))
                }
            }
            if (e > .5f) {
                Row(Modifier.offset(y = m.top + 10.dp).fillMaxWidth().height(48.dp)
                    .alpha(fadeAt(e, .5f, 1f)).padding(start = 80.dp)
                    .clickable { sheet.moveTo(SheetStop.Preview) }, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(song.title, Modifier.basicMarquee(), color = Color.White,
                            style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium), maxLines = 1)
                        Text(song.artist, color = Color.White.copy(.65f), style = TextStyle(fontSize = 12.sp),
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (sheet.lyrics) YouTubeIcon(Icons.AutoMirrored.Rounded.QueueMusic, "Show queue", switchPanel)
                    TransportButtons(transport, Modifier.width(144.dp), compact = true)
                }
            }
            Column(Modifier.offset(y = grip - 10.dp).height((m.height - grip + 10.dp).coerceAtLeast(0.dp))
                .fillMaxWidth().graphicsLayer { alpha = fadeAt(stage.progress, .63f, .86f) }
                .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                .background(lerp(bottom, tint, .78f).copy(alpha = e))) {
                // Keep one gesture target mounted while the collapsed label disappears.
                Column(Modifier.fillMaxWidth().then(drag).clickable {
                    if (open) sheet.back() else {
                        sheet.lyrics = false
                        sheet.moveTo(SheetStop.Preview)
                    }
                }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.padding(vertical = 8.dp).size(40.dp, 4.dp)
                        .background(Color.White.copy(.32f), RoundedCornerShape(2.dp)))
                    if (p < .4f) {
                        val slot = Modifier.height(42.dp * (1f - p / .4f)).wrapContentHeight()
                            .padding(horizontal = 20.dp).alpha(1f - p / .4f)
                        if (!hidePreview && synced && stage.motion.mounted && !lyrics.lines.isNullOrEmpty()) {
                            Box(slot.offset(y = (-6).dp)) {
                                CurrentLyricStrip(
                                    lines = lyrics.lines,
                                    trackKey = song.videoId,
                                    playhead = rememberLyricPlayhead(transport.position),
                                    isPlaying = transport.playing && transport.position.advancing,
                                    durationMs = transport.duration,
                                    lyricsUnavailable = lyrics.unavailable,
                                    loadingText = "",
                                    onClick = { sheet.lyrics = true; sheet.moveTo(SheetStop.Preview) },
                                )
                            }
                        } else {
                            Text(label, color = Color.White, style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                                modifier = slot, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                if (open) {
                    Box(Modifier.fillMaxSize().alpha(fadeAt(p, .06f, .78f)).nestedScroll(sheet)) {
                        if (sheet.lyrics) {
                            YouTubeLyricsPanel(song, lyrics, transport, tint, e, m.safe,
                                onProviders = { providers = true })
                        } else {
                            YouTubeQueuePanel(queue, song, label, transport, e, m.safe, drag, switchPanel)
                        }
                    }
                }
            }
        }
        if (providers) LyricsProviderSheet(haze, lyrics.source, lyrics.states, lyrics.select, { providers = false })
        if (lyrics.offsetOpen) LyricsOffsetSheet(haze, lyrics.dismissOffset)
        MixViewOverlay(haze)
    }
}

@Composable
internal fun Modifier.playerCoverPlacement(
    stage: PlayerStage, frame: Dp, start: Dp, top: Dp, side: Dp, corner: Dp,
): Modifier {
    val m = stage.m
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    return size(frame).graphicsLayer {
        val t = stage.progress
        val pill = m.miniWidth(stage.motion.playerFold)
        val mini = (m.screen - pill) / 2 + m.coverStart
        val x = lerp(mini + m.cover / 2, start + side / 2, t) - frame / 2
        translationX = x.toPx() * if (rtl) -1f else 1f
        translationY = (lerp(m.player / 2, top + side / 2, t) - frame / 2).toPx()
        scaleX = lerp(m.cover, side, t) / frame
        scaleY = scaleX
        shape = RoundedCornerShape(lerp(m.cover * .16f, corner, t) / scaleX)
        clip = true
    }
}

@Composable
private fun YouTubeCover(
    stage: PlayerStage, song: Song, layout: YouTubeLayout, preview: Float, expanded: Float, tint: Color,
) {
    val m = stage.m
    val side = lerp(lerp(layout.cover, layout.hero, preview), 48.dp, expanded)
    val start = lerp((m.screen - side) / 2, 16.dp, expanded)
    val top = lerp(layout.coverTop * (1 - preview), m.top + 10.dp, expanded)
    val frame = maxOf(layout.cover, layout.hero)
    val video = stage.motion.mounted && showsMusicVideo(song)
    val corner = lerp(12.dp * (1f - preview), 2.dp, expanded)
    Box(Modifier.playerCoverPlacement(stage, frame, start, top, side, corner)
        .background(Color.Black.copy(.2f)), contentAlignment = Alignment.Center) {
        PlayerGlyph(Glyph.Notes, Modifier.fillMaxSize(.32f), Color.White.copy(.4f))
        AsyncImage(stage.art.request, song.title, Modifier.fillMaxSize(), onState = stage.art::onState,
            contentScale = ContentScale.Crop)
        if (video && expanded < 1f) MusicVideoSurface(song.videoId, Modifier.fillMaxSize().background(Color.Black))
        if (preview > 0f && expanded < 1f) {
            val shade = preview * (1f - expanded)
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = shade * fadeAt(stage.progress, .35f, 1f) }
                .background(Brush.verticalGradient(
                    0f to tint.copy(.94f), .29f to tint.copy(0f), .60f to tint.copy(0f),
                    .95f to lerp(tint, lerp(Color.Black, tint, .43f), .42f),
                    1f to lerp(tint, lerp(Color.Black, tint, .43f), .44f),
                )))
        }
    }
}
