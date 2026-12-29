package com.music.bitchord.ui.player

import androidx.compose.animation.core.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.*

internal fun fadeAt(p: Float, start: Float, end: Float): Float {
    val t = ((p - start) / (end - start)).coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}

internal fun settleOpen(start: Float, position: Float, velocity: Float): Boolean = when {
    velocity < -300f -> true
    velocity > 480f -> false
    position - start >= .095f -> true
    start - position >= .12f -> false
    else -> position >= .5f
}

// Only commit early on a clearly upward pull over artwork or credits.
// A horizontal track change or a tap on Play retains normal touch slop.
internal fun startsPull(x: Float, y: Float): Boolean = y <= -1.5f && -y > abs(x) * 1.4f

internal fun skipTrack(x: Float, y: Float, velocity: Float): Boolean {
    val speed = sign(x) * velocity
    return abs(x) >= max(22f, 1.5f * abs(y)) && speed >= -300 && (abs(x) >= 48 || speed >= 550)
}

// Scroll in dp, counting only distance consumed by the list. Unconsumed motion is overscroll.
internal class DockScroll(private val density: Float) : NestedScrollConnection {
    var compact by mutableStateOf(false)
    private var position = 0f
    private var anchor = 0f
    private var flinging = false
    fun expand() {
        compact = false
        anchor = position
    }
    fun reset() {
        position = 0f
        expand()
        flinging = false
    }
    override suspend fun onPreFling(available: Velocity): Velocity {
        flinging = true
        return Velocity.Zero
    }
    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        flinging = false
        anchor = position
        return Velocity.Zero
    }
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput && !flinging) return Offset.Zero
        if (available.y > 0 && consumed.y >= 0) reset()
        if (consumed.y == 0f) return Offset.Zero
        position = max(0f, position - consumed.y / density)
        when {
            position <= 8 || compact && position < anchor - 14 -> expand()
            !compact && position > 32 && position > anchor + 22 -> {
                compact = true
                anchor = position
            }
            else -> anchor = if (compact) max(anchor, position) else min(anchor, position)
        }
        return Offset.Zero
    }
}

internal const val EDIT_HANDOFF = .45f
internal const val LABEL_END = .52f
internal enum class RailMode { Tabs, Expand, Hidden }

@Stable
class DockMotion internal constructor(private val scope: CoroutineScope, density: Float) {
    val scroll: NestedScrollConnection get() = direction
    internal val direction = DockScroll(density)
    internal val fold = Animatable(0f)
    internal val search = Animatable(0f)
    internal val edit = Animatable(0f)
    internal val railCollapse get() = 1f - (1f - search.value) * (1f - fold.value)
    // Follow the visible controls even if the animation reverses halfway.
    internal val railTargets get() = when {
        edit.value >= EDIT_HANDOFF -> RailMode.Hidden
        railCollapse >= LABEL_END -> RailMode.Expand
        else -> RailMode.Tabs
    }
    // The field needs to make room before the mini player drops between
    // the two buttons. Reversing a drag retraces the same geometry.
    internal val fieldFraction get() = search.value * (1f - fadeAt(fold.value, 0f, .60f))
    internal val playerFold get() = fold.value + (fadeAt(fold.value, .40f, 1f) - fold.value) * search.value
    internal var expansion by mutableFloatStateOf(0f)
        private set
    internal val swipe = Animatable(0f)
    internal var reduced = false
    var mounted by mutableStateOf(false)
        private set
    private var moving: Job? = null

    private fun move(open: Boolean, velocity: Float? = null) {
        moving?.cancel()
        val target = if (open) 1f else 0f
        if (reduced || expansion == target) {
            expansion = target
            mounted = open
            return
        }
        val starting = open && !mounted
        if (open) mounted = true
        moving = scope.launch {
            // Start the tween's clock after the stage has been laid out. A cold
            // first measure must not consume the opening part of the animation.
            if (starting) withFrameNanos { }
            val duration = (if (open) 390 else 350) * max(.45f, abs(target - expansion))
            val spec = if (velocity == null) {
                tween<Float>(duration.roundToInt(), easing = CubicBezierEasing(.29f, .15f, .2f, 1f))
            } else {
                spring(1f, 400f, .001f)
            }
            animate(expansion, target, initialVelocity = velocity ?: 0f, animationSpec = spec) { value, _ ->
                expansion = value.coerceIn(0f, 1f)
            }
            ensureActive()
            mounted = open
        }
    }

