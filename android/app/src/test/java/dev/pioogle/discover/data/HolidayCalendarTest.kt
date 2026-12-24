package dev.pioogle.discover.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

class HolidayCalendarTest {
    @Test fun `Wielkanoc w znanych latach`() {
        assertEquals("wielkanoc", HolidayCalendar.holidayAt(2026, 4, 5)?.id)
        assertEquals("wielkanoc", HolidayCalendar.holidayAt(2025, 4, 20)?.id)
        assertEquals("wielkanoc", HolidayCalendar.holidayAt(2024, 3, 31)?.id)
    }

    @Test fun `Poniedzialek Wielkanocny i Zesłanie Ducha wynikaja z Wielkanocy`() {
        assertEquals("poniedzialek-wielkanoc", HolidayCalendar.holidayAt(2026, 4, 6)?.id)
        assertEquals("zeslanie-ducha", HolidayCalendar.holidayAt(2026, 5, 24)?.id)
    }

    @Test fun `stale daty i rok przestepny`() {
        assertEquals("nowy-rok", HolidayCalendar.holidayAt(2027, 1, 1)?.id)
        assertEquals("boze-narodzenie-wigilia", HolidayCalendar.holidayAt(2027, 12, 24)?.id)
        // 1 maja w roku przestepnym i nie – ten sam dzien miesiaca, rozny dzien roku.
        assertEquals("praca", HolidayCalendar.holidayAt(2024, 5, 1)?.id)
        assertEquals("praca", HolidayCalendar.holidayAt(2025, 5, 1)?.id)
    }

    @Test fun `zwykly dzien nie ma swieta`() {
        assertNull(HolidayCalendar.holidayAt(2026, 6, 10))
        assertNull(DayThemeEngine.theme(2026, 6, 10).holidayLabel(Locale.ENGLISH))
    }

    @Test fun `nazwa swieta jest w jezyku aplikacji`() {
        val eve = DayThemeEngine.theme(2026, 12, 24)
        assertEquals("Wigilia Bożego Narodzenia", eve.holidayLabel(Locale.forLanguageTag("pl")))
        assertEquals("Christmas Eve", eve.holidayLabel(Locale.ENGLISH))
    }

    @Test fun `Wielki Piatek, Wniebowstapienie i Boze Cialo wynikaja z Wielkanocy`() {
        // Wielkanoc 2026: 5 kwietnia -> Wielki Piatek 3 IV, Wniebowstapienie 14 V (czwartek), Boze Cialo 4 VI (czwartek).
        assertEquals("wielki-piatek", HolidayCalendar.holidayAt(2026, 4, 3)?.id)
        assertEquals("wniebowstapienie", HolidayCalendar.holidayAt(2026, 5, 14)?.id)
        assertEquals("boze-cialo", HolidayCalendar.holidayAt(2026, 6, 4)?.id)
        assertEquals("Ascension Day", HolidayCalendar.holidays.first { it.id == "wniebowstapienie" }.nameEn)
    }

    @Test fun `swieta ksiezycowe maja daty w tablicy, a nie jedna stala date`() {
        assertEquals("chiw", HolidayCalendar.holidayAt(2026, 2, 17)?.id)
        assertNull(HolidayCalendar.holidayAt(2026, 1, 22))
        assertEquals("ramadan", HolidayCalendar.holidayAt(2026, 2, 18)?.id)
        assertEquals("eid-al-fitr", HolidayCalendar.holidayAt(2026, 3, 20)?.id)
        assertEquals("eid-al-adha", HolidayCalendar.holidayAt(2026, 5, 27)?.id)
        assertEquals("diwali", HolidayCalendar.holidayAt(2026, 11, 8)?.id)
        // Chanuka nie jest juz przykryta Bozym Narodzeniem (kiedys obie mialy 25 XII).
        assertEquals("chanuka", HolidayCalendar.holidayAt(2026, 12, 5)?.id)
        assertEquals("boze-narodzenie", HolidayCalendar.holidayAt(2026, 12, 25)?.id)
    }

    @Test fun `pisownia nazw i unikalne id`() {
        assertEquals(HolidayCalendar.holidays.size, HolidayCalendar.holidays.map { it.id }.toSet().size)
        assertEquals("Diwali", HolidayCalendar.holidays.first { it.id == "diwali" }.namePl)
    }
}
