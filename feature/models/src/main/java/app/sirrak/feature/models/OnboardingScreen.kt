package app.sirrak.feature.models

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sirrak.core.design.ReadingColumn
import app.sirrak.core.design.ScreenTitle
import app.sirrak.core.design.SettingsChoiceRow
import app.sirrak.core.design.SettingsKeyValueRow
import app.sirrak.core.design.SettingsNote
import app.sirrak.core.design.SettingsSection
import app.sirrak.core.design.statusLiveRegion
import app.sirrak.core.models.CatalogueEntry
import app.sirrak.core.models.ConsentRules
import app.sirrak.core.models.DeviceProfile
import app.sirrak.core.models.DeviceProfileProvider
import app.sirrak.core.models.DownloadAutoResume
import app.sirrak.core.models.DownloadPhase
import app.sirrak.core.models.DownloadProgress
import app.sirrak.core.models.DownloadReasons
import app.sirrak.core.models.LicenceConsentStore
import app.sirrak.core.models.ModelCatalogueProvider
import app.sirrak.core.models.ModelDownloader
import app.sirrak.core.models.ModelQuality
import app.sirrak.core.models.ModelRecommender
import app.sirrak.core.models.OnboardingFlow
import app.sirrak.core.models.OnboardingStep
import app.sirrak.core.models.OnboardingStore
import app.sirrak.core.models.Recommendation
import app.sirrak.core.models.RecommendationReason
import app.sirrak.core.runtime.AppContext
import app.sirrak.core.runtime.AppLanguage
import app.sirrak.core.runtime.EngineChunk
import app.sirrak.core.runtime.EngineStatus
import app.sirrak.core.runtime.GgufFile
import app.sirrak.core.runtime.InferenceEngine
import app.sirrak.core.runtime.InstalledModel
import app.sirrak.core.runtime.ModelStore
import app.sirrak.core.runtime.SettingsService
import app.sirrak.core.runtime.findActivity
import android.os.Handler
import android.os.Looper
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * ONB-1..ONB-5: the first run is three screens (privacy, language, model), each skippable.
 *
 * P0-1: the model screen is honest about the prerequisite. This build has no demo engine — a model
 * from the catalogue is the only way to chat — so the screen states that plainly and the "later"
 * path points at Library -> Models instead of promising a working conversation without one.
 *
 * P0-4: the download can never start silently on a metered connection. Onboarding asks the same
 * question the download queue asks (it cannot use the app-module bridge from here), remembers the
 * answer for the retry, and renders the real failure reason instead of "connection dropped".
 *
 * P0-8: once the model is installed the screen offers one Arabic smoke test, detects an English
 * answer to the Arabic question and offers a regenerate-in-Arabic action, and labels a sub-1B
 * entry as a limited tutorial model instead of presenting it as the best Arabic choice.
 */
