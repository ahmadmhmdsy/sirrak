package app.sirrak

import android.app.Application
import app.sirrak.core.runtime.Plugin
import app.sirrak.core.runtime.PluginScope
import app.sirrak.core.speech.ReadAloudController
import app.sirrak.core.speech.SpeechSynthesizer

/**
 * M13 read-aloud composition: the host binds the Android text-to-speech adapter and provides the
 * controller. Voice contributes the per-answer action and the Settings card; no feature module
 * names `android.speech.tts`.
 *
 * The controller is started with the graph so the Settings card and the first answer already know
 * whether an Arabic system voice exists (TTS-B: never a spinner or a dead button on first contact).
 * Disposal stops audio and releases the engine.
 */
class ReadAloudPlugin(private val application: Application) : Plugin {

    override val id: String = "read_aloud"

    override fun install(scope: PluginScope) {
        val synthesizer = AndroidSpeechSynthesizer(application)
        val controller = ReadAloudController(synthesizer)
        scope.provide(SpeechSynthesizer::class.java, synthesizer)
        scope.provide(ReadAloudController::class.java, controller)
        controller.start()
        scope.effect { controller.shutdown() }
    }
}
