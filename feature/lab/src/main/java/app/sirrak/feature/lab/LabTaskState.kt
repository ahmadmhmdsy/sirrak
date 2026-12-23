package app.sirrak.feature.lab

import androidx.annotation.StringRes
import app.sirrak.core.design.PillTone
import app.sirrak.core.lab.LabAudioAvailability
import app.sirrak.core.lab.LabAudioFailure
import app.sirrak.core.lab.LabDraft
import app.sirrak.core.lab.LabDraftKind
import app.sirrak.core.lab.LabDraftStatus
import app.sirrak.core.lab.LabOcrFailure
import app.sirrak.core.lab.LabOcrPackageFailure
import app.sirrak.core.lab.LabOcrPackageState
import app.sirrak.core.lab.LabTasks
import app.sirrak.core.lab.LabTextFailure
import app.sirrak.core.lab.LabTextTask
import app.sirrak.core.runtime.EngineStatus
import androidx.compose.ui.unit.dp

/**
 * UI-8: the five truthful readiness states a Lab task row can show. One enum holds the word and its
 * tone, so "loading" and "missing" can never collapse into the same pill again (P2-I-11).
 */
internal enum class LabReadiness(@StringRes val labelRes: Int, val tone: PillTone) {
    READY(R.string.lab_ready, PillTone.OK),
    LOADING(R.string.lab_loading, PillTone.NEUTRAL),
    FAILED(R.string.lab_load_failed, PillTone.BLOCK),
    NEEDS_MODEL(R.string.lab_needs_model, PillTone.WARN),
    NEEDS_ENGINE(R.string.lab_needs_engine, PillTone.WARN),
}

/** Pure mapping from the engine's own state to a Lab task's pill; the row never guesses. */
internal object LabReadinessRules {

    fun of(taskId: String, engineStatus: EngineStatus, audio: LabAudioAvailability): LabReadiness =
        when (taskId) {
            // The built-in Tesseract engine is bundled and always there; the optional Nano package
            // changes which engine is tried first, not whether the task can run.
            LabTasks.OCR_ID -> LabReadiness.READY
            LabTasks.AUDIO_TRANSCRIBE_ID -> when (audio) {
                LabAudioAvailability.Ready -> LabReadiness.READY
                LabAudioAvailability.MissingModel -> LabReadiness.NEEDS_MODEL
                LabAudioAvailability.MissingEngine -> LabReadiness.NEEDS_ENGINE
            }
            LabTasks.TASHKEEL_ID, LabTasks.TRANSLATE_EN_AR_ID -> when (engineStatus) {
                is EngineStatus.Ready -> LabReadiness.READY
                is EngineStatus.Loading -> LabReadiness.LOADING
                is EngineStatus.Failed, is EngineStatus.OnHold -> LabReadiness.FAILED
                EngineStatus.Unloaded -> LabReadiness.NEEDS_MODEL
            }
            else -> error("no readiness mapping for Lab task " + taskId)
        }

    /**
     * UI-8 / P2-04: one announcement per changed row, naming the task and the new state. The first
     * snapshot (the screen opening) is silent, and an unchanged state never announces again.
     */
    fun announcements(
        previous: Map<String, LabReadiness>,
        current: Map<String, LabReadiness>,
        title: (String) -> String,
        state: (LabReadiness) -> String,
    ): List<String> = current.entries
        .filter { (taskId, now) -> previous[taskId]?.let { it != now } == true }
        .map { (taskId, now) -> title(taskId) + ": " + state(now) }
}

/**
 * UI-8 / P2-05: the reason a text task page cannot run yet and the way out of it. The gate names the
 * real state instead of calling every non-ready engine "needs a model"; the Library is a destination,
 * so the copy asks the reader to open the task again from the Lab rather than "come back here".
 */
internal object LabTextGate {

