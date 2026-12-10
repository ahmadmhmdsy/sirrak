package app.sirrak.core.lab

/**
 * One task on the Lab page. The ids are stable route keys and are never localised; the copy keys
 * are Android string resource names that :feature:lab must provide in both locales. Keeping both
 * here means a task cannot appear on the page without declaring the text that explains it.
 */
data class LabTask(
    val id: String,
    val titleKey: String,
    val summaryKey: String,
    val limitsKey: String,
)

/**
 * The task registry of the Lab page (2.2.0). Two tasks ship because both are text extraction from
 * a media file and both run offline on the phone: an image (OCR) and an audio file
 * (transcription). Translation is not registered here; it needs its own measured gate (docs/69 §1).
 */
object LabTasks {
    /** Task id of "extract text from an image"; also its page id suffix ("lab.ocr"). */
    const val OCR_ID = "ocr"

    /** Task id of "transcribe an audio file"; also its page id suffix ("lab.audio"). */
    const val AUDIO_TRANSCRIBE_ID = "audio-transcribe"

    const val OCR_TITLE_KEY = "lab_task_ocr_title"
    const val OCR_SUMMARY_KEY = "lab_task_ocr_summary"
    const val OCR_LIMITS_KEY = "lab_task_ocr_limits"

    const val AUDIO_TITLE_KEY = "lab_task_audio_title"
    const val AUDIO_SUMMARY_KEY = "lab_task_audio_summary"
    const val AUDIO_LIMITS_KEY = "lab_task_audio_limits"

    /** Display order on the Lab page: OCR first, then audio transcription. */
    val ordered: List<LabTask> = listOf(
        LabTask(OCR_ID, OCR_TITLE_KEY, OCR_SUMMARY_KEY, OCR_LIMITS_KEY),
        LabTask(AUDIO_TRANSCRIBE_ID, AUDIO_TITLE_KEY, AUDIO_SUMMARY_KEY, AUDIO_LIMITS_KEY),
    )

    val ids: List<String> = ordered.map { it.id }

    fun byId(id: String?): LabTask? = ordered.firstOrNull { it.id == id }
}
