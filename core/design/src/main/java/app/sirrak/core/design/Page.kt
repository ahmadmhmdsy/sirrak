package app.sirrak.core.design

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * A full-screen page pushed over the bottom navigation: back arrow, serif title, then content.
 * Pages are the only place a back affordance exists, so the gesture and the arrow mean the same thing.
 * The back arrow is auto-mirrored: in RTL it points right, in LTR left.
 */
@Composable
fun PageScaffold(
    title: String,
    onBack: () -> Unit,
    backContentDescription: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        // At 200% text the Amiri title's descender overhangs its line box and the divider painted
        // over the row's bottom edge cuts the glyph. Extra bottom padding keeps the hairline below
        // the drawn title rather than through it.
        val largeText = LocalDensity.current.fontScale >= 1.5f
        Row(
            modifier = Modifier.fillMaxWidth()
                .padding(start = 4.dp, end = 20.dp, top = 4.dp, bottom = if (largeText) 10.dp else 4.dp),
            // P1-01: the back glyph is pinned to the row's top edge, on the same visual line as the
            // first title line, so it can never float detached in the middle of a wrapped header.
            // Only the title and the trailing action are centred against the row's height.
            verticalAlignment = Alignment.Top,
        ) {
            IconButton(
                onClick = onBack,
                // a11y P2 A11Y-02: the name belongs to the clickable node itself. The icon is
                // decorative (null) so TalkBack cannot present a second, dead stop for one action.
                modifier = Modifier.semantics { contentDescription = backContentDescription },
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            ScreenTitle(
                text = title,
                modifier = Modifier.weight(1f).align(Alignment.CenterVertically),
                // A pushed page title is a caption, not a document: two lines is the most a header
                // may take (P1-01: a raw id once turned one line into 330 px).
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (trailing != null) {
                Box(Modifier.align(Alignment.CenterVertically)) { trailing() }
            }
        }
        Hairline()
        // A11Y-P1-04: a pushed page owns a text field (the Lab result editor is one), so its body
        // consumes the IME inset the way the chat screen already does. Without this the keyboard
        // covered the editable result and the copy/share row underneath it.
        Column(modifier = Modifier.fillMaxSize().imePadding(), content = content)
    }
}

/**
 * The standard body of a pushed settings page: scrollable, inset by the reading column, with the
 * shared back affordance. Contributor modules own only the rows; this keeps every page consistent and
 * keeps the back arrow's accessible name in one place.
 */
@Composable
fun SettingsPageScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    PageScaffold(
        title = title,
        onBack = onBack,
        backContentDescription = stringResource(R.string.page_back),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = 4.dp),
            content = content,
        )
    }
}

/** Tone of a status pill; the caller supplies the words, the theme supplies the colour. */
enum class PillTone { OK, WARN, BLOCK, NEUTRAL }

/** A small status pill used by model cards and verdict rows. */
@Composable
fun StatusPill(text: String, tone: PillTone, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val (container, content) = when (tone) {
        PillTone.OK -> colors.secondaryContainer to colors.onSecondaryContainer
        PillTone.WARN -> colors.tertiaryContainer to colors.onTertiaryContainer
        PillTone.BLOCK -> colors.errorContainer to colors.onErrorContainer
        PillTone.NEUTRAL -> colors.surfaceContainerHigh to colors.onSurfaceVariant
    }
    androidx.compose.material3.Surface(
        // P1-19: a pill carries a state word (ready, blocked, paused, a fit verdict) that changes
        // rarely, so a polite live region reads the new state without the user re-focusing the row.
        modifier = modifier.statusLiveRegion(),
        shape = androidx.compose.foundation.shape.CircleShape,
        color = container,
        contentColor = content,
    ) {
        androidx.compose.material3.Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            maxLines = 1,
            // P1-22: a single-line pill must ellipsise, not clip mid-glyph, when the text scale grows.
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
    }
}
