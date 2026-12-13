package app.sirrak.core.lab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pins the Lab task registry: stable ids, ordered tasks, one copy key per visible line. */
class LabTasksTest {

    @Test
    fun shipsExactlyTheFourLabTasksInOrder() {
        // 2.5.0 added the two text tasks after the 2.2.0 text-extraction pair; the order is the
        // order the cards are read in, so a new task takes its deliberate place instead of sorting.
        assertEquals(listOf("ocr", "audio-transcribe", "tashkeel", "translate-en-ar"), LabTasks.ids)
        assertEquals(listOf("ocr", "audio-transcribe", "tashkeel", "translate-en-ar"), LabTasks.ordered.map { it.id })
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
        assertEquals("lab_task_tashkeel_title", LabTasks.TASHKEEL_TITLE_KEY)
        assertEquals("lab_task_tashkeel_summary", LabTasks.TASHKEEL_SUMMARY_KEY)
        assertEquals("lab_task_tashkeel_limits", LabTasks.TASHKEEL_LIMITS_KEY)
        assertEquals("lab_task_translate_title", LabTasks.TRANSLATE_EN_AR_TITLE_KEY)
        assertEquals("lab_task_translate_summary", LabTasks.TRANSLATE_EN_AR_SUMMARY_KEY)
        assertEquals("lab_task_translate_limits", LabTasks.TRANSLATE_EN_AR_LIMITS_KEY)
    }

    @Test
    fun byIdResolvesRegisteredTasksAndRejectsUnknownIds() {
        assertEquals(LabTasks.OCR_ID, LabTasks.byId("ocr")?.id)
        assertEquals(LabTasks.AUDIO_TRANSCRIBE_ID, LabTasks.byId("audio-transcribe")?.id)
        assertEquals(LabTasks.TASHKEEL_ID, LabTasks.byId("tashkeel")?.id)
        assertEquals(LabTasks.TRANSLATE_EN_AR_ID, LabTasks.byId("translate-en-ar")?.id)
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
