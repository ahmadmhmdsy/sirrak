package app.sirrak

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sirrak.core.design.SettingsChoiceRow
import app.sirrak.core.design.SettingsDivider
import app.sirrak.core.design.SettingsNote
import app.sirrak.core.design.SettingsRow
import app.sirrak.core.design.SettingsSection
import app.sirrak.core.design.bidiIsolated
import app.sirrak.feature.chat.DocumentPicker
import app.sirrak.media.MediaAccess
import app.sirrak.media.MediaImageDecoder
import app.sirrak.media.MediaImportResult
import app.sirrak.media.MediaImportTypes
import app.sirrak.media.MediaKind
import app.sirrak.media.MediaLibrary
import app.sirrak.media.MediaPhase
import app.sirrak.media.MediaPolicy
import app.sirrak.media.MediaReasons
import app.sirrak.media.MediaRecord
import app.sirrak.media.MediaRetention
import app.sirrak.media.MediaRules
import app.sirrak.media.MediaSource
import app.sirrak.media.MediaTaskState
import app.sirrak.media.MediaText
import app.sirrak.media.MediaTranscriptStatus
import app.sirrak.media.MediaTranscriptionAvailability
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The Library > Media segment: the real P5 shelf (documents, images, on-device audio transcripts).
 *
 * Rules the screen must keep true, all enforced in [MediaLibrary] rather than here:
 *  - every import first shows a two-choice decision sheet; the two choices carry their consequence;
 *  - a temporary item is never indexed, and its file does not survive the app process;
 *  - the per-item switch is the only way the assistant gains or loses read access, and it is disabled
 *    where access can never be granted (temporary items, images in this release);
 *  - audio is decoded and transcribed on the device by the existing Whisper engine; a missing model is
 *    explained with the exact Settings path instead of failing silently.
 *
 * The section owns no state beyond the open dialogs: everything durable lives in the media store, so
 * leaving and re-entering the Library cannot disagree with what is on disk.
 */
