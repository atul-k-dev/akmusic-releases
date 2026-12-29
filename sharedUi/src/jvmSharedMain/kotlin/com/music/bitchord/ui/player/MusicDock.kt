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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import kotlinx.coroutines.*

private val SearchFieldHeight = 45.dp
private val SearchBottomGap = 8.dp

internal class Metrics(val screen: Dp, val height: Dp, val top: Dp, val safe: Dp, left: Dp, right: Dp) {
    // The reference is 1206 units across, including two 63-unit gutters.
    // Use one scale for the pills, their spacing, and the thumbnail's launch point.
    private val available = (screen - left - right).coerceAtLeast(1.dp)
    private val unit = minOf(available, 464.dp) / 1206
    val s = unit.value * 2.25f
    val shift = (left - right) / 2
    val width = unit * 1080
    val bar = (unit * 184).coerceAtLeast(48.dp)
    val player = (unit * 144).coerceAtLeast(40.dp)
    val gap = unit * 24
    val bottom = maxOf(8.dp, safe + 4.dp)
    val inset = unit * 22
    val rail = width - unit * 26 - bar
    val slot = (rail - gap * 2) / 4
    val selectionWidth = unit * 228
    val selectionHeight = bar - gap
    val cover = unit * 90
    val coverStart = unit * 48
    val total = bottom + bar + gap + player
    private val compactGap = unit * 42
    fun miniWidth(fold: Float) = (width - (inset + player + compactGap) * (2 * fold)).coerceAtLeast(player)
    fun dockBottom(fold: Float) = bottom + 2.dp * fold
    fun pillHeight(fold: Float) = bar + (player - bar) * fold
    fun railWidth(fold: Float) = rail + (player - rail) * fold
    fun miniTop(fold: Float) = height - dockBottom(fold) - player - (bar + gap) * (1 - fold)
}

@Composable
internal fun metrics(width: Dp, height: Dp): Metrics {
    val insets = WindowInsets.systemBars.union(WindowInsets.displayCutout).asPaddingValues()
    val left = insets.calculateLeftPadding(LayoutDirection.Ltr)
    val right = insets.calculateRightPadding(LayoutDirection.Ltr)
    val top = insets.calculateTopPadding()
    val bottom = insets.calculateBottomPadding()
    return remember(width, height, top, bottom, left, right) { Metrics(width, height, top, bottom, left, right) }
}

@Composable
fun dockHeight(width: Dp, height: Dp) = metrics(width, height).total

@Composable
internal fun Modifier.touchGlow(dark: Boolean, motion: DockMotion): Modifier {
    val scope = rememberCoroutineScope()
    val light = remember { Animatable(0f) }
    val spread = remember { Animatable(0f) }
    var finger by remember { mutableStateOf(Offset.Zero) }
    val color = if (dark) Color(0xFFF1F6FF) else Color(0xFF708ABD)
    return pointerInput(motion) {
        var release: Job? = null
        awaitEachGesture {
            val down = awaitFirstDown(false, PointerEventPass.Initial)
            release?.cancel()
            finger = down.position
            scope.launch {
                spread.snapTo(if (motion.reduced) .65f else .25f)
                if (!motion.reduced) spread.animateTo(1f, tween(430, easing = EaseOutCubic))
            }
            scope.launch { light.animateTo(1f, tween(65)) }
            do {
                val change = awaitPointerEvent(PointerEventPass.Initial).changes.first()
                finger = change.position
            } while (change.pressed)
            release = scope.launch {
                delay(65)
                light.animateTo(0f, tween(320, easing = EaseOutQuad))
            }
        }
    }.drawBehind {
        if (light.value > 0 && spread.value > 0) drawRoundRect(Brush.radialGradient(
            0f to color.copy(.34f), .25f to color.copy(.21f), .55f to color.copy(.1f), 1f to color.copy(0f),
            center = finger, radius = 80.dp.toPx() * spread.value,
        ), cornerRadius = CornerRadius(size.height / 2f), alpha = light.value)
    }
}

internal class DockPaint(val dark: Boolean, val haze: HazeState, val blur: Boolean, val solid: Boolean) {
    val ink = if (dark) Color.White else Color(0xFF181818)
    val playerInk = if (dark) Color.White else Color.Black
    val base = if (dark) Color(0xFF2B2B2E) else Color(0xFFFCFCFD)
    val rim = if (dark) Color(0xFF555559) else Color.White.copy(.92f)
    // Keep artwork visible under the dock while softening text between the controls.
    val fade = if (dark) Color.Black.copy(alpha = .60f) else
        Color.Black.copy(alpha = .14f).compositeOver(Color.White.copy(alpha = .54f))
}

