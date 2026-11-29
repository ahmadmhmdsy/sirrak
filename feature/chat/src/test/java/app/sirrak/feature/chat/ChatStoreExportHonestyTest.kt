package app.sirrak.feature.chat

import app.sirrak.core.runtime.ChatTurn
import app.sirrak.core.runtime.ContentRepository
import app.sirrak.core.runtime.Conversation
import app.sirrak.core.runtime.ConversationExport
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * docs/48 §7.3 row 11 / docs/50 §2 row 11: what the store exports after a stop must be what the
 * transcript actually holds. A stopped partial is an assistant turn with the stopped flag and must
 * survive JSON export, import decoding and reopening; a stop before the first token is only the
 * question and must never be labelled as an answer.
 */
class ChatStoreExportHonestyTest {

    /** An engine whose answer can be held open: one delta then suspend until the user stops it. */
    private class HoldableEngine(private val emitPartial: Boolean) : InferenceEngine {
        override val id = "holdable"
        override val displayName = "Holdable"
        override val status = MutableStateFlow<EngineStatus>(EngineStatus.Ready("Qwen"))

        override fun stream(prompt: String, history: List<ChatTurn>): Flow<EngineChunk> = flow {
            if (emitPartial) emit(EngineChunk.Delta("جزء من الإجابة"))
            kotlinx.coroutines.awaitCancellation()
        }
    }

    private class FakeContent : ContentRepository {
        override fun suggestions(): List<Suggestion> = emptyList()
        override fun models(): List<ModelInfo> = emptyList()
        override fun demoReply(prompt: String): DemoReply = DemoReply(emptyList(), emptyList())
    }

    /** Minimal library: enough to persist, re-import and reopen the exported transcript. */
    private class FakeLibrary : ConversationLibrary {
        val conversations = LinkedHashMap<String, Conversation>()
        var active: String? = null
        private var next = 0

        override fun list(): List<ConversationSummary> = conversations.values
            .sortedByDescending { it.updatedAt }
            .map {
                ConversationSummary(
                    id = it.id,
                    title = it.title,
                    preview = "",
                    messageCount = it.turns.size,
                    updatedAt = it.updatedAt,
                )
            }

        override fun find(id: String): Conversation? = conversations[id]

        override fun create(title: String?): Conversation {
            val conversation = Conversation(
                id = "id-" + next++,
                title = title?.trim()?.ifBlank { null },
                createdAt = next.toLong(),
                updatedAt = next.toLong(),
            )
            conversations[conversation.id] = conversation
            return conversation
        }

        override fun save(conversation: Conversation): Boolean {
            if (!conversations.containsKey(conversation.id)) return false
            conversations[conversation.id] = conversation
            return true
        }

        override fun rename(id: String, title: String?): Boolean = conversations.containsKey(id)

        override fun delete(id: String): Boolean = conversations.remove(id) != null

        override fun activeId(): String? = active

        override fun setActiveId(id: String?): Boolean {
            active = id
            return true
        }
    }

    private suspend fun ChatStore.awaitAnswerText() {
        while ((items.lastOrNull() as? ChatStore.Item.Assistant)?.text?.isNotEmpty() != true) {
            kotlinx.coroutines.yield()
        }
    }

    private suspend fun ChatStore.awaitIdle() {
        while (streaming) kotlinx.coroutines.yield()
    }

    @Test
    fun `a stopped partial exports, imports and reopens as an assistant turn with its marker`() = runBlocking {
        val store = ChatStore(HoldableEngine(emitPartial = true), FakeContent(), conversations = FakeLibrary())

        store.send("اشرح لي", this)
        store.awaitAnswerText()
        store.stop()
        store.awaitIdle()

        val snapshot = store.exportSnapshot()!!
        assertEquals(listOf(Role.USER, Role.ASSISTANT), snapshot.turns.map { it.role })
        assertEquals("جزء من الإجابة", snapshot.turns[1].text)
        assertTrue(snapshot.turns[1].stopped)

        val json = ConversationExport.json(snapshot)
        assertTrue(json, json.contains("\"role\":\"ASSISTANT\""))
        assertTrue(json, json.contains("\"stopped\":true"))
        val decoded = ConversationExport.fromJson(json)!!
        assertEquals(Role.ASSISTANT, decoded.turns[1].role)
        assertTrue(decoded.turns[1].stopped)

        val parsed = ConversationImport.decode(json.toByteArray())
        assertTrue(parsed is ConversationImport.Parsed.Loaded)
        val imported = (parsed as ConversationImport.Parsed.Loaded).conversation
        assertEquals(Role.ASSISTANT, imported.turns[1].role)
        assertTrue(imported.turns[1].stopped)

        val result = store.importConversation(imported)
        assertTrue(result is ConversationImportResult.Imported)
        assertTrue(store.openConversation((result as ConversationImportResult.Imported).conversationId))
        val reopened = store.items[1] as ChatStore.Item.Assistant
        assertEquals("جزء من الإجابة", reopened.text)
        assertTrue(reopened.stopped)
        assertFalse(reopened.failed)
    }

    @Test
    fun `a stop before the first token exports only the question and no answer label`() = runBlocking {
        val store = ChatStore(HoldableEngine(emitPartial = false), FakeContent(), conversations = FakeLibrary())

        store.send("اشرح لي", this)
        assertTrue(store.items.lastOrNull() is ChatStore.Item.Assistant)
        store.stop()
        store.awaitIdle()

        val snapshot = store.exportSnapshot()!!
        assertEquals(listOf(Role.USER), snapshot.turns.map { it.role })
        assertEquals("اشرح لي", snapshot.turns[0].text)

        val json = ConversationExport.json(snapshot)
        assertFalse(json, json.contains("ASSISTANT"))
        assertTrue(json, json.contains("\"role\":\"USER\""))
        val markdown = ConversationExport.markdown(snapshot, "خطة السفر", "أنا", "سراق", "توقّفت الإجابة هنا، فهي غير مكتملة.")
        assertTrue(markdown, markdown.contains("**أنا**"))
        assertFalse(markdown, markdown.contains("**سراق**"))
        assertFalse(markdown, markdown.contains("توقّفت الإجابة هنا"))
    }
}