@Composable
fun MediaLibrarySection(media: MediaLibrary, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val records by media.records.collectAsStateWithLifecycle()
    val policy by media.policy.collectAsStateWithLifecycle()
    val task by media.task.collectAsStateWithLifecycle()

    var pending by remember { mutableStateOf<PendingImport?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var importRejected by remember { mutableStateOf(false) }
    var importFailed by remember { mutableStateOf(false) }
    var receiptId by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<MediaRecord?>(null) }
    var transcriptFor by remember { mutableStateOf<MediaRecord?>(null) }
    var viewerFor by remember { mutableStateOf<MediaRecord?>(null) }

    val availability = media.transcriptionAvailability()
    val availabilityReason = (availability as? MediaTranscriptionAvailability.Missing)?.reason
    val working = task as? MediaTaskState.Working

    val onPicked: (MediaKind, Uri) -> Unit = { kind, uri ->
        media.clearTask()
        notice = null
        importRejected = false
        importFailed = false
        val picked = DocumentPicker.source(context, uri)
        if (picked == null) {
            notice = MediaReasons.UNREADABLE
        } else if (!MediaImportTypes.accepts(kind, picked.displayName)) {
            // AC-11/M6: name the formats before the retention sheet and refuse a mismatch here,
            // so a .zip can never become a stored document no extractor can index (U-19).
            importRejected = true
        } else {
            val source = MediaSource(
                displayName = picked.displayName,
                mimeType = picked.mimeType,
                sizeBytes = picked.sizeBytes,
                open = picked.openStream,
            )
            val audio = media.transcriptionAvailability()
            if (kind == MediaKind.AUDIO && audio is MediaTranscriptionAvailability.Missing) {
                notice = audio.reason
            } else {
                pending = PendingImport(kind, source)
            }
        }
    }

    val documentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onPicked(MediaKind.DOCUMENT, uri)
    }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onPicked(MediaKind.IMAGE, uri)
    }
    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onPicked(MediaKind.AUDIO, uri)
    }

    val importChosen: (PendingImport, MediaRetention) -> Unit = { chosen, retention ->
        pending = null
        scope.launch {
            // AC-11/M7: the receipt is derived from the list state, not from the call's optimism:
            // a rejected import never leaves a row, so it can never print «أُضيف المستند».
            val result = when (chosen.kind) {
                MediaKind.DOCUMENT -> media.importDocument(chosen.source, retention)
                MediaKind.IMAGE -> media.importImage(chosen.source, retention)
                MediaKind.AUDIO -> media.importAudio(chosen.source, retention)
            }
            when (result) {
                is MediaImportResult.Imported -> receiptId = result.record.id
                is MediaImportResult.Rejected -> importFailed = true
            }
        }
    }

    val onDelete: (MediaRecord) -> Unit = { record -> pendingDelete = record }
    val interrupted = (task as? MediaTaskState.Failed)?.reason ?: notice
    val receipt = receiptId?.let { id -> records.firstOrNull { it.id == id } }

    Column(modifier = modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        SettingsSection(title = stringResource(R.string.media_title)) {
            SettingsNote(stringResource(R.string.media_intro))
            // AC-11/M6: the accepted formats are named before the picker opens, so a .zip is
            // refused by the user's own reading as well as by [MediaImportTypes].
            SettingsNote(stringResource(R.string.media_import_types))
            if (records.isEmpty()) {
                SettingsNote(stringResource(R.string.media_empty))
            }
            SettingsDivider()
            SettingsRow(
                label = stringResource(R.string.media_import_document),
                onClick = if (working != null) {
                    null
                } else {
                    {
                        media.clearTask()
                        notice = null
                        importRejected = false
                        importFailed = false
                        receiptId = null
                        documentPicker.launch(DocumentPicker.MIME_TYPES)
                    }
                },
            )
            SettingsDivider()
            SettingsRow(
                label = stringResource(R.string.media_import_image),
                onClick = if (working != null) {
                    null
                } else {
                    {
                        media.clearTask()
                        notice = null
                        importRejected = false
                        importFailed = false
                        receiptId = null
                        imagePicker.launch(arrayOf("image/*"))
                    }
                },
            )
            SettingsDivider()
            SettingsRow(
                label = stringResource(R.string.media_import_audio),
                value = availabilityReason?.let { reason ->
                    stringResource(R.string.media_audio_unavailable_value, stringResource(mediaReasonLabel(reason)))
                },
                onClick = if (working != null) {
                    null
                } else {
                    {
                        media.clearTask()
                        notice = null
                        importRejected = false
                        importFailed = false
                        receiptId = null
                        audioPicker.launch(arrayOf("audio/*"))
                    }
                },
            )
            if (working != null) {
                SettingsNote(workingLabel(working))
            }
            if (availabilityReason == MediaReasons.NO_SPEECH_MODEL) {
                SettingsNote(stringResource(R.string.media_no_speech_model_note))
            } else if (availabilityReason != null) {
                SettingsNote(stringResource(mediaReasonLabel(availabilityReason)))
            }
            if (importRejected) {
                // AC-11/M6: the refusal explains itself and leaves the retention sheet unopened.
                SettingsNote(stringResource(R.string.media_import_unsupported))
            }
            if (importFailed) {
                // AC-11/M7: a failed add is distinguishable from nothing happening at all.
                SettingsNote(stringResource(R.string.media_import_failure))
            }
            receipt?.let { record ->
                // AC-11/M7: receipt built from the saved record, with the Latin name and size
                // isolated so RTL does not reorder them (AC-13).
                SettingsNote(
                    stringResource(
                        R.string.media_import_receipt,
                        bidiIsolated(record.displayName),
                        bidiIsolated(MediaText.bytes(record.sizeBytes)),
                    ),
                )
            }
            if (interrupted != null && interrupted != MediaReasons.NO_SPEECH_MODEL) {
                SettingsNote(stringResource(mediaReasonLabel(interrupted)))
            }
            SettingsNote(
                stringResource(R.string.media_storage, bidiIsolated(MediaText.bytes(media.storageBytes()))),
            )
            SettingsNote(stringResource(R.string.media_import_note))
            SettingsNote(stringResource(R.string.media_once_note))
        }

        Spacer(Modifier.height(16.dp))

        SettingsSection(title = stringResource(R.string.media_policy_title)) {
            SettingsChoiceRow(
                label = stringResource(R.string.media_policy_retention),
                options = listOf(
                    stringResource(R.string.media_retention_keep),
                    stringResource(R.string.media_retention_once),
                ),
                selectedIndex = if (policy.defaultRetention == MediaRetention.KEEP) 0 else 1,
                onSelect = { index ->
                    scope.launch {
                        media.setPolicy(
                            policy.copy(
                                defaultRetention = if (index == 0) {
                                    MediaRetention.KEEP
                                } else {
                                    MediaRetention.ONCE
                                },
                            ),
                        )
                    }
                },
            )
            SettingsDivider()
            SettingsChoiceRow(
                label = stringResource(R.string.media_policy_access),
                options = listOf(
                    stringResource(R.string.media_access_granted),
                    stringResource(R.string.media_access_denied),
                ),
                selectedIndex = if (policy.defaultAccess == MediaAccess.GRANTED) 0 else 1,
                onSelect = { index ->
                    scope.launch {
                        media.setPolicy(
                            policy.copy(
                                defaultAccess = if (index == 0) {
                                    MediaAccess.GRANTED
                                } else {
                                    MediaAccess.DENIED
                                },
                            ),
                        )
                    }
                },
            )
            SettingsNote(stringResource(R.string.media_policy_note))
        }

        Spacer(Modifier.height(16.dp))

        SettingsSection(title = stringResource(R.string.media_section_documents)) {
            if (records.none { it.kind == MediaKind.DOCUMENT }) {
                SettingsNote(stringResource(R.string.media_documents_empty))
            } else {
                records.filter { it.kind == MediaKind.DOCUMENT }.forEachIndexed { index, record ->
                    if (index > 0) SettingsDivider()
                    DocumentRow(
                        record = record,
                        onAccessChange = { granted ->
                            scope.launch {
                                media.setAccess(
                                    record.id,
                                    if (granted) MediaAccess.GRANTED else MediaAccess.DENIED,
                                )
                            }
                        },
                        onDelete = { onDelete(record) },
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        SettingsSection(title = stringResource(R.string.media_section_images)) {
            if (records.none { it.kind == MediaKind.IMAGE }) {
                SettingsNote(stringResource(R.string.media_images_empty))
            } else {
                records.filter { it.kind == MediaKind.IMAGE }.forEachIndexed { index, record ->
                    if (index > 0) SettingsDivider()
                    ImageRow(
                        record = record,
                        file = media.file(record),
                        onOpen = { viewerFor = record },
                        onDelete = { onDelete(record) },
                    )
                }
            }
            SettingsNote(stringResource(R.string.media_image_no_index_note))
        }

        Spacer(Modifier.height(16.dp))

        SettingsSection(title = stringResource(R.string.media_section_audio)) {
            if (records.none { it.kind == MediaKind.AUDIO }) {
                SettingsNote(stringResource(R.string.media_audio_empty))
            } else {
                records.filter { it.kind == MediaKind.AUDIO }.forEachIndexed { index, record ->
                    if (index > 0) SettingsDivider()
                    AudioRow(
                        record = record,
                        onOpenTranscript = { transcriptFor = record },
                        onRetry = { scope.launch { media.retryTranscription(record.id) } },
                        onAccessChange = { granted ->
                            scope.launch {
                                media.setAccess(
                                    record.id,
                                    if (granted) MediaAccess.GRANTED else MediaAccess.DENIED,
                                )
                            }
                        },
                        onDelete = { onDelete(record) },
                    )
                }
            }
        }

        SettingsNote(stringResource(R.string.media_evidence_note))
    }

    pending?.let { chosen ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = {
                Text(stringResource(R.string.media_sheet_title, chosen.source.displayName))
            },
            text = {
                Column {
                    Text(
                        stringResource(
                            R.string.media_sheet_kind,
                            kindLabel(chosen.kind),
                            if (chosen.source.sizeBytes >= 0L) {
                                MediaText.bytes(chosen.source.sizeBytes)
                            } else {
                                stringResource(R.string.media_unknown_size)
                            },
                        ),
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(stringResource(R.string.media_sheet_body))
                    Spacer(Modifier.height(10.dp))
                    Text(stringResource(R.string.media_sheet_default, defaultPolicyLabel(policy)))
                }
            },
            confirmButton = {
                TextButton(onClick = { importChosen(chosen, MediaRetention.KEEP) }) {
                    Text(stringResource(R.string.media_sheet_keep))
                }
            },
            dismissButton = {
                TextButton(onClick = { importChosen(chosen, MediaRetention.ONCE) }) {
                    Text(stringResource(R.string.media_sheet_once))
                }
            },
        )
    }

    pendingDelete?.let { record ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.media_delete_title)) },
            text = { Text(stringResource(R.string.media_delete_body, record.displayName)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDelete = null
                        scope.launch { media.delete(record.id) }
                    },
                ) {
                    Text(stringResource(R.string.media_delete_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.media_delete_cancel))
                }
            },
        )
    }

    transcriptFor?.let { record ->
        TranscriptDialog(
            record = record,
            load = { media.transcriptText(record.id) },
            onClose = { transcriptFor = null },
        )
    }

    viewerFor?.let { record ->
        ImageViewerDialog(
            record = record,
            file = media.file(record),
            onClose = { viewerFor = null },
        )
    }
}

