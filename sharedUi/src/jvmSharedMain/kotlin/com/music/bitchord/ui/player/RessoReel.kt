package com.music.bitchord.ui.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.lifecycle.compose.collectAsStateWithLifecycle

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.*
import coil3.compose.AsyncImage
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt

/** Indices stay tied to queue entries, including repeated copies of a song. */
internal class ReelOrder(val count: Int, repeatAll: Boolean) {
    private val extra = if (repeatAll && count > 1) 1 else 0
    val pages = count + extra * 2
    fun page(index: Int) = index + extra
    fun track(page: Int) = (page - extra + count) % count

    /** For a repeat boundary, slide through the neighbouring copy, then
     * silently rebase to the real queue entry. A settled drag needs no slide. */
    fun transitionPage(from: Int, index: Int): Int {
        if (from !in 0 until pages || track(from) == index) return page(index)
        if (from + 1 < pages && track(from + 1) == index) return from + 1
        if (from > 0 && track(from - 1) == index) return from - 1
        return page(index)
    }
}

@Composable
internal fun RessoReel(
    stage: PlayerStage, layout: RessoLayout, song: Song, queue: PlayerQueueActions, transport: PlayerTransport,
    enabled: Boolean, reduced: Boolean, select: (Int, Song) -> Unit,
    collapse: State<Float>, queueProgress: State<Float>, burst: Int, doubleLike: () -> Unit,
    content: @Composable (Song, Boolean) -> Unit,
) {
    val m = stage.m
    val entries = queue.songs.takeIf { queue.index in it.indices } ?: listOf(song)
    val index = queue.index.coerceIn(entries.indices)
    val order = ReelOrder(entries.size, transport.repeat == 2)
    val active = order.page(index)
    val pager = rememberPagerState(initialPage = active) { order.pages }
    val latestSelect by rememberUpdatedState(select)
    val latestTracks by rememberUpdatedState(entries)
    val locked by rememberUpdatedState(transport.locked)
    val onBlocked by rememberUpdatedState(transport.blocked)
    val ready by rememberUpdatedState(enabled && !queue.pending)
    var warm by remember { mutableStateOf(false) }
    LaunchedEffect(stage.motion, enabled) {
        if (enabled) {
            snapshotFlow { stage.progress }.first { it >= .999f }
            delay(160)
            warm = true
        } else warm = false
    }
    // The pager follows external playback changes too. Only a settled user
    // swipe sends a seek, never an intermediate page of a drag or a rebase.
    LaunchedEffect(pager, active, song.videoId, song.queueEntryId, order.pages, enabled) {
        val from = pager.currentPage
        val destination = order.transitionPage(from, index)
        val adjacent = kotlin.math.abs(destination - from) == 1
        // Playback can advance on its own. Keep the swipe observer detached
        // until this motion (including any repeat rebase) has finished.
        if (enabled && !reduced && stage.progress >= .999f && adjacent &&
            from in 0 until order.pages && order.track(from) != index) {
            // A finger can take over a running animation. Cancel just its child
            // job so the observer below still handles the next settled page.
            coroutineScope {
                launch { pager.animateScrollToPage(destination,
                    animationSpec = tween(420, easing = FastOutSlowInEasing)) }
            }
        }
        if ((!enabled || !pager.isScrollInProgress) &&
            (pager.currentPage != active || pager.currentPageOffsetFraction != 0f)) {
            pager.scrollToPage(active)
        }
        if (!enabled) return@LaunchedEffect
        snapshotFlow { if (pager.isScrollInProgress) null else pager.settledPage }.filterNotNull().collectLatest { page ->
            if (page == active || page !in 0 until order.pages) return@collectLatest
            val target = order.track(page)
            if (ready && !locked) {
                latestTracks.getOrNull(target)?.let { latestSelect(target, it) }
                // The player normally confirms on the next frame, cancelling
                // this effect. Recover if the queue changed during the swipe.
                delay(1150)
            } else if (locked) onBlocked()
            if (reduced) pager.scrollToPage(active) else pager.animateScrollToPage(active)
        }
    }
    VerticalPager(
        state = pager,
        modifier = Modifier.fillMaxSize(),
        overscrollEffect = null,
        userScrollEnabled = enabled && !queue.pending,
        beyondViewportPageCount = if (warm) 1 else 0,
        flingBehavior = PagerDefaults.flingBehavior(
            state = pager, snapPositionalThreshold = .24f,
            snapAnimationSpec = tween(if (reduced) 0 else 285, easing = FastOutSlowInEasing),
        ),
    ) { page ->
        val current = page == active
        val entry = if (current) song else entries.getOrNull(order.track(page)) ?: return@VerticalPager
        key(entry.videoId, entry.queueEntryId) {
            val art = if (current) stage.art else rememberPlayerArtwork(rememberRemoteArtworkUrl(entry))
            val blur = rememberFullArtworkBlurImage(art.url, ART_PX)
            // A page owns every pixel including its background and transport.
            // The dock is still the outer gesture owner during open and close.
            Box(Modifier.fillMaxSize().clipToBounds().combinedClickable(
                interactionSource = remember { MutableInteractionSource() }, indication = null,
                enabled = enabled && current, role = Role.Button,
                onClickLabel = if (transport.playing) "Pause" else "Play",
                onClick = { if (!transport.loading) transport.toggle() }, onDoubleClick = doubleLike,
            )) {
                RessoBackdrop(blur, layout, Modifier.fillMaxSize().graphicsLayer {
                    alpha = fadeAt(stage.progress, 0f, .52f)
                })
                // Both panels reveal the same pre-blurred sleeve, including on Android 11.
                Box(Modifier.fillMaxSize().graphicsLayer {
                    alpha = (collapse.value + queueProgress.value).coerceAtMost(1f) * .40f
                }.background(Color.Black))
                val video = current && stage.motion.mounted && showsMusicVideo(entry)
                val aspect = if (video) PlayerPlatform.host.musicVideoAspect.collectAsStateWithLifecycle().value else 1f
                var rendered by remember(video) { mutableStateOf(false) }
                val videoBlend = animateFloatAsState(
                    if (video && rendered) 1f else 0f,
                    tween(if (reduced) 0 else 320), label = "Resso video edges",
                )
                val side = layout.cover
                val start = (m.screen - side) / 2
                Box(Modifier.graphicsLayer {
                    // Transform around the screen origin, leaving dock coordinates intact.
                    val t = collapse.value
                    alpha = 1f - queueProgress.value
                    val ratio = 54.dp / side
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = 1f + t * (ratio - 1f)
                    scaleY = scaleX
                    translationX = (48.dp - start * ratio).toPx() * t
                    translationY = (m.top + 3.dp - layout.coverTop * ratio).toPx() * t
                }.playerCoverPlacement(stage, side, start, layout.coverTop, side, 0.dp)
                    .graphicsLayer {
                        val t = collapse.value
                        clip = t > 0f
                        shape = RoundedCornerShape(side * (.14f * t))
                    }
                    .ressoEdgeFade(aspect, videoBlend) {
                        fadeAt(stage.progress, .48f, 1f) * (1f - collapse.value)
                    }, contentAlignment = Alignment.Center) {
                    if (!art.loaded) PlayerGlyph(Glyph.Notes, Modifier.fillMaxSize(.28f), Color.White.copy(.38f))
                    AsyncImage(art.request, entry.title, Modifier.fillMaxSize().graphicsLayer {
                        alpha = 1f - videoBlend.value * (1f - collapse.value)
                    }, onState = art::onState,
                        contentScale = ContentScale.Crop)
                    if (video) MusicVideoSurface(
                        entry.videoId,
                        Modifier.fillMaxSize().graphicsLayer { alpha = 1f - collapse.value },
                        onRenderedChanged = { rendered = it },
                    )
                    if (current && burst > 0) RessoHeartBurst(burst, reduced)
                }
                Box(Modifier.fillMaxSize().graphicsLayer {
                    alpha = fadeAt(stage.progress, .58f, .91f)
                }) { content(entry, current) }
            }
        }
    }
}

