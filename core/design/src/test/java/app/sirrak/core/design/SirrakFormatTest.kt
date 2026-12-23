package app.sirrak.core.design

import java.text.DateFormat
import java.util.Date
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * C5-O1 (docs/45 §2.5): SirrakFormat always emits ASCII digits, whatever the locale. The Arabic
 * cases use ar-IQ because that is the locale the app ships into; the policy test is the absence of
 * Arabic-Indic (U+0660..U+0669) and extended Arabic-Indic (U+06F0..U+06F9) digits in the output.
 */
class SirrakFormatTest {

    private val arabic = Locale.forLanguageTag("ar-IQ")
    private val epoch = 1_700_000_000_000L // 14 Nov 2023; any timezone still that month.

    private fun assertLatinDigits(text: String) {
        assertTrue("expected at least one digit: " + text, text.any { it.isDigit() })
        val arabicIndic = text.filter { it in '\u0660'..'\u0669' || it in '\u06F0'..'\u06F9' }
        assertEquals("Arabic-Indic digits leaked into " + text, "", arabicIndic)
        assertTrue(
            "every digit must be ASCII: " + text,
            text.filter { it.isDigit() }.all { it.code < 128 },
        )
    }

    @Test
    fun `latinDigits maps both Arabic-Indic blocks and leaves other scripts alone`() {
        val arabicIndic = "٠١٢٣٤٥٦٧٨٩"
        val extended = "۰۱۲۳۴۵۶۷۸۹"

        assertEquals("0123456789", SirrakFormat.latinDigits(arabicIndic))
        assertEquals("0123456789", SirrakFormat.latinDigits(extended))
        assertEquals(
            "0123456789 0123456789 2026 عربي ABC",
            SirrakFormat.latinDigits(arabicIndic + " " + extended + " 2026 عربي ABC"),
        )
    }

    @Test
    fun `latinDigits is idempotent on ASCII text`() {
        assertEquals("42.5% 1,234 B", SirrakFormat.latinDigits("42.5% 1,234 B"))
        assertEquals("42", SirrakFormat.latinDigits(SirrakFormat.latinDigits("٤٢")))
    }

    @Test
    fun `counts keep locale grouping with Latin digits`() {
        assertEquals("1,234", SirrakFormat.count(1234, Locale.US))
        assertEquals("0", SirrakFormat.count(0, Locale.US))
        // Grouping marks stay the locale's own; the digits do not.
        val arabicCount = SirrakFormat.count(1234, arabic)
        assertLatinDigits(arabicCount)
        assertEquals(
            "the value must not change, only the digit script: " + arabicCount,
            "1234",
            arabicCount.filter { it.isDigit() },
        )
    }

    @Test
    fun `percent uses ASCII digits and an ASCII percent sign`() {
        assertEquals("42%", SirrakFormat.percent(0.42f, 0, Locale.US))
        assertEquals("42.5%", SirrakFormat.percent(0.425f, 1, Locale.US))
        val arabicText = SirrakFormat.percent(0.425f, 1, arabic)
        assertLatinDigits(arabicText)
        assertTrue("percent sign must be ASCII: " + arabicText, arabicText.endsWith("%"))
        assertEquals("425", arabicText.filter { it.isDigit() })
    }

    @Test
    fun `bytes keep the existing file-row style and units`() {
        assertEquals("512 B", SirrakFormat.bytes(512, Locale.US))
        assertEquals("2 kB", SirrakFormat.bytes(2_048, Locale.US))
        assertEquals("5 MB", SirrakFormat.bytes(5_000_000, Locale.US))
        assertEquals("1.3 GB", SirrakFormat.bytes(1_250_000_000, Locale.US))
        assertEquals("999 B", SirrakFormat.bytes(999, Locale.US))

        val arabicText = SirrakFormat.bytes(1_250_000_000, arabic)
        assertLatinDigits(arabicText)
        assertTrue("unit stays Latin: " + arabicText, arabicText.endsWith(" GB"))
        // 1.25 GB rounds half-up to 1.3, exactly like the old "%.1f" call site.
        assertEquals("13", arabicText.filter { it.isDigit() })
    }

    @Test
    fun `megabytes uses fixed decimals with Latin digits and no unit suffix`() {
        // P2-07 / F-5: the Lab's OCR engine copy says "ميغابايت"/"MB" itself, so this returns the
        // number only — 7.5 for a 7.5 MB package, 7.0 when the decimals are fixed at one.
        assertEquals("7.5", SirrakFormat.megabytes(7_500_000L, locale = Locale.US))
        assertEquals("7.0", SirrakFormat.megabytes(7_000_000L, locale = Locale.US))
        assertEquals("12", SirrakFormat.megabytes(12_400_000L, decimals = 0, locale = Locale.US))
        assertEquals("0.0", SirrakFormat.megabytes(0L, locale = Locale.US))

        val arabicText = SirrakFormat.megabytes(7_500_000L, locale = arabic)
        assertLatinDigits(arabicText)
        assertEquals("75", arabicText.filter { it.isDigit() })
        assertTrue("the copy carries the unit, not this formatter: " + arabicText, arabicText.none { it.isLetter() })
    }

    @Test
    fun `short timestamps keep the localised pattern with Latin digits`() {
        val us = SirrakFormat.shortTimestamp(epoch, Locale.US)
        assertEquals(
            DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, Locale.US)
                .format(Date(epoch)),
            us,
        )
        assertLatinDigits(us)

        val arabicText = SirrakFormat.shortTimestamp(epoch, arabic)
        assertLatinDigits(arabicText)
        assertTrue("year must be readable: " + arabicText, arabicText.contains("2023"))
        assertNotEquals("the timestamp must stay localised, not hardcoded English", us, arabicText)
    }

    @Test
    fun `medium dates keep the localised wording with Latin digits`() {
        assertEquals(
            DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.US).format(Date(epoch)),
            SirrakFormat.mediumDate(epoch, Locale.US),
        )

        val arabicText = SirrakFormat.mediumDate(epoch, arabic)
        assertLatinDigits(arabicText)
        assertTrue("year must be readable: " + arabicText, arabicText.contains("2023"))
        assertNotEquals(
            "the date must stay localised, not hardcoded English",
            SirrakFormat.mediumDate(epoch, Locale.US),
            arabicText,
        )
    }
}
