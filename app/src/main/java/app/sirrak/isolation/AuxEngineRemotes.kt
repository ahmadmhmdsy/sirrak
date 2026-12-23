package app.sirrak.isolation

import android.content.Context
import app.sirrak.core.lab.LabImage
import app.sirrak.core.lab.LabOcrException
import app.sirrak.core.lab.LabOcrFailure
import app.sirrak.core.lab.LabOcrResult
import app.sirrak.core.lab.LabOcrService
import app.sirrak.core.rag.EmbeddingProcessLostException
import app.sirrak.core.rag.EmbeddingProvider
import app.sirrak.core.rag.EmbeddingProviderFactory
import app.sirrak.core.speech.DictationLanguage
import app.sirrak.core.speech.SpeechModel
import app.sirrak.core.speech.SpeechReasons
import app.sirrak.core.speech.TranscriptionEngine
import app.sirrak.core.speech.TranscriptionEngineException
import app.sirrak.core.speech.TranscriptionResult
import app.sirrak.core.speech.TranscriptionStatus
import app.sirrak.engine.embeddings.EmbeddingBackendException
import app.sirrak.engine.embeddings.LiteRtEmbeddingProvider
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking

/**
 * 2.10 step 13 (X4, AC-12): client-side remote engine implementations. Each wraps the same seam the
 * in-process engine implements and is selected only when [app.sirrak.EngineIsolationPreference] was
 * on at app start. A binder death becomes the engine's own named process-lost failure; the next call
 * binds a fresh `:engine` process.
 *
 * [debugCrashOnce] is a debug-only device-test hook passed to the service via the first request.
 */

