package com.music.bitchord.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt

/** A small, reusable colour field gives the silk its soft edges without a full-card blur. */
private class Silk {
    val field = ImageBitmap(48, 64)
    private val canvas = Canvas(field)
    private val scope = CanvasDrawScope()
    private val fold = Path()
    private val rose = Brush.linearGradient(
        listOf(Color(0xFFED002D), Color(0xFFFF7999), Color(0xFFFFC3DA)), Offset.Zero, Offset(45f, 54f),
    )
    private val blush = Brush.linearGradient(
        0f to Color(0xFFFFA09A), .26f to Color(0xFFFFA0C3), .59f to Color(0xFFFF5D87),
        1f to Color(0xFFEA132D), start = Offset(34f, 2f), end = Offset(20f, 41f),
    )
    private val ribbon = Brush.linearGradient(
        listOf(Color(0xFFEB0017), Color(0xFFFF001C), Color(0xFFDC007B)), Offset(9f, 2f), Offset(43f, 18f),
    )
    private val lower = Brush.linearGradient(
        listOf(Color(0xFFFF668E), Color(0xFFFF405F), Color(0xFFFF8A9B)), Offset(21f, 34f), Offset(5f, 65f),
    )
    private val crest = Brush.linearGradient(
        listOf(Color(0xFFFF073B), Color(0xFFE00052), Color(0xFFF80068)), Offset(25f, 38f), Offset(47f, 14f),
    )
    private val light = Brush.radialGradient(
        listOf(Color(0xFFFFDFEB), Color.Transparent), Offset(52f, 58f), 31f,
    )

    fun render(target: DrawScope, phase: Float) {
        val x = 5f * wave(phase)
        val y = 3f * wave(phase, .07f)
        val z = 4f * wave(phase, .57f)
        scope.draw(target, target.layoutDirection, canvas, Size(48f, 64f)) {
            drawRect(rose)
            fold.reset()
            fold.moveTo(-4f, 11f + y)
            fold.cubicTo(18f, 25f, 25f + x, 0f, 38f, 2f + z)
            fold.quadraticTo(48f, 3f + z, 53f, -5f)
            fold.lineTo(53f, 66f)
            fold.lineTo(-4f, 66f)
            fold.close()
            drawPath(fold, blush)

            fold.reset()
            fold.moveTo(-6f, -5f)
            fold.lineTo(5f + x, -5f)
            fold.cubicTo(11f + x, -3f, 8f, 16f + y, 16f, 12f + y)
            fold.cubicTo(27f + x, 5f + y, 20f + x, 24f, 33f + x, 16f + z)
            fold.cubicTo(42f, 10f + z, 42f, 15f + z, 35f, 20f + z)
            fold.cubicTo(20f + x, 31f + y, 1f, 16f, -6f, -5f)
            fold.close()
            // Low-opacity passes feather the edges of each moving fold.
            for (i in -2..2) translate(top = i * .52f) { drawPath(fold, ribbon, alpha = .48f) }

            fold.reset()
            fold.moveTo(54f, 11f + z)
            fold.cubicTo(37f, 9f, 39f + x, 32f, 25f + x, 31f + y)
            fold.cubicTo(16f, 30f + y, 15f + x, 43f, 6f, 46f)
            fold.cubicTo(25f, 45f, 45f, 29f + z, 54f, 18f + z)
            fold.close()
            for (i in -3..3) translate(top = i * .91f) { drawPath(fold, crest, alpha = .33f) }

            fold.reset()
            fold.moveTo(-4f, 35f + y)
            fold.cubicTo(11f, 57f + z, 12f + x, 42f, 24f + x, 40f + z)
            fold.cubicTo(44f, 36f + z, 36f, 15f, 53f, 13f + y)
            fold.lineTo(53f, 70f)
            fold.lineTo(-4f, 70f)
            fold.close()
            for (i in -3..3) translate(top = i * .77f) { drawPath(fold, lower, alpha = .31f) }
            drawRect(light)
        }
    }
}

@Composable
internal fun NewMusicArt() {
    val phase by loopPhase(12_000)
    val silk = remember { Silk() }
    Canvas(Modifier.fillMaxSize().graphicsLayer()) {
        silk.render(this, phase)
        drawImage(silk.field, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
            filterQuality = FilterQuality.High)
    }
    CoverLettering("New\nMusic", centered = true)
}

