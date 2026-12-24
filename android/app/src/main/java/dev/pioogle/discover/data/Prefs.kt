package dev.pioogle.discover.data

import dev.pioogle.discover.R

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/** Zrodlo dodane przez uzytkownika (RSS pobierany i parsowany na urzadzeniu). */
data class CustomSource(val id: String, val name: String, val url: String, val topic: String, val lang: String) {
    companion object {
        /** Stabilny identyfikator wlasnego kanalu – ten sam adres zawsze daje ten sam id. */
        fun idFor(url: String): String = "custom-" + url.hashCode().toUInt().toString(16)
    }
}

/** Ustawienia zapisane na urzadzeniu. Kazda zmiana podbija `revision`, wiec panel i widzet wiedza, ze trzeba odswiezyc. */
object Prefs {
    val ALL_TOPICS = listOf("tech", "world", "poland", "business", "science", "sport", "culture", "gaming", "health", "other")
    val TOPIC_RES = mapOf(
        "tech" to R.string.topic_tech, "world" to R.string.topic_world, "poland" to R.string.topic_poland,
        "business" to R.string.topic_business, "science" to R.string.topic_science, "sport" to R.string.topic_sport,
        "culture" to R.string.topic_culture, "gaming" to R.string.topic_gaming, "health" to R.string.topic_health,
        "other" to R.string.topic_other,
    )

    private var sp: SharedPreferences? = null
    @Volatile private var app: Context? = null

    fun init(context: Context) {
        val ctx = context.applicationContext
        app = ctx
        if (sp == null) sp = ctx.getSharedPreferences("pioogle", Context.MODE_PRIVATE)
    }

    /** Kontekst aplikacji – potrzebny m.in. do zasobow z fallbackiem zrodel. Dostepny po [init]. */
    val appContext: Context? get() = app

    private fun prefs() = checkNotNull(sp) { "Prefs.init() nie zostalo wywolane" }

    val revision: Int get() = prefs().getInt("rev", 0)

    private fun edit(block: SharedPreferences.Editor.() -> Unit) {
        prefs().edit().apply {
            block()
            putInt("rev", revision + 1)
        }.apply()
    }

    /** Zapis bez podbijania `revision` – dla ustawien, ktore nie dotycza widzetu. */
    private fun editQuiet(block: SharedPreferences.Editor.() -> Unit) {
        prefs().edit().apply(block).apply()
    }

    var topics: Set<String>
        get() = prefs().getStringSet("topics", null) ?: ALL_TOPICS.toSet()
        set(v) = edit { putStringSet("topics", v.toSet()) }

    var disabledSources: Set<String>
        get() = prefs().getStringSet("disabled", null) ?: emptySet()
        set(v) = edit { putStringSet("disabled", v.toSet()) }

    /** "all", "pl" albo "en". */
    var language: String
        get() = prefs().getString("lang", "pl") ?: "pl"
        set(v) = edit { putString("lang", v) }