/** Remote Whisper dictation engine (sherpa-onnx in the isolated engine process). */
class RemoteTranscriptionEngine(
    context: Context,
    debugCrashOnce: Boolean = false,
) : TranscriptionEngine, AutoCloseable {

    private val appContext: Context = context.applicationContext
    private val client = AuxEngineClient(appContext, debugCrashOnce)
    private val _status = MutableStateFlow(TranscriptionStatus.UNLOADED)
    override val status: StateFlow<TranscriptionStatus> = _status.asStateFlow()
    private val _loadedModelId = MutableStateFlow<String?>(null)
    override val loadedModelId: StateFlow<String?> = _loadedModelId.asStateFlow()

    override val id: String = ID
    override val displayName: String = "sherpa-onnx Whisper (isolated)"

    /** PID of the currently bound engine process, or -1. */
    val servicePid: Int get() = client.remotePid

    /** Last PID this wrapper saw from the engine process (kept after process loss). */
    val lastKnownServicePid: Int get() = client.lastKnownPid

    /** Name of the engine process (ends in `:engine` when the OS reports it). */
    val serviceProcessName: String? get() = client.lastKnownProcessName

    override suspend fun load(model: SpeechModel) = load(model, DictationLanguage.AUTO)

    override suspend fun load(model: SpeechModel, language: DictationLanguage) {
        _status.value = TranscriptionStatus.LOADING
        val outcome = client.request(AuxEngineProtocol.MSG_WHISPER_LOAD, AuxEngineProtocol.WHISPER_LOAD_TIMEOUT_MS) {
            putString(AuxEngineProtocol.KEY_MODEL_ID, model.id)
            putString(AuxEngineProtocol.KEY_MODEL_DISPLAY_NAME, model.displayName)
            putString(AuxEngineProtocol.KEY_MODEL_ENGINE_ID, model.engineId)
            putString(AuxEngineProtocol.KEY_ENCODER_PATH, model.encoderPath)
            putString(AuxEngineProtocol.KEY_DECODER_PATH, model.decoderPath)
            putString(AuxEngineProtocol.KEY_TOKENS_PATH, model.tokensPath)
            putLong(AuxEngineProtocol.KEY_MODEL_SIZE, model.sizeBytes)
            putString(AuxEngineProtocol.KEY_LANGUAGE, language.id)
        }
        when (outcome) {
            AuxOutcome.ProcessLost -> failLoad(SpeechReasons.PROCESS_LOST, "the dictation engine process died while loading the model")
            AuxOutcome.Timeout -> failLoad(SpeechReasons.ENGINE_LOAD_FAILED, "the dictation engine timed out loading the model")
            is AuxOutcome.Reply -> {
                val data = outcome.reply.data
                if (outcome.reply.what == AuxEngineProtocol.MSG_WHISPER_LOADED) {
                    _loadedModelId.value = model.id
                    _status.value = TranscriptionStatus.READY
                } else {
                    val reason = data.getString(AuxEngineProtocol.KEY_REASON) ?: SpeechReasons.ENGINE_LOAD_FAILED
                    failLoad(reason, data.getString(AuxEngineProtocol.KEY_MESSAGE).orEmpty().ifBlank { "dictation model load failed" })
                }
            }
        }
    }

    private fun failLoad(reason: String, message: String): Nothing {
        _loadedModelId.value = null
        _status.value = TranscriptionStatus.FAILED
        throw TranscriptionEngineException(reason, message)
    }

    override fun unload() {
        _loadedModelId.value = null
        _status.value = TranscriptionStatus.UNLOADED
        client.sendOneWay(AuxEngineProtocol.MSG_WHISPER_UNLOAD)
    }

    override suspend fun transcribe(wav: ByteArray, language: DictationLanguage): TranscriptionResult {
        if (wav.isEmpty()) return TranscriptionResult.Failure(SpeechReasons.TRANSCRIPTION_FAILED)
        val file = AuxEngineWire.writeBytes(appContext, "wav", wav)
            ?: return TranscriptionResult.Failure(SpeechReasons.TRANSCRIPTION_FAILED)
        return try {
            val outcome = client.request(AuxEngineProtocol.MSG_WHISPER_TRANSCRIBE, AuxEngineProtocol.WHISPER_TRANSCRIBE_TIMEOUT_MS) {
                putString(AuxEngineProtocol.KEY_WAV_PATH, file.absolutePath)
                putString(AuxEngineProtocol.KEY_LANGUAGE, language.id)
            }
            when (outcome) {
                AuxOutcome.ProcessLost -> {
                    _loadedModelId.value = null
                    _status.value = TranscriptionStatus.FAILED
                    TranscriptionResult.Failure(SpeechReasons.PROCESS_LOST)
                }

                AuxOutcome.Timeout -> TranscriptionResult.Failure(SpeechReasons.TRANSCRIPTION_FAILED)
                is AuxOutcome.Reply -> {
                    val data = outcome.reply.data
                    if (outcome.reply.what == AuxEngineProtocol.MSG_WHISPER_RESULT) {
                        val detected = data.getString(AuxEngineProtocol.KEY_DETECTED_LANGUAGE)
                            ?.let { DictationLanguage.fromId(it) }
                        TranscriptionResult.Success(
                            text = data.getString(AuxEngineProtocol.KEY_TEXT).orEmpty(),
                            language = detected ?: language,
                            audioDurationMs = data.getLong(AuxEngineProtocol.KEY_AUDIO_MS, 0L),
                            latencyMs = data.getLong(AuxEngineProtocol.KEY_LATENCY_MS, 0L),
                        )
                    } else {
                        TranscriptionResult.Failure(
                            data.getString(AuxEngineProtocol.KEY_REASON) ?: SpeechReasons.TRANSCRIPTION_FAILED,
                        )
                    }
                }
            }
        } finally {
            runCatching { file.delete() }
        }
    }

    override fun close() {
        _loadedModelId.value = null
        _status.value = TranscriptionStatus.UNLOADED
        client.close()
    }

    companion object {
        const val ID = "whisper-isolated"
    }
}

