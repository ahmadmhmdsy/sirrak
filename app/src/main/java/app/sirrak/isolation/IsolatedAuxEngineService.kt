package app.sirrak.isolation

import android.app.Application
import android.app.Service
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.Process
import android.util.Log
import app.sirrak.BuildConfig
import app.sirrak.core.lab.LabImage
import app.sirrak.core.lab.LabOcrException
import app.sirrak.core.lab.LabOcrFailure
import app.sirrak.core.lab.LabOcrPackageInstaller
import app.sirrak.core.lab.LabOcrResult
import app.sirrak.core.speech.DictationLanguage
import app.sirrak.core.speech.SpeechModel
import app.sirrak.core.speech.SpeechReasons
import app.sirrak.core.speech.TranscriptionResult
import app.sirrak.engine.embeddings.LiteRtEmbeddingProvider
import app.sirrak.engine.ocr.TesseractOcrEngine
import app.sirrak.engine.ocr.nano.NanoOcrEngine
import app.sirrak.engine.ocr.nano.NanoOcrModel
import app.sirrak.engine.whisper.SherpaWhisperEngine
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 2.10 step 13 (X4, AC-12): the auxiliary-engine half of the isolated `:engine` process. Declared
 * in the app manifest with `android:process=":engine"` next to the chat engine's service, so a native
 * abort in Whisper (sherpa-onnx), Tesseract/Nano OCR (ONNX) or the LiteRT embedding model kills this
 * process only. The app process sees binder death, the remote wrapper reports a named process-lost
 * failure and the next request binds a fresh engine process.
 *
 * The service hosts the same concrete engines the in-process path uses; nothing is loaded until a
 * request names it. Whisper keeps its loaded recognizer, OCR keeps Tesseract (and the optional Nano
 * package) and embeddings keep one open LiteRT provider, mirroring the in-process bindings.
 *
 * [BuildConfig.DEBUG] only: a request carrying [AuxEngineProtocol.KEY_DEBUG_CRASH] kills this
 * process inside the request handler. Device tests use it because no Whisper/embedding model files
 * are staged on the emulator; it is compiled out of release behaviour by the debug guard.
 */
