package app.sirrak.feature.chat

import app.sirrak.core.runtime.ChatTurn
import app.sirrak.core.runtime.ContentRepository
import app.sirrak.core.runtime.Conversation
import app.sirrak.core.runtime.ConversationLibrary
import app.sirrak.core.runtime.ConversationSummary
import app.sirrak.core.runtime.ConversationTitles
import app.sirrak.core.runtime.DemoReply
import app.sirrak.core.runtime.EngineChunk
import app.sirrak.core.runtime.EngineStatus
import app.sirrak.core.runtime.GenerationOptions
import app.sirrak.core.runtime.GenerationOverrides
import app.sirrak.core.runtime.GenerationParams
import app.sirrak.core.runtime.GenerationSettingsProvider
import app.sirrak.core.runtime.InferenceEngine
import app.sirrak.core.runtime.ModelInfo
import app.sirrak.core.runtime.Role
import app.sirrak.core.runtime.Suggestion
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * M6 reading-surface budgets: the prompt meter, approximate output speed and the per-conversation
 * layers (system prompt + generation overrides) that must win over the global ones.
 */
class ChatStoreBudgetTest {

    private class RecordingEngine(
        private val answer: String = "جواب",
        private val onBeforeCompleted: () -> Unit = {},
    ) : InferenceEngine {
        var lastOptions: GenerationOptions? = null
        var invocations = 0
        override val id = "fake"
        override val displayName = "Fake"
        override val status = MutableStateFlow<EngineStatus>(EngineStatus.Ready("Qwen"))

        /** AC-2: what a real engine reports after loading; null keeps the config fallback. */
        var loadedContext: Int? = null
        override val loadedContextTokens: Int? get() = loadedContext

        override fun stream(prompt: String, history: List<ChatTurn>): Flow<EngineChunk> =
            stream(prompt, history, GenerationOptions())

        override fun stream(prompt: String, history: List<ChatTurn>, options: GenerationOptions): Flow<EngineChunk> {
            invocations++
            lastOptions = options
            return flow {
                emit(EngineChunk.Delta(answer))
                onBeforeCompleted()
                emit(EngineChunk.Completed(emptyList()))
            }
        }
    }

    private class FakeContent : ContentRepository {
        override fun suggestions(): List<Suggestion> = emptyList()
        override fun models(): List<ModelInfo> = emptyList()
        override fun demoReply(prompt: String): DemoReply = DemoReply(emptyList(), emptyList())
    }

    private class FakeLibrary : ConversationLibrary {
        val conversations = LinkedHashMap<String, Conversation>()
        var active: String? = null
        private var next = 0
        private var clock = 1_000L

        override fun list(): List<ConversationSummary> = conversations.values
            .sortedByDescending { it.updatedAt }
            .map {
                ConversationSummary(
                    id = it.id,
                    title = it.title,
                    preview = "",
                    messageCount = it.turns.size,
                    updatedAt = it.updatedAt,
                    derivedTitle = ConversationTitles.derive(it.turns),
                )
            }

        override fun find(id: String): Conversation? = conversations[id]

        override fun create(title: String?): Conversation {
            val conversation = Conversation(
                id = "id-" + next++,
                title = title,
                createdAt = clock++,
                updatedAt = clock++,
            )
            conversations[conversation.id] = conversation
            return conversation
        }

        override fun save(conversation: Conversation): Boolean {
            if (!conversations.containsKey(conversation.id)) return false
            conversations[conversation.id] = conversation.copy(updatedAt = clock++)
            return true
        }

        override fun rename(id: String, title: String?): Boolean {
            val conversation = conversations[id] ?: return false
            conversations[id] = conversation.copy(title = title?.trim()?.ifBlank { null })
            return true
        }

        override fun delete(id: String): Boolean {
            if (conversations.remove(id) == null) return false
            if (active == id) active = list().firstOrNull()?.id
            return true
        }

        override fun activeId(): String? = active

        override fun setActiveId(id: String?): Boolean {
            if (id != null && !conversations.containsKey(id)) return false
            active = id
            return true
        }

        fun seed(
            id: String,
            turns: List<ChatTurn> = emptyList(),
            updatedAt: Long = 1_000L,
            systemPrompt: String? = null,
            overrides: GenerationOverrides? = null,
        ): Conversation {
            val conversation = Conversation(
                id = id,
                title = null,
                createdAt = updatedAt,
                updatedAt = updatedAt,
                turns = turns,
                systemPrompt = systemPrompt,
                overrides = overrides,
            )
            conversations[id] = conversation
            return conversation
        }
    }

