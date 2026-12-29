package com.music.bitchord.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricWord

private const val NEXT_SCALE = .71f
private const val NEXT_ALPHA = .40f
private const val LINE_HEIGHT = 1.33f
private val phraseGap = 12.dp
private val previewTop = 28.dp

// Widen the actual space glyphs without stretching letters, breaking connected
// scripts or inserting extra characters into the line.
private val wordSpace = SpanStyle(textGeometricTransform = TextGeometricTransform(scaleX = 1.28f))
internal fun previewText(phrase: String) = buildAnnotatedString {
    val text = phrase.trim()
    append(text)
    text.forEachIndexed { i, c -> if (c == ' ') addStyle(wordSpace, i, i + 1) }
}

private val previewWords = Regex("""\S+""")

/** Keep real word and syllable stamps intact. A line-only source gets a
 * display estimate confined to its vocal interval, never written back. */
internal fun previewTiming(line: LyricLine, nextStart: Long?): LyricLine {
    if (line.isWordSynced || line.isGap) return line
    val end = listOfNotNull(line.sungUntilMs, nextStart).filter { it > line.timeMs }.minOrNull() ?: return line
    val words = previewWords.findAll(line.text).map { it.value }.toList()
    if (words.isEmpty()) return line
    val weights = words.map { word -> 2 + word.count(Char::isLetterOrDigit).coerceIn(1, 10) }
    val total = weights.sum()
    // Don't stretch a short sentence over a long instrumental break.
    val duration = minOf(end - line.timeMs, 950L + total * 105L)
    var units = 0
    val timed = words.mapIndexed { i, word ->
        val start = line.timeMs + duration * units / total
        units += weights[i]
        LyricWord(start, line.timeMs + duration * units / total, word)
    }
    return line.copy(words = timed)
}

internal fun previewFocus(lines: List<LyricLine>, positionMs: Long): Int {
    if (lines.isEmpty()) return -1
    if (lines.last().timeMs <= 0L) return 0
    // Before vocals begin, show the first pair. Equal timestamps share a beat.
    val hit = lines.binarySearchBy(positionMs) { it.timeMs }
    val index = if (hit >= 0) hit else (-hit - 2).coerceAtLeast(0)
    var first = index
    while (first > 0 && lines[first - 1].timeMs == lines[index].timeMs) first--
    return first
}

internal data class PreviewPose(val y: Float, val scale: Float, val alpha: Float)

/** Distances include the space after each wrapped line. The incoming line keeps
 * its measured width during the spring, so words never rewrap mid-transition. */
internal fun previewPose(slot: Int, progress: Float, previous: Float, current: Float): PreviewPose {
    val p = progress.coerceIn(0f, 1f)
    val y = previous * (1f - progress)
    return when (slot) {
        -1 -> PreviewPose(-previous * p, 1f - .10f * p, 1f - (p / .45f).coerceAtMost(1f))
        0 -> PreviewPose(y, NEXT_SCALE + (1f - NEXT_SCALE) * progress, NEXT_ALPHA + (1f - NEXT_ALPHA) * p)
        else -> PreviewPose(current + y * .38f, NEXT_SCALE, NEXT_ALPHA * ((p - .45f) / .55f).coerceIn(0f, 1f))
    }
}

