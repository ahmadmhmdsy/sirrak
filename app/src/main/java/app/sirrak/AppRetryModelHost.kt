package app.sirrak

import app.sirrak.core.models.AndroidDeviceProbe
import app.sirrak.core.models.FitStatus
import app.sirrak.core.models.ModelCatalogueProvider
import app.sirrak.core.models.ModelFitEngine
import app.sirrak.core.runtime.AppContext
import app.sirrak.core.runtime.EngineStatus
import app.sirrak.core.runtime.InferenceEngine
import app.sirrak.core.runtime.InstalledModel
import app.sirrak.core.runtime.ModelStore
import app.sirrak.engine.llamacpp.LlamaCppEngine
import app.sirrak.feature.chat.RetryCandidate
import app.sirrak.feature.chat.RetryFit
import app.sirrak.feature.chat.RetryModelHost

/**
 * docs/58 W3: the app half of a non-destructive retry. It lists installed models with the same fit
 * verdict the Library cards show, and it moves the loaded engine on request. The loaded model is
 * tracked here because the store selection deliberately does not change during an attempt: the old
 * answer and the old selection must survive a failed retry unchanged.
 */
class AppRetryModelHost(private val context: AppContext) : RetryModelHost {

    /** The model this host loaded for a retry; null means "whatever the store selected". */
    private var override: String? = null

    private fun store() = context.service(ModelStore::class.java)

    private fun engine() = context.service(InferenceEngine::class.java) as LlamaCppEngine

    private fun modelControl() = context.service(AppModelControlService::class.java)

    override fun candidates(): List<RetryCandidate> {
        val installed = store().models.value
        if (installed.isEmpty()) return emptyList()
        val entries = context.service(ModelCatalogueProvider::class.java).catalogue().models
        val capacity = context.service(AndroidDeviceProbe::class.java).capacity()
        val fitEngine = context.service(ModelFitEngine::class.java)
        return installed.map { model ->
            val entry = entries.firstOrNull { InstalledMatch.entryMatchesModel(it, model) }
            // An imported GGUF no catalogue row describes is UNKNOWN, never silently offered.
            val fit = if (entry == null) {
                RetryFit.UNKNOWN
            } else {
                when (catalogueVerdict(entry, fitEngine, capacity).status) {
                    FitStatus.RUNS -> RetryFit.FITS
                    FitStatus.TIGHT -> RetryFit.TIGHT
                    FitStatus.WONT_RUN -> RetryFit.REFUSED
                    FitStatus.UNKNOWN -> RetryFit.UNKNOWN
                }
            }
            RetryCandidate(model.id, model.displayName, fit)
        }
    }

    override fun currentModelId(): String? = override ?: store().selected.value?.id

    override suspend fun switchTo(modelId: String): Boolean {
        val model = store().models.value.firstOrNull { it.id == modelId } ?: return false
        override = null
        val loaded = load(model)
        if (loaded) override = modelId
        return loaded
    }

    override suspend fun switchBack(modelId: String): Boolean {
        val model = store().models.value.firstOrNull { it.id == modelId } ?: return false
        val loaded = load(model)
        // Even a failed load leaves this host pointing at the requested model, so a later retry
        // does not believe the other model is still resident.
        override = modelId
        return loaded
    }

    /**
     * 2.7.1 (UI-2/UI-3): the user's explicit retry of the selected model while it is on hold. This
     * calls the same guarded [load] as every other entrance; a successful load clears the hold.
     */
    override suspend fun loadSelected(): Boolean {
        val model = store().selected.value ?: return false
        override = null
        return load(model)
    }

    /** Loads one installed model with the same context request the engine plugin uses. */
    private suspend fun load(model: InstalledModel): Boolean {
        val control = modelControl()
        val requested = control.requestedContextTokens(control.keyFor(model))
        val engine = engine()
        engine.load(model, requested)
        if (engine.status.value !is EngineStatus.Ready) return false
        // The same trained-window correction as the engine plugin: a request above the model
        // window is reloaded at the trained window instead of letting the native layer decide.
        val trained = engine.modelFacts?.nCtxTrain?.takeIf { it > 0 }
        if (trained != null && requested > trained) engine.load(model, trained)
        return engine.status.value is EngineStatus.Ready
    }
}