    private val global = GenerationSettingsProvider {
        GenerationOptions(params = GenerationParams(temperature = 0.9f), systemPrompt = "global prompt")
    }

    @Test
    fun `the prompt meter reports the estimate against the context window`() {
        val library = FakeLibrary()
        library.seed("one", listOf(ChatTurn(Role.USER, "a".repeat(8_000))), updatedAt = 1_000L)
        library.active = "one"

        val store = ChatStore(RecordingEngine(), FakeContent(), conversations = library, contextTokens = 2_048)

        assertEquals(2_048, store.tokenBudget.contextTokens)
        assertEquals(1_536, store.tokenBudget.promptBudget)
        assertTrue(store.tokenBudget.overflow)
    }

    @Test
    fun `a fresh conversation starts with an empty prompt meter`() {
        val store = ChatStore(RecordingEngine(), FakeContent(), conversations = FakeLibrary(), contextTokens = 2_048)

        assertEquals(0, store.tokenBudget.estimatedTokens)
        assertFalse(store.tokenBudget.overflow)
        assertFalse(store.tokenBudget.nearLimit)
    }

    @Test
    fun `conversation overrides win over the global generation layers`() = runBlocking {
        val library = FakeLibrary()
        library.seed(
            "one",
            turns = listOf(ChatTurn(Role.USER, "سؤال")),
            systemPrompt = "كن موجزاً",
            overrides = GenerationOverrides(temperature = 0.2f, stop = listOf("###")),
        )
        library.active = "one"
        val engine = RecordingEngine()
        val store = ChatStore(engine, FakeContent(), conversations = library, generationSettings = global)

        store.send("سؤال آخر", this)
        while (store.streaming) kotlinx.coroutines.yield()

        val options = engine.lastOptions!!
        assertEquals(0.2f, options.params.temperature, 0.0001f)
        assertEquals(listOf("###"), options.params.stop)
        assertEquals("كن موجزاً", options.systemPrompt)
        // Fields the conversation does not override still come from the global layer.
        assertEquals(0.95f, options.params.topP, 0.0001f)
    }

    @Test
    fun `without overrides the global layers reach the engine unchanged`() = runBlocking {
        val library = FakeLibrary()
        library.active = "id-0"
        val engine = RecordingEngine()
        val store = ChatStore(engine, FakeContent(), conversations = library, generationSettings = global)

        store.send("سؤال", this)
        while (store.streaming) kotlinx.coroutines.yield()

        val options = engine.lastOptions!!
        assertEquals(0.9f, options.params.temperature, 0.0001f)
        assertEquals("global prompt", options.systemPrompt)
    }

    @Test
    fun `a conversation override can be saved and read back`() = runBlocking {
        val library = FakeLibrary()
        val seeded = library.seed("one", listOf(ChatTurn(Role.USER, "سؤال")))
        library.active = "one"
        val store = ChatStore(RecordingEngine(), FakeContent(), conversations = library)

        assertEquals(
            SaveResult.Saved,
            store.updateConversationConfig(
                seeded.id,
                systemPrompt = "كن شاعراً",
                overrides = GenerationOverrides(stop = listOf("</s>")),
            ),
        )

        val saved = library.find(seeded.id)!!
        assertEquals("كن شاعراً", saved.systemPrompt)
        assertEquals(listOf("</s>"), saved.overrides!!.stop)
        assertEquals("كن شاعراً", store.loadConversation(seeded.id)!!.systemPrompt)
        assertEquals(SaveResult.Gone, store.updateConversationConfig("missing", systemPrompt = "x", overrides = null))
    }

    @Test
    fun `generated answers record approximate output speed`() = runBlocking {
        var now = 0L
        val answer = "a".repeat(400) // ~100 estimated tokens
        val engine = RecordingEngine(answer = answer, onBeforeCompleted = { now = 2_000L })
        val store = ChatStore(
            engine,
            FakeContent(),
            conversations = FakeLibrary(),
            clock = { now },
        )

        store.send("سؤال", this)
        while (store.streaming) kotlinx.coroutines.yield()

        assertEquals(50f, store.lastSpeed!!, 0.01f)
        assertEquals(100, store.lastCompletionTokens)
    }

