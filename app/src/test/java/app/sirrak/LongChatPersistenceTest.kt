package app.sirrak

import app.sirrak.core.runtime.ChatTurn
import app.sirrak.core.runtime.ContentRepository
import app.sirrak.core.runtime.DemoReply
import app.sirrak.core.runtime.EngineChunk
import app.sirrak.core.runtime.EngineStatus
import app.sirrak.core.runtime.InferenceEngine
import app.sirrak.core.runtime.ModelInfo
import app.sirrak.core.runtime.Role
import app.sirrak.core.runtime.Suggestion
import app.sirrak.FileConversationLibrary.Companion.CONVERSATIONS_DIR
import app.sirrak.FileConversationLibrary.Companion.INDEX_FILE
import app.sirrak.feature.chat.ChatStore
import app.sirrak.storage.AtomicFiles
import app.sirrak.storage.FaultyFileOps
import app.sirrak.storage.FileOps
import app.sirrak.storage.RealFileOps
import java.io.File
import java.io.OutputStream
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * 2.7.1 AC-13 (docs/89):
 *  - a chat longer than 200 turns keeps EVERY turn after save and reopen (only the engine's history
 *    is capped at 200);
 *  - saving a 200-turn chat among 1,000 chats never writes on the calling (UI) thread.
 *
 * The library and store are the production classes; the only additions are a fake engine, a
 * deterministic clock/id source and — for the thread assertion — a recording [FileOps] that logs
 * which thread performed every write/sync/rename.
 */
class LongChatPersistenceTest {

    @get:Rule
    val temp = TemporaryFolder()

    private class AnswerEngine : InferenceEngine {
        override val id = "answer"
        override val displayName = "Answer"
        override val status = MutableStateFlow<EngineStatus>(EngineStatus.Ready("Qwen"))

        @Volatile
        var lastHistorySize: Int = -1

