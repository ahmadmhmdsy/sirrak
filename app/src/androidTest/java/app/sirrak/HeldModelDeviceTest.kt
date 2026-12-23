package app.sirrak

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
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
import app.sirrak.core.runtime.DemoReply
import app.sirrak.core.runtime.EngineCallPhase
import app.sirrak.core.runtime.EngineChunk
import app.sirrak.core.runtime.EngineExit
import app.sirrak.core.runtime.EngineExitReason
import app.sirrak.core.runtime.EngineHold
import app.sirrak.core.runtime.EngineHoldCause
import app.sirrak.core.runtime.EngineStatus
import app.sirrak.core.runtime.InferenceEngine
import app.sirrak.core.runtime.InstalledModel
import app.sirrak.core.runtime.ModelInfo
import app.sirrak.core.runtime.Suggestion
import app.sirrak.core.runtime.ThemeMode
import app.sirrak.engine.llamacpp.LlamaCppEngine
import app.sirrak.feature.chat.ChatScreen
import app.sirrak.feature.chat.ChatStore
import app.sirrak.feature.chat.RetryCandidate
import app.sirrak.feature.chat.RetryModelHost
import app.sirrak.feature.chat.R as ChatR
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 2.7.1 (docs/89 E5 / AC-4): the held-model path on device.
 *
 *  - The production [EngineCrashGuard] + [LlamaCppEngine] read a crash marker and persisted
 *    hold.state left by an earlier process (fake pid, clock and exit fact, since a device test cannot
 *    kill a process) and put the engine in [EngineStatus.OnHold], not Loading/Ready.
 *  - The composed [ChatScreen] shows the UI-2 / UI-3 notice for that hold, does not load the model by
 *    itself, and performs exactly one explicit load on "Try it again" / "Ask again" (or opens the
 *    model surface on "Choose another model") through the production [RetryModelHost] seam.
 *
 * Needs a device/emulator. It is NOT run in a JVM-only check; a skipped device run is not evidence.
 */