@Composable
internal fun RessoLyricPreview(
    id: String, lines: List<LyricLine>, playhead: LyricPlayhead, playing: Boolean, active: Boolean,
    fontScale: Float, duration: Long, unavailable: Boolean, modifier: Modifier,
) {
    if (lines.isEmpty()) {
        Box(modifier.padding(top = 28.dp)) {
            Text(if (unavailable) "Lyrics unavailable" else "Loading lyrics…",
                color = Color.White.copy(.68f), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        }
        return
    }
    val reduced by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    val reduceBlur by PlayerSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val lyricsBlur by PlayerSettings.lyricsBlur.collectAsStateWithLifecycle()
    val glow = active && !reduced && !reduceBlur && lyricsBlur && renderEffectBlurSupported
    val clock = rememberLyricClock(id, playhead, playing, active)
    val animate = active && playing && !reduced
    val focus by remember(lines, clock, animate) {
        derivedStateOf {
            val now = clock.longValue
            val index = previewFocus(lines, now)
            // A line can rise into place during a rest, never over its predecessor's last word.
            if (animate && lines[index].endMs <= now) previewFocus(lines, now + 130L) else index
        }
    }
    var shown by remember(id, lines) { mutableIntStateOf(focus) }
    val motion = remember(id, lines) { Animatable(1f) }
    LaunchedEffect(focus, animate) {
        val advance = animate && focus == shown + 1
        motion.snapTo(if (advance) 0f else 1f)
        shown = focus
        if (advance) motion.animateTo(1f, spring(dampingRatio = .69f, stiffness = 215f, visibilityThreshold = .001f))
    }
    BoxWithConstraints(modifier.clipToBounds()) {
        // Leave room for two wrapped phrases even on short phones.
        val available = (maxHeight - previewTop - phraseGap - 3.dp).value
        val size = minOf(maxWidth.value * .074f * fontScale.coerceIn(1f, 1.25f),
            available / (2 * LINE_HEIGHT * (1f + NEXT_SCALE)), 32f).coerceAtLeast(1f)
        val style = MaterialTheme.typography.headlineLarge.copy(
            fontSize = (size / fontScale).sp, lineHeight = (size * LINE_HEIGHT / fontScale).sp,
            fontWeight = FontWeight.ExtraBold, letterSpacing = .004.em)
        val first = (shown - 1).coerceAtLeast(0)
        val current = remember(lines, shown, duration) {
            val line = lines[shown]
            val trimmed = if (line.text.trim() == line.text) line else line.copy(text = line.text.trim())
            if (lines.last().timeMs > 0L || line.sungUntilMs != null)
                previewTiming(trimmed, lines.getOrNull(shown + 1)?.timeMs ?: duration)
            else trimmed
        }
        Layout(content = {
            for (i in first..minOf(shown + 1, lines.lastIndex)) key(i) {
                val phrase = lines[i].text
                val formatted = remember(phrase) { previewText(phrase) }
                if (i == shown && current.isWordSynced) {
                    SweptLyricLine(
                        line = current, clock = clock, style = style, formatted = formatted,
                        modifier = Modifier.fillMaxWidth(), maxLines = 2, overflow = TextOverflow.Ellipsis,
                        dimAlpha = .45f, feather = !reduced, rise = !reduced,
                        glowAlpha = if (glow) .62f else 0f, glowLayerOutset = 10.dp,
                    )
                } else {
                    Text(formatted, Modifier.fillMaxWidth(), color = Color.White,
                        style = style, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }, modifier = Modifier.fillMaxSize()) { children, constraints ->
            val rows = children.map { it.measure(constraints.copy(minHeight = 0)) }
            val center = shown - first
            val gap = phraseGap.toPx()
            val top = previewTop.toPx()
            val old = (rows.getOrNull(center - 1)?.height ?: 0) + gap
            val distance = rows[center].height + gap
            val pivot = TransformOrigin(if (layoutDirection == LayoutDirection.Rtl) 1f else 0f, 0f)
            layout(constraints.maxWidth, constraints.maxHeight) {
                rows.forEachIndexed { i, row ->
                    row.placeWithLayer(0, 0) {
                        val pose = previewPose(i - center, motion.value, old, distance)
                        transformOrigin = pivot
                        translationY = top + pose.y
                        scaleX = pose.scale
                        scaleY = pose.scale
                        // Unsung words have their own dim layer. Applying both would flash darker.
                        alpha = if (i == center && current.isWordSynced) 1f else pose.alpha
                    }
                }
            }
        }
    }
}
