package app.sirrak.feature.chat

import app.sirrak.core.rag.EmbeddingStatus
import app.sirrak.core.rag.ExtractionSource
import app.sirrak.core.rag.RagChunk
import app.sirrak.core.rag.RagDocument
import app.sirrak.core.rag.RagDocumentStatus
import app.sirrak.core.rag.RagHit
import app.sirrak.core.rag.RagImportRejection
import app.sirrak.core.rag.RagImportResult
import app.sirrak.core.rag.RagLimits
import app.sirrak.core.rag.RagService
import app.sirrak.core.rag.RagStatus
import app.sirrak.core.runtime.AttemptStats
import app.sirrak.core.runtime.ChatTurn
import app.sirrak.core.runtime.ContentRepository
import app.sirrak.core.runtime.Conversation
import app.sirrak.core.runtime.ConversationLibrary
import app.sirrak.core.runtime.ConversationSummary
import app.sirrak.core.runtime.ConversationTitles
import app.sirrak.core.runtime.DemoReply
import app.sirrak.core.runtime.EngineCallPhase
import app.sirrak.core.runtime.EngineChunk
import app.sirrak.core.runtime.EngineHold
import app.sirrak.core.runtime.EngineHoldCause
import app.sirrak.core.runtime.EngineReasons
import app.sirrak.core.runtime.EngineStatus
import app.sirrak.core.runtime.InferenceEngine
import app.sirrak.core.runtime.ModelInfo
import app.sirrak.core.runtime.Role
import app.sirrak.core.runtime.Suggestion
import java.io.ByteArrayInputStream
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2.10.1: a model load or a document import can take many seconds, and the reader may open another
 * chat or send something else meanwhile. What waited must then land in its own chat or nowhere.
 */
class ChatStoreLateResultTest {

    private class FakeRag(
        initial: List<RagDocument> = listOf(document("d1", "مقدمة في القياس.pdf")),
        private val hits: List<RagHit> = listOf(hit()),
    ) : RagService {
        override val documents = MutableStateFlow(initial)
        override val status = MutableStateFlow(
            RagStatus(
                documentCount = initial.size,
                readyCount = initial.count { it.isReady },
                pendingCount = initial.count { it.status == RagDocumentStatus.EXTRACTED },
                embedding = EmbeddingStatus.Ready("embeddinggemma-2-270m", 768),
            ),
        )
        var retrieveCalls = 0
        var lastQuestion: String? = null
        var lastScope: List<String>? = null

        override fun findDocument(id: String): RagDocument? = documents.value.firstOrNull { it.id == id }
        override suspend fun import(source: ExtractionSource): RagImportResult =
            RagImportResult.Rejected(RagImportRejection.UNSUPPORTED_TYPE)
        override suspend fun delete(documentId: String): Boolean {
            documents.value = documents.value.filterNot { it.id == documentId }
            return true
        }
        override suspend fun reindex(documentId: String): Boolean = false
        override fun chunks(documentId: String): List<RagChunk> = emptyList()
        override fun searchDocuments(query: String): List<RagDocument> = documents.value
        override suspend fun retrieve(
            question: String,
            documentIds: List<String>,
            limits: RagLimits,
        ): List<RagHit> {
            retrieveCalls++
            lastQuestion = question
            lastScope = documentIds
            return hits
        }
    }

    private class FakeContent : ContentRepository {
        override fun suggestions(): List<Suggestion> = emptyList()
        override fun models(): List<ModelInfo> = emptyList()
        override fun demoReply(prompt: String): DemoReply = DemoReply(emptyList(), emptyList())
    }

    private class MemoryConversationLibrary : ConversationLibrary {
        private val stored = LinkedHashMap<String, Conversation>()
        private var active: String? = null
        private var next = 0

        override fun list(): List<ConversationSummary> = stored.values
            .sortedByDescending { it.updatedAt }
            .map { conversation ->
                ConversationSummary(
                    id = conversation.id,
                    title = conversation.title,
                    preview = conversation.turns.lastOrNull()?.text?.take(60).orEmpty(),
                    messageCount = conversation.turns.size,
                    updatedAt = conversation.updatedAt,
                    derivedTitle = ConversationTitles.derive(conversation.turns),
                )
            }

        override fun find(id: String): Conversation? = stored[id]

        override fun create(title: String?): Conversation {
            val created = Conversation("c-" + next++, title, createdAt = 0, updatedAt = 0)
            stored[created.id] = created
            return created
        }

