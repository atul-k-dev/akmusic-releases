package com.music.bitchord.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.toIntSize
import kotlinx.coroutines.flow.first
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.painter.Painter
import coil3.compose.AsyncImagePainter
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import java.util.concurrent.atomic.AtomicLong

internal data class Card(val page: String, val id: String, val slot: Long, val round: Boolean)
private val slots = AtomicLong()

// The same album can be visible on more than one shelf. Remember which copy
// was touched, including when the user tapped the title below it.
class CoverRegistry {
    private val visible = mutableMapOf<Card, LayoutCoordinates>()
    private val chosen = mutableMapOf<String, Card>()
    private var press = Offset.Zero

    fun observePress(modifier: Modifier) = modifier.pointerInput(this) {
        awaitEachGesture {
            press = awaitFirstDown(false, PointerEventPass.Initial).position
        }
    }

    internal fun place(page: String, id: String, slot: Long, round: Boolean, coordinates: LayoutCoordinates?) {
        val card = Card(page, id, slot, round)
        if (coordinates == null) visible.remove(card) else visible[card] = coordinates
    }

    fun retainPages(keys: Set<String>) { chosen.keys.retainAll(keys) }

    internal fun origin(page: String, parent: String, id: String): Card? {
        chosen[page]?.takeIf { it.page == parent && it.id == id }?.let { return it }
        val card = visible.entries.filter { (card, view) ->
            card.page == parent && card.id == id && view.isAttached
        }.minByOrNull { (_, view) ->
            val bounds = Rect(view.positionInRoot(), view.size.toSize())
            val nearest = Offset(press.x.coerceIn(bounds.left, bounds.right), press.y.coerceIn(bounds.top, bounds.bottom))
            (nearest - press).getDistanceSquared()
        }?.key ?: return null
        chosen[page] = card
        return card
    }
}

// Coordinates are relative to the page, so sliding the page does not also
// move the endpoints of its cover.
private class CoverPage(val registry: CoverRegistry, val key: String) {
    var root: LayoutCoordinates? = null
}
private val LocalCoverPage = staticCompositionLocalOf<CoverPage?> { null }
private val LocalZoom = staticCompositionLocalOf<State<CoverZoom?>?> { null }

// Keep the painter already loaded by Coil. A parked page's nested render
// nodes can be discarded, so they cannot be the only copy of the image.
class CoverArtwork internal constructor(
    internal val alignment: Alignment,
    internal val contentScale: ContentScale,
    internal val radius: Dp,
) {
    internal var painter by mutableStateOf<Painter?>(null)
    fun loaded(success: AsyncImagePainter.State.Success) {
        painter = success.painter
    }
}

@Composable
fun rememberCoverArtwork(
    model: Any?, alignment: Alignment = Alignment.Center,
    contentScale: ContentScale = ContentScale.Crop, radius: Dp = 0.dp,
): CoverArtwork = remember(model, alignment, contentScale, radius) {
    CoverArtwork(alignment, contentScale, radius)
}

private class LastCover {
    var painter: Painter? = null
    var framing: CoverArtwork? = null
}

private data class Endpoint(val bounds: Rect, val art: CoverArtwork)

// One position for the page and the overlay. Match the incoming velocity
// at the join and ease to zero before revealing the real header.
private const val LANDING = .97f
private const val JOIN = .88f

fun coverTravel(progress: Float): Float {
    if (progress <= JOIN) return progress.coerceAtLeast(0f)
    if (progress >= LANDING) return 1f
    val t = (progress - JOIN) / (LANDING - JOIN)
    val remaining = 1f - t
    return 1f - remaining * remaining * ((1f - JOIN) + t * (2f - LANDING - JOIN))
}

private class CoverZoom(
    val page: String, val card: Card, progress: () -> Float,
) {
    // Reveal the actual header, with its gradient and text, before the
    // overlay leaves. Only the overlay needs to update every frame.
    val showHeader by derivedStateOf { progress() >= LANDING && ready }
    fun opacity(fraction: Float) = if (showHeader) ((1f - fraction) / (1f - LANDING)).coerceIn(0f, 1f) else 1f
    var start by mutableStateOf<Endpoint?>(null)
    var end by mutableStateOf<Endpoint?>(null)
    val clip = Path()
    val ready get() = start != null && end != null && (start?.art?.painter != null || end?.art?.painter != null)

    fun place(hero: Boolean, page: CoverPage, view: LayoutCoordinates, art: CoverArtwork) {
        val root = page.root?.takeIf { it.isAttached } ?: return
        // A cropped hero scales around its center. Measure its viewport, not
        // the overscan outside it, and apply the crop once in paintArtwork.
        val size = view.size.toSize()
        val center = Offset(size.width / 2f, size.height / 2f)
        val rect = Rect(root.localPositionOf(view, center) - center, size)
        val visible = if (rect.overlaps(Rect(Offset.Zero, root.size.toSize()))) Endpoint(rect, art) else null
        if (hero) end = visible else start = visible
    }

    fun draw(scope: DrawScope, fraction: Float) = with(scope) {
        val progress = coverTravel(fraction)
        val source = start ?: return@with
        val target = end ?: return@with
        val small = source.art.painter
        val large = target.art.painter
        val bounds = lerp(source.bounds, target.bounds, progress)
        val startRadius = minOf(source.bounds.width, source.bounds.height) * (if (card.round) .5f else .065f)
        val radius = startRadius * (1f - progress) + target.art.radius.toPx() * progress
        clip.reset()
        clip.addRoundRect(RoundRect(bounds, CornerRadius(radius)))
        clipPath(clip) {
            val mix = if (small == null) 1f else ((progress - .35f) * 2f).coerceIn(0f, 1f)
            val header = large ?: small ?: return@clipPath
            if (small != null && mix < 1f) paintArtwork(small, source.art, bounds, 1f)
            if (mix > 0f) paintArtwork(header, target.art, bounds, mix)
        }
    }
}

