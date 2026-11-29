package app.sirrak.feature.models

import app.sirrak.core.runtime.ModelDeleteResult
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The delete confirmation must never present a model as gone while its GGUF file is still on disk.
 * This pins the rule the UI applies to [ModelDeleteResult] before it refreshes or shows the
 * approved failure copy.
 */
class ModelDeleteNextTest {

    private fun result(modelFileRemoved: Boolean, projectorRemoved: Boolean) =
        ModelDeleteResult(modelFileRemoved = modelFileRemoved, projectorRemoved = projectorRemoved)

    @Test
    fun `a model whose gguf file is gone may leave the row`() {
        assertEquals(ModelDeleteNext.REMOVED, modelDeleteNext(result(true, true)))
    }

    @Test
    fun `a surviving gguf file keeps the row even when the projector is gone`() {
        assertEquals(ModelDeleteNext.KEPT, modelDeleteNext(result(false, true)))
    }

    @Test
    fun `a surviving projector alone does not keep an uninstalled model`() {
        assertEquals(ModelDeleteNext.REMOVED, modelDeleteNext(result(true, false)))
    }

    @Test
    fun `nothing removed keeps the row`() {
        assertEquals(ModelDeleteNext.KEPT, modelDeleteNext(result(false, false)))
    }
}
