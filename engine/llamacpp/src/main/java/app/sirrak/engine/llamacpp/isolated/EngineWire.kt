package app.sirrak.engine.llamacpp.isolated

import android.os.Bundle
import android.os.ParcelFileDescriptor
import app.sirrak.core.runtime.ChatTurn
import app.sirrak.core.runtime.EngineCapabilities
import app.sirrak.core.runtime.EngineStats
import app.sirrak.core.runtime.InstalledModel
import app.sirrak.core.runtime.ModelFacts
import app.sirrak.core.runtime.Role
import app.sirrak.core.runtime.TemplateChoice
import app.sirrak.core.runtime.TemplateSource

/**
 * 2.9 (docs/89 step 4a, docs/90 §4): the Android/Bundle half of the isolated-engine protocol. All
 * message ids and keys live in [EngineProtocol]; this object is the single codec for every payload
 * that crosses the Binder, so client and service cannot disagree on a key or a nullable field.
 *
 * Nothing large is written into a Bundle: a generation request carries only its id and a
 * [ParcelFileDescriptor] whose file holds the [EnginePayload] bytes.
 */
object EngineWire {

    class LoadRequest(
        val requestId: Long,
        val model: InstalledModel,
        val contextTokens: Int,
    )

    class GenerationRequest(
        val requestId: Long,
        val payload: ParcelFileDescriptor?,
    )

    class PreviewRequest(
        val requestId: Long,
        val systemPrompt: String,
        val prompt: String,
        val history: List<ChatTurn>,
        val templateName: String?,
    )

    fun requestId(data: Bundle): Long = data.getLong(EngineProtocol.KEY_REQUEST_ID, 0L)

    // ---- load ------------------------------------------------------------------------------

    fun putLoadRequest(
        data: Bundle,
        requestId: Long,
        model: InstalledModel,
        contextTokens: Int,
    ) {
        data.putLong(EngineProtocol.KEY_REQUEST_ID, requestId)
        data.putString(EngineProtocol.KEY_MODEL_ID, model.id)
        data.putString(EngineProtocol.KEY_MODEL_NAME, model.displayName)
        data.putString(EngineProtocol.KEY_MODEL_PATH, model.path)
        data.putLong(EngineProtocol.KEY_MODEL_SIZE, model.sizeBytes)
        data.putString(EngineProtocol.KEY_MODEL_QUANT, model.quantization)
        data.putString(EngineProtocol.KEY_MODEL_PROJECTOR, model.visionProjectorPath)
        data.putInt(EngineProtocol.KEY_CONTEXT_TOKENS, contextTokens)
    }

    fun readLoadRequest(data: Bundle): LoadRequest? {
        val requestId = requestId(data)
        val path = data.getString(EngineProtocol.KEY_MODEL_PATH)?.takeIf { it.isNotBlank() } ?: return null
        val name = data.getString(EngineProtocol.KEY_MODEL_NAME)?.takeIf { it.isNotBlank() } ?: path
        val id = data.getString(EngineProtocol.KEY_MODEL_ID)?.takeIf { it.isNotBlank() } ?: name
        val contextTokens = data.getInt(EngineProtocol.KEY_CONTEXT_TOKENS, DEFAULT_CONTEXT_TOKENS)
            .coerceIn(MIN_CONTEXT_TOKENS, MAX_CONTEXT_TOKENS)
        val model = InstalledModel(
            id = id,
            displayName = name,
            path = path,
            sizeBytes = data.getLong(EngineProtocol.KEY_MODEL_SIZE, 0L),
            quantization = data.getString(EngineProtocol.KEY_MODEL_QUANT),
            visionProjectorPath = data.getString(EngineProtocol.KEY_MODEL_PROJECTOR),
        )
        return LoadRequest(requestId, model, contextTokens)
    }

    // ---- generation ------------------------------------------------------------------------

    fun putGenerationRequest(data: Bundle, requestId: Long, payload: ParcelFileDescriptor) {
        data.putLong(EngineProtocol.KEY_REQUEST_ID, requestId)
        data.putParcelable(EngineProtocol.KEY_PAYLOAD, payload)
    }

    @Suppress("DEPRECATION")
    fun readGenerationRequest(data: Bundle): GenerationRequest {
        val payload = data.getParcelable(EngineProtocol.KEY_PAYLOAD) as? ParcelFileDescriptor
        return GenerationRequest(requestId(data), payload)
    }