        override fun stream(prompt: String, history: List<ChatTurn>): Flow<EngineChunk> = flow {
            lastHistorySize = history.size
            emit(EngineChunk.Delta("جواب أخير واضح."))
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

    private fun turns(count: Int): List<ChatTurn> = List(count) { index ->
        ChatTurn(
            role = if (index % 2 == 0) Role.USER else Role.ASSISTANT,
            text = "turn ${index + 1}",
        )
    }

    @Test
    fun `a chat longer than 200 turns keeps every turn after save and reopen`() = runBlocking {
        val root = temp.root
        var clock = 1_000L
        var sequence = 0
        fun files() = AtomicFiles(FaultyFileOps(), sync = false, sweepLeftovers = false)
        fun library() = FileConversationLibrary(
            dir = root,
            clock = { clock++ },
            nextId = { "chat-${sequence++}" },
            files = files(),
        )

        val seed = library()
        val created = seed.create()
        val original = turns(220)
        assertTrue(seed.save(created.copy(turns = original)))

        // A fresh library (a new process, in effect) reads every turn back, in order.
        val firstReopen = library()
        val readTurns = firstReopen.find(created.id)!!.turns
        assertEquals("all 220 turns must be on disk", 220, readTurns.size)
        assertEquals("no turn may be dropped, changed or reordered", original, readTurns)

        // ChatStore restores the 220 turns into the transcript the reader sees.
        val engine = AnswerEngine()
        val store = ChatStore(engine, FakeContent(), conversations = firstReopen)
        assertEquals(created.id, store.conversationId)
        assertEquals("the store must show every turn", 220, store.items.size)
        assertEquals(
            "the restored transcript matches the saved turns",
            original.map { it.text },
            store.items.map { (it as? ChatStore.Item.User)?.text ?: (it as ChatStore.Item.Assistant).text },
        )

        // One more exchange: the engine gets only its capped 200-turn history, while the file and the
        // reopened transcript keep all 222 turns.
        store.send("سؤال أخير؟", this)
        store.awaitIdle()
        assertFalse("the final save must succeed", store.saveFailure)
        assertEquals("only the engine history is capped at 200 turns", 200, engine.lastHistorySize)

        val afterSave = firstReopen.find(created.id)!!.turns
        assertEquals("the old 220 turns plus the new exchange stay on disk", 222, afterSave.size)
        assertEquals(original, afterSave.take(220))
        assertEquals("سؤال أخير؟", afterSave[220].text)
        assertEquals(Role.USER, afterSave[220].role)
        assertEquals("جواب أخير واضح.", afterSave[221].text)
        assertEquals(Role.ASSISTANT, afterSave[221].role)

        // Reopen with yet another fresh library and a fresh store: every one of the 222 turns is there.
        val secondReopen = library()
        val reopenedTurns = secondReopen.find(created.id)!!.turns
        assertEquals("a reopened 222-turn chat must keep every turn", 222, reopenedTurns.size)
        assertEquals(afterSave, reopenedTurns)
        val reopenedStore = ChatStore(AnswerEngine(), FakeContent(), conversations = secondReopen)
        assertEquals(222, reopenedStore.items.size)
        assertEquals(
            afterSave.map { it.text },
            reopenedStore.items.map { (it as? ChatStore.Item.User)?.text ?: (it as ChatStore.Item.Assistant).text },
        )
        assertEquals(222, reopenedStore.exportSnapshot()!!.turns.size)
    }

    @Test
    fun `saving a 200-turn chat among 1000 chats writes off the calling thread`() = runBlocking {
        val root = temp.root
        var clock = 1_000L
        var sequence = 0
        // Seeding 1,000 chats is the fixture, not the measured write. Creating them through the
        // library one by one rewrites the whole index on every create (O(n^2)), which takes minutes;
        // instead the library creates the target chat and its empty transcript, and the other 999
        // chats are copies of that transcript the library itself wrote, with their own id and
        // timestamps. The index is then removed, so the reopened library rebuilds it from all 1,000
        // transcript files (the production cold-start path) and the measured save below runs the
        // production sync=true writer with a recording FileOps among all 1,000 chats.
        val seed = FileConversationLibrary(
            dir = root,
            clock = { clock++ },
            nextId = { "c-${(sequence++).toString().padStart(4, '0')}" },
            files = AtomicFiles(FaultyFileOps(), sync = false, sweepLeftovers = false),
        )
        val conversationsDir = File(root, CONVERSATIONS_DIR)
        val target = seed.create()
        val template = Json.parseToJsonElement(File(conversationsDir, "${target.id}.json").readText()).jsonObject
        repeat(999) {
            val id = "c-${(sequence++).toString().padStart(4, '0')}"
            val clone = JsonObject(
                template + mapOf(
                    "id" to JsonPrimitive(id),
                    "createdAt" to JsonPrimitive(clock++),
                    "updatedAt" to JsonPrimitive(clock++),
                ),
            )
            File(conversationsDir, "$id.json").writeText(clone.toString())
        }
        val targetTurns = turns(200)
        assertTrue(seed.save(target.copy(turns = targetTurns)))
        assertTrue("the fixture must be 1,000 transcripts", File(conversationsDir, INDEX_FILE).delete())

        val operationThreads = CopyOnWriteArrayList<String>()
        val recording = object : FileOps {
            override fun write(file: File, sync: Boolean, content: (OutputStream) -> Unit) {
                operationThreads += Thread.currentThread().name
                RealFileOps.write(file, sync, content)
            }

            override fun sync(file: File) {
                operationThreads += Thread.currentThread().name
                RealFileOps.sync(file)
            }

            override fun replace(source: File, target: File) {
                operationThreads += Thread.currentThread().name
                RealFileOps.replace(source, target)
            }

            override fun delete(file: File): Boolean = RealFileOps.delete(file)
        }
        val library = FileConversationLibrary(
            dir = root,
            clock = { clock++ },
            files = AtomicFiles(recording, sync = true, sweepLeftovers = false),
        )
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val store = ChatStore(AnswerEngine(), FakeContent(), appScope = scope, conversations = library)
            assertEquals(target.id, store.conversationId)
            assertEquals("the active 200-turn chat is restored before the measured save", 200, store.items.size)

            // Opening the store writes the index (active id) on this thread; only the save is measured.
            operationThreads.clear()
            val callingThread = Thread.currentThread().name

            store.send("سؤال بعد 200 دور؟", this)

            val deadline = System.currentTimeMillis() + 60_000L
            while (System.currentTimeMillis() < deadline) {
                val persisted = library.find(target.id)?.turns?.size
                if (persisted == 202 && !store.streaming && !store.saving && !store.saveFailure) break
                Thread.sleep(10)
            }
            assertTrue(
                "timed out waiting for the 202-turn save; on disk=" +
                    "${library.find(target.id)?.turns?.size}, saving=${store.saving}, streaming=${store.streaming}",
                library.find(target.id)?.turns?.size == 202 && !store.streaming && !store.saving,
            )
            assertFalse("the save must not have failed", store.saveFailure)

            assertTrue("the measured save must have performed file operations", operationThreads.isNotEmpty())
            assertFalse(
                "saving the chat wrote on the calling thread $callingThread: $operationThreads",
                operationThreads.contains(callingThread),
            )
            assertTrue(
                "every write of the measured save must run on a coroutine IO worker, saw $operationThreads",
                operationThreads.all { it.startsWith("DefaultDispatcher-worker") },
            )
            assertEquals("the fixture still holds 1,000 chats", 1_000, library.list().size)
            val saved = library.find(target.id)!!.turns
            assertEquals("the 200 old turns and the new exchange", 202, saved.size)
            assertEquals(targetTurns, saved.take(200))
            assertEquals("سؤال بعد 200 دور؟", saved[200].text)
            assertEquals("جواب أخير واضح.", saved[201].text)

            // A fresh library (a new process, in effect) reopens the 202-turn chat among the 1,000.
            val reopened = FileConversationLibrary(
                root,
                files = AtomicFiles(FaultyFileOps(), sweepLeftovers = false),
            )
            assertEquals(1_000, reopened.list().size)
            assertEquals(202, reopened.find(target.id)!!.turns.size)
            assertEquals(targetTurns, reopened.find(target.id)!!.turns.take(200))
        } finally {
            scope.cancel()
        }
    }
}
