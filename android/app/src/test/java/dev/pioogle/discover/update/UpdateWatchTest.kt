package dev.pioogle.discover.update

import dev.pioogle.discover.update.UpdateWatch.Result
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class UpdateWatchTest {
    private fun release(tag: String) = ReleaseInfo(tag, tag, listOf(ReleaseNotes(tag, "- zmiana")), "https://x/$tag.apk", 1L, null, true)

    private class FakePhone(var released: ReleaseInfo?) : UpdateWatch.Phone {
        override var wanted = true
        override var allowed = true
        override var inUse = false
        override var skipped: String? = null
        override var said: String? = null
        var problem: Exception? = null
        var refusesToShow = false
        var asked = 0
        val shown = mutableListOf<String>()
        var onScreen: String? = null

        override fun newer(): ReleaseInfo? {
            asked++
            problem?.let { throw it }
            return released
        }

        override fun say(release: ReleaseInfo): Boolean {
            if (refusesToShow) return false
            shown += release.tag
            onScreen = release.tag
            return true
        }

        override fun clear() { onScreen = null }
    }

    @Test fun `powiadamia raz o kazdej wersji`() {
        val phone = FakePhone(release("v0.22.0"))
        assertEquals(Result.SAID, UpdateWatch.check(phone))
        assertEquals(Result.ALREADY_SAID, UpdateWatch.check(phone))
        phone.released = release("v0.23.0")
        assertEquals(Result.SAID, UpdateWatch.check(phone))
        assertEquals(listOf("v0.22.0", "v0.23.0"), phone.shown)
    }

    /** Brak sieci i limit GitHuba (HTTP 403 albo 429) wygladaja tak samo: wyjatek. */
    @Test fun `brak sieci i limit GitHuba niczego nie zapisuja, a nastepna proba dziala`() {
        for (problem in listOf(IOException("Unable to resolve host"), IOException("HTTP 403"), IOException("HTTP 429"))) {
            val phone = FakePhone(release("v0.22.0")).apply { this.problem = problem }
            assertEquals(Result.FAILED, UpdateWatch.check(phone))
            assertNull(phone.said)
            phone.problem = null
            assertEquals(Result.SAID, UpdateWatch.check(phone))
        }
    }

    @Test fun `bez zgody wersja czeka, az zgoda bedzie`() {
        val phone = FakePhone(release("v0.22.0")).apply { allowed = false }
        assertEquals(Result.BLOCKED, UpdateWatch.check(phone))
        assertTrue(phone.shown.isEmpty())
        assertNull(phone.said)
        phone.allowed = true
        assertEquals(Result.SAID, UpdateWatch.check(phone))
    }

    @Test fun `odmowa w ostatniej chwili nie liczy sie jako powiadomienie`() {
        val phone = FakePhone(release("v0.22.0")).apply { refusesToShow = true }
        assertEquals(Result.BLOCKED, UpdateWatch.check(phone))
        assertNull(phone.said)
        phone.refusesToShow = false
        assertEquals(Result.SAID, UpdateWatch.check(phone))
    }

    @Test fun `wylaczony przelacznik nie laczy sie z siecia`() {
        val phone = FakePhone(release("v0.22.0")).apply { wanted = false }
        assertEquals(Result.SWITCHED_OFF, UpdateWatch.check(phone))
        assertEquals(0, phone.asked)
        assertTrue(phone.shown.isEmpty())
    }

    @Test fun `milczy, gdy aplikacja jest na ekranie, i powiadamia pozniej`() {
        val phone = FakePhone(release("v0.22.0")).apply { inUse = true }
        assertEquals(Result.IN_APP, UpdateWatch.check(phone))
        assertNull(phone.said)
        phone.inUse = false
        assertEquals(Result.SAID, UpdateWatch.check(phone))
    }

    @Test fun `pominieta wersja milczy, a nastepna juz nie`() {
        val phone = FakePhone(release("v0.22.0")).apply { skipped = "v0.22.0" }
        assertEquals(Result.SKIPPED, UpdateWatch.check(phone))
        phone.released = release("v0.23.0")
        assertEquals(Result.SAID, UpdateWatch.check(phone))
        assertEquals(listOf("v0.23.0"), phone.shown)
    }

    @Test fun `powiadomienie znika, gdy nie ma juz nic nowszego`() {
        val phone = FakePhone(release("v0.22.0"))
        UpdateWatch.check(phone)
        assertEquals("v0.22.0", phone.onScreen)
        phone.released = null
        assertEquals(Result.UP_TO_DATE, UpdateWatch.check(phone))
        assertNull(phone.onScreen)
    }

    @Test fun `od 22 do 8 bez dzwieku`() {
        for (h in listOf(22, 23, 0, 7)) assertTrue("$h", UpdateWatch.quietHour(h))
        for (h in listOf(8, 12, 21)) assertFalse("$h", UpdateWatch.quietHour(h))
    }

    @Test fun `o zgode pyta raz, nie przy pierwszym uruchomieniu i nie po odmowie`() {
        fun offer(wanted: Boolean = true, granted: Boolean = false, asked: Boolean = false, refused: Boolean = false, first: Boolean = false) =
            UpdateWatch.shouldOffer(wanted, granted, asked, refused, first)
        assertTrue(offer())
        assertFalse(offer(wanted = false))
        assertFalse(offer(granted = true))
        assertFalse(offer(asked = true))
        assertFalse(offer(refused = true))
        assertFalse(offer(first = true))
    }

    private fun summary(vararg notes: ReleaseNotes, max: Int = 1000) = UpdateWatch.summary(notes.toList(), max) { "i jeszcze $it" }

    @Test fun `lista zmian bez naglowkow, a przy jednej wersji bez jej numeru`() {
        assertEquals("• Nowy ekran\n• Poprawki\nZwykly akapit.", summary(ReleaseNotes("v0.22.0", "### Nowe\n\n- **Nowy ekran**\n- Poprawki\n\nZwykly akapit.")))
    }

    @Test fun `pominiete wersje maja swoje numery, a wersja bez opisu znika`() {
        assertEquals(
            "0.23.0\n• nowa\n0.22.0\n• starsza\n• najstarsza",
            summary(ReleaseNotes("v0.23.0", "- nowa"), ReleaseNotes("v0.22.1", ""), ReleaseNotes("v0.22.0", "- starsza\n- najstarsza")),
        )
    }

    @Test fun `dluga lista konczy sie calym punktem i liczy reszte`() {
        val text = summary(ReleaseNotes("v0.22.0", (1..60).joinToString("\n") { "- zmiana numer $it, opisana calym zdaniem" }))
        val lines = text.lines()
        assertTrue("${text.length}", text.length in 900..1000)
        assertTrue(lines.dropLast(1).all { it.endsWith("opisana calym zdaniem") })
        assertEquals("i jeszcze ${60 - (lines.size - 1)}", lines.last())
    }

    @Test fun `lista mieszczaca sie co do znaku zostaje cala`() {
        val notes = ReleaseNotes("v0.22.0", (1..10).joinToString("\n") { "- zmiana $it" })
        val all = summary(notes)
        assertEquals(10, all.lines().size)
        assertEquals(all, summary(notes, max = all.length))
        val cut = summary(notes, max = all.length - 1)
        assertTrue(cut.length < all.length)
        assertEquals("i jeszcze 2", cut.lines().last())
    }

    @Test fun `jedna ogromna zmiana jest skrocona, a brak opisu daje pusty tekst`() {
        val text = summary(ReleaseNotes("v0.22.0", "- " + "a".repeat(3000) + "\n- druga"))
        assertEquals(1000, text.length)
        assertTrue(text.endsWith("…\ni jeszcze 1"))
        assertEquals("", summary(ReleaseNotes("v0.22.0", "### Naprawy")))
        assertEquals("", summary())
    }
}
