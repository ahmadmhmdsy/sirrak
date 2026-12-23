package app.sirrak.core.design

import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date
import java.util.Locale
import java.math.RoundingMode

/**
 * C5-O1 (docs/45 §2.5): the one place user-facing numbers become text.
 *
 * **Policy.** Digits are always ASCII 0-9. Android's own formatters follow the locale, and in an
 * Arabic locale they write Arabic-Indic digits ("٥٠ م.ب", "١٫٣"); the app's copy policy is Latin
 * digits everywhere, so every number that reaches a screen goes through this object. Everything
 * else about a number stays locale-aware: grouping and decimal marks keep the locale's own
 * separators, units stay the app's existing Latin abbreviations, and dates keep the platform's
 * localised pattern and month names — only the digits are mapped.
 *
 * Pure `java.text`/`java.util` formatting, no Android Context, so `:core:design` JVM tests pin
 * the policy (SirrakFormatTest).
 */
object SirrakFormat {

    /**
     * Maps Arabic-Indic (U+0660..U+0669) and extended Arabic-Indic (U+06F0..U+06F9) digits to ASCII
     * 0-9 and leaves every other character untouched. Idempotent: ASCII text comes back unchanged.
     */
    fun latinDigits(text: String): String {
        if (text.none { it in '\u0660'..'\u0669' || it in '\u06F0'..'\u06F9' }) return text
        val out = StringBuilder(text.length)
        for (character in text) {
            val mapped = when (character) {
                in '\u0660'..'\u0669' -> '0' + (character.code - 0x0660)
                in '\u06F0'..'\u06F9' -> '0' + (character.code - 0x06F0)
                else -> character
            }
            out.append(mapped)
        }
        return out.toString()
    }

    /**
     * A count (tokens, rows, files) with the locale's grouping marks and ASCII digits:
     * `count(1234, Locale.US)` is "1,234" and under Arabic it is "1٬234".
     */
    fun count(value: Long, locale: Locale = Locale.getDefault()): String =
        latinDigits(NumberFormat.getIntegerInstance(locale).format(value))

    /**
     * A percentage from a 0..1 fraction, without grouping and with exactly [decimals] fraction
     * digits. The percent sign is the ASCII "%", never the Arabic "٪".
     */
    fun percent(fraction: Float, decimals: Int = 0, locale: Locale = Locale.getDefault()): String {
        val format = NumberFormat.getNumberInstance(locale)
        format.isGroupingUsed = false
        format.minimumFractionDigits = decimals
        format.maximumFractionDigits = decimals
        return latinDigits(format.format(fraction.toDouble() * 100.0)) + "%"
    }

    /**
     * A byte size in the app's existing file-row style: "512 B", "2 kB", "5 MB", "1.3 GB" (one
     * decimal only where it says something; never invented precision). Units stay Latin; the
     * number keeps the locale's decimal mark with ASCII digits.
     */
    fun bytes(value: Long, locale: Locale = Locale.getDefault()): String = when {
        value >= 1_000_000_000L -> scaled(value / 1_000_000_000.0, 1, locale) + " GB"
        value >= 1_000_000L -> scaled(value / 1_000_000.0, 0, locale) + " MB"
        value >= 1_000L -> scaled(value / 1_000.0, 0, locale) + " kB"
        else -> count(value, locale) + " B"
    }

    /**
     * A size in decimal megabytes with fixed fraction digits, for copy that already says "ميغابايت"
     * / "MB" (the Lab's OCR engine package is 7.5 MB). The number keeps the locale's decimal mark
     * with ASCII digits, matching [bytes].
     */
    fun megabytes(value: Long, decimals: Int = 1, locale: Locale = Locale.getDefault()): String =
        scaled(value / 1_000_000.0, decimals, locale)

    /**
     * A short date+time for ledgers (the privacy audit rows): the platform's SHORT date and SHORT
     * time in [locale], with ASCII digits. Localised month names and field order are kept.
     */
    fun shortTimestamp(epochMs: Long, locale: Locale = Locale.getDefault()): String =
        latinDigits(
            DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, locale)
                .format(Date(epochMs)),
        )

    /**
     * A medium date for chat history rows (the platform's MEDIUM style in [locale]), ASCII digits,
     * localised wording kept.
     */
    fun mediumDate(epochMs: Long, locale: Locale = Locale.getDefault()): String =
        latinDigits(DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(Date(epochMs)))

    private fun scaled(value: Double, decimals: Int, locale: Locale): String {
        val format = NumberFormat.getNumberInstance(locale)
        format.isGroupingUsed = false
        format.minimumFractionDigits = decimals
        format.maximumFractionDigits = decimals
        // Formatter-style "%.1f" rounding is half-up; keep the existing displayed values bit for bit.
        format.roundingMode = RoundingMode.HALF_UP
        return latinDigits(format.format(value))
    }
}
