package app.sirrak.core.lab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pins the OCR seam's data: failure ids are stable (logs, tests) and image bytes compare by content. */
class LabOcrTest {

    @Test
    fun failureIdsAreStable() {
        assertEquals("model_missing", LabOcrFailure.MODEL_MISSING.id)
        assertEquals("image_unreadable", LabOcrFailure.IMAGE_UNREADABLE.id)
        assertEquals("out_of_memory", LabOcrFailure.OUT_OF_MEMORY.id)
        assertEquals("engine_failed", LabOcrFailure.ENGINE_FAILED.id)
        assertEquals("process_lost", LabOcrFailure.PROCESS_LOST.id)
        assertEquals(5, LabOcrFailure.entries.size)
    }

    @Test
    fun failureCarriesItsCause() {
        val root = IllegalStateException("native")
        val error = LabOcrException(LabOcrFailure.ENGINE_FAILED, "failed", root)
        assertEquals(LabOcrFailure.ENGINE_FAILED, error.failure)
        assertEquals(root, error.cause)
    }

    @Test
    fun imagesCompareByContentNotByReference() {
        val left = LabImage(byteArrayOf(1, 2, 3), "image/png")
        val same = LabImage(byteArrayOf(1, 2, 3), "image/png")
        val otherBytes = LabImage(byteArrayOf(1, 2, 4), "image/png")
        val otherType = LabImage(byteArrayOf(1, 2, 3), "image/jpeg")
        assertEquals(left, same)
        assertEquals(left.hashCode(), same.hashCode())
        assertNotEquals(left, otherBytes)
        assertNotEquals(left, otherType)
    }

    @Test
    fun resultKeepsTextAndLineListConsistent() {
        val result = LabOcrResult("سطر أول\nسطر ثانٍ", listOf("سطر أول", "سطر ثانٍ"), 2480, 3508, 2905L)
        assertEquals(result.lines.joinToString("\n"), result.text)
        assertTrue(result.width > 0 && result.height > 0 && result.elapsedMs >= 0)
    }
}
