package com.music.bitchord.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricsSource
import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.LyricsProviderState
import com.music.bitchord.ui.haptics.rememberHaptics
import kotlinx.coroutines.delay
import kotlin.math.abs

internal class PlayerLyricData(
    val lines: List<LyricLine>?, val source: LyricsSource?, val states: Map<LyricsSource, LyricsProviderState>,
    val select: (LyricsSource) -> Unit, val unavailable: Boolean, val offsetOpen: Boolean,
    val dismissOffset: () -> Unit, val seek: (Long) -> Unit,
)

@Composable
internal fun YouTubeLyricsPanel(
    song: Song, lyrics: PlayerLyricData, transport: PlayerTransport, tint: Color, expanded: Float, safe: Dp,
    onProviders: () -> Unit,
) {
    val translation = rememberLyricsTranslation(song.videoId, lyrics.lines, lyrics.source, lyrics.unavailable,
        "Loading lyrics…", rememberHaptics())
    val lines = remember(translation.displayedLyrics) { translation.displayedLyrics.filterNot { it.isGap } }
    val offset by PlayerSettings.lyricsOffsetMs.collectAsStateWithLifecycle()
    val sync by PlayerSettings.syncedLyrics.collectAsStateWithLifecycle()
    val timed = remember(lines) { lines.any { it.timeMs > 0 } }
    val position = transport.position
    val current by remember(lines, position, offset, sync) {
        derivedStateOf {
            if (!timed || !sync) -1 else lines.indexOfLast { it.timeMs <= adjustedLyricsPosition(position.positionMs, offset) }
        }
    }
    val list = rememberLazyListState()
    val dragging by list.interactionSource.collectIsDraggedAsState()
    var manual by remember(song.videoId) { mutableStateOf(false) }
    LaunchedEffect(dragging) {
        if (dragging) manual = true else if (manual) {
            delay(3500)
            manual = false
        }
    }
    val density = LocalDensity.current
    val atTop = expanded == 1f
    LaunchedEffect(song.videoId, lines, current, manual, atTop) {
        if (!manual && lines.isNotEmpty()) {
            val index = current.coerceAtLeast(0)
            val inset = with(density) { if (atTop) 96.dp.roundToPx() else 48.dp.roundToPx() }
            if (translation.reduceMotion || abs(list.firstVisibleItemIndex - index) > 6) {
                list.scrollToItem(index, -inset)
            } else list.animateScrollToItem(index, -inset)
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().drawBehind {
        // Transparent at the seam so the live player gradient continues
        // through the grip, then falls away beneath the lyrics.
        drawRect(Brush.verticalGradient(0f to Color.Transparent, .36f to Color(0x990d0d0e), 1f to Color(0xe60d0d0e)))
        drawRect(Brush.radialGradient(listOf(tint.copy(.34f), tint.copy(0f)),
            Offset(size.width * .23f, size.height * .55f), size.width * .77f))
    }) {
        val height = maxHeight
        if (lines.isEmpty()) {
            Text(translation.status, Modifier.align(Alignment.Center).clickable(onClick = onProviders).padding(24.dp),
                color = Color.White.copy(.76f), style = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold))
        } else {
            LazyColumn(Modifier.fillMaxSize(), state = list,
                contentPadding = PaddingValues(top = 4.dp + 12.dp * expanded, bottom = height * .76f)) {
                itemsIndexed(lines) { index, line ->
                    val distance = abs(index - current)
                    val opacity = when {
                        !timed || !sync -> .93f
                        index == current -> 1f
                        distance <= 2 -> .31f
                        else -> .20f
                    }
                    val ink by animateColorAsState(Color.White.copy(opacity), tween(if (translation.reduceMotion) 0 else 240))
                    Text(line.text, Modifier.fillMaxWidth().clickable(enabled = timed) {
                        if (transport.locked) transport.blocked() else {
                            manual = false
                            lyrics.seek(adjustedLyricsSeekTarget(line.timeMs, offset))
                        }
                    }.padding(horizontal = 24.dp, vertical = 8.dp), color = ink,
                        style = TextStyle(fontSize = 23.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold))
                }
            }
        }
        LyricsActions(translation, lines, safe, onProviders, Modifier.align(Alignment.BottomCenter)
            .background(Brush.verticalGradient(0f to Color.Transparent, .38f to Color(0xd9101010), 1f to Color(0xb0101010))))
    }
}

@Composable
internal fun LyricsActions(
    translation: LyricsTranslationUi, lines: List<LyricLine>, safe: Dp, onProviders: () -> Unit, modifier: Modifier,
    topPadding: Dp = 42.dp,
) {
    val clipboard = LocalClipboardManager.current
    val busy = translation.translationState is LyricsTranslationUiState.Loading ||
        translation.romanizationState is LyricsTranslationUiState.Loading
    Column(modifier.fillMaxWidth().padding(bottom = maxOf(40.dp, safe + 8.dp), top = topPadding),
        horizontalAlignment = Alignment.CenterHorizontally) {
        if (busy) Text(translation.status, color = Color.White, style = TextStyle(fontSize = 12.sp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LyricAction(Icons.Rounded.ContentCopy, "Copy lyrics", enabled = lines.isNotEmpty()) {
                clipboard.setText(AnnotatedString(lines.joinToString("\n") { it.text }))
                PlayerPlatform.host.showMessage("Lyrics copied")
            }
            LyricAction(Icons.Rounded.Translate, "Translate", translation.showingTranslation, lines.isNotEmpty(),
                translation.toggleTranslation)
            LyricAction(Icons.Rounded.GTranslate, "Romanize", translation.showingRomanization, lines.isNotEmpty(),
                translation.toggleRomanization)
            LyricAction(Icons.Rounded.Refresh, "Change lyrics source", action = onProviders)
        }
    }
}

@Composable
private fun LyricAction(icon: ImageVector, label: String, active: Boolean = false, enabled: Boolean = true, action: () -> Unit) {
    Box(Modifier.size(56.dp, 36.dp).clip(CircleShape).background(Color.White.copy(if (active) .94f else .12f))
        .clickable(enabled = enabled, onClick = action), contentAlignment = Alignment.Center) {
        Icon(icon, label, Modifier.size(22.dp), if (active) Color.Black else Color.White.copy(if (enabled) 1f else .4f))
    }
}
