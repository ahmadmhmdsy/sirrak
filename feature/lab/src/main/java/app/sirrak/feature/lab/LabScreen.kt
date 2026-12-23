package app.sirrak.feature.lab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sirrak.core.design.AnnounceOnce
import app.sirrak.core.design.PillTone
import app.sirrak.core.design.ReadingColumn
import app.sirrak.core.design.ScreenHeader
import app.sirrak.core.design.SirrakFormat
import app.sirrak.core.design.bidiIsolated
import app.sirrak.core.design.headingSemantics
import app.sirrak.core.lab.LabAudioAvailability
import app.sirrak.core.lab.LabAudioLimits
import app.sirrak.core.lab.LabDraft
import app.sirrak.core.lab.LabDraftKind
import app.sirrak.core.lab.LabDraftRules
import app.sirrak.core.lab.LabDraftStatus
import app.sirrak.core.lab.LabTask
import app.sirrak.core.lab.LabTasks
import app.sirrak.core.lab.LabTextRules
import app.sirrak.core.runtime.EngineStatus

/**
 * The Lab root: a vertical list of complete tasks, not a grid, because Arabic task names are long and
 * 200 % text must wrap rather than clip (docs/69 §3.2). A card is the action; the honest limits are on
 * the card itself, and the footer names no future task.
 *
 * 2.2.5 (J-P0-2): below the cards, the last jobs the Lab ran are listed with the status they really
 * reached. A run belongs to the app, not to the page that started it, so a result (or an interrupted
 * job) is still here after back, rotation or a restart; a finished job's edited text is kept until the
 * reader discards it.
 */
