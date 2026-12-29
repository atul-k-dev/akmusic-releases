package com.music.bitchord.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp

/** Shared by the Android window hosts and the Compose player. */
object IosSurface {
    val menu = RoundedCornerShape(24.dp).continuous(.6f)
    val card = RoundedCornerShape(30.dp).continuous(.6f)
    val menuItem = RoundedCornerShape(18.dp).continuous(.6f)
    val selection = RoundedCornerShape(20.dp).continuous(.6f)
    val grouped = RoundedCornerShape(26.dp).continuous(.6f)
    val menuWidth = 250.dp
    val alertWidth = 300.dp
    val inset = 8.dp

    fun scrim(dark: Boolean) = Color.Black.copy(if (dark) .32f else .16f)
    fun sheetScrim(dark: Boolean) = Color.Black.copy(if (dark) .36f else .18f)
    fun base(dark: Boolean) = if (dark) Color(0xFF1C1C1E) else Color.White
    fun glass(dark: Boolean) = if (dark) Color(0xFF242426) else Color(0xFFFCFCFD)
    fun secondary(dark: Boolean) = Color(0xFF767680).copy(if (dark) .24f else .12f)
    fun destructive(dark: Boolean) = if (dark) Color(0xFFFF4245) else Color(0xFFFF383C)
}

val LocalReduceMotion = compositionLocalOf { false }

@Composable
fun darkSurface() = MaterialTheme.colorScheme.background.luminance() < .5f

// Keep the shadow outside the clip. A cached mask follows the same continuous
// outline as the content, including on Android versions without RenderEffect.
fun Modifier.iosDepth(shape: Shape, dark: Boolean, large: Boolean = false): Modifier =
    dropShadow(shape, Shadow(
        radius = if (large) 16.dp else 12.dp,
        offset = DpOffset(0.dp, if (large) 5.dp else 3.dp),
        color = Color.Black.copy(if (dark) .18f else .12f),
    ))

@Composable
fun Modifier.iosPress(source: MutableInteractionSource, down: Float = .976f): Modifier {
    val pressed by source.collectIsPressedAsState()
    val reduced = LocalReduceMotion.current
    val progress = animateFloatAsState(
        if (pressed) 1f else 0f,
        if (pressed || reduced) tween(75) else spring(.88f, 730f),
        label = "controlPress",
    )
    return graphicsLayer {
        val p = progress.value
        if (!reduced) {
            scaleX = 1f - (1f - down) * p
            scaleY = scaleX
        }
        alpha = 1f - p.coerceIn(0f, 1f) * .15f
    }
}
