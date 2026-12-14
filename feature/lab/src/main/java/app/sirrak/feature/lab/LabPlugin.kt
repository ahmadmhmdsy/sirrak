package app.sirrak.feature.lab

import app.sirrak.core.lab.LabAudioAvailability
import app.sirrak.core.lab.LabAudioService
import app.sirrak.core.lab.LabDraftStore
import app.sirrak.core.lab.LabOcrPackages
import app.sirrak.core.lab.LabOcrService
import app.sirrak.core.lab.LabTasks
import app.sirrak.core.lab.LabTextTask
import app.sirrak.core.runtime.AppNavigator
import app.sirrak.core.runtime.DestinationIds
import app.sirrak.core.runtime.Destination
import app.sirrak.core.runtime.EngineStatus
import app.sirrak.core.runtime.InferenceEngine
import app.sirrak.core.runtime.NavIcon
import app.sirrak.core.runtime.PageContribution
import app.sirrak.core.runtime.PageIds
import app.sirrak.core.runtime.Plugin
import app.sirrak.core.runtime.PluginScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * The Lab destination (docs/69 §3): a fourth tab between Library and Settings that only ever lists
 * tasks which are complete. In 2.2.0 the OCR task ships first; the audio-file task joins the same
 * registry and list in M4, so the page needs no redesign when it lands.
 */
class LabPlugin : Plugin {
    override val id: String = "lab"

    override val requires: List<Class<*>> = listOf(
        AppNavigator::class.java,
        // The engines are host bindings (:app installs :engine:ocr and the speech stack); this feature
        // sees only the two :core:lab seams.
        LabOcrService::class.java,
        // 2.3.0: the optional Arabic OCR Nano package (download, state, removal) is a host service too.
        LabOcrPackages::class.java,
        LabAudioService::class.java,
        // 2.5.0: the two text tasks run on the chat model the reader already imported, not on a
        // backend of their own; the host binds :engine:llamacpp behind this one seam.
        InferenceEngine::class.java,
        // 2.2.5 (J-P0-2): the draft file is the host's; the feature owns the record and the codec.
        LabDraftStore::class.java,
    )

    override fun install(scope: PluginScope) {
        val navigator = scope.service(AppNavigator::class.java)
        val ocr = scope.service(LabOcrService::class.java)
        val ocrPackages = scope.service(LabOcrPackages::class.java)
        val audio = scope.service(LabAudioService::class.java)
        val engine = scope.service(InferenceEngine::class.java)
        val drafts = scope.service(LabDraftStore::class.java)
        // The one run owner: app-scoped, so leaving a task page no longer cancels its job.
        val runs = LabRuns(
            ocr = ocr,
            audio = audio,
            textRunner = LabTextRunner(engine),
            store = drafts,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        )

        scope.destination(
            Destination(
                id = "lab",
                labelRes = R.string.nav_lab,
                icon = NavIcon.LAB,
                // After Library (10) and before Settings (20): the founder's fourth-tab order.
                order = 15,
                content = {
                    val liveDrafts by runs.drafts.collectAsStateWithLifecycle()
                    val engineStatus by engine.status.collectAsStateWithLifecycle()
                    LabScreen(
                        tasks = LabImplementedTasks,
                        audioReady = audio.availability() == LabAudioAvailability.Ready,
                        textReady = engineStatus is EngineStatus.Ready,
                        drafts = liveDrafts,
                        onDiscardDraft = runs::discard,
                        onStopDraft = runs::cancel,
                        onOpenTask = { taskId ->
                            when (taskId) {
                                LabTasks.OCR_ID -> navigator.push(PageIds.LAB_OCR)
                                LabTasks.AUDIO_TRANSCRIBE_ID -> navigator.push(PageIds.LAB_AUDIO)
                                LabTasks.TASHKEEL_ID -> navigator.push(PageIds.LAB_TASHKEEL)
                                LabTasks.TRANSLATE_EN_AR_ID -> navigator.push(PageIds.LAB_TRANSLATION)
                            }
                        },
                    )
                },
            ),
        )

        scope.page(
            PageContribution(PageIds.LAB_OCR, labelRes = R.string.lab_task_ocr_title) {
                LabOcrScreen(
                    engine = ocr,
                    packages = ocrPackages,
                    runs = runs,
                    onBack = { navigator.back() },
                )
            },
        )

        scope.page(
            PageContribution(PageIds.LAB_AUDIO, labelRes = R.string.lab_task_audio_title) {
                LabAudioScreen(
                    service = audio,
                    runs = runs,
                    onBack = { navigator.back() },
                    // Speech models live in Settings > Voice. The old push(PageIds.MODELS) named a page
                    // nobody contributes, so the shell closed the stack and dropped the reader on the
                    // Lab list (2.2.0 device defect C1); pushing the real settings page is the fix.
                    onOpenSpeechSettings = { navigator.push(PageIds.SETTINGS_VOICE) },
                )
            },
        )

        scope.page(
            PageContribution(PageIds.LAB_TASHKEEL, labelRes = R.string.lab_task_tashkeel_title) {
                val engineStatus by engine.status.collectAsStateWithLifecycle()
                LabTextScreen(
                    task = LabTextTask.TASHKEEL,
                    runs = runs,
                    engineStatus = engineStatus,
                    onBack = { navigator.back() },
                    onOpenLibrary = { navigator.select(DestinationIds.LIBRARY) },
                )
            },
        )

        scope.page(
            PageContribution(PageIds.LAB_TRANSLATION, labelRes = R.string.lab_task_translate_title) {
                val engineStatus by engine.status.collectAsStateWithLifecycle()
                LabTextScreen(
                    task = LabTextTask.TRANSLATE_EN_AR,
                    runs = runs,
                    engineStatus = engineStatus,
                    onBack = { navigator.back() },
                    onOpenLibrary = { navigator.select(DestinationIds.LIBRARY) },
                )
            },
        )
    }
}

/**
 * Task ids this build can actually open. The registry in :core:lab lists every planned task so ids
 * and copy keys are stable; this list is the honest gate on what the Lab page may show.
 */
internal val LabImplementedTasks: List<String> = listOf(
    LabTasks.OCR_ID,
    LabTasks.AUDIO_TRANSCRIBE_ID,
    LabTasks.TASHKEEL_ID,
    LabTasks.TRANSLATE_EN_AR_ID,
)