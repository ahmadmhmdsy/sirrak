package app.sirrak.feature.lab

import app.sirrak.core.lab.LabAudioAvailability
import app.sirrak.core.lab.LabAudioService
import app.sirrak.core.lab.LabOcrService
import app.sirrak.core.lab.LabTasks
import app.sirrak.core.runtime.AppNavigator
import app.sirrak.core.runtime.Destination
import app.sirrak.core.runtime.NavIcon
import app.sirrak.core.runtime.PageContribution
import app.sirrak.core.runtime.PageIds
import app.sirrak.core.runtime.Plugin
import app.sirrak.core.runtime.PluginScope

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
        LabAudioService::class.java,
    )

    override fun install(scope: PluginScope) {
        val navigator = scope.service(AppNavigator::class.java)
        val ocr = scope.service(LabOcrService::class.java)
        val audio = scope.service(LabAudioService::class.java)

        scope.destination(
            Destination(
                id = "lab",
                labelRes = R.string.nav_lab,
                icon = NavIcon.LAB,
                // After Library (10) and before Settings (20): the founder's fourth-tab order.
                order = 15,
                content = {
                    LabScreen(
                        tasks = LabImplementedTasks,
                        audioReady = audio.availability() == LabAudioAvailability.Ready,
                        onOpenTask = { taskId ->
                            when (taskId) {
                                LabTasks.OCR_ID -> navigator.push(PageIds.LAB_OCR)
                                LabTasks.AUDIO_TRANSCRIBE_ID -> navigator.push(PageIds.LAB_AUDIO)
                            }
                        },
                    )
                },
            ),
        )

        scope.page(
            PageContribution(PageIds.LAB_OCR, labelRes = R.string.lab_task_ocr_title) {
                LabOcrScreen(engine = ocr, onBack = { navigator.back() })
            },
        )

        scope.page(
            PageContribution(PageIds.LAB_AUDIO, labelRes = R.string.lab_task_audio_title) {
                LabAudioScreen(
                    service = audio,
                    onBack = { navigator.back() },
                    // Speech models live in Settings > Voice. The old push(PageIds.MODELS) named a page
                    // nobody contributes, so the shell closed the stack and dropped the reader on the
                    // Lab list (2.2.0 device defect C1); pushing the real settings page is the fix.
                    onOpenSpeechSettings = { navigator.push(PageIds.SETTINGS_VOICE) },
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
)