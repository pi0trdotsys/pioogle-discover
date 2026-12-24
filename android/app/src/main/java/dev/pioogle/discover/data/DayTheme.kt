package dev.pioogle.discover.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader.TileMode
import java.util.Calendar
import java.util.Locale

/**
 * Dekoracja "na jesienną atmosferę" – pokrywa, konfetti, śnieg, serca lub gwiazdy.
 * Nadaje tlo dnia charakter świąt / pory dnia.
 */
enum class DayDecoration { NONE, SNOW, CONFETTI, HEARTS, STARS }

/** Tema dnia: paleta kolorów tla, karty, tekstu i akcentu + dekoracja. */
data class DayTheme(
    val id: String,
    val label: String,
    val isHoliday: Boolean = false,
    val holidayName: String? = null,
    val holidayNameEn: String? = null,
    val colors: DayColors = DayColors(),
    val decoration: DayDecoration = DayDecoration.NONE,
) {
    /** Nazwa swieta w jezyku tekstow aplikacji ([AppLanguage]); null w zwykly dzien. */
    fun holidayLabel(language: Locale): String? = when {
        !isHoliday -> null
        language.language == "pl" -> holidayName
        else -> holidayNameEn ?: holidayName
    }

    data class DayColors(
        val bg0: Int = 0xFF0B0E1D.toInt(),
        val bg1: Int = 0xFF141830.toInt(),
        val bg2: Int = 0xFF241A47.toInt(),
        val cardSolid: Int = 0xFF1B2140.toInt(),
        val card: Int = 0xFFE61B2140.toInt(),
        val stroke: Int = 0x33FFFFFF.toInt(),
        val text: Int = 0xFFF1F5FF.toInt(),
        val muted: Int = 0xFF9AA3C0.toInt(),
        val accent: Int = 0xFF7FB2FF.toInt(),
    )
}

/**
 * Kalendarz popularnych świąt (polskich + globalnych) z regułami wyznaczającymi dzień.
 * Reguły: stałe daty, przesunięcia względem Wielkanocy i tablice dat dla świąt księżycowych (Ramadan, Id, Chanuka,
 * Chiński Nowy Rok, Diwali) na lata 2025–2040 – wyliczone z kalendarzy ICU (Umm al-Qura, hebrajski, chiński) oraz z
 * nowiu księżyca dla Diwali. Dla świąt islamskich data może się różnić o dzień od ogłoszonej lokalnie.
 */
object HolidayCalendar {
    sealed class Rule {
        data class Fixed(val month: Int, val day: Int) : Rule()
        data class FromEaster(val offsetDays: Int) : Rule()
        /** Daty podane wprost (rok-miesiąc-dzień), dla świąt księżycowych. */
        data class Dates(val days: Set<Triple<Int, Int, Int>>) : Rule()
    }

    private fun dates(vararg ymd: String) = Rule.Dates(
        ymd.map { s -> s.split('-').map { it.toInt() }.let { Triple(it[0], it[1], it[2]) } }.toSet(),
    )

    data class Holiday(val id: String, val namePl: String, val nameEn: String, val themeId: String, val rule: Rule)

