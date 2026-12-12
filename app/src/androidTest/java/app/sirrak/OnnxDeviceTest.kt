package app.sirrak

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.sirrak.engine.ocr.onnx.OnnxRuntime
import app.sirrak.engine.ocr.onnx.OnnxSession
import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 2.3.0 ONNX seam device proof: the app already packages one libonnxruntime.so (sherpa-onnx's
 * ORT 1.28.2 build); the JNI bridge resolves its C API and runs a real ONNX graph. The tiny
 * Identity graph keeps this independent of any downloadable model, so it can run in the standard
 * device suite before the Arabic OCR Nano weights are installed.
 */
@RunWith(AndroidJUnit4::class)
class OnnxDeviceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val testAssets = InstrumentationRegistry.getInstrumentation().context.assets

    @Test
    fun onnxRuntimeLoadsAndRunsATinyModel() {
        val model = File(context.cacheDir, "onnx-identity.onnx")
        testAssets.open("onnx/identity.onnx").use { input ->
            model.outputStream().use { output -> input.copyTo(output) }
        }
        val version = OnnxRuntime.runtimeVersion
        assertTrue("runtime version should name an ORT release, got: " + version, version.startsWith("1."))
        OnnxSession.load(model).use { session ->
            assertEquals(listOf("x"), session.inputNames)
            assertEquals(listOf("y"), session.outputNames)
            assertEquals(listOf(1L, 3L), session.inputTensors.single().shape.toList())
            assertEquals(listOf(1L, 3L), session.outputTensors.single().shape.toList())
            val output = session.run("x", floatArrayOf(1f, -2f, 3.5f), longArrayOf(1, 3), "y")
            assertArrayEquals(floatArrayOf(1f, -2f, 3.5f), output, 0.0001f)
        }
        model.delete()
    }
}