private fun DrawScope.paintArtwork(painter: Painter, art: CoverArtwork, bounds: Rect, opacity: Float) {
    val image = painter.intrinsicSize.takeIf { it.isSpecified && it.width > 0f && it.height > 0f } ?: bounds.size
    if (bounds.isEmpty) return
    val scale = art.contentScale.computeScaleFactor(image, bounds.size)
    val size = Size(image.width * scale.scaleX, image.height * scale.scaleY)
    val offset = art.alignment.align(size.toIntSize(), bounds.size.toIntSize(), layoutDirection)
    withTransform({
        translate(bounds.left + offset.x, bounds.top + offset.y)
    }) {
        with(painter) { draw(size, alpha = opacity) }
    }
}

@Composable
fun CoverHost(
    registry: CoverRegistry, modifier: Modifier, page: String?, parent: String?, id: String?,
    progress: () -> Float, content: @Composable () -> Unit,
) {
    val zoom = if (page != null && parent != null && id != null) key(page, parent, id) {
        val latest by rememberUpdatedState(progress)
        remember { registry.origin(page, parent, id)?.let { CoverZoom(page, it) { latest() } } }
    } else null
    CompositionLocalProvider(LocalZoom provides rememberUpdatedState(zoom)) {
        Box(registry.observePress(modifier)) {
            content()
            if (zoom != null) Canvas(Modifier.matchParentSize().graphicsLayer { alpha = zoom.opacity(progress()) }) {
                zoom.draw(this, progress().coerceIn(0f, 1f))
            }
        }
    }
}

@Composable
fun CoverPageScope(registry: CoverRegistry, key: String, modifier: Modifier, content: @Composable () -> Unit) {
    val page = remember(registry, key) { CoverPage(registry, key) }
    CompositionLocalProvider(LocalCoverPage provides page) {
        Box(modifier.fillMaxSize().onPlaced { page.root = it }) { content() }
    }
}

@Composable
fun Modifier.coverSource(id: String?, artwork: CoverArtwork, round: Boolean = false): Modifier {
    val page = LocalCoverPage.current ?: return this
    if (id.isNullOrBlank()) return this
    val slot = rememberSaveable(id) { slots.incrementAndGet() }
    DisposableEffect(page, id, slot, round) {
        onDispose { page.registry.place(page.key, id, slot, round, null) }
    }
    return onGloballyPositioned { page.registry.place(page.key, id, slot, round, it) }
        .movingCover(page, Card(page.key, id, slot, round), artwork)
}

@Composable
fun Modifier.coverHero(artwork: CoverArtwork): Modifier {
    return movingCover(LocalCoverPage.current ?: return this, null, artwork)
}

@Composable
private fun Modifier.movingCover(page: CoverPage, card: Card?, artwork: CoverArtwork): Modifier {
    val current = LocalZoom.current ?: return this
    val zoom by remember(page, current, card) {
        derivedStateOf {
            current.value?.takeIf { if (card == null) it.page == page.key else it.card == card }
        }
    }
    val active = zoom
    val hero = card == null
    // Keep the displayed still until Coil has decoded its replacement.
    // The album response can replace the URL just as the overlay is removed.
    val preview = if (hero) remember(page) { LastCover() } else null
    if (active == null && preview == null) return this
    // The catalog can replace a square card with a different portrait image
    // after the page has opened. Dissolve the old framing only once the new
    // image is ready, without restarting the shared-element animation.
    val dissolve = if (preview != null) remember(artwork) {
        if (preview.painter != null) Animatable(1f) else null
    } else null
    if (dissolve != null) LaunchedEffect(dissolve) {
        snapshotFlow { artwork.painter }.first { it != null }
        dissolve.animateTo(0f, tween(240))
    }
    if (active != null) DisposableEffect(active, hero) {
        onDispose { if (hero) active.end = null else active.start = null }
    }
    val placed = if (active == null) this else onGloballyPositioned { active.place(hero, page, it, artwork) }
    return placed.drawWithContent {
        val remaining = if (active == null) dissolve?.value ?: 0f else 0f
        if (preview != null && remaining <= 0f) {
            val showing = artwork.painter ?: active?.start?.art?.painter
            if (showing != null) {
                preview.painter = showing
                preview.framing = artwork
            }
        }
        if (active == null || !active.ready || (hero && active.showHeader)) {
            val fallback = preview?.painter
            if (fallback != null && (artwork.painter == null || remaining > 0f)) {
                if (artwork.painter != null) drawContent()
                val bounds = Rect(Offset.Zero, size)
                val alpha = if (artwork.painter == null) 1f else remaining
                clipRect { paintArtwork(fallback, preview.framing ?: artwork, bounds, alpha) }
            } else {
                drawContent()
            }
        }
    }
}
