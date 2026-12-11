package app.sirrak.feature.voice

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sirrak.core.design.SettingsChoiceRow
import app.sirrak.core.design.SettingsDivider
import app.sirrak.core.design.SettingsNote
import app.sirrak.core.design.SettingsRow
import app.sirrak.core.design.SettingsSection
import app.sirrak.core.design.statusLiveRegion
import app.sirrak.core.speech.DictationLanguage
import app.sirrak.core.speech.DictationMode
import app.sirrak.core.speech.DictationSettings
import app.sirrak.core.speech.SpeechImportException
import app.sirrak.core.speech.SpeechModel
import app.sirrak.core.speech.SpeechModelInstaller
import app.sirrak.core.speech.SpeechModelSourceHost
import app.sirrak.core.speech.SpeechModelStore
import app.sirrak.core.speech.SpeechReasons
import app.sirrak.core.speech.TranscriptionEngine
import app.sirrak.core.speech.TranscriptionStatus
import kotlinx.coroutines.launch

/**
 * Settings > Dictation. The Whisper weights are user-imported (never bundled), so this card is the
 * whole lifecycle: import a trio, pick which model is active, delete one, choose language and
 * interaction mode. Everything is data: the installed list comes from the store, the labels from
 * stable ids, and failures from stable reason codes.
 */