    val holidays: List<Holiday> = listOf(
        Holiday("nowy-rok", "Nowy Rok", "New Year", "ny", Rule.Fixed(1, 1)),
        Holiday("chiw", "Chiński Nowy Rok", "Chinese New Year", "cny", dates("2025-1-29", "2026-2-17", "2027-2-7", "2028-1-26", "2029-2-13", "2030-2-2", "2031-1-23", "2032-2-11", "2033-1-31", "2034-2-19", "2035-2-8", "2036-1-28", "2037-2-15", "2038-2-4", "2039-1-24", "2040-2-12")),
        Holiday("walentynki", "Walentynki", "Valentine's Day", "love", Rule.Fixed(2, 14)),
        Holiday("patryk", "Święto Patryka", "St. Patrick's Day", "irish", Rule.Fixed(3, 17)),
        Holiday("dzien-ziemi", "Dzień Ziemi", "Earth Day", "eco", Rule.Fixed(4, 22)),
        Holiday("praca", "Światowy Dzień Pracy", "Labour Day", "labour", Rule.Fixed(5, 1)),
        Holiday("konstytucja", "Dzień Konstytucji", "Constitution Day", "pl", Rule.Fixed(5, 3)),
        Holiday("ramadan", "Początek Ramadanu", "Start of Ramadan", "ramadan", dates("2025-3-1", "2026-2-18", "2027-2-8", "2028-1-28", "2029-1-16", "2030-1-5", "2030-12-26", "2031-12-16", "2032-12-4", "2033-11-23", "2034-11-12", "2035-11-1", "2036-10-21", "2037-10-10", "2038-9-30", "2039-9-19", "2040-9-8")),
        Holiday("halloween", "Halloween", "Halloween", "halloween", Rule.Fixed(10, 31)),
        Holiday("eid-al-fitr", "Eid al-Fitr", "Eid al-Fitr", "eid", dates("2025-3-30", "2026-3-20", "2027-3-9", "2028-2-26", "2029-2-14", "2030-2-4", "2031-1-24", "2032-1-14", "2033-1-3", "2033-12-23", "2034-12-12", "2035-12-1", "2036-11-19", "2037-11-9", "2038-10-29", "2039-10-19", "2040-10-7")),
        Holiday("diwali", "Diwali", "Diwali", "diwali", dates("2025-10-20", "2026-11-8", "2027-10-29", "2028-10-17", "2029-11-5", "2030-10-26", "2031-11-14", "2032-11-2", "2033-10-22", "2034-11-10", "2035-10-30", "2036-10-18", "2037-11-6", "2038-10-27", "2039-10-17", "2040-11-4")),
        Holiday("eid-al-adha", "Eid al-Adha", "Eid al-Adha", "eid", dates("2025-6-6", "2026-5-27", "2027-5-16", "2028-5-5", "2029-4-24", "2030-4-13", "2031-4-2", "2032-3-22", "2033-3-12", "2034-3-1", "2035-2-19", "2036-2-8", "2037-1-27", "2038-1-16", "2039-1-5", "2039-12-26", "2040-12-15")),
        Holiday("boze-narodzenie-wigilia", "Wigilia Bożego Narodzenia", "Christmas Eve", "christmas", Rule.Fixed(12, 24)),
        Holiday("boze-narodzenie", "Boże Narodzenie", "Christmas", "christmas", Rule.Fixed(12, 25)),
        Holiday("chanuka", "Chanuka", "Hanukkah", "chanuka", dates("2025-12-15", "2026-12-5", "2027-12-25", "2028-12-13", "2029-12-2", "2030-12-21", "2031-12-10", "2032-11-28", "2033-12-17", "2034-12-7", "2035-12-26", "2036-12-14", "2037-12-3", "2038-12-22", "2039-12-12", "2040-11-30")),
        Holiday("wielkanoc", "Wielkanoc", "Easter", "easter", Rule.FromEaster(0)),
        Holiday("wielki-piatek", "Wielki Piątek", "Good Friday", "easter", Rule.FromEaster(-2)),
        Holiday("wniebowstapienie", "Wniebowstąpienie", "Ascension Day", "easter", Rule.FromEaster(39)),
        Holiday("poniedzialek-wielkanoc", "Poniedziałek Wielkanocny", "Easter Monday", "easter", Rule.FromEaster(1)),
        Holiday("zeslanie-ducha", "Zesłanie Ducha Świętego", "Pentecost", "easter", Rule.FromEaster(49)),
        Holiday("boze-cialo", "Boże Ciało", "Corpus Christi", "easter", Rule.FromEaster(60)),
    )

    private fun isLeap(y: Int) = (y % 4 == 0 && y % 100 != 0) || y % 400 == 0

    private fun dayOfYear(year: Int, month: Int, day: Int): Int {
        val cum = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
        return cum[month - 1] + day + if (month > 2 && isLeap(year)) 1 else 0
    }

    /** Metoda ratańskiej (Meeus/Jones/Butcher) – pierwsza Wielkanocna w roku. */
    private fun easterDate(year: Int): Pair<Int, Int> {
        val a = year % 19
        val b = year / 100
        val c = year % 100
        val d = b / 4
        val e = b % 4
        val f = (b + 8) / 25
        val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4
        val k = c % 4
        val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31
        val day = ((h + l - 7 * m + 114) % 31) + 1
        return month to day
    }

    /** Zwraca święto, które w danym roku (miesiąc, dzień) miało miejsce, albo null. */
    fun holidayAt(year: Int, month: Int, day: Int): Holiday? {
        val easter = easterDate(year)
        val target = dayOfYear(year, month, day)
        return holidays.firstOrNull { h ->
            when (h.rule) {
                is Rule.Fixed -> dayOfYear(year, h.rule.month, h.rule.day) == target
                is Rule.FromEaster -> dayOfYear(year, easter.first, easter.second) + h.rule.offsetDays == target
                is Rule.Dates -> Triple(year, month, day) in h.rule.days
            }
        }
    }
}

