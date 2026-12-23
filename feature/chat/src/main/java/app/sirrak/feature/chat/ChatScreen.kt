package app.sirrak.feature.chat

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sirrak.core.design.AnswerActions
import app.sirrak.core.design.AssistantProse
import app.sirrak.core.design.ChatAnswerContext
import app.sirrak.core.design.ChatComposer
import app.sirrak.core.design.EmptyConversation
import app.sirrak.core.design.LocalChatAnswerContext
import app.sirrak.core.design.ReadingColumn
import app.sirrak.core.design.SlotList
import app.sirrak.core.design.SlotRow
import app.sirrak.core.design.SuggestionCard
import app.sirrak.core.design.UserNote
import app.sirrak.core.design.statusLiveRegion
import app.sirrak.core.design.Wordmark
import app.sirrak.core.rag.RagImportRejection
import app.sirrak.core.runtime.Attachment
import app.sirrak.core.runtime.AttachmentDecision
import app.sirrak.core.runtime.AttemptStats
import app.sirrak.core.runtime.AttachmentKind
import app.sirrak.core.runtime.AttachmentLimits
import app.sirrak.core.runtime.Citation
import app.sirrak.core.runtime.ComposerTextRequests
import app.sirrak.core.runtime.EngineReasons
import app.sirrak.core.runtime.EngineStatus
import app.sirrak.core.runtime.PromptPreset
import app.sirrak.core.runtime.ConversationExport
import app.sirrak.core.runtime.ConversationTitles
import app.sirrak.core.runtime.SharedIntake
import app.sirrak.core.runtime.Slots
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlin.math.roundToInt

/**
 * The conversation surface. Chrome comes from the shell; this screen owns the header, the transcript,
 * the empty state and the composer. The engine chip in the header is contributed, not coded here.
 */
