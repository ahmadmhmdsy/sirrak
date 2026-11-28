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
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 3.1 restore into the store: an import is a NEW conversation (file ids are never trusted), the open
 * transcript and its draft are untouched, and every refusal is typed so the UI can say why.
 */
class ChatStoreImportTest {

    private class FakeEngine(
        private val chunks: List<EngineChunk> = listOf(
            EngineChunk.Delta("مرحباً"),
            EngineChunk.Completed(emptyList()),
        ),
        private val chunkDelayMs: Long = 0,
    ) : InferenceEngine {
        override val id = "fake"
        override val displayName = "Fake"
        override val status = MutableStateFlow<EngineStatus>(EngineStatus.Ready("Qwen"))
        var streamCalls = 0

        override fun stream(prompt: String, history: List<ChatTurn>): Flow<EngineChunk> = flow {
            streamCalls++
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

    private class FakeLibrary : ConversationLibrary {
        val conversations = LinkedHashMap<String, Conversation>()
        val createTitles = mutableListOf<String?>()
        val deletedIds = mutableListOf<String>()
        var active: String? = null
        var failSave = false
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

        override fun search(query: String): List<ConversationSummary> {
            val needle = query.trim()
            if (needle.isEmpty()) return list()
            return list().filter { summary ->
                app.sirrak.core.runtime.ConversationSearch.matches(
                    conversations.getValue(summary.id),
                    needle,
                )
            }
        }

        override fun find(id: String): Conversation? = conversations[id]

        override fun create(title: String?): Conversation {
            createTitles += title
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
            if (failSave) return false
            if (!conversations.containsKey(conversation.id)) return false
            conversations[conversation.id] = conversation.copy(updatedAt = clock++)
            return true
        }

        override fun rename(id: String, title: String?): Boolean =
            conversations[id]?.let { conversations[id] = it.copy(title = title); true } ?: false

        override fun delete(id: String): Boolean {
            if (conversations.remove(id) == null) return false
            deletedIds += id
            if (active == id) active = list().firstOrNull()?.id
            return true
        }

        override fun activeId(): String? = active

        override fun setActiveId(id: String?): Boolean {
            if (id != null && !conversations.containsKey(id)) return false
            active = id
            return true
        }
    }

    private class FakeConversation(initial: List<ChatTurn> = emptyList()) : app.sirrak.core.runtime.ConversationStore {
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

    private fun backup(turns: List<ChatTurn>, title: String = "نسخة") = Conversation(
        id = "file-id",
        title = title,
        createdAt = 100L,
        updatedAt = 200L,
        turns = turns,
    )

    @Test
    fun `an import becomes a new listed conversation with a library id`() = runBlocking {
        val library = FakeLibrary()
        val store = ChatStore(FakeEngine(), FakeContent(), conversations = library)
        store.updateDraft("مسودة لم تُرسل")
        val currentId = store.conversationId

        val result = store.importConversation(
            backup(listOf(ChatTurn(Role.USER, "سؤال"), ChatTurn(Role.ASSISTANT, "جواب"))),
        )

        assertTrue(result is ConversationImportResult.Imported)
        val imported = result as ConversationImportResult.Imported
        assertNotEquals("file-id", imported.conversationId)
        assertEquals(2, imported.messageCount)
        assertEquals("نسخة", library.createTitles.last())
        assertTrue(store.conversations().any { it.id == imported.conversationId })
        assertEquals(
            listOf("سؤال", "جواب"),
            store.loadConversation(imported.conversationId)!!.turns.map { it.text },
        )
        // The chat on screen, its draft and the pending queue are not part of an import.
        assertEquals(currentId, store.conversationId)
        assertTrue(store.items.isEmpty())
        assertEquals("مسودة لم تُرسل", store.draft)
        assertNull(library.find("file-id"))
    }

    @Test
    fun `importing the same backup twice leaves two conversations`() = runBlocking {
        val library = FakeLibrary()
        val store = ChatStore(FakeEngine(), FakeContent(), conversations = library)
        val file = backup(listOf(ChatTurn(Role.USER, "سؤال")))

        val first = store.importConversation(file) as ConversationImportResult.Imported
        val second = store.importConversation(file) as ConversationImportResult.Imported

        assertNotEquals(first.conversationId, second.conversationId)
        assertTrue(store.loadConversation(first.conversationId)!!.turns.isNotEmpty())
        assertTrue(store.loadConversation(second.conversationId)!!.turns.isNotEmpty())
        assertEquals(3, library.conversations.size) // the hidden draft plus the two imports
    }

    @Test
    fun `blank-only turns do not travel and the count is what was imported`() = runBlocking {
        val library = FakeLibrary()
        val store = ChatStore(FakeEngine(), FakeContent(), conversations = library)

        val result = store.importConversation(
            backup(listOf(ChatTurn(Role.USER, "سؤال"), ChatTurn(Role.ASSISTANT, "   "))),
        ) as ConversationImportResult.Imported

        assertEquals(1, result.messageCount)
        assertEquals(listOf("سؤال"), store.loadConversation(result.conversationId)!!.turns.map { it.text })
    }

    @Test
    fun `opening an imported conversation restores stopped truncated and cited answers`() = runBlocking {
        val library = FakeLibrary()
        val store = ChatStore(FakeEngine(), FakeContent(), conversations = library)
        val citation = app.sirrak.core.runtime.Citation("d1", "ch1", "ملف.pdf", 2, "مقتطف")
        val imported = store.importConversation(
            backup(
                listOf(
                    ChatTurn(Role.USER, "سؤال"),
                    ChatTurn(
                        role = Role.ASSISTANT,
                        text = "جواب ناقص",
                        citations = listOf(citation),
                        stopped = true,
                        truncated = true,
                        citationsRetrieved = true,
                        citationNumbers = listOf(1),
                    ),
                ),
            ),
        ) as ConversationImportResult.Imported

        assertTrue(store.openConversation(imported.conversationId))

        val answer = store.items[1] as ChatStore.Item.Assistant
        assertTrue(answer.stopped)
        assertTrue(answer.truncated)
        assertTrue(answer.citationsRetrieved)
        assertEquals(listOf(citation), answer.citations)
        assertEquals(listOf(1), answer.citationNumbers)
    }

    @Test
    fun `without a conversation library the import is refused`() = runBlocking {
        val store = ChatStore(FakeEngine(), FakeContent())

        val result = store.importConversation(backup(listOf(ChatTurn(Role.USER, "سؤال"))))

        assertEquals(
            ConversationImportResult.Rejected(ConversationImportRejection.NO_LIBRARY),
            result,
        )
    }

    @Test
    fun `an empty backup is refused without creating a row`() = runBlocking {
        val library = FakeLibrary()
        val store = ChatStore(FakeEngine(), FakeContent(), conversations = library)
        val createsBefore = library.createTitles.size

        val result = store.importConversation(backup(listOf(ChatTurn(Role.USER, " "))))

        assertEquals(
            ConversationImportResult.Rejected(ConversationImportRejection.EMPTY),
            result,
        )
        assertEquals(createsBefore, library.createTitles.size)
    }

    @Test
    fun `a streaming answer refuses the import and changes nothing`() = runBlocking {
        val library = FakeLibrary()
        val store = ChatStore(
            FakeEngine(chunkDelayMs = 40),
            FakeContent(),
            conversations = library,
        )
        val createsBefore = library.createTitles.size
        store.send("سؤال الحالي", this)
        store.awaitFirstDelta()

        val result = store.importConversation(backup(listOf(ChatTurn(Role.USER, "سؤال"))))

        assertEquals(ConversationImportResult.Rejected(ConversationImportRejection.BUSY), result)
        assertEquals(createsBefore, library.createTitles.size)
        store.awaitIdle()
    }

    @Test
    fun `a failed save leaves no half-made conversation behind`() = runBlocking {
        val library = FakeLibrary()
        val store = ChatStore(FakeEngine(), FakeContent(), conversations = library)
        library.failSave = true

        val result = store.importConversation(backup(listOf(ChatTurn(Role.USER, "سؤال"))))

        assertEquals(
            ConversationImportResult.Rejected(ConversationImportRejection.SAVE_FAILED),
            result,
        )
        assertTrue(library.deletedIds.isNotEmpty())
        assertFalse(library.conversations.containsKey(library.deletedIds.last()))
        assertTrue(store.conversations().isEmpty())
    }
}
