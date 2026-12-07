package app.sirrak.core.runtime

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 1.9 T6: the single intake for text that arrives from outside the chat feature.
 *
 * Two producers exist, both started by the Activity before the shell composes: the system share
 * sheet's SEND text/plain intent, and the quick-settings tile's "new chat" request. The intake keeps
 * the request as Compose state instead of a replayless flow, so a cold start cannot lose it: the chat
 * screen consumes each request exactly once. A shared text is bounded before it reaches the composer;
 * text is never auto-sent.
 */
class SharedIntake {
    /** The waiting shared text, or null. */
    var pendingText by mutableStateOf<String?>(null)
        private set

    /** Increments per "new chat" request; the chat screen drains it with [takeNewChatRequests]. */
    var newChatRequests by mutableStateOf(0)
        private set

    /** Offers shared text; blank input is ignored, long input is capped rather than refused. */
    fun offerText(text: String) {
        val bounded = text.trim().take(MAX_TEXT_CHARS)
        if (bounded.isNotEmpty()) pendingText = bounded
    }

    /** Asks the chat screen to start a fresh conversation (the quick-settings tile). */
    fun requestNewChat() {
        newChatRequests++
    }

    /** Takes the waiting text exactly once. */
    fun takeText(): String? {
        val text = pendingText ?: return null
        pendingText = null
        return text
    }

    /** Takes and clears the accumulated new-chat requests. */
    fun takeNewChatRequests(): Int {
        val requests = newChatRequests
        newChatRequests = 0
        return requests
    }

    companion object {
        /** A paste/share never needs more than a long prompt; the composer meter would refuse it anyway. */
        const val MAX_TEXT_CHARS = 16_000
    }
}