/** One import awaiting its keep/temporary decision; the picker URI is already resolved to a source. */
private class PendingImport(
    val kind: MediaKind,
    val source: MediaSource,
)

@Composable
private fun DocumentRow(
    record: MediaRecord,
    onAccessChange: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    SettingsRow(
        label = record.displayName,
        value = documentStatusLine(record),
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AccessSwitch(record = record, onAccessChange = onAccessChange)
                DeleteButton(record = record, onDelete = onDelete)
            }
        },
    )
}

@Composable
private fun AudioRow(
    record: MediaRecord,
    onOpenTranscript: () -> Unit,
    onRetry: () -> Unit,
    onAccessChange: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    SettingsRow(
        label = record.displayName,
        value = audioStatusLine(record),
        onClick = if (record.transcriptStatus == MediaTranscriptStatus.READY) onOpenTranscript else null,
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (record.transcriptStatus == MediaTranscriptStatus.FAILED ||
                    record.hasUnverifiedTranscriptCoverage
                ) {
                    IconButton(onClick = onRetry) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = stringResource(
                                R.string.media_retry_transcription,
                                record.displayName,
                            ),
                        )
                    }
                }
                AccessSwitch(record = record, onAccessChange = onAccessChange)
                DeleteButton(record = record, onDelete = onDelete)
            }
        },
    )
}

