package app.sirrak

import android.os.Looper
import android.os.StrictMode
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.sirrak.core.runtime.ChatTurn
import app.sirrak.core.runtime.ContentRepository
import app.sirrak.core.runtime.DemoReply
import app.sirrak.core.runtime.EngineChunk
import app.sirrak.core.runtime.EngineStatus
import app.sirrak.core.runtime.InferenceEngine
import app.sirrak.core.runtime.ModelInfo
import app.sirrak.core.runtime.Role
import app.sirrak.core.runtime.Suggestion
import app.sirrak.feature.chat.ChatStore
import app.sirrak.storage.AtomicFiles
import app.sirrak.storage.FileOps
import app.sirrak.storage.RealFileOps
import java.io.File
import java.io.OutputStream
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 2.7.1 AC-13, device (strict-mode) half (docs/89):
 * "saving a 200-turn chat among 1,000 chats never writes on the main thread".
 *
 * The JVM test (LongChatPersistenceTest) proved the same with a recording FileOps and a
 * Default-dispatcher scope. Here the production classes run on the device with a Main.immediate
 * app scope, the save is started from the main thread, and Android's StrictMode watches the main
 * thread for disk writes while the real store and saver persist the 202-turn transcript among
 * 1,000 chats. Both a StrictMode violation and a recorded file operation on the main thread fail
 * the test. A fresh library then reopens the 1,000 chats and the 202 turns.
 */
@RunWith(AndroidJUnit4::class)
class LongChatStrictModeDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    private class AnswerEngine : InferenceEngine {
        override val id = "answer"
        override val displayName = "Answer"
        override val status = MutableStateFlow<EngineStatus>(EngineStatus.Ready("Qwen"))
        override fun stream(prompt: String, history: List<ChatTurn>): Flow<EngineChunk> = flow {
            emit(EngineChunk.Delta("جواب أخير واضح."))
            emit(EngineChunk.Completed(emptyList()))
        }
        override fun stop() = Unit
    }

    private class EmptyContent : ContentRepository {
        override fun suggestions(): List<Suggestion> = emptyList()
        override fun models(): List<ModelInfo> = emptyList()
        override fun demoReply(prompt: String): DemoReply = DemoReply(emptyList(), emptyList())
    }

    private fun turns(count: Int): List<ChatTurn> = List(count) { index ->
        ChatTurn(
            role = if (index % 2 == 0) Role.USER else Role.ASSISTANT,
            text = "turn ${index + 1}",
        )
    }

    @Test
    fun savingA200TurnChatAmong1000NeverWritesOnTheMainThread() {
        val root = File(context.filesDir, "strict-long-chat")
        root.deleteRecursively()
        var clock = 1_000L
        var sequence = 0
        val conversationsDir = File(root, FileConversationLibrary.CONVERSATIONS_DIR)

        // Fixture (not measured): one target chat, 999 transcript copies the library itself wrote,
        // then the 200 turns saved into the target so it is the newest/active chat; the index is
        // removed so the reopened library rebuilds it from all 1,000 transcripts.
        val target: app.sirrak.core.runtime.Conversation
        run {
            val seed = FileConversationLibrary(
                dir = root,
                clock = { clock++ },
                nextId = { "c-${(sequence++).toString().padStart(4, '0')}" },
                files = AtomicFiles(sync = false, sweepLeftovers = false),
            )
            target = seed.create()
            val template = Json.parseToJsonElement(
                File(conversationsDir, "${target.id}.json").readText(),
            ).jsonObject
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
            assertTrue(seed.save(target.copy(turns = turns(200))))
            assertTrue("the fixture must be 1,000 transcripts", File(conversationsDir, FileConversationLibrary.INDEX_FILE).delete())
        }
        val targetTurns = turns(200)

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
        val mainThreadName = Looper.getMainLooper().thread.name
        val violations = CopyOnWriteArrayList<String>()
        val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        try {
            val store = ChatStore(AnswerEngine(), EmptyContent(), appScope = appScope, conversations = library)
            assertEquals("the active 200-turn chat is restored", target.id, store.conversationId)
            assertEquals(200, store.items.size)

            // Opening the store writes the active index; only the measured save is watched.
            operationThreads.clear()
            instrumentation.runOnMainSync {
                val policy = StrictMode.ThreadPolicy.Builder()
                    .detectDiskWrites()
                    .penaltyListener(
                        Executor { command -> command.run() },
                        StrictMode.OnThreadViolationListener { violation ->
                            violations += violation.stackTrace.take(10).joinToString(" <- ") { it.toString() }
                        },
                    )
                    .build()
                StrictMode.setThreadPolicy(policy)
            }
            // The send starts on the main thread, as a tap in the chat screen does.
            instrumentation.runOnMainSync {
                appScope.launch { store.send("سؤال بعد 200 دور؟", appScope) }
            }

            val deadline = System.currentTimeMillis() + 120_000L
            while (System.currentTimeMillis() < deadline) {
                val persisted = library.find(target.id)?.turns?.size
                if (persisted == 202 && !store.streaming && !store.saving && !store.saveFailure) break
                Thread.sleep(20)
            }
            assertFalse("the save must not have failed", store.saveFailure)
            assertFalse("the store must not still be saving", store.saving)
            assertFalse("the store must not still be streaming", store.streaming)
            assertEquals(
                "the 200 old turns and the new exchange must be on disk",
                202,
                library.find(target.id)?.turns?.size,
            )
            assertTrue("the measured save must have performed file operations", operationThreads.isNotEmpty())
            assertFalse(
                "saving the chat wrote on the main thread $mainThreadName: $operationThreads",
                operationThreads.contains(mainThreadName),
            )
            assertTrue(
                "StrictMode saw a disk write on the main thread: $violations",
                violations.isEmpty(),
            )

            val saved = library.find(target.id)!!.turns
            assertEquals(targetTurns, saved.take(200))
            assertEquals("سؤال بعد 200 دور؟", saved[200].text)
            assertEquals("جواب أخير واضح.", saved[201].text)
            assertEquals("the fixture still holds 1,000 chats", 1_000, library.list().size)

            // A fresh library reopens the 202-turn chat among the 1,000.
            val reopened = FileConversationLibrary(root, files = AtomicFiles(sweepLeftovers = false))
            assertEquals(1_000, reopened.list().size)
            assertEquals(202, reopened.find(target.id)!!.turns.size)
            assertEquals(targetTurns, reopened.find(target.id)!!.turns.take(200))
        } finally {
            instrumentation.runOnMainSync {
                StrictMode.setThreadPolicy(StrictMode.ThreadPolicy.LAX)
            }
            appScope.cancel()
            root.deleteRecursively()
        }
    }
}
