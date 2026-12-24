package dev.pioogle.discover.data

import dev.pioogle.discover.R
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** Teksty czytamy z prawdziwych plikow zasobow, zeby sprawdzic to, co zobaczy uzytkownik. */
class ReasonsTest {
    private val english = texts("values")
    private val polish = texts("values-pl")

    private fun texts(dir: String): Map<Int, String> =
        Regex("""<string name="(\w+)"[^>]*>(.*?)</string>""").findAll(File("src/main/res/$dir/strings.xml").readText())
            .associate { R.string::class.java.getField(it.groupValues[1]).getInt(null) to it.groupValues[2] }

    private fun localize(reason: String, texts: Map<Int, String>): String =
        Reasons.localize(reason) { id, args -> texts.getValue(id).format(*args) }

    @Test fun `po angielsku zaden powod z API nie zostaje po polsku`() {
        assertEquals("Fresh", localize("Świeże", english))
        assertEquals("You like: Poland", localize("Lubisz: poland", english))
        assertEquals("You often read: BBC News", localize("Często czytasz: BBC News", english))
        assertEquals("Covered by 3 sources", localize("Opisuje 3 źródeł", english))
        assertEquals("Popular in your sources", localize("Popularne w Twoich źródłach", english))
    }

    @Test fun `po polsku powody brzmia tak samo jak w API`() {
        listOf("Świeże", "Często czytasz: Bankier", "Opisuje 3 źródeł", "Popularne w Twoich źródłach")
            .forEach { assertEquals(it, localize(it, polish)) }
        assertEquals("Lubisz: Polska", localize("Lubisz: poland", polish))
    }

    @Test fun `powod policzony na telefonie tez jest tlumaczony`() {
        val now = 1_000L
        val reader = (1..5).fold(Profile(emptyMap(), emptyMap(), now)) { p, _ -> Personalization.recordClick(p, "tech", "bbc", now) }
        assertEquals("You often read: BBC News", localize(Personalization.reason(reader, "tech", "bbc", "BBC News")!!, english))
        assertEquals("You like: Technology", localize(Personalization.reason(reader, "tech", "inne", "Inne")!!, english))
    }

    @Test fun `nieznany powod i nieznany temat zostaja bez zmian`() {
        assertEquals("Nowy powod", localize("Nowy powod", english))
        assertEquals("You like: szachy", localize("Lubisz: szachy", english))
    }
}
