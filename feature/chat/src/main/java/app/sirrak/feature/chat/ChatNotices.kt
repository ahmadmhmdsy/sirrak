package app.sirrak.feature.chat

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.sirrak.core.design.AnnounceOnce
import app.sirrak.core.design.SirrakFormat
import app.sirrak.core.design.bidiIsolated
import app.sirrak.core.runtime.EngineCallPhase
import app.sirrak.core.runtime.EngineHold
import app.sirrak.core.runtime.EngineHoldCause
import app.sirrak.core.runtime.UnfinishedChats

/** One labelled action of a notice; [destructive] is reserved for actions that lose something. */
internal data class NoticeAction(
    val label: String,
    val enabled: Boolean = true,
    val destructive: Boolean = false,
    val onClick: () -> Unit,
)

/**
 * A ruled line of text with its actions. It speaks once when it appears: a live region on a node
 * that was just inserted has nothing to compare with, so a screen reader would stay silent.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChatNotice(
    text: String,
    actions: List<NoticeAction>,
    modifier: Modifier = Modifier,
    detail: String? = null,
    color: Color = MaterialTheme.colorScheme.onSurface,
) {
    AnnounceOnce(listOfNotNull(text, detail).joinToString(" "))
    Column(modifier.fillMaxWidth()) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp)) {
            Text(text = text, style = MaterialTheme.typography.bodyMedium, color = color)
            detail?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            FlowRow {
                actions.forEach { action ->
                    TextButton(
                        onClick = action.onClick,
                        enabled = action.enabled,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = action.label,
                            color = if (action.destructive && action.enabled) {
                                MaterialTheme.colorScheme.error
                            } else {
                                Color.Unspecified
                            },
                        )
                    }
                }
            }
        }
    }
}

/**
 * The one status slot above the composer: a failed save (UI-4), else low space (UI-5). The save
 * notice stays while its retry runs, and its success is spoken because the line then disappears.
 */
@Composable
internal fun ChatStatusSlot(store: ChatStore, onExport: () -> Unit, onManageStorage: () -> Unit) {
    val problem = store.saveProblem
    var wasUnsaved by remember(store.conversationId) { mutableStateOf(false) }
    LaunchedEffect(store.conversationId, problem) { if (problem != null) wasUnsaved = true }
    if (problem != null) {
        ChatNotice(
            text = stringResource(
                if (problem == SaveProblem.DISK_FULL) R.string.save_failed_full else R.string.save_failed_other,
            ),
            color = MaterialTheme.colorScheme.error,
            actions = listOf(
                NoticeAction(
                    label = stringResource(if (store.saving) R.string.action_saving else R.string.action_save_again),
                    enabled = !store.saving,
                    onClick = store::retrySave,
                ),
                NoticeAction(label = stringResource(R.string.action_export_copy), onClick = onExport),
            ),
        )
        return
    }
    if (wasUnsaved) AnnounceOnce(stringResource(R.string.save_done))
    store.lowSpaceBytes?.let { free ->
        ChatNotice(
            text = stringResource(R.string.space_low, bidiIsolated(SirrakFormat.bytes(free))),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            actions = listOf(
                NoticeAction(label = stringResource(R.string.action_manage_storage), onClick = onManageStorage),
                NoticeAction(label = stringResource(R.string.action_later), onClick = store::dismissLowSpace),
            ),
        )
    }
}

