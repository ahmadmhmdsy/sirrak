package app.sirrak.feature.chat

import app.sirrak.core.runtime.ChatTurn
import app.sirrak.core.runtime.ContentRepository
import app.sirrak.core.runtime.ConversationStore
import app.sirrak.core.runtime.DemoReply
import app.sirrak.core.runtime.EngineChunk
import app.sirrak.core.runtime.EngineReasons
import app.sirrak.core.runtime.EngineStatus
import app.sirrak.core.runtime.InferenceEngine
import app.sirrak.core.runtime.ModelInfo
import app.sirrak.core.runtime.Role
import app.sirrak.core.runtime.Suggestion
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2.9 (UI-7): a model process loss is its own notice. With answer text the text is saved as a
 * stopped partial and «متابعة» reloads the model then resumes it; without text the notice says the
 * model stopped before it began and «أعد السؤال» reloads and asks again. The notice never depends
 * on the old generic engine-failure copy.
 */
class ChatStoreProcessLostTest {

    private class ScriptedEngine(
        initial: EngineStatus,
        private val script: (call: Int, prompt: String, history: List<ChatTurn>) -> List<EngineChunk>,
    ) : InferenceEngine {
        override val id = "fake"
        override val displayName = "Fake"
        override val status = MutableStateFlow(initial)
        var calls = 0
            private set
        var lastPrompt: String? = null
            private set
        var lastHistory: List<ChatTurn> = emptyList()
            private set

        override fun stream(prompt: String, history: List<ChatTurn>): Flow<EngineChunk> = flow {
            calls++
            lastPrompt = prompt
            lastHistory = history
            script(calls, prompt, history).forEach { emit(it) }
        }

        override fun stop() = Unit
    }

    private class FakeContent : ContentRepository {
        override fun suggestions(): List<Suggestion> = emptyList()
        override fun models(): List<ModelInfo> = emptyList()
        override fun demoReply(prompt: String): DemoReply = DemoReply(emptyList(), emptyList())
    }

    private class FakeConversation(initial: List<ChatTurn> = emptyList()) : ConversationStore {
        var turns: List<ChatTurn> = initial
        override fun load(): List<ChatTurn> = turns
        override fun save(turns: List<ChatTurn>) {
            this.turns = turns
        }
        override fun clear() {
            turns = emptyList()
        }
    }

    private class FakeRetryHost(
        private val engine: ScriptedEngine,
        private val loadedModel: String? = "Qwen",
    ) : RetryModelHost {
        var loadCalls = 0
        override fun candidates(): List<RetryCandidate> = emptyList()
        override fun currentModelId(): String? = (engine.status.value as? EngineStatus.Ready)?.label
        override suspend fun switchTo(modelId: String): Boolean = false
        override suspend fun switchBack(modelId: String): Boolean = false
        override suspend fun loadSelected(): Boolean {
            loadCalls++
            if (loadedModel == null) return false
            engine.status.value = EngineStatus.Ready(loadedModel)
            return true
        }
    }

    private suspend fun ChatStore.awaitIdle() {
        withTimeout(3_000) { while (streaming) yield() }
    }

    private suspend fun ChatStore.awaitRendered(predicate: (ChatStore.Item.Assistant) -> Boolean) {
        withTimeout(3_000) {
            while (true) {
                val last = items.lastOrNull() as? ChatStore.Item.Assistant
                if (last != null && predicate(last)) break
                yield()
            }
        }
    }

    @Test
    fun `a process loss after partial text shows the saved-text notice and saves a stopped partial`() =
        runBlocking {
            val conversation = FakeConversation()
            val engine = ScriptedEngine(EngineStatus.Ready("Qwen")) { _, _, _ ->
                listOf(
                    EngineChunk.Delta("جزء"),
                    EngineChunk.Failed(EngineReasons.PROCESS_LOST),
                )
            }
            val store = ChatStore(engine, FakeContent(), conversation = conversation)

            store.send("سؤال", this)
            store.awaitIdle()

            assertEquals(ChatStore.ProcessLost(partialSaved = true, recovering = false), store.processLost)
            val assistant = store.items.last() as ChatStore.Item.Assistant
            assertTrue(assistant.failed)
            assertEquals(EngineReasons.PROCESS_LOST, assistant.failureReason)
            assertEquals("جزء", assistant.text)
            val expected = listOf(
                ChatTurn(Role.USER, "سؤال"),
                ChatTurn(Role.ASSISTANT, "جزء", stopped = true),
            )
            assertEquals("the partial text must be on disk, marked incomplete", expected, conversation.turns)

            // Reopening the saved conversation brings the partial back as a stopped answer.
            val reopened = ChatStore(
                ScriptedEngine(EngineStatus.Unloaded) { _, _, _ -> emptyList() },
                FakeContent(),
                conversation = FakeConversation(expected),
            )
            assertNull("a saved partial is not a live process loss on reopen", reopened.processLost)
            val restored = reopened.items.last() as ChatStore.Item.Assistant
            assertEquals("جزء", restored.text)
            assertTrue(restored.stopped)
            assertFalse(restored.failed)
        }

