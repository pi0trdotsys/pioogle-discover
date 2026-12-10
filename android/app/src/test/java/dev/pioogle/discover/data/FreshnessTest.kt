package dev.pioogle.discover.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FreshnessTest {
    private val min = 60_000L

    private fun card(id: String, at: Long) = Card(id, "t$id", "https://x/$id", "S", "s", at, null, null, "tech", 1.0)

    @Test fun `pierwsze uruchomienie nie oznacza niczego`() {
        assertEquals(0L, Freshness.startVisit(baseline = 0, lastSeen = 0, now = 1_000 * min))
        assertFalse(Freshness.isNew(publishedAt = 999 * min, baseline = 0))
    }

    @Test fun `nowa wizyta po przerwie bierze zamkniecie poprzedniej jako punkt odniesienia`() {
        val b = Freshness.startVisit(baseline = 100 * min, lastSeen = 500 * min, now = 600 * min)
        assertEquals(500 * min, b)
        assertTrue(Freshness.isNew(publishedAt = 520 * min, baseline = b))
        assertFalse(Freshness.isNew(publishedAt = 480 * min, baseline = b))
    }

    @Test fun `krotki podglad w ciagu 10 minut nie przesuwa punktu odniesienia`() {
        val b = Freshness.startVisit(baseline = 500 * min, lastSeen = 590 * min, now = 595 * min)
        assertEquals(500 * min, b)
    }

    @Test fun `zlicza tylko nowe karty`() {
        val cards = listOf(card("a", 900), card("b", 700), card("c", 100))
        assertEquals(2, Freshness.countNew(cards, baseline = 500))
        assertEquals(0, Freshness.countNew(cards, baseline = 0))
    }
}