// The video is fitted inside a square. Its visible edges depend on the decoded frame.
internal fun Modifier.ressoEdgeFade(
    aspect: Float,
    videoBlend: State<Float>,
    reveal: () -> Float,
): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithCache {
        val clear = Color.Transparent
        val white = Color.White
        fun mask(inset: Float) = Brush.verticalGradient(
            0f to white, .035f to white.copy(.88f), .095f to white.copy(.32f),
            .17f to clear, .81f to clear, .90f to white.copy(.26f),
            .97f to white.copy(.88f), 1f to white,
            startY = inset, endY = size.height - inset,
        )
        val sleeve = mask(0f)
        val frameHeight = (size.width / aspect.coerceAtLeast(.01f)).coerceAtMost(size.height)
        val frame = if (frameHeight < size.height) mask((size.height - frameHeight) / 2f) else sleeve
        val dim = Brush.verticalGradient(
            0f to Color.Black.copy(.33f), .30f to Color.Black.copy(.19f),
            .68f to Color.Black.copy(.14f), 1f to Color.Black.copy(.32f),
        )
        onDrawWithContent {
            drawContent()
            val progress = reveal()
            val blend = videoBlend.value
            if (blend < 1f) {
                drawRect(dim, alpha = progress * (1f - blend))
                drawRect(sleeve, alpha = progress * (1f - blend), blendMode = BlendMode.DstOut)
            }
            if (blend > 0f) drawRect(frame, alpha = progress * blend, blendMode = BlendMode.DstOut)
        }
    }

