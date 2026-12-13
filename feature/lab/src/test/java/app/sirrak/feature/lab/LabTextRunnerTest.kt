package app.sirrak.feature.lab

import app.sirrak.core.lab.LabTextFailure
import app.sirrak.core.lab.LabTextPrompts
import app.sirrak.core.lab.LabTextRules
import app.sirrak.core.lab.LabTextTask
import app.sirrak.core.runtime.ChatTurn
import app.sirrak.core.runtime.EngineChunk
import app.sirrak.core.runtime.EngineReasons
import app.sirrak.core.runtime.EngineStatus
import app.sirrak.core.runtime.GenerationOptions
import app.sirrak.core.runtime.InferenceEngine
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The 2.5.0 text runner against a scripted engine: the gate, the request it sends, the three ends
 * and the cancellation contract. No native library is loaded here.
 */
class LabTextRunnerTest {

    private class ScriptedEngine(
        status: EngineStatus,
        private val chunks: Flow<EngineChunk>,
    ) : InferenceEngine {
        override val id = "scripted"
        override val displayName = "Scripted"
        override val status = MutableStateFlow(status)
        var stopped = false
        var streamed = 0
        var lastPrompt: String? = null
        var lastHistory: List<ChatTurn>? = null
        var lastOptions: GenerationOptions? = null

        override fun stream(prompt: String, history: List<ChatTurn>): Flow<EngineChunk> =
            stream(prompt, history, GenerationOptions())

        override fun stream(prompt: String, history: List<ChatTurn>, options: GenerationOptions): Flow<EngineChunk> {
            streamed += 1
            lastPrompt = prompt
            lastHistory = history
            lastOptions = options
            return chunks
        }

        override fun stop() {
            stopped = true
        }
    }

    private fun ready(chunks: Flow<EngineChunk>) = ScriptedEngine(EngineStatus.Ready("test"), chunks)

    @Test
    fun withNoLoadedModelTheTaskRefusesBeforeAskingForOne() = runBlocking {
        val engine = ScriptedEngine(EngineStatus.Unloaded, flow { emit(EngineChunk.Delta("x")) })
        val outcome = LabTextRunner(engine).run(LabTextTask.TASHKEEL, "نص")
        assertEquals(LabTextOutcome.Failed(LabTextFailure.MODEL_NOT_READY), outcome)
        assertEquals(0, engine.streamed)
    }

    @Test
    fun anUnusableInputIsRefusedAtTheBeltToo() = runBlocking {
        val engine = ready(flow { emit(EngineChunk.Delta("x")) })
        assertEquals(
            LabTextOutcome.Failed(LabTextFailure.EMPTY_INPUT),
            LabTextRunner(engine).run(LabTextTask.TASHKEEL, "   "),
        )
        assertEquals(
            LabTextOutcome.Failed(LabTextFailure.INPUT_TOO_LONG),
            LabTextRunner(engine).run(LabTextTask.TRANSLATE_EN_AR, "x".repeat(LabTextRules.MAX_INPUT_CHARS + 1)),
        )
        assertEquals(0, engine.streamed)
    }

    @Test
    fun deltasBecomeOneCleanedResultAndTheRequestCarriesTheLowTemperatureLimits() = runBlocking {
        val engine = ready(
            flow {
                emit(EngineChunk.Delta("النص المشكَّل: "))
                emit(EngineChunk.Delta("كَتَبَ "))
                emit(EngineChunk.Delta("الطَّالِبُ."))
                emit(EngineChunk.Completed(emptyList()))
            },
        )
        val outcome = LabTextRunner(engine).run(LabTextTask.TASHKEEL, "  كتب الطالب.  ")
        assertEquals(LabTextOutcome.Done("كَتَبَ الطَّالِبُ."), outcome)
        assertEquals("كتب الطالب.", engine.lastPrompt)
        assertEquals(emptyList<ChatTurn>(), engine.lastHistory)
        val options = engine.lastOptions
        assertTrue(options != null)
        val params = options!!.params
        assertEquals(LabTextRules.TEMPERATURE, params.temperature, 0.0001f)
        assertEquals(LabTextRules.TOP_P, params.topP, 0.0001f)
        assertEquals(LabTextRules.TOP_K, params.topK)
        assertEquals(LabTextRules.MAX_OUTPUT_TOKENS, params.maxTokens)
        assertEquals(LabTextRules.REPEAT_PENALTY, params.repeatPenalty, 0.0001f)
        assertEquals(LabTextPrompts.system(LabTextTask.TASHKEEL), options.systemPrompt)
    }

    @Test
    fun anEngineSayingNoOutputKeepsThatMessageAndARealFailureDoesNot() = runBlocking {
        val empty = ready(flow { emit(EngineChunk.Failed(EngineReasons.NO_OUTPUT)) })
        assertEquals(
            LabTextOutcome.Failed(LabTextFailure.NO_OUTPUT),
            LabTextRunner(empty).run(LabTextTask.TASHKEEL, "نص"),
        )
        val broken = ready(flow { emit(EngineChunk.Failed("out of memory")) })
        assertEquals(
            LabTextOutcome.Failed(LabTextFailure.ENGINE_FAILED),
            LabTextRunner(broken).run(LabTextTask.TASHKEEL, "نص"),
        )
    }

    @Test
    fun anEngineFailureIsAFailureNotAnEmptyResult() = runBlocking {
        val engine = ready(
            flow {
                emit(EngineChunk.Delta("بداية "))
                emit(EngineChunk.Failed("out of memory"))
            },
        )
        assertEquals(
            LabTextOutcome.Failed(LabTextFailure.ENGINE_FAILED),
            LabTextRunner(engine).run(LabTextTask.TRANSLATE_EN_AR, "Hello"),
        )
    }

    @Test
    fun aFinishedRunWithoutVisibleTextIsNoOutputNotEmptySuccess() = runBlocking {
        val engine = ready(
            flow {
                emit(EngineChunk.Delta("   \n  "))
                emit(EngineChunk.Completed(emptyList()))
            },
        )
        assertEquals(
            LabTextOutcome.Failed(LabTextFailure.NO_OUTPUT),
            LabTextRunner(engine).run(LabTextTask.TASHKEEL, "نص"),
        )
    }

    @Test
    fun theReaderStoppingCancelsTheCollectionAndStopsTheEngine() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val engine = ready(
            flow {
                emit(EngineChunk.Delta("بداية"))
                started.complete(Unit)
                awaitCancellation()
            },
        )
        val runner = LabTextRunner(engine)
        val job = launch { runner.run(LabTextTask.TASHKEEL, "نص") }
        started.await()
        job.cancel()
        job.join()
        assertTrue("Stop must reach the engine", engine.stopped)
    }
}
