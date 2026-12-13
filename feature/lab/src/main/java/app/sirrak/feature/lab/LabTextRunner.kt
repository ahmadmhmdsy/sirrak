package app.sirrak.feature.lab

import app.sirrak.core.lab.LabTextFailure
import app.sirrak.core.lab.LabTextRules
import app.sirrak.core.lab.LabTextTask
import app.sirrak.core.runtime.EngineChunk
import app.sirrak.core.runtime.EngineReasons
import app.sirrak.core.runtime.EngineStatus
import app.sirrak.core.runtime.GenerationOptions
import app.sirrak.core.runtime.GenerationParams
import app.sirrak.core.runtime.InferenceEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.collect

/** The seam [LabRuns] calls for a text task; the real engine sits behind [LabTextRunner]. */
fun interface TextTaskRunner {
    suspend fun run(task: LabTextTask, input: String): LabTextOutcome
}

/** The three honest ends of one text-task run; [app.sirrak.feature.lab.LabRuns] maps it to a draft. */
sealed interface LabTextOutcome {
    data class Done(val text: String) : LabTextOutcome
    data class Failed(val failure: LabTextFailure) : LabTextOutcome
    data object Stopped : LabTextOutcome
}

/**
 * 2.5.0: turns one text task into one generation on the chat engine the reader already loaded. The
 * Lab does not load, download or choose a model; it reads [InferenceEngine.status] and refuses with
 * [LabTextFailure.MODEL_NOT_READY] rather than showing an empty answer. The request is built and
 * cleaned in :core:lab so the prompt and the transport-noise rules are unit-tested without a native
 * engine; this class only owns the stream and the cancellation contract.
 */
internal class LabTextRunner(private val engine: InferenceEngine) : TextTaskRunner {

    override suspend fun run(task: LabTextTask, input: String): LabTextOutcome {
        if (engine.status.value !is EngineStatus.Ready) {
            return LabTextOutcome.Failed(LabTextFailure.MODEL_NOT_READY)
        }
        LabTextRules.validate(input)?.let { return LabTextOutcome.Failed(it) }

        val request = LabTextRules.request(task, input)
        val built = StringBuilder()
        // The engine already distinguishes "finished without text" from a real failure; the Lab must
        // not flatten both into one message (2.5.0 device walk: a model that emits EOS at once means
        // NO_OUTPUT, and telling the reader "the run failed" sends them to retry the wrong thing).
        var failure: String? = null
        try {
            engine.stream(
                prompt = request.prompt,
                history = emptyList(),
                options = GenerationOptions(
                    params = GenerationParams(
                        temperature = LabTextRules.TEMPERATURE,
                        topP = LabTextRules.TOP_P,
                        topK = LabTextRules.TOP_K,
                        maxTokens = LabTextRules.MAX_OUTPUT_TOKENS,
                        repeatPenalty = LabTextRules.REPEAT_PENALTY,
                        seed = -1,
                    ),
                    systemPrompt = request.system,
                ),
            ).collect { chunk ->
                when (chunk) {
                    is EngineChunk.Delta -> built.append(chunk.text)
                    is EngineChunk.Completed -> Unit
                    is EngineChunk.Failed -> failure = chunk.reason
                }
            }
        } catch (cancelled: CancellationException) {
            // Leaving the page is handled by the app-scoped run; only the reader's Stop cancels this
            // collection, and the engine must stop generating rather than finish into a dead screen.
            runCatching { engine.stop() }
            throw cancelled
        }
        failure?.let { reason ->
            return LabTextOutcome.Failed(
                if (reason == EngineReasons.NO_OUTPUT) LabTextFailure.NO_OUTPUT else LabTextFailure.ENGINE_FAILED,
            )
        }
        val text = LabTextRules.clean(built.toString())
        return if (text.isBlank()) LabTextOutcome.Failed(LabTextFailure.NO_OUTPUT) else LabTextOutcome.Done(text)
    }
}
