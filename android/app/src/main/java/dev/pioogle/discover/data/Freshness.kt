package dev.pioogle.discover.data

/**
 * „Nowe od ostatniej wizyty”: karta jest nowa, gdy została opublikowana po zamknięciu panelu w poprzedniej wizycie.
 *
 * Wizyta = czas od otwarcia panelu do jego zamknięcia. Krótkie podglądy (ponowne otwarcie w ciągu [SAME_VISIT_GAP_MS])
 * nie przesuwają punktu odniesienia – inaczej znaczniki znikałyby po każdym machnięciu palcem. Przy pierwszym uruchomieniu
 * nie ma jeszcze punktu odniesienia (0), więc niczego nie oznaczamy.
 */
object Freshness {
    const val SAME_VISIT_GAP_MS = 10 * 60_000L

    /** Punkt odniesienia dla rozpoczynanej wizyty. [baseline] = aktualny, [lastSeen] = zamknięcie poprzedniej wizyty. */
    fun startVisit(baseline: Long, lastSeen: Long, now: Long): Long = when {
        lastSeen <= 0L -> 0L
        now - lastSeen > SAME_VISIT_GAP_MS -> lastSeen
        else -> baseline
    }

    fun isNew(publishedAt: Long, baseline: Long): Boolean = baseline > 0L && publishedAt > baseline

    fun countNew(cards: List<Card>, baseline: Long): Int = cards.count { isNew(it.publishedAt, baseline) }
}
