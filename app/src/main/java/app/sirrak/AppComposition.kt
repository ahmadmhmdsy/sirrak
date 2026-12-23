package app.sirrak

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.util.Log
import app.sirrak.backup.AndroidBackupService
import app.sirrak.core.runtime.AppConfig
import app.sirrak.core.runtime.AttachmentStore
import app.sirrak.core.runtime.AppConfigLoader
import app.sirrak.core.runtime.AppContext
import app.sirrak.core.runtime.AppNavigator
import app.sirrak.core.runtime.ComposerTextRequests
import app.sirrak.core.runtime.ContentRepository
import app.sirrak.core.runtime.ContextWindowProvider
import app.sirrak.core.runtime.ConversationLibrary
import app.sirrak.core.runtime.ConversationRecovery
import app.sirrak.core.runtime.GenerationContinuation
import app.sirrak.core.runtime.InstalledModel
import app.sirrak.core.runtime.ModelIdentity
import app.sirrak.core.runtime.ModelSettingsStore
import app.sirrak.core.runtime.ModelStore
import app.sirrak.core.runtime.Plugin
import app.sirrak.core.models.AndroidDeviceProbe
import app.sirrak.core.models.CatalogueEntry
import app.sirrak.core.models.DeviceProfileProvider
import app.sirrak.core.models.DownloadProgress
import app.sirrak.core.models.DownloadQueueService
import app.sirrak.core.models.LicenceConsentStore
import app.sirrak.core.models.ModelFitEngine
import app.sirrak.core.models.ModelCatalogueProvider
import app.sirrak.core.models.ModelDownloader
import app.sirrak.core.models.NetworkPolicy
import app.sirrak.core.models.OnboardingStore
import app.sirrak.core.lab.LabAudioService
import app.sirrak.core.lab.LabDraftStore
import app.sirrak.core.lab.LabOcrPackageInstaller
import app.sirrak.core.lab.LabOcrPackages
import app.sirrak.core.lab.LabOcrService
import app.sirrak.core.privacy.AiReportQueue
import app.sirrak.core.privacy.NetworkAudit
import app.sirrak.core.privacy.OfflineModeStore
import app.sirrak.core.rag.ExtractorRegistry
import app.sirrak.core.rag.RagService
import app.sirrak.core.rag.defaultExtractors
import app.sirrak.core.runtime.PresetRepository
import app.sirrak.core.runtime.LicenceRegistry
import app.sirrak.core.speech.DictationLanguage
import app.sirrak.core.speech.DictationSettings
import app.sirrak.core.speech.SpeechModelStore
import app.sirrak.core.speech.TranscriptionEngine
import app.sirrak.media.FileMediaLibrary
import app.sirrak.media.FileMediaStore
import app.sirrak.media.MediaLibrary
import app.sirrak.media.RagMediaIndex
import app.sirrak.core.runtime.PrivacyConfig
import app.sirrak.core.runtime.SettingsService
import app.sirrak.core.runtime.UpdateSettings
import app.sirrak.core.runtime.SharedIntake
import app.sirrak.diagnostics.AndroidDiagnosticsFacts
import app.sirrak.diagnostics.DiagnosticsLog
import app.sirrak.diagnostics.DiagnosticsService
import app.sirrak.engine.embeddings.LiteRtEmbeddingProviderFactory
import app.sirrak.isolation.RemoteEmbeddingProviderFactory
import app.sirrak.isolation.RemoteLabOcrService
import app.sirrak.engine.llamacpp.LlamaCppEngine
import app.sirrak.downloads.DownloadBridge
import app.sirrak.downloads.DownloadPort
import app.sirrak.downloads.QueueFileStore
import app.sirrak.rag.PdfBoxExtractor
import app.sirrak.feature.chat.ChatPlugin
import app.sirrak.feature.lab.LabPlugin
import app.sirrak.lab.FileLabDraftStore
import app.sirrak.feature.models.ModelManagerPlugin
import app.sirrak.feature.privacy.PrivacyPlugin
import app.sirrak.feature.settings.SettingsPlugin
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/**
 * The composition manifest: the one place that names feature plugins, plus the one place that picks
 * the engine implementation from config. Adding a feature is a Gradle module, one line here, and
 * (optionally) a line in assets/config/app.json. Removing it is the same in reverse.
 */
object AppComposition {

