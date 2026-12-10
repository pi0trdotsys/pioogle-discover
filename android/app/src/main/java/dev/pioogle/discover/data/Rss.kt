package dev.pioogle.discover.data

import android.text.Html
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Locale

/** Maly parser RSS 2.0 i Atom dla zrodel dodanych przez uzytkownika. Dziala na urzadzeniu, bez serwera. */
object Rss {
    private val dateFormats = listOf(
        "EEE, dd MMM yyyy HH:mm:ss Z", "EEE, dd MMM yyyy HH:mm Z", "dd MMM yyyy HH:mm:ss Z",
        "yyyy-MM-dd'T'HH:mm:ssXXX", "yyyy-MM-dd'T'HH:mm:ss.SSSXXX", "yyyy-MM-dd'T'HH:mm:ss'Z'",
    )

    private fun parseDate(s: String?, fallback: Long): Long {
        if (s.isNullOrBlank()) return fallback
        for (f in dateFormats) {
            val t = runCatching { SimpleDateFormat(f, Locale.US).parse(s.trim())?.time }.getOrNull()
            if (t != null) return minOf(t, fallback) // daty z przyszlosci ucinamy
        }
        return fallback
    }

    private fun clean(s: String?): String =
        Html.fromHtml(s.orEmpty(), Html.FROM_HTML_MODE_LEGACY).toString().replace(Regex("\\s+"), " ").trim()

    private val imgRegex = Regex("<img[^>]+src\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)

    /**
     * `newParser` i `cleaner` da sie podmienic w testach jednostkowych na JVM (tam android.jar to atrapy).
     */
    fun parse(
        input: InputStream,
        source: CustomSource,
        now: Long = System.currentTimeMillis(),
        newParser: () -> XmlPullParser = { Xml.newPullParser() },
        cleaner: (String?) -> String = ::clean,
    ): List<Card> {
        val p = newParser()
        p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        p.setInput(input, null)

        val out = mutableListOf<Card>()
        var inItem = false
        var title = ""; var link = ""; var date: String? = null; var body = ""; var image: String? = null

        fun finish() {
            val url = link.trim()
            if (title.isNotBlank() && url.startsWith("http")) {
                val img = image ?: imgRegex.find(body)?.groupValues?.get(1)
                out += Card(
                    id = "c" + url.hashCode().toUInt().toString(16),
                    title = cleaner(title),
                    url = url,
                    source = source.name,
                    sourceId = source.id,
                    publishedAt = parseDate(date, now),
                    reason = null,
                    imageUrl = img?.takeIf { it.startsWith("http") },
                    topic = source.topic,
                    score = 0.0,
                )
            }
            title = ""; link = ""; date = null; body = ""; image = null
        }

        var event = p.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val name = p.name
                    if (name == "item" || name == "entry") inItem = true
                    else if (inItem) when (name) {
                        "title" -> title = p.nextText()
                        "link" -> {
                            val href = p.getAttributeValue(null, "href")
                            val rel = p.getAttributeValue(null, "rel")
                            if (href != null) { if (rel == null || rel == "alternate") link = href }
                            else link = p.nextText()
                        }
                        "pubDate", "published", "updated", "dc:date" -> if (date == null) date = p.nextText()
                        "description", "summary", "content:encoded", "content" -> body += p.nextText()
                        "media:content", "media:thumbnail" -> if (image == null) image = p.getAttributeValue(null, "url")
                        "enclosure" -> if (image == null && p.getAttributeValue(null, "type").orEmpty().startsWith("image/")) {
                            image = p.getAttributeValue(null, "url")
                        }
                    }
                }
                XmlPullParser.END_TAG -> if (p.name == "item" || p.name == "entry") { inItem = false; finish() }
            }
            event = p.next()
        }
        return out
    }
}