/**
 * The per-item access switch. It is disabled where access can never be granted: a temporary item is
 * deleted before the assistant could read it, and V1 has no image extractor. A disabled switch with a
 * spoken label states that honestly instead of pretending the item is merely "off".
 */
@Composable
private fun AccessSwitch(record: MediaRecord, onAccessChange: (Boolean) -> Unit) {
    // 1.8 W1: a temporary item bound to a chat is readable for that chat's lifetime, so the switch can
    // be used on it; a session-scoped temporary item still cannot be granted.
    val canToggle = MediaRules.canGrantAgentAccess(record.retention, record.kind, record.conversationId)
    val description = stringResource(R.string.media_access_toggle, record.displayName)
    Switch(
        checked = canToggle && record.access == MediaAccess.GRANTED,
        onCheckedChange = if (canToggle) onAccessChange else null,
        enabled = canToggle,
        modifier = Modifier.semantics { contentDescription = description },
    )
}

@Composable
private fun DeleteButton(record: MediaRecord, onDelete: () -> Unit) {
    IconButton(onClick = onDelete) {
        Icon(
            imageVector = Icons.Outlined.Delete,
            contentDescription = stringResource(R.string.media_delete, record.displayName),
        )
    }
}

/**
 * Images get a real preview because "an image was stored" is not verifiable from a name alone. The
 * bitmap is decoded at a bounded sample size off the main thread, from the app-private copy; a file that
 * fails to decode still lists and can be deleted.
 */
@Composable
private fun ImageRow(record: MediaRecord, file: File?, onOpen: () -> Unit, onDelete: () -> Unit) {
    val openLabel = stringResource(R.string.media_image_open, record.displayName)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(role = Role.Button, onClickLabel = openLabel, onClick = onOpen)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MediaThumbnail(file = file)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = record.displayName,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = imageStatusLine(record),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            AccessSwitch(record = record, onAccessChange = {})
            DeleteButton(record = record, onDelete = onDelete)
        }
    }
}