@Composable
fun VoiceSettingsSection(
    engine: TranscriptionEngine,
    models: SpeechModelStore,
    settings: DictationSettings,
    modifier: Modifier = Modifier,
    installer: SpeechModelInstaller? = null,
    sources: SpeechModelSourceHost? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val acquisition = remember(sources, installer, scope) {
        SpeechAcquisitionController(sources = sources, installer = installer, scope = scope)
    }
    val acquisitionState by acquisition.state.collectAsStateWithLifecycle()
    val installed by models.models.collectAsStateWithLifecycle()
    val selected by models.selected.collectAsStateWithLifecycle()
    val engineStatus by engine.status.collectAsStateWithLifecycle()
    val language by settings.language.collectAsStateWithLifecycle()
    val mode by settings.mode.collectAsStateWithLifecycle()
    var busy by remember { mutableStateOf(false) }
    // SC-N-03: a failed engine load is retried from this card instead of requiring a delete and
    // re-import of the model; the retry is a write like an import, so it shares the busy rule.
    var retrying by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<SpeechModel?>(null) }
    // One busy rule for the file import, the source sheet and the engine retry: all write state.
    val busyAny = busy || retrying || acquisitionState.installing
    val engineFailed = engineStatus == TranscriptionStatus.FAILED

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        // F-08: cancelling the picker is an intentional no-op, not an import failure. The empty
        // result is the same for a cancel and for a provider returning nothing, so silence loses
        // nothing; a chosen-but-unreadable file still has its own failure note below.
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val files = SpeechFilePicker.filesFrom(context, uris)
        if (files.isEmpty()) {
            failure = SpeechReasons.IMPORT_FAILED
            return@rememberLauncherForActivityResult
        }
        busy = true
        failure = null
        scope.launch {
            val result = models.import(files)
            busy = false
            result.exceptionOrNull()?.let { error ->
                failure = (error as? SpeechImportException)?.reason ?: SpeechReasons.IMPORT_FAILED
            }
        }
    }

    Column(modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
        SettingsSection(title = stringResource(R.string.dictation_section_title)) {
            SettingsRow(
                label = stringResource(R.string.dictation_status),
                value = engineStatusLabel(engineStatus, busyAny, hasModel = selected != null),
            )
            SettingsRow(
                label = stringResource(R.string.dictation_model),
                value = selected?.displayName ?: stringResource(R.string.dictation_no_model),
            )
            selected?.let { model ->
                SettingsRow(
                    label = stringResource(R.string.dictation_size),
                    value = model.sizeLabel,
                )
            }
            SettingsDivider()
            SettingsRow(
                label = stringResource(R.string.dictation_add_model),
                onClick = { acquisition.open() },
                enabled = !busyAny,
            )
            if (installed.isNotEmpty()) {
                SettingsDivider()
                installed.forEach { model ->
                    SettingsRow(
                        label = model.displayName,
                        value = if (selected?.id == model.id) {
                            stringResource(R.string.dictation_selected)
                        } else {
                            model.sizeLabel
                        },
                        onClick = { models.select(model.id) },
                        enabled = !busyAny,
                        trailing = {
                            IconButton(
                                onClick = { pendingDelete = model },
                                enabled = !busyAny,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Delete,
                                    contentDescription = stringResource(R.string.dictation_remove),
                                )
                            }
                        },
                    )
                }
            }
            SettingsDivider()
            SettingsChoiceRow(
                label = stringResource(R.string.dictation_language),
                options = listOf(
                    stringResource(R.string.dictation_language_auto),
                    stringResource(R.string.dictation_language_arabic),
                    stringResource(R.string.dictation_language_english),
                ),
                selectedIndex = DictationLanguage.entries.indexOf(language),
                onSelect = { index -> settings.setLanguage(DictationLanguage.entries[index]) },
            )
            SettingsDivider()
            SettingsChoiceRow(
                label = stringResource(R.string.dictation_mode),
                options = listOf(
                    stringResource(R.string.dictation_mode_toggle),
                    stringResource(R.string.dictation_mode_hold),
                ),
                selectedIndex = DictationMode.entries.indexOf(mode),
                onSelect = { index -> settings.setMode(DictationMode.entries[index]) },
            )
            if (engineFailed && selected != null) {
                // SC-N-03: the status word "couldn't load" was the end of the road. Say what failed,
                // say what to check, and offer the retry that the engine already supports.
                SettingsDivider()
                SettingsNote(
                    text = stringResource(R.string.dictation_reason_engine_load),
                    modifier = Modifier.statusLiveRegion(),
                )
                SettingsRow(
                    label = stringResource(R.string.dictation_retry_load),
                    onClick = {
                        val model = selected ?: return@SettingsRow
                        retrying = true
                        failure = null
                        scope.launch {
                            runCatching { engine.load(model, language) }
                            retrying = false
                        }
                    },
                    enabled = !busyAny,
                )
            }
            SettingsNote(stringResource(R.string.dictation_note))
            if (busy || retrying) SettingsNote(stringResource(R.string.dictation_working))
            failure?.let { reason -> SettingsNote(speechReasonLabel(reason)) }
        }
    }

    SpeechSourceSheet(
        controller = acquisition,
        state = acquisitionState,
        onPickFiles = { if (!busyAny) picker.launch(arrayOf("*/*")) },
    )

    pendingDelete?.let { model ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.dictation_remove_title)) },
            text = { Text(stringResource(R.string.dictation_remove_message, model.displayName)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDelete = null
                        if (selected?.id == model.id) engine.unload()
                        models.delete(model)
                    },
                ) { Text(stringResource(R.string.dictation_remove)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.dictation_action_cancel))
                }
            },
        )
    }
}

@Composable
private fun engineStatusLabel(
    status: TranscriptionStatus,
    busy: Boolean,
    hasModel: Boolean,
): String = when {
    busy -> stringResource(R.string.dictation_status_working)
    status == TranscriptionStatus.READY -> stringResource(R.string.dictation_status_ready)
    status == TranscriptionStatus.LOADING -> stringResource(R.string.dictation_status_loading)
    status == TranscriptionStatus.FAILED -> stringResource(R.string.dictation_status_failed)
    // An installed model that the engine has not opened yet is not "missing": the old bare
    // "not loaded" read as if nothing were installed. Say what happens next instead.
    hasModel -> stringResource(R.string.dictation_status_installed)
    else -> stringResource(R.string.dictation_status_unloaded)
}