@Composable
fun OnboardingScreen(container: AppContext, modifier: Modifier = Modifier) {
    val settings = remember(container) { container.service(SettingsService::class.java) }
    val catalogueProvider = remember(container) { container.service(ModelCatalogueProvider::class.java) }
    val profileProvider = remember(container) { container.service(DeviceProfileProvider::class.java) }
    val downloader = remember(container) { container.service(ModelDownloader::class.java) }
    val consentStore = remember(container) { container.service(LicenceConsentStore::class.java) }
    val onboardingStore = remember(container) { container.service(OnboardingStore::class.java) }
    val modelStore = remember(container) { container.service(ModelStore::class.java) }
    val engine = remember(container) {
        if (container.hasService(InferenceEngine::class.java)) {
            container.service(InferenceEngine::class.java)
        } else {
            null
        }
    }
    val activityContext = LocalContext.current

    var stepIndex by rememberSaveable { mutableIntStateOf(0) }
    val steps = remember { OnboardingFlow.ordered() }
    val step = steps[stepIndex.coerceIn(0, steps.lastIndex)]

    val language by settings.language.collectAsStateWithLifecycle()
    val progress by downloader.progress.collectAsStateWithLifecycle()
    val installed by modelStore.models.collectAsStateWithLifecycle()
    val selectedModel by modelStore.selected.collectAsStateWithLifecycle()
    // The smoke test needs a loaded engine, so it waits while any download is still running.
    val downloadActive = progress?.phase == DownloadPhase.QUEUED ||
        progress?.phase == DownloadPhase.DOWNLOADING ||
        progress?.phase == DownloadPhase.VERIFYING
    var refreshKey by remember { mutableIntStateOf(0) }
    val profile = remember(refreshKey) { profileProvider.profile() }
    val catalogue = remember(catalogueProvider) { catalogueProvider.catalogue() }
    val recommendation = remember(catalogue, profile) { ModelRecommender.recommend(catalogue, profile) }

    var pendingEntry by remember { mutableStateOf<CatalogueEntry?>(null) }
    var consentEntry by remember { mutableStateOf<CatalogueEntry?>(null) }
    // P0-4: the entry the metered-consent dialog is asking about, and the honest "Wi-Fi required"
    // note after the user declines instead of a silent failure.
    var meteredEntry by remember { mutableStateOf<CatalogueEntry?>(null) }
    var meteredDeclined by remember { mutableStateOf(false) }
    // 2.2.1: skipping while the first-run transfer is running used to leave a phantom transfer that
    // the Library could not see and the notification could not cancel. Ask first, and cancel it.
    var confirmSkipDownload by remember { mutableStateOf(false) }

    // B4: the auto-resume state. [autoResumeUsed] is a plain atomic flag, not Compose state, because
    // the connectivity callback is not a composable and must read the current decision synchronously.
    val autoResumeUsed = remember { AtomicBoolean(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    var foreground by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> foreground = true
                Lifecycle.Event.ON_PAUSE -> foreground = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val finish: (Boolean) -> Unit = { skipped ->
        onboardingStore.complete(skipped = skipped)
        activityContext.findActivity()?.recreate()
    }
    val requestFinish: (Boolean) -> Unit = { skipped ->
        val transferRunning = progress?.phase == DownloadPhase.QUEUED ||
            progress?.phase == DownloadPhase.DOWNLOADING ||
            progress?.phase == DownloadPhase.VERIFYING
        if (skipped && transferRunning) {
            confirmSkipDownload = true
        } else {
            finish(skipped)
        }
    }
    val startDownload: (CatalogueEntry, String?, Boolean) -> Unit = { entry, token, allowMetered ->
        // P3.4: contextual permission ask so the foreground download notification is visible.
        requestDownloadNotificationPermission(activityContext)
        // A new user-driven attempt re-arms the single automatic retry of B4; the automatic attempt
        // itself does not, so a flapping link cannot loop a transfer.
        autoResumeUsed.set(false)
        pendingEntry = entry
        meteredDeclined = false
        downloader.start(entry = entry, authorization = token, allowMetered = allowMetered)
    }
    val requestDownload: (CatalogueEntry) -> Unit = { entry ->
        meteredDeclined = false
        if (ConsentRules.requiresConsent(entry) && !consentStore.isAccepted(entry.id)) {
            consentEntry = entry
        } else if (isMetered(activityContext)) {
            meteredEntry = entry
        } else {
            startDownload(entry, null, false)
        }
    }
    val retryDownload: (CatalogueEntry, String?) -> Unit = { entry, reason ->
        // A denied metered transfer is retried by asking the same question again, not by looping
        // into the same refusal.
        if (reason == DownloadReasons.NOT_UNMETERED) {
            meteredEntry = entry
        } else {
            requestDownload(entry)
        }
    }

    if (confirmSkipDownload) {
        AlertDialog(
            onDismissRequest = { confirmSkipDownload = false },
            title = { Text(stringResource(R.string.onboarding_skip_download_title)) },
            text = { Text(stringResource(R.string.onboarding_skip_download_body)) },
            confirmButton = {
                TextButton(onClick = {
                    // The transfer belongs to this screen; leaving without stopping it is what made
                    // the Library and the notification disagree. Cancel it, then leave.
                    downloader.cancel()
                    confirmSkipDownload = false
                    finish(true)
                }) { Text(stringResource(R.string.onboarding_skip_download_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmSkipDownload = false }) {
                    Text(stringResource(R.string.onboarding_skip_download_keep))
                }
            },
        )
    }

    // B4: one silent retry when the metered park meets a Wi-Fi link while this screen is in front.
    // The decision itself is pure and unit-tested in :core:models; this lambda only supplies the
    // foreground fact, the link fact and the "once" bookkeeping.
    val tryAutoResume: (Boolean) -> Unit = { unmetered ->
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            val current = downloader.progress.value
            if (DownloadAutoResume.shouldAutoResume(
                    reason = current?.reason,
                    foreground = true,
                    unmetered = unmetered,
                    alreadyAutoResumed = autoResumeUsed.get(),
                )
            ) {
                val entry = current?.entryId
                    ?.let { id -> catalogue.models.firstOrNull { it.id == id } }
                    ?: pendingEntry
                if (entry != null) {
                    autoResumeUsed.set(true)
                    // The same consent answer the park recorded: allowMetered is false, no question is
                    // shown again, and the manual retry button stays exactly where it was.
                    pendingEntry = entry
                    meteredDeclined = false
                    downloader.start(
                        entry = entry,
                        authorization = null,
                        allowMetered = DownloadAutoResume.allowMeteredForAutoResume(),
                    )
                }
            }
        }
    }
    // The connectivity callback runs on a system binder thread; every piece of state it touches is
    // Compose state or downloader state, so it hops to the main thread before deciding anything.
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val connectivity = remember(activityContext) {
        activityContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    }
    DisposableEffect(connectivity, foreground) {
        if (connectivity == null || !foreground) return@DisposableEffect onDispose { }
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val capabilities = connectivity.getNetworkCapabilities(network) ?: return
                if (capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)) {
                    mainHandler.post { tryAutoResume(true) }
                }
            }

            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                if (capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)) {
                    mainHandler.post { tryAutoResume(true) }
                }
            }
        }
        // Registered only while RESUMED, and removed on pause: no background callback can start a
        // transfer or a foreground service from behind the UI.
        runCatching { connectivity.registerDefaultNetworkCallback(callback) }
        onDispose { runCatching { connectivity.unregisterNetworkCallback(callback) } }
    }

    LaunchedEffect(progress?.phase, progress?.file) {
        val current = progress ?: return@LaunchedEffect
        if (current.phase != DownloadPhase.INSTALLED) return@LaunchedEffect
        val file = current.file ?: return@LaunchedEffect
        val source = pendingEntry
        val result = modelStore.importFile(
            displayName = source?.fileName ?: file.name,
            source = file,
            expectedSha256 = source?.sha256,
        )
        result.onSuccess { model ->
            modelStore.select(model)
            refreshKey++
        }
        downloader.clear()
        pendingEntry = null
    }

    ReadingColumn(modifier = modifier) {
        Column(Modifier.fillMaxSize()) {
            // FI-C2 / SC-C-02: the decisive action must be visible without a scroll at 640 dp tall.
            // The step's content scrolls; the action block is pinned below it, so step 3 never reads
            // as an informational page whose only button is one guess away.
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp)
                    .padding(top = 16.dp, bottom = 8.dp),
            ) {
                Text(
                    text = stringResource(R.string.onboarding_step_counter, stepIndex + 1, steps.size),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LinearProgressIndicator(
                    progress = { (stepIndex + 1).toFloat() / steps.size.toFloat() },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 24.dp),
                )
                when (step) {
                    OnboardingStep.PRIVACY -> PrivacyStep()
                    OnboardingStep.LANGUAGE -> LanguageStep(
                        selectedIndex = if (language == AppLanguage.ARABIC) 0 else 1,
                        onSelect = { index ->
                            settings.setLanguage(if (index == 0) AppLanguage.ARABIC else AppLanguage.ENGLISH)
                        },
                    )
                    OnboardingStep.MODEL -> ModelStep(
                        profile = profile,
                        recommendation = recommendation,
                        installed = installed.isNotEmpty(),
                        progress = progress,
                        meteredDeclined = meteredDeclined,
                        onDownload = { recommendation.entry?.let(requestDownload) },
                        onRetry = { reason -> recommendation.entry?.let { retryDownload(it, reason) } },
                    )
                }
                if (step == OnboardingStep.MODEL && installed.isNotEmpty() && engine != null) {
                    Spacer(Modifier.height(20.dp))
                    ArabicSmokeTest(
                        engine = engine,
                        selectedModel = selectedModel,
                        downloadActive = downloadActive,
                    )
                }
            }
            HorizontalDivider()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp)
                    .navigationBarsPadding(),
            ) {
                when (step) {
                    OnboardingStep.PRIVACY, OnboardingStep.LANGUAGE -> {
                        Button(
                            onClick = { stepIndex = (stepIndex + 1).coerceAtMost(steps.lastIndex) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.onboarding_next))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            if (stepIndex > 0) {
                                TextButton(onClick = { stepIndex-- }) {
                                    Text(stringResource(R.string.onboarding_back))
                                }
                            } else {
                                Spacer(Modifier.height(0.dp))
                            }
                            TextButton(onClick = { requestFinish(true) }) {
                                Text(stringResource(R.string.onboarding_model_skip))
                            }
                        }
                    }
                    OnboardingStep.MODEL -> {
                        if (installed.isNotEmpty()) {
                            Button(onClick = { finish(false) }, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.onboarding_finish))
                            }
                        } else {
                            Button(
                                onClick = { recommendation.entry?.let(requestDownload) },
                                // A running transfer already owns the destination; a second tap must
                                // not start a parallel download from the pinned action.
                                enabled = recommendation.entry != null && !downloadActive,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(stringResource(R.string.onboarding_model_download))
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            // Wave-2 onboarding polish pulled in here: step 3 can go back too.
                            if (stepIndex > 0) {
                                TextButton(onClick = { stepIndex-- }) {
                                    Text(stringResource(R.string.onboarding_back))
                                }
                            } else {
                                Spacer(Modifier.height(0.dp))
                            }
                            TextButton(onClick = { requestFinish(true) }) {
                                Text(stringResource(R.string.onboarding_model_later))
                            }
                        }
                    }
                }
            }
        }
    }

    consentEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = { consentEntry = null },
            title = { Text(stringResource(R.string.models_licence_accept_title)) },
            text = { Text(stringResource(R.string.models_licence_accept_body, entry.displayName, entry.licence)) },
            confirmButton = {
                TextButton(onClick = {
                    consentStore.accept(entry.id, entry.licence)
                    consentEntry = null
                    // Continue the same flow the licence interrupted: ask about a metered network
                    // next, exactly as if the licence had already been accepted.
                    if (isMetered(activityContext)) {
                        meteredEntry = entry
                    } else {
                        startDownload(entry, null, false)
                    }
                }) {
                    Text(stringResource(R.string.models_licence_accept_action))
                }
            },
            dismissButton = {
                TextButton(onClick = { consentEntry = null }) {
                    Text(stringResource(R.string.models_cancel))
                }
            },
        )
    }

    meteredEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = {
                meteredEntry = null
                meteredDeclined = true
            },
            title = { Text(stringResource(R.string.onboarding_metered_title)) },
            text = { Text(stringResource(R.string.onboarding_metered_body, entry.sizeLabel)) },
            confirmButton = {
                TextButton(onClick = {
                    meteredEntry = null
                    startDownload(entry, null, true)
                }) {
                    Text(stringResource(R.string.onboarding_metered_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    meteredEntry = null
                    meteredDeclined = true
                }) {
                    Text(stringResource(R.string.models_cancel))
                }
            },
        )
    }
}