@Composable
private fun RessoHeartBurst(burst: Int, reduced: Boolean) {
    val progress = remember { Animatable(1f) }
    LaunchedEffect(burst) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(if (reduced) 320 else 660, easing = androidx.compose.animation.core.LinearEasing))
    }
    RessoIcon(RessoGlyph.Heart, Color(0xffff3055), Modifier.size(96.dp).graphicsLayer {
        val p = progress.value
        alpha = (if (reduced) 1f else fadeAt(p, 0f, .12f)) * (1f - fadeAt(p, .62f, 1f))
        if (!reduced) {
            scaleX = .4f + .78f * fadeAt(p, 0f, .27f) - .18f * fadeAt(p, .27f, .50f)
            scaleY = scaleX
            translationY = -22.dp.toPx() * fadeAt(p, .46f, 1f)
            rotationZ = -9f * (1f - fadeAt(p, 0f, .44f))
        }
    })
}

@Composable
private fun RessoBackdrop(blur: ImageBitmap?, layout: RessoLayout, modifier: Modifier) {
    // Extend the top and bottom colours separately. A single centre-cropped
    // backdrop loses the edge colours, especially on tall narrow phones.
    Canvas(modifier.background(Color(0xff252427))) {
        if (blur == null) return@Canvas
        val edge = (blur.height * .16f).roundToInt().coerceAtLeast(1)
        val top = layout.coverTop.roundToPx()
        val bottom = layout.coverBottom.roundToPx()
        val w = size.width.roundToInt()
        fun band(y: Int, h: Int, from: Int, to: Int) {
            if (to <= from) return
            drawImage(blur, IntOffset(0, y), IntSize(blur.width, h),
                IntOffset(0, from), IntSize(w, to - from), filterQuality = FilterQuality.Low)
        }
        val a = top + (bottom - top) / 7
        val b = bottom - (bottom - top) / 7
        band(0, edge, 0, a)
        band(edge, blur.height - 2 * edge, a, b)
        band(blur.height - edge, edge, b, size.height.roundToInt())
        drawRect(Brush.verticalGradient(
            0f to Color.Black.copy(.36f), .22f to Color.Black.copy(.38f),
            .38f to Color.Black.copy(.23f), .62f to Color.Black.copy(.22f),
            .76f to Color.Black.copy(.39f), 1f to Color.Black.copy(.70f),
        ))
    }
}