@Composable
private fun MediaThumbnail(file: File?) {
    val bitmap by produceState<Bitmap?>(initialValue = null, key1 = file?.path) {
        value = if (file == null) {
            null
        } else {
            withContext(Dispatchers.IO) { MediaImageDecoder.decodeThumbnail(file) }
        }
    }
    val shape = RoundedCornerShape(10.dp)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.size(44.dp),
    ) {
        val image = bitmap
        if (image != null) {
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(shape),
            )
        } else {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.Image,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

private sealed class ViewerState {
    object Loading : ViewerState()
    class Ready(val bitmap: Bitmap) : ViewerState()
    object Failed : ViewerState()
}

/**
 * Full-screen image viewer over the current screen. Decoding runs off the main thread through
 * [MediaImageDecoder] (bounded, EXIF-oriented); a null decode is a typed, localised failure, never a
 * crash. The visible close control and the system BACK both dismiss; the hint is only shown when an
 * image is actually ready to be pinched.
 */
@Composable
private fun ImageViewerDialog(record: MediaRecord, file: File?, onClose: () -> Unit) {
    var state by remember(record.id) { mutableStateOf<ViewerState>(ViewerState.Loading) }
    LaunchedEffect(record.id, file?.path) {
        state = ViewerState.Loading
        state = if (file == null) {
            ViewerState.Failed
        } else {
            withContext(Dispatchers.IO) {
                MediaImageDecoder.decodeForViewer(file)
                    ?.let { ViewerState.Ready(it) }
                    ?: ViewerState.Failed
            }
        }
    }

    val ready = state as? ViewerState.Ready
    DisposableEffect(ready?.bitmap) {
        onDispose {
            ready?.bitmap?.let { bitmap -> if (!bitmap.isRecycled) bitmap.recycle() }
        }
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = false,
        ),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = Color.Black) {
            Box(modifier = Modifier.fillMaxSize().systemBarsPadding()) {
                val current = state
                when (current) {
                    ViewerState.Loading -> ViewerStatus(
                        text = stringResource(R.string.media_image_viewer_loading),
                    )
                    ViewerState.Failed -> ViewerStatus(
                        text = stringResource(R.string.media_image_viewer_failed),
                    )
                    is ViewerState.Ready -> ZoomableImage(
                        bitmap = current.bitmap,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopStart)
                        .background(Color.Black.copy(alpha = 0.6f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = record.displayName,
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onClose) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.media_image_viewer_close),
                            tint = Color.White,
                        )
                    }
                }
                if (current is ViewerState.Ready) {
                    Text(
                        text = stringResource(R.string.media_image_viewer_hint),
                        color = Color.White,
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(16.dp)
                            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ViewerStatus(text: String) {
    Box(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = Color.White,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
    }
}

/** Fit-to-screen image with double-tap reset, pinch zoom bounded to 4x, and pan only while zoomed. */
@Composable
private fun ZoomableImage(bitmap: Bitmap, modifier: Modifier = Modifier) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        val nextScale = (scale * zoomChange).coerceIn(1f, 4f)
        scale = nextScale
        offset = if (nextScale <= 1f) Offset.Zero else offset + panChange
    }
    Image(
        bitmap = bitmap.asImageBitmap(),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = {
                        scale = 1f
                        offset = Offset.Zero
                    },
                )
            }
            .transformable(transformState),
    )
}

@Composable
private fun TranscriptDialog(record: MediaRecord, load: suspend () -> String?, onClose: () -> Unit) {
    var text by remember(record.id) { mutableStateOf<String?>(null) }
    var loading by remember(record.id) { mutableStateOf(true) }
    LaunchedEffect(record.id) {
        text = load()
        loading = false
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.media_transcript_title, record.displayName)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                if (record.hasUnverifiedTranscriptCoverage) {
                    Text(stringResource(R.string.media_transcript_coverage_note))
                    Spacer(Modifier.height(10.dp))
                }
                when {
                    loading -> Text(stringResource(R.string.media_audio_pending))
                    text.isNullOrBlank() -> Text(stringResource(R.string.media_transcript_missing))
                    else -> Text(text.orEmpty())
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onClose) {
                Text(stringResource(R.string.media_transcript_close))
            }
        },
    )
}

@Composable
private fun documentStatusLine(record: MediaRecord): String {
    val size = MediaText.bytes(record.sizeBytes)
    if (record.isOnce) {
        return stringResource(
            R.string.media_once_status,
            stringResource(R.string.media_state_once),
            size,
        )
    }
    val access = stringResource(
        if (record.isIndexed) R.string.media_state_indexed else R.string.media_state_not_indexed,
    )
    return stringResource(R.string.media_document_status, size, access)
}

