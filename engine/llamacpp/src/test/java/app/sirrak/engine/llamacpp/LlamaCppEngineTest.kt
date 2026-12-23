package app.sirrak.engine.llamacpp

import app.sirrak.core.runtime.ChatTurn
import app.sirrak.core.runtime.EngineCallPhase
import app.sirrak.core.runtime.EngineCapabilities
import app.sirrak.core.runtime.EngineChunk
import app.sirrak.core.runtime.EngineHold
import app.sirrak.core.runtime.EngineHoldCause
import app.sirrak.core.runtime.EngineReasons
import app.sirrak.core.runtime.EngineStatus
import app.sirrak.core.runtime.GenerationOptions
import app.sirrak.core.runtime.ImageInput
import app.sirrak.core.runtime.InstalledModel
import app.sirrak.core.runtime.NativeCallGuard
import app.sirrak.core.runtime.Role
import app.sirrak.core.runtime.TemplateChoice
import app.sirrak.engine.llamacpp.hourglass.TestGguf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * The engine's JVM-observable contract with no native library present: lifecycle defaults, the
 * crash-guard ordering around a native load, the hold routing that keeps a held model on hold, the
 * hourglass-char routing that must never touch JNI, and the typed failure chunks a request gets
 * before a model is loaded. Native generation itself is device-test territory.
 */
class LlamaCppEngineTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private class RecordingGuard(
        private val holds: Map<String, EngineHold> = emptyMap(),
    ) : NativeCallGuard {
        val events = ArrayList<String>()

        override fun beforeLoad(model: InstalledModel) {
            events += "beforeLoad:${model.id}"
        }

        override fun afterLoad(model: InstalledModel) {
            events += "afterLoad:${model.id}"
        }

        override fun beforeAnswer() {
            events += "beforeAnswer"
        }

        override fun afterAnswer() {
            events += "afterAnswer"
        }

        override fun holdFor(modelKey: String): EngineHold? {
            events += "holdFor:$modelKey"
            return holds[modelKey]
        }

        override fun onLoadStarted(modelKey: String) {
            events += "onLoadStarted:$modelKey"
        }

        override fun onLoadSucceeded(modelKey: String) {
            events += "onLoadSucceeded:$modelKey"
        }
    }

    private fun engine(guard: NativeCallGuard = NativeCallGuard.None) = LlamaCppEngine(
        engineDisplayName = "llama.cpp (test)",
        defaultSystemPrompt = "You are a test.",
        nativeGuard = guard,
    )

    private fun model(path: String, id: String = "m1") = InstalledModel(
        id = id,
        displayName = "Test Model",
        path = path,
        sizeBytes = 4096L,
        quantization = "q4_k_m",
    )

    private fun nonHourglassFile(name: String = "plain.gguf"): File =
        File(tmp.root, name).apply { writeBytes("this is not a GGUF file".toByteArray()) }

    private fun hourglassArchitectureFile(name: String = "tiny-hourglass.gguf"): File =
        File(tmp.root, name).apply {
            writeBytes(TestGguf.Builder().string("general.architecture", "hourglass-char").bytes())
        }

    @Test
    fun `identity, idle state and text-only capabilities before any load`() {
        val engine = engine()

        assertEquals("llamacpp", engine.id)
        assertEquals("llama.cpp (test)", engine.displayName)
        assertEquals(EngineStatus.Unloaded, engine.status.value)
        assertNull(engine.modelFacts)
        assertNull(engine.loadedContextTokens)
        assertFalse(engine.visionEnabled)
        assertEquals(EngineCapabilities(text = true, images = false, documents = false, audioTranscripts = false), engine.capabilities)
    }

    @Test
    fun `applyHold surfaces the persisted hold and unload clears it`() {
        val engine = engine()
        val hold = EngineHold(
            modelKey = "m1",
            modelName = "Test Model",
            cause = EngineHoldCause.NATIVE_CRASH,
            phase = EngineCallPhase.ANSWERING,
        )

        engine.applyHold(hold)

        assertEquals(EngineStatus.OnHold(hold), engine.status.value)
        assertNull(engine.modelFacts)
        assertNull(engine.loadedContextTokens)
        assertFalse(engine.visionEnabled)

        engine.unload()

        assertEquals(EngineStatus.Unloaded, engine.status.value)
    }

    @Test
    fun `unload, stop and close are harmless with no model loaded`() {
        val engine = engine()

        engine.stop()
        engine.unload()
        engine.close()

        assertEquals(EngineStatus.Unloaded, engine.status.value)
        assertNull(engine.modelFacts)
        assertNull(engine.loadedContextTokens)
    }

    @Test
    fun `stream with no model emits exactly one typed no-model failure`() = runBlocking {
        val engine = engine()
        val history = listOf(ChatTurn(Role.USER, "earlier"), ChatTurn(Role.ASSISTANT, "reply"))

        val chunks = engine.stream("hello", history).toList()

        assertEquals(listOf<EngineChunk>(EngineChunk.Failed(EngineReasons.NO_MODEL)), chunks)
        assertEquals(EngineStatus.Unloaded, engine.status.value)
    }

    @Test
    fun `stream with explicit options and no model has the same typed failure`() = runBlocking {
        val engine = engine()

        val chunks = engine.stream(
            prompt = "hello",
            history = emptyList(),
            options = GenerationOptions(systemPrompt = "test", template = TemplateChoice.Builtin("chatml")),
        ).toList()

        assertEquals(listOf<EngineChunk>(EngineChunk.Failed(EngineReasons.NO_MODEL)), chunks)
    }

    @Test
    fun `an attached image without a loaded model still fails with no model rather than a vision error`() = runBlocking {
        val engine = engine()
        val image = ImageInput(bytes = byteArrayOf(1, 2, 3), mimeType = "image/png")

        val withImage = engine.streamWithImages("what is this?", emptyList(), listOf(image), GenerationOptions()).toList()
        val withoutImage = engine.streamWithImages("hi", emptyList(), emptyList(), GenerationOptions()).toList()

        assertEquals(listOf<EngineChunk>(EngineChunk.Failed(EngineReasons.NO_MODEL)), withImage)
        assertEquals(listOf<EngineChunk>(EngineChunk.Failed(EngineReasons.NO_MODEL)), withoutImage)
    }

    @Test
    fun `previewPrompt returns null while nothing is loaded for either template choice`() = runBlocking {
        val engine = engine()

        val modelDefault = engine.previewPrompt("sys", "hello", emptyList(), TemplateChoice.ModelDefault)
        val builtin = engine.previewPrompt(
            "sys",
            "hello",
            listOf(ChatTurn(Role.USER, "earlier")),
            TemplateChoice.Builtin("chatml"),
        )

        assertNull(modelDefault)
        assertNull(builtin)
        assertEquals(EngineStatus.Unloaded, engine.status.value)
    }

    @Test
    fun `builtinTemplates degrades to an empty list when the native library is absent`() {
        val engine = engine()

        // The JVM unit test has no libsirrak_llm.so; the engine must answer the prompt-preview
        // template selector without crashing.
        assertEquals(emptyList<String>(), engine.builtinTemplates())
    }

    @Test
    fun `a failed load marks the model failed and wraps the native call with the guard`() = runBlocking {
        val guard = RecordingGuard()
        val engine = engine(guard)

        engine.load(model(nonHourglassFile().absolutePath))

        assertEquals(EngineStatus.Failed(EngineReasons.LOAD_FAILED), engine.status.value)
        assertNull(engine.modelFacts)
        assertNull(engine.loadedContextTokens)
        assertFalse(engine.visionEnabled)
        // The marker exists only around the native call: started, before, after, then a hold lookup;
        // nothing ever reports a successful load.
        assertEquals(
            listOf("onLoadStarted:m1", "beforeLoad:m1", "afterLoad:m1", "holdFor:m1"),
            guard.events,
        )
        assertFalse("no answer marker was written", guard.events.contains("beforeAnswer"))
        assertFalse("a failed load is never a success", guard.events.any { it.startsWith("onLoadSucceeded") })
    }

    @Test
    fun `a failed load keeps the hold when the guard still holds the model`() = runBlocking {
        val hold = EngineHold(
            modelKey = "m1",
            modelName = "Test Model",
            cause = EngineHoldCause.LOW_MEMORY,
            phase = EngineCallPhase.LOADING,
        )
        val guard = RecordingGuard(holds = mapOf("m1" to hold))
        val engine = engine(guard)

        engine.load(model(nonHourglassFile().absolutePath), contextTokens = 1024)

        assertEquals(EngineStatus.OnHold(hold), engine.status.value)
        assertNull(engine.modelFacts)
        assertNull(engine.loadedContextTokens)
        assertEquals(listOf("onLoadStarted:m1", "beforeLoad:m1", "afterLoad:m1", "holdFor:m1"), guard.events)
    }

    @Test
    fun `a retry after a hold reports a plain failure once the guard no longer holds the model`() = runBlocking {
        val hold = EngineHold("m1", "Test Model", EngineHoldCause.LOW_MEMORY, EngineCallPhase.LOADING)
        val guard = RecordingGuard()
        val engine = engine(guard)
        engine.applyHold(hold)

        // Retrying the same model through load is an explicit user choice; once the guard no longer
        // holds it, a failed load reports a plain failure instead of keeping the old hold.
        engine.load(model(nonHourglassFile("retry.gguf").absolutePath))

        assertEquals(EngineStatus.Failed(EngineReasons.LOAD_FAILED), engine.status.value)
        assertEquals(listOf("onLoadStarted:m1", "beforeLoad:m1", "afterLoad:m1", "holdFor:m1"), guard.events)
    }

    @Test
    fun `an hourglass-char file is routed to the Kotlin decoder and never reaches JNI`() = runBlocking {
        val guard = RecordingGuard()
        val engine = engine(guard)

        engine.load(model(hourglassArchitectureFile().absolutePath))

        // The minimal file names the architecture but carries no weights, so the Kotlin load fails
        // typed. The important part is that the native marker and native load are never involved.
        assertEquals(EngineStatus.Failed(EngineReasons.LOAD_FAILED), engine.status.value)
        assertNull(engine.modelFacts)
        assertNull(engine.loadedContextTokens)
        assertFalse(engine.visionEnabled)
        assertEquals(listOf("onLoadStarted:m1", "holdFor:m1"), guard.events)
        assertFalse("hourglass models must not write the native load marker", guard.events.any { it.startsWith("beforeLoad") })
        assertFalse("hourglass models must not report a native success", guard.events.any { it.startsWith("onLoadSucceeded") })
    }

    @Test
    fun `an hourglass-char load failure keeps the hold when one is persisted`() = runBlocking {
        val hold = EngineHold("m1", "Test Model", EngineHoldCause.NATIVE_CRASH, EngineCallPhase.LOADING)
        val guard = RecordingGuard(holds = mapOf("m1" to hold))
        val engine = engine(guard)

        engine.load(model(hourglassArchitectureFile("held-hourglass.gguf").absolutePath))

        assertEquals(EngineStatus.OnHold(hold), engine.status.value)
        assertEquals(listOf("onLoadStarted:m1", "holdFor:m1"), guard.events)
    }

    @Test
    fun `a missing model file is treated as a failed native path load and no model stays loaded`() = runBlocking {
        val guard = RecordingGuard()
        val engine = engine(guard)
        val missing = File(tmp.root, "absent.gguf").absolutePath

        engine.load(model(missing))

        assertEquals(EngineStatus.Failed(EngineReasons.LOAD_FAILED), engine.status.value)
        assertNotNull("the failed load must leave the status observable", engine.status.value)
        assertNull(engine.modelFacts)
        assertEquals(listOf("onLoadStarted:m1", "beforeLoad:m1", "afterLoad:m1", "holdFor:m1"), guard.events)
    }
}