    private const val CONFIG_ASSET = "config/app.json"
    private const val TAG = "SirrakComposition"

    fun build(application: Application): AppContext {
        val config = loadConfig(application)
        val context = AppContext(config)

        // Host services: things no feature should have to know how to construct.
        context.provideService(Context::class.java, application.applicationContext)
        context.provideService(AppNavigator::class.java, AppNavigator(initial = null), owner = "host:navigation")
        // 2.2.1: the Library is a destination with segments, so surfaces that must open its download
        // desk record a one-shot request before selecting the destination (no dead page ids).
        context.provideService(
            LibrarySegmentRequest::class.java,
            LibrarySegmentRequest(),
            owner = "host:library-segments",
        )
        val content = AssetContentRepository(application, config)
        context.provideService(ContentRepository::class.java, content, owner = "host:content")
        context.provideService(PresetRepository::class.java, content, owner = "host:presets")
        val settingsService = SharedPrefsSettingsService(application, config)
        context.provideService(
            SettingsService::class.java,
            settingsService,
            owner = "host:settings",
        )
        val modelStore = FileModelStore(application)
        context.provideService(
            ModelStore::class.java,
            modelStore,
            owner = "host:models",
        )
        // 1.9 A-4: the local diagnostics ring and its reporter. The ring is bounded and whitelisted
        // (see diagnostics/README.md); the report is only built when the user asks for one.
        val diagnosticsLog = DiagnosticsLog(File(application.filesDir, "diagnostics/events.log"))
        val diagnosticsService = DiagnosticsService(
            log = diagnosticsLog,
            facts = AndroidDiagnosticsFacts(
                context = application,
                appVersionName = BuildConfig.VERSION_NAME,
                appVersionCode = BuildConfig.VERSION_CODE,
                flavour = BuildConfig.STORE,
                engineProvider = config.engine.provider,
                selectedModel = { modelStore.selected.value },
            ),
        )
        context.provideService(
            DiagnosticsService::class.java,
            diagnosticsService,
            owner = "host:diagnostics",
        )
        diagnosticsService.recordStart(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE, BuildConfig.STORE)
        // M7: attachment bytes and metadata live in app-private storage, one directory per
        // conversation. The chat feature only sees the AttachmentStore seam.
        val attachmentStore = FileAttachmentStore(application.filesDir)
        // M6: the conversation library owns durability. The M3 single file is imported once on first
        // read and kept as conversation.json.migrated, so a rollback is a file rename (doc 20).
        // It is also the recovery: only it knows which files a stopped process left half written.
        val conversationLibrary = FileConversationLibrary(application.filesDir, attachments = attachmentStore)
        context.provideService(
            ConversationLibrary::class.java,
            conversationLibrary,
            owner = "host:conversations",
        )
        context.provideService(
            ConversationRecovery::class.java,
            conversationLibrary,
            owner = "host:conversation-recovery",
        )
        // The chat meter must know the window the engine was actually loaded with, not the model's
        // training maximum: config is the one owner of that number.
        context.provideService(
            ContextWindowProvider::class.java,
            ContextWindowProvider { config.engine.contextTokens },
            owner = "host:context-window",
        )
        context.provideService(
            ModelSettingsStore::class.java,
            FileModelSettingsStore(application.filesDir),
            owner = "host:model-settings",
        )
        context.provideService(
            ModelIdentity::class.java,
            FingerprintModelIdentity(File(application.filesDir, "model_keys.json")),
            owner = "host:model-identity",
        )
        context.provideService(AttachmentStore::class.java, attachmentStore, owner = "host:attachments")
        // M10: one host-owned channel from any feature to the chat composer. The voice feature
        // appends transcripts; the chat screen drains them. Neither feature imports the other.
        val composerTextRequests = ComposerTextRequests()
        context.provideService(
            ComposerTextRequests::class.java,
            composerTextRequests,
            owner = "host:composer-text",
        )
        // 1.9 T6: the Activity hands a shared text or a tile tap to the chat screen through this
        // intake; it is state (not a replayless flow), so a cold start cannot drop the request.
        val sharedIntake = SharedIntake()
        context.provideService(
            SharedIntake::class.java,
            sharedIntake,
            owner = "host:shared-intake",
        )
        // 2.0 B1: one seam for bounded continuation. The chat store reports whether an answer is
        // streaming; the Activity starts the foreground service when the app leaves and stops it on
        // return. The seam cannot start work: only an answer the user already asked for continues.
        val generationContinuation = GenerationContinuation()
        context.provideService(
            GenerationContinuation::class.java,
            generationContinuation,
            owner = "host:generation-continuation",
        )
        // M11: model manager. The catalogue is an asset, the device report is measured, and one
        // host-owned downloader serialises downloads so two 1 GB files never race for storage. The
        // scope lives with the graph: leaving the app cancels an in-flight download, and the .part
        // file makes it resume on the next start.
        val catalogueProvider = AssetModelCatalogue(application.assets, config.content.catalog)
        context.provideService(
            ModelCatalogueProvider::class.java,
            catalogueProvider,
            owner = "host:model-catalogue",
        )
        // UX rework P1: the fit arithmetic and the measured device snapshot are host services so the
        // chip, the Library, the model page and the download gate all quote the same numbers.
        val deviceProbe = AndroidDeviceProbe(application)
        context.provideService(AndroidDeviceProbe::class.java, deviceProbe, owner = "host:device-capacity")
        context.provideService(ModelFitEngine::class.java, ModelFitEngine(), owner = "host:model-fit")
        // docs/58 W2: one three-run timing store for the Library cards and the model page.
        context.provideService(ModelTimingStore::class.java, ModelTimingStore(application), owner = "host:model-timings")
        context.provideService(
            DeviceProfileProvider::class.java,
            AndroidDeviceProfiler(application),
            owner = "host:device-profile",
        )
        context.provideService(
            OnboardingStore::class.java,
            SharedPrefsOnboardingStore(application),
            owner = "host:onboarding",
        )
        context.provideService(
            LicenceConsentStore::class.java,
            SharedPrefsLicenceConsentStore(application),
            owner = "host:model-consent",
        )
        // P3 privacy surfaces. One SharedPreferences file backs the offline-only switch, the bounded
        // on-device network log and the local AI-output report queue; app.json declares the endpoints,
        // so the privacy screen is data-driven and the transport records what it actually contacted.
        context.provideService(
            PrivacyConfig::class.java,
            config.privacy,
            owner = "host:privacy-config",
        )
        val offlineModeStore = SharedPrefsOfflineModeStore(application, config.privacy.offlineByDefault)
        context.provideService(
            OfflineModeStore::class.java,
            offlineModeStore,
            owner = "host:offline-mode",
        )
        // 1.9 A-7: one user-controlled archive of chats, attachments, library, document index and the
        // curated settings. The format and the whitelist live in app.sirrak.backup; this wiring only
        // supplies the real directories and the version the manifest records.
        context.provideService(
            AndroidBackupService::class.java,
            AndroidBackupService(
                context = application,
                filesDir = application.filesDir,
                settings = settingsService,
                offlineMode = offlineModeStore,
                appVersionName = BuildConfig.VERSION_NAME,
                appVersionCode = BuildConfig.VERSION_CODE,
            ),
            owner = "host:backup",
        )
        val networkAudit = NetworkAudit(SharedPrefsNetworkAuditStore(application))
        context.provideService(NetworkAudit::class.java, networkAudit, owner = "host:network-audit")
        val reportQueue = AiReportQueue(SharedPrefsAiReportStore(application))
        context.provideService(AiReportQueue::class.java, reportQueue, owner = "host:ai-reports")

        // 2.4.0: the optional, off-by-default update check. It reuses the on-device network log and
        // the offline-only switch; no request is made until the user turns it on in Settings, and the
        // scope lives with the graph so a check cannot outlive the app. The notification opens the
        // public GitHub release page because this APK is installed outside Play.
        val updateSettings = SharedPrefsUpdateSettings(application)
        context.provideService(
            UpdateSettings::class.java,
            updateSettings,
            owner = "host:update-settings",
        )
        val updateScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val updateService = UpdateService(
            settings = updateSettings,
            checker = GitHubUpdateChecker(
                audit = networkAudit,
                offlineMode = offlineModeStore,
                userAgent = "Sirrak/" + BuildConfig.VERSION_NAME + " (Android; update check)",
            ),
            currentVersion = BuildConfig.VERSION_NAME,
            scope = updateScope,
            onAvailable = { release -> UpdateNotifications.available(application, release) },
        )
        context.provideService(UpdateService::class.java, updateService, owner = "host:update-check")
        context.registerEffect("host:update-check") { updateScope.cancel() }

        // P3.2: the licence/SBOM registry is an asset (app.json -> licences.assetPath). The About
        // screen renders it and the checked-in NOTICE is generated from the same entries, so a new
        // component is one JSON edit rather than a hardcoded licence row.
        context.provideService(
            LicenceRegistry::class.java,
            AssetLicenceRegistry(application.assets, config.licences.assetPath).registry(),
            owner = "host:licences",
        )

        val downloadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        // One policy instance: the downloader enforces it and the download bridge asks it before an
        // automatic start, so both layers answer the same question the same way.
        val networkPolicy = AndroidNetworkPolicy(application, offlineModeStore)
        val downloader = ModelDownloader(
                transport = HttpDownloadTransport(audit = networkAudit, endpointId = "model_download"),
                networkPolicy = networkPolicy,
                storage = AndroidStorageProbe(application.filesDir),
                scope = downloadScope,
                stagingDir = File(application.filesDir, "model_downloads"),
                // P3.4: while a transfer runs, keep the process alive with a dataSync foreground
                // service. The downloader stays pure Kotlin; this host lambda is the only Android tie.
                onActiveChanged = { active ->
                    if (active) DownloadService.start(application)
                },
        )
        context.provideService(ModelDownloader::class.java, downloader, owner = "host:model-downloader")
        // G3/G5: the persisted queue owns the list of requested downloads, so a second request becomes
        // a visible row instead of a silent drop and a process death loses no intent. The bridge drives
        // the single downloader; the adoption coordinator finishes the staging -> store step.
        val downloadBridge = DownloadBridge(
            store = QueueFileStore(File(application.filesDir, "download_queue.json")),
            port = ModelDownloaderPort(downloader, networkPolicy),
            catalogue = catalogueProvider,
            clock = System::currentTimeMillis,
            scope = downloadScope,
            // SI-P0-1: the queue asks the same policy the downloader enforces before it starts a row.
            // Offline-only now parks the pump instead of starting a transfer that can only fail.
            blockedReason = networkPolicy::blockedReason,
        )
        downloadBridge.load { problems ->
            if (problems.isNotEmpty()) Log.w(TAG, "download queue problems: $problems")
        }
        // Stale-card fix: an INSTALLED row is a reference to a model-store file, not a second source of
        // truth. Reconcile once after load (so the first launch after this upgrade removes a ghost row)
        // and then on every store emission, which covers deletion through any screen, imports and
        // orphan cleanup without teaching every call site to update the queue. Only INSTALLED rows are
        // eligible, so this cannot start, pause or cancel a transfer.
        fun reconcileDownloadRows(models: List<InstalledModel>) {
            runCatching {
                val removed = downloadBridge.reconcileInstalled { task ->
                    InstalledMatch.isOnDevice(task, models)
                }
                if (removed.isNotEmpty()) Log.i(TAG, "removed stale installed download rows: $removed")
            }.onFailure { Log.w(TAG, "could not reconcile installed download rows", it) }
        }
        reconcileDownloadRows(modelStore.models.value)
        downloadScope.launch {
            modelStore.models.collect { models -> reconcileDownloadRows(models) }
        }
        // P1-04: a row parked because the link was metered ("waiting for Wi-Fi") has no screen to
        // poke it; the system callback is the only signal that the unmetered link returned. The
        // bridge decides whether anything may start, so this cannot bypass the consent rule.
        val connectivity =
            application.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val downloadNetworkCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                downloadScope.launch { downloadBridge.onNetworkAvailable() }
            }
        }
        runCatching { connectivity?.registerDefaultNetworkCallback(downloadNetworkCallback) }
        context.registerEffect("host:download-connectivity") {
            runCatching { connectivity?.unregisterNetworkCallback(downloadNetworkCallback) }
        }
        context.provideService(
            DownloadBridge::class.java,
            downloadBridge,
            owner = "host:download-queue",
        )
        // J-P0-1: features cannot name the app-module bridge, so the same instance is also offered
        // under the pure-core seam. The first-run screen enqueues here instead of driving the
        // downloader directly, which gives that transfer a visible row and host adoption.
        context.provideService(
            DownloadQueueService::class.java,
            downloadBridge,
            owner = "host:download-queue",
        )
        // 2.1.0: a finished or failed transfer posts one result notification even when the app is in
        // the background or on a screen that does not render the queue. It observes the persisted
        // queue, so INSTALLED means the store really accepted the file (see the class contract).
        DownloadResultsNotifier(application, downloadBridge, downloadScope)
        // One observer owns the staging -> store step, so a finished download becomes a model even if
        // the screen that started it is gone.
        context.provideService(
            ModelAdoptionCoordinator::class.java,
            ModelAdoptionCoordinator(
                downloader = downloader,
                store = modelStore,
                catalogue = catalogueProvider,
                bridge = downloadBridge,
                scope = downloadScope,
            ),
            owner = "host:model-adoption",
        )
        context.registerEffect("host:model-downloader") { downloadScope.cancel() }

        // 2.10 step 13 (X4/AC-12): read the app-start isolation switch once. It selects the remote
        // wrappers for dictation, OCR and document-search embeddings as well as the chat engine;
        // default off keeps every engine in-process.
        val isolationEnabled = EngineIsolationPreference(application).enabled
        // M8: document grounding. Originals, chunks and vectors live in app-private storage; the
        // embedding model is user-imported (never bundled, per the Gemma terms) and opened lazily.
        // PDFBox needs one process-wide asset initialisation, performed on the first PDF import.
        val embeddingStore = FileEmbeddingModelStore(
            rootDir = application.filesDir,
            factory = if (isolationEnabled) {
                RemoteEmbeddingProviderFactory(application)
            } else {
                LiteRtEmbeddingProviderFactory()
            },
        )
        val pdfInitialisation = lazy { PDFBoxResourceLoader.init(application) }
        val extractors = ExtractorRegistry(
            defaultExtractors() + PdfBoxExtractor(initialize = { pdfInitialisation.value }),
        )
        // 1.8 single copy: the media shelf owns the bytes of a media-backed document; the RAG
        // document links to that file instead of keeping a second copy. The resolver is a function
        // because the media library itself needs the repository for indexing (one-way composition).
        val ragStore = FileRagStore(application.filesDir)
        val mediaStore = FileMediaStore(application.filesDir)
        // 1.8 W1: the cascade that deletes a chat's Temporary media is fire-and-forget, so the graph
        // owns a scope for it. Cancelled with the rest of the graph.
        val mediaScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        context.registerEffect("host:media-lifecycle") { mediaScope.cancel() }
        var mediaLibraryRef: MediaLibrary? = null
        val ragRepository = RagRepository(
            store = ragStore,
            embeddings = embeddingStore,
            extractors = extractors,
            originResolver = MediaRagOriginResolver { mediaLibraryRef },
        )
        context.provideService(RagService::class.java, ragRepository, owner = "host:rag")
        // M8/P5: the media shelf is a host service now, not a private member of the Library plugin:
        // the chat cascade and the single-copy migration both need the same instance.
        val mediaLibrary = FileMediaLibrary(
            store = mediaStore,
            index = RagMediaIndex(ragRepository),
            transcriber = AndroidAudioTranscriber(
                engine = { runCatching { context.service(TranscriptionEngine::class.java) }.getOrNull() },
                models = { runCatching { context.service(SpeechModelStore::class.java) }.getOrNull() },
            ),
        )
        mediaLibraryRef = mediaLibrary
        context.provideService(MediaLibrary::class.java, mediaLibrary, owner = "host:media")
        // 1.8 W1 startup reconciliation: a crash can delete a chat before its media cascade ran, so the
        // shelf is told which conversations still exist and drops Temporary items whose chat is gone.
        val knownConversations = runCatching {
            context.service(ConversationLibrary::class.java).list().map { it.id }.toSet()
        }.getOrNull()
        if (knownConversations != null) {
            mediaScope.launch {
                runCatching { mediaLibrary.reconcileConversations(knownConversations) }
                    .onSuccess {
                        Log.i(TAG, "conversation media reconciled against " + knownConversations.size + " conversations")
                    }
                    .onFailure { error -> Log.w(TAG, "conversation media reconciliation failed", error) }
            }
        }
        // Runs before the UI reads the library: links the historical duplicates it can prove equal
        // and reclaims their second copy. A failure keeps the duplicates and never blocks startup.
        runCatching { RagSingleCopyMigration(application.filesDir, ragStore, mediaStore).migrate() }
            .onSuccess { report ->
                Log.i(
                    TAG,
                    "single-copy migration: state=" + report.state + " linked=" + report.linked.size +
                        " reclaimed=" + report.bytesReclaimed + "B problems=" + report.problems.size,
                )
                report.problems.forEach { problem -> Log.w(TAG, "single-copy migration: " + problem) }
            }
            .onFailure { error -> Log.w(TAG, "single-copy migration failed; duplicates kept", error) }
        context.provideService(
            FileEmbeddingModelStore::class.java,
            embeddingStore,
            owner = "host:embeddings",
        )

        // 2.2.0 Lab: the OCR engine is a host binding. The Lab feature asks the container for the
        // core:lab seam and names no Tesseract type, so the engine stays swappable.
        // 2.3.0: the optional Arabic OCR Nano package is downloaded on request and preferred once it
        // is verified; [LabOcrEngines] owns that choice and falls back to the built-in engine when the
        // package cannot be opened. The transfer uses the same audited transport and policy as models
        // and keeps the process alive through the existing foreground service.
        val ocrPackages = LabOcrPackageInstaller(
            rootDir = application.filesDir,
            transport = HttpDownloadTransport(audit = networkAudit, endpointId = "model_download"),
            networkPolicy = networkPolicy,
            storage = AndroidStorageProbe(application.filesDir),
            scope = downloadScope,
            onActiveChanged = { active ->
                if (active) DownloadService.start(application)
            },
        )
        context.provideService(LabOcrPackages::class.java, ocrPackages, owner = "host:lab-ocr-packages")
        val labOcr: LabOcrService
        val labOcrClose: () -> Unit
        if (isolationEnabled) {
            val remote = RemoteLabOcrService(application)
            labOcr = remote
            labOcrClose = { remote.close() }
        } else {
            val inProcess = LabOcrEngines(application, ocrPackages)
            labOcr = inProcess
            labOcrClose = { inProcess.close() }
        }
        context.provideService(LabOcrService::class.java, labOcr, owner = "host:lab-ocr")
        context.registerEffect("host:lab-ocr") { labOcrClose() }

        // 2.2.5 (J-P0-2): the Lab drafts live in one small JSON file so a run and its edited text
        // outlive the page and the process; the feature owns the codec, the host owns the path.
        context.provideService(
            LabDraftStore::class.java,
            FileLabDraftStore(application.filesDir),
            owner = "host:lab-drafts",
        )

        // 2.2.0 Lab audio task: one host service over the speech decoder and the selected Whisper model.
        // The seams resolve lazily because the speech services are provided by the Asr plugin below.
        context.provideService(
            LabAudioService::class.java,
            AndroidLabAudioService(
                context = application,
                engine = { runCatching { context.service(TranscriptionEngine::class.java) }.getOrNull() },
                models = { runCatching { context.service(SpeechModelStore::class.java) }.getOrNull() },
                language = {
                    runCatching { context.service(DictationSettings::class.java).language.value }
                        .getOrDefault(DictationLanguage.AUTO)
                },
            ),
            owner = "host:lab-audio",
        )

        // The engine is a host-level choice, not a feature: exactly one InferenceEngine provider is
        // installed, selected by config. Feature modules never name a concrete engine.
        // 2.9 (docs/90 §8): the isolated engine is chosen here, once, at app start, using the
        // switch read above. It is off by default; see EngineIsolationPreference.
        val enginePlugin = resolveEnginePlugin(
            application = application,
            config = config,
            isolated = isolationEnabled,
        ) { reason ->
            diagnosticsLog.recordEngineExit(reason)
        }
        val manifest: List<Plugin> = listOf(
            LibraryPlugin(application, rag = ragRepository),
            enginePlugin,
            RagPlugin(ragRepository, embeddingStore),
            AboutPlugin(),
            // M9: the app supplies the Android image preparer; the chat feature only sees the seam.
            ChatPlugin(
                attachments = attachmentStore,
                rag = ragRepository,
                imagePreparer = AndroidImagePreparer(),
                composerTextRequests = composerTextRequests,
                // 1.9 T6: share-sheet text and quick-settings tile requests enter here.
                sharedIntake = sharedIntake,
                // docs/58 W3: the host knows the models and can move the engine; chat only asks.
                retryHost = AppRetryModelHost(context),
                // 1.8 W1: a document imported "Temporary for this chat" is owned by the chat.
                conversationMedia = MediaConversationGateway(mediaLibrary, mediaScope),
                // 1.8 personas: the curated records are content; the chat resolves the prompt and
                // greeting in the language the reader chose, without owning a second store.
                promptPresets = content.promptPresets.presets,
                language = settingsService.language,
                // 2.0 B1: bounded continuation of an already-streaming answer.
                continuation = generationContinuation,
                // 2.7.1: an unknown free size (0) is not "full", so it stays silent.
                freeBytes = { AndroidStorageProbe(application.filesDir).freeBytes().takeIf { it > 0 } },
                onSaveFailure = { diagnosticsLog.recordSaveFailure("conversations", it) },
                // 2.7.1 (UI-2, D-2): "Get a model" only when no model is selected, so a held model
                // never looks deleted.
                selectedModel = modelStore.selected,
            ),
            SettingsPlugin(),
            // 2.4.0: the opt-in update check door and page; off by default.
            UpdatePlugin(),
            // M10: dictation. Asr installs the engine/store/recorder/controller; Voice contributes the
            // mic, the status strip and the Settings card, and bridges transcripts to the composer.
            AsrPlugin(application),
            // M13: read-aloud through the system voice. The host binds the engine; Voice adds the
            // per-answer action and the Settings state card. No voice data is shipped.
            ReadAloudPlugin(application),
            // 1.8: the deterministic tool row (calculator, date, units) behind explicit buttons.
            // The host owns the OFF/buttons switch and the allowlist; no model-chosen call exists.
            ToolsPlugin(application),
            VoicePlugin(),
            // M11: model manager + onboarding. The plugin owns the Settings card and the onboarding
            // screens; the host above owns the catalogue, the device report and the downloader.
            ModelManagerPlugin(),
            // 2.2.0: the Lab tab. In 2.2.0 it lists the OCR task; the audio-file task joins it in M4.
            LabPlugin(),
            // P3: privacy surfaces. The host above owns the stores and the endpoint registry; the
            // plugin contributes the Settings group and the per-answer report action. Flipping
            // offline-only on cancels a running download through this host hook.
            PrivacyPlugin(
                appLabel = "Sirrak",
                modelLabel = {
                    context.service(ModelStore::class.java).selected.value?.displayName.orEmpty()
                },
                onOfflineEnabled = {
                    // 2.2.1: cancel through the queue when a persisted row owns the transfer. A raw
                    // downloader cancel left that row ACTIVE for ever, and the Library then showed a
                    // running download that no service was serving.
                    runCatching {
                        val bridge = context.service(DownloadBridge::class.java)
                        val queued = bridge.active()
                        if (queued != null) {
                            bridge.cancel(queued.id)
                        } else {
                            context.service(ModelDownloader::class.java).cancel()
                        }
                    }
                    // SI-P0-1: the model download was never the only in-flight transfer. A speech-model
                    // install and an embedding install run on their own acquisition scopes; without this
                    // they kept issuing the remaining file GETs after the user turned offline-only on.
                    // Both owners cancel their own work and clean their partial files; a failure to
                    // resolve one (plugin disabled in this build) must not stop the others.
                    runCatching {
                        context.service(app.sirrak.core.speech.SpeechModelInstaller::class.java).cancel()
                    }
                    runCatching { context.service(EmbeddingAcquirer::class.java).cancel() }
                },
                // SI-P0-1: the pump parked the queue while the policy blocked transfers. Leaving the
                // mode must release it, or a QUEUED row would wait for a restart it no longer needs.
                onOfflineDisabled = {
                    runCatching { context.service(DownloadBridge::class.java).pump() }
                },
            ),
            HfPlugin(),
            // 1.9 A-4: one Settings door with the local report; no network, no background work.
            DiagnosticsPlugin(appLabel = "Sirrak"),
            // 1.9 A-7: one user-chosen backup document; restore verifies every byte before writing.
            BackupPlugin(),
        )
        val ordered = resolveManifest(manifest, config)
        val order = context.install(ordered)
        Log.i(TAG, "Installed plugins: $order")
        return context
    }

    /**
     * Picks the engine plugin for [config]. A typo cannot silently produce two InferenceEngine
     * providers: unknown ids fall back to the demo engine in release, and fail loudly in debug.
     */
    internal fun resolveEnginePlugin(
        application: Application,
        config: AppConfig,
        isolated: Boolean = false,
        onEngineExit: (String) -> Unit = {},
    ): Plugin {
        if (!BuildConfig.NATIVE_ENGINE_ENABLED && config.engine.provider == LlamaCppEngine.ID) {
            // Step 15: a UI-only debug APK has no native engine; compose the demo engine instead.
            Log.w(TAG, "native engine is not in this build (-PsirrakNativeEngine=false); using demo engine")
            return DemoEnginePlugin(application)
        }
        val isolate = isolated && EngineIsolationPreference.isAllowlisted(config.engine.provider)
        return when (val provider = config.engine.provider) {
            LlamaCppEngine.ID -> LlamaCppPlugin(application, config, onEngineExit, isolated = isolate)
            DemoInferenceEngine.ID -> DemoEnginePlugin(application)
            else -> {
                val message = "engine.provider='$provider' has no engine plugin in this build"
                if (BuildConfig.DEBUG) error(message) else Log.w(TAG, "$message; using demo engine")
                DemoEnginePlugin(application)
            }
        }
    }

    /**
     * Applies `features.enabled`/`features.order` from the asset config to the compile-time manifest.
     * Empty `enabled` means "everything in the manifest", so removing a feature is exactly one manifest
     * line. Stale ids in the JSON are logged and ignored rather than crashing the app: the config is a
     * safe override layer, while compile-time membership stays authoritative. Package-internal so the
     * composition unit test drives the same function the app calls.
     */
    internal fun resolveManifest(manifest: List<Plugin>, config: AppConfig): List<Plugin> {
        val byId = manifest.associateBy { it.id }
        val requested = if (config.features.enabled.isEmpty()) byId.keys.toList() else config.features.enabled
        val staleEnabled = requested.filterNot { byId.containsKey(it) }
        val staleOrder = config.features.order.filterNot { byId.containsKey(it) }
        if (staleEnabled.isNotEmpty() || staleOrder.isNotEmpty()) {
            Log.w(TAG, "config names plugins not in this manifest, ignored: enabled=$staleEnabled order=$staleOrder")
        }
        val enabled = requested.filter { byId.containsKey(it) }
        return if (config.features.order.isEmpty()) {
            manifest.filter { it.id in enabled }
        } else {
            manifest.filter { it.id in enabled }.sortedBy { plugin ->
                val index = config.features.order.indexOf(plugin.id)
                if (index >= 0) index else Int.MAX_VALUE
            }
        }
    }

    private fun loadConfig(application: Application): AppConfig {
        val raw = application.assets.open(CONFIG_ASSET).bufferedReader().use { it.readText() }
        val parsed = runCatching { AppConfigLoader.parse(raw) }
            .getOrElse { error ->
                if (BuildConfig.DEBUG) {
                    throw IllegalStateException("$CONFIG_ASSET is not valid: ${error.message}", error)
                }
                Log.e(TAG, "$CONFIG_ASSET is not valid; using defaults", error)
                return AppConfig()
            }
        val problems = AppConfigLoader.validate(parsed)
        if (problems.isNotEmpty()) {
            if (BuildConfig.DEBUG) error("$CONFIG_ASSET is invalid: $problems")
            Log.w(TAG, "$CONFIG_ASSET is invalid; using defaults: $problems")
            return AppConfig()
        }
        return parsed
    }
}

/**
 * The bridge's view of the one network engine: it reads the same policy the downloader enforces and
 * delegates every transfer command. Keeping this adapter private means the bridge stays pure Kotlin
 * and the app can swap the engine without teaching the queue how to download.
 */
private class ModelDownloaderPort(
    private val downloader: ModelDownloader,
    private val policy: NetworkPolicy,
) : DownloadPort {
    override val progress: StateFlow<DownloadProgress?> get() = downloader.progress
    override val unmetered: Boolean get() = policy.isUnmetered()
    override fun start(entry: CatalogueEntry, allowMetered: Boolean, authorization: String) =
        downloader.start(
            entry,
            authorization = authorization.takeIf { it.isNotBlank() },
            allowMetered = allowMetered,
        )
    override fun pause() = downloader.pause()
    override fun resume() = downloader.resume()
    override fun cancel() = downloader.cancel()
    override fun clear() = downloader.clear()

    /** SI-P0-1: the staging file is the only honest answer to "where does resume start?". */
    override fun partialBytes(entry: CatalogueEntry): Long = downloader.partialBytes(entry)
}