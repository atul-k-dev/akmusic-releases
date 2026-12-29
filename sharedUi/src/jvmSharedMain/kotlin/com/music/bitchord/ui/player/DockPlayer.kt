package com.music.bitchord.ui.player

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.music.bitchord.data.model.Song
import dev.chrisbanes.haze.HazeState
import kotlin.math.*
import coil3.compose.AsyncImage
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first

// Observe just the idle transitions. A drag or fling restarts the quiet period.
@OptIn(kotlinx.coroutines.FlowPreview::class)
suspend fun awaitScrollIdle(state: ScrollableState, quietMs: Long) {
    withFrameNanos { }
    snapshotFlow { state.isScrollInProgress }.debounce(quietMs).first { !it }
}

internal class PlayerStage(val m: Metrics, val motion: DockMotion, private val tracks: State<TrackActions>, val art: PlayerArtwork) {
    val actions get() = tracks.value
    var panelOpen = false
    var blockPan = false
    val progress get() = motion.expansion
}

internal val LocalStage = staticCompositionLocalOf<PlayerStage?> { null }

// Keep the stage at the final screen dimensions. Only its enclosing clip changes size.
@Composable
fun DockPlayer(
    motion: DockMotion, width: Dp, height: Dp, dark: Boolean, haze: HazeState, blur: Boolean, solid: Boolean,
    song: Song?, playing: Boolean, loading: Boolean, onToggle: () -> Unit, next: (() -> Unit)?,
    previous: (() -> Unit)?, mixerLabel: String, onOpenMixer: () -> Unit,
    foreground: Boolean, scrollState: ScrollableState, content: @Composable () -> Unit,
) {
    val m = metrics(width,height)
    val paint = remember(dark,haze,blur,solid) { DockPaint(dark,haze,blur,solid) }
    val tracks = rememberUpdatedState(TrackActions(next, previous))
    val raised = motion.mounted && song != null
    // Prepare once at idle. A real tap or drag bypasses the delay via raised.
    val prepare = !raised && foreground && song != null &&
        height > width && !motion.reduced
    var ready by remember(prepare, song?.videoId, width) { mutableStateOf(false) }
    LaunchedEffect(prepare, song?.videoId, width, scrollState) {
        if (prepare && !ready) {
            awaitScrollIdle(scrollState, 2_200L)
            ready = playerFillsWindow(width)
        }
    }
    val model = rememberRemoteArtworkUrl(song)
    val art = rememberPlayerArtwork(model)
    val stage = remember(m, motion, art) { PlayerStage(m, motion, tracks, art) }
    if (!raised) SideEffect {
        stage.panelOpen = false
        stage.blockPan = false
    }
    // Measure the deck once at its final size. The outline and translation
    // follow the finger on the render layer without remeasuring the player.
    val frame = Modifier.graphicsLayer {
        val edit = if (raised) 0f else motion.edit.value
        alpha = 1f - fadeAt(edit, 0f, .55f)
        translationY = (m.total + 12.dp).toPx() * edit
    }.layout { measurable, constraints ->
        val w = if (raised) constraints.maxWidth else m.miniWidth(motion.playerFold).roundToPx()
        val h = if (raised) constraints.maxHeight else m.player.roundToPx()
        val child = measurable.measure(Constraints.fixed(w, h))
        layout(constraints.maxWidth, constraints.maxHeight) {
            child.place((constraints.maxWidth - w) / 2, 0)
        }
    }.graphicsLayer {
        val t = if (raised) stage.progress else 0f
        translationX = m.shift.toPx() * (1f - t)
        val fold = motion.playerFold
        translationY = m.miniTop(fold).toPx() * (1f - t)
        shape = if (raised) PlayerOutline(m.miniWidth(fold), m.player, t) else CircleShape
        clip = true
    }
    Box(frame.playerPan(stage, song != null), contentAlignment = Alignment.TopCenter) {
        // Only one surface is visible. A translucent expanding sheet over
        // the old glass pill used to expose two rims and the feed beneath.
        Glass(paint, Modifier.miniSize(stage).graphicsLayer {
            alpha = if (stage.progress == 0f) 1f else 0f
        }.clip(CircleShape), mini = true)
        if (raised || ready) CompositionLocalProvider(LocalStage provides stage) {
            // Measure at final size even inside the collapsed pill. Until
            // placed this child cannot draw, receive taps or expose actions.
            Box(Modifier.layout { measurable, constraints ->
                val child = measurable.measure(Constraints.fixed(width.roundToPx(), height.roundToPx()))
                layout(constraints.maxWidth, constraints.maxHeight) {
                    if (raised) child.place(0, 0)
                }
            }.graphicsLayer {
                alpha = if (stage.progress > 0f) 1f else 0f
            }.background(paint.base).pointerInput(Unit) {
                awaitPointerEventScope { while (true) awaitPointerEvent() }
            }) { content() }
        }
        MiniRow(stage, paint, song, playing, loading, onToggle, mixerLabel, onOpenMixer, raised)
        if (song != null) {
            Box(Modifier.miniSize(stage).graphicsLayer {
                alpha = if (stage.progress == 0f) 1f else 0f
                translationX = (motion.swipe.value * 8).dp.toPx()
            }) {
                Box(Modifier.align(Alignment.CenterStart).offset(x = m.coverStart)
                    .size(m.cover).clip(RoundedCornerShape(16)).background(paint.base),
                    contentAlignment = Alignment.Center) {
                    PlayerGlyph(Glyph.Notes, Modifier.fillMaxSize(.45f), paint.ink.copy(.45f))
                    AsyncImage(art.request, null, Modifier.fillMaxSize(), onState = art::onState, contentScale = ContentScale.Crop)
                }
            }
        }
    }
}

