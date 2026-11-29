package app.sirrak

import app.sirrak.core.runtime.ModelDeleteResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Residual 2 follow-up: the shared decision both delete entry points use. The file is the only thing
 * that decides whether the row may disappear; a projector-only leftover is success because the model
 * file itself is gone and the store sweeps the projector.
 */
class DeleteFailureNoticeTest {
    @Test
    fun survivingModelFile_isReportedWithTheModelName() {
        val result = ModelDeleteResult(modelFileRemoved = false, projectorRemoved = true)
        assertEquals("Qwen2.5 0.5B", deleteFailureModelName(result, "Qwen2.5 0.5B"))
    }

    @Test
    fun survivingModelFile_keepsTheProjectorStateIrrelevant() {
        val result = ModelDeleteResult(modelFileRemoved = false, projectorRemoved = false)
        assertEquals("LFM2.5 350M", deleteFailureModelName(result, "LFM2.5 350M"))
    }

    @Test
    fun removedModelFile_isSuccess() {
        val result = ModelDeleteResult(modelFileRemoved = true, projectorRemoved = true)
        assertNull(deleteFailureModelName(result, "Qwen2.5 0.5B"))
    }

    @Test
    fun projectorOnlyLeftover_isStillSuccessBecauseTheModelFileIsGone() {
        val result = ModelDeleteResult(modelFileRemoved = true, projectorRemoved = false)
        assertNull(deleteFailureModelName(result, "Qwen2.5 0.5B"))
    }
}