        override fun save(conversation: Conversation): Boolean {
            if (stored[conversation.id] == null) return false
            stored[conversation.id] = conversation
            return true
        }

        override fun rename(id: String, title: String?): Boolean {
            val existing = stored[id] ?: return false
            stored[id] = existing.copy(title = title)
            return true
        }

        override fun delete(id: String): Boolean {
            stored.remove(id) ?: return false
            if (active == id) active = stored.keys.lastOrNull()
            return true
        }

        override fun activeId(): String? = active

        override fun setActiveId(id: String?): Boolean {
            active = id
            return true
        }
    }

    private class ScriptedEngine(first: EngineStatus) : InferenceEngine {
        override val id = "scripted"
        override val displayName = "Scripted"
        override val status = MutableStateFlow(first)
        var live = 0
        var maxLive = 0
        val asked = ArrayList<String>()
        var script: suspend (Int, suspend (EngineChunk) -> Unit) -> Unit = { _, emit ->
            emit(EngineChunk.Delta("NEW"))
            emit(EngineChunk.Completed(emptyList()))
        }
        override fun stream(prompt: String, history: List<ChatTurn>): Flow<EngineChunk> = flow {
            asked += prompt
            live++
            maxLive = maxOf(maxLive, live)
            try { script(asked.size) { emit(it) } } finally { live-- }
        }
    }

    /** A model load that ends only when the test opens [gate]. */
    private class SlowHost(private val engine: ScriptedEngine) : RetryModelHost {
        val gate = CompletableDeferred<Unit>()
        val restored = ArrayList<String>()
        override fun candidates() = listOf(RetryCandidate("m2", "Other", RetryFit.FITS))
        var current = "m"
        override fun currentModelId(): String? = current
        override suspend fun switchTo(modelId: String): Boolean = loadSelected().also { current = modelId }
        override suspend fun switchBack(modelId: String): Boolean {
            restored += modelId
            current = modelId
            return true
        }
        override suspend fun loadSelected(): Boolean {
            engine.status.value = EngineStatus.Loading("m")
            gate.await()
            engine.status.value = EngineStatus.Ready("m")
            return true
        }
    }

    private val held = EngineStatus.OnHold(
        EngineHold("m", "Model", EngineHoldCause.NATIVE_CRASH, EngineCallPhase.ANSWERING),
    )
    private val library = MemoryConversationLibrary()

    private fun chat(vararg turns: ChatTurn): String {
        val created = library.create(null)
        library.save(created.copy(turns = turns.toList()))
        return created.id
    }
    private fun texts(id: String) = library.find(id)!!.turns.map { it.text }
    private suspend fun spin() { repeat(200) { yield() } }
    private fun store(engine: ScriptedEngine, host: SlowHost) =
        ChatStore(engine, FakeContent(), conversations = library, retryHost = host)

    private val question = ChatTurn(Role.USER, "QB")
    private val answer = ChatTurn(Role.ASSISTANT, "GOOD-B")

    @Test
    fun `ask again does not touch a chat opened while the model loads`() = runBlocking {
        val a = chat(ChatTurn(Role.USER, "QA"))
        val b = chat(question, answer)
        library.setActiveId(a)
        val engine = ScriptedEngine(held)
        val host = SlowHost(engine)
        val store = store(engine, host)
        store.retryHeldAnswer(this); spin()
        assertTrue(store.openConversation(b))
        host.gate.complete(Unit); spin()
        assertEquals(listOf("QB", "GOOD-B"), texts(b))
        assertEquals(emptyList<String>(), engine.asked)
    }

    @Test
    fun `ask again answers the waiting question in its own chat`() = runBlocking {
        val a = chat(ChatTurn(Role.USER, "QA"))
        library.setActiveId(a)
        val engine = ScriptedEngine(held)
        val host = SlowHost(engine)
        val store = store(engine, host)
        host.gate.complete(Unit)
        store.retryHeldAnswer(this); spin()
        assertEquals(listOf("QA", "NEW"), texts(a))
    }

    @Test
    fun `ask again in a chat with a finished answer only loads the model`() = runBlocking {
        val b = chat(question, answer)
        library.setActiveId(b)
        val engine = ScriptedEngine(held)
        val host = SlowHost(engine)
        val store = store(engine, host)
        host.gate.complete(Unit)
        store.retryHeldAnswer(this); spin()
        assertEquals(listOf("QB", "GOOD-B"), texts(b))
        assertTrue(engine.status.value is EngineStatus.Ready)
        assertEquals(emptyList<String>(), engine.asked)
    }