    fun putStop(data: Bundle, requestId: Long) {
        data.putLong(EngineProtocol.KEY_REQUEST_ID, requestId)
    }

    fun putReason(data: Bundle, reason: String) {
        data.putString(EngineProtocol.KEY_REASON, reason)
    }

    fun reason(data: Bundle, fallback: String): String =
        data.getString(EngineProtocol.KEY_REASON)?.takeIf { it.isNotBlank() } ?: fallback

    // ---- preview ---------------------------------------------------------------------------

    fun putPreviewRequest(
        data: Bundle,
        requestId: Long,
        systemPrompt: String,
        prompt: String,
        history: List<ChatTurn>,
        templateName: String?,
    ) {
        data.putLong(EngineProtocol.KEY_REQUEST_ID, requestId)
        data.putString(EngineProtocol.KEY_SYSTEM_PROMPT, systemPrompt)
        data.putString(EngineProtocol.KEY_PROMPT, prompt)
        putHistory(data, history)
        data.putString(EngineProtocol.KEY_TEMPLATE, templateName)
    }

    fun readPreviewRequest(data: Bundle): PreviewRequest = PreviewRequest(
        requestId = requestId(data),
        systemPrompt = data.getString(EngineProtocol.KEY_SYSTEM_PROMPT).orEmpty(),
        prompt = data.getString(EngineProtocol.KEY_PROMPT).orEmpty(),
        history = readHistory(data),
        templateName = data.getString(EngineProtocol.KEY_TEMPLATE)?.takeIf { it.isNotBlank() },
    )

    fun putHistory(data: Bundle, history: List<ChatTurn>) {
        data.putStringArray(EngineProtocol.KEY_ROLES, history.map { it.role.name }.toTypedArray())
        data.putStringArray(EngineProtocol.KEY_TEXTS, history.map { it.text }.toTypedArray())
    }

    fun readHistory(data: Bundle): List<ChatTurn> {
        val roles = data.getStringArray(EngineProtocol.KEY_ROLES).orEmpty()
        val texts = data.getStringArray(EngineProtocol.KEY_TEXTS).orEmpty()
        return roles.indices.mapNotNull { index ->
            val role = roles.getOrNull(index)?.let { name ->
                Role.entries.firstOrNull { it.name == name }
            } ?: return@mapNotNull null
            ChatTurn(role, texts.getOrElse(index) { "" })
        }
    }

    fun putPreviewResult(data: Bundle, requestId: Long, text: String?) {
        data.putLong(EngineProtocol.KEY_REQUEST_ID, requestId)
        data.putBoolean(EngineProtocol.KEY_HAS_TEXT, text != null)
        if (text != null) data.putString(EngineProtocol.KEY_PREVIEW_TEXT, text)
    }

    fun previewText(data: Bundle): String? =
        if (data.getBoolean(EngineProtocol.KEY_HAS_TEXT, false)) {
            data.getString(EngineProtocol.KEY_PREVIEW_TEXT)?.takeIf { it.isNotEmpty() }
        } else {
            null
        }

    // ---- templates -------------------------------------------------------------------------

    fun putTemplates(data: Bundle, templates: List<String>) {
        data.putStringArrayList(EngineProtocol.KEY_TEMPLATES, ArrayList(templates))
    }

    fun readTemplates(data: Bundle): List<String> =
        data.getStringArrayList(EngineProtocol.KEY_TEMPLATES)?.filter { it.isNotBlank() }.orEmpty()

    // ---- model facts -----------------------------------------------------------------------

