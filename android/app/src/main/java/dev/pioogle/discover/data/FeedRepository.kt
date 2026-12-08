package dev.pioogle.discover.data

import dev.pioogle.discover.BuildConfig
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class Card(
    val id: String,
    val title: String,
    val url: String,
    val source: String,
    val publishedAt: Long,
    val reason: String?,
    val imageUrl: String?,
)

/** Pobiera /v1/feed z Edge API. Wywoluj z watku w tle. */
object FeedRepository {
    private const val USER_AGENT = "PioogleDiscover-Android/0.1"

    fun load(limit: Int = 20): List<Card> {
        val conn = URL("${BuildConfig.API_BASE}/v1/feed?limit=$limit").openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.setRequestProperty("User-Agent", USER_AGENT)
            if (conn.responseCode != 200) error("HTTP ${conn.responseCode}")
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val items = JSONObject(body).getJSONArray("items")
            return (0 until items.length()).map { i ->
                val item = items.getJSONObject(i)
                val a = item.getJSONObject("article")
                val reasons = item.optJSONArray("reasons")
                Card(
                    id = a.getString("id"),
                    title = a.getString("title"),
                    url = a.getString("url"),
                    source = a.optString("sourceId"),
                    publishedAt = a.getLong("publishedAt"),
                    imageUrl = a.optString("imageUrl").takeIf { it.startsWith("http") },
                    reason = if (reasons != null && reasons.length() > 0) reasons.getString(0) else null,
                )
            }
        } finally {
            conn.disconnect()
        }
    }
}
