package dev.pioogle.discover.data

import dev.pioogle.discover.BuildConfig
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

data class Card(
    val id: String,
    val title: String,
    val url: String,
    val source: String,
    /** Identyfikator zrodla (API albo wlasny RSS) – klucz dla wag uzytkownika. */
    val sourceId: String,
    val publishedAt: Long,
    val reason: String?,
    val imageUrl: String?,
    val topic: String,
    val score: Double,
)

/** Zrodlo do wyswietlenia w ustawieniach (z Edge API albo dodane przez uzytkownika). */
data class SourceInfo(val id: String, val name: String, val topic: String, val lang: String, val custom: Boolean, val url: String? = null)

internal const val USER_AGENT = "PioogleDiscover-Android/0.1"

internal fun httpGet(url: String, timeoutMs: Int = 8000, block: (java.io.InputStream) -> Unit) {
    val conn = URL(url).openConnection() as HttpURLConnection
    try {
        conn.connectTimeout = timeoutMs
        conn.readTimeout = timeoutMs
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", USER_AGENT)
        if (conn.responseCode != 200) error("HTTP ${conn.responseCode}")
        conn.inputStream.use(block)
    } finally {
        conn.disconnect()
    }
}

object SourcesRepository {
    @Volatile private var cached: List<SourceInfo>? = null
    @Volatile private var cachedAt = 0L
    /** Czy `cached` pochodzi z API (okno 1 h) czy z pliku w APK (odstap 60 s, zeby wrocic do sieci). */
    @Volatile private var fromApi = false

    private const val API_TTL_MS = 3_600_000L
    private const val FALLBACK_TTL_MS = 60_000L

    /**
     * Zrodla z Edge API (cache 1 h).
     *
     * Gdy nie ma sieci i nie ma cache z API, zwraca liste z `assets/sources_fallback.json`
     * (generowana z migracji D1 przy buildzie). Dzieki temu panel ustawien i widza zrodel
     * dzialaja w trybie samolotowym, a nie sa puste.
     */
    fun remote(force: Boolean = false): List<SourceInfo> {
        val c = cached
        val now = System.currentTimeMillis()
        if (!force && c != null && now - cachedAt < (if (fromApi) API_TTL_MS else FALLBACK_TTL_MS)) return c
        return try {
            var text = ""
            httpGet("${BuildConfig.API_BASE}/v1/sources") { text = it.bufferedReader().readText() }
            val arr = JSONObject(text).getJSONArray("sources")
            val list = (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                SourceInfo(o.getString("id"), o.getString("name"), o.optString("defaultTopic", "other"), o.optString("lang", "pl"), false)
            }
            cached = list
            cachedAt = now
            fromApi = true
            list
        } catch (e: Exception) {
            if (c != null) {
                // Nie udalo sie odswiezyc – trzymamy to, co juz mamy. Fallback z pliku
                // odswiezamy co minute, zeby powrot sieci byl widoczny od razu.
                if (!fromApi) cachedAt = now
                return c
            }
            val fallback = bundled() ?: throw e
            cached = fallback
            cachedAt = now
            fromApi = false
            fallback
        }
    }

    /** Lista zrodel wklejona w APK – zrodlo prawdy to migracje D1. Zwraca null, gdy brak pliku. */
    private fun bundled(): List<SourceInfo>? {
        val ctx = Prefs.appContext ?: return null
        return runCatching {
            val text = ctx.assets.open("sources_fallback.json").bufferedReader().use { it.readText() }
            val arr = JSONObject(text).getJSONArray("sources")
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                SourceInfo(o.getString("id"), o.getString("name"), o.optString("defaultTopic", "other"), o.optString("lang", "pl"), false)
            }
        }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    fun custom(): List<SourceInfo> =
        Prefs.customSources.map { SourceInfo(it.id, it.name, it.topic, it.lang, true, it.url) }

    /** Zeruje cache listy zrodel (wymusza pobranie przy nastepnym otwarciu panelu). */
    fun clear() {
        cached = null
        cachedAt = 0L
        fromApi = false
    }
}

object FeedRepository {
    // Wyniki pobierania wlasnych kanalow RSS, zeby nie odpytywac ich przy kazdym odswiezeniu.
    private val customCache = HashMap<String, Pair<Long, List<Card>>>()
    private const val CUSTOM_TTL_MS = 5 * 60_000L

