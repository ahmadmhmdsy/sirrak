package app.sirrak

import android.app.ActivityManager
import android.content.Context
import android.os.ParcelFileDescriptor
import android.os.Process
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.sirrak.core.runtime.EngineChunk
import app.sirrak.core.runtime.EngineReasons
import app.sirrak.core.runtime.EngineStatus
import app.sirrak.core.runtime.GenerationOptions
import app.sirrak.core.runtime.GenerationParams
import app.sirrak.core.runtime.InstalledModel
import app.sirrak.engine.llamacpp.isolated.RemoteInferenceEngine
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * ADR-4 device evidence (M8.8): the llama.cpp engine runs in `<applicationId>:engine`, streams tokens
 * back over Messenger, and a dead engine process leaves the UI process alive and recoverable.
 *
 * The crash test uses [RemoteInferenceEngine.simulateCrash], which the service honours only in a
 * debuggable build; the death it causes (the engine process exits abruptly) is the same outcome a
 * failed GGML assertion in llama.cpp produces, which is the failure that must never kill the UI.
 *
 * The model is staged from /sdcard/Download like the M8.9 suite, so a Gradle uninstall does not force
 * a multi-hundred-megabyte push per run.
 */
@RunWith(AndroidJUnit4::class)
class EngineIsolationDeviceTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun engineRunsInItsOwnProcessAndStreamsTokens() = runBlocking {
        val file = stageModel(GGUF_FILE)
        if (!file.isFile) {
            assumeTrue("Push " + file + " to /sdcard/Download/ first", false)
        }
        assertTrue("staged model is not readable by the app: " + file, file.canRead())
        val engine = RemoteInferenceEngine(context)
        try {
            engine.connect()
            val model = installed(file)
            loadReady(engine, model)
            assertNotEquals("engine must not run in the instrumentation process", Process.myPid(), engine.remotePid)
            assertTrue(
                "unexpected engine process name: " + engine.remoteProcessName,
                engine.remoteProcessName?.endsWith(":engine") == true,
            )
            val text = generate(engine, "Answer with one short Arabic sentence about the sky.")
            Log.i(TAG, "isolated generation pid=" + engine.remotePid + " process=" + engine.remoteProcessName + " text=" + text)
            assertTrue("isolated engine produced no tokens", text.isNotBlank())
        } finally {
            engine.close()
        }
    }

    @Test
    fun aDeadEngineProcessLeavesTheUiProcessAliveAndTheEngineRecovers() = runBlocking {
        val file = stageModel(GGUF_FILE)
        if (!file.isFile) {
            assumeTrue("Push " + file + " to /sdcard/Download/ first", false)
        }
        assertTrue("staged model is not readable by the app: " + file, file.canRead())
        val engine = RemoteInferenceEngine(context)
        try {
            engine.connect()
            val model = installed(file)
            loadReady(engine, model)
            val firstText = generate(engine, "Answer with one short Arabic sentence about the sky.")
            assertTrue("isolated engine produced no tokens before the crash", firstText.isNotBlank())
            val enginePid = engine.remotePid
            val uiPid = Process.myPid()

            engine.simulateCrash()
            withTimeout(DEATH_TIMEOUT_MS) {
                engine.status.first { it is EngineStatus.Failed }
            }
            val failed = engine.status.value as EngineStatus.Failed
            Log.i(TAG, "engine pid=" + enginePid + " died; reported=" + failed.reason + "; UI pid=" + uiPid + " alive=" + (uiPid == Process.myPid()))
            assertEquals(EngineReasons.PROCESS_LOST, failed.reason)

            // 2.10.1: the dead binding is released, so the system does not restart an engine nobody uses.
            delay(RESTART_WINDOW_MS)
            val manager = context.getSystemService(ActivityManager::class.java)
            val leftOver = manager.runningAppProcesses.orEmpty().filter { it.processName.endsWith(":engine") }
            assertTrue("an unused engine process was restarted: " + leftOver.map { it.pid }, leftOver.isEmpty())

            // The UI process obviously survived to reach this line; a retry must recover in a fresh process.
            engine.close()
            engine.connect()
            loadReady(engine, model)
            assertNotEquals("recovery must use a new engine process", enginePid, engine.remotePid)
            val recoveredText = generate(engine, "Answer with one short Arabic sentence about the sky.")
            Log.i(TAG, "recovered generation pid=" + engine.remotePid + " text=" + recoveredText)
            assertTrue("recovered engine produced no tokens", recoveredText.isNotBlank())
        } finally {
            engine.close()
        }
    }

    /**
     * AC-3, crash during load: the engine process is killed with SIGKILL while its status is
     * Loading (a real process death, not the debug simulate hook). The host reports the named
     * reason PROCESS_LOST, stays alive, and a retry in a fresh engine process loads and answers.
     */
    @Test
    fun engineCrashDuringLoadIsReportedAndRecovered() = runBlocking {
        val file = stageModel(GGUF_FILE)
        if (!file.isFile) {
            assumeTrue("Push " + file + " to /sdcard/Download/ first", false)
        }
        assertTrue("staged model is not readable by the app: " + file, file.canRead())
        val engine = RemoteInferenceEngine(context)
        try {
            engine.connect()
            if (engine.modelLoaded) {
                engine.unload()
                withTimeout(DEATH_TIMEOUT_MS) {
                    engine.status.first { it is EngineStatus.Unloaded && !engine.modelLoaded }
                }
            }
            val deadPid = engine.remotePid
            assertTrue("bound service must report its pid, got " + deadPid, deadPid > 0)
            val uiPid = Process.myPid()
            val model = installed(file)
            val loadJob = launch(Dispatchers.IO) { engine.load(model, CONTEXT_TOKENS) }
            withTimeout(DEATH_TIMEOUT_MS) { engine.status.first { it is EngineStatus.Loading } }
            assertTrue("the load must still be in flight before the kill", engine.status.value is EngineStatus.Loading)
            Process.killProcess(deadPid)

            withTimeout(DEATH_TIMEOUT_MS) { engine.status.first { it is EngineStatus.Failed } }
            val failed = engine.status.value as EngineStatus.Failed
            assertEquals(EngineReasons.PROCESS_LOST, failed.reason)
            withTimeout(DEATH_TIMEOUT_MS) { loadJob.join() }
            Log.i(TAG, "load-time crash: pid=" + deadPid + " died; reported=" + failed.reason + "; UI pid=" + uiPid + " alive=" + (uiPid == Process.myPid()))

            // Retry: a fresh engine process loads the model and answers.
            engine.close()
            engine.connect()
            assertNotEquals("retry must use a new engine process", deadPid, engine.remotePid)
            loadReady(engine, model)
            val recoveredText = generate(engine, "Answer with one short Arabic sentence about the sky.")
            assertTrue("recovered engine produced no tokens after a load-time crash", recoveredText.isNotBlank())
        } finally {
            engine.close()
        }
    }

    /**
     * AC-3, crash after N tokens: the engine process is killed with SIGKILL after it has streamed
     * tokens for an answer. The stream ends with Failed(PROCESS_LOST) (a named reason, not a
     * Completed answer), the host stays alive, and a retry in a fresh engine process answers.
     */
    @Test
    fun engineCrashAfterTokensIsReportedAndRecovered() = runBlocking {
        val file = stageModel(GGUF_FILE)
        if (!file.isFile) {
            assumeTrue("Push " + file + " to /sdcard/Download/ first", false)
        }
        assertTrue("staged model is not readable by the app: " + file, file.canRead())
        val engine = RemoteInferenceEngine(context)
        try {
            engine.connect()
            val model = installed(file)
            loadReady(engine, model)
            val enginePid = engine.remotePid
            val uiPid = Process.myPid()
            assertTrue("loaded service must report its pid, got " + enginePid, enginePid > 0)

            val chunks = CopyOnWriteArrayList<EngineChunk>()
            val twoTokens = CountDownLatch(2)
            val streamJob = launch(Dispatchers.IO) {
                engine.stream(
                    "Count from one to ten in Arabic words.",
                    emptyList(),
                    GenerationOptions(params = GenerationParams(maxTokens = 48, temperature = 0f)),
                ).collect { chunk ->
                    chunks += chunk
                    if (chunk is EngineChunk.Delta && chunk.text.isNotBlank()) twoTokens.countDown()
                }
            }
            assertTrue(
                "the engine produced fewer than two tokens before the crash; chunks=" + chunks,
                twoTokens.await(GENERATION_TIMEOUT_MS, TimeUnit.MILLISECONDS),
            )
            Process.killProcess(enginePid)

            withTimeout(DEATH_TIMEOUT_MS) { engine.status.first { it is EngineStatus.Failed } }
            val failed = engine.status.value as EngineStatus.Failed
            assertEquals(EngineReasons.PROCESS_LOST, failed.reason)
            withTimeout(DEATH_TIMEOUT_MS) { streamJob.join() }
            val terminal = chunks.filterIsInstance<EngineChunk.Failed>().firstOrNull()
            assertNotNull("the stream must end with a failure after the crash; chunks=" + chunks, terminal)
            assertEquals(EngineReasons.PROCESS_LOST, terminal!!.reason)
            assertTrue(
                "at least two tokens must have been delivered before the crash; chunks=" + chunks,
                chunks.count { it is EngineChunk.Delta } >= 2,
            )
            Log.i(TAG, "answer-time crash after " + chunks.count { it is EngineChunk.Delta } + " tokens: pid=" + enginePid + " reported=" + terminal.reason + "; UI pid=" + uiPid + " alive=" + (uiPid == Process.myPid()))

            // Retry: a fresh engine process loads the model and answers.
            engine.close()
            engine.connect()
            assertNotEquals("retry must use a new engine process", enginePid, engine.remotePid)
            loadReady(engine, model)
            val recoveredText = generate(engine, "Answer with one short Arabic sentence about the sky.")
            assertTrue("recovered engine produced no tokens after an answer-time crash", recoveredText.isNotBlank())
        } finally {
            engine.close()
        }
    }

    @Test
    fun aFreshBoundProcessIsConnectedWithNoModel() = runBlocking {
        val engine = RemoteInferenceEngine(context)
        try {
            engine.connect()
            assertTrue("service is not bound", engine.isConnected)
            // Self-contained isolation: close() only unbinds, so an earlier test's warm service
            // can still hold its model (docs/90 §7: connect adopts a resident model as Ready).
            // Unload it first so this test asserts the connected-with-no-model state either way.
            if (engine.modelLoaded) {
                engine.unload()
                withTimeout(DEATH_TIMEOUT_MS) {
                    engine.status.first { it is EngineStatus.Unloaded && !engine.modelLoaded }
                }
            }
            assertTrue("a fresh bound process must be connected with no model", engine.connectedNoModel)
            assertTrue("fresh process must be Unloaded: " + engine.status.value, engine.status.value is EngineStatus.Unloaded)
            assertNull("fresh process must not report model facts", engine.modelFacts)
            assertNull("fresh process must not report a context window", engine.loadedContextTokens)
            val chunks = withTimeout(GENERATION_TIMEOUT_MS) {
                engine.stream("Hello", emptyList(), GenerationOptions()).toList()
            }
            val failed = chunks.filterIsInstance<EngineChunk.Failed>().firstOrNull()
            assertEquals("connected-but-no-model must fail NO_MODEL", EngineReasons.NO_MODEL, failed?.reason)
            assertNull("connected-no-model preview must stay null", engine.previewPrompt("system", "Hello", emptyList(), app.sirrak.core.runtime.TemplateChoice.ModelDefault))
        } finally {
            engine.close()
        }
    }

    private suspend fun loadReady(engine: RemoteInferenceEngine, model: InstalledModel) {
        engine.load(model, CONTEXT_TOKENS)
        assertTrue("isolated engine did not report Ready: " + engine.status.value, engine.status.value is EngineStatus.Ready)
    }

    private suspend fun generate(engine: RemoteInferenceEngine, prompt: String): String {
        val options = GenerationOptions(
            params = GenerationParams(maxTokens = 24, temperature = 0f),
        )
        val chunks = withTimeout(GENERATION_TIMEOUT_MS) {
            engine.stream(prompt, emptyList(), options).toList()
        }
        val failed = chunks.filterIsInstance<EngineChunk.Failed>().firstOrNull()
        assertNull("generation failed: " + failed?.reason, failed)
        return chunks.filterIsInstance<EngineChunk.Delta>().joinToString("") { it.text }
    }

    private fun installed(file: File): InstalledModel = InstalledModel(
        id = file.name,
        displayName = "qwen2.5 0.5b isolated",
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
        // The shell-owned copy is unreadable to the app uid; chmod in the same shell fixes it even for
        // copies left behind by an earlier failed run.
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
        const val TAG = "SirrakIsolation"
        const val GGUF_FILE = "qwen2.5-0.5b-instruct-q4_k_m.gguf"
        /** The system restarts a still-bound service after about one second. */
        const val RESTART_WINDOW_MS = 5_000L
        const val DEATH_TIMEOUT_MS = 15_000L
        const val GENERATION_TIMEOUT_MS = 180_000L
        const val CONTEXT_TOKENS = 2048
    }
}
