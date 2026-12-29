package com.music.bitchord.ambient

import android.app.*
import android.content.*
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import com.music.bitchord.MainActivity
import com.music.bitchord.R
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.math.abs
import kotlin.math.sqrt

/** Only Ambient owns these decoders. There is no second media session or queue. */
class AmbientService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mixer by lazy { AmbientMixer.get(this) }
    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
    private val players = mutableMapOf<Sound, Layer>()
    private var hasFocus = false
    private var fading: Job? = null
    private var timer: Job? = null
    private var timerGain = 1f
    private var started = false
    private var duck = 1f
    private var pendingLoss: Job? = null
    private val noisy = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) mixer.pause()
        }
    }

    // When the regular queue is playing, its Media3 session already owns app audio focus.
    private val focus by lazy {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attributes)
            .setOnAudioFocusChangeListener { change ->
                pendingLoss?.cancel()
                when (change) {
                    AudioManager.AUDIOFOCUS_LOSS, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                        // Silence a call immediately. Let a handoff to our own Media3 session settle.
                        duck = 0f
                        render(mixer.session.value)
                        pendingLoss = scope.launch {
                            delay(200)
                            if (hasFocus && !AmbientMusic.running.value) mixer.pause()
                        }
                    }
                    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK, AudioManager.AUDIOFOCUS_GAIN -> {
                        duck = if (change == AudioManager.AUDIOFOCUS_GAIN) 1f else .2f
                        render(mixer.session.value)
                    }
                }
            }.build()
    }

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == PAUSE) {
            mixer.pause()
            if (!started) stopSelf()
            return START_NOT_STICKY
        }
        if (!started) {
            started = true
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, getString(R.string.ambient), NotificationManager.IMPORTANCE_LOW)
            )
            startForeground(NOTICE, notification())
            ContextCompat.registerReceiver(this, noisy, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                ContextCompat.RECEIVER_NOT_EXPORTED)
            scope.launch {
                combine(mixer.session, AmbientMusic.running) { session, music -> session to music }
                    .collect { (session, music) ->
                        if (session.playing && !music && !hasFocus) {
                            hasFocus = audio.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
                            if (!hasFocus) {
                                mixer.unavailable()
                                return@collect
                            }
                        } else if (music && hasFocus) abandonFocus()
                        render(session)
                    }
            }
            scope.launch {
                mixer.session.map { it.endTime }.distinctUntilChanged().collect { end ->
                    timer?.cancel()
                    timerGain = 1f
                    if (end != null) timer = launch {
                        delay((end - SystemClock.elapsedRealtime() - 10_000).coerceAtLeast(0))
                        while (isActive) {
                            val remaining = end - SystemClock.elapsedRealtime()
                            if (remaining <= 0) break
                            timerGain = remaining / 10_000f
                            render(mixer.session.value)
                            delay(100)
                        }
                        mixer.pause()
                    }
                    render(mixer.session.value)
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun notification(): Notification {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val open = PendingIntent.getActivity(this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), flags)
        val pause = PendingIntent.getService(this, 0,
            Intent(this, AmbientService::class.java).setAction(PAUSE), flags)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification_logo)
            .setContentTitle(getString(R.string.ambient))
            .setContentIntent(open).setOnlyAlertOnce(true).setOngoing(true).setSilent(true)
            .addAction(android.R.drawable.ic_media_pause, getString(R.string.amb_pause), pause)
            .setDeleteIntent(pause).build()
    }

    private inner class Layer(val sound: Sound) : Player.Listener {
        val player = AmbientStreams.player(this@AmbientService)
        var prepared = false
        var gain = 0f
        var target = 0f
        var remove = false

        fun open() {
            player.addListener(this)
            player.repeatMode = repeatMode(mixer.session.value)
            player.setMediaItem(MediaItem.fromUri(sound.audioUrl), mixer.resumeAt.remove(sound) ?: 0L)
            player.prepare()
        }

        fun repeatMode(session: Session) =
            if (session.shuffledTrack == sound) Player.REPEAT_MODE_OFF else Player.REPEAT_MODE_ONE

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (players[sound] !== this || remove || !mixer.session.value.playing) return
            when (playbackState) {
                Player.STATE_READY -> if (!prepared) {
                    prepared = true
                    player.play()
                    render(mixer.session.value)
                }
                Player.STATE_ENDED -> mixer.advance(sound)
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            if (players[sound] === this && !remove) failed()
        }

        fun failed() {
            players.remove(sound)
            player.release()
            if (mixer.session.value.playing && sound in mixer.session.value.mix.layers) mixer.unavailable(sound)
        }
    }

    private fun render(session: Session) {
        val mix = session.mix
        val active = if (session.playing) mix.layers else emptyMap()
        val total = active.entries.sumOf { (sound, gain) ->
            if (sound in mix.muted) 0.0 else gain.toDouble()
        }
        val energy = active.entries.sumOf { (key, volume) ->
            if (key in mix.muted) 0.0 else (volume * volume).toDouble()
        }
        // Decoded peak stays below 0.67 across this pack. Bound even a coherent sum
        // while keeping ordinary one- and two-layer mixes at the requested levels.
        val level = mix.master * timerGain * duck / maxOf(1.0, sqrt(energy), total / 1.44).toFloat()
        for (sound in active.keys) {
            if (sound !in players) {
                val layer = Layer(sound)
                players[sound] = layer
                runCatching { layer.open() }.onFailure { layer.failed() }
            }
        }
        val incoming = active.keys.firstOrNull { it.isTrack }
        val waiting = incoming != null && players[incoming]?.prepared == false
        for ((sound, layer) in players) {
            // Keep the outgoing track audible until its replacement can actually play.
            if (waiting && sound.isTrack && sound != incoming && layer.prepared && !layer.remove) {
                layer.target = minOf(layer.gain, level)
                continue
            }
            layer.remove = sound !in active
            if (sound == incoming) {
                val mode = layer.repeatMode(session)
                if (layer.player.repeatMode != mode) layer.player.repeatMode = mode
            }
            layer.target = if (sound in mix.muted) 0f else (active[sound] ?: 0f) * level
        }
        fade()
    }

    /** One ramp for all channels. Once volumes settle there is no per-frame work. */
    private fun fade() {
        if (fading?.isActive == true) return
        fading = scope.launch {
            var moving: Boolean
            do {
                moving = false
                val iterator = players.values.iterator()
                while (iterator.hasNext()) {
                    val layer = iterator.next()
                    if (layer.prepared && layer.gain != layer.target) {
                        val delta = layer.target - layer.gain
                        layer.gain = if (abs(delta) < .003f) layer.target else
                            layer.gain + delta * (if (layer.sound.isTrack && mixer.session.value.playing) .105f else .22f)
                        layer.player.volume = layer.gain
                        if (layer.gain != layer.target) moving = true
                    }
                    if (layer.remove && layer.gain == 0f) {
                        if (layer.prepared && layer.sound in mixer.session.value.mix.layers) {
                            mixer.resumeAt[layer.sound] = layer.player.currentPosition
                        }
                        layer.player.release()
                        iterator.remove()
                    }
                }
                if (moving) delay(16)
            } while (moving)
            if (!mixer.session.value.playing) stopSelf()
        }
    }

    private fun abandonFocus() {
        pendingLoss?.cancel()
        duck = 1f
        if (hasFocus) audio.abandonAudioFocusRequest(focus)
        hasFocus = false
    }

    override fun onDestroy() {
        scope.cancel()
        if (started) unregisterReceiver(noisy)
        players.values.forEach { it.player.release() }
        players.clear()
        abandonFocus()
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    private companion object {
        const val CHANNEL = "ambient_playback"
        const val PAUSE = "ambient.pause"
        const val NOTICE = 8421
    }
}