    @Test
    fun `retry while the model is on hold loads it and answers`() = runBlocking {
        val b = chat(question, answer)
        library.setActiveId(b)
        val engine = ScriptedEngine(held)
        val host = SlowHost(engine)
        val store = store(engine, host)
        store.retry(this); spin()
        assertEquals("the old answer stays until the model is ready", listOf("QB", "GOOD-B"), texts(b))
        host.gate.complete(Unit); spin()
        assertEquals(listOf("QB", "NEW"), texts(b))
    }

    @Test
    fun `retry of an interrupted question while on hold loads the model and answers`() = runBlocking {
        val a = chat(ChatTurn(Role.USER, "QA"))
        library.setActiveId(a)
        val engine = ScriptedEngine(held)
        val host = SlowHost(engine)
        val store = store(engine, host)
        host.gate.complete(Unit)
        store.retryInterrupted(this); spin()
        assertEquals(listOf("QA", "NEW"), texts(a))
        assertFalse(store.interruptedTurn)
    }

    @Test
    fun `continue does not write into a chat opened while the model loads`() = runBlocking {
        val a = chat()
        val b = chat(question, answer)
        library.setActiveId(a)
        val engine = ScriptedEngine(EngineStatus.Ready("m"))
        engine.script = { n, emit ->
            emit(EngineChunk.Delta(if (n == 1) "PART-A" else "-MORE"))
            emit(if (n == 1) EngineChunk.Failed(EngineReasons.PROCESS_LOST) else EngineChunk.Completed(emptyList()))
        }
        val host = SlowHost(engine)
        val store = store(engine, host)
        store.send("QA", this); spin()
        store.continueAfterProcessLoss(this); spin()
        assertTrue(store.openConversation(b))
        host.gate.complete(Unit); spin()
        assertEquals(listOf("QB", "GOOD-B"), texts(b))
        assertEquals(listOf("QA", "PART-A"), texts(a))
        assertNull(store.processLost)
    }

    @Test
    fun `a question sent while continue reloads never makes two answers run at once`() = runBlocking {
        library.setActiveId(chat())
        val engine = ScriptedEngine(EngineStatus.Ready("m"))
        engine.script = { n, emit ->
            emit(EngineChunk.Delta("x"))
            if (n > 1) repeat(20) { yield() }
            emit(if (n == 1) EngineChunk.Failed(EngineReasons.PROCESS_LOST) else EngineChunk.Completed(emptyList()))
        }
        val host = SlowHost(engine)
        val store = store(engine, host)
        store.send("Q1", this); spin()
        store.continueAfterProcessLoss(this); spin()
        store.send("Q2", this); spin()
        host.gate.complete(Unit); spin()
        assertEquals(1, engine.maxLive)
        assertEquals(2, engine.asked.size)
        assertNull(store.processLost)
    }

    @Test
    fun `another model does not answer in a chat opened while it loads`() = runBlocking {
        val a = chat(ChatTurn(Role.USER, "QA"), ChatTurn(Role.ASSISTANT, "OLD-A"))
        val b = chat(question, answer)
        library.setActiveId(a)
        val engine = ScriptedEngine(EngineStatus.Ready("m"))
        val host = SlowHost(engine)
        val store = store(engine, host)
        store.retryWithAnotherModel(this, "m2"); spin()
        assertTrue(store.openConversation(b))
        host.gate.complete(Unit); spin()
        assertEquals(listOf("QB", "GOOD-B"), texts(b))
        assertEquals(listOf("QA", "OLD-A"), texts(a))
        assertEquals(emptyList<String>(), engine.asked)
        assertEquals("the reader's model comes back", listOf("m"), host.restored)
        assertEquals(ChatStore.RetryState.Idle, store.retryState)
    }

    @Test
    fun `leaving while another model answers keeps the old answer in its chat`() = runBlocking {
        val a = chat(ChatTurn(Role.USER, "QA"), ChatTurn(Role.ASSISTANT, "OLD-A"))
        val b = chat(question, answer)
        library.setActiveId(a)
        val engine = ScriptedEngine(EngineStatus.Ready("m"))
        engine.script = { _, _ -> CompletableDeferred<Unit>().await() }
        val host = SlowHost(engine)
        host.gate.complete(Unit)
        val store = store(engine, host)
        store.retryWithAnotherModel(this, "m2"); spin()
        assertEquals(1, engine.asked.size)
        store.stop()
        store.openConversation(b); spin()
        assertEquals(listOf("QB", "GOOD-B"), texts(b))
        assertEquals("OLD-A", texts(a).last())
        assertEquals(listOf("m"), host.restored)
    }

