package app.sirrak.core.models

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The closed-filter seam is pure: no socket opens and no Hub call is spent. These tests pin the two
 * promises the browser depends on — the default recipe is exactly the shipped GGUF query, and every
 * URL value is a fixed enum member rather than caller text.
 */
class HfSearchFiltersTest {

    @Test
    fun `the default filters reproduce the shipped GGUF browser recipe`() {
        val filters = HfSearchFilters()

        assertEquals(HfResourceKind.CHAT_GGUF, filters.kind)
        assertEquals(HfSearchTask.CHAT_ALL, filters.effectiveTask)
        assertEquals("gguf", filters.tagFilter)
        assertNull(filters.pipelineTag)
        assertEquals("downloads", filters.sort.apiValue)
        assertEquals("-1", filters.direction.apiValue)
        assertFalse(filters.hasActiveChips)
    }

    @Test
    fun `switching kind resets the task chip to that kind's broadest recipe`() {
        val speech = HfSearchFilters().withKind(HfResourceKind.SPEECH_RECOGNITION)

        assertEquals(HfSearchTask.SPEECH_ALL, speech.task)
        assertEquals(HfSearchTask.SPEECH_ALL, speech.effectiveTask)
        assertEquals("automatic-speech-recognition", speech.tagFilter)
        assertFalse(speech.hasActiveChips)

        val embeddings = speech.withKind(HfResourceKind.EMBEDDINGS)
        assertEquals(HfSearchTask.EMBEDDINGS_LITERTLM, embeddings.task)
        assertEquals("litertlm", embeddings.tagFilter)
    }

    @Test
    fun `a stale task from another kind never leaks its recipe`() {
        val mismatched = HfSearchFilters(kind = HfResourceKind.SPEECH_RECOGNITION, task = HfSearchTask.CHAT_TEXT)

        assertEquals(HfSearchTask.SPEECH_ALL, mismatched.effectiveTask)
        assertEquals("automatic-speech-recognition", mismatched.tagFilter)
        assertNull(mismatched.pipelineTag)
    }

    @Test
    fun `selecting a task of another kind switches the kind with it`() {
        val filters = HfSearchFilters().withKind(HfResourceKind.EMBEDDINGS).withTask(HfSearchTask.CHAT_TEXT)

        assertEquals(HfResourceKind.CHAT_GGUF, filters.kind)
        assertEquals(HfSearchTask.CHAT_TEXT, filters.task)
        assertEquals("gguf", filters.tagFilter)
        assertEquals("text-generation", filters.pipelineTag)
    }

    @Test
    fun `the language chip joins the same comma-separated filter tag`() {
        val filters = HfSearchFilters()
            .withKind(HfResourceKind.SPEECH_RECOGNITION)
            .withTask(HfSearchTask.SPEECH_SHERPA)
            .withLanguage(HfSearchLanguage.ARABIC)

        assertEquals("automatic-speech-recognition,sherpa-onnx,ar", filters.tagFilter)
        assertTrue(filters.hasActiveChips)

        val cleared = filters.withLanguage(null)
        assertEquals("automatic-speech-recognition,sherpa-onnx", cleared.tagFilter)
        assertTrue("the sherpa chip is still a deliberate choice", cleared.hasActiveChips)
        assertFalse(cleared.resetChips().hasActiveChips)
    }

    @Test
    fun `sort is a closed key and stays a chip`() {
        val filters = HfSearchFilters().withSort(HfSearchSort.LAST_MODIFIED)

        assertEquals("lastModified", filters.sort.apiValue)
        assertTrue(filters.hasActiveChips)
        assertEquals(HfSearchSort.DOWNLOADS, filters.resetChips().sort)
    }

    @Test
    fun `reset clears the chips but keeps the chosen kind`() {
        val filters = HfSearchFilters()
            .withKind(HfResourceKind.EMBEDDINGS)
            .withTask(HfSearchTask.EMBEDDINGS_GENERAL)
            .withLanguage(HfSearchLanguage.ENGLISH)
            .withSort(HfSearchSort.LIKES)
            .withDirection(HfSearchDirection.ASCENDING)

        val reset = filters.resetChips()

        assertEquals(HfResourceKind.EMBEDDINGS, reset.kind)
        assertEquals(HfSearchTask.EMBEDDINGS_LITERTLM, reset.task)
        assertNull(reset.language)
        assertEquals(HfSearchSort.DOWNLOADS, reset.sort)
        assertEquals(HfSearchDirection.DESCENDING, reset.direction)
        assertFalse(reset.hasActiveChips)
    }

    @Test
    fun `each kind owns at least two chips and its default comes first`() {
        HfResourceKind.entries.forEach { kind ->
            val tasks = HfSearchTask.forKind(kind)
            assertTrue("kind $kind has no chips", tasks.size >= 2)
            assertEquals("kind $kind must start on its default task", kind.defaultTask(), tasks.first())
            tasks.forEach { task -> assertEquals(kind, task.kind) }
        }
    }

    @Test
    fun `every network value is a fixed safe token, never caller text`() {
        val safe = Regex("^[A-Za-z0-9.-]+$")
        HfSearchTask.entries.forEach { task ->
            task.tags.forEach { tag ->
                assertTrue("tag $tag of $task is not a safe fixed token", safe.matches(tag))
            }
            task.pipelineTag?.let { pipelineTag ->
                assertTrue("pipeline $pipelineTag of $task is not a safe fixed token", safe.matches(pipelineTag))
            }
        }
        HfSearchLanguage.entries.forEach { language ->
            assertTrue("language tag ${language.tag} is not a safe fixed token", safe.matches(language.tag))
        }
        HfSearchSort.entries.forEach { sort -> assertTrue(safe.matches(sort.apiValue)) }
        assertEquals(listOf("-1", "1"), HfSearchDirection.entries.map { it.apiValue })
    }
}
