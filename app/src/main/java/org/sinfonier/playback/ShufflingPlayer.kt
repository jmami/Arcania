package org.sinfonier.playback

import androidx.annotation.OptIn
import androidx.media3.common.FlagSet
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ShuffleOrder
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Shuffle the way a music app user expects it (Symfonium style):
 *
 *  - Turning shuffle on physically reorders the songs that haven't played yet
 *    (everything after the current one). Played songs and the current song keep
 *    their place, so the queue screen doesn't jump; it shows exactly what will
 *    play next and songs can still be dragged around or swiped away.
 *  - Turning it off restores the order the queue had before shuffling,
 *    including any manual reordering done before shuffle was enabled.
 *  - Songs added while shuffled are slotted into that original order too:
 *    "play next" right after the current song, "add to queue" at the end.
 *
 * ExoPlayer's own shuffle mode is never used; its shuffle order is the
 * identity so every controller sees the queue in its real playing order.
 */
@OptIn(UnstableApi::class)
class ShufflingPlayer(private val exo: ExoPlayer) : ForwardingPlayer(exo) {

    private var shuffled = false

    /** Queue ids in the order they had before shuffle was turned on. */
    private val original = mutableListOf<String>()

    private val listeners = CopyOnWriteArraySet<Player.Listener>()

    /** True while the queue is being rearranged; intermediate states should be ignored. */
    var reordering = false
        private set

    init {
        exo.setShuffleOrder(ShuffleOrder.UnshuffledShuffleOrder(0))
        exo.shuffleModeEnabled = false
    }

    // ------------------------------------------------------------------ state

    override fun addListener(listener: Player.Listener) {
        super.addListener(listener)
        listeners += listener
    }

    override fun removeListener(listener: Player.Listener) {
        super.removeListener(listener)
        listeners -= listener
    }

    override fun getShuffleModeEnabled(): Boolean = shuffled

    override fun setShuffleModeEnabled(shuffleModeEnabled: Boolean) {
        if (shuffleModeEnabled == shuffled) return
        if (shuffleModeEnabled) {
            original.clear()
            original += qids()
            shuffled = true
            applyOrder(shuffledOrder(fresh = false))
        } else {
            shuffled = false
            applyOrder(restoredOrder())
            original.clear()
        }
        notifyShuffleChanged()
    }

    /** Original order (as positions in the current queue) for persistence; null if not shuffled. */
    fun originalPositions(): List<Int>? {
        if (!shuffled) return null
        val positions = qids().withIndex().associate { (i, q) -> q to i }
        return original.mapNotNull { positions[it] }
    }

    /** Re-enters shuffle mode after a restore without reshuffling the (already shuffled) queue. */
    fun restoreShuffle(originalPositions: List<Int>) {
        val ids = qids()
        original.clear()
        original += originalPositions.mapNotNull { ids.getOrNull(it) }
        // Anything the saved order didn't know about keeps its place at the end.
        original += ids.filter { it !in original }
        shuffled = true
        notifyShuffleChanged()
    }

    // ------------------------------------------------------------------ queue edits

    override fun addMediaItem(mediaItem: MediaItem) = addMediaItems(exo.mediaItemCount, mutableListOf(mediaItem))
    override fun addMediaItem(index: Int, mediaItem: MediaItem) = addMediaItems(index, mutableListOf(mediaItem))
    override fun addMediaItems(mediaItems: MutableList<MediaItem>) = addMediaItems(exo.mediaItemCount, mediaItems)

    override fun addMediaItems(index: Int, mediaItems: MutableList<MediaItem>) {
        if (shuffled) {
            val ids = mediaItems.map { it.qid }
            if (index >= exo.mediaItemCount) {
                original += ids
            } else {
                // "Play next": right after the current song in the original order too.
                val current = exo.currentMediaItem?.qid
                val pos = original.indexOf(current)
                original.addAll(if (pos >= 0) pos + 1 else original.size, ids)
            }
        }
        exo.addMediaItems(index, mediaItems)
    }

    override fun setMediaItem(mediaItem: MediaItem) = setMediaItems(mutableListOf(mediaItem))
    override fun setMediaItem(mediaItem: MediaItem, startPositionMs: Long) = setMediaItems(mutableListOf(mediaItem), 0, startPositionMs)
    override fun setMediaItem(mediaItem: MediaItem, resetPosition: Boolean) = setMediaItems(mutableListOf(mediaItem), resetPosition)

    override fun setMediaItems(mediaItems: MutableList<MediaItem>) {
        exo.setMediaItems(mediaItems)
        afterNewQueue()
    }

    override fun setMediaItems(mediaItems: MutableList<MediaItem>, resetPosition: Boolean) {
        exo.setMediaItems(mediaItems, resetPosition)
        afterNewQueue()
    }

    override fun setMediaItems(mediaItems: MutableList<MediaItem>, startIndex: Int, startPositionMs: Long) {
        exo.setMediaItems(mediaItems, startIndex, startPositionMs)
        afterNewQueue()
    }

    override fun clearMediaItems() {
        original.clear()
        exo.clearMediaItems()
    }

    /** A brand new queue while shuffled gets shuffled too (e.g. "shuffle album"). */
    private fun afterNewQueue() {
        original.clear()
        if (shuffled) {
            original += qids()
            applyOrder(shuffledOrder(fresh = true))
        }
    }

    // ------------------------------------------------------------------ helpers

    private fun qids(): List<String> = (0 until exo.mediaItemCount).map { exo.getMediaItemAt(it).qid }

    /**
     * [fresh] (a brand new queue): the starting song first and everything else
     * shuffled. Otherwise only the songs after the current one are shuffled.
     */
    private fun shuffledOrder(fresh: Boolean): List<String> {
        val ids = qids()
        val current = exo.currentMediaItem?.qid ?: return ids.shuffled()
        if (fresh) return listOf(current) + (ids - current).shuffled()
        val cur = exo.currentMediaItemIndex
        return ids.subList(0, cur + 1) + ids.subList(cur + 1, ids.size).shuffled()
    }

    private fun restoredOrder(): List<String> {
        val rank = original.withIndex().associate { (i, q) -> q to i }
        return qids().sortedBy { rank[it] ?: Int.MAX_VALUE }
    }

    /**
     * Rearranges the queue into [target] without interrupting the current song:
     * everything but the current item is removed and re-inserted around it.
     */
    private fun applyOrder(target: List<String>) {
        val count = exo.mediaItemCount
        if (count < 2) return
        val items = (0 until count).map { exo.getMediaItemAt(it) }
        val byId = items.associateBy { it.qid }
        val ordered = target.mapNotNull { byId[it] }
        val cur = exo.currentMediaItemIndex
        val curId = items[cur].qid
        val pos = ordered.indexOfFirst { it.qid == curId }
        if (pos < 0 || ordered.size != count) return
        if (ordered.map { it.qid } == items.map { it.qid }) return

        reordering = true
        try {
            if (cur + 1 < count) exo.removeMediaItems(cur + 1, count)
            if (cur > 0) exo.removeMediaItems(0, cur)
            val before = ordered.subList(0, pos)
            val after = ordered.subList(pos + 1, ordered.size)
            if (before.isNotEmpty()) exo.addMediaItems(0, before)
            if (after.isNotEmpty()) exo.addMediaItems(after)
        } finally {
            reordering = false
        }
    }

    private fun notifyShuffleChanged() {
        val events = Player.Events(FlagSet.Builder().add(Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED).build())
        listeners.forEach {
            it.onShuffleModeEnabledChanged(shuffled)
            it.onEvents(this, events)
        }
    }
}