@Composable
private fun PrivacyStep() {
    ScreenTitle(stringResource(R.string.onboarding_privacy_title))
    SettingsNote(stringResource(R.string.onboarding_privacy_body))
    SettingsSection(title = stringResource(R.string.models_section_title)) {
        SettingsNote(stringResource(R.string.onboarding_privacy_local))
        SettingsNote(stringResource(R.string.onboarding_privacy_network))
        SettingsNote(stringResource(R.string.onboarding_privacy_no_telemetry))
    }
}

@Composable
private fun LanguageStep(selectedIndex: Int, onSelect: (Int) -> Unit) {
    ScreenTitle(stringResource(R.string.onboarding_language_title))
    SettingsNote(stringResource(R.string.onboarding_language_body))
    SettingsChoiceRow(
        label = stringResource(R.string.onboarding_language_title),
        options = listOf(
            stringResource(R.string.onboarding_language_arabic),
            stringResource(R.string.onboarding_language_english),
        ),
        selectedIndex = selectedIndex,
        onSelect = onSelect,
    )
}

@Composable
private fun ModelStep(
    profile: DeviceProfile,
    recommendation: Recommendation,
    installed: Boolean,
    progress: DownloadProgress?,
    meteredDeclined: Boolean,
    onDownload: () -> Unit,
    onRetry: (String?) -> Unit,
) {
    ScreenTitle(stringResource(R.string.onboarding_model_title))
    SettingsNote(stringResource(R.string.onboarding_model_body))
    // P0-1: the truth first. No demo engine exists in this build, and Library -> Models is where a
    // model comes from whenever the user chooses to install it later.
    SettingsNote(stringResource(R.string.onboarding_model_prerequisite))
    SettingsSection(title = stringResource(R.string.models_device_title)) {
        // COPY-09: one unit rule on this card — the same formatter and Latin units as storage.
        SettingsKeyValueRow(
            stringResource(R.string.models_device_ram),
            GgufFile.formatSize(profile.totalRamMb.toLong() * 1_000_000L),
        )
        SettingsKeyValueRow(stringResource(R.string.models_device_storage), GgufFile.formatSize(profile.availableStorageBytes))
        SettingsKeyValueRow(stringResource(R.string.models_device_android), "API " + profile.sdkInt.toString())
    }
    recommendation.entry?.let { entry ->
        SettingsSection(title = stringResource(R.string.models_recommended_title)) {
            SettingsKeyValueRow(entry.displayName, entry.sizeLabel)
            SettingsNote(
                stringResource(
                    when (recommendation.reason) {
                        RecommendationReason.RECOMMENDED -> R.string.models_recommended_why_recommended_fits
                        RecommendationReason.SMALLEST_THAT_FITS -> R.string.models_recommended_why_smallest_that_fits
                        RecommendationReason.NOTHING_FITS -> R.string.models_recommended_why_nothing_fits
                        RecommendationReason.EMPTY_CATALOGUE -> R.string.models_recommended_why_empty_catalogue
                    },
                ),
            )
            // P0-8: a sub-1B entry is a tutorial model, and the screen says so before the download
            // rather than after the first disappointing answer.
            when (ModelQuality.of(entry)) {
                ModelQuality.LIMITED -> SettingsNote(stringResource(R.string.onboarding_model_quality_limited))
                ModelQuality.STANDARD -> SettingsNote(stringResource(R.string.onboarding_model_quality_standard))
            }
            if (recommendation.storageTight) {
                SettingsNote(stringResource(R.string.models_storage_warning))
            }
            if (recommendation.ramTight) {
                SettingsNote(stringResource(R.string.models_ram_warning))
            }
        }
    }
    if (installed) {
        Text(
            text = stringResource(R.string.onboarding_model_installed),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 12.dp),
        )
    }
    progress?.let { current ->
        if (current.phase == DownloadPhase.DOWNLOADING || current.phase == DownloadPhase.QUEUED) {
            if (current.totalBytes > 0L) {
                LinearProgressIndicator(progress = { current.fraction }, modifier = Modifier.fillMaxWidth())
                Text(
                    text = stringResource(R.string.models_download_percent, current.percent) +
                        " · " + GgufFile.formatSize(current.bytesDownloaded) + " / " +
                        GgufFile.formatSize(current.totalBytes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            } else {
                // B5: the source did not say how large the file is (a user-supplied Hugging Face
                // file), so the bar stays indeterminate and no "0%" is invented.
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(
                    text = stringResource(R.string.models_download_size_unknown) +
                        " · " + GgufFile.formatSize(current.bytesDownloaded),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        } else if (current.phase == DownloadPhase.VERIFYING) {
            // P1-19: the phase word is the announcement; the percent text below changes per tick and
            // must not be a live region itself.
            Text(
                text = stringResource(R.string.models_download_verifying),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.statusLiveRegion(),
            )
        } else if (current.phase == DownloadPhase.FAILED) {
            // P0-4: name the real reason; only a metered refusal offers the data-consent retry.
            Text(
                text = downloadReasonText(current.reason),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.statusLiveRegion(),
            )
            TextButton(onClick = { onRetry(current.reason) }) {
                Text(
                    stringResource(
                        if (current.reason == DownloadReasons.NOT_UNMETERED) {
                            R.string.onboarding_metered_confirm
                        } else {
                            R.string.models_action_retry
                        },
                    ),
                )
            }
        }
    }
    if (meteredDeclined) {
        SettingsNote(stringResource(R.string.models_reason_not_unmetered))
    }
}

/**
 * P0-8: one Arabic question, one answer, before the user leaves onboarding.
 *
 * The test runs on the same engine the chat will use, so the answer is genuine rather than a demo.
 * An answer that is Latin-script-only is treated as a script mismatch — the exact failure the
 * audit found on the 1.5B model — and the retry adds an explicit Arabic instruction to the prompt.
 */
@Composable
private fun ArabicSmokeTest(
    engine: InferenceEngine,
    selectedModel: InstalledModel?,
    downloadActive: Boolean,
) {
    val status by engine.status.collectAsStateWithLifecycle()
    val question = stringResource(R.string.onboarding_smoke_prompt)
    val forcedPrompt = stringResource(R.string.onboarding_smoke_forced_prompt, question)
    val scope = rememberCoroutineScope()
    var streamJob by remember { mutableStateOf<Job?>(null) }
    var runGeneration by remember { mutableIntStateOf(0) }
    var running by remember { mutableStateOf(false) }
    var answer by remember { mutableStateOf("") }
    var failed by remember { mutableStateOf(false) }
    var mismatch by remember { mutableStateOf(false) }

    val ready = status is EngineStatus.Ready && !downloadActive
    // P0-8 follow-up: a sub-1B model is stated as a tutorial model beside the test, not only on the
    // download card, so a weak answer is expected rather than surprising.
    val limitedModel = (selectedModel?.sizeBytes ?: Long.MAX_VALUE) <=
        ModelQuality.LIMITED_SIZE_CEILING_BYTES

    fun start(reinforceArabic: Boolean) {
        // A stale stream's finally-block must not clear the state of the stream that replaced it.
        val generation = runGeneration + 1
        runGeneration = generation
        streamJob?.cancel()
        running = true
        answer = ""
        failed = false
        mismatch = false
        val prompt = if (reinforceArabic) forcedPrompt else question
        streamJob = scope.launch {
            try {
                engine.stream(prompt, emptyList()).collect { chunk ->
                    if (runGeneration != generation) return@collect
                    when (chunk) {
                        is EngineChunk.Delta -> answer += chunk.text
                        is EngineChunk.Completed -> Unit
                        is EngineChunk.Failed -> failed = true
                    }
                }
                if (runGeneration != generation) return@launch
                if (answer.isBlank()) {
                    failed = true
                } else if (!failed) {
                    mismatch = hasLatinButNoArabic(answer)
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Throwable) {
                if (runGeneration == generation) failed = true
            } finally {
                if (runGeneration == generation) running = false
            }
        }
    }

    fun cancelTest() {
        runGeneration += 1
        streamJob?.cancel()
        streamJob = null
        engine.stop()
        running = false
        answer = ""
        failed = false
        mismatch = false
    }

    // The model can be deleted (or the engine unloaded for another reason) mid-test; stop instead of
    // leaving a spinner that can never finish. A download in flight also keeps the test from starting,
    // because the engine is not ready while a model is still arriving.
    LaunchedEffect(status) {
        if (status !is EngineStatus.Ready && running) cancelTest()
    }

    // Leaving onboarding while a generation is streaming must not leak the collection.
    DisposableEffect(Unit) {
        onDispose {
            streamJob?.cancel()
            engine.stop()
        }
    }

    SettingsSection(title = stringResource(R.string.onboarding_smoke_title)) {
        SettingsNote(stringResource(R.string.onboarding_smoke_body))
        if (limitedModel) {
            SettingsNote(stringResource(R.string.onboarding_model_quality_limited))
        }
        SettingsNote(stringResource(R.string.onboarding_smoke_question, question))
        Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            if (downloadActive) {
                Text(
                    text = stringResource(R.string.onboarding_smoke_wait_loading),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else if (!ready) {
                Text(
                    text = stringResource(
                        if (status is EngineStatus.Failed) {
                            R.string.onboarding_smoke_failed
                        } else {
                            R.string.onboarding_smoke_wait_loading
                        },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Button(onClick = { if (!running) start(false) }, enabled = !running) {
                    Text(stringResource(R.string.onboarding_smoke_action))
                }
            }
            if (running) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.onboarding_smoke_running),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // Cancel is explicit and local: it stops generation and returns to the testable state
                // without leaving onboarding or touching the installed model.
                TextButton(onClick = { cancelTest() }) {
                    Text(stringResource(R.string.models_cancel))
                }
            }
            if (failed && !running) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.onboarding_smoke_failed),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                TextButton(onClick = { start(false) }, enabled = ready) {
                    Text(stringResource(R.string.models_action_retry))
                }
            }
            if (answer.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = answer,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 12,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (mismatch && !running) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.onboarding_smoke_mismatch),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                TextButton(onClick = { start(true) }, enabled = ready) {
                    Text(stringResource(R.string.onboarding_smoke_retry_arabic))
                }
            } else if (answer.isNotBlank() && !running && !failed) {
                TextButton(onClick = { start(false) }, enabled = ready) {
                    Text(stringResource(R.string.onboarding_smoke_retry))
                }
            }
        }
    }
}

/** The real download failure, mapped once so every reason has its own sentence. */
@Composable
private fun downloadReasonText(reason: String?): String = stringResource(
    when (reason) {
        DownloadReasons.NOT_UNMETERED -> R.string.models_reason_not_unmetered
        DownloadReasons.STORAGE_LOW -> R.string.models_reason_storage_low
        DownloadReasons.NETWORK -> R.string.models_reason_network
        DownloadReasons.HTTP -> R.string.models_reason_http
        DownloadReasons.CHECKSUM -> R.string.models_reason_checksum
        DownloadReasons.IO -> R.string.models_reason_io
        DownloadReasons.INVALID_MODEL -> R.string.models_reason_invalid_model
        DownloadReasons.CANCELLED -> R.string.models_reason_cancelled
        DownloadReasons.RANGE_UNSUPPORTED -> R.string.models_reason_range_unsupported
        DownloadReasons.OFFLINE_MODE -> R.string.models_reason_offline_mode
        // P0-7: the queue now reports HTTP statuses as typed reasons; onboarding must not fold
        // them back into "connection dropped".
        DownloadReasons.HTTP_AUTH -> R.string.models_reason_http_auth
        DownloadReasons.HTTP_NOT_FOUND -> R.string.models_reason_http_not_found
        DownloadReasons.HTTP_RATE_LIMITED -> R.string.models_reason_http_rate_limited
        DownloadReasons.HTTP_SERVER -> R.string.models_reason_http_server
        else -> R.string.models_reason_generic
    },
)

/**
 * P0-4: the question the download queue would ask, asked here because feature/models cannot depend
 * on the app's DownloadBridge. Same semantics: a metered connection means "ask", never "guess".
 */
private fun isMetered(context: Context): Boolean {
    val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return true
    val capabilities = manager.getNetworkCapabilities(manager.activeNetwork) ?: return true
    return !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
}

/** Latin-only answers are the mismatch the audit recorded; mixed answers are legitimately Arabic. */
private fun hasLatinButNoArabic(text: String): Boolean {
    val hasArabic = text.any { it.code in 0x0600..0x06FF }
    val hasLatin = text.any { it in 'A'..'Z' || it in 'a'..'z' }
    return !hasArabic && hasLatin
}
