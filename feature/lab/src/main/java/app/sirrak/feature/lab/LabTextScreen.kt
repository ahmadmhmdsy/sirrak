package app.sirrak.feature.lab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sirrak.core.design.AnnounceOnce
import app.sirrak.core.design.PageScaffold
import app.sirrak.core.design.SirrakFormat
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
    var pasteEmpty by rememberSaveable { mutableStateOf(false) }

    val draft: LabDraft? = activeId?.let { id -> liveDrafts.firstOrNull { it.id == id } }
    val running = draft?.status == LabDraftStatus.RUNNING
    val textKind = task.draftKind()
    // P1-I-1: the page promises the run continues after leaving; reopening it must therefore find
    // that run, not compose a blank Idle page while the app-scoped job is still generating. A run of
    // the other text task also attaches, so the reader gets its Stop instead of a second engine job.
    // P2-I-9: when no run is live, the newest stored finished result of this task opens again in
    // the editor, with the text the reader submitted; a result is never read-only after a restart.
    LaunchedEffect(liveDrafts, task) {
        if (activeId == null) {
            val attach = LabAttachRules.attach(liveDrafts, LabAttachRules.textKinds, textKind)
            if (attach != null) {
                activeId = attach.id
                if (input.isEmpty() && attach.source != null) input = attach.source!!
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
                .padding(
                    start = LabPageRhythm.horizontal,
                    end = LabPageRhythm.horizontal,
                    top = LabPageRhythm.top,
                    bottom = LabPageRhythm.bottom,
                ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(LabCopy.summary(task.taskId)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // UI-8: the gate names the real state (not loaded, loading, couldn't load) instead of
            // calling every non-ready engine "needs a model".
            val gateMessage = LabTextGate.message(engineStatus)
            if (gateMessage != null) {
                EngineGate(
                    messageRes = gateMessage,
                    onOpenLibrary = if (LabTextGate.offersLibrary(engineStatus)) onOpenLibrary else null,
                )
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
                        pasteEmpty = false
                    },
                    pasteEmpty = pasteEmpty,
                    onPasteEmpty = { pasteEmpty = true },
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
private fun EngineGate(@StringRes messageRes: Int, onOpenLibrary: (() -> Unit)?) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(messageRes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.statusLiveRegion(),
            )
            if (onOpenLibrary != null) {
                OutlinedButton(onClick = onOpenLibrary) {
                    Text(stringResource(R.string.lab_text_open_library))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaskBody(
    task: LabTextTask,
    input: String,
    onInputChange: (String) -> Unit,
    pasteEmpty: Boolean,
    onPasteEmpty: () -> Unit,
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
    val clipboard = LocalClipboardManager.current
    val sampleText = stringResource(LabTextStrings.sampleRes(task))
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = input,
            onValueChange = onInputChange,
            modifier = Modifier.fillMaxWidth().testTag(LAB_TEXT_INPUT_FIELD_TAG),
            enabled = !running,
            minLines = 4,
            maxLines = 12,
            isError = tooLong,
            // P2-02: no forced RTL provider here. The shell is right-to-left already; the field keeps
            // its own content direction, so an English sentence starts on the left while the Arabic
            // label stays on the right.
            textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
            label = { Text(stringResource(LabTextStrings.inputLabel(task))) },
            placeholder = { Text(stringResource(LabTextStrings.inputHint(task))) },
            supportingText = {
                Text(
                    // P2-07: the counter's numbers are ASCII digits in both locales.
                    text = stringResource(
                        R.string.lab_text_counter,
                        SirrakFormat.count(input.length.toLong()),
                        SirrakFormat.count(LabTextRules.MAX_INPUT_CHARS.toLong()),
                    ),
                    color = if (tooLong) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            },
        )
        // V-14: the empty field offers a sample line and a paste shortcut, so the first run needs no
        // typing and no trip out of the app. Both disappear as soon as there is text to keep.
        if (input.isEmpty() && !running) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = { onInputChange(sampleText) },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.lab_text_sample_action))
                }
                TextButton(
                    onClick = {
                        val pasted = clipboard.getText()?.text?.trim().orEmpty()
                        if (pasted.isEmpty()) onPasteEmpty() else onInputChange(pasted)
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.lab_text_paste_action))
                }
            }
        }
        if (pasteEmpty) {
            LabNotice(text = stringResource(R.string.lab_text_paste_empty))
        }
        Text(
            text = stringResource(
                LabCopy.limits(task.taskId),
                SirrakFormat.count(LabTextRules.MAX_INPUT_CHARS.toLong()),
            ),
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

    @StringRes
    fun sampleRes(task: LabTextTask): Int = LabTextSample.sampleRes(task)
}
