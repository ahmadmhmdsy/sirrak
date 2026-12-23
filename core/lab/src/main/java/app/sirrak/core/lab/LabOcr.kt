package app.sirrak.core.lab

/**
 * The OCR seam the Lab owns and the app binds: bytes of one picked image in, plain text out.
 *
 * It carries no Android type on purpose. The task screen reads the picked image's bytes, a fake can
 * answer in feature tests, and :engine:ocr decodes and runs Tesseract behind it (docs/69 §10.2).
 */
interface LabOcrService {
    /** Extracts the text of one encoded image; every call is independent. */
    suspend fun extract(image: LabImage): LabOcrResult
}

/** One encoded image (PNG/JPEG/WebP bytes as the picker delivered them) and its declared type. */
data class LabImage(
    val bytes: ByteArray,
    val mimeType: String? = null,
) {
    override fun equals(other: Any?): Boolean =
        this === other || (other is LabImage && mimeType == other.mimeType && bytes.contentEquals(other.bytes))

    override fun hashCode(): Int = 31 * bytes.contentHashCode() + (mimeType?.hashCode() ?: 0)
}

/**
 * One extraction result. [text] is the cleaned, editable page (lines joined by '\n'), [lines] the
 * same content line by line, and [width]/[height] the page size the engine worked on after
 * downscaling. [elapsedMs] is diagnostic only - it is recorded on the emulator, never promised.
 */
data class LabOcrResult(
    val text: String,
    val lines: List<String>,
    val width: Int,
    val height: Int,
    val elapsedMs: Long,
)

/** Why an extraction failed, in terms the task screen can name without translating an exception. */
enum class LabOcrFailure {
    MODEL_MISSING,
    IMAGE_UNREADABLE,
    OUT_OF_MEMORY,
    ENGINE_FAILED,

    /** 2.10 step 13 (X4, AC-12): the isolated OCR engine process died during this extraction. */
    PROCESS_LOST,
    ;

    /** Stable id for logs and tests; never shown to the user. */
    val id: String get() = name.lowercase()
}

/** Carrier for [LabOcrFailure] that keeps the original cause for the log. */
class LabOcrException(
    val failure: LabOcrFailure,
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)
