package app.sirrak

import android.content.Context
import android.os.ParcelFileDescriptor
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.sirrak.core.runtime.ChatTurn
import app.sirrak.core.runtime.EngineCapabilities
import app.sirrak.core.runtime.EngineChunk
import app.sirrak.core.runtime.EngineReasons
import app.sirrak.core.runtime.EngineStatus
import app.sirrak.core.runtime.GenerationOptions
import app.sirrak.core.runtime.GenerationParams
import app.sirrak.core.runtime.ImageInput
import app.sirrak.core.runtime.InstalledModel
import app.sirrak.core.runtime.ModelHost
import app.sirrak.core.runtime.Role
import app.sirrak.core.runtime.TemplateChoice
import app.sirrak.engine.llamacpp.LlamaCppEngine
import app.sirrak.engine.llamacpp.isolated.RemoteInferenceEngine
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 2.9 (docs/89 step 4a contract suite, docs/90 section 5): ONE suite of the same cases against
 * BOTH real models of the seam — the in-process [LlamaCppEngine] and the process-isolated
 * [RemoteInferenceEngine] — asserting they behave identically through [ModelHost].
 *
 * Each case runs per engine; the first failing step of each engine is reported, so one engine's
 * failure does not hide the other's. The model is staged from /sdcard/Download like the other
 * device suites; a missing file skips with a visible reason, never silently passes.
 *
 * Device evidence only: this suite does not run in JVM unit tests and has no result until executed
 * on an emulator or phone. See docs/90 section 9 for the command.
 */
