package org.arcania.data.youtube

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import java.io.IOException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/** A YouTube video found by the search; only its audio is ever played. */
@kotlinx.serialization.Serializable
data class YouTubeVideo(
    val id: String,
    val title: String,
    val channel: String? = null,
    val thumbnailUrl: String? = null,
    val durationSec: Int = 0,
)

/**
 * YouTube search and audio stream extraction through NewPipeExtractor (the
 * library behind NewPipe's "background" playback). No account, no API key.
 */
class YouTubeRepository(http: OkHttpClient) {
    private val client = http.newBuilder().build()

    @Volatile private var initialized = false

    private fun ensureInit() {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val locale = Locale.getDefault()
            val country = locale.country.takeIf { it.length == 2 } ?: "US"
            NewPipe.init(OkHttpDownloader(client), Localization.fromLocale(locale), ContentCountry(country))
            initialized = true
        }
    }

    suspend fun search(query: String): List<YouTubeVideo> = withContext(Dispatchers.IO) {
        ensureInit()
        val extractor = ServiceList.YouTube.getSearchExtractor(
            query, listOf(YoutubeSearchQueryHandlerFactory.VIDEOS), "",
        )
        extractor.fetchPage()
        extractor.initialPage.items
            .filterIsInstance<StreamInfoItem>()
            .filter { it.infoType == InfoItem.InfoType.STREAM && !it.isLive && !it.isShortFormContent }
            .mapNotNull { item ->
                val id = videoId(item.url) ?: return@mapNotNull null
                YouTubeVideo(
                    id = id,
                    title = item.name,
                    channel = item.uploaderName,
                    thumbnailUrl = item.thumbnails.maxByOrNull { it.height }?.url,
                    durationSec = item.duration.coerceAtLeast(0).toInt(),
                )
            }
    }

    // ------------------------------------------------------------------ audio streams

    private class Resolved(val url: String, val expiresAt: Long)

    private val resolved = ConcurrentHashMap<String, Resolved>()
    private val requestNumber = AtomicLong()

    /**
     * Direct URL of the best audio-only stream of [videoId]. These URLs expire
     * after a few hours, so they are looked up when playback starts and kept
     * in memory until shortly before they expire. Blocking: call it from a
     * loader thread.
     */
    fun audioUrl(videoId: String): String {
        val now = System.currentTimeMillis()
        resolved[videoId]?.takeIf { it.expiresAt > now + 60_000 }?.let { return it.url }
        ensureInit()
        val info = StreamInfo.getInfo(ServiceList.YouTube, watchUrl(videoId))
        val stream = bestAudio(info.audioStreams) ?: throw IOException("No audio stream for $videoId")
        val url = stream.content
        val expire = url.toHttpUrlOrNull()?.queryParameter("expire")?.toLongOrNull()?.times(1000)
        resolved[videoId] = Resolved(url, expire ?: (now + 60 * 60_000))
        return url
    }

    /** Forgets a resolved URL (it failed: probably expired or revoked). */
    fun invalidate(videoId: String) { resolved.remove(videoId) }

    /**
     * Request tweaks googlevideo expects from a player, as NewPipe does: a
     * request number, a POST with a tiny body and browser headers.
     */
    fun playbackRequest(url: String): PlaybackRequest {
        val playback = url.toHttpUrlOrNull()?.encodedPath?.startsWith("/videoplayback") == true
        val finalUrl = if (playback && "&rn=" !in url) url + "&rn=" + requestNumber.getAndIncrement() else url
        val headers = buildMap {
            if (YoutubeParsingHelper.isWebStreamingUrl(finalUrl)) {
                put("Origin", YOUTUBE)
                put("Referer", YOUTUBE)
                put("Sec-Fetch-Dest", "empty")
                put("Sec-Fetch-Mode", "cors")
                put("Sec-Fetch-Site", "cross-site")
            }
            put(
                "User-Agent",
                if (YoutubeParsingHelper.isVisionOsStreamingUrl(finalUrl)) YoutubeParsingHelper.getVisionOsUserAgent(null)
                else USER_AGENT,
            )
        }
        return PlaybackRequest(finalUrl, headers, if (playback) POST_BODY else null)
    }

    class PlaybackRequest(val url: String, val headers: Map<String, String>, val postBody: ByteArray?)

    private fun bestAudio(streams: List<AudioStream>): AudioStream? {
        val playable = streams.filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
        // Dubbed / descriptive tracks exist on some videos: prefer the original one.
        val original = playable.filter { it.audioTrackType == null || it.audioTrackType == AudioTrackType.ORIGINAL }
        return original.ifEmpty { playable }.maxByOrNull { it.averageBitrate.takeIf { b -> b > 0 } ?: it.bitrate }
    }

    private val StreamInfoItem.isLive
        get() = streamType == StreamType.LIVE_STREAM || streamType == StreamType.AUDIO_LIVE_STREAM

    companion object {
        private const val YOUTUBE = "https://www.youtube.com"
        const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:153.0) Gecko/20100101 Firefox/153.0"
        private val POST_BODY = byteArrayOf(0x78, 0)

        fun watchUrl(videoId: String) = "$YOUTUBE/watch?v=$videoId"

        fun videoId(url: String): String? = runCatching {
            ServiceList.YouTube.streamLHFactory.getId(url)
        }.getOrNull()
    }
}

/** NewPipeExtractor's HTTP access, over the app's OkHttp client. */
private class OkHttpDownloader(private val client: OkHttpClient) : Downloader() {
    override fun execute(request: Request): Response {
        val body = request.dataToSend()?.toRequestBody()
        val builder = okhttp3.Request.Builder()
            .method(request.httpMethod(), body)
            .url(request.url())
            .header("User-Agent", YouTubeRepository.USER_AGENT)
        request.headers().forEach { (name, values) ->
            builder.removeHeader(name)
            values.forEach { builder.addHeader(name, it) }
        }
        client.newCall(builder.build()).execute().use { response ->
            if (response.code == 429) throw ReCaptchaException("reCaptcha challenge requested", request.url())
            return Response(
                response.code,
                response.message,
                response.headers.toMultimap(),
                response.body.string(),
                response.request.url.toString(),
            )
        }
    }
}
