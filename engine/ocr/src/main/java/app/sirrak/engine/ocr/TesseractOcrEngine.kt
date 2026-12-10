package app.sirrak.engine.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import app.sirrak.core.lab.LabImage
import app.sirrak.core.lab.LabOcrException
import app.sirrak.core.lab.LabOcrFailure
import app.sirrak.core.lab.LabOcrResult
import app.sirrak.core.lab.LabOcrService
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
 * One extraction = decode the encoded image just below twice the working size, downscale to
 * [maxLongSide], illumination flattening ([OcrPreprocess]), then TessBaseAPI in single-block page
 * segmentation mode - the exact pipeline the Step Zero device test measured. The engine is created
 * per extraction and recycled in a finally block, so a cancelled run leaves no native state behind;
 * calls on one instance are serialised by a mutex.
 */
class TesseractOcrEngine(
    context: Context,
    private val trainedDataAsset: String = DEFAULT_TRAINED_DATA_ASSET,
    private val language: String = DEFAULT_LANGUAGE,
    private val maxLongSide: Int = OcrPreprocess.DEFAULT_MAX_LONG_SIDE,
    private val blurRadius: Int = OcrPreprocess.DEFAULT_BLUR_RADIUS,
) : LabOcrService {

    private val appContext = context.applicationContext
    private val installer = TessdataInstaller(appContext)
    private val mutex = Mutex()

    override suspend fun extract(image: LabImage): LabOcrResult = mutex.withLock {
        currentCoroutineContext().ensureActive()
        extractLocked(image)
    }

    private suspend fun extractLocked(image: LabImage): LabOcrResult {
        val startedAt = System.nanoTime()
        val decoded = decode(image)
        val scaled = try {
            scaleDown(decoded)
        } catch (failure: Throwable) {
            decoded.recycle()
            throw failure
        }
        val width = scaled.width
        val height = scaled.height
        val prepared = preparePage(scaled)
        try {
            val dataRoot = withContext(Dispatchers.IO) { installer.ensure(trainedDataAsset, language) }
            currentCoroutineContext().ensureActive()
            val tess = TessBaseAPI()
            try {
                if (!tess.init(dataRoot.absolutePath, language)) {
                    throw LabOcrException(LabOcrFailure.ENGINE_FAILED, "TessBaseAPI.init failed for language " + language)
                }
                tess.setPageSegMode(TessBaseAPI.PageSegMode.PSM_SINGLE_BLOCK)
                tess.setImage(prepared)
                currentCoroutineContext().ensureActive()
                val text = LabText.tidy(tess.getUTF8Text().orEmpty())
                return LabOcrResult(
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
        } catch (known: LabOcrException) {
            throw known
        } catch (outOfMemory: OutOfMemoryError) {
            throw LabOcrException(LabOcrFailure.OUT_OF_MEMORY, "out of memory while extracting text", outOfMemory)
        } catch (failure: Throwable) {
            throw LabOcrException(LabOcrFailure.ENGINE_FAILED, "Tesseract failed: " + failure.message, failure)
        } finally {
            prepared.recycle()
            if (scaled !== decoded) scaled.recycle()
            decoded.recycle()
        }
    }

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
        // Decode at up to twice the working size: a 12 MP photo is never allocated at full size, and
        // the exact working size is reached by a filtered scale below.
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
        }
        return decoded ?: throw LabOcrException(LabOcrFailure.IMAGE_UNREADABLE, "the image could not be decoded")
    }

    /** ARGB page at the working size, illumination-flattened; the caller recycles it. */
    private fun preparePage(scaled: Bitmap): Bitmap {
        val width = scaled.width
        val height = scaled.height
        val pixels = try {
            IntArray(width * height)
        } catch (outOfMemory: OutOfMemoryError) {
            throw LabOcrException(LabOcrFailure.OUT_OF_MEMORY, "out of memory allocating " + width + "x" + height, outOfMemory)
        }
        try {
            scaled.getPixels(pixels, 0, width, 0, 0, width, height)
            OcrPreprocess.flattenIllumination(pixels, width, height, blurRadius)
            return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
        } catch (outOfMemory: OutOfMemoryError) {
            throw LabOcrException(LabOcrFailure.OUT_OF_MEMORY, "out of memory preparing the page", outOfMemory)
        } catch (invalid: IllegalArgumentException) {
            throw LabOcrException(LabOcrFailure.IMAGE_UNREADABLE, "cannot read the image: " + invalid.message, invalid)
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
        throw LabOcrException(LabOcrFailure.OUT_OF_MEMORY, "out of memory scaling the image", outOfMemory)
    } catch (invalid: IllegalArgumentException) {
        throw LabOcrException(LabOcrFailure.IMAGE_UNREADABLE, "cannot scale the image: " + invalid.message, invalid)
    }

    companion object {
        const val DEFAULT_TRAINED_DATA_ASSET = "tessdata/ara.traineddata"
        const val DEFAULT_LANGUAGE = "ara"
    }
}
