package org.sinfonier.playback

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSession.MediaItemsWithStartPosition
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.sinfonier.R
import org.sinfonier.container
import org.sinfonier.ui.MainActivity

/**
 * Hosts the ExoPlayer instance and the MediaSession. Media3 takes care of the
 * foreground notification, lock-screen controls, Bluetooth / headset buttons
 * and audio focus.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private var session: MediaSession? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var queueStore: QueueStore

    /** Mirrors player.currentMediaItemIndex so the shuffle order can read it from any thread. */
    @Volatile private var currentIndex = 0

    // Scrobbling bookkeeping
    private var scrobbleId: String? = null
    private var playedMs = 0L
    private var scrobbled = false
    private var tickJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        val container = container
        val api = container.api
        queueStore = QueueStore(this)

        val upstream = OkHttpDataSource.Factory(container.http)
        val dataSource = CacheDataSource.Factory()
            .setCache(container.mediaCache)
            .setUpstreamDataSourceFactory(DefaultDataSource.Factory(this, upstream))
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSource))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        player.setShuffleOrder(QueueShuffleOrder(0) { currentIndex })
        player.addListener(PlayerListener(player))

        val activityIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN_PLAYER, true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        session = MediaSession.Builder(this, player)
            .setSessionActivity(activityIntent)
            .setCallback(SessionCallback())
            .build()

        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).build().apply {
                setSmallIcon(R.drawable.ic_notification)
            }
        )

        restoreQueue(player)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            saveQueue()
            stopSelf()
        }
    }

    override fun onDestroy() {
        saveQueue()
        scope.cancel()
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    // ------------------------------------------------------------------ queue persistence

    private fun restoreQueue(player: ExoPlayer) {
        scope.launch {
            val saved = queueStore.load() ?: return@launch
            if (player.mediaItemCount > 0 || saved.songs.isEmpty()) return@launch
            val api = container.api
            val items = saved.songs.map { it.toMediaItem(api) }
            val index = saved.index.coerceIn(0, items.lastIndex)
            currentIndex = index
            // Modes first: setMediaItems fires listeners that would otherwise
            // persist the queue with default (off) shuffle/repeat values.
            restoring = true
            player.shuffleModeEnabled = saved.shuffle
            player.repeatMode = saved.repeatMode
            player.setMediaItems(items, index, saved.positionMs)
            player.prepare()
            restoring = false
        }
    }

    private var restoring = false

    private fun saveQueue() {
        if (restoring) return
        val player = session?.player ?: return
        val songs = (0 until player.mediaItemCount).map { player.getMediaItemAt(it).toSong() }
        queueStore.save(
            SavedQueue(
                songs = songs,
                index = player.currentMediaItemIndex,
                positionMs = player.currentPosition,
                shuffle = player.shuffleModeEnabled,
                repeatMode = player.repeatMode,
            )
        )
    }

    // ------------------------------------------------------------------ scrobbling

    private fun startTicking(player: Player) {
        tickJob?.cancel()
        tickJob = scope.launch {
            var sinceSave = 0
            while (isActive) {
                delay(1000)
                if (player.isPlaying) {
                    playedMs += 1000
                    maybeScrobble(player)
                }
                if (player.isPlaying && ++sinceSave >= 15) { sinceSave = 0; saveQueue() }
            }
        }
    }

    private fun maybeScrobble(player: Player) {
        val id = scrobbleId ?: return
        if (scrobbled) return
        val duration = player.duration.takeIf { it > 0 } ?: return
        if (playedMs >= minOf(duration / 2, 4 * 60_000L)) {
            scrobbled = true
            scope.launch { container.api.scrobble(id, submission = true) }
        }
    }

    private fun onNewTrack(item: MediaItem?) {
        scrobbleId = item?.mediaId
        playedMs = 0
        scrobbled = false
        item?.mediaId?.let { id -> scope.launch { container.api.scrobble(id, submission = false) } }
    }

    // ------------------------------------------------------------------ listeners

    private inner class PlayerListener(private val player: ExoPlayer) : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            currentIndex = player.currentMediaItemIndex
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED && player.shuffleModeEnabled) {
                reshuffleAroundCurrent()
            }
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT || mediaItem?.mediaId != scrobbleId) {
                onNewTrack(mediaItem)
            }
            saveQueue()
        }

        override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
            currentIndex = player.currentMediaItemIndex
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            if (shuffleModeEnabled) reshuffleAroundCurrent()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                if (tickJob?.isActive != true) startTicking(player)
            } else {
                saveQueue()
            }
        }

        private fun reshuffleAroundCurrent() {
            currentIndex = player.currentMediaItemIndex
            player.setShuffleOrder(QueueShuffleOrder(player.mediaItemCount) { currentIndex })
        }
    }

    private inner class SessionCallback : MediaSession.Callback {
        /**
         * Controllers may strip the stream URI when items cross the binder, so
         * resolve it again from the media id.
         */
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> {
            val api = container.api
            val resolved = mediaItems.map { item ->
                if (item.localConfiguration != null) item
                else item.buildUpon()
                    .setUri(api.streamUrl(item.mediaId))
                    .setCustomCacheKey(item.mediaId)
                    .build()
            }.toMutableList()
            return Futures.immediateFuture(resolved)
        }

        /** Lets "press play on the headset" resume the last queue after the app was killed. */
        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            isForPlayback: Boolean,
        ): ListenableFuture<MediaItemsWithStartPosition> {
            val saved = queueStore.loadBlocking()
            val api = container.api
            val items = saved?.songs.orEmpty().map { it.toMediaItem(api) }
            return Futures.immediateFuture(
                MediaItemsWithStartPosition(
                    items,
                    saved?.index?.coerceIn(0, (items.size - 1).coerceAtLeast(0)) ?: 0,
                    saved?.positionMs ?: 0L,
                )
            )
        }
    }
}
