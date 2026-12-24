package app.sirrak.feature.chat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.sirrak.core.rag.ExtractionSource
import app.sirrak.core.rag.RagDocument
import app.sirrak.core.rag.RagImportRejection
import app.sirrak.core.rag.RagLimits
import app.sirrak.core.rag.RagPrompt
import app.sirrak.core.rag.RagService
import app.sirrak.core.rag.RagStatus
import app.sirrak.core.runtime.Attachment
import app.sirrak.core.runtime.AttachmentGate
import app.sirrak.core.runtime.AttachmentImport
import app.sirrak.core.runtime.AttachmentKind
import app.sirrak.core.runtime.AttachmentPolicy
import app.sirrak.core.runtime.AttachmentPrompt
import app.sirrak.core.runtime.AttachmentSource
import app.sirrak.core.runtime.AttachmentStore
import app.sirrak.core.runtime.AttachmentValidation
import app.sirrak.core.runtime.AppLanguage
import app.sirrak.core.runtime.AttemptStats
import app.sirrak.core.runtime.ChatBudget
import app.sirrak.core.runtime.ChatTurn
import app.sirrak.core.runtime.Citation
import app.sirrak.core.runtime.SharedIntake
import app.sirrak.core.runtime.ContentRepository
import app.sirrak.core.runtime.Conversation
import app.sirrak.core.runtime.ConversationLibrary
import app.sirrak.core.runtime.ConversationRecovery
import app.sirrak.core.runtime.ConversationStore
import app.sirrak.core.runtime.ConversationSummary
import app.sirrak.core.runtime.ContextWindowProvider
import app.sirrak.core.runtime.EngineChunk
import app.sirrak.core.runtime.EngineReasons
import app.sirrak.core.runtime.EngineStats
import app.sirrak.core.runtime.EngineStatus
import app.sirrak.core.runtime.GenerationContinuation
import app.sirrak.core.runtime.GenerationOptions
import app.sirrak.core.runtime.GenerationOverrides
import app.sirrak.core.runtime.GenerationSettingsProvider
import app.sirrak.core.runtime.GenerationSpeed
import app.sirrak.core.runtime.ImageInput
import app.sirrak.core.runtime.ImagePreparer
import app.sirrak.core.runtime.InferenceEngine
import app.sirrak.core.runtime.InstalledModel
import app.sirrak.core.runtime.PreviousAttempt
import app.sirrak.core.runtime.PromptPreset
import app.sirrak.core.runtime.Role
import app.sirrak.core.runtime.SourceRef
import app.sirrak.core.runtime.TokenBudget
import app.sirrak.core.runtime.TokenEstimate
import app.sirrak.core.runtime.UnfinishedChats
import app.sirrak.core.runtime.asAttemptStats
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Conversation state holder. Knows nothing about Compose screens, Android or a concrete engine: it
 * talks to [InferenceEngine] and is driven by a caller-supplied scope, so a real engine swap is one
 * composition line. Failed or stopped turns stay visible instead of vanishing.
 *
 * Conversation memory is a [ConversationStore] seam (nullable: previews and tests stay in-memory).
 * The store restores on creation and saves after every change that a user would expect to survive
 * process death: the question immediately, and the answer once generation settles.
 *
 * M7 attachments are an unsent queue ([pendingAttachments]) plus durable metadata on each user turn;
 * the bytes live behind [AttachmentStore]. The queue belongs to the conversation on screen, so
 * switching or deleting a conversation removes what was never sent instead of leaving orphan files.
 */