/** Remote OCR engine: Tesseract plus the optional Arabic Nano package inside the engine process. */
class RemoteLabOcrService(
    context: Context,
    debugCrashOnce: Boolean = false,
) : LabOcrService, AutoCloseable {

    private val appContext = context.applicationContext
    private val client = AuxEngineClient(appContext, debugCrashOnce)

    /** PID of the currently bound engine process, or -1. */
    val servicePid: Int get() = client.remotePid

    /** Last PID this wrapper saw from the engine process (kept after process loss). */
    val lastKnownServicePid: Int get() = client.lastKnownPid

    val serviceProcessName: String? get() = client.lastKnownProcessName

    override suspend fun extract(image: LabImage): LabOcrResult {
        val file = AuxEngineWire.writeBytes(appContext, "img", image.bytes)
            ?: throw LabOcrException(LabOcrFailure.ENGINE_FAILED, "could not stage the image for the OCR engine")
        return try {
            val outcome = client.request(AuxEngineProtocol.MSG_OCR_EXTRACT, AuxEngineProtocol.OCR_TIMEOUT_MS) {
                putString(AuxEngineProtocol.KEY_IMAGE_PATH, file.absolutePath)
                putString(AuxEngineProtocol.KEY_MIME, image.mimeType.orEmpty())
            }
            when (outcome) {
                AuxOutcome.ProcessLost -> throw LabOcrException(
                    LabOcrFailure.PROCESS_LOST,
                    "the OCR engine process died during extraction",
                )

                AuxOutcome.Timeout -> throw LabOcrException(
                    LabOcrFailure.ENGINE_FAILED,
                    "the OCR engine timed out",
                )

                is AuxOutcome.Reply -> {
                    val data = outcome.reply.data
                    if (outcome.reply.what == AuxEngineProtocol.MSG_OCR_RESULT) {
                        LabOcrResult(
                            text = data.getString(AuxEngineProtocol.KEY_TEXT).orEmpty(),
                            lines = data.getStringArrayList(AuxEngineProtocol.KEY_LINES)?.toList() ?: emptyList(),
                            width = data.getInt(AuxEngineProtocol.KEY_WIDTH, 0),
                            height = data.getInt(AuxEngineProtocol.KEY_HEIGHT, 0),
                            elapsedMs = data.getLong(AuxEngineProtocol.KEY_ELAPSED_MS, 0L),
                        )
                    } else {
                        val failureId = data.getString(AuxEngineProtocol.KEY_FAILURE_ID)
                        val failure = LabOcrFailure.entries.firstOrNull { it.id == failureId }
                            ?: LabOcrFailure.ENGINE_FAILED
                        throw LabOcrException(
                            failure,
                            data.getString(AuxEngineProtocol.KEY_MESSAGE) ?: "OCR engine failed",
                        )
                    }
                }
            }
        } finally {
            runCatching { file.delete() }
        }
    }

    override fun close() {
        client.close()
    }
}

/**
 * Remote embedding provider factory. Blocking like the LiteRT factory it replaces; callers already
 * invoke it on a background dispatcher ([app.sirrak.FileEmbeddingModelStore] uses Dispatchers.IO).
 */
class RemoteEmbeddingProviderFactory(
    context: Context,
    debugCrashOnce: Boolean = false,
) : EmbeddingProviderFactory {

    private val appContext = context.applicationContext
    private val crash = AtomicBoolean(debugCrashOnce && app.sirrak.BuildConfig.DEBUG)

    /** PID of the engine process that handled the most recent open attempt. */
    @Volatile
    var lastKnownServicePid: Int = -1
        private set

    /** Process name reported by the engine process for the most recent open attempt. */
    @Volatile
    var lastKnownServiceName: String? = null
        private set

    override fun open(modelPath: String): EmbeddingProvider {
        val provider = RemoteEmbeddingProvider(appContext, crash.getAndSet(false))
        try {
            provider.open(modelPath)
            lastKnownServicePid = provider.lastKnownPid
            lastKnownServiceName = provider.processName
            return provider
        } catch (failure: Throwable) {
            lastKnownServicePid = provider.lastKnownPid
            lastKnownServiceName = provider.processName
            provider.closeQuietly()
            throw failure
        }
    }
}

