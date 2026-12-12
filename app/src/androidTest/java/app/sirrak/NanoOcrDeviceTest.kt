package app.sirrak

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.sirrak.core.lab.LabImage
import app.sirrak.engine.ocr.nano.NanoOcrEngine
import app.sirrak.engine.ocr.nano.NanoOcrModel
import java.io.File
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 2.3.0 OCR Nano device proof.
 *
 * Runs the ported detector + recogniser on the page the app's Tesseract Step Zero already uses
 * (tess/msa_clean.png), so the measurement is comparable to docs/70 and to the founder's host
 * reference (docs/84). The model package is 1.9 MB of int8 weights and is deliberately not
 * committed: the test skips unless the package is pushed to the app's external files directory
 * (the procedure is in docs/84), so the usual device suite stays self-contained.
 *
 * This is a measurement, not a promise: it proves the port reaches the reference's reading
 * quality on one clean page. Photographs, handwriting and complex layouts are out of scope.
 */
@RunWith(AndroidJUnit4::class)
class NanoOcrDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val testAssets = instrumentation.context.assets

    private val modelDirectory: File
        get() {
            val argument = InstrumentationRegistry.getArguments().getString(ARG_MODEL_DIR)
            if (!argument.isNullOrEmpty()) return File(argument)
            val external = context.getExternalFilesDir(null)
            return File(external ?: context.filesDir, "ocr-nano")
        }

    @Test
    fun readsTheCleanPageAtTheReferenceQuality() {
        val model = NanoOcrModel.inDirectory(modelDirectory)
        Assume.assumeTrue(
            "OCR Nano package absent at " + modelDirectory + " (push det.int8.onnx, rec.int8.onnx, vocab.json; docs/84)",
            model.missing().isEmpty(),
        )
        val image = LabImage(testAssets.open("tess/msa_clean.png").use { it.readBytes() }, "image/png")
        val truth = testAssets.open("tess/msa_clean.txt").use { input ->
            input.bufferedReader(StandardCharsets.UTF_8).readText()
        }
        val engine = NanoOcrEngine(model, maxLongSide = 4000)
        try {
            val result = runBlocking { engine.extract(image) }
            Log.i(
                TAG,
                "nano ocr page=" + result.width + "x" + result.height +
                    " lines=" + result.lines.size + " elapsedMs=" + result.elapsedMs,
            )
            assertTrue(
                "expected 19..21 lines like the reference, got " + result.lines.size,
                result.lines.size in 19..21,
            )
            val rawCer = characterErrorRate(result.text, truth)
            val bareCer = characterErrorRate(bare(result.text), bare(truth))
            Log.i(TAG, "nano ocr CER=" + rawCer + " CER_bare=" + bareCer)
            assertTrue("raw CER " + rawCer + " should stay under 3 percent", rawCer < 0.03)
            assertTrue("bare CER " + bareCer + " should stay under 2 percent", bareCer < 0.02)
            assertTrue("the page should keep Arabic text", result.text.contains("\u0627\u0644"))
        } finally {
            engine.close()
        }
    }

    @Test
    fun reportsAMissingPackageAsModelMissing() {
        val empty = File(context.cacheDir, "ocr-nano-absent")
        empty.deleteRecursively()
        val engine = NanoOcrEngine(NanoOcrModel.inDirectory(empty), maxLongSide = 4000)
        val image = LabImage(testAssets.open("tess/msa_clean.png").use { it.readBytes() }, "image/png")
        var failure: String? = null
        try {
            runBlocking { engine.extract(image) }
        } catch (known: app.sirrak.core.lab.LabOcrException) {
            failure = known.failure.id
        }
        assertEquals("model_missing", failure)
    }

    private fun bare(text: String): String {
        val cleaned = StringBuilder(text.length)
        for (character in text) {
            val code = character.code
            val isMark = code in 0x064B..0x0652 || code == 0x0640
            if (!isMark) cleaned.append(character)
        }
        return cleaned.toString()
    }

    private fun characterErrorRate(read: String, truth: String): Double {
        val reference = normalise(truth)
        val hypothesis = normalise(read)
        if (reference.isEmpty()) return if (hypothesis.isEmpty()) 0.0 else 1.0
        return levenshtein(hypothesis, reference).toDouble() / reference.length
    }

    private fun normalise(text: String): String = text.replace(Regex("\\s+"), " ").trim()

    private fun levenshtein(first: String, second: String): Int {
        var previous = IntArray(second.length + 1) { it }
        var current = IntArray(second.length + 1)
        for (i in 1..first.length) {
            current[0] = i
            for (j in 1..second.length) {
                val substitution = previous[j - 1] + if (first[i - 1] == second[j - 1]) 0 else 1
                current[j] = minOf(previous[j] + 1, current[j - 1] + 1, substitution)
            }
            val swap = previous
            previous = current
            current = swap
        }
        return previous[second.length]
    }

    private companion object {
        const val TAG = "sirrak-ocr-nano"
        const val ARG_MODEL_DIR = "ocrModelDir"
    }
}
