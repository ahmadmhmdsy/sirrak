package app.sirrak

import android.graphics.BitmapFactory
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.sirrak.engine.ocr.TesseractOcrEngine
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Step Zero E2 and the M1 engine proof for the 2.2.0 Lab OCR task (docs/70).
 *
 * Drives the real :engine:ocr seam - the pinned Tesseract4Android 4.9.0 AAR plus the shipped
 * illumination-flattening preprocessing and the bundled tessdata_fast Arabic model - on the two
 * sample pages whose host numbers are recorded in docs/70, and fails if either page misses its
 * documented aligned-CER gate: printed lines <= 6%, photo lines <= 15%.
 */
@RunWith(AndroidJUnit4::class)
class TessOcrDeviceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val testAssets = InstrumentationRegistry.getInstrumentation().context.assets
    private val engine = TesseractOcrEngine(context)

    @After
    fun closeEngine() {
        engine.close()
    }

    @Test
    fun printedPageMeetsCerGate() {
        val recognized = recognize("msa_clean")
        Log.i(TAG, "printed page lines=${recognized.lines} CER=${recognized.cer} page=${recognized.width}x${recognized.height} engineMs=${recognized.elapsedMs}")
        assertTrue("printed page printed ${recognized.lines} lines; expected at least 15", recognized.lines >= 15)
        assertTrue("printed page CER ${recognized.cer} must be <= 0.06", recognized.cer <= 0.06)
    }

    @Test
    fun photoPageMeetsCerGate() {
        val recognized = recognize("msa_photo")
        Log.i(TAG, "photo page lines=${recognized.lines} CER=${recognized.cer} page=${recognized.width}x${recognized.height} engineMs=${recognized.elapsedMs}")
        assertTrue("photo page printed ${recognized.lines} lines; expected at least 15", recognized.lines >= 15)
        assertTrue("photo page CER ${recognized.cer} must be <= 0.15", recognized.cer <= 0.15)
    }

    private data class Recognized(
        val lines: Int,
        val cer: Double,
        val width: Int,
        val height: Int,
        val elapsedMs: Long,
    )

    private fun recognize(assetName: String): Recognized {
        val bitmap = testAssets.open("tess/$assetName.png").use { BitmapFactory.decodeStream(it) }
        val page = try {
            runBlocking { engine.extract(bitmap) }
        } finally {
            bitmap.recycle()
        }
        val reference = testAssets.open("tess/$assetName.txt").bufferedReader().use { it.readText() }
            .split('\n').map { it.trim() }.filter { it.isNotEmpty() }
        return Recognized(page.lines.size, alignedCer(reference, page.lines), page.width, page.height, page.elapsedMs)
    }

    private fun alignedCer(reference: List<String>, produced: List<String>): Double {
        val normalizedReference = reference.map(::normalize)
        val normalizedProduced = produced.map(::normalize)
        val rows = normalizedReference.size
        val columns = normalizedProduced.size
        val dp = Array(rows + 1) { DoubleArray(columns + 1) }
        for (i in 1..rows) dp[i][0] = dp[i - 1][0] + normalizedReference[i - 1].length
        for (j in 1..columns) dp[0][j] = dp[0][j - 1] + normalizedProduced[j - 1].length
        for (i in 1..rows) {
            for (j in 1..columns) {
                val substitution =
                    dp[i - 1][j - 1] + levenshtein(normalizedReference[i - 1], normalizedProduced[j - 1])
                val deletion = dp[i - 1][j] + normalizedReference[i - 1].length
                val insertion = dp[i][j - 1] + normalizedProduced[j - 1].length
                dp[i][j] = minOf(substitution, deletion, insertion)
            }
        }
        val total = normalizedReference.sumOf { it.length }.coerceAtLeast(1)
        return dp[rows][columns] / total
    }

    private fun levenshtein(left: String, right: String): Double {
        var previous = DoubleArray(right.length + 1) { it.toDouble() }
        for (i in 1..left.length) {
            val current = DoubleArray(right.length + 1)
            current[0] = i.toDouble()
            for (j in 1..right.length) {
                current[j] = if (left[i - 1] == right[j - 1]) {
                    previous[j - 1]
                } else {
                    minOf(previous[j - 1], previous[j], current[j - 1]) + 1.0
                }
            }
            previous = current
        }
        return previous[right.length]
    }

    private fun normalize(text: String): String {
        val withoutTashkeel =
            text.filterNot { Character.getType(it) == Character.NON_SPACING_MARK.toInt() }
        return withoutTashkeel.replace('\u0640', ' ').trim().replace(Regex("\\s+"), " ")
    }

    private companion object {
        const val TAG = "TessOcrDeviceTest"
    }
}
