package app.sirrak.feature.chat

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sirrak.core.design.ReadingColumn
import app.sirrak.core.design.ScreenTitle
import app.sirrak.core.design.AnnounceOnce
import app.sirrak.core.design.statusLiveRegion
import app.sirrak.core.runtime.ConversationExport
import app.sirrak.core.runtime.ConversationSummary
import app.sirrak.core.runtime.ConversationTitles
import app.sirrak.core.runtime.GenerationOverrides
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SEARCH_DEBOUNCE_MS = 250L

/**
 * The conversation library surface (M6): search, open, rename, delete, share/export. It reads through
 * [ChatStore] only, so a database-backed library later needs no screen change. The list always reflects
 * the library (the single source of truth), but typing is debounced and searching runs off the main
 * thread so a long history does not stutter the field.
 */
@Composable
fun ConversationHistory(
    store: ChatStore,
    onClose: () -> Unit,
    onOpened: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    // Bumped after mutations so the list re-reads the library instead of trusting a stale snapshot.
    var revision by remember { mutableIntStateOf(0) }
    var renaming by remember { mutableStateOf<ConversationSummary?>(null) }
    var deleting by remember { mutableStateOf<ConversationSummary?>(null) }
    var configuring by remember { mutableStateOf<ConversationSummary?>(null) }
    // P1-13: a row whose transcript cannot be read must say why and offer a way out.
    var openFailure by remember { mutableStateOf<OpenFailure?>(null) }

    // 3.1: the history overflow menu, the picked-file read and a typed refusal line. Reading and
    // decoding happen off the main thread; the launcher only hands over the document grant.
    var historyMenuOpen by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var importFailure by remember { mutableStateOf<ConversationImportRejection?>(null) }
    // 2.7.1: a restore that could not bring everything back, and the pending "delete them" question.
    var restoreFailed by remember { mutableStateOf(false) }
    var discarding by remember { mutableStateOf(false) }
    val importScope = rememberCoroutineScope()
    val importPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        // A cancelled picker is not a refusal: nothing was chosen, so nothing is said.
        if (uri == null) return@rememberLauncherForActivityResult
        importing = true
        importFailure = null
        importScope.launch {
            when (val parsed = ConversationImport.load(context, uri)) {
                is ConversationImport.Parsed.Loaded -> when (
                    val result = store.importConversation(parsed.conversation)
                ) {
                    is ConversationImportResult.Imported -> {
                        importing = false
                        revision++
                        // The import is already durable; report how many turns arrived, then open
                        // the new conversation so the user lands in what they restored.
                        Toast.makeText(
                            context,
                            context.getString(R.string.history_import_done, result.messageCount),
                            Toast.LENGTH_SHORT,
                        ).show()
                        when {
                            store.streaming -> importFailure = ConversationImportRejection.BUSY
                            else -> store.leaveSafely {
                                if (store.openConversation(result.conversationId)) {
                                    onOpened()
                                } else {
                                    openFailure = OpenFailure(result.conversationId, busy = store.streaming)
                                }
                            }
                        }
                    }
                    is ConversationImportResult.Rejected -> {
                        importing = false
                        importFailure = result.reason
                    }
                }
                is ConversationImport.Parsed.Rejected -> {
                    importing = false
                    importFailure = parsed.reason
                }
            }
        }
    }

    // C1-O1: a search reads every transcript, so it runs off the main thread and waits for a short
    // pause in typing instead of firing on every keystroke. The list still reloads immediately when
    // the library itself changes (revision) or a conversation is opened.
    var summaries by remember { mutableStateOf(store.conversations()) }
    LaunchedEffect(revision, query, store.conversationId) {
        if (query.isNotBlank()) delay(SEARCH_DEBOUNCE_MS)
        summaries = withContext(Dispatchers.IO) {
            if (query.isBlank()) store.conversations() else store.searchConversations(query)
        }
    }
    val fallbackTitle = stringResource(R.string.nav_chat)
    val exportUser = stringResource(R.string.export_user_label)
    val exportAssistant = stringResource(R.string.brand_wordmark)
    val exportStopped = stringResource(R.string.answer_stopped_partial)
    val exportPreviousAttempt = stringResource(R.string.previous_attempt_named)
    val shareTitle = stringResource(R.string.share_title)
    val searchDescription = stringResource(R.string.history_search_description)

    fun export(summary: ConversationSummary, asJson: Boolean) {
        val conversation = store.loadConversation(summary.id) ?: return
        val title = ConversationTitles.display(summary.title, conversation.turns, fallbackTitle)
        val body = if (asJson) {
            ConversationExport.json(conversation)
        } else {
            ConversationExport.markdown(
                conversation,
                title,
                exportUser,
                exportAssistant,
                exportStopped,
                exportPreviousAttempt,
            )
        }
        val mime = if (asJson) ConversationFiles.MIME_JSON else ConversationFiles.MIME_MARKDOWN
        val fileName = ConversationFiles.fileNameFor(title, summary.id, if (asJson) "json" else "md")
        val saved = ConversationFiles.saveToDownloads(context, fileName, mime, body)
        Toast.makeText(
            context,
            if (saved) R.string.export_saved else R.string.export_failed,
            Toast.LENGTH_SHORT,
        ).show()
        if (!saved) ConversationFiles.share(context, shareTitle, title, body, mime)
    }

    ReadingColumn(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 8.dp, top = 6.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = stringResource(R.string.action_back),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ScreenTitle(text = stringResource(R.string.history_title))
            Spacer(Modifier.weight(1f))
            IconButton(
                onClick = {
                    store.leaveSafely {
                        store.newConversation()
                        onOpened()
                    }
                },
            ) {
                Icon(
                    imageVector = Icons.Outlined.AddComment,
                    contentDescription = stringResource(R.string.action_new_chat),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // 3.1: importing a backup is a library-wide action, not a row action, so it lives in the
            // header overflow menu rather than in one conversation's menu.
            Box {
                IconButton(
                    onClick = { historyMenuOpen = true },
                    enabled = !importing,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MoreVert,
                        contentDescription = stringResource(R.string.history_tools),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                DropdownMenu(
                    expanded = historyMenuOpen,
                    onDismissRequest = { historyMenuOpen = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.history_import_conversation)) },
                        onClick = {
                            historyMenuOpen = false
                            importFailure = null
                            importPicker.launch(ConversationImport.MIME_TYPES)
                        },
                    )
                }
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 4.dp)
                // P1-20: the placeholder disappears on typing and is not a name; give the field one.
                .semantics { contentDescription = searchDescription },
            placeholder = { Text(stringResource(R.string.history_search)) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            shape = RoundedCornerShape(14.dp),
        )

        if (!store.unfinishedChats.isEmpty) {
            val copyTitle = stringResource(R.string.history_restored_copy)
            UnfinishedChatsNotice(
                found = store.unfinishedChats,
                busy = store.recovering,
                restoreFailed = restoreFailed,
                onRestore = {
                    importScope.launch {
                        restoreFailed = !store.restoreUnfinished { title -> copyTitle.format(title) }
                        revision++
                    }
                },
                onDelete = { discarding = true },
                onDismiss = { importScope.launch { store.dismissUnfinished() } },
            )
        }

        openFailure?.let { failure ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 2.dp),
            ) {
                Text(
                    text = stringResource(
                        if (failure.busy) R.string.history_open_busy else R.string.history_open_failed,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.statusLiveRegion(),
                )
                Row {
                    if (!failure.busy) {
                        TextButton(
                            onClick = {
                                // Deleting is the escape from a corrupt transcript; the normal
                                // confirmation dialog still owns the destructive decision.
                                summaries.firstOrNull { it.id == failure.id }?.let { deleting = it }
                                openFailure = null
                            },
                        ) {
                            Text(stringResource(R.string.action_delete))
                        }
                    }
                    TextButton(onClick = { openFailure = null }) {
                        Text(stringResource(R.string.action_close))
                    }
                }
            }
        }

        // 3.1: the import is a short wait, and its refusal is a sentence with a way to dismiss it;
        // neither hides the list or turns a bad file into a crash.
        if (importing) {
            Text(
                text = stringResource(R.string.history_importing),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 2.dp)
                    .statusLiveRegion(),
            )
        }
        importFailure?.let { reason ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 2.dp),
            ) {
                Text(
                    text = stringResource(reason.importSentence()),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.statusLiveRegion(),
                )
                TextButton(onClick = { importFailure = null }) {
                    Text(stringResource(R.string.action_close))
                }
            }
        }

        if (summaries.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = stringResource(
                        if (query.isBlank()) R.string.history_empty else R.string.history_no_results,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items(summaries, key = { it.id }) { summary ->
                    ConversationRow(
                        summary = summary,
                        active = summary.id == store.conversationId,
                        fallbackTitle = fallbackTitle,
                        onOpen = {
                            // P1-13: a dead tap is a bug; report the reason and keep an exit door.
                            val open = {
                                if (store.openConversation(summary.id)) {
                                    openFailure = null
                                    onOpened()
                                } else {
                                    openFailure = OpenFailure(summary.id, busy = store.streaming)
                                }
                            }
                            // A running answer refuses the switch, and the open chat is not left.
                            if (store.streaming || summary.id == store.conversationId) {
                                open()
                            } else {
                                store.leaveSafely(proceed = open)
                            }
                        },
                        onConfigure = { configuring = summary },
                        onRename = { renaming = summary },
                        onDelete = { deleting = summary },
                        onExport = { asJson -> export(summary, asJson) },
                    )
                }
            }
        }
    }

    val configureTarget = configuring
    if (configureTarget != null) {
        ConversationSettingsDialog(
            summary = configureTarget,
            store = store,
            onDismiss = { configuring = null },
            onSaved = {
                configuring = null
                revision++
            },
        )
    }

    val renameTarget = renaming
    if (renameTarget != null) {
        RenameConversationDialog(
            summary = renameTarget,
            fallbackTitle = fallbackTitle,
            onDismiss = { renaming = null },
            onSave = { title ->
                store.renameConversation(renameTarget.id, title).also {
                    if (it == SaveResult.Saved) {
                        renaming = null
                        revision++
                    }
                }
            },
        )
    }

    val deleteTarget = deleting
    if (deleteTarget != null) {
        var failed by remember(deleteTarget.id) { mutableStateOf(false) }
        DeleteDialog(
            title = stringResource(R.string.delete_title),
            body = stringResource(if (failed) R.string.delete_failed else R.string.delete_body),
            onDismiss = { deleting = null },
            onConfirm = {
                failed = !store.deleteConversation(deleteTarget.id)
                if (!failed) deleting = null
                revision++
            },
        )
    }

    if (discarding) {
        DeleteDialog(
            title = stringResource(R.string.history_discard_title),
            body = stringResource(R.string.history_discard_body),
            onDismiss = { discarding = false },
            onConfirm = {
                discarding = false
                restoreFailed = false
                importScope.launch { store.discardUnfinished() }
            },
        )
    }
}

