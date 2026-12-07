package app.sirrak.core.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** The Arabic wordmark, set in Amiri. Text passed in so each surface can localise it. */
@Composable
fun Wordmark(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = WordmarkStyle,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier,
    )
}

/**
 * A screen title in the authored serif; never a kicker above it.
 *
 * Marked as a heading (a11y P2 A11Y-11) so TalkBack's heading navigation finds every screen and
 * section boundary. [maxLines] lets a pushed page cap a pathological title (a raw repo id once grew
 * the page header to 330 px); the default keeps the previous unbounded behaviour.
 */
@Composable
fun ScreenTitle(
    text: String,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.headingSemantics(),
        maxLines = maxLines,
        overflow = overflow,
    )
}

/**
 * Centred reading column: fills the window, capped at the configured measure so Arabic prose
 * never runs to 140 characters per line on a tablet or a wide emulator.
 */
@Composable
fun ReadingColumn(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val maxWidth = LocalAppContext.current.config.ui.maxContentWidthDp.dp
    Box(modifier = modifier.fillMaxSize().statusBarsPadding(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = maxWidth)
                .fillMaxSize(),
            content = content,
        )
    }
}

/**
 * The empty conversation: one promise, one privacy line, then suggestions from content JSON.
 *
 * [compact] is the short-viewport variant (a 720x1280 phone whose composer leaves a small reading
 * area): the girih mark and the generous spacings are dropped so the promise, the privacy line and a
 * fully visible first suggestion card fit without scrolling; the deck itself still scrolls.
 */
@Composable
fun EmptyConversation(
    promise: String,
    privacy: String,
    suggestionsTitle: String,
    /**
     * A5: one line under the deck title saying what the deck is — Arabic starter questions whose
     * answers follow the question's language. Null keeps the deck unlabelled.
     */
    suggestionsHint: String? = null,
    /**
     * 1.8 personas: the selected persona's opening line, shown as its own note above the deck. Null
     * keeps the empty state exactly as it was without a persona seat.
     */
    greeting: String? = null,
    modifier: Modifier = Modifier,
    footer: (@Composable () -> Unit)? = null,
    suggestions: (@Composable () -> Unit)? = null,
    compact: Boolean = false,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (!compact) {
            GirihMark(modifier = Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
            androidx.compose.foundation.layout.Spacer(Modifier.size(14.dp))
        }
        // On the short viewport the seat's greeting is the opening line: keeping the generic promise
        // above it would push the greeting (and the whole suggestion deck) below the fold. The
        // privacy line stays, so the local-only promise is never hidden.
        if (compact && !greeting.isNullOrBlank()) {
            androidx.compose.foundation.layout.Spacer(Modifier.size(2.dp))
        } else {
            Text(
                text = promise,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            androidx.compose.foundation.layout.Spacer(Modifier.size(if (compact) 5.dp else 10.dp))
        }
        Text(
            text = privacy,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (!greeting.isNullOrBlank()) {
            androidx.compose.foundation.layout.Spacer(Modifier.size(if (compact) 8.dp else 14.dp))
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = greeting,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                )
            }
        }
        if (suggestions != null) {
            androidx.compose.foundation.layout.Spacer(Modifier.size(if (compact) 8.dp else 18.dp))
            Text(
                text = suggestionsTitle,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(start = 2.dp),
            )
            if (!suggestionsHint.isNullOrBlank()) {
                Text(
                    text = suggestionsHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(start = 2.dp, top = 2.dp, bottom = if (compact) 6.dp else 8.dp),
                )
            }
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp),
            ) { suggestions() }
        }
        if (footer != null) {
            androidx.compose.foundation.layout.Spacer(Modifier.size(if (compact) 12.dp else 24.dp))
            footer()
        }
    }
}

@Composable
fun ScreenHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    androidx.compose.foundation.layout.Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ScreenTitle(text = title, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}