    fun putFacts(data: Bundle, facts: ModelFacts?) {
        data.putBoolean(EngineProtocol.KEY_FACTS_PRESENT, facts != null)
        if (facts == null) return
        facts.architecture?.let { data.putString(EngineProtocol.KEY_FACTS_ARCHITECTURE, it) }
        data.putInt(EngineProtocol.KEY_FACTS_N_CTX_TRAIN, facts.nCtxTrain)
        data.putLong(EngineProtocol.KEY_FACTS_N_PARAMS, facts.nParams)
        data.putInt(EngineProtocol.KEY_FACTS_N_VOCAB, facts.nVocab)
        data.putString(EngineProtocol.KEY_FACTS_TEMPLATE_SOURCE, facts.templateSource.name)
        facts.templateFirstLine?.let { data.putString(EngineProtocol.KEY_FACTS_TEMPLATE_FIRST_LINE, it) }
        facts.templateHash?.let { data.putString(EngineProtocol.KEY_FACTS_TEMPLATE_HASH, it) }
        val sampling = ArrayList<String>(facts.samplingMetadata.size * 2)
        facts.samplingMetadata.forEach { (key, value) ->
            sampling += key
            sampling += value
        }
        data.putStringArray(EngineProtocol.KEY_FACTS_SAMPLING, sampling.toTypedArray())
        facts.bosTokenId?.let { data.putInt(EngineProtocol.KEY_FACTS_BOS, it) }
        facts.eosTokenId?.let { data.putInt(EngineProtocol.KEY_FACTS_EOS, it) }
    }

    fun readFacts(data: Bundle): ModelFacts? {
        if (!data.getBoolean(EngineProtocol.KEY_FACTS_PRESENT, false)) return null
        val sampling = data.getStringArray(EngineProtocol.KEY_FACTS_SAMPLING).orEmpty()
        val metadata = LinkedHashMap<String, String>()
        var index = 0
        while (index + 1 < sampling.size) {
            metadata[sampling[index]] = sampling[index + 1]
            index += 2
        }
        val source = data.getString(EngineProtocol.KEY_FACTS_TEMPLATE_SOURCE)
            ?.let { name -> TemplateSource.entries.firstOrNull { it.name == name } }
            ?: TemplateSource.NONE
        return ModelFacts(
            architecture = data.getString(EngineProtocol.KEY_FACTS_ARCHITECTURE),
            nCtxTrain = data.getInt(EngineProtocol.KEY_FACTS_N_CTX_TRAIN, 0),
            nParams = data.getLong(EngineProtocol.KEY_FACTS_N_PARAMS, 0L),
            nVocab = data.getInt(EngineProtocol.KEY_FACTS_N_VOCAB, 0),
            templateSource = source,
            templateFirstLine = data.getString(EngineProtocol.KEY_FACTS_TEMPLATE_FIRST_LINE),
            templateHash = data.getString(EngineProtocol.KEY_FACTS_TEMPLATE_HASH),
            samplingMetadata = metadata,
            bosTokenId = data.let { if (it.containsKey(EngineProtocol.KEY_FACTS_BOS)) it.getInt(EngineProtocol.KEY_FACTS_BOS) else null },
            eosTokenId = data.let { if (it.containsKey(EngineProtocol.KEY_FACTS_EOS)) it.getInt(EngineProtocol.KEY_FACTS_EOS) else null },
        )
    }

    // ---- capabilities ----------------------------------------------------------------------

    fun putCapabilities(data: Bundle, capabilities: EngineCapabilities) {
        data.putBoolean(EngineProtocol.KEY_CAP_TEXT, capabilities.text)
        data.putBoolean(EngineProtocol.KEY_CAP_IMAGES, capabilities.images)
        data.putBoolean(EngineProtocol.KEY_CAP_DOCUMENTS, capabilities.documents)
        data.putBoolean(EngineProtocol.KEY_CAP_AUDIO, capabilities.audioTranscripts)
    }

    fun readCapabilities(data: Bundle): EngineCapabilities = EngineCapabilities(
        text = data.getBoolean(EngineProtocol.KEY_CAP_TEXT, true),
        images = data.getBoolean(EngineProtocol.KEY_CAP_IMAGES, false),
        documents = data.getBoolean(EngineProtocol.KEY_CAP_DOCUMENTS, false),
        audioTranscripts = data.getBoolean(EngineProtocol.KEY_CAP_AUDIO, false),
    )

    // ---- stats -----------------------------------------------------------------------------

