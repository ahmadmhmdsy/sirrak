package app.sirrak.feature.lab

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.sirrak.core.design.AnnounceOnce

/**
 * A ruled row of notice text, the UI specification's form for a notice (not a card). It speaks once
 * when it appears: a live region on a node that was just inserted has nothing to compare with.
 * Each screen shows at most one of these at a time (UI-9, engine cancel, paste empty).
 */
@Composable
internal fun LabNotice(text: String, modifier: Modifier = Modifier) {
    AnnounceOnce(text)
    Column(modifier.fillMaxWidth()) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        )
    }
}
