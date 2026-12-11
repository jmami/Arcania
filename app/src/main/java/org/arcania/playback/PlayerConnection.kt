package org.arcania.playback

import android.content.ComponentName
import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch
import org.arcania.container
import org.arcania.data.api.Song

/** One row of the queue as shown to the user, in actual play order. */
data class QueueEntry(
    /** Index in the underlying (unshuffled) playlist. */
    val index: Int,
    val item: MediaItem,
    /** Stable key for lists (the entry's queue id), survives reordering. */
    val key: String,
)

data class PlayerState(
    val connected: Boolean = false,
    val current: MediaItem? = null,
    val currentIndex: Int = C.INDEX_UNSET,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    /** Playing, or about to (still loading): the button shows pause. */
    val playWhenReady: Boolean = false,
    val shuffle: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val durationMs: Long = 0,
    val queue: List<QueueEntry> = emptyList(),
    /** Position of the current item inside [queue]. */
    val queuePosition: Int = -1,
    val hasNext: Boolean = false,
    val hasPrevious: Boolean = false,
    val speed: Float = 1f,
    /** The player stopped on an error (typically the server could not be reached). */
    val error: Boolean = false,
) {
    val hasMedia get() = current != null
    /** The current item is a live internet radio stream. */
    val isRadio get() = current?.isRadio == true
    /** The current item is a podcast episode. */
    val isPodcast get() = current?.isPodcast == true
}

/**
 * UI-side facade over a [MediaController] bound to [PlaybackService]. Exposes the
 * player as immutable state and offers the operations the screens need.
 */
class PlayerConnection(private val context: Context, private val scope: CoroutineScope) {

    private val api get() = context.container.api

