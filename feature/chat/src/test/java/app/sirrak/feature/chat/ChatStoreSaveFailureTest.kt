package app.sirrak.feature.chat

import app.sirrak.core.runtime.ChatTurn
import app.sirrak.core.runtime.ContentRepository
import app.sirrak.core.runtime.Conversation
import app.sirrak.core.runtime.ConversationLibrary
import app.sirrak.core.runtime.ConversationSummary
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * B1: the P0-5 contract, verified with a fake library that refuses writes. A failed save must leave
 * the transcript on screen, surface [ChatStore.saveFailure] for the banner, and let the banner's
 * retry succeed once the fault clears — without the transcript being lost in between.
 */
class ChatStoreSaveFailureTest {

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

    private class FailingLibrary : ConversationLibrary {
        var failWrites = true
        var stored: Conversation? = null
        var lastSaved: Conversation? = null
        private var counter = 0
        private var active: String? = null

        override fun list(): List<ConversationSummary> = stored?.let {
            listOf(
                ConversationSummary(
                    id = it.id,
                    title = it.title,
                    preview = it.turns.lastOrNull()?.text.orEmpty(),
                    messageCount = it.turns.size,
                    updatedAt = it.updatedAt,
                ),
            )
        }.orEmpty()

        override fun find(id: String): Conversation? = stored?.takeIf { it.id == id }

        override fun create(title: String?): Conversation {
            counter++
            val created = Conversation(
                id = "c" + counter,
                title = title,
                createdAt = counter.toLong(),
                updatedAt = counter.toLong(),
            )
            stored = created
            return created
        }

        override fun save(conversation: Conversation): Boolean {
            lastSaved = conversation
            // A write failure is an I/O error, not the boolean "false" that means "no such id"; the
            // store must treat the thrown error as the lost-transcript case (P0-5).
            if (failWrites) throw java.io.IOException("disk full")
            stored = conversation
            return true
        }

        override fun rename(id: String, title: String?): Boolean = false

        override fun delete(id: String): Boolean = false

        override fun activeId(): String? = active

        override fun setActiveId(id: String?): Boolean {
            active = id
            return true
        }
    }

    private suspend fun ChatStore.awaitIdle() {
        while (streaming) kotlinx.coroutines.yield()
    }

    @Test
    fun `a failed write keeps the transcript and retry persists it`() = runBlocking {
        val library = FailingLibrary()
        val store = ChatStore(AnswerEngine(), FakeContent(), conversations = library)

        store.send("سؤال عربي واضح؟", this)
        store.awaitIdle()

        assertTrue("a refused write must raise saveFailure", store.saveFailure)
        val snapshot = store.exportSnapshot()
        assertNotNull("the export escape hatch must work while saving fails", snapshot)
        assertTrue(snapshot!!.turns.any { it.role == Role.USER })

        library.failWrites = false
        store.retrySave()

        assertFalse("retry after the fault clears must succeed", store.saveFailure)
        assertNotNull(library.lastSaved)
        assertTrue(library.lastSaved!!.turns.isNotEmpty())
    }
}