@RunWith(AndroidJUnit4::class)
class EngineContractTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    private class EngineCase(val name: String, val create: () -> ModelHost)

    private fun engines(): List<EngineCase> = listOf(
        EngineCase("in-process") {
            LlamaCppEngine(
                engineDisplayName = "contract in-process",
                defaultSystemPrompt = SYSTEM_PROMPT,
                defaultContextTokens = CONTEXT_TOKENS,
                defaultMaxTokens = 64,
            )
        },
        EngineCase("isolated") {
            RemoteInferenceEngine(context, displayName = "contract isolated")
        },
    )

    @Test
    fun engineContractHoldsForInProcessAndIsolatedEngines() = runBlocking {
        val file = stageModel(GGUF_FILE)
        if (!file.isFile) {
            assumeTrue("Push " + file + " to /sdcard/Download/ first (engine contract suite needs the model)", false)
        }
        assertTrue("staged model is not readable by the app: " + file, file.canRead())
        val model = installed(file)

        val steps: List<Pair<String, suspend (String, ModelHost, InstalledModel) -> Unit>> = listOf(
            "fresh-no-model" to { name, engine, _ -> freshEngine(name, engine) },
            "load-facts-window" to { name, engine, installedModel -> loadAndFacts(name, engine, installedModel) },
            "preview-templates" to { name, engine, _ -> previewsAndTemplates(name, engine) },
            "generation-stats" to { name, engine, _ -> generationAndStats(name, engine) },
            "prompt-error-keeps-model" to { name, engine, _ -> promptErrorKeepsModel(name, engine) },
            "vision-refusal-keeps-model" to { name, engine, _ -> visionRefusalKeepsModel(name, engine) },
            "unload" to { name, engine, _ -> unloadReturnsToNoModel(name, engine) },
            "reload" to { name, engine, installedModel -> reloadWorks(name, engine, installedModel) },
        )

        val failures = mutableListOf<String>()
        for (case in engines()) {
            val engine = case.create()
            try {
                for ((stepName, step) in steps) {
                    try {
                        step(case.name, engine, model)
                    } catch (failure: Throwable) {
                        val detail = failure.message?.takeIf { it.isNotBlank() }
                            ?: failure::class.java.simpleName
                        failures += case.name + "/" + stepName + ": " + detail
                        break
                    }
                }
            } finally {
                runCatching { engine.close() }
            }
        }
        assertTrue(
            "engine contract failed: " + failures.joinToString(" | "),
            failures.isEmpty(),
        )
    }

    private suspend fun freshEngine(name: String, engine: ModelHost) {
        assertTrue("$name: fresh status must be Unloaded, was " + engine.status.value, engine.status.value is EngineStatus.Unloaded)
        assertNull("$name: fresh engine reported model facts", engine.modelFacts)
        assertNull("$name: fresh engine reported a loaded context", engine.loadedContextTokens)
        assertEquals("$name: fresh capabilities", EngineCapabilities.TextOnly, engine.capabilities)
        assertNull(
            "$name: fresh preview must be null",
            engine.previewPrompt(SYSTEM_PROMPT, "Hello", emptyList(), TemplateChoice.ModelDefault),
        )
        val chunks = collect(engine.stream("Hello", emptyList(), options(8)))
        assertEquals("$name: fresh stream must end with one failure", 1, chunks.size)
        val failed = chunks.single() as EngineChunk.Failed
        assertEquals("$name: fresh stream failure reason", EngineReasons.NO_MODEL, failed.reason)
        engine.unload()
        assertTrue("$name: unload on a fresh engine must stay Unloaded", engine.status.value is EngineStatus.Unloaded)
    }

    private suspend fun loadAndFacts(name: String, engine: ModelHost, model: InstalledModel) {
        engine.load(model, CONTEXT_TOKENS)
        val status = engine.status.value
        assertTrue("$name: load did not report Ready: $status", status is EngineStatus.Ready)
        assertEquals("$name: Ready label", model.displayName, (status as EngineStatus.Ready).label)
        val facts = engine.modelFacts
        assertNotNull("$name: model facts missing after load", facts)
        assertFalse("$name: model architecture missing", facts!!.architecture.isNullOrBlank())
        assertTrue("$name: nCtxTrain must be > 0, was " + facts.nCtxTrain, facts.nCtxTrain > 0)
        assertTrue("$name: nVocab must be > 0, was " + facts.nVocab, facts.nVocab > 0)
        assertEquals("$name: loaded context window", CONTEXT_TOKENS, engine.loadedContextTokens)
        assertTrue("$name: text capability", engine.capabilities.text)
        assertFalse("$name: text-only model advertised images", engine.capabilities.images)
    }

    private suspend fun previewsAndTemplates(name: String, engine: ModelHost) {
        val question = "Hello from the contract suite"
        val rendered = engine.previewPrompt(SYSTEM_PROMPT, question, emptyList(), TemplateChoice.ModelDefault)
        assertNotNull("$name: preview was null while ready", rendered)
        assertTrue("$name: preview is blank", rendered!!.isNotBlank())
        assertTrue("$name: preview omitted the question: $rendered", rendered.contains(question))
        assertTrue("$name: preview omitted the system prompt: $rendered", rendered.contains(SYSTEM_PROMPT))

        val builtins = engine.builtinTemplates()
        assertTrue("$name: builtinTemplates empty", builtins.isNotEmpty())
        assertTrue("$name: builtinTemplates has a blank entry", builtins.none { it.isBlank() })
        val forced = engine.previewPrompt(SYSTEM_PROMPT, question, emptyList(), TemplateChoice.Builtin(builtins.first()))
        assertNotNull("$name: forced-template preview was null for " + builtins.first(), forced)
        assertTrue("$name: forced-template preview omitted the question", forced!!.contains(question))

        // History reaches the preview as well (one earlier exchange).
        val history = listOf(
            ChatTurn(Role.USER, "earlier question"),
            ChatTurn(Role.ASSISTANT, "earlier answer"),
        )
        val withHistory = engine.previewPrompt(SYSTEM_PROMPT, question, history, TemplateChoice.ModelDefault)
        assertNotNull("$name: preview with history was null", withHistory)
        assertTrue("$name: preview with history omitted the question", withHistory!!.contains(question))
    }

    private suspend fun generationAndStats(name: String, engine: ModelHost) {
        val chunks = collect(engine.stream("Answer with one short Arabic sentence about the sky.", emptyList(), options(24)))
        val failed = chunks.filterIsInstance<EngineChunk.Failed>().firstOrNull()
        assertNull("$name: text generation failed: " + failed?.reason, failed)
        val text = chunks.filterIsInstance<EngineChunk.Delta>().joinToString("") { it.text }
        assertTrue("$name: generation produced no tokens", text.isNotBlank())
        assertEquals("$name: exactly one Completed chunk", 1, chunks.count { it is EngineChunk.Completed })
        assertTrue("$name: Completed must be the last chunk", chunks.last() is EngineChunk.Completed)
        val completed = chunks.last() as EngineChunk.Completed
        assertTrue("$name: Completed carried sources", completed.sources.isEmpty())
        val stats = completed.stats
        assertNotNull("$name: Completed carried no stats", stats)
        assertTrue("$name: promptTokens must be > 0, was " + stats!!.promptTokens, stats.promptTokens > 0)
        assertTrue("$name: generatedTokens must be > 0, was " + stats.generatedTokens, stats.generatedTokens > 0)
        assertTrue("$name: generationMs must be > 0, was " + stats.generationMs, stats.generationMs > 0.0)
        assertTrue("$name: tokensPerSecond must be > 0, was " + stats.tokensPerSecond, stats.tokensPerSecond > 0.0)
        assertFalse("$name: a completed generation was marked stopped", stats.stopped)
        assertTrue("$name: status must remain Ready", engine.status.value is EngineStatus.Ready)
    }

    private suspend fun promptErrorKeepsModel(name: String, engine: ModelHost) {
        // Larger than the 2048-token context by far, and ~600 KiB of prompt text: the isolated engine
        // must carry it through the file-descriptor payload, not a Binder Bundle.
        val huge = "a ".repeat(300_000)
        val chunks = collect(engine.stream(huge, emptyList(), options(8)))
        val failed = chunks.filterIsInstance<EngineChunk.Failed>().firstOrNull()
        assertNotNull("$name: oversized prompt must fail, got " + chunks.size + " chunks", failed)
        assertEquals("$name: oversized prompt failure reason", EngineReasons.PROMPT_TOO_LONG, failed!!.reason)

        // A prompt error is not a load failure: the model stays Ready with its facts and window, and
        // the next valid request still answers.
        assertTrue("$name: model left Ready after prompt error: " + engine.status.value, engine.status.value is EngineStatus.Ready)
        assertNotNull("$name: facts lost after prompt error", engine.modelFacts)
        assertEquals("$name: window lost after prompt error", CONTEXT_TOKENS, engine.loadedContextTokens)
        val followUp = collect(engine.stream("Say hi in one short Arabic word.", emptyList(), options(16)))
        val followFailed = followUp.filterIsInstance<EngineChunk.Failed>().firstOrNull()
        assertNull("$name: follow-up after prompt error failed: " + followFailed?.reason, followFailed)
        val followText = followUp.filterIsInstance<EngineChunk.Delta>().joinToString("") { it.text }
        assertTrue("$name: follow-up after prompt error produced no tokens", followText.isNotBlank())
        assertTrue("$name: follow-up did not complete", followUp.last() is EngineChunk.Completed)
    }

    private suspend fun visionRefusalKeepsModel(name: String, engine: ModelHost) {
        if (engine.capabilities.images) return // positive vision path needs a projector; not this model
        val chunks = collect(
            engine.streamWithImages(
                "Describe this image.",
                emptyList(),
                listOf(ImageInput(byteArrayOf(1, 2, 3, 4), "image/png")),
                options(8),
            ),
        )
        val failed = chunks.filterIsInstance<EngineChunk.Failed>().firstOrNull()
        assertNotNull("$name: image request on a text-only model must fail", failed)
        assertEquals("$name: image refusal reason", EngineReasons.VISION_UNAVAILABLE, failed!!.reason)
        assertTrue("$name: image refusal unloaded the model: " + engine.status.value, engine.status.value is EngineStatus.Ready)
        assertNotNull("$name: image refusal lost the model facts", engine.modelFacts)
        assertEquals("$name: image refusal lost the window", CONTEXT_TOKENS, engine.loadedContextTokens)
    }

    private suspend fun unloadReturnsToNoModel(name: String, engine: ModelHost) {
        engine.unload()
        assertTrue("$name: unload must report Unloaded, was " + engine.status.value, engine.status.value is EngineStatus.Unloaded)
        assertNull("$name: facts survived unload", engine.modelFacts)
        assertNull("$name: window survived unload", engine.loadedContextTokens)
        assertEquals("$name: capabilities after unload", EngineCapabilities.TextOnly, engine.capabilities)
        assertNull(
            "$name: preview after unload must be null",
            engine.previewPrompt(SYSTEM_PROMPT, "Hello", emptyList(), TemplateChoice.ModelDefault),
        )
        val chunks = collect(engine.stream("Hello", emptyList(), options(8)))
        val failed = chunks.filterIsInstance<EngineChunk.Failed>().firstOrNull()
        assertEquals("$name: stream after unload", EngineReasons.NO_MODEL, failed?.reason)
    }

    private suspend fun reloadWorks(name: String, engine: ModelHost, model: InstalledModel) {
        engine.load(model, CONTEXT_TOKENS)
        assertTrue("$name: reload did not report Ready: " + engine.status.value, engine.status.value is EngineStatus.Ready)
        val chunks = collect(engine.stream("Say hi in one short Arabic word.", emptyList(), options(16)))
        assertNull(
            "$name: reload generation failed: " + chunks.filterIsInstance<EngineChunk.Failed>().firstOrNull()?.reason,
            chunks.filterIsInstance<EngineChunk.Failed>().firstOrNull(),
        )
        assertTrue(
            "$name: reload produced no tokens",
            chunks.filterIsInstance<EngineChunk.Delta>().joinToString("") { it.text }.isNotBlank(),
        )
    }

    private fun options(maxTokens: Int): GenerationOptions = GenerationOptions(
        params = GenerationParams(temperature = 0f, maxTokens = maxTokens, topK = 1),
        systemPrompt = SYSTEM_PROMPT,
    )

    private suspend fun collect(flow: Flow<EngineChunk>): List<EngineChunk> =
        withTimeout(GENERATION_TIMEOUT_MS) { flow.toList() }

    private fun installed(file: File): InstalledModel = InstalledModel(
        id = "contract-model",
        displayName = "qwen2.5 0.5b contract",
        path = file.absolutePath,
        sizeBytes = file.length(),
        quantization = "Q4_K_M",
    )

    private fun modelsDir(): File = File(context.getExternalFilesDir(null), "models")

    private fun stageModel(fileName: String): File {
        val target = File(modelsDir(), fileName)
        modelsDir().mkdirs()
        if (!target.isFile) {
            shell("cp /sdcard/Download/" + fileName + " " + target.absolutePath)
        }
        shell("chmod 666 " + target.absolutePath)
        return target
    }

    private fun shell(command: String) {
        runCatching {
            ParcelFileDescriptor.AutoCloseInputStream(
                InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command),
            ).use { stream -> stream.readBytes() }
        }
    }

    private companion object {
        const val GGUF_FILE = "qwen2.5-0.5b-instruct-q4_k_m.gguf"
        const val CONTEXT_TOKENS = 2048
        const val SYSTEM_PROMPT = "You are Sirrak, a concise on-device assistant."
        const val GENERATION_TIMEOUT_MS = 180_000L
    }
}
