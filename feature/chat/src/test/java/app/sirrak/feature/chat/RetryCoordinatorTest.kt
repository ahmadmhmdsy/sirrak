package app.sirrak.feature.chat

import app.sirrak.core.runtime.ChatTurn
import app.sirrak.core.runtime.ContentRepository
import app.sirrak.core.runtime.DemoReply
import app.sirrak.core.runtime.EngineChunk
import app.sirrak.core.runtime.EngineStatus
import app.sirrak.core.runtime.InferenceEngine
import app.sirrak.core.runtime.ModelInfo
import app.sirrak.core.runtime.Suggestion
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * docs/58 W3 acceptance: a retry on another model keeps the old answer as data, a refused model is
 * never offered, a failed switch or failed generation restores the old answer, and a successful
 * retry shows both attempts with their model names.
 */
class RetryCoordinatorTest {

    private class ScriptedEngine(
        private val answers: MutableList<String> = mutableListOf("جواب أول"),
        /** One optional measurement per answer, in the same order as [answers]. */
        private val measurements: List<app.sirrak.core.runtime.EngineStats?> = emptyList(),
        override var displayName: String = "Model A",
    ) : InferenceEngine {
        override val id = "scripted"
        override val status = MutableStateFlow<EngineStatus>(EngineStatus.Ready(displayName))
        private var calls = 0

        /** When true the next stream fails, so a generation failure can be exercised. */
        var failNext = false

        override fun stream(prompt: String, history: List<ChatTurn>): Flow<EngineChunk> = flow {
            val failing = failNext
            failNext = false
            if (failing) {
                emit(EngineChunk.Failed(app.sirrak.core.runtime.EngineReasons.NO_OUTPUT))
                return@flow
            }
            val answer = answers.getOrElse(calls) { answers.last() }
            val measured = measurements.getOrNull(calls)
            calls++
            emit(EngineChunk.Delta(answer))
            emit(EngineChunk.Completed(emptyList(), measured))
        }

        override fun stop() = Unit

        /** Simulates a load: the engine's ready label is the model's display name. */
        fun loadModel(label: String) {
            status.value = EngineStatus.Ready(label)
        }
    }

    private class FakeContent : ContentRepository {
        override fun suggestions(): List<Suggestion> = emptyList()
        override fun models(): List<ModelInfo> = emptyList()
        override fun demoReply(prompt: String): DemoReply = DemoReply(emptyList(), emptyList())
    }

    private class FakeHost(
        private val installed: List<RetryCandidate>,
        private val switchWorks: Boolean = true,
        private val onSwitch: (String) -> Unit = {},
        startingModelId: String? = "a",
    ) : RetryModelHost {
        var switchedTo: String? = null
        var switchedBackTo: String? = null
        private var current = startingModelId
        override fun candidates(): List<RetryCandidate> = installed
        override fun currentModelId(): String? = current
        override suspend fun switchTo(modelId: String): Boolean {
            switchedTo = modelId
            if (!switchWorks) return false
            current = modelId
            onSwitch(modelId)
            return true
        }
        override suspend fun switchBack(modelId: String): Boolean {
            switchedBackTo = modelId
            current = modelId
            onSwitch(modelId)
            return true
        }
    }

    private fun candidate(id: String, fit: RetryFit) =
        RetryCandidate(id, "Model " + id, fit)

    private suspend fun ChatStore.awaitIdle() {
        while (streaming) yield()
    }

    private suspend fun ChatStore.awaitRetrySettled() {
        withTimeout(2_000) {
            while (retryState is ChatStore.RetryState.Switching ||
                retryState is ChatStore.RetryState.Running
            ) {
                yield()
            }
        }
    }

    private fun storeWith(engine: ScriptedEngine, host: RetryModelHost?) = ChatStore(
        engine = engine,
        library = FakeContent(),
        retryHost = host,
    )

    private fun answeredStore(host: FakeHost? = null, engine: ScriptedEngine = ScriptedEngine()) =
        storeWith(engine, host)

    @Test
    fun `a refused model is never offered to the picker`() {
        val host = FakeHost(
            listOf(
                candidate("a", RetryFit.FITS),
                candidate("b", RetryFit.REFUSED),
                candidate("c", RetryFit.UNKNOWN),
                candidate("d", RetryFit.TIGHT),
            ),
            startingModelId = "z",
        )
        val store = answeredStore(host, ScriptedEngine(displayName = "Engine X"))

        val offered = store.retryCandidates()

        assertEquals(listOf("a", "d"), offered.map { it.modelId })
        assertFalse("no answered turn yet: the action is not offered", store.retryCanOffer())
    }