    @Test
    fun `a process loss before any text shows the before-answer notice and saves only the question`() =
        runBlocking {
            val conversation = FakeConversation()
            val engine = ScriptedEngine(EngineStatus.Ready("Qwen")) { _, _, _ ->
                listOf(EngineChunk.Failed(EngineReasons.PROCESS_LOST))
            }
            val store = ChatStore(engine, FakeContent(), conversation = conversation)

            store.send("سؤال", this)
            store.awaitIdle()

            assertEquals(ChatStore.ProcessLost(partialSaved = false, recovering = false), store.processLost)
            val assistant = store.items.last() as ChatStore.Item.Assistant
            assertTrue(assistant.failed)
            assertEquals(EngineReasons.PROCESS_LOST, assistant.failureReason)
            assertTrue(assistant.text.isEmpty())
            assertEquals(listOf(ChatTurn(Role.USER, "سؤال")), conversation.turns)
        }

    @Test
    fun `continue reloads the model and resumes the saved partial in the same answer`() = runBlocking {
        val conversation = FakeConversation()
        val engine = ScriptedEngine(EngineStatus.Ready("Qwen")) { call, _, _ ->
            if (call == 1) {
                listOf(
                    EngineChunk.Delta("جزء"),
                    EngineChunk.Failed(EngineReasons.PROCESS_LOST),
                )
            } else {
                listOf(
                    EngineChunk.Delta(" البقيّة"),
                    EngineChunk.Completed(emptyList()),
                )
            }
        }
        val host = FakeRetryHost(engine)
        val store = ChatStore(engine, FakeContent(), conversation = conversation, retryHost = host)

        store.send("سؤال", this)
        store.awaitIdle()
        assertEquals(1, engine.calls)

        store.continueAfterProcessLoss(this)
        store.awaitRendered { it.text == "جزء البقيّة" && !it.streaming }

        assertEquals(1, host.loadCalls)
        assertEquals(2, engine.calls)
        assertNull(store.processLost)
        val final = store.items.last() as ChatStore.Item.Assistant
        assertEquals("جزء البقيّة", final.text)
        assertFalse(final.failed)
        assertFalse(final.stopped)
        // The saved partial travelled as the model's own last turn, so it continues rather than repeats.
        val lastContext = engine.lastHistory.last()
        assertEquals(Role.ASSISTANT, lastContext.role)
        assertEquals("جزء", lastContext.text)
        assertTrue(lastContext.stopped)
        assertTrue(engine.lastPrompt != "سؤال")
        val settled = conversation.turns.last()
        assertEquals("جزء البقيّة", settled.text)
    }

    @Test
    fun `ask again reloads the model and re-asks the question without duplicating the user turn`() =
        runBlocking {
            val conversation = FakeConversation()
            // The engine is already Failed(PROCESS_LOST) when the user sends: no stream ran, the
            // model process died while idle. Asking again must reload first and then answer.
            val engine = ScriptedEngine(EngineStatus.Failed(EngineReasons.PROCESS_LOST)) { _, _, _ ->
                listOf(
                    EngineChunk.Delta("جواب"),
                    EngineChunk.Completed(emptyList()),
                )
            }
            val host = FakeRetryHost(engine)
            val store = ChatStore(engine, FakeContent(), conversation = conversation, retryHost = host)

            store.send("سؤال", this)
            store.awaitIdle()
            assertEquals(ChatStore.ProcessLost(partialSaved = false), store.processLost)
            assertEquals(listOf(ChatTurn(Role.USER, "سؤال")), conversation.turns)

            store.askAgainAfterProcessLoss(this)
            store.awaitRendered { it.text == "جواب" && !it.streaming }

            assertNull(store.processLost)
            assertEquals(1, host.loadCalls)
            val users = store.items.filterIsInstance<ChatStore.Item.User>()
            assertEquals(1, users.size)
            val final = store.items.last() as ChatStore.Item.Assistant
            assertFalse(final.failed)
            assertEquals("جواب", final.text)
            assertEquals(
                listOf(ChatTurn(Role.USER, "سؤال"), ChatTurn(Role.ASSISTANT, "جواب")),
                conversation.turns,
            )
        }

    @Test
    fun `a failed reload keeps the notice and invites the action again`() = runBlocking {
        val conversation = FakeConversation()
        val engine = ScriptedEngine(EngineStatus.Failed(EngineReasons.PROCESS_LOST)) { _, _, _ -> emptyList() }
        val host = FakeRetryHost(engine, loadedModel = null)
        val store = ChatStore(engine, FakeContent(), conversation = conversation, retryHost = host)

        store.send("سؤال", this)
        store.awaitIdle()
        assertEquals(ChatStore.ProcessLost(partialSaved = false), store.processLost)

        store.askAgainAfterProcessLoss(this)
        withTimeout(3_000) {
            while (store.processLost?.recovering != false || host.loadCalls == 0) yield()
        }

        assertEquals(1, host.loadCalls)
        assertEquals("the notice must stay when the model could not be reloaded", ChatStore.ProcessLost(partialSaved = false), store.processLost)
        assertEquals(listOf(ChatTurn(Role.USER, "سؤال")), conversation.turns)
        assertEquals(0, engine.calls)
    }
}
