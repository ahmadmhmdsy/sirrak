package app.sirrak.engine.ocr

/**
 * Why an extraction failed, in terms the task screen can name without translating an exception
 * message: a missing bundled model, an unreadable image, a memory refusal, or an engine failure.
 */
enum class OcrFailure {
    MODEL_MISSING,
    IMAGE_UNREADABLE,
    OUT_OF_MEMORY,
    ENGINE_FAILED,
    ;

    /** Stable id for logs and tests; never shown to the user. */
    val id: String get() = name.lowercase()
}

/** Carrier for [OcrFailure] that keeps the original cause for the log. */
class OcrException(
    val failure: OcrFailure,
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

/**
 * One extraction result: [text] is the cleaned, editable page (lines joined by '\n'), [lines] the
 * same content line by line, and [width]/[height] the page size the engine actually worked on after
 * downscaling. [elapsedMs] is diagnostic only - it is recorded on the emulator, never promised.
 */
data class OcrPage(
    val text: String,
    val lines: List<String>,
    val width: Int,
    val height: Int,
    val elapsedMs: Long,
)

/** The OCR seam a task screen talks to; a fake can replace Tesseract in feature tests. */
interface OcrEngine {
    /** Extracts text from one image; safe to call more than once, serialised per instance. */
    suspend fun extract(source: android.graphics.Bitmap): OcrPage

    /** Releases any engine state; the instance must not be used afterwards. */
    fun close()
}