/** Silnik motywów: dzień → (święto → inny motyw) albo (pora dnia → motyw dnia). */
object DayThemeEngine {
    private val dayThemes: Map<String, DayTheme> = mapOf(
        "day" to DayTheme("day", "Dzień", colors = DayTheme.DayColors(bg0 = 0xFF0B0E1D.toInt(), bg1 = 0xFF141830.toInt(), bg2 = 0xFF241A47.toInt(), card = 0xFF1B2140.toInt(), text = 0xFFF1F5FF.toInt(), muted = 0xFF9AA3C0.toInt(), accent = 0xFF7FB2FF.toInt())),
        "dusk" to DayTheme("dusk", "Zmierzch", colors = DayTheme.DayColors(bg0 = 0xFF170B26.toInt(), bg1 = 0xFF251437.toInt(), bg2 = 0xFF37204F.toInt(), card = 0xFF2A1A47.toInt(), text = 0xFFF6EDFF.toInt(), muted = 0xFFB79BD4.toInt(), accent = 0xFFFF9A5C.toInt())),
        "night" to DayTheme("night", "Noc", colors = DayTheme.DayColors(bg0 = 0xFF06070F.toInt(), bg1 = 0xFF0C0E20.toInt(), bg2 = 0xFF191233.toInt(), card = 0xFF141632.toInt(), text = 0xFFEFF1FF.toInt(), muted = 0xFF9AA3C0.toInt(), accent = 0xFF6E8BFF.toInt())),
        "dawn" to DayTheme("dawn", "Świt", colors = DayTheme.DayColors(bg0 = 0xFF170F2B.toInt(), bg1 = 0xFF281A42.toInt(), bg2 = 0xFF3B2354.toInt(), card = 0xFF2C1E4C.toInt(), text = 0xFFF5EDFF.toInt(), muted = 0xFFA08ED0.toInt(), accent = 0xFFB07FE8.toInt())),
    )

