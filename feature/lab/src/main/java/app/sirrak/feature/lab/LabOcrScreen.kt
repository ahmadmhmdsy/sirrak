package app.sirrak.feature.lab

import android.content.ActivityNotFoundException
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sirrak.core.design.AnnounceOnce
import app.sirrak.core.design.PageScaffold
import app.sirrak.core.design.SirrakFormat
import app.sirrak.core.design.headingSemantics
import app.sirrak.core.design.statusLiveRegion
import app.sirrak.core.lab.LabDraft
import app.sirrak.core.lab.LabDraftKind
import app.sirrak.core.lab.LabDraftStatus
import app.sirrak.core.lab.LabImage
import app.sirrak.core.lab.ArabicOcrNanoPackage
import app.sirrak.core.lab.LabOcrFailure
import app.sirrak.core.lab.LabOcrPackageFailure
import app.sirrak.core.lab.LabOcrPackageState
import app.sirrak.core.lab.LabOcrPackages
import app.sirrak.core.lab.LabOcrResult
import app.sirrak.core.lab.LabOcrService
import app.sirrak.core.lab.LabRunService
import java.io.File
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The OCR task page (docs/69 §3.3): one image from the gallery or the camera, one extraction on the
 * device, then an editable result with copy and share.
 *
 * 2.2.5 (J-P0-2): the shipped Lab passes [runs], the app-scoped owner. Leaving the page no longer
 * cancels the extraction and the edited text is persisted under the draft id. The [runner] stays as the
 * page-scoped fallback a device test composes the page with, exactly like the bare-host download
 * fallback in onboarding.
 */
