package app.sirrak.feature.privacy

import app.sirrak.core.design.SirrakFormat
import app.sirrak.core.privacy.AiReportReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The presentation rules of the privacy surfaces: the localised label each report reason maps to,
 * the byte-size format the on-device network log uses, and the ASCII-digit timestamp policy. The
 * screens themselves are Compose UI and are not JVM-testable without a UI test dependency.
 */
class PrivacyFormatTest {

    @Test
    fun `every report reason has its own label resource`() {
        val labels = AiReportReason.entries.associateWith { reasonLabelRes(it) }

        assertEquals(AiReportReason.entries.size, labels.values.toSet().size)
        assertEquals(R.string.privacy_report_reason_harmful, reasonLabelRes(AiReportReason.HARMFUL))
        assertEquals(R.string.privacy_report_reason_hate, reasonLabelRes(AiReportReason.HATE))
        assertEquals(R.string.privacy_report_reason_sexual, reasonLabelRes(AiReportReason.SEXUAL))
        assertEquals(R.string.privacy_report_reason_violence, reasonLabelRes(AiReportReason.VIOLENCE))
        assertEquals(R.string.privacy_report_reason_privacy, reasonLabelRes(AiReportReason.PRIVACY))
        assertEquals(R.string.privacy_report_reason_other, reasonLabelRes(AiReportReason.OTHER))
    }

    @Test
    fun `formatBytes stays blank for zero or negative sizes so no unit is invented`() {
        assertEquals("", formatBytes(0L))
        assertEquals("", formatBytes(-1L))
        assertEquals("", formatBytes(Long.MIN_VALUE))
    }

    @Test
    fun `formatBytes shows whole bytes below one kibibyte`() {
        assertEquals("1 B", formatBytes(1L))
        assertEquals("999 B", formatBytes(999L))
        assertEquals("1023 B", formatBytes(1023L))
    }

    @Test
    fun `formatBytes switches to kibibytes at 1024 and mebibytes at one mebibyte`() {
        assertEquals("1.0 KiB", formatBytes(1024L))
        assertEquals("1.5 KiB", formatBytes(1536L))
        assertEquals("976.6 KiB", formatBytes(1_000_000L))
        assertEquals("1.0 MiB", formatBytes(1024L * 1024L))
        assertEquals("1.5 MiB", formatBytes(1_572_864L))
        assertEquals("3072.0 MiB", formatBytes(3L * 1024L * 1024L * 1024L))
    }

    @Test
    fun `the timestamp is the shared short format and never carries Arabic-Indic digits`() {
        val epochMs = 1_700_000_000_000L
        val formatted = formatTimestamp(epochMs)

        assertTrue("a timestamp must not be blank", formatted.isNotBlank())
        assertTrue("a timestamp must contain digits", formatted.any { it.isDigit() })
        assertTrue(
            "digits must be ASCII even in an Arabic locale, got $formatted",
            formatted.none { it in '\u0660'..'\u0669' || it in '\u06F0'..'\u06F9' },
        )
        assertEquals(SirrakFormat.shortTimestamp(epochMs), formatted)
    }
}
