package app.sirrak

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** Which network source dialog the Advanced embedding card opened. */
enum class EmbeddingSourceKind { HUGGING_FACE, LINK }

/**
 * The two network sources for an embedding model, as alerts over the Advanced card. The Hugging Face
 * dialog lists only `.litertlm` files and installs the one the reader taps; the link dialog refuses a
 * non-https or non-`.litertlm` link before any socket opens. Both hand the request to [EmbeddingAcquirer],
 * which owns the progress and the notifications, so the dialog can close the moment work starts.
 */
@Composable
fun EmbeddingSourceDialog(
    kind: EmbeddingSourceKind,
    host: EmbeddingAcquisitionHost,
    onStart: (EmbeddingAcquireRequest) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var scanning by remember { mutableStateOf(false) }
    var listing by remember { mutableStateOf<EmbeddingRepoListing?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    fun scan() {
        if (scanning || text.isBlank()) return
        error = null
        listing = null
        scanning = true
        scope.launch {
            val result = host.listRepository(text)
            listing = result
            scanning = false
        }
    }

    fun startLink() {
        when (val parsed = EmbeddingSourceParser.link(text)) {
            is EmbeddingLinkResult.Rejected -> error = parsed.reason
            is EmbeddingLinkResult.Ready -> {
                onStart(EmbeddingAcquireRequest.FromLink(parsed.link))
                onDismiss()
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (kind == EmbeddingSourceKind.HUGGING_FACE) {
                        R.string.embedding_source_hf_title
                    } else {
                        R.string.embedding_source_link_title
                    },
                ),
            )
        },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Text(
                    stringResource(
                        if (kind == EmbeddingSourceKind.HUGGING_FACE) {
                            R.string.embedding_source_hf_hint
                        } else {
                            R.string.embedding_source_link_hint
                        },
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        error = null
                        listing = null
                    },
                    label = {
                        Text(
                            stringResource(
                                if (kind == EmbeddingSourceKind.HUGGING_FACE) {
                                    R.string.embedding_source_repo
                                } else {
                                    R.string.embedding_source_url
                                },
                            ),
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
                if (scanning) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 16.dp))
                    Text(
                        stringResource(R.string.embedding_source_scanning),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                when (val current = listing) {
                    is EmbeddingRepoListing.Rejected -> Text(
                        stringResource(embeddingSourceErrorLabel(current.reason)),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 12.dp),
                    )

                    is EmbeddingRepoListing.Ready -> {
                        Text(
                            stringResource(R.string.embedding_source_files_found),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
                        )
                        current.files.forEach { file ->
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onStart(EmbeddingAcquireRequest.FromRepo(file))
                                        onDismiss()
                                    }
                                    .padding(vertical = 10.dp),
                            ) {
                                Text(file.fileName, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    formatBytes(file.sizeBytes),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            HorizontalDivider()
                        }
                    }

                    null -> Unit
                }
                error?.let { reason ->
                    Text(
                        stringResource(embeddingSourceErrorLabel(reason)),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            }
        },
        confirmButton = {
            if (kind == EmbeddingSourceKind.HUGGING_FACE) {
                TextButton(onClick = { scan() }) {
                    Text(stringResource(R.string.embedding_source_check))
                }
            } else {
                TextButton(onClick = { startLink() }) {
                    Text(stringResource(R.string.embedding_import))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

/** One-line progress/success/failure note under the embedding card; null while idle. */
@Composable
fun EmbeddingAcquireNote(state: EmbeddingAcquireState): String? = when (state) {
    EmbeddingAcquireState.Idle -> null

    is EmbeddingAcquireState.Downloading -> {
        val percent = if (state.totalBytes > 0L) {
            ((state.receivedBytes * 100L) / state.totalBytes).toInt().coerceIn(0, 100)
        } else {
            0
        }
        if (state.totalBytes > 0L) {
            stringResource(
                R.string.embedding_source_downloading_sized,
                percent,
                formatBytes(state.receivedBytes),
                formatBytes(state.totalBytes),
            )
        } else {
            stringResource(R.string.embedding_source_downloading, percent)
        }
    }

    is EmbeddingAcquireState.Verifying -> stringResource(R.string.embedding_source_verifying)
    EmbeddingAcquireState.Importing -> stringResource(R.string.embedding_source_installing)
    is EmbeddingAcquireState.Done -> stringResource(R.string.embedding_source_done, state.displayName)
    is EmbeddingAcquireState.Failed -> stringResource(embeddingSourceErrorLabel(state.reason))
}

/** Stable source/store code -> localised sentence, one place for the dialog and the card. */
fun embeddingSourceErrorLabel(reason: String): Int = when (reason) {
    EmbeddingSourceReasons.OFFLINE -> R.string.embedding_source_error_offline
    EmbeddingSourceReasons.METERED -> R.string.embedding_source_error_metered
    EmbeddingSourceReasons.NETWORK -> R.string.embedding_source_error_network
    EmbeddingSourceReasons.NOT_FOUND -> R.string.embedding_source_error_not_found
    EmbeddingSourceReasons.GATED -> R.string.embedding_source_error_gated
    EmbeddingSourceReasons.INVALID_REPO -> R.string.embedding_source_error_invalid_repo
    EmbeddingSourceReasons.NO_FILE -> R.string.embedding_source_error_no_file
    EmbeddingSourceReasons.INVALID_LINK -> R.string.embedding_source_error_invalid_link
    EmbeddingSourceReasons.LINK_FORMAT -> R.string.embedding_source_error_link_format
    EmbeddingSourceReasons.TOO_LARGE -> R.string.embedding_source_error_too_large
    EmbeddingSourceReasons.INTEGRITY -> R.string.embedding_source_error_integrity
    EmbeddingSourceReasons.EMPTY -> R.string.embedding_source_error_empty
    else -> embeddingErrorLabel(reason)
}
