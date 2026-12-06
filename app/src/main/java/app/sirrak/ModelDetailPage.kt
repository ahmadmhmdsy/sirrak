package app.sirrak

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sirrak.core.design.PageScaffold
import app.sirrak.core.design.SettingsDivider
import app.sirrak.core.design.SettingsNote
import app.sirrak.core.design.SettingsRow
import app.sirrak.core.design.SettingsSection
import app.sirrak.core.design.SirrakFormat
import app.sirrak.core.design.bidiIsolated
import app.sirrak.core.runtime.EngineChunk
import app.sirrak.core.runtime.EngineStats
import app.sirrak.core.runtime.EngineStatus
import app.sirrak.core.runtime.GenerationOptions
import app.sirrak.core.runtime.GenerationParams
import app.sirrak.core.runtime.InstalledModel
import app.sirrak.core.runtime.ModelStore
import app.sirrak.core.runtime.SettingsService
import app.sirrak.engine.llamacpp.LlamaCppEngine
import app.sirrak.feature.chat.engineFailureCopy
import java.util.Locale
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/**
 * The model page: everything about one model, where it belongs instead of buried in Settings.
 * It owns the per-model controls (the M5 precedence layers), the context window, the load/unload
 * lifecycle and the delete decision. The chat chip's passport and the Library cards open it.
 */
