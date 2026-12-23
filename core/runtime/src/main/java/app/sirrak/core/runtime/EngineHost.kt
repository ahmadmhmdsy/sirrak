package app.sirrak.core.runtime

/**
 * 2.9 (docs/89 step 4a, docs/90): the engine seam the app composes and controls. It extends
 * [InferenceEngine] with the lifecycle and model-control calls that used to be reached through a
 * cast to a concrete engine, so the app can choose the in-process `LlamaCppEngine` or the
 * process-isolated `RemoteInferenceEngine` at startup and every caller sees the same contract.
 *
 * Features keep depending on [InferenceEngine] only; [ModelHost] lives at the same seam and is
 * provided by the engine plugin that composes the chosen engine. Both real engines implement it.
 */
interface ModelHost : InferenceEngine {

    /**
     * Loads [model] in this host, replacing any resident model, with the requested context window
     * ([contextTokens]). Completion is reported through [InferenceEngine.status]: `Ready` with
     * the model's display name on success, `Failed(reason)` on failure. A load never throws for a
     * model the engine cannot open; it reports the failure as state.
     */
    suspend fun load(model: InstalledModel, contextTokens: Int)

    /** Frees the resident model; status returns to [EngineStatus.Unloaded]. */
    fun unload()

    /** Releases everything the host owns. Called by the composition on shutdown. */
    fun close() {}

    /**
     * 2.7.1 crash hold: shows a persisted hold right after startup, before any load is attempted.
     * Only the in-process engine can hold a model; other hosts keep the no-op.
     */
    fun applyHold(hold: EngineHold) {}

    /** True when this host can answer questions about images right now. */
    val visionEnabled: Boolean get() = capabilities.images

    /** Built-in chat-template names the engine can apply; empty when the engine has none. */
    fun builtinTemplates(): List<String> = emptyList()

    /**
     * Renders the prompt a request would produce, without generating. Returns null when no model
     * is loaded or the template cannot be applied. Suspends so an isolated host can answer over
     * the wire without blocking the caller's thread.
     */
    suspend fun previewPrompt(
        systemPrompt: String,
        prompt: String,
        history: List<ChatTurn> = emptyList(),
        choice: TemplateChoice = TemplateChoice.ModelDefault,
    ): String? = null
}
