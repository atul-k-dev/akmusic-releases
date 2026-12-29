package com.music.bitchord.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.Song
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

enum class FullScreenPlayerStyle(val label: String) {
    APPLE_MUSIC("Apple Music"),
    YOUTUBE_MUSIC("YouTube Music"),
    RESSO("Resso"),
}

internal class RessoLayout(width: Dp, height: Dp, top: Dp, safe: Dp) {
    val inset = (width * .048f).coerceIn(16.dp, 24.dp)
    val header = top + 24.dp
    val seek = height - maxOf(safe, 20.dp) - 24.dp
    val actions = seek - (height * .065f).coerceIn(48.dp, 60.dp)
    val title = actions - (height * .114f).coerceIn(88.dp, 100.dp)
    private val originalLyricTop = (height * .16f).coerceAtLeast(header + 26.dp)
    val lyricTop = (originalLyricTop - 8.dp).coerceAtLeast(header + 26.dp)
    val coverBottom = actions - (height * .153f).coerceIn(88.dp, 132.dp) - 4.dp
    val cover = minOf(width, coverBottom - originalLyricTop - 54.dp).coerceAtLeast(1.dp)
    val coverTop = coverBottom - cover
    val previewHeight = (coverTop - originalLyricTop + 28.dp + cover * .18f).coerceIn(130.dp, 205.dp)
}

private enum class RessoPanel { Queue, Lyrics }

private val sectionHeading = Regex("""\((intro|outro|verse|pre-chorus|chorus|bridge|instrumental)(?:\s+\d+)?\)""",
    RegexOption.IGNORE_CASE)

internal fun previewLines(lines: List<LyricLine>): List<LyricLine> =
    lines.filter { line ->
        val text = line.text.trim()
        text.isNotEmpty() && !(text.startsWith('[') && text.endsWith(']')) && !sectionHeading.matches(text)
    }

internal fun shouldLikeOnDoubleTap(status: LikeStatus) = status != LikeStatus.LIKE

