package dev.pioogle.discover.data

import android.content.Context
import java.util.Locale

/** Jezyk tekstow na ekranie. To nie to samo co [Prefs.language], czyli jezyk artykulow. */
object AppLanguage {
    private val POLISH = Locale.forLanguageTag("pl")

    fun of(context: Context): Locale = textLocale(context.resources.configuration.locales[0])

    /** Android bierze teksty z `values-pl` albo z angielskiego `values`, wiec daty i nazwy swiat musza isc za nimi. */
    internal fun textLocale(system: Locale): Locale = if (system.language == POLISH.language) POLISH else Locale.ENGLISH
}