    @Test
    fun `opening a new chat leaves the finished answer finished`() = runBlocking {
        val a = chat()
        library.setActiveId(a)
        val store = store(ScriptedEngine(EngineStatus.Ready("m")), SlowHost(ScriptedEngine(held)))
        store.send("QA", this); spin()
        store.newConversation(); spin()
        assertEquals(listOf("QA", "NEW"), texts(a))
        assertFalse(library.find(a)!!.turns.last().stopped)
    }

    @Test
    fun `opening a new chat while an answer is written still marks it stopped`() = runBlocking {
        val a = chat()
        library.setActiveId(a)
        val engine = ScriptedEngine(EngineStatus.Ready("m"))
        engine.script = { _, emit ->
            emit(EngineChunk.Delta("PART"))
            CompletableDeferred<Unit>().await()
        }
        val store = store(engine, SlowHost(engine))
        store.send("QA", this); spin()
        store.newConversation(); spin()
        assertEquals(listOf("QA", "PART"), texts(a))
        assertTrue(library.find(a)!!.turns.last().stopped)
    }

    @Test
    fun `a finished answer that an earlier version marked stopped is shown as finished`() {
        val finished = answer.copy(stopped = true, stats = AttemptStats(generatedTokens = 21))
        library.setActiveId(chat(question, finished))
        val engine = ScriptedEngine(EngineStatus.Ready("m"))
        assertFalse((store(engine, SlowHost(engine)).items.last() as ChatStore.Item.Assistant).stopped)
        library.setActiveId(chat(question, answer.copy(stopped = true)))
        assertTrue((store(engine, SlowHost(engine)).items.last() as ChatStore.Item.Assistant).stopped)
    }

    @Test
    fun `an import that ends after the reader left joins the chat it was picked in`() = runBlocking {
        val a = chat(ChatTurn(Role.USER, "QA"))
        val b = chat(question)
        library.setActiveId(a)
        val rag = FakeRag()
        val gate = CompletableDeferred<Unit>()
        val media = object : ConversationMediaGateway {
            override suspend fun importDocument(
                conversationId: String,
                source: ExtractionSource,
                temporary: Boolean,
            ): ConversationMediaGateway.Result {
                gate.await()
                rag.documents.value = rag.documents.value + document("d-new", "x.pdf")
                return ConversationMediaGateway.Result.Imported("d-new")
            }
            override fun deleteForConversation(conversationId: String) = Unit
        }
        val store = ChatStore(
            ScriptedEngine(EngineStatus.Ready("m")), FakeContent(),
            conversations = library, rag = rag, conversationMedia = media,
        )
        store.refreshRagState()
        val source = ExtractionSource("x.pdf", "application/pdf", 1L) { ByteArrayInputStream(byteArrayOf(1)) }
        store.importDocument(source, this, temporary = true); spin()
        assertTrue(store.openConversation(b))
        gate.complete(Unit); spin()
        assertEquals(emptyList<String>(), store.documentScope)
        assertEquals(emptyList<String>(), library.find(b)!!.documentIds)
        assertEquals(listOf("d-new"), library.find(a)!!.documentIds)
        assertEquals("the messages stay", listOf("QA"), texts(a))
        assertTrue(store.openConversation(a)); spin()
        assertEquals(listOf("d-new"), store.documentScope)
    }

    private companion object {
        fun document(
            id: String,
            name: String,
            status: RagDocumentStatus = RagDocumentStatus.READY,
        ): RagDocument = RagDocument(
            id = id,
            displayName = name,
            formatId = "pdf",
            sizeBytes = 4096,
            importedAt = 0,
            pageCount = 4,
            chunkCount = 6,
            status = status,
        )

        fun hit(): RagHit = RagHit(
            documentId = "d1",
            documentName = "مقدمة في القياس.pdf",
            chunk = RagChunk(
                id = "c1",
                documentId = "d1",
                ordinal = 0,
                text = "القياس حمل معلوم على معلوم لاستخراج حكم شرعي.",
                page = 3,
            ),
            rank = 1,
            fusedScore = 0.9f,
        )
    }
}