val LocalDockGlass = staticCompositionLocalOf<@Composable () -> Modifier> { { Modifier } }

@Composable
internal fun Glass(paint: DockPaint, modifier: Modifier, mini: Boolean = false) {
    val fill = when {
        paint.blur -> {
            val tint = if (paint.dark) Color(0xFF3C3C40).copy(.56f)
                else paint.base.copy(if (mini) .29f else .78f)
            LocalDockGlass.current().background(tint)
        }
        !paint.dark && !paint.solid -> Modifier.background(paint.base.copy(alpha = .975f))
        else -> Modifier.background(paint.base)
    }
    val borderWidth = if (paint.dark) Dp.Hairline else if (mini) 1.25.dp else 1.dp
    Box(modifier.then(fill).border(borderWidth, paint.rim, CircleShape))
}

@Composable
private fun BoxScope.DockBackdrop(m: Metrics, motion: DockMotion, color: Color, modifier: Modifier) {
    val wash = remember(color) {
        Brush.verticalGradient(
            0f to color.copy(alpha = 0f),
            .16f to color.copy(alpha = color.alpha * .08f),
            .36f to color.copy(alpha = color.alpha * .44f),
            .58f to color.copy(alpha = color.alpha * .82f),
            .83f to color.copy(alpha = color.alpha * .95f),
            1f to color,
        )
    }
    // Keep the same amount of fade above the controls as the dock becomes a single search row.
    val feather = 36.dp
    val height = m.total + feather
    val searchHeight = m.safe + SearchBottomGap + SearchFieldHeight + feather
    Box(modifier.align(Alignment.BottomCenter).fillMaxWidth().height(height)
        .graphicsLayer {
            transformOrigin = TransformOrigin(.5f, 1f)
            val dockHeight = height - (m.bar + m.gap - 2.dp) * motion.playerFold
            scaleY = lerp(dockHeight, searchHeight, motion.edit.value) / height
            alpha = 1f - fadeAt(motion.expansion, 0f, .16f)
        }.background(wash))
}

@Composable
internal fun Modifier.dockButton(label: String, enabled: Boolean = true, action: () -> Unit): Modifier =
    semantics { contentDescription = label }.clickable(
        interactionSource = remember { MutableInteractionSource() }, indication = null,
        role = Role.Button, enabled = enabled, onClick = action,
    )

private val tabNames = listOf("Home", "Explore", "Ambient", "Library")

// Keep hit testing in the measured rail. A scale of zero on a graphics layer
// has no inverse, so a pointer cannot reliably be mapped back to its children.
@Composable
private fun RailTargets(
    modifier: Modifier, single: Boolean, selected: Int, onExpand: () -> Unit,
    onSelect: (Int) -> Unit, onReselect: () -> Unit,
) {
    if (single) {
        Box(modifier.dockButton("Show all tabs", action = onExpand))
    } else {
        Row(modifier.selectableGroup()) {
            tabNames.forEachIndexed { index, name ->
                val active = selected == index
                Box(Modifier.weight(1f).fillMaxHeight()
                    .semantics { contentDescription = name }
                    .selectable(active, interactionSource = remember { MutableInteractionSource() },
                        indication = null, role = Role.Tab, onClick = {
                            if (active) onReselect()
                            onSelect(index)
                        }))
            }
        }
    }
}

