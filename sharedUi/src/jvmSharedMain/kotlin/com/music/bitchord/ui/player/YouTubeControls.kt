package com.music.bitchord.ui.player

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.playback.PlaybackPosition
import com.music.bitchord.playback.BACK_RESTARTS_AFTER_MS
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics

internal class PlayerTransport(
    val playing: Boolean, val loading: Boolean, val position: PlaybackPosition, val duration: Long,
    val hasPrevious: Boolean, val hasNext: Boolean, val repeat: Int, val shuffled: Boolean,
    val locked: Boolean, val toggle: () -> Unit, val previous: () -> Unit, val next: () -> Unit,
    val cycleRepeat: () -> Unit, val shuffle: () -> Unit, val seek: (Float) -> Unit, val blocked: () -> Unit,
) {
    fun allowed(action: () -> Unit): () -> Unit = if (locked) blocked else action
}

@Composable
internal fun YouTubeIcon(
    icon: ImageVector, description: String, action: (() -> Unit)?, modifier: Modifier = Modifier,
    size: Dp = 24.dp, active: Boolean = false,
) {
    Box(modifier.size(48.dp).clip(CircleShape)
        .clickable(enabled = action != null, role = Role.Button) { action?.invoke() },
        contentAlignment = Alignment.Center) {
        Icon(icon, description, Modifier.size(size), if (action != null) Color.White else Color.White.copy(.38f))
        if (active) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp)
            .size(4.dp).background(Color.White, CircleShape))
    }
}

@Composable
internal fun VersionSwitch(video: Boolean, switching: Boolean, toggle: (() -> Unit)?) {
    Row(Modifier.size(96.dp, 36.dp).clip(CircleShape).background(Color.Black.copy(.19f))
        .padding(2.dp).loadingPulse(switching)) {
        listOf(false, true).forEach { option ->
            val selected = video == option
            Box(Modifier.weight(1f).fillMaxHeight().clip(CircleShape)
                .background(Color.White.copy(if (!selected) 0f else if (toggle == null) .045f else .16f))
                .semantics { this.selected = selected }
                .clickable(enabled = toggle != null && !selected) { toggle?.invoke() },
                contentAlignment = Alignment.Center) {
                Icon(if (option) Icons.Outlined.SmartDisplay else Icons.Rounded.Headphones,
                    if (option) "Video" else "Audio", Modifier.size(18.dp),
                    Color.White.copy(if (toggle == null) .32f else if (selected) 1f else .62f))
            }
        }
    }
}

@Composable
internal fun PlayerActions(
    actions: PlayerTrackActions, like: LikeStatus, toggleLike: () -> Unit,
    lyrics: () -> Unit, save: () -> Unit, modifier: Modifier,
) {
    val chip = Modifier.height(36.dp).clip(CircleShape).background(Color.White.copy(.10f))
    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(chip, verticalAlignment = Alignment.CenterVertically) {
            val liked = like == LikeStatus.LIKE
            val disliked = like == LikeStatus.DISLIKE
            ActionChip(if (liked) Icons.Rounded.ThumbUp else Icons.Outlined.ThumbUp,
                if (liked) "Liked" else "Like", toggleLike, Modifier, liked)
            actions.dislike?.let {
                Box(Modifier.width(1.dp).height(22.dp).background(Color.White.copy(.2f)))
                ActionChip(if (disliked) Icons.Rounded.ThumbDown else Icons.Outlined.ThumbDown,
                    "Dislike", it, Modifier, disliked, showLabel = false)
            }
        }
        ActionChip(Icons.Outlined.FormatQuote, "Lyrics", lyrics, chip)
        ActionChip(Icons.AutoMirrored.Rounded.PlaylistAdd, "Save", save, chip)
        actions.share?.let { ActionChip(Icons.AutoMirrored.Rounded.Reply, "Share", it, chip, mirror = true) }
        if (actions.download != null || actions.downloaded) {
            val label = when {
                actions.downloaded -> "Downloaded"
                actions.downloading -> "Downloading"
                else -> "Download"
            }
            ActionChip(if (actions.downloaded) Icons.Outlined.DownloadDone else Icons.Outlined.FileDownload,
                label, actions.download.takeUnless { actions.downloading || actions.downloaded },
                chip.loadingPulse(actions.downloading))
        }
        actions.startMix?.let { ActionChip(Icons.Rounded.Sensors, "Mix", it, chip) }
    }
}

@Composable
private fun ActionChip(
    icon: ImageVector, label: String, action: (() -> Unit)?, modifier: Modifier,
    active: Boolean = false, showLabel: Boolean = true, mirror: Boolean = false,
) {
    Row(modifier.height(36.dp).background(Color.White.copy(if (active) .18f else 0f))
        .clickable(enabled = action != null, role = Role.Button) { action?.invoke() }
        .padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, if (showLabel) null else label, Modifier.size(22.dp).scale(if (mirror) -1f else 1f, 1f), Color.White)
        if (showLabel) Text(label, Modifier.padding(start = 6.dp), color = Color.White, maxLines = 1,
            style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium))
    }
}

@Composable
internal fun CompactSeekTrack(fraction: Float, buffer: Float, scrubbing: Boolean) {
    Canvas(Modifier.fillMaxWidth().height(18.dp)) {
        val h = if (scrubbing) 3.dp.toPx() else 2.dp.toPx()
        val origin = Offset(0f, center.y - h / 2)
        drawRect(Color.White.copy(.22f), origin, Size(size.width, h))
        drawRect(Color.White.copy(.18f), origin, Size(size.width * buffer, h))
        drawRect(Color.White, origin, Size(size.width * fraction, h))
        drawCircle(Color.White, (if (scrubbing) 6.dp else 3.dp).toPx(), Offset(size.width * fraction, center.y))
    }
}