/** UI-1: the last question before unsaved messages are given up; closing it means staying. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LeaveUnsavedDialog(store: ChatStore, onExport: () -> Unit) {
    AlertDialog(
        onDismissRequest = store::stayHere,
        title = { Text(stringResource(R.string.leave_unsaved_title)) },
        text = { Text(stringResource(R.string.leave_unsaved_body)) },
        confirmButton = {
            FlowRow {
                TextButton(onClick = store::retryLeaving, enabled = !store.saving) {
                    Text(stringResource(if (store.saving) R.string.action_saving else R.string.action_save_again))
                }
                TextButton(onClick = onExport) { Text(stringResource(R.string.action_export_copy)) }
                TextButton(onClick = store::leaveUnsaved, enabled = !store.saving) {
                    Text(
                        text = stringResource(R.string.action_leave_unsaved),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
    )
}

/** UI-6: what an earlier run left half saved. Nothing comes back, and nothing goes, without a tap. */
@Composable
internal fun UnfinishedChatsNotice(
    found: UnfinishedChats,
    busy: Boolean,
    restoreFailed: Boolean,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val recoverable = found.recoverable.takeIf { it > 0 }
        ?.let { pluralStringResource(R.plurals.history_unfinished, it, it) }
    val unreadable = found.unreadable.takeIf { it > 0 }
        ?.let { pluralStringResource(R.plurals.history_unreadable, it, it) }
    val incomplete = if (restoreFailed) stringResource(R.string.history_restore_incomplete) else null
    val lines = listOfNotNull(recoverable, unreadable, incomplete)
    ChatNotice(
        text = lines.firstOrNull() ?: return,
        detail = lines.drop(1).joinToString(" ").ifEmpty { null },
        actions = buildList {
            if (recoverable != null) {
                add(NoticeAction(stringResource(R.string.action_restore), enabled = !busy, onClick = onRestore))
                add(
                    NoticeAction(
                        stringResource(R.string.action_delete),
                        enabled = !busy,
                        destructive = true,
                        onClick = onDelete,
                    ),
                )
            }
            add(NoticeAction(stringResource(R.string.action_close), enabled = !busy, onClick = onDismiss))
        },
    )
}

/**
 * 2.7.1 (UI-2, UI-3): the app closed while the model was loading or answering, and the model is held
 * so it is not loaded again without the user's choice. The notice is not dismissible: it clears only
 * on a successful load or a model change, so it never hides an unresolved hold. A repeated closure
 * adds a sentence; for an answer, "Choose another model" then leads with the safer choice.
 */
@Composable
internal fun HeldModelNotice(
    hold: EngineHold,
    questionOnDisk: Boolean,
    onTryAgain: () -> Unit,
    onChooseAnother: () -> Unit,
    onAskAgain: () -> Unit,
) {
    val loading = hold.phase == EngineCallPhase.LOADING
    val memory = hold.cause == EngineHoldCause.LOW_MEMORY
    val unexpected = hold.cause == EngineHoldCause.UNEXPLAINED
    val base = stringResource(
        when {
            unexpected && loading -> R.string.engine_hold_unexpected_loading
            unexpected -> R.string.engine_hold_unexpected_answering
            loading -> R.string.engine_hold_loading_title
            else -> R.string.engine_hold_answering
        },
    )
    // UI-3: the saved-question sentence is about the file, so it appears only when the question is
    // actually on disk; a memory closure still says the model may be too large.
    val saved = if (!loading && questionOnDisk) stringResource(R.string.engine_hold_question_saved) else null
    val again = if (hold.repeated) stringResource(R.string.engine_hold_repeated) else null
    val text = listOfNotNull(base, saved, again).joinToString(" ")
    val detail = when {
        loading && memory -> stringResource(R.string.engine_hold_loading_memory_body, hold.modelName)
        loading -> stringResource(R.string.engine_hold_loading_body, hold.modelName)
        memory -> stringResource(R.string.engine_hold_memory)
        else -> null
    }
    val chooseAnother = NoticeAction(stringResource(R.string.engine_hold_choose_another), onClick = onChooseAnother)
    val tryAgain = NoticeAction(stringResource(R.string.engine_hold_try_again), onClick = onTryAgain)
    val askAgain = NoticeAction(stringResource(R.string.engine_hold_ask_again), onClick = onAskAgain)
    val actions = when {
        loading -> listOf(chooseAnother, tryAgain)
        hold.repeated -> listOf(chooseAnother, askAgain)
        else -> listOf(askAgain, chooseAnother)
    }
    ChatNotice(text = text, detail = detail, actions = actions)
}

/** Why a rename or a chat setting did not stick; null when it did. */
@Composable
internal fun changeFailure(result: SaveResult?): String? = when (result) {
    null, SaveResult.Saved -> null
    SaveResult.Failed(SaveProblem.DISK_FULL) -> stringResource(R.string.change_failed_full)
    else -> stringResource(R.string.change_failed)
}
