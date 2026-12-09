package app.sirrak.feature.chat

import app.sirrak.core.runtime.ChatTurn
import app.sirrak.core.runtime.ContentRepository
import app.sirrak.core.runtime.DemoReply
import app.sirrak.core.runtime.EngineChunk
import app.sirrak.core.runtime.EngineStatus
import app.sirrak.core.runtime.GenerationContinuation
import app.sirrak.core.runtime.InferenceEngine
import app.sirrak.core.runtime.ModelInfo
import app.sirrak.core.runtime.Suggestion
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2.0 B1: the continuation seam is the host's only view of a streaming answer, and its Stop action
 * must go through the same path as the on-screen Stop button. The host service itself is Android
 * code and is exercised on the emulator; these tests pin the seam and the store contract.
 */
class ChatStoreContinuationTest {

    private class FakeEngine(
        initial: EngineStatus,
        private val chunks: List<EngineChunk>,
        private val chunkDelayMs: Long,
    ) : InferenceEngine {
        override val id = "fake"
        override val displayName = "Fake"
        override val status = MutableStateFlow(initial)
        var stopCalls = 0

        override fun stream(prompt: String, history: List<ChatTurn>): Flow<EngineChunk> = flow {
            chunks.forEach {
                if (chunkDelayMs > 0) kotlinx.coroutines.delay(chunkDelayMs)
                emit(it)
            }
        }

        override fun stop() {
            stopCalls++
        }
    }

    private class FakeContent : ContentRepository {
        override fun suggestions(): List<Suggestion> = emptyList()
        override fun models(): List<ModelInfo> = emptyList()
        override fun demoReply(prompt: String): DemoReply = DemoReply(emptyList(), emptyList())
    }

    private fun streamingEngine(): FakeEngine = FakeEngine(
        EngineStatus.Ready("Qwen"),
        chunks = List(12) { EngineChunk.Delta("كلمة$it ") } + EngineChunk.Completed(emptyList()),
        chunkDelayMs = 5,
    )

    private suspend fun ChatStore.awaitFirstDelta() {
        while ((items.lastOrNull() as? ChatStore.Item.Assistant)?.text?.isEmpty() != false) {
            kotlinx.coroutines.yield()
        }
    }

    private suspend fun ChatStore.awaitIdle() {
        while (streaming) kotlinx.coroutines.yield()
    }

    @Test
    fun `the seam is inactive before a send, active while streaming, and inactive after it settles`() =
        runBlocking {
            val continuation = GenerationContinuation()
            val store = ChatStore(streamingEngine(), FakeContent(), continuation = continuation)
            assertFalse(continuation.active.value)

            store.send("مرحباً", this)
            store.awaitFirstDelta()
            assertTrue("a streaming turn must report itself to the host", continuation.active.value)

            store.awaitIdle()
            assertFalse("the seam must close when the answer settles", continuation.active.value)
            assertEquals(2, store.items.size)
        }

    @Test
    fun `the host stop goes through the store stop path and marks the partial answer stopped`() =
        runBlocking {
            val engine = streamingEngine()
            val continuation = GenerationContinuation()
            val store = ChatStore(engine, FakeContent(), continuation = continuation)
            store.send("مرحباً", this)
            store.awaitFirstDelta()
            assertTrue(continuation.active.value)

            continuation.requestStop()
            store.awaitIdle()

            assertEquals(1, engine.stopCalls)
            val assistant = store.items.last() as ChatStore.Item.Assistant
            assertTrue("the partial answer is kept as stopped, not lost", assistant.stopped)
            assertFalse(store.streaming)
            assertFalse(continuation.active.value)
        }

    @Test
    fun `a stop request with no bound handler is a harmless no-op`() {
        val continuation = GenerationContinuation()
        continuation.requestStop()
        assertFalse(continuation.active.value)
    }
}
