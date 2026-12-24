package app.sirrak

import android.content.Context
import android.view.Choreographer
import app.sirrak.core.runtime.AppConfig
import app.sirrak.core.runtime.AppNavigator
import app.sirrak.core.runtime.EngineStatus
import app.sirrak.core.runtime.GenerationSettingsProvider
import app.sirrak.core.runtime.InferenceEngine
import app.sirrak.core.runtime.ModelHost
import app.sirrak.core.runtime.ModelIdentity
import app.sirrak.core.runtime.ModelSettingsStore
import app.sirrak.core.runtime.ModelStore
import app.sirrak.core.runtime.PageContribution
import app.sirrak.core.runtime.PageIds
import app.sirrak.core.runtime.Plugin
import app.sirrak.core.runtime.PluginScope
import app.sirrak.core.runtime.PresetRepository
import app.sirrak.core.runtime.SettingsService
import app.sirrak.core.runtime.Slots
import app.sirrak.diagnostics.AndroidExitFacts
import app.sirrak.engine.llamacpp.LlamaCppEngine
import app.sirrak.engine.llamacpp.isolated.RemoteInferenceEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Real engine plugin: provides llama.cpp behind [InferenceEngine], follows the selected model, and
 * contributes the model chip and the engine/model management group in settings.
 *
 * Selecting a model loads it; deleting or deselecting unloads it. Loading is asynchronous, so the
 * chat surface can render "loading" instead of blocking the first message.
 */
class LlamaCppPlugin(
    private val context: Context,
    private val config: AppConfig,
    /** 2.7.1: diagnostics' engine_exit sink; receives a reason code only, never content. */
    private val onEngineExit: (String) -> Unit = {},
    /** 2.9 (docs/90 §8): run the model in the isolated engine process instead of this process. */
    private val isolated: Boolean = false,
) : Plugin {
    override val id: String = "engine"

    override val requires: List<Class<*>> = listOf(
        ModelStore::class.java,
        AppNavigator::class.java,
        ModelSettingsStore::class.java,
        ModelIdentity::class.java,
        ModelTimingStore::class.java,
        PresetRepository::class.java,
        SettingsService::class.java,
    )

    override fun install(scope: PluginScope) {
        val store = scope.service(ModelStore::class.java)
        val navigator = scope.service(AppNavigator::class.java)
        val settingsService = scope.service(SettingsService::class.java)
        val timingStore = scope.service(ModelTimingStore::class.java)
        val fallbackSystemPrompt = context.getString(R.string.engine_system_prompt)
        // 2.7.1 (docs/89 step 3): the guard is created and evaluated before the engine can load
        // anything. The engine calls it immediately around every native load and answer, so the
        // selection path, the chip, the retry host and a trained-window reload are all guarded by
        // the same marker and the same exit-reason rules.
        // 2.9: the in-process crash guard (2.7.1 hold markers) applies only to the in-process engine.
        // The isolated engine owns its model in the :engine process; process loss there is reported
        // through the engine status and the UI-7 notice instead.
        val crashGuard = if (isolated) {
            null
        } else {
            EngineCrashGuard(
                filesDir = context.filesDir,
                appVersion = BuildConfig.VERSION_NAME,
                exitFacts = { AndroidExitFacts.read(context) },
                onEngineExit = onEngineExit,
                bootedAt = { AndroidExitFacts.bootTimeMs() },
                bootCount = { AndroidExitFacts.bootCount(context) },
            )
        }
        val persistedHold = crashGuard?.evaluate()
        val displayName = context.getString(R.string.engine_llamacpp_name)
        val engine: ModelHost = if (isolated) {
            RemoteInferenceEngine(context, displayName = displayName)
        } else {
            LlamaCppEngine(
                engineDisplayName = displayName,
                defaultSystemPrompt = config.engine.systemPrompt.ifBlank { fallbackSystemPrompt },
                defaultContextTokens = config.engine.contextTokens,
                defaultMaxTokens = config.engine.maxTokens,
                defaultTemperature = config.engine.temperature,
                defaultTopP = config.engine.topP,
                defaultTopK = config.engine.topK,
                nativeGuard = crashGuard!!,
            )
        }
        scope.provide(InferenceEngine::class.java, engine)
        // 2.9 (docs/90): the model-control seam, provided by whichever engine the composition chose.
        scope.provide(ModelHost::class.java, engine)
        // UI-2: a hold for the selected model is shown and the model is not loaded again until the
        // user chooses it; a hold for another model is a model change and is cleared.
        crashGuard?.let { guard ->
            if (persistedHold != null && store.selected.value?.id == persistedHold.modelKey) {
                engine.applyHold(persistedHold)
            } else {
                guard.onModelChanged(store.selected.value?.id)
            }
        }

        // Model control is host state, not chat state: the Settings > Model UI and the send path both
        // read the same resolved answer for params, template and system prompt.
        val modelControl = AppModelControlService(
            config = config,
            engine = engine,
            modelStore = store,
            settingsStore = scope.service(ModelSettingsStore::class.java),
            identity = scope.service(ModelIdentity::class.java),
            presets = scope.service(PresetRepository::class.java),
            settings = settingsService,
            fallbackPrompt = fallbackSystemPrompt,
        )
        scope.provide(GenerationSettingsProvider::class.java, modelControl)
        scope.provide(AppModelControlService::class.java, modelControl)

        // One collector owns the model lifecycle: the settings UI only mutates the selection.
        val scopeForModels = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val loadJob = scopeForModels.launch {
            // C1-O1: the first frame belongs to the interface. Warming the model before the cold-start
            // UI has drawn spends the first visible moments on allocation instead of feedback, so wait
            // for one frame (with a bounded fallback for hosts that never draw) before collecting.
            awaitFirstFrame()
            store.selected.collect { model ->
                if (model == null) {
                    crashGuard?.onModelChanged(null)
                    engine.unload()
                } else {
                    val held = crashGuard?.holdFor(model.id)
                    if (held != null) {
                        // 2.7.1 (AC-4): a held model is never loaded again by this collector. The
                        // notice's "Try it again", the chip and a retry host all call engine.load,
                        // which is the user's explicit choice; a successful load clears the hold.
                        engine.applyHold(held)
                    } else {
                        val key = modelControl.keyFor(model)
                        val requested = modelControl.requestedContextTokens(key)
                        engine.load(model, requested)
                        // Before the load the trained window is unknown; if the user asked for more than
                        // the file supports, reload once at the trained window instead of letting the
                        // native layer silently decide.
                        val trained = engine.modelFacts?.nCtxTrain?.takeIf { it > 0 }
                        if (engine.status.value is EngineStatus.Ready && trained != null && requested > trained) {
                            engine.load(model, trained)
                        }
                    }
                }
            }
        }
        scope.effect {
            loadJob.cancel()
            engine.close()
            scopeForModels.cancel()
        }


        scope.slotList(Slots.ChatTopBarTrailing, order = 0) {
            EngineModelChip(
                engine = engine,
                store = store,
                navigator = navigator,
                onLoad = { model ->
                    scopeForModels.launch {
                        engine.load(model, modelControl.requestedContextTokens(modelControl.keyFor(model)))
                    }
                },
                onUnload = { engine.unload() },
                // AC-2/C4: the reserve is whatever chat's generation settings resolve, not a
                // second hardcoded number on the passport.
                answerReserveTokens = { modelControl.options().params.maxTokens },
            )
        }
        // The model page replaces the old Settings > Model detour: one model, one page, its own
        // parameters and its own context window.
        scope.page(
            PageContribution(
                id = PageIds.MODEL_DETAIL,
                labelRes = R.string.model_page_title,
                content = { argument ->
                    ModelDetailPage(
                        modelId = argument,
                        store = store,
                        engine = engine,
                        timingStore = timingStore,
                        modelControl = modelControl,
                        settings = settingsService,
                        onBack = { navigator.back() },
                    )
                },
            ),
        )
        // P4: the engine and per-model settings are no longer a Settings group — the engine lives on
        // the Library's model card and every per-model setting lives on its model page.
    }

    /**
     * C1-O1: suspends until the next frame is drawn, bounded by a fallback for hosts that never draw
     * (unit hosts, scripted harnesses). The model warms after this, never before the first frame.
     */
    private suspend fun awaitFirstFrame() {
        withTimeoutOrNull(FIRST_FRAME_FALLBACK_MS) {
            suspendCancellableCoroutine { continuation ->
                Choreographer.getInstance().postFrameCallback {
                    if (continuation.isActive) continuation.resume(Unit)
                }
            }
        }
    }

    private companion object {
        const val FIRST_FRAME_FALLBACK_MS = 1_200L
    }
}
