package dev.pioogle.discover.data

import java.text.Normalizer

/**
 * Łączy karty o tym samym wydarzeniu z różnych źródeł (API + własne RSS). To port `clusterArticles` z `packages/core`
 * (podobieństwo tytułów: Jaccard albo zawieranie, z uproszczonym stemmingiem) – serwer robi to dla swoich artykułów,
 * a tu dochodzą karty z własnych kanałów, których serwer nie widzi.
 */
object Dedupe {
    private val STOP = setOf(
        "i", "w", "z", "na", "do", "o", "że", "to", "się", "jest", "po", "za", "od", "dla", "co", "jak",
        "the", "a", "an", "of", "to", "in", "on", "for", "and", "is", "at", "by",
    )
    private val COMBINING = Regex("\\p{M}+")

    fun tokens(title: String): Set<String> =
        Normalizer.normalize(title.lowercase(), Normalizer.Form.NFKD)
            .replace(COMBINING, "")
            .replace('ł', 'l')
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length > 2 && it !in STOP }
            .map { if (it.length > 6) it.take(6) else it }
            .toSet()

    fun similarity(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val inter = a.count { it in b }
        val jaccard = inter.toDouble() / (a.size + b.size - inter)
        val small = minOf(a.size, b.size)
        val containment = if (small >= 4 && inter >= 4) inter.toDouble() / small * 0.9 else 0.0
        return maxOf(jaccard, containment)
    }

    /**
     * Wejście: karty posortowane malejąco wg wyniku. Wyjście: po jednej karcie na historię (ta z najwyższym wynikiem),
     * z nazwami pozostałych źródeł w `alsoBy`. Kolejność liderów zostaje zachowana.
     */
    fun group(cards: List<Card>, threshold: Double = 0.6): List<Card> {
        class G(var lead: Card, val tokens: Set<String>, val others: LinkedHashSet<String>)
        val groups = ArrayList<G>()
        for (c in cards) {
            val t = tokens(c.title)
            var best: G? = null
            var bestSim = 0.0
            for (g in groups) {
                val s = similarity(t, g.tokens)
                if (s >= threshold && s > bestSim) { best = g; bestSim = s }
            }
            if (best == null) {
                groups += G(c, t, LinkedHashSet(c.alsoBy))
            } else {
                if (c.source != best.lead.source) best.others += c.source
                best.others += c.alsoBy
            }
        }
        return groups.map { g -> g.lead.copy(alsoBy = g.others.filter { it != g.lead.source }) }
    }
}
