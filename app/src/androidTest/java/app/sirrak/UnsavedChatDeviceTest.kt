package app.sirrak

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.sirrak.core.design.LocalAppContext
import app.sirrak.core.design.SirrakTheme
import app.sirrak.core.runtime.AppConfig
import app.sirrak.core.runtime.AppContext
import app.sirrak.core.runtime.ChatTurn
import app.sirrak.core.runtime.ContentRepository
import app.sirrak.core.runtime.Conversation
import app.sirrak.core.runtime.ConversationLibrary
import app.sirrak.core.runtime.ConversationRecovery
import app.sirrak.core.runtime.ConversationSummary
import app.sirrak.core.runtime.DemoReply
import app.sirrak.core.runtime.EngineChunk
import app.sirrak.core.runtime.EngineStatus
import app.sirrak.core.runtime.InferenceEngine
import app.sirrak.core.runtime.ModelInfo
import app.sirrak.core.runtime.Suggestion
import app.sirrak.core.runtime.ThemeMode
import app.sirrak.core.runtime.UnfinishedChats
import app.sirrak.feature.chat.ChatScreen
import app.sirrak.feature.chat.ChatStore
import app.sirrak.feature.chat.R as ChatR
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 2.7.1 UI-1 and UI-6, device flows (docs/89 test table, "Leaving an unsaved chat" and "Recovered
 * chats"): the real [ChatScreen] composed in an Activity, driving the real [ChatStore] state machine.
 *
 * - Leaving an unsaved chat waits for the write in flight, then asks; a retry that fails keeps
 *   asking; only "leave without saving" gives the unsaved part up, and the new chat then has
 *   nothing pending.
 * - Recovered chats are restored, discarded or kept quiet only by a tap; a discard is confirmed
 *   first, and unreadable leftovers are kept when the notice is closed.
 *
 * The library and recovery fakes make the saves fail or report leftovers on purpose; nothing here
 * depends on the installed app's data, a model or the network.
 */
@RunWith(AndroidJUnit4::class)
class UnsavedChatDeviceTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val newChat = context.getString(ChatR.string.action_new_chat)
    private val historyAction = context.getString(ChatR.string.action_history)
    private val leaveTitle = context.getString(ChatR.string.leave_unsaved_title)
    private val saveAgain = context.getString(ChatR.string.action_save_again)
    private val leaveWithout = context.getString(ChatR.string.action_leave_unsaved)
    private val restoreLabel = context.getString(ChatR.string.action_restore)
    private val deleteLabel = context.getString(ChatR.string.action_delete)
    private val closeLabel = context.getString(ChatR.string.action_close)
    private val discardTitle = context.getString(ChatR.string.history_discard_title)
    private val cancelLabel = context.getString(ChatR.string.action_cancel)

    /** Answers at once, or only after [beforeAnswer] when a test needs the question written first. */
    private class AnswerEngine(private val beforeAnswer: () -> Unit = {}) : InferenceEngine {
        override val id = "answer"
        override val displayName = "Answer"
        override val status = MutableStateFlow<EngineStatus>(EngineStatus.Ready("Qwen"))

        override fun stream(prompt: String, history: List<ChatTurn>): Flow<EngineChunk> = flow {
            withContext(Dispatchers.IO) { beforeAnswer() }
            emit(EngineChunk.Delta("هذا جواب عربي واضح."))
            emit(EngineChunk.Completed(emptyList()))
        }

        override fun stop() = Unit
    }

    private class EmptyContent : ContentRepository {
        override fun suggestions(): List<Suggestion> = emptyList()
        override fun models(): List<ModelInfo> = emptyList()
        override fun demoReply(prompt: String): DemoReply = DemoReply(emptyList(), emptyList())
    }

    /**
     * A library whose first write blocks until the test releases it, and whose writes always fail
     * with a full disk. It records every snapshot it was asked to write, so the test can see what
     * the store tried to save and that nothing was tried after the user left.
     */
    private class BlockingFailingLibrary : ConversationLibrary {
        val firstWriteEntered = CountDownLatch(1)
        val releaseFirstWrite = CountDownLatch(1)
        val snapshots = CopyOnWriteArrayList<List<ChatTurn>>()
        @Volatile var attempts = 0
        @Volatile var creates = 0
        @Volatile var deletes = 0
        private var active: String? = null

        override fun list(): List<ConversationSummary> = emptyList()

        override fun find(id: String): Conversation? = null

        override fun create(title: String?): Conversation {
            creates++
            val id = "c" + creates
            active = id
            return Conversation(id = id, title = title, createdAt = creates.toLong(), updatedAt = creates.toLong())
        }

        override fun save(conversation: Conversation): Boolean {
            val attempt = synchronized(this) { attempts++ }
            snapshots += conversation.turns
            if (attempt == 0) {
                firstWriteEntered.countDown()
                releaseFirstWrite.await(20, TimeUnit.SECONDS)
            }
            throw IOException("No space left on device")
        }

        override fun rename(id: String, title: String?): Boolean = false

        override fun delete(id: String): Boolean {
            deletes++
            return true
        }

        override fun activeId(): String? = active

        override fun setActiveId(id: String?): Boolean {
            active = id
            return true
        }
    }

    /** Leftovers as an earlier process would have left them; counts what the user chose. */
    private class FakeRecovery(
        @Volatile var recoverable: Int,
        @Volatile var unreadable: Int,
    ) : ConversationRecovery {
        @Volatile var restoreCalls = 0
        @Volatile var discardCalls = 0
        @Volatile var keepUnreadableCalls = 0
        @Volatile var openedAtRestore: String? = null
        override fun unfinished(): UnfinishedChats = UnfinishedChats(recoverable, unreadable)

        override fun restoreUnfinished(openId: String?, copyTitle: (String) -> String): UnfinishedChats {
            restoreCalls++
            openedAtRestore = openId
            recoverable = 0
            return unfinished()
        }

        override fun discardUnfinished() {
            discardCalls++
            recoverable = 0
        }

        override fun keepUnreadable() {
            keepUnreadableCalls++
            unreadable = 0
        }
    }

    private fun showChat(store: ChatStore) {
        compose.setContent {
            CompositionLocalProvider(LocalAppContext provides AppContext(AppConfig())) {
                SirrakTheme(mode = ThemeMode.SYSTEM) {
                    ChatScreen(store = store, onOpenSettings = {}, onOpenModels = {})
                }
            }
        }
        compose.waitForIdle()
    }

    private fun dialogNode(text: String) = compose.onNode(hasText(text) and hasAnyAncestor(isDialog()))

    @Test
    fun leavingAnUnsavedChatWaitsForTheWriteThenAsksBeforeGivingItUp() {
        val library = BlockingFailingLibrary()
        val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val store = ChatStore(
            // The saver skips a snapshot that a newer one overtakes before its write starts, so an instant
            // answer could replace the question-only write this test is about.
            engine = AnswerEngine { library.firstWriteEntered.await(15, TimeUnit.SECONDS) },
            library = EmptyContent(),
            appScope = appScope,
            conversations = library,
        )
        try {
            showChat(store)
            compose.runOnUiThread { store.send("سؤال عربي واضح؟", appScope) }

            // The question is written before the answer is generated; the write is in flight.
            assertTrue("the first write never started", library.firstWriteEntered.await(15, TimeUnit.SECONDS))
            assertEquals("the question must be the first snapshot written", 1, library.snapshots[0].size)
            compose.waitUntil(timeoutMillis = 15_000L) { !store.streaming }

            // Leaving now must wait for that write instead of asking at once.
            compose.onAllNodesWithContentDescription(newChat).onFirst().performClick()
            compose.waitForIdle()
            assertTrue(
                "the leave dialog must not appear while the write is still in flight",
                compose.onAllNodesWithText(leaveTitle).fetchSemanticsNodes().isEmpty(),
            )
            assertTrue("the store must still be saving while the write is blocked", store.saving)

            // Let the write fail; only now does the dialog ask.
            library.releaseFirstWrite.countDown()
            compose.waitUntil(timeoutMillis = 15_000L) {
                compose.onAllNodesWithText(leaveTitle).fetchSemanticsNodes().isNotEmpty()
            }
            val attemptsAtDialog = library.attempts
            assertTrue("a failed save must raise saveFailure", store.saveFailure)
            assertTrue(
                "the answer snapshot must have been attempted too",
                library.snapshots.any { it.size == 2 },
            )

            // "Save again" retries and, failing again, keeps asking instead of leaving.
            dialogNode(saveAgain).performClick()
            compose.waitUntil(timeoutMillis = 15_000L) { library.attempts > attemptsAtDialog && !store.saving }
            compose.waitForIdle()
            assertTrue(
                "the dialog must stay when the retry fails",
                compose.onAllNodesWithText(leaveTitle).fetchSemanticsNodes().isNotEmpty(),
            )
            assertTrue("the chat must not have been left", library.creates == 1)

            // Only "leave without saving" gives the unsaved part up; the new chat starts clean.
            dialogNode(leaveWithout).performClick()
            compose.waitUntil(timeoutMillis = 15_000L) {
                compose.onAllNodesWithText(leaveTitle).fetchSemanticsNodes().isEmpty()
            }
            compose.waitForIdle()
            val attemptsAfterLeaving = library.attempts
            assertTrue("leaving must open a fresh conversation", library.creates >= 2)
            assertTrue("the new chat must be empty", store.items.isEmpty())
            assertFalse("the new chat must not inherit the failed save", store.saveFailure)
            val firstId = "c1"
            assertNotEquals("the store must be on a new conversation", firstId, library.activeId())
            Thread.sleep(300)
            assertEquals("nothing may be written for the abandoned chat after leaving", attemptsAfterLeaving, library.attempts)
        } finally {
            library.releaseFirstWrite.countDown()
            appScope.cancel()
        }
    }

    @Test
    fun recoveredChatsAreRestoredThenUnreadableOnesAreKeptWhenClosed() {
        val recovery = FakeRecovery(recoverable = 1, unreadable = 1)
        val store = ChatStore(engine = AnswerEngine(), library = EmptyContent(), recovery = recovery)
        showChat(store)

        compose.onAllNodesWithContentDescription(historyAction).onFirst().performClick()
        compose.waitUntil(timeoutMillis = 10_000L) {
            compose.onAllNodesWithText(restoreLabel).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(restoreLabel).performClick()
        compose.waitUntil(timeoutMillis = 10_000L) {
            compose.onAllNodesWithText(restoreLabel).fetchSemanticsNodes().isEmpty()
        }
        compose.waitForIdle()
        assertEquals("restore must run once", 1, recovery.restoreCalls)
        assertEquals("nothing was on screen, so no open chat is passed", null, recovery.openedAtRestore)
        assertEquals("restorable leftovers are gone", 0, store.unfinishedChats.recoverable)
        assertEquals("unreadable leftovers are still reported", 1, store.unfinishedChats.unreadable)
        assertEquals("closing must not have run yet", 0, recovery.keepUnreadableCalls)

        // The unreadable leftover keeps the notice alive with only "close"; closing keeps its file.
        compose.onNodeWithText(closeLabel).assertIsDisplayed()
        compose.onNodeWithText(closeLabel).performClick()
        compose.waitUntil(timeoutMillis = 10_000L) {
            compose.onAllNodesWithText(closeLabel).fetchSemanticsNodes().isEmpty()
        }
        compose.waitForIdle()
        assertEquals("closing must ask the recovery to keep the unreadable file", 1, recovery.keepUnreadableCalls)
        assertTrue("the notice is gone after closing", store.unfinishedChats.isEmpty)
    }

    @Test
    fun discardingRecoveredChatsNeedsConfirmation() {
        val recovery = FakeRecovery(recoverable = 2, unreadable = 0)
        val store = ChatStore(engine = AnswerEngine(), library = EmptyContent(), recovery = recovery)
        showChat(store)

        compose.onAllNodesWithContentDescription(historyAction).onFirst().performClick()
        compose.waitUntil(timeoutMillis = 10_000L) {
            compose.onAllNodesWithText(deleteLabel).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(deleteLabel).performClick()
        compose.waitUntil(timeoutMillis = 10_000L) {
            compose.onAllNodesWithText(discardTitle).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals("the dialog must not discard anything by itself", 0, recovery.discardCalls)

        compose.onNodeWithText(cancelLabel).performClick()
        compose.waitUntil(timeoutMillis = 10_000L) {
            compose.onAllNodesWithText(discardTitle).fetchSemanticsNodes().isEmpty()
        }
        compose.waitForIdle()
        assertEquals("cancel must keep the leftovers", 0, recovery.discardCalls)
        assertTrue(
            "the notice must still be there after cancel",
            compose.onAllNodesWithText(deleteLabel).fetchSemanticsNodes().isNotEmpty(),
        )

        compose.onNodeWithText(deleteLabel).performClick()
        compose.waitUntil(timeoutMillis = 10_000L) {
            compose.onAllNodesWithText(discardTitle).fetchSemanticsNodes().isNotEmpty()
        }
        dialogNode(deleteLabel).performClick()
        compose.waitUntil(timeoutMillis = 10_000L) {
            compose.onAllNodesWithText(deleteLabel).fetchSemanticsNodes().isEmpty()
        }
        compose.waitForIdle()
        assertEquals("only the confirmation discards", 1, recovery.discardCalls)
        assertTrue("the notice is gone after discarding", store.unfinishedChats.isEmpty)
        assertEquals("no restore was asked for", 0, recovery.restoreCalls)
    }
}
