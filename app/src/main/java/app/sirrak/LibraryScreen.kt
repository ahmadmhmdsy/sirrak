package app.sirrak

import android.Manifest
import android.content.Context
import androidx.compose.ui.platform.LocalContext
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sirrak.core.design.PillTone
import app.sirrak.core.design.ReadingColumn
import app.sirrak.core.design.ScreenHeader
import app.sirrak.core.design.SettingsDivider
import app.sirrak.core.design.SettingsNote
import app.sirrak.core.design.SettingsRow
import app.sirrak.core.design.SettingsSection
import app.sirrak.core.design.SirrakFormat
import app.sirrak.core.design.bidiIsolated
import app.sirrak.core.design.headingSemantics
import app.sirrak.core.design.StatusPill
import app.sirrak.core.models.AndroidDeviceProbe
import app.sirrak.core.models.CatalogueEntry
import app.sirrak.core.models.DeviceCapacity
import app.sirrak.core.models.DownloadPhase
import app.sirrak.core.models.DownloadProgress
import app.sirrak.core.models.DownloadReasons
import app.sirrak.core.models.DownloadTask
import app.sirrak.core.models.DownloadTaskPhase
import app.sirrak.core.models.EnqueueResult
import app.sirrak.core.models.FitReasons
import app.sirrak.core.models.FitStatus
import app.sirrak.core.models.FitVerdict
import app.sirrak.core.models.ModelCatalogueProvider
import app.sirrak.core.models.ModelQuality
import app.sirrak.core.models.ModelFitEngine
import app.sirrak.core.rag.RagService
import app.sirrak.core.runtime.AppNavigator
import app.sirrak.core.runtime.EngineStatus
import app.sirrak.core.runtime.InferenceEngine
import app.sirrak.core.runtime.InstalledModel
import app.sirrak.core.runtime.ModelStore
import app.sirrak.core.runtime.PageIds
import app.sirrak.downloads.DownloadBridge
import app.sirrak.downloads.DownloadEta
import app.sirrak.downloads.StartOutcome
import app.sirrak.media.MediaLibrary
import java.io.IOException
import kotlinx.coroutines.delay
import java.util.Locale
import kotlinx.coroutines.launch

/**
 * C4 rows 6+10 (docs/50 §7.3): the one sentence a start attempt produces. A start and a queue event
 * are different outcomes even when the bridge reports both through [StartOutcome.Busy]: enqueue pumps
 * the queue itself, so on an approved network the row this tap asked for already owns the slot when the
 * caller re-checks it, and Busy then names that same row. Only a different active row means the request
 * really waits in the queue. Plain data, so the decision is covered by a JVM test.
 */
internal sealed interface StartReport {
    data class Started(val onMeteredNetwork: Boolean) : StartReport
    data class Queued(val task: DownloadTask) : StartReport
    data class NeedsConsent(val task: DownloadTask) : StartReport

    /**
     * SI-P0-1: a policy (currently offline-only) refused before any byte moved. The row is still QUEUED;
     * the sentence names the policy instead of leaving the tap silent.
     */
    data class Blocked(val reason: String) : StartReport
    data object None : StartReport
}

/** Maps one [StartOutcome] plus the queue state read after it to what the screen must say. */
internal fun classifyStartOutcome(
    outcome: StartOutcome,
    activeTask: DownloadTask?,
    metered: Boolean,
): StartReport = when (outcome) {
    is StartOutcome.Started -> StartReport.Started(outcome.onMeteredNetwork)
    is StartOutcome.MeteredNeedsConsent -> StartReport.NeedsConsent(outcome.task)
    is StartOutcome.Busy -> {
        val slotOwner = activeTask
        val thisRowIsRunning = slotOwner != null &&
            slotOwner.id == outcome.task.id &&
            (slotOwner.phase == DownloadTaskPhase.ACTIVE || slotOwner.phase == DownloadTaskPhase.VERIFYING)
        if (thisRowIsRunning) {
            // The pump already handed this row the free slot: that is a start with the real network,
            // never a "another download is running" queue notice.
            StartReport.Started(onMeteredNetwork = metered)
        } else {
            StartReport.Queued(outcome.task)
        }
    }

    is StartOutcome.Blocked -> StartReport.Blocked(outcome.reason)
    is StartOutcome.NotQueued, is StartOutcome.Failed -> StartReport.None
}

/**
 * C4 row 6 (docs/50 §7.3): the «another download is running» sentence describes a queue state, not the
 * past, so it must disappear with the state it describes instead of staying until the next request.
 * Plain state rather than a composable, so the clearing rule is covered by a JVM test.
 */
internal class QueuedDownloadNotice {
    var message: String? by mutableStateOf(null)
        private set
    private var blockedBy: String? = null

    /** The request was queued behind the transfer that [activeTaskId] owns. */
    fun show(text: String, activeTaskId: String?) {
        message = text
        blockedBy = activeTaskId
    }

    /**
     * Re-reads the queue: the note is spent once the transfer it named is no longer the active one (the
     * hand-off started it, or it failed or was cancelled) or the queue is empty. Returns true when this
     * call cleared it.
     */
    fun onQueueChanged(activeTaskId: String?, queuedCount: Int): Boolean {
        if (message == null) return false
        val activeChanged = activeTaskId != blockedBy
        val idle = activeTaskId == null && queuedCount == 0
        if (!activeChanged && !idle) return false
        clear()
        return true
    }

    fun clear() {
        message = null
        blockedBy = null
    }
}

