package app.sirrak.core.speech

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Why read-aloud cannot run on this device. Both cases hide the answer action and print the reason
 * in Settings; neither is a spinner and neither leaves a dead button (docs/58 TTS-B).
 */
enum class ReadAloudUnavailable {
    /** No system text-to-speech engine is installed, or its initialisation failed. */
    NO_ENGINE,

    /** An engine exists but has no Arabic voice data installed. */
    NO_ARABIC_VOICE,

    /**
     * An Arabic voice exists but it requires a network connection. Sirrak is offline-first and
     * docs/59 §4.4 refuses the network voice route, so it is reported and never used.
     */
    NO_OFFLINE_ARABIC_VOICE,
}

/**
 * What the answer action and the Settings card render.
 *
 * [Checking] is the first state after [ReadAloudController.start]: the engine is being bound, no
 * action is shown yet, so a slow engine can never look like a dead button.
 */
sealed interface ReadAloudState {
    data object Checking : ReadAloudState

    /** An Arabic-capable system voice is available; [engineLabel] names the installed engine. */
    data class Ready(val engineLabel: String) : ReadAloudState

    /** The answer [messageId] is being spoken. */
    data class Speaking(val messageId: String, val engineLabel: String) : ReadAloudState

    data class Unavailable(val reason: ReadAloudUnavailable) : ReadAloudState
}

/** What the per-answer action should be, given the state and the answer it belongs to. */
enum class ReadAloudActionKind {
    /** The control is absent: no engine, no Arabic voice, or the engine is still being bound. */
    Hidden,

    /** Show a play control for this answer. */
    Play,

    /** This answer is speaking; show a stop control. */
    Stop,
}

/**
 * docs/58 TTS-B: an unavailable engine must never leave a control that does nothing. The mapping is
 * pure so the no-dead-button rule is unit-tested instead of only eyeballed.
 */
fun ReadAloudState.actionFor(messageId: String): ReadAloudActionKind = when (this) {
    is ReadAloudState.Ready -> ReadAloudActionKind.Play
    is ReadAloudState.Speaking ->
        if (this.messageId == messageId) ReadAloudActionKind.Stop else ReadAloudActionKind.Play
    ReadAloudState.Checking, is ReadAloudState.Unavailable -> ReadAloudActionKind.Hidden
}

/**
 * The Android adapter seam. It is kept free of Android types so the state machine and the
 * no-dead-button mapping stay plain-JVM unit-testable; `app/AndroidSpeechSynthesizer.kt` is the one
 * implementation and it is the only code that names `android.speech.tts`.
 *
 * Callbacks may arrive on any thread. [ReadAloudController] tolerates that and ignores callbacks
 * from a previous utterance or engine binding.
 */
interface SpeechSynthesizer {
    /** Bind the engine. Exactly one of the callbacks is expected, once per binding. */
    fun start(onReady: (engineLabel: String) -> Unit, onUnavailable: (ReadAloudUnavailable) -> Unit)

    /** Speak [text] from the start, replacing anything already speaking. */
    fun speak(text: String, onDone: () -> Unit, onError: () -> Unit)

    /** Stop the current utterance, if any. */
    fun stop()

    /** Release the engine; a later [start] binds it again. */
    fun shutdown()
}

/**
 * M13 read-aloud, system-voice route. Sirrak ships no voice data: the answer is spoken by the
 * text-to-speech engine the user has installed, only when that engine reports an Arabic voice.
 *
 * The controller owns one state machine:
 * `Checking -> Ready|Unavailable`, `Ready -> Speaking -> Ready`, and `refresh()` back to
 * `Checking`. Every state change invalidates the callbacks of the previous binding/utterance, so a
 * slow engine that answers after a refresh cannot flip a newer state.
 */
class ReadAloudController(private val synthesizer: SpeechSynthesizer) {

    private val _state = MutableStateFlow<ReadAloudState>(ReadAloudState.Checking)
    val state: StateFlow<ReadAloudState> = _state.asStateFlow()

    private var started = false
    private var token = 0

    /** Binds the engine once. Safe to call from composition on every recomposition. */
    @Synchronized
    fun start() {
        if (started) return
        started = true
        bind()
    }

    /** Re-checks the engine, e.g. after the user installs a voice in the system settings. */
    @Synchronized
    fun refresh() {
        started = false
        token++
        runCatching { synthesizer.shutdown() }
        start()
    }

    /** Play [text] for [messageId], or stop it if that same answer is already speaking. */
    @Synchronized
    fun toggle(messageId: String, text: String) {
        val current = _state.value
        if (current is ReadAloudState.Speaking && current.messageId == messageId) {
            stopLocked()
        } else {
            speakLocked(messageId, text)
        }
    }

    /** Speak [text] for [messageId] from the start, replacing any other utterance. */
    @Synchronized
    fun speak(messageId: String, text: String) {
        speakLocked(messageId, text)
    }

    /** Stops the current utterance and returns to [ReadAloudState.Ready]; no-op otherwise. */
    @Synchronized
    fun stop() {
        stopLocked()
    }

    /** Stops audio and releases the engine; the app calls this when it leaves the foreground. */
    @Synchronized
    fun shutdown() {
        started = false
        token++
        runCatching { synthesizer.shutdown() }
        _state.value = ReadAloudState.Checking
    }

    private fun bind() {
        val binding = ++token
        _state.value = ReadAloudState.Checking
        synthesizer.start(
            onReady = { label -> if (binding == token) _state.value = ReadAloudState.Ready(label) },
            onUnavailable = { reason ->
                if (binding == token) _state.value = ReadAloudState.Unavailable(reason)
            },
        )
    }

    private fun speakLocked(messageId: String, text: String) {
        if (text.isBlank()) return
        val label = when (val current = _state.value) {
            is ReadAloudState.Ready -> current.engineLabel
            is ReadAloudState.Speaking -> current.engineLabel
            ReadAloudState.Checking, is ReadAloudState.Unavailable -> return
        }
        val utterance = ++token
        _state.value = ReadAloudState.Speaking(messageId, label)
        synthesizer.speak(
            text = text,
            onDone = { finish(utterance, label) },
            onError = { finish(utterance, label) },
        )
    }

    private fun finish(utterance: Int, label: String) {
        synchronized(this) {
            if (utterance == token && _state.value is ReadAloudState.Speaking) {
                _state.value = ReadAloudState.Ready(label)
            }
        }
    }

    private fun stopLocked() {
        val current = _state.value
        if (current !is ReadAloudState.Speaking) return
        token++
        runCatching { synthesizer.stop() }
        _state.value = ReadAloudState.Ready(current.engineLabel)
    }
}
