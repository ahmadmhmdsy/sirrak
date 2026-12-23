package app.sirrak.engine.llamacpp

import android.util.Log
import app.sirrak.core.runtime.ChatTurn
import app.sirrak.core.runtime.EngineCapabilities
import app.sirrak.core.runtime.EngineChunk
import app.sirrak.core.runtime.EngineHold
import app.sirrak.core.runtime.EngineReasons
import app.sirrak.core.runtime.EngineStats
import app.sirrak.core.runtime.EngineStatus
import app.sirrak.core.runtime.GenerationOptions
import app.sirrak.core.runtime.GenerationParams
import app.sirrak.core.runtime.ImageInput
import app.sirrak.core.runtime.InferenceEngine
import app.sirrak.core.runtime.InstalledModel
import app.sirrak.core.runtime.ModelFacts
import app.sirrak.core.runtime.ModelHost
import app.sirrak.core.runtime.NativeCallGuard
import app.sirrak.core.runtime.Role
import app.sirrak.core.runtime.SamplingMode
import app.sirrak.core.runtime.TemplateChoice
import app.sirrak.engine.llamacpp.hourglass.HourglassChat
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * On-device inference through llama.cpp. One model at a time; a loaded model stays resident until it
 * is unloaded or replaced, because reloading a 1-2 GB file per message would be unusable.
 *
 * The conversation is rebuilt on every turn from the supplied history, and native code drops the
 * oldest turns if the prompt would overflow the context window. M5 adds: GGUF facts read once at
 * load, per-request generation parameters/template/stop sequences, and a prompt preview used by
 * Settings > Model.
 *
 * Constructor parameters are the fallback defaults for callers that do not pass [GenerationOptions];
 * the model-control service supplies the effective values on the real chat path.
 */