    fun open() = move(true)
    fun close() = move(false)

    // Drag follows the finger synchronously. Only release starts a spring.
    internal fun drag(target: Float) {
        moving?.cancel()
        moving = null
        expansion = target.coerceIn(0f, 1f)
        // One sleeve follows the finger from the first pixel through release.
        if (expansion > 0f) mounted = true
    }

    internal fun release(open: Boolean, velocity: Float) = move(open, velocity.coerceIn(-5f, 5f))

    internal fun shift(x: Float) {
        if (!reduced) scope.launch(start = CoroutineStart.UNDISPATCHED) { swipe.snapTo(x) }
    }
    internal fun resetSwipe() {
        scope.launch { swipe.animateTo(0f, spring(.936f, 320f / .65f, .001f)) }
    }
}

@Composable
fun rememberDockMotion(reduced: Boolean): DockMotion {
    val scope = rememberCoroutineScope()
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    val motion = remember(scope, density) { DockMotion(scope, density) }
    SideEffect { motion.reduced = reduced }
    // Observe the direction outside composition so crossing the fold threshold
    // does not recompose the app root in the middle of a fling.
    LaunchedEffect(motion, reduced) {
        snapshotFlow { motion.direction.compact }.collectLatest { compact ->
            val target = if (compact) 1f else 0f
            if (reduced) motion.fold.snapTo(target)
            else motion.fold.animateTo(target, tween(260, easing = CubicBezierEasing(.25f, .8f, .25f, 1f)))
        }
    }
    return motion
}

internal data class TrackActions(val next: (() -> Unit)?, val previous: (() -> Unit)?)

@Composable
internal fun Modifier.playerPan(stage: PlayerStage, enabled: Boolean): Modifier {
    val motion = stage.motion
    return pointerInput(stage, enabled) {
        if (!enabled) return@pointerInput
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val m = stage.m
            val y = down.position.y.toDp()
            val expanded = motion.expansion > .9f
            // Panel lists retain their own vertical scroll, sliders their horizontal gestures.
            if (stage.blockPan || (expanded && stage.panelOpen && y > m.top + 88.dp)) {
                return@awaitEachGesture
            }
            val canSkip = !expanded
            val earlyPull = !motion.mounted && down.position.x < size.width - (120 * m.s).dp.toPx()
            val current = stage.actions
            var delta = Offset.Zero
            val tracker = VelocityTracker()
            tracker.addPosition(down.uptimeMillis, delta)
            var vertical: Boolean? = null
            val travel = (m.height.value * .81f).coerceAtLeast(1f)
            var start = motion.expansion
            var success = false
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.singleOrNull()?.takeIf { it.id == down.id } ?: break
                    // Accumulate deltas in the moving coordinate system, excluding the sheet's own travel.
                    delta += (change.position - change.previousPosition) / density
                    tracker.addPosition(change.uptimeMillis, delta)
                    if (vertical == null && ((earlyPull && startsPull(delta.x, delta.y)) ||
                            max(abs(delta.x), abs(delta.y)) >= 6f)) {
                        vertical = abs(delta.y) >= abs(delta.x)
                        // The full player owns horizontal swipes and upward queue drags.
                        if ((!vertical && !canSkip) || (vertical && expanded && delta.y < 0f)) {
                            vertical = null
                            break
                        }
                        start = motion.expansion
                    }
                    if (vertical != null) change.consume()
                    if (!change.pressed) {
                        success = true
                        break
                    }
                    when (vertical) {
                        true -> motion.drag(start - delta.y / travel)
                        false -> {
                            val available = if (delta.x < 0) current.next else current.previous
                            motion.shift(tanh(delta.x / 85) * if (available != null) 1f else .25f)
                        }
                        null -> Unit
                    }
                }
            } finally {
                val v = tracker.calculateVelocity()
                if (vertical == true) {
                    val end = start - delta.y / travel
                    motion.release(
                        open = settleOpen(start, end, if (success) v.y else 0f),
                        velocity = if (success) -v.y / travel else 0f,
                    )
                } else if (vertical == false) {
                    motion.resetSwipe()
                    if (success && skipTrack(delta.x, delta.y, v.x)) {
                        (if (delta.x < 0) current.next else current.previous)?.invoke()
                    }
                }
            }
        }
    }
}
