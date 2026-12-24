package dev.pioogle.discover

import dev.pioogle.discover.data.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/** Teksty na ekranie maja pochodzic z zasobow: wpisane w kod byly po polsku takze w angielskiej aplikacji. */
class LanguageTest {
    /** Te pliki trzymaja polskie teksty celowo: format powodow z API, nazwy swiat w obu jezykach, slowa pomijane w tytulach. */
    private val allowed = setOf("Profile.kt", "Reasons.kt", "DayTheme.kt", "Dedupe.kt")
    private val literal = Regex(""""(?:[^"\\]|\\.)*"""")
    private val polish = Regex("[ąćęłńóśźżĄĆĘŁŃÓŚŹŻ]")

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

    @Test fun `daty i nazwy swiat ida za tekstami aplikacji, a nie za jezykiem artykulow`() {
        assertEquals("pl", AppLanguage.textLocale(Locale.forLanguageTag("pl-PL")).language)
        assertEquals("en", AppLanguage.textLocale(Locale.US).language)
        // Bez polskiego Android pokazuje angielskie teksty, wiec data tez jest angielska.
        assertEquals("en", AppLanguage.textLocale(Locale.GERMANY).language)
    }

    @Test fun `po zmianie jezyka telefonu widzet rysuje sie od nowa`() {
        val receivers = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/AndroidManifest.xml")).getElementsByTagName("receiver")
        val widget = (0 until receivers.length).map { receivers.item(it) as Element }.single { it.getAttribute("android:name") == ".widget.NewsWidgetReceiver" }
        val actions = widget.getElementsByTagName("action").let { all -> (0 until all.length).map { (all.item(it) as Element).getAttribute("android:name") } }
        // Bez tej akcji widzet zostaje w starym jezyku az do nastepnego odswiezenia.
        assertTrue("$actions", "android.intent.action.LOCALE_CHANGED" in actions)
    }
}
