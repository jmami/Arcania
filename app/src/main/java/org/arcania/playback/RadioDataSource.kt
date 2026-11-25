package org.arcania.playback

import android.net.Uri
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Sends internet radio requests straight to the network and everything else
 * through the cache: a live stream never ends, so caching it would only fill
 * the disk and lock a cache span forever.
 */
@OptIn(UnstableApi::class)
class RadioRoutingDataSource(
    private val cached: DataSource,
    private val direct: DataSource,
) : DataSource {
    private var current: DataSource? = null

    override fun addTransferListener(transferListener: TransferListener) {
        cached.addTransferListener(transferListener)
        direct.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        // Podcast episodes are long one-off files: caching them would only evict music.
        // YouTube streams are POST requests to short-lived URLs: not cacheable either.
        val key = dataSpec.key
        val source = if (key != null && (key.isRadioId || key.isPodcastId || key.isYoutubeId)) direct else cached
        current = source
        return source.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int = current!!.read(buffer, offset, length)
    override fun getUri(): Uri? = current?.uri
    override fun getResponseHeaders(): Map<String, List<String>> = current?.responseHeaders ?: emptyMap()
    override fun close() {
        try { current?.close() } finally { current = null }
    }

    class Factory(private val cached: DataSource.Factory, private val direct: DataSource.Factory) : DataSource.Factory {
        override fun createDataSource(): DataSource = RadioRoutingDataSource(cached.createDataSource(), direct.createDataSource())
    }
}

/**
 * Many stations publish a .pls / .m3u playlist instead of the stream itself.
 * Returns the first stream URL inside it, or the URL unchanged. Blocking: call
 * it from a loader thread.
 */
fun resolveRadioPlaylist(http: OkHttpClient, uri: Uri): Uri {
    val path = uri.path?.lowercase() ?: return uri
    if (!path.endsWith(".pls") && !path.endsWith(".m3u")) return uri
    return runCatching {
        http.newCall(Request.Builder().url(uri.toString()).build()).execute().use { response ->
            val body = response.body.string().take(64 * 1024)
            body.lineSequence()
                .map { it.trim() }
                .map { if (it.startsWith("File", ignoreCase = true) && '=' in it) it.substringAfter('=').trim() else it }
                .firstOrNull { it.startsWith("http://", true) || it.startsWith("https://", true) }
                ?.toUri()
        }
    }.getOrNull() ?: uri
}
