package app.sirrak.feature.voice

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.sirrak.core.speech.SpeechReasons

/**
 * Stable speech/import reason codes -> localised sentences. One mapping for every surface (mic strip,
 * settings card, future onboarding), so a new engine failure is one line here and no screen can drift.
 */
@StringRes
fun speechReasonRes(reason: String?): Int = when (reason) {
    SpeechReasons.NO_MODEL -> R.string.dictation_reason_no_model
    SpeechReasons.ENGINE_LOAD_FAILED -> R.string.dictation_reason_engine_load
    SpeechReasons.NO_PERMISSION -> R.string.dictation_reason_no_permission
    SpeechReasons.RECORDER_UNAVAILABLE -> R.string.dictation_reason_recorder_unavailable
    SpeechReasons.RECORDING_FAILED -> R.string.dictation_reason_recording_failed
    SpeechReasons.RECORDING_TOO_SHORT -> R.string.dictation_reason_too_short
    SpeechReasons.NO_SPEECH -> R.string.dictation_reason_no_speech
    SpeechReasons.TRANSCRIPTION_FAILED -> R.string.dictation_reason_transcription_failed
    SpeechReasons.PROCESS_LOST -> R.string.dictation_reason_engine_stopped
    SpeechReasons.IMPORT_EMPTY -> R.string.dictation_reason_import_empty
    SpeechReasons.IMPORT_UNSUPPORTED_FILE -> R.string.dictation_reason_unsupported
    SpeechReasons.IMPORT_MISSING_ENCODER -> R.string.dictation_reason_missing_encoder
    SpeechReasons.IMPORT_MISSING_DECODER -> R.string.dictation_reason_missing_decoder
    SpeechReasons.IMPORT_MISSING_TOKENS -> R.string.dictation_reason_missing_tokens
    SpeechReasons.IMPORT_DUPLICATE_ROLE -> R.string.dictation_reason_duplicate_role
    SpeechReasons.IMPORT_TOO_LARGE -> R.string.dictation_reason_too_large

    // Acquisition sources (2.1.0): one reason code -> one sentence, whichever pane produced it.
    SpeechReasons.SOURCE_EMPTY -> R.string.dictation_reason_source_empty
    SpeechReasons.SOURCE_INVALID_URL -> R.string.dictation_reason_source_invalid_url
    SpeechReasons.SOURCE_UNSUPPORTED_SCHEME -> R.string.dictation_reason_source_unsupported_scheme
    SpeechReasons.SOURCE_UNSUPPORTED_ARCHIVE -> R.string.dictation_reason_source_unsupported_archive
    SpeechReasons.SOURCE_SINGLE_FILE -> R.string.dictation_reason_source_single_file
    SpeechReasons.SOURCE_NOT_ARCHIVE -> R.string.dictation_reason_source_not_archive
    SpeechReasons.SOURCE_HUGGINGFACE_IN_LINK -> R.string.dictation_reason_source_huggingface_in_link
    SpeechReasons.SOURCE_INVALID_REPO -> R.string.dictation_reason_source_invalid_repo
    SpeechReasons.SOURCE_REPO_NOT_FOUND -> R.string.dictation_reason_source_repo_not_found
    SpeechReasons.SOURCE_REPO_GATED -> R.string.dictation_reason_source_repo_gated
    SpeechReasons.SOURCE_NETWORK_FAILED -> R.string.dictation_reason_source_network_failed
    SpeechReasons.SOURCE_UNAVAILABLE -> R.string.dictation_reason_source_unavailable
    SpeechReasons.SOURCE_OFFLINE -> R.string.dictation_reason_source_offline
    SpeechReasons.SOURCE_METERED -> R.string.dictation_reason_source_metered
    SpeechReasons.SOURCE_LINK_NOT_FOUND -> R.string.dictation_reason_source_link_not_found
    SpeechReasons.SOURCE_NO_WHISPER_FILES -> R.string.dictation_reason_source_no_whisper_files
    SpeechReasons.SOURCE_MISSING_ENCODER -> R.string.dictation_reason_source_missing_encoder
    SpeechReasons.SOURCE_MISSING_DECODER -> R.string.dictation_reason_source_missing_decoder
    SpeechReasons.SOURCE_MISSING_TOKENS -> R.string.dictation_reason_source_missing_tokens
    SpeechReasons.SOURCE_AMBIGUOUS_TOKENS -> R.string.dictation_reason_source_ambiguous_tokens
    SpeechReasons.SOURCE_MIXED_PRECISION -> R.string.dictation_reason_source_mixed_precision
    SpeechReasons.SOURCE_DUPLICATE_ROLE -> R.string.dictation_reason_source_duplicate_role
    SpeechReasons.SOURCE_TOO_LARGE -> R.string.dictation_reason_source_too_large
    SpeechReasons.SOURCE_ARCHIVE_INVALID -> R.string.dictation_reason_source_archive_invalid
    SpeechReasons.SOURCE_ARCHIVE_EMPTY -> R.string.dictation_reason_source_archive_empty
    SpeechReasons.SOURCE_ARCHIVE_UNSAFE_PATH -> R.string.dictation_reason_source_archive_unsafe_path
    SpeechReasons.INSTALL_FAILED -> R.string.dictation_reason_install_failed

    else -> R.string.dictation_reason_generic
}

/** Compose convenience so a screen never hardcodes a speech error sentence. */
@Composable
fun speechReasonLabel(reason: String?): String = stringResource(speechReasonRes(reason))
