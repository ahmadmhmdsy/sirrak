package app.sirrak.core.models

import org.junit.Assert.assertEquals
import org.junit.Test

/** P0-8: the tutorial-model label is a rule, so it is tested rather than only written in copy. */
class ModelQualityTest {

    private fun entry(parameterLabel: String, sizeBytes: Long = 500_000_000L) =
        CatalogueEntry(
            id = "test",
            displayName = "Test",
            repo = "org/test",
            fileName = "test.gguf",
            sizeBytes = sizeBytes,
            parameterLabel = parameterLabel,
        )

    @Test
    fun subBillionParametersAreLimited() {
        assertEquals(ModelQuality.LIMITED, ModelQuality.of(entry("0.5B")))
        assertEquals(ModelQuality.LIMITED, ModelQuality.of(entry("0.35B")))
    }

    @Test
    fun billionAndAboveAreStandard() {
        assertEquals(ModelQuality.STANDARD, ModelQuality.of(entry("1.5B", 1_117_320_736L)))
        assertEquals(ModelQuality.STANDARD, ModelQuality.of(entry("1B", 807_000_000L)))
    }

    @Test
    fun missingParameterLabelFallsBackToFileSize() {
        assertEquals(ModelQuality.LIMITED, ModelQuality.of(entry("", 436_806_912L)))
        assertEquals(ModelQuality.STANDARD, ModelQuality.of(entry("", 1_117_320_736L)))
    }

    @Test
    fun unparsableLabelStillUsesSize() {
        assertEquals(ModelQuality.LIMITED, ModelQuality.of(entry("?", 229_312_224L)))
        assertEquals(ModelQuality.STANDARD, ModelQuality.of(entry("?", 900_000_000L)))
    }
}