class ChatStore(
    private val engine: InferenceEngine,
    private val library: ContentRepository,
    /** Optional app-owned scope: turns keep streaming when the screen leaves composition. */
    private val appScope: CoroutineScope? = null,
    /**
     * 2.0 B1: the host's bounded-continuation seam. Null keeps tests and previews exactly as before:
     * a turn still streams on [appScope], nothing reports it and no outside stop exists.
     */
    private val continuation: GenerationContinuation? = null,
    /** Optional durable memory; null keeps this store purely in-memory. */
    private val conversation: ConversationStore? = null,
    /**
     * Supplies the per-request generation layers (params, template, system prompt). Defaults to the
     * engine's own defaults so tests and demos never depend on the model-control service.
     */
    private val generationSettings: GenerationSettingsProvider = GenerationSettingsProvider.Default,
    /**
     * Optional multi-conversation library (M6). When present it owns durability and replaces
     * [conversation]: the screen can switch, rename and delete conversations, and the last one opened
     * is restored on launch. Null keeps the single-transcript seam for tests and previews.
     */
    private val conversations: ConversationLibrary? = null,
    /** Context window of the loaded model, for the prompt meter; config owns the real value. */
    private val contextTokens: Int = ChatBudget.DEFAULT_CONTEXT_TOKENS,
    /**
     * AC-2: the window the loaded engine enforces, when the host can report it. The meter and the
     * refusal message must use that number instead of the config default, which is why the provider
     * is consulted on every budget computation; the constructor value is the fallback for fake
     * engines and previews that never load a real model.
     */
    private val contextWindow: ContextWindowProvider = ContextWindowProvider { contextTokens },
    /** Wall clock for approximate output speed; injectable so tests are deterministic. */
    private val clock: () -> Long = System::currentTimeMillis,
    /**
     * Optional app-private attachment storage (M7). Null keeps the store text-only: [attachSharedText]
     * refuses instead of silently dropping the user's text, and the composer's attach sheet has
     * nothing to save into. Storage owns the bytes; this store keeps the durable metadata on the user
     * turns plus the unsent [pendingAttachments] queue.
     */
    private val attachments: AttachmentStore? = null,
    /**
     * M9: prepares attached image bytes for a vision model (decode, EXIF, downscale, re-encode). Null
     * keeps the store text-only; an image turn then fails with [EngineReasons.VISION_UNAVAILABLE]
     * instead of sending the question without its image.
     */
    private val imagePreparer: ImagePreparer? = null,
    /**
     * Optional document-RAG service (M8). Null keeps the store exactly as it was before M8: the
     * composer offers no document scope and every answer is generated from the transcript alone. When
     * present, the conversation can be grounded in a set of library documents; retrieval happens
     * before generation on a background dispatcher, and only cited chunks are kept on the answer.
     */
    private val rag: RagService? = null,
    /**
     * C3-O1: delete empty conversations a previous session left behind (a "+" tapped on a build that
     * created eagerly, or an interrupted first launch). The host sets this once at app launch
     * ([ChatPlugin.install]); it defaults to false so constructing a store in a test never deletes its
     * fixtures and the destructive pass always has an explicit caller.
     */
    private val pruneLeftovers: Boolean = false,
    /**
     * docs/58 W3: the host that can move the engine to another installed model. Null hides the
     * retry action (previews and tests keep exactly the old store), and the retry never pretends a
     * switch happened when no host is composed.
     */
    private val retryHost: RetryModelHost? = null,
    /**
     * 1.8 W1: imports made *for this chat* go through the host's media shelf, so a Temporary document
     * can die with the conversation and a Keep document stays in the Library. Null keeps the pre-1.8
     * path (import into the shared RAG library, no conversation owner) for tests and previews.
     */
    private val conversationMedia: ConversationMediaGateway? = null,
    /**
     * 1.8 personas: the curated records shipped in `content/prompt_presets.json`. Only records with a
     * persona seat (greeting/suggestions) become selectable; empty keeps the pre-1.8 composer exactly
     * as it was for tests and previews.
     */
    private val promptPresets: List<PromptPreset> = emptyList(),
    /** UI language, so a persona prompt/greeting resolves to the language the reader chose. */
    private val language: StateFlow<AppLanguage>? = null,
    /** 2.7.1: chats an earlier process left half saved; null hides the history notice. */
    private val recovery: ConversationRecovery? = null,
    /** 2.7.1: bytes this app can still write, null when unknown; null hides the low-space notice. */
    private val freeBytes: (() -> Long?)? = null,
    /** 2.7.1: tells the host's local diagnostics that a chat write failed; carries no content. */
    private val onSaveFailure: (Exception) -> Unit = {},
    /**
     * 2.7.1 (UI-2, D-2): the model the host currently has selected, or null when none is. The
     * "Get a model" button shows only when this is null, so a held model never looks deleted. Null
     * keeps tests and previews on the old "Unloaded means no model" behavior.
     */
    private val selectedModelFlow: StateFlow<InstalledModel?>? = null,
) {
    sealed interface Item {
        val id: Long

        /**
         * One question. [attachments] describes what the user attached to *this* turn; the content
         * itself stays in [AttachmentStore] and reaches the model through [AttachmentPrompt]. Default
         * empty keeps M3-M6 call sites and test fakes source-compatible.
         */
        data class User(
            override val id: Long,
            val text: String,
            val attachments: List<Attachment> = emptyList(),
        ) : Item

        data class Assistant(
            override val id: Long,
            val text: String,
            val streaming: Boolean,
            val sources: List<SourceRef>,
            val failed: Boolean,
            /** Stable code the UI maps to a localised message; null when the turn succeeded. */
            val failureReason: String? = null,
            /**
             * AC-2: the budget that refused this turn, snapshotted on the failure so the message can
             * print the enforced prompt budget and total context instead of a hardcoded number. Null
             * for failures that are not about the window, and for turns restored from disk.
             */
            val failedBudget: TokenBudget? = null,
            /**
             * M8 provenance: the numbered sources the model actually cited, snapshotted here so the
             * chips and the tap-through excerpt keep working after the document is deleted. Empty on
             * ungrounded answers and on failed turns.
             */
            val citations: List<Citation> = emptyList(),
            /**
             * P0-2: this turn is waiting for the model to finish loading. It is a state, not a
             * failure: the store keeps watching [InferenceEngine.status] and runs the same turn as
             * soon as the model becomes ready, so "loading" never reads as "no model".
             */
            val waitingForModel: Boolean = false,
            /**
             * P1-09: the user stopped this answer before the engine finished. The text is a partial
             * answer: it is shown as stopped, never persisted as a complete turn, and offers
             * continue/retry instead of the finished-answer actions.
             */
            val stopped: Boolean = false,
            /**
             * P1-11: the engine stopped at the model's token ceiling with no stop marker, so the
             * answer is cut off by the limit rather than finished. The text is kept as a real answer
             * and [continueStopped] resumes it; the reader is told instead of trusting an ending.
             */
            val truncated: Boolean = false,
            /** P1-10: the source number each citation was written as ([n]), aligned with [citations]. */
            val citationNumbers: List<Int> = emptyList(),
            /** P1-10: the model cited nothing; [citations] is the retrieved set, labelled as such. */
            val citationsRetrieved: Boolean = false,
            /** docs/58 W3: the model that answered, shown under the answer and kept in exports. */
            val modelName: String? = null,
            /** docs/58 W3: the answer this retry replaced, kept as data so both attempts survive. */
            val previousAttempt: PreviousAttempt? = null,
            /** docs/59 A-2: what the engine measured for this answer; null when it measured nothing. */
            val stats: AttemptStats? = null,
        ) : Item
    }

    /** P0-6: the legible-wait stages of one turn, derived from this store's own stream events. */
    enum class Stage {
        /** P0-2: the model is loading; the queued turn starts when it is ready. */
        LOADING_MODEL,

        /** Grounded retrieval is running before the model is asked anything. */
        RETRIEVING,

        /** The request has started but the first token has not arrived yet (prefill). */
        PREPARING,

        /** Tokens are arriving (generation). */
        WRITING,
    }

    val items = mutableStateListOf<Item>()

    private var streamingState by mutableStateOf(false)

    /**
     * True while a turn is streaming. The setter is the single place that reports it to the host's
     * 2.0 continuation seam, so no caller can change the state without telling the host.
     */
    var streaming: Boolean
        get() = streamingState
        private set(value) {
            if (streamingState == value) return
            streamingState = value
            continuation?.setActive(value)
        }

    /**
     * Attachments the user picked but has not sent. They belong to [conversationId]: the bytes are
     * already in app-private storage, so switching or deleting a conversation must remove them (see
     * [discardPending]) rather than leave files no transcript points at.
     */
    private val pending = mutableStateListOf<Attachment>()

    /** Read-only view of the unsent queue; Compose observers see additions and removals. */
    val pendingAttachments: List<Attachment> get() = pending

    /**
     * Document grounding (M8) lives in [ChatDocuments] since 2.9 step 11; these are the store's
     * unchanged public views of it. A scope change is persisted through [onDocumentScopeChanged].
     */
    private val docs = ChatDocuments(
        rag = rag,
        appScope = appScope,
        currentConversationId = { conversationId },
        media = conversationMedia,
        onScopeChanged = ::onDocumentScopeChanged,
        addToStoredScope = ::addToStoredScope,
    )

    /** The RAG library as last observed; empty when no [RagService] is composed. */
    val documents: List<RagDocument> get() = docs.documents

    /** Aggregate RAG readiness (embedding state plus library counts); null without a service. */
    val ragStatus: RagStatus? get() = docs.ragStatus

    /** True while a document import/embed/index pass is running; the picker shows it inline. */
    val importingDocument: Boolean get() = docs.importingDocument

    /** Stable rejection code of the last failed import (see [RagImportRejection]); cleared on retry. */
    val documentImportRejection: String? get() = docs.documentImportRejection

    /** Documents that ground the conversation on screen, in pick order. */
    val documentScope: List<String> get() = docs.scope

    /** Whether document grounding can run now (an embedding model is installed and ready). */
    val documentsAvailable: Boolean get() = docs.documentsAvailable

    /** Localised-in-UI availability of the document scope picker. */
    val ragEnabled: Boolean get() = docs.ragEnabled

    /**
     * What the loaded engine can actually consume, derived from [InferenceEngine.capabilities] on
     * every read so an engine swap needs no store rebuild. The attach sheet renders its rows from
     * this gate, so a text-only engine never offers a kind it would silently ignore (M7 exit gate).
     */
    val attachmentGate: AttachmentGate
        get() = AttachmentGate(
            // A text-only engine still cannot read a document *inline*; grounding is handled by the
            // RAG pipeline, which is why a ready embedding backend is enough to enable the row.
            engine.capabilities.copy(documents = engine.capabilities.documents || documentsAvailable),
        )

    /** Exposed for the engine chip/notice; never mutated by the store. */
    val engineStatus: StateFlow<EngineStatus> get() = engine.status

    /** Id/title of the conversation on screen; null when the single-transcript seam is used. */
    var conversationId by mutableStateOf<String?>(null)
        private set
    var conversationTitle by mutableStateOf<String?>(null)
        private set

    /**
     * C3-O1: the unsent question of each conversation, keyed by conversation id. The store outlives
     * the screen, so switching conversations or a configuration change never loses a half-written
     * question. Drafts are memory-only: they are not written to the transcript (a draft is not a
     * turn), and [deleteConversation] drops one with its conversation exactly like the transcript.
     */
    private val drafts = mutableMapOf<String, String>()

    /** The composer text of the conversation on screen; [updateDraft] is the only writer. */
    var draft by mutableStateOf("")
        private set

    /**
     * How full the model's context window the current prompt is. Estimated (see [TokenEstimate]) and
     * labelled as such: the point is to warn before the engine silently drops the oldest turns.
     */
    var tokenBudget by mutableStateOf(
        ChatBudget.compute(emptyList(), null, effectiveContextTokens(), DEFAULT_ANSWER_RESERVE),
    )
        private set

    /** Approximate output speed of the last completed answer; null until one finishes. */
    val lastSpeed: Float? get() = clockState.lastSpeed

    /** Estimated tokens in the last completed answer; null until one finishes. */
    val lastCompletionTokens: Int? get() = clockState.lastCompletionTokens

    /**
     * 2.9 step 11: the saving half lives in [ChatPersistence] (one queue, save status, leave flow).
     * [saver] is this store's name for that one [ConversationSaver] for create/rename/import/delete;
     * the public members below are the same ones the screen and the tests have always used.
     */
    private val persistence = ChatPersistence(
        library = conversations,
        single = conversation,
        scope = appScope,
        conversationId = { conversationId },
        snapshot = ::snapshot,
        singleTurns = ::persistedTurns,
        onSnapshot = { chat ->
            current = chat
            // C3-O1: a saved turn or a document scope is what makes a hidden draft a real conversation.
            if (chat.turns.isNotEmpty() || chat.documentIds.isNotEmpty()) materialise(chat.id)
        },
        onStoreScope = ::onStoreScope,
        onSaved = ::checkSpace,
        onSaveFailure = onSaveFailure,
        isStreaming = { streaming },
        stopStreaming = ::stop,
        repersist = ::persist,
    )

    private val saver get() = persistence.saver

    /**
     * P0-5: why the chat on screen is not on disk, or null when it is (or is still being written for
     * the first time). Only a thrown write error counts: the library's `false` answer means the id is
     * unknown (the draft was already replaced and deleted), which loses no transcript.
     */
    val saveProblem: SaveProblem? get() = persistence.saveProblem
    val saveFailure: Boolean get() = persistence.saveFailure

    /** A write of the chat on screen is under way; the notice's retry is disabled meanwhile. */
    val saving: Boolean get() = persistence.saving

    /**
     * 2.7.1 (UI-3): true when the chat on disk ends with the user's question and no write of this
     * chat is failing. Only then may the recovery notice say "Your question is saved.": the same
     * session may have failed to save, so the sentence is about the file, not about intent.
     */
    val questionOnDisk: Boolean get() = persistence.questionOnDisk

    /** 2.7.1 (UI-2, D-2): the host's selected model, or null when none is selected. */
    var selectedModel by mutableStateOf(selectedModelFlow?.value)
        private set

    /** UI-1: leaving would lose messages that could not be saved; the screen asks before it happens. */
    val leaveBlocked: Boolean get() = persistence.leaveBlocked

    /** UI-5: bytes left when storage is nearly full, null when there is room or the user said later. */
    var lowSpaceBytes by mutableStateOf<Long?>(null)
        private set
    private var lowSpaceDismissed = false

    /** UI-6: what an earlier process left half saved. */
    var unfinishedChats by mutableStateOf(UnfinishedChats())
        private set

    /** UI-6: a restore or delete of those files is running. */
    var recovering by mutableStateOf(false)
        private set

    /**
     * 2.9 step 11: the streaming clock and live statistics live in [ChatTurnClock]: wait stage,
     * elapsed, first token, live speed and ETA. The public views keep the exact names the wait line
     * and the tests use.
     */
    private val clockState = ChatTurnClock(clock)

    /** P0-6: what the current turn is doing, for the wait line; null when nothing is in flight. */
    val stage: Stage? get() = clockState.stage

    /** Wall clock when [stage] began, so the wait line can count seconds instead of guessing. */
    val stageSince: Long get() = clockState.stageSince

    /** Wall clock when the whole turn began (queueing included); 0 when idle. */
    val turnStartedAt: Long get() = clockState.turnStartedAt

    /** Wall clock when the first token arrived; null before it. */
    val firstTokenAt: Long? get() = clockState.firstTokenAt

    /** Tokens decoded so far in the current answer, for the live speed while it streams. */
    val liveTokens: Int get() = clockState.liveTokens

    /** P0-6: the engine's measured prefill time of the last answer, for a realistic wait estimate. */
    val lastPrefillMs: Double get() = clockState.lastPrefillMs

    /** P1-08: the answer a regenerate replaced, kept in memory until a replacement settles. */
    private var regenerateUndo: RegenerateUndo? = null

    /** P1-08: whether the replaced answer can be put back in place of the current one. */
    var canUndoRegenerate by mutableStateOf(false)
        private set

    /** P1-12: the restored conversation ends with a question whose answer never finished. */
    var interruptedTurn by mutableStateOf(false)
        private set

    /**
     * 2.9 (UI-7): what a model process loss left on screen; null when there is nothing to recover.
     * [partialSaved] is true when the model had written text before its process stopped (saved as a
     * stopped partial), false when it stopped before it began answering.
     */
    data class ProcessLost(val partialSaved: Boolean, val recovering: Boolean = false)

    /** UI-7: the process-lost notice state; non-null shows the notice above the transcript. */
    var processLost by mutableStateOf<ProcessLost?>(null)
        private set

    /** docs/58 W3: the visible state of a retry on another model. */
    sealed interface RetryState {
        data object Idle : RetryState
        data class Switching(val displayName: String) : RetryState
        data object Running : RetryState
        data class Failed(val reason: String) : RetryState
        data class Done(val displayName: String) : RetryState
    }

    /** docs/58 W3: the retry state the screen reads; [RetryState.Idle] when nothing was tried. */
    var retryState by mutableStateOf<RetryState>(RetryState.Idle)
        private set

    /** The prior attempt the next assistant placeholder must carry, consumed once. */
    private var pendingPreviousAttempt: PreviousAttempt? = null

    /**
     * Persisted shape of the conversation on screen, so every library save is a copy, not a guess.
     * Compose state because the 1.8 persona seat is derived from it: applying/clearing a seat must
     * recompose the header chip and the empty state, not only change what the next request sends.
     */
    private var current by mutableStateOf<Conversation?>(null)

    /**
     * C3-O1: conversations created by "+" that still carry nothing at all. They are never offered in
     * the library list and are deleted when the user moves on, so tapping "+" cannot leave an empty
     * row behind. Real content (a sent turn, a document scope, a prompt override or an explicit
     * title) materialises the conversation; the list and search read through the same filter.
     */
    private val draftIds = mutableSetOf<String>()

    private var job: Job? = null
    private var nextId = 0L

    init {
        // 2.0 B1: the notification's Stop action and the five-minute hard stop end up here; it is the
        // same path as the on-screen Stop button, so a partial answer is marked stopped, never lost.
        continuation?.bindStop { stop() }
        if (conversations != null) {
            restoreOrCreateConversation()
        } else {
            conversation?.load()?.forEach(::restore)
            // P1-12: the single-transcript seam has the same interrupted-turn risk as the library.
            detectInterruptedTurn()
        }
        docs.observe()
        selectedModelFlow?.let { flow ->
            appScope?.launch { flow.collect { selectedModel = it } }
        }
        observeEngineContext()
        refreshBudget()
        checkSpace()
        if (recovery != null) onStoreScope { unfinishedChats = offMain { recovery.unfinished() } }
    }

    private fun onStoreScope(block: suspend () -> Unit) {
        val scope = appScope ?: CoroutineScope(Dispatchers.Unconfined)
        scope.launch(start = CoroutineStart.UNDISPATCHED) { block() }
    }

    /** Files are read and written off the main thread; without an app scope everything is inline. */
    private suspend fun <T> offMain(block: () -> T): T =
        if (appScope == null) block() else withContext(Dispatchers.IO) { block() }

    /** Work the user asked for: closing the screen that started it must not leave it half done. */
    private suspend fun <T> toTheEnd(block: () -> T): T = withContext(NonCancellable) { offMain(block) }

    /** UI-5: warns under 200 MB and clears above 300 MB, so the line does not flicker at the edge. */
    private fun checkSpace() {
        val probe = freeBytes ?: return
        onStoreScope {
            val free = offMain(probe)
            lowSpaceBytes = when {
                free == null || lowSpaceDismissed -> null
                free < LOW_SPACE_BYTES -> free
                lowSpaceBytes != null && free < ENOUGH_SPACE_BYTES -> free
                else -> null
            }
        }
    }

    /** UI-5: «لاحقًا» hides the line until the app starts again. */
    fun dismissLowSpace() {
        lowSpaceDismissed = true
        lowSpaceBytes = null
    }

    /** UI-6: brings the half-saved chats back; false when a full disk left some of them waiting. */
    suspend fun restoreUnfinished(copyTitle: (String) -> String): Boolean {
        val source = recovery ?: return true
        if (recovering) return false
        recovering = true
        try {
            val open = conversationId
            unfinishedChats = toTheEnd { source.restoreUnfinished(open, copyTitle) }
        } finally {
            recovering = false
        }
        return unfinishedChats.recoverable == 0
    }

    suspend fun discardUnfinished() {
        val source = recovery ?: return
        if (recovering) return
        recovering = true
        try {
            unfinishedChats = toTheEnd { source.discardUnfinished(); source.unfinished() }
        } finally {
            recovering = false
        }
    }

    /** UI-6: hides the notice. Unreadable files are kept; readable ones are asked about next start. */
    suspend fun dismissUnfinished() {
        val source = recovery ?: return
        if (unfinishedChats.unreadable > 0) toTheEnd { source.keepUnreadable() }
        unfinishedChats = UnfinishedChats()
    }

    private fun restore(turn: ChatTurn) {
        // A turn with an attachment but no text is still a question the user asked; only a turn with
        // neither is an empty artifact of an older save.
        if (turn.text.isBlank() && turn.attachments.isEmpty()) return
        items += when (turn.role) {
            Role.USER -> Item.User(nextId++, turn.text, turn.attachments)
            Role.ASSISTANT -> Item.Assistant(
                id = nextId++,
                text = turn.text,
                streaming = false,
                sources = emptyList(),
                failed = false,
                citations = turn.citations,
                // B2/B3: a persisted partial, truncation notice and citation numbering come back
                // exactly as they were shown before the app closed.
                // 2.10.1: statistics are recorded only when an answer finishes by itself, so with them
                // the mark is the one earlier versions put on finished answers by mistake.
                stopped = turn.stopped && turn.stats == null,
                truncated = turn.truncated,
                citationsRetrieved = turn.citationsRetrieved,
                citationNumbers = turn.citationNumbers,
                modelName = turn.modelName,
                previousAttempt = turn.previousAttempt,
                stats = turn.stats,
            )
        }
    }

    val suggestions get() = library.suggestions()

    /**
     * Stores explicitly pasted/shared text as an attachment on the active conversation and queues it
     * for the next send. False (and nothing stored) when the text is blank, over the shared-text cap,
     * when no conversation is active, or when no [AttachmentStore] is composed: the composer's dialog
     * shows a localised reason instead of pretending the paste worked.
     */
    fun attachSharedText(text: String, displayName: String): Boolean {
        val store = attachments ?: return false
        val conversation = conversationId ?: return false
        if (AttachmentPolicy.validateSharedText(text) !is AttachmentValidation.Accepted) return false
        val name = displayName.trim().ifEmpty { firstLineOf(text) }
        return when (val result = store.saveSharedText(conversation, text, name)) {
            is AttachmentImport.Stored -> {
                pending += result.attachment
                true
            }
            is AttachmentImport.Rejected -> false
        }
    }

    /**
     * M9: stores a picked or captured image and queues it for the next send. False when no store or
     * conversation is composed, the gate says the model cannot see images, or the file is not an
     * accepted image; the composer maps that to a localised reason.
     */
    fun attachImage(source: AttachmentSource): Boolean {
        val store = attachments ?: return false
        val conversation = conversationId ?: return false
        if (!attachmentGate.isEnabled(AttachmentKind.IMAGE)) return false
        return when (val result = store.import(conversation, source)) {
            is AttachmentImport.Stored -> {
                if (result.attachment.kind != AttachmentKind.IMAGE) {
                    // A picker can hand back anything; never queue a document as if it were an image.
                    store.delete(conversation, result.attachment.id)
                    false
                } else {
                    pending += result.attachment
                    true
                }
            }
            is AttachmentImport.Rejected -> false
        }
    }

    /**
     * Drops one queued attachment (the chip's remove button) and deletes its file from the active
     * conversation. Removing an unsent attachment must not leave an orphan behind for a later
     * conversation switch to trip over, so the store owns both halves of the removal. Unknown ids are
     * ignored: a stale chip must not delete a file it no longer owns.
     */
    fun removePendingAttachment(id: String) {
        val index = pending.indexOfFirst { it.id == id }
        if (index < 0) return
        pending.removeAt(index)
        val conversation = conversationId ?: return
        attachments?.delete(conversation, id)
    }

    /**
     * Chip label fallback when the caller supplies no name. The first line is user data, not UI copy,
     * so it needs no localisation resource; it is bounded like a file name.
     */
    private fun firstLineOf(text: String): String =
        text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }.orEmpty().take(60)

    // ---- document grounding (M8): state and actions live in ChatDocuments (2.9 step 11) -------

    /** Persists a scope change on the conversation on screen; the transcript is written by the same path. */
    private fun onDocumentScopeChanged(ids: List<String>) {
        current = current?.copy(documentIds = ids)
        if (conversations != null) persist()
    }

    /** 2.10.1: a document whose import ended after the reader moved to another chat joins its own chat. */
    private suspend fun addToStoredScope(conversationId: String, documentId: String) {
        amendStored(conversationId) { stored ->
            if (documentId in stored.documentIds) null else stored.copy(documentIds = stored.documentIds + documentId)
        }
        // The reader may have come back while the write ran; the chat on screen must know it too.
        if (conversationId == this.conversationId) docs.add(documentId)
    }

    /**
     * 2.10.1: changes a chat that is not on screen, for work that outlived the reader's visit to it.
     * [change] returns null when there is nothing to write. A deleted chat stays deleted.
     */
    private suspend fun amendStored(id: String, change: (Conversation) -> Conversation?) =
        withContext(NonCancellable) {
            val library = conversations ?: return@withContext
            saver.idle(id)
            val stored = offMain { library.find(id) } ?: return@withContext
            if (id == conversationId) return@withContext
            change(stored)?.let { saver.saveNow(it) }
        }

    /** Re-reads library state for callers outside the observed flow (tests, one-shot refreshes). */
    fun refreshRagState() = docs.refresh()

    /** Adds a document to the conversation's grounding scope. */
    fun addDocumentToScope(documentId: String) = docs.add(documentId)

    /** Adds every READY document; the cross-document ask in one tap. */
    fun selectAllReadyDocuments() = docs.selectAllReady()

    /** Removes one document from the scope; the transcript keeps its old citations untouched. */
    fun removeDocumentFromScope(documentId: String) = docs.remove(documentId)

    /** Drops the whole scope, returning the conversation to ungrounded answers. */
    fun clearDocumentScope() = docs.clear()

    /**
     * Imports a document and, on success, adds it to this conversation's scope.
     * Returns false when no import service is composed or an import is already running; the outcome
     * arrives through [documents] (success) or [documentImportRejection] (a stable code).
     */
    fun importDocument(
        source: ExtractionSource,
        callerScope: CoroutineScope,
        temporary: Boolean = false,
    ): Boolean = docs.importDocument(source, callerScope, temporary)

    /** Dismisses the last import rejection; the picker keeps the user in place to try again. */
    fun dismissDocumentImportError() = docs.dismissError()

    /** Records a failure that happened before the import started (e.g. an unreadable picker result). */
    fun reportDocumentImportError(reason: String) = docs.reportError(reason)

    /**
     * Sends one question. A blank prompt is allowed while attachments are queued: the attachment text
     * *is* the question then. Both empty, or a running stream, is a no-op, never an empty turn on
     * screen. The queue is snapshotted and cleared before generation, so a second send cannot inherit
     * the same attachment and a failed turn still keeps exactly what was sent.
     */
    fun send(rawPrompt: String, callerScope: CoroutineScope) {
        val prompt = rawPrompt.trim()
        if (streaming) return
        // P1-08/P1-12: a new question ends both the undo window and any interrupted-turn offer.
        clearRegenerateUndo()
        interruptedTurn = false
        val snapshot = pending.toList()
        if (prompt.isEmpty() && snapshot.isEmpty()) return
        val history = history()
        val question = Item.User(nextId++, prompt, snapshot)
        items += question
        pending.clear()
        // C3-O1: sending spends the draft it was typed as. A suggestion card sends with the composer
        // untouched, so unrelated half-written text must survive that send.
        if (draft.trim() == prompt) {
            draft = ""
            conversationId?.let { drafts.remove(it) }
        }
        // Persist the question before generation starts: a process kill mid-answer must not lose it.
        persist()
        dispatch(question, history, callerScope)
    }

    /** Grounding needs a question of its own and an explicit document scope; otherwise plain chat. */
    private fun grounded(question: String, attachments: List<Attachment>): Boolean =
        docs.hasScope && question.isNotBlank()

    /**
     * P0-2: one place that decides what "the model is not ready" means, instead of conflating every
     * non-ready state into "no model". Unloaded and load-failed are errors with their own reason;
     * *loading* is a state: the turn waits for the model and no retry is offered while it waits.
     */
    private fun dispatch(user: Item.User, history: List<ChatTurn>, callerScope: CoroutineScope) {
        // UI-7: a new turn starts a fresh recovery state; the failure paths below set it again if
        // the model process is still gone.
        processLost = null
        when (val status = engine.status.value) {
            is EngineStatus.Ready -> respond(user, history, callerScope)
            is EngineStatus.Loading -> awaitModel(user, history, callerScope)
            is EngineStatus.Unloaded -> items += failedTurn(NO_MODEL)
            is EngineStatus.Failed -> {
                if (status.reason == PROCESS_LOST) {
                    items += failedTurn(PROCESS_LOST)
                    processLost = ProcessLost(partialSaved = false)
                } else {
                    items += failedTurn(LOAD_FAILED)
                }
            }
            // UI-2: a held model will not answer by itself; the turn fails with its own named reason
            // instead of waiting for a load that only the user's choice (Try it again) can start.
            is EngineStatus.OnHold -> items += failedTurn(MODEL_ON_HOLD)
        }
    }

    /** Starts one answer for [user]: budget pre-flight, vision gate, grounding fork, generation. */
    private fun respond(user: Item.User, history: List<ChatTurn>, callerScope: CoroutineScope) {
        val images = user.attachments.filter { it.kind == AttachmentKind.IMAGE }
        // P0-3: refuse the turn before it becomes a blank answer. The engine would otherwise drop the
        // prompt (or all history) and return nothing; a typed, actionable failure is better.
        val budget = budgetForPrompt()
        if (!promptFits(AttachmentPrompt.compose(user.text, user.attachments), budget)) {
            items += failedTurn(PROMPT_TOO_LONG, budget)
            persist()
            return
        }
        // An image the loaded model cannot see must fail the turn, never be dropped silently.
        if (images.isNotEmpty() && !attachmentGate.isEnabled(AttachmentKind.IMAGE)) {
            items += failedTurn(EngineReasons.VISION_UNAVAILABLE)
            return
        }
        // M9: an image turn answers about the image itself, so document grounding only applies to
        // text-only turns; mixing retrieved text into a "what is in this picture" request confuses
        // small VLMs more than it helps (multi-modal RAG is v1.1).
        if (grounded(user.text, user.attachments) && images.isEmpty()) {
            generateGrounded(
                question = user.text,
                attachments = user.attachments,
                history = history,
                callerScope = appScope ?: callerScope,
            )
        } else {
            generate(
                prompt = AttachmentPrompt.compose(user.text, user.attachments),
                history = history,
                scope = appScope ?: callerScope,
                imageAttachments = images,
            )
        }
    }

    /**
     * P0-3 pre-flight: the engine drops the oldest turns it cannot fit, so only the irreducible part
     * is checked here — the question with its attachment block plus the system prompt. If even that
     * leaves no room for an answer, the turn fails with a typed, actionable reason.
     */
    private fun promptFits(prompt: String, budget: TokenBudget = budgetForPrompt()): Boolean {
        val options = requestOptions()
        val systemTokens = options.systemPrompt?.takeIf { it.isNotBlank() }
            ?.let { TokenEstimate.tokens(it) + TokenEstimate.MESSAGE_OVERHEAD } ?: 0
        val estimated = TokenEstimate.tokens(prompt) + TokenEstimate.MESSAGE_OVERHEAD + systemTokens
        // A window that leaves no room for any prompt is a refusal, not a pass: without that, an
        // over-long question would go to the engine and come back as a blank answer again.
        return budget.promptBudget > 0 && estimated <= budget.promptBudget
    }

    /** The budget the next pre-flight would enforce: only the irreducible question and prompt. */
    private fun budgetForPrompt(): TokenBudget {
        val options = requestOptions()
        return ChatBudget.compute(
            turns = emptyList(),
            systemPrompt = options.systemPrompt,
            contextTokens = effectiveContextTokens(),
            maxAnswerTokens = options.params.maxTokens,
        )
    }

    /**
     * AC-2: the window the loaded engine enforces today, else the configured window. A per-model
     * context choice on the model page changes the loaded window without changing app.json, so the
     * meter and any refusal must follow the engine, not the config constant.
     */
    private fun effectiveContextTokens(): Int =
        engine.loadedContextTokens ?: contextWindow.contextTokens()

    /** Recomputes the meter when a model loads/unloads: the enforced window changes under the UI. */
    private fun observeEngineContext() {
        val scope = appScope ?: return
        scope.launch { engine.status.collect { refreshBudget() } }
    }

    /**
     * P0-2: the model is loading. The queued turn is marked as waiting (not failed) and starts as
     * soon as the engine settles; a load failure turns it into a typed error with a reason instead of
     * claiming the user never chose a model.
     */
    private fun awaitModel(user: Item.User, history: List<ChatTurn>, callerScope: CoroutineScope) {
        val assistantId = nextId++
        items += Item.Assistant(
            id = assistantId,
            text = "",
            streaming = false,
            sources = emptyList(),
            failed = false,
            waitingForModel = true,
            previousAttempt = consumePendingPreviousAttempt(),
        )
        streaming = true
        clockState.turnBeganAtModelReady()
        beginStage(Stage.LOADING_MODEL)
        val waitingScope = appScope ?: callerScope
        job = waitingScope.launch {
            try {
                val settled = engine.status.first { it !is EngineStatus.Loading }
                items.removeAll { it.id == assistantId }
                endStage()
                streaming = false
                when (settled) {
                    is EngineStatus.Ready -> respond(user, history, waitingScope)
                    is EngineStatus.Failed -> {
                        if (settled.reason == PROCESS_LOST) {
                            items += failedTurn(PROCESS_LOST)
                            processLost = ProcessLost(partialSaved = false)
                        } else {
                            items += failedTurn(LOAD_FAILED)
                        }
                        persist()
                    }
                    is EngineStatus.OnHold -> {
                        items += failedTurn(MODEL_ON_HOLD)
                        persist()
                    }
                    else -> {
                        items += failedTurn(NO_MODEL)
                        persist()
                    }
                }
            } catch (cancelled: CancellationException) {
                items.removeAll { it.id == assistantId }
                endStage()
                resetTurnTiming()
                streaming = false
                persist()
                throw cancelled
            }
        }
    }

    /**
     * 2.7.1 (UI-2): "Try it again" for a held model. The load is the user's explicit choice and goes
     * through the guarded engine; success clears the hold, failure brings the notice back.
     */
    fun retryHeldModel(callerScope: CoroutineScope) {
        val host = retryHost ?: return
        (appScope ?: callerScope).launch { runCatching { host.loadSelected() } }
    }

    /**
     * 2.7.1 (UI-3): "Ask again" after the app closed while answering. The question already sits in
     * the transcript when it reached disk; once the model is ready [retry] reuses that turn, so the
     * question is never duplicated on screen.
     *
     * The notice belongs to the model, not to one chat, so it can be tapped where nothing is waiting
     * for an answer: then the model is only loaded, and a finished answer is never replaced.
     */
    fun retryHeldAnswer(callerScope: CoroutineScope) {
        val unanswered = when (val last = items.lastOrNull()) {
            is Item.User -> true
            is Item.Assistant -> last.failed
            null -> false
        }
        loadHeldModel(callerScope, thenRetry = unanswered)
    }

    /** Loads the held model by the user's choice, then asks the chat's last question again if [thenRetry]. */
    private fun loadHeldModel(callerScope: CoroutineScope, thenRetry: Boolean) {
        if (streaming) return
        val host = retryHost ?: return
        val scope = appScope ?: callerScope
        val askedFrom = place()
        scope.launch {
            val loaded = runCatching { host.loadSelected() }.getOrDefault(false)
            if (!loaded || engine.status.value !is EngineStatus.Ready) return@launch
            if (!thenRetry || !isStillAt(askedFrom)) return@launch
            interruptedTurn = false
            retry(scope)
        }
    }

    /** 2.10.1: the chat and its last turn when a slow model load began. */
    private class Place(val conversationId: String?, val last: Item?)

    private fun place() = Place(conversationId, items.lastOrNull())

    /**
     * 2.10.1: false when, while the model loaded, the reader opened another chat, sent something else
     * or started an answer. Work that waited for the load must then not touch the screen: it would
     * land in the wrong chat or run beside another answer.
     */
    private fun isStillAt(place: Place): Boolean =
        !streaming && conversationId == place.conversationId && items.lastOrNull() === place.last

    /**
     * 2.9 (UI-7): «متابعة» after the model process stopped. Reloads the selected model, then resumes
     * the saved partial answer (or, when the model stopped before writing anything, asks the same
     * question again). The notice stays with its actions disabled while the reload runs; a failed
     * reload brings the actions back.
     */
    fun continueAfterProcessLoss(callerScope: CoroutineScope) =
        recoverProcessLost(callerScope, resumePartial = true)

    /** 2.9 (UI-7): «أعد السؤال» after the model process stopped: reloads the model, then re-asks. */
    fun askAgainAfterProcessLoss(callerScope: CoroutineScope) =
        recoverProcessLost(callerScope, resumePartial = false)

    private fun recoverProcessLost(callerScope: CoroutineScope, resumePartial: Boolean) {
        if (streaming) return
        val lost = processLost ?: return
        if (lost.recovering) return
        val host = retryHost ?: return
        val assistant = items.lastOrNull() as? Item.Assistant ?: return
        if (!assistant.failed || assistant.failureReason != PROCESS_LOST ||
            assistant.waitingForModel || assistant.streaming
        ) {
            return
        }
        val partial = if (resumePartial && assistant.text.isNotBlank()) assistant.text else null
        val scope = appScope ?: callerScope
        processLost = lost.copy(recovering = true)
        val askedFrom = place()
        scope.launch {
            val loaded = runCatching { host.loadSelected() }.getOrDefault(false)
            // The partial text is saved with its own chat, where it can still be continued.
            if (!isStillAt(askedFrom)) return@launch
            if (!loaded || engine.status.value !is EngineStatus.Ready) {
                processLost = lost.copy(recovering = false)
                return@launch
            }
            processLost = null
            if (partial != null) {
                // The saved partial is the assistant's own last turn, exactly as P1-09 continue.
                val history = (history(includeStopped = true) +
                    ChatTurn(role = Role.ASSISTANT, text = partial, stopped = true))
                    .takeLast(ConversationStore.MAX_TURNS)
                if ((items.lastOrNull() as? Item.Assistant)?.id == assistant.id) items.remove(assistant)
                generate(
                    prompt = CONTINUATION_PROMPT,
                    history = history,
                    scope = scope,
                    seedText = partial,
                )
            } else {
                retry(scope)
            }
        }
    }

    fun retry(callerScope: CoroutineScope) {
        if (streaming) return
        // 2.10.1: with the model on hold, Retry is the user's choice to load it again, not a dead end.
        if (engine.status.value is EngineStatus.OnHold) {
            loadHeldModel(callerScope, thenRetry = true)
            return
        }
        // AC-4/M3: retry is legal only when a model is Ready. From Unloaded or a failed load it
        // re-sends the question into the same missing model and produces the same failure, which is
        // the dead end the no-model surface must not offer.
        if (engine.status.value !is EngineStatus.Ready) return
        val lastUser = items.lastOrNull { it is Item.User } as? Item.User ?: return
        val lastAssistant = items.lastOrNull() as? Item.Assistant
        // AC-2: a prompt that did not fit cannot be fixed by sending the identical prompt again.
        // The surface offers a new chat or the trim action instead of a looping retry.
        if (lastAssistant?.failureReason == PROMPT_TOO_LONG) return
        // history() never contains a failed or stopped answer, so only the question is dropped here.
        val history = history().dropLast(1)
        if (lastAssistant != null) {
            items.remove(lastAssistant)
            // The failed/stopped answer was never saved; writing now also drops it from disk.
            persist()
        }
        dispatch(lastUser, history, callerScope)
    }

    /**
     * Asks for a different answer to the last question, replacing the answer already on screen.
     * No-op while streaming and when the last turn is not a finished answer: [retry] owns failed
     * turns, so this action never silently repeats one.
     */
    fun regenerate(callerScope: CoroutineScope) {
        if (streaming) return
        val lastUser = items.lastOrNull { it is Item.User } as? Item.User ?: return
        val lastAssistant = items.lastOrNull() as? Item.Assistant ?: return
        // A stopped partial is resumed by continueStopped; a failed turn by retry.
        if (lastAssistant.streaming || lastAssistant.failed || lastAssistant.stopped ||
            lastAssistant.text.isBlank()
        ) {
            return
        }
        // history() contains the answer being replaced; the question travels as the prompt, exactly
        // as it did on the first send, so both last entries are dropped and nothing is asked twice.
        val history = history().dropLast(2)
        // P1-08: keep the answer being replaced until a replacement actually exists; if the new
        // stream fails or is stopped, undoRegenerate() puts it back exactly where it was.
        regenerateUndo = RegenerateUndo(lastAssistant, items.indexOf(lastAssistant))
        canUndoRegenerate = true
        items.remove(lastAssistant)
        // A rejected answer must not survive a process kill mid-stream: drop it from disk now.
        persist()
        dispatch(lastUser, history, callerScope)
    }

    /** docs/58 W3: the rows the retry picker offers; empty hides the action. */
    fun retryCandidates(): List<RetryCandidate> {
        val host = retryHost ?: return emptyList()
        return RetryCoordinator.selectable(
            host.candidates(),
            currentModelId = host.currentModelId(),
            // The engine's own display name is the backend ("llama.cpp"), not the file: the loaded
            // model is what its Ready status labels.
            loadedDisplayName = (engine.status.value as? EngineStatus.Ready)?.label,
        )
    }

    /** docs/58 W3: true when the last finished answer may be re-asked on another model. */
    fun retryCanOffer(): Boolean {
        val last = items.lastOrNull() as? Item.Assistant ?: return false
        val finished = !last.streaming && !last.failed && !last.stopped && !last.waitingForModel &&
            last.text.isNotBlank()
        return finished && retryCandidates().isNotEmpty()
    }

    /**
     * docs/58 W3: re-asks the last question on modelId without destroying the old answer.
     *
     * The old answer is kept as data on the new turn (Item.Assistant.previousAttempt); only the
     * loaded model changes while the attempt runs, and it is switched back afterwards. Any failure
     * - switch, load, generation - puts the old answer back where it was and reports a typed
     * reason, so a failed retry never leaves the reader with less than they had.
     */
    fun retryWithAnotherModel(callerScope: CoroutineScope, modelId: String) {
        if (streaming) return
        val host = retryHost ?: return
        val lastUser = items.lastOrNull { it is Item.User } as? Item.User ?: return
        val lastAssistant = items.lastOrNull() as? Item.Assistant ?: return
        if (lastAssistant.streaming || lastAssistant.failed || lastAssistant.stopped ||
            lastAssistant.waitingForModel || lastAssistant.text.isBlank()
        ) {
            return
        }
        val candidate = retryCandidates().firstOrNull { it.modelId == modelId }
        if (candidate == null) {
            retryState = RetryState.Failed(RETRY_NOT_ALLOWED)
            return
        }
        // The model that wrote the old answer is the loaded model's own label; engine.displayName
        // is the backend's name and would mislabel the attempt as "llama.cpp".
        val loadedLabel = (engine.status.value as? EngineStatus.Ready)?.label
            ?.takeIf { name -> name.isNotBlank() }
        val previous = RetryCoordinator.previousAttempt(
            answerText = lastAssistant.text,
            modelName = lastAssistant.modelName ?: loadedLabel ?: engine.displayName,
            stopped = lastAssistant.stopped,
            truncated = lastAssistant.truncated,
            stats = lastAssistant.stats,
        )
        val previousItem = lastAssistant
        val previousIndex = items.indexOf(lastAssistant)
        val originalModelId = host.currentModelId()
        val scope = appScope ?: callerScope
        retryState = RetryState.Switching(candidate.displayName)
        val askedFrom = place()
        scope.launch {
            val switched = runCatching { host.switchTo(candidate.modelId) }.getOrDefault(false)
            if (!isStillAt(askedFrom)) {
                // The old answer was not touched yet; only the model goes back.
                retryState = RetryState.Idle
                restoreModel(host, originalModelId)
                return@launch
            }
            if (!switched || engine.status.value !is EngineStatus.Ready) {
                retryState = RetryState.Failed(RETRY_SWITCH_FAILED)
                restoreModel(host, originalModelId)
                return@launch
            }
            retryState = RetryState.Running
            pendingPreviousAttempt = previous
            items.remove(previousItem)
            persist()
            // history() now ends with the question, which travels as the prompt like retry().
            val history = history().dropLast(1)
            dispatch(lastUser, history, callerScope)
            job?.join()
            if (items.none { it === lastUser }) {
                // The reader left while the attempt ran: the old answer goes back to its own chat.
                pendingPreviousAttempt = null
                retryState = RetryState.Idle
                askedFrom.conversationId?.let { putBackAnswer(it, previousItem) }
                restoreModel(host, originalModelId)
                return@launch
            }
            val settled = items.lastOrNull() as? Item.Assistant
            if (settled == null || settled.failed || settled.stopped || settled.text.isBlank()) {
                if (settled != null) items.remove(settled)
                val at = previousIndex.coerceIn(0, items.size)
                items.add(at, previousItem)
                pendingPreviousAttempt = null
                persist()
                retryState = RetryState.Failed(RETRY_FAILED)
                restoreModel(host, originalModelId)
                return@launch
            }
            retryState = RetryState.Done(candidate.displayName)
            restoreModel(host, originalModelId)
        }
    }

    /** 2.10.1: restores an answer to a chat that is no longer on screen, when it was left without one. */
    private suspend fun putBackAnswer(id: String, answer: Item.Assistant) {
        val turn = turnOf(answer) ?: return
        amendStored(id) { stored ->
            if (stored.turns.lastOrNull()?.role == Role.USER) stored.copy(turns = stored.turns + turn) else null
        }
        if (id == conversationId && items.lastOrNull() is Item.User && !streaming) {
            restore(turn)
            interruptedTurn = false
            persist()
        }
    }

    /** docs/58 W3: puts the originally loaded model back; a failure is reported, not hidden. */
    private suspend fun restoreModel(host: RetryModelHost, modelId: String?) {
        val target = modelId ?: return
        if (host.currentModelId() == target) return
        runCatching { host.switchBack(target) }
    }

    /**
     * P1-09: resumes a stopped partial answer. The partial text becomes the model's own last turn and
     * the continuation streams into the same bubble, so the reader ends with one coherent answer
     * instead of two.
     */
    fun continueStopped(callerScope: CoroutineScope) {
        if (streaming) return
        val last = items.lastOrNull() as? Item.Assistant ?: return
        // P1-09 partial and P1-11 length-capped answers both continue from where they stopped.
        if ((!last.stopped && !last.truncated) || last.text.isBlank()) return
        if (engine.status.value !is EngineStatus.Ready) {
            items += failedTurn(
                if (engine.status.value is EngineStatus.Unloaded) NO_MODEL else LOAD_FAILED,
            )
            return
        }
        // The partial answer travels as the assistant's own last turn: the model continues from it.
        val history = history(includeStopped = true)
        items.remove(last)
        generate(
            prompt = CONTINUATION_PROMPT,
            history = history,
            scope = appScope ?: callerScope,
            seedText = last.text,
        )
    }

    /**
     * P0-8: "the app answers an Arabic question in English" is a failure of the app's promise, so it
     * is detected, not left to the reader to notice. Script ratio is a cheap, conservative proxy.
     */
    fun answerLanguageMismatch(): Boolean {
        val last = items.lastOrNull() as? Item.Assistant ?: return false
        if (last.streaming || last.failed || last.stopped || last.waitingForModel) return false
        if (last.text.isBlank() || docs.scope.isNotEmpty()) return false
        val question = items.lastOrNull { it is Item.User } as? Item.User ?: return false
        if (question.attachments.isNotEmpty()) return false
        val (questionArabic, questionLatin) = scripts(question.text)
        if (questionArabic < 4 || questionArabic <= questionLatin) return false
        val (answerArabic, answerLatin) = scripts(last.text)
        return answerLatin >= 20 && answerArabic * 4 < answerLatin
    }

    /**
     * P0-8: re-asks the last question with the instruction that worked on the device ("أجب بالعربية
     * فقط.") appended to the prompt, replacing the wrong-language answer instead of stacking a second
     * one under it.
     */
    fun regenerateInArabic(callerScope: CoroutineScope) {
        if (streaming) return
        val lastUser = items.lastOrNull { it is Item.User } as? Item.User ?: return
        val lastAssistant = items.lastOrNull() as? Item.Assistant ?: return
        if (lastAssistant.streaming || lastAssistant.failed || lastAssistant.stopped ||
            lastAssistant.waitingForModel || lastAssistant.text.isBlank()
        ) {
            return
        }
        if (lastUser.attachments.isNotEmpty() || docs.scope.isNotEmpty()) return
        // history() still holds the answer being replaced; the question travels as the prompt.
        val history = history().dropLast(2)
        // P0-8 acts as a regenerate: the wrong-language answer stays recoverable until the retry settles.
        regenerateUndo = RegenerateUndo(lastAssistant, items.indexOf(lastAssistant))
        canUndoRegenerate = true
        items.remove(lastAssistant)
        persist()
        generate(
            prompt = lastUser.text + "\n\n" + ARABIC_ONLY_PROMPT,
            history = history,
            scope = appScope ?: callerScope,
        )
    }

    /**
     * 3.2: replaces one question with an edited version and regenerates from the context before it.
     *
     * Everything from that question onward is dropped — its answer, any stopped/failed item and
     * every later exchange — because those turns answered a transcript that no longer exists. The
     * edited question is then sent through the normal [dispatch] path, so persistence, the model
     * gate and the wait/failure states behave exactly like a fresh send. Queued (unsent) attachments
     * stay queued: they were never part of the edited question. A turn with attachments is refused
     * because its files cannot be re-sent yet; the user gets a typed reason instead of a lossy edit.
     */
    fun editAndResend(itemId: Long, newText: String, callerScope: CoroutineScope): EditResendResult {
        if (streaming) return EditResendResult.Rejected(EditResendRejection.BUSY)
        val index = items.indexOfFirst { it.id == itemId }
        val question = items.getOrNull(index) as? Item.User
            ?: return EditResendResult.Rejected(EditResendRejection.NOT_FOUND)
        if (question.attachments.isNotEmpty()) {
            return EditResendResult.Rejected(EditResendRejection.ATTACHMENTS)
        }
        val prompt = newText.trim()
        if (prompt.isEmpty()) return EditResendResult.Rejected(EditResendRejection.BLANK)
        // P1-08: an undo slot points at an answer that is about to disappear; keeping it would let a
        // later undo resurrect a turn whose question no longer exists.
        clearRegenerateUndo()
        interruptedTurn = false
        // Drop exactly from the edited question onward, keeping the earlier context intact for the
        // regenerated request.
        while (items.size > index) items.removeAt(items.lastIndex)
        val history = history()
        val edited = Item.User(nextId++, prompt)
        items += edited
        persist()
        dispatch(edited, history, callerScope)
        return EditResendResult.Sent
    }

    /** Arabic vs Latin letter counts; enough to tell "Arabic question, English answer" apart. */
    private fun scripts(text: String): Pair<Int, Int> {
        var arabic = 0
        var latin = 0
        for (ch in text) {
            when (ch.code) {
                in 0x0600..0x06FF, in 0x0750..0x077F, in 0x08A0..0x08FF,
                in 0xFB50..0xFDFF, in 0xFE70..0xFEFF -> arabic++
                in 0x0041..0x005A, in 0x0061..0x007A, in 0x00C0..0x024F -> latin++
            }
        }
        return arabic to latin
    }

    fun stop() {
        engine.stop()
        job?.cancel()
        job = null
        // 2.10.1: only an answer still being written is stopped. This also runs when a new chat is
        // opened, and there it used to mark the finished answer as incomplete.
        val lastAssistant = (items.lastOrNull() as? Item.Assistant)?.takeIf { it.streaming || it.waitingForModel }
        if (lastAssistant != null) {
            update(lastAssistant.id) {
                when {
                    // Stopping before the model even started is a user choice, not an engine failure.
                    it.waitingForModel || it.text.isBlank() -> it.copy(
                        streaming = false,
                        waitingForModel = false,
                        failed = true,
                        failureReason = STOPPED,
                    )
                    // P1-09: a non-blank partial is marked as stopped, not as a finished answer. It is
                    // shown as incomplete and offers continue/retry instead of copy/regenerate.
                    else -> it.copy(streaming = false, stopped = true)
                }
            }
        }
        streaming = false
        endStage()
        resetTurnTiming()
        persist()
    }

    /** Wipes the visible conversation and its saved copy; the only place history is destroyed. */
    fun clear() {
        if (conversations != null) {
            // With a library, "start over" means a fresh conversation: history is never destroyed here.
            newConversation()
            return
        }
        engine.stop()
        job?.cancel()
        job = null
        streaming = false
        processLost = null
        items.clear()
        val store = conversation ?: return
        // Every queued save is dropped before deleting, so a late write cannot bring history back.
        saver.withdraw(SINGLE_CHAT_ID) { store.clear() }
    }

    // ---- conversation library (M6) -----------------------------------------------------------

    /**
     * Records the composer text of the conversation on screen, so switching away and back restores
     * exactly what was typed (C3-O1). An emptied composer drops the draft instead of keeping a blank.
     */
    fun updateDraft(text: String) {
        draft = text
        val id = conversationId ?: return
        if (text.isEmpty()) drafts.remove(id) else drafts[id] = text
    }

    /**
     * Summaries for the history list, newest first; empty with the single-transcript seam. A
     * conversation the user never used (a draft started with "+") is not a library row: it is
     * hidden here rather than listed as an empty entry (C3-O1).
     */
    fun conversations(): List<ConversationSummary> =
        conversations?.list()?.filterNot { it.id in draftIds }.orEmpty()

    /** Full-text search over saved conversations (title and every turn), drafts excluded. */
    fun searchConversations(query: String): List<ConversationSummary> =
        conversations?.search(query)?.filterNot { it.id in draftIds }.orEmpty()

    /** Reads a saved conversation (for export/preview) without changing which one is on screen. */
    fun loadConversation(id: String): Conversation? = conversations?.find(id)

    /**
     * 3.1: stores a decoded backup as a NEW conversation and returns its fresh id.
     *
     * The backup's own id is deliberately ignored: importing the same file twice must leave two
     * conversations, and an id from another device must never overwrite a local row. Only the title
     * (when the file has one) and the usable turns travel; the library owns ids and timestamps. The
     * conversation on screen, its draft, its unsent attachments and the visible transcript are not
     * touched — the caller decides when to open the imported row. A library that cannot store the
     * new conversation leaves no half-made row behind.
     */
    suspend fun importConversation(imported: Conversation): ConversationImportResult {
        val library = conversations
            ?: return ConversationImportResult.Rejected(ConversationImportRejection.NO_LIBRARY)
        if (streaming) return ConversationImportResult.Rejected(ConversationImportRejection.BUSY)
        val turns = imported.turns.filter { it.text.isNotBlank() || it.attachments.isNotEmpty() }
        if (turns.isEmpty()) {
            return ConversationImportResult.Rejected(ConversationImportRejection.EMPTY)
        }
        val (created, result) = toTheEnd {
            val created = library.create(imported.title)
            val result = saveResultOf(onSaveFailure) { library.save(created.copy(turns = turns)) }
            // A create that cannot be saved is removed again: an import that failed must not leave
            // an empty conversation in the list.
            if (result != SaveResult.Saved) library.delete(created.id)
            created to result
        }
        if (result != SaveResult.Saved) {
            return ConversationImportResult.Rejected(
                if (result == SaveResult.Failed(SaveProblem.DISK_FULL)) {
                    ConversationImportRejection.DISK_FULL
                } else {
                    ConversationImportRejection.SAVE_FAILED
                },
            )
        }
        return ConversationImportResult.Imported(created.id, turns.size)
    }

    /**
     * Renames any conversation in the library. The one on screen is saved whole: its newest turns may
     * not be on disk yet, and the next message must not bring the old title back.
     */
    suspend fun renameConversation(id: String, title: String?): SaveResult =
        withContext(NonCancellable) { rename(id, title) }

    private suspend fun rename(id: String, title: String?): SaveResult {
        val library = conversations ?: return SaveResult.Gone
        val explicit = title?.trim()?.ifBlank { null }
        val open = snapshot()?.takeIf { it.id == id }
        val result = if (open != null) {
            saver.saveNow(open.copy(title = explicit), onOverlap = ::persist)
        } else {
            saver.idle(id)
            offMain { saveResultOf(onSaveFailure) { library.rename(id, title) } }
        }
        if (result != SaveResult.Saved) return result
        // C3-O1: an explicit title is content the user chose, so the row belongs in the library even
        // when the conversation has no turns yet.
        if (explicit != null) materialise(id)
        if (id == conversationId) {
            current = current?.copy(title = explicit)
            conversationTitle = explicit
        }
        return result
    }

    // ---- UI-1 leave-while-unsaved: state machine in ChatPersistence (2.9 step 11) ----------------

    /**
     * UI-1: runs [proceed] once the chat on screen is safely on disk. A pending write is waited for
     * and a failed one retried; if it still fails, [leaveBlocked] asks the user first. [onStay] runs
     * when they stay. With nothing unsaved, [proceed] runs before this returns.
     */
    fun leaveSafely(onStay: () -> Unit = {}, proceed: () -> Unit) = persistence.leaveSafely(onStay, proceed)

    /** UI-1 «أعد الحفظ»: leaves as soon as the save works, else keeps asking. */
    fun retryLeaving() = persistence.retryLeaving()

    /** UI-1 «غادر دون حفظ»: the only path that gives up the unsaved part. */
    fun leaveUnsaved() = persistence.leaveUnsaved()

    fun stayHere() = persistence.stayHere()

    /**
     * Starts and activates a fresh conversation, keeping the current transcript in the library. A
     * conversation the user never did anything with is not kept: moving on deletes the draft, so "+"
     * cannot accumulate empty rows (C3-O1).
     */
    fun newConversation() {
        val library = conversations ?: run { clear(); return }
        stop()
        pruneDraft(conversationId)
        val created = library.create()
        draftIds += created.id
        library.setActiveId(created.id)
        adopt(created)
    }

    /**
     * 1.9 T6: starts a fresh conversation with text received from the share sheet waiting in the
     * composer. It is a draft, never an automatic send: the reader sees the text and presses send.
     * Blank input is a no-op, so a producer's empty hand-off cannot open an empty chat.
     */
    fun startSharedDraft(text: String) {
        val trimmed = text.trim().take(SharedIntake.MAX_TEXT_CHARS)
        if (trimmed.isEmpty()) return
        newConversation()
        updateDraft(trimmed)
    }

    /** Opens a saved conversation; false (and no change) when the id is unknown or a stream is running. */
    fun openConversation(id: String): Boolean {
        val library = conversations ?: return false
        if (streaming) return false
        // Already on screen: reading it back from disk would drop turns that are not saved yet.
        if (id == conversationId) return true
        val target = library.find(id) ?: return false
        pruneDraft(conversationId)
        adopt(target)
        library.setActiveId(id)
        return true
    }

    /**
     * Marks [id] as carrying something real, so it lists in the library. Harmless for an id that is
     * not a draft (older conversations, the single-transcript seam).
     */
    private fun materialise(id: String?) {
        if (id != null) draftIds.remove(id)
    }

    /**
     * Deletes a conversation the user never used. The attachment cascade is included because a queued
     * attachment is stored under the conversation id even before the first send.
     */
    private fun pruneDraft(id: String?) {
        if (id == null || !draftIds.remove(id)) return
        conversations?.delete(id)
        attachments?.deleteConversation(id)
        conversationMedia?.deleteForConversation(id)
        drafts.remove(id)
    }

    /**
     * Deletes a conversation; deleting the active one opens the newest remaining or a fresh one. The
     * attachment cascade runs for *any* deleted conversation, not only the open one, so a chat removed
     * from the history list cannot leave its attachment directory behind (INP-1). When the open
     * conversation goes, the unsent queue is cleared without per-file deletes: the cascade already
     * removed the whole conversation directory.
     */
    fun deleteConversation(id: String): Boolean {
        val library = conversations ?: return false
        if (id == conversationId) stop()
        if (!library.delete(id)) return false
        saver.abandon(id)
        attachments?.deleteConversation(id)
        // 1.8 W1: conversation-owned media dies (Temporary) or is unbound (Keep) with its chat. The
        // host's startup reconciliation repairs this cascade if the process dies between the two.
        conversationMedia?.deleteForConversation(id)
        // C3-O1: a draft dies with its conversation, exactly like the transcript.
        draftIds.remove(id)
        drafts.remove(id)
        if (id != conversationId) return true
        pending.clear()
        // The replacement is never a hidden draft: deleting the last row leaves an empty library, not
        // a fresh empty row (the new conversation only becomes real on its first send).
        val next = library.list().firstOrNull()?.let { library.find(it.id) }
        if (next != null) {
            adopt(next)
            library.setActiveId(next.id)
        } else {
            val created = library.create()
            draftIds += created.id
            library.setActiveId(created.id)
            adopt(created)
        }
        return true
    }

    /** Renames the conversation on screen; blank clears the explicit title back to the derived one. */
    suspend fun renameCurrentConversation(title: String?): SaveResult {
        val id = conversationId ?: return SaveResult.Gone
        return renameConversation(id, title)
    }

    private fun restoreOrCreateConversation() {
        val library = conversations ?: return
        // C3-O1: empty conversations left behind by an older build (or an interrupted first launch)
        // are not content. Drop them before choosing what to reopen, so the library never lists a
        // blank row; a conversation with turns, a document scope, a prompt or overrides stays. Only
        // the app-launch caller opts in: a store constructed by a test keeps its fixtures.
        if (pruneLeftovers) library.list().forEach { pruneIfEmpty(library, it) }
        val active = library.activeId()?.let(library::find)
            ?: library.list().firstOrNull()?.let { library.find(it.id) }
        if (active != null) {
            adopt(active)
            library.setActiveId(active.id)
        } else {
            val created = library.create()
            draftIds += created.id
            library.setActiveId(created.id)
            adopt(created)
        }
    }

    /**
     * C3-O1: deletes a conversation that holds nothing the user could reopen. The summary is only a
     * cheap pre-filter (it has no prompt/overrides); the full conversation is read before deleting so
     * a configured but empty chat is never mistaken for a leftover.
     */
    private fun pruneIfEmpty(library: ConversationLibrary, summary: ConversationSummary) {
        val looksEmpty = summary.title.isNullOrBlank() &&
            summary.derivedTitle == null &&
            summary.preview.isBlank() &&
            summary.messageCount == 0
        if (!looksEmpty) return
        val conversation = library.find(summary.id) ?: return
        if (conversation.turns.isNotEmpty() || conversation.documentIds.isNotEmpty()) return
        if (!conversation.systemPrompt.isNullOrBlank()) return
        val storedOverrides = conversation.overrides
        if (storedOverrides != null && !storedOverrides.isEmpty()) return
        library.delete(summary.id)
        drafts.remove(summary.id)
    }

    /** Makes [conversation] the on-screen transcript; the only place restored turns are built. */
    private fun adopt(conversation: Conversation) {
        // Queued attachments belong to the outgoing conversation; delete them before the id moves,
        // while the store still knows which conversation owns the files.
        discardPending()
        items.clear()
        processLost = null
        nextId = 0L
        conversation.turns.forEach(::restore)
        current = conversation
        conversationId = conversation.id
        conversationTitle = conversation.title
        // The scope belongs to the conversation, not the store: reopening a chat restores exactly the
        // documents it was grounded in.
        docs.restore(conversation.documentIds)
        saver.admit(conversation.id)
        checkSpace()
        refreshBudget()
        // P1-08: an answer replaced in another conversation must not resurface through undo here.
        clearRegenerateUndo()
        // P1-12: a saved conversation that ends with a question lost its answer to process death.
        detectInterruptedTurn()
        // C3-O1: switching back restores exactly the unsent text this conversation had.
        draft = drafts[conversation.id].orEmpty()
    }

    /**
     * Reads/writes the per-conversation layers: a prompt override and a sparse generation override.
     * The active request picks them up on the next send; the meter refresh keeps the footer honest.
     */
    suspend fun updateConversationConfig(
        id: String,
        systemPrompt: String?,
        overrides: GenerationOverrides?,
    ): SaveResult = withContext(NonCancellable) { configure(id, systemPrompt, overrides) }

    private suspend fun configure(
        id: String,
        systemPrompt: String?,
        overrides: GenerationOverrides?,
    ): SaveResult {
        val library = conversations ?: return SaveResult.Gone
        saver.idle(id)
        // The chat on screen is newer than its file whenever a save is pending or failed.
        val existing = snapshot()?.takeIf { it.id == id } ?: offMain { library.find(id) }
            ?: return SaveResult.Gone
        val trimmedPrompt = systemPrompt?.trim()?.takeIf { it.isNotEmpty() }
        val updated = existing.copy(
            systemPrompt = trimmedPrompt,
            overrides = overrides?.takeIf { !it.isEmpty() },
            // 1.8: a hand-edited prompt is no longer the persona's prompt, so the seat is dropped
            // instead of the header keeping a name the conversation no longer follows. Saving an
            // untouched prompt (only the stop list changed) keeps the seat.
            personaId = existing.personaId.takeIf { trimmedPrompt == existing.systemPrompt },
        )
        val result = saver.saveNow(updated, onOverlap = ::persist)
        if (result != SaveResult.Saved) return result
        // C3-O1: a prompt or a generation override is content the user set, so an otherwise empty
        // draft conversation becomes a real library row.
        if (updated.systemPrompt != null || updated.overrides != null) materialise(id)
        if (id == conversationId) {
            current = current?.copy(
                systemPrompt = updated.systemPrompt,
                overrides = updated.overrides,
                personaId = updated.personaId,
            )
            refreshBudget()
        }
        return result
    }

    /**
     * 1.8 personas: the curated seats shipped as content records. Plain prompt presets are not
     * listed here even though the same file carries them for the Settings prompt chips.
     */
    val personas: List<PromptPreset> get() = promptPresets.filter { it.isPersona }

    private fun personaLanguage(): AppLanguage = language?.value ?: AppLanguage.ARABIC

    /** The persona seat of the conversation on screen, or null when it follows no seat. */
    val activePersona: PromptPreset?
        get() {
            val id = current?.personaId ?: return null
            return promptPresets.firstOrNull { it.id == id }
        }

    /** The greeting shown on an empty chat, in the app language; null without a seat. */
    val activePersonaGreeting: String?
        get() = activePersona?.greeting?.inLanguage(personaLanguage())
            ?.trim()?.ifEmpty { null }

    /** Up to three suggested first questions of the seat, in the app language. */
    val activePersonaSuggestions: List<String>
        get() = activePersona?.suggestedPrompts.orEmpty()
            .map { it.inLanguage(personaLanguage()).trim() }
            .filter { it.isNotEmpty() }

    /** Localised persona label for chips and the sheet; the record stores both languages. */
    fun personaName(preset: PromptPreset): String = preset.name.inLanguage(personaLanguage())

    /** Localised one-line description of what the seat is for. */
    fun personaDescription(preset: PromptPreset): String =
        preset.description.inLanguage(personaLanguage())

    /** The greeting of any seat (not only the active one), for the sheet preview. */
    fun personaGreeting(preset: PromptPreset): String =
        preset.greeting?.inLanguage(personaLanguage()).orEmpty()

    /**
     * Applies a curated persona to the conversation on screen: its prompt becomes the conversation
     * prompt layer (so it wins over the app/model default for the next request) and its id is
     * persisted with the chat. Null clears the seat and the conversation prompt it set.
     *
     * It is saved like a message: a failed write shows in the chat's own save notice, and the seat
     * stays until it is retried. False when the library is absent or the id is unknown.
     */
    fun applyPersona(id: String?): Boolean {
        if (conversations == null) return false
        val existing = current ?: return false
        val preset = id?.let { wanted -> personas.firstOrNull { it.id == wanted } ?: return false }
        val prompt = preset?.systemPrompt?.inLanguage(personaLanguage())
            ?.trim()?.ifEmpty { null }
        // A seat is content the user chose: an otherwise empty draft becomes a real library row.
        materialise(existing.id)
        current = existing.copy(personaId = preset?.id, systemPrompt = prompt)
        persist()
        return true
    }

    /** The effective layers for the next request: the provider applies the conversation layer. */
    private fun requestOptions(): GenerationOptions {
        val conversation = current ?: return generationSettings.options()
        return generationSettings.options(conversation.overrides, conversation.systemPrompt)
    }

    /**
     * Drops every queued attachment, deleting the files from the conversation they were stored under.
     * Runs before [conversationId] changes, which is the only moment the store still knows the owner;
     * this is what keeps switching away from a chat from leaving orphan attachments. A cascade delete
     * clears [pending] itself (the whole directory is already gone) and never reaches here first.
     */
    private fun discardPending() {
        if (pending.isEmpty()) return
        val owner = conversationId
        val store = attachments
        if (owner != null && store != null) pending.toList().forEach { store.delete(owner, it.id) }
        pending.clear()
    }

    /**
     * Recomputes the prompt meter from what the next request would actually send: user turns are
     * measured with their attachment block, because that text occupies the window too.
     *
     * P0-3/ATT-01: queued (unsent) attachments are measured as well. They *are* the next request, so
     * leaving them out let a large shared-text paste look harmless while it could not fit the window.
     */
    private fun refreshBudget() {
        val options = requestOptions()
        val queued = if (pending.isEmpty()) {
            emptyList()
        } else {
            rendered(listOf(ChatTurn(Role.USER, "", pending.toList())))
        }
        val budget = ChatBudget.compute(
            turns = rendered(persistedTurns().takeLast(ConversationStore.MAX_TURNS)) + queued,
            systemPrompt = options.systemPrompt,
            contextTokens = effectiveContextTokens(),
            maxAnswerTokens = options.params.maxTokens,
        )
        // A grounded request also carries the retrieved source block; charging its ceiling keeps the
        // meter honest instead of pretending grounding is free window space.
        tokenBudget = if (docs.hasScope) {
            budget.copy(estimatedTokens = budget.estimatedTokens + RAG_CONTEXT_TOKENS)
        } else {
            budget
        }
    }

    /** docs/58 W3: consumes the one previous attempt a retry queued for its replacement turn. */
    private fun consumePendingPreviousAttempt(): PreviousAttempt? {
        val attempt = pendingPreviousAttempt
        pendingPreviousAttempt = null
        return attempt
    }

    private fun failedTurn(reason: String, budget: TokenBudget? = null): Item.Assistant = Item.Assistant(
        id = nextId++,
        text = "",
        streaming = false,
        sources = emptyList(),
        failed = true,
        failureReason = reason,
        failedBudget = budget,
    )

    /**
     * Turns for the engine. User turns carry their attachment content inline (labelled untrusted data
     * by [AttachmentPrompt]) so the model reads what the user actually attached on earlier turns too;
     * the raw text and the metadata stay untouched on the item for persistence and the chips. Only
     * the engine's view is capped; every turn stays on screen and on disk.
     */
    private fun history(includeStopped: Boolean = false): List<ChatTurn> = rendered(
        items.mapNotNull { turnOf(it, includeStopped) }.takeLast(ConversationStore.MAX_TURNS),
    )

    /** The engine view of [turns]: user attachment text inlined, assistant turns left alone. */
    private fun rendered(turns: List<ChatTurn>): List<ChatTurn> = turns.map { turn ->
        if (turn.role == Role.USER) {
            turn.copy(text = AttachmentPrompt.compose(turn.text, turn.attachments))
        } else {
            turn
        }
    }

    /**
     * One item as a durable turn; null for an answer that is still streaming, waiting or failed. A
     * stopped partial is a real turn with [ChatTurn.stopped] set: [includeStopped] is for the
     * persistence/export paths that must keep the marker, and false for the engine history, where a
     * stopped answer is not a finished one.
     */
    private fun turnOf(item: Item, includeStopped: Boolean = false): ChatTurn? = when (item) {
        is Item.User -> ChatTurn(Role.USER, item.text, item.attachments)
        is Item.Assistant ->
            if (!item.streaming && !item.failed && !item.waitingForModel &&
                item.text.isNotBlank() && (includeStopped || !item.stopped)
            ) {
                ChatTurn(
                    role = Role.ASSISTANT,
                    text = item.text,
                    citations = item.citations,
                    stopped = item.stopped,
                    truncated = item.truncated,
                    citationsRetrieved = item.citationsRetrieved,
                    citationNumbers = item.citationNumbers,
                    modelName = item.modelName,
                    previousAttempt = item.previousAttempt,
                    stats = item.stats,
                )
            } else {
                null
            }
    }

    /**
     * Writes the durable transcript through [ChatPersistence]. Successful turns only: a failed or
     * still-streaming answer is a transient UI state, and the question alone is what a restart must
     * keep. The meter describes the next request, so it is refreshed with the transcript just changed.
     */
    private fun persist() {
        refreshBudget()
        persistence.persist()
    }

    /** The chat on screen exactly as it should be stored or exported; null without a library. */
    private fun snapshot(): Conversation? =
        current?.copy(turns = persistedTurns(), documentIds = docs.scope.toList())

    /**
     * What a restart (and an export) must keep: every turn. Attachment metadata
     * rides on the user turn as stored and the content is never duplicated into the durable
     * transcript; only the engine view ([history]) renders it. An attachment-only turn (blank prompt)
     * is kept because the attachment is the question. A stopped partial is kept as an assistant turn
     * with [ChatTurn.stopped] set, so reopening or exporting never turns it into a user turn or
     * pretends a clean finish.
     */
    private fun persistedTurns(): List<ChatTurn> = items
        // P1-09/B3: a stopped partial is real text the user chose to keep, and the turn carries the
        // stopped flag itself, so it reopens (and exports) as an incomplete answer, never as text the
        // user wrote. UI-7: a process-lost answer with text is saved the same way.
        .mapNotNull { turnOf(it, includeStopped = true) ?: savedProcessLostPartial(it) }
        .filter { it.text.isNotBlank() || it.attachments.isNotEmpty() }

    /**
     * 2.9 (UI-7): an answer the model had already written when its process stopped. It is stored as
     * a stopped partial so "What it wrote is saved" stays true across a restart and export; the item
     * stays failed so the process-lost notice owns the UI and normal history never treats it as a
     * finished answer.
     */
    private fun savedProcessLostPartial(item: Item): ChatTurn? {
        if (item !is Item.Assistant || !item.failed || item.streaming || item.waitingForModel) return null
        if (item.failureReason != PROCESS_LOST || item.text.isBlank()) return null
        return ChatTurn(
            role = Role.ASSISTANT,
            text = item.text,
            citations = item.citations,
            stopped = true,
            truncated = item.truncated,
            citationsRetrieved = item.citationsRetrieved,
            citationNumbers = item.citationNumbers,
            modelName = item.modelName,
            previousAttempt = item.previousAttempt,
            stats = item.stats,
        )
    }

    /** P0-5: retries the failed write without touching the transcript (the banner's action). */
    fun retrySave() = persist()

    /** P0-5 escape hatch: the transcript as it should be exported, even when saving to disk fails. */
    fun exportSnapshot(): Conversation? = snapshot()

    /**
     * P0-3 remedy ("trim"): takes a question that did not fit back out of the transcript and returns
     * its text so the composer can be refilled and the question shortened. Null when the last turn is
     * not an over-long failure.
     */
    fun retakeLastQuestion(): String? {
        if (streaming) return null
        val assistant = items.lastOrNull() as? Item.Assistant ?: return null
        if (!assistant.failed || assistant.failureReason != PROMPT_TOO_LONG) return null
        val userIndex = items.indexOfLast { it is Item.User }
        if (userIndex < 0) return null
        val question = items[userIndex] as Item.User
        // The attachments were part of the rejected turn; queue them again so a shortened question
        // still travels with what the user attached.
        pending.addAll(question.attachments)
        items.remove(assistant)
        items.remove(question)
        persist()
        return question.text
    }

    private fun generate(
        prompt: String,
        history: List<ChatTurn>,
        scope: CoroutineScope,
        citationsFor: ((answer: String) -> AnswerCitations)? = null,
        imageAttachments: List<Attachment> = emptyList(),
        /** P1-09 continue: the partial answer the new tokens continue inside the same bubble. */
        seedText: String = "",
    ) {
        processLost = null
        val assistantId = nextId++
        items += Item.Assistant(
            assistantId,
            text = seedText,
            streaming = true,
            sources = emptyList(),
            failed = false,
            previousAttempt = consumePendingPreviousAttempt(),
        )
        streaming = true
        beginTurn()
        beginStage(Stage.PREPARING)
        job = scope.launch {
            // PM-P1-2: image bytes are read and prepared on Dispatchers.Default, not on the scope
            // the turn was launched on (the app scope is Main.immediate); a failure fails the turn
            // with a stable reason instead of asking the model about an image it never received.
            val images = prepareImageInputs(imageAttachments)
            if (images == null) {
                update(assistantId) {
                    it.copy(streaming = false, failed = true, failureReason = EngineReasons.VISION_IMAGE_FAILED)
                }
                streaming = false
                endStage()
                resetTurnTiming()
                persist()
                return@launch
            }
            streamInto(assistantId, prompt, history, citationsFor, images)
        }
    }

    /**
     * M9: reads every queued image's stored bytes and hands them to [ImagePreparer]. Empty means the
     * turn has no images; null means at least one image could not be prepared.
     *
     * PM-P1-2: this is a disk read and a full JPEG decode, so it runs on [Dispatchers.Default] (the
     * caller's scope is the app's Main.immediate scope). The previous comment claimed this already
     * happened; it did not, and a large photo blocked the frame that started the turn.
     */
    private suspend fun prepareImageInputs(attachments: List<Attachment>): List<ImageInput>? {
        val images = attachments.filter { it.kind == AttachmentKind.IMAGE }
        if (images.isEmpty()) return emptyList()
        val store = this.attachments ?: return null
        val preparer = imagePreparer ?: return null
        val conversation = conversationId ?: return null
        return withContext(Dispatchers.Default) {
            val prepared = ArrayList<ImageInput>(images.size)
            for (attachment in images) {
                val bytes = runCatching {
                    store.open(conversation, attachment)?.use { it.readBytes() }
                }.getOrNull() ?: return@withContext null
                val input = runCatching { preparer.prepare(bytes, attachment.mimeType) }.getOrNull()
                    ?: return@withContext null
                prepared += input
            }
            prepared
        }
    }

    /**
     * Grounded turn (M8): retrieval runs before generation and the prompt is the numbered-source
     * document built by [RagPrompt]. The assistant placeholder is on screen immediately so a slow
     * retrieval looks like thinking, not like a dead send.
     *
     * When retrieval finds nothing, the turn fails with [RAG_NO_SOURCES] instead of generating from
     * the model's own memory: silence here would be a grounded answer without grounding.
     */
    private fun generateGrounded(
        question: String,
        attachments: List<Attachment>,
        history: List<ChatTurn>,
        callerScope: CoroutineScope,
    ) {
        val assistantId = nextId++
        items += Item.Assistant(
            assistantId,
            text = "",
            streaming = true,
            sources = emptyList(),
            failed = false,
            previousAttempt = consumePendingPreviousAttempt(),
        )
        beginTurn()
        beginStage(Stage.RETRIEVING)
        streaming = true
        job = callerScope.launch {
            val hits = try {
                docs.retrieve(question)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                emptyList()
            }
            if (hits.isEmpty()) {
                update(assistantId) {
                    it.copy(streaming = false, failed = true, failureReason = RAG_NO_SOURCES)
                }
                streaming = false
                persist()
                return@launch
            }
            val numbered = RagPrompt.compose(question, hits)
            // Attachments from the same turn still reach the model, labelled as untrusted data and
            // placed before the grounded instructions so the numbered-source contract stays last.
            val attachmentBlock = AttachmentPrompt.render(attachments)
            val prompt = if (attachmentBlock.isEmpty()) {
                numbered.prompt
            } else {
                attachmentBlock + "\n\n" + numbered.prompt
            }
            // P1-10: keep the number each cited source was written as, so a chip can show the same
            // [n] the prose uses. Only what the model cited is kept: a hallucinated [9] still cannot
            // create a citation.
            val citationsFor: (String) -> AnswerCitations = { answer ->
                val byNumber = numbered.sources.associateBy { it.number }
                val citations = ArrayList<Citation>()
                val numbers = ArrayList<Int>()
                val seen = HashSet<String>()
                for (match in CITATION_MARKER.findAll(answer)) {
                    val number = match.groupValues[1].toIntOrNull() ?: continue
                    val source = byNumber[number] ?: continue
                    if (!seen.add(source.chunkId)) continue
                    citations += Citation(
                        documentId = source.documentId,
                        chunkId = source.chunkId,
                        documentName = source.documentName,
                        page = source.page,
                        snippet = source.snippet,
                    )
                    numbers += number
                    if (citations.size >= MAX_CITATIONS) break
                }
                // Small quantized models frequently answer correctly but drop the inline [n] markers.
                // The numbered sources are still the provenance the answer was grounded on, so surface
                // them (with the real page and excerpt) instead of an answer with no source at all —
                // labelled as retrieved, not cited, so the label never promises more than it has.
                if (citations.isEmpty()) {
                    AnswerCitations(
                        citations = numbered.sources.map { source ->
                            Citation(
                                documentId = source.documentId,
                                chunkId = source.chunkId,
                                documentName = source.documentName,
                                page = source.page,
                                snippet = source.snippet,
                            )
                        },
                        numbers = numbered.sources.map { it.number },
                        retrieved = true,
                    )
                } else {
                    AnswerCitations(citations, numbers, retrieved = false)
                }
            }
            streamInto(assistantId, prompt, history, citationsFor)
        }
    }

    /** The shared streaming loop for plain and grounded turns. */
    private suspend fun streamInto(
        assistantId: Long,
        prompt: String,
        history: List<ChatTurn>,
        citationsFor: ((answer: String) -> AnswerCitations)?,
        images: List<ImageInput> = emptyList(),
    ) {
        val startedAt = clock()
        try {
            val chunks = if (images.isEmpty()) {
                engine.stream(prompt, history, requestOptions())
            } else {
                engine.streamWithImages(prompt, history, images, requestOptions())
            }
            beginStage(Stage.PREPARING)
            chunks.collect { chunk ->
                when (chunk) {
                    is EngineChunk.Delta -> {
                        // P0-6: the first token ends the silent wait; the stage line switches to
                        // "writing" and the live speed starts counting from here, not from the send.
                        clockState.onFirstToken()
                        update(assistantId) { it.copy(text = it.text + chunk.text) }
                        clockState.updateLiveTokens(
                            TokenEstimate.tokens(
                                (items.firstOrNull { it.id == assistantId } as? Item.Assistant)?.text.orEmpty(),
                            ),
                        )
                    }
                    is EngineChunk.Completed -> {
                        val finished = (items.firstOrNull { it.id == assistantId } as? Item.Assistant)?.text.orEmpty()
                        // P0-6: the engine's own STATS (generation-only tok/s) wins over our estimate.
                        settle(assistantId, finished, chunk.sources, citationsFor, startedAt, chunk.stats)
                    }
                    is EngineChunk.Failed -> {
                        val partial = (items.firstOrNull { it.id == assistantId } as? Item.Assistant)
                            ?.text.orEmpty().isNotBlank()
                        update(assistantId) {
                            it.copy(
                                streaming = false,
                                failed = true,
                                failureReason = chunk.reason,
                                // AC-2: a refusal from the engine prints the same enforced numbers
                                // as the pre-flight one; no path gets a hardcoded context value.
                                failedBudget = if (chunk.reason == PROMPT_TOO_LONG) {
                                    budgetForPrompt()
                                } else {
                                    null
                                },
                            )
                        }
                        if (chunk.reason == PROCESS_LOST) {
                            // UI-7: the process loss is presented by the dedicated notice, not the
                            // generic inline failure copy; the partial text, if any, was persisted
                            // as a stopped partial by persist() below.
                            processLost = ProcessLost(partialSaved = partial)
                        }
                        streaming = false
                        endStage()
                        resetTurnTiming()
                        persist()
                    }
                }
            }
            if (streaming) {
                val finished = (items.firstOrNull { it.id == assistantId } as? Item.Assistant)?.text.orEmpty()
                settle(assistantId, finished, emptyList(), citationsFor, startedAt)
            }
        } catch (cancelled: CancellationException) {
            // A stop() already settled this turn; only a scope cancellation has to do it here. A blank
            // turn that is neither failed nor stopped is impossible (P0-3 invariant), so it becomes a
            // typed failure instead of an empty bubble.
            update(assistantId) { item ->
                if (item.text.isBlank() && !item.failed && !item.stopped && !item.waitingForModel) {
                    item.copy(streaming = false, failed = true, failureReason = NO_OUTPUT)
                } else {
                    item.copy(streaming = false)
                }
            }
            streaming = false
            endStage()
            resetTurnTiming()
            persist()
            throw cancelled
        } finally {
            job = null
        }
    }

    /**
     * Settles one answer: empty output becomes a typed failure, never a blank finished turn.
     * [stats] is the engine's own per-request telemetry when it measures it (P0-6).
     */
    private fun settle(
        assistantId: Long,
        text: String,
        sources: List<SourceRef>,
        citationsFor: ((answer: String) -> AnswerCitations)?,
        startedAt: Long,
        stats: EngineStats? = null,
    ) {
        if (stats != null) clockState.recordPrefill(stats.prefillMs)
        if (text.isBlank()) {
            // P0-3: the engine can complete without a single token (an over-long prompt used to do
            // this silently). That is a failure with a reason, not an empty answer with no action.
            update(assistantId) {
                it.copy(streaming = false, failed = true, failureReason = NO_OUTPUT)
            }
        } else {
            val provenance = citationsFor?.invoke(text) ?: AnswerCitations()
            // P1-11: a completion with no stop marker that spent the whole token ceiling was cut off
            // by the limit, not finished; the reader is told and continue is offered.
            val maxTokens = requestOptions().params.maxTokens
            val truncated = stats != null && maxTokens > 0 &&
                stats.generatedTokens >= maxTokens && !stats.stopped && !stats.stopSequenceMatched
            // docs/59 A-2: a measured attempt keeps the engine's own numbers; an engine that
            // reports none leaves the field null and the UI says "not measured".
            val attemptStats = stats?.asAttemptStats()
            update(assistantId) {
                it.copy(
                    streaming = false,
                    sources = sources,
                    citations = provenance.citations,
                    citationNumbers = provenance.numbers,
                    citationsRetrieved = provenance.retrieved,
                    truncated = truncated,
                    stats = attemptStats,
                    // docs/58 W3: a retried answer names the model that produced it, so the
                    // provenance label survives a later switch and travels into exports. The
                    // loaded model's own display name is the label; engine.displayName is the
                    // backend name ("llama.cpp"), which would name the wrong thing. Ordinary
                    // answers keep null, preserving every pre-1.6 transcript and its tests.
                    modelName = if (it.previousAttempt != null) {
                        val modelLabel = (engine.status.value as? EngineStatus.Ready)?.label
                            ?.takeIf { name -> name.isNotBlank() }
                        (modelLabel ?: engine.displayName).takeIf { name -> name.isNotBlank() }
                    } else {
                        it.modelName
                    },
                )
            }
            // P1-08: a replacement answer is final now, so the undo window closes.
            clearRegenerateUndo()
            if (stats != null && stats.tokensPerSecond > 0.0) {
                clockState.recordEngineStats(stats, text)
            } else {
                clockState.recordSpeed(text, startedAt)
            }
        }
        streaming = false
        endStage()
        resetTurnTiming()
        persist()
    }

    // ---- P0-6 streaming clock: state and maths in ChatTurnClock (2.9 step 11) -------------------

    /** Starts the clock for one turn; the wait line's elapsed counts from here. */
    private fun beginTurn() = clockState.beginTurn()

    /** Clears the live timing of a turn that is no longer running. */
    private fun resetTurnTiming() = clockState.resetTurnTiming()

    private fun beginStage(next: Stage) = clockState.beginStage(next)

    private fun endStage() = clockState.endStage()

    /** P0-6: live generation speed while a stream runs; the settled number comes from [ChatTurnClock.recordSpeed]. */
    fun liveSpeed(): Float? = clockState.liveSpeed()

    /** P0-6: rough seconds left, from the last answer's length and the current generation speed. */
    fun etaSeconds(): Int? = clockState.etaSeconds()

    private fun update(id: Long, transform: (Item.Assistant) -> Item.Assistant) {
        val index = items.indexOfFirst { it.id == id }
        if (index >= 0) {
            val current = items[index] as? Item.Assistant ?: return
            val next = transform(current)
            // P0-3 invariant: once a turn has settled it can never be blank and non-failed. A path
            // that forgets to set a reason would otherwise leave a dead empty bubble with no action.
            items[index] = if (!next.streaming && !next.failed && !next.stopped &&
                !next.waitingForModel && next.text.isBlank()
            ) {
                next.copy(failed = true, failureReason = NO_OUTPUT)
            } else {
                next
            }
        }
    }

    /**
     * P1-08: puts the answer a regenerate replaced back in place, removing the failed/stopped/blank
     * replacement first. No-op while a stream runs (the replacement is still the answer on screen).
     */
    fun undoRegenerate() {
        if (streaming) return
        val undo = regenerateUndo ?: return
        val tail = items.lastOrNull() as? Item.Assistant
        if (tail != null && !tail.streaming &&
            (tail.failed || tail.stopped || tail.waitingForModel || tail.text.isBlank())
        ) {
            items.remove(tail)
        }
        val index = undo.index.coerceIn(0, items.size)
        items.add(index, undo.item)
        clearRegenerateUndo()
        persist()
    }

    /**
     * P1-12: the saved conversation ends with a question and no answer (the process died mid-answer).
     * Re-runs that question instead of leaving a transcript that looks answered but is not.
     */
    fun retryInterrupted(callerScope: CoroutineScope) {
        if (streaming) return
        if (engine.status.value is EngineStatus.OnHold) {
            loadHeldModel(callerScope, thenRetry = true)
            return
        }
        val lastUser = items.lastOrNull() as? Item.User
        interruptedTurn = false
        if (lastUser == null) return
        // history() holds the question itself; drop it so it travels as the prompt, not twice.
        dispatch(lastUser, history().dropLast(1), callerScope)
    }

    /** P1-12: a restored transcript that ends on a question lost its answer before it was saved. */
    private fun detectInterruptedTurn() {
        interruptedTurn = items.lastOrNull() is Item.User
    }

    private fun clearRegenerateUndo() {
        regenerateUndo = null
        canUndoRegenerate = false
    }

    /** P1-08: the replaced answer and the slot it occupied, for an in-place restore. */
    private data class RegenerateUndo(val item: Item.Assistant, val index: Int)

    companion object {
        /** The saver's key for the one unnamed transcript, used when no library is composed. */
        internal const val SINGLE_CHAT_ID = "single"

        /** UI-5: warn below this, and stop warning only above the higher mark. */
        private const val LOW_SPACE_BYTES = 200_000_000L
        private const val ENOUGH_SPACE_BYTES = 300_000_000L

        /** Prompt-meter reserve when no request is in flight. */
        private const val DEFAULT_ANSWER_RESERVE = 512

        /** P1-10: the [n] marker the prompt asked the model to use; same shape as the RAG parser. */
        private val CITATION_MARKER = Regex("\\[([0-9]{1,2})]")

        /** P1-10: the same per-answer citation ceiling the RAG parser applies. */
        private const val MAX_CITATIONS = 8

        /**
         * P1-09: model-facing instruction for "continue" (not UI copy). The partial answer travels
         * as the assistant's own last turn, so the model writes only the continuation.
         */
        private const val CONTINUATION_PROMPT =
            "Continue the previous answer exactly where it stopped. Do not repeat the text already written; write only the continuation."

        /** P0-8: model-facing Arabic-only instruction (device-proven: this wording flips the answer). */
        private const val ARABIC_ONLY_PROMPT = "أجب بالعربية فقط."

        /** Estimated prefill ceiling of the numbered-source block (see [RagLimits]). */
        private val RAG_CONTEXT_TOKENS: Int =
            app.sirrak.core.runtime.TokenEstimate.tokens(
                "x".repeat(RagLimits.Default.contextMaxChars),
            )

        /** Engine had no loaded model when the user sent a message. */
        const val NO_MODEL = EngineReasons.NO_MODEL

        /**
         * P0-3: the question (with its attachments) cannot fit the model's context window even after
         * history is dropped. The engine emits this typed reason too; the value is shared with it.
         */
        const val PROMPT_TOO_LONG = EngineReasons.PROMPT_TOO_LONG

        /** The engine could not build/tokenize the prompt for this model's template. */
        const val PROMPT_FORMAT_FAILED = EngineReasons.PROMPT_FORMAT_FAILED

        /** The model failed to load; distinct from "no model chosen at all". */
        const val LOAD_FAILED = EngineReasons.LOAD_FAILED
        const val MODEL_ON_HOLD = EngineReasons.MODEL_ON_HOLD

        /** Generation produced no text before stopping/failing. */
        const val NO_OUTPUT = EngineReasons.NO_OUTPUT

        /** The user explicitly stopped the turn. */
        const val STOPPED = EngineReasons.STOPPED

        /** Retrieval found no source in the conversation's document scope (M8). */
        const val RAG_NO_SOURCES = EngineReasons.RAG_NO_SOURCES
        const val PROCESS_LOST = EngineReasons.PROCESS_LOST

        /** docs/58 W3: the chosen model is not offered by the picker (refused or unmeasured). */
        const val RETRY_NOT_ALLOWED = "retry_not_allowed"

        /** docs/58 W3: loading the other model failed; the old answer was kept. */
        const val RETRY_SWITCH_FAILED = "retry_switch_failed"

        /** docs/58 W3: the other model answered nothing or failed; the old answer was restored. */
        const val RETRY_FAILED = "retry_failed"
    }
}

/**
 * 3.2: why [ChatStore.editAndResend] produced no new request. The UI maps each value to one
 * localised sentence, so a refused edit always says why instead of being a dead tap.
 */
enum class EditResendRejection {
    /** An answer is streaming; the transcript must settle before an earlier question can be redone. */
    BUSY,

    /** The edited text is blank; an empty question is never sent. */
    BLANK,

    /** The item id does not name a question in the transcript on screen. */
    NOT_FOUND,

    /** The question carries attachments; they cannot be safely re-sent yet. */
    ATTACHMENTS,
}

/** Outcome of [ChatStore.editAndResend]. */
sealed interface EditResendResult {
    /** The transcript was truncated and the edited question is on its way through [ChatStore.send]'s path. */
    data object Sent : EditResendResult
    data class Rejected(val reason: EditResendRejection) : EditResendResult
}
