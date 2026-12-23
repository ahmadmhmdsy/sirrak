package app.sirrak.feature.chat

import app.sirrak.core.runtime.EngineReasons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * B5-4: the engine-failure table must cover every stable reason, and the unknown fallback must be an
 * honest generic sentence rather than a guess. The constants are read from [EngineReasons] itself so a
 * new reason cannot be added without this table (and therefore every surface) noticing.
 */
class EngineFailureCopyTest {

    private val knownReasons = setOf(
        EngineReasons.NO_MODEL,
        EngineReasons.NO_OUTPUT,
        EngineReasons.LOAD_FAILED,
        EngineReasons.GENERATION_FAILED,
        EngineReasons.PROMPT_TOO_LONG,
        EngineReasons.PROMPT_FORMAT_FAILED,
        EngineReasons.STOPPED,
        EngineReasons.VISION_PROJECTOR_FAILED,
        EngineReasons.VISION_PROJECTOR_NO_VISION,
        EngineReasons.VISION_UNAVAILABLE,
        EngineReasons.VISION_IMAGE_FAILED,
        EngineReasons.RAG_NO_SOURCES,
        EngineReasons.PROCESS_LOST,
        // 2.7.1 (UI-2): a question typed while the model is held; the notice carries the choices.
        EngineReasons.MODEL_ON_HOLD,
    )

    @Test
    fun `EngineReasons still has exactly the constants this table covers`() {
        val declared = EngineReasons::class.java.declaredFields
            .filter { it.type == String::class.java }
            .map { it.get(null) as String }
            .toSet()
        assertEquals(knownReasons, declared)
    }

    @Test
    fun `every engine reason maps to its own sentence and a remedy`() {
        val fallback = engineFailureCopy("some-future-reason")
        knownReasons.forEach { reason ->
            val copy = engineFailureCopy(reason)
            assertNotEquals("$reason fell back to the generic row", fallback, copy)
            assertTrue("$reason has no sentence resource", copy.sentence != 0)
        }
    }

    @Test
    fun `a remedy line is present exactly when the action needs one`() {
        knownReasons.forEach { reason ->
            val copy = engineFailureCopy(reason)
            when (copy.action) {
                EngineFailureRemedy.NONE -> assertNull("$reason should not offer a remedy line", copy.remedy)
                else -> assertTrue("$reason has an action but no remedy line", copy.remedy != null)
            }
        }
    }

    @Test
    fun `the model routes come from the table, not from per-screen guesses`() {
        // The chat surface offers the Library door for these rows; the mapping is the single source.
        assertEquals(
            EngineFailureRemedy.OPEN_LIBRARY,
            engineFailureCopy(EngineReasons.NO_MODEL).action,
        )
        assertEquals(
            EngineFailureRemedy.LIGHTER_MODEL,
            engineFailureCopy(EngineReasons.LOAD_FAILED).action,
        )
        assertEquals(
            EngineFailureRemedy.VISION_MODEL,
            engineFailureCopy(EngineReasons.VISION_UNAVAILABLE).action,
        )
        assertEquals(
            EngineFailureRemedy.TRIM_QUESTION,
            engineFailureCopy(EngineReasons.PROMPT_TOO_LONG).action,
        )
        assertEquals(R.string.error_no_model, engineFailureCopy(EngineReasons.NO_MODEL).sentence)
        assertEquals(
            R.string.engine_remedy_lighter_model,
            engineFailureCopy(EngineReasons.LOAD_FAILED).remedy,
        )
    }

    @Test
    fun `an unknown or null reason falls back to the honest generic sentence`() {
        val fallback = engineFailureCopy(null)
        assertEquals(R.string.error_engine, fallback.sentence)
        assertEquals(R.string.engine_remedy_retry, fallback.remedy)
        assertEquals(EngineFailureRemedy.RETRY, fallback.action)
        assertEquals(fallback, engineFailureCopy("engine-future-code"))
    }
}
