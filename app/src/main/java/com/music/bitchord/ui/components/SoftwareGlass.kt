package com.music.bitchord.ui.components

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.backdrop.backdrops.LayerBackdrop
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlin.math.roundToInt

fun isLiquidGlassAvailable(sdkInt: Int = Build.VERSION.SDK_INT) = sdkInt >= Build.VERSION_CODES.R

internal val LocalSoftwareGlass = staticCompositionLocalOf<SoftwareGlass?> { null }

// Android 11 has no RenderEffect. Share one small page-only sample across
// every pill. The dock itself is never part of the captured layer.
internal class SoftwareGlass {
    val invalidations = Channel<Unit>(Channel.CONFLATED)
    var image by mutableStateOf<ImageBitmap?>(null)
    var size by mutableStateOf(IntSize.Zero)
    var origin by mutableStateOf(Offset.Zero)

    fun invalidate() { invalidations.trySend(Unit) }
}

@Composable
internal fun CaptureGlass(glass: SoftwareGlass, page: LayerBackdrop, list: LazyListState) {
    val sample = rememberGraphicsLayer()
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val radius by AppSettings.glassBlur.collectAsStateWithLifecycle()
    val economy by AppSettings.glassPerformance.collectAsStateWithLifecycle()
    LaunchedEffect(glass, list) {
        snapshotFlow { list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset }
            .collect { glass.invalidate() }
    }
    LaunchedEffect(page, sample, density, direction, radius, economy) {
        glass.invalidate()
        for (event in glass.invalidations) {
            withFrameNanos { }
            val layer = page.graphicsLayer
            val size = layer.size
            if (size.width <= 0 || size.height <= 0 || layer.isReleased) continue
            val factor = if (economy) 12 else 8
            val small = IntSize((size.width / factor).coerceAtLeast(1), (size.height / factor).coerceAtLeast(1))
            val origin = page.layerCoordinates?.takeIf { it.isAttached }?.positionInWindow() ?: Offset.Zero
            try {
                sample.record(density, direction, small) {
                    scale(small.width.toFloat()/size.width, small.height.toFloat()/size.height, Offset.Zero) {
                        drawLayer(layer)
                    }
                }
                val pixels = sample.toImageBitmap().asAndroidBitmap()
                val bitmap = withContext(Dispatchers.Default) {
                    val r = (radius * density.density / factor).roundToInt()
                    blurPage(pixels, if (radius == 0) 0 else r.coerceAtLeast(1))
                }
                glass.size = size
                glass.origin = origin
                glass.image = bitmap.asImageBitmap()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: RuntimeException) {
                // A detached or lost render surface can be sampled again on the next draw.
                glass.image = null
            }
            delay(if (economy) 160 else 88)
        }
    }
}

// Separable sliding box filter. The source includes the opaque page background.
private fun blurPage(bitmap: Bitmap, radius: Int): Bitmap {
    val w = bitmap.width
    val h = bitmap.height
    val input = if (bitmap.config == Bitmap.Config.HARDWARE) bitmap.copy(Bitmap.Config.ARGB_8888, false) else bitmap
    if (radius == 0) return input
    val pixels = IntArray(w*h)
    val temp = IntArray(w*h)
    input.getPixels(pixels, 0, w, 0, 0, w, h)
    fun pass(src: IntArray, dst: IntArray, width: Int, height: Int) {
        val count = 2*radius + 1
        for (y in 0 until height) {
            val start = y*width
            var r = 0
            var g = 0
            var b = 0
            for (x in -radius until width) {
                val add = src[start + (x + radius).coerceAtMost(width-1)]
                r += (add shr 16) and 255
                g += (add shr 8) and 255
                b += add and 255
                if (x < 0) {
                    val left = src[start]
                    r += (left shr 16) and 255
                    g += (left shr 8) and 255
                    b += left and 255
                    continue
                }
                dst[x*height+y] = (255 shl 24) or ((r/count) shl 16) or ((g/count) shl 8) or (b/count)
                val remove = src[start + (x-radius).coerceAtLeast(0)]
                r -= (remove shr 16) and 255
                g -= (remove shr 8) and 255
                b -= remove and 255
            }
        }
    }
    repeat(2) {
        pass(pixels, temp, w, h)
        pass(temp, pixels, h, w)
    }
    return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
}

@Composable
internal fun Modifier.softwareGlass(tint: Color): Modifier {
    val glass = LocalSoftwareGlass.current
    var offset by remember { mutableStateOf(Offset.Zero) }
    return onGloballyPositioned { offset = it.positionInWindow() }.drawBehind {
        val page = glass?.image
        if (page != null) drawImage(page, dstOffset = (glass.origin - offset).round(), dstSize = glass.size)
        drawRect(if (page != null) tint else tint.copy(alpha = .85f))
    }
}
