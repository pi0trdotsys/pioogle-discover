package dev.pioogle.discover.update

/**
 * Sprawdzanie nowej wersji, gdy nikt nie otwiera aplikacji: kiedy powiadomic i co napisac.
 * Bez klas Androida, wiec testowane na JVM; prawdziwy telefon podstawia [UpdateCheckWorker].
 */
object UpdateWatch {
    enum class Result { SWITCHED_OFF, FAILED, UP_TO_DATE, SKIPPED, IN_APP, ALREADY_SAID, BLOCKED, SAID }

    interface Phone {
        /** Przelacznik „Sprawdzaj automatycznie i powiadamiaj”. */
        val wanted: Boolean

        /** Android pozwala pokazac to powiadomienie. */
        val allowed: Boolean

        /** Ustawienia aplikacji sa na ekranie, wiec nowa wersje widac tam. */
        val inUse: Boolean

        /** Tag wersji, ktora uzytkownik pominal. */
        val skipped: String?

        /** Tag wersji, o ktorej uzytkownik juz wie. */
        var said: String?

        /** Pyta GitHuba o wersje nowsza od zainstalowanej. Brak sieci i limit zapytan rzucaja wyjatek. */
        fun newer(): ReleaseInfo?

        /** false, gdy Android nie pokazal powiadomienia. */
        fun say(release: ReleaseInfo): Boolean

        /** Usuwa powiadomienie: nie ma juz nic nowszego. */
        fun clear()
    }

    fun check(phone: Phone): Result {
        if (!phone.wanted) return Result.SWITCHED_OFF
        val release = try {
            phone.newer()
        } catch (_: Exception) {
            return Result.FAILED
        }
        if (release == null) {
            phone.clear()
            return Result.UP_TO_DATE
        }
        if (release.tag == phone.skipped) return Result.SKIPPED
        if (phone.inUse) return Result.IN_APP
        if (release.tag == phone.said) return Result.ALREADY_SAID
        // Zapamietujemy dopiero po pokazaniu: bez zgody wersja czeka, az zgoda bedzie.
        if (!phone.allowed || !phone.say(release)) return Result.BLOCKED
        phone.said = release.tag
        return Result.SAID
    }

    /** Od 22 do 8 powiadomienie przychodzi bez dzwieku. */
    fun quietHour(hour: Int): Boolean = hour >= 22 || hour < 8

    /**
     * Czy przy otwarciu aplikacji wyjasnic, po co sa powiadomienia, i zapytac o zgode. Raz, nie przy pierwszym
     * uruchomieniu (wtedy uzytkownik jeszcze nie zna aplikacji) i nigdy po odmowie.
     */
    fun shouldOffer(wanted: Boolean, granted: Boolean, askedBefore: Boolean, refused: Boolean, firstOpen: Boolean): Boolean =
        wanted && !granted && !askedBefore && !refused && !firstOpen

    /**
     * Lista zmian do rozwinietego powiadomienia, najwyzej [max] znakow, bo dluzszy tekst Android ucina w srodku slowa.
     * Konczy sie calym punktem, a reszte liczy [more]. Pelna lista jest zawsze w aplikacji. Pusta, gdy brak opisow.
     */
    fun summary(changes: List<ReleaseNotes>, max: Int, more: (Int) -> String): String {
        val versions = changes.map { it.version to points(it) }.filter { it.second.isNotEmpty() }
        val points = versions.flatMap { (version, points) ->
            if (versions.size == 1) points else listOf("$version\n${points.first()}") + points.drop(1)
        }
        val all = points.joinToString("\n")
        if (all.length <= max) return all
        var kept = 0
        var length = 0 // razem ze znakiem nowego wiersza po kazdym punkcie
        while (length + points[kept].length + 1 + more(points.size - kept - 1).length <= max) {
            length += points[kept].length + 1
            kept++
        }
        if (kept > 0) return points.take(kept).joinToString("\n") + "\n" + more(points.size - kept)
        val rest = if (points.size > 1) "\n" + more(points.size - 1) else ""
        return points.first().take(max - rest.length - 1) + "…" + rest
    }

    private fun points(notes: ReleaseNotes): List<String> = notes.lines().mapNotNull {
        when (it.kind) {
            NoteLine.Kind.HEADING -> null
            NoteLine.Kind.BULLET -> "• " + it.text
            NoteLine.Kind.TEXT -> it.text
        }
    }
}
