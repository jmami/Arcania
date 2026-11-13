package org.sinfonier.playback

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
import org.sinfonier.container
import org.sinfonier.data.api.Song

/** One row of the queue as shown to the user, in actual play order. */
data class QueueEntry(
    /** Index in the underlying (unshuffled) playlist. */
    val index: Int,
    val item: MediaItem,
    /** Stable key for lists: media id + occurrence, survives reordering. */
    val key: String,
)

data class PlayerState(
    val connected: Boolean = false,
    val current: MediaItem? = null,
    val currentIndex: Int = C.INDEX_UNSET,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val shuffle: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val durationMs: Long = 0,
    val queue: List<QueueEntry> = emptyList(),
    /** Position of the current item inside [queue]. */
    val queuePosition: Int = -1,
    val hasNext: Boolean = false,
    val hasPrevious: Boolean = false,
) {
    val hasMedia get() = current != null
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
        val order = playOrder(timeline, shuffle)
        val seen = HashMap<String, Int>()
        val queue = order.map { idx ->
            val item = c.getMediaItemAt(idx)
            val n = seen.merge(item.mediaId, 1, Int::plus)!!
            QueueEntry(idx, item, "${item.mediaId}#$n")
        }
        val currentIndex = c.currentMediaItemIndex
        _state.value = PlayerState(
            connected = true,
            current = c.currentMediaItem,
            currentIndex = currentIndex,
            isPlaying = c.isPlaying,
            isBuffering = c.playbackState == Player.STATE_BUFFERING,
            shuffle = shuffle,
            repeatMode = c.repeatMode,
            durationMs = c.duration.takeIf { it != C.TIME_UNSET && it > 0 }
                ?: ((c.currentMediaItem?.mediaMetadata?.durationMs) ?: 0L),
            queue = queue,
            queuePosition = queue.indexOfFirst { it.index == currentIndex },
            hasNext = c.hasNextMediaItem(),
            hasPrevious = c.hasPreviousMediaItem(),
        )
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
        if (isPlaying) pause() else {
            if (playbackState == Player.STATE_IDLE) prepare()
            if (playbackState == Player.STATE_ENDED) seekToDefaultPosition(0)
            play()
        }
    }

    fun next() = withController { seekToNext() }
    fun previous() = withController { seekToPrevious() }
    fun seekTo(ms: Long) = withController { seekTo(ms) }
    fun skipToQueueItem(index: Int) = withController { seekToDefaultPosition(index); play() }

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
            shuffleModeEnabled = shuffle
            val start = if (shuffle && startIndex == 0) items.indices.random() else startIndex
            setMediaItems(items, start.coerceIn(0, items.lastIndex), 0)
            prepare()
            play()
        }
    }

    fun playNext(songs: List<Song>) {
        if (songs.isEmpty()) return
        withController {
            if (mediaItemCount == 0) playSongs(songs)
            else addMediaItems(currentMediaItemIndex + 1, songs.map { it.toMediaItem(api) })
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
        if (shuffleModeEnabled) {
            val upcoming = _state.value.queue.drop(_state.value.queuePosition + 1).map { it.index }
            upcoming.sortedDescending().forEach { removeMediaItem(it) }
        } else if (cur + 1 < mediaItemCount) {
            removeMediaItems(cur + 1, mediaItemCount)
        }
    }

    fun stopAndClear() = withController {
        stop()
        clearMediaItems()
        _source.value = null
    }
}
