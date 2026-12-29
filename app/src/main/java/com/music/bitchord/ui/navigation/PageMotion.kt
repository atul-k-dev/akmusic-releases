package com.music.bitchord.ui.navigation

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.music.bitchord.ui.components.CoverHost
import com.music.bitchord.ui.components.CoverPageScope
import com.music.bitchord.ui.components.CoverRegistry
import com.music.bitchord.ui.components.coverTravel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first

internal val LocalPageMotion = staticCompositionLocalOf<Transition<PageFrame>?> { null }

// Requests can run during a push. Publish their results after the shared cover
// lands so list measurement and video startup stay off the animation frames.
internal suspend fun Transition<PageFrame>?.awaitPageIdle() {
    if (this != null) snapshotFlow { currentState == targetState }.first { it }
}

// Back button, completed swipe and forward navigation all drive the same transition.
// The stack stays untouched until Android commits the gesture.
@Composable
internal fun rememberPageMotion(
    stack: List<PageFrame>, enabled: Boolean, preview: Boolean, goBack: () -> Unit,
): Transition<PageFrame> {
    val current = stack.last()
    val previous = stack.getOrNull(stack.lastIndex - 1)
    val state = remember { SeekableTransitionState(current) }
    val transition = rememberTransition(state, label = "Page navigation")
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(current)
    LaunchedEffect(current) {
        if (state.currentState.page.key == current.page.key && state.targetState == state.currentState) {
            state.snapTo(current)
        } else {
            // The first measure of a lazy page may take several vsyncs. Compose
            // both ends at zero before starting the clock. An interrupted push
            // or a predictive gesture already has a position to continue from.
            if (state.currentState == state.targetState) {
                state.seekTo(0f, current)
                withFrameNanos { }
            }
            state.animateTo(current)
        }
    }
    PredictiveBackHandler(enabled = enabled) { events ->
        var seeking = false
        try {
            events.collect { event ->
                if (preview && previous != null && current == latest && state.currentState == current) {
                    seeking = true
                    state.seekTo(event.progress.coerceIn(0f, 1f) * .42f, previous)
                }
            }
            if (current == latest) goBack()
        } catch (cancel: CancellationException) {
            if (seeking && current == latest) scope.launch {
                state.animateTo(current, tween(180, easing = FastOutSlowInEasing))
            }
            throw cancel
        }
    }
    return transition
}

// The floating header is outside the page layers. Hold the new controls until the
// outgoing page title has cleared their position, even on a slow first measure.
internal fun Modifier.pageHeader(motion: Transition<PageFrame>, page: PageFrame) = graphicsLayer {
    val from = motion.currentState
    val to = motion.targetState
    val fraction = (motion.playTimeNanos.toFloat() / motion.totalDurationNanos.coerceAtLeast(1L)).coerceIn(0f, 1f)
    alpha = when {
        from.page is AppDestination.Tab && page.page is AppDestination.Tab && to.page is AppDestination.Tab -> 1f
        from == to -> if (from == page) 1f else 0f
        to == page -> FastOutSlowInEasing.transform(((fraction - .28f) / .42f).coerceIn(0f, 1f))
        else -> 1f - (fraction * 3f).coerceAtMost(1f)
    }
}

private val pageEase = CubicBezierEasing(.23f, .74f, .23f, 1f)

@Composable
internal fun PageHost(
    transition: Transition<PageFrame>, stack: List<PageFrame>, modifier: Modifier,
    content: @Composable (AppDestination, Boolean) -> Unit,
) {
    val registry = remember { CoverRegistry() }
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1 else -1
    val from = transition.currentState
    val to = transition.targetState
    // Hold just the preceding page under a release. Preserve its measured
    // list and the exact source card while keeping it out of hit testing.
    val parent = remember(to) {
        if (to.coverId != null) stack.lastOrNull { it.page.key == to.parentKey } else null
    }
    val popping = from.depth > to.depth
    val tabs = from.page is AppDestination.Tab && to.page is AppDestination.Tab
    val layers = when {
        from.page.key == to.page.key -> listOfNotNull(parent, to)
        popping -> listOf(to, from)
        else -> listOf(from, to)
    }
    val child = if (popping) from else to
    val zoom = child.takeIf { it.coverId != null && it.parentKey == (if (popping) to else from).page.key }
    val spec: @Composable Transition.Segment<PageFrame>.() -> FiniteAnimationSpec<Float> = {
        val switching = initialState.page is AppDestination.Tab && targetState.page is AppDestination.Tab
        tween(if (switching) 240 else if (targetState.depth < initialState.depth) 310 else 360, easing = pageEase)
    }
    val expansion by transition.animateFloat(spec, label = "Cover size") { it.depth.toFloat() }
    LaunchedEffect(stack, from) {
        registry.retainPages(stack.mapTo(mutableSetOf()) { it.page.key } + from.page.key)
    }
    CoverHost(registry, modifier.fillMaxSize().clipToBounds(), zoom?.page?.key, zoom?.parentKey, zoom?.coverId,
        progress = { expansion - child.depth + 1f }) {
        CompositionLocalProvider(LocalPageMotion provides transition) {
            for (frame in layers) key(frame.page.key) {
                val position by transition.animateFloat(spec, label = "Page position") { top ->
                    when {
                        top.page.key == frame.page.key -> 0f
                        top.depth > frame.depth -> -1f
                        else -> 1f
                    }
                }
                val parked = from == to && frame != to
                val layer = Modifier.fillMaxSize()
                    .then(if (parked) Modifier.clearAndSetSemantics { } else Modifier)
                    .graphicsLayer {
                        val slide = when {
                            from == to -> 0f
                            zoom == null -> position
                            else -> {
                                val travel = coverTravel(expansion - child.depth + 1f)
                                if (frame == child) 1f - travel else -travel
                            }
                        }
                        val distance = if (tabs) .18f else if (slide < 0f) .24f else 1f
                        translationX = if (parked) -2f * size.width else slide * size.width * distance * direction
                        alpha = when {
                            parked -> 0f
                            tabs -> 1f - kotlin.math.abs(slide)
                            else -> 1f + minOf(slide, 0f) * .32f
                        }
                    }.background(MaterialTheme.colorScheme.background)
                CoverPageScope(registry, frame.page.key, layer) {
                    content(frame.page, frame == to)
                }
            }
        }
    }
}
