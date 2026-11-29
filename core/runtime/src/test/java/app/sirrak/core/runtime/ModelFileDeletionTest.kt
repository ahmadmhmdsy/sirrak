package app.sirrak.core.runtime

import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * M11 delete honesty (docs/48 §7.3 row 2): FileModelStore used to ignore the boolean from
 * `File.delete()`, refresh the list and clear the selected model as if the file were gone. The unlink
 * is injected here so a failed deletion is deterministic on the JVM: the text model is deleted first,
 * and a surviving text model must keep its projector (removing the projector of a model that is still
 * installed would silently strip vision).
 */
class ModelFileDeletionTest {

    private val root: File = Files.createTempDirectory("sirrak-model-deletion").toFile()
    private val modelFile = File(root, "model.gguf").apply { writeBytes(byteArrayOf(0x47)) }
    private val projectorFile = File(root, "model.mmproj.gguf").apply { writeBytes(byteArrayOf(0x47)) }

    @After
    fun cleanup() {
        root.deleteRecursively()
    }

    private fun model(projector: File? = projectorFile): InstalledModel = InstalledModel(
        id = "model.gguf",
        displayName = "Model",
        path = modelFile.absolutePath,
        sizeBytes = modelFile.length(),
        quantization = null,
        visionProjectorPath = projector?.absolutePath,
    )

    @Test
    fun deletesTheTextModelAndItsProjectorAndReportsBothGone() {
        val result = ModelFileDeletion.delete(model(), File::delete)

        assertTrue(result.modelFileRemoved)
        assertTrue(result.projectorRemoved)
        assertTrue(result.complete)
        assertFalse(modelFile.exists())
        assertFalse(projectorFile.exists())
    }

    @Test
    fun aSurvivingTextModelIsReportedHonestlyAndItsProjectorIsNotTouched() {
        val attempted = mutableListOf<File>()

        val result = ModelFileDeletion.delete(model()) { file ->
            attempted += file
            false
        }

        assertFalse(result.modelFileRemoved)
        assertFalse(result.complete)
        // The projector still belongs to a model that is still installed: never strip it.
        assertFalse(result.projectorRemoved)
        assertTrue(modelFile.exists())
        assertTrue(projectorFile.exists())
        assertEquals(listOf(modelFile), attempted)
    }

    @Test
    fun aProjectorThatSurvivesIsReportedEvenWhenTheTextModelIsGone() {
        val result = ModelFileDeletion.delete(model()) { file ->
            if (file == projectorFile) false else file.delete()
        }

        assertTrue(result.modelFileRemoved)
        assertFalse(result.projectorRemoved)
        assertFalse(result.complete)
        assertFalse(modelFile.exists())
        assertTrue(projectorFile.exists())
    }

    @Test
    fun aModelWithoutAProjectorReportsTheProjectorAsGone() {
        val result = ModelFileDeletion.delete(model(projector = null), File::delete)

        assertTrue(result.modelFileRemoved)
        assertTrue(result.projectorRemoved)
        assertTrue(result.complete)
        assertFalse(modelFile.exists())
    }

    @Test
    fun filesThatAreAlreadyAbsentCountAsRemovedWithoutCallingDeleteAgain() {
        modelFile.delete()
        projectorFile.delete()
        val attempted = mutableListOf<File>()

        val result = ModelFileDeletion.delete(model()) { file ->
            attempted += file
            false
        }

        assertTrue(result.modelFileRemoved)
        assertTrue(result.projectorRemoved)
        assertTrue(result.complete)
        assertTrue(attempted.isEmpty())
    }

    @Test
    fun aSecurityExceptionFromTheUnlinkIsReportedAsAFailure() {
        val result = ModelFileDeletion.delete(model()) { throw SecurityException("denied") }

        assertFalse(result.modelFileRemoved)
        assertFalse(result.projectorRemoved)
        assertFalse(result.complete)
        assertTrue(modelFile.exists())
        assertTrue(projectorFile.exists())
    }
}