@Composable
internal fun SeekRail(
    id: String, controls: PlayerTransport, buffered: () -> Float, modifier: Modifier,
    compact: Boolean = false,
) {
    val duration = controls.duration
    val position = controls.position
    val scrub = key(id) { rememberPlayerScrub(id, position, duration) }
    val fraction = scrub.shown(position.positionMs, duration).coerceIn(0f, 1f)
    val buffer = buffered().coerceIn(fraction, 1f)
    val haptics = rememberHaptics()
    val latest by rememberUpdatedState(controls)
    fun drag(value: Float) {
        if (latest.locked || latest.duration <= 0L) return
        if (!scrub.scrubbing) PlayerPlatform.host.onAutoMixScrubIntent()
        scrub.drag(value.coerceIn(0f, 1f))
    }
    fun commit() {
        if (latest.locked) latest.blocked()
        if (scrub.scrubbing) {
            haptics.play(Haptic.Select)
            scrub.release { if (!latest.locked) latest.seek(it) }
        }
    }
    Column(modifier.fillMaxWidth().padding(horizontal = if (compact) 0.dp else 20.dp)) {
        Box(Modifier.fillMaxWidth().height(if (compact) 48.dp else 32.dp)
            .semantics {
                contentDescription = "Playback position"
                progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
                setProgress { drag(it); commit(); !latest.locked && duration > 0 }
            }
            .pointerInput(id) {
                detectTapGestures { drag(it.x / size.width); commit() }
            }
            .pointerInput(id) {
                detectHorizontalDragGestures(
                    onDragStart = { drag(it.x / size.width) },
                    onDragEnd = ::commit, onDragCancel = ::commit,
                ) { change, _ -> change.consume(); drag(change.position.x / size.width) }
            }, contentAlignment = Alignment.Center) {
            if (compact) CompactSeekTrack(fraction, buffer, scrub.scrubbing) else Canvas(Modifier.fillMaxWidth().height(if (scrub.scrubbing) 7.dp else 4.dp).clip(CircleShape)) {
                drawRect(Color.White.copy(.10f))
                drawRect(Color.White.copy(.11f), size = Size(size.width * buffer, size.height))
                drawRect(Color.White, size = Size(size.width * fraction, size.height))
            }
        }
        if (!compact) Row(Modifier.fillMaxWidth().height(16.dp).offset(y = (-5).dp), horizontalArrangement = Arrangement.SpaceBetween) {
            val style = TextStyle(fontSize = 12.sp, color = Color.White.copy(.64f))
            Text(formatTime(if (scrub.scrubbing || scrub.pendingSeek != null) (duration * fraction).toLong() else position.positionMs), style = style)
            Text(if (duration > 0) formatTime(duration) else "–:––", style = style)
        }
    }
}

@Composable
internal fun TransportButtons(controls: PlayerTransport, modifier: Modifier, compact: Boolean = false) {
    val position = controls.position
    val canRestart by remember(position) { derivedStateOf { position.positionMs > BACK_RESTARTS_AFTER_MS } }
    Row(modifier.fillMaxWidth().height(if (compact) 48.dp else 72.dp)
        .padding(horizontal = if (compact) 0.dp else 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        if (!compact) YouTubeIcon(Icons.Rounded.Shuffle, "Shuffle", controls.allowed(controls.shuffle),
            size = 30.dp, active = controls.shuffled)
        SkipButton(true, compact, controls.hasPrevious || canRestart, controls.allowed(controls.previous))
        val label = if (controls.playing) "Pause" else "Play"
        Box(Modifier.size(if (compact) 48.dp else 72.dp).clip(CircleShape)
            .background(if (compact) Color.Transparent else Color.White)
            .clickable(enabled = !controls.loading, role = Role.Button, onClickLabel = label, onClick = controls.toggle),
            contentAlignment = Alignment.Center) {
            Icon(if (controls.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, label,
                Modifier.size(if (compact) 36.dp else 56.dp).loadingPulse(controls.loading),
                if (compact) Color.White else Color(0xff130f0e))
        }
        SkipButton(false, compact, controls.hasNext, controls.allowed(controls.next))
        if (!compact) YouTubeIcon(if (controls.repeat == 1) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
            "Repeat", controls.allowed(controls.cycleRepeat), size = 30.dp, active = controls.repeat != 0)
    }
}

@Composable
private fun SkipButton(previous: Boolean, compact: Boolean, enabled: Boolean, action: () -> Unit) {
    val label = if (previous) "Previous" else "Next"
    Box(Modifier.size(48.dp).clip(CircleShape).clickable(enabled, role = Role.Button, onClick = action)
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(if (compact) 18.dp else 27.dp, if (compact) 16.dp else 24.dp)
            .scale(if (previous) -1f else 1f, 1f)) {
            val ink = Color.White.copy(if (enabled) 1f else .4f)
            val w = size.width
            val h = size.height
            drawPath(Path().apply {
                moveTo(0f, .09f * h)
                quadraticTo(0f, -.03f * h, .1f * w, .02f * h)
                lineTo(.83f * w, h / 2)
                lineTo(.1f * w, .98f * h)
                quadraticTo(0f, 1.03f * h, 0f, .91f * h)
                close()
            }, ink)
            drawRoundRect(ink, Offset(w * 8 / 9, 0f), Size(w / 9, h), CornerRadius(w / 18))
        }
    }
}
