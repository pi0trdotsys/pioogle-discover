package dev.pioogle.discover

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** Teksty na ekranie maja pochodzic z zasobow: wpisane w kod byly po polsku takze w angielskiej aplikacji. */
class LanguageTest {
    /** Te pliki trzymaja polskie teksty celowo: format powodow z API, nazwy swiat w obu jezykach, slowa pomijane w tytulach. */
    private val allowed = setOf("Profile.kt", "Reasons.kt", "DayTheme.kt", "Dedupe.kt")
    private val literal = Regex(""""(?:[^"\\]|\\.)*"""")
    private val polish = Regex("[ąćęłńóśźżĄĆĘŁŃÓŚŹŻ]|Locale\\(\"pl\"\\)")

    @Test fun `kod nie ma wpisanych na stale polskich tekstow ani polskiej daty`() {
        val found = File("src/main/java").walkTopDown()
            .filter { it.extension == "kt" && it.name !in allowed }
            .flatMap { file ->
                file.readLines().withIndex()
                    .filterNot { (_, line) -> line.trimStart().let { it.startsWith("//") || it.startsWith("*") || it.startsWith("/*") } }
                    .filter { (_, line) -> "Locale(\"pl\")" in line || literal.findAll(line).any { polish.containsMatchIn(it.value) } }
                    .map { (i, line) -> "${file.name}:${i + 1} ${line.trim()}" }
            }
            .toList()
        assertEquals("Przenies teksty do strings.xml:\n" + found.joinToString("\n"), emptyList<String>(), found)
    }
}
