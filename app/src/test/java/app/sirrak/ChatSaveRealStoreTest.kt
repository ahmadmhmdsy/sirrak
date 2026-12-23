package app.sirrak

import app.sirrak.core.runtime.ChatTurn
import app.sirrak.core.runtime.ContentRepository
import app.sirrak.core.runtime.Conversation
import app.sirrak.core.runtime.DemoReply
import app.sirrak.core.runtime.EngineChunk
import app.sirrak.core.runtime.EngineStatus
import app.sirrak.core.runtime.InferenceEngine
import app.sirrak.core.runtime.ModelInfo
import app.sirrak.core.runtime.Role
import app.sirrak.core.runtime.Suggestion
import app.sirrak.feature.chat.ChatStore
import app.sirrak.feature.chat.SaveProblem
import app.sirrak.storage.AtomicFiles
import app.sirrak.storage.FaultyFileOps
import app.sirrak.storage.FaultyFileOps.Step
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * 2.7.1 AC-1 (docs/89): with the REAL [FileConversationLibrary] and a write that fails at the file
 * seam, the chat that failed shows the "not saved" state, a different chat saved cleanly does not,
 * and Retry saves the failed chat and clears the state.
 *
 * [app.sirrak.feature.chat.ChatStoreSaveFailureTest] proves the same contract with a fake library;
 * this test drives the production library, index, transcript files and [AtomicFiles] with an
 * injected failing file step, so a library that silently swallowed the error would fail here.
 */
class ChatSaveRealStoreTest {

    @get:Rule
    val temp = TemporaryFolder()

    private class AnswerEngine : InferenceEngine {
        override val id = "answer"
        override val displayName = "Answer"
        override val status = MutableStateFlow<EngineStatus>(EngineStatus.Ready("Qwen"))

        override fun stream(prompt: String, history: List<ChatTurn>): Flow<EngineChunk> = flow {
            emit(EngineChunk.Delta("هذا جواب عربي واضح."))
            emit(EngineChunk.Completed(emptyList()))
        }

        override fun stop() = Unit
    }

    private class FakeContent : ContentRepository {
        override fun suggestions(): List<Suggestion> = emptyList()
        override fun models(): List<ModelInfo> = emptyList()
        override fun demoReply(prompt: String): DemoReply = DemoReply(emptyList(), emptyList())
    }

    private suspend fun ChatStore.awaitIdle() {
        while (streaming) yield()
    }

    @Test
    fun `the failed chat shows the banner while another chat stays clean and retry persists the failed one`() = runBlocking {
        val root = temp.root
        val ops = FaultyFileOps()
        var next = 0
        val library = FileConversationLibrary(
            dir = root,
            clock = { 1_000L },
            nextId = { listOf("chat-a", "chat-b").getOrElse(next++) { "chat-x$next" } },
            files = AtomicFiles(ops, sweepLeftovers = false),
        )
        for (id in listOf("chat-a", "chat-b")) {
            library.create()
            assertTrue(library.save(oldChat(id)))
        }
        assertTrue(library.setActiveId("chat-a"))

        val store = ChatStore(AnswerEngine(), FakeContent(), conversations = library)
        assertEquals("the store opens the active chat", "chat-a", store.conversationId)

        // 1. The real library cannot write chat A's new turns: the banner state must appear on A only.
        ops.fault = Step.HALF_WRITTEN
        store.send("سؤال عربي واضح؟", this)
        store.awaitIdle()

        assertTrue("the failed chat must show the not-saved state", store.saveFailure)
        assertEquals("the fault was a full-disk style I/O error", SaveProblem.DISK_FULL, store.saveProblem)
        assertEquals("nothing of the failed write reached disk", 1, library.find("chat-a")!!.turns.size)

        // 2. Retry after the fault clears saves that chat and clears the state.
        ops.fault = null
        store.retrySave()
        assertFalse("retry must clear the banner after the write succeeds", store.saveFailure)
        assertFalse(store.saving)
        val savedA = library.find("chat-a")!!
        assertEquals("the old turn and the failed exchange are all on disk", 3, savedA.turns.size)
        assertEquals(listOf("old chat-a", "سؤال عربي واضح؟", "هذا جواب عربي واضح."), savedA.turns.map { it.text })
        assertTrue(
            "a clean retry must not leave a temp file behind",
            root.walkTopDown().none { it.isFile && it.name.endsWith(".tmp") },
        )

        // 3. A different chat saved successfully shows no banner — A's failure belonged to A.
        assertTrue(store.openConversation("chat-b"))
        assertFalse("switching to B must not carry A's banner", store.saveFailure)
        store.send("سؤال في محادثة أخرى؟", this)
        store.awaitIdle()
        assertFalse("B saved cleanly and shows no banner", store.saveFailure)
        assertFalse(store.saving)
        assertEquals("chat-b", store.conversationId)
        assertEquals(3, library.find("chat-b")!!.turns.size)
        assertEquals("B's save did not touch A", 3, library.find("chat-a")!!.turns.size)

        // 4. The reverse: B fails now, and the saved A still shows no banner when reopened.
        ops.fault = Step.CREATE
        store.send("سؤال ثانٍ في ب؟", this)
        store.awaitIdle()
        assertTrue("B's own write failed", store.saveFailure)
        assertEquals("B's failed write is not on disk", 3, library.find("chat-b")!!.turns.size)
        ops.fault = null
        assertTrue(store.openConversation("chat-a"))
        assertFalse("A was saved cleanly and must not inherit B's failure", store.saveFailure)
        assertEquals(3, library.find("chat-a")!!.turns.size)
        assertTrue(
            "no leftover temp files in the real store after the failed writes",
            root.walkTopDown().none { it.isFile && it.name.endsWith(".tmp") },
        )

        // 5. A fresh library sees exactly the chats that were saved through the production store.
        val reopened = FileConversationLibrary(root, files = AtomicFiles(FaultyFileOps(), sweepLeftovers = false))
        assertEquals(listOf("chat-a", "chat-b"), reopened.list().map { it.id }.sorted())
        assertEquals(3, reopened.find("chat-a")!!.turns.size)
        assertEquals(3, reopened.find("chat-b")!!.turns.size)
    }

    private fun oldChat(id: String): Conversation = Conversation(
        id = id,
        title = null,
        createdAt = 1L,
        updatedAt = 1L,
        turns = listOf(ChatTurn(Role.USER, "old $id")),
    )
}
