package dev.pioogle.discover.data

import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import android.util.Xml
import java.io.StringReader

/** Zrzut wszystkich ustawień użytkownika – używany przy eksporcie/importcie JSON. */
data class SettingsSnapshot(
    val topics: Set<String>,
    val language: String,
    val disabledSources: Set<String>,
    val mutedWords: Set<String>,
    val feedLimit: Int,
    val refreshIntervalMin: Int,
    val widgetItems: Int,
    val widgetImages: Boolean,
    val widgetBgMode: String,
    val themeMode: String,
    val dynamicColors: Boolean,
    val customSources: List<CustomSource>,
    val hideRead: Boolean,
    val sourceWeights: Map<String, Float>,
)

/** Plik, który wskazał użytkownik, nie jest eksportem ustawień Pioogle. */
class NotABackupException : IllegalArgumentException("not a Pioogle settings file")

/**
 * Backup/restore ustawień (JSON) oraz eksport/import subskrypcji RSS w formacie OPML.
 * Oba formaty są tekstowe, więc można je udostępnić przez dowolną aplikację do udostępniania.
 */
object SettingsBackup {
    private const val FORMAT = "pioogle-discover-settings"
    private const val VERSION = 1

    fun toJson(): String {
        val s = Prefs.snapshot()
        val o = JSONObject()
        o.put("format", FORMAT)
        o.put("version", VERSION)
        o.put("exportedAt", System.currentTimeMillis())
        o.put("topics", JSONArray(s.topics.toList()))
        o.put("language", s.language)
        o.put("disabled", JSONArray(s.disabledSources.toList()))
        o.put("muted", JSONArray(s.mutedWords.toList()))
        o.put("feedLimit", s.feedLimit)
        o.put("refreshIntervalMin", s.refreshIntervalMin)
        o.put("widgetItems", s.widgetItems)
        o.put("widgetImages", s.widgetImages)
        o.put("widgetBgMode", s.widgetBgMode)
        o.put("themeMode", s.themeMode)
        o.put("dynamicColors", s.dynamicColors)
        o.put("hideRead", s.hideRead)
        val weights = JSONObject()
        s.sourceWeights.filterValues { it != 1f }.forEach { (id, w) -> weights.put(id, w.toDouble()) }
        o.put("sourceWeights", weights)
        val custom = JSONArray()
        s.customSources.forEach {
            custom.put(
                JSONObject().put("id", it.id).put("name", it.name).put("url", it.url).put("topic", it.topic).put("lang", it.lang),
            )
        }
        o.put("customSources", custom)
        return o.toString(2)
    }

    /**
     * Wczytuje snapshot z JSON. Rzuca [NotABackupException], gdy plik nie jest naszym
     * backupem – dzięki temu UI może pokazać zrozumiały błąd w języku aplikacji.
     */
    fun parseJson(text: String): SettingsSnapshot {
        val o = try {
            JSONObject(text)
        } catch (e: Exception) {
            throw NotABackupException()
        }
        if (o.optString("format") != FORMAT) throw NotABackupException()

        fun strings(key: String): Set<String> {
            val arr = o.optJSONArray(key) ?: return emptySet()
            return (0 until arr.length()).map { arr.getString(it).trim() }.filter { it.isNotEmpty() }.toSet()
        }

        val customArr = o.optJSONArray("customSources")
        val custom = if (customArr == null) emptyList() else (0 until customArr.length()).mapNotNull { i ->
            val c = customArr.optJSONObject(i) ?: return@mapNotNull null
            val url = c.optString("url")
            if (url.isBlank()) return@mapNotNull null
            CustomSource(
                id = c.optString("id").ifBlank { CustomSource.idFor(url) },
                name = c.optString("name").ifBlank { url },
                url = url,
                topic = c.optString("topic").takeIf { it in Prefs.ALL_TOPICS } ?: "other",
                lang = c.optString("lang").ifBlank { "pl" },
            )
        }

        val weightsObj = o.optJSONObject("sourceWeights")
        val weights: Map<String, Float> = if (weightsObj == null) emptyMap() else {
            weightsObj.keys().asSequence()
                .associateWith { id -> weightsObj.getDouble(id).toFloat().coerceIn(0.5f, 2f) }
                .filterValues { it != 1f }
        }

        return SettingsSnapshot(
            topics = strings("topics").ifEmpty { Prefs.ALL_TOPICS.toSet() },
            language = o.optString("language", "pl").ifBlank { "pl" },
            disabledSources = strings("disabled"),
            mutedWords = strings("muted"),
            feedLimit = o.optInt("feedLimit", 100).coerceIn(20, 100),
            refreshIntervalMin = o.optInt("refreshIntervalMin", 15).coerceIn(15, 240),
            widgetItems = o.optInt("widgetItems", 8).coerceIn(4, 12),
            widgetImages = o.optBoolean("widgetImages", true),
            widgetBgMode = o.optString("widgetBgMode", "auto").takeIf { it in setOf("auto", "day", "night") } ?: "auto",
            themeMode = o.optString("themeMode", "system").takeIf { it in setOf("system", "light", "dark") } ?: "system",
            dynamicColors = o.optBoolean("dynamicColors", true),
            customSources = custom,
            hideRead = o.optBoolean("hideRead", false),
            sourceWeights = weights,
        )
    }

    // ---------------------------------------------------------------- OPML

    /** Serializuje własne kanały RSS do OPML 2.0. */
    fun toOpml(sources: List<CustomSource>): String {
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        sb.append("<opml version=\"2.0\">\n  <head>\n    <title>Pioogle Discover</title>\n  </head>\n  <body>\n")
        sources.forEach {
            sb.append("    <outline text=\"").append(escape(it.name.ifBlank { it.url }))
                .append("\" type=\"rss\" xmlUrl=\"").append(escape(it.url))
                .append("\" category=\"").append(escape(it.topic))
                .append("\" language=\"").append(escape(it.lang)).append("\"/>\n")
        }
        sb.append("  </body>\n</opml>\n")
        return sb.toString()
    }

    /** Wczytuje kanały z OPML. Pominie wpisy bez adresu i duplikaty. */
    fun parseOpml(text: String, newParser: () -> XmlPullParser = { Xml.newPullParser() }): List<CustomSource> {
        val out = LinkedHashMap<String, CustomSource>()
        val parser = newParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(StringReader(text))
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name.equals("outline", ignoreCase = true)) {
                val url = (attr(parser, "xmlUrl") ?: attr(parser, "xmlURL") ?: attr(parser, "url")?.takeIf { it.startsWith("http") })
                if (url != null && url.startsWith("http")) {
                    val name = attr(parser, "text") ?: attr(parser, "title") ?: url
                    val topic = attr(parser, "category")?.takeIf { it in Prefs.ALL_TOPICS } ?: "other"
                    val lang = attr(parser, "language")?.takeIf { it in setOf("pl", "en") } ?: "pl"
                    out.putIfAbsent(
                        url,
                        CustomSource(CustomSource.idFor(url), name.trim().ifBlank { url }, url, topic, lang),
                    )
                }
            }
            event = parser.next()
        }
        return out.values.toList()
    }

    private fun attr(parser: XmlPullParser, name: String): String? =
        parser.getAttributeValue(null, name)?.trim()?.takeIf { it.isNotEmpty() }

    private fun escape(s: String): String = buildString(s.length) {
        s.forEach { ch ->
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(ch)
            }
        }
    }
}
