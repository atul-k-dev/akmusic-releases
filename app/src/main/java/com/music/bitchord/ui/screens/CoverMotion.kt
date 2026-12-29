package com.music.bitchord.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.NewItem
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.LocalPlayingBarsMotion
import com.music.bitchord.ui.navigation.LocalPageMotion
import com.music.bitchord.ui.player.CanvasArtworkPlayer

@Composable
internal fun motionArtworkEnabled(): Boolean {
    val animated by AppSettings.animatedCanvas.collectAsStateWithLifecycle()
    val reduced by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val metered by AppSettings.meteredConnection.collectAsStateWithLifecycle()
    val cellular by AppSettings.canvasOverCellular.collectAsStateWithLifecycle()
    val scale = rememberCoroutineScope().coroutineContext[MotionDurationScale]
    return animated && !reduced && (metered != true || cellular) && (scale?.scaleFactor ?: 1f) > 0f
}

@Composable
internal fun BoxScope.ReleaseMotionArtwork(item: NewItem) {
    val clip = remember(item.motionTall, item.motionSquare) { item.motionArtwork() } ?: return
    if (!motionArtworkEnabled()) return
    val page = LocalPageMotion.current
    val moving = page != null && page.currentState != page.targetState
    val visible = LocalPlayingBarsMotion.current
    // Don't create a decoder mid-zoom. On Back keep its final frame behind
    // the shared artwork until the page is gone (or the gesture cancels).
    var mounted by remember(clip) { mutableStateOf(false) }
    LaunchedEffect(visible, moving) {
        if (!moving) mounted = visible
    }
    if (!mounted) return
    var aspect by remember(clip) { mutableFloatStateOf(if (clip.portraitUrl != null) .75f else 1f) }
    key(clip) {
        CanvasArtworkPlayer(
            canvas = clip,
            isPlaying = visible,
            pausedForTransition = moving || !visible,
            onAspectRatioChanged = { if (it > 0f) aspect = it },
            // Match the still's top crop. The hero clips the extra height.
            modifier = if (aspect < .93f) Modifier.matchParentSize()
                .wrapContentHeight(Alignment.Top, unbounded = true).aspectRatio(aspect)
            else Modifier.matchParentSize(),
        )
    }
}
