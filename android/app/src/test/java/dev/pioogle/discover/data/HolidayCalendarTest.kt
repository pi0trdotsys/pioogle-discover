package dev.pioogle.discover.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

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
    }
}
