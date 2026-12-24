package dev.pioogle.discover.data

import android.content.Context
import dev.pioogle.discover.R

/**
 * Powody z API i z [Personalization] sa zapisane po polsku. Tu zamieniamy je na zasoby,
 * zeby panel i widzet pokazywaly je w jezyku aplikacji.
 */
object Reasons {
    private val COVERED = Regex("""Opisuje (\d+) źródeł""")

    fun localize(context: Context, reason: String): String =
        localize(reason) { id, args -> context.getString(id, *args) }

    /** Czysta wersja: [text] czyta zasob, wiec test moze podac teksty z dowolnego jezyka. */
    internal fun localize(reason: String, text: (Int, Array<Any>) -> String): String {
        val topic = reason.removePrefix("Lubisz: ")
        val source = reason.removePrefix("Często czytasz: ")
        val covered = COVERED.matchEntire(reason)
        return when {
            reason == "Świeże" -> text(R.string.reason_fresh, emptyArray())
            reason == "Popularne w Twoich źródłach" -> text(R.string.reason_popular, emptyArray())
            topic != reason -> text(R.string.reason_likes, arrayOf(Prefs.TOPIC_RES[topic]?.let { text(it, emptyArray()) } ?: topic))
            source != reason -> text(R.string.reason_often, arrayOf(source))
            covered != null -> text(R.string.reason_covered, arrayOf(covered.groupValues[1].toInt()))
            else -> reason
        }
    }
}
