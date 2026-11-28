package app.sirrak.core.design

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.delay

/**
 * Accessibility primitives added for the 1.1.1 audit (P1-19). Before this file the app had no live
 * region at all: a streamed answer, a failure strip or a progress row changed silently for TalkBack.
 *
 * Two primitives, used deliberately:
 * - [statusLiveRegion] marks a node whose *own* text changes rarely (a status word, a phase label)
 *   as a polite live region. TalkBack reads the new value once, without moving focus.
 * - [AnnounceStreamState] speaks a streamed turn through the platform announcement channel, which
 *   has no single visible line to attach to. The rate is bounded: one line when the wait starts,
 *   one when the first token arrives, one at completion, and a still-working repeat every
 *   [STREAMING_REANNOUNCE_MILLIS] — never one announcement per token.
 *
 * Do NOT put `liveRegion` on a node whose text changes every frame (a token stream): the service
 * would enqueue an announcement per composition and drown the user.
 */

/** Minimum gap between the repeated still-working announcements of a long stream. */
internal const val STREAMING_REANNOUNCE_MILLIS = 20_000L

/** Polite live region for a status node whose text changes only on state transitions. */
fun Modifier.statusLiveRegion(): Modifier = semantics { liveRegion = LiveRegionMode.Polite }

/**
 * Marks a visible title as a heading, so TalkBack's "headings" swipe mode can jump between screens,
 * settings groups and sheet titles instead of traversing every row (a11y P2, A11Y-11). Applied by
 * [ScreenTitle] and [SettingsSection]; markdown headings already do this themselves in Markdown.kt.
 */
fun Modifier.headingSemantics(): Modifier = semantics { heading() }

/**
 * Wraps a dynamic insert in first-strong isolates, U+2068 FIRST STRONG ISOLATE and U+2069 POP
 * DIRECTIONAL ISOLATE (I18N-04). Arabic-first prose that interpolates a Latin token — a file name, a
 * model status, a version, a percentage — otherwise lets bidi reorder the token and the punctuation
 * around it. The app's rule is Latin digits and LTR technical tokens, so a call site composing such a
 * string passes the value through here; it is a no-op on Arabic-only text.
 */
fun bidiIsolated(text: String): String {
    // Idempotent: an inner component may already have isolated this value, and a second pair would
    // leak a stray isolate into a copied string or a spoken utterance.
    if (text.length >= 2 && text.first() == '\u2068' && text.last() == '\u2069') return text
    return "\u2068" + text + "\u2069"
}

/**
 * Announces [message] once when this composable enters composition, and again whenever [message]
 * changes (P1-19). A strip that *appears* because a state began (transcribing, a failure) is a new
 * node, so a live region on it has nothing to diff; the platform announcement channel is what speaks
 * the first line. Recomposition with the same message stays silent.
 */
@Suppress("DEPRECATION")
@Composable
fun AnnounceOnce(message: String) {
    val view = LocalView.current
    LaunchedEffect(message) { view.announceForAccessibility(message) }
}

/**
 * Announces a streamed turn at a bounded rate (P1-19).
 *
 * History and recomposition are safe: a turn that is composed already finished announces nothing,
 * because only a composable that has actually seen [streaming] reaches the completion line. A blank
 * end (a failed turn) stays silent; the failure text is its own surface, not a completion.
 */
// View.announceForAccessibility is deprecated on API 36 in favour of AccessibilityManager's event
// API, but the replacement is API 34+ only and this module supports older releases; the platform
// still services this call on every supported level, and it posts the same polite announcement.
@Suppress("DEPRECATION")
@Composable
fun AnnounceStreamState(
    streaming: Boolean,
    hasText: Boolean,
    thinkingMessage: String,
    writingMessage: String,
    finishedMessage: String,
    stillMessage: String,
) {
    val view = LocalView.current
    // Starts as the current value so a historical answer never announces a completion it did not see.
    var sawStreaming by remember { mutableStateOf(streaming) }
    if (streaming) {
        LaunchedEffect(hasText) {
            sawStreaming = true
            view.announceForAccessibility(if (hasText) writingMessage else thinkingMessage)
        }
        LaunchedEffect(stillMessage) {
            while (true) {
                delay(STREAMING_REANNOUNCE_MILLIS)
                view.announceForAccessibility(stillMessage)
            }
        }
    } else {
        LaunchedEffect(Unit) {
            if (sawStreaming && hasText) view.announceForAccessibility(finishedMessage)
        }
    }
}
