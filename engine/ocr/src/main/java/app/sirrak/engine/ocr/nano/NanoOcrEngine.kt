package app.sirrak.engine.ocr.nano

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import app.sirrak.core.lab.LabImage
import app.sirrak.core.lab.LabOcrException
import app.sirrak.core.lab.LabOcrFailure
import app.sirrak.core.lab.LabOcrResult
import app.sirrak.core.lab.LabOcrService
import app.sirrak.core.lab.LabText
import app.sirrak.engine.ocr.OcrPreprocess
import app.sirrak.engine.ocr.onnx.OnnxSession
import java.io.IOException
import java.util.concurrent.CancellationException
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The optional Arabic OCR Nano engine: the founder's detector + line recogniser, run on the ONNX
 * Runtime the speech engine already ships (docs/83, docs/84).
 *
 * The extraction is a faithful port of the reference pipeline's frozen defaults: Otsu/median page
 * preparation, the learned line detector with its row and column reading order, 32px line crops and
 * CTC decoding through the package's own vocabulary. It is a second engine beside Tesseract, never a
 * replacement: the app binds it only when the user installed the package and keeps Tesseract as the
 * default (docs/70, docs/83).
 *
 * One instance serialises its extractions, loads the model once per process and keeps no Android
 * state outside the page bitmap, so a cancelled run leaves nothing behind.
 */
