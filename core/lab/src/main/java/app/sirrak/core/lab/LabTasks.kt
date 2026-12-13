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
 * The task registry of the Lab page. 2.2.0 shipped the two text-extraction tasks (an image and an
 * audio file); 2.5.0 adds the two text-to-text tasks on the chat model the reader imported: Arabic
 * tashkeel and English-to-Arabic translation. Both are offline like the rest of the Lab, both name
 * their model dependency and neither is a deterministic rule, so the card says the result is the
 * model's judgement (docs/86, docs/69 §1).
 */
object LabTasks {
    /** Task id of "extract text from an image"; also its page id suffix ("lab.ocr"). */
    const val OCR_ID = "ocr"

    /** Task id of "transcribe an audio file"; also its page id suffix ("lab.audio"). */
    const val AUDIO_TRANSCRIBE_ID = "audio-transcribe"

    /** Task id of "add diacritics to Arabic text"; page id "lab.tashkeel". */
    const val TASHKEEL_ID = "tashkeel"

    /** Task id of "translate English text into Arabic"; page id "lab.translation". */
    const val TRANSLATE_EN_AR_ID = "translate-en-ar"

    const val OCR_TITLE_KEY = "lab_task_ocr_title"
    const val OCR_SUMMARY_KEY = "lab_task_ocr_summary"
    const val OCR_LIMITS_KEY = "lab_task_ocr_limits"

    const val AUDIO_TITLE_KEY = "lab_task_audio_title"
    const val AUDIO_SUMMARY_KEY = "lab_task_audio_summary"
    const val AUDIO_LIMITS_KEY = "lab_task_audio_limits"

    const val TASHKEEL_TITLE_KEY = "lab_task_tashkeel_title"
    const val TASHKEEL_SUMMARY_KEY = "lab_task_tashkeel_summary"
    const val TASHKEEL_LIMITS_KEY = "lab_task_tashkeel_limits"

    const val TRANSLATE_EN_AR_TITLE_KEY = "lab_task_translate_title"
    const val TRANSLATE_EN_AR_SUMMARY_KEY = "lab_task_translate_summary"
    const val TRANSLATE_EN_AR_LIMITS_KEY = "lab_task_translate_limits"

    /** Display order on the Lab page: the two media extractions first, then the two text tasks. */
    val ordered: List<LabTask> = listOf(
        LabTask(OCR_ID, OCR_TITLE_KEY, OCR_SUMMARY_KEY, OCR_LIMITS_KEY),
        LabTask(AUDIO_TRANSCRIBE_ID, AUDIO_TITLE_KEY, AUDIO_SUMMARY_KEY, AUDIO_LIMITS_KEY),
        LabTask(TASHKEEL_ID, TASHKEEL_TITLE_KEY, TASHKEEL_SUMMARY_KEY, TASHKEEL_LIMITS_KEY),
        LabTask(TRANSLATE_EN_AR_ID, TRANSLATE_EN_AR_TITLE_KEY, TRANSLATE_EN_AR_SUMMARY_KEY, TRANSLATE_EN_AR_LIMITS_KEY),
    )

    val ids: List<String> = ordered.map { it.id }

    fun byId(id: String?): LabTask? = ordered.firstOrNull { it.id == id }
}