/** P1-13: why tapping a history row did not open it; [busy] is a wait, not a corruption. */
private data class OpenFailure(val id: String, val busy: Boolean)

@Composable
private fun ConversationRow(
    summary: ConversationSummary,
    active: Boolean,
    fallbackTitle: String,
    onOpen: () -> Unit,
    onConfigure: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onExport: (Boolean) -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val title = summary.title ?: summary.derivedTitle ?: fallbackTitle
    val background = if (active) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(background, RoundedCornerShape(14.dp))
            .clickable(onClick = onOpen, role = Role.Button)
            .padding(start = 12.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (active) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(34.dp)
                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp)),
            )
            Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                // A title is often in another script than the app locale; direction follows the
                // first strong character so an English title keeps its punctuation on the left.
                style = MaterialTheme.typography.titleSmall.copy(textDirection = TextDirection.Content),
                color = MaterialTheme.colorScheme.onSurface,
                // P1-22: at 200 % text scale a single-line title becomes an ellipsis stub; let it
                // wrap to two lines (the row grows, nothing is clipped).
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            // A-3: a search result shows the excerpt around the hit, not the last-turn preview.
            val rowDetail = summary.matchSnippet ?: summary.preview
            if (rowDetail.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = rowDetail,
                    style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    // P1-22: wrap the preview too; one clipped line is unreadable at 200 %.
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.history_messages, summary.messageCount),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(6.dp))
                // C3-O1.3: the row says when the conversation last changed. [ConversationSummary]
                // only carries updatedAt, so a row cannot drift back to the creation time.
                Text(
                    text = historyDate(summary.updatedAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        Box {
            IconButton(onClick = { menuOpen = true }) {
                Icon(
                    imageVector = Icons.Outlined.MoreVert,
                    contentDescription = stringResource(R.string.action_more),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.conversation_settings)) },
                    onClick = {
                        menuOpen = false
                        onConfigure()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_rename)) },
                    onClick = {
                        menuOpen = false
                        onRename()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.export_markdown)) },
                    onClick = {
                        menuOpen = false
                        onExport(false)
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.export_json)) },
                    onClick = {
                        menuOpen = false
                        onExport(true)
                    },
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(R.string.action_delete),
                            color = MaterialTheme.colorScheme.error,
                        )
                    },
                    onClick = {
                        menuOpen = false
                        onDelete()
                    },
                )
            }
        }
    }
}