class IsolatedAuxEngineService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val whisperMutex = Mutex()
    private val ocrMutex = Mutex()
    private val embedMutex = Mutex()

    private var whisper: SherpaWhisperEngine? = null
    private val tesseract by lazy { TesseractOcrEngine(applicationContext) }
    private var nano: NanoOcrEngine? = null
    private var embedding: LiteRtEmbeddingProvider? = null

    private val handler = Handler(Looper.getMainLooper()) { message ->
        dispatch(message)
        true
    }

    private val messenger = Messenger(handler)

    override fun onBind(intent: Intent?): IBinder = messenger.binder

    override fun onDestroy() {
        scope.cancel()
        runCatching { whisper?.unload() }
        runCatching { nano?.close() }
        runCatching { embedding?.close() }
        whisper = null
        nano = null
        embedding = null
        super.onDestroy()
    }

    private fun dispatch(message: Message) {
        val data = message.data ?: Bundle()
        val requestId = data.getLong(AuxEngineProtocol.KEY_REQUEST_ID, 0L)
        val replyTo = message.replyTo
        if (message.what != AuxEngineProtocol.MSG_HELLO && maybeCrash(data)) return
        when (message.what) {
            AuxEngineProtocol.MSG_HELLO -> sendReply(replyTo, AuxEngineProtocol.MSG_STATE, requestId) {
                putInt(AuxEngineProtocol.KEY_PID, Process.myPid())
                putString(AuxEngineProtocol.KEY_PROCESS, processName())
            }

            AuxEngineProtocol.MSG_WHISPER_LOAD -> {
                val model = SpeechModel(
                    id = data.getString(AuxEngineProtocol.KEY_MODEL_ID).orEmpty(),
                    displayName = data.getString(AuxEngineProtocol.KEY_MODEL_DISPLAY_NAME).orEmpty(),
                    engineId = data.getString(AuxEngineProtocol.KEY_MODEL_ENGINE_ID).orEmpty(),
                    encoderPath = data.getString(AuxEngineProtocol.KEY_ENCODER_PATH).orEmpty(),
                    decoderPath = data.getString(AuxEngineProtocol.KEY_DECODER_PATH).orEmpty(),
                    tokensPath = data.getString(AuxEngineProtocol.KEY_TOKENS_PATH).orEmpty(),
                    sizeBytes = data.getLong(AuxEngineProtocol.KEY_MODEL_SIZE, 0L),
                )
                val language = DictationLanguage.fromId(data.getString(AuxEngineProtocol.KEY_LANGUAGE))
                scope.launch { handleWhisperLoad(requestId, model, language, replyTo) }
            }

            AuxEngineProtocol.MSG_WHISPER_UNLOAD -> {
                scope.launch {
                    whisperMutex.withLock { runCatching { whisper?.unload() } }
                    sendReply(replyTo, AuxEngineProtocol.MSG_WHISPER_UNLOADED, requestId)
                }
            }

            AuxEngineProtocol.MSG_WHISPER_TRANSCRIBE -> {
                val wavPath = data.getString(AuxEngineProtocol.KEY_WAV_PATH)
                val language = DictationLanguage.fromId(data.getString(AuxEngineProtocol.KEY_LANGUAGE))
                scope.launch { handleWhisperTranscribe(requestId, wavPath, language, replyTo) }
            }

            AuxEngineProtocol.MSG_OCR_EXTRACT -> {
                val imagePath = data.getString(AuxEngineProtocol.KEY_IMAGE_PATH)
                val mime = data.getString(AuxEngineProtocol.KEY_MIME)
                scope.launch { handleOcrExtract(requestId, imagePath, mime, replyTo) }
            }

            AuxEngineProtocol.MSG_EMBED_OPEN -> {
                val modelPath = data.getString(AuxEngineProtocol.KEY_MODEL_PATH)
                scope.launch { handleEmbedOpen(requestId, modelPath, replyTo) }
            }

            AuxEngineProtocol.MSG_EMBED_BATCH -> {
                val inputPath = data.getString(AuxEngineProtocol.KEY_INPUT_PATH)
                val outputPath = data.getString(AuxEngineProtocol.KEY_OUTPUT_PATH)
                scope.launch { handleEmbedBatch(requestId, inputPath, outputPath, replyTo) }
            }

            AuxEngineProtocol.MSG_EMBED_CLOSE -> {
                scope.launch { handleEmbedClose(requestId, replyTo) }
            }
        }
    }

    /** Debug-only: kill this process while the request is in flight (not for production). */
    private fun maybeCrash(data: Bundle): Boolean {
        if (!BuildConfig.DEBUG) return false
        if (!data.getBoolean(AuxEngineProtocol.KEY_DEBUG_CRASH, false)) return false
        Log.i(TAG, "debug crash hook: killing engine process " + Process.myPid() + " while a request is in flight")
        Process.killProcess(Process.myPid())
        return true
    }

    private suspend fun handleWhisperLoad(
        requestId: Long,
        model: SpeechModel,
        language: DictationLanguage,
        replyTo: Messenger?,
    ) {
        whisperMutex.withLock {
            try {
                val engine = whisper ?: SherpaWhisperEngine().also { whisper = it }
                engine.load(model, language)
                sendReply(replyTo, AuxEngineProtocol.MSG_WHISPER_LOADED, requestId) {
                    putString(AuxEngineProtocol.KEY_MODEL_ID, model.id)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Throwable) {
                Log.w(TAG, "isolated whisper load failed", failure)
                sendReply(replyTo, AuxEngineProtocol.MSG_WHISPER_LOAD_FAILED, requestId) {
                    putString(AuxEngineProtocol.KEY_REASON, SpeechReasons.ENGINE_LOAD_FAILED)
                }
            }
        }
    }

    private suspend fun handleWhisperTranscribe(
        requestId: Long,
        wavPath: String?,
        language: DictationLanguage,
        replyTo: Messenger?,
    ) {
        val bytes = runCatching { AuxEngineWire.staged(applicationContext, wavPath)?.readBytes() }.getOrNull()
        if (bytes == null) {
            sendReply(replyTo, AuxEngineProtocol.MSG_WHISPER_FAILED, requestId) {
                putString(AuxEngineProtocol.KEY_REASON, SpeechReasons.TRANSCRIPTION_FAILED)
            }
            return
        }
        whisperMutex.withLock {
            val engine = whisper
            if (engine == null) {
                sendReply(replyTo, AuxEngineProtocol.MSG_WHISPER_FAILED, requestId) {
                    putString(AuxEngineProtocol.KEY_REASON, SpeechReasons.NO_MODEL)
                }
                return
            }
            val result = try {
                engine.transcribe(bytes, language)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Throwable) {
                Log.w(TAG, "isolated whisper transcribe failed", failure)
                TranscriptionResult.Failure(SpeechReasons.TRANSCRIPTION_FAILED)
            }
            when (result) {
                is TranscriptionResult.Success -> sendReply(replyTo, AuxEngineProtocol.MSG_WHISPER_RESULT, requestId) {
                    putString(AuxEngineProtocol.KEY_TEXT, result.text)
                    result.language?.let { putString(AuxEngineProtocol.KEY_DETECTED_LANGUAGE, it.id) }
                    putLong(AuxEngineProtocol.KEY_AUDIO_MS, result.audioDurationMs)
                    putLong(AuxEngineProtocol.KEY_LATENCY_MS, result.latencyMs)
                }

                is TranscriptionResult.Failure -> sendReply(replyTo, AuxEngineProtocol.MSG_WHISPER_FAILED, requestId) {
                    putString(AuxEngineProtocol.KEY_REASON, result.reason)
                }
            }
        }
    }

    private suspend fun handleOcrExtract(
        requestId: Long,
        imagePath: String?,
        mime: String?,
        replyTo: Messenger?,
    ) {
        val bytes = runCatching { AuxEngineWire.staged(applicationContext, imagePath)?.readBytes() }.getOrNull()
        if (bytes == null) {
            sendReply(replyTo, AuxEngineProtocol.MSG_OCR_FAILED, requestId) {
                putString(AuxEngineProtocol.KEY_FAILURE_ID, LabOcrFailure.IMAGE_UNREADABLE.id)
                putString(AuxEngineProtocol.KEY_MESSAGE, "image staging file is missing")
            }
            return
        }
        val image = LabImage(bytes, mime?.takeIf { it.isNotBlank() })
        try {
            val result = ocrMutex.withLock { extractOcr(image) }
            sendReply(replyTo, AuxEngineProtocol.MSG_OCR_RESULT, requestId) {
                putString(AuxEngineProtocol.KEY_TEXT, result.text)
                putStringArrayList(AuxEngineProtocol.KEY_LINES, ArrayList(result.lines))
                putInt(AuxEngineProtocol.KEY_WIDTH, result.width)
                putInt(AuxEngineProtocol.KEY_HEIGHT, result.height)
                putLong(AuxEngineProtocol.KEY_ELAPSED_MS, result.elapsedMs)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (known: LabOcrException) {
            sendReply(replyTo, AuxEngineProtocol.MSG_OCR_FAILED, requestId) {
                putString(AuxEngineProtocol.KEY_FAILURE_ID, known.failure.id)
                putString(AuxEngineProtocol.KEY_MESSAGE, known.message ?: known.failure.id)
            }
        } catch (failure: Throwable) {
            Log.w(TAG, "isolated OCR failed", failure)
            sendReply(replyTo, AuxEngineProtocol.MSG_OCR_FAILED, requestId) {
                putString(AuxEngineProtocol.KEY_FAILURE_ID, LabOcrFailure.ENGINE_FAILED.id)
                putString(AuxEngineProtocol.KEY_MESSAGE, failure.message ?: "OCR failed")
            }
        }
    }

    /** Same preference as LabOcrEngines: installed and complete Nano first, built-in Tesseract fallback. */
    private suspend fun extractOcr(image: LabImage): LabOcrResult {
        val nanoEngine = nanoEngine()
        if (nanoEngine == null) return tesseract.extract(image)
        return try {
            nanoEngine.extract(image)
        } catch (known: LabOcrException) {
            Log.w(TAG, "Arabic OCR Nano failed (" + known.failure.id + "); reading with the built-in engine")
            tesseract.extract(image)
        }
    }

    private fun nanoEngine(): NanoOcrEngine? {
        val model = NanoOcrModel.inDirectory(File(applicationContext.filesDir, LabOcrPackageInstaller.INSTALLED_DIRECTORY))
        if (model.missing().isNotEmpty()) return null
        nano?.let { return it }
        return try {
            NanoOcrEngine(model).also { nano = it }
        } catch (failure: Throwable) {
            Log.w(TAG, "Nano OCR could not be opened; using the built-in engine", failure)
            null
        }
    }

    private suspend fun handleEmbedOpen(requestId: Long, modelPath: String?, replyTo: Messenger?) {
        embedMutex.withLock {
            runCatching { embedding?.close() }
            embedding = null
            try {
                val opened = LiteRtEmbeddingProvider.open(modelPath.orEmpty())
                embedding = opened
                sendReply(replyTo, AuxEngineProtocol.MSG_EMBED_OPENED, requestId) {
                    putString(AuxEngineProtocol.KEY_MODEL_ID, opened.modelId)
                    putInt(AuxEngineProtocol.KEY_DIMENSIONS, opened.dimensions)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Throwable) {
                Log.w(TAG, "isolated embedding open failed", failure)
                sendReply(replyTo, AuxEngineProtocol.MSG_EMBED_FAILED, requestId) {
                    putString(AuxEngineProtocol.KEY_MESSAGE, failure.message ?: "embedding open failed")
                }
            }
        }
    }

    private suspend fun handleEmbedBatch(
        requestId: Long,
        inputPath: String?,
        outputPath: String?,
        replyTo: Messenger?,
    ) {
        embedMutex.withLock {
            val provider = embedding
            if (provider == null) {
                sendReply(replyTo, AuxEngineProtocol.MSG_EMBED_FAILED, requestId) {
                    putString(AuxEngineProtocol.KEY_MESSAGE, "embedding model is not open")
                }
                return
            }
            try {
                val input = AuxEngineWire.staged(applicationContext, inputPath)
                    ?: throw IllegalStateException("embedding input is missing")
                val output = AuxEngineWire.staged(applicationContext, outputPath)
                    ?: throw IllegalStateException("embedding output path is invalid")
                val texts = AuxEngineWire.readTexts(input)
                val vectors = provider.embed(texts)
                if (vectors.size != texts.size) throw IllegalStateException("embedding count mismatch")
                AuxEngineWire.writeVectors(output, vectors)
                sendReply(replyTo, AuxEngineProtocol.MSG_EMBED_VECTORS, requestId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Throwable) {
                Log.w(TAG, "isolated embedding batch failed", failure)
                sendReply(replyTo, AuxEngineProtocol.MSG_EMBED_FAILED, requestId) {
                    putString(AuxEngineProtocol.KEY_MESSAGE, failure.message ?: "embedding failed")
                }
            }
        }
    }

    private suspend fun handleEmbedClose(requestId: Long, replyTo: Messenger?) {
        embedMutex.withLock {
            runCatching { embedding?.close() }
            embedding = null
            sendReply(replyTo, AuxEngineProtocol.MSG_EMBED_CLOSED, requestId)
        }
    }

    private fun sendReply(target: Messenger?, what: Int, requestId: Long, fill: Bundle.() -> Unit = {}) {
        if (target == null) return
        val message = Message.obtain(null, what)
        message.data = Bundle().apply {
            putLong(AuxEngineProtocol.KEY_REQUEST_ID, requestId)
            fill()
        }
        runCatching { target.send(message) }
    }

    private fun processName(): String = runCatching { Application.getProcessName() }
        .getOrNull()
        ?.takeIf { it.isNotBlank() }
        ?: "unknown"

    private companion object {
        const val TAG = "SirrakAuxEngine"
    }
}