    /** Zwraca do `limit` artykulow wg ustawien uzytkownika (tematy, jezyk, zrodla, wlasne RSS). Wywoluj z watku w tle. */
    fun load(limit: Int = 20): List<Card> {
        val lang = Prefs.language
        val disabled = Prefs.disabledSources
        val topics = Prefs.topics
        val customs = Prefs.customSources.filter { it.id !in disabled && (lang == "all" || it.lang == lang) }

        val remote = runCatching { SourcesRepository.remote() }.getOrDefault(emptyList())
        val names = remote.associate { it.id to it.name }
        val enabledRemote = remote.filter { it.id !in disabled && (lang == "all" || it.lang == lang) }

        // Gdy ustawienia wykluczaja wszystkie zrodla serwera, nie pytamy API.
        val callApi = remote.isEmpty() || enabledRemote.isNotEmpty()
        var api: List<Card> = emptyList()
        var apiError: Throwable? = null
        val customCards = mutableListOf<Card>()

        val workers = mutableListOf<Thread>()
        if (callApi) workers += thread {
            try {
                val allTopics = topics.size >= Prefs.ALL_TOPICS.size
                val apiLimit = if (allTopics) minOf(200, limit + 10) else 200
                val q = StringBuilder("${BuildConfig.API_BASE}/v1/feed?limit=$apiLimit")
                if (lang != "all") q.append("&lang=$lang")
                if (disabled.isNotEmpty() && remote.isNotEmpty()) q.append("&sources=").append(enabledRemote.joinToString(",") { it.id })
                api = fetchApi(q.toString(), names)
            } catch (e: Exception) {
                apiError = e
            }
        }
        customs.forEach { cs ->
            workers += thread {
                val cards = runCatching { loadCustom(cs) }.getOrDefault(emptyList())
                synchronized(customCards) { customCards += cards }
            }
        }
        workers.forEach { it.join() }

        if (callApi && apiError != null && customs.isEmpty()) throw apiError!!

        val muted = Prefs.mutedWords
        // Wagi zrodla: uzytkownik moze podbic lub obnizyc ranking wybranego serwisu (0.5 – 2.0).
        val weights = Prefs.sourceWeights
        return (api + customCards)
            .filter { it.topic in topics }
            .filter { card -> muted.none { w -> card.title.contains(w, ignoreCase = true) } }
            .distinctBy { it.url }
            .sortedByDescending { it.score * (weights[it.sourceId] ?: 1f) }
            .take(limit)
    }

    /**
     * Wymusza ponowne pobranie wlasnych kanalow RSS przy najblizszym `load()`.
     * Uzywane przez reczne odswiezenie widzetu – inaczej 5-minutowy cache RSS
     * zwracalby te same wpisy mimo tapniecia „refresh”.
     */
    fun invalidate() {
        synchronized(customCache) { customCache.clear() }
    }

    /** Czysci pamieci podreczne pobieranych kanalow (uzywane przez „Wyczysc cache”). */
    fun clearCaches() {
        synchronized(customCache) { customCache.clear() }
        SourcesRepository.clear()
    }

    private fun fetchApi(url: String, names: Map<String, String>): List<Card> {
        var text = ""
        httpGet(url) { text = it.bufferedReader().readText() }
        val items = JSONObject(text).getJSONArray("items")
        return (0 until items.length()).map { i ->
            val item = items.getJSONObject(i)
            val a = item.getJSONObject("article")
            val reasons = item.optJSONArray("reasons")
            val sourceId = a.optString("sourceId")
            Card(
                id = a.getString("id"),
                title = a.getString("title"),
                url = a.getString("url"),
                source = names[sourceId] ?: sourceId,
                sourceId = sourceId,
                publishedAt = a.getLong("publishedAt"),
                imageUrl = a.optString("imageUrl").takeIf { it.startsWith("http") },
                reason = if (reasons != null && reasons.length() > 0) reasons.getString(0) else null,
                topic = a.optString("topic", "other"),
                score = item.optDouble("score", 0.0),
            )
        }
    }

    private fun loadCustom(cs: CustomSource): List<Card> {
        synchronized(customCache) {
            customCache[cs.id]?.let { (at, cards) -> if (System.currentTimeMillis() - at < CUSTOM_TTL_MS) return cards }
        }
        val now = System.currentTimeMillis()
        var parsed: List<Card> = emptyList()
        httpGet(cs.url, 6000) { parsed = Rss.parse(it, cs, now) }
        // Ten sam wzor co w core: swiezosc z polowicznym zanikiem co 12 h, ciecie po 7 dniach, max 30 wpisow na zrodlo.
        val cards = parsed
            .filter { now - it.publishedAt < 7 * 24 * 3_600_000L }
            .sortedByDescending { it.publishedAt }
            .take(30)
            .map { it.copy(score = Math.pow(0.5, (now - it.publishedAt) / 3_600_000.0 / 12.0)) }
        synchronized(customCache) { customCache[cs.id] = now to cards }
        return cards
    }

    /** Sprawdza, czy adres jest kanalem RSS/Atom z artykulami. Zwraca liczbe wpisow. */
    fun probe(url: String, topic: String, lang: String): Int {
        var n = 0
        httpGet(url, 8000) { n = Rss.parse(it, CustomSource("probe", "probe", url, topic, lang)).size }
        return n
    }

    fun forgetCustom(id: String) = synchronized(customCache) { customCache.remove(id) }
}