internal class RemoteEmbeddingProvider(
    private val appContext: Context,
    debugCrashOnce: Boolean,
) : EmbeddingProvider {

    private val client = AuxEngineClient(appContext, debugCrashOnce)
    private var _modelId: String = LiteRtEmbeddingProvider.DEFAULT_MODEL_ID
    private var _dimensions: Int = LiteRtEmbeddingProvider.DEFAULT_DIMENSIONS
    private var opened = false

    override val modelId: String get() = _modelId
    override val dimensions: Int get() = _dimensions

    val lastKnownPid: Int get() = client.lastKnownPid
    val processName: String? get() = client.lastKnownProcessName

    fun open(modelPath: String) {
        val outcome = runBlocking {
            client.request(AuxEngineProtocol.MSG_EMBED_OPEN, AuxEngineProtocol.EMBED_OPEN_TIMEOUT_MS) {
                putString(AuxEngineProtocol.KEY_MODEL_PATH, modelPath)
            }
        }
        when (outcome) {
            AuxOutcome.ProcessLost -> throw EmbeddingProcessLostException(
                "the embedding engine process died while opening the model",
            )

            AuxOutcome.Timeout -> throw EmbeddingBackendException("the embedding engine timed out opening the model")
            is AuxOutcome.Reply -> {
                val data = outcome.reply.data
                if (outcome.reply.what == AuxEngineProtocol.MSG_EMBED_OPENED) {
                    _modelId = data.getString(AuxEngineProtocol.KEY_MODEL_ID) ?: LiteRtEmbeddingProvider.DEFAULT_MODEL_ID
                    _dimensions = data.getInt(AuxEngineProtocol.KEY_DIMENSIONS, LiteRtEmbeddingProvider.DEFAULT_DIMENSIONS)
                    if (_dimensions <= 0) throw EmbeddingBackendException("the embedding engine returned invalid dimensions")
                    opened = true
                } else {
                    throw EmbeddingBackendException(
                        data.getString(AuxEngineProtocol.KEY_MESSAGE) ?: "the embedding engine failed to open the model",
                    )
                }
            }
        }
    }

    override fun embed(texts: List<String>): List<FloatArray> {
        if (texts.isEmpty()) return emptyList()
        if (!opened) throw EmbeddingBackendException("the embedding engine is not open")
        val input = AuxEngineWire.writeTexts(appContext, texts)
            ?: throw EmbeddingBackendException("could not stage embedding input")
        val output = AuxEngineWire.newFile(appContext, "embed-out")
        return try {
            val outcome = runBlocking {
                client.request(AuxEngineProtocol.MSG_EMBED_BATCH, AuxEngineProtocol.EMBED_BATCH_TIMEOUT_MS) {
                    putString(AuxEngineProtocol.KEY_INPUT_PATH, input.absolutePath)
                    putString(AuxEngineProtocol.KEY_OUTPUT_PATH, output.absolutePath)
                }
            }
            when (outcome) {
                AuxOutcome.ProcessLost -> {
                    opened = false
                    throw EmbeddingProcessLostException("the embedding engine process died during embedding")
                }

                AuxOutcome.Timeout -> throw EmbeddingBackendException("the embedding engine timed out")
                is AuxOutcome.Reply -> {
                    val data = outcome.reply.data
                    if (outcome.reply.what == AuxEngineProtocol.MSG_EMBED_VECTORS) {
                        val vectors = AuxEngineWire.readVectors(output)
                        if (vectors.size != texts.size) throw EmbeddingBackendException("embedding count mismatch")
                        for (vector in vectors) {
                            if (vector.size != dimensions) throw EmbeddingBackendException("embedding dimension mismatch")
                        }
                        vectors
                    } else {
                        throw EmbeddingBackendException(
                            data.getString(AuxEngineProtocol.KEY_MESSAGE) ?: "the embedding engine failed",
                        )
                    }
                }
            }
        } finally {
            runCatching { input.delete() }
            runCatching { output.delete() }
        }
    }

    override fun close() {
        // Only tell the engine to release its model when the same process is still bound; after a
        // process death there is nothing to close, and closing must not bind a fresh :engine process.
        if (opened && client.isConnected) {
            runCatching {
                runBlocking { client.request(AuxEngineProtocol.MSG_EMBED_CLOSE, AuxEngineProtocol.EMBED_CLOSE_TIMEOUT_MS) }
            }
        }
        opened = false
        client.close()
    }

    fun closeQuietly() {
        opened = false
        client.close()
    }
}