    @Test
    fun `a failed switch keeps the old answer and reports a typed reason`() = runBlocking {
        val engine = ScriptedEngine(mutableListOf("جواب أول"))
        val host = FakeHost(listOf(candidate("a", RetryFit.FITS), candidate("b", RetryFit.FITS)), switchWorks = false)
        val store = answeredStore(host, engine)
        store.send("سؤال", this)
        store.awaitIdle()
        val before = store.items.last() as ChatStore.Item.Assistant

        store.retryWithAnotherModel(this, "b")
        store.awaitRetrySettled()

        val after = store.items.last() as ChatStore.Item.Assistant
        assertEquals("جواب أول", after.text)
        assertEquals(before.id, after.id)
        assertEquals(ChatStore.RETRY_SWITCH_FAILED, (store.retryState as ChatStore.RetryState.Failed).reason)
        assertEquals("b", host.switchedTo)
    }

    @Test
    fun `a successful retry keeps both attempts and both model names`() = runBlocking {
        val engine = ScriptedEngine(mutableListOf("جواب أول", "جواب ثانٍ"))
        val host = FakeHost(
            listOf(candidate("a", RetryFit.FITS), candidate("b", RetryFit.FITS)),
            onSwitch = { id -> engine.loadModel(if (id == "b") "Model B" else "Model A") },
        )
        val store = answeredStore(host, engine)
        store.send("سؤال", this)
        store.awaitIdle()

        store.retryWithAnotherModel(this, "b")
        store.awaitRetrySettled()

        val last = store.items.last() as ChatStore.Item.Assistant
        assertEquals("جواب ثانٍ", last.text)
        assertEquals("Model B", last.modelName)
        assertEquals("جواب أول", last.previousAttempt?.text)
        assertEquals("Model A", last.previousAttempt?.modelName)
        assertTrue(store.retryState is ChatStore.RetryState.Done)
        assertEquals("a", host.switchedBackTo)
    }

    @Test
    fun `the retried answer names the loaded model, never the backend`() = runBlocking {
        // The engine's own name is the backend ("llama.cpp"); the model label is what a reader
        // cares about, and it is the same label the engine chip shows.
        val engine = ScriptedEngine(mutableListOf("جواب أول", "جواب ثانٍ"), displayName = "llama.cpp")
        engine.loadModel("qwen2.5 0.5b instruct")
        val host = FakeHost(
            listOf(candidate("a", RetryFit.FITS), candidate("b", RetryFit.FITS)),
            onSwitch = { id ->
                engine.loadModel(if (id == "b") "LFM2.5 350M" else "qwen2.5 0.5b instruct")
            },
        )
        val store = answeredStore(host, engine)
        store.send("سؤال", this)
        store.awaitIdle()

        store.retryWithAnotherModel(this, "b")
        store.awaitRetrySettled()

        val last = store.items.last() as ChatStore.Item.Assistant
        assertEquals("LFM2.5 350M", last.modelName)
        assertEquals("qwen2.5 0.5b instruct", last.previousAttempt?.modelName)
    }

    @Test
    fun `both sides of a comparison keep their own measured stats`() = runBlocking {
        // docs/59 A-2: the same question, asked on two models one after the other; each answer keeps
        // what its own engine reported, so the comparison is a record and not a live reading.
        val first = app.sirrak.core.runtime.EngineStats(
            promptTokens = 24,
            generatedTokens = 40,
            prefillMs = 1_200.0,
            ttftMs = 1_350.0,
            generationMs = 8_000.0,
            tokensPerSecond = 5.0,
        )
        val second = app.sirrak.core.runtime.EngineStats(
            promptTokens = 24,
            generatedTokens = 11,
            prefillMs = 400.0,
            ttftMs = 430.0,
            generationMs = 1_160.0,
            tokensPerSecond = 9.5,
        )
        val engine = ScriptedEngine(
            mutableListOf("جواب أول", "جواب ثانٍ"),
            measurements = listOf(first, second),
        )
        val host = FakeHost(
            listOf(candidate("a", RetryFit.FITS), candidate("b", RetryFit.FITS)),
            onSwitch = { id -> engine.loadModel(if (id == "b") "Model B" else "Model A") },
        )
        val store = answeredStore(host, engine)
        store.send("سؤال", this)
        store.awaitIdle()

        val answeredOnA = store.items.last() as ChatStore.Item.Assistant
        assertEquals(40, answeredOnA.stats?.generatedTokens)
        assertEquals(5.0, answeredOnA.stats!!.tokensPerSecond, 0.0001)

        store.retryWithAnotherModel(this, "b")
        store.awaitRetrySettled()

        val answeredOnB = store.items.last() as ChatStore.Item.Assistant
        assertEquals("جواب ثانٍ", answeredOnB.text)
        assertEquals(11, answeredOnB.stats?.generatedTokens)
        assertEquals(9.5, answeredOnB.stats!!.tokensPerSecond, 0.0001)
        assertEquals("جواب أول", answeredOnB.previousAttempt?.text)
        assertEquals("Model A", answeredOnB.previousAttempt?.modelName)
        assertEquals(5.0, answeredOnB.previousAttempt?.stats?.tokensPerSecond!!, 0.0001)
        assertEquals(40, answeredOnB.previousAttempt?.stats?.generatedTokens)
        assertEquals(1_200.0, answeredOnB.previousAttempt?.stats?.prefillMs!!, 0.0001)
    }