/**
 * The Library is the app's device shelf, split into three segments the review asked for:
 * النماذج (models), التنزيلات (downloads) and الوسائط (media). The models segment is built from the
 * store and the catalogue, never from the fake reference cards; every card states an honest fit
 * verdict computed on this device right now.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    context: Context,
    store: ModelStore,
    engine: InferenceEngine,
    catalogue: ModelCatalogueProvider,
    bridge: DownloadBridge,
    adoption: ModelAdoptionCoordinator,
    fitEngine: ModelFitEngine,
    timingStore: ModelTimingStore,
    probe: AndroidDeviceProbe,
    rag: RagService? = null,
    navigator: AppNavigator,
    // A one-shot request from another surface to open a named segment; null means "remember only".
    segmentRequest: LibrarySegmentRequest? = null,
    hasHuggingFaceSearch: Boolean = false,
    // P5: the media shelf. Nullable so a composition that cannot build it (or a preview) still shows
    // an honest fallback instead of a screen that claims a feature it does not have.
    media: MediaLibrary? = null,
) {
    val installed by store.models.collectAsStateWithLifecycle()
    val selected by store.selected.collectAsStateWithLifecycle()
    val status by engine.status.collectAsStateWithLifecycle()
    // The persisted queue, not the downloader's transient snapshot, is what the shelf renders: a row
    // survives process death and a second request shows up as a row instead of being dropped.
    val tasks by bridge.tasks().collectAsStateWithLifecycle()
    // M3a 3.4: the row and chip show a measured speed/ETA. The downloader emits every ~120-250 ms,
    // which is unreadable as text and would recompose the running row several times a second, so this
    // samples the live snapshot once a second. The line's own height is reserved where it is drawn,
    // so a tick changes text only and can never resize a row.
    // Lint forbids reading a StateFlow's value in composition, so the producer starts from null and
    // fills the first sample itself; the loop's first pass runs immediately.
    val liveProgress by produceState<DownloadProgress?>(
        initialValue = null,
        key1 = bridge,
    ) {
        while (true) {
            value = bridge.progress.value
            delay(1_000)
        }
    }
    val adoptionEvent by adoption.events.collectAsStateWithLifecycle()
    // docs/58 W2: one summary map for every card. It is derived from the persisted records so a
    // measurement made on the model page reaches the shelf without a second source of truth.
    val timingRecords by timingStore.timings.collectAsStateWithLifecycle()
    val timingSummaries = remember(timingRecords) {
        val now = System.currentTimeMillis()
        val device = ModelTimingStore.deviceLabel()
        timingRecords.mapValues { (_, record) ->
            ModelTimingMath.summarize(record, now, device)
        }
    }
    // Memory changes while the screen is open; re-measuring when the queue changes phase is cheap and
    // keeps the verdict honest instead of freezing the boot-time snapshot.
    val queueKey = tasks.map { task -> task.id + ":" + task.phase }
    val capacity: DeviceCapacity = remember(queueKey) { probe.capacity() }
    val entries = remember(catalogue) { catalogue.catalogue().models }
    // AC-5/M4: the segment opens on a model this device can actually run, not on the first asset row.
    val catalogueOrder = remember(entries, capacity, fitEngine) {
        fitFirstCatalogue(entries, capacity, fitEngine)
    }

    var segment by rememberSaveable { mutableIntStateOf(0) }
    // Another surface asked for a segment (Hugging Face repo -> "show downloads"): consume the
    // request once, so a later plain tab switch never re-opens a stale segment.
    val requestedSegment = segmentRequest?.requested
    LaunchedEffect(requestedSegment) {
        if (requestedSegment != null) {
            segment = requestedSegment
            segmentRequest?.take()
        }
    }
    var importing by remember { mutableStateOf(false) }
    var importFailed by remember { mutableStateOf(false) }
    // AC-6/M5: one labelled entry, explained before the system picker takes over.
    var showImportSheet by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<InstalledModel?>(null) }
    // 2.2.1 (F-04): cancel destroys the resume point, so it asks first and says what pause would keep.
    var pendingCancel by remember { mutableStateOf<DownloadTask?>(null) }
    var meteredTask by remember { mutableStateOf<DownloadTask?>(null) }
    var tightEntry by remember { mutableStateOf<CatalogueEntry?>(null) }
    // B5: the lighter entries offered from a "won't run" card, instead of a dead disabled button.
    var smallerEntry by remember { mutableStateOf<CatalogueEntry?>(null) }
    var enqueueProblem by remember { mutableStateOf<String?>(null) }
    var startNote by remember { mutableStateOf<String?>(null) }
    // C4 row 6: the queued-request note is derived queue state, never a sticky sentence.
    val queuedNotice = remember { QueuedDownloadNotice() }
    // C4 row 8: a delete that could not unlink the file leaves the model installed; say so instead of
    // letting the card vanish from the models list while the file stays on the device.
    var deleteFailed by remember { mutableStateOf<String?>(null) }
    var notificationAsked by rememberSaveable { mutableStateOf(false) }
    var pendingTransfer by remember { mutableStateOf<(() -> Unit)?>(null) }
    val restoreProblems by bridge.restoreProblems().collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    // C5 copy leak: the plugin graph hands this screen the *application* context, whose resources
    // follow the device locale, not the in-app language. Snackbar strings must come from the
    // composition-local (activity) context so an Arabic UI never shows an English sentence.
    val uiContext = LocalContext.current
    // docs/58 W6: the pre-download line uses this connection's own downstream estimate (Android's
    // capability figure), never a device or model claim. Null stays null: no number is invented.
    val connectionBytesPerSecond = remember(context) { downstreamBytesPerSecond(context) }
    // 2.1.0: one answer for the progress channel, the result channel and the app-wide switch. A
    // denied Android 13 grant, the system switch or a blocked channel all mean the same thing to the
    // reader: no download alert outside the app. Refresh on resume because the repair lives in system
    // settings, and the 2026-12-10 report shows a silent denial looked like a broken download.
    var notificationsOff by remember { mutableStateOf(!DownloadNotifications.enabled(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationsOff = !DownloadNotifications.enabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        importing = true
        importFailed = false
        scope.launch {
            val name = queryDisplayName(context, uri) ?: "model.gguf"
            // AC-6: the picker is typed, but a provider may still return a file picked from "All
            // files"; refuse a name that cannot be a GGUF before copying a byte of it.
            if (!isGgufFileName(name)) {
                importing = false
                importFailed = true
                return@launch
            }
            val result = store.import(name) {
                context.contentResolver.openInputStream(uri) ?: throw IOException("cannot open $uri")
            }
            importing = false
            importFailed = result.isFailure
        }
    }

    // P1-23: Android 13+ hides the foreground service's progress notification until
    // POST_NOTIFICATIONS is granted, and the old request was made from a helper that silently
    // returned when it found no Activity. Asking from this Activity at the tap that queues the
    // transfer puts the system dialog before the service starts; the transfer itself does not depend
    // on the answer, and the in-app chip below the header keeps progress visible when it is denied.
    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        notificationAsked = true
        notificationsOff = !DownloadNotifications.enabled(context)
        val transfer = pendingTransfer
        pendingTransfer = null
        transfer?.invoke()
    }

    fun withNotificationPermission(action: () -> Unit) {
        val needsAsk = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !notificationAsked &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        if (!needsAsk) {
            action()
            return
        }
        pendingTransfer = action
        runCatching { notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
            .onFailure {
                pendingTransfer = null
                action()
            }
    }

    fun reportStart(outcome: StartOutcome) {
        // Read the queue after the attempt: enqueue pumps, so the row this tap targeted may already be
        // the active one and its Busy outcome is a start, not a queue event (C4 rows 6+10).
        when (val report = classifyStartOutcome(outcome, bridge.active(), bridge.metered())) {
            is StartReport.Started -> {
                val started = uiContext.getString(
                    if (report.onMeteredNetwork) {
                        R.string.library_download_started_metered
                    } else {
                        R.string.library_download_started_wifi
                    },
                )
                // 2.1.0: the start sentence never promises a notification the system will drop.
                startNote = if (notificationsOff) {
                    started + " " + uiContext.getString(R.string.library_download_started_in_app_only)
                } else {
                    started
                }
            }

            is StartReport.NeedsConsent -> meteredTask = report.task
            is StartReport.Blocked -> startNote = uiContext.getString(
                if (report.reason == DownloadReasons.OFFLINE_MODE) {
                    R.string.download_reason_offline
                } else {
                    R.string.library_download_busy
                },
            )
            is StartReport.Queued -> {
                // C4 rows 6+10: the request is in the queue and the hand-off starts it by itself; the
                // sentence says that and expires with the queue state it describes.
                queuedNotice.show(
                    uiContext.getString(R.string.library_download_busy),
                    bridge.active()?.id,
                )
            }
            StartReport.None -> Unit
        }
    }

    fun attemptStart(task: DownloadTask) {
        if (task.phase != DownloadTaskPhase.QUEUED) return
        reportStart(bridge.startWithOutcome(task.id, allowMetered = false))
    }

    fun enqueueAndStart(entry: CatalogueEntry) {
        enqueueProblem = null
        startNote = null
        queuedNotice.clear()
        when (val result = bridge.enqueue(entry)) {
            is EnqueueResult.Added -> attemptStart(result.task)
            is EnqueueResult.Duplicate -> attemptStart(result.task)
            is EnqueueResult.AlreadyInstalled -> Unit
            is EnqueueResult.Invalid -> enqueueProblem = result.code
        }
    }

    /**
     * P1-14: queue first, then let the transfer decide whether it may start. There is no network
     * snapshot taken before the consent dialog any more: a metered connection answers
     * [StartOutcome.MeteredNeedsConsent], the dialog asks, and the confirmation starts through the
     * same outcome, so "started on mobile data" is what really happened.
     */
    fun start(entry: CatalogueEntry) {
        withNotificationPermission {
            val verdict = catalogueVerdict(entry, fitEngine, capacity)
            if (verdict.status == FitStatus.TIGHT) {
                tightEntry = entry
            } else {
                enqueueAndStart(entry)
            }
        }
    }

    fun pauseTask() {
        bridge.active()?.let { task -> bridge.pause(task.id) }
    }

    fun resumeTask() {
        bridge.active()?.let { task -> bridge.resume(task.id) }
    }

    fun cancelTask() {
        bridge.active()?.let { task -> bridge.cancel(task.id) }
    }

    fun startQueued(task: DownloadTask) {
        withNotificationPermission {
            enqueueProblem = null
            startNote = null
            queuedNotice.clear()
            reportStart(bridge.startWithOutcome(task.id, allowMetered = false))
        }
    }

    /**
     * 2.1.0: retry is a start attempt, not a queue edit. Before this it only re-queued and pumped, so
     * on the default Wi-Fi-only policy a retry on mobile data changed nothing, said nothing and posted
     * nothing - the exact 2026-12-10 report. Routing it through [reportStart] gives every outcome a
     * visible sentence: started, waiting for the other transfer, or the metered consent question.
     */
    fun retryTask(id: String) {
        withNotificationPermission {
            enqueueProblem = null
            startNote = null
            queuedNotice.clear()
            if (!bridge.retry(id)) {
                startNote = uiContext.getString(R.string.library_download_retry_failed)
                return@withNotificationPermission
            }
            reportStart(bridge.startWithOutcome(id, allowMetered = false))
        }
    }

    /** The same rule as [retryTask]: resuming a paused transfer asks before it can spend data. */
    fun resumeTask(id: String) {
        withNotificationPermission {
            enqueueProblem = null
            startNote = null
            queuedNotice.clear()
            if (!bridge.resume(id)) {
                startNote = uiContext.getString(R.string.library_download_retry_failed)
                return@withNotificationPermission
            }
            reportStart(bridge.startWithOutcome(id, allowMetered = false))
        }
    }

    LaunchedEffect(startNote) {
        if (startNote != null) {
            delay(4_000)
            startNote = null
        }
    }

    // C4 row 6: the sentence must not outlive the condition it describes. The timer only bounds how
    // long it stays on screen; the queue check below is what makes it true.
    LaunchedEffect(queuedNotice.message) {
        if (queuedNotice.message != null) {
            delay(4_000)
            queuedNotice.clear()
        }
    }

    // C4 row 6: the hand-off starting, failing or being cancelled all move the active transfer away
    // from the one the note named, and every one of those transitions changes the queue signature.
    LaunchedEffect(queueKey) {
        queuedNotice.onQueueChanged(
            activeTaskId = tasks.firstOrNull {
                it.phase == DownloadTaskPhase.ACTIVE || it.phase == DownloadTaskPhase.VERIFYING
            }?.id,
            queuedCount = tasks.count { it.phase == DownloadTaskPhase.QUEUED },
        )
    }

    // P1-23: the in-app face of a running transfer. It stays here across all three segments so a
    // download is visible without the notification, and tapping it is the way to that row.
    val activeDownload = tasks.firstOrNull {
        it.phase == DownloadTaskPhase.ACTIVE || it.phase == DownloadTaskPhase.VERIFYING
    }

    ReadingColumn {
        ScreenHeader(title = stringResource(R.string.library_title))
        activeDownload?.let { task ->
            Column(Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
                ActiveDownloadChip(task = task, progress = liveProgress, onClick = { segment = 1 })
                // W6 denied path: with the notification refused the chip above is the only progress
                // surface, and this sentence says so instead of leaving the user with a silent download.
                if (notificationsOff) {
                    Text(
                        text = stringResource(R.string.library_download_notifications_off),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
        Column(Modifier.padding(horizontal = 20.dp)) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf(
                    R.string.library_segment_models,
                    R.string.library_segment_downloads,
                    R.string.library_segment_media,
                ).forEachIndexed { index, labelRes ->
                    SegmentedButton(
                        selected = segment == index,
                        onClick = { segment = index },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = 3),
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            activeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            inactiveContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    ) {
                        Text(
                            text = stringResource(labelRes),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        // 2.1.0: the tap outcome is pinned above the scroll surface, not inserted as the list's first
        // item. A model card is often below the fold, and the 2026-12-10 report was exactly "I tapped
        // and the page said nothing" because the old note lived at the top of the scrolled list.
        startNote?.let { note ->
            SettingsNote(note, Modifier.padding(horizontal = 4.dp))
        }
        enqueueProblem?.let { code ->
            SettingsNote(stringResource(R.string.library_queue_rejected, code), Modifier.padding(horizontal = 4.dp))
        }
        Spacer(Modifier.height(12.dp))
        // C1-O1/P2: one lazy scroll surface. Every row below is its own stable-keyed item, so a long
        // installed or queue list composes only what is on screen; the header and the segmented control
        // stay where they were, and the items keep the exact order and spacing of the old eager column.
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            contentPadding = PaddingValues(bottom = 28.dp),
        ) {
            // 2.1.0: before anything else, say when Android is dropping every download alert and
            // offer the only repair an app may offer. Shown only once there is a download to care
            // about, so a fresh install is not nagged before its first model.
            if (notificationsOff && tasks.isNotEmpty()) {
                item(key = "banner:notifications-off") {
                    Column {
                        NotificationsOffCard(
                            onOpenSettings = { DownloadNotifications.openSettings(uiContext) },
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }
            adoptionEvent?.let { event ->
                item(key = "banner:adoption") {
                    Column {
                        AdoptionBanner(event = event, onDismiss = adoption::dismiss)
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }
            // P1-16: a queue file that could not be read must never look like "nothing was ever
            // downloaded". The warning names what was lost, says the files on disk are untouched and
            // offers the one repair the app can make: clear the unreadable list.
            if (restoreProblems.isNotEmpty()) {
                item(key = "banner:restore-problems") {
                    Column {
                        RestoreProblemCard(onClear = { bridge.clearRestoreProblems() })
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }
            queuedNotice.message?.let { note ->
                item(key = "banner:busy-note") {
                    Column {
                        SettingsNote(note)
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }
            when (segment) {
                0 -> libraryModelsSegment(
                    installed = installed,
                    selected = selected,
                    status = status,
                    order = catalogueOrder,
                    tasks = tasks,
                    progress = liveProgress,
                    importing = importing,
                    importFailed = importFailed,
                    onImport = { showImportSheet = true },
                    onOpenModel = { model -> navigator.push(PageIds.MODEL_DETAIL, model.id) },
                    onDelete = { model -> pendingDelete = model },
                    onStart = ::start,
                    onPauseTask = { id -> bridge.pause(id) },
                    onResumeTask = ::resumeTask,
                    onCancelTask = { id -> pendingCancel = tasks.firstOrNull { it.id == id } },
                    onRetryTask = ::retryTask,
                    onRemoveTask = { id -> bridge.remove(id) },
                    hasHuggingFaceSearch = hasHuggingFaceSearch,
                    timingSummaries = timingSummaries,
                    connectionBytesPerSecond = connectionBytesPerSecond,
                    showNotificationRationale = notificationsOff,
                    onOpenHuggingFace = { navigator.push(PageIds.HF_SEARCH) },
                    onTrySmaller = { entry -> smallerEntry = entry },
                )
                1 -> libraryDownloadsSegment(
                    tasks = tasks,
                    progress = liveProgress,
                    installed = installed,
                    onStartTask = ::startQueued,
                    onPauseTask = { id -> bridge.pause(id) },
                    onResumeTask = ::resumeTask,
                    onCancelTask = { id -> pendingCancel = tasks.firstOrNull { it.id == id } },
                    onRetryTask = ::retryTask,
                    onRemoveTask = { id -> bridge.remove(id) },
                    onDelete = { model -> pendingDelete = model },
                    onOpenModel = { model -> navigator.push(PageIds.MODEL_DETAIL, model.id) },
                )
                // The media shelf owns its pickers and dialogs and is not the long list C1-O1 targets;
                // it stays one item so the two device segments (models, downloads) remain lazy rows.
                else -> item(key = "media:segment") { MediaSegment(media, rag) }
            }
        }
    }

    pendingDelete?.let { model ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.library_delete_title, model.displayName)) },
            text = { Text(stringResource(R.string.library_delete_body)) },
            confirmButton = {
                TextButton(onClick = {
                    // C4 row 8: only a file that really went away may present the model as uninstalled.
                    val result = store.delete(model)
                    pendingDelete = null
                    if (!result.modelFileRemoved) deleteFailed = model.displayName
                }) { Text(stringResource(R.string.library_delete_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.library_delete_cancel))
                }
            },
        )
    }
    pendingCancel?.let { task ->
        AlertDialog(
            onDismissRequest = { pendingCancel = null },
            title = { Text(stringResource(R.string.library_cancel_title, task.displayName)) },
            text = { Text(stringResource(R.string.library_cancel_body)) },
            confirmButton = {
                TextButton(onClick = {
                    bridge.cancel(task.id)
                    pendingCancel = null
                }) { Text(stringResource(R.string.library_cancel_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingCancel = null }) {
                    Text(stringResource(R.string.library_cancel_keep))
                }
            },
        )
    }
    deleteFailed?.let { modelName ->
        AlertDialog(
            onDismissRequest = { deleteFailed = null },
            title = { Text(stringResource(R.string.library_delete_failed_title)) },
            text = { Text(stringResource(R.string.library_delete_failed_body, modelName)) },
            confirmButton = {
                TextButton(onClick = { deleteFailed = null }) {
                    Text(stringResource(R.string.action_dismiss))
                }
            },
        )
    }
    meteredTask?.let { task ->
        AlertDialog(
            onDismissRequest = { meteredTask = null },
            title = { Text(stringResource(R.string.library_metered_title)) },
            text = { Text(stringResource(R.string.library_metered_body, SirrakFormat.bytes(task.sizeBytes))) },
            confirmButton = {
                TextButton(onClick = {
                    reportStart(bridge.startWithOutcome(task.id, allowMetered = true))
                    meteredTask = null
                }) { Text(stringResource(R.string.library_metered_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { meteredTask = null }) {
                    Text(stringResource(R.string.library_metered_cancel))
                }
            },
        )
    }
    tightEntry?.let { entry ->
        val verdict = catalogueVerdict(entry, fitEngine, capacity)
        TightFitConfirmDialog(
            fileBytesLabel = SirrakFormat.bytes(verdict.footprint.fileBytes),
            footprintMb = verdict.footprint.totalBytes / ModelFitEngine.MB,
            onConfirm = {
                enqueueAndStart(entry)
                tightEntry = null
            },
            onDismiss = { tightEntry = null },
        )
    }

    // B5: a model that will not run is a finding, not a dead end. This sheet offers the entries that
    // do run on this device, cheapest first, each with the A3 numbers (memory needed vs available),
    // plus the Hugging Face browser when the build has one.
    smallerEntry?.let { blocked ->
        SmallerModelsDialog(
            blocked = blocked,
            blockedVerdict = catalogueVerdict(blocked, fitEngine, capacity),
            entries = entries,
            capacity = capacity,
            fitEngine = fitEngine,
            hasHuggingFaceSearch = hasHuggingFaceSearch,
            onDownload = { entry ->
                smallerEntry = null
                start(entry)
            },
            onOpenHuggingFace = {
                smallerEntry = null
                navigator.push(PageIds.HF_SEARCH)
            },
            onDismiss = { smallerEntry = null },
        )
    }
    // AC-6/M5: the picker is explained before it opens, in the same device terms as the fit verdicts.
    if (showImportSheet) {
        AlertDialog(
            onDismissRequest = { showImportSheet = false },
            title = { Text(stringResource(R.string.library_import_gguf)) },
            text = { Text(stringResource(R.string.library_import_body)) },
            confirmButton = {
                TextButton(onClick = {
                    showImportSheet = false
                    picker.launch(MODEL_IMPORT_MIME_TYPES)
                }) { Text(stringResource(R.string.library_import_gguf)) }
            },
            dismissButton = {
                TextButton(onClick = { showImportSheet = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

/**
 * B6-O3: the TIGHT confirmation, extracted so its dismissal contract (system back, tap outside,
 * explicit buttons) can be tested directly instead of only through the whole shelf. Every path ends
 * in exactly one of [onConfirm] or [onDismiss]; the dialog owns no state and performs no action.
 */
@Composable
fun TightFitConfirmDialog(
    fileBytesLabel: String,
    footprintMb: Long,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.library_fit_tight_confirm_title)) },
        text = {
            Text(
                stringResource(
                    R.string.library_fit_tight_confirm_body,
                    fileBytesLabel,
                    SirrakFormat.count(footprintMb),
                ),
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.library_fit_tight_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.library_fit_cancel))
            }
        },
    )
}

/**
 * B5: the honest next step for a model the device cannot run — the lighter entries that do run here,
 * with the A3 numbers on each row instead of an unexplained list.
 */
@Composable
private fun SmallerModelsDialog(
    blocked: CatalogueEntry,
    blockedVerdict: FitVerdict,
    entries: List<CatalogueEntry>,
    capacity: DeviceCapacity,
    fitEngine: ModelFitEngine,
    hasHuggingFaceSearch: Boolean,
    onDownload: (CatalogueEntry) -> Unit,
    onOpenHuggingFace: () -> Unit,
    onDismiss: () -> Unit,
) {
    val candidates = remember(entries, capacity, fitEngine, blocked.id) {
        entries
            .filter { it.id != blocked.id }
            .map { entry -> entry to catalogueVerdict(entry, fitEngine, capacity) }
            .filter { (_, verdict) -> verdict.status != FitStatus.WONT_RUN }
            .sortedBy { (entry, _) -> entry.sizeBytes }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.library_fit_smaller_title)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = stringResource(R.string.library_fit_smaller_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                // The numbers behind the verdict, for the model that will not run and for each
                // alternative, so the choice is measured rather than asserted.
                Text(
                    text = stringResource(
                        R.string.library_fit_numbers,
                        SirrakFormat.count(blockedVerdict.footprint.totalBytes / ModelFitEngine.MB),
                        SirrakFormat.count(blockedVerdict.usableRamMb.toLong()),
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
                Spacer(Modifier.height(8.dp))
                if (candidates.isEmpty()) {
                    SettingsNote(stringResource(R.string.library_available_empty))
                } else {
                    candidates.forEach { (entry, verdict) ->
                        SettingsRow(
                            label = entry.displayName,
                            value = entry.sizeLabel,
                            onClick = { onDownload(entry) },
                        )
                        SettingsNote(
                            stringResource(
                                R.string.library_fit_numbers,
                                SirrakFormat.count(verdict.footprint.totalBytes / ModelFitEngine.MB),
                                SirrakFormat.count(verdict.usableRamMb.toLong()),
                            ),
                        )
                        Spacer(Modifier.height(4.dp))
                    }
                }
                if (hasHuggingFaceSearch) {
                    SettingsRow(
                        label = stringResource(R.string.library_web_hf),
                        onClick = onOpenHuggingFace,
                    )
                    SettingsNote(stringResource(R.string.library_web_hf_note))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.library_fit_cancel))
            }
        },
    )
}

/**
 * C1-O1/P2: the models segment as lazy items. The engine block, each installed model and each
 * catalogue card is its own stable-keyed item, so a long list composes only the rows on screen. The
 * order, the 8/10/20 dp gaps and the copy are exactly those of the eager column this replaced.
 */
private fun LazyListScope.libraryModelsSegment(
    installed: List<InstalledModel>,
    selected: InstalledModel?,
    status: EngineStatus,
    order: DeviceCatalogueOrder,
    tasks: List<DownloadTask>,
    progress: DownloadProgress?,
    importing: Boolean,
    importFailed: Boolean,
    onImport: () -> Unit,
    onOpenModel: (InstalledModel) -> Unit,
    onDelete: (InstalledModel) -> Unit,
    onStart: (CatalogueEntry) -> Unit,
    onPauseTask: (String) -> Unit,
    onResumeTask: (String) -> Unit,
    onCancelTask: (String) -> Unit,
    onRetryTask: (String) -> Unit,
    onRemoveTask: (String) -> Unit,
    hasHuggingFaceSearch: Boolean,
    timingSummaries: Map<String, TimingSummary>,
    connectionBytesPerSecond: Long?,
    showNotificationRationale: Boolean,
    onOpenHuggingFace: () -> Unit,
    onTrySmaller: (CatalogueEntry) -> Unit,
) {
    val visible = order.entries.filter { entry ->
        // One shared predicate with the download reconciler: if these two rules drift apart, the
        // stale-card bug (visible card, "already installed" tap) comes back.
        installed.none { model -> InstalledMatch.entryMatchesModel(entry, model) }
    }

    val engineBlock: LazyListScope.() -> Unit = {
        item(key = "models:engine") {
            SettingsSection(title = stringResource(R.string.library_engine_title)) {
                SettingsRow(
                    label = selected?.displayName ?: stringResource(R.string.engine_no_model),
                    value = engineStatusLabel(status),
                )
                if (selected != null) {
                    SettingsDivider()
                    SettingsRow(label = stringResource(R.string.model_disk), value = selected.sizeLabel)
                }
                SettingsDivider()
                // AC-6/M5: import is an action, not a status row; a full-width button says it can be pressed.
                Button(onClick = onImport, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.library_import_gguf))
                }
                when {
                    importing -> SettingsNote(stringResource(R.string.engine_importing))
                    importFailed -> SettingsNote(stringResource(R.string.library_import_failed))
                    selected == null -> SettingsNote(stringResource(R.string.library_engine_none))
                }
            }
        }
    }

    val availableBlock: LazyListScope.() -> Unit = {
        item(key = "models:available-label") {
            SectionLabel(stringResource(R.string.library_available_title))
        }
        if (visible.isEmpty()) {
            item(key = "models:available-empty") {
                EmptyCard(stringResource(R.string.library_available_empty))
            }
        } else {
            itemsIndexed(visible, key = { _, entry -> "catalogue:" + entry.id }) { index, entry ->
                Column {
                    if (index > 0) Spacer(Modifier.height(10.dp))
                    // A request is a row from the moment it is queued, so a second tap on the same model can
                    // never silently replace a running transfer.
                    val task = tasks.firstOrNull { it.entryId == entry.id }
                    CatalogueCard(
                        entry = entry,
                        verdict = order.verdicts.getValue(entry.id),
                        recommended = entry.id == order.recommendedId,
                        task = task,
                        progress = progress,
                        timing = timingSummaries[entry.fileName],
                        connectionBytesPerSecond = connectionBytesPerSecond,
                        onStart = { onStart(entry) },
                        onPause = { task?.let { onPauseTask(it.id) } },
                        onResume = { task?.let { onResumeTask(it.id) } },
                        onCancel = { task?.let { onCancelTask(it.id) } },
                        onRetry = { task?.let { onRetryTask(it.id) } },
                        onRemove = { task?.let { onRemoveTask(it.id) } },
                        onTrySmaller = { onTrySmaller(entry) },
                    )
                }
            }
        }
        // The rationale belongs to the download flow, not to the first catalogue card; it is shown
        // after the cards so it can no longer push every model below the fold.
        if (showNotificationRationale) {
            item(key = "models:notifications-rationale") {
                SettingsNote(stringResource(R.string.library_notifications_rationale))
            }
        }
    }

    // FI-C3 / SC-C-03: from «احصل على نموذج» the first viewport used to hold the engine card, empty
    // rows and a notification note — no downloadable model. With nothing installed the catalogue is
    // the first section; the engine and the on-device empty card follow it.
    if (installed.isEmpty()) {
        availableBlock()
        item(key = "models:engine-gap") { Spacer(Modifier.height(20.dp)) }
        engineBlock()
        item(key = "models:on-device-gap") { Spacer(Modifier.height(20.dp)) }
        item(key = "models:on-device-label") {
            SectionLabel(stringResource(R.string.library_on_device_title))
        }
        item(key = "models:on-device-empty") {
            EmptyCard(stringResource(R.string.library_on_device_empty))
        }
    } else {
        engineBlock()
        item(key = "models:engine-gap") { Spacer(Modifier.height(20.dp)) }
        item(key = "models:on-device-label") {
            SectionLabel(stringResource(R.string.library_on_device_title))
        }
        itemsIndexed(installed, key = { _, model -> "installed:" + model.path }) { index, model ->
            Column {
                if (index > 0) Spacer(Modifier.height(8.dp))
                val fileName = model.path.substringAfterLast("/")
                InstalledModelCard(
                    model = model,
                    selected = selected?.path == model.path,
                    onOpen = { onOpenModel(model) },
                    onDelete = { onDelete(model) },
                    record = completedDownloadFor(tasks, model),
                    catalogueEntry = order.entries.firstOrNull { entry ->
                        InstalledMatch.entryMatchesModel(entry, model)
                    },
                    timing = timingSummaries[fileName],
                )
            }
        }
        item(key = "models:on-device-gap") { Spacer(Modifier.height(20.dp)) }
        availableBlock()
    }
    if (hasHuggingFaceSearch) {
        item(key = "models:web-gap") { Spacer(Modifier.height(20.dp)) }
        item(key = "models:web-label") {
            SectionLabel(stringResource(R.string.library_web_title))
        }
        item(key = "models:web-card") {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(Modifier.fillMaxWidth()) {
                    SettingsRow(
                        label = stringResource(R.string.library_web_hf),
                        onClick = onOpenHuggingFace,
                    )
                    SettingsNote(stringResource(R.string.library_web_hf_note))
                }
            }
        }
    }
}

/**
 * C1-O1/P2: the downloads segment as lazy items, so a long queue or installed list only composes the
 * visible rows. Same order and spacing as before: pending work first, then "on device".
 */
private fun LazyListScope.libraryDownloadsSegment(
    tasks: List<DownloadTask>,
    progress: DownloadProgress?,
    installed: List<InstalledModel>,
    onStartTask: (DownloadTask) -> Unit,
    onPauseTask: (String) -> Unit,
    onResumeTask: (String) -> Unit,
    onCancelTask: (String) -> Unit,
    onRetryTask: (String) -> Unit,
    onRemoveTask: (String) -> Unit,
    onDelete: (InstalledModel) -> Unit,
    onOpenModel: (InstalledModel) -> Unit,
) {
    // FINISHED rows are already listed under "on device"; the queue segment shows only work that is
    // still the user's to do, newest request last.
    val pending = tasks.filter { it.phase != DownloadTaskPhase.INSTALLED }
    item(key = "downloads:active-label") {
        SectionLabel(stringResource(R.string.library_downloads_active_title))
    }
    if (pending.isEmpty()) {
        item(key = "downloads:active-empty") {
            EmptyCard(stringResource(R.string.library_downloads_empty))
        }
    } else {
        itemsIndexed(pending, key = { _, task -> "task:" + task.id }) { index, task ->
            Column {
                if (index > 0) Spacer(Modifier.height(10.dp))
                DownloadTaskCard(
                    task = task,
                    progress = progress,
                    onStart = { onStartTask(task) },
                    onPause = { onPauseTask(task.id) },
                    onResume = { onResumeTask(task.id) },
                    onCancel = { onCancelTask(task.id) },
                    onRetry = { onRetryTask(task.id) },
                    onRemove = { onRemoveTask(task.id) },
                )
            }
        }
    }
    item(key = "downloads:note") { SettingsNote(stringResource(R.string.library_download_note)) }
    item(key = "downloads:note-gap") { Spacer(Modifier.height(16.dp)) }
    item(key = "downloads:on-device-label") {
        SectionLabel(stringResource(R.string.library_on_device_title))
    }
    if (installed.isEmpty()) {
        item(key = "downloads:on-device-empty") {
            EmptyCard(stringResource(R.string.library_on_device_empty))
        }
    } else {
        // The same installed rows as the models segment, keyed separately because the two segments can
        // hand the list over: a downloaded row keeps its slot when the segment changes.
        itemsIndexed(installed, key = { _, model -> "downloaded-installed:" + model.path }) { index, model ->
            Column {
                if (index > 0) Spacer(Modifier.height(8.dp))
                InstalledModelCard(
                    model = model,
                    selected = false,
                    // 2.2.1 (F-03): this row is the same model card as in النماذج and now opens the
                    // same detail page instead of being a 56 dp button that does nothing.
                    onOpen = { onOpenModel(model) },
                    onDelete = { onDelete(model) },
                    record = completedDownloadFor(tasks, model),
                )
            }
        }
    }
}

@Composable
private fun MediaSegment(media: MediaLibrary?, rag: RagService?) {
    if (media != null) {
        // The real P5 shelf: policy, the decision sheet, the three import rows and the shelves, all
        // backed by the app-private media store. Documents imported through chat stay listed below so
        // one RAG library does not appear as two disconnected ones.
        MediaLibrarySection(media = media)
        Spacer(Modifier.height(16.dp))
        SectionLabel(stringResource(R.string.library_media_documents))
        if (rag != null) {
            DocumentsLibrarySection(rag = rag)
        } else {
            EmptyCard(stringResource(R.string.library_media_empty))
        }
        SettingsNote(stringResource(R.string.media_library_documents_note))
        return
    }
    SectionLabel(stringResource(R.string.library_media_documents))
    if (rag != null) {
        DocumentsLibrarySection(rag = rag)
    } else {
        EmptyCard(stringResource(R.string.library_media_empty))
    }
    Spacer(Modifier.height(16.dp))
    // Without a media library the shelf still says what is true instead of showing empty controls.
    SettingsNote(stringResource(R.string.library_media_soon))
}

/**
 * M2.6: every Library section header is a heading in the accessibility tree (TalkBack's headings
 * navigation can jump Models / Downloads / Media groups instead of reading every row). No visual
 * change: [headingSemantics] adds only semantics.
 */
@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .headingSemantics()
            .padding(start = 4.dp, bottom = 8.dp),
    )
}

@Composable
private fun EmptyCard(text: String) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp),
        )
    }
}

/**
 * P1-23: the in-app badge for the running transfer, shown under the Library header on every segment.
 * The foreground notification is the signal outside the app; this is the one inside it, so a user who
 * denied POST_NOTIFICATIONS still sees the download is alive, how far it got, and where to tap.
 */
@Composable
private fun ActiveDownloadChip(task: DownloadTask, progress: DownloadProgress?, onClick: () -> Unit) {
    val label = when {
        task.phase == DownloadTaskPhase.VERIFYING -> stringResource(R.string.library_download_verifying)
        task.sizeBytes > 0L -> stringResource(
            R.string.library_download_active_chip,
            bidiIsolated(task.displayName),
            bidiIsolated(DownloadEta.percent(task.fraction)),
        )
        else -> stringResource(
            R.string.library_download_active_chip_unknown,
            bidiIsolated(task.displayName),
        )
    }
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            // M3a 3.4: the same live line the Downloads row shows. It exists only for the running
            // phase and reserves its height there, so the first measured speed never grows the chip.
            if (task.phase == DownloadTaskPhase.ACTIVE) {
                DownloadSpeedLine(
                    progress = progress,
                    entryId = task.entryId,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
    }
}

/**
 * P1-16: one warning row for a queue snapshot that could not be read. It says what happened, that the
 * files on disk are unaffected, and offers the only in-app repair: clearing the unreadable list. The
 * card stays visible until the clear succeeds, because hiding it without a write would resurrect the
 * same rows on the next launch.
 */
@Composable
private fun RestoreProblemCard(onClear: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.library_downloads_restore_problem),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            TextButton(onClick = onClear) {
                Text(
                    text = stringResource(R.string.library_downloads_restore_clear),
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }
    }
}

@Composable
private fun ModelEvidenceLines(
    entry: CatalogueEntry?,
    timing: TimingSummary?,
    modifier: Modifier = Modifier,
    onOpenSource: (() -> Unit)? = null,
) {
    if (entry == null && (timing == null || timing.state == TimingState.NONE)) return
    Column(modifier) {
        if (entry != null) {
            val licenceUnknown = entry.licence.isBlank()
            Text(
                text = if (licenceUnknown) {
                    stringResource(R.string.library_model_licence_unknown)
                } else {
                    stringResource(R.string.library_model_licence_line, entry.licence, entry.repo)
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (licenceUnknown) {
                    MaterialTheme.colorScheme.tertiary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = if (!licenceUnknown && onOpenSource != null) {
                    Modifier.clickable(onClick = onOpenSource)
                } else {
                    Modifier
                },
            )
            if (entry.contextTokens > 0) {
                Text(
                    text = stringResource(
                        R.string.library_model_context_line,
                        SirrakFormat.count(entry.contextTokens.toLong(), Locale.getDefault()),
                        entry.languages.joinToString(" · ").ifBlank { "—" },
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        val summary = timing?.takeIf { it.state != TimingState.NONE }
        if (summary != null) {
            val value = summary.tokensPerSecondRange?.let { range ->
                bidiIsolated(ModelTimingFormat.range(range))
            } ?: summary.tokensPerSecond?.let { bidiIsolated(ModelTimingFormat.tokensPerSecond(it)) }
            if (value != null) {
                Text(
                    text = if (summary.state == TimingState.STALE) {
                        stringResource(R.string.library_model_measured_stale, value)
                    } else {
                        stringResource(
                            R.string.library_model_measured,
                            value,
                            bidiIsolated(ModelTimingFormat.ttft(summary.ttftMs) ?: "—"),
                        )
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (summary.state == TimingState.STALE) {
                        MaterialTheme.colorScheme.tertiary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
    }
}

@Composable
private fun InstalledModelCard(
    model: InstalledModel,
    selected: Boolean,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    // AC-8: the completed-download record (C14/C15) for this model, when its queue row survived.
    record: DownloadTask? = null,
    // docs/58 W2: the curated entry this file matches (licence/context) and its stored measurement.
    catalogueEntry: CatalogueEntry? = null,
    timing: TimingSummary? = null,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            SettingsRow(
                label = model.displayName,
                // AC-13/U-42: the Latin size keeps its own order inside the Arabic sentence.
                value = if (selected) {
                    stringResource(R.string.engine_selected) + " · " + bidiIsolated(model.sizeLabel)
                } else {
                    bidiIsolated(model.sizeLabel)
                },
                onClick = onOpen,
                trailing = {
                    TextButton(onClick = onDelete) { Text(stringResource(R.string.action_delete)) }
                },
            )
            if (record != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatusPill(
                        text = stringResource(R.string.model_ready_badge),
                        tone = PillTone.OK,
                    )
                    Text(
                        text = stringResource(R.string.model_downloaded_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            ModelEvidenceLines(
                entry = catalogueEntry,
                timing = timing,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            )
        }
    }
}

@Composable
private fun CatalogueCard(
    entry: CatalogueEntry,
    verdict: FitVerdict,
    recommended: Boolean,
    task: DownloadTask?,
    progress: DownloadProgress?,
    timing: TimingSummary?,
    connectionBytesPerSecond: Long?,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
    onTrySmaller: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = entry.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(
                            R.string.library_model_meta,
                            entry.parameterLabel,
                            entry.quantization,
                            entry.sizeLabel,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    // A3(c): the card states the two costs the decision needs — download size and
                    // the run-time memory footprint with the default context.
                    val footprintMb = verdict.footprint.totalBytes / ModelFitEngine.MB
                    if (footprintMb > 0) {
                        Text(
                            text = stringResource(
                                R.string.library_model_footprint,
                                entry.sizeLabel,
                                SirrakFormat.count(footprintMb),
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    // docs/58 W2: licence, context and a stored measurement when one exists. A source
                    // row opens the repository page where the licence was declared.
                    ModelEvidenceLines(
                        entry = entry,
                        timing = timing,
                        onOpenSource = {
                            runCatching {
                                uriHandler.openUri(entry.licenceUrl ?: ("https://huggingface.co/" + entry.repo))
                            }
                        },
                    )
                    // docs/58 W6: the decision line a stranger needs before downloading. The time is
                    // this connection's own Android estimate, labelled as an estimate; the first-token
                    // line is an explicit unknown until W2 measures it on this device.
                    if (connectionBytesPerSecond != null && entry.sizeBytes > 0L) {
                        val duration = DownloadEta.duration(
                            DownloadEta.secondsRemaining(0L, entry.sizeBytes, connectionBytesPerSecond),
                        )
                        if (duration != null) {
                            val amount = SirrakFormat.count(duration.amount, Locale.getDefault())
                            val unit = stringResource(
                                when (duration.unit) {
                                    DownloadEta.DurationUnit.SECONDS -> R.string.library_estimate_seconds
                                    DownloadEta.DurationUnit.MINUTES -> R.string.library_estimate_minutes
                                },
                                amount,
                            )
                            Text(
                                text = stringResource(R.string.library_model_estimate, unit),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (timing == null || timing.state == TimingState.NONE) {
                        Text(
                            text = stringResource(R.string.library_model_first_token_unknown),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (ModelQuality.of(entry) == ModelQuality.LIMITED) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.library_model_quality_limited),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary,
                        )
                    }
                }
                // AC-5/M4: C6 names why this card is first; the fit pill still states the verdict.
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (recommended) {
                        StatusPill(
                            text = stringResource(R.string.models_recommended_chip),
                            tone = PillTone.OK,
                        )
                    }
                    StatusPill(text = fitLabel(verdict.status), tone = fitTone(verdict.status))
                }
            }
            verdict.reasons.firstOrNull()?.let { reason ->
                Spacer(Modifier.height(6.dp))
                Text(
                    text = fitReasonText(reason, verdict) ?: stringResource(R.string.library_fit_unknown_reason),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // A3(b): the verdict is a snapshot of free memory, so the card says so instead of
            // reading like a permanent property of the model.
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.library_fit_freshness),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            if (task == null) {
                if (verdict.status == FitStatus.WONT_RUN) {
                    // B5: "won't run" is a finding with a next step. The button is a real action that
                    // opens the lighter entries instead of a disabled control that only says no.
                    Button(
                        onClick = onTrySmaller,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.library_fit_try_smaller)) }
                } else {
                    Button(
                        onClick = onStart,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.library_download)) }
                }
            } else {
                DownloadTaskBody(
                    task = task,
                    progress = progress,
                    onStart = onStart,
                    onPause = onPause,
                    onResume = onResume,
                    onCancel = onCancel,
                    onRetry = onRetry,
                    onRemove = onRemove,
                )
            }
        }
    }
}

@Composable
private fun DownloadTaskCard(
    task: DownloadTask,
    progress: DownloadProgress?,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = task.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                StatusPill(text = taskPhaseLabel(task.phase), tone = taskTone(task.phase))
            }
            Spacer(Modifier.height(8.dp))
            DownloadTaskBody(
                task = task,
                progress = progress,
                onStart = onStart,
                onPause = onPause,
                onResume = onResume,
                onCancel = onCancel,
                onRetry = onRetry,
                onRemove = onRemove,
            )
        }
    }
}

/**
 * One queue row's phase-specific body, shared by the model card and the downloads list so the two
 * surfaces can never disagree about what a task is doing.
 */
@Composable
private fun DownloadTaskBody(
    task: DownloadTask,
    progress: DownloadProgress?,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
) {
    when (task.phase) {
        DownloadTaskPhase.QUEUED -> {
            // C4 row 10 + 2.2.1 (F-11): say what will actually happen. "Starts after the current
            // download" is false when nothing is running (offline-only mode, or no network yet).
            ProgressLine(
                stringResource(
                    if (progress?.phase == DownloadPhase.DOWNLOADING ||
                        progress?.phase == DownloadPhase.VERIFYING
                    ) {
                        R.string.library_download_queued_detail
                    } else {
                        R.string.library_download_queued_idle
                    },
                ),
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onStart) { Text(stringResource(R.string.library_queue_start)) }
                TextButton(onClick = onCancel) { Text(stringResource(R.string.library_download_cancel)) }
            }
        }
        DownloadTaskPhase.ACTIVE, DownloadTaskPhase.PAUSED -> {
            if (task.sizeBytes > 0L) {
                LinearProgressIndicator(progress = { task.fraction }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(
                        R.string.library_task_progress,
                        DownloadEta.percent(task.fraction),
                        SirrakFormat.bytes(task.downloadedBytes),
                        SirrakFormat.bytes(task.sizeBytes),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                // B5: the source did not report a total, so there is no percentage to print. The bar
                // stays indeterminate and the line names the unknown instead of inventing "0%".
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.library_download_size_unknown) +
                        " · " + SirrakFormat.bytes(task.downloadedBytes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // M3a 3.4: the measured speed and ETA while this row is the running one. Paused and
            // verifying rows keep the bytes they already show and no speed at all; the line reserves
            // its own height, so a progress tick changes text without changing the card's size.
            if (task.phase == DownloadTaskPhase.ACTIVE) {
                DownloadSpeedLine(
                    progress = progress,
                    entryId = task.entryId,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // B5: the app stopped this transfer when its process died; say so until it moves again.
            if (task.interrupted) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.library_download_interrupted),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (task.phase == DownloadTaskPhase.ACTIVE) {
                    TextButton(onClick = onPause) { Text(stringResource(R.string.library_download_pause)) }
                } else {
                    TextButton(onClick = onResume) { Text(stringResource(R.string.library_download_resume)) }
                }
                TextButton(onClick = onCancel) { Text(stringResource(R.string.library_download_cancel)) }
            }
        }
        DownloadTaskPhase.VERIFYING -> {
            ProgressLine(stringResource(R.string.library_download_verifying))
            Spacer(Modifier.height(6.dp))
            // B5: verification reads a file and can take a while or fail; it is still the user's
            // transfer, so the cancel action stays available in this phase too.
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onCancel) { Text(stringResource(R.string.library_download_cancel)) }
            }
        }
        DownloadTaskPhase.INSTALLED -> ProgressLine(stringResource(R.string.library_download_ready))
        DownloadTaskPhase.FAILED -> {
            Text(
                text = stringResource(
                    R.string.library_download_failed,
                    downloadReasonLabel(task.errorCode),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                // SI-P1-3: after a failed import the staging file is gone, so this button starts a
                // new download; naming it "retry" made the full re-transfer look like a resume.
                TextButton(onClick = onRetry) {
                    Text(
                        stringResource(
                            if (task.errorCode == DownloadReasons.IMPORT_FAILED) {
                                R.string.library_queue_redownload
                            } else {
                                R.string.library_queue_retry
                            },
                        ),
                    )
                }
                TextButton(onClick = onRemove) { Text(stringResource(R.string.library_queue_remove)) }
            }
        }
        DownloadTaskPhase.CANCELLED -> {
            ProgressLine(stringResource(R.string.library_task_cancelled))
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onRetry) { Text(stringResource(R.string.library_queue_retry)) }
                TextButton(onClick = onRemove) { Text(stringResource(R.string.library_queue_remove)) }
            }
        }
    }
}

/**
 * M3a 3.4: the one compact speed/ETA line ("2.4 MB/s · ~3 min"; Arabic "2٫4 م.ب/ث · ~3 د") shared by
 * the Downloads row and the header chip, drawn for the running transfer only.
 *
 * The line's height is reserved even while there is nothing honest to print (first tick, stalled
 * transfer), so a row or chip never resizes when a number appears or disappears. Sampling at 1 Hz is
 * the caller's job; this composable only draws what it was given.
 */
@Composable
private fun DownloadSpeedLine(
    progress: DownloadProgress?,
    entryId: String,
    style: TextStyle,
    color: Color,
) {
    val text = liveSpeedText(progress, entryId)
    // Reserve one line of the given style. heightIn(min) only sets a floor: a taller line (large font
    // scale) still expands, and no invisible placeholder text is added to the accessibility tree.
    val lineHeight = with(LocalDensity.current) {
        val height = if (style.lineHeight != TextUnit.Unspecified) style.lineHeight else style.fontSize
        height.toDp()
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = lineHeight),
    ) {
        if (text != null) {
            Text(
                text = text,
                style = style,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * The localized line for [entryId], or null when this snapshot belongs to another row, is not a moving
 * transfer, or carries no honest speed and ETA. A null line means "nothing to show", never "0 s".
 */
@Composable
private fun liveSpeedText(progress: DownloadProgress?, entryId: String): String? {
    val units = DownloadEta.Units(
        megabytePerSecond = stringResource(R.string.download_speed_mb),
        kilobytePerSecond = stringResource(R.string.download_speed_kb),
        bytePerSecond = stringResource(R.string.download_speed_b),
        seconds = stringResource(R.string.download_eta_seconds),
        minutes = stringResource(R.string.download_eta_minutes),
    )
    if (progress == null || progress.entryId != entryId) return null
    if (progress.phase != DownloadPhase.DOWNLOADING) return null
    return DownloadEta.line(
        bytesDownloaded = progress.bytesDownloaded,
        totalBytes = progress.totalBytes,
        bytesPerSecond = progress.bytesPerSecond,
        units = units,
    )
}

@Composable
private fun ProgressLine(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun taskPhaseLabel(phase: DownloadTaskPhase): String = stringResource(
    when (phase) {
        DownloadTaskPhase.QUEUED -> R.string.library_download_waiting
        DownloadTaskPhase.ACTIVE -> R.string.library_task_active
        DownloadTaskPhase.PAUSED -> R.string.library_task_paused
        DownloadTaskPhase.VERIFYING -> R.string.library_download_verifying
        DownloadTaskPhase.INSTALLED -> R.string.library_download_ready
        DownloadTaskPhase.FAILED -> R.string.library_task_failed
        DownloadTaskPhase.CANCELLED -> R.string.library_task_cancelled
    },
)

private fun taskTone(phase: DownloadTaskPhase): PillTone = when (phase) {
    DownloadTaskPhase.INSTALLED -> PillTone.OK
    DownloadTaskPhase.FAILED -> PillTone.BLOCK
    DownloadTaskPhase.VERIFYING -> PillTone.OK
    DownloadTaskPhase.QUEUED, DownloadTaskPhase.CANCELLED -> PillTone.NEUTRAL
    DownloadTaskPhase.ACTIVE, DownloadTaskPhase.PAUSED -> PillTone.WARN
}

/**
 * 2.1.0: the visible half of a denied/blocked notification switch. The transfer itself is unaffected
 * and the active chip/rows below carry progress, so the card names what is lost (outside-app progress
 * and completion) instead of calling the download broken.
 */
@Composable
private fun NotificationsOffCard(onOpenSettings: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text(
                text = stringResource(R.string.library_download_notifications_off_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.library_download_notifications_off_detail),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            TextButton(onClick = onOpenSettings) {
                Text(stringResource(R.string.library_download_notifications_open_settings))
            }
        }
    }
}

@Composable
private fun AdoptionBanner(event: ModelAdoptionCoordinator.Event, onDismiss: () -> Unit) {
    val message = when (event) {
        is ModelAdoptionCoordinator.Event.Installed ->
            stringResource(R.string.library_adopted, event.model.displayName)
        is ModelAdoptionCoordinator.Event.Failed ->
            stringResource(R.string.library_adoption_failed, event.displayName)
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_dismiss)) }
        }
    }
}

@Composable
private fun fitLabel(status: FitStatus): String = stringResource(
    when (status) {
        FitStatus.RUNS -> R.string.library_fit_runs
        FitStatus.TIGHT -> R.string.library_fit_tight
        FitStatus.WONT_RUN -> R.string.library_fit_blocked
        FitStatus.UNKNOWN -> R.string.library_fit_unknown
    },
)

private fun fitTone(status: FitStatus): PillTone = when (status) {
    FitStatus.RUNS -> PillTone.OK
    FitStatus.TIGHT -> PillTone.WARN
    FitStatus.WONT_RUN -> PillTone.BLOCK
    FitStatus.UNKNOWN -> PillTone.NEUTRAL
}

@Composable
private fun fitReasonText(reason: String, verdict: FitVerdict): String? = when (reason) {
    // A3(a): "won't run" names both numbers — what the model needs and what is actually free.
    FitReasons.RAM_INSUFFICIENT -> stringResource(
        R.string.library_fit_ram_reason,
        SirrakFormat.count(verdict.footprint.totalBytes / ModelFitEngine.MB),
        SirrakFormat.count(verdict.usableRamMb.toLong()),
    )
    FitReasons.DISK_INSUFFICIENT -> stringResource(R.string.library_fit_disk_reason)
    FitReasons.LOW_RAM_DEVICE -> stringResource(R.string.library_fit_low_ram_reason)
    FitReasons.ARCHITECTURE_UNSUPPORTED -> stringResource(R.string.library_fit_arch_reason)
    FitReasons.ARCHITECTURE_UNKNOWN -> stringResource(R.string.library_fit_unknown_reason)
    else -> null
}

@Composable
private fun downloadReasonLabel(reason: String?): String = stringResource(
    when (reason) {
        DownloadReasons.NOT_UNMETERED -> R.string.download_reason_unmetered
        DownloadReasons.STORAGE_LOW -> R.string.download_reason_storage
        DownloadReasons.NETWORK -> R.string.download_reason_network
        // P0-7: the row names what the server actually said instead of "network" for every answer.
        DownloadReasons.HTTP -> R.string.download_reason_http
        DownloadReasons.HTTP_AUTH -> R.string.download_reason_http_auth
        DownloadReasons.HTTP_NOT_FOUND -> R.string.download_reason_http_not_found
        DownloadReasons.HTTP_RATE_LIMITED -> R.string.download_reason_http_rate_limited
        DownloadReasons.HTTP_SERVER -> R.string.download_reason_http_server
        DownloadReasons.CHECKSUM -> R.string.download_reason_checksum
        DownloadReasons.OFFLINE_MODE -> R.string.download_reason_offline
        DownloadReasons.CANCELLED -> R.string.download_reason_cancelled
        DownloadReasons.IMPORT_FAILED -> R.string.download_reason_import_failed
        else -> R.string.download_reason_generic
    },
)

/** SAF does not promise a display name, but the document provider almost always supplies one. */
private fun queryDisplayName(context: Context, uri: Uri): String? =
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
        }

/**
 * docs/58 W6: Android's own downstream-bandwidth estimate for the active network, in bytes/s. It is
 * a capability figure, not a measurement of this app or device, so the UI always labels it an
 * estimate and shows nothing when the platform has no answer.
 */
private fun downstreamBytesPerSecond(context: Context): Long? {
    val manager = context.getSystemService(ConnectivityManager::class.java) ?: return null
    val capabilities = manager.getNetworkCapabilities(manager.activeNetwork) ?: return null
    val kbps = capabilities.linkDownstreamBandwidthKbps
    if (kbps <= 0) return null
    return kbps.toLong() * 1000L / 8L
}
