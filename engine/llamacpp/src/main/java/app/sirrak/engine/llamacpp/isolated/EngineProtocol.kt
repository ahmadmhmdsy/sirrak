package app.sirrak.engine.llamacpp.isolated

/**
 * 2.9 (docs/89 step 4a, docs/90): the isolated-engine protocol's fixed vocabulary. Pure Kotlin so
 * JVM unit tests pin the ids, keys and payload codec without an Android runtime; [EngineWire] is the
 * only Android/Bundle layer on top, and both client and service go through it so they cannot drift.
 *
 * Request ids: every client request carries [KEY_REQUEST_ID] as a positive Long minted by the
 * client's counter. Every reply echoes the id it answers; the client accepts a reply only for the
 * request it is currently waiting for, so a late token from a stopped answer cannot enter the next.
 */
object EngineProtocol {

    /** Manifest process suffix: the service runs as `<applicationId>:engine`. */
    const val PROCESS_SUFFIX = ":engine"

    // Client (app process) -> service (engine process)
    const val MSG_HELLO = 1
    const val MSG_LOAD = 2
    const val MSG_GENERATE = 3
    const val MSG_STOP = 4
    const val MSG_UNLOAD = 5
    const val MSG_SIMULATE_CRASH = 6
    const val MSG_TEMPLATES = 7
    const val MSG_PREVIEW = 8

    // Service (engine process) -> client (app process)
    const val MSG_STATE = 101
    const val MSG_LOADED = 102
    const val MSG_LOAD_FAILED = 103
    const val MSG_TOKEN = 104
    const val MSG_COMPLETED = 105
    const val MSG_GENERATION_FAILED = 106
    const val MSG_UNLOADED = 107
    const val MSG_TEMPLATES_RESULT = 108
    const val MSG_PREVIEW_RESULT = 109

    /** Every message id the protocol defines; JVM tests assert they are distinct. */
    val allMessageIds: List<Int> = listOf(
        MSG_HELLO, MSG_LOAD, MSG_GENERATE, MSG_STOP, MSG_UNLOAD, MSG_SIMULATE_CRASH,
        MSG_TEMPLATES, MSG_PREVIEW,
        MSG_STATE, MSG_LOADED, MSG_LOAD_FAILED, MSG_TOKEN, MSG_COMPLETED,
        MSG_GENERATION_FAILED, MSG_UNLOADED, MSG_TEMPLATES_RESULT, MSG_PREVIEW_RESULT,
    )

    // Request/reply routing
    const val KEY_REQUEST_ID = "requestId"
    const val KEY_PAYLOAD = "payload"

    // Load request and loaded state
    const val KEY_MODEL_ID = "modelId"
    const val KEY_MODEL_NAME = "modelName"
    const val KEY_MODEL_PATH = "modelPath"
    const val KEY_MODEL_SIZE = "modelSize"
    const val KEY_MODEL_QUANT = "modelQuant"
    const val KEY_MODEL_PROJECTOR = "modelProjector"
    const val KEY_MODEL_KEY = "modelKey"
    const val KEY_CONTEXT_TOKENS = "contextTokens"
    const val KEY_MODEL_LOADED = "modelLoaded"
    const val KEY_PID = "pid"
    const val KEY_PROCESS = "process"

    // Generation / preview
    const val KEY_PROMPT = "prompt"
    const val KEY_SYSTEM_PROMPT = "systemPrompt"
    const val KEY_ROLES = "roles"
    const val KEY_TEXTS = "texts"
    const val KEY_TEMPLATE = "template"
    const val KEY_DELTA = "delta"
    const val KEY_REASON = "reason"
    const val KEY_HAS_STATS = "hasStats"
    const val KEY_STAT_PROMPT_TOKENS = "statPromptTokens"
    const val KEY_STAT_TURNS_DROPPED = "statTurnsDropped"
    const val KEY_STAT_PREFILL_MS = "statPrefillMs"
    const val KEY_STAT_TTFT_MS = "statTtftMs"
    const val KEY_STAT_GENERATED_TOKENS = "statGeneratedTokens"
    const val KEY_STAT_GENERATION_MS = "statGenerationMs"
    const val KEY_STAT_TOKENS_PER_SECOND = "statTokensPerSecond"
    const val KEY_STAT_STOPPED = "statStopped"
    const val KEY_STAT_STOP_MATCHED = "statStopMatched"
    const val KEY_STAT_IMAGE_TOKENS = "statImageTokens"

    // Model facts
    const val KEY_FACTS_PRESENT = "factsPresent"
    const val KEY_FACTS_ARCHITECTURE = "factsArchitecture"
    const val KEY_FACTS_N_CTX_TRAIN = "factsNCtxTrain"
    const val KEY_FACTS_N_PARAMS = "factsNParams"
    const val KEY_FACTS_N_VOCAB = "factsNVocab"
    const val KEY_FACTS_TEMPLATE_SOURCE = "factsTemplateSource"
    const val KEY_FACTS_TEMPLATE_FIRST_LINE = "factsTemplateFirstLine"
    const val KEY_FACTS_TEMPLATE_HASH = "factsTemplateHash"
    const val KEY_FACTS_SAMPLING = "factsSampling"
    const val KEY_FACTS_BOS = "factsBos"
    const val KEY_FACTS_EOS = "factsEos"

    // Capabilities
    const val KEY_CAP_TEXT = "capText"
    const val KEY_CAP_IMAGES = "capImages"
    const val KEY_CAP_DOCUMENTS = "capDocuments"
    const val KEY_CAP_AUDIO = "capAudioTranscripts"

    // Templates / preview / unload
    const val KEY_TEMPLATES = "templates"
    const val KEY_HAS_TEXT = "hasText"
    const val KEY_PREVIEW_TEXT = "previewText"
    const val KEY_UNLOADED = "unloaded"

    // Timeouts (milliseconds)
    const val CONNECT_TIMEOUT_MS = 10_000L
    const val LOAD_TIMEOUT_MS = 120_000L
    const val GENERATION_TIMEOUT_MS = 300_000L
    const val PREVIEW_TIMEOUT_MS = 3_000L
    const val TEMPLATES_TIMEOUT_MS = 3_000L
    const val UNLOAD_TIMEOUT_MS = 5_000L
}

/** Bounded copy of the service's state, the answer to HELLO. */
data class EngineServiceState(
    val pid: Int = -1,
    val processName: String? = null,
    val modelLoaded: Boolean = false,
    val modelKey: String? = null,
    val modelName: String? = null,
    val facts: app.sirrak.core.runtime.ModelFacts? = null,
    val loadedContextTokens: Int? = null,
    val capabilities: app.sirrak.core.runtime.EngineCapabilities = app.sirrak.core.runtime.EngineCapabilities.TextOnly,
    val templates: List<String> = emptyList(),
)