/** Explicit titles are optional: the field starts at the current display title, blank clears it. */
@Composable
private fun RenameConversationDialog(
    summary: ConversationSummary,
    fallbackTitle: String,
    onDismiss: () -> Unit,
    onSave: suspend (String) -> SaveResult,
) {
    val scope = rememberCoroutineScope()
    var result by remember(summary.id) { mutableStateOf<SaveResult?>(null) }
    var busy by remember(summary.id) { mutableStateOf(false) }
    val failure = changeFailure(result)
    var value by remember(summary.id) {
        mutableStateOf(summary.title ?: summary.derivedTitle ?: fallbackTitle)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rename_title)) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                placeholder = { Text(stringResource(R.string.rename_hint)) },
                isError = failure != null,
                supportingText = failure?.let { { Text(it, modifier = Modifier.statusLiveRegion()) } },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                enabled = !busy,
                onClick = {
                    busy = true
                    result = null
                    scope.launch {
                        result = onSave(value)
                        busy = false
                    }
                },
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

/**
 * Per-conversation layers (M6): a prompt override and stop sequences. Both are text, both are
 * optional, and an empty field inherits the global/model layer instead of freezing a copy. The
 * dialog reads the stored conversation, so opening it twice cannot lose the other override fields.
 */
@Composable
private fun ConversationSettingsDialog(
    summary: ConversationSummary,
    store: ChatStore,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
) {
    val existing = remember(summary.id) { store.loadConversation(summary.id) }
    var prompt by remember(summary.id) { mutableStateOf(existing?.systemPrompt.orEmpty()) }
    var stops by remember(summary.id) {
        mutableStateOf(existing?.overrides?.stop.orEmpty().joinToString("\n"))
    }
    val scope = rememberCoroutineScope()
    var result by remember(summary.id) { mutableStateOf<SaveResult?>(null) }
    var busy by remember(summary.id) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.conversation_settings)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    maxLines = 4,
                    label = { Text(stringResource(R.string.conversation_system_prompt)) },
                    placeholder = { Text(stringResource(R.string.conversation_system_prompt_hint)) },
                )
                OutlinedTextField(
                    value = stops,
                    onValueChange = { stops = it },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    maxLines = 4,
                    label = { Text(stringResource(R.string.conversation_stop_sequences)) },
                    placeholder = { Text(stringResource(R.string.conversation_stop_hint)) },
                )
                changeFailure(result)?.let { failure ->
                    AnnounceOnce(failure)
                    Text(
                        text = failure,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy,
                onClick = {
                    val parsedStops = stops.lineSequence()
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .take(4)
                        .toList()
                    val base = existing?.overrides ?: GenerationOverrides()
                    val overrides = base.copy(stop = parsedStops.takeIf { it.isNotEmpty() })
                        .takeIf { !it.isEmpty() }
                    busy = true
                    result = null
                    scope.launch {
                        result = store.updateConversationConfig(
                            id = summary.id,
                            systemPrompt = prompt.trim().ifEmpty { null },
                            overrides = overrides,
                        )
                        busy = false
                        if (result == SaveResult.Saved) onSaved()
                    }
                },
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun DeleteDialog(title: String, body: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body, modifier = Modifier.statusLiveRegion()) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = stringResource(R.string.action_delete),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

/**
 * 3.1: one localised sentence per import refusal. Every value has a row so a new reason cannot ship
 * as a silent tap; the wording says what happened (and, where there is one, the next step).
 */
private fun ConversationImportRejection.importSentence(): Int = when (this) {
    ConversationImportRejection.TOO_LARGE -> R.string.history_import_too_large
    ConversationImportRejection.UNREADABLE -> R.string.history_import_unreadable
    ConversationImportRejection.EMPTY -> R.string.history_import_empty
    ConversationImportRejection.NO_LIBRARY -> R.string.history_import_unavailable
    ConversationImportRejection.BUSY -> R.string.history_import_busy
    ConversationImportRejection.SAVE_FAILED -> R.string.history_import_failed
    ConversationImportRejection.DISK_FULL -> R.string.history_import_disk_full
}
