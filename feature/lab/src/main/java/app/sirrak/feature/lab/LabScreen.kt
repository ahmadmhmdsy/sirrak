package app.sirrak.feature.lab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sirrak.core.design.PillTone
import app.sirrak.core.design.ReadingColumn
import app.sirrak.core.design.ScreenHeader
import app.sirrak.core.design.StatusPill
import app.sirrak.core.lab.LabTask
import app.sirrak.core.lab.LabTasks

/**
 * The Lab root: a vertical list of complete tasks, not a grid, because Arabic task names are long and
 * 200 % text must wrap rather than clip (docs/69 §3.2). A card is the action; the honest limits are on
 * the card itself, and the footer names no future task.
 */
@Composable
fun LabScreen(
    tasks: List<String>,
    onOpenTask: (String) -> Unit,
    modifier: Modifier = Modifier,
    // 2.2.1 (a11y P1-01): the audio card said «جاهز» even when no speech model was installed.
    // The caller passes the service's own availability so the pill cannot promise a dead task.
    audioReady: Boolean = true,
) {
    val visible = LabTasks.ordered.filter { it.id in tasks }
    ReadingColumn(modifier = modifier) {
        ScreenHeader(title = stringResource(R.string.lab_title))
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.lab_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp, bottom = 6.dp),
            )
            visible.forEach { task ->
                LabTaskCard(
                    task = task,
                    audioReady = audioReady,
                    onClick = { onOpenTask(task.id) },
                )
            }
            Spacer(Modifier.size(10.dp))
            Text(
                text = stringResource(R.string.lab_footer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.size(28.dp))
        }
    }
}

@Composable
private fun LabTaskCard(task: LabTask, audioReady: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = when (task.id) {
                    LabTasks.OCR_ID -> Icons.Outlined.DocumentScanner
                    else -> Icons.Outlined.AudioFile
                },
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp),
            )
            Column(
                modifier = Modifier.weight(1f).padding(horizontal = 14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(LabCopy.title(task.id)),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    val ready = task.id != LabTasks.AUDIO_TRANSCRIBE_ID || audioReady
                    StatusPill(
                        text = stringResource(if (ready) R.string.lab_ready else R.string.lab_needs_model),
                        tone = if (ready) PillTone.OK else PillTone.WARN,
                    )
                }
                Text(
                    text = stringResource(LabCopy.summary(task.id)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(LabCopy.limits(task.id)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                contentDescription = stringResource(R.string.lab_task_open),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
