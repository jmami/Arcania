package org.sinfonier.playback

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.source.ShuffleOrder
import kotlin.random.Random

/**
 * A shuffle order that behaves the way people expect from a music player:
 *  - "Play next" (an insertion in the middle of the queue) lands right after the
 *    current song in the *shuffled* order, instead of at a random spot.
 *  - "Add to queue" (an append) goes to the end of the shuffled order.
 *  - Enabling shuffle keeps the current song first and shuffles the rest.
 */
@OptIn(UnstableApi::class)
class QueueShuffleOrder private constructor(
    private val shuffled: IntArray,
    private val currentIndex: () -> Int,
) : ShuffleOrder {

    private val indexInShuffled = IntArray(shuffled.size).also { inv ->
        shuffled.forEachIndexed { pos, idx -> inv[idx] = pos }
    }

    constructor(length: Int, currentIndex: () -> Int) :
        this(randomPermutation(length, first = currentIndex()), currentIndex)

    override fun getLength() = shuffled.size

    override fun getNextIndex(index: Int): Int {
        val pos = indexInShuffled[index] + 1
        return if (pos < shuffled.size) shuffled[pos] else androidx.media3.common.C.INDEX_UNSET
    }

    override fun getPreviousIndex(index: Int): Int {
        val pos = indexInShuffled[index] - 1
        return if (pos >= 0) shuffled[pos] else androidx.media3.common.C.INDEX_UNSET
    }

    override fun getLastIndex() = shuffled.lastOrNull() ?: androidx.media3.common.C.INDEX_UNSET
    override fun getFirstIndex() = shuffled.firstOrNull() ?: androidx.media3.common.C.INDEX_UNSET

    override fun cloneAndInsert(insertionIndex: Int, insertionCount: Int): ShuffleOrder {
        if (shuffled.isEmpty()) {
            return QueueShuffleOrder(randomPermutation(insertionCount, first = -1), currentIndex)
        }
        val shifted = shuffled.map { if (it >= insertionIndex) it + insertionCount else it }.toMutableList()
        val inserted = (insertionIndex until insertionIndex + insertionCount).toList()
        if (insertionIndex >= shuffled.size) {
            shifted.addAll(inserted)
        } else {
            val current = currentIndex()
            val currentPos = if (current in shuffled.indices) indexInShuffled[current] else -1
            shifted.addAll(currentPos + 1, inserted)
        }
        return QueueShuffleOrder(shifted.toIntArray(), currentIndex)
    }

    override fun cloneAndRemove(indexFrom: Int, indexToExclusive: Int): ShuffleOrder {
        val count = indexToExclusive - indexFrom
        val result = shuffled
            .filter { it < indexFrom || it >= indexToExclusive }
            .map { if (it >= indexToExclusive) it - count else it }
            .toIntArray()
        return QueueShuffleOrder(result, currentIndex)
    }

    override fun cloneAndClear(): ShuffleOrder = QueueShuffleOrder(IntArray(0), currentIndex)

    companion object {
        private fun randomPermutation(length: Int, first: Int): IntArray {
            val list = (0 until length).toMutableList()
            list.shuffle(Random)
            if (first in 0 until length) {
                list.remove(first); list.add(0, first)
            }
            return list.toIntArray()
        }
    }
}