    var customSources: List<CustomSource>
        get() {
            val raw = prefs().getString("custom", null) ?: return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                (0 until arr.length()).map {
                    val o = arr.getJSONObject(it)
                    CustomSource(o.getString("id"), o.getString("name"), o.getString("url"), o.getString("topic"), o.getString("lang"))
                }
            }.getOrDefault(emptyList())
        }
        set(v) = edit {
            val arr = JSONArray()
            v.forEach {
                arr.put(JSONObject().put("id", it.id).put("name", it.name).put("url", it.url).put("topic", it.topic).put("lang", it.lang))
            }
            putString("custom", arr.toString())
        }

    var refreshIntervalMin: Int
        get() = prefs().getInt("refreshIntervalMin", 15)
        set(v) = edit { putInt("refreshIntervalMin", v) }

    /** Liczba stron karuzeli w widzecie (4 / 8 / 12). */
    var widgetItems: Int
        get() = prefs().getInt("widgetItems", 8).coerceIn(4, 12)
        set(v) = edit { putInt("widgetItems", v) }

    /** Czy karuzela ma pobierac i wyswietlac miniatury artykulow. */
    var widgetImages: Boolean
        get() = prefs().getBoolean("widgetImages", true)
        set(v) = edit { putBoolean("widgetImages", v) }

    /** Tlo widzetu: "auto" (pora dnia + swieta), "day", "night". */
    var widgetBgMode: String
        get() = prefs().getString("widgetBgMode", "auto") ?: "auto"
        set(v) = edit { putString("widgetBgMode", v) }

    /** Motyw ekranu ustawien: "system", "light", "dark". */
    var themeMode: String
        get() = prefs().getString("themeMode", "system") ?: "system"
        set(v) = editQuiet { putString("themeMode", v) }

    /** Material You – kolory z tapety (Android 12+). */
    var dynamicColors: Boolean
        get() = prefs().getBoolean("dynamicColors", true)
        set(v) = editQuiet { putBoolean("dynamicColors", v) }

    /**
     * Wyciszone slowa – artykule, ktorych tytul zawiera ktorekolwiek z nich, nie sa pokazywane.
     * Zapisujemy zawsze male litery i bez pustych wpisow, zeby filtrowanie bylo proste.
     */
    var mutedWords: Set<String>
        get() = prefs().getStringSet("muted", null)?.toSet() ?: emptySet()
        set(v) = edit {
            putStringSet("muted", v.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet())
        }

    /** Limit artykulow w panelu nakladki (20 / 50 / 100). Nie dotyczy widzetu. */
    var feedLimit: Int
        get() = prefs().getInt("feedLimit", 100).coerceIn(20, 100)
        set(v) = editQuiet { putInt("feedLimit", v) }

    /** Ile adresow trzymamy w historii przeczytanych – po tyle najnowszych zostaje. */
    private const val MAX_READ = 500

    /** Ukrywac juz przeczytane artykuly w panelu i widzecie. */
    var hideRead: Boolean
        get() = prefs().getBoolean("hideRead", false)
        set(v) = edit { putBoolean("hideRead", v) }

    /** Zapis przeczytanych adresow: [[url, czas], ...]. Najpierw najnowsze, najwyzej [MAX_READ]. */
    private fun readList(): JSONArray = runCatching {
        JSONArray(prefs().getString("read", null) ?: "[]")
    }.getOrDefault(JSONArray())

    /** Liczba zapamietanych przeczytanych artykulow (do licznika w ustawieniach). */
    fun readCount(): Int = readList().length()

    fun readUrls(): Set<String> {
        val arr = readList()
        return (0 until arr.length()).mapNotNull { i -> arr.optJSONArray(i)?.optString(0)?.takeIf { it.isNotBlank() } }.toSet()
    }

    /**
     * Zapisuje artykul jako przeczytany. Zapisujemy tylko, gdy ukrywanie jest wlaczone –
     * przy wylaczonym ustawieniu historia nikomu nie jest potrzebna, a kazde otwarcie
     * artykulu zapisywaloby plik ustawien.
     *
     * Uwaga: `editQuiet`, bo `revision` steruje przebudowa widzetu. Otwarcie artykulu nie
     * zmienia feedu – widzet przefiltruje cache przy najblizszym renderze, a wymuszamy go
     * wprost z `OpenArticleActivity`. Dzięki temu nie pobieramy feedu od nowa.
     */
    fun markRead(url: String) {
        if (url.isBlank() || !hideRead) return
        val old = readList()
        val out = JSONArray()
        out.put(JSONArray().put(url).put(System.currentTimeMillis()))
        for (i in 0 until old.length()) {
            val e = old.optJSONArray(i) ?: continue
            if (e.optString(0) != url) out.put(e)
        }
        while (out.length() > MAX_READ) out.remove(out.length() - 1)
        editQuiet { putString("read", out.toString()) }
    }

    /** Czysci historie przeczytanych (przycisk w ustawieniach). */
    fun clearRead() {
        edit { remove("read") }
    }

    /**
     * Wagi zrodel: id -> mnoznik rankingu (0.5 – 2.0). Wpisy rowne 1.0 nie sa zapisywane,
     * wiec pusta mapa oznacza „wszystko bez zmian”.
     */
    var sourceWeights: Map<String, Float>
        get() {
            val raw = prefs().getString("weights", null) ?: return emptyMap()
            return runCatching {
                val o = JSONObject(raw)
                o.keys().asSequence().associateWith { o.getDouble(it).toFloat() }
            }.getOrDefault(emptyMap())
        }
        set(v) = edit {
            val o = JSONObject()
            v.filterValues { it != 1f }.forEach { (id, w) -> o.put(id, w.toDouble()) }
            putString("weights", o.toString())
        }

    /** Czy aplikacja sama sprawdza GitHub Releases (co ok. 12 h) i powiadamia o nowej wersji. */
    var autoUpdateCheck: Boolean
        get() = prefs().getBoolean("autoUpdateCheck", true)
        set(v) = editQuiet { putBoolean("autoUpdateCheck", v) }

    /** Ostatnio pobrane wydanie (JSON z [dev.pioogle.discover.update.ReleaseInfo]) i czas sprawdzenia. */
    var updateInfo: String?
        get() = prefs().getString("updateInfo", null)
        set(v) = editQuiet { if (v == null) remove("updateInfo") else putString("updateInfo", v) }

    var updateCheckedAt: Long
        get() = prefs().getLong("updateCheckedAt", 0L)
        set(v) = editQuiet { putLong("updateCheckedAt", v) }

    /** Tag wersji, o ktorej uzytkownik juz wie (z powiadomienia albo z ustawien) – zeby nie powtarzac powiadomienia co 12 h. */
    var lastNotifiedTag: String?
        get() = prefs().getString("lastNotifiedTag", null)
        set(v) = editQuiet { if (v == null) remove("lastNotifiedTag") else putString("lastNotifiedTag", v) }

    /** Czy aplikacja byla juz kiedys otwarta – o powiadomienia nie pytamy przy pierwszym uruchomieniu. */
    var openedBefore: Boolean
        get() = prefs().getBoolean("openedBefore", false)
        set(v) = editQuiet { putBoolean("openedBefore", v) }

    /** Czy juz wyjasnilismy, po co sa powiadomienia (raz, bez natretnosci). */
    var offeredNotifications: Boolean
        get() = prefs().getBoolean("offeredNotifications", false)
        set(v) = editQuiet { putBoolean("offeredNotifications", v) }

    /** Czy Android pokazal juz swoje pytanie o zgode na powiadomienia. */
    var askedNotifications: Boolean
        get() = prefs().getBoolean("askedNotifications", false)
        set(v) = editQuiet { putBoolean("askedNotifications", v) }

    /** Kiedy panel zamknieto ostatnio i punkt odniesienia dla „nowe od ostatniej wizyty” (patrz [Freshness]). */
    var lastSeenAt: Long
        get() = prefs().getLong("lastSeenAt", 0L)
        set(v) = editQuiet { putLong("lastSeenAt", v) }

    var visitBaseline: Long
        get() = prefs().getLong("visitBaseline", 0L)
        set(v) = editQuiet { putLong("visitBaseline", v) }

    /** Wersja, ktora uzytkownik zdecydowal sie pominac (bez powiadomien o niej). */
    var skippedTag: String?
        get() = prefs().getString("skippedTag", null)
        set(v) = editQuiet { if (v == null) remove("skippedTag") else putString("skippedTag", v) }

    /** Czy ranking uczy sie z klikanych artykulow (profil zostaje na urzadzeniu). */
    var personalize: Boolean
        get() = prefs().getBoolean("personalize", true)
        set(v) = edit { putBoolean("personalize", v) }

    /** Nauczony profil zainteresowan. Zapis bez podbijania `revision` – zmienia sie przy kazdym kliknieciu. */
    var profile: Profile
        get() = Profile.fromJson(prefs().getString("profile", null))
        set(v) = editQuiet { putString("profile", v.toJson()) }

    fun resetProfile() {
        edit { remove("profile") }
    }

    /** Kompletny zrzut ustawien – podstawa eksportu JSON. */
    fun snapshot(): SettingsSnapshot = SettingsSnapshot(
        topics = topics,
        language = language,
        disabledSources = disabledSources,
        mutedWords = mutedWords,
        feedLimit = feedLimit,
        refreshIntervalMin = refreshIntervalMin,
        widgetItems = widgetItems,
        widgetImages = widgetImages,
        widgetBgMode = widgetBgMode,
        themeMode = themeMode,
        dynamicColors = dynamicColors,
        customSources = customSources,
        hideRead = hideRead,
        sourceWeights = sourceWeights,
    )

    /**
     * Wszystkie ustawienia naraz (jedna transakcja, jedno podbicie `revision`),
     * zeby panel i widzet odswiezyly sie dokladnie raz po imporcie.
     */
    fun applySnapshot(s: SettingsSnapshot) {
        val customArr = JSONArray()
        s.customSources.forEach {
            customArr.put(
                JSONObject().put("id", it.id).put("name", it.name).put("url", it.url).put("topic", it.topic).put("lang", it.lang),
            )
        }
        prefs().edit().apply {
            putStringSet("topics", s.topics.toSet())
            putString("lang", s.language)
            putStringSet("disabled", s.disabledSources.toSet())
            putStringSet("muted", s.mutedWords.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet())
            putInt("feedLimit", s.feedLimit.coerceIn(20, 100))
            putInt("refreshIntervalMin", s.refreshIntervalMin.coerceIn(15, 240))
            putInt("widgetItems", s.widgetItems.coerceIn(4, 12))
            putBoolean("widgetImages", s.widgetImages)
            putString("widgetBgMode", s.widgetBgMode)
            putString("themeMode", s.themeMode)
            putBoolean("dynamicColors", s.dynamicColors)
            putString("custom", customArr.toString())
            putBoolean("hideRead", s.hideRead)
            val w = JSONObject()
            s.sourceWeights.filterValues { it != 1f }.forEach { (id, weight) -> w.put(id, weight.toDouble()) }
            putString("weights", w.toString())
            putInt("rev", revision + 1)
        }.apply()
    }

    /** Czysci profil: wszystkie ustawienia wracaja do domyslnych. */
    fun reset() {
        prefs().edit().clear().putInt("rev", revision + 1).apply()
    }
}
