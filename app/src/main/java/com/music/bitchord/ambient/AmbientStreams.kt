package com.music.bitchord.ambient

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.music.bitchord.data.Http
import java.io.File

/** Versioned, public read URLs. Upload credentials never enter the app. */
internal object AmbientUrls {
    private const val BASE = "https://zxnemprmiumfahvuzyux.supabase.co/storage/v1/object/public/akmusic-ambient/v1/"
    fun audio(id: String) = BASE + "audio/ambient_${id}.ogg"
    fun art(id: String) = BASE + "art/ambient_${id}.webp"
    fun motion(id: String) = BASE + "motion/ambient_${id}.mp4"
}

/** Cache only bytes requested by a player. All layers and looping films share the same limit. */
@androidx.annotation.OptIn(UnstableApi::class)
internal object AmbientStreams {
    private const val LIMIT = 24L * 1024 * 1024
    private var factory: DataSource.Factory? = null

    @Synchronized
    fun source(context: Context): DataSource.Factory {
        factory?.let { return it }
        val upstream = OkHttpDataSource.Factory(Http.transportClient)
        val cached = runCatching {
            val cache = SimpleCache(File(context.cacheDir, "ambient-media"),
                LeastRecentlyUsedCacheEvictor(LIMIT), StandaloneDatabaseProvider(context.applicationContext))
            CacheDataSource.Factory().setCache(cache).setUpstreamDataSourceFactory(upstream)
                .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        }.getOrNull() ?: upstream
        factory = cached
        return cached
    }

    fun player(context: Context, video: Boolean = false): ExoPlayer {
        // The service coordinates focus once for the whole mix. Individual players never request it.
        val player = ExoPlayer.Builder(context.applicationContext)
            .setMediaSourceFactory(DefaultMediaSourceFactory(source(context)))
            .setLoadControl(DefaultLoadControl.Builder()
                .setBufferDurationsMs(4_000, 15_000, 500, 1_000).build())
            .setWakeMode(if (video) C.WAKE_MODE_NONE else C.WAKE_MODE_LOCAL)
            .build()
        player.volume = 0f
        player.repeatMode = Player.REPEAT_MODE_ONE
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(if (video) C.TRACK_TYPE_AUDIO else C.TRACK_TYPE_VIDEO, true)
            .build()
        return player
    }
}
