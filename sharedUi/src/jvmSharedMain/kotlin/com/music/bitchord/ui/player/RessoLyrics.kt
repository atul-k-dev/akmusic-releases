package com.music.bitchord.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricsRepository
import com.music.bitchord.playback.PlaybackPosition
import com.music.bitchord.ui.haptics.rememberHaptics
import kotlinx.coroutines.flow.collect

/** Both viewports follow the same playback clock, including the listener's offset. */
@Composable
internal fun RessoLyrics(
    id: String, lyrics: PlayerLyricData, transport: PlayerTransport, fontScale: Float,
    mounted: Boolean, onOpen: () -> Unit, preview: RessoLayout? = null, onDoubleTap: () -> Unit = {},
    current: Boolean = true,
) {
    val frame = if (preview == null) Modifier.fillMaxSize() else {
        Modifier.offset(y = preview.lyricTop - 28.dp).fillMaxWidth().height(preview.previewHeight)
    }
    // A departing page keeps its own lines and playhead through auto-advance.
    // An adjacent page can reuse recent lyrics without starting a lookup.
    val frozen = remember(id) { PlaybackPosition() }
    var lastLines by remember(id) { mutableStateOf<List<LyricLine>?>(null) }
    LaunchedEffect(id, current, transport.position) {
        if (current) {
            snapshotFlow { transport.position.positionMs }.collect { frozen.report(it, isPlaying = false) }
        } else if (lastLines == null) {
            lastLines = LyricsRepository.recent(id)?.await()?.lines
        }
    }
    if (current && lyrics.lines != null) SideEffect { lastLines = lyrics.lines }
    val pageLines = if (current) lyrics.lines else lastLines
    if (!current && pageLines.isNullOrEmpty() && preview != null) {
        // Static bars on preloaded pages avoid running offscreen shimmer animations.
        Column(frame.padding(horizontal = preview.inset, vertical = 40.dp),
            verticalArrangement = Arrangement.spacedBy(15.dp)) {
            for (fraction in listOf(.94f, .54f)) Box(Modifier.fillMaxWidth(fraction).height(26.dp)
                .background(Color.White.copy(.11f), RoundedCornerShape(4.dp)))
        }
        return
    }
    val density = LocalDensity.current
    val playing = current && transport.playing && transport.position.advancing
    val playhead = rememberLyricPlayhead(if (current) transport.position else frozen)
    if (preview != null) {
        val lines = remember(pageLines) { previewLines(pageLines.orEmpty()) }
        val hitArea = if (current) Modifier.combinedClickable(
            interactionSource = remember { MutableInteractionSource() }, indication = null,
            onClickLabel = "Show lyrics", onClick = onOpen, onDoubleClick = onDoubleTap,
        ) else Modifier
        // No nested lyric list here. Vertical swipes still belong to the song pager.
        RessoLyricPreview(
            id, lines, playhead, playing, mounted && current, fontScale, transport.duration,
            unavailable = lyrics.unavailable || pageLines != null && lines.isEmpty(),
            modifier = frame.then(hitArea).padding(horizontal = preview.inset).clearAndSetSemantics {},
        )
        return
    }
    val offset by PlayerSettings.lyricsOffsetMs.collectAsStateWithLifecycle()
    val translation = rememberLyricsTranslation(id, pageLines, lyrics.source, lyrics.unavailable,
        "Loading lyrics…", rememberHaptics())
    KeepScreenOn(enabled = mounted)
    Column(frame) {
        // Let the lyric list's own fading edge end before the actions. Both
        // the buttons and the seek rail float on the same artwork backdrop.
        CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
            LyricsTranslationMotion(
                trigger = translation.transition,
                reduceMotion = translation.reduceMotion,
                modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = PLAYER_GUTTER),
            ) { progress ->
                LyricsPanel(
                    lines = pageLines.orEmpty(),
                    subLines = translation.subLines,
                    trackKey = id,
                    playhead = playhead,
                    looking = !lyrics.unavailable,
                    isPlaying = playing,
                    active = mounted && current,
                    onSeekToLine = { ms ->
                        if (transport.locked) transport.blocked()
                        else lyrics.seek(adjustedLyricsSeekTarget(ms, offset))
                    },
                    controlsOpen = true,
                    onRevealControls = {},
                    onHideControls = {},
                    translationProgress = progress,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        LyricsActions(translation, translation.displayedLyrics.filterNot(LyricLine::isGap),
            0.dp, onOpen, Modifier, topPadding = 8.dp)
    }
}