@RunWith(AndroidJUnit4::class)
class HeldModelDeviceTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private lateinit var scratch: File

    @Before
    fun setUp() {
        scratch = File(context.cacheDir, "held-model-" + UUID.randomUUID()).apply { mkdirs() }
    }

    @After
    fun tearDown() {
        scratch.deleteRecursively()
    }

    // ---- production guard + engine ----------------------------------------------------------------

    @Test
    fun a_marker_and_hold_state_from_an_earlier_process_keep_the_real_engine_on_hold() {
        val model = InstalledModel(
            id = "model-1",
            displayName = "Qwen 2.5 0.5B",
            path = File(scratch, "models/qwen.gguf").absolutePath,
            sizeBytes = 491_400_032L,
            quantization = "Q4_K_M",
        )

        // Earlier process: it entered nativeLoadModel, so the marker was written and afterLoad never
        // ran (the process died inside the native call).
        val dead = EngineCrashGuard(
            filesDir = scratch,
            appVersion = "2.7.1",
            exitFacts = { emptyList() },
            clock = { 20_000L },
            processId = { 100 },
        )
        dead.beforeLoad(model)
        assertTrue("the marker must exist before the crash", File(scratch, "engine-guard/call.marker").isFile)

        // Next process: Android's exit record reports the native crash of the marker's process.
        val guard = EngineCrashGuard(
            filesDir = scratch,
            appVersion = "2.7.1",
            exitFacts = { listOf(EngineExit(pid = 100, reason = EngineExitReason.NATIVE_CRASH, timestampMs = 20_500L)) },
            clock = { 30_000L },
            processId = { 101 },
        )
        val hold = guard.evaluate()
        assertNotNull("a native crash inside the load must hold the model", hold)
        assertEquals(model.id, hold!!.modelKey)
        assertEquals(model.displayName, hold.modelName)
        assertEquals(EngineHoldCause.NATIVE_CRASH, hold.cause)
        assertEquals(EngineCallPhase.LOADING, hold.phase)
        assertFalse("one crash is not a repeated hold", hold.repeated)
        assertFalse("evaluate consumes the marker", File(scratch, "engine-guard/call.marker").exists())
        assertTrue("the hold is persisted for the next start", File(scratch, "engine-guard/hold.state").isFile)
        assertEquals(hold, guard.holdFor(model.id))

        // Production engine: the hold is the status — not Loading, not Ready, not Unloaded.
        val engine = LlamaCppEngine("Llama.cpp", "You are Sirrak.", nativeGuard = guard)
        engine.applyHold(hold)
        val status: EngineStatus = engine.status.value
        assertTrue("expected EngineStatus.OnHold, got $status", status is EngineStatus.OnHold)
        assertEquals(hold, (status as EngineStatus.OnHold).hold)
        assertFalse("a held model must not read as Loading", engine.status.value is EngineStatus.Loading)
        assertFalse("a held model must not read as Ready", engine.status.value is EngineStatus.Ready)

        // A further cold start with no new marker still opens on the persisted hold; nothing auto-loads.
        val later = EngineCrashGuard(
            filesDir = scratch,
            appVersion = "2.7.1",
            exitFacts = { emptyList() },
            clock = { 40_000L },
            processId = { 102 },
        )
        val persisted = later.evaluate()
        assertEquals("hold.state must survive a start with no crash marker", hold, persisted)
        val restartedEngine = LlamaCppEngine("Llama.cpp", "You are Sirrak.", nativeGuard = later)
        restartedEngine.applyHold(persisted!!)
        assertEquals(EngineStatus.OnHold(hold), restartedEngine.status.value)
    }

    // ---- composed UI-2 / UI-3 notice --------------------------------------------------------------

    @Test
    fun the_loading_hold_notice_waits_for_try_it_again_and_the_explicit_retry_loads_the_model() {
        val hold = loadingHold()
        val engine = HoldEngine(EngineStatus.OnHold(hold))
        val host = FakeRetryHost(engine)
        val store = ChatStore(engine, EmptyContent(), retryHost = host)
        show(store)

        val tryAgain = context.getString(ChatR.string.engine_hold_try_again)
        compose.onNodeWithText(context.getString(ChatR.string.engine_hold_loading_title)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(ChatR.string.engine_hold_loading_body, hold.modelName))
            .assertIsDisplayed()
        compose.onNodeWithText(tryAgain).assertIsDisplayed()
        compose.onNodeWithText(context.getString(ChatR.string.engine_hold_choose_another)).assertIsDisplayed()

        assertEquals("a held model must never load by itself", 0, host.loadCalls.get())
        assertEquals(EngineStatus.OnHold(hold), engine.status.value)

        compose.onNodeWithText(tryAgain).performClick()
        compose.waitUntil(timeoutMillis = 5_000L) {
            host.loadCalls.get() == 1 && engine.status.value is EngineStatus.Ready
        }
        compose.waitUntil(timeoutMillis = 5_000L) {
            compose.onAllNodesWithText(tryAgain).fetchSemanticsNodes().isEmpty()
        }
        compose.waitForIdle()

        assertTrue("the explicit retry must load the model", engine.status.value is EngineStatus.Ready)
        assertEquals("one tap means one explicit load", 1, host.loadCalls.get())
        compose.onNodeWithText(tryAgain).assertDoesNotExist()
        compose.onNodeWithText(context.getString(ChatR.string.engine_hold_loading_title)).assertDoesNotExist()
    }

    @Test
    fun the_answering_hold_notice_asks_again_without_claiming_the_question_is_saved() {
        val hold = EngineHold(
            modelKey = "model-1",
            modelName = "Qwen 2.5 0.5B",
            cause = EngineHoldCause.NATIVE_CRASH,
            phase = EngineCallPhase.ANSWERING,
        )
        val engine = HoldEngine(EngineStatus.OnHold(hold))
        val host = FakeRetryHost(engine)
        val store = ChatStore(engine, EmptyContent(), retryHost = host)
        show(store)

        val askAgain = context.getString(ChatR.string.engine_hold_ask_again)
        compose.onNodeWithText(context.getString(ChatR.string.engine_hold_answering)).assertIsDisplayed()
        // No question was saved for this store, so the UI-3 sentence must not be claimed.
        compose.onNodeWithText(context.getString(ChatR.string.engine_hold_question_saved)).assertDoesNotExist()
        compose.onNodeWithText(askAgain).assertIsDisplayed()
        compose.onNodeWithText(context.getString(ChatR.string.engine_hold_choose_another)).assertIsDisplayed()
        assertEquals("a held model must never load by itself", 0, host.loadCalls.get())

        compose.onNodeWithText(askAgain).performClick()
        compose.waitUntil(timeoutMillis = 5_000L) {
            host.loadCalls.get() == 1 && engine.status.value is EngineStatus.Ready
        }
        compose.waitUntil(timeoutMillis = 5_000L) {
            compose.onAllNodesWithText(askAgain).fetchSemanticsNodes().isEmpty()
        }
        compose.waitForIdle()

        assertTrue("Ask again must load the model explicitly", engine.status.value is EngineStatus.Ready)
        assertEquals(1, host.loadCalls.get())
        compose.onNodeWithText(askAgain).assertDoesNotExist()
    }

    @Test
    fun choose_another_model_opens_the_model_surface_without_loading_the_held_model() {
        val hold = loadingHold()
        val engine = HoldEngine(EngineStatus.OnHold(hold))
        val host = FakeRetryHost(engine)
        val store = ChatStore(engine, EmptyContent(), retryHost = host)
        var openedModels = 0
        show(store) { openedModels++ }

        compose.onNodeWithText(context.getString(ChatR.string.engine_hold_choose_another)).performClick()
        compose.waitForIdle()

        assertEquals("Choose another model must open the models surface", 1, openedModels)
        assertEquals("choosing another model must not load the held one", 0, host.loadCalls.get())
        assertEquals(EngineStatus.OnHold(hold), engine.status.value)
        compose.onNodeWithText(context.getString(ChatR.string.engine_hold_loading_title)).assertIsDisplayed()
    }

    // ---- fixtures --------------------------------------------------------------------------------

    private fun loadingHold() = EngineHold(
        modelKey = "model-1",
        modelName = "Qwen 2.5 0.5B",
        cause = EngineHoldCause.NATIVE_CRASH,
        phase = EngineCallPhase.LOADING,
    )

    private fun show(store: ChatStore, onOpenModels: () -> Unit = {}) {
        compose.setContent {
            CompositionLocalProvider(LocalAppContext provides AppContext(AppConfig())) {
                SirrakTheme(mode = ThemeMode.SYSTEM) {
                    ChatScreen(store = store, onOpenSettings = {}, onOpenModels = onOpenModels)
                }
            }
        }
        compose.waitForIdle()
    }

    private class HoldEngine(initial: EngineStatus) : InferenceEngine {
        override val id = "hold"
        override val displayName = "Hold"
        override val status = MutableStateFlow(initial)

        override fun stream(prompt: String, history: List<ChatTurn>): Flow<EngineChunk> = flow {
            emit(EngineChunk.Delta("answer"))
            emit(EngineChunk.Completed(emptyList()))
        }

        override fun stop() = Unit

        fun becomeReady() {
            status.value = EngineStatus.Ready("Qwen")
        }
    }

    private class FakeRetryHost(private val engine: HoldEngine) : RetryModelHost {
        val loadCalls = AtomicInteger()

        override fun candidates(): List<RetryCandidate> = emptyList()

        override fun currentModelId(): String? = null

        override suspend fun switchTo(modelId: String): Boolean = false

        override suspend fun switchBack(modelId: String): Boolean = false

        override suspend fun loadSelected(): Boolean {
            loadCalls.incrementAndGet()
            engine.becomeReady()
            return true
        }
    }

    private class EmptyContent : ContentRepository {
        override fun suggestions(): List<Suggestion> = emptyList()
        override fun models(): List<ModelInfo> = emptyList()
        override fun demoReply(prompt: String): DemoReply = DemoReply(emptyList(), emptyList())
    }
}