@Composable
fun LabOcrScreen(
    engine: LabOcrService,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    runs: LabRunService? = null,
    // Device-test seam: the picker is a system activity, so a UI test hands the page a bundled page
    // directly and still runs the real engine through the same extraction button.
    initialImage: LabImage? = null,
    // 2.3.0: the optional Arabic OCR Nano package. Null in the bare-engine device tests.
    packages: LabOcrPackages? = null,
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val packageStates: StateFlow<LabOcrPackageState?> = remember(packages) {
        packages?.state ?: MutableStateFlow<LabOcrPackageState?>(null)
    }
    val packageState by packageStates.collectAsStateWithLifecycle()
    val runner = remember(engine) { LabOcrRunner(engine) }
    val runnerState by runner.state.collectAsStateWithLifecycle()
    val shareTitle = stringResource(R.string.lab_result_share_title)

    var image by remember { mutableStateOf(initialImage) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var editorText by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf<Int?>(null) }
    var pendingCapture by remember { mutableStateOf<File?>(null) }
    var accepting by remember { mutableStateOf(false) }
    var activeId by rememberSaveable { mutableStateOf<String?>(null) }
    var runJob by remember { mutableStateOf<Job?>(null) }
    var previewFailed by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf<Int?>(null) }
    val emptyDrafts = remember { MutableStateFlow<List<LabDraft>>(emptyList()) }
    val liveDrafts by (runs?.drafts ?: emptyDrafts).collectAsStateWithLifecycle()
    val activeDraft = activeId?.let { id -> liveDrafts.firstOrNull { it.id == id } }
    val interrupted = runs != null && activeDraft?.status == LabDraftStatus.INTERRUPTED

    // P1-I-1: leaving the page is invited, so reopening it must attach to the OCR run that is still
    // alive instead of showing the picker again (and allowing a second extraction on the same engine).
    // P2-I-9: with no run live, the newest stored finished OCR result opens again in the editor,
    // with its editable text and copy/share actions, instead of only being readable in the list.
    LaunchedEffect(runs, liveDrafts, activeId) {
        if (runs != null && activeId == null) {
            LabAttachRules.attach(liveDrafts, setOf(LabDraftKind.OCR), LabDraftKind.OCR)?.let { activeId = it.id }
        }
    }

    val state: LabOcrUiState = when {
        runs == null -> runnerState
        activeDraft == null -> LabOcrUiState.Idle
        activeDraft.status == LabDraftStatus.RUNNING -> LabOcrUiState.Working
        activeDraft.status == LabDraftStatus.DONE -> LabOcrUiState.Done(
            LabOcrResult(
                text = activeDraft.text,
                lines = activeDraft.text.lines(),
                width = 0,
                height = 0,
                elapsedMs = 0L,
            ),
        )
        activeDraft.status == LabDraftStatus.CANCELLED -> LabOcrUiState.Idle
        else -> LabOcrUiState.Failed(LabOcrFailure.ENGINE_FAILED)
    }

    // a11y P1-02: the audio page spoke its phases; OCR was silent outside audio, so TalkBack heard
    // nothing when a run started, finished, or failed. One polite announcement per change, through the
    // shared primitive chat and audio use.
    val announcement = when (val current = state) {
        is LabOcrUiState.Working -> stringResource(R.string.lab_ocr_extracting)
        is LabOcrUiState.Done -> stringResource(
            if (current.result.text.isEmpty()) R.string.lab_ocr_empty_result else R.string.lab_ocr_announce_done,
        )
        is LabOcrUiState.Failed -> stringResource(
            if (interrupted) R.string.lab_ocr_error_interrupted else failureMessage(current.failure),
        )
        LabOcrUiState.Idle -> null
    }
    announcement?.let { AnnounceOnce(it) }

    fun acceptBytes(bytes: ByteArray?, mimeType: String?) {
        if (bytes == null || bytes.isEmpty()) {
            notice = R.string.lab_ocr_pick_failed
            return
        }
        image = LabImage(bytes, mimeType)
        editorText = ""
        notice = null
        info = null
        activeId = null
        runJob?.cancel()
        runJob = null
        runner.reset()
    }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        accepting = true
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
            }
            acceptBytes(bytes, context.contentResolver.getType(uri))
            accepting = false
        }
    }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val file = pendingCapture
        pendingCapture = null
        if (!saved || file == null) return@rememberLauncherForActivityResult
        accepting = true
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                runCatching { file.readBytes() }.getOrNull().also { file.delete() }
            }
            acceptBytes(bytes, "image/jpeg")
            accepting = false
        }
    }

    fun capture() {
        val directory = File(context.cacheDir, CAPTURE_DIRECTORY).apply { mkdirs() }
        val file = File(directory, "page-" + System.currentTimeMillis() + ".jpg")
        pendingCapture = file
        try {
            val uri = FileProvider.getUriForFile(context, context.packageName + FILE_PROVIDER_SUFFIX, file)
            camera.launch(uri)
        } catch (missing: ActivityNotFoundException) {
            pendingCapture = null
            notice = R.string.lab_ocr_camera_missing
        } catch (unexpected: Throwable) {
            pendingCapture = null
            notice = R.string.lab_ocr_pick_failed
        }
    }

    // Preview decode happens off the main thread and is sampled; the image itself is never stored.
    LaunchedEffect(image) {
        preview?.recycle()
        preview = null
        previewFailed = false
        val bytes = image?.bytes ?: return@LaunchedEffect
        val decoded = withContext(Dispatchers.IO) { decodePreview(bytes) }
        preview = decoded
        // SC-N-04: a page that cannot be previewed still deserves a line, not a blank gap.
        previewFailed = decoded == null
    }
    val currentPreview = rememberUpdatedState(preview)
    DisposableEffect(Unit) {
        onDispose { currentPreview.value?.recycle() }
    }

    LaunchedEffect(state) {
        val done = state as? LabOcrUiState.Done ?: return@LaunchedEffect
        editorText = done.result.text
    }

    fun startExtraction() {
        val current = image ?: return
        notice = null
        info = null
        if (runs != null) {
            activeId = runs.startOcr(current)
        } else {
            runJob = scope.launch { runner.extract(current) }
        }
    }

    // IX-F-07: OCR could only be stopped by leaving the page and discarding the draft. The page now
    // owns the stop, through the same app-scoped owner the audio page cancels, and the fallback job.
    fun cancelExtraction() {
        val id = activeId
        if (runs != null && id != null) {
            runs.cancel(id)
        } else {
            runJob?.cancel()
        }
        runJob = null
        info = R.string.lab_ocr_cancelled
    }

    LaunchedEffect(info) {
        if (info != null) {
            delay(CANCEL_NOTE_MILLIS)
            info = null
        }
    }

    PageScaffold(
        title = stringResource(R.string.lab_ocr_title),
        onBack = onBack,
        backContentDescription = stringResource(R.string.lab_back),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    start = LabPageRhythm.horizontal,
                    end = LabPageRhythm.horizontal,
                    top = LabPageRhythm.top,
                    bottom = LabPageRhythm.bottom,
                ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // After rotation the picked image (a Bitmap) is gone, but the run and its result are not:
            // the draft still drives the body, so the text is not lost with the composition.
            if (image == null && state is LabOcrUiState.Idle) {
                Text(
                    text = stringResource(R.string.lab_ocr_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { gallery.launch("image/*") }, enabled = !accepting) {
                        Text(stringResource(R.string.lab_ocr_pick_gallery))
                    }
                    OutlinedButton(onClick = ::capture, enabled = !accepting) {
                        Text(stringResource(R.string.lab_ocr_pick_camera))
                    }
                }
            } else {
                Preview(preview = preview)
                if (image != null && previewFailed) {
                    Text(
                        text = stringResource(R.string.lab_ocr_preview_failed),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.statusLiveRegion(),
                    )
                }
                when (val currentState = state) {
                    LabOcrUiState.Working -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.size(12.dp))
                            Text(
                                text = stringResource(R.string.lab_ocr_extracting),
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.statusLiveRegion(),
                            )
                        }
                        Text(
                            text = stringResource(
                                if (runs != null) R.string.lab_ocr_working_note_background else R.string.lab_ocr_working_note,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(onClick = ::cancelExtraction) {
                            Text(stringResource(R.string.lab_ocr_cancel))
                        }
                    }
                    is LabOcrUiState.Done -> {
                        val result = currentState
                        if (result.result.text.isEmpty()) {
                            Text(
                                text = stringResource(R.string.lab_ocr_empty_result),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.statusLiveRegion(),
                            )
                        } else {
                            LabResultEditor(
                                value = editorText,
                                onValueChange = { changed ->
                                    editorText = changed
                                    activeId?.let { id -> runs?.updateText(id, changed) }
                                },
                            )
                            LabResultActions(text = editorText, shareTitle = shareTitle)
                        }
                    }
                    LabOcrUiState.Idle -> {
                        Button(onClick = ::startExtraction) {
                            Text(stringResource(R.string.lab_ocr_extract))
                        }
                    }
                    is LabOcrUiState.Failed -> {
                        Text(
                            text = stringResource(
                                if (interrupted) R.string.lab_ocr_error_interrupted else failureMessage(currentState.failure),
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.statusLiveRegion(),
                        )
                        if (image != null) {
                            Button(onClick = ::startExtraction) {
                                Text(stringResource(R.string.lab_ocr_retry))
                            }
                        }
                    }
                }
                OutlinedButton(
                    onClick = {
                        // Back to the two source buttons; the failure text and the run state are cleared.
                        image = null
                        editorText = ""
                        notice = null
                        info = null
                        activeId = null
                        runJob?.cancel()
                        runJob = null
                        runner.reset()
                    },
                    enabled = state !is LabOcrUiState.Working,
                ) { Text(stringResource(R.string.lab_ocr_another)) }
            }
            if (packages != null && packageState != null) {
                OcrEngineSection(
                    state = packageState!!,
                    downloadBytes = packages.downloadBytes,
                    enabled = state !is LabOcrUiState.Working,
                    onInstall = packages::install,
                    onCancel = packages::cancel,
                    onRemove = packages::remove,
                    onOpenSource = {
                        runCatching { uriHandler.openUri(ArabicOcrNanoPackage.SOURCE_URL) }
                            .onFailure { notice = R.string.lab_ocr_engine_link_failed }
                    },
                )
            }
            notice?.let { message ->
                Text(
                    text = stringResource(message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    // P1-02: a failed pick or link is a new state, not decoration; speak it.
                    modifier = Modifier.statusLiveRegion(),
                )
            }
            info?.let { message ->
                Text(
                    text = stringResource(message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.statusLiveRegion(),
                )
            }
        }
    }
}

