package app.sirrak.feature.voice

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.sirrak.core.design.SettingsDivider
import app.sirrak.core.design.SettingsNote
import app.sirrak.core.design.SettingsRow
import app.sirrak.core.design.headingSemantics
import app.sirrak.core.design.statusLiveRegion
import app.sirrak.core.speech.SpeechInstallState
import app.sirrak.core.speech.SpeechModelVariant

/**
 * The "Add a speech model" sheet: a source chooser first, then one pane per network source. It is
 * pure Compose over [SpeechAcquisitionController]: every network call, parse and plan lives in the
 * controller (unit-tested), and every sentence is a string resource, so the sheet can be previewed in
 * any state without network or storage.
 *
 * "From files" is the old picker; it closes the sheet and lets the caller launch SAF. The two network
 * panes stay disabled until the host wires [app.sirrak.core.speech.SpeechModelSourceHost] and
 * [app.sirrak.core.speech.SpeechModelInstaller] (the controller then reports
 * "source unavailable" instead of pretending).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SpeechSourceSheet(
    controller: SpeechAcquisitionController,
    state: SpeechAcquisitionUiState,
    onPickFiles: () -> Unit,
) {
    if (!state.open) return
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = { if (!state.installing) controller.close() },
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            when (state.option) {
                null -> SourceChooser(controller = controller, onPickFiles = onPickFiles)
                SpeechSourceOption.FILE -> SourceChooser(controller = controller, onPickFiles = onPickFiles)
                SpeechSourceOption.HUGGING_FACE -> HuggingFacePane(controller = controller, state = state)
                SpeechSourceOption.LINK -> LinkPane(controller = controller, state = state)
            }
            if (!state.installing) {
                Spacer(Modifier.height(8.dp))
                TextButton(
                    onClick = { controller.close() },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.dictation_dismiss))
                }
            }
        }
    }
}

@Composable
private fun SourceChooser(controller: SpeechAcquisitionController, onPickFiles: () -> Unit) {
    SheetTitle(
        title = stringResource(R.string.dictation_source_title),
        body = stringResource(R.string.dictation_source_prompt),
    )
    SettingsRow(
        label = stringResource(R.string.dictation_source_file),
        value = stringResource(R.string.dictation_source_file_hint),
        onClick = {
            controller.close()
            onPickFiles()
        },
    )
    SettingsDivider()
    SettingsRow(
        label = stringResource(R.string.dictation_source_huggingface),
        value = stringResource(R.string.dictation_source_huggingface_hint),
        onClick = { controller.choose(SpeechSourceOption.HUGGING_FACE) },
    )
    SettingsDivider()
    SettingsRow(
        label = stringResource(R.string.dictation_source_link),
        value = stringResource(R.string.dictation_source_link_hint),
        onClick = { controller.choose(SpeechSourceOption.LINK) },
    )
    SettingsNote(stringResource(R.string.dictation_source_privacy_note))
}

@Composable
private fun HuggingFacePane(controller: SpeechAcquisitionController, state: SpeechAcquisitionUiState) {
    SheetTitle(
        title = stringResource(R.string.dictation_source_hf_title),
        body = stringResource(R.string.dictation_source_hf_body),
    )
    OutlinedTextField(
        value = state.repoText,
        onValueChange = controller::setRepoText,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        label = { Text(stringResource(R.string.dictation_source_hf_label)) },
        placeholder = { Text(stringResource(R.string.dictation_source_hf_placeholder)) },
        singleLine = true,
        enabled = !state.busy,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
    )
    PaneActions(
        controller = controller,
        busy = state.busy,
        hasInput = state.repoText.isNotBlank(),
    )
    PaneStatus(controller = controller, state = state)
}

@Composable
private fun LinkPane(controller: SpeechAcquisitionController, state: SpeechAcquisitionUiState) {
    SheetTitle(
        title = stringResource(R.string.dictation_source_link_title),
        body = stringResource(R.string.dictation_source_link_body),
    )
    OutlinedTextField(
        value = state.linkText,
        onValueChange = controller::setLinkText,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        label = { Text(stringResource(R.string.dictation_source_link_label)) },
        placeholder = { Text(stringResource(R.string.dictation_source_link_placeholder)) },
        singleLine = true,
        enabled = !state.busy,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
    )
    PaneActions(
        controller = controller,
        busy = state.busy,
        hasInput = state.linkText.isNotBlank(),
    )
    PaneStatus(controller = controller, state = state)
}

@Composable
private fun SheetTitle(title: String, body: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(top = 8.dp, bottom = 6.dp).headingSemantics(),
    )
    Text(
        text = body,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 12.dp),
    )
}

@Composable
private fun PaneActions(controller: SpeechAcquisitionController, busy: Boolean, hasInput: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Button(onClick = { controller.check() }, enabled = !busy && hasInput) {
            Text(stringResource(R.string.dictation_source_check))
        }
        TextButton(onClick = { controller.back() }, enabled = !busy) {
            Text(stringResource(R.string.dictation_source_back))
        }
    }
}

@Composable
private fun PaneStatus(controller: SpeechAcquisitionController, state: SpeechAcquisitionUiState) {
    if (state.checking) {
        PendingLine(stringResource(R.string.dictation_source_checking))
        LinearProgressIndicator(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        )
    }
    if (!state.checking && state.variants.isNotEmpty()) {
        VariantsSection(controller = controller, state = state)
    }
    if (state.installing) {
        Spacer(Modifier.height(8.dp))
        InstallProgress(progress = state.progress)
        TextButton(
            onClick = { controller.cancelInstall() },
            modifier = Modifier.padding(start = 8.dp),
        ) {
            Text(stringResource(R.string.dictation_source_cancel_install))
        }
    }
    state.error?.let { reason ->
        SettingsNote(
            text = speechReasonLabel(reason),
            modifier = Modifier.statusLiveRegion(),
        )
    }
}

@Composable
private fun VariantsSection(controller: SpeechAcquisitionController, state: SpeechAcquisitionUiState) {
    Text(
        text = stringResource(R.string.dictation_source_variants_title),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(top = 12.dp, bottom = 2.dp).headingSemantics(),
    )
    state.sourceLabel?.let { label ->
        SettingsNote(stringResource(R.string.dictation_source_variants_from, label))
    }
    state.variants.forEachIndexed { index, variant ->
        if (index > 0) SettingsDivider()
        VariantRow(
            variant = variant,
            enabled = !state.busy,
            onInstall = { controller.install(variant) },
        )
    }
    if (state.variants.any { it.installable }) {
        SettingsNote(stringResource(R.string.dictation_source_choose_variant))
    }
}

@Composable
private fun VariantRow(
    variant: SpeechModelVariant,
    enabled: Boolean,
    onInstall: () -> Unit,
) {
    val precision = variant.precision ?: stringResource(R.string.dictation_source_precision_unknown)
    val base = variant.baseName.ifBlank { "whisper" }
    val label = stringResource(R.string.dictation_source_variant_name, base, precision)
    val detail = if (variant.installable) {
        stringResource(
            R.string.dictation_source_variant_detail,
            variant.fileCount,
            variant.totalSizeLabel,
        )
    } else {
        stringResource(R.string.dictation_source_variant_too_large)
    }
    val onClick: (() -> Unit)? = if (variant.installable && enabled) {
        onInstall
    } else {
        null
    }
    SettingsRow(label = label, value = detail, onClick = onClick)
}

@Composable
private fun InstallProgress(progress: SpeechInstallState) {
    when (progress) {
        is SpeechInstallState.Downloading -> {
            val text = if (progress.totalBytes > 0) {
                val percent = (progress.receivedBytes * 100 / progress.totalBytes)
                    .coerceIn(0L, 100L)
                    .toInt()
                stringResource(R.string.dictation_source_downloading_percent, percent)
            } else {
                stringResource(R.string.dictation_source_downloading, progress.fileName)
            }
            PendingLine(text)
            if (progress.totalBytes > 0) {
                LinearProgressIndicator(
                    progress = {
                        (progress.receivedBytes.toFloat() / progress.totalBytes.toFloat())
                            .coerceIn(0f, 1f)
                    },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                )
            } else {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp))
            }
        }
        is SpeechInstallState.Verifying -> InstallLine(stringResource(R.string.dictation_source_verifying))
        SpeechInstallState.Installing -> InstallLine(stringResource(R.string.dictation_source_installing))
        is SpeechInstallState.Failed -> SettingsNote(speechReasonLabel(progress.reason))
        is SpeechInstallState.Done -> InstallLine(stringResource(R.string.dictation_source_done))
        SpeechInstallState.Idle -> InstallLine(stringResource(R.string.dictation_source_installing))
    }
}

@Composable
private fun PendingLine(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .statusLiveRegion(),
    )
}

@Composable
private fun InstallLine(text: String) = PendingLine(text)
