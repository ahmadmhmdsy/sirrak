package app.sirrak.feature.voice

import app.sirrak.core.speech.SpeechReasons
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The strips' pure decisions: which failure carries which repair route, and how a recorder reading
 * maps to the decorative meter. Both are JVM-only on purpose; the composables just render answers.
 */
class DictationActionsTest {

    @Test
    fun `a denied microphone routes to the system app settings`() {
        assertEquals(FailureRoute.APP_SETTINGS, failureRoute(SpeechReasons.NO_PERMISSION))
    }

    @Test
    fun `a failed engine load routes to the voice settings where it can be retried`() {
        assertEquals(FailureRoute.VOICE_SETTINGS, failureRoute(SpeechReasons.ENGINE_LOAD_FAILED))
    }

    @Test
    fun `a stopped dictation engine offers retry rather than settings`() {
        // 2.10 step 13 (X4/AC-12): process loss is repaired by recording again after reconnect.
        assertEquals(FailureRoute.RETRY, failureRoute(SpeechReasons.PROCESS_LOST))
    }

    @Test
    fun `every failure the user cannot repair has no route`() {
        assertEquals(FailureRoute.NONE, failureRoute(SpeechReasons.TRANSCRIPTION_FAILED))
        assertEquals(FailureRoute.NONE, failureRoute(SpeechReasons.NO_MODEL))
        assertEquals(FailureRoute.NONE, failureRoute(SpeechReasons.NO_SPEECH))
        assertEquals(FailureRoute.NONE, failureRoute(null))
    }

    @Test
    fun `the meter fraction stays inside the drawable range`() {
        assertEquals(0f, meterFraction(0f), 0f)
        assertEquals(0.5f, meterFraction(0.5f), 0f)
        assertEquals(1f, meterFraction(1f), 0f)
        assertEquals(0f, meterFraction(-0.2f), 0f)
        assertEquals(1f, meterFraction(1.7f), 0f)
    }

    @Test
    fun `a non-finite meter reading draws nothing`() {
        assertEquals(0f, meterFraction(Float.NaN), 0f)
        assertEquals(0f, meterFraction(Float.POSITIVE_INFINITY), 0f)
        assertEquals(0f, meterFraction(Float.NEGATIVE_INFINITY), 0f)
    }
}
