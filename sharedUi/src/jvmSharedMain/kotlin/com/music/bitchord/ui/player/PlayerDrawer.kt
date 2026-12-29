package com.music.bitchord.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.cancel
import com.music.bitchord.ui.components.DrawerBar
import com.music.bitchord.ui.components.DrawerHandle
import com.music.bitchord.ui.components.DrawerStyle
import com.music.bitchord.ui.components.IosSurface
import com.music.bitchord.ui.components.LocalReduceMotion
import com.music.bitchord.ui.components.drawerPanel
import com.music.bitchord.ui.utils.containSheetGestures
import dev.chrisbanes.haze.HazeState
import org.jetbrains.compose.resources.stringResource

/**
 * The widest the drawer itself gets, however wide the window behind it is.
 *
 * Full-bleed it is fine on a phone and wrong on a tablet: the rows inside are a
 * label and a radio mark, so stretched across a landscape window each one is a
 * word at the far left, a mark at the far right and a hand's width of nothing
 * between them. Matches Material's own [BottomSheetDefaults.SheetMaxWidth], so
 * this drawer and the sheets the rest of the app puts up at the M3 default
 * settle at the same width instead of at two.
 *
 * No effect on a phone, which is narrower than this everywhere it runs.
 */
internal val DRAWER_MAX_WIDTH = 640.dp

/**
 * How much of its own height the drawer has to be dragged before letting go
 * dismisses it rather than springing back. A quarter is enough to be a decision
 * and little enough that a flick reads as one.
 */
private const val DISMISS_DRAG_FRACTION = 0.25f

/** Player sheets share the phone drawer frame and keep their own drag and frost behaviour. */
@Composable
fun PlayerDrawer(
    hazeState: HazeState,
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    /**
     * The tallest the drawer grows before its rows scroll. Most drawers are a
     * list and want the cap; one whose actions sit at the bottom — the lyrics
     * share — asks for more so they are on screen without a scroll.
     */
    maxHeight: Dp = 560.dp,
    large: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {

    // How far the drawer has been dragged down, in pixels. Released, it either
    // springs back or goes — see [DISMISS_DRAG_FRACTION].
    var drag by remember { mutableFloatStateOf(0f) }
    var height by remember { mutableIntStateOf(0) }
    val reduced = LocalReduceMotion.current
    val travel = remember { Animatable(0f) }
    val dismiss by rememberUpdatedState(onDismiss)
    var closing by remember { mutableStateOf(false) }
    val close = { closing = true }
    PlayerBackHandler(enabled = true, onBack = close)
    LaunchedEffect(closing, reduced) {
        if (closing) {
            travel.animateTo(0f, tween(if (reduced) 90 else 195))
            dismiss()
            closing = false
        } else {
            travel.animateTo(1f, if (reduced) tween(95) else spring(.88f, 460f))
        }
    }
    // Track the pointer directly. Animate only the return from an incomplete pull.
    val offset by animateFloatAsState(
        drag, if (drag > 0f || reduced) snap() else spring(.84f, 530f),
        label = "playerDrawerOffset",
    )

    // The drawer's rows scroll, and that scroll takes the finger before the
    // drag detector below ever sees it. So a pull down past the top of the
    // list moves the drawer itself — the way a sheet with a list in it
    // behaves — and pushing back up returns it before the list scrolls again.
    // Everything left over is kept here rather than handed on to the player's
    // sheet, which would otherwise be dragged down along with the drawer.
    //
    // Only where scrolling is dragging, though: see [drawerFollowsListScroll].
    // Where it is not, the connection is left off entirely and the drawer
    // answers to its own drag alone, because a scroll leftover means something
    // else there and must not be read as a pull.
    val dismissOnRelease: () -> Unit = {
        if (height > 0 && drag > height * DISMISS_DRAG_FRACTION) close() else drag = 0f
    }
    val drawerScroll = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (drag <= 0f || available.y >= 0f) return Offset.Zero
                val used = available.y.coerceAtLeast(-drag)
                drag += used
                return Offset(0f, used)
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0f) drag += available.y
                // Upward leftover is taken only as far as the drawer has already
                // been dragged. Returning all of it would hand the player sheet
                // — the very thing this connection is here to keep clear — the
                // gesture meant to undo the drag, and the drawer would have no
                // way back to where it started, because a list resting on its
                // top consumes nothing and so never produces a pre-scroll to
                // give back.
                if (drag > 0f && available.y < 0f) {
                    val used = available.y.coerceAtLeast(-drag)
                    drag += used
                    return Offset(0f, used)
                }
                return available
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (drag <= 0f) return Velocity.Zero
                dismissOnRelease()
                return available
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity) = available
        }
    }

    Box(
        modifier = modifier.fillMaxSize().containSheetGestures(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Box(
            Modifier.matchParentSize().graphicsLayer {
                val distance = offset / height.coerceAtLeast(1)
                alpha = (travel.value * (1f - distance)).coerceIn(0f, 1f)
            }.background(IosSurface.sheetScrim(true))
                .clickable(remember { MutableInteractionSource() }, null, onClick = close),
        )
        Column(
            modifier = Modifier
                .widthIn(max = DRAWER_MAX_WIDTH)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(IosSurface.inset)
                .heightIn(max = maxHeight)
                .onSizeChanged { height = it.height }
                .graphicsLayer {
                    val progress = travel.value
                    translationY = if (reduced) offset else
                        offset + (size.height + 100.dp.toPx() - offset) * (1f - progress)
                    alpha = if (reduced) progress.coerceIn(0f, 1f) else 1f
                }
                .drawerPanel(dark = true, large = large)
                .then(if (large) Modifier else Modifier.playerMenuSurface(
                    DrawerStyle.panel, hazeState, slabAlpha = .90f, fill = DrawerStyle.surface(true),
                ))
                .then(if (drawerFollowsListScroll) Modifier.nestedScroll(drawerScroll) else Modifier)
                .pointerInput(height) {
                    detectVerticalDragGestures(
                        onDragEnd = dismissOnRelease,
                        onDragCancel = { drag = 0f },
                    ) { _, delta ->
                        drag = (drag + delta).coerceAtLeast(0f)
                    }
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            DrawerHandle(dark = true)
            DrawerBar(title, stringResource(Res.string.cancel), close, dark = true)
            Column(
                Modifier.fillMaxWidth().padding(horizontal = DrawerStyle.gutter)
                    .padding(bottom = DrawerStyle.gutter)
                    .then(if (large) Modifier else Modifier.clip(DrawerStyle.group))
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                content = content,
            )
        }
    }
}