@Composable
fun ModelDetailPage(
    modelId: String?,
    store: ModelStore,
    engine: LlamaCppEngine,
    timingStore: ModelTimingStore,
    modelControl: AppModelControlService,
    settings: SettingsService,
    onBack: () -> Unit,
) {
    val models by store.models.collectAsStateWithLifecycle()
    val selected by store.selected.collectAsStateWithLifecycle()
    val status by engine.status.collectAsStateWithLifecycle()
    val overridesByModel by modelControl.modelSettingsState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var pendingDelete by remember { mutableStateOf(false) }
    // Residual 2 follow-up: a file that survived the unlink keeps this page open with the approved
    // copy, instead of navigating away as if the model were gone.
    var deleteFailedName by remember { mutableStateOf<String?>(null) }
    // docs/58 W2: the measurement is an explicit user action with visible progress and an honest
    // failure; the numbers come from the engine's own stats, never from a heuristic.
    var measuring by remember { mutableStateOf(false) }
    var measureFailed by remember { mutableStateOf(false) }

    val model = models.firstOrNull { it.id == modelId } ?: models.firstOrNull { it.path == modelId }
    val isSelected = model != null && selected?.path == model.path
    val timingRecords by timingStore.timings.collectAsStateWithLifecycle()
    val timingFileName = model?.path?.substringAfterLast('/')
    val timingSummary = remember(timingRecords, timingFileName) {
        ModelTimingMath.summarize(
            timing = timingFileName?.let { timingRecords[it] },
            nowEpochMs = System.currentTimeMillis(),
            currentDeviceLabel = ModelTimingStore.deviceLabel(),
        )
    }
    val modelKey = remember(isSelected, model?.path, selected?.path) {
        if (isSelected) modelControl.currentKey() else null
    }
    // Reading the overrides map keeps the chosen window and the parameter rows in sync after an edit.
    val effectiveContext = remember(modelKey, overridesByModel, status) {
        modelControl.requestedContextTokens(modelKey)
    }
    val trainedContext = remember(modelKey, status) {
        modelControl.trainedContextTokens(modelKey)
    }
    val choices = remember(modelKey, status) { modelControl.contextChoices(modelKey) }
    val hasStoredContext = remember(modelKey, overridesByModel) {
        modelControl.storedContextTokens(modelKey) != null
    }

    // docs/58 W2: three runs of one fixed prompt with greedy decoding. The numbers are the engine's
    // own stats (ttft/generated tokens/tok-s); missing stats are a failure, never a filled-in guess.
    fun measure(target: InstalledModel) {
        if (measuring) return
        measureFailed = false
        measuring = true
        scope.launch {
            try {
                if (store.selected.value?.path != target.path) store.select(target)
                if (engine.status.value !is EngineStatus.Ready) {
                    engine.load(target, modelControl.requestedContextTokens(modelControl.keyFor(target)))
                }
                val runs = mutableListOf<TimingRun>()
                repeat(MEASUREMENT_RUNS) {
                    var stats: EngineStats? = null
                    engine.stream(MEASUREMENT_PROMPT, emptyList(), MEASUREMENT_OPTIONS).collect { chunk ->
                        when (chunk) {
                            is EngineChunk.Completed -> stats = chunk.stats
                            is EngineChunk.Failed -> error("engine:" + chunk.reason)
                            is EngineChunk.Delta -> Unit
                        }
                    }
                    val measured = stats ?: error("engine:no-stats")
                    if (measured.generatedTokens <= 0 || measured.tokensPerSecond <= 0.0 || measured.ttftMs <= 0.0) {
                        error("engine:incomplete-stats")
                    }
                    runs += TimingRun(
                        ttftMs = measured.ttftMs.toLong(),
                        tokensPerSecond = measured.tokensPerSecond,
                        generatedTokens = measured.generatedTokens,
                        measuredAtEpochMs = System.currentTimeMillis(),
                    )
                }
                timingStore.record(
                    StoredModelTiming(
                        fileName = target.path.substringAfterLast('/'),
                        deviceLabel = ModelTimingStore.deviceLabel(),
                        engineLabel = engine.displayName,
                        contextTokens = engine.loadedContextTokens ?: 0,
                        runs = runs,
                    ),
                )
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                measureFailed = true
            } finally {
                measuring = false
            }
        }
    }

    PageScaffold(
        title = model?.displayName ?: stringResource(R.string.model_page_title),
        onBack = onBack,
        backContentDescription = stringResource(R.string.action_back),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 28.dp),
        ) {
            Column(Modifier.padding(horizontal = 20.dp)) {
                if (model == null) {
                    SettingsNote(stringResource(R.string.model_page_missing))
                } else {
                    SettingsSection(title = stringResource(R.string.library_engine_title)) {
                        SettingsRow(
                            label = stringResource(R.string.model_status),
                            value = engineStatusLabel(status),
                        )
                        SettingsDivider()
                        SettingsRow(
                            label = stringResource(R.string.model_disk),
                            value = model.sizeLabel,
                        )
                        model.quantization?.let { quantization ->
                            SettingsDivider()
                            SettingsRow(label = stringResource(R.string.model_quant), value = quantization)
                        }
                        if (!isSelected) {
                            SettingsDivider()
                            SettingsRow(
                                label = stringResource(R.string.model_page_select),
                                onClick = { store.select(model) },
                            )
                        } else {
                            SettingsDivider()
                            val ready = status is EngineStatus.Ready
                            SettingsRow(
                                label = stringResource(
                                    if (ready) R.string.library_engine_unload else R.string.library_engine_load,
                                ),
                                onClick = {
                                    if (ready) {
                                        engine.unload()
                                    } else {
                                        scope.launch {
                                            engine.load(model, modelControl.requestedContextTokens(modelKey))
                                        }
                                    }
                                },
                            )
                        }
                        val failed = status as? EngineStatus.Failed
                        if (failed != null) {
                            // B5-4: the model page explains the failure with the same table as the
                            // chat surface and the chip, including the one honest next step.
                            val copy = engineFailureCopy(failed.reason)
                            SettingsNote(stringResource(copy.sentence))
                            copy.remedy?.let { remedy -> SettingsNote(stringResource(remedy)) }
                        }
                    }
                    Spacer(Modifier.height(20.dp))

                    SettingsSection(title = stringResource(R.string.model_timing_title)) {
                        when {
                            measuring -> SettingsNote(stringResource(R.string.model_timing_measuring))
                            timingSummary.state == TimingState.NONE -> SettingsNote(stringResource(R.string.model_timing_none))
                            else -> {
                                val ttft = bidiIsolated(ModelTimingFormat.ttft(timingSummary.ttftMs) ?: "—")
                                val line = timingSummary.tokensPerSecondRange?.let { range ->
                                    stringResource(
                                        R.string.model_timing_range,
                                        bidiIsolated(ModelTimingFormat.tokensPerSecond(range.start)),
                                        bidiIsolated(ModelTimingFormat.tokensPerSecond(range.endInclusive)),
                                        ttft,
                                    )
                                } ?: stringResource(
                                    R.string.model_timing_single,
                                    bidiIsolated(ModelTimingFormat.tokensPerSecond(timingSummary.tokensPerSecond ?: 0.0)),
                                    ttft,
                                )
                                SettingsNote(line)
                                val contextTokens = timingFileName?.let { timingRecords[it]?.contextTokens } ?: 0
                                SettingsNote(
                                    stringResource(
                                        R.string.model_timing_evidence,
                                        bidiIsolated(timingSummary.deviceLabel ?: "—"),
                                        bidiIsolated(ModelTimingFormat.date(timingSummary.measuredAtEpochMs) ?: "—"),
                                        SirrakFormat.count(timingSummary.runCount.toLong(), Locale.getDefault()),
                                        SirrakFormat.count(contextTokens.toLong(), Locale.getDefault()),
                                    ),
                                )
                                if (timingSummary.state == TimingState.STALE) {
                                    SettingsNote(stringResource(R.string.model_timing_stale))
                                }
                            }
                        }
                        if (measureFailed) SettingsNote(stringResource(R.string.model_timing_failed))
                        SettingsDivider()
                        SettingsRow(
                            label = stringResource(R.string.model_timing_measure),
                            onClick = { measure(model) },
                        )
                    }
                    Spacer(Modifier.height(20.dp))

                    if (isSelected) {
                        SettingsSection(title = stringResource(R.string.model_context_title)) {

                            SettingsNote(
                                text = trainedContext?.let { context ->
                                    pluralStringResource(R.plurals.model_context_note, context, context)
                                } ?: stringResource(R.string.model_context_note_unknown),
                            )
                            choices.forEachIndexed { index, candidate ->
                                if (index > 0) SettingsDivider()
                                SettingsRow(
                                    label = candidate.toString(),
                                    value = if (candidate == effectiveContext) {
                                        stringResource(R.string.model_context_active)
                                    } else {
                                        null
                                    },
                                    onClick = {
                                        modelControl.setContextTokens(candidate)
                                        if (status is EngineStatus.Ready) {
                                            scope.launch {
                                                engine.load(model, modelControl.requestedContextTokens(modelKey))
                                            }
                                        }
                                    },
                                )
                            }
                            if (hasStoredContext) {
                                SettingsDivider()
                                SettingsRow(
                                    label = stringResource(R.string.model_context_reset),
                                    onClick = {
                                        modelControl.setContextTokens(null)
                                        if (status is EngineStatus.Ready) {
                                            scope.launch {
                                                engine.load(model, modelControl.requestedContextTokens(modelKey))
                                            }
                                        }
                                    },
                                )
                            }
                        }
                        Spacer(Modifier.height(20.dp))

                        // The whole existing per-model control surface (params, template, prompts) lives
                        // here now; it reads and writes the selected model through the same service.
                        ModelControlSections(
                            modelControl = modelControl,
                            engine = engine,
                            settings = settings,
                        )
                    } else {
                        SettingsSection(title = stringResource(R.string.model_page_settings_title)) {
                            SettingsNote(stringResource(R.string.model_page_settings_locked))
                        }
                    }
                    Spacer(Modifier.height(20.dp))

                    SettingsSection(title = stringResource(R.string.model_page_danger_title)) {
                        SettingsRow(
                            label = stringResource(R.string.library_delete_confirm),
                            onClick = { pendingDelete = true },
                        )
                    }
                }
            }
        }
    }

    if (pendingDelete && model != null) {
        val current = model
        AlertDialog(
            onDismissRequest = { pendingDelete = false },
            title = { Text(stringResource(R.string.library_delete_title, current.displayName)) },
            text = { Text(stringResource(R.string.library_delete_body)) },
            confirmButton = {
                TextButton(onClick = {
                    val result = store.delete(current)
                    pendingDelete = false
                    val failedName = deleteFailureModelName(result, current.displayName)
                    if (failedName == null) onBack() else deleteFailedName = failedName
                }) { Text(stringResource(R.string.library_delete_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = false }) {
                    Text(stringResource(R.string.library_delete_cancel))
                }
            },
        )
    }

    deleteFailedName?.let { name ->
        DeleteFailureDialog(modelName = name, onDismiss = { deleteFailedName = null })
    }
}

private const val MEASUREMENT_RUNS = 3
private const val MEASUREMENT_PROMPT = "اكتب جملة عربية واحدة قصيرة عن البحر دون شرح."
private val MEASUREMENT_OPTIONS = GenerationOptions(
    params = GenerationParams(temperature = 0f, topP = 1f, topK = 1, maxTokens = 24, seed = 42),
)
