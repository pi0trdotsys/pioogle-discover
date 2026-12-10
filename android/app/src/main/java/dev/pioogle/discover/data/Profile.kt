package dev.pioogle.discover.data

import org.json.JSONObject
import kotlin.math.pow

/**
 * Profil zainteresowan liczony wylacznie na urzadzeniu (nigdy nie wysylany na serwer).
 *
 * To port logiki z `packages/core/src/profile.ts`: te same sily sygnalow, granice i polowiczny zanik
 * co 30 dni, dzieki czemu ranking na telefonie zachowuje sie tak samo jak w makiecie web.
 * Czysta klasa danych bez zaleznosci od Androida (poza org.json), wiec testowalna na JVM.
 */
data class Profile(
    /** Powinowactwo do tematow 0..1 (0.5 = neutralne). */
    val topicAffinity: Map<String, Double> = emptyMap(),
    /** Mnoznik zrodla 0.3..2 (1 = neutralne). */
    val sourceBias: Map<String, Double> = emptyMap(),
    val updatedAt: Long = 0L,
) {
    fun isEmpty() = topicAffinity.isEmpty() && sourceBias.isEmpty()

    fun toJson(): String = JSONObject()
        .put("t", JSONObject(topicAffinity))
        .put("s", JSONObject(sourceBias))
        .put("u", updatedAt)
        .toString()

    companion object {
        fun fromJson(raw: String?): Profile {
            if (raw.isNullOrBlank()) return Profile()
            return runCatching {
                val o = JSONObject(raw)
                fun map(key: String): Map<String, Double> {
                    val m = o.optJSONObject(key) ?: return emptyMap()
                    return m.keys().asSequence().associateWith { m.getDouble(it) }
                }
                Profile(map("t"), map("s"), o.optLong("u", 0L))
            }.getOrDefault(Profile())
        }
    }
}

object Personalization {
    const val HALF_LIFE_DAYS = 30.0
    /** Sila sygnalu klikniecia (jak `click` w core). */
    const val CLICK_DELTA = 0.05

    private fun clamp(x: Double, lo: Double, hi: Double) = minOf(hi, maxOf(lo, x))

    /** Zbliza profil do neutralnego (0.5 / 1.0) z polowicznym zanikiem co 30 dni od `updatedAt`. */
    fun decayed(p: Profile, now: Long): Profile {
        if (p.isEmpty() || p.updatedAt <= 0L) return p
        val days = maxOf(0.0, (now - p.updatedAt) / 86_400_000.0)
        val keep = 0.5.pow(days / HALF_LIFE_DAYS)
        return Profile(
            topicAffinity = p.topicAffinity.mapValues { 0.5 + (it.value - 0.5) * keep },
            sourceBias = p.sourceBias.mapValues { 1.0 + (it.value - 1.0) * keep },
            updatedAt = now,
        )
    }

    /** Rejestruje klikniecie w artykul: podbija temat i zrodlo (zrodlo dwa razy mocniej, jak w core). */
    fun recordClick(p: Profile, topic: String, sourceId: String, now: Long): Profile {
        val d = decayed(p, now)
        val aff = clamp((d.topicAffinity[topic] ?: 0.5) + CLICK_DELTA, 0.02, 0.98)
        val bias = clamp((d.sourceBias[sourceId] ?: 1.0) + CLICK_DELTA * 2, 0.3, 2.0)
        return Profile(d.topicAffinity + (topic to aff), d.sourceBias + (sourceId to bias), now)
    }

    /** Mnoznik rankingu dla karty: to samo co w core `bias * (0.5 + affinity)`; serwer liczy z neutralnym profilem (=1.0). */
    fun multiplier(p: Profile, topic: String, sourceId: String): Double =
        (p.sourceBias[sourceId] ?: 1.0) * (0.5 + (p.topicAffinity[topic] ?: 0.5))

    /**
     * Powod pokazywany pod kartą, gdy wynika z profilu. Zwraca teksty w tym samym (polskim) formacie
     * co API, bo `OverlayService.localizeReason` tlumaczy je na jezyk telefonu. null = zostaw powod z serwera.
     */
    fun reason(p: Profile, topic: String, sourceId: String, sourceName: String): String? {
        val bias = p.sourceBias[sourceId] ?: 1.0
        val aff = p.topicAffinity[topic] ?: 0.5
        return when {
            bias > 1.15 -> "Często czytasz: $sourceName"
            aff > 0.6 -> "Lubisz: $topic"
            else -> null
        }
    }

    /** Najczesciej czytane tematy (do podsumowania w ustawieniach), tylko wyraznie ponad neutralnym 0.5. */
    fun topTopics(p: Profile, n: Int = 3): List<String> =
        p.topicAffinity.filterValues { it > 0.55 }.entries.sortedByDescending { it.value }.take(n).map { it.key }
}