    fun today(): DayTheme {
        val c = Calendar.getInstance()
        return theme(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.HOUR_OF_DAY))
    }

    /**
     * Motyw wg wyboru uzytkownika: "auto" (swiezo: swieta, inaczej pora dnia),
     * "day" (zawsze dzienny), "night" (zawsze nocny).
     */
    fun forMode(mode: String): DayTheme = when (mode) {
        "day" -> dayTheme(12)
        "night" -> dayTheme(23)
        else -> today()
    }

    fun theme(year: Int, month: Int, day: Int, hour: Int = 12): DayTheme {
        val holiday = HolidayCalendar.holidayAt(year, month, day)
        return if (holiday != null) holidayTheme(holiday) else dayTheme(hour)
    }

    fun holidayTheme(h: HolidayCalendar.Holiday): DayTheme = DayTheme(
        id = h.themeId,
        label = h.namePl,
        isHoliday = true,
        holidayName = h.namePl,
        holidayNameEn = h.nameEn,
        colors = holidayColors(h.themeId),
        decoration = decorationFor(h.themeId),
    )

    private fun dayTheme(hour: Int): DayTheme {
        val id = when {
            hour >= 6 && hour < 18 -> "day"
            hour >= 18 -> "dusk"
            else -> "night"
        }
        val base = dayThemes.values.firstOrNull { it.id == id } ?: dayThemes.getValue("day")
        return base.copy(isHoliday = false, holidayName = null, holidayNameEn = null, decoration = DayDecoration.NONE)
    }

    private fun holidayColors(themeId: String): DayTheme.DayColors = when (themeId) {
        "ny" -> DayTheme.DayColors(bg0 = 0xFF0A1030.toInt(), bg1 = 0xFF141A4A.toInt(), bg2 = 0xFF1F2A5E.toInt(), card = 0xFF1A2050.toInt(), text = 0xFFF2EDFF.toInt(), muted = 0xFFB9AED8.toInt(), accent = 0xFFF5C542.toInt())
        "love" -> DayTheme.DayColors(bg0 = 0xFF2A0F1E.toInt(), bg1 = 0xFF451426.toInt(), bg2 = 0xFF5C1F38.toInt(), card = 0xFF471527.toInt(), text = 0xFFFFE9F0.toInt(), muted = 0xFFD89AB6.toInt(), accent = 0xFFFF5C8A.toInt())
        "irish" -> DayTheme.DayColors(bg0 = 0xFF0E1F14.toInt(), bg1 = 0xFF14301F.toInt(), bg2 = 0xFF1C4630.toInt(), card = 0xFF152E22.toInt(), text = 0xFFE4F7EC.toInt(), muted = 0xFF7FC49A.toInt(), accent = 0xFF54D98A.toInt())
        "eco" -> DayTheme.DayColors(bg0 = 0xFF0E1A12.toInt(), bg1 = 0xFF14291C.toInt(), bg2 = 0xFF1D3A26.toInt(), card = 0xFF17291D.toInt(), text = 0xFFE2F6E6.toInt(), muted = 0xFF9CC7A6.toInt(), accent = 0xFF6BCB77.toInt())
        "labour" -> DayTheme.DayColors(bg0 = 0xFF1A1408.toInt(), bg1 = 0xFF2C1F0E.toInt(), bg2 = 0xFF3F2C14.toInt(), card = 0xFF322012.toInt(), text = 0xFFFFF0DC.toInt(), muted = 0xFFD9BE92.toInt(), accent = 0xFFF2A93B.toInt())
        "pl" -> DayTheme.DayColors(bg0 = 0xFF10142A.toInt(), bg1 = 0xFF182048.toInt(), bg2 = 0xFF22305E.toInt(), card = 0xFF1B2450.toInt(), text = 0xFFE8EDFF.toInt(), muted = 0xFF9AA3C8.toInt(), accent = 0xFF6E8BFF.toInt())
        "halloween" -> DayTheme.DayColors(bg0 = 0xFF140A06.toInt(), bg1 = 0xFF221207.toInt(), bg2 = 0xFF341A08.toInt(), card = 0xFF2A1508.toInt(), text = 0xFFFFEFE6.toInt(), muted = 0xFFD8A87E.toInt(), accent = 0xFFFF7A3C.toInt())
        "christmas" -> DayTheme.DayColors(bg0 = 0xFF160A0A.toInt(), bg1 = 0xFF261212.toInt(), bg2 = 0xFF3A1A1A.toInt(), card = 0xFF301516.toInt(), text = 0xFFFFF1F0.toInt(), muted = 0xFFD8A5A0.toInt(), accent = 0xFFFF3B30.toInt())
        "eid" -> DayTheme.DayColors(bg0 = 0xFF07130E.toInt(), bg1 = 0xFF0C1F14.toInt(), bg2 = 0xFF123020.toInt(), card = 0xFF0F2418.toInt(), text = 0xFFE2F7EA.toInt(), muted = 0xFF9CCDB4.toInt(), accent = 0xFF35D07F.toInt())
        "diwali" -> DayTheme.DayColors(bg0 = 0xFF150B26.toInt(), bg1 = 0xFF221240.toInt(), bg2 = 0xFF30205C.toInt(), card = 0xFF271542.toInt(), text = 0xFFF5EDFF.toInt(), muted = 0xFFB79BD4.toInt(), accent = 0xFFF5C542.toInt())
        "cny" -> DayTheme.DayColors(bg0 = 0xFF160A08.toInt(), bg1 = 0xFF251210.toInt(), bg2 = 0xFF341A14.toInt(), card = 0xFF2A1410.toInt(), text = 0xFFFFEFE6.toInt(), muted = 0xFFD8A87E.toInt(), accent = 0xFFFF4D4D.toInt())
        "chanuka" -> DayTheme.DayColors(bg0 = 0xFF081226.toInt(), bg1 = 0xFF0D1A38.toInt(), bg2 = 0xFF142550.toInt(), card = 0xFF121E3E.toInt(), text = 0xFFE8EEFF.toInt(), muted = 0xA288BEF0.toInt(), accent = 0xFF6E9BFF.toInt())
        "ramadan" -> DayTheme.DayColors(bg0 = 0xFF071418.toInt(), bg1 = 0xFF0C2026.toInt(), bg2 = 0xFF122E38.toInt(), card = 0xFF0E242C.toInt(), text = 0xFFE0F4F8.toInt(), muted = 0xFF9CC8D0.toInt(), accent = 0xFF45C4D8.toInt())
        "easter" -> DayTheme.DayColors(bg0 = 0xFF0E1428.toInt(), bg1 = 0xFF16213F.toInt(), bg2 = 0xFF1F2C52.toInt(), card = 0xFF1A2542.toInt(), text = 0xFFE8EDFF.toInt(), muted = 0xA288BEF0.toInt(), accent = 0xFF54D8B0.toInt())
        else -> dayThemes.getValue("day").colors
    }

    private fun decorationFor(themeId: String): DayDecoration = when (themeId) {
        "ny", "eid", "diwali", "cny" -> DayDecoration.CONFETTI
        "love" -> DayDecoration.HEARTS
        "christmas" -> DayDecoration.SNOW
        "halloween", "chanuka" -> DayDecoration.STARS
        else -> DayDecoration.NONE
    }

    private val bgCache = HashMap<String, Bitmap>()

    /** Rysuje "fancy" tlo dnia: gradient + glowy + dekoracja. Cache po temat+rozmiar. */
    fun renderBackground(theme: DayTheme, sizePx: Int): Bitmap {
        val key = "${theme.id}:$sizePx"
        bgCache[key]?.let { return it }
        val c = theme.colors
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val round = 48f
        p.shader = LinearGradient(0f, 0f, sizePx.toFloat(), sizePx.toFloat(), c.bg0, c.bg1, TileMode.CLAMP)
        canvas.drawRoundRect(0f, 0f, sizePx.toFloat(), sizePx.toFloat(), round, round, p)
        val glow1 = RadialGradient(sizePx / 2f, sizePx / 6f, sizePx * 0.95f, c.accent, 0x00FFFFFF.toInt(), TileMode.CLAMP)
        val glow1p = Paint()
        glow1p.shader = glow1
        canvas.drawRoundRect(0f, 0f, sizePx.toFloat(), sizePx.toFloat(), round, round, glow1p)
        val glow2 = RadialGradient(sizePx * 0.9f, sizePx * 0.95f, sizePx * 0.8f, c.accent, 0x00FFFFFF.toInt(), TileMode.CLAMP)
        val glow2p = Paint()
        glow2p.shader = glow2
        canvas.drawRoundRect(0f, 0f, sizePx.toFloat(), sizePx * 0.6f, round, round, glow2p)

        val rnd = java.util.Random(key.hashCode().toLong())
        when (theme.decoration) {
            DayDecoration.SNOW -> {
                val flake = Paint().apply { color = 0xFFFFFFFF.toInt(); alpha = 0x59 }
                repeat(46) { i ->
                    val x = rnd.nextDouble().toFloat() * sizePx
                    val y = rnd.nextDouble().toFloat() * (sizePx * 0.7f)
                    val r = 1.5f + rnd.nextDouble().toFloat() * 2.5f
                    canvas.drawCircle(x, y, r, flake)
                }
            }
            DayDecoration.CONFETTI -> {
                val cols = intArrayOf(0xFFFF5C8A.toInt(), 0xFFF5C542.toInt(), 0xFF7FB2FF.toInt(), 0xFF54D98A.toInt(), 0xFFFF7A3C.toInt())
                repeat(36) { i ->
                    val x = rnd.nextDouble().toFloat() * sizePx
                    val y = rnd.nextDouble().toFloat() * sizePx
                    val w = 6f + rnd.nextDouble().toFloat() * 8f
                    val h = 3f + rnd.nextDouble().toFloat() * 3f
                    p.color = cols[i % cols.size]
                    canvas.save()
                    canvas.translate(x + w / 2f, y + h / 2f)
                    canvas.rotate(rnd.nextDouble().toFloat() * 90f)
                    canvas.drawRect(-w / 2f, -h / 2f, w / 2f, h / 2f, p)
                    canvas.restore()
                }
            }
            DayDecoration.HEARTS -> {
                val heart = Paint().apply { color = 0xFFFF5C8A.toInt() }
                repeat(18) { i ->
                    val x = 40f + rnd.nextDouble().toFloat() * (sizePx - 80f)
                    val y = 30f + rnd.nextDouble().toFloat() * (sizePx - 60f)
                    val s = 10f + rnd.nextDouble().toFloat() * 12f
                    canvas.save()
                    canvas.translate(x, y)
                    canvas.scale(1f, -1f)
                    canvas.drawCircle(0f, -s / 2f, s / 2f, heart)
                    canvas.drawCircle(-s / 2f, -s / 2f, s / 2f, heart)
                    canvas.drawCircle(s / 2f, -s / 2f, s / 2f, heart)
                    canvas.restore()
                }
            }
            DayDecoration.STARS -> {
                val star = Paint().apply { color = 0xFFFFF2C0.toInt() }
                repeat(40) { i ->
                    val x = rnd.nextDouble().toFloat() * sizePx
                    val y = rnd.nextDouble().toFloat() * (sizePx * 0.75f)
                    val r = 1.5f + rnd.nextDouble().toFloat() * 2.5f
                    canvas.drawCircle(x, y, r, star)
                    val cross = Paint().apply { color = star.color; alpha = 0xB3 }
                    canvas.drawCircle(x, y, r * 0.35f, cross)
                }
            }
            DayDecoration.NONE -> {}
        }

        bgCache[key] = bmp
        return bmp
    }
}
