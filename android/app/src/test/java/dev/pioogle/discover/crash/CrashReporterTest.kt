package dev.pioogle.discover.crash

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashReporterTest {
    @Test fun `raport zawiera wersje, urzadzenie, czas i stack trace`() {
        val text = CrashReporter.format(
            "0.19.0", 28, 37, "Xiaomi 25102PCBEG", "main", IllegalStateException("boom", RuntimeException("przyczyna")), at = 1_796_913_855_000L,
        )
        val lines = text.lines()
        assertEquals("Pioogle Discover 0.19.0 (kod 28)", lines[0])
        assertEquals("Android SDK 37, Xiaomi 25102PCBEG", lines[1])
        assertTrue(lines[2].startsWith("Czas: 2026-12-"))
        assertTrue(lines[2].endsWith("watek: main"))
        assertTrue(text.contains("java.lang.IllegalStateException: boom"))
        assertTrue(text.contains("Caused by: java.lang.RuntimeException: przyczyna"))
    }

    @Test fun `bardzo dlugi stack trace jest obcinany`() {
        val err = RuntimeException("x".repeat(20_000))
        val text = CrashReporter.format("1", 1, 34, "d", "t", err, 0)
        assertTrue(text.length < 13_000)
        assertTrue(text.endsWith("[... obcieto]"))
        assertFalse(text.contains("null"))
    }
}
