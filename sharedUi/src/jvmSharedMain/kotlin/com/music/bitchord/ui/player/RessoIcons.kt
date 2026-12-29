package com.music.bitchord.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.ui.components.menuAnchor

internal enum class RessoGlyph { Heart, Lyrics, Share, Download, Saved, Queue, More, Pause, Play, Back }

/** The controls on an adjacent page reflect that entry before it starts playing. */
data class ReelItem(
    val like: LikeStatus, val remote: Boolean, val downloaded: Boolean, val downloading: Boolean,
)

@Composable
internal fun RessoActions(
    item: ReelItem, actions: PlayerTrackActions?, toggleLike: () -> Unit, openLyrics: () -> Unit,
    openQueue: () -> Unit, openMenu: () -> Unit, reduced: Boolean, modifier: Modifier,
) {
    val liked = item.like == LikeStatus.LIKE
    val pulse = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    Row(modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        val onLike = {
            if (!reduced && !liked) scope.launch {
                pulse.animateTo(1.24f, tween(110))
                pulse.animateTo(1f, tween(170))
            }
            toggleLike()
        }
        RessoControl(RessoGlyph.Heart, if (liked) "Unlike" else "Like", onLike.takeIf { actions != null },
            Modifier.graphicsLayer { scaleX = pulse.value; scaleY = pulse.value },
            if (liked) Color(0xffff3055) else Color.White)
        RessoControl(RessoGlyph.Lyrics, "Lyrics", openLyrics.takeIf { actions != null })
        if (item.remote) {
            RessoControl(RessoGlyph.Share, "Share", actions?.share)
        }
        Spacer(Modifier.weight(1f))
        val soft = Color.White.copy(.82f)
        if (item.remote || item.downloaded) {
            RessoControl(if (item.downloaded) RessoGlyph.Saved else RessoGlyph.Download, when {
                item.downloaded -> "Downloaded"
                item.downloading -> "Downloading"
                else -> "Download"
            }, actions?.download.takeUnless { item.downloading || item.downloaded },
                Modifier.loadingPulse(item.downloading), soft)
        }
        RessoControl(RessoGlyph.Queue, "Queue", openQueue.takeIf { actions != null }, tint = soft)
        RessoControl(RessoGlyph.More, "More options", openMenu.takeIf { actions != null }, Modifier.menuAnchor(), soft)
    }
}

// Scale the paths independently of the 48dp touch targets.
@Composable
internal fun RessoControl(
    glyph: RessoGlyph, label: String, action: (() -> Unit)?, modifier: Modifier = Modifier, tint: Color = Color.White,
) {
    Box(modifier.size(48.dp).clip(CircleShape).semantics { contentDescription = label }
        .clickable(enabled = action != null, role = Role.Button) { action?.invoke() },
        contentAlignment = Alignment.Center) {
        val size = when (glyph) {
            RessoGlyph.Heart, RessoGlyph.Lyrics, RessoGlyph.Share -> 31.dp
            else -> 24.dp
        }
        RessoIcon(glyph, tint, Modifier.size(size))
    }
}

