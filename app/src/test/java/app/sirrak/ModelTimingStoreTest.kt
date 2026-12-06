package app.sirrak

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * docs/58 W2 acceptance: the card shows a single number only when three runs agree within 15%;
 * otherwise it shows the range, and a measurement from another device or older than 90 days is
 * STALE instead of current. These are pure rules, no Android context.
 */
class ModelTimingStoreTest {

    private val now = 1_800_000_000_000L
    private val device = "emulator · Google sdk_gphone64_x86_64 · API 36"

    private fun timing(runs: List<TimingRun>, deviceLabel: String = device): StoredModelTiming =
        StoredModelTiming(
            fileName = "qwen.gguf",
            deviceLabel = deviceLabel,
            engineLabel = "llama.cpp",
            contextTokens = 4096,
            runs = runs,
        )

    private fun run(ttftMs: Long, tps: Double, at: Long = now - 1_000L): TimingRun =
        TimingRun(ttftMs, tps, generatedTokens = 24, measuredAtEpochMs = at)

    @Test
    fun `no record is the NONE state, never a zero measurement`() {
        val summary = ModelTimingMath.summarize(null, now, device)
        assertEquals(TimingState.NONE, summary.state)
        assertNull(summary.tokensPerSecond)
        assertNull(summary.tokensPerSecondRange)
        assertNull(summary.ttftMs)
        assertEquals(0, summary.runCount)
    }

    @Test
    fun `three runs inside the spread publish one median number`() {
        val summary = ModelTimingMath.summarize(
            timing(listOf(run(900, 9.2), run(940, 9.0), run(880, 8.95))),
            now,
            device,
        )
        assertEquals(TimingState.MEASURED, summary.state)
        assertEquals(9.0, summary.tokensPerSecond!!, 0.0001)
        assertNull(summary.tokensPerSecondRange)
        assertEquals(900L, summary.ttftMs)
        assertEquals(3, summary.runCount)
    }

    @Test
    fun `a spread above fifteen percent publishes the range, not an average`() {
        val summary = ModelTimingMath.summarize(
            timing(listOf(run(900, 8.0), run(900, 10.0), run(900, 9.0))),
            now,
            device,
        )
        assertEquals(TimingState.MEASURED, summary.state)
        assertNull(summary.tokensPerSecond)
        assertEquals(8.0, summary.tokensPerSecondRange!!.start, 0.0001)
        assertEquals(10.0, summary.tokensPerSecondRange!!.endInclusive, 0.0001)
    }

    @Test
    fun `a record older than ninety days is stale`() {
        val old = now - ModelTimingMath.STALE_AFTER_MS - 1L
        val summary = ModelTimingMath.summarize(
            timing(listOf(run(900, 9.0, at = old))),
            now,
            device,
        )
        assertEquals(TimingState.STALE, summary.state)
        // The stale number is still shown so the user sees why the card asks for a new measurement.
        assertEquals(9.0, summary.tokensPerSecond!!, 0.0001)
    }

    @Test
    fun `a record from another device is stale even when it is new`() {
        val summary = ModelTimingMath.summarize(
            timing(listOf(run(900, 9.0)), deviceLabel = "device · Samsung SM-A546B · API 34"),
            now,
            device,
        )
        assertEquals(TimingState.STALE, summary.state)
        assertEquals("device · Samsung SM-A546B · API 34", summary.deviceLabel)
    }

    @Test
    fun `timing formatting uses latin digits and one decimal`() {
        assertEquals("9.0", ModelTimingFormat.tokensPerSecond(9.04))
        assertEquals("8.0–10.0", ModelTimingFormat.range(8.0..10.0))
        assertEquals("0.9", ModelTimingFormat.ttft(940))
        assertNull(ModelTimingFormat.ttft(null))
        assertNull(ModelTimingFormat.date(null))
        assertEquals("2027-01-15", ModelTimingFormat.date(1_800_000_000_000L))
    }
}
