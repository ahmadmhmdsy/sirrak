package app.sirrak

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Step Zero E1/E2 on-device proof for the 2.2.0 Lab OCR engine (docs/70).
 *
 * Runs the pinned Tesseract4Android 4.9.0 AAR with the bundled tessdata_fast Arabic model on the
 * two sample pages whose host-side numbers are recorded in docs/70, and fails if either page
 * misses its documented CER gate: printed lines <= 6%, photo lines <= 15%.
 *
 * The illumination flattening here is the same preprocessing the host prototype measured; M1
 * moves it into :engine:ocr.
 */
@RunWith(AndroidJUnit4::class)
class TessOcrDeviceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val testAssets = InstrumentationRegistry.getInstrumentation().context.assets

    @Test
    fun printedPageMeetsCerGate() {
        val started = System.nanoTime()
        val result = recognize("msa_clean")
        val elapsedMs = (System.nanoTime() - started) / 1_000_000
        Log.i(TAG, "printed page lines=${result.lines} CER=${result.cer} elapsedMs=$elapsedMs")
        assertTrue("printed page printed ${result.lines} lines; expected at least 15", result.lines >= 15)
        assertTrue("printed page CER ${result.cer} must be <= 0.06", result.cer <= 0.06)
    }

    @Test
    fun photoPageMeetsCerGate() {
        val started = System.nanoTime()
        val result = recognize("msa_photo")
        val elapsedMs = (System.nanoTime() - started) / 1_000_000
        Log.i(TAG, "photo page lines=${result.lines} CER=${result.cer} elapsedMs=$elapsedMs")
        assertTrue("photo page printed ${result.lines} lines; expected at least 15", result.lines >= 15)
        assertTrue("photo page CER ${result.cer} must be <= 0.15", result.cer <= 0.15)
    }

    private data class Recognized(val lines: Int, val cer: Double)

    private fun recognize(assetName: String): Recognized {
        ensureTrainedData()
        val bitmap = testAssets.open("tess/$assetName.png").use { BitmapFactory.decodeStream(it) }
        val prepared = flattenIllumination(bitmap)

        val tess = TessBaseAPI()
        check(tess.init(context.filesDir.absolutePath, "ara")) { "Tesseract init failed" }
        try {
            tess.setPageSegMode(TessBaseAPI.PageSegMode.PSM_SINGLE_BLOCK)
            tess.setImage(prepared)
            val text = tess.getUTF8Text().orEmpty()
            val produced = text.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
            val reference = testAssets.open("tess/$assetName.txt").bufferedReader().use { it.readText() }
                .split('\n').map { it.trim() }.filter { it.isNotEmpty() }
            return Recognized(produced.size, alignedCer(reference, produced))
        } finally {
            tess.recycle()
            prepared.recycle()
            bitmap.recycle()
        }
    }

    private fun ensureTrainedData() {
        val dir = File(context.filesDir, "tessdata").apply { mkdirs() }
        val model = File(dir, "ara.traineddata")
        if (model.length() > 0L) return
        context.assets.open("tessdata/ara.traineddata").use { input ->
            model.outputStream().use { output -> input.copyTo(output) }
        }
    }

    /**
     * Divides the grayscale page by a wide box-blurred copy of itself, the host prototype's
     * "illum" preprocessing: it removes a photographed page's illumination gradient without
     * binarising, so Tesseract's own thresholding keeps the thin Arabic strokes.
     */
    private fun flattenIllumination(source: Bitmap): Bitmap {
        val width = source.width
        val height = source.height
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)
        val gray = IntArray(pixels.size)
        for (i in pixels.indices) {
            val color = pixels[i]
            val red = (color shr 16) and 0xFF
            val green = (color shr 8) and 0xFF
            val blue = color and 0xFF
            gray[i] = (red * 299 + green * 587 + blue * 114) / 1000
        }
        val radius = 48
        val horizontal = IntArray(gray.size)
        for (y in 0 until height) {
            val row = y * width
            var sum = 0
            for (x in -radius..radius) sum += gray[row + x.coerceIn(0, width - 1)]
            for (x in 0 until width) {
                horizontal[row + x] = sum / (2 * radius + 1)
                sum -= gray[row + (x - radius).coerceIn(0, width - 1)]
                sum += gray[row + (x + radius + 1).coerceIn(0, width - 1)]
            }
        }
        val background = IntArray(gray.size)
        for (x in 0 until width) {
            var sum = 0
            for (y in -radius..radius) sum += horizontal[y.coerceIn(0, height - 1) * width + x]
            for (y in 0 until height) {
                background[y * width + x] = sum / (2 * radius + 1)
                sum -= horizontal[(y - radius).coerceIn(0, height - 1) * width + x]
                sum += horizontal[(y + radius + 1).coerceIn(0, height - 1) * width + x]
            }
        }
        val output = IntArray(pixels.size)
        for (i in pixels.indices) {
            val backgroundValue = background[i].coerceAtLeast(1)
            val value = (gray[i] * 255 / backgroundValue).coerceIn(0, 255)
            output[i] = (0xFF shl 24) or (value shl 16) or (value shl 8) or value
        }
        val flattened = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        flattened.setPixels(output, 0, width, 0, 0, width, height)
        return flattened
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
