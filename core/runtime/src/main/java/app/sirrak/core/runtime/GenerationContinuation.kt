package app.sirrak.core.runtime

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 2.0 B1: the bounded-continuation seam between the chat store and the Android host.
 *
 * The store reports whether an answer is streaming and binds one stop handler when it is constructed.
 * The host observes [active] to decide whether a foreground service is needed and can call
 * [requestStop] from outside the UI (the notification's Stop action or the five-minute hard stop).
 * Nothing else about generation is exposed, so the seam cannot start work of its own: only an answer
 * the user already asked for can continue.
 */
class GenerationContinuation {

    private val _active = MutableStateFlow(false)

    /** True from the moment a turn starts streaming until it settles or is stopped. */
    val active: StateFlow<Boolean> = _active.asStateFlow()

    private var stopHandler: (() -> Unit)? = null

    /** Installed once by the store; calling [requestStop] before this is a no-op. */
    fun bindStop(handler: () -> Unit) {
        stopHandler = handler
    }

    /** Called by the store when streaming begins or ends; idempotent. */
    fun setActive(value: Boolean) {
        if (_active.value == value) return
        _active.value = value
    }

    /** Asks the store to stop the running answer, exactly like the on-screen Stop button. */
    fun requestStop() {
        stopHandler?.invoke()
    }
}
