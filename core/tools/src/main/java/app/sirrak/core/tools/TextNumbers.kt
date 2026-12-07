package app.sirrak.core.tools

import java.math.BigDecimal

/**
 * Text normalisation shared by the deterministic tools. Sirrak is Arabic-first, so Arabic-Indic
 * digits, the Arabic decimal separator and the multiplication/division signs are normalised before
 * parsing; no locale state is read, so the app and the tests agree on every device.
 */
object TextNumbers {
    private const val MAX_INPUT_LENGTH = 120
    private const val MAX_DIGITS = 18

    /** Normalises digit shapes and arithmetic symbols; separators are left for the caller to interpret. */
    fun normalize(raw: String): String {
        require(raw.length <= MAX_INPUT_LENGTH) { "input is too long" }
        val out = StringBuilder(raw.length)
        for (ch in raw) {
            out.append(
                when (ch) {
                    in '\u0660'..'\u0669' -> '0' + (ch - '\u0660')
                    in '\u06F0'..'\u06F9' -> '0' + (ch - '\u06F0')
                    '\u066B' -> '.' // Arabic decimal separator
                    '\u00D7', '\u066D' -> '*'
                    '\u00F7' -> '/'
                    '\u2212', '\u2013', '\u2014' -> '-'
                    else -> ch
                },
            )
        }
        return out.toString()
    }

    /**
     * Converts a user-typed quantity to a decimal. A lone comma is read as the decimal separator
     * (Arabic keyboard habit); thousands separators are dropped, and anything else is rejected so a
     * malformed value becomes INVALID_ARGUMENTS instead of a silently wrong number.
     */
    fun parseDecimal(raw: String): BigDecimal {
        val normalized = normalize(raw.trim())
        val dots = normalized.count { it == '.' }
        val commas = normalized.count { it == ',' }
        val cleaned = when {
            dots > 1 -> throw IllegalArgumentException("more than one decimal separator")
            dots == 1 -> normalized.replace(",", "")
            commas > 1 -> normalized.replace(",", "")
            commas == 1 -> normalized.replace(',', '.')
            else -> normalized
        }
        require(cleaned.isNotEmpty()) { "empty number" }
        require(cleaned.count { it.isDigit() } in 1..MAX_DIGITS) { "unreasonable number" }
        return cleaned.toBigDecimalOrNull() ?: throw IllegalArgumentException("not a number")
    }

    /** Plain decimal text with trailing zeros removed and no exponent, so recompute compares bytes. */
    fun format(value: BigDecimal): String {
        val stripped = value.stripTrailingZeros()
        return if (stripped.compareTo(BigDecimal.ZERO) == 0) "0" else stripped.toPlainString()
    }
}
