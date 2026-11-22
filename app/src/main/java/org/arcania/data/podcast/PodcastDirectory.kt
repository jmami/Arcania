package org.arcania.data.podcast

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale

/** A podcast found in the online directory. [feedUrl] may need a lookup (top charts only give the id). */
data class OnlinePodcast(
    val itunesId: Long?,
    val title: String,
    val author: String?,
    val imageUrl: String?,
    val feedUrl: String?,
    val episodeCount: Int?,
    val genre: String?,
)

/**
 * Online podcast directory backed by the public iTunes Search API, the same
 * keyless source AntennaPod uses for its search and top lists.
 */
class PodcastDirectory(private val http: OkHttpClient) {
    private val json = Json { ignoreUnknownKeys = true }

    private val country: String
        get() = Locale.getDefault().country.lowercase(Locale.ROOT).takeIf { it.length == 2 } ?: "us"

    suspend fun search(term: String): List<OnlinePodcast> = withContext(Dispatchers.IO) {
        val url = "https://itunes.apple.com/search".toHttpUrl().newBuilder()
            .addQueryParameter("media", "podcast")
            .addQueryParameter("term", term)
            .addQueryParameter("limit", "50")
            .addQueryParameter("country", country)
            .build()
        results(get(url.toString())).filter { it.feedUrl != null }
    }

    /** Most popular podcasts in the device's country. */
    suspend fun top(limit: Int = 25): List<OnlinePodcast> = withContext(Dispatchers.IO) {
        val body = get("https://rss.marketingtools.apple.com/api/v2/$country/podcasts/top/$limit/podcasts.json")
        val list = json.parseToJsonElement(body).jsonObject["feed"]?.jsonObject?.get("results")?.jsonArray ?: JsonArray(emptyList())
        list.mapNotNull { el ->
            val o = el.jsonObject
            val name = o.str("name") ?: return@mapNotNull null
            OnlinePodcast(
                itunesId = o.str("id")?.toLongOrNull(),
                title = name,
                author = o.str("artistName"),
                imageUrl = o.str("artworkUrl100")?.replace("100x100", "600x600"),
                feedUrl = null,
                episodeCount = null,
                genre = (o["genres"] as? JsonArray)?.firstOrNull()?.jsonObject?.str("name"),
            )
        }
    }

    /** Feed URL of an iTunes podcast id. */
    suspend fun lookupFeed(itunesId: Long): String? = withContext(Dispatchers.IO) {
        results(get("https://itunes.apple.com/lookup?id=$itunesId")).firstOrNull()?.feedUrl
    }

    private fun results(body: String): List<OnlinePodcast> {
        val list = json.parseToJsonElement(body).jsonObject["results"]?.jsonArray ?: return emptyList()
        return list.mapNotNull { el ->
            val o = el.jsonObject
            OnlinePodcast(
                itunesId = o.str("collectionId")?.toLongOrNull(),
                title = o.str("collectionName") ?: o.str("trackName") ?: return@mapNotNull null,
                author = o.str("artistName"),
                imageUrl = o.str("artworkUrl600") ?: o.str("artworkUrl100"),
                feedUrl = o.str("feedUrl"),
                episodeCount = o["trackCount"]?.jsonPrimitive?.intOrNull,
                genre = o.str("primaryGenreName"),
            )
        }
    }

    private fun get(url: String): String =
        http.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) error("HTTP ${r.code}")
            r.body.string()
        }

    private fun JsonObject.str(key: String): String? = this[key]?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }
}
