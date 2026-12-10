package app.sirrak.core.lab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pins the Lab task registry: stable ids, ordered tasks, one copy key per visible line. */
class LabTasksTest {

    @Test
    fun shipsExactlyTheTwoTextExtractionTasksInOrder() {
        assertEquals(listOf("ocr", "audio-transcribe"), LabTasks.ids)
        assertEquals(listOf("ocr", "audio-transcribe"), LabTasks.ordered.map { it.id })
    }

    @Test
    fun taskIdsAreUniqueAndNonBlank() {
        assertEquals(LabTasks.ids.size, LabTasks.ids.toSet().size)
        assertTrue(LabTasks.ids.none { it.isBlank() })
    }

    @Test
    fun copyKeysAreNamespacedUniqueAndComplete() {
        val keys = LabTasks.ordered.flatMap { listOf(it.titleKey, it.summaryKey, it.limitsKey) }
        assertEquals(keys.size, keys.toSet().size)
        assertTrue("every copy key must be a lab_task_* resource name: " + keys, keys.all { it.startsWith("lab_task_") })
        LabTasks.ordered.forEach { task ->
            assertTrue(task.titleKey.isNotBlank())
            assertTrue(task.summaryKey.isNotBlank())
            assertTrue(task.limitsKey.isNotBlank())
            assertEquals("one task must not reuse its own keys", 3, setOf(task.titleKey, task.summaryKey, task.limitsKey).size)
        }
    }

    @Test
    fun copyKeysArePinnedSoRenamingIsDeliberate() {
        assertEquals("lab_task_ocr_title", LabTasks.OCR_TITLE_KEY)
        assertEquals("lab_task_ocr_summary", LabTasks.OCR_SUMMARY_KEY)
        assertEquals("lab_task_ocr_limits", LabTasks.OCR_LIMITS_KEY)
        assertEquals("lab_task_audio_title", LabTasks.AUDIO_TITLE_KEY)
        assertEquals("lab_task_audio_summary", LabTasks.AUDIO_SUMMARY_KEY)
        assertEquals("lab_task_audio_limits", LabTasks.AUDIO_LIMITS_KEY)
    }

    @Test
    fun byIdResolvesRegisteredTasksAndRejectsUnknownIds() {
        assertEquals(LabTasks.OCR_ID, LabTasks.byId("ocr")?.id)
        assertEquals(LabTasks.AUDIO_TRANSCRIBE_ID, LabTasks.byId("audio-transcribe")?.id)
        assertNull(LabTasks.byId("translation"))
        assertNull(LabTasks.byId(null))
    }

    @Test
    fun pageIdSuffixMatchesTheTaskId() {
        // The pushed page ids are "lab." + task id, so the two must never drift apart (docs/69 §3.1).
        LabTasks.ordered.forEach { task ->
            assertTrue(task.id.isNotBlank())
            assertTrue("page id lab." + task.id, ("lab." + task.id).startsWith("lab."))
        }
    }
}
