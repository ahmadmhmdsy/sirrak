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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * docs/50 row 5 (one stop semantic): a user stop and a lost answer are two different events, and the
 * transcript must never read as if the app claimed an interruption that did not happen.
 *
 * The durable shape is the constraint. ChatStore keeps neither a failed nor a still-waiting answer,
 * and a stop before the first token turns the assistant item into a failed/STOPPED blank turn; after a
 * reopen that conversation ends on the question — the same shape as a process death mid-answer and as
 * an imported file that ends on a user turn. The tests below lock that shape so the neutral recovery
 * copy (answer_interrupted) is not mistaken for a claim about which of the three happened, and they
 * prove that a partial answer the user stopped keeps its own stopped bubble and never raises the strip.
 */
class ChatStoreAnswerLossSemanticsTest {

    private class ScriptedEngine(
        private val script: List<List<EngineChunk>>,
    ) : InferenceEngine {
        override val id = "scripted"
        override val displayName = "Scripted"
        override val status = MutableStateFlow<EngineStatus>(EngineStatus.Ready("Qwen"))
        var streamCalls = 0

        override fun stream(prompt: String, history: List<ChatTurn>): Flow<EngineChunk> = flow {
            val chunks = script.getOrElse(streamCalls) { script.last() }
            streamCalls++
            chunks.forEach { emit(it) }
        }

        override fun stop() = Unit
    }

    /** Emits nothing and never completes on its own, so a stop lands before the first token. */
    private class SilentEngine : InferenceEngine {
        override val id = "silent"
        override val displayName = "Silent"
        override val status = MutableStateFlow<EngineStatus>(EngineStatus.Ready("Qwen"))
        private val gate = CompletableDeferred<Unit>()

        override fun stream(prompt: String, history: List<ChatTurn>): Flow<EngineChunk> = flow {
            gate.await()
        }

        override fun stop() {
            gate.complete(Unit)
        }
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

    private suspend fun ChatStore.awaitIdle() {
        while (streaming) yield()
    }

    private fun answered() = ScriptedEngine(
        listOf(listOf(EngineChunk.Delta("جواب"), EngineChunk.Completed(emptyList()))),
    )

    @Test
    fun `a stored question with no stored answer is the shape the recovery strip reports`() = runBlocking {
        val conversation = FakeConversation(listOf(ChatTurn(Role.USER, "سؤال بلا جواب")))
        val store = ChatStore(answered(), FakeContent(), conversation = conversation)

        assertTrue("a question with no saved answer must stay recoverable", store.interruptedTurn)
    }

    @Test
    fun `a restored answer the user stopped keeps its stopped bubble, not the recovery strip`() = runBlocking {
        val conversation = FakeConversation(
            listOf(
                ChatTurn(Role.USER, "سؤال"),
                ChatTurn(Role.ASSISTANT, "جزء من الجواب", stopped = true),
            ),
        )
        val store = ChatStore(answered(), FakeContent(), conversation = conversation)

        assertFalse("a stopped partial is saved content, so it is not a missing answer", store.interruptedTurn)
        val last = store.items.last() as ChatStore.Item.Assistant
        assertTrue("the partial answer reopens as stopped, with its own continue copy", last.stopped)
        assertFalse(last.failed)
    }

    @Test
    fun `a stop before the first token is a user stop in session and a question without an answer after a reopen`() = runBlocking {
        val conversation = FakeConversation()
        val store = ChatStore(SilentEngine(), FakeContent(), conversation = conversation)

        store.send("سؤال", this)
        while (store.items.size < 2) yield()
        store.stop()
        store.awaitIdle()

        val stopped = store.items.last() as ChatStore.Item.Assistant
        assertTrue("the in-session sentence is «أوقفت الإجابة.» and is driven by this state", stopped.failed)
        assertEquals(EngineReasons.STOPPED, stopped.failureReason)
        assertTrue(stopped.text.isBlank())
        assertFalse("a live user stop is not a recovery case", store.interruptedTurn)

        // The durable transcript keeps only the question: the stopped blank answer is not a turn.
        assertEquals(listOf(ChatTurn(Role.USER, "سؤال")), conversation.turns)

        // Reopening that transcript is the same shape as a lost answer, which is exactly why the
        // recovery sentence claims only "saved without an answer" and never «انقطعت».
        val reopened = ChatStore(answered(), FakeContent(), conversation = FakeConversation(conversation.turns))
        assertTrue(reopened.interruptedTurn)

        reopened.retryInterrupted(this)
        reopened.awaitIdle()
        assertFalse(reopened.interruptedTurn)
        assertEquals("جواب", (reopened.items.last() as ChatStore.Item.Assistant).text)
    }
}
