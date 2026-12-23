package app.sirrak.feature.lab

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import app.sirrak.core.design.statusLiveRegion
import kotlinx.coroutines.delay

/**
 * The editable result both Lab tasks end with. The page's own direction applies (the app is
 * right-to-left, the shell already provides it) and nothing forces a layout direction on the page or
 * on the field; P2-02 removed the forced RTL provider that swallowed the content direction. The
 * paragraph follows its own content: an English result laid out as RTL put its punctuation on the
 * wrong edge (A11Y-P1-06). [TextDirection.Content] gives each paragraph the direction of its first
 * strong character, the policy the chat prose already uses (DESIGN.md:227,246).
 *
 * P2-03: the field label is the name «النص» / "Text"; the instruction is supporting text under the
 * field instead of the label, so a screen reader calls the field by its name.
 */
@Composable
internal fun LabResultEditor(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth().testTag(LAB_RESULT_FIELD_TAG),
            minLines = 6,
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                textDirection = TextDirection.Content,
            ),
            label = { Text(stringResource(R.string.lab_result_label)) },
            supportingText = { Text(stringResource(R.string.lab_result_hint)) },
        )
    }
}

/** Copy and share for an editable result, with the short confirmation the pages show after a copy. */
@Composable
internal fun LabResultActions(
    text: String,
    shareTitle: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1_800)
            copied = false
        }
    }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = {
                clipboard.setText(AnnotatedString(text))
                copied = true
            }, enabled = text.isNotBlank()) {
                Text(stringResource(R.string.lab_result_copy))
            }
            OutlinedButton(onClick = {
                shareText(context, shareTitle, text)
            }, enabled = text.isNotBlank()) {
                Text(stringResource(R.string.lab_result_share))
            }
        }
        if (copied) {
            // a11y P1-02: the confirmation is a new node, so it needs the live region itself; the
            // chat copy confirmation uses the same primitive.
            Text(
                text = stringResource(R.string.lab_result_copied),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.statusLiveRegion(),
            )
        }
    }
}

private fun shareText(context: Context, title: String, text: String) {
    if (text.isBlank()) return
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(send, title))
}

/** Test seam (A11Y-P1-06): the one editable result both Lab tasks show, so a device test can capture it. */
const val LAB_RESULT_FIELD_TAG: String = "lab-result-field"
