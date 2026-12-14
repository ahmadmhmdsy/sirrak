package app.sirrak.feature.lab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sirrak.core.design.AnnounceOnce
import app.sirrak.core.design.PageScaffold
import app.sirrak.core.design.statusLiveRegion
import app.sirrak.core.lab.LabDraft
import app.sirrak.core.lab.LabDraftKind
import app.sirrak.core.lab.LabDraftStatus
import app.sirrak.core.lab.LabRunService
import app.sirrak.core.lab.LabTextFailure
import app.sirrak.core.lab.LabTextRules
import app.sirrak.core.lab.LabTextTask
import app.sirrak.core.runtime.EngineStatus
import androidx.annotation.StringRes

/** Test tags shared with the device test, so a UI check names the same field the reader types in. */
internal const val LAB_TEXT_INPUT_FIELD_TAG = "lab_text_input"
internal const val LAB_TEXT_RESULT_FIELD_TAG = "lab_text_result"

/**
 * 2.5.0: the shared page of the two text tasks (Arabic tashkeel and English-to-Arabic translation).
 * One page, because the two differ only in copy, the request and the input direction; the state,
 * the model gate, the stop and the editable result are the same contract as the OCR and audio pages.
 *
 * The task is the chat model's judgement, not a deterministic rule, so the page never hides a poor
 * result behind a "success" style: the result is text the reader edits, copies or discards, and the
 * limits line says so before the first run.
 */
@Composable
fun LabTextScreen(
    task: LabTextTask,
    runs: LabRunService,
    engineStatus: EngineStatus,
    onBack: () -> Unit,
    onOpenLibrary: () -> Unit,
    modifier: Modifier = Modifier,
    // Device-test seam: a UI test hands the field its text without depending on the IME.
    initialText: String? = null,
) {
    val shareTitle = stringResource(R.string.lab_result_share_title)
    val liveDrafts by runs.drafts.collectAsStateWithLifecycle()
    var input by rememberSaveable(task) { mutableStateOf(initialText ?: "") }
    var activeId by rememberSaveable { mutableStateOf<String?>(null) }
    var editorText by rememberSaveable { mutableStateOf("") }
    var localFailure by rememberSaveable { mutableStateOf<String?>(null) }

    val draft: LabDraft? = activeId?.let { id -> liveDrafts.firstOrNull { it.id == id } }
    val running = draft?.status == LabDraftStatus.RUNNING
    val textKind = task.draftKind()
    // P1-I-1: the page promises the run continues after leaving; reopening it must therefore find
    // that run, not compose a blank Idle page while the app-scoped job is still generating. A run of
    // the other text task also attaches, so the reader gets its Stop instead of a second engine job.
    LaunchedEffect(liveDrafts, task) {
        if (activeId == null) {
            val live = liveDrafts.firstOrNull {
                it.status == LabDraftStatus.RUNNING && it.kind.isTextTask()
            }
            if (live != null) {
                activeId = live.id
                if (input.isEmpty() && live.source != null) input = live.source!!
            }
        }
    }
    val foreignRunning = running && draft?.kind != textKind

    // The result is the draft, not a composition variable: leaving the page and reopening the task
    // list must show the same text, and a rotation must not lose an edit (J-P0-2's rule for OCR/audio).
    LaunchedEffect(draft?.id, draft?.status) {
        if (draft?.status == LabDraftStatus.DONE && editorText.isEmpty()) {
            editorText = draft.text
        }
    }

    val failure: LabTextFailure? = localFailure
        ?.let { id -> LabTextFailure.entries.firstOrNull { it.id == id } }
        ?: draft?.failureId?.let { id -> LabTextFailure.entries.firstOrNull { it.id == id } }

    val announcement = when {
        running -> stringResource(R.string.lab_text_working)
        draft?.status == LabDraftStatus.DONE -> stringResource(R.string.lab_text_announce_done)
        failure != null -> stringResource(LabTextStrings.failure(failure))
        else -> null
    }
    announcement?.let { AnnounceOnce(it) }

    fun start() {
        val validated = LabTextRules.validate(input)
        localFailure = validated?.id
        if (validated != null) return
        editorText = ""
        activeId = when (task) {
            LabTextTask.TASHKEEL -> runs.startTashkeel(input)
            LabTextTask.TRANSLATE_EN_AR -> runs.startTranslation(input)
        }
    }

    PageScaffold(
        title = stringResource(LabCopy.title(task.taskId)),
        onBack = onBack,
        backContentDescription = stringResource(R.string.lab_back),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(LabCopy.summary(task.taskId)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (engineStatus !is EngineStatus.Ready) {
                EngineGate(onOpenLibrary = onOpenLibrary)
            } else {
                if (foreignRunning) {
                    Text(
                        text = stringResource(R.string.lab_text_other_running),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.statusLiveRegion(),
                    )
                }
                TaskBody(
                    task = task,
                    input = input,
                    onInputChange = {
                        input = it
                        localFailure = null
                    },
                    running = running,
                    editorText = editorText,
                    shareTitle = shareTitle,
                    onEditorChange = { text ->
                        editorText = text
                        draft?.id?.let { id -> runs.updateText(id, text) }
                    },
                    failure = failure,
                    done = draft?.status == LabDraftStatus.DONE,
                    stopped = draft?.status == LabDraftStatus.INTERRUPTED || draft?.status == LabDraftStatus.CANCELLED,
                    onStart = ::start,
                    onStop = { draft?.id?.let(runs::cancel) },
                )
            }
        }
    }
}

