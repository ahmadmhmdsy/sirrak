package app.sirrak.core.tools

/**
 * Arithmetic (tabular) Hijri calendar: the deterministic conversion behind the date tool. Umm
 * al-Qura month starts are not bundled, so the conversion is arithmetic and can differ by a day or
 * two from a Saudi sighting calendar; the button's card must say so. The supported range is bounded
 * so the app can promise a result without a data table, and the same input always produces the same
 * date (no clock is read here — the UI passes "today" in).
 */
object HijriCalendar {
    const val MIN_HIJRI_YEAR = 1340
    const val MAX_HIJRI_YEAR = 1500
    const val MIN_GREGORIAN_YEAR = 1921
    const val MAX_GREGORIAN_YEAR = 2077

    data class Date(val year: Int, val month: Int, val day: Int)

    /** 1 Muharram 1 AH, the civil epoch (16 July 622 Julian, 19 July 622 proleptic Gregorian). */
    private const val ISLAMIC_EPOCH_JDN = 1_948_440L

    fun hijriToGregorian(year: Int, month: Int, day: Int): Date =
        gregorianFromJdn(hijriToJdn(year, month, day))

    fun gregorianToHijri(year: Int, month: Int, day: Int): Date =
        hijriFromJdn(gregorianToJdn(year, month, day))

    private fun hijriToJdn(year: Int, month: Int, day: Int): Long {
        require(year in MIN_HIJRI_YEAR..MAX_HIJRI_YEAR) { "Hijri year out of range" }
        require(month in 1..12) { "month out of range" }
        require(day in 1..30) { "day out of range" }
        val monthOffset = (59 * (month - 1) + 1) / 2
        val yearDays = 354L * (year - 1) + (3 + 11 * year) / 30
        val jdn = ISLAMIC_EPOCH_JDN + day - 1 + monthOffset + yearDays
        // A day that does not exist (e.g. 30 in a 29-day month) must be rejected, not rounded.
        require(hijriFromJdn(jdn) == Date(year, month, day)) { "day does not exist in this month" }
        return jdn
    }

    private fun gregorianToJdn(year: Int, month: Int, day: Int): Long {
        require(year in MIN_GREGORIAN_YEAR..MAX_GREGORIAN_YEAR) { "Gregorian year out of range" }
        require(month in 1..12) { "month out of range" }
        require(day in 1..31) { "day out of range" }
        val a = (14 - month) / 12
        val y = year + 4800 - a
        val m = month + 12 * a - 3
        val jdn = day + (153L * m + 2) / 5 + 365L * y + y / 4 - y / 100 + y / 400 - 32_045
        require(gregorianFromJdn(jdn) == Date(year, month, day)) { "day does not exist in this month" }
        return jdn
    }

    private fun gregorianFromJdn(jdn: Long): Date {
        val a = jdn + 32_044
        val b = (4 * a + 3) / 146_097
        val c = a - (146_097 * b) / 4
        val d = (4 * c + 3) / 1_461
        val e = c - (1_461 * d) / 4
        val m = (5 * e + 2) / 153
        val day = (e - (153 * m + 2) / 5 + 1).toInt()
        val month = (m + 3 - 12 * (m / 10)).toInt()
        val year = (100 * b + d - 4800 + m / 10).toInt()
        return Date(year, month, day)
    }

    private fun hijriFromJdn(jdn: Long): Date {
        var year = ((jdn - ISLAMIC_EPOCH_JDN) * 30 / 10_631).toInt() + 1
        while (hijriYearStartJdn(year + 1) <= jdn) year++
        while (hijriYearStartJdn(year) > jdn) year--
        var month = 1
        while (month < 12 && monthStartJdn(year, month + 1) <= jdn) month++
        val day = (jdn - monthStartJdn(year, month)).toInt() + 1
        return Date(year, month, day)
    }

    private fun hijriYearStartJdn(year: Int): Long {
        val monthOffset = 0
        val yearDays = 354L * (year - 1) + (3 + 11 * year) / 30
        return ISLAMIC_EPOCH_JDN + monthOffset + yearDays
    }

    private fun monthStartJdn(year: Int, month: Int): Long {
        val monthOffset = (59 * (month - 1) + 1) / 2
        return hijriYearStartJdn(year) + monthOffset
    }

    /** Formats an ISO-like date with ASCII digits, so RTL copy does not reorder the parts. */
    fun format(date: Date): String = buildString {
        append(date.year.toString().padStart(4, '0'))
        append('-')
        append(date.month.toString().padStart(2, '0'))
        append('-')
        append(date.day.toString().padStart(2, '0'))
    }
}

/** The date button behind the 1.8 tool row. */
object DateTool : Tool {
    override val spec: ToolSpec = ToolSpec(
        id = Tools.DATE,
        name = "Date",
        description = "Hijri and Gregorian conversion (arithmetic tabular Hijri; may differ by a day from sighting calendars).",
    )

    override fun execute(request: ToolRequest): String {
        val conversion = request as? ToolRequest.DateConversion
            ?: throw IllegalArgumentException("date request expected")
        val date = parseDate(conversion.date)
        val converted = when (conversion.from) {
            CalendarKind.GREGORIAN -> HijriCalendar.gregorianToHijri(date.year, date.month, date.day)
            CalendarKind.HIJRI -> HijriCalendar.hijriToGregorian(date.year, date.month, date.day)
        }
        return HijriCalendar.format(converted)
    }

    private fun parseDate(raw: String): HijriCalendar.Date {
        val parts = TextNumbers.normalize(raw.trim()).split('-')
        require(parts.size == 3) { "date must be yyyy-mm-dd" }
        val year = parts[0].toIntOrNull() ?: throw IllegalArgumentException("bad year")
        val month = parts[1].toIntOrNull() ?: throw IllegalArgumentException("bad month")
        val day = parts[2].toIntOrNull() ?: throw IllegalArgumentException("bad day")
        return HijriCalendar.Date(year, month, day)
    }
}
