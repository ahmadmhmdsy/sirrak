package app.sirrak

import android.content.Context
import android.os.Process
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.sirrak.core.lab.LabImage
import app.sirrak.core.lab.LabOcrException
import app.sirrak.core.lab.LabOcrFailure
import app.sirrak.core.rag.EmbeddingStatus
import app.sirrak.core.speech.AudioRecorder
import app.sirrak.core.speech.DictationController
import app.sirrak.core.speech.DictationLanguage
import app.sirrak.core.speech.DictationMode
import app.sirrak.core.speech.DictationSettings
import app.sirrak.core.speech.DictationState
import app.sirrak.core.speech.RecordedAudio
import app.sirrak.core.speech.SpeechModel
import app.sirrak.core.speech.SpeechModelFile
import app.sirrak.core.speech.SpeechModelStore
import app.sirrak.core.speech.SpeechReasons
import app.sirrak.core.speech.TranscriptionEngineException
import app.sirrak.isolation.RemoteEmbeddingProviderFactory
import app.sirrak.isolation.RemoteLabOcrService
import app.sirrak.isolation.RemoteTranscriptionEngine
import app.sirrak.engine.embeddings.EmbeddingBackendException
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 2.10 step 13 (X4, AC-12) device evidence: dictation (Whisper), OCR (Tesseract/Nano) and
 * document-search embeddings (LiteRT) run in the app-private :engine process behind the remote
 * wrappers when the isolation switch is on. A native abort in any of them kills only :engine:
 * the UI/instrumentation process stays alive, the production wrapper/controller/store reports a
 * named process-lost reason, and the next request reconnects a fresh :engine process.
 *
 * The death is induced by the debug-only debugCrashOnce hook inside
 * [app.sirrak.isolation.IsolatedAuxEngineService], which kills its own process while the request is
 * in flight; it is the same abrupt death a native abort produces. No real Whisper or embedding
 * model is staged on the emulator, so the retry proves reconnect + a normal engine reply (missing
 * model files answer with the engine's normal load failure); OCR retries on the bundled Arabic
 * tessdata and really extracts text from the test asset.
 */
@RunWith(AndroidJUnit4::class)
class AuxEngineIsolationDeviceTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val appPid: Int = Process.myPid()

    // ---- 1. Whisper dictation: production DictationController + remote engine ----

    @Test
    fun whisperProcessDeathIsNamedAndRetryReconnects(): Unit = runBlocking {
        val model = SpeechModel(
            id = "aux-whisper-test",
            displayName = "aux whisper test",
            engineId = "sherpa-whisper",
            encoderPath = File(context.cacheDir, "aux-test/missing-encoder.onnx").absolutePath,
            decoderPath = File(context.cacheDir, "aux-test/missing-decoder.onnx").absolutePath,
            tokensPath = File(context.cacheDir, "aux-test/missing-tokens.txt").absolutePath,
            sizeBytes = 0L,
        )
        val engine = RemoteTranscriptionEngine(context, debugCrashOnce = true)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val controller = DictationController(
            recorder = FakeRecorder(),
            engine = engine,
            models = FakeSpeechModelStore(model),
            settings = FakeDictationSettings(),
            scope = scope,
        )
        try {
            assertTrue(controller.start())
            controller.stopAndTranscribe()
            val first = controller.state.value
            assertEquals(DictationState.Failed(SpeechReasons.PROCESS_LOST), first)
            val firstPid = engine.lastKnownServicePid
            val firstProcess = engine.serviceProcessName
            assertTrue("engine pid must be reported; got $firstPid", firstPid > 0)
            assertNotEquals("engine must not run in the app process", appPid, firstPid)
            assertTrue("unexpected engine process: $firstProcess", firstProcess?.endsWith(":engine") == true)
            assertTrue("app process must survive the engine death", appPid > 0)

            // Retry: the controller clears the failure and records again (the UI retry button does
            // the same). The wrapper binds a fresh engine process; with no model files staged the
            // engine answers its normal load failure, not process-lost.
            controller.clearFailure()
            assertEquals(DictationState.Idle, controller.state.value)
            assertTrue(controller.start())
            controller.stopAndTranscribe()
            val retry = controller.state.value
            assertEquals(DictationState.Failed(SpeechReasons.ENGINE_LOAD_FAILED), retry)
            val retryPid = engine.servicePid
            assertTrue("retry must have a fresh engine pid; first=$firstPid retry=$retryPid", retryPid > 0 && retryPid != firstPid)
            assertNotEquals(appPid, retryPid)
            Log.i(
                TAG,
                "whisper appPid=$appPid firstPid=$firstPid firstProcess=$firstProcess firstReason=" +
                    (first as DictationState.Failed).reason + " retryPid=$retryPid retryReason=" +
                    (retry as DictationState.Failed).reason,
            )
        } finally {
            scope.cancel()
            engine.close()
        }
    }

    /** Direct wrapper check: the same first-load death surfaces as the typed exception with its reason. */
    @Test
    fun whisperLoadThrowsTypedProcessLostReason(): Unit = runBlocking {
        val model = SpeechModel(
            id = "aux-whisper-typed",
            displayName = "aux whisper typed",
            engineId = "sherpa-whisper",
            encoderPath = File(context.cacheDir, "aux-test/missing-e.onnx").absolutePath,
            decoderPath = File(context.cacheDir, "aux-test/missing-d.onnx").absolutePath,
            tokensPath = File(context.cacheDir, "aux-test/missing-t.txt").absolutePath,
            sizeBytes = 0L,
        )
        val engine = RemoteTranscriptionEngine(context, debugCrashOnce = true)
        try {
            val failure = runCatching { engine.load(model, DictationLanguage.AUTO) }.exceptionOrNull()
            val typed = failure as? TranscriptionEngineException
            assertEquals(SpeechReasons.PROCESS_LOST, typed?.reason)
            assertTrue(engine.lastKnownServicePid > 0)
            assertNotEquals(appPid, engine.lastKnownServicePid)
            assertTrue(engine.serviceProcessName?.endsWith(":engine") == true)
            Log.i(TAG, "whisper typed appPid=$appPid enginePid=${engine.lastKnownServicePid} reason=${typed?.reason}")
        } finally {
            engine.close()
        }
    }

    // ---- 2. OCR: Tesseract in the engine process, real extraction after reconnect ----

    @Test
    fun ocrProcessDeathIsNamedAndRetryReallyExtractsOnFreshProcess(): Unit = runBlocking {
        val png = InstrumentationRegistry.getInstrumentation().context.assets
            .open("tess/msa_clean.png").use { it.readBytes() }
        val engine = RemoteLabOcrService(context, debugCrashOnce = true)
        try {
            val first = runCatching { engine.extract(LabImage(png, "image/png")) }.exceptionOrNull()
            val typed = first as? LabOcrException
            assertEquals(LabOcrFailure.PROCESS_LOST, typed?.failure)
            val firstPid = engine.lastKnownServicePid
            val firstProcess = engine.serviceProcessName
            assertTrue("engine pid must be reported; got $firstPid", firstPid > 0)
            assertNotEquals("OCR must not run in the app process", appPid, firstPid)
            assertTrue("unexpected engine process: $firstProcess", firstProcess?.endsWith(":engine") == true)
            assertTrue("app process must survive the engine death", appPid > 0)

            val retried = engine.extract(LabImage(png, "image/png"))
            val retryPid = engine.servicePid
            assertTrue("retry must have a fresh engine pid; first=$firstPid retry=$retryPid", retryPid > 0 && retryPid != firstPid)
            assertNotEquals(appPid, retryPid)
            assertTrue("OCR retry should extract printed lines; got ${retried.lines.size}", retried.lines.size >= 15)
            Log.i(
                TAG,
                "ocr appPid=$appPid firstPid=$firstPid firstProcess=$firstProcess firstFailure=" +
                    typed?.failure?.id + " retryPid=$retryPid lines=${retried.lines.size} " +
                    "size=${retried.width}x${retried.height} engineMs=${retried.elapsedMs}",
            )
        } finally {
            engine.close()
        }
    }

    // ---- 3. Document-search embeddings: production store + remote factory ----

    @Test
    fun embeddingProcessDeathIsNamedAndRetryReconnects(): Unit = runBlocking {
        val root = File(context.cacheDir, "aux-embedding-isolation-" + System.nanoTime())
        val modelDir = File(File(root, "rag"), "embedding")
        modelDir.mkdirs()
        val model = File(modelDir, "embedding.litertlm")
        model.writeBytes(ByteArray(64) { (it * 7 + 3).toByte() })
        val missing = File(modelDir, "missing.litertlm")
        val factory = RemoteEmbeddingProviderFactory(context, debugCrashOnce = true)
        val store = FileEmbeddingModelStore(rootDir = root, factory = factory)
        try {
            // First load: the engine process dies while opening the model.
            assertNull(store.provider())
            val first = store.status.value
            assertEquals(EmbeddingStatus.Failed(FileEmbeddingModelStore.PROCESS_LOST), first)
            val firstPid = factory.lastKnownServicePid
            val firstProcess = factory.lastKnownServiceName
            assertTrue("engine pid must be reported; got $firstPid", firstPid > 0)
            assertNotEquals("embeddings must not run in the app process", appPid, firstPid)
            assertTrue("unexpected engine process: $firstProcess", firstProcess?.endsWith(":engine") == true)
            assertTrue("app process must survive the engine death", appPid > 0)

            // A normal request after the death reconnects to a fresh engine process and receives a
            // normal named failure (missing model file is rejected before any native load).
            val normal = runCatching { factory.open(missing.absolutePath) }.exceptionOrNull()
            assertTrue("expected a normal EmbeddingBackendException, got $normal", normal is EmbeddingBackendException)
            val reconnectPid = factory.lastKnownServicePid
            assertTrue(
                "reconnect must reach a fresh engine pid; first=$firstPid reconnect=$reconnectPid",
                reconnectPid > 0 && reconnectPid != firstPid,
            )
            assertNotEquals(appPid, reconnectPid)

            // Retry through the production store (the settings retry action calls provider()):
            // the process-lost outcome must not have set the crash-loop guard, so the store tries
            // again and gets a named failure while the app stays alive.
            assertNull(store.provider())
            val retry = store.status.value
            assertTrue("retry must end in a named failed status; got $retry", retry is EmbeddingStatus.Failed)
            val retryPid = factory.lastKnownServicePid
            assertTrue(
                "retry must reach a fresh engine process; first=$firstPid retry=$retryPid",
                retryPid > 0 && retryPid != firstPid,
            )
            assertNotEquals(appPid, retryPid)
            assertTrue("process-lost must not leave the crash-loop marker", !File(modelDir, "load-failed.txt").isFile)
            Log.i(
                TAG,
                "embeddings appPid=$appPid firstPid=$firstPid firstProcess=$firstProcess firstStatus=$first " +
                    "reconnectPid=$reconnectPid retryPid=$retryPid retryStatus=$retry",
            )
        } finally {
            runCatching { root.deleteRecursively() }
        }
    }

    private class FakeRecorder : AudioRecorder {
        override var isRecording: Boolean = false
            private set
        override val level: StateFlow<Float> = MutableStateFlow(0f)
        override fun start(): Boolean {
            isRecording = true
            return true
        }

        override fun stop(): RecordedAudio {
            isRecording = false
            return RecordedAudio(ByteArray(1024), 1_500L)
        }

        override fun cancel() {
            isRecording = false
        }
    }

    private class FakeSpeechModelStore(private val model: SpeechModel) : SpeechModelStore {
        private val selectedState = MutableStateFlow<SpeechModel?>(model)
        override val models: StateFlow<List<SpeechModel>> = MutableStateFlow(listOf(model))
        override val selected: StateFlow<SpeechModel?> = selectedState
        override fun select(modelId: String?) {
            selectedState.value = if (modelId == model.id) model else null
        }

        override suspend fun import(files: List<SpeechModelFile>): Result<SpeechModel> =
            Result.failure(UnsupportedOperationException("not used in this test"))

        override fun delete(model: SpeechModel) {
            selectedState.value = null
        }
    }

    private class FakeDictationSettings : DictationSettings {
        private val languageState = MutableStateFlow(DictationLanguage.AUTO)
        private val modeState = MutableStateFlow(DictationMode.TOGGLE)
        override val language: StateFlow<DictationLanguage> = languageState
        override val mode: StateFlow<DictationMode> = modeState
        override fun setLanguage(language: DictationLanguage) {
            languageState.value = language
        }

        override fun setMode(mode: DictationMode) {
            modeState.value = mode
        }
    }

    private companion object {
        const val TAG = "AuxIsolationDeviceTest"
    }
}
