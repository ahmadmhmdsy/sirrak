package app.sirrak.core.runtime

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class ThemeMode { LIGHT, DARK, SYSTEM }

enum class AppLanguage(val tag: String) {
    ARABIC("ar"),
    ENGLISH("en");

    companion object {
        fun fromTag(tag: String?): AppLanguage = entries.firstOrNull { it.tag == tag } ?: ARABIC
    }
}

/**
 * The assistant's answer language (P1-17). [id] is the persisted contract: Settings stores it and the
 * prompt build reads it. AUTO keeps the shipped rule — the language of the user's last message
 * decides — so selecting AUTO can never change generated output.
 */
enum class ResponseLanguage(val id: String) {
    AUTO("auto"),
    ARABIC("ar"),
    ENGLISH("en");

    companion object {
        /** Missing or unknown persisted ids resolve to [AUTO]: a removed value never crashes startup. */
        fun fromId(id: String?): ResponseLanguage =
            entries.firstOrNull { it.id == id?.trim()?.lowercase() } ?: AUTO
    }
}

/** Shared AUTO state for [SettingsService] implementations that do not persist settings (tests/fakes). */
private val defaultResponseLanguageFlow: StateFlow<ResponseLanguage> =
    MutableStateFlow(ResponseLanguage.AUTO)

enum class Role { USER, ASSISTANT }

/**
 * One transcript message. [attachments] carries the M7 attachment metadata for this turn (never the
 * bytes); the engine reads the rendered content through [AttachmentPrompt], while the transcript and
 * the backup document keep the durable description. [citations] is the M8 grounded-answer provenance:
 * assistant turns carry the numbered sources the model cited, or - when a small model omits the
 * inline [n] markers - the retrieved sources the answer was grounded on, snapshotted at answer time.
 * Defaults keep M3-M7 data and fakes source-compatible.
 */
/**
 * docs/59 A-2: what the engine measured for one attempt, kept with the answer so a comparison shows
 * the numbers of *that* attempt after a reopen or a model switch, instead of a remembered last run.
 * Only engines that report their own STATS produce one; a scripted or demo engine produces none and
 * the comparison says "not measured" rather than inventing a speed. Times are milliseconds and
 * [tokensPerSecond] is generation-only, exactly as the engine reported it.
 */
data class AttemptStats(
    val promptTokens: Int = 0,
    val generatedTokens: Int = 0,
    val prefillMs: Double = 0.0,
    val ttftMs: Double = -1.0,
    val generationMs: Double = 0.0,
    val tokensPerSecond: Double = 0.0,
) {
    /** A measurement needs both a generated-token count and a positive generation speed. */
    val measured: Boolean get() = generatedTokens > 0 && tokensPerSecond > 0.0
}

/** A measured engine STATS line as durable attempt data; null when the engine measured nothing. */
fun EngineStats.asAttemptStats(): AttemptStats? {
    if (generatedTokens <= 0 || tokensPerSecond <= 0.0) return null
    return AttemptStats(
        promptTokens = promptTokens,
        generatedTokens = generatedTokens,
        prefillMs = prefillMs,
        ttftMs = ttftMs,
        generationMs = generationMs,
        tokensPerSecond = tokensPerSecond,
    )
}

/**
 * docs/58 W3: an answer a non-destructive retry replaced. It travels with the surviving answer as
 * data, never as live memory: the old text, the model that wrote it, its own partial/truncated
 * flags, and (docs/59 A-2) its measured stats so reopening or exporting never silently drops an
 * attempt the user may want to compare.
 */
data class PreviousAttempt(
    val text: String,
    val modelName: String,
    val stopped: Boolean = false,
    val truncated: Boolean = false,
    val stats: AttemptStats? = null,
)

data class ChatTurn(
    val role: Role,
    val text: String,
    val attachments: List<Attachment> = emptyList(),
    val citations: List<Citation> = emptyList(),
    /** B2: the user stopped this answer; the partial text is real and keeps its marker on reopen. */
    val stopped: Boolean = false,
    /** B3: the answer ended at the model's token ceiling, not at an ending. */
    val truncated: Boolean = false,
    /** B3: the model cited nothing, so [citations] is the retrieved set rather than a cited set. */
    val citationsRetrieved: Boolean = false,
    /** Pillar P1-10: the source number each citation was written as, aligned with [citations]. */
    val citationNumbers: List<Int> = emptyList(),
    /** docs/58 W3: the model that produced this answer, when the host reports one. */
    val modelName: String? = null,
    /** docs/58 W3: the attempt this answer replaced by a retry on another model, if any. */
    val previousAttempt: PreviousAttempt? = null,
    /** docs/59 A-2: the engine's own measurement for this answer, when it reported one. */
    val stats: AttemptStats? = null,
)

data class SourceRef(val title: String, val note: String? = null)

data class Suggestion(val prompt: String, val gloss: String)

data class ModelInfo(
    val id: String,
    val displayName: String,
    val parameterLabel: String,
    val quant: String,
    val sizeLabel: String,
    val ramLabel: String,
    val status: String,
)

data class DemoReply(val lines: List<String>, val sources: List<SourceRef>)

/**
 * Per-request telemetry from a real engine (P0-6). The fields mirror the STATS line the native layer
 * logs, so the UI can report generation-only speed instead of dividing an estimate by the whole
 * request wall time. [ttftMs] is negative when no token was produced before the stream ended.
 */