    @Test
    fun `an engine that measures nothing leaves both sides without stats`() = runBlocking {
        val engine = ScriptedEngine(mutableListOf("جواب أول", "جواب ثانٍ"))
        val host = FakeHost(
            listOf(candidate("a", RetryFit.FITS), candidate("b", RetryFit.FITS)),
            onSwitch = { id -> engine.loadModel(if (id == "b") "Model B" else "Model A") },
        )
        val store = answeredStore(host, engine)
        store.send("سؤال", this)
        store.awaitIdle()
        store.retryWithAnotherModel(this, "b")
        store.awaitRetrySettled()

        val last = store.items.last() as ChatStore.Item.Assistant
        assertNull("nothing is estimated in place of a measurement", last.stats)
        assertNull(last.previousAttempt?.stats)
        assertEquals("جواب ثانٍ", last.text)
    }

    @Test
    fun `a generation failure restores the old answer`() = runBlocking {
        val engine = ScriptedEngine(mutableListOf("جواب أول"))
        val host = FakeHost(listOf(candidate("a", RetryFit.FITS), candidate("b", RetryFit.FITS)))
        val store = answeredStore(host, engine)
        store.send("سؤال", this)
        store.awaitIdle()
        engine.failNext = true

        store.retryWithAnotherModel(this, "b")
        store.awaitRetrySettled()

        val last = store.items.last() as ChatStore.Item.Assistant
        assertEquals("جواب أول", last.text)
        assertEquals(ChatStore.RETRY_FAILED, (store.retryState as ChatStore.RetryState.Failed).reason)
        assertEquals("a", host.switchedBackTo)
    }

    @Test
    fun `the model that already answered is never offered`() {
        val candidates = listOf(
            candidate("a", RetryFit.FITS),
            candidate("b", RetryFit.FITS),
        )
        assertEquals(listOf("b"), RetryCoordinator.selectable(candidates, currentModelId = "a").map { it.modelId })
    }

    @Test
    fun `an imported file name still excludes the loaded model`() {
        val candidates = listOf(
            RetryCandidate("a", "qwen2.5 0.5b instruct", RetryFit.FITS),
            RetryCandidate("b", "LFM2.5 350M Instruct", RetryFit.FITS),
        )
        val offered = RetryCoordinator.selectable(
            candidates,
            loadedDisplayName = "qwen2.5 0.5b instruct q4 k m 2",
        )
        assertEquals(listOf("b"), offered.map { it.modelId })
    }

    @Test
    fun `without a host the retry action is absent`() {
        val store = storeWith(ScriptedEngine(), null)
        assertTrue(store.retryCandidates().isEmpty())
        assertFalse(store.retryCanOffer())
    }

    @Test
    fun `an unknown picker id is refused without touching the transcript`() = runBlocking {
        val engine = ScriptedEngine(mutableListOf("جواب أول"))
        val host = FakeHost(listOf(candidate("a", RetryFit.FITS)))
        val store = answeredStore(host, engine)
        store.send("سؤال", this)
        store.awaitIdle()
        val before = store.items.toList()

        store.retryWithAnotherModel(this, "zzz")

        assertEquals(before, store.items.toList())
        assertEquals(ChatStore.RETRY_NOT_ALLOWED, (store.retryState as ChatStore.RetryState.Failed).reason)
        assertNull(host.switchedTo)
    }
}