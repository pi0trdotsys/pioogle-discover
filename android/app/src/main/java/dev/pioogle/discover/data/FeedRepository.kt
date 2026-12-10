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
    /** Nazwy innych zrodel, ktore opisuja te sama historie (po polaczeniu duplikatow). */
    val alsoBy: List<String> = emptyList(),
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

    /** Ile pozycji prosimy serwer naraz (serwer pozwala do 200 w sumie, patrz FEED_POOL w API). */
    private const val API_PAGE = 40
    private const val SESSION_TTL_MS = 2 * 60_000L

    /**
     * Strony z API pobrane w tej sesji. Kolejne `load()` z wiekszym limitem dociagaja tylko nowe strony
     * (`offset`), zamiast pobierac od nowa wszystko, co juz mamy.
     */
    private class ApiSession(val key: String, val createdAt: Long) {
        val cards = ArrayList<Card>()
        var nextOffset: Int? = 0
    }
    private val apiLock = Any()
    private var session: ApiSession? = null

    /** sourceId i temat po adresie – zeby klikniecie z panelu dalo sygnal do profilu bez zmiany sygnatur. */
    private val recent = object : LinkedHashMap<String, Pair<String, String>>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<String, String>>?) = size > 800
    }

    /** Wywolaj po otwarciu artykulu: uczy profil na urzadzeniu (jesli personalizacja wlaczona). */
    fun onArticleOpened(url: String, sourceId: String? = null, topic: String? = null) {
        if (!Prefs.personalize) return
        val meta = if (sourceId != null && topic != null) sourceId to topic else synchronized(recent) { recent[url] }
        if (meta == null) return
        Prefs.profile = Personalization.recordClick(Prefs.profile, topic = meta.second, sourceId = meta.first, now = System.currentTimeMillis())
    }

    /**
     * Zwraca do `limit` artykulow wg ustawien uzytkownika (tematy, jezyk, zrodla, wlasne RSS). Wywoluj z watku w tle.
     * `fresh = true` porzuca pobrane wczesniej strony (pull-to-refresh), tak by nowe artykuly trafily na gore.
     */
    fun load(limit: Int = 20, fresh: Boolean = false): List<Card> {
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
        val muted = Prefs.mutedWords
        if (callApi) workers += thread {
            try {
                val sourcesParam = if (disabled.isNotEmpty() && remote.isNotEmpty()) enabledRemote.joinToString(",") { it.id } else ""
                // Tyle kart z API (po filtrach tematow i slow) potrzebujemy, zanim przestaniemy dociagac strony.
                val need = limit + 10
                api = apiCards(lang, sourcesParam, names, fresh, need) { c ->
                    c.topic in topics && muted.none { w -> c.title.contains(w, ignoreCase = true) }
                }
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

        // Wagi zrodla: uzytkownik moze podbic lub obnizyc ranking wybranego serwisu (0.5 – 2.0).
        val weights = Prefs.sourceWeights
        val now = System.currentTimeMillis()
        val profile = if (Prefs.personalize) Personalization.decayed(Prefs.profile, now) else Profile()
        val merged = (api + customCards)
            .filter { it.topic in topics }
            .filter { card -> muted.none { w -> card.title.contains(w, ignoreCase = true) } }
            .distinctBy { it.url }
            .map { c ->
                val own = Personalization.multiplier(profile, c.topic, c.sourceId)
                val reason = Personalization.reason(profile, c.topic, c.sourceId, c.source) ?: c.reason
                c.copy(score = c.score * own * (weights[c.sourceId] ?: 1f), reason = reason)
            }
            .sortedByDescending { it.score }
            // Ta sama historia z kilku zrodel (takze z wlasnych RSS) = jedna karta z lista pozostalych zrodel.
            .let { Dedupe.group(it) }
            .take(limit)
        synchronized(recent) { merged.forEach { recent[it.url] = it.sourceId to it.topic } }
        return merged
    }

    /**
     * Zwraca karty z API z biezacej sesji, dociagajac kolejne strony, az bedzie ich `need` (po `accept`) albo serwer
     * powie, ze to koniec. Blad na kolejnej stronie nie psuje tego, co juz mamy; blad pierwszej strony leci wyzej.
     */
    private fun apiCards(lang: String, sourcesParam: String, names: Map<String, String>, fresh: Boolean, need: Int, accept: (Card) -> Boolean): List<Card> =
        synchronized(apiLock) {
            val now = System.currentTimeMillis()
            val key = "$lang|$sourcesParam"
            var s = session
            if (fresh || s == null || s.key != key || now - s.createdAt > SESSION_TTL_MS) {
                s = ApiSession(key, now)
                session = s
            }
            var failure: Exception? = null
            while (s.nextOffset != null && s.cards.count(accept) < need) {
                val offset = s.nextOffset!!
                val q = StringBuilder("${BuildConfig.API_BASE}/v1/feed?limit=$API_PAGE&offset=$offset")
                if (lang != "all") q.append("&lang=$lang")
                if (sourcesParam.isNotEmpty()) q.append("&sources=").append(sourcesParam)
                try {
                    val (cards, next) = fetchApi(q.toString(), names)
                    val known = s.cards.map { it.id }.toHashSet()
                    s.cards += cards.filter { it.id !in known }
                    s.nextOffset = next
                } catch (e: Exception) {
                    failure = e
                    break
                }
            }
            if (failure != null && s.cards.isEmpty()) throw failure
            s.cards.toList()
        }


    /**
     * Wymusza ponowne pobranie wlasnych kanalow RSS przy najblizszym `load()`.
     * Uzywane przez reczne odswiezenie widzetu – inaczej 5-minutowy cache RSS
     * zwracalby te same wpisy mimo tapniecia „refresh”.
     */
    fun invalidate() {
        synchronized(customCache) { customCache.clear() }
        synchronized(apiLock) { session = null }
    }

    /** Czysci pamieci podreczne pobieranych kanalow (uzywane przez „Wyczysc cache”). */
    fun clearCaches() {
        feedEtags.clear()
        synchronized(customCache) { customCache.clear() }
        SourcesRepository.clear()
        synchronized(apiLock) { session = null }
    }

    /** Odpowiedzi `/v1/feed` z ich ETagami: gdy serwer powie 304, uzywamy tego, co juz mamy (bez pobierania tresci). */
    private val feedEtags = EtagCache<Pair<List<Card>, Int?>>()

    /** Zwraca karty i `nextOffset` (null = serwer nie ma wiecej). */
    private fun fetchApi(url: String, names: Map<String, String>): Pair<List<Card>, Int?> {
        val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        try {
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", USER_AGENT)
            val cachedEtag = feedEtags.etag(url)
            val cachedBody = feedEtags.body(url)
            if (cachedEtag != null && cachedBody != null) conn.setRequestProperty("If-None-Match", cachedEtag)
            when (val code = conn.responseCode) {
                304 -> return cachedBody ?: error("HTTP 304 bez kopii")
                200 -> {
                    val text = conn.inputStream.use { it.bufferedReader().readText() }
                    val parsed = parseFeed(text, names)
                    feedEtags.put(url, conn.getHeaderField("ETag"), parsed)
                    return parsed
                }
                else -> error("HTTP $code")
            }
        } finally {
            conn.disconnect()
        }
    }

    /** Czysta funkcja: JSON z `/v1/feed` -> karty + `nextOffset`. Testowana bez sieci. */
    fun parseFeed(text: String, names: Map<String, String>): Pair<List<Card>, Int?> {
        val root = JSONObject(text)
        val items = root.getJSONArray("items")
        val next = if (root.isNull("nextOffset")) null else root.optInt("nextOffset", -1).takeIf { it >= 0 }
        val cards = (0 until items.length()).map { i ->
            val item = items.getJSONObject(i)
            val a = item.getJSONObject("article")
            val reasons = item.optJSONArray("reasons")
            val also = item.optJSONArray("alsoCoveredBy")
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
                alsoBy = if (also == null) emptyList() else (0 until also.length()).map { also.getString(it) },
            )
        }
        return cards to next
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