@Composable
private fun imageStatusLine(record: MediaRecord): String {
    val size = MediaText.bytes(record.sizeBytes)
    if (record.isOnce) {
        return stringResource(
            R.string.media_once_status,
            stringResource(R.string.media_state_once),
            size,
        )
    }
    return stringResource(
        R.string.media_image_status,
        size,
        stringResource(R.string.media_state_image_only),
    )
}

@Composable
private fun audioStatusLine(record: MediaRecord): String {
    val transcript = when (record.transcriptStatus) {
        MediaTranscriptStatus.READY -> stringResource(
            if (record.hasUnverifiedTranscriptCoverage) {
                R.string.media_audio_ready_unverified
            } else {
                R.string.media_audio_ready
            },
        )
        MediaTranscriptStatus.PENDING -> stringResource(R.string.media_audio_pending)
        MediaTranscriptStatus.FAILED -> stringResource(
            R.string.media_audio_failed,
            stringResource(mediaReasonLabel(record.transcriptFailure ?: MediaReasons.TRANSCRIPTION_FAILED)),
        )
        MediaTranscriptStatus.NOT_APPLICABLE -> stringResource(R.string.media_audio_no_transcript)
    }
    val tail = if (record.isOnce) {
        stringResource(R.string.media_state_once)
    } else {
        stringResource(
            if (record.isIndexed) R.string.media_state_indexed else R.string.media_state_not_indexed,
        )
    }
    return stringResource(R.string.media_audio_status, MediaText.bytes(record.sizeBytes), transcript, tail)
}

@Composable
private fun workingLabel(state: MediaTaskState.Working): String = stringResource(
    when (state.phase) {
        MediaPhase.COPYING -> R.string.media_working_copying
        MediaPhase.DECODING -> R.string.media_working_decoding
        MediaPhase.TRANSCRIBING -> R.string.media_working_transcribing
        MediaPhase.INDEXING -> R.string.media_working_indexing
    },
    state.displayName,
)

@Composable
private fun kindLabel(kind: MediaKind): String = stringResource(
    when (kind) {
        MediaKind.DOCUMENT -> R.string.media_kind_document
        MediaKind.IMAGE -> R.string.media_kind_image
        MediaKind.AUDIO -> R.string.media_kind_audio
    },
)

@Composable
private fun defaultPolicyLabel(policy: MediaPolicy): String =
    if (policy.defaultRetention == MediaRetention.ONCE) {
        stringResource(R.string.media_default_once)
    } else {
        stringResource(
            R.string.media_default_keep_access,
            stringResource(
                if (policy.defaultAccess == MediaAccess.GRANTED) {
                    R.string.media_access_granted
                } else {
                    R.string.media_access_denied
                },
            ),
        )
    }

/** Stable media failure code -> localised sentence; one mapping for the section and its banners. */
private fun mediaReasonLabel(reason: String): Int = when (reason) {
    MediaReasons.EMPTY -> R.string.media_reason_empty
    MediaReasons.TOO_LARGE -> R.string.media_reason_too_large
    MediaReasons.UNSUPPORTED_TYPE -> R.string.media_reason_unsupported_type
    MediaReasons.UNREADABLE -> R.string.media_reason_unreadable
    MediaReasons.STORAGE -> R.string.media_reason_storage
    MediaReasons.IMPORT_FAILED -> R.string.media_reason_import_failed
    MediaReasons.INDEX_FAILED -> R.string.media_reason_index_failed
    MediaReasons.INDEX_UNAVAILABLE -> R.string.media_reason_index_unavailable
    MediaReasons.NO_TRANSCRIBER -> R.string.media_reason_no_transcriber
    MediaReasons.NO_SPEECH_MODEL -> R.string.media_reason_no_speech_model
    MediaReasons.DECODE_FAILED -> R.string.media_reason_decode_failed
    MediaReasons.AUDIO_TOO_LONG -> R.string.media_reason_audio_too_long
    MediaReasons.TRANSCRIPTION_FAILED -> R.string.media_reason_transcription_failed
    MediaReasons.NO_SPEECH -> R.string.media_reason_no_speech
    MediaReasons.TRANSCRIPT_EMPTY -> R.string.media_reason_transcript_empty
    MediaReasons.NOT_TRANSCRIBED -> R.string.media_reason_not_transcribed
    else -> R.string.media_reason_generic
}
