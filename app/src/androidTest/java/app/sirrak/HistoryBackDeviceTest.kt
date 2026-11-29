package app.sirrak

import android.view.KeyEvent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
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
import app.sirrak.core.runtime.ContentRepository
import app.sirrak.core.runtime.DemoReply
import app.sirrak.core.runtime.ModelInfo
import app.sirrak.core.runtime.Suggestion
import app.sirrak.core.runtime.ThemeMode
import app.sirrak.feature.chat.ChatScreen
import app.sirrak.feature.chat.ChatStore
import app.sirrak.feature.chat.R as ChatR
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * docs/50 §7.3 row 4: system BACK from the conversation-history surface must close the history and return
 * to the chat, never finish the Activity. The history is local state of [ChatScreen], so the only
 * regression that catches the old behaviour is one that composes the real screen inside an Activity and
 * sends a real back key: the root navigator never has a page to pop here, and without the screen's own
 * BackHandler the Activity would be finished instead.
 *
 * The screen is composed with a bare [AppContext] (no slots contributed) and an in-memory [ChatStore], so
 * the test depends on neither the installed app state nor the network.
 */
@RunWith(AndroidJUnit4::class)
class HistoryBackDeviceTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val historyAction = context.getString(ChatR.string.action_history)
    private val historyTitle = context.getString(ChatR.string.history_title)

    private class EmptyContent : ContentRepository {
        override fun suggestions(): List<Suggestion> = emptyList()
        override fun models(): List<ModelInfo> = emptyList()
        override fun demoReply(prompt: String): DemoReply = DemoReply(emptyList(), emptyList())
    }

    /** One transcript-time failure shown by the chat, so the screen's own surfaces are reachable. */
    private fun showChat() {
        val content = EmptyContent()
        val store = ChatStore(DemoInferenceEngine(content, "Demo"), content)
        compose.setContent {
            CompositionLocalProvider(LocalAppContext provides AppContext(AppConfig())) {
                SirrakTheme(mode = ThemeMode.SYSTEM) {
                    ChatScreen(store = store, onOpenSettings = {}, onOpenModels = {})
                }
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun systemBackClosesHistoryAndKeepsTheConversationOnScreen() {
        showChat()
        compose.onAllNodesWithContentDescription(historyAction).onFirst().performClick()
        compose.onNodeWithText(historyTitle).assertIsDisplayed()

        // Delivered on the instrumentation thread, like a real back gesture to the window.
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.waitUntil(timeoutMillis = 2_000L) {
            compose.onAllNodesWithText(historyTitle).fetchSemanticsNodes().isEmpty()
        }

        compose.onNodeWithText(historyTitle).assertDoesNotExist()
        // The chat surface is back: its history action is on screen again, so the Activity still hosts it.
        compose.onAllNodesWithContentDescription(historyAction).assertCountEquals(1)
    }
}