@Composable
internal fun RessoPlayer(
    stage: PlayerStage, song: Song, actions: PlayerTrackActions, transport: PlayerTransport,
    queue: PlayerQueueActions, lyrics: PlayerLyricData, like: LikeStatus, toggleLike: () -> Unit,
    toggleVersion: (() -> Unit)?, switching: Boolean, missing: Boolean,
    openMenu: () -> Unit, openAlbum: (String) -> Unit, openArtist: (String?, String) -> Unit,
    menuOpen: () -> Boolean, modifier: Modifier,
) {
    val m = stage.m
    val layout = remember(m) { RessoLayout(m.screen, m.height, m.top, m.safe) }
    val haze = remember { HazeState() }
    var panel by remember { mutableStateOf<RessoPanel?>(null) }
    var providers by remember { mutableStateOf(false) }
    val reduced by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    val blocked = providers || lyrics.offsetOpen || menuOpen() || MixViewRequest.open
    SideEffect {
        // Give the body to the pager. The existing dock still handles a
        // downward pull starting in the top strip, and all mini gestures.
        stage.panelOpen = stage.motion.mounted
        stage.blockPan = blocked || panel != null
    }
    PlayerBackHandler(stage.motion.mounted && panel != null && !blocked) { panel = null }
    PlayerBackHandler(providers) { providers = false }
    PlayerBackHandler(lyrics.offsetOpen, lyrics.dismissOffset)
    val openQueue = { panel = RessoPanel.Queue }
    val openLyrics = { panel = RessoPanel.Lyrics }
    val queueProgress = animateFloatAsState(if (panel == RessoPanel.Queue) 1f else 0f,
        tween(if (reduced) 0 else 250), label = "Resso queue backdrop")
    val collapse = animateFloatAsState(if (panel == RessoPanel.Lyrics) 1f else 0f,
        tween(if (reduced) 0 else 420, easing = FastOutSlowInEasing), label = "sleeveCollapse")
    var lastPanel by remember { mutableStateOf(RessoPanel.Lyrics) }
    SideEffect { panel?.let { lastPanel = it } }
    val details = animateFloatAsState(if (panel == null) 1f else 0f,
        tween(if (reduced) 0 else 180,
            delayMillis = if (panel == null && lastPanel == RessoPanel.Lyrics && !reduced) 220 else 0),
        label = "Resso player details")
    val showDetails by remember { derivedStateOf { details.value > 0f } }
    var burst by remember(song.videoId, song.queueEntryId) { mutableIntStateOf(0) }
    LaunchedEffect(song.videoId, burst) {
        if (burst > 0) {
            kotlinx.coroutines.delay(720)
            burst = 0
        }
    }
    val doubleLike = {
        burst += 1
        if (shouldLikeOnDoubleTap(like)) toggleLike()
    }
    Box(modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().hazeSource(haze)) {
            RessoReel(stage, layout, song, queue, transport, panel == null && !blocked,
                reduced, actions.selectTrack, collapse, queueProgress, burst, doubleLike) { entry, current ->
                val interactive = current && panel == null && !blocked
                if (showDetails) {
                    Box(Modifier.fillMaxSize().graphicsLayer { alpha = details.value }) {
                        val source = entry.radioName?.let { "Similar to “$it”" }
                            ?: entry.playbackSource?.takeIf { it.isNotBlank() }
                            ?: entry.albumName?.takeIf { it.isNotBlank() } ?: "Now playing"
                        Box(Modifier.offset(y = m.top + 4.dp).fillMaxWidth().height(48.dp),
                            contentAlignment = Alignment.Center) {
                            RessoControl(RessoGlyph.Back, "Minimize player",
                                if (interactive) stage.motion::close else null, Modifier.align(Alignment.CenterStart))
                            VersionSwitch(
                                video = entry.isVideo,
                                switching = current && switching,
                                toggle = toggleVersion?.takeIf { interactive && !missing && !switching },
                            )
                            RessoButton(
                                Icons.AutoMirrored.Rounded.QueueMusic, "Queue, $source",
                                openQueue.takeIf { interactive }, Modifier.align(Alignment.CenterEnd),
                            )
                        }
                        if (!actions.hideRessoLyrics) RessoLyrics(
                            entry.videoId, lyrics, transport, actions.lyricFontScale,
                            stage.motion.mounted, openLyrics, layout, doubleLike, current,
                        )
                        Column(Modifier.offset(y = layout.title).padding(horizontal = layout.inset)) {
                            Text(entry.title, Modifier.basicMarquee().clickable(enabled = interactive) {
                                entry.albumId?.let(openAlbum) ?: openQueue()
                            }, color = Color.White, maxLines = 1,
                                style = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, letterSpacing = .3.sp,
                                    shadow = Shadow(Color.Black.copy(.25f), Offset(0f, 2f), 10f)))
                            Spacer(Modifier.height(4.dp))
                            ArtistCreditsMarquee(entry.artist, remember(entry.artist, entry.artists, entry.artistId) {
                                artistCredits(entry.artist, entry.artists, entry.artistId)
                            }, TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
                                Color.White.copy(.80f), openArtist, Modifier.height(22.dp), enabled = interactive)
                        }
                        val item = if (current) ReelItem(like, actions.share != null, actions.downloaded, actions.downloading)
                            else actions.reelItem(entry)
                        RessoActions(item, actions.takeIf { interactive }, toggleLike, openLyrics, openQueue, openMenu,
                            reduced, Modifier.offset(y = layout.actions - 24.dp))
                    }
                }
                Row(Modifier.offset(y = layout.seek - 24.dp).fillMaxWidth().padding(start = 4.dp, end = layout.inset),
                    verticalAlignment = Alignment.CenterVertically) {
                    RessoControl(if (transport.playing) RessoGlyph.Pause else RessoGlyph.Play,
                        if (transport.playing) "Pause" else "Play", transport.toggle.takeIf { current && !transport.loading },
                        Modifier.loadingPulse(current && transport.loading))
                    if (current) SeekRail(entry.videoId, transport, actions.bufferedFraction, Modifier.weight(1f), compact = true)
                    else Box(Modifier.weight(1f).height(48.dp), contentAlignment = Alignment.Center) {
                        CompactSeekTrack(0f, 0f, false)
                    }
                }
            }
            val duration = if (reduced) 0 else 245
            val enter = if (panel == RessoPanel.Lyrics) {
                fadeIn(tween(if (reduced) 0 else 200, delayMillis = if (reduced) 0 else 420, easing = FastOutSlowInEasing))
            } else fadeIn(tween(duration)) + slideInVertically(tween(duration)) { it / 5 }
            AnimatedVisibility(panel != null, enter = enter, exit = fadeOut(tween(if (reduced) 0 else 160)),
                modifier = Modifier.fillMaxWidth().height(layout.seek - 24.dp)) {
                val showing = panel ?: lastPanel
                Column(Modifier.fillMaxSize().padding(top = m.top)) {
                    Row(Modifier.fillMaxWidth().height(if (showing == RessoPanel.Lyrics) 60.dp else 52.dp), verticalAlignment = Alignment.CenterVertically) {
                        RessoButton(Icons.Rounded.KeyboardArrowDown, "Close panel", { panel = null })
                        if (showing == RessoPanel.Lyrics) Spacer(Modifier.width(66.dp))
                        Text(song.title, Modifier.weight(1f).basicMarquee(), color = Color.White,
                            style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                        if (showing == RessoPanel.Lyrics) {
                            RessoButton(Icons.AutoMirrored.Rounded.QueueMusic, "Queue", openQueue)
                        } else {
                            RessoButton(Icons.Rounded.Shuffle, "Shuffle", transport.allowed(transport.shuffle),
                                tint = Color.White.copy(if (transport.shuffled) 1f else .55f))
                            RessoButton(if (transport.repeat == 1) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                "Repeat", transport.allowed(transport.cycleRepeat),
                                tint = Color.White.copy(if (transport.repeat != 0) 1f else .55f))
                        }
                    }
                    if (showing == RessoPanel.Queue) {
                        YouTubeQueuePanel(queue, song, "Play queue", transport, 1f, 0.dp, Modifier, openLyrics)
                    } else {
                        RessoLyrics(song.videoId, lyrics, transport, actions.lyricFontScale,
                            stage.motion.mounted, { providers = true })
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
private fun RessoButton(
    icon: ImageVector, label: String, onClick: (() -> Unit)?, modifier: Modifier = Modifier,
    tint: Color = Color.White, size: Dp = 24.dp,
) {
    Box(modifier.size(48.dp).clip(CircleShape).clickable(enabled = onClick != null, role = Role.Button) {
        onClick?.invoke()
    }, contentAlignment = Alignment.Center) {
        Icon(icon, label, Modifier.size(size), tint)
    }
}
