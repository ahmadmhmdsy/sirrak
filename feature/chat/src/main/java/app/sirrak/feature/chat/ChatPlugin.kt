package app.sirrak.feature.chat

import app.sirrak.core.runtime.AppLanguage
import app.sirrak.core.runtime.AppNavigator
import app.sirrak.core.runtime.AttachmentStore
import app.sirrak.core.runtime.ContentRepository
import app.sirrak.core.runtime.ContextWindowProvider
import app.sirrak.core.runtime.ConversationLibrary
import app.sirrak.core.runtime.ConversationRecovery
import app.sirrak.core.runtime.Destination
import app.sirrak.core.runtime.GenerationContinuation
import app.sirrak.core.runtime.GenerationSettingsProvider
import app.sirrak.core.runtime.ImagePreparer
import app.sirrak.core.runtime.InferenceEngine
import app.sirrak.core.runtime.InstalledModel
import app.sirrak.core.runtime.NavIcon
import app.sirrak.core.runtime.Plugin
import app.sirrak.core.runtime.PluginScope
import app.sirrak.core.runtime.PromptPreset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.StateFlow

/**
 * Chat as a feature plugin: one destination, six service dependencies, one optional store, no
 * knowledge of the host.
 *
 * [attachments] is deliberately not in [requires]: a composition that has not registered an
 * [AttachmentStore] still gets a working text-only chat, and only the attach flow is unavailable. When
 * it is present, the store owns the bytes and this plugin only passes the handle to [ChatStore].
 */
class ChatPlugin(
    private val attachments: AttachmentStore? = null,
    /** Optional M8 document grounding; null keeps the feature exactly as it was before M8. */
    private val rag: app.sirrak.core.rag.RagService? = null,
    /**
     * Optional M9 image preparation. The feature module owns no Android bitmap code; the host injects
     * the platform implementation and tests inject a fake, so vision stays a composition line.
     */
    private val imagePreparer: ImagePreparer? = null,
    /**
     * M10: a plugin-to-composer text channel. The host owns the instance and hands the same one to
     * the voice feature, so dictation appends here without either feature depending on the other.
     */
    private val composerTextRequests: app.sirrak.core.runtime.ComposerTextRequests? = null,
    /**
     * 1.9 T6: text that arrives from outside (share sheet) and "new chat" requests (quick-settings
     * tile). The Activity fills it before the shell composes; this plugin only drains it.
     */
    private val sharedIntake: app.sirrak.core.runtime.SharedIntake? = null,
    /**
     * docs/58 W3: the host that can move the engine between installed models. Null keeps the store
     * exactly as before (no retry action), so previews and hosts without model control still build.
     */
    private val retryHost: RetryModelHost? = null,
    /**
     * 1.8 W1: the host-owned media shelf, so a Temporary document imported for a chat dies with it and
     * a Keep document stays in the Library. Null keeps tests and previews on the shared-library path.
     */
    private val conversationMedia: ConversationMediaGateway? = null,
    /**
     * 1.8 personas: the curated content records (greeting, suggested questions, model hint). Empty
     * keeps the composer exactly as before, so tests and hosts without content stay source-compatible.
     */
    private val promptPresets: List<PromptPreset> = emptyList(),
    /** App language, so a persona's prompt/greeting resolves to the reader's language. */
    private val language: StateFlow<AppLanguage>? = null,
    /**
     * 2.0 B1: the host's bounded-continuation seam. The host keeps the same instance and observes it
     * from the Activity; null keeps previews and hosts without the service exactly as before.
     */
    private val continuation: GenerationContinuation? = null,
    /** 2.7.1: bytes the app can still write, null when unknown. Null keeps the low-space line away. */
    private val freeBytes: (() -> Long?)? = null,
    /** 2.7.1: the host's local diagnostics; called off the main thread when a chat write fails. */
    private val onSaveFailure: (Exception) -> Unit = {},
    /** 2.7.1 (UI-2, D-2): the host's selected model, so "Get a model" shows only when none is. */
    private val selectedModel: StateFlow<InstalledModel?>? = null,
) : Plugin {
    override val id: String = "chat"

    override val requires: List<Class<*>> = listOf(
        InferenceEngine::class.java,
        ContentRepository::class.java,
        ConversationLibrary::class.java,
        ConversationRecovery::class.java,
        ContextWindowProvider::class.java,
        AppNavigator::class.java,
        GenerationSettingsProvider::class.java,
    )

    override fun install(scope: PluginScope) {
        val engine = scope.service(InferenceEngine::class.java)
        val content = scope.service(ContentRepository::class.java)
        val conversations = scope.service(ConversationLibrary::class.java)
        val contextWindow = scope.service(ContextWindowProvider::class.java)
        val navigator = scope.service(AppNavigator::class.java)
        val generationSettings = scope.service(GenerationSettingsProvider::class.java)
        // The conversation outlives the screen: leaving the tab or recreating the Activity must not
        // throw away a streaming answer, so the store streams on an app-owned scope.
        val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val store = ChatStore(
            engine = engine,
            library = content,
            appScope = appScope,
            generationSettings = generationSettings,
            conversations = conversations,
            contextTokens = contextWindow.contextTokens(),
            // AC-2: the store asks the provider on every budget computation, so a per-model context
            // choice (or a loaded engine that reports its enforced window) is not frozen at startup.
            contextWindow = contextWindow,
            attachments = attachments,
            imagePreparer = imagePreparer,
            rag = rag,
            // C3-O1: app launch is the one moment leftovers from a previous session can be seen
            // before the library lists them; the pass is not repeated on every store construction.
            pruneLeftovers = true,
            // docs/58 W3: only the host can move the engine, and only when it composes one.
            retryHost = retryHost,
            // 1.8 W1: conversation-owned documents; null on hosts without a media shelf.
            conversationMedia = conversationMedia,
            // 1.8 personas: content, not code.
            promptPresets = promptPresets,
            language = language,
            // 2.0 B1: the store reports streaming here; the Activity owns the service lifecycle.
            continuation = continuation,
            recovery = scope.service(ConversationRecovery::class.java),
            freeBytes = freeBytes,
            onSaveFailure = onSaveFailure,
            selectedModelFlow = selectedModel,
        )
        // Dispose by stopping the stream, not by wiping the transcript: the active conversation is
        // persisted and its file survives; only an explicit delete from the library removes history.
        scope.effect { appScope.cancel(); store.stop() }
        scope.destination(
            Destination(
                id = "chat",
                labelRes = R.string.nav_chat,
                icon = NavIcon.CHAT,
                order = 0,
                content = {
                    ChatScreen(
                        store = store,
                        sharedIntake = sharedIntake,
                        onOpenSettings = { navigator.select("settings") },
                        // P0-2: model management lives in Library → Models, so the no-model /
                        // load-failed CTA opens the screen that can actually fix it.
                        onOpenModels = { navigator.select("library") },
                        composerTextRequests = composerTextRequests,
                    )
                },
            ),
        )
    }
}