private fun LabTextTask.draftKind(): LabDraftKind = when (this) {
    LabTextTask.TASHKEEL -> LabDraftKind.TASHKEEL
    LabTextTask.TRANSLATE_EN_AR -> LabDraftKind.TRANSLATION
}

private fun LabDraftKind.isTextTask(): Boolean =
    this == LabDraftKind.TASHKEEL || this == LabDraftKind.TRANSLATION

@Composable
private fun EngineGate(onOpenLibrary: () -> Unit) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.lab_text_needs_model),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.statusLiveRegion(),
            )
            OutlinedButton(onClick = onOpenLibrary) {
                Text(stringResource(R.string.lab_text_open_library))
            }
        }
    }
}

@Composable
private fun TaskBody(
    task: LabTextTask,
    input: String,
    onInputChange: (String) -> Unit,
    running: Boolean,
    editorText: String,
    shareTitle: String,
    onEditorChange: (String) -> Unit,
    failure: LabTextFailure?,
    done: Boolean,
    stopped: Boolean,
    onStart: () -> Unit,
    onStop: () -> Unit,
) {
    val tooLong = input.length > LabTextRules.MAX_INPUT_CHARS
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = input,
                onValueChange = onInputChange,
                modifier = Modifier.fillMaxWidth().testTag(LAB_TEXT_INPUT_FIELD_TAG),
                enabled = !running,
                minLines = 4,
                maxLines = 12,
                isError = tooLong,
                textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
                label = { Text(stringResource(LabTextStrings.inputLabel(task))) },
                placeholder = { Text(stringResource(LabTextStrings.inputHint(task))) },
                supportingText = {
                    Text(
                        text = stringResource(
                            R.string.lab_text_counter,
                            input.length,
                            LabTextRules.MAX_INPUT_CHARS,
                        ),
                        color = if (tooLong) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                },
            )
            Text(
                text = stringResource(LabCopy.limits(task.taskId), LabTextRules.MAX_INPUT_CHARS),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (running) {
                    Button(onClick = onStop) {
                        Text(stringResource(R.string.lab_text_stop))
                    }
                } else {
                    Button(onClick = onStart, enabled = input.isNotBlank() && !tooLong) {
                        Text(stringResource(LabTextStrings.runLabel(task)))
                    }
                }
            }

            if (running) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.size(12.dp))
                    Text(
                        text = stringResource(R.string.lab_text_working),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.statusLiveRegion(),
                    )
                }
                Text(
                    text = stringResource(R.string.lab_text_working_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (failure != null) {
                Text(
                    text = stringResource(LabTextStrings.failure(failure)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.statusLiveRegion(),
                )
            } else if (stopped) {
                Text(
                    text = stringResource(R.string.lab_text_stopped),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.statusLiveRegion(),
                )
            }

            if (done) {
                LabResultEditor(
                    value = editorText,
                    onValueChange = onEditorChange,
                )
                LabResultActions(text = editorText, shareTitle = shareTitle)
            }
        }
    }
}

/** Failure ids are data on the draft; this is the one place they become localised text. */
private object LabTextStrings {
    @StringRes
    fun failure(failure: LabTextFailure): Int = when (failure) {
        LabTextFailure.EMPTY_INPUT -> R.string.lab_text_failure_empty_input
        LabTextFailure.INPUT_TOO_LONG -> R.string.lab_text_failure_too_long
        LabTextFailure.MODEL_NOT_READY -> R.string.lab_text_failure_model_not_ready
        LabTextFailure.NO_OUTPUT -> R.string.lab_text_failure_no_output
        LabTextFailure.ENGINE_FAILED -> R.string.lab_text_failure_engine
    }

    @StringRes
    fun inputLabel(task: LabTextTask): Int = when (task) {
        LabTextTask.TASHKEEL -> R.string.lab_text_input_label_tashkeel
        LabTextTask.TRANSLATE_EN_AR -> R.string.lab_text_input_label_translate
    }

    @StringRes
    fun inputHint(task: LabTextTask): Int = when (task) {
        LabTextTask.TASHKEEL -> R.string.lab_text_input_hint_tashkeel
        LabTextTask.TRANSLATE_EN_AR -> R.string.lab_text_input_hint_translate
    }

    @StringRes
    fun runLabel(task: LabTextTask): Int = when (task) {
        LabTextTask.TASHKEEL -> R.string.lab_text_run_tashkeel
        LabTextTask.TRANSLATE_EN_AR -> R.string.lab_text_run_translate
    }
}
