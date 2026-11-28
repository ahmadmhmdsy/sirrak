package app.sirrak.downloads

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * M3a 3.4: pins the speed/ETA arithmetic and copy shape. The English unit words stand in for the
 * resources; what this test owns is when a number may appear at all and how it rounds.
 */
class DownloadEtaTest {

    private val units = DownloadEta.Units(
        megabytePerSecond = "MB/s",
        kilobytePerSecond = "kB/s",
        bytePerSecond = "B/s",
        seconds = "~%1\$s s",
        minutes = "~%1\$s min",
    )

    @Test
    fun `no measured speed means no speed and no line`() {
        assertNull(DownloadEta.speed(0L))
        assertNull(DownloadEta.speed(-5L))
        assertNull(DownloadEta.line(0L, 1_000_000L, 0L, units))
    }

    @Test
    fun `an unknown total means no line instead of a guessed eta`() {
        assertNull(DownloadEta.eta(0L, 0L, 2_000_000L))
        assertNull(DownloadEta.line(500L, 0L, 2_000_000L, units))
    }

    @Test
    fun `a slow speed prints whole kilobytes`() {
        assertEquals(
            DownloadEta.Speed("512", DownloadEta.SpeedUnit.KILOBYTES),
            DownloadEta.speed(512_400L),
        )
        // 2 MB left at 512 kB/s: 3.9 s, so the row says four.
        assertEquals("512 kB/s · ~4 s", DownloadEta.line(0L, 2_000_000L, 512_000L, units))
    }

    @Test
    fun `a fast speed keeps one decimal`() {
        assertEquals("2.4", DownloadEta.speed(2_440_000L)?.value)
        // 10 MB left at ~2.4 MB/s is 4.09 s: round up, never promise an early finish.
        assertEquals("2.4 MB/s · ~5 s", DownloadEta.line(0L, 10_000_000L, 2_440_000L, units))
    }

    @Test
    fun `a crawl prints bytes per second`() {
        assertEquals(
            DownloadEta.Speed("320", DownloadEta.SpeedUnit.BYTES),
            DownloadEta.speed(320L),
        )
    }

    @Test
    fun `the eta rounds up and switches to minutes only at a whole minute`() {
        assertEquals(4L, DownloadEta.secondsRemaining(0L, 1_000L, 300L)!!)
        // Exactly 900 bytes left at 300 B/s is three seconds, not four.
        assertEquals(3L, DownloadEta.secondsRemaining(100L, 1_000L, 300L)!!)
        assertEquals(
            DownloadEta.Duration(45L, DownloadEta.DurationUnit.SECONDS),
            DownloadEta.eta(0L, 45_000L, 1_000L),
        )
        assertEquals(
            DownloadEta.Duration(1L, DownloadEta.DurationUnit.MINUTES),
            DownloadEta.eta(0L, 60_000L, 1_000L),
        )
        assertEquals(
            DownloadEta.Duration(2L, DownloadEta.DurationUnit.MINUTES),
            DownloadEta.eta(0L, 61_000L, 1_000L),
        )
    }

    @Test
    fun `a finished transfer has no eta to show`() {
        assertNull(DownloadEta.secondsRemaining(1_000L, 1_000L, 100L))
        assertNull(DownloadEta.eta(1_100L, 1_000L, 100L))
        assertNull(DownloadEta.duration(0L))
        assertNull(DownloadEta.duration(null))
    }

    @Test
    fun `the full line says minutes when the eta is long`() {
        // 180 MB left at exactly 1 MB/s is three minutes.
        assertEquals("1.0 MB/s · ~3 min", DownloadEta.line(0L, 180_000_000L, 1_000_000L, units))
    }

    @Test
    fun `arabic locale keeps latin digits and its own decimal mark`() {
        val arabic = DownloadEta.speed(2_440_000L, Locale.forLanguageTag("ar"))
        assertTrue(arabic != null)
        val value = arabic?.value.orEmpty()
        assertTrue(value.none { it in '\u0660'..'\u0669' || it in '\u06F0'..'\u06F9' })
        assertTrue(value.contains('4'))
    }

    @Test
    fun `the percent truncates and keeps ascii digits under arabic`() {
        assertEquals("0%", DownloadEta.percent(0f))
        // The shared truncation rule: a running transfer never reads 100% before it is done.
        assertEquals("99%", DownloadEta.percent(0.999f))
        assertEquals("100%", DownloadEta.percent(1f))
        assertEquals("45%", DownloadEta.percent(0.45f))
        assertEquals("45%", DownloadEta.percent(0.45f, Locale.forLanguageTag("ar")))
    }
}
