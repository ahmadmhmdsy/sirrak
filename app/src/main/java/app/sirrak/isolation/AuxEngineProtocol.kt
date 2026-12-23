package app.sirrak.isolation

/**
 * 2.10 step 13 (X4, AC-12, docs/90 §7/§8): the fixed vocabulary of the auxiliary-engine isolation
 * protocol. The app process hosts the three non-chat engines behind [IsolatedAuxEngineService] in
 * `<applicationId>:engine` and selects these wrappers only when [app.sirrak.EngineIsolationPreference]
 * was on at app start; with the switch off the in-process engines run exactly as before.
 *
 * Requests carry a positive [KEY_REQUEST_ID] minted by the client; every reply echoes it and the
 * client accepts only the id it is waiting for. Request ids match the chat protocol's intent while
 * this service keeps its own message space: both services live in the same `:engine` process.
 */
object AuxEngineProtocol {

    /** Payload staging directory under the app cache; both processes share the app's cacheDir. */
    const val CACHE_DIR = "aux-engine-wire"

    // Client (app process) -> service (engine process)
    const val MSG_HELLO = 1
    const val MSG_WHISPER_LOAD = 2
    const val MSG_WHISPER_UNLOAD = 3
    const val MSG_WHISPER_TRANSCRIBE = 4
    const val MSG_OCR_EXTRACT = 5
    const val MSG_EMBED_OPEN = 6
    const val MSG_EMBED_BATCH = 7
    const val MSG_EMBED_CLOSE = 8

    // Service (engine process) -> client (app process)
    const val MSG_STATE = 101
    const val MSG_WHISPER_LOADED = 102
    const val MSG_WHISPER_LOAD_FAILED = 103
    const val MSG_WHISPER_RESULT = 104
    const val MSG_WHISPER_FAILED = 105
    const val MSG_OCR_RESULT = 106
    const val MSG_OCR_FAILED = 107
    const val MSG_EMBED_OPENED = 108
    const val MSG_EMBED_FAILED = 109
    const val MSG_EMBED_VECTORS = 110
    const val MSG_EMBED_CLOSED = 111
    const val MSG_WHISPER_UNLOADED = 112

    /** Every message id this protocol defines; JVM tests assert they are distinct. */
    val allMessageIds: List<Int> = listOf(
        MSG_HELLO, MSG_WHISPER_LOAD, MSG_WHISPER_UNLOAD, MSG_WHISPER_TRANSCRIBE,
        MSG_OCR_EXTRACT, MSG_EMBED_OPEN, MSG_EMBED_BATCH, MSG_EMBED_CLOSE,
        MSG_STATE, MSG_WHISPER_LOADED, MSG_WHISPER_LOAD_FAILED, MSG_WHISPER_RESULT,
        MSG_WHISPER_FAILED, MSG_OCR_RESULT, MSG_OCR_FAILED, MSG_EMBED_OPENED,
        MSG_EMBED_FAILED, MSG_EMBED_VECTORS, MSG_EMBED_CLOSED, MSG_WHISPER_UNLOADED,
    )

    // Routing
    const val KEY_REQUEST_ID = "requestId"
    const val KEY_DEBUG_CRASH = "debugCrash"

    // Process identity
    const val KEY_PID = "pid"
    const val KEY_PROCESS = "process"

    // Whisper
    const val KEY_MODEL_ID = "modelId"
    const val KEY_MODEL_DISPLAY_NAME = "modelDisplayName"
    const val KEY_MODEL_ENGINE_ID = "modelEngineId"
    const val KEY_ENCODER_PATH = "encoderPath"
    const val KEY_DECODER_PATH = "decoderPath"
    const val KEY_TOKENS_PATH = "tokensPath"
    const val KEY_MODEL_SIZE = "modelSize"
    const val KEY_LANGUAGE = "language"
    const val KEY_WAV_PATH = "wavPath"
    const val KEY_TEXT = "text"
    const val KEY_DETECTED_LANGUAGE = "detectedLanguage"
    const val KEY_AUDIO_MS = "audioMs"
    const val KEY_LATENCY_MS = "latencyMs"

    // OCR
    const val KEY_IMAGE_PATH = "imagePath"
    const val KEY_MIME = "mime"
    const val KEY_LINES = "lines"
    const val KEY_WIDTH = "width"
    const val KEY_HEIGHT = "height"
    const val KEY_ELAPSED_MS = "elapsedMs"
    const val KEY_FAILURE_ID = "failureId"
    const val KEY_MESSAGE = "message"

    // Embeddings
    const val KEY_MODEL_PATH = "modelPath"
    const val KEY_INPUT_PATH = "inputPath"
    const val KEY_OUTPUT_PATH = "outputPath"
    const val KEY_DIMENSIONS = "dimensions"

    // Failures
    const val KEY_REASON = "reason"

    // Timeouts (milliseconds)
    const val CONNECT_TIMEOUT_MS = 10_000L
    const val WHISPER_LOAD_TIMEOUT_MS = 120_000L
    const val WHISPER_TRANSCRIBE_TIMEOUT_MS = 300_000L
    const val OCR_TIMEOUT_MS = 120_000L
    const val EMBED_OPEN_TIMEOUT_MS = 120_000L
    const val EMBED_BATCH_TIMEOUT_MS = 300_000L
    const val EMBED_CLOSE_TIMEOUT_MS = 5_000L
}
