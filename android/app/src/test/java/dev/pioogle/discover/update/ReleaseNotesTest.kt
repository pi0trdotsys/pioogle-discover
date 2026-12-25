package dev.pioogle.discover.update

import dev.pioogle.discover.update.NoteLine.Kind.BULLET
import dev.pioogle.discover.update.NoteLine.Kind.HEADING
import dev.pioogle.discover.update.NoteLine.Kind.TEXT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseNotesTest {
    private fun lines(body: String, tag: String = "v0.16.0-beta") = ReleaseNotes(tag, body).lines()

    @Test fun `naglowki, punkty i akapity zostaja osobno, a zawiniete wiersze sa sklejane`() {
        val body = "### Naprawy\r\n\r\n- **Obrazki mogły nie trafić do bazy.** Zapis liczył się po pozycji\r\n  w liście, więc `id` było złe.\r\n" +
            "- Druga rzecz.\r\n\r\nAplikacja działa\r\nbez sieci."
        assertEquals(
            listOf(
                NoteLine("Naprawy", HEADING),
                NoteLine("Obrazki mogły nie trafić do bazy. Zapis liczył się po pozycji w liście, więc id było złe.", BULLET),
                NoteLine("Druga rzecz.", BULLET),
                NoteLine("Aplikacja działa bez sieci.", TEXT),
            ),
            lines(body),
        )
    }

    @Test fun `kroki numerowane zachowuja numery, a odnosnik zostaje samym tekstem`() {
        assertEquals(
            listOf(NoteLine("1. Zainstaluj plik.", TEXT), NoteLine("2. Szczegóły: docs/ANDROID.md.", TEXT)),
            lines("1. Zainstaluj plik.\n2. Szczegóły: [docs/ANDROID.md](https://github.com/a/b/blob/main/docs/ANDROID.md)."),
        )
    }

    @Test fun `nie powtarza numeru wersji z tytulu i pomija automatyczny odnosnik do porownania`() {
        assertEquals(
            listOf(NoteLine("Działa bez sieci.", TEXT)),
            lines("## Pioogle Discover 0.16.0 beta\n\nDziała bez sieci.\n\n**Full Changelog**: https://github.com/a/b/compare/v1...v2"),
        )
        assertTrue(lines("**Full Changelog**: https://github.com/a/b/compare/v1...v2").isEmpty())
    }

    @Test fun `znaki, ktore nie sa formatowaniem, zostaja`() {
        assertEquals(
            listOf(NoteLine("×1 * 2, MAX_SOURCES_PER_RUN i C# bez zmian", BULLET)),
            lines("* ×1 * 2, `MAX_SOURCES_PER_RUN` i C# bez zmian"),
        )
    }

    @Test fun `dlugi opis jest pokazany w calosci`() {
        val body = (1..200).joinToString("\n") { "- zmiana $it" }
        assertEquals(200, lines(body).size)
        assertEquals("zmiana 200", lines(body).last().text)
    }

    @Test fun `z dwujezycznego opisu zostaje jeden jezyk`() {
        val both = ReleaseNotes("v0.22.0", "### Nowe\r\n\r\n- Zmiana\r\n\r\n### English\r\n\r\n- Change\r\n- Another")
        assertEquals(listOf(NoteLine("Nowe", HEADING), NoteLine("Zmiana", BULLET)), both.inLanguage(polish = true).lines())
        assertEquals(listOf(NoteLine("Change", BULLET), NoteLine("Another", BULLET)), both.inLanguage(polish = false).lines())
        assertEquals("v0.22.0", both.inLanguage(polish = false).tag)
    }

    @Test fun `opis w jednym jezyku zostaje caly`() {
        val polish = ReleaseNotes("v0.22.0", "- Zmiana w English mode")
        assertEquals(polish, polish.inLanguage(polish = false))
        val english = ReleaseNotes("v0.22.0", "### English\n- Change")
        assertEquals(english, english.inLanguage(polish = true))
    }
}