@Composable
fun LabScreen(
    tasks: List<String>,
    onOpenTask: (String) -> Unit,
    modifier: Modifier = Modifier,
    // UI-8: the caller passes the engine's own state and the audio service's own availability, so a
    // row names the real readiness (ready, loading, couldn't load, needs a model, needs an engine)
    // instead of collapsing every non-ready case into one pill (P2-I-11).
    engineStatus: EngineStatus = EngineStatus.Unloaded,
    audioAvailability: LabAudioAvailability = LabAudioAvailability.MissingModel,
    drafts: List<LabDraft> = emptyList(),
    onDiscardDraft: (String) -> Unit = {},
    // P1-I-1: a run that survives navigation must be stoppable from the one surface that always
    // shows it, not only from a task page the reader may no longer have open.
    onStopDraft: (String) -> Unit = {},
) {
    val visible = LabTasks.ordered.filter { it.id in tasks }
    var pendingDiscard by remember { mutableStateOf<LabDraft?>(null) }
    var openDraft by remember { mutableStateOf<LabDraft?>(null) }
    val shareTitle = stringResource(R.string.lab_result_share_title)

    // UI-8: one announcement per readiness change, naming the task. The first snapshot is silent;
    // the pills themselves are not live regions (LabStatusPill), so nothing is spoken twice or bare.
    val readiness = visible.associate {
        it.id to LabReadinessRules.of(it.id, engineStatus, audioAvailability)
    }
    val taskTitles = visible.associate { it.id to stringResource(LabCopy.title(it.id)) }
    val stateLabels = LabReadiness.entries.associateWith { state -> stringResource(state.labelRes) }
    val shownReadiness = remember { mutableStateOf<Map<String, LabReadiness>>(emptyMap()) }
    val readinessChanges = LabReadinessRules.announcements(
        previous = shownReadiness.value,
        current = readiness,
        title = { taskId -> taskTitles.getValue(taskId) },
        state = { state -> stateLabels.getValue(state) },
    )
    LaunchedEffect(readiness) { shownReadiness.value = readiness }

    ReadingColumn(modifier = modifier) {
        readinessChanges.forEach { message -> key(message) { AnnounceOnce(message) } }
        ScreenHeader(title = stringResource(R.string.lab_title))
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.lab_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp, bottom = 6.dp),
            )
            visible.forEach { task ->
                LabTaskCard(
                    task = task,
                    readiness = readiness.getValue(task.id),
                    onClick = { onOpenTask(task.id) },
                )
            }
            if (drafts.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.lab_drafts_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 10.dp).headingSemantics(),
                )
                // UI-9 / P2-I-8: the list states its limit before the next start evicts the oldest.
                if (LabDraftRules.showsLimitNotice(drafts)) {
                    LabNotice(text = stringResource(R.string.lab_drafts_limit))
                }
                drafts.forEach { draft ->
                    key(draft.id) {
                        LabDraftRow(
                            draft = draft,
                            onOpen = { openDraft = draft },
                            onDiscard = { pendingDiscard = draft },
                            onStop = { onStopDraft(draft.id) },
                        )
                    }
                }
            }
            // V-07: this used to end the list with the team's QA gate («A new task is added only
            // after it passes the app tests»). That is process, not product; the list now ends with
            // the tasks and their drafts, which is what the reader came for.
            Spacer(Modifier.size(28.dp))
        }
    }

    openDraft?.let { draft ->
        AlertDialog(
            onDismissRequest = { openDraft = null },
            title = { Text(stringResource(LabCopy.title(LabCopy.taskId(draft.kind)))) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LabStatusPill(
                            text = stringResource(draftStatusText(draft.status)),
                            tone = draftTone(draft.status),
                        )
                        // P2-I-6: label by kind; text is shown whole, a file by its name; the name is
                        // bidi-isolated inside the Arabic sentence (P2-04).
                        LabDraftSourceCopy.value(draft)?.let { value ->
                            Text(
                                text = stringResource(
                                    LabDraftSourceCopy.labelRes(draft.kind),
                                    bidiIsolated(value),
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = if (draft.kind == LabDraftKind.AUDIO) 1 else 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(start = 10.dp),
                            )
                        }
                    }
                    if (draft.text.isNotBlank()) {
                        SelectionContainer { Text(text = draft.text, style = MaterialTheme.typography.bodyMedium) }
                    } else {
                        Text(
                            text = draftPreviewText(draft),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                if (draft.status == LabDraftStatus.RUNNING) {
                    TextButton(onClick = {
                        onStopDraft(draft.id)
                        openDraft = null
                    }) { Text(stringResource(R.string.lab_draft_stop_action)) }
                } else {
                    TextButton(onClick = { openDraft = null }) {
                        Text(stringResource(R.string.lab_draft_close))
                    }
                }
            },
            dismissButton = {
                if (draft.text.isNotBlank()) {
                    LabResultActions(text = draft.text, shareTitle = shareTitle)
                } else if (draft.status == LabDraftStatus.RUNNING) {
                    TextButton(onClick = { openDraft = null }) {
                        Text(stringResource(R.string.lab_draft_close))
                    }
                }
            },
        )
    }

    pendingDiscard?.let { draft ->
        AlertDialog(
            onDismissRequest = { pendingDiscard = null },
            title = { Text(stringResource(R.string.lab_draft_discard_title)) },
            // P2-I-7: discard() also cancels a running job; saying only "the saved text is removed"
            // described a finished draft while the action could stop work in progress.
            text = {
                Text(
                    stringResource(
                        if (draft.status == LabDraftStatus.RUNNING) {
                            R.string.lab_draft_discard_body_running
                        } else {
                            R.string.lab_draft_discard_body
                        },
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingDiscard = null
                    onDiscardDraft(draft.id)
                }) { Text(stringResource(R.string.lab_draft_discard_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDiscard = null }) {
                    Text(stringResource(R.string.lab_draft_discard_cancel))
                }
            },
        )
    }
}

@Composable
private fun LabDraftRow(
    draft: LabDraft,
    onOpen: () -> Unit,
    onDiscard: () -> Unit,
    onStop: () -> Unit,
) {
    val taskTitle = stringResource(LabCopy.title(LabCopy.taskId(draft.kind)))
    val statusLabel = stringResource(draftStatusText(draft.status))
    // P2-04: a background run finishing is announced once with the task name; the pill is silent.
    var previousStatus by remember { mutableStateOf<LabDraftStatus?>(null) }
    val statusAnnouncement = draftStatusAnnouncement(previousStatus, draft.status, taskTitle, statusLabel)
    LaunchedEffect(draft.status) { previousStatus = draft.status }
    statusAnnouncement?.let { message -> key(message) { AnnounceOnce(message) } }
    Surface(
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = when (draft.kind) {
                    LabDraftKind.OCR -> Icons.Outlined.DocumentScanner
                    LabDraftKind.AUDIO -> Icons.Outlined.AudioFile
                    LabDraftKind.TASHKEEL -> Icons.Outlined.AutoFixHigh
                    LabDraftKind.TRANSLATION -> Icons.Outlined.Translate
                },
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
            Column(
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = taskTitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    LabStatusPill(
                        text = statusLabel,
                        tone = draftTone(draft.status),
                    )
                }
                Text(
                    text = draftPreview(draft),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (draft.status == LabDraftStatus.RUNNING) {
                IconButton(onClick = onStop) {
                    Icon(
                        imageVector = Icons.Filled.Stop,
                        contentDescription = stringResource(R.string.lab_draft_stop_action),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IconButton(onClick = onDiscard) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = stringResource(R.string.lab_draft_discard_action),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** P2-I-5: a failed row names the reason its failureId carries, not just "the work did not finish". */
@Composable
private fun draftPreview(draft: LabDraft): String = when (draft.status) {
    LabDraftStatus.RUNNING -> stringResource(R.string.lab_draft_running)
    LabDraftStatus.INTERRUPTED -> stringResource(R.string.lab_draft_interrupted)
    LabDraftStatus.FAILED -> stringResource(LabFailureCopy.message(draft.failureId, draft.kind))
    LabDraftStatus.CANCELLED -> stringResource(R.string.lab_draft_cancelled)
    LabDraftStatus.DONE -> draft.text.ifBlank { stringResource(R.string.lab_draft_empty) }
}

@Composable
private fun draftPreviewText(draft: LabDraft): String = when (draft.status) {
    LabDraftStatus.RUNNING -> stringResource(R.string.lab_draft_running)
    LabDraftStatus.INTERRUPTED -> stringResource(R.string.lab_draft_interrupted)
    LabDraftStatus.FAILED -> stringResource(LabFailureCopy.message(draft.failureId, draft.kind))
    LabDraftStatus.CANCELLED -> stringResource(R.string.lab_draft_cancelled)
    LabDraftStatus.DONE -> stringResource(R.string.lab_draft_empty)
}

private fun draftTone(status: LabDraftStatus): PillTone = when (status) {
    LabDraftStatus.DONE -> PillTone.OK
    LabDraftStatus.RUNNING -> PillTone.NEUTRAL
    LabDraftStatus.FAILED -> PillTone.BLOCK
    LabDraftStatus.INTERRUPTED -> PillTone.WARN
    LabDraftStatus.CANCELLED -> PillTone.WARN
}

private fun draftStatusText(status: LabDraftStatus): Int = when (status) {
    LabDraftStatus.RUNNING -> R.string.lab_draft_status_running
    LabDraftStatus.DONE -> R.string.lab_draft_status_done
    LabDraftStatus.FAILED -> R.string.lab_draft_status_failed
    LabDraftStatus.INTERRUPTED -> R.string.lab_draft_status_interrupted
    LabDraftStatus.CANCELLED -> R.string.lab_draft_status_cancelled
}

@Composable
private fun LabTaskCard(task: LabTask, readiness: LabReadiness, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = when (task.id) {
                    LabTasks.OCR_ID -> Icons.Outlined.DocumentScanner
                    LabTasks.AUDIO_TRANSCRIBE_ID -> Icons.Outlined.AudioFile
                    LabTasks.TASHKEEL_ID -> Icons.Outlined.AutoFixHigh
                    else -> Icons.Outlined.Translate
                },
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp),
            )
            Column(
                modifier = Modifier.weight(1f).padding(horizontal = 14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(LabCopy.title(task.id)),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    LabReadinessPill(readiness)
                }
                Text(
                    text = stringResource(LabCopy.summary(task.id)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                // A11Y-P2-01: the audio limit string carries the real numbers as format
                // arguments from the one limits owner; before this the card printed the raw
                // "%1$d / %2$d" placeholders at the user.
                // P2-07: every number in the row goes through SirrakFormat, so the Arabic screen
                // keeps ASCII digits instead of the platform's Arabic-Indic ones.
                val limits = when (task.id) {
                    LabTasks.AUDIO_TRANSCRIBE_ID -> stringResource(
                        LabCopy.limits(task.id),
                        SirrakFormat.count(LabAudioLimits.MAX_DURATION_MS / 60_000L),
                        SirrakFormat.count(LabAudioLimits.MAX_BYTES / (1024L * 1024L)),
                    )
                    // 2.5.0: the two text tasks print the same character cap the field enforces.
                    LabTasks.TASHKEEL_ID, LabTasks.TRANSLATE_EN_AR_ID ->
                        stringResource(
                            LabCopy.limits(task.id),
                            SirrakFormat.count(LabTextRules.MAX_INPUT_CHARS.toLong()),
                        )
                    else -> stringResource(LabCopy.limits(task.id))
                }
                Text(
                    text = limits,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                contentDescription = stringResource(R.string.lab_task_open),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