    @StringRes
    fun message(engineStatus: EngineStatus): Int? = when (engineStatus) {
        is EngineStatus.Ready -> null
        EngineStatus.Unloaded -> R.string.lab_text_needs_model
        is EngineStatus.Loading -> R.string.lab_text_engine_loading
        is EngineStatus.Failed, is EngineStatus.OnHold -> R.string.lab_text_engine_failed
    }

    /** The Library button is offered where the reader has something to do there. */
    fun offersLibrary(engineStatus: EngineStatus): Boolean = when (engineStatus) {
        is EngineStatus.Ready, is EngineStatus.Loading -> false
        EngineStatus.Unloaded, is EngineStatus.Failed, is EngineStatus.OnHold -> true
    }
}

/**
 * P2-I-5: the row, its dialog and the page name why a draft failed. Every stable failure id from
 * :core:lab maps to the existing sentence the task page already uses; an unknown id says only that
 * the work did not finish.
 *
 * The draft's kind selects the sentence, not the id alone: OCR and text tasks both use the id
 * `engine_failed` (OCR derives its ids from enum names, the text tasks were shipped with that
 * literal), and drafts stored under either task must keep reading as their own reason.
 */
internal object LabFailureCopy {

    @StringRes
    fun message(failureId: String?, kind: LabDraftKind): Int = when (kind) {
        LabDraftKind.OCR -> when (failureId) {
            LabOcrFailure.MODEL_MISSING.id -> R.string.lab_ocr_error_model
            LabOcrFailure.IMAGE_UNREADABLE.id -> R.string.lab_ocr_error_image
            LabOcrFailure.OUT_OF_MEMORY.id -> R.string.lab_ocr_error_memory
            LabOcrFailure.ENGINE_FAILED.id -> R.string.lab_ocr_error_engine
            LabOcrFailure.PROCESS_LOST.id -> R.string.lab_ocr_error_process_lost
            else -> R.string.lab_draft_failed
        }
        LabDraftKind.AUDIO -> when (failureId) {
            LabAudioFailure.UNSUPPORTED.id -> R.string.lab_audio_error_unsupported
            LabAudioFailure.TOO_LONG.id -> R.string.lab_audio_error_too_long
            LabAudioFailure.TOO_LARGE.id -> R.string.lab_audio_error_too_large
            LabAudioFailure.DECODE_FAILED.id -> R.string.lab_audio_error_decode
            LabAudioFailure.NO_SPEECH.id -> R.string.lab_audio_error_no_speech
            LabAudioFailure.FAILED.id -> R.string.lab_audio_error_failed
            LabAudioFailure.CANCELLED.id -> R.string.lab_audio_cancelled
            else -> R.string.lab_draft_failed
        }
        LabDraftKind.TASHKEEL, LabDraftKind.TRANSLATION -> when (failureId) {
            LabTextFailure.EMPTY_INPUT.id -> R.string.lab_text_failure_empty_input
            LabTextFailure.INPUT_TOO_LONG.id -> R.string.lab_text_failure_too_long
            LabTextFailure.MODEL_NOT_READY.id -> R.string.lab_text_failure_model_not_ready
            LabTextFailure.NO_OUTPUT.id -> R.string.lab_text_failure_no_output
            LabTextFailure.ENGINE_FAILED.id -> R.string.lab_text_failure_engine
            else -> R.string.lab_draft_failed
        }
    }
}

/**
 * P2-I-6: the source label follows the kind. A file is named by its last path segment and labelled
 * «الملف»; the text a text task was given is kept whole and labelled «النص» (never split at a "/").
 * The image of an OCR draft is never kept, so it has no source row.
 */
internal object LabDraftSourceCopy {

    @StringRes
    fun labelRes(kind: LabDraftKind): Int = when (kind) {
        LabDraftKind.AUDIO -> R.string.lab_draft_source
        LabDraftKind.TASHKEEL, LabDraftKind.TRANSLATION -> R.string.lab_draft_source_text
        LabDraftKind.OCR -> R.string.lab_draft_source
    }

