package dev.pioogle.discover.data

import dev.pioogle.discover.R

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/** Zrodlo dodane przez uzytkownika (RSS pobierany i parsowany na urzadzeniu). */
data class CustomSource(val id: String, val name: String, val url: String, val topic: String, val lang: String)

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

    fun init(context: Context) {
        if (sp == null) sp = context.applicationContext.getSharedPreferences("pioogle", Context.MODE_PRIVATE)
    }

    private fun prefs() = checkNotNull(sp) { "Prefs.init() nie zostalo wywolane" }

    val revision: Int get() = prefs().getInt("rev", 0)

    private fun edit(block: SharedPreferences.Editor.() -> Unit) {
        prefs().edit().apply {
            block()
            putInt("rev", revision + 1)
        }.apply()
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
}