class NanoOcrEngine(
    private val model: NanoOcrModel,
    private val maxLongSide: Int = OcrPreprocess.DEFAULT_MAX_LONG_SIDE,
) : LabOcrService {

    private val mutex = Mutex()

    @Volatile
    private var sessions: Sessions? = null

    private class Sessions(
        val detector: OnnxSession,
        val recognizer: OnnxSession,
        val vocabulary: NanoVocab,
    )

    override suspend fun extract(image: LabImage): LabOcrResult = mutex.withLock {
        currentCoroutineContext().ensureActive()
        withContext(Dispatchers.Default) { extractLocked(image) }
    }

    private suspend fun extractLocked(image: LabImage): LabOcrResult {
        val startedAt = System.nanoTime()
        val loaded = sessions ?: loadSessions()
        val bitmap = decode(image)
        try {
            val page = grayPage(bitmap)
            bitmap.recycle()
            currentCoroutineContext().ensureActive()
            val prepared = if (page.median() < 128) page.inverted() else page
            val rows = layout(prepared, loaded)
            currentCoroutineContext().ensureActive()
            val text = recognise(prepared, rows, loaded)
            val lines = LabText.lines(text)
            return LabOcrResult(
                text = lines.joinToString("\n"),
                lines = lines,
                width = prepared.width,
                height = prepared.height,
                elapsedMs = (System.nanoTime() - startedAt) / 1_000_000,
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (known: LabOcrException) {
            throw known
        } catch (outOfMemory: OutOfMemoryError) {
            throw LabOcrException(LabOcrFailure.OUT_OF_MEMORY, "out of memory while reading the page", outOfMemory)
        } catch (failure: Throwable) {
            throw LabOcrException(
                LabOcrFailure.ENGINE_FAILED,
                "Nano OCR failed: " + (failure.message ?: failure.javaClass.simpleName),
                failure,
            )
        } finally {
            bitmap.recycle()
        }
    }

    /** Loads and caches the two sessions and the vocabulary; a broken package is MODEL_MISSING or ENGINE_FAILED. */
    private fun loadSessions(): Sessions {
        val missing = model.missing()
        if (missing.isNotEmpty()) {
            throw LabOcrException(
                LabOcrFailure.MODEL_MISSING,
                "the OCR Nano package is incomplete: " + missing.joinToString(", "),
            )
        }
        val vocabulary = try {
            NanoVocab.parse(model.readVocabulary())
        } catch (failure: IOException) {
            throw LabOcrException(LabOcrFailure.ENGINE_FAILED, "vocab.json could not be read", failure)
        } catch (failure: IllegalArgumentException) {
            throw LabOcrException(LabOcrFailure.ENGINE_FAILED, "vocab.json is not a Nano vocabulary: " + failure.message, failure)
        }
        val detector = OnnxSession.load(model.detector)
        val recognizer = try {
            OnnxSession.load(model.recognizer)
        } catch (failure: Throwable) {
            detector.close()
            throw failure
        }
        val loaded = Sessions(detector, recognizer, vocabulary)
        sessions = loaded
        return loaded
    }

    /** Detector rows (or one trimmed strip), tightened and put into reading order. */
    private fun layout(page: NanoGrayPage, loaded: Sessions): List<List<NanoBox>> {
        val rows = if (page.width >= STRIP_ASPECT * page.height && NanoLayout.textBands(page) <= 1) {
            listOf(listOf(NanoBox(0, 0, page.width, page.height)))
        } else {
            val input = NanoDetector.input(page)
            val logits = loaded.detector.run(
                inputName(loaded.detector, "image"),
                input.ink,
                longArrayOf(1L, 1L, input.height.toLong(), input.width.toLong()),
                outputName(loaded.detector),
            )
            NanoDetector.rowsFromLogits(
                logits = logits,
                outHeight = input.height / 2,
                outWidth = input.width / 2,
                pageWidth = page.width,
                pageHeight = page.height,
                ratio = input.ratio,
                input = input,
            )
        }
        if (rows.isEmpty()) return emptyList()
        val tightened = NanoLayout.tighten(page, rows)
        val heights = tightened.flatten().map { it.height }.sorted()
        if (heights.isEmpty()) return tightened
        val middle = heights.size / 2
        val median = if (heights.size % 2 == 1) heights[middle].toFloat()
        else (heights[middle - 1] + heights[middle]) / 2f
        return NanoLayout.readingOrder(tightened, median)
    }

    /** Recognises every row's crops in batches of up to [BATCH_SIZE] lines and joins rows with '
'. */
    private suspend fun recognise(page: NanoGrayPage, rows: List<List<NanoBox>>, loaded: Sessions): String {
        if (rows.isEmpty()) return ""
        val rowTexts = ArrayList<MutableList<String>>(rows.size)
        rows.forEach { rowTexts.add(ArrayList()) }
        val crops = ArrayList<Pair<Int, NanoGrayPage>>()
        rows.forEachIndexed { rowIndex, row ->
            for (box in row) {
                val left = box.left.coerceIn(0, page.width)
                val top = box.top.coerceIn(0, page.height)
                val right = box.right.coerceIn(left, page.width)
                val bottom = box.bottom.coerceIn(top, page.height)
                if (right - left < 6 || bottom - top < 6) continue
                val crop = page.crop(left, top, right, bottom)
                if (crop.width < 6 || crop.height < 6) continue
                crops.add(rowIndex to crop)
            }
        }
        var position = 0
        while (position < crops.size) {
            currentCoroutineContext().ensureActive()
            val end = min(crops.size, position + BATCH_SIZE)
            val chunk = crops.subList(position, end)
            val batch = NanoRecognizer.batch(chunk.map { it.second })
            val logits = loaded.recognizer.run(
                inputName(loaded.recognizer, "lines"),
                batch.ink,
                longArrayOf(chunk.size.toLong(), 1L, NanoRecognizer.LINE_HEIGHT.toLong(), batch.width.toLong()),
                outputName(loaded.recognizer),
            )
            val texts = NanoRecognizer.decode(logits, batch, loaded.vocabulary)
            for (index in chunk.indices) rowTexts[chunk[index].first].add(texts[index])
            position = end
        }
        val lines = rowTexts.map { it.joinToString(" ") }
        return lines.joinToString("\n")
    }

    private fun inputName(session: OnnxSession, preferred: String): String {
        if (session.inputNames.contains(preferred)) return preferred
        return session.inputNames.firstOrNull()
            ?: throw LabOcrException(LabOcrFailure.ENGINE_FAILED, "the model has no input")
    }

    private fun outputName(session: OnnxSession): String =
        session.outputNames.firstOrNull()
            ?: throw LabOcrException(LabOcrFailure.ENGINE_FAILED, "the model has no output")

    /** Decodes the encoded image at no more than [maxLongSide] on the long side. */
    private fun decode(image: LabImage): Bitmap {
        if (image.bytes.isEmpty()) {
            throw LabOcrException(LabOcrFailure.IMAGE_UNREADABLE, "image bytes are empty")
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(image.bytes, 0, image.bytes.size, bounds)
        val sourceWidth = bounds.outWidth
        val sourceHeight = bounds.outHeight
        if (sourceWidth <= 0 || sourceHeight <= 0) {
            throw LabOcrException(LabOcrFailure.IMAGE_UNREADABLE, "the image format is not readable")
        }
        var sampleSize = 1
        while (maxOf(sourceWidth, sourceHeight) / (sampleSize * 2) >= maxLongSide) sampleSize *= 2
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = try {
            BitmapFactory.decodeByteArray(image.bytes, 0, image.bytes.size, options)
        } catch (outOfMemory: OutOfMemoryError) {
            throw LabOcrException(LabOcrFailure.OUT_OF_MEMORY, "out of memory decoding the image", outOfMemory)
        } ?: throw LabOcrException(LabOcrFailure.IMAGE_UNREADABLE, "the image could not be decoded")
        val target = OcrPreprocess.fitWithin(decoded.width, decoded.height, maxLongSide)
        if (target.width == decoded.width && target.height == decoded.height) return decoded
        val scaled = try {
            Bitmap.createScaledBitmap(decoded, target.width, target.height, true)
        } catch (outOfMemory: OutOfMemoryError) {
            decoded.recycle()
            throw LabOcrException(LabOcrFailure.OUT_OF_MEMORY, "out of memory scaling the image", outOfMemory)
        }
        if (scaled !== decoded) decoded.recycle()
        return scaled
    }

    /** Greyscale copy of [bitmap] as PIL's "L" would make it (ITU-R 601-2 luma). */
    private fun grayPage(bitmap: Bitmap): NanoGrayPage {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = try {
            IntArray(width * height)
        } catch (outOfMemory: OutOfMemoryError) {
            throw LabOcrException(LabOcrFailure.OUT_OF_MEMORY, "out of memory allocating the page", outOfMemory)
        }
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        val gray = IntArray(pixels.size)
        for (index in pixels.indices) {
            val argb = pixels[index]
            gray[index] = (((argb shr 16) and 0xFF) * 299 + ((argb shr 8) and 0xFF) * 587 + (argb and 0xFF) * 114) / 1000
        }
        return NanoGrayPage(width, height, gray)
    }

    /** Releases the loaded sessions; the app calls it only if it replaces the model package. */
    fun close() {
        val current = sessions ?: return
        sessions = null
        current.detector.close()
        current.recognizer.close()
    }

    private companion object {
        // Single-line strips skip the detector (reference strip_aspect) and go whole to the recogniser.
        const val STRIP_ASPECT = 4.0f
        const val BATCH_SIZE = 64
    }
}
