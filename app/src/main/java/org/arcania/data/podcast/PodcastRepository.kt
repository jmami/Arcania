package org.arcania.data.podcast

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.arcania.data.SettingsRepository
import org.arcania.data.db.ArcaniaDatabase
import org.arcania.data.db.EPISODE_IN_PROGRESS_AT
import org.arcania.data.db.EPISODE_PLAYED_AT
import org.arcania.data.db.EpisodeDownload
import org.arcania.data.db.EpisodeEntity
import org.arcania.data.db.EpisodeWithPodcast
import org.arcania.data.db.PodcastEntity
import org.arcania.data.db.normalizeSearch
import java.io.File

/**
 * Podcasts, independent of Navidrome: feeds are fetched straight from the web,
 * everything (subscriptions, progress, played state, downloads) is stored in
 * the local database.
 */
class PodcastRepository(
    private val context: Context,
    private val db: ArcaniaDatabase,
    private val http: OkHttpClient,
    private val settings: SettingsRepository,
    private val scope: CoroutineScope,
) {
    val directory = PodcastDirectory(http)
    private val podcasts = db.podcasts()
    private val episodes = db.episodes()

    val dir: File = File(context.filesDir, "podcasts").apply { mkdirs() }

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()
    private val refreshLock = Mutex()

    val subscriptions = podcasts.subscriptions()
    val subscribedFeeds = podcasts.subscribedFeeds()
    fun latest(limit: Int = 200) = episodes.latest(limit)
    fun inProgress() = episodes.inProgress()
    fun downloads() = episodes.downloads()
    fun podcast(id: Long) = podcasts.observe(id)
    fun episodesOf(id: Long) = episodes.byPodcast(id)
    fun episode(id: Long) = episodes.observe(id)
    suspend fun episodeNow(id: Long) = episodes.withPodcast(id)
    fun searchPodcasts(q: String) = podcasts.search(normalizeSearch(q))
    fun searchEpisodes(q: String) = episodes.search(normalizeSearch(q))
    val downloadedBytes: Flow<Long> = episodes.downloadedBytes()

    /** Finished downloads by episode id, read by the player on its loader thread. */
    private val localFiles: StateFlow<Map<Long, String>> = episodes.downloadStates()
        .map { l -> l.filter { it.downloadState == EpisodeDownload.DONE && it.downloadPath != null }.associate { it.id to it.downloadPath!! } }
        .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    fun localPath(episodeId: Long): String? = localFiles.value[episodeId]?.takeIf { File(it).exists() }

    // ------------------------------------------------------------------ feeds

    private suspend fun fetch(url: String): ParsedFeed = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url)
            .header("User-Agent", "Arcania/1.0 (Android podcast client)")
            .build()
        http.newCall(request).execute().use { r ->
            if (!r.isSuccessful) error("HTTP ${r.code}")
            // Redirects (feed moved) resolve relative links against the final URL.
            r.body.byteStream().use { FeedParser.parse(it, r.request.url.toString()) }
        }
    }

    /** Stores [feed] for the podcast at [feedUrl]; returns its id and the ids of episodes seen for the first time. */
    private suspend fun store(feedUrl: String, feed: ParsedFeed, subscribe: Boolean?): Pair<Long, List<Long>> {
        val now = System.currentTimeMillis()
        val existing = podcasts.byFeed(feedUrl)
        val entity = PodcastEntity(
            id = existing?.id ?: 0,
            feedUrl = feedUrl,
            title = feed.title,
            author = feed.author,
            description = feed.description,
            imageUrl = feed.imageUrl ?: existing?.imageUrl,
            link = feed.link,
            subscribed = subscribe ?: existing?.subscribed ?: false,
            subscribedAt = if (subscribe == true && existing?.subscribed != true) now else existing?.subscribedAt ?: 0,
            lastRefresh = now,
            lastError = null,
            search = normalizeSearch(listOfNotNull(feed.title, feed.author).joinToString(" ")),
        )
        val id = if (existing == null) podcasts.insert(entity) else { podcasts.update(entity); existing.id }
        val fresh = episodes.merge(feed.episodes.map { e ->
            EpisodeEntity(
                podcastId = id, guid = e.guid, title = e.title, description = e.description,
                audioUrl = e.audioUrl, mimeType = e.mimeType, sizeBytes = e.sizeBytes, durationSec = e.durationSec,
                pubDate = e.pubDate, imageUrl = e.imageUrl, link = e.link,
                search = normalizeSearch(e.title),
            )
        })
        return id to if (existing == null) emptyList() else fresh
    }

    /** Fetches a feed for preview (or opens it if already known). Returns the podcast id. */
    suspend fun open(feedUrl: String): Long {
        podcasts.byFeed(feedUrl)?.let { known ->
            // Known podcasts open instantly; a preview gets a refresh in the background.
            if (!known.subscribed) scope.launch { runCatching { refresh(known.id) } }
            return known.id
        }
        return store(feedUrl, fetch(feedUrl), subscribe = null).first
    }

    suspend fun open(online: OnlinePodcast): Long {
        val url = online.feedUrl ?: online.itunesId?.let { directory.lookupFeed(it) } ?: error("No feed")
        return open(url)
    }

    /** Subscribes by feed URL (typed by the user). */
    suspend fun subscribeUrl(url: String): Long {
        val id = store(url.trim(), fetch(url.trim()), subscribe = true).first
        return id
    }

    suspend fun setSubscribed(id: Long, subscribed: Boolean) {
        if (subscribed) podcasts.setSubscribed(id, true, System.currentTimeMillis())
        else {
            // Unsubscribing forgets the podcast entirely, like AntennaPod does.
            removeDownloadsNow(episodes.downloadIdsOf(id))
            episodes.deleteOf(id)
            podcasts.delete(id)
        }
    }

    suspend fun refresh(id: Long) {
        val p = podcasts.get(id) ?: return
        val result = runCatching { store(p.feedUrl, fetch(p.feedUrl), subscribe = null) }
        result.onFailure { e -> podcasts.update(p.copy(lastError = e.message ?: e.javaClass.simpleName)) }
        result.getOrNull()?.let { (_, fresh) -> if (p.subscribed) autoDownload(fresh) }
        result.getOrThrow()
    }

    /** Refreshes every subscription. Returns how many feeds failed. */
    suspend fun refreshAll(): Int = refreshLock.withLock {
        _refreshing.value = true
        try {
            var failed = 0
            podcasts.subscribedNow().forEach { p -> if (runCatching { refresh(p.id) }.isFailure) failed++ }
            cleanupPreviews()
            failed
        } finally {
            _refreshing.value = false
        }
    }

    private suspend fun cleanupPreviews() {
        val stale = podcasts.stalePreviews(System.currentTimeMillis() - 24 * 3600_000L)
        stale.forEach { episodes.deleteOf(it); podcasts.delete(it) }
    }

    /** New episodes of a subscription: queue the newest few for download if the user wants that. */
    private suspend fun autoDownload(fresh: List<Long>) {
        if (!settings.current.podcastAutoDownload || fresh.isEmpty()) return
        // Feeds list the newest episodes first.
        download(fresh.take(AUTO_DOWNLOAD_MAX))
    }

    // ------------------------------------------------------------------ playback state

    /**
     * Saves where playback is. Past [EPISODE_PLAYED_AT] the episode counts as listened:
     * while it is still the current item only the flag is set (its download stays, it may
     * still be playing); once [leaving] it, it gets the full [setPlayed] treatment.
     * Listening again to a played episode past [EPISODE_IN_PROGRESS_AT] makes it in progress again.
     */
    suspend fun savePosition(id: Long, positionMs: Long, durationMs: Long = 0, leaving: Boolean = false) {
        val e = episodes.get(id) ?: return
        val total = durationMs.takeIf { it > 0 } ?: (e.durationSec * 1000L)
        val fraction = if (total > 0) positionMs.toFloat() / total else 0f
        val now = System.currentTimeMillis()
        when {
            fraction >= EPISODE_PLAYED_AT ->
                if (leaving) setPlayed(listOf(id), true) else episodes.setPositionAndPlayed(id, positionMs, true, now)
            e.played && fraction >= EPISODE_IN_PROGRESS_AT -> episodes.setPositionAndPlayed(id, positionMs, false, now)
            else -> episodes.setPosition(id, positionMs, now)
        }
    }
    suspend fun saveDuration(id: Long, durationSec: Int) { if (durationSec > 0) episodes.setDuration(id, durationSec) }

    suspend fun setPlayed(ids: List<Long>, played: Boolean) {
        episodes.setPlayed(ids, played, System.currentTimeMillis())
        if (played && settings.current.podcastDeletePlayed) removeDownloadsNow(ids)
    }

    suspend fun markAllPlayed(podcastId: Long) = episodes.markAllPlayed(podcastId)

    // ------------------------------------------------------------------ downloads

    suspend fun download(ids: List<Long>) {
        if (ids.isEmpty()) return
        episodes.queueDownloads(ids, System.currentTimeMillis())
        PodcastWork.startDownloads(context, settings.current.podcastWifiOnly)
    }

    fun removeDownloads(ids: List<Long>) { scope.launch { removeDownloadsNow(ids) } }

    suspend fun removeDownloadsNow(ids: List<Long>) = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext
        episodes.downloadPaths(ids).forEach { File(it).delete() }
        episodes.clearDownloads(ids)
    }

    suspend fun removeAllDownloads() = withContext(Dispatchers.IO) {
        PodcastWork.cancelDownloads(context)
        dir.listFiles()?.forEach { it.delete() }
        episodes.clearDownloads(episodes.allDownloadIds())
    }

    companion object {
        const val AUTO_DOWNLOAD_MAX = 3
    }
}