@Composable
fun ChatScreen(
    store: ChatStore,
    onOpenSettings: () -> Unit,
    /**
     * P0-2: the one model route. Model management lives in Library → Models, not in Settings, so the
     * no-model/load-failed CTAs open there. Defaults to the old destination so previews/tests that
     * only know a settings callback still compile.
     */
    onOpenModels: () -> Unit = onOpenSettings,
    modifier: Modifier = Modifier,
    /**
     * M10: dictation (or any future producer) appends into this composer through this channel. Null
     * keeps the screen exactly as before, so a composition without the voice feature still works.
     */
    composerTextRequests: ComposerTextRequests? = null,
    /**
     * 1.9 T6: share-sheet text and quick-settings "new chat" requests. Null keeps the screen exactly
     * as before, so previews and hosts without the intake stay source-compatible.
     */
    sharedIntake: SharedIntake? = null,
) {
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val suggestions = remember(store) { store.suggestions }
    // C3-O1: the composer text belongs to the conversation, so the store owns it, not the screen.
    // Switching conversations restores each draft, and a configuration change no longer loses it
    // (drafts are memory-only, exactly like the transcript's unsaved turns).
    val input = store.draft
    // AC-4/M3: the engine chip stays a status pill; this screen adds the one labelled acquisition
    // action and gates retry on the only state a retry can answer from.
    val engineStatus by store.engineStatus.collectAsStateWithLifecycle()
    val engineReady = engineStatus is EngineStatus.Ready
    // 2.7.1 (UI-2, UI-3): the model is held after the app closed inside it; the notice speaks for the
    // whole chat, above the transcript, and has no dismiss: only a load or another model clears it.
    val heldModel = (engineStatus as? EngineStatus.OnHold)?.hold
    var showHistory by rememberSaveable { mutableStateOf(false) }
    // C4-O1 (docs/50 row 4): the history surface is a local state of this screen, so the root
    // navigator BackHandler never sees it and system BACK used to finish the Activity instead of
    // closing the history. Registered only while history is open: chat BACK still reaches the
    // navigator/root exactly as before, and Compose hands the gesture to the platform dispatcher
    // (the predictive-back path) rather than swallowing it in a raw key listener.
    BackHandler(enabled = showHistory) { showHistory = false }
    var showConversationMenu by remember { mutableStateOf(false) }
    // 1.8 personas: one sheet lists the curated seats; the empty state also offers them as chips.
    var showPersonas by rememberSaveable { mutableStateOf(false) }
    // M10: a dictated transcript arrives as a request, not as a second owner of the text field. It
    // appends to whatever is already typed (one space between), so dictating mid-sentence does not
    // replace the draft.
    LaunchedEffect(composerTextRequests) {
        composerTextRequests?.requests?.collect { text ->
            store.updateDraft(joinDraft(store.draft, text))
        }
    }
    // 1.9 T6: an external request is consumed by the screen that owns the composer, exactly once.
    // A shared text starts a fresh draft (never an auto-send); a tile tap starts an empty chat.
    LaunchedEffect(sharedIntake) {
        val intake = sharedIntake ?: return@LaunchedEffect
        snapshotFlow { intake.newChatRequests to intake.pendingText }.collect { (requests, _) ->
            // An external entry point is a request for the composer; whatever sheet covered it closes,
            // or the user would land on a new chat they cannot see.
            if (requests > 0 && intake.takeNewChatRequests() > 0) {
                showHistory = false
                showPersonas = false
                store.leaveSafely { store.newConversation() }
            }
            intake.takeText()?.let { text ->
                showHistory = false
                showPersonas = false
                // Staying keeps the shared text too: it joins what is already in the composer.
                store.leaveSafely(
                    onStay = { store.updateDraft(joinDraft(store.draft, text)) },
                ) { store.startSharedDraft(text) }
            }
        }
    }
    // M7 attachment surfaces. The seed holds the clipboard text captured when the user tapped the
    // shared-text row, so composing the sheet itself never reads the clipboard.
    var showAttachSheet by remember { mutableStateOf(false) }
    var showSharedText by remember { mutableStateOf(false) }
    var sharedTextSeed by remember { mutableStateOf("") }
    // M8 document grounding: the picker sheet, the tapped citation excerpt and the SAF launcher.
    var showDocumentPicker by remember { mutableStateOf(false) }
    // Which retention the next picker result gets: false keeps the document in the Library, true makes
    // it temporary for this chat (deleted with it). The sheet chooses before the picker opens.
    var importTemporary by remember { mutableStateOf(false) }
    var selectedCitation by remember { mutableStateOf<Citation?>(null) }
    val context = LocalContext.current
    val documentPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            val source = DocumentPicker.source(context, uri)
            if (source == null) {
                // The picker accepted a file whose name/stream could not be resolved; the same
                // rejection code keeps the UI message path identical to a late extraction refusal.
                store.reportDocumentImportError(RagImportRejection.UNSUPPORTED_TYPE.name)
            } else {
                store.importDocument(source, scope, temporary = importTemporary)
            }
        }
    }
    // M9 image attach: gallery vs camera is a UI-only fork; failures use the same dialog pattern as
    // the shared-text flow instead of a snackbar host the chat surface does not have.
    var showImageSource by remember { mutableStateOf(false) }
    var imageAttachError by remember { mutableStateOf<ImageAttachError?>(null) }
    var pendingCapture by remember { mutableStateOf<ImagePicker.Capture?>(null) }
    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            val source = ImagePicker.source(context, uri)
            if (source == null || !store.attachImage(source)) {
                imageAttachError = if (store.attachmentGate.decision(AttachmentKind.IMAGE) == AttachmentDecision.Enabled) {
                    ImageAttachError.REJECTED
                } else {
                    ImageAttachError.NO_VISION
                }
            }
        }
    }
    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture(),
    ) { saved ->
        val capture = pendingCapture
        pendingCapture = null
        if (saved && capture != null && !store.attachImage(capture.source())) {
            imageAttachError = ImageAttachError.REJECTED
        }
    }
    // 3.2: the question being edited and the typed reason an edit action could not run. Both are
    // screen state: the store owns the transcript, the screen owns the dialog and its localised copy.
    var editTarget by remember { mutableStateOf<ChatStore.Item.User?>(null) }
    var editRefusal by remember { mutableStateOf<EditResendRejection?>(null) }
    // Momentary copy confirmation; resets itself so no snackbar host has to be plumbed in.
    var copiedAnswerId by remember { mutableStateOf<Long?>(null) }
    val clipboard = LocalClipboardManager.current
    LaunchedEffect(copiedAnswerId) {
        if (copiedAnswerId != null) {
            delay(1_800)
            copiedAnswerId = null
        }
    }

    // P0-5: export labels and the escape hatch for a failed save. The exported transcript is the
    // same one on screen; if writing to Downloads fails too, the share sheet takes over.
    val fallbackTitle = stringResource(R.string.nav_chat)
    val exportUser = stringResource(R.string.export_user_label)
    val exportAssistant = stringResource(R.string.brand_wordmark)
    // Task-41: the Markdown exit door marks a stopped partial, so an exported transcript cannot
    // read like a finished answer. Reading it here keeps the export lambda non-composable.
    val exportStopped = stringResource(R.string.answer_stopped_partial)
    // docs/58 W3: a Markdown export marks the attempt a retry replaced as well, so both answers
    // travel in the readable format and not only in the JSON backup.
    val exportPreviousAttempt = stringResource(R.string.previous_attempt_named)
    val shareTitle = stringResource(R.string.share_title)
    fun exportTranscript(asJson: Boolean = false) {
        val conversation = store.exportSnapshot() ?: return
        val title = ConversationTitles.display(conversation.title, conversation.turns, fallbackTitle)
        // C3-O1.6: the conversation menu offers both formats, through the same helpers as the
        // history-row menu, so there is exactly one exporter and no duplicated logic.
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
        val extension = if (asJson) "json" else "md"
        val mimeType = if (asJson) ConversationFiles.MIME_JSON else ConversationFiles.MIME_MARKDOWN
        val fileName = ConversationFiles.fileNameFor(title, conversation.id, extension)
        val saved = ConversationFiles.saveToDownloads(context, fileName, mimeType, body)
        Toast.makeText(
            context,
            if (saved) R.string.export_saved else R.string.export_failed,
            Toast.LENGTH_SHORT,
        ).show()
        if (!saved) ConversationFiles.share(context, shareTitle, title, body, mimeType)
    }

    // Asked over the chat and over the history alike: both have ways out of an unsaved chat.
    if (store.leaveBlocked) LeaveUnsavedDialog(store, onExport = { exportTranscript() })

    if (showHistory) {
        ConversationHistory(
            store = store,
            onClose = { showHistory = false },
            onOpened = { showHistory = false },
            modifier = modifier.imePadding(),
        )
        return
    }

    val streamingLength = (store.items.lastOrNull() as? ChatStore.Item.Assistant)
        ?.takeIf { it.streaming }?.text?.length

    // P1-05: follow the stream only while the reader is at the bottom. A user who scrolled up to
    // read is never yanked back by the next token; the "latest" pill resumes following when asked.
    var followLatest by rememberSaveable { mutableStateOf(true) }
    // The IME opening or closing changes the transcript viewport underneath the list. While the
    // reader is following, re-pin to the true bottom after that layout change; otherwise closing the
    // keyboard could leave the newest answer just below the fold without any user scroll.
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress to listState.canScrollForward }
            .collect { (scrolling, canScrollForward) ->
                // Only a user gesture changes the decision, not our own programmatic follow.
                if (scrolling) followLatest = !canScrollForward
            }
    }
    LaunchedEffect(store.items.size, streamingLength, followLatest, imeVisible) {
        if (followLatest && store.items.isNotEmpty()) {
            listState.scrollToItem(store.items.lastIndex)
            // scrollToItem pins the item's top; the answer is often taller than the viewport, so
            // follow to the true bottom as well. scrollBy clamps at the end of the list.
            listState.scrollBy(10_000f)
            // Restored content measures a frame late, so a long answered conversation could open
            // with its actions row just below the fold. Once layout has settled (and no stream is
            // still growing), follow to the real end a second time.
            withFrameNanos { }
            if (streamingLength == null && listState.canScrollForward) {
                listState.scrollBy(10_000f)
            }
        }
    }

    ReadingColumn(modifier = modifier.imePadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Wordmark(stringResource(R.string.brand_wordmark))
            Spacer(Modifier.width(12.dp))
            // The trailing host owns whatever the engine contributes; weight keeps a long model
            // name from crowding the wordmark (the chip itself ellipsises inside this box).
            Box(
                modifier = Modifier.weight(1f, fill = false),
                contentAlignment = Alignment.CenterEnd,
            ) {
                SlotList(Slots.ChatTopBarTrailing)
            }
            // Saved conversations are always reachable; a new chat never destroys the old one.
            IconButton(onClick = { showHistory = true }) {
                Icon(
                    imageVector = Icons.Outlined.History,
                    contentDescription = stringResource(R.string.action_history),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (store.items.isNotEmpty()) {
                IconButton(onClick = { store.leaveSafely { store.newConversation() } }) {
                    Icon(
                        imageVector = Icons.Outlined.AddComment,
                        contentDescription = stringResource(R.string.action_new_chat),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                // C3-O1.6: export belongs to the conversation, so it is in the conversation header
                // too, not only in the history row's menu (the same export helpers serve both).
                Box {
                    IconButton(onClick = { showConversationMenu = true }) {
                        Icon(
                            imageVector = Icons.Outlined.MoreVert,
                            contentDescription = stringResource(R.string.action_more),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    DropdownMenu(
                        expanded = showConversationMenu,
                        onDismissRequest = { showConversationMenu = false },
                    ) {
                        // 1.8 personas stay reachable once the chat has turns; the empty state also
                        // shows them as chips, so the seat is not hidden behind a menu on day one.
                        if (store.personas.isNotEmpty()) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.personas_title)) },
                                onClick = {
                                    showConversationMenu = false
                                    showPersonas = true
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.export_markdown)) },
                            onClick = {
                                showConversationMenu = false
                                exportTranscript()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.export_json)) },
                            onClick = {
                                showConversationMenu = false
                                exportTranscript(asJson = true)
                            },
                        )
                    }
                }
            }
        }

        heldModel?.let { held ->
            HeldModelNotice(
                hold = held,
                questionOnDisk = store.questionOnDisk,
                onTryAgain = { store.retryHeldModel(scope) },
                onChooseAnother = onOpenModels,
                onAskAgain = { store.retryHeldAnswer(scope) },
            )
        }

        // 2.9 (UI-7): the isolated model process stopped while answering (text saved) or before it
        // began. This notice replaces the generic inline failure copy for a process-lost turn.
        store.processLost?.let { lost ->
            ModelProcessNotice(
                partialSaved = lost.partialSaved,
                busy = lost.recovering,
                onContinue = { store.continueAfterProcessLoss(scope) },
                onAskAgain = { store.askAgainAfterProcessLoss(scope) },
            )
        }

        Box(Modifier.weight(1f)) {
            if (store.items.isEmpty()) {
                // The composer (meter, document scope, input) leaves a short reading area on a
                // 720x1280 phone; the compact variant drops the girih mark and tightens spacing so
                // the promise, the privacy line and the first suggestion card are fully visible
                // without a scroll, while the deck below still scrolls.
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    // At 200% text the header chip and the wrapped persona row take enough height
                    // that the reading area behaves like the short-viewport case; dropping the mark
                    // keeps the deck hint and the first card above the fold instead of clipping a
                    // line at the scroll edge.
                    val compact = maxHeight < 300.dp || LocalDensity.current.fontScale >= 1.75f
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Spacer(Modifier.height(if (compact) 4.dp else 8.dp))
                        // AC-4/M3: on a fresh install the one working door is labelled and reaches
                        // Library; the header chip keeps its status role beside it.
                        // 2.7.1 (D-2): only when no model is selected. A held or unloaded model is
                        // not a missing one, so "Get a model" must not appear for it.
                        if (engineStatus is EngineStatus.Unloaded && store.selectedModel == null) {
                            Button(
                                onClick = onOpenModels,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp),
                            ) { Text(stringResource(R.string.engine_download_cta)) }
                            Spacer(Modifier.height(if (compact) 8.dp else 12.dp))
                        }
                        // 1.8 personas are visible on the first screen: a seat can be tried before
                        // anything is typed, and its greeting then explains what that seat does.
                        if (store.personas.isNotEmpty()) {
                            PersonaChipRow(
                                personas = store.personas,
                                store = store,
                                activeId = store.activePersona?.id,
                                onSelect = { store.applyPersona(it) },
                                onMore = { showPersonas = true },
                                modifier = Modifier.padding(horizontal = 20.dp),
                            )
                            Spacer(Modifier.height(if (compact) 8.dp else 12.dp))
                        }
                        EmptyConversation(
                            promise = stringResource(R.string.empty_promise),
                            privacy = stringResource(R.string.empty_privacy),
                            suggestionsTitle = stringResource(
                                if (store.activePersona != null) {
                                    R.string.personas_suggestions_title
                                } else {
                                    R.string.suggestions_title
                                },
                            ),
                            suggestionsHint = stringResource(R.string.suggestions_hint),
                            compact = compact,
                            greeting = store.activePersonaGreeting,
                            suggestions = {
                                // A seat's own three questions replace the generic deck, so the
                                // first tap tests the persona instead of the default assistant.
                                val personaSuggestions = store.activePersonaSuggestions
                                val prompts = if (personaSuggestions.isNotEmpty()) {
                                    personaSuggestions
                                } else {
                                    suggestions.map { it.prompt }
                                }
                                prompts.forEachIndexed { index, prompt ->
                                    SuggestionCard(
                                        prompt = prompt,
                                        gloss = if (personaSuggestions.isNotEmpty()) {
                                            null
                                        } else {
                                            suggestions[index].gloss
                                        },
                                        onClick = {
                                            // Sending is the reader's own gesture, so it resumes
                                            // following even if they had scrolled up to read.
                                            followLatest = true
                                            store.send(prompt, scope)
                                        },
                                    )
                                }
                            },
                        )
                        Spacer(Modifier.height(if (compact) 12.dp else 24.dp))
                    }
                }
            } else {
                Box(Modifier.fillMaxSize()) {
                    LazyColumn(
                        state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(22.dp),
                ) {
                    items(store.items, key = { it.id }) { item ->
                        when (item) {
                            is ChatStore.Item.User -> Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.End,
                            ) {
                                // An attachment-only question has no bubble: the chips are the turn.
                                if (item.text.isNotBlank()) UserNote(item.text)
                                if (item.attachments.isNotEmpty()) {
                                    AttachmentChipRow(
                                        attachments = item.attachments,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = if (item.text.isNotBlank()) 8.dp else 0.dp),
                                        // Sent chips sit at the reading end under the note (RTL-mirrored).
                                        arrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                                    )
                                    // P1-11: what was sent is not necessarily all the model read.
                                    attachmentTruncation(item.attachments)?.let { (kept, total) ->
                                        Text(
                                            text = stringResource(
                                                R.string.attachment_truncated,
                                                kept,
                                                total,
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(top = 4.dp),
                                        )
                                    }
                                }
                                // 3.2: a question can be corrected; the answer and everything after
                                // it are replaced, so the action sits on the question, not the answer.
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                ) {
                                    IconButton(
                                        onClick = {
                                            val refusal = when {
                                                store.streaming -> EditResendRejection.BUSY
                                                item.attachments.isNotEmpty() ->
                                                    EditResendRejection.ATTACHMENTS
                                                else -> null
                                            }
                                            if (refusal == null) editTarget = item else editRefusal = refusal
                                        },
                                        modifier = Modifier.size(48.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Edit,
                                            contentDescription = stringResource(R.string.action_edit_resend),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                            }
                            is ChatStore.Item.Assistant -> Column {
                                // P0-2/P0-6: the wait is a visible, worded state, not only a 12 dp
                                // mark: stage, elapsed seconds, live generation speed and a rough ETA.
                                if (item.waitingForModel || item.streaming) {
                                    StreamStatusLine(store = store)
                                }
                                if (!item.waitingForModel) {
                                    // P1-07: a settled answer is selectable, so a phrase can be copied
                                    // or quoted; the streaming answer stays plain so a selection handle
                                    // never fights the token stream's scroll.
                                    if (item.streaming) {
                                        AssistantProse(
                                            text = item.text,
                                            streaming = true,
                                            sources = item.sources,
                                            sourcesLabel = stringResource(R.string.sources_label),
                                        )
                                    } else {
                                        SelectionContainer {
                                            AssistantProse(
                                                text = item.text,
                                                streaming = false,
                                                sources = item.sources,
                                                sourcesLabel = stringResource(R.string.sources_label),
                                            )
                                        }
                                    }
                                }
                                if (!item.streaming && !item.stopped && item.citations.isNotEmpty()) {
                                    // P1-10: the chip carries the same [n] the prose cites; a restored
                                    // turn derives it from the saved answer, and a retrieved-only set is
                                    // labelled as such instead of promising "sources used".
                                    CitationChips(
                                        citations = item.citations,
                                        numbers = item.citationNumbers.ifEmpty {
                                            citedNumbersIn(item.text, item.citations.size)
                                        },
                                        label = stringResource(
                                            if (item.citationsRetrieved) {
                                                R.string.citations_retrieved_label
                                            } else {
                                                R.string.citations_label
                                            },
                                        ),
                                        onCitationClick = { selectedCitation = it },
                                        modifier = Modifier.padding(top = 10.dp),
                                    )
                                }
                                if (!item.streaming && !item.failed && !item.stopped &&
                                    !item.waitingForModel && item.text.isNotBlank()
                                ) {
                                    // Regenerate only the newest answer: older turns cannot be re-run
                                    // without discarding everything after them.
                                    val isNewest = item.id == store.items.lastOrNull()?.id
                                    AnswerActions(
                                            copyLabel = stringResource(R.string.action_copy_answer),
                                            copiedLabel = stringResource(R.string.action_copied),
                                            copied = copiedAnswerId == item.id,
                                            onCopy = {
                                                // P1-06: the clipboard gets the rendered prose, not the
                                                // Markdown source the reader never sees.
                                                clipboard.setText(
                                                    AnnotatedString(renderedAnswerText(item.text)),
                                                )
                                                copiedAnswerId = item.id
                                            },
                                            regenerateLabel = if (isNewest) {
                                                stringResource(R.string.action_regenerate)
                                            } else {
                                                null
                                            },
                                            onRegenerate = if (isNewest) {
                                                { store.regenerate(scope) }
                                            } else {
                                                null
                                            },
                                        ) {
                                            // P1-07: share the settled answer as the text it reads as.
                                            IconButton(
                                                onClick = {
                                                    ConversationFiles.share(
                                                        context,
                                                        shareTitle,
                                                        fallbackTitle,
                                                        renderedAnswerText(item.text),
                                                        "text/plain",
                                                    )
                                                },
                                                modifier = Modifier.size(48.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Share,
                                                    contentDescription = stringResource(
                                                        R.string.action_share_answer,
                                                    ),
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(20.dp),
                                                )
                                            }
                                            // Contributed actions: the provider tells them which
                                            // answer they act on (P3 report, M13 read-aloud).
                                            CompositionLocalProvider(
                                                LocalChatAnswerContext provides ChatAnswerContext(
                                                    messageId = item.id.toString(),
                                                    answerText = item.text,
                                                ),
                                            ) {
                                                SlotRow(Slots.ChatAnswerActions)
                                            }
                                        }
                                        // docs/58 W3: model provenance, the retry action and the
                                        // previous attempt sit under the answer they describe.
                                        if (isNewest) {
                                            RetryOnAnotherModel(store = store, item = item, scope = scope)
                                        }
                                }
                                // A1: the notice belongs to the newest answer only. Rendering it
                                // inside the item loop put it under every earlier answer too.
                                if (item.id == store.items.lastOrNull()?.id && store.answerLanguageMismatch()) {
                                    // P0-8: an English answer to an Arabic question is offered the
                                    // proven fix instead of being left to the reader to notice.
                                    Text(
                                        text = stringResource(R.string.answer_language_mismatch),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .padding(top = 8.dp)
                                            .statusLiveRegion(),
                                    )
                                    TextButton(onClick = { store.regenerateInArabic(scope) }) {
                                        Text(stringResource(R.string.action_regenerate_arabic))
                                    }
                                }
                                if (!item.streaming && !item.failed && !item.stopped && item.truncated) {
                                    // P1-11: the answer ended at the token ceiling, not at an ending;
                                    // it otherwise reads as complete, and continue resumes it.
                                    Text(
                                        text = stringResource(R.string.answer_truncated),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .padding(top = 8.dp)
                                            .statusLiveRegion(),
                                    )
                                    if (item.id == store.items.lastOrNull()?.id) {
                                        TextButton(onClick = { store.continueStopped(scope) }) {
                                            Text(stringResource(R.string.action_continue))
                                        }
                                    }
                                }
                                if (item.stopped) {
                                    // P1-09: a stopped answer with text is visibly partial and offers
                                    // continue/retry, never the finished-answer actions above.
                                    Text(
                                        text = stringResource(R.string.answer_stopped_partial),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .padding(top = 8.dp)
                                            .statusLiveRegion(),
                                    )
                                    Row {
                                        // V-09: the two actions were «متابعة» and «إعادة المحاولة» at
                                        // the same weight, with nothing saying what differed. Now
                                        // the words state the difference: keep the partial answer, or
                                        // discard it and start the turn again.
                                        TextButton(onClick = { store.continueStopped(scope) }) {
                                            Text(stringResource(R.string.action_continue_answer))
                                        }
                                        TextButton(onClick = { store.retry(scope) }) {
                                            Text(stringResource(R.string.action_start_over))
                                        }
                                        // P1-08: the answer this regenerate replaced is recoverable.
                                        if (store.canUndoRegenerate) {
                                            TextButton(onClick = { store.undoRegenerate() }) {
                                                Text(stringResource(R.string.action_restore_previous_answer))
                                            }
                                        }
                                    }
                                }
                                if (item.failed) {
                                    // UI-7: a process-lost turn is presented by ModelProcessNotice above
                                    // the transcript, never by the generic inline failure copy.
                                    if (item.failureReason != ChatStore.PROCESS_LOST) {
                                    val reason = item.failureReason
                                    // B5-4: the sentence + remedy + action all come from the one
                                    // data-driven EngineReasons mapping below, shared with the engine
                                    // chip and the model page.
                                    val copy = engineFailureCopy(reason)
                                    val quiet = reason == ChatStore.STOPPED
                                    // AC-2: the refusal prints the budget that actually refused
                                    // this turn, not a hardcoded window size. The numbers come from
                                    // the same TokenBudget the meter renders.
                                    val budget = item.failedBudget
                                    val sentence = if (reason == ChatStore.PROMPT_TOO_LONG && budget != null) {
                                        stringResource(
                                            R.string.error_prompt_too_long,
                                            budget.promptBudget,
                                            budget.contextTokens,
                                        )
                                    } else {
                                        stringResource(copy.sentence)
                                    }
                                    Text(
                                        text = sentence,
                                        style = MaterialTheme.typography.bodyMedium,
                                        // A user-stopped turn is a state, not an error: keep it quiet.
                                        color = if (quiet) {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        } else {
                                            MaterialTheme.colorScheme.error
                                        },
                                        // P1-19: failure is a status change; announce it once.
                                        modifier = Modifier.statusLiveRegion(),
                                    )
                                    copy.remedy?.let { remedy ->
                                        Text(
                                            text = stringResource(remedy),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(top = 2.dp),
                                        )
                                    }
                                    Row {
                                        // P0-3 remedy: an over-long question can be taken back and
                                        // shortened instead of being a dead end.
                                        if (copy.action == EngineFailureRemedy.TRIM_QUESTION) {
                                            TextButton(
                                                onClick = { store.retakeLastQuestion()?.let { store.updateDraft(it) } },
                                            ) {
                                                Text(stringResource(R.string.action_trim_question))
                                            }
                                        }
                                        // AC-2: retrying an over-long prompt resends the identical
                                        // prompt; this failure offers a new chat or the trim action
                                        // instead, so the only way forward is a shorter question.
                                        if (reason == ChatStore.PROMPT_TOO_LONG) {
                                            TextButton(onClick = { store.leaveSafely { store.newConversation() } }) {
                                                Text(stringResource(R.string.action_new_chat))
                                            }
                                        } else if (reason != ChatStore.NO_MODEL || engineReady) {
                                            // AC-4/M3: with no model, retry can only fail the same
                                            // way; the labelled action above opens the Library instead.
                                            TextButton(onClick = { store.retry(scope) }) {
                                                Text(stringResource(R.string.action_retry))
                                            }
                                        }
                                        // P0-2: the one model route is Library → Models, not Settings.
                                        // B5-4: the mapping decides which failures get the route, so a
                                        // lighter-model or vision-model remedy offers the same door.
                                        if (copy.action == EngineFailureRemedy.OPEN_LIBRARY ||
                                            copy.action == EngineFailureRemedy.LIGHTER_MODEL ||
                                            copy.action == EngineFailureRemedy.VISION_MODEL
                                        ) {
                                            TextButton(onClick = onOpenModels) {
                                                Text(stringResource(R.string.action_open_library))
                                            }
                                        }
                                        // P1-08: a failed replacement never destroys the old answer.
                                        if (store.canUndoRegenerate) {
                                            TextButton(onClick = { store.undoRegenerate() }) {
                                                Text(stringResource(R.string.action_restore_previous_answer))
                                            }
                                        }
                                    }
                                    }
                                }
                            }
                        }
                    }
                    if (store.interruptedTurn) {
                        // P1-12 / docs/50 row 5: the stored transcript ends on a question with no
                        // saved answer. That is all the store can know — a process death, a user stop
                        // before the first token and an imported transcript ending on a question all
                        // persist the same shape, because failed/stopped answers are not durable turns
                        // — so the sentence claims only what is stored and never says the answer was
                        // interrupted. The action offers to generate the missing answer instead.
                        item(key = "interrupted-turn") {
                            Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                                Text(
                                    text = stringResource(R.string.answer_interrupted),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.statusLiveRegion(),
                                )
                                TextButton(onClick = { store.retryInterrupted(scope) }) {
                                    Text(stringResource(R.string.action_retry))
                                }
                            }
                        }
                    }
                }
                    // P1-05: the reader scrolled away from the stream; this pill offers to follow
                    // again, without stealing the position back.
                    if (!followLatest) {
                        TextButton(
                            onClick = { followLatest = true },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.KeyboardArrowDown,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.chat_jump_to_latest))
                        }
                    }
                }
            }
        }

        // P0-5: a failed save is never silent; the transcript stays on screen until it is saved or
        // exported.
        ChatStatusSlot(
            store = store,
            onExport = { exportTranscript() },
            onManageStorage = onOpenModels,
        )

        // A meter of a conversation that does not exist yet is noise over the empty state (and it
        // costs the empty state a whole row on small phones); it appears with the first turn.
        if (store.items.isNotEmpty()) {
            // 1.8: the seat stays visible on a chat that already has turns; the chip both names it
            // and opens the same sheet the empty state's chips open.
            store.activePersona?.let { persona ->
                PersonaBadge(
                    name = store.personaName(persona),
                    onChange = { showPersonas = true },
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
                )
            }
            // V-10: speed appears once, in the answer's stats line (or the wait line while it
            // writes); the meter shows only how full the context window is and stays visible
            // throughout the stream.
            PromptMeter(
                budget = store.tokenBudget,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }

        // M8: what this conversation is grounded in. Always present when RAG is composed, so the
        // capability is discoverable before the first document is imported; the picker explains the
        // empty library instead of the composer staying silent.
        if (store.ragEnabled) {
            val scopedDocuments = store.documents.filter { it.id in store.documentScope }
            DocumentScopeRow(
                scope = scopedDocuments,
                documentsAvailable = store.documentsAvailable,
                enabled = !store.streaming,
                onOpenPicker = { showDocumentPicker = true },
                onRemove = { store.removeDocumentFromScope(it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 2.dp),
            )
        }

        // Queued attachments sit between the meter and the composer: they belong to the next request,
        // not to the transcript yet, and each chip can be removed before sending.
        AttachmentChipRow(
            attachments = store.pendingAttachments,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
            onRemove = { store.removePendingAttachment(it.id) },
        )
        // P1-11: the model reads a bounded prefix of a long attachment; say so before it is sent.
        attachmentTruncation(store.pendingAttachments)?.let { (kept, total) ->
            Text(
                text = stringResource(R.string.attachment_truncated, kept, total),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 2.dp),
            )
        }

        // M9 (VIS-4): an image turn gets prompt shortcuts once an image is queued, so the user does
        // not have to guess what a vision model can answer. A chip only fills the composer.
        if (!store.streaming && store.pendingAttachments.any { it.kind == AttachmentKind.IMAGE }) {
            ImagePromptSuggestionRow(
                suggestions = ImagePromptSuggestion.entries,
                onSelect = { store.updateDraft(it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 2.dp),
            )
        }

        // M10: contributed rows above the composer (dictation status strip). The chat screen owns the
        // position; the voice feature owns the content.
        SlotList(key = Slots.ChatComposerAbove)

        ChatComposer(
            value = input,
            onValueChange = { store.updateDraft(it) },
            placeholder = stringResource(R.string.chat_placeholder),
            sendDescription = stringResource(R.string.action_send),
            stopDescription = stringResource(R.string.action_stop),
            streaming = store.streaming,
            onSend = {
                // The store clears the draft as part of a real send (and only when it is what was
                // sent), so a suggestion card cannot wipe unrelated half-written text.
                if (input.isNotBlank() || store.pendingAttachments.isNotEmpty()) {
                    // Sending is the reader's own gesture, so it resumes following even if they
                    // had scrolled up to read; otherwise the new turn lands below the fold and
                    // the send looks like nothing happened (found in 1.5.0 first contact).
                    followLatest = true
                    store.send(input, scope)
                }
            },
            onStop = { store.stop() },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            // 2.6.0 screens V-01: SlotList is a Column; using it here stacked the calculator above
            // the mic and inflated the bar to ≈105 dp. SlotRow is the composer-toolbar host, so both
            // contributors sit on one action row at the same 48 dp baseline.
            trailing = { SlotRow(Slots.ChatComposerTrailing) },
            leading = {
                // Attaching is a request to add to this turn; while an answer streams the turn is
                // already on its way, so the affordance is present but disabled (tonally, not hidden).
                IconButton(
                    onClick = { showAttachSheet = true },
                    enabled = !store.streaming,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AttachFile,
                        contentDescription = stringResource(R.string.action_attach),
                        tint = if (store.streaming) {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            },
            // A queued attachment is enough to send: its text is the question.
            sendEnabled = input.isNotBlank() || store.pendingAttachments.isNotEmpty(),
        )
    }

    // The sheet steps aside while the dialog is up; cancelling the dialog brings it back so the user
    // does not have to find the paperclip again.
    if (showAttachSheet && !showSharedText) {
        AttachmentSheet(
            gate = store.attachmentGate,
            onDismiss = { showAttachSheet = false },
            actions = mapOf(
                AttachmentKind.SHARED_TEXT to {
                    // Read the clipboard only here, on an explicit tap. A failed read opens an empty
                    // dialog (and the empty-text error) instead of silently attaching nothing.
                    sharedTextSeed = runCatching { clipboard.getText()?.text }.getOrNull().orEmpty()
                    showSharedText = true
                },
                AttachmentKind.IMAGE to {
                    // One image source dialog keeps the sheet to one row per kind while still
                    // offering both gallery and camera.
                    showAttachSheet = false
                    showImageSource = true
                },
                AttachmentKind.DOCUMENT to {
                    // A document is not queued on the turn: it joins the conversation's grounding
                    // scope through the RAG library, which is also why the sheet hands off to it.
                    showAttachSheet = false
                    showDocumentPicker = true
                },
            ),
        )
    }
    if (showDocumentPicker) {
        DocumentPickerSheet(
            documents = store.documents,
            scopeIds = store.documentScope.toSet(),
            documentsAvailable = store.documentsAvailable,
            importing = store.importingDocument,
            importRejection = store.documentImportRejection,
            onToggle = { id ->
                if (id in store.documentScope) {
                    store.removeDocumentFromScope(id)
                } else {
                    store.addDocumentToScope(id)
                }
            },
            onSelectAll = { store.selectAllReadyDocuments() },
            onImport = { temporary ->
                importTemporary = temporary
                documentPicker.launch(DocumentPicker.MIME_TYPES)
            },
            onDismissImportError = { store.dismissDocumentImportError() },
            onDismiss = { showDocumentPicker = false },
        )
    }
    selectedCitation?.let { citation ->
        CitationSheet(citation = citation, onDismiss = { selectedCitation = null })
    }
    if (showSharedText) {
        SharedTextDialog(
            initialText = sharedTextSeed,
            onDismiss = { showSharedText = false },
            onAttach = { text, name -> store.attachSharedText(text, name) },
            onAttached = {
                showSharedText = false
                showAttachSheet = false
            },
        )
    }
    if (showImageSource) {
        ImageSourceDialog(
            onDismiss = { showImageSource = false },
            onGallery = {
                showImageSource = false
                imagePicker.launch(ImagePicker.MIME_TYPES)
            },
            onCamera = {
                showImageSource = false
                val capture = ImagePicker.captureTarget(context)
                if (capture == null) {
                    imageAttachError = ImageAttachError.REJECTED
                } else {
                    pendingCapture = capture
                    cameraLauncher.launch(capture.uri)
                }
            },
        )
    }
    imageAttachError?.let { error ->
        AlertDialog(
            onDismissRequest = { imageAttachError = null },
            title = { Text(stringResource(R.string.image_source_title)) },
            text = {
                Text(
                    stringResource(
                        if (error == ImageAttachError.NO_VISION) {
                            R.string.image_attach_no_vision
                        } else {
                            R.string.image_attach_failed
                        },
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = { imageAttachError = null }) {
                    Text(stringResource(R.string.action_close))
                }
            },
        )
    }

    // 3.2: the edit dialog and the refusal sentence an edit can produce. The chat surface has no
    // snackbar host, so a refusal uses the same dialog pattern as the attach errors.
    editTarget?.let { target ->
        EditResendDialog(
            target = target,
            onDismiss = { editTarget = null },
            onSave = { text ->
                when (val result = store.editAndResend(target.id, text, scope)) {
                    EditResendResult.Sent -> {
                        editTarget = null
                        editRefusal = null
                    }
                    is EditResendResult.Rejected -> {
                        editTarget = null
                        editRefusal = result.reason
                    }
                }
            },
        )
    }
    editRefusal?.let { reason ->
        AlertDialog(
            onDismissRequest = { editRefusal = null },
            title = { Text(stringResource(R.string.action_edit_resend)) },
            text = { Text(stringResource(reason.sentence())) },
            confirmButton = {
                TextButton(onClick = { editRefusal = null }) {
                    Text(stringResource(R.string.action_close))
                }
            },
        )
    }
    if (showPersonas) {
        PersonaSheet(store = store, onDismiss = { showPersonas = false })
    }
}

/**
 * 3.2: corrects one question. Save is unavailable for a blank question (the store refuses it as
 * well); the warning states that the answer and everything after it are replaced, so the
 * destructive half is visible before the tap.
 */
@Composable
private fun EditResendDialog(
    target: ChatStore.Item.User,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var value by remember(target.id) { mutableStateOf(target.text) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.edit_resend_title)) },
        text = {
            Column {
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    maxLines = 6,
                    placeholder = { Text(stringResource(R.string.edit_resend_hint)) },
                )
                Text(
                    text = stringResource(R.string.edit_resend_warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(value) }, enabled = value.isNotBlank()) {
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

/** 3.2: one localised sentence per refused edit; every value has a row so none is a dead tap. */
private fun EditResendRejection.sentence(): Int = when (this) {
    EditResendRejection.BUSY -> R.string.edit_resend_busy
    EditResendRejection.BLANK -> R.string.edit_resend_blank
    EditResendRejection.NOT_FOUND -> R.string.edit_resend_failed
    EditResendRejection.ATTACHMENTS -> R.string.edit_resend_attachments
}

/**
 * P1-11: the first attachment the model would read only in part, as (characters kept, characters
 * attached). Null when every attachment fits the prompt budget.
 */
private fun attachmentTruncation(attachments: List<Attachment>): Pair<Int, Int>? =
    attachments.firstNotNullOfOrNull { attachment ->
        attachment.extractedText?.length
            ?.takeIf { it > AttachmentLimits.Default.promptChars }
            ?.let { AttachmentLimits.Default.promptChars to it }
    }

/**
 * P0-6: the legible wait line for one turn. Stage words come from this store's own stream events
 * (retrieval / prefill / writing), elapsed seconds from the stage clock, and the speed/ETA from the
 * live token count — so the first 27 s are no longer silence with a spinning mark.
 */
@Composable
private fun StreamStatusLine(store: ChatStore) {
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(store.stage, store.streaming) {
        while (store.streaming) {
            now = System.currentTimeMillis()
            delay(500)
        }
    }
    val stage = store.stage ?: return
    val elapsed = ((now - store.stageSince).coerceAtLeast(0L) / 1_000L).toInt()
    val speed = store.liveSpeed()
    val eta = store.etaSeconds()
    Row(
        modifier = Modifier.padding(bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(
                when (stage) {
                    ChatStore.Stage.LOADING_MODEL -> R.string.wait_loading_model
                    ChatStore.Stage.RETRIEVING -> R.string.wait_retrieving
                    ChatStore.Stage.PREPARING -> R.string.wait_preparing
                    ChatStore.Stage.WRITING -> R.string.wait_writing
                },
            ),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(R.string.wait_elapsed, elapsed),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (stage == ChatStore.Stage.WRITING && speed != null && speed > 0.05f) {
            Text(
                text = stringResource(R.string.wait_speed, formatSpeed(speed)),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (eta != null) {
                Text(
                    text = stringResource(R.string.wait_eta, eta),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else if (stage != ChatStore.Stage.LOADING_MODEL && stage != ChatStore.Stage.WRITING &&
            store.lastPrefillMs > 0.0
        ) {
            // The previous answer measured prefill on this device; quote it instead of pretending to
            // know the future.
            Text(
                text = stringResource(
                    R.string.wait_prefill_typical,
                    (store.lastPrefillMs / 1_000.0).roundToInt(),
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Text from outside the composer joins what is typed instead of replacing it. */
private fun joinDraft(typed: String, added: String): String =
    if (typed.isBlank()) added else typed.trimEnd() + " " + added

/** Why the last image attach produced no queued chip; both map to a localised sentence. */
private enum class ImageAttachError { NO_VISION, REJECTED }

/** B5-4: the one action a failed engine turn offers next to its sentence. */
enum class EngineFailureRemedy {
    /** Go to the Library and pick/load a model. */
    OPEN_LIBRARY,

    /** A model that does not fit this device: offer the lighter catalogue entries. */
    LIGHTER_MODEL,

    /** A model without vision: offer a vision-capable model. */
    VISION_MODEL,

    /** The question or attachment is too long: hand it back for editing. */
    TRIM_QUESTION,

    /** Nothing to hand back; retry is the only next step (it is always offered). */
    RETRY,

    /** A user action or a scope the chat itself owns; no separate remedy button. */
    NONE,
}

/**
 * B5-4: one row of the engine-failure table. [sentence] says what happened and [remedy] says the one
 * next step in the same words the surface renders; [action] is what the surface makes tappable, so
 * copy and affordance can never drift apart. Both ids are chat resources and are merged into the app,
 * which is why the engine chip and the model page can render this table too.
 */
data class EngineFailureCopy(
    val sentence: Int,
    val remedy: Int?,
    val action: EngineFailureRemedy,
)

/**
 * B5-4: the stable [EngineReasons] code -> localized sentence + remedy mapping, in the same shape as
 * the downloads reason mapping: every constant has its own row, and an unknown code falls back to the
 * honest generic sentence instead of pretending to know. The input is the raw stored reason, so this
 * stays a pure function the JVM test can walk over every EngineReasons constant.
 */
fun engineFailureCopy(reason: String?): EngineFailureCopy = when (reason) {
    EngineReasons.NO_MODEL -> EngineFailureCopy(
        R.string.error_no_model,
        R.string.engine_remedy_open_library,
        EngineFailureRemedy.OPEN_LIBRARY,
    )
    EngineReasons.LOAD_FAILED -> EngineFailureCopy(
        R.string.error_model_load_failed,
        R.string.engine_remedy_lighter_model,
        EngineFailureRemedy.LIGHTER_MODEL,
    )
    EngineReasons.GENERATION_FAILED -> EngineFailureCopy(
        R.string.error_generation_failed,
        R.string.engine_remedy_retry,
        EngineFailureRemedy.RETRY,
    )
    EngineReasons.NO_OUTPUT -> EngineFailureCopy(
        R.string.error_no_output,
        R.string.engine_remedy_retry,
        EngineFailureRemedy.RETRY,
    )
    EngineReasons.PROMPT_TOO_LONG -> EngineFailureCopy(
        R.string.error_prompt_too_long,
        R.string.engine_remedy_trim,
        EngineFailureRemedy.TRIM_QUESTION,
    )
    EngineReasons.PROMPT_FORMAT_FAILED -> EngineFailureCopy(
        R.string.error_prompt_format_failed,
        R.string.engine_remedy_trim,
        EngineFailureRemedy.TRIM_QUESTION,
    )
    EngineReasons.STOPPED -> EngineFailureCopy(
        R.string.error_stopped,
        remedy = null,
        action = EngineFailureRemedy.NONE,
    )
    EngineReasons.VISION_PROJECTOR_FAILED -> EngineFailureCopy(
        R.string.error_vision_projector_failed,
        R.string.engine_remedy_lighter_model,
        EngineFailureRemedy.LIGHTER_MODEL,
    )
    EngineReasons.VISION_PROJECTOR_NO_VISION -> EngineFailureCopy(
        R.string.error_vision_projector_no_vision,
        R.string.engine_remedy_vision_model,
        EngineFailureRemedy.VISION_MODEL,
    )
    EngineReasons.VISION_UNAVAILABLE -> EngineFailureCopy(
        R.string.error_vision_unavailable,
        R.string.engine_remedy_vision_model,
        EngineFailureRemedy.VISION_MODEL,
    )
    EngineReasons.VISION_IMAGE_FAILED -> EngineFailureCopy(
        R.string.error_vision_image_failed,
        R.string.engine_remedy_retry,
        EngineFailureRemedy.RETRY,
    )
    EngineReasons.RAG_NO_SOURCES -> EngineFailureCopy(
        // The sentence itself already names the two honest moves (widen the scope or ask again).
        R.string.error_rag_no_sources,
        remedy = null,
        action = EngineFailureRemedy.NONE,
    )
    EngineReasons.PROCESS_LOST -> EngineFailureCopy(
        R.string.error_engine_process_lost,
        R.string.engine_remedy_retry,
        EngineFailureRemedy.RETRY,
    )
    EngineReasons.MODEL_ON_HOLD -> EngineFailureCopy(
        // 2.7.1 (UI-2): the notice above the transcript carries the choices; this is only the turn
        // line for a question typed while the model is held, so it names the state and stops.
        R.string.error_model_on_hold,
        remedy = null,
        action = EngineFailureRemedy.NONE,
    )
    else -> EngineFailureCopy(
        R.string.error_engine,
        R.string.engine_remedy_retry,
        EngineFailureRemedy.RETRY,
    )
}
/**
 * docs/58 W3: the answering model, the non-destructive retry action with its fit-filtered picker,
 * and the previous attempt once a retry replaced it. Both attempts are data on the turn, so the
 * block never depends on two models being resident.
 */
@Composable
private fun RetryOnAnotherModel(
    store: ChatStore,
    item: ChatStore.Item.Assistant,
    scope: CoroutineScope,
) {
    var pickerOpen by remember(item.id) { mutableStateOf(false) }
    var showPrevious by remember(item.id) { mutableStateOf(false) }
    item.modelName?.takeIf { it.isNotBlank() }?.let { name ->
        Text(
            text = stringResource(R.string.answer_model, name),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
    // docs/59 A-2: this answer's own measurement, so a two-model comparison shows both sides.
    item.stats?.let { AttemptStatsLine(it) }
    when (val state = store.retryState) {
        is ChatStore.RetryState.Switching -> RetryStatusText(
            stringResource(R.string.retry_switching, state.displayName),
        )
        ChatStore.RetryState.Running -> RetryStatusText(stringResource(R.string.retry_running))
        is ChatStore.RetryState.Done -> RetryStatusText(
            stringResource(R.string.retry_done, state.displayName),
        )
        is ChatStore.RetryState.Failed -> RetryStatusText(stringResource(retryFailureText(state.reason)))
        ChatStore.RetryState.Idle -> Unit
    }
    item.previousAttempt?.let { attempt ->
        TextButton(onClick = { showPrevious = !showPrevious }) {
            Text(
                stringResource(
                    if (showPrevious) R.string.previous_attempt_hide else R.string.previous_attempt_show,
                ),
            )
        }
        if (showPrevious) {
            val model = attempt.modelName.takeIf { it.isNotBlank() }
            Text(
                text = if (model != null) {
                    stringResource(R.string.previous_attempt, model)
                } else {
                    stringResource(R.string.previous_attempt_named)
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            attempt.stats?.let { AttemptStatsLine(it) }
            Text(
                text = attempt.text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
    if (store.retryCanOffer()) {
        TextButton(onClick = { pickerOpen = true }) {
            Text(stringResource(R.string.action_retry_other_model))
        }
    }
    if (pickerOpen) {
        val candidates = store.retryCandidates()
        AlertDialog(
            onDismissRequest = { pickerOpen = false },
            title = { Text(stringResource(R.string.retry_pick_title)) },
            text = {
                Column {
                    Text(
                        text = stringResource(R.string.retry_pick_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    candidates.forEach { candidate ->
                        val fit = when (candidate.fit) {
                            RetryFit.FITS -> stringResource(R.string.retry_fit_fits)
                            else -> stringResource(R.string.retry_fit_tight)
                        }
                        TextButton(
                            onClick = {
                                pickerOpen = false
                                store.retryWithAnotherModel(scope, candidate.modelId)
                            },
                        ) {
                            Text(candidate.displayName + " · " + fit)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { pickerOpen = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

/**
 * docs/59 A-2: one measured attempt, in the same one-decimal units the engine's STATS line reports.
 * An engine that measured nothing has no line here; nothing is estimated or remembered.
 */
@Composable
private fun AttemptStatsLine(stats: AttemptStats) {
    val speed = AttemptStatsFormat.speed(stats) ?: return
    val tokens = stats.generatedTokens
    val prefill = AttemptStatsFormat.prefillSeconds(stats)
    Text(
        text = if (prefill != null) {
            stringResource(R.string.attempt_measured_prefill, tokens, speed, prefill)
        } else {
            stringResource(R.string.attempt_measured, tokens, speed)
        },
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 2.dp),
    )
}

/** docs/58 W3: one line of retry state, announced when it settles (never a silent switch). */
@Composable
private fun RetryStatusText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 6.dp).statusLiveRegion(),
    )
}

/** docs/58 W3: the typed retry failure is user-facing copy, never a raw code. */
private fun retryFailureText(reason: String): Int = when (reason) {
    ChatStore.RETRY_SWITCH_FAILED -> R.string.retry_failed_switch
    ChatStore.RETRY_FAILED -> R.string.retry_failed
    ChatStore.RETRY_NOT_ALLOWED -> R.string.retry_not_allowed
    else -> R.string.retry_failed
}

/**
 * 1.8 personas: the first-screen chips. One tap applies a seat immediately, and "more" opens the
 * sheet with each seat's description, greeting preview and recommended model.
 *
 * 2.6.0 screens V-08: the old horizontal strip hard-clipped the last chip against the pinned
 * «المزيد» button and fixed every chip at 40 dp. A wrapped FlowRow gives each chip its own full
 * bounds at the 48 dp target and lets a long localised name take a second line instead of being cut
 * mid-glyph. The first four seats stay on the first screen; «المزيد» opens the sheet with all five,
 * which keeps one tidy chip row at the default scale instead of a lone button on a second row.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PersonaChipRow(
    personas: List<PromptPreset>,
    store: ChatStore,
    activeId: String?,
    onSelect: (String) -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        personas.take(4).forEach { persona ->
            FilterChip(
                selected = persona.id == activeId,
                onClick = { onSelect(persona.id) },
                label = {
                    Text(
                        text = store.personaName(persona),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                // A chip can wrap its label but never runs past the screen edge; two lines absorb
                // the 1.3×/2.0× font scales without clipping the glyph or the touch target.
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .widthIn(max = 280.dp),
            )
        }
        TextButton(onClick = onMore, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.personas_more))
        }
    }
}

/** The active seat on a chat that already has turns; the chip names it and opens the sheet. */
@Composable
private fun PersonaBadge(
    name: String,
    onChange: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.personas_active, name),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onChange) {
            Text(stringResource(R.string.personas_change))
        }
    }
}

/**
 * 1.8 personas: one sheet, five curated seats. Each row shows what the seat is for, its greeting on
 * an empty chat and the model it was written for; selecting it applies the seat to this
 * conversation only. There is no account, avatar or marketplace here (docs/58 G6).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PersonaSheet(
    store: ChatStore,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val activeId = store.activePersona?.id
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.personas_title),
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = stringResource(R.string.personas_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            store.personas.forEach { persona ->
                PersonaRow(
                    persona = persona,
                    store = store,
                    selected = persona.id == activeId,
                    onClick = {
                        store.applyPersona(persona.id)
                        onDismiss()
                    },
                )
            }
            if (activeId != null) {
                TextButton(
                    onClick = {
                        store.applyPersona(null)
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.personas_clear))
                }
            }
        }
    }
}

@Composable
private fun PersonaRow(
    persona: PromptPreset,
    store: ChatStore,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        color = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = store.personaName(persona),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                if (selected) {
                    Text(
                        text = stringResource(R.string.personas_selected),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Text(
                text = store.personaDescription(persona),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val greeting = store.personaGreeting(persona)
            if (greeting.isNotBlank()) {
                Text(
                    text = greeting,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            persona.recommendedModel?.takeIf { it.isNotBlank() }?.let { model ->
                Text(
                    text = stringResource(R.string.personas_recommended_model, model),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