@Composable
internal fun ReplayMixArt() {
    val phase by loopPhase(10_000)
    Spacer(Modifier.fillMaxSize().graphicsLayer().drawWithCache {
        val gold = Brush.verticalGradient(
            0f to Color(0xFFFFD500), .48f to Color(0xFFAB8400), 1f to Color(0xFF836600),
        )
        val shade = Brush.verticalGradient(listOf(Color(0x190F0300), Color(0x25352B00), Color(0x08140300)))
        onDrawBehind {
            drawRect(gold)
            val w = size.width
            val h = size.height
            // The vanishing point moves less than a single step, so the frames never cross.
            val dx = w * .044f * wave(phase)
            val dy = h * .041f * wave(phase, .25f)
            for (i in 0..8) {
                val t = i / 8f
                val side = w * (1.22f - .86f * t + .038f * wave(phase, -t * .5f))
                val center = Offset(w * .5f + dx * t, h * (.46f - t * .014f) + dy * t)
                drawRect(shade, center - Offset(side / 2, side / 2), Size(side, side))
            }
        }
    })
    CoverLettering("Replay\nMix", centered = false)
}

/** These are decorative wordmarks. The accessible, localized title lives in the card caption. */
@Composable
private fun CoverLettering(text: String, centered: Boolean) {
    BoxWithConstraints(Modifier.fillMaxSize().clearAndSetSemantics { }) {
        val typeSize = with(LocalDensity.current) { (maxWidth * if (centered) .197f else .14f).toSp() }
        Text(
            text,
            modifier = if (centered) Modifier.align(Alignment.Center).offset(y = -maxHeight * .032f)
                else Modifier.offset(x = maxWidth * .05f, y = maxHeight * .097f),
            style = MaterialTheme.typography.displayLarge.copy(
                fontSize = typeSize,
                lineHeight = typeSize * .99f,
                fontWeight = FontWeight.Bold,
                letterSpacing = typeSize * -.014f,
                textAlign = if (centered) TextAlign.Center else TextAlign.Start,
                shadow = Shadow(Color(0x241E0014), Offset(0f, 2f), 8f),
            ),
            color = Color.White,
        )
    }
}

@Composable
internal fun LikedMusicArt() {
    val phase by loopPhase(8_000)
    Spacer(Modifier.fillMaxSize().graphicsLayer().drawWithCache {
        val w = size.width
        val h = size.height
        val heart = Path().apply {
            moveTo(w * .50f, h * .68f)
            cubicTo(w * .44f, h * .62f, w * .14f, h * .49f, w * .14f, h * .35f)
            cubicTo(w * .14f, h * .19f, w * .39f, h * .15f, w * .50f, h * .29f)
            cubicTo(w * .61f, h * .15f, w * .86f, h * .19f, w * .86f, h * .35f)
            cubicTo(w * .86f, h * .49f, w * .56f, h * .62f, w * .50f, h * .68f)
            close()
        }
        val layers = listOf(
            2.70f to Brush.verticalGradient(listOf(Color(0xFF3F084F), Color(0xFFB10D62))),
            1.96f to Brush.linearGradient(listOf(Color(0xFF861372), Color(0xFFE82069))),
            1.48f to Brush.linearGradient(listOf(Color(0xFFFF4559), Color(0xFFCB0068))),
            1.06f to Brush.linearGradient(listOf(Color(0xFFFF9485), Color(0xFFFF174C))),
            .72f to Brush.linearGradient(listOf(Color(0xFFFE335B), Color(0xFFFFB09A))),
            .42f to Brush.linearGradient(listOf(Color(0xFFFFE5BD), Color(0xFFFF7F97))),
        )
        val pivot = Offset(w * .5f, h * .42f)
        onDrawBehind {
            drawRect(Color(0xFF810044))
            layers.forEachIndexed { index, (rest, brush) ->
                scale(rest + .078f * wave(phase, index * .095f), pivot) {
                    drawPath(heart, brush)
                }
            }
        }
    })
}

private val DiscColors = listOf(Color(0xFFA9AB81), Color(0xFFC7C5C6), Color(0xFFF2E3C8))

/** Vinyl centres also work when album art hasn't arrived or history is empty. */
@Composable
internal fun ArchiveDisc(index: Int) {
    Canvas(Modifier.fillMaxSize()) {
        val radius = size.minDimension / 2
        drawCircle(DiscColors[index])
        for (i in 1..8) drawCircle(Color.Black.copy(.06f), radius * (.38f + i * .066f),
            style = Stroke(width = radius * .008f))
        drawCircle(Color.Black.copy(.22f), radius * .32f)
        drawCircle(DiscColors[index], radius * .065f)
    }
}
