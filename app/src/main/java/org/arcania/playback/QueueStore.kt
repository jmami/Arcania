package org.arcania.playback

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.arcania.data.api.Song
import java.io.File
import java.util.concurrent.Executors

@Serializable
data class SavedQueue(
    val songs: List<Song>,
    val index: Int,
    val positionMs: Long,
    val shuffle: Boolean,
    val repeatMode: Int,
    /** When shuffled: the pre-shuffle order, as positions in [songs]. */
    val original: List<Int>? = null,
    /** Radio stations in the queue (their entries in [songs] carry a "radio:" id). */
    val radios: List<org.arcania.data.api.RadioStation> = emptyList(),
    /** Positions in [songs] added automatically when the queue ran out. */
    val auto: List<Int> = emptyList(),
    /** Podcast episodes in the queue (their entries in [songs] carry a "podcast:" id). */
    val episodes: List<SavedEpisode> = emptyList(),
    /** YouTube videos in the queue (their entries in [songs] carry a "yt:" id). */
    val videos: List<org.arcania.data.youtube.YouTubeVideo> = emptyList(),
)

/** Persists the play queue so it survives the process being killed. */
class QueueStore(context: Context) {
    private val file = File(context.filesDir, "queue.json")
    private val json = Json { ignoreUnknownKeys = true }
    private val writer = Executors.newSingleThreadExecutor()

    fun save(queue: SavedQueue) {
        val text = json.encodeToString(SavedQueue.serializer(), queue)
        writer.execute {
            runCatching {
                val tmp = File(file.parentFile, "queue.json.tmp")
                tmp.writeText(text)
                tmp.renameTo(file)
            }
        }
    }

    fun loadBlocking(): SavedQueue? = runCatching {
        if (!file.exists()) null else json.decodeFromString(SavedQueue.serializer(), file.readText())
    }.getOrNull()

    suspend fun load(): SavedQueue? = withContext(Dispatchers.IO) { loadBlocking() }

    fun clear() { writer.execute { file.delete() } }
}
