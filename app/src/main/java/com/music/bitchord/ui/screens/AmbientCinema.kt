package com.music.bitchord.ui.screens

import com.music.bitchord.ui.components.IosIconButton

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.ambient.*
import androidx.compose.ui.graphics.Brush
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.os.PowerManager
import android.view.TextureView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.navigation.LocalPageMotion
import kotlinx.coroutines.delay

/** Only mounted for the settled leading card, or in the full-screen dialog. */
@Composable
internal fun AmbientFilm(scene: Scene, modifier: Modifier) {
    val clip = scene.motion ?: return
    val page = LocalPageMotion.current
    if (!motionArtworkEnabled() || (page != null && page.currentState != page.targetState)) return
    val context = LocalContext.current
    var active by remember { mutableStateOf(false) }
    LifecycleResumeEffect(context) {
        val power = context.getSystemService(PowerManager::class.java)
        fun refresh() { active = !power.isPowerSaveMode }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = refresh()
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED)
        refresh()
        onPauseOrDispose {
            active = false
            context.unregisterReceiver(receiver)
        }
    }
    if (active) key(clip) {
        AndroidView(factory = { FilmView(it, clip) }, modifier = modifier, onRelease = { it.release() })
    }
}

/** The encoded files contain no audio stream. No focus request or media session. */
private class FilmView(context: Context, private val clip: String) : TextureView(context), TextureView.SurfaceTextureListener {
    private var player: ExoPlayer? = null
    private var output: android.view.Surface? = null
    private var videoWidth = 0
    private var videoHeight = 0

    init {
        isOpaque = false
        alpha = 0f
        surfaceTextureListener = this
    }

    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
        runCatching {
            val p = AmbientStreams.player(context, video = true)
            player = p
            output = android.view.Surface(texture)
            p.setVideoSurface(output)
            p.addListener(object : Player.Listener {
                override fun onVideoSizeChanged(videoSize: VideoSize) {
                    if (player !== p) return
                    videoWidth = videoSize.width
                    videoHeight = videoSize.height
                    crop()
                }
                override fun onRenderedFirstFrame() {
                    if (player === p) alpha = 1f
                }
                override fun onPlayerError(error: PlaybackException) {
                    if (player === p) release()
                }
            })
            p.setMediaItem(MediaItem.fromUri(AmbientUrls.motion(clip)))
            p.prepare()
            p.play()
        }.onFailure { release() }
    }

    private fun crop() {
        if (width == 0 || height == 0 || videoHeight == 0 || videoWidth == 0) return
        val ratio = (videoWidth.toFloat() / videoHeight) / (width.toFloat() / height)
        setTransform(Matrix().apply {
            setScale(maxOf(1f, ratio), maxOf(1f, 1f / ratio), width / 2f, height / 2f)
        })
    }

    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, w: Int, h: Int) = crop()
    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
        release()
        return true
    }

    fun release() {
        alpha = 0f
        player?.release()
        player = null
        output?.release()
        output = null
    }
}

@Composable
internal fun ImmersiveScene(scene: Scene, mixer: AmbientMixer, close: () -> Unit) {
    val session by mixer.session.collectAsStateWithLifecycle()
    val prefs by mixer.preferences.collectAsStateWithLifecycle()
    val reduced by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val manager = LocalContext.current.getSystemService(AccessibilityManager::class.java)
    var showMixer by rememberSaveable { mutableStateOf(false) }
    var timer by rememberSaveable { mutableStateOf(false) }
    var visible by remember { mutableStateOf(true) }
    val favorite = session.mix in prefs.starred
    LaunchedEffect(session.mix.layers.isEmpty()) { if (session.mix.layers.isEmpty()) close() }
    LaunchedEffect(visible, showMixer, timer, session.playing, favorite, reduced) {
        if (visible && session.playing && !timer && !showMixer && !manager.isEnabled && !reduced) {
            delay(5200)
            visible = false
        }
        if (!session.playing) visible = true
    }
    Dialog(onDismissRequest = close,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
            val title = stringResource(scene.title)
            Artwork(if (maxHeight > maxWidth) scene.portrait else scene.art, Modifier.matchParentSize())
            if (!showMixer && !timer) AmbientFilm(scene, Modifier.matchParentSize())
            // Keep the system clock and signal icons legible after the controls fade away.
            Box(Modifier.fillMaxWidth().height(88.dp).background(
                Brush.verticalGradient(listOf(Color.Black.copy(.57f), Color.Transparent))))
            Box(Modifier.matchParentSize().clickable(
                interactionSource = null, indication = null, role = Role.Button,
                onClickLabel = stringResource(if (visible) R.string.amb_hide else R.string.amb_reveals)
            ) { visible = !visible })
            val duration = if (reduced) 0 else 230
            AnimatedVisibility(visible, enter = fadeIn(tween(duration)), exit = fadeOut(tween(duration))) {
                Box(Modifier.fillMaxSize()) {
                    Shade(Modifier.matchParentSize())
                    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            IosIconButton(onClick = close, modifier = Modifier.background(Color.Black.copy(.46f), CircleShape)) {
                                Icon(Icons.Rounded.KeyboardArrowDown, stringResource(R.string.amb_close), tint = Color.White)
                            }
                            IosIconButton(onClick = { mixer.star(session.mix) },
                                modifier = Modifier.background(Color.Black.copy(.46f), CircleShape)) {
                                Icon(if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    stringResource(if (favorite) R.string.amb_unfavorite else R.string.amb_favorite, title),
                                    tint = Color.White)
                            }
                        }
                        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState(), reverseScrolling = true),
                            verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.CenterHorizontally) {
                            Label(title, 30, 36, Color.White, FontWeight.ExtraBold, lines = 2)
                            Label(layerNames(session.mix), 16, 21, Color.White.copy(.91f), lines = 5)
                            session.endTime?.let { end ->
                                CompositionLocalProvider(LocalContentColor provides Color.White) { Remaining(end) }
                            }
                        }
                        Row(Modifier.align(Alignment.CenterHorizontally).padding(vertical = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(22.dp), verticalAlignment = Alignment.CenterVertically) {
                            IosIconButton(onClick = { timer = true }, enabled = session.playing) {
                                Icon(Icons.Rounded.Timer, stringResource(R.string.amb_timer),
                                    tint = Color.White.copy(if (session.playing) 1f else .46f))
                            }
                            IosIconButton(onClick = mixer::togglePlayback, modifier = Modifier.size(60.dp)
                                .background(Color.White, CircleShape)) { PlaybackIcon(session.playing, Color.Black) }
                            IosIconButton(onClick = { showMixer = true }) {
                                Icon(Icons.Rounded.Tune, stringResource(R.string.amb_mixer), tint = Color.White)
                            }
                        }
                    }
                }
            }
        }
        if (showMixer) MixerSheet(mixer) { showMixer = false }
        if (timer) AmbientTimer(mixer) { timer = false }
    }
}
