package app.sirrak.feature.chat

import app.sirrak.core.runtime.AttemptStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * docs/59 A-2: the comparison line prints the engine's numbers at the engine's resolution. A part
 * the engine did not report stays null, so the UI never prints a made-up zero.
 */
class AttemptStatsFormatTest {

    @Test
    fun `measured speed and prefill print one decimal`() {
        val stats = AttemptStats(tokensPerSecond = 5.04, prefillMs = 1_240.0)

        assertEquals("5.0", AttemptStatsFormat.speed(stats))
        assertEquals("1.2", AttemptStatsFormat.prefillSeconds(stats))
    }

    @Test
    fun `a missing measurement is null, never zero`() {
        val nothing = AttemptStats()
        assertNull(AttemptStatsFormat.speed(nothing))
        assertNull(AttemptStatsFormat.prefillSeconds(nothing))

        val noPrefill = AttemptStats(generatedTokens = 5, tokensPerSecond = 5.0)
        assertEquals("5.0", AttemptStatsFormat.speed(noPrefill))
        assertNull(AttemptStatsFormat.prefillSeconds(noPrefill))
    }

    @Test
    fun `a fast attempt still prints a decimal rather than an empty string`() {
        assertEquals("0.4", AttemptStatsFormat.oneDecimal(0.44))
    }
}