@Composable
internal fun RessoIcon(glyph: RessoGlyph, tint: Color, modifier: Modifier) {
    Canvas(modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        scale(size.width / 24f, pivot = Offset.Zero) {
            val stroke = Stroke(width = 1.55f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            when (glyph) {
                RessoGlyph.Heart -> drawPath(Path().apply {
                    moveTo(12f, 21.3f)
                    cubicTo(9f, 19.4f, 1.2f, 14f, 1.2f, 8.6f)
                    cubicTo(1.2f, 2.6f, 7.6f, .3f, 12f, 5.2f)
                    cubicTo(16.4f, .3f, 22.8f, 2.6f, 22.8f, 8.6f)
                    cubicTo(22.8f, 14f, 15f, 19.4f, 12f, 21.3f)
                    close()
                }, tint)
                RessoGlyph.Lyrics -> {
                    drawPath(Path().apply {
                        moveTo(12f, 2f)
                        cubicTo(6f, 2f, 1.8f, 6.3f, 1.8f, 12f)
                        cubicTo(1.8f, 18.1f, 6.1f, 22f, 12f, 22f)
                        lineTo(20f, 22f)
                        quadraticTo(22.2f, 22f, 22.2f, 19.8f)
                        lineTo(22.2f, 12f)
                        cubicTo(22.2f, 6.3f, 18f, 2f, 12f, 2f)
                    }, tint)
                    repeat(3) { drawCircle(Color.Black, 1.4f, Offset(7.2f + it * 4.8f, 12f), blendMode = BlendMode.Clear) }
                }
                RessoGlyph.Share -> drawPath(Path().apply {
                    moveTo(12f, 3.6f)
                    quadraticTo(12f, 1.5f, 14.1f, 3f)
                    lineTo(22.5f, 10.2f)
                    quadraticTo(24f, 11.5f, 22.4f, 12.8f)
                    lineTo(14f, 20f)
                    quadraticTo(12f, 21.5f, 12f, 19.1f)
                    lineTo(12f, 15.6f)
                    quadraticTo(5.8f, 15.6f, 1.9f, 20.3f)
                    quadraticTo(.3f, 21.7f, .8f, 18.8f)
                    quadraticTo(2f, 9.4f, 12f, 7f)
                    close()
                }, tint)
                RessoGlyph.Download, RessoGlyph.Saved -> drawPath(Path().apply {
                    if (glyph == RessoGlyph.Download) {
                        moveTo(12f, 2f); lineTo(12f, 15f)
                        moveTo(7f, 10f); lineTo(12f, 15f); lineTo(17f, 10f)
                    } else {
                        moveTo(5f, 9f); lineTo(10f, 14f); lineTo(19f, 4f)
                    }
                    moveTo(2f, 15f); quadraticTo(2f, 21f, 7f, 21f)
                    lineTo(17f, 21f); quadraticTo(22f, 21f, 22f, 15f)
                }, tint, style = stroke)
                RessoGlyph.Queue -> drawPath(Path().apply {
                    moveTo(2f, 4f); lineTo(21f, 4f)
                    moveTo(2f, 12f); lineTo(8f, 12f)
                    moveTo(2f, 20f); lineTo(8f, 20f)
                    moveTo(13f, 14f); lineTo(13f, 12f); quadraticTo(13f, 10f, 15f, 10f); lineTo(21f, 10f)
                    moveTo(19f, 8f); lineTo(21f, 10f); lineTo(19f, 12f)
                    moveTo(22f, 15f); lineTo(22f, 17f); quadraticTo(22f, 19f, 20f, 19f); lineTo(13f, 19f)
                    moveTo(15f, 17f); lineTo(13f, 19f); lineTo(15f, 21f)
                }, tint, style = stroke)
                RessoGlyph.More -> repeat(3) { drawCircle(tint, 1.7f, Offset(12f, 4.2f + it * 7.8f)) }
                RessoGlyph.Pause -> repeat(2) {
                    drawRoundRect(tint, Offset(4.5f + it * 10f, 3f), Size(5f, 18f), CornerRadius(1.4f))
                }
                RessoGlyph.Play -> drawPath(Path().apply {
                    moveTo(5f, 4.8f); quadraticTo(5f, 2f, 7.5f, 3.5f)
                    lineTo(20f, 10.5f); quadraticTo(22.5f, 12f, 20f, 13.5f)
                    lineTo(7.5f, 20.5f); quadraticTo(5f, 22f, 5f, 19.2f)
                    close()
                }, tint)
                RessoGlyph.Back -> drawPath(Path().apply {
                    moveTo(14f, 5f); lineTo(7f, 12f); lineTo(14f, 19f)
                }, tint, style = stroke)
            }
        }
    }
}