    fun putStats(data: Bundle, stats: EngineStats?) {
        data.putBoolean(EngineProtocol.KEY_HAS_STATS, stats != null)
        if (stats == null) return
        data.putInt(EngineProtocol.KEY_STAT_PROMPT_TOKENS, stats.promptTokens)
        data.putInt(EngineProtocol.KEY_STAT_TURNS_DROPPED, stats.turnsDropped)
        data.putDouble(EngineProtocol.KEY_STAT_PREFILL_MS, stats.prefillMs)
        data.putDouble(EngineProtocol.KEY_STAT_TTFT_MS, stats.ttftMs)
        data.putInt(EngineProtocol.KEY_STAT_GENERATED_TOKENS, stats.generatedTokens)
        data.putDouble(EngineProtocol.KEY_STAT_GENERATION_MS, stats.generationMs)
        data.putDouble(EngineProtocol.KEY_STAT_TOKENS_PER_SECOND, stats.tokensPerSecond)
        data.putBoolean(EngineProtocol.KEY_STAT_STOPPED, stats.stopped)
        data.putBoolean(EngineProtocol.KEY_STAT_STOP_MATCHED, stats.stopSequenceMatched)
        data.putInt(EngineProtocol.KEY_STAT_IMAGE_TOKENS, stats.imageTokens)
    }

    fun readStats(data: Bundle): EngineStats? {
        if (!data.getBoolean(EngineProtocol.KEY_HAS_STATS, false)) return null
        return EngineStats(
            promptTokens = data.getInt(EngineProtocol.KEY_STAT_PROMPT_TOKENS, 0),
            turnsDropped = data.getInt(EngineProtocol.KEY_STAT_TURNS_DROPPED, 0),
            prefillMs = data.getDouble(EngineProtocol.KEY_STAT_PREFILL_MS, 0.0),
            ttftMs = data.getDouble(EngineProtocol.KEY_STAT_TTFT_MS, -1.0),
            generatedTokens = data.getInt(EngineProtocol.KEY_STAT_GENERATED_TOKENS, 0),
            generationMs = data.getDouble(EngineProtocol.KEY_STAT_GENERATION_MS, 0.0),
            tokensPerSecond = data.getDouble(EngineProtocol.KEY_STAT_TOKENS_PER_SECOND, 0.0),
            stopped = data.getBoolean(EngineProtocol.KEY_STAT_STOPPED, false),
            stopSequenceMatched = data.getBoolean(EngineProtocol.KEY_STAT_STOP_MATCHED, false),
            imageTokens = data.getInt(EngineProtocol.KEY_STAT_IMAGE_TOKENS, 0),
        )
    }

    // ---- service state ---------------------------------------------------------------------

    fun putState(data: Bundle, state: EngineServiceState) {
        data.putInt(EngineProtocol.KEY_PID, state.pid)
        data.putString(EngineProtocol.KEY_PROCESS, state.processName)
        data.putBoolean(EngineProtocol.KEY_MODEL_LOADED, state.modelLoaded)
        data.putString(EngineProtocol.KEY_MODEL_KEY, state.modelKey)
        data.putString(EngineProtocol.KEY_MODEL_NAME, state.modelName)
        putFacts(data, state.facts)
        if (state.loadedContextTokens != null) {
            data.putInt(EngineProtocol.KEY_CONTEXT_TOKENS, state.loadedContextTokens)
        } else {
            data.remove(EngineProtocol.KEY_CONTEXT_TOKENS)
        }
        putCapabilities(data, state.capabilities)
        putTemplates(data, state.templates)
    }

    fun readState(data: Bundle): EngineServiceState {
        val context = if (data.containsKey(EngineProtocol.KEY_CONTEXT_TOKENS)) {
            data.getInt(EngineProtocol.KEY_CONTEXT_TOKENS)
        } else {
            null
        }
        return EngineServiceState(
            pid = data.getInt(EngineProtocol.KEY_PID, -1),
            processName = data.getString(EngineProtocol.KEY_PROCESS),
            modelLoaded = data.getBoolean(EngineProtocol.KEY_MODEL_LOADED, false),
            modelKey = data.getString(EngineProtocol.KEY_MODEL_KEY),
            modelName = data.getString(EngineProtocol.KEY_MODEL_NAME),
            facts = readFacts(data),
            loadedContextTokens = context,
            capabilities = readCapabilities(data),
            templates = readTemplates(data),
        )
    }

    /** Builds the reply to HELLO; also the body of a LOADED reply (with request id). */
    fun putLoaded(data: Bundle, requestId: Long, state: EngineServiceState) {
        data.putLong(EngineProtocol.KEY_REQUEST_ID, requestId)
        putState(data, state)
    }

    const val DEFAULT_CONTEXT_TOKENS = 2048
    const val MIN_CONTEXT_TOKENS = 256
    const val MAX_CONTEXT_TOKENS = 131_072
}
