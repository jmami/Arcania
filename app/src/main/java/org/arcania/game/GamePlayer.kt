package org.arcania.game

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.suspendCancellableCoroutine
import org.arcania.AppContainer
import org.arcania.data.api.Song
import kotlin.coroutines.resume

/**
 * The quiz's own player, apart from the app's queue: it plays pieces of songs, at
 * any speed, without touching the queue or the play history. It takes the audio
 * focus, so the music that was playing pauses while the game runs.
 *
 * Main thread only.
 */
@OptIn(UnstableApi::class)
class GamePlayer(context: Context, private val app: AppContainer) {

    private val exo: ExoPlayer

    init {
        val cache = CacheDataSource.Factory()
            .setCache(app.mediaCache)
            .setUpstreamDataSourceFactory(OkHttpDataSource.Factory(app.http))
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        // Downloaded songs play from their file.
        val source = ResolvingDataSource.Factory(DefaultDataSource.Factory(context, cache)) { spec ->
            val local = spec.key?.let { app.downloads.localPath(it) }
            if (local != null) spec.withUri(android.net.Uri.fromFile(java.io.File(local))) else spec
        }
        exo = ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(source))
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                /* handleAudioFocus = */ true,
            )
            .build()
    }

    private var loadedId: String? = null

    /** Last error, cleared on [load]. */
    var error: PlaybackException? = null
        private set

    init {
        exo.addListener(object : Player.Listener {
            override fun onPlayerError(e: PlaybackException) { error = e }
        })
    }

    /** Loads [song] paused at [positionMs], so it starts at once when asked. */
    fun load(song: Song, positionMs: Long = 0) {
        error = null
        if (loadedId != song.id) {
            val url = app.api.streamUrl(song.id) ?: return
            exo.setMediaItem(
                MediaItem.Builder().setMediaId(song.id).setUri(url).setCustomCacheKey(song.id).build(),
                positionMs,
            )
            exo.prepare()
            loadedId = song.id
        } else {
            if (exo.playbackState == Player.STATE_IDLE) exo.prepare()
            exo.seekTo(positionMs)
        }
        exo.playWhenReady = false
    }

    fun setSpeed(speed: Float, tape: Boolean) {
        // Tape: the pitch follows the speed, like a record played too slow.
        exo.playbackParameters = PlaybackParameters(speed, if (tape) speed else 1f)
    }

    /** Starts playing and suspends until the sound is actually coming out (or it failed). */
    suspend fun playAndAwaitStart(): Boolean {
        exo.play()
        if (exo.isPlaying) return true
        return suspendCancellableCoroutine { cont: CancellableContinuation<Boolean> ->
            val listener = object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    if (isPlaying) done(true)
                }
                override fun onPlayerError(e: PlaybackException) = done(false)
                fun done(ok: Boolean) {
                    exo.removeListener(this)
                    if (cont.isActive) cont.resume(ok)
                }
            }
            exo.addListener(listener)
            cont.invokeOnCancellation { exo.removeListener(listener) }
        }
    }

    fun play() { if (exo.playbackState == Player.STATE_IDLE) exo.prepare(); exo.play() }
    fun pause() = exo.pause()
    fun seekTo(ms: Long) = exo.seekTo(ms)
    val isPlaying: Boolean get() = exo.isPlaying
    val position: Long get() = exo.currentPosition
    val durationMs: Long get() = exo.duration.takeIf { it != C.TIME_UNSET } ?: 0

    fun release() = exo.release()
}