data class EngineStats(
    val promptTokens: Int = 0,
    val turnsDropped: Int = 0,
    val prefillMs: Double = 0.0,
    val ttftMs: Double = -1.0,
    val generatedTokens: Int = 0,
    val generationMs: Double = 0.0,
    val tokensPerSecond: Double = 0.0,
    val stopped: Boolean = false,
    val stopSequenceMatched: Boolean = false,
    val imageTokens: Int = 0,
)

sealed interface EngineChunk {
    data class Delta(val text: String) : EngineChunk

    /**
     * One terminal success chunk. [stats] is additive: null for engines (and scripted tests) that
     * do not measure generation, so every existing caller keeps working.
     */
    data class Completed(val sources: List<SourceRef>, val stats: EngineStats? = null) : EngineChunk

    data class Failed(val reason: String) : EngineChunk
}

/** The one seam every real engine (llama.cpp, LiteRT-LM) will implement behind. */
interface InferenceEngine {
    val id: String
    val displayName: String

    /** Observable engine lifecycle; the chat surface and the engine chip both read this. */
    val status: StateFlow<EngineStatus>

    /** GGUF facts of the loaded model, or null when no model is loaded (the demo engine). */
    val modelFacts: ModelFacts? get() = null

    /**
     * AC-2: the context window this engine is actually running with, or null when unknown/unloaded.
     * A per-model context choice changes it without changing app.json, so the prompt budget must read
     * this value instead of the config default. Engines that cannot report it keep the fallback.
     */
    val loadedContextTokens: Int? get() = null

    /**
     * What this engine can consume today. The composer's attachment gate reads it, so a text-only
     * engine honestly disables documents/images/audio instead of accepting a file it cannot read
     * (M7). Engines that gain a capability (mmproj in M9) override this without touching the UI.
     */
    val capabilities: EngineCapabilities get() = EngineCapabilities.TextOnly

    fun stream(prompt: String, history: List<ChatTurn>): Flow<EngineChunk>

    /**
     * Generation with the resolved parameter/template layers. Engines that cannot apply options fall
     * back to the simple overload, so adding an option never breaks an engine implementation.
     */
    fun stream(
        prompt: String,
        history: List<ChatTurn>,
        options: GenerationOptions,
    ): Flow<EngineChunk> = stream(prompt, history)

    /**
     * M9: generation with local images attached to the current question. Engines without vision fall
     * back to the text path, so the caller never needs an engine-type check; whether the composer
     * offers images at all is decided by [capabilities].
     */
    fun streamWithImages(
        prompt: String,
        history: List<ChatTurn>,
        images: List<ImageInput>,
        options: GenerationOptions,
    ): Flow<EngineChunk> = stream(prompt, history, options)

    /** Best-effort cooperative cancellation; generation may already have finished. */
    fun stop() {}
}

interface SettingsService {
    val themeMode: StateFlow<ThemeMode>

    /**
     * Persisted theme-pack id. A string, not an enum, because packs are data: :core:design owns the
     * registry and may add/remove packs without :core:runtime knowing any of them. Implementations
     * resolve unknown ids through the registry (default pack) before exposing them.
     */
    val themePackId: StateFlow<String>

    /**
     * Persisted text-size preset id. A string, not a percent, for the same reason as [themePackId]:
     * :core:design owns the preset registry and may add/remove/resize presets without :core:runtime
     * knowing any of them. Implementations resolve unknown ids to the 100% default before exposing.
     */
    val fontScaleId: StateFlow<String>
    val language: StateFlow<AppLanguage>

    /** Global system prompt; null/blank means "use the app.json default / localised resource". */
    val systemPrompt: StateFlow<String?>

    /**
     * Whether Settings > Model shows the advanced parameter group. A persisted preference, not UI
     * state, so the same screen opens the same way after a restart.
     */
    val modelAdvanced: StateFlow<Boolean>

    /**
     * Which language the assistant should answer in (P1-17). AUTO is today's behaviour: the prompt's
     * rule follows the user's last message. Persisted from Settings; the prompt-side consumption is a
     * later wave, so the default getter/no-op setter keep every existing implementation compatible.
     */
    val responseLanguage: StateFlow<ResponseLanguage>
        get() = defaultResponseLanguageFlow

    fun setThemeMode(mode: ThemeMode)
    fun setThemePack(packId: String)
    fun setFontScale(scaleId: String)
    fun setLanguage(language: AppLanguage)
    fun setSystemPrompt(prompt: String?)
    fun setModelAdvanced(enabled: Boolean)
    fun setResponseLanguage(language: ResponseLanguage) {}
}

/**
 * Durable memory for the chat transcript. The chat feature depends on this seam only, so storage can
 * change (a JSON file today, a database later) without touching conversation logic. Every turn stays
 * on disk; [MAX_TURNS] only bounds what one request hands to the engine, and there the newest win.
 */
interface ConversationStore {
    fun load(): List<ChatTurn>
    /** Replaces the stored transcript; throws an IOException when it could not be written. */
    fun save(turns: List<ChatTurn>)
    fun clear()

    companion object {
        /** The most turns one engine request carries; older ones stay in the transcript. */
        const val MAX_TURNS = 200
    }
}

/** All editable content comes from assets: suggestions, model catalogue and demo answers. */
interface ContentRepository {
    fun suggestions(): List<Suggestion>
    fun models(): List<ModelInfo>
    fun demoReply(prompt: String): DemoReply
}