@Composable
private fun Preview(preview: Bitmap?) {
    val bitmap = preview
    if (bitmap == null) return
    Image(
        bitmap = bitmap.asImageBitmap(),
        contentDescription = stringResource(R.string.lab_ocr_preview),
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp)
            .clip(RoundedCornerShape(12.dp)),
    )
}



/**
 * The optional engine block (2.3.0): what is active, the one download, and the original sources.
 *
 * The copy never promises that Nano is more accurate: the package was measured on one clean reference
 * page (docs/84), so the page says it is tried first and that the user should still review the text.
 */
@Composable
private fun OcrEngineSection(
    state: LabOcrPackageState,
    downloadBytes: Long,
    enabled: Boolean,
    onInstall: () -> Unit,
    onCancel: () -> Unit,
    onRemove: () -> Unit,
    onOpenSource: () -> Unit,
) {
    // P1-02: install, removal and cancellation are terminal transitions of a long background
    // operation. A silent status word left a screen-reader user with no confirmation that the
    // engine had finished, been removed, or stopped downloading. Track the previous state so an
    // already-installed package is not announced again when the page opens.
    val installedText = stringResource(R.string.lab_ocr_engine_installed)
    val removedText = stringResource(R.string.lab_ocr_engine_removed)
    val cancelledText = stringResource(R.string.lab_ocr_engine_download_cancelled)
    val failureText = if (state is LabOcrPackageState.Failed) {
        stringResource(engineFailureMessage(state.failure))
    } else {
        ""
    }
    var previous by remember { mutableStateOf<LabOcrPackageState?>(null) }
    var spoken by remember { mutableStateOf<String?>(null) }
    // P2-I-10: a cancelled download used to keep its bytes silently and announce the resume fact
    // once; the ruled row now stays visible while the package is absent, so the reader can see that
    // the next attempt resumes. It speaks itself through LabNotice's AnnounceOnce.
    var cancelledVisible by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    LaunchedEffect(state) {
        val prior = previous
        previous = state
        cancelledVisible = LabOcrEngineNotices.showsResumeNotice(prior, state)
        spoken = when (LabOcrEngineNotices.notice(prior, state)) {
            LabOcrEngineNotice.INSTALLED -> installedText
            LabOcrEngineNotice.REMOVED -> removedText
            LabOcrEngineNotice.FAILED -> failureText
            null -> null
        }
    }
    spoken?.let { AnnounceOnce(it) }
    Text(
        text = stringResource(R.string.lab_ocr_engine_title),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.headingSemantics(),
    )
    when (state) {
        LabOcrPackageState.Absent -> {
            if (cancelledVisible) {
                LabNotice(text = cancelledText)
            }
            Text(
                text = stringResource(
                    R.string.lab_ocr_engine_absent,
                    SirrakFormat.megabytes(downloadBytes, decimals = 1),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // V-04: the optional 7.5 MB engine is setup, not the task's first step. A tonal action
            // leaves «اختيار صورة» as the page's only filled primary.
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = onInstall, enabled = enabled) {
                    Text(stringResource(R.string.lab_ocr_engine_download))
                }
                TextButton(onClick = onOpenSource) {
                    Text(stringResource(R.string.lab_ocr_engine_source))
                }
            }
        }
        is LabOcrPackageState.Downloading -> {
            val fraction = if (state.totalBytes > 0L) {
                state.bytesDownloaded.toFloat() / state.totalBytes.toFloat()
            } else 0f
            LinearProgressIndicator(
                progress = { fraction.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
            )
            // P1-01: the percentage changes many times a second. Making it a live region queued a
            // TalkBack announcement per percent; the phase is the live node now, and the visual
            // percentage (plus the progress bar's own range) carries the detail without speech.
            Text(
                text = stringResource(R.string.lab_ocr_engine_downloading_phase),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.statusLiveRegion(),
            )
            Text(
                // P2-07: the percent is built by SirrakFormat (ASCII digits, ASCII "%").
                text = stringResource(
                    R.string.lab_ocr_engine_downloading,
                    SirrakFormat.percent(fraction.coerceIn(0f, 1f), decimals = 0),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = onCancel) {
                Text(stringResource(R.string.lab_ocr_engine_cancel))
            }
        }
        is LabOcrPackageState.Verifying -> {
            Text(
                text = stringResource(R.string.lab_ocr_engine_verifying),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.statusLiveRegion(),
            )
            // P2-I-10: the files are already on disk; cancelling keeps them for the next attempt.
            TextButton(onClick = onCancel) {
                Text(stringResource(R.string.lab_ocr_engine_cancel))
            }
        }
        LabOcrPackageState.Installed -> {
            Text(
                text = stringResource(R.string.lab_ocr_engine_installed),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onOpenSource) {
                    Text(stringResource(R.string.lab_ocr_engine_source))
                }
                // P2-I-10: removing the downloaded package is confirmed, with its size, instead of
                // happening on one tap.
                TextButton(onClick = { confirmRemove = true }, enabled = enabled) {
                    Text(stringResource(R.string.lab_ocr_engine_remove))
                }
            }
        }
        is LabOcrPackageState.Failed -> {
            Text(
                text = stringResource(engineFailureMessage(state.failure)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.statusLiveRegion(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = onInstall, enabled = enabled) {
                    Text(stringResource(R.string.lab_ocr_engine_retry))
                }
                TextButton(onClick = onOpenSource) {
                    Text(stringResource(R.string.lab_ocr_engine_source))
                }
            }
        }
    }
    Text(
        text = stringResource(R.string.lab_ocr_engine_licence),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text(stringResource(R.string.lab_ocr_engine_remove_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.lab_ocr_engine_remove_body,
                        SirrakFormat.megabytes(downloadBytes, decimals = 1),
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmRemove = false
                    onRemove()
                }) { Text(stringResource(R.string.lab_ocr_engine_remove_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemove = false }) {
                    Text(stringResource(R.string.lab_ocr_engine_remove_keep))
                }
            },
        )
    }
}

private fun engineFailureMessage(failure: LabOcrPackageFailure): Int = when (failure) {
    LabOcrPackageFailure.OFFLINE -> R.string.lab_ocr_engine_failed_offline
    LabOcrPackageFailure.NETWORK -> R.string.lab_ocr_engine_failed_network
    LabOcrPackageFailure.STORAGE -> R.string.lab_ocr_engine_failed_storage
    LabOcrPackageFailure.CHECKSUM -> R.string.lab_ocr_engine_failed_checksum
}

private fun failureMessage(failure: LabOcrFailure): Int = when (failure) {
    LabOcrFailure.MODEL_MISSING -> R.string.lab_ocr_error_model
    LabOcrFailure.IMAGE_UNREADABLE -> R.string.lab_ocr_error_image
    LabOcrFailure.OUT_OF_MEMORY -> R.string.lab_ocr_error_memory
    LabOcrFailure.ENGINE_FAILED -> R.string.lab_ocr_error_engine
    LabOcrFailure.PROCESS_LOST -> R.string.lab_ocr_error_process_lost
}

private fun decodePreview(bytes: ByteArray): Bitmap? = try {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (bounds.outWidth > 0 && maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= PREVIEW_MAX_SIDE) {
        sample *= 2
    }
    BitmapFactory.decodeByteArray(
        bytes,
        0,
        bytes.size,
        BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        },
    )
} catch (ignored: Throwable) {
    null
}


private const val PREVIEW_MAX_SIDE = 1600
private const val CANCEL_NOTE_MILLIS = 4_000L
private const val CAPTURE_DIRECTORY = "captures"
private const val FILE_PROVIDER_SUFFIX = ".fileprovider"