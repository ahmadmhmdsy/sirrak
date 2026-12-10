package app.sirrak.feature.lab

import androidx.annotation.StringRes
import app.sirrak.core.lab.LabTasks

/**
 * Maps the registry's stable copy keys to this module's string resources. :core:lab may not name an
 * Android R class, so the mapping lives here and [LabCopyTest] proves every registered task has one.
 */
internal object LabCopy {

    @StringRes
    fun title(taskId: String): Int = when (taskId) {
        LabTasks.OCR_ID -> R.string.lab_task_ocr_title
        LabTasks.AUDIO_TRANSCRIBE_ID -> R.string.lab_task_audio_title
        else -> error("no title mapping for Lab task " + taskId)
    }

    @StringRes
    fun summary(taskId: String): Int = when (taskId) {
        LabTasks.OCR_ID -> R.string.lab_task_ocr_summary
        LabTasks.AUDIO_TRANSCRIBE_ID -> R.string.lab_task_audio_summary
        else -> error("no summary mapping for Lab task " + taskId)
    }

    @StringRes
    fun limits(taskId: String): Int = when (taskId) {
        LabTasks.OCR_ID -> R.string.lab_task_ocr_limits
        LabTasks.AUDIO_TRANSCRIBE_ID -> R.string.lab_task_audio_limits
        else -> error("no limits mapping for Lab task " + taskId)
    }
}
