package app.sirrak.engine.ocr

import android.content.Context
import android.graphics.Bitmap
import app.sirrak.core.lab.LabText
import com.googlecode.tesseract.android.TessBaseAPI
import java.util.concurrent.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The 2.2.0 OCR engine: Tesseract4Android 4.9.0 with the bundled Arabic traineddata (docs/70).
 *
 * One extraction = downscale if the long side exceeds [maxLongSide], illumination flattening
 * ([OcrPreprocess]), then TessBaseAPI in single-block page segmentation mode - the exact pipeline
 * the Step Zero device test measured (printed 1.39 %, photo 5.79 % aligned CER). The engine is
 * created per extraction and recycled in a finally block, so a cancelled run leaves no native state
 * behind; calls on one instance are serialised by a mutex.
 */
class TesseractOcrEngine(
    context: Context,
    private val trainedDataAsset: String = DEFAULT_TRAINED_DATA_ASSET,
    private val language: String = DEFAULT_LANGUAGE,
    private val maxLongSide: Int = OcrPreprocess.DEFAULT_MAX_LONG_SIDE,
    private val blurRadius: Int = OcrPreprocess.DEFAULT_BLUR_RADIUS,
) : OcrEngine {

    private val appContext = context.applicationContext
    private val installer = TessdataInstaller(appContext)
    private val mutex = Mutex()

    @Volatile
    private var closed = false

    override suspend fun extract(source: Bitmap): OcrPage = mutex.withLock {
        if (closed) throw OcrException(OcrFailure.ENGINE_FAILED, "engine is closed")
        if (source.isRecycled) throw OcrException(OcrFailure.IMAGE_UNREADABLE, "source bitmap is recycled")
        currentCoroutineContext().ensureActive()
        extractLocked(source)
    }

    private suspend fun extractLocked(source: Bitmap): OcrPage {
        val startedAt = System.nanoTime()
        val scaled = scaleDown(source)
        val width = scaled.width
        val height = scaled.height
        val prepared = preparePage(scaled)
        try {
            val dataRoot = withContext(Dispatchers.IO) { installer.ensure(trainedDataAsset, language) }
            currentCoroutineContext().ensureActive()
            val tess = TessBaseAPI()
            try {
                if (!tess.init(dataRoot.absolutePath, language)) {
                    throw OcrException(OcrFailure.ENGINE_FAILED, "TessBaseAPI.init failed for language " + language)
                }
                tess.setPageSegMode(TessBaseAPI.PageSegMode.PSM_SINGLE_BLOCK)
                tess.setImage(prepared)
                currentCoroutineContext().ensureActive()
                val text = LabText.tidy(tess.getUTF8Text().orEmpty())
                return OcrPage(
                    text = text,
                    lines = if (text.isEmpty()) emptyList() else text.split('\n'),
                    width = width,
                    height = height,
                    elapsedMs = (System.nanoTime() - startedAt) / 1_000_000,
                )
            } finally {
                tess.recycle()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (known: OcrException) {
            throw known
        } catch (outOfMemory: OutOfMemoryError) {
            throw OcrException(OcrFailure.OUT_OF_MEMORY, "out of memory while extracting text", outOfMemory)
        } catch (failure: Throwable) {
            throw OcrException(OcrFailure.ENGINE_FAILED, "Tesseract failed: " + failure.message, failure)
        } finally {
            prepared.recycle()
            if (scaled !== source) scaled.recycle()
        }
    }

    /** ARGB page at the working size, illumination-flattened; the caller recycles it. */
    private fun preparePage(scaled: Bitmap): Bitmap {
        val width = scaled.width
        val height = scaled.height
        val pixels = try {
            IntArray(width * height)
        } catch (outOfMemory: OutOfMemoryError) {
            throw OcrException(OcrFailure.OUT_OF_MEMORY, "out of memory allocating " + width + "x" + height, outOfMemory)
        }
        try {
            scaled.getPixels(pixels, 0, width, 0, 0, width, height)
            OcrPreprocess.flattenIllumination(pixels, width, height, blurRadius)
            return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
        } catch (outOfMemory: OutOfMemoryError) {
            throw OcrException(OcrFailure.OUT_OF_MEMORY, "out of memory preparing the page", outOfMemory)
        } catch (invalid: IllegalArgumentException) {
            throw OcrException(OcrFailure.IMAGE_UNREADABLE, "cannot read the image: " + invalid.message, invalid)
        }
    }

    private fun scaleDown(source: Bitmap): Bitmap = try {
        val target = OcrPreprocess.fitWithin(source.width, source.height, maxLongSide)
        if (target.width == source.width && target.height == source.height) {
            source
        } else {
            Bitmap.createScaledBitmap(source, target.width, target.height, true)
        }
    } catch (outOfMemory: OutOfMemoryError) {
        throw OcrException(OcrFailure.OUT_OF_MEMORY, "out of memory scaling the image", outOfMemory)
    } catch (invalid: IllegalArgumentException) {
        throw OcrException(OcrFailure.IMAGE_UNREADABLE, "cannot scale the image: " + invalid.message, invalid)
    }

    override fun close() {
        closed = true
    }

    companion object {
        const val DEFAULT_TRAINED_DATA_ASSET = "tessdata/ara.traineddata"
        const val DEFAULT_LANGUAGE = "ara"
    }
}
