package app.sirrak.feature.chat

import app.sirrak.core.runtime.Attachment
import app.sirrak.core.runtime.AttachmentKind
import app.sirrak.core.runtime.ChatTurn
import app.sirrak.core.runtime.ContentRepository
import app.sirrak.core.runtime.ConversationStore
import app.sirrak.core.runtime.DemoReply
import app.sirrak.core.runtime.EngineChunk
import app.sirrak.core.runtime.EngineStatus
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
 * 3.2 edit-and-resend: the edited question replaces its answer and everything after it, the earlier
 * context survives, the new request travels the normal send path, and refusals never drop turns.
 */
class ChatStoreEditResendTest {

    /** One scripted chunk list per engine call, so each generation can differ. */
    private class ScriptedEngine(
        private val script: List<List<EngineChunk>>,
        private val chunkDelayMs: Long = 0,
    ) : InferenceEngine {
        override val id = "scripted"
        override val displayName = "Scripted"
        override val status = MutableStateFlow<EngineStatus>(EngineStatus.Ready("Qwen"))
        var streamCalls = 0
        val prompts = mutableListOf<String>()
        val histories = mutableListOf<List<ChatTurn>>()

        override fun stream(prompt: String, history: List<ChatTurn>): Flow<EngineChunk> = flow {
            val chunks = script.getOrElse(streamCalls) { script.last() }
            streamCalls++
            prompts += prompt
            histories += history
            chunks.forEach {
                if (chunkDelayMs > 0) kotlinx.coroutines.delay(chunkDelayMs)
                emit(it)
            }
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
        var saveCalls = 0

        override fun load(): List<ChatTurn> = turns

        override fun save(turns: List<ChatTurn>) {
            this.turns = turns
            saveCalls++
        }

        override fun clear() {
            turns = emptyList()
        }
    }

    private suspend fun ChatStore.awaitIdle() {
        while (streaming) kotlinx.coroutines.yield()
    }

    private suspend fun ChatStore.awaitFirstDelta() {
        while ((items.lastOrNull() as? ChatStore.Item.Assistant)?.text?.isEmpty() != false) {
            kotlinx.coroutines.yield()
        }
    }

    private fun answer(text: String) = listOf(EngineChunk.Delta(text), EngineChunk.Completed(emptyList()))

    @Test
    fun `editing an earlier question drops the later exchange and regenerates`() = runBlocking {
        val engine = ScriptedEngine(listOf(answer("جواب1"), answer("جواب2"), answer("جواب3")))
        val conversation = FakeConversation()
        val store = ChatStore(engine, FakeContent(), conversation = conversation)

        store.send("الأول", this)
        store.awaitIdle()
        store.send("الثاني", this)
        store.awaitIdle()
        val editedId = store.items[0].id

        val result = store.editAndResend(editedId, "الأول المعدّل", this)
        store.awaitIdle()

        assertEquals(EditResendResult.Sent, result)
        assertEquals(2, store.items.size)
        assertEquals("الأول المعدّل", (store.items[0] as ChatStore.Item.User).text)
        assertEquals("جواب3", (store.items[1] as ChatStore.Item.Assistant).text)
        assertEquals(listOf("الأول", "الثاني", "الأول المعدّل"), engine.prompts)
        // The edited question is the prompt, so the context before it is the only history.
        assertEquals(emptyList<ChatTurn>(), engine.histories[2])
        assertEquals(
            listOf(ChatTurn(Role.USER, "الأول المعدّل"), ChatTurn(Role.ASSISTANT, "جواب3")),
            conversation.turns,
        )
    }

    @Test
    fun `editing the last question keeps the earlier exchange`() = runBlocking {
        val engine = ScriptedEngine(listOf(answer("جواب1"), answer("جواب2"), answer("جواب3")))
        val conversation = FakeConversation()
        val store = ChatStore(engine, FakeContent(), conversation = conversation)

        store.send("الأول", this)
        store.awaitIdle()
        store.send("الثاني", this)
        store.awaitIdle()
        val editedId = store.items[2].id

        store.editAndResend(editedId, "الثاني المعدّل", this)
        store.awaitIdle()

        assertEquals(4, store.items.size)
        assertEquals("الأول", (store.items[0] as ChatStore.Item.User).text)
        assertEquals("جواب1", (store.items[1] as ChatStore.Item.Assistant).text)
        assertEquals("الثاني المعدّل", (store.items[2] as ChatStore.Item.User).text)
        assertEquals("جواب3", (store.items[3] as ChatStore.Item.Assistant).text)
        assertEquals(
            listOf(ChatTurn(Role.USER, "الأول"), ChatTurn(Role.ASSISTANT, "جواب1")),
            engine.histories[2],
        )
        assertEquals(
            listOf(
                ChatTurn(Role.USER, "الأول"),
                ChatTurn(Role.ASSISTANT, "جواب1"),
                ChatTurn(Role.USER, "الثاني المعدّل"),
                ChatTurn(Role.ASSISTANT, "جواب3"),
            ),
            conversation.turns,
        )
    }

    @Test
    fun `the replaced answer is dropped from disk before the new one arrives`() = runBlocking {
        val engine = ScriptedEngine(listOf(answer("قديم"), answer("جديد")), chunkDelayMs = 50)
        val conversation = FakeConversation()
        val store = ChatStore(engine, FakeContent(), conversation = conversation)

        store.send("سؤال", this)
        store.awaitIdle()

        store.editAndResend(store.items[0].id, "سؤال معدّل", this)

        // A process kill mid-answer must not bring back the answer the user replaced.
        assertEquals(listOf(ChatTurn(Role.USER, "سؤال معدّل")), conversation.turns)
        assertTrue((store.items.last() as ChatStore.Item.Assistant).streaming)

        store.awaitIdle()
        assertEquals(
            listOf(ChatTurn(Role.USER, "سؤال معدّل"), ChatTurn(Role.ASSISTANT, "جديد")),
            conversation.turns,
        )
    }

    @Test
    fun `an answer that is streaming refuses the edit`() = runBlocking {
        val engine = ScriptedEngine(listOf(answer("جزئي"), answer("آخر")), chunkDelayMs = 50)
        val conversation = FakeConversation()
        val store = ChatStore(engine, FakeContent(), conversation = conversation)
        store.send("سؤال", this)
        store.awaitFirstDelta()

        val result = store.editAndResend(store.items[0].id, "سؤال معدّل", this)

        assertEquals(EditResendResult.Rejected(EditResendRejection.BUSY), result)
        assertEquals(1, engine.streamCalls)
        assertEquals("سؤال", (store.items[0] as ChatStore.Item.User).text)
        store.awaitIdle()
    }

    @Test
    fun `a question with attachments is refused instead of losing its files`() = runBlocking {
        val attachment = Attachment(
            id = "a1",
            kind = AttachmentKind.SHARED_TEXT,
            displayName = "نص.txt",
            mimeType = "text/plain",
            sizeBytes = 42L,
            extractedText = "محتوى",
        )
        val conversation = FakeConversation(
            listOf(ChatTurn(Role.USER, "سؤال بمرفق", attachments = listOf(attachment))),
        )
        val store = ChatStore(ScriptedEngine(listOf(answer("جواب"))), FakeContent(), conversation = conversation)
        val savesBefore = conversation.saveCalls

        val result = store.editAndResend(store.items[0].id, "سؤال معدّل", this)

        assertEquals(EditResendResult.Rejected(EditResendRejection.ATTACHMENTS), result)
        assertEquals(savesBefore, conversation.saveCalls)
        assertEquals("سؤال بمرفق", (store.items[0] as ChatStore.Item.User).text)
        assertEquals(listOf(attachment), (store.items[0] as ChatStore.Item.User).attachments)
    }

    @Test
    fun `a blank edit is refused without dropping any turn`() = runBlocking {
        val engine = ScriptedEngine(listOf(answer("جواب1")))
        val conversation = FakeConversation()
        val store = ChatStore(engine, FakeContent(), conversation = conversation)
        store.send("سؤال", this)
        store.awaitIdle()

        val result = store.editAndResend(store.items[0].id, "   ", this)

        assertEquals(EditResendResult.Rejected(EditResendRejection.BLANK), result)
        assertEquals(2, store.items.size)
        assertEquals(listOf(ChatTurn(Role.USER, "سؤال"), ChatTurn(Role.ASSISTANT, "جواب1")), conversation.turns)
        assertEquals(1, engine.streamCalls)
    }

    @Test
    fun `an unknown item cannot be edited`() = runBlocking {
        val conversation = FakeConversation()
        val store = ChatStore(ScriptedEngine(listOf(answer("جواب"))), FakeContent(), conversation = conversation)
        store.send("سؤال", this)
        store.awaitIdle()

        val result = store.editAndResend(9_999L, "سؤال معدّل", this)

        assertEquals(EditResendResult.Rejected(EditResendRejection.NOT_FOUND), result)
        assertEquals(2, store.items.size)
    }

    @Test
    fun `editing clears the regenerate undo so the replaced answer cannot come back`() = runBlocking {
        // A blank replacement leaves the undo slot open (it is only closed by a final answer), which
        // is exactly the state an edit must neutralise.
        val engine = ScriptedEngine(
            listOf(
                answer("جواب1"),
                listOf(EngineChunk.Completed(emptyList())),
                answer("جواب3"),
            ),
        )
        val conversation = FakeConversation()
        val store = ChatStore(engine, FakeContent(), conversation = conversation)
        store.send("سؤال", this)
        store.awaitIdle()
        store.regenerate(this)
        store.awaitIdle()
        assertTrue(store.canUndoRegenerate)

        store.editAndResend(store.items[0].id, "سؤال معدّل", this)
        store.awaitIdle()
        assertFalse(store.canUndoRegenerate)

        store.undoRegenerate()

        assertEquals(2, store.items.size)
        assertEquals("جواب3", (store.items.last() as ChatStore.Item.Assistant).text)
        assertEquals(
            listOf(ChatTurn(Role.USER, "سؤال معدّل"), ChatTurn(Role.ASSISTANT, "جواب3")),
            conversation.turns,
        )
    }
}
