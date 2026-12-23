package app.sirrak.feature.lab

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sirrak.core.design.AnnounceOnce
import app.sirrak.core.design.PageScaffold
import app.sirrak.core.design.SirrakFormat
import app.sirrak.core.lab.LabAudioAvailability
import app.sirrak.core.lab.LabAudioFailure
import app.sirrak.core.lab.LabAudioLimits
import app.sirrak.core.lab.LabAudioPhase
import app.sirrak.core.lab.LabAudioResult
import app.sirrak.core.lab.LabAudioService
import app.sirrak.core.lab.LabDraft
import app.sirrak.core.lab.LabDraftKind
import app.sirrak.core.lab.LabDraftStatus
import app.sirrak.core.lab.LabRunService
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * The audio-file task page (docs/69 §10.4): pick one saved recording, transcribe it on the device in 20 s
 * windows, edit the result, copy or share it. The chunk line says "part i of n", never a percentage; the
 * decode phase is indeterminate because the decoder reports no progress. The picked file is never copied
 * or kept.
 */
@Composable
fun LabAudioScreen(
    service: LabAudioService,
    onBack: () -> Unit,
    // Speech weights are installed in Settings > Voice, not in the Library (2.2.1, defect F-01).
    onOpenSpeechSettings: () -> Unit,
    modifier: Modifier = Modifier,
    // 2.2.5 (J-P0-2): the shipped Lab passes its app-scoped owner; a page composed alone by a test
    // keeps the page-scoped runner below.
    runs: LabRunService? = null,
    // Device-test seam: the system picker is a separate activity, so a test hands the page a URI directly.
    initialUri: String? = null,
    initialName: String? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val runner = remember(service) { LabAudioRunner(service) }
    val runnerState by runner.state.collectAsStateWithLifecycle()
    var activeId by rememberSaveable { mutableStateOf<String?>(null) }
    val emptyDrafts = remember { MutableStateFlow<List<LabDraft>>(emptyList()) }
    val liveDrafts by (runs?.drafts ?: emptyDrafts).collectAsStateWithLifecycle()
    val activeDraft = activeId?.let { id -> liveDrafts.firstOrNull { it.id == id } }
    val state: LabAudioUiState = when {
        runs == null -> runnerState
        activeDraft == null -> LabAudioUiState.Idle
        activeDraft.status == LabDraftStatus.RUNNING -> LabAudioUiState.Working(LabAudioPhase.TRANSCRIBING)
        activeDraft.status == LabDraftStatus.DONE -> LabAudioUiState.Done(
            LabAudioResult.Done(activeDraft.text, chunks = 0, durationMs = 0L),
        )
        activeDraft.status == LabDraftStatus.INTERRUPTED ||
            activeDraft.status == LabDraftStatus.CANCELLED -> LabAudioUiState.Cancelled
        else -> LabAudioUiState.Failed(
            LabAudioFailure.entries.firstOrNull { it.id == activeDraft.failureId } ?: LabAudioFailure.FAILED,
        )
    }
    // SC-N-08: availability used to be one snapshot per composition, so a speech model installed
    // while the page was open (Settings sits on top of it) never reached the card. Re-read on resume,
    // the same pattern the Library uses for a system setting.
    var availability by remember(service) { mutableStateOf(service.availability()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, service) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                availability = service.availability()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val shareTitle = stringResource(R.string.lab_audio_share_title)

    var uri by remember { mutableStateOf(initialUri) }
    var displayName by remember { mutableStateOf(initialName) }
    var editorText by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf<Int?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    // F-02: cancellation now has an immediate, visible state instead of a button that looks idle.
    var cancelling by remember { mutableStateOf(false) }
    // P0-2: a running transcription must not disappear on system back without a word.
    var leaveConfirm by remember { mutableStateOf(false) }
    val working = state is LabAudioUiState.Working

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { picked ->
        if (picked == null) return@rememberLauncherForActivityResult
        uri = picked.toString()
        displayName = displayNameOf(context, picked) ?: picked.lastPathSegment
        editorText = ""
        notice = null
        activeId = null
        runner.reset()
    }

    // P1-I-1 / P2-I-9: reopening the page attaches to the live audio run, and with no run live it
    // reopens the newest stored finished transcription in the editor (with its file name and text).
    LaunchedEffect(runs, liveDrafts, activeId) {
        if (runs != null && activeId == null) {
            val attach = LabAttachRules.attach(liveDrafts, setOf(LabDraftKind.AUDIO), LabDraftKind.AUDIO)
            if (attach != null) {
                activeId = attach.id
                if (uri == null) {
                    val source = attach.source
                    if (source != null) {
                        uri = source
                        displayName = displayNameOf(context, Uri.parse(source))
                            ?: Uri.parse(source).lastPathSegment
                            ?: source
                    }
                }
            }
        }
    }

    LaunchedEffect(state) {
        if (state !is LabAudioUiState.Working) cancelling = false
        val done = state as? LabAudioUiState.Done ?: return@LaunchedEffect
        editorText = done.result.text
    }

    fun start() {
        val current = uri ?: return
        notice = null
        if (runs != null) {
            activeId = runs.startAudio(current)
        } else {
            job = scope.launch { runner.transcribe(current) }
        }
    }

    fun cancel() {
        if (cancelling) return
        cancelling = true
        if (runs != null) {
            activeId?.let { id -> runs.cancel(id) }
        } else {
            job?.cancel()
        }
    }

    fun anotherFile() {
        cancel()
        uri = null
        displayName = null
        editorText = ""
        notice = null
        activeId = null
        runner.reset()
    }

    // a11y P1-02: the page's state changes were silent to TalkBack. One polite announcement per
    // phase change, through the same shared primitive chat and voice use.
    val announcement = when (val current = state) {
        is LabAudioUiState.Working -> stringResource(
            if (current.phase == LabAudioPhase.DECODING) R.string.lab_audio_decoding else R.string.lab_audio_transcribing,
        )
        is LabAudioUiState.Done -> stringResource(R.string.lab_audio_announce_done)
        is LabAudioUiState.Failed -> stringResource(failureMessage(current.failure))
        LabAudioUiState.Cancelled -> stringResource(R.string.lab_audio_cancelled)
        LabAudioUiState.Idle -> null
    }
    announcement?.let { AnnounceOnce(it) }

    // P0-2: the system back gesture and the page's own back button both meet the same guard.
    // P0-2 kept the leave guard: it no longer protects the run from being lost (the app scope does
    // that), but leaving a ten-minute job is still a decision the reader should confirm.
    BackHandler(enabled = working) { leaveConfirm = true }

    PageScaffold(
        title = stringResource(R.string.lab_audio_title),
        onBack = {
            if (working && runs != null) {
                // Leaving is safe with an app-scoped run, but the reader still hears that it continues.
                leaveConfirm = true
            } else if (working) {
                leaveConfirm = true
            } else {
                onBack()
            }
        },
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
            when (availability) {
                LabAudioAvailability.MissingModel -> {
                    Text(
                        text = stringResource(R.string.lab_audio_need_model),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Button(onClick = onOpenSpeechSettings) {
                        Text(stringResource(R.string.lab_audio_open_settings))
                    }
                }
                LabAudioAvailability.MissingEngine -> Text(
                    text = stringResource(R.string.lab_audio_engine_missing),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                LabAudioAvailability.Ready -> {
                    if (uri == null || displayName == null) {
                        Text(
                            text = stringResource(R.string.lab_audio_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(onClick = { picker.launch(arrayOf("audio/*")) }) {
                            Text(stringResource(R.string.lab_audio_pick))
                        }
                        Text(
                            // P2-07: limits go through SirrakFormat, so the digits stay ASCII.
                            text = stringResource(
                                R.string.lab_audio_limits,
                                SirrakFormat.count(LabAudioLimits.MAX_DURATION_MS / 60_000L),
                                SirrakFormat.count(LabAudioLimits.MAX_BYTES / (1024L * 1024L)),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        SelectedFile(name = displayName.orEmpty())
                        when (val current = state) {
                            LabAudioUiState.Idle -> {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(onClick = ::start) {
                                        Text(stringResource(R.string.lab_audio_transcribe))
                                    }
                                    OutlinedButton(onClick = { picker.launch(arrayOf("audio/*")) }) {
                                        Text(stringResource(R.string.lab_audio_pick_another))
                                    }
                                }
                            }
                            is LabAudioUiState.Working -> {
                                if (runs != null) {
                                    WorkingLine(stringResource(R.string.lab_audio_transcribing))
                                    Text(
                                        text = stringResource(R.string.lab_audio_working_background),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                } else if (current.phase == LabAudioPhase.DECODING) {
                                    WorkingLine(stringResource(R.string.lab_audio_decoding))
                                } else if (current.total <= 0) {
                                    // The first window takes seconds on a phone; before it lands there is no
                                    // denominator yet, so the line stays indeterminate instead of saying "1 of 0".
                                    WorkingLine(stringResource(R.string.lab_audio_transcribing))
                                } else {
                                    Text(
                                        text = stringResource(
                                            R.string.lab_audio_chunk_progress,
                                            SirrakFormat.count(current.done.toLong()),
                                            SirrakFormat.count(current.total.toLong()),
                                        ),
                                        style = MaterialTheme.typography.bodyLarge,
                                    )
                                    LinearProgressIndicator(
                                        progress = { current.done.toFloat() / current.total.toFloat() },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                OutlinedButton(onClick = ::cancel, enabled = !cancelling) {
                                    Text(
                                        stringResource(
                                            if (cancelling) R.string.lab_audio_cancelling else R.string.lab_audio_cancel,
                                        ),
                                    )
                                }
                            }
                            is LabAudioUiState.Done -> {
                                LabResultEditor(
                                    value = editorText,
                                    onValueChange = { changed ->
                                        editorText = changed
                                        activeId?.let { id -> runs?.updateText(id, changed) }
                                    },
                                )
                                Text(
                                    text = stringResource(R.string.lab_audio_result_note),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                LabResultActions(text = editorText, shareTitle = shareTitle)
                                OutlinedButton(onClick = ::anotherFile) {
                                    Text(stringResource(R.string.lab_audio_another))
                                }
                            }
                            is LabAudioUiState.Failed -> {
                                Text(
                                    text = stringResource(failureMessage(current.failure)),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(onClick = ::start) {
                                        Text(stringResource(R.string.lab_audio_retry))
                                    }
                                    OutlinedButton(onClick = ::anotherFile) {
                                        Text(stringResource(R.string.lab_audio_another))
                                    }
                                }
                            }
                            LabAudioUiState.Cancelled -> {
                                Text(
                                    text = stringResource(R.string.lab_audio_cancelled),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(onClick = ::start) {
                                        Text(stringResource(R.string.lab_audio_retry))
                                    }
                                    OutlinedButton(onClick = ::anotherFile) {
                                        Text(stringResource(R.string.lab_audio_another))
                                    }
                                }
                            }
                        }
                    }
                }
            }
            notice?.let { message ->
                Text(
                    text = stringResource(message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }

    if (leaveConfirm) {
        AlertDialog(
            onDismissRequest = { leaveConfirm = false },
            title = {
                Text(
                    stringResource(
                        if (runs != null) R.string.lab_audio_leave_background_title else R.string.lab_audio_leave_title,
                    ),
                )
            },
            text = {
                Text(
                    stringResource(
                        if (runs != null) R.string.lab_audio_leave_background_body else R.string.lab_audio_leave_body,
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    // Only the page-scoped fallback cancels here; the app-scoped run keeps going.
                    if (runs == null) {
                        job?.cancel()
                        job = null
                    }
                    leaveConfirm = false
                    onBack()
                }) {
                    Text(
                        stringResource(
                            if (runs != null) {
                                R.string.lab_audio_leave_background_confirm
                            } else {
                                R.string.lab_audio_leave_confirm
                            },
                        ),
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { leaveConfirm = false }) {
                    Text(
                        stringResource(
                            if (runs != null) R.string.lab_audio_leave_background_keep else R.string.lab_audio_leave_keep,
                        ),
                    )
                }
            },
        )
    }
}

@Composable
private fun WorkingLine(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        Spacer(Modifier.size(12.dp))
        Text(text = text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun SelectedFile(name: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = stringResource(R.string.lab_audio_selected),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = name,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

private fun failureMessage(failure: LabAudioFailure): Int = when (failure) {
    LabAudioFailure.UNSUPPORTED -> R.string.lab_audio_error_unsupported
    LabAudioFailure.TOO_LONG -> R.string.lab_audio_error_too_long
    LabAudioFailure.TOO_LARGE -> R.string.lab_audio_error_too_large
    LabAudioFailure.DECODE_FAILED -> R.string.lab_audio_error_decode
    LabAudioFailure.NO_SPEECH -> R.string.lab_audio_error_no_speech
    LabAudioFailure.FAILED -> R.string.lab_audio_error_failed
    LabAudioFailure.CANCELLED -> R.string.lab_audio_cancelled
}

private fun displayNameOf(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (!cursor.moveToFirst()) {
            null
        } else {
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index < 0 || cursor.isNull(index)) null else cursor.getString(index)
        }
    }
}.getOrNull()