class LlamaCppEngine(
    engineDisplayName: String,
    private val defaultSystemPrompt: String,
    private val defaultContextTokens: Int = 2048,
    private val defaultMaxTokens: Int = 512,
    private val defaultTemperature: Float = 0.7f,
    private val defaultTopP: Float = 0.95f,
    private val defaultTopK: Int = 40,
    /**
     * 2.7.1 (docs/89 step 3, finding 6): the host's crash guard. The engine itself wraps every native
     * load and the native answer call, so no load entrance can bypass it; the default keeps tests and
     * hosts without a guard exactly as before.
     */
    private val nativeGuard: NativeCallGuard = NativeCallGuard.None,
) : ModelHost {

    override val id: String = ID
    override val displayName: String = engineDisplayName

    private val _status = MutableStateFlow<EngineStatus>(EngineStatus.Unloaded)
    override val status: StateFlow<EngineStatus> = _status.asStateFlow()

    @Volatile
    private var facts: ModelFacts? = null
    override val modelFacts: ModelFacts? get() = facts

    /** AC-2: the window requested at the last successful load; null while unloaded/failed. */
    @Volatile
    private var loadedContext: Int? = null
    override val loadedContextTokens: Int? get() = loadedContext

    private val loadMutex = Mutex()

    /**
     * Serialises the native calls that share the model handle: generation, load/unload and prompt
     * rendering. llama.cpp is not thread-safe around one context, and [stop] only asks the native
     * generation loop to return: without this lock a new generation, or a model switch right after a
     * stop, can compute on or free the model while the previous loop is still inside ggml. The W7
     * reliability loop caught that as a native SIGSEGV in ggml_compute_forward_mul_mat.
     */
    private val nativeMutex = Mutex()

    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var handle: Long = 0L

    /**
     * arabic-char-chat-28m (`hourglass-char`): llama.cpp has no such architecture, so these files run
     * on the pure-Kotlin decoder in the hourglass package instead of a native handle.
     */
    @Volatile
    private var hourglass: HourglassChat? = null

    @Volatile
    private var hourglassStop = false

    /** M9: true only when the loaded projector actually reports vision support. */
    @Volatile
    private var visionReady: Boolean = false

    /** M9: libmtmd's media marker, fetched from native code after a vision-capable load. */
    @Volatile
    private var visionMarker: String = ""

    /** True when this engine can answer questions about images right now. */
    override val visionEnabled: Boolean get() = visionReady

    /**
     * What the composer may attach: documents stay off because grounding is the RAG pipeline's job
     * (M8); images turn on only when a projector with real vision support is loaded (M9).
     */
    override val capabilities: EngineCapabilities
        get() = EngineCapabilities(
            text = true,
            images = visionReady,
            documents = false,
            audioTranscripts = false,
        )

    /**
     * Loads [model] and its optional vision projector, replacing any resident model. [contextTokens]
     * is the per-model context window chosen on the model page; the default keeps the app default.
     */
    override suspend fun load(model: InstalledModel, contextTokens: Int) {
        loadMutex.withLock {
            // 2.7.1: loading another model is a model change, which clears that model's hold.
            nativeGuard.onLoadStarted(model.id)
            val previous = handle
            handle = 0L
            hourglass = null
            facts = null
            loadedContext = null
            visionReady = false
            visionMarker = ""
            if (previous != 0L) {
                withContext(Dispatchers.Default) {
                    // Drain a generation that may still be inside ggml after a stop before freeing its
                    // model. If it does not drain, leave the handle allocated rather than free memory a
                    // native thread may still be reading.
                    val drained = withTimeoutOrNull(NATIVE_DRAIN_MS) { nativeMutex.withLock { } } != null
                    if (drained) {
                        runCatching { LlamaNative.nativeUnloadModel(previous) }
                    } else {
                        Log.w(TAG, "previous model still generating; not unloading it")
                    }
                }
            }
            _status.value = EngineStatus.Loading(model.displayName)
            if (HourglassChat.isHourglass(File(model.path))) {
                loadHourglass(model)
                if (_status.value is EngineStatus.Ready) {
                    nativeGuard.onLoadSucceeded(model.id)
                } else {
                    failOrHold(model, EngineReasons.LOAD_FAILED)
                }
                return@withLock
            }
            val loaded = withContext(Dispatchers.Default) {
                // 2.7.1: the marker is durably written on this background thread immediately before the
                // native call and removed immediately after the call returns, even when the load fails or
                // the coroutine is cancelled while the native call is running. A process that dies inside
                // the call leaves it behind; nothing about a coroutine's lifetime can clear it early.
                nativeGuard.beforeLoad(model)
                try {
                    runCatching {
                        LlamaNative.nativeLoadModel(model.path, contextTokens, model.visionProjectorPath)
                    }.onFailure { Log.e(TAG, "model load failed", it) }.getOrDefault(0L)
                } finally {
                    nativeGuard.afterLoad(model)
                }
            }
            when {
                loaded == PROJECTOR_FAILED ->
                    failOrHold(model, EngineReasons.VISION_PROJECTOR_FAILED)
                loaded == PROJECTOR_NO_VISION ->
                    failOrHold(model, EngineReasons.VISION_PROJECTOR_NO_VISION)
                loaded > 0L -> {
                    handle = loaded
                    loadedContext = contextTokens
                    facts = withContext(Dispatchers.Default) {
                        nativeMutex.withLock { readFacts(loaded) }
                    }
                    visionReady = withContext(Dispatchers.Default) {
                        runCatching {
                            if (!LlamaNative.nativeVisionSupported(loaded)) return@runCatching false
                            visionMarker = LlamaNative.nativeVisionMarker()
                            true
                        }.onFailure { Log.w(TAG, "could not query vision support", it) }
                            .getOrDefault(false)
                    }
                    // A successful load is the other moment, beside a model change, that ends a hold.
                    nativeGuard.onLoadSucceeded(model.id)
                    _status.value = EngineStatus.Ready(model.displayName)
                }
                else -> failOrHold(model, EngineReasons.LOAD_FAILED)
            }
        }
    }

    /**
     * 2.7.1 (UI-2): a load that did not succeed keeps the hold when the guard still holds this model,
     * so the recovery notice states the one fact the user needs and offers a choice; the notice (not
     * a generic failure) clears only on a successful load or a model change. Other failures behave
     * exactly as before.
     */
    private fun failOrHold(model: InstalledModel, reason: String) {
        val held = nativeGuard.holdFor(model.id)
        _status.value = if (held != null) EngineStatus.OnHold(held) else EngineStatus.Failed(reason)
    }

    /**
     * 2.7.1: shows the persisted hold right after startup, before any load is attempted. The plugin
     * reads the same hold from the guard and skips the automatic load; an explicit choice (retry,
     * another model) goes through [load].
     */
    override fun applyHold(hold: EngineHold) {
        _status.value = EngineStatus.OnHold(hold)
    }

    /** Single-argument form: keeps the engine's configured default window. */
    suspend fun load(model: InstalledModel) = load(model, defaultContextTokens)

    override fun unload() {
        val previous = handle
        handle = 0L
        hourglass = null
        facts = null
        loadedContext = null
        visionReady = false
        visionMarker = ""
        _status.value = EngineStatus.Unloaded
        if (previous != 0L) {
            engineScope.launch(NonCancellable) {
                val drained = withTimeoutOrNull(NATIVE_DRAIN_MS) { nativeMutex.withLock { } } != null
                if (drained) {
                    runCatching { LlamaNative.nativeUnloadModel(previous) }
                } else {
                    Log.w(TAG, "model still generating; not unloading it")
                }
            }
        }
    }

    /** Frees the model and stops accepting work. The composition calls this on shutdown. */
    override fun close() {
        unload()
        engineScope.cancel()
    }

    override fun stop() {
        hourglassStop = true
        val active = handle
        if (active != 0L) LlamaNative.nativeRequestStop(active)
    }

    /** Built-in templates llama.cpp can apply; shown in Settings > Model. */
    override fun builtinTemplates(): List<String> =
        runCatching { LlamaNative.nativeBuiltinTemplates().toList() }.getOrDefault(emptyList())

    /**
     * Renders the prompt a request would produce, without generating. Used by the template preview.
     * Returns null when no model is loaded or the template cannot be applied.
     */
    override suspend fun previewPrompt(
        systemPrompt: String,
        prompt: String,
        history: List<ChatTurn>,
        choice: TemplateChoice,
    ): String? {
        hourglass?.let { return it.promptText(lastExchange(history), prompt) }
        return withContext(Dispatchers.Default) {
            // Rendering the template touches the same context as generation, so it only runs when
            // that context is free; the preview is optional and returning null is better than racing
            // llama.cpp. Rendering runs on a background thread so the caller is never blocked.
            if (!nativeMutex.tryLock()) return@withContext null
            try {
                val session = handle
                if (session == 0L) return@withContext null
                val rendered = runCatching {
                    LlamaNative.nativeFormatPrompt(session, systemPrompt, buildMessages(prompt, history), templateName(choice))
                }.getOrNull() ?: return@withContext null
                String(rendered, Charsets.UTF_8).takeIf { it.isNotEmpty() }
            } finally {
                nativeMutex.unlock()
            }
        }
    }

    override fun stream(prompt: String, history: List<ChatTurn>): Flow<EngineChunk> =
        stream(prompt, history, defaultOptions())

    override fun stream(
        prompt: String,
        history: List<ChatTurn>,
        options: GenerationOptions,
    ): Flow<EngineChunk> = generation(prompt, history, image = null, options = options)

    /**
     * M9: one image plus the question. Only the first image is sent today (multi-image is v1.1); the
     * media marker goes into the last user message and libmtmd replaces it with the encoded image.
     */
    override fun streamWithImages(
        prompt: String,
        history: List<ChatTurn>,
        images: List<ImageInput>,
        options: GenerationOptions,
    ): Flow<EngineChunk> {
        val image = images.firstOrNull() ?: return stream(prompt, history, options)
        return generation(prompt, history, image, options)
    }

    /** One generation pipeline for text and image turns; [image] is null for plain text. */
    private fun generation(
        prompt: String,
        history: List<ChatTurn>,
        image: ImageInput?,
        options: GenerationOptions,
    ): Flow<EngineChunk> = channelFlow {
        val hg = hourglass
        if (hg != null) {
            hourglassGeneration(hg, prompt, history)
            return@channelFlow
        }
        val session = handle
        if (session == 0L) {
            trySend(EngineChunk.Failed(EngineReasons.NO_MODEL))
            close()
            return@channelFlow
        }
        if (image != null && !visionReady) {
            trySend(EngineChunk.Failed(EngineReasons.VISION_UNAVAILABLE))
            close()
            return@channelFlow
        }
        val params = options.params
        val messages = if (image == null) buildMessages(prompt, history) else mediaMessages(prompt, history)
        val sink = object : TokenSink {
            override fun onToken(piece: String) {
                trySend(EngineChunk.Delta(piece))
            }
        }
        val systemPrompt = options.systemPrompt ?: defaultSystemPrompt
        val floats = parameterFloats(params)
        val ints = parameterInts(params)
        val stops = params.stop.joinToString(STOP_SEPARATOR)
        val template = templateName(options.template)
        launch(Dispatchers.Default) {
            try {
                val statsWire = DoubleArray(STATS_COUNT)
                val status = nativeMutex.withLock {
                    // The model can be replaced or unloaded while this coroutine waits for the lock (a
                    // retry switches models); a generation must never run on a freed handle.
                    val active = handle
                    if (active == 0L || active != session) {
                        null
                    } else {
                        // 2.7.1 (finding 6): the answer's marker wraps the native call itself and is
                        // cleared when that call returns, so a stopped answer is not a crash and a
                        // process killed inside the call is.
                        nativeGuard.beforeAnswer()
                        try {
                            if (image == null) {
                                LlamaNative.nativeGenerate(
                                    handle = active,
                                    systemPrompt = systemPrompt,
                                    messages = messages,
                                    maxTokens = params.maxTokens,
                                    floats = floats,
                                    ints = ints,
                                    stopJoined = stops,
                                    templateName = template,
                                    sink = sink,
                                    stats = statsWire,
                                )
                            } else {
                                LlamaNative.nativeGenerateVision(
                                    handle = active,
                                    systemPrompt = systemPrompt,
                                    messages = messages,
                                    image = image.bytes,
                                    maxTokens = params.maxTokens,
                                    floats = floats,
                                    ints = ints,
                                    stopJoined = stops,
                                    templateName = template,
                                    sink = sink,
                                    stats = statsWire,
                                )
                            }
                        } finally {
                            nativeGuard.afterAnswer()
                        }
                    }
                }
                if (status == null) {
                    trySend(EngineChunk.Failed(EngineReasons.NO_MODEL))
                    return@launch
                }
                // P0-3: exactly one terminal chunk, and never Completed after a native failure.
                trySend(chunkForStatus(status, statsWire))
            } catch (t: Throwable) {
                Log.e(TAG, "generation failed", t)
                trySend(EngineChunk.Failed(EngineReasons.GENERATION_FAILED))
            } finally {
                close()
            }
        }
        awaitClose { stop() }
    }

    private suspend fun loadHourglass(model: InstalledModel) {
        val loaded = withContext(Dispatchers.Default) {
            runCatching { HourglassChat.load(File(model.path)) }
                .onFailure { Log.e(TAG, "hourglass load failed", it) }.getOrNull()
        }
        if (loaded == null) {
            _status.value = EngineStatus.Failed(EngineReasons.LOAD_FAILED)
            return
        }
        hourglass = loaded
        facts = ModelFacts(
            architecture = "hourglass-char",
            nCtxTrain = loaded.model.contextLength,
            nParams = HOURGLASS_PARAMS,
            nVocab = loaded.model.vocabSize,
            eosTokenId = loaded.model.eos,
        )
        Log.i(TAG, "hourglass loaded: guard=" + (loaded.guard != null) + " defaults=" + loaded.defaults)
        _status.value = EngineStatus.Ready(model.displayName)
    }

    /** Last finished user/assistant pair; the model was trained with at most one turn of context. */
    private fun lastExchange(history: List<ChatTurn>): Pair<String, String>? {
        for (i in history.size - 1 downTo 1) {
            if (history[i].role == Role.ASSISTANT && history[i - 1].role == Role.USER) {
                return history[i - 1].text to history[i].text
            }
        }
        return null
    }

    /**
     * Guard first, then the char model. Sampling comes from the GGUF (the evaluated decode), not from
     * the app's llama.cpp sliders, because values tuned for BPE models do not transfer to a char
     * model. `adb shell setprop debug.sirrak.hg_cfg 0` switches cfg off (about 2x faster).
     */
    private suspend fun ProducerScope<EngineChunk>.hourglassGeneration(
        hg: HourglassChat,
        prompt: String,
        history: List<ChatTurn>,
    ) {
        hourglassStop = false
        launch(Dispatchers.Default) {
            try {
                val hit = hg.guard?.check(prompt)
                if (hit != null) {
                    Log.i(TAG, "hourglass guard: " + hit.category)
                    trySend(EngineChunk.Delta(hit.reply))
                    trySend(EngineChunk.Completed(emptyList(), null))
                    return@launch
                }
                val cfg = systemProperty("debug.sirrak.hg_cfg")?.toFloatOrNull() ?: hg.defaults.cfg
                val text = hg.promptText(lastExchange(history), prompt)
                var started = false
                val r = hg.model.generate(text, hg.defaults.copy(cfg = cfg)) { piece ->
                    if (started || piece.isNotBlank()) {
                        started = true
                        trySend(EngineChunk.Delta(piece))
                    }
                    !hourglassStop
                }
                val msPerChar = if (r.genChars > 0) r.genMs / r.genChars else 0.0
                Log.i(
                    TAG,
                    "hourglass gen: cfg=" + cfg + " prompt=" + r.promptChars + " chars, prefill=" +
                        "%.0f".format(r.prefillMs) + " ms, gen=" + r.genChars + " chars in " +
                        "%.0f".format(r.genMs) + " ms = " + "%.1f".format(msPerChar) + " ms/char",
                )
                if (r.genChars == 0 && !hourglassStop) {
                    trySend(EngineChunk.Failed(EngineReasons.NO_OUTPUT))
                } else {
                    trySend(
                        EngineChunk.Completed(
                            emptyList(),
                            EngineStats(
                                promptTokens = r.promptChars,
                                turnsDropped = 0,
                                prefillMs = r.prefillMs,
                                ttftMs = r.prefillMs,
                                generatedTokens = r.genChars,
                                generationMs = r.genMs,
                                tokensPerSecond = if (r.genMs > 0) r.genChars * 1000.0 / r.genMs else 0.0,
                                stopped = hourglassStop,
                                stopSequenceMatched = false,
                                imageTokens = 0,
                            ),
                        ),
                    )
                }
            } catch (t: Throwable) {
                Log.e(TAG, "hourglass generation failed", t)
                trySend(EngineChunk.Failed(EngineReasons.GENERATION_FAILED))
            } finally {
                close()
            }
        }
        awaitClose { hourglassStop = true }
    }

    private fun systemProperty(key: String): String? = runCatching {
        Class.forName("android.os.SystemProperties").getMethod("get", String::class.java)
            .invoke(null, key) as String
    }.getOrNull()?.takeIf { it.isNotBlank() }

    /**
     * Maps the native return status to exactly one terminal chunk (P0-3). A prompt-build failure can
     * no longer become a Completed with no text: too-long prompts surface [EngineReasons.PROMPT_TOO_LONG]
     * and template/tokenizer failures [EngineReasons.PROMPT_FORMAT_FAILED]. A request that produced no
     * token for any reason other than the user's own stop is [EngineReasons.NO_OUTPUT].
     */
    private fun chunkForStatus(status: Int, wire: DoubleArray): EngineChunk {
        val stats = statsFrom(wire)
        if (status != STATUS_OK) {
            Log.w(TAG, "native generation failed: status=" + status)
            val reason = when (status) {
                STATUS_PROMPT_TOO_LONG -> EngineReasons.PROMPT_TOO_LONG
                STATUS_PROMPT_FORMAT_FAILED -> EngineReasons.PROMPT_FORMAT_FAILED
                STATUS_VISION_IMAGE_FAILED -> EngineReasons.VISION_IMAGE_FAILED
                STATUS_VISION_UNAVAILABLE -> EngineReasons.VISION_UNAVAILABLE
                else -> EngineReasons.GENERATION_FAILED
            }
            return EngineChunk.Failed(reason)
        }
        if (stats != null && stats.generatedTokens == 0 && !stats.stopped) {
            return EngineChunk.Failed(EngineReasons.NO_OUTPUT)
        }
        return EngineChunk.Completed(emptyList(), stats)
    }

    /** Decodes the positional native stats array; null when native did not fill it. */
    private fun statsFrom(wire: DoubleArray): EngineStats? {
        if (wire.size < STATS_COUNT) return null
        return EngineStats(
            promptTokens = wire[0].toInt(),
            turnsDropped = wire[1].toInt(),
            prefillMs = wire[2],
            ttftMs = wire[3],
            generatedTokens = wire[4].toInt(),
            generationMs = wire[5],
            tokensPerSecond = wire[6],
            stopped = wire[7] >= 0.5,
            stopSequenceMatched = wire[8] >= 0.5,
            imageTokens = wire[9].toInt(),
        )
    }

    private fun defaultOptions(): GenerationOptions = GenerationOptions(
        params = GenerationParams(
            maxTokens = defaultMaxTokens,
            temperature = defaultTemperature,
            topP = defaultTopP,
            topK = defaultTopK,
        ),
        systemPrompt = defaultSystemPrompt,
    )

    /**
     * The image marker must be inside the user content before the chat template is applied; libmtmd
     * then replaces it with the image chunk. The marker comes from native code, never a literal.
     */
    private fun mediaMessages(prompt: String, history: List<ChatTurn>): Array<String> {
        val messages = buildMessages(prompt, history)
        val marker = visionMarker.ifBlank { FALLBACK_MEDIA_MARKER }
        val last = messages.lastIndex
        messages[last] = marker + "\n" + messages[last]
        return messages
    }

    /** Positional float parameters, in the order LlamaNative.nativeGenerate documents. */
    private fun parameterFloats(params: GenerationParams): FloatArray = floatArrayOf(
        params.temperature,
        params.topP,
        params.repeatPenalty,
        params.presencePenalty,
        params.frequencyPenalty,
        params.minP,
        params.typicalP,
        params.mirostatTau,
        params.mirostatEta,
        params.xtcProbability,
        params.xtcThreshold,
        params.dryMultiplier,
        params.topNSigma,
    )

    /** Positional int parameters, in the order LlamaNative.nativeGenerate documents. */
    private fun parameterInts(params: GenerationParams): IntArray = intArrayOf(
        params.topK,
        params.repeatLastN,
        params.seed,
        when (params.samplingMode) {
            SamplingMode.DEFAULT -> 0
            SamplingMode.GREEDY -> 1
            SamplingMode.MIROSTAT_V2 -> 2
        },
    )

    /** Native expects flat role/content pairs: [user, text, assistant, text, ..., user, prompt]. */
    private fun buildMessages(prompt: String, history: List<ChatTurn>): Array<String> {
        val messages = ArrayList<String>((history.size + 1) * 2)
        history.forEach { turn ->
            messages += when (turn.role) {
                Role.USER -> "user"
                Role.ASSISTANT -> "assistant"
            }
            messages += turn.text
        }
        messages += "user"
        messages += prompt
        return messages.toTypedArray()
    }

    private fun readFacts(activeHandle: Long): ModelFacts? = runCatching {
        val info = String(LlamaNative.nativeModelInfo(activeHandle), Charsets.UTF_8)
        val template = String(LlamaNative.nativeChatTemplate(activeHandle), Charsets.UTF_8)
            .takeIf { it.isNotBlank() }
        ModelFacts.parse(info, chatTemplate = template)
    }.onFailure { Log.w(TAG, "could not read model facts", it) }.getOrNull()

    /** Null template name = use the model's own template; a built-in name forces that template. */
    private fun templateName(choice: TemplateChoice): String? =
        (choice as? TemplateChoice.Builtin)?.name?.takeIf { it.isNotBlank() }

    companion object {
        const val ID = "llamacpp"

        /** Unit separator: stop sequences cannot contain it, so the flat JNI string is unambiguous. */
        private const val STOP_SEPARATOR = "\u001F"

        /** How long a load/unload waits for an in-flight native generation before giving up on freeing. */
        private const val NATIVE_DRAIN_MS = 8_000L

        /** nativeLoadModel sentinel: the mmproj exists but could not be initialised. */
        private const val PROJECTOR_FAILED = -1L

        /** nativeLoadModel sentinel: the mmproj is valid but carries no vision capability. */
        private const val PROJECTOR_NO_VISION = -2L

        /** Status codes mirrored from NativeStatus in llama_jni.cpp (P0-3). */
        private const val STATUS_OK = 0
        private const val STATUS_PROMPT_TOO_LONG = 1
        private const val STATUS_PROMPT_FORMAT_FAILED = 2
        private const val STATUS_VISION_IMAGE_FAILED = 4
        private const val STATUS_VISION_UNAVAILABLE = 5

        /** Stats array layout mirrored from kStatsCount in llama_jni.cpp (P0-6). */
        private const val STATS_COUNT = 10

        /** Only used if nativeVisionMarker() ever fails; matches libmtmd's default marker. */
        private const val FALLBACK_MEDIA_MARKER = "<__media__>"
        private const val TAG = "SirrakEngine"

        /** arabic-char-chat-28m parameter count (model card). */
        private const val HOURGLASS_PARAMS = 28_200_000L
    }
}