    @Test
    fun `an oversized question fails the turn with a typed reason instead of a blank answer`() = runBlocking {
        val engine = RecordingEngine()
        val store = ChatStore(engine, FakeContent(), conversations = FakeLibrary(), contextTokens = 2_048)

        store.send("a".repeat(8_000), this)
        while (store.streaming) kotlinx.coroutines.yield()

        val turn = store.items.filterIsInstance<ChatStore.Item.Assistant>().single()
        assertTrue(turn.failed)
        assertEquals(ChatStore.PROMPT_TOO_LONG, turn.failureReason)
        assertFalse(turn.streaming)
        assertEquals(0, engine.invocations)

        // AC-2: the refusal carries the enforced budget, so the message can print the same two
        // numbers the meter shows instead of a hardcoded window size.
        val budget = turn.failedBudget!!
        assertEquals(2_048, budget.contextTokens)
        assertEquals(512, budget.reservedForAnswer)
        assertEquals(1_536, budget.promptBudget)
        assertEquals(store.tokenBudget.contextTokens, budget.contextTokens)
    }

    @Test
    fun `retrying an over-long prompt does not resend the identical prompt`() = runBlocking {
        val engine = RecordingEngine()
        val store = ChatStore(engine, FakeContent(), conversations = FakeLibrary(), contextTokens = 2_048)

        store.send("a".repeat(8_000), this)
        while (store.streaming) kotlinx.coroutines.yield()
        assertEquals(0, engine.invocations)

        // AC-2: the old retry re-sent the identical prompt and looped. The store now refuses that
        // path; the surface offers a new chat or the trim action instead.
        store.retry(this)
        while (store.streaming) kotlinx.coroutines.yield()
        assertEquals(0, engine.invocations)
    }

    @Test
    fun `a short hello completes under the shipped context window`() = runBlocking {
        val engine = RecordingEngine(answer = "Hello! How can I help?")
        val store = ChatStore(engine, FakeContent(), conversations = FakeLibrary(), contextTokens = 2_048)

        store.send("Hello", this)
        while (store.streaming) kotlinx.coroutines.yield()

        val turn = store.items.filterIsInstance<ChatStore.Item.Assistant>().single()
        assertFalse(turn.failed)
        assertEquals("Hello! How can I help?", turn.text)
        assertEquals(1, engine.invocations)
    }

    @Test
    fun `the budget follows the context the loaded engine reports`() {
        val engine = RecordingEngine().apply { loadedContext = 512 }
        val store = ChatStore(engine, FakeContent(), conversations = FakeLibrary(), contextTokens = 2_048)

        // AC-2: a per-model context choice is enforced by the engine; the meter must not keep
        // showing app.json's 2048 after that choice.
        assertEquals(512, store.tokenBudget.contextTokens)
        assertEquals(512, store.tokenBudget.reservedForAnswer)
        assertEquals(0, store.tokenBudget.promptBudget)
    }

    @Test
    fun `retry is unavailable until a model is ready`() = runBlocking {
        val engine = RecordingEngine()
        engine.status.value = EngineStatus.Unloaded
        val store = ChatStore(engine, FakeContent(), conversations = FakeLibrary(), contextTokens = 2_048)

        // A fresh install sends into no model and gets the typed no-model failure, not a retry loop.
        store.send("Hello", this)
        while (store.streaming) kotlinx.coroutines.yield()

        val failure = store.items.filterIsInstance<ChatStore.Item.Assistant>().single()
        assertTrue(failure.failed)
        assertEquals(ChatStore.NO_MODEL, failure.failureReason)
        assertEquals(0, engine.invocations)

        // AC-4/M3: retry from Unloaded is refused at the store, so the old dead end cannot re-enter it.
        store.retry(this)
        while (store.streaming) kotlinx.coroutines.yield()
        assertEquals(0, engine.invocations)
        assertEquals(1, store.items.count { it is ChatStore.Item.Assistant })

        // Once a model is Ready the same retry is legal and answers.
        engine.status.value = EngineStatus.Ready("Qwen")
        store.retry(this)
        while (store.streaming) kotlinx.coroutines.yield()
        assertEquals(1, engine.invocations)
        assertFalse(store.items.filterIsInstance<ChatStore.Item.Assistant>().single().failed)
    }
}