    fun value(draft: LabDraft): String? = when (draft.kind) {
        LabDraftKind.OCR -> null
        LabDraftKind.AUDIO -> draft.source?.let { source -> source.substringAfterLast('/').ifBlank { source } }
        LabDraftKind.TASHKEEL, LabDraftKind.TRANSLATION -> draft.source?.trim()?.takeIf { it.isNotEmpty() }
    }
}

/** Sample line and clipboard shortcut offered by a text task before the field has any text (V-14). */
internal object LabTextSample {

    @StringRes
    fun sampleRes(task: LabTextTask): Int = when (task) {
        LabTextTask.TASHKEEL -> R.string.lab_text_sample_tashkeel
        LabTextTask.TRANSLATE_EN_AR -> R.string.lab_text_sample_translate
    }
}

/** P2-04: context for a draft row whose status changed; null when the row has not changed state. */
internal fun draftStatusAnnouncement(
    previous: LabDraftStatus?,
    current: LabDraftStatus,
    taskTitle: String,
    statusLabel: String,
): String? = if (previous != null && previous != current) taskTitle + ": " + statusLabel else null

/**
 * P1-I-1 / P2-I-9: which stored draft a task page reattaches to when it opens without an active run.
 * A live run always wins (so the page offers its Stop and cannot start a second job on the same
 * engine); otherwise the newest finished result of the page's own kind opens in the editor again.
 * A text page attaches to a live run of either text task (one engine, one Stop) but only to its own
 * stored results. The draft list is newest-first, so the first match is the newest.
 */
internal object LabAttachRules {

    fun attach(drafts: List<LabDraft>, runningKinds: Set<LabDraftKind>, doneKind: LabDraftKind): LabDraft? =
        drafts.firstOrNull { it.status == LabDraftStatus.RUNNING && it.kind in runningKinds }
            ?: drafts.firstOrNull { it.status == LabDraftStatus.DONE && it.kind == doneKind }

    val textKinds: Set<LabDraftKind> = setOf(LabDraftKind.TASHKEEL, LabDraftKind.TRANSLATION)
}

/**
 * P1-02 / P2-I-10: what the OCR engine block says after a package state change. The block is silent
 * on first open, speaks an install, a removal or a failure once, and shows the "cancelled, bytes
 * kept, the next attempt resumes" ruled row only when a transfer was actually cancelled — not when
 * the page opens on Absent and not when an installed engine is removed.
 */
internal object LabOcrEngineNotices {

    fun showsResumeNotice(previous: LabOcrPackageState?, current: LabOcrPackageState?): Boolean =
        current is LabOcrPackageState.Absent &&
            (previous is LabOcrPackageState.Downloading || previous is LabOcrPackageState.Verifying)

    fun notice(previous: LabOcrPackageState?, current: LabOcrPackageState?): LabOcrEngineNotice? = when {
        previous == null || current == null -> null
        current is LabOcrPackageState.Installed && previous !is LabOcrPackageState.Installed ->
            LabOcrEngineNotice.INSTALLED
        current is LabOcrPackageState.Absent && previous is LabOcrPackageState.Installed ->
            LabOcrEngineNotice.REMOVED
        current is LabOcrPackageState.Failed -> LabOcrEngineNotice.FAILED
        else -> null
    }
}

/** What the OCR engine block speaks once after a state change; the composable maps it to copy. */
internal enum class LabOcrEngineNotice { INSTALLED, REMOVED, FAILED }

/**
 * V-12: one page-body top rhythm with Settings. SettingsPageScaffold opens with 4 dp and its first
 * section adds 6 dp, so content starts 10 dp under the hairline; the Lab pages start at the same 10 dp.
 */
internal object LabPageRhythm {
    val horizontal = 20.dp
    val top = 10.dp
    val bottom = 14.dp
}