    private var future: ListenableFuture<MediaController>? = null
    private val controller = MutableStateFlow<MediaController?>(null)

    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    /** Human readable origin of the current queue ("Album · Kind of Blue"). */
    private val _source = MutableStateFlow<String?>(null)
    val source: StateFlow<String?> = _source.asStateFlow()

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = refresh()
    }

    fun connect() {
        if (future != null) return
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val f = MediaController.Builder(context, token).buildAsync()
        future = f
        scope.launch {
            val c = runCatching { f.await() }.getOrNull() ?: run { future = null; return@launch }
            c.addListener(listener)
            controller.value = c
            refresh()
        }
    }

    fun disconnect() {
        controller.value?.removeListener(listener)
        future?.let { MediaController.releaseFuture(it) }
        future = null
        controller.value = null
        _state.value = _state.value.copy(connected = false, isPlaying = false)
    }

    private suspend fun awaitController(): MediaController {
        connect()
        return controller.filterNotNull().first()
    }

    private fun withController(block: MediaController.() -> Unit) {
        val c = controller.value
        if (c != null) c.block() else scope.launch { awaitController().block() }
    }

    private fun refresh() {
        val c = controller.value ?: return
        val timeline = c.currentTimeline
        val shuffle = c.shuffleModeEnabled
        // Shuffle reorders the queue itself, so the physical order is the play order.
        val order = playOrder(timeline, false)
        val seen = HashMap<String, Int>()
        val queue = order.map { idx ->
            val item = c.getMediaItemAt(idx)
            // Queue ids are unique; the counter only guards against items without one.
            val n = seen.merge(item.qid, 1, Int::plus)!!
            QueueEntry(idx, item, if (n == 1) item.qid else "${item.qid}#$n")
        }
        val currentIndex = c.currentMediaItemIndex
        _state.value = PlayerState(
            connected = true,
            current = c.currentMediaItem,
            currentIndex = currentIndex,
            isPlaying = c.isPlaying,
            isBuffering = c.playbackState == Player.STATE_BUFFERING,
            playWhenReady = c.isPlaying || (c.playWhenReady && c.playbackState == Player.STATE_BUFFERING && c.playerError == null),
            shuffle = shuffle,
            repeatMode = c.repeatMode,
            durationMs = c.duration.takeIf { it != C.TIME_UNSET && it > 0 }
                ?: ((c.currentMediaItem?.mediaMetadata?.durationMs) ?: 0L),
            queue = queue,
            queuePosition = queue.indexOfFirst { it.index == currentIndex },
            hasNext = c.hasNextMediaItem(),
            hasPrevious = c.hasPreviousMediaItem(),
            speed = c.playbackParameters.speed,
            error = c.playerError != null,
        )
        watchLoading(c)
    }

    // ------------------------------------------------------------------ server watchdog

    private var loadingWatch: kotlinx.coroutines.Job? = null

    /**
     * A track that keeps loading for longer than the configured timeout, or a
     * playback error, makes the server monitor check whether Navidrome answers.
     */
    private fun watchLoading(c: MediaController) {
        val server = context.container.server
        // Radio, podcasts and YouTube do not come from Navidrome: their failures say nothing about it.
        val radio = c.currentMediaItem?.let { it.isRadio || it.isPodcast || it.isYoutube } == true
        if (c.playerError != null && !radio) server.suspect()
        val stuck = c.playbackState == Player.STATE_BUFFERING && c.playWhenReady && !radio
        if (!stuck) { loadingWatch?.cancel(); loadingWatch = null; return }
        if (loadingWatch?.isActive == true) return
        loadingWatch = scope.launch {
            delay(context.container.settings.current.serverTimeoutSec * 1000L)
            val now = controller.value ?: return@launch
            if (now.playbackState == Player.STATE_BUFFERING && now.playWhenReady) {
                if (!server.ping()) server.markDown()
            }
        }
    }

    private var resumeAfterOutage = false

    /** The server is down: stop spinning on a track that cannot load. */
    fun pauseForOutage() = withController {
        if (currentMediaItem?.let { it.isRadio || it.isPodcast || it.isYoutube } == true) return@withController
        if (playWhenReady && (playbackState == Player.STATE_BUFFERING || playerError != null)) {
            resumeAfterOutage = true
            pause()
        }
    }

    /** The server is back: restart playback that failed or was paused while it was down. */
    fun retryAfterOutage() = withController {
        if (playerError != null || playbackState == Player.STATE_IDLE) {
            if (mediaItemCount > 0) prepare()
        }
        if (resumeAfterOutage) { resumeAfterOutage = false; play() }
    }

    private fun playOrder(timeline: Timeline, shuffle: Boolean): List<Int> {
        if (timeline.isEmpty) return emptyList()
        val result = ArrayList<Int>(timeline.windowCount)
        var i = timeline.getFirstWindowIndex(shuffle)
        while (i != C.INDEX_UNSET && result.size < timeline.windowCount) {
            result += i
            i = timeline.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, shuffle)
        }
        return result
    }

    /** Emits the playback position a few times per second while collected. */
    fun positionFlow(intervalMs: Long = 250): Flow<Long> = flow {
        while (true) {
            emit(controller.value?.currentPosition ?: 0L)
            delay(intervalMs)
        }
    }

    val currentPosition: Long get() = controller.value?.currentPosition ?: 0L

    // ------------------------------------------------------------------ transport

    fun togglePlay() = withController {
        // Loading counts as playing: the button must be able to stop a track that hangs.
        val wantsToPlay = isPlaying || (playWhenReady && playbackState == Player.STATE_BUFFERING && playerError == null)
        if (wantsToPlay) pause() else {
            if (playbackState == Player.STATE_IDLE) prepare()
            if (playbackState == Player.STATE_ENDED) seekToDefaultPosition(0)
            play()
        }
    }

    fun next() = withController { seekToNext() }
    fun previous() = withController { seekToPrevious() }
    /** Always goes to the previous track (never just restarts the current one). */
    fun previousTrack() = withController { seekToPreviousMediaItem() }
    fun seekTo(ms: Long) = withController { seekTo(ms) }
    fun skipToQueueItem(index: Int) = withController { seekToDefaultPosition(index); play() }

    /** Podcast transport: back 10 s / forward 30 s (increments set on the player). */
    fun seekBack() = withController { seekBack() }
    fun seekForward() = withController { seekForward() }

    fun toggleShuffle() = withController { shuffleModeEnabled = !shuffleModeEnabled }

    fun cycleRepeat() = withController {
        repeatMode = when (repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    // ------------------------------------------------------------------ queue

    fun playSongs(songs: List<Song>, startIndex: Int = 0, shuffle: Boolean = false, source: String? = null) {
        if (songs.isEmpty()) return
        val items = songs.map { it.toMediaItem(api) }
        _source.value = source
        withController {
            val start = if (shuffle && startIndex == 0) items.indices.random() else startIndex
            setMediaItems(items, start.coerceIn(0, items.lastIndex), 0)
            // Applied after the new queue so the service shuffles (or restores) this one.
            shuffleModeEnabled = shuffle
            prepare()
            play()
        }
    }

    /**
     * Starts a mix built around [seed]: if [seed] is already playing it keeps
     * playing and the rest of the queue is replaced by [mix]; otherwise [seed]
     * starts now followed by [mix].
     */
    fun playMix(seed: Song, mix: List<Song>, source: String?) = playCollectionMix(listOf(seed), mix, source)

    /**
     * A mix built around a whole collection: if one of [collection]'s songs is
     * playing it keeps playing, followed by the rest of the collection and [mix];
     * otherwise the collection plays from its start followed by [mix]. Either way
     * the previous queue is replaced.
     */
    fun playCollectionMix(collection: List<Song>, mix: List<Song>, source: String?) {
        if (collection.isEmpty()) return
        withController {
            val at = if (mediaItemCount > 0) collection.indexOfFirst { it.id == currentMediaItem?.mediaId } else -1
            if (at >= 0) {
                _source.value = source
                // Back to queue order first, so "the rest" is well defined.
                shuffleModeEnabled = false
                val now = currentMediaItemIndex
                if (now + 1 < mediaItemCount) removeMediaItems(now + 1, mediaItemCount)
                if (now > 0) removeMediaItems(0, now)
                val ended = playbackState == Player.STATE_ENDED
                addMediaItems((collection.drop(at + 1) + mix).map { it.toMediaItem(api) })
                // A song that had already finished starts again rather than skipping ahead.
                if (ended) seekToDefaultPosition(0)
                if (!isPlaying) { prepare(); play() }
            } else {
                playSongs(collection + mix, source = source)
            }
        }
    }

    fun playNext(songs: List<Song>) {
        if (songs.isEmpty()) return
        withController {
            if (mediaItemCount == 0) playSongs(songs)
            else addMediaItems(currentMediaItemIndex + 1, songs.map { it.toMediaItem(api) })
        }
    }

    /** Plays the audio of YouTube [videos] as the queue, starting at [index]. */
    fun playYoutube(videos: List<org.arcania.data.youtube.YouTubeVideo>, index: Int, source: String? = null) {
        if (videos.isEmpty()) return
        val items = videos.map { it.toMediaItem() }
        _source.value = source
        withController {
            setMediaItems(items, index.coerceIn(0, items.lastIndex), 0)
            shuffleModeEnabled = false
            prepare()
            play()
        }
    }

    /**
     * Plays [stations] as the queue, starting at [index], so next / previous
     * switch between stations.
     */
    fun playRadio(stations: List<org.arcania.data.api.RadioStation>, index: Int, source: String? = null) {
        if (stations.isEmpty()) return
        val items = stations.map { it.toMediaItem() }
        _source.value = source
        withController {
            setMediaItems(items, index.coerceIn(0, items.lastIndex), 0)
            shuffleModeEnabled = false
            prepare()
            play()
        }
    }

    /**
     * Plays podcast [episodes] as the queue starting at [index], resuming the
     * first one where it was left.
     */
    fun playEpisodes(episodes: List<org.arcania.data.db.EpisodeWithPodcast>, index: Int = 0, source: String? = null) {
        if (episodes.isEmpty()) return
        val start = index.coerceIn(0, episodes.lastIndex)
        val first = episodes[start].episode
        val position = if (!first.played && first.positionMs > 3000) first.positionMs else 0L
        val items = episodes.map { it.toMediaItem() }
        _source.value = source
        withController {
            setMediaItems(items, start, position)
            shuffleModeEnabled = false
            repeatMode = Player.REPEAT_MODE_OFF
            prepare()
            play()
        }
    }

    fun playEpisodeNext(episodes: List<org.arcania.data.db.EpisodeWithPodcast>) {
        if (episodes.isEmpty()) return
        withController {
            if (mediaItemCount == 0) playEpisodes(episodes)
            else addMediaItems(currentMediaItemIndex + 1, episodes.map { it.toMediaItem() })
        }
    }

    fun queueEpisodes(episodes: List<org.arcania.data.db.EpisodeWithPodcast>) {
        if (episodes.isEmpty()) return
        withController {
            if (mediaItemCount == 0) playEpisodes(episodes)
            else addMediaItems(episodes.map { it.toMediaItem() })
        }
    }

    fun addToQueue(songs: List<Song>) {
        if (songs.isEmpty()) return
        withController {
            if (mediaItemCount == 0) playSongs(songs)
            else addMediaItems(songs.map { it.toMediaItem(api) })
        }
    }

    fun removeFromQueue(index: Int) = withController { removeMediaItem(index) }

    fun moveQueueItem(from: Int, to: Int) = withController { if (from != to) moveMediaItem(from, to) }

    fun clearUpcoming() = withController {
        val cur = currentMediaItemIndex
        if (cur + 1 < mediaItemCount) removeMediaItems(cur + 1, mediaItemCount)
    }

    private fun Player.indexOfQid(qid: String): Int =
        (0 until mediaItemCount).firstOrNull { getMediaItemAt(it).qid == qid } ?: -1

    /**
     * Moves a queued entry so it plays right after the current song. Entries are
     * looked up by queue id at call time, so a repeated gesture is harmless.
     */
    fun playNextFromQueue(qid: String) = withController {
        val index = indexOfQid(qid)
        val cur = currentMediaItemIndex
        if (index < 0 || index == cur || index == cur + 1) return@withController
        moveMediaItem(index, if (index < cur) cur else cur + 1)
    }

    fun removeFromQueue(qid: String) = withController {
        val index = indexOfQid(qid)
        if (index >= 0 && index != currentMediaItemIndex) removeMediaItem(index)
    }

    fun setSpeed(speed: Float) = withController { setPlaybackSpeed(speed) }

    fun stopAndClear() = withController {
        stop()
        clearMediaItems()
        _source.value = null
    }
}
