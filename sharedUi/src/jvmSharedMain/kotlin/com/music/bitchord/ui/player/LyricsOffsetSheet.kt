package com.music.bitchord.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.sharedui.resources.*
import com.music.bitchord.ui.components.IosIconButton
import com.music.bitchord.ui.components.IosSlider
import com.music.bitchord.ui.components.IosSurface
import com.music.bitchord.ui.components.drawerGroup
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import dev.chrisbanes.haze.HazeState
import java.util.Locale
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource

private const val StepMs = 100

/** A player drawer for shifting all synced lyrics against the playback clock. */
@Composable
internal fun LyricsOffsetSheet(
    hazeState: HazeState,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val offsetMs by PlayerSettings.lyricsOffsetMs.collectAsStateWithLifecycle()
    val haptics = rememberHaptics()
    PlayerDrawer(
        hazeState, stringResource(Res.string.lyrics_offset), onDismiss,
        modifier = modifier,
    ) {
        Text(
            text = stringResource(Res.string.lyrics_offset_description),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.55f),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp).padding(top = 3.dp, bottom = 14.dp),
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawerGroup(dark = true)
                .padding(horizontal = 12.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = formatOffset(offsetMs),
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                ),
                color = Color.White,
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OffsetButton(
                    label = "−",
                    contentDescription = stringResource(Res.string.decrease_lyrics_offset),
                    enabled = offsetMs > MIN_LYRICS_OFFSET_MS,
                ) {
                    haptics.play(Haptic.Select)
                    PlayerSettings.setLyricsOffsetMs(offsetMs - StepMs)
                }
                IosSlider(
                    value = offsetToFraction(offsetMs),
                    onValueChange = { PlayerSettings.setLyricsOffsetMs(fractionToOffset(it)) },
                    modifier = Modifier.weight(1f),
                )
                OffsetButton(
                    label = "+",
                    contentDescription = stringResource(Res.string.increase_lyrics_offset),
                    enabled = offsetMs < MAX_LYRICS_OFFSET_MS,
                ) {
                    haptics.play(Haptic.Select)
                    PlayerSettings.setLyricsOffsetMs(offsetMs + StepMs)
                }
            }
        }

        Text(
            text = stringResource(Res.string.lyrics_offset_reset),
            style = MaterialTheme.typography.labelLarge,
            color = Color.White.copy(alpha = if (offsetMs == 0) 0.35f else 0.8f),
            modifier = Modifier
                .fillMaxWidth().padding(top = 14.dp)
                .clip(CircleShape)
                .background(IosSurface.secondary(true))
                .clickable(enabled = offsetMs != 0) {
                    haptics.play(Haptic.Tap)
                    PlayerSettings.setLyricsOffsetMs(0)
                }
                .padding(vertical = 14.dp),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun OffsetButton(
    label: String,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    IosIconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.semantics { this.contentDescription = contentDescription },
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleLarge,
            color = Color.White.copy(alpha = if (enabled) 0.85f else 0.25f),
        )
    }
}

private fun offsetToFraction(offsetMs: Int): Float =
    (offsetMs - MIN_LYRICS_OFFSET_MS).toFloat() /
        (MAX_LYRICS_OFFSET_MS - MIN_LYRICS_OFFSET_MS)

private fun fractionToOffset(fraction: Float): Int {
    val raw = MIN_LYRICS_OFFSET_MS +
        fraction.coerceIn(0f, 1f) *
        (MAX_LYRICS_OFFSET_MS - MIN_LYRICS_OFFSET_MS)
    return (raw / StepMs).roundToInt() * StepMs
}

private fun formatOffset(offsetMs: Int): String = String.format(
    Locale.getDefault(),
    "%+.1f s",
    offsetMs / 1_000f,
)
