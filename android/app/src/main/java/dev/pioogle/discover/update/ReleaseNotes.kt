package dev.pioogle.discover.update

/** Jeden wiersz opisu wydania, juz bez znacznikow Markdowna. */
data class NoteLine(val text: String, val kind: Kind) {
    enum class Kind { HEADING, BULLET, TEXT }
}

/** Opis zmian z jednego wydania na GitHubie. */
data class ReleaseNotes(val tag: String, val body: String) {
    val version: String get() = tag.removePrefix("v")

    /**
     * Caly opis podzielony na naglowki, punkty i akapity; niczego nie ucina. Zawiniete wiersze skleja, a pomija tylko
     * tytul z numerem tej samej wersji i odnosnik „Full Changelog”, ktory GitHub dodaje sam.
     */
    fun lines(): List<NoteLine> {
        val out = mutableListOf<NoteLine>()
        var open = false // czy nastepny zwykly wiersz jest ciagiem dalszym poprzedniego
        var code = false
        fun add(text: String, kind: NoteLine.Kind) {
            val plain = inline(text)
            if (plain.isNotBlank()) out += NoteLine(plain, kind)
        }
        for (raw in COMMENT.replace(body, "").lines()) {
            val line = raw.trim()
            val heading = HEADING.matchEntire(line)
            val bullet = BULLET.matchEntire(line)
            when {
                line.startsWith("```") -> { code = !code; open = false }
                code -> if (line.isNotEmpty()) out += NoteLine(raw.trimEnd(), NoteLine.Kind.TEXT)
                line.isEmpty() || RULE.matches(line) || line.startsWith("**Full Changelog**") -> open = false
                heading != null -> {
                    if (out.isNotEmpty() || !isTitle(heading.groupValues[1])) add(heading.groupValues[1], NoteLine.Kind.HEADING)
                    open = false
                }
                bullet != null -> { add(bullet.groupValues[1], NoteLine.Kind.BULLET); open = true }
                open && !NUMBERED.containsMatchIn(line) && out.isNotEmpty() ->
                    out[out.lastIndex] = out.last().let { it.copy(text = it.text + " " + inline(line)) }
                else -> { add(line, NoteLine.Kind.TEXT); open = true }
            }
        }
        return out
    }

    /**
     * Opis w jednym jezyku. Wydania bywaja opisane dwa razy: po polsku, a nizej pod naglowkiem „English” po angielsku.
     * Bez tego naglowka albo bez tresci w szukanym jezyku zostaje caly opis.
     */
    fun inLanguage(polish: Boolean): ReleaseNotes {
        val heading = ENGLISH.find(body) ?: return this
        val part = if (polish) body.substring(0, heading.range.first) else body.substring(heading.range.last + 1)
        return if (part.isBlank()) this else copy(body = part.trim())
    }

    /** Tytul w rodzaju „Pioogle Discover 0.16.0 beta”; numer wersji pokazuje juz naglowek listy. */
    private fun isTitle(heading: String): Boolean = version.substringBefore('-') in heading

    private companion object {
        val COMMENT = Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL)
        val HEADING = Regex("#{1,6}\\s+(.*?)\\s*#*")
        val ENGLISH = Regex("^#{1,6}[ \\t]+English[ \\t]*#*[ \\t]*$", setOf(RegexOption.MULTILINE, RegexOption.IGNORE_CASE))
        val BULLET = Regex("[-*+]\\s+(.*)")
        val NUMBERED = Regex("^\\d{1,3}[.)]\\s")
        val RULE = Regex("-{3,}|\\*{3,}|_{3,}")
        val LINK = Regex("!?\\[([^\\]]*)]\\([^)]*\\)")
        val BOLD = Regex("(\\*\\*|__)(?=\\S)(.+?)(?<=\\S)\\1")
        val ITALIC = Regex("(?<![\\w*])\\*(?=\\S)([^*]+?)(?<=\\S)\\*(?![\\w*])")

        fun inline(text: String): String = text
            .replace(LINK, "$1").replace(BOLD, "$2").replace(ITALIC, "$1").replace("`", "")
    }
}
