package org.arcania.data.podcast

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.InputStream
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ParsedFeed(
    val title: String,
    val author: String?,
    val description: String?,
    val imageUrl: String?,
    val link: String?,
    val episodes: List<ParsedEpisode>,
)

data class ParsedEpisode(
    val guid: String,
    val title: String,
    val description: String?,
    val audioUrl: String,
    val mimeType: String?,
    val sizeBytes: Long,
    val durationSec: Int,
    val pubDate: Long,
    val imageUrl: String?,
    val link: String?,
)

/**
 * Minimal RSS 2.0 / iTunes / Atom podcast feed parser (the same namespaces
 * AntennaPod's parser understands). Items without an audio enclosure are skipped.
 */
object FeedParser {
    private const val ITUNES = "http://www.itunes.com/dtds/podcast-1.0.dtd"
    private const val CONTENT = "http://purl.org/rss/1.0/modules/content/"
    private const val MEDIA = "http://search.yahoo.com/mrss/"
    private const val ATOM = "http://www.w3.org/2005/Atom"

    fun parse(input: InputStream, baseUrl: String? = null): ParsedFeed {
        val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }.newPullParser()
        parser.setInput(input, null)

        var title: String? = null
        var author: String? = null
        var description: String? = null
        var itunesSummary: String? = null
        var image: String? = null
        var itunesImage: String? = null
        var link: String? = null
        val episodes = mutableListOf<ParsedEpisode>()

        var item: ItemBuilder? = null
        // Tags we are inside of, to tell <channel><image><url> from <item><title>.
        val path = ArrayDeque<String>()

