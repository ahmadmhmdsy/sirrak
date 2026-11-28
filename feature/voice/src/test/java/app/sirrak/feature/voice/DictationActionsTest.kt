package app.sirrak.feature.voice

import app.sirrak.core.speech.SpeechReasons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The strips' pure decisions: which failure is a settings dead end, and how a recorder reading maps
 * to the decorative meter. Both are JVM-only on purpose; the composables just render the answers.
 */
class DictationActionsTest {

    @Test
    fun `only a microphone permission failure offers the settings route`() {
        assertTrue(wantsSettingsAction(SpeechReasons.NO_PERMISSION))
        assertFalse(wantsSettingsAction(SpeechReasons.TRANSCRIPTION_FAILED))
        assertFalse(wantsSettingsAction(SpeechReasons.NO_MODEL))
        assertFalse(wantsSettingsAction(null))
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