@Composable
fun MusicDock(
    motion: DockMotion, width: Dp, height: Dp, dark: Boolean, haze: HazeState, blur: Boolean, solid: Boolean,
    selected: Int, destination: Any?, onSelect: (Int) -> Unit, onReselect: () -> Unit,
    showSearchBar: Boolean, editing: Boolean, searchBar: @Composable () -> Unit,
    onShowTabs: () -> Unit, onClose: () -> Unit, onEdit: () -> Unit,
    notice: @Composable () -> Unit,
) {
    val m = metrics(width,height)
    val paint = remember(dark,haze,blur,solid) { DockPaint(dark,haze,blur,solid) }
    val accent = if (dark) androidx.compose.material3.MaterialTheme.colorScheme.primary else Color(0xFFF31636)
    LaunchedEffect(selected, destination, editing) { motion.direction.reset() }
    LaunchedEffect(showSearchBar, motion) {
        val target = if (showSearchBar) 1f else 0f
        if (motion.reduced) motion.search.snapTo(target)
        else motion.search.animateTo(target, tween(340, easing = EaseInOutCubic))
    }
    LaunchedEffect(editing, motion) {
        val target = if (editing) 1f else 0f
        if (motion.reduced) motion.edit.snapTo(target)
        else motion.edit.animateTo(target, tween(280, easing = EaseInOutCubic))
    }
    val ime = WindowInsets.ime
    val keyboardOffset = Modifier.offset {
        val lift = if (editing || motion.edit.value > 0f) {
            (ime.getBottom(this) - m.safe.roundToPx()).coerceAtLeast(0)
        } else 0
        IntOffset(0, -lift)
    }
    val edge = (m.screen - m.width) / 2
    val editWidth = minOf(m.screen - 64.dp, 520.dp).coerceAtLeast(1.dp)
    val editEdge = (m.screen - editWidth - 52.dp) / 2
    fun collapse() = motion.railCollapse
    val compact by remember(motion) { derivedStateOf { collapse() >= .999f } }
    val showField by remember(motion) { derivedStateOf { motion.fieldFraction > .16f } }
    val targets by remember(motion) { derivedStateOf { motion.railTargets } }
    val s = m.s
    val count = tabNames.size
    val slot = m.slot
    val compactTab = if (selected in 0 until count) selected else 1
    val activeSlot by animateFloatAsState(selected.coerceIn(0, count-1).toFloat(),
        if (motion.reduced) snap() else spring(dampingRatio = .84f, stiffness = 520f), label = "Active tab")
    val selection = if (dark) lerp(paint.ink, accent, .18f).copy(alpha = .19f) else Color(0xFFECECEF)
    // The artwork and its touch targets share the same measured bounds.
    fun Modifier.pillSize(search: Boolean) = layout { measurable, _ ->
        val fold = motion.fold.value
        val morph = motion.search.value
        val field = motion.fieldFraction
        val edit = motion.edit.value
        val normal = m.pillHeight(fold)
        val h = lerp(lerp(normal, SearchFieldHeight, field), SearchFieldHeight, edit).roundToPx()
        val w = if (search) {
            lerp(lerp(normal, m.width - m.inset * 2 - 56.dp, field), editWidth, edit)
        } else {
            lerp(m.railWidth(fold), lerp(normal, SearchFieldHeight, field), morph)
        }.roundToPx().coerceAtLeast(1)
        val child = measurable.measure(Constraints.fixed(w, h))
        layout(w, h) { child.place(0, 0) }
    }
    fun labelAlpha() = 1f - fadeAt(collapse(), 0f, LABEL_END)
    val textScale = with(LocalDensity.current) { 1f / fontScale.coerceAtMost(1f) }
    Box(Modifier.fillMaxSize().graphicsLayer {
        translationY = (m.bottom + m.bar + 24.dp).toPx() * fadeAt(motion.expansion,0f,.16f)
    }) {
        DockBackdrop(m, motion, paint.fade, keyboardOffset)
        Box(Modifier.align(Alignment.BottomCenter).offset {
            val fold = motion.fold.value
            IntOffset(0, -(m.dockBottom(fold) + m.pillHeight(fold) + (m.gap + m.player) * (1-fold)).roundToPx())
        }) { notice() }
        Box(keyboardOffset.align(Alignment.BottomCenter).absoluteOffset {
            val resting = lerp(m.dockBottom(motion.fold.value),
                m.bottom + m.bar + m.gap - SearchFieldHeight - SearchBottomGap, motion.fieldFraction)
            val bottom = lerp(resting, m.safe + SearchBottomGap, motion.edit.value)
            IntOffset(m.shift.roundToPx(), -bottom.roundToPx())
        }.fillMaxWidth().height(m.bar)) {
            @Composable fun Pill(modifier: Modifier, body: @Composable BoxScope.() -> Unit) {
                Box(modifier.clip(CircleShape)) {
                    Glass(paint, Modifier.matchParentSize())
                    Box(Modifier.fillMaxSize().touchGlow(dark,motion), contentAlignment = Alignment.Center, content = body)
                }
            }
            if (targets != RailMode.Hidden) Box(Modifier.align(Alignment.BottomStart).offset {
                IntOffset((edge + m.inset * collapse()).roundToPx(), 0)
            }.pillSize(search = false)) {
                // Only the artwork shrinks. Neither the changing clip nor the
                // editor animation is an ancestor of the tab buttons.
                Box(Modifier.fillMaxSize().clearAndSetSemantics {}.graphicsLayer {
                    alpha = 1f - fadeAt(motion.edit.value, 0f, EDIT_HANDOFF)
                    scaleX = alpha
                    scaleY = alpha
                }.clip(CircleShape), contentAlignment = Alignment.Center) {
                    Glass(paint, Modifier.matchParentSize())
                    if (!compact) {
                        // Carry the current glyph into the compact circle as its
                        // siblings fade. Keep the same slot centres throughout.
                        Box(Modifier.requiredSize(m.rail, m.bar)
                            .offset { IntOffset((slot * ((1.5f - compactTab) * collapse())).roundToPx(), 0) }) {
                            if (selected < count) Box(Modifier.align(Alignment.CenterStart)
                                .offset { IntOffset((m.gap + (slot - m.selectionWidth) / 2 + slot * activeSlot).roundToPx(), 0) }
                                .size(m.selectionWidth, m.selectionHeight).graphicsLayer { alpha = labelAlpha() }
                                .background(selection, CircleShape))
                            Row(Modifier.fillMaxSize().padding(horizontal = m.gap)) {
                                repeat(count) { i ->
                                    val active = selected == i
                                    val color = if (active) accent else paint.ink
                                    Column(Modifier.weight(1f).fillMaxHeight().graphicsLayer {
                                        alpha = if (i == compactTab) 1f else labelAlpha()
                                    }.padding(top = (1.5f*s).dp), horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center) {
                                        TabGlyph(i,color,Modifier.size((40*s).dp,(36*s).dp)
                                            .offset { IntOffset(0, (8.25f*s*collapse()).dp.roundToPx()) })
                                        Text(tabNames[i],Modifier.padding(top = (2*s).dp).graphicsLayer { alpha = labelAlpha() },color,maxLines = 1,
                                            style = TextStyle(fontSize = (13.5f*s*textScale).sp,lineHeight = (16*s*textScale).sp,letterSpacing = .22.sp,
                                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium))
                                    }
                                }
                            }
                        }
                    } else {
                        TabGlyph(compactTab, if (selected == 4) paint.ink else accent,
                            Modifier.size((40*s).dp,(36*s).dp))
                    }
                }
                RailTargets(Modifier.matchParentSize().touchGlow(dark, motion), targets == RailMode.Expand, selected,
                    onExpand = {
                        motion.direction.expand()
                        if (showSearchBar && !editing) onShowTabs()
                    },
                    onSelect = onSelect, onReselect = onReselect,
                )
            }
            Pill(Modifier.align(Alignment.BottomEnd).offset {
                val right = lerp(edge + m.inset * collapse(), editEdge + 52.dp, motion.edit.value)
                IntOffset(-right.roundToPx(), 0)
            }.pillSize(search = true)) {
                val muted = if (dark) Color(0xffb3b3b8) else Color(0xff7d7d82)
                Box(Modifier.fillMaxSize().then(if (editing) Modifier else Modifier.dockButton("Search") {
                    motion.direction.expand()
                    if (showSearchBar) onEdit() else onSelect(4)
                })) {
                    // Keep one magnifier throughout tab selection, folding and keyboard focus.
                    TabGlyph(4, if (showField) muted else paint.ink,
                        Modifier.align(Alignment.CenterStart).layout { measurable, constraints ->
                            val progress = motion.fieldFraction
                            val w = lerp((44*s).dp, 21.dp, progress)
                            val child = measurable.measure(Constraints.fixed(w.roundToPx(), (w * .9f).roundToPx()))
                            val start = lerp((constraints.maxHeight.toDp() - w) / 2, 11.dp, progress)
                            layout(child.width, child.height) { child.placeRelative(start.roundToPx(), 0) }
                        })
                    if (showField || editing) Box(Modifier.fillMaxSize().graphicsLayer {
                        alpha = fadeAt(motion.fieldFraction, .38f, .95f)
                    }) { searchBar() }
                }
            }
            if (targets == RailMode.Hidden) Pill(Modifier.align(Alignment.BottomEnd).offset(x = -editEdge)
                .size(SearchFieldHeight).dockButton("Cancel search", enabled = editing, action = onClose)
                .graphicsLayer {
                    alpha = fadeAt(motion.edit.value, EDIT_HANDOFF, 1f)
                    scaleX = alpha
                    scaleY = alpha
                }) {
                Canvas(Modifier.size(15.dp)) {
                    drawLine(paint.ink, Offset.Zero, Offset(size.width, size.height), 1.9.dp.toPx(), StrokeCap.Round)
                    drawLine(paint.ink, Offset(size.width, 0f), Offset(0f, size.height), 1.9.dp.toPx(), StrokeCap.Round)
                }
            }
        }
    }
}