        while (true) {
            val event = parser.next()
            if (event == XmlPullParser.END_DOCUMENT) break
            when (event) {
                XmlPullParser.START_TAG -> {
                    val name = parser.name.lowercase(Locale.ROOT)
                    val ns = parser.namespace.orEmpty()
                    val parent = path.lastOrNull()
                    path.addLast(name)
                    val isItem = name == "item" || (name == "entry" && ns == ATOM)
                    if (isItem) { item = ItemBuilder(); continue }
                    val it = item
                    if (it != null) {
                        when {
                            name == "enclosure" && ns.isEmpty() -> it.enclosure(
                                parser.attr("url"), parser.attr("type"), parser.attr("length")?.toLongOrNull(),
                            )
                            name == "link" && ns == ATOM && parser.attr("rel") == "enclosure" -> it.enclosure(
                                parser.attr("href"), parser.attr("type"), parser.attr("length")?.toLongOrNull(),
                            )
                            name == "link" && ns == ATOM && it.link == null -> it.link = parser.attr("href")
                            name == "content" && ns == MEDIA -> {
                                val type = parser.attr("type")
                                if (type?.startsWith("audio") == true || type?.startsWith("video") == true) {
                                    it.mediaContent(parser.attr("url"), type, parser.attr("fileSize")?.toLongOrNull(), parser.attr("duration")?.toDoubleOrNull())
                                }
                            }
                            name == "image" && ns == ITUNES -> it.image = parser.attr("href") ?: it.image
                            name == "thumbnail" && ns == MEDIA -> if (it.image == null) it.image = parser.attr("url")
                            else -> {
                                val text = parser.textOrNull()
                                path.removeLast()
                                if (text == null) continue
                                when {
                                    name == "title" && (ns.isEmpty() || ns == ATOM) -> it.title = text
                                    name == "guid" || (name == "id" && ns == ATOM) -> it.guid = text
                                    name == "pubdate" || ((name == "published" || name == "updated") && ns == ATOM) ->
                                        if (it.pubDate == 0L) it.pubDate = parseDate(text)
                                    name == "date" -> if (it.pubDate == 0L) it.pubDate = parseDate(text)
                                    name == "encoded" && ns == CONTENT -> it.content = text
                                    name == "description" && ns.isEmpty() -> it.description = text
                                    (name == "summary" && ns == ITUNES) || (name == "summary" && ns == ATOM) -> it.summary = text
                                    name == "duration" && ns == ITUNES -> it.duration = parseDuration(text)
                                    name == "link" && ns.isEmpty() -> it.link = text
                                }
                            }
                        }
                    } else {
                        when {
                            name == "image" && ns == ITUNES -> itunesImage = parser.attr("href") ?: itunesImage
                            name == "link" && ns == ATOM && parser.attr("rel").let { r -> r == null || r == "alternate" } && link == null ->
                                link = parser.attr("href")
                            name == "image" || name == "channel" || name == "rss" || name == "feed" -> Unit
                            else -> {
                                val text = parser.textOrNull()
                                path.removeLast()
                                if (text == null) continue
                                when {
                                    name == "url" && parent == "image" -> image = text
                                    name == "title" && parent != "image" && title == null -> title = text
                                    name == "author" && ns == ITUNES -> author = text
                                    name == "name" && parent == "author" && author == null -> author = text
                                    name == "description" && ns.isEmpty() && parent != "image" -> description = text
                                    name == "summary" && ns == ITUNES -> itunesSummary = text
                                    name == "subtitle" && ns == ATOM && description == null -> description = text
                                    name == "link" && ns.isEmpty() && link == null -> link = text
                                    name == "logo" && ns == ATOM && image == null -> image = text
                                }
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val name = parser.name.lowercase(Locale.ROOT)
                    if (path.isNotEmpty()) path.removeLast()
                    if ((name == "item" || (name == "entry" && parser.namespace == ATOM)) && item != null) {
                        item?.build(baseUrl)?.let(episodes::add)
                        item = null
                    }
                }
            }
        }
        return ParsedFeed(
            title = title?.trim().takeUnless { it.isNullOrEmpty() } ?: baseUrl.orEmpty(),
            author = author?.trim(),
            description = (description ?: itunesSummary)?.trim(),
            imageUrl = (itunesImage ?: image)?.trim()?.resolve(baseUrl),
            link = link?.trim(),
            episodes = episodes.distinctBy { it.guid },
        )
    }

    private class ItemBuilder {
        var title: String? = null
        var guid: String? = null
        var pubDate = 0L
        var description: String? = null
        var content: String? = null
        var summary: String? = null
        var duration = 0
        var link: String? = null
        var image: String? = null
        var url: String? = null
        var type: String? = null
        var length = 0L

        fun enclosure(u: String?, t: String?, len: Long?) {
            if (u.isNullOrBlank()) return
            // Prefer audio when an item carries several enclosures.
            val audio = t?.startsWith("audio") == true
            if (url == null || (audio && type?.startsWith("audio") != true)) {
                url = u; type = t; length = len ?: 0
            }
        }

        fun mediaContent(u: String?, t: String?, len: Long?, dur: Double?) {
            if (url == null) enclosure(u, t, len)
            if (duration == 0 && dur != null) duration = dur.toInt()
        }

        fun build(base: String?): ParsedEpisode? {
            val audio = url?.trim()?.resolve(base) ?: return null
            return ParsedEpisode(
                guid = guid?.trim()?.takeIf { it.isNotEmpty() } ?: audio,
                title = title?.trim()?.takeIf { it.isNotEmpty() } ?: audio.substringAfterLast('/'),
                description = (content ?: description ?: summary)?.trim(),
                audioUrl = audio,
                mimeType = type,
                sizeBytes = length.coerceAtLeast(0),
                durationSec = duration,
                pubDate = pubDate,
                imageUrl = image?.trim()?.resolve(base),
                link = link?.trim(),
            )
        }
    }

    private fun XmlPullParser.attr(name: String): String? = getAttributeValue(null, name)?.takeIf { it.isNotBlank() }

    /** Text of a simple element (also CDATA); null (and the element skipped) when it has children. */
    private fun XmlPullParser.textOrNull(): String? {
        val sb = StringBuilder()
        var depth = 1
        while (depth > 0) {
            when (next()) {
                XmlPullParser.TEXT, XmlPullParser.CDSECT -> if (depth == 1) sb.append(text)
                XmlPullParser.START_TAG -> depth++
                XmlPullParser.END_TAG -> depth--
                XmlPullParser.END_DOCUMENT -> break
            }
        }
        return sb.toString().takeIf { it.isNotBlank() }
    }

    private fun String.resolve(base: String?): String =
        if (base == null || startsWith("http://") || startsWith("https://")) this
        else runCatching { java.net.URI(base).resolve(this).toString() }.getOrDefault(this)

    /** "HH:MM:SS", "MM:SS" or plain seconds (sometimes with decimals). */
    fun parseDuration(text: String): Int {
        val t = text.trim()
        if (':' !in t) return t.toDoubleOrNull()?.toInt() ?: 0
        return t.split(':').fold(0) { acc, part -> acc * 60 + (part.trim().toDoubleOrNull()?.toInt() ?: 0) }
    }

    private val rfc822 = listOf(
        "EEE, d MMM yyyy HH:mm:ss Z", "EEE, d MMM yyyy HH:mm:ss zzz", "EEE, d MMM yyyy HH:mm Z",
        "d MMM yyyy HH:mm:ss Z", "EEE, d MMM yyyy HH:mm:ss", "EEE, d MMM yy HH:mm:ss Z",
        "EEE, d MMM yyyy HH:mm zzz", "d MMM yyyy HH:mm:ss zzz",
    ).map { DateTimeFormatter.ofPattern(it, Locale.ENGLISH) }

    fun parseDate(text: String): Long {
        val t = text.trim().replace(Regex("\\s+"), " ")
            // "GMT+2" / "UT" / "Z" style zones that the formatter dislikes.
            .replace(Regex(" UT$"), " GMT")
        runCatching { return java.time.OffsetDateTime.parse(t).toInstant().toEpochMilli() }
        runCatching { return ZonedDateTime.parse(t, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() }
        for (f in rfc822) {
            runCatching { return ZonedDateTime.parse(t, f).toInstant().toEpochMilli() }
            runCatching { return java.time.LocalDateTime.parse(t, f).atZone(java.time.ZoneOffset.UTC).toInstant().toEpochMilli() }
        }
        runCatching { return java.time.LocalDate.parse(t.take(10)).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli() }
        return 0L
    }
}
