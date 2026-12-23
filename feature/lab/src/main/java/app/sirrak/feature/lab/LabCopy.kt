package app.sirrak.feature.lab

import androidx.annotation.StringRes
import app.sirrak.core.lab.LabDraftKind
import app.sirrak.core.lab.LabTasks

/**
 * Maps the registry's stable copy keys to this module's string resources. :core:lab may not name an
 * Android R class, so the mapping lives here and [LabCopyTest] proves every registered task has one.
 */
internal object LabCopy {

    /** The registry task id a draft of [kind] belongs to, for titles in rows and dialogs. */
    fun taskId(kind: LabDraftKind): String = when (kind) {
        LabDraftKind.OCR -> LabTasks.OCR_ID
        LabDraftKind.AUDIO -> LabTasks.AUDIO_TRANSCRIBE_ID
        LabDraftKind.TASHKEEL -> LabTasks.TASHKEEL_ID
        LabDraftKind.TRANSLATION -> LabTasks.TRANSLATE_EN_AR_ID
    }

    @StringRes
    fun title(taskId: String): Int = when (taskId) {
        LabTasks.OCR_ID -> R.string.lab_task_ocr_title
        LabTasks.AUDIO_TRANSCRIBE_ID -> R.string.lab_task_audio_title
        LabTasks.TASHKEEL_ID -> R.string.lab_task_tashkeel_title
        LabTasks.TRANSLATE_EN_AR_ID -> R.string.lab_task_translate_title
        else -> error("no title mapping for Lab task " + taskId)
    }

    @StringRes
    fun summary(taskId: String): Int = when (taskId) {
        LabTasks.OCR_ID -> R.string.lab_task_ocr_summary
        LabTasks.AUDIO_TRANSCRIBE_ID -> R.string.lab_task_audio_summary
        LabTasks.TASHKEEL_ID -> R.string.lab_task_tashkeel_summary
        LabTasks.TRANSLATE_EN_AR_ID -> R.string.lab_task_translate_summary
        else -> error("no summary mapping for Lab task " + taskId)
    }

    @StringRes
    fun limits(taskId: String): Int = when (taskId) {
        LabTasks.OCR_ID -> R.string.lab_task_ocr_limits
        LabTasks.AUDIO_TRANSCRIBE_ID -> R.string.lab_task_audio_limits
        LabTasks.TASHKEEL_ID -> R.string.lab_task_tashkeel_limits
        LabTasks.TRANSLATE_EN_AR_ID -> R.string.lab_task_translate_limits
        else -> error("no limits mapping for Lab task " + taskId)
    }
}
