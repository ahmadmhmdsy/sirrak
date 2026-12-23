package app.sirrak.feature.lab

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sirrak.core.design.PillTone

/**
 * P2-04: the Lab's own status pill. It looks like the shared StatusPill but carries no live region:
 * a draft row's status change is announced once together with the task name, instead of a bare
 * «تمّ» / "Done" from a pill whose text changed. Readiness changes are announced by the Lab root the
 * same way (UI-8).
 */
@Composable
internal fun LabStatusPill(text: String, tone: PillTone, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val (container, content) = when (tone) {
        PillTone.OK -> colors.secondaryContainer to colors.onSecondaryContainer
        PillTone.WARN -> colors.tertiaryContainer to colors.onTertiaryContainer
        PillTone.BLOCK -> colors.errorContainer to colors.onErrorContainer
        PillTone.NEUTRAL -> colors.surfaceContainerHigh to colors.onSurfaceVariant
    }
    Surface(modifier = modifier, shape = CircleShape, color = container, contentColor = content) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** UI-8: the readiness pill of a task card, with the shared tone table. */
@Composable
internal fun LabReadinessPill(readiness: LabReadiness, modifier: Modifier = Modifier) {
    LabStatusPill(
        text = stringResource(readiness.labelRes),
        tone = readiness.tone,
        modifier = modifier,
    )
}
