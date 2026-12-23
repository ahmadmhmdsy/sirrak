package app.sirrak.core.runtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2.7.1 (docs/89 step 3, AC-4): every row of the exit table in Phase 3, finding 5, plus the
 * two-in-a-row rule and the version and reboot clears. A hold is only ever decided on evidence; a
 * healthy model is never blamed for a swipe, an update or a Kotlin crash.
 */
class CrashHoldRulesTest {

    private fun marker(phase: EngineCallPhase = EngineCallPhase.LOADING, version: String = "2.7.1") =
        EngineCallMarker(
            modelKey = "model-1",
            modelName = "Qwen 2.5 0.5B",
            phase = phase,
            pid = 4242,
            appVersion = version,
            startedAt = 1_000L,
        )

    private fun exit(reason: EngineExitReason, pid: Int = 4242) = EngineExit(pid, reason, 2_000L)

    private fun decide(
        reasons: List<EngineExitReason>? = emptyList(),
        marker: EngineCallMarker = marker(),
        version: String = "2.7.1",
        priorStrikes: Int = 0,
        rebooted: Boolean = false,
    ): HoldDecision = CrashHoldRules.decide(
        marker = marker,
        exits = reasons?.map { exit(it) },
        currentVersion = version,
        priorStrikes = priorStrikes,
        deviceRebooted = rebooted,
    )

    @Test
    fun `native crash in the same process while loading holds the model for UI-2`() {
        val decision = decide(listOf(EngineExitReason.NATIVE_CRASH))
        val hold = (decision as HoldDecision.Hold).hold
        assertEquals(EngineHoldCause.NATIVE_CRASH, hold.cause)
        assertEquals(EngineCallPhase.LOADING, hold.phase)
        assertEquals("model-1", hold.modelKey)
        assertEquals("Qwen 2.5 0.5B", hold.modelName)
    }

    @Test
    fun `native crash while answering holds the model for UI-3`() {
        val decision = decide(
            reasons = listOf(EngineExitReason.NATIVE_CRASH),
            marker = marker(phase = EngineCallPhase.ANSWERING),
        )
        val hold = (decision as HoldDecision.Hold).hold
        assertEquals(EngineHoldCause.NATIVE_CRASH, hold.cause)
        assertEquals(EngineCallPhase.ANSWERING, hold.phase)
    }

    @Test
    fun `killed for memory while loading does not reload by itself and names memory`() {
        val hold = (decide(listOf(EngineExitReason.LOW_MEMORY)) as HoldDecision.Hold).hold
        assertEquals(EngineHoldCause.LOW_MEMORY, hold.cause)
        assertEquals(EngineCallPhase.LOADING, hold.phase)
    }

    @Test
    fun `killed for memory while answering holds with the memory cause`() {
        val hold = (decide(
            reasons = listOf(EngineExitReason.LOW_MEMORY),
            marker = marker(phase = EngineCallPhase.ANSWERING),
        ) as HoldDecision.Hold).hold
        assertEquals(EngineHoldCause.LOW_MEMORY, hold.cause)
        assertEquals(EngineCallPhase.ANSWERING, hold.phase)
    }

    @Test
    fun `closed by the user clears the marker without blame`() {
        assertEquals(HoldDecision.Clear, decide(listOf(EngineExitReason.USER_CLOSED)))
    }

    @Test
    fun `an update clears the marker without blame`() {
        assertEquals(HoldDecision.Clear, decide(listOf(EngineExitReason.UPDATED)))
    }

    @Test
    fun `not responding clears the marker without blame`() {
        assertEquals(HoldDecision.Clear, decide(listOf(EngineExitReason.ANR)))
    }

    @Test
    fun `a Kotlin crash clears the marker without blame`() {
        assertEquals(HoldDecision.Clear, decide(listOf(EngineExitReason.KOTLIN_CRASH)))
    }

    @Test
    fun `an unrelated exit reason clears the marker without blame`() {
        assertEquals(HoldDecision.Clear, decide(listOf(EngineExitReason.OTHER)))
    }

    @Test
    fun `a reboot clears the marker without blame even when the history has nothing to read`() {
        assertEquals(HoldDecision.Clear, decide(reasons = null, rebooted = true))
    }

    @Test
    fun `Android 9 and 10 first closure is only a strike, not a hold`() {
        assertEquals(HoldDecision.Strike(1), decide(reasons = null))
        assertEquals(HoldDecision.Strike(1), decide(reasons = emptyList()))
    }

    @Test
    fun `two unexplained closures in a row hold the model as unexpected`() {
        val decision = decide(reasons = null, priorStrikes = 1)
        val hold = (decision as HoldDecision.Hold).hold
        assertEquals(EngineHoldCause.UNEXPLAINED, hold.cause)
        assertEquals(EngineCallPhase.LOADING, hold.phase)
    }

    @Test
    fun `an exit record of another process is not evidence about this one`() {
        val exits = listOf(EngineExit(9999, EngineExitReason.NATIVE_CRASH, 2_000L))
        val decision = CrashHoldRules.decide(marker(), exits, "2.7.1", priorStrikes = 0)
        assertEquals(HoldDecision.Strike(1), decision)
    }

    @Test
    fun `an exit record of the same process is the evidence used`() {
        val exits = listOf(
            EngineExit(9999, EngineExitReason.NATIVE_CRASH, 2_000L),
            EngineExit(4242, EngineExitReason.LOW_MEMORY, 2_100L),
        )
        val hold = (CrashHoldRules.decide(marker(), exits, "2.7.1", 0) as HoldDecision.Hold).hold
        assertEquals(EngineHoldCause.LOW_MEMORY, hold.cause)
    }

    @Test
    fun `a version change clears the marker without blame even after a native crash record`() {
        assertEquals(
            HoldDecision.Clear,
            decide(reasons = listOf(EngineExitReason.NATIVE_CRASH), version = "2.8.0"),
        )
    }

    @Test
    fun `no exit history at all is unknown, not evidence of a crash`() {
        assertNull(CrashHoldRules.matchingExit(marker(), null))
        assertEquals(HoldDecision.Strike(1), CrashHoldRules.decide(marker(), null, "2.7.1", 0))
        assertTrue(CrashHoldRules.STRIKES_TO_HOLD == 2)
    }
}
