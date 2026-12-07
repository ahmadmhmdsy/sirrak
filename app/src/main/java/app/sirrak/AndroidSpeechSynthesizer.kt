package app.sirrak

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import app.sirrak.core.speech.ReadAloudUnavailable
import app.sirrak.core.speech.SpeechSynthesizer
import app.sirrak.core.speech.SystemVoice
import app.sirrak.core.speech.chooseOfflineArabicVoice
import app.sirrak.core.speech.hasArabicVoice
import java.util.Locale
import java.util.UUID

/**
 * M13 read-aloud, system-voice route. Sirrak ships no voice data: this adapter binds whatever
 * text-to-speech engine the user installed and reports Arabic availability. No Android type leaves
 * this file, so the state machine in `:core:speech` stays plain-JVM testable.
 *
 * A device with no engine, or an engine with no Arabic voice data, is a normal outcome: the
 * controller turns it into [ReadAloudUnavailable] and the UI hides the action (docs/58 TTS-B).
 */
class AndroidSpeechSynthesizer(private val context: Context) : SpeechSynthesizer {

    private val main = Handler(Looper.getMainLooper())
    private var engine: TextToSpeech? = null
    private var onDone: (() -> Unit)? = null
    private var onError: (() -> Unit)? = null
    private var binding = 0

    override fun start(
        onReady: (engineLabel: String) -> Unit,
        onUnavailable: (ReadAloudUnavailable) -> Unit,
    ) {
        val token = ++binding
        release()
        Log.i(TAG, "binding the system speech engine")
        val created = try {
            TextToSpeech(context.applicationContext) { status ->
                // The constructor can report before it returns; post so [engine] is always assigned
                // before the init result is handled.
                main.post { handleInit(token, status, onReady, onUnavailable) }
            }
        } catch (error: Throwable) {
            Log.w(TAG, "no text-to-speech engine is installed", error)
            null
        }
        if (created == null) {
            Log.w(TAG, "the system returned no text-to-speech engine")
            onUnavailable(ReadAloudUnavailable.NO_ENGINE)
            return
        }
        engine = created
        created.setOnUtteranceProgressListener(progress)
    }

    override fun speak(text: String, onDone: () -> Unit, onError: () -> Unit) {
        val tts = engine
        if (tts == null) {
            onError()
            return
        }
        this.onDone = onDone
        this.onError = onError
        val result = runCatching {
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "sirrak-" + UUID.randomUUID())
        }.getOrDefault(TextToSpeech.ERROR)
        if (result == TextToSpeech.ERROR) {
            this.onDone = null
            this.onError = null
            onError()
        }
    }

    override fun stop() {
        runCatching { engine?.stop() }
    }

    override fun shutdown() {
        binding++
        release()
    }

    private fun handleInit(
        token: Int,
        status: Int,
        onReady: (engineLabel: String) -> Unit,
        onUnavailable: (ReadAloudUnavailable) -> Unit,
    ) {
        if (token != binding) return
        val tts = engine
        Log.i(TAG, "engine init status=" + status)
        if (status != TextToSpeech.SUCCESS || tts == null) {
            onUnavailable(ReadAloudUnavailable.NO_ENGINE)
            return
        }
        val arabic = Locale.forLanguageTag("ar")
        val available = runCatching { tts.isLanguageAvailable(arabic) }
            .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
        Log.i(TAG, "Arabic availability=" + available + " default=" + runCatching { tts.defaultEngine }.getOrNull())
        if (available == TextToSpeech.LANG_MISSING_DATA || available == TextToSpeech.LANG_NOT_SUPPORTED) {
            onUnavailable(ReadAloudUnavailable.NO_ARABIC_VOICE)
            return
        }
        val selected = runCatching { tts.setLanguage(arabic) }
            .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
        if (selected == TextToSpeech.LANG_MISSING_DATA || selected == TextToSpeech.LANG_NOT_SUPPORTED) {
            onUnavailable(ReadAloudUnavailable.NO_ARABIC_VOICE)
            return
        }
        // docs/59 §4.4: the system engine may route to a network voice, so only an installed voice
        // that synthesizes offline is accepted. A network-only Arabic voice is reported and never
        // used, which keeps the no-cloud claim true.
        val installed = runCatching { tts.voices }.getOrNull().orEmpty().toList()
        val described = installed.map { SystemVoice(it.locale.toLanguageTag(), it.isNetworkConnectionRequired) }
        val chosen = chooseOfflineArabicVoice(described)
        Log.i(TAG, "voices=" + installed.size + " offlineArabic=" + chosen?.languageTag)
        if (chosen == null) {
            onUnavailable(
                if (hasArabicVoice(described)) {
                    ReadAloudUnavailable.NO_OFFLINE_ARABIC_VOICE
                } else {
                    ReadAloudUnavailable.NO_ARABIC_VOICE
                },
            )
            return
        }
        val chosenVoice = installed[described.indexOf(chosen)]
        if (!runCatching { tts.voice = chosenVoice }.isSuccess) {
            onUnavailable(ReadAloudUnavailable.NO_OFFLINE_ARABIC_VOICE)
            return
        }
        onReady(engineLabel(tts))
    }

    /** The installed engine's own label, so Settings can say which voice will speak. */
    private fun engineLabel(tts: TextToSpeech): String {
        val name = runCatching { tts.defaultEngine }.getOrNull()
        val label = runCatching {
            tts.engines.firstOrNull { it.name == name }?.label?.toString()
        }.getOrNull()
        return label?.takeIf { it.isNotBlank() } ?: name ?: "system"
    }

    private fun release() {
        onDone = null
        onError = null
        val tts = engine
        engine = null
        if (tts != null) {
            runCatching { tts.stop() }
            runCatching { tts.shutdown() }
        }
    }

    private val progress = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) = Unit

        override fun onDone(utteranceId: String?) {
            main.post { onDone?.invoke() }
        }

        override fun onError(utteranceId: String?) {
            main.post { onError?.invoke() }
        }

        override fun onError(utteranceId: String?, errorCode: Int) {
            main.post { onError?.invoke() }
        }

        // A stop requested by the app is already reflected by the controller; no callback needed.
        override fun onStop(utteranceId: String?, interrupted: Boolean) = Unit
    }

    private companion object {
        const val TAG = "SirrakReadAloud"
    }
}
