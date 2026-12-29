package com.music.bitchord.ui.player

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.*
import com.music.bitchord.ui.graphics.ColorUtils
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.durationMillis
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

// Distances are measured to the centre of the sheet grip. Keep the transport
// and the title on screen first, then fit the largest square in the free space.
internal class YouTubeLayout(width: Dp, height: Dp, top: Dp, safe: Dp) {
    val header = top + 24.dp
    val full = top + 78.dp
    val closed = height - 74.dp - (safe - 24.dp).coerceAtLeast(0.dp)
    val half = minOf(height * .592f, closed - 112.dp).coerceAtLeast(full + 80.dp)
    val play = closed - 70.5.dp
    val rail = play - 64.dp
    val title = rail - 138.dp
    private val available = (title - header - 58.dp).coerceAtLeast(0.dp)
    val cover = minOf(width - 40.dp, available, 520.dp).coerceAtLeast(1.dp)
    val coverTop = header + 24.dp + (title - header - 24.dp - cover) * .425f
    val halfPlay = half - 62.dp
    val halfTitle = halfPlay - 138.dp
    val hero = minOf(width, halfTitle + 75.dp)
}

// A restored, paused queue can have a position before Media3 reports
// the stream length. Prefer the measured duration as soon as it arrives.
internal fun playerDuration(measured: Long, song: Song, entry: Song?): Long =
    measured.takeIf { it > 0 } ?: song.durationMillis().takeIf { it > 0 }
        ?: entry?.takeIf { it.videoId == song.videoId }?.durationMillis() ?: 0L

internal fun playerTint(dominant: Color): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(dominant.toArgb(), hsl)
    hsl[1] *= .68f
    hsl[2] = .141f
    return Color(ColorUtils.HSLToColor(hsl))
}

internal enum class SheetStop { Player, Preview, Expanded }

internal class YouTubeSheet(
    private val layout: YouTubeLayout,
    private val density: Density,
    private val scope: CoroutineScope,
    private val reduced: Boolean,
) : NestedScrollConnection {
    private val anchors = with(density) {
        listOf(layout.closed.toPx(), layout.half.toPx(), layout.full.toPx())
    }
    private var motion: Job? = null
    private var gripPx by mutableFloatStateOf(anchors.first())
    private var scrolling = false
    val grip get() = with(density) { gripPx.toDp() }
    val preview get() = ((layout.closed - grip) / (layout.closed - layout.half)).coerceIn(0f, 1f)
    val expanded get() = ((layout.half - grip) / (layout.half - layout.full)).coerceIn(0f, 1f)
    var lyrics by mutableStateOf(false)
    var stop by mutableStateOf(SheetStop.Player)
        private set

    fun moveTo(to: SheetStop) {
        motion?.cancel()
        stop = to
        val target = anchors[to.ordinal]
        if (reduced) gripPx = target else motion = scope.launch {
            animate(gripPx, target, animationSpec = tween(310)) { value, _ -> gripPx = value }
        }
    }

    fun back() = moveTo(if (expanded > .5f) SheetStop.Preview else SheetStop.Player)

    fun drag(delta: Float): Float {
        motion?.cancel()
        val old = gripPx
        if (old == anchors.first() && delta < 0f) lyrics = false
        gripPx = (gripPx + delta).coerceIn(anchors.last(), anchors.first())
        return gripPx - old
    }

    fun settle(velocity: Float) {
        val speed = velocity / density.density
        val index = when {
            speed < -450f -> anchors.indexOfFirst { it < gripPx - 1f }.takeIf { it >= 0 } ?: 2
            speed > 450f -> anchors.indexOfLast { it > gripPx + 1f }.coerceAtLeast(0)
            else -> anchors.indices.minBy { abs(anchors[it] - gripPx) }
        }
        moveTo(SheetStop.entries[index])
    }

    // Lift a preview before scrolling its rows. On the return trip the list
    // gets first use of the drag until it reaches its beginning.
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput || available.y >= 0 || gripPx <= anchors.last()) return Offset.Zero
        scrolling = true
        return Offset(0f, drag(available.y))
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput || available.y <= 0) return Offset.Zero
        scrolling = true
        return Offset(0f, drag(available.y))
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (!scrolling) return Velocity.Zero
        scrolling = false
        settle(available.y)
        return Velocity(0f, available.y)
    }
}
