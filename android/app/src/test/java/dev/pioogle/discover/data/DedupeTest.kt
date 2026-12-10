package dev.pioogle.discover.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DedupeTest {
    private fun card(id: String, source: String, title: String, score: Double, alsoBy: List<String> = emptyList()) =
        Card(id, title, "https://$source.test/$id", source, source.lowercase(), 0L, null, null, "tech", score, alsoBy)

    @Test fun `ta sama historia z trzech zrodel to jedna karta z lista zrodel`() {
        val out = Dedupe.group(
            listOf(
                card("1", "Antyweb", "Apple pokazał iPhone 18 z nowym chipem A20", 0.9),
                card("2", "Spider's Web", "iPhone 18 z nowym chipem A20 już oficjalnie", 0.7),
                card("3", "Niebezpiecznik", "Apple: iPhone 18 z nowym chipem A20 oficjalnie", 0.6),
                card("4", "Antyweb", "Premiera Androida 17 dla telefonów Pixel", 0.5),
            ),
        )
        assertEquals(2, out.size)
        assertEquals("1", out[0].id) // lider = karta z najwyzszym wynikiem
        assertEquals(listOf("Spider's Web", "Niebezpiecznik"), out[0].alsoBy)
        assertEquals("4", out[1].id)
        assertTrue(out[1].alsoBy.isEmpty())
    }

    @Test fun `odmiana slow i polskie znaki nie rozdzielaja historii`() {
        val out = Dedupe.group(
            listOf(
                card("1", "A", "Premiera Androida 17 z nowym launcherem", 1.0),
                card("2", "B", "Android 17 premiera z nowym launcherem", 0.9),
            ),
        )
        assertEquals(1, out.size)
        assertEquals(listOf("B"), out[0].alsoBy)
        assertTrue(Dedupe.tokens("Łódź żółć").all { it.all { ch -> ch in 'a'..'z' } })
    }

    @Test fun `krotkie podobne tytuly roznych tematow sie nie skleja`() {
        val out = Dedupe.group(listOf(card("1", "A", "Nowy telefon Samsunga", 1.0), card("2", "B", "Nowy telefon Xiaomi", 0.9)))
        assertEquals(2, out.size)
    }

    @Test fun `zrodlo lidera nie trafia na liste alsoBy, a istniejace alsoBy z API sa zachowane`() {
        val out = Dedupe.group(
            listOf(
                card("1", "A", "Rząd przyjął nowy projekt ustawy o cyberbezpieczeństwie", 1.0, alsoBy = listOf("X")),
                card("2", "A", "Rząd przyjął nowy projekt ustawy o cyberbezpieczeństwie dziś", 0.9),
            ),
        )
        assertEquals(1, out.size)
        assertEquals(listOf("X"), out[0].alsoBy)
    }
}
