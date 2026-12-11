package app.sirrak.core.lab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/** The audio seam's stable ids and limits are part of the copy contract, so they are pinned here. */
class LabAudioTest {

    @Test
    fun failureIdsAreStableAndPrefixed() {
        val expected = listOf(
            "lab-audio-unsupported",
            "lab-audio-too-long",
            "lab-audio-too-large",
            "lab-audio-decode-failed",
            "lab-audio-no-speech",
            "lab-audio-failed",
            "lab-audio-cancelled",
        )
        assertEquals(expected, LabAudioFailure.entries.map { it.id })
        assertEquals(expected.size, expected.toSet().size)
        LabAudioFailure.entries.forEach { failure ->
            assertEquals("lab-audio-" + failure.name.lowercase().replace('_', '-'), failure.id)
        }
    }

    @Test
    fun theShippedLimitsAreTheCardCopy() {
        assertEquals(100L * 1024L * 1024L, LabAudioLimits.MAX_BYTES)
        assertEquals(10L * 60L * 1000L, LabAudioLimits.MAX_DURATION_MS)
    }

    @Test
    fun bothTasksAreRegistered() {
        assertEquals("ocr", LabTasks.OCR_ID)
        assertEquals("audio-transcribe", LabTasks.AUDIO_TRANSCRIBE_ID)
        assertNotNull(LabTasks.byId(LabTasks.OCR_ID))
        assertNotNull(LabTasks.byId(LabTasks.AUDIO_TRANSCRIBE_ID))
    }
}
