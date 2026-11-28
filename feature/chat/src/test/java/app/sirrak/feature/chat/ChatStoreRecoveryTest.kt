package app.sirrak.feature.chat

import app.sirrak.core.runtime.ChatTurn
import app.sirrak.core.runtime.ContentRepository
import app.sirrak.core.runtime.ConversationStore
import app.sirrak.core.runtime.DemoReply
import app.sirrak.core.runtime.EngineChunk
import app.sirrak.core.runtime.EngineStats
import app.sirrak.core.runtime.EngineStatus
import app.sirrak.core.runtime.GenerationOptions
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
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P1-08/P1-11/P1-12: the recovery paths around a generation that did not end normally — a replaced
 * answer that failed, an answer cut off at the token ceiling, and a saved question whose answer was
 * lost to process death. Each must leave the transcript recoverable, never silently broken.
 */
class ChatStoreRecoveryTest {

    private class ScriptedEngine(
        private val script: List<List<EngineChunk>>,
    ) : InferenceEngine {
        override val id = "scripted"
        override val displayName = "Scripted"
        override val status = MutableStateFlow<EngineStatus>(EngineStatus.Ready("Qwen"))
        var streamCalls = 0
        val prompts = mutableListOf<String>()

        override fun stream(prompt: String, history: List<ChatTurn>): Flow<EngineChunk> = flow {
            val chunks = script.getOrElse(streamCalls) { script.last() }
            streamCalls++
            prompts += prompt
            chunks.forEach { emit(it) }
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

    /** A small ceiling so "used every token it was allowed" is cheap to script. */
    private fun smallCeiling(): GenerationSettingsProvider =
        GenerationSettingsProvider {
            GenerationOptions(params = GenerationParams(maxTokens = 8))
        }

    private suspend fun ChatStore.awaitIdle() {
        while (streaming) kotlinx.coroutines.yield()
    }

    @Test
    fun `an answer that used the whole token ceiling is truncated and can continue`() = runBlocking {
        val engine = ScriptedEngine(
            listOf(
                listOf(
                    EngineChunk.Delta("جزء أول"),
                    EngineChunk.Completed(
                        emptyList(),
                        EngineStats(generatedTokens = 8, tokensPerSecond = 4.0),
                    ),
                ),
                listOf(
                    EngineChunk.Delta(" وتكملة"),
                    EngineChunk.Completed(emptyList(), EngineStats(generatedTokens = 3)),
                ),
            ),
        )
        val store = ChatStore(engine, FakeContent(), generationSettings = smallCeiling())

        store.send("سؤال", this)
        store.awaitIdle()

        val answer = store.items.last() as ChatStore.Item.Assistant
        assertTrue("a full-budget answer must be marked truncated", answer.truncated)

        store.continueStopped(this)
        store.awaitIdle()

        val continued = store.items.last() as ChatStore.Item.Assistant
        assertEquals(2, engine.streamCalls)
        assertEquals("جزء أول وتكملة", continued.text)
        assertFalse(continued.truncated)
    }

    @Test
    fun `a stopped answer is not truncated`() = runBlocking {
        val engine = ScriptedEngine(
            listOf(
                listOf(
                    EngineChunk.Delta("جزء"),
                    EngineChunk.Completed(
                        emptyList(),
                        EngineStats(generatedTokens = 8, stopped = true),
                    ),
                ),
            ),
        )
        val store = ChatStore(engine, FakeContent(), generationSettings = smallCeiling())

        store.send("سؤال", this)
        store.awaitIdle()

        assertFalse((store.items.last() as ChatStore.Item.Assistant).truncated)
    }

    @Test
    fun `a failed regenerate keeps the previous answer recoverable`() = runBlocking {
        val engine = ScriptedEngine(
            listOf(
                listOf(EngineChunk.Delta("الجواب القديم"), EngineChunk.Completed(emptyList())),
                listOf(EngineChunk.Failed("out-of-memory")),
            ),
        )
        val store = ChatStore(engine, FakeContent())

        store.send("سؤال", this)
        store.awaitIdle()
        store.regenerate(this)
        store.awaitIdle()

        assertTrue(store.canUndoRegenerate)
        assertTrue((store.items.last() as ChatStore.Item.Assistant).failed)

        store.undoRegenerate()

        val restored = store.items.last() as ChatStore.Item.Assistant
        assertEquals("الجواب القديم", restored.text)
        assertFalse(restored.failed)
        assertFalse(store.canUndoRegenerate)
        assertEquals(2, store.items.size)
    }

    @Test
    fun `a successful regenerate commits and drops the undo`() = runBlocking {
        val engine = ScriptedEngine(
            listOf(
                listOf(EngineChunk.Delta("قديم"), EngineChunk.Completed(emptyList())),
                listOf(EngineChunk.Delta("جديد"), EngineChunk.Completed(emptyList())),
            ),
        )
        val store = ChatStore(engine, FakeContent())

        store.send("سؤال", this)
        store.awaitIdle()
        store.regenerate(this)
        store.awaitIdle()

        assertFalse(store.canUndoRegenerate)
        assertEquals("جديد", (store.items.last() as ChatStore.Item.Assistant).text)
    }

    @Test
    fun `a saved question with no answer is recovered, not presented as complete`() = runBlocking {
        val conversation = FakeConversation(listOf(ChatTurn(Role.USER, "سؤال بلا جواب")))
        val engine = ScriptedEngine(
            listOf(listOf(EngineChunk.Delta("جواب"), EngineChunk.Completed(emptyList()))),
        )
        val store = ChatStore(engine, FakeContent(), conversation = conversation)

        assertTrue(store.interruptedTurn)

        store.retryInterrupted(this)
        store.awaitIdle()

        assertFalse(store.interruptedTurn)
        assertEquals(1, engine.streamCalls)
        assertEquals(2, store.items.size)
        assertEquals("جواب", (store.items[1] as ChatStore.Item.Assistant).text)
        assertEquals(
            listOf(ChatTurn(Role.USER, "سؤال بلا جواب"), ChatTurn(Role.ASSISTANT, "جواب")),
            conversation.turns,
        )
    }

    @Test
    fun `a wrong-language answer is flagged only while it is the last turn`() = runBlocking {
        val engine = ScriptedEngine(
            listOf(
                listOf(
                    EngineChunk.Delta("This answer is in English with plenty of Latin letters."),
                    EngineChunk.Completed(emptyList()),
                ),
                listOf(
                    EngineChunk.Delta("هذا جواب عربي واضح."),
                    EngineChunk.Completed(emptyList()),
                ),
            ),
        )
        val store = ChatStore(engine, FakeContent())

        store.send("كيف حالك اليوم؟", this)
        store.awaitIdle()
        assertTrue(
            "an English answer to an Arabic question must be flagged",
            store.answerLanguageMismatch(),
        )

        store.send("سؤال عربي آخر الآن؟", this)
        store.awaitIdle()
        assertFalse(
            "an older mismatch must not be flagged once a later Arabic answer is last",
            store.answerLanguageMismatch(),
        )
    }
}