// Read fold in measure, so scrolling never recomposes the player or its artwork.
private fun Modifier.miniSize(stage: PlayerStage) = layout { measurable, _ ->
    val w = stage.m.miniWidth(stage.motion.playerFold).roundToPx()
    val child = measurable.measure(Constraints.fixed(w, stage.m.player.roundToPx()))
    layout(child.width, child.height) { child.place(0, 0) }
}

private class PlayerOutline(val width: Dp, val height: Dp, val progress: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = with(density) {
        val rest = 1f - progress
        val inset = (size.width - width.toPx()) * .5f * rest
        val bottom = size.height - (size.height - height.toPx()) * rest
        val radius = (height.toPx() * .5f * rest + 16.dp.toPx() * progress) * fadeAt(rest, 0f, .10f)
        Outline.Rounded(RoundRect(Rect(inset, 0f, size.width - inset, bottom), CornerRadius(radius)))
    }
}

@Composable
private fun MiniRow(
    stage: PlayerStage, paint: DockPaint, song: Song?, playing: Boolean,
    loading: Boolean, onToggle: () -> Unit, mixerLabel: String, onOpenMixer: () -> Unit, raised: Boolean,
) {
    val m = stage.m
    val motion = stage.motion
    val s = m.s
    val button = (59*s).dp
    val font = LocalDensity.current.fontScale
    val text = s * font.coerceIn(1f,1.28f) / font
    val compact by remember(motion) { derivedStateOf { motion.playerFold >= 1f } }
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == LayoutDirection.Rtl
    val ink = paint.playerInk
    val title = song?.title ?: "Not Playing"
    val subtitle = song?.artist
    @Composable
    fun Modifier.action(label: String, enabled: Boolean, tap: () -> Unit) =
        if (raised) this else dockButton(label, enabled, tap)
    Row(Modifier.miniSize(stage).graphicsLayer {
        alpha = if (raised) 1-fadeAt(stage.progress,.15f,.25f) else 1f
        translationY = if (raised) (m.height-m.player).toPx()*.58f*stage.progress else 0f
    }.then(if (raised) Modifier.clearAndSetSemantics {} else Modifier)
        .then(if (raised) Modifier else Modifier.touchGlow(paint.dark,motion))
        .padding(start = m.coverStart,end = (48*s).dp-button/2),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(m.cover).action("Expand player",song != null,motion::open),
            contentAlignment = Alignment.Center) {
            if (song == null) {
                Box(Modifier.fillMaxSize().background(ink.copy(if (paint.dark) .165f else .082f),RoundedCornerShape((8*s).dp)))
                PlayerGlyph(Glyph.Notes,Modifier.size((16*s).dp,(20*s).dp),ink.copy(.62f))
            }
        }
        Box(Modifier.weight(1f).fillMaxHeight().action(listOfNotNull(title, subtitle).joinToString(),song != null,motion::open)
            .padding(start = (11*s).dp).clipToBounds(),contentAlignment = Alignment.CenterStart) {
            Column(Modifier.graphicsLayer {
                // Follow the cover's trailing edge until the credits
                // have travelled below it, then line up with the full title.
                val t = stage.progress
                val room = (m.screen / 2 + m.miniWidth(motion.playerFold) / 2 - m.coverStart - m.cover).toPx()
                val shift = room * t * (1f - fadeAt(t, .14f, .23f))
                translationX = (motion.swipe.value * 8).dp.toPx() + if (rtl) -shift else shift
            }) {
                Text(title, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = TextStyle(fontSize = (17*text).sp, lineHeight = (20*text).sp,
                        fontWeight = FontWeight.SemiBold, letterSpacing = (.42f*s).sp))
                if (subtitle != null) Text(subtitle, color = ink.copy(.94f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = TextStyle(fontSize = (16*text).sp, lineHeight = (19*text).sp, letterSpacing = (.28f*s).sp))
            }
        }
        Box(Modifier.width(button).fillMaxHeight().action(if (playing) "Pause" else "Play",
            song != null && !loading,onToggle),contentAlignment = Alignment.Center) {
            PlayerGlyph(if (playing && !loading) Glyph.Pause else Glyph.Play,
                Modifier.size((21*s).dp,(22*s).dp).loadingPulse(loading),ink)
        }
        if (!compact) Box(Modifier.layout { measurable, constraints ->
            val width = (button * (1f - motion.playerFold)).roundToPx().coerceIn(0, constraints.maxWidth)
            val child = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
            layout(child.width, child.height) { child.place(0, 0) }
        }.fillMaxHeight().graphicsLayer {
            alpha = max(0f,1-3*motion.playerFold)
        }.action(mixerLabel, true, onOpenMixer),
            contentAlignment = Alignment.Center) {
            PlayerGlyph(Glyph.Radio, Modifier.requiredSize((34*s).dp, (31*s).dp), ink)
        }
    }
}

@Composable
internal fun Modifier.loadingPulse(loading: Boolean): Modifier {
    if (!loading) return this
    val pulse = rememberInfiniteTransition(label = "Loading")
    val alpha by pulse.animateFloat(.35f,1f,infiniteRepeatable(tween(600),RepeatMode.Reverse),label = "Pulse")
    return graphicsLayer { this.alpha = alpha }
}
