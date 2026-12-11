package app.sirrak

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import app.sirrak.core.models.AndroidDeviceProbe
import app.sirrak.core.models.CatalogueEntry
import app.sirrak.core.models.EnqueueResult
import app.sirrak.core.models.GgufProbe
import app.sirrak.core.models.HfAccessPolicy
import app.sirrak.core.models.HfCallKind
import app.sirrak.core.models.HfClient
import app.sirrak.core.models.ModelFitEngine
import app.sirrak.core.models.UrlHfTransport
import app.sirrak.core.privacy.NetworkAudit
import app.sirrak.core.privacy.OfflineModeStore
import app.sirrak.core.runtime.AppNavigator
import app.sirrak.core.runtime.PageContribution
import app.sirrak.core.runtime.PageIds
import app.sirrak.core.runtime.Plugin
import app.sirrak.core.runtime.PluginScope
import app.sirrak.downloads.DownloadBridge
import app.sirrak.feature.models.HfEnqueueOutcome
import app.sirrak.feature.models.HfRepoPage
import app.sirrak.feature.models.HfRepoSession
import app.sirrak.feature.models.HfRepoFileSource
import app.sirrak.feature.models.HfRepoPrefetcher
import app.sirrak.feature.models.HfSearchPage
import app.sirrak.feature.models.HfSearchSession

/**
 * P3 in-app Hugging Face acquisition: the search page and the repo page, wired to the host's real
 * policy, audit and queue.
 *
 * The feature module owns the pages, the debounce, the probe call and the fit arithmetic; this plugin
 * is the only Android tie. It builds the client with the app's offline switch and the same
 * [app.sirrak.core.models.NetworkPolicy] the downloader enforces, records every Hub call in the
 * on-device audit under the two endpoint ids the privacy screen declares (hf_search, hf_probe), and
 * hands downloads to [DownloadBridge] - never to the downloader directly - so a requested file
 * becomes a persisted, visible row like every curated model.
 *
 * Search state is plugin-held: opening a repo and coming back must not spend the anonymous API budget
 * on the same query again. The last opened repo is cached for the same reason (and so repo ->
 * Downloads -> back does not refetch the file list).
 */
class HfPlugin : Plugin {

    override val id: String = "hf"

    override val requires: List<Class<*>> = listOf(
        Context::class.java,
        AppNavigator::class.java,
        DownloadBridge::class.java,
        AndroidDeviceProbe::class.java,
        ModelFitEngine::class.java,
        NetworkAudit::class.java,
        OfflineModeStore::class.java,
        LibrarySegmentRequest::class.java,
    )

    override fun install(scope: PluginScope) {
        val context = scope.service(Context::class.java)
        val navigator = scope.service(AppNavigator::class.java)
        val bridge = scope.service(DownloadBridge::class.java)
        val deviceProbe = scope.service(AndroidDeviceProbe::class.java)
        val fitEngine = scope.service(ModelFitEngine::class.java)
        val audit = scope.service(NetworkAudit::class.java)
        val offline = scope.service(OfflineModeStore::class.java)
        val librarySegments = scope.service(LibrarySegmentRequest::class.java)

        val tokenStore = HfTokenStore()
        val prompt = HfMeteredPromptHost()
        val access = HfHostAccessPolicy(
            offline = offline,
            network = AndroidNetworkPolicy(context, offline),
            prompt = prompt,
        )

        // The client records the two JSON kinds (search + repo card/file list); the probe records its
        // own typed hops. A PROBE/DOWNLOAD never reaches this hook because the client only gates them.
        val client = HfClient(
            transport = UrlHfTransport(userAgent = USER_AGENT),
            access = access,
            onRequest = { _, kind ->
                audit.record(
                    endpointId = if (kind == HfCallKind.PROBE) ENDPOINT_PROBE else ENDPOINT_SEARCH,
                    host = HOST,
                )
            },
        )
        val probe = GgufProbe(
            transport = UrlGgufProbeTransport(userAgent = USER_AGENT),
            onRequest = { audit.record(endpointId = ENDPOINT_PROBE, host = HOST) },
        )

        scope.provide(HfClient::class.java, client)
        scope.provide(GgufProbe::class.java, probe)
        scope.provide(HfAccessPolicy::class.java, access)
        scope.provide(HfTokenStore::class.java, tokenStore)
        scope.provide(HfMeteredPromptHost::class.java, prompt)

        val searchSession = HfSearchSession(client)
        // 1.4.0 hint budget: one session cache of per-repo fit hints, capped per results page and
        // sharing the existing client, access policy and anonymous budget — no new endpoint or host.
        val prefetcher = HfRepoPrefetcher(
            source = object : HfRepoFileSource {
                override suspend fun files(repoId: String) = client.files(repoId, tokenStore.token.value)
            },
            capacity = { deviceProbe.capacity() },
        )
        // One-entry repo cache: repo -> Downloads -> back must not refetch the same file list, and a
        // plain map would keep every visited repo's state for the whole process.
        var cachedRepo: Pair<String, HfRepoSession>? = null
        // 2.2.1: downloads live in the Library's «التنزيلات» segment, not a page; the hosted
        // affordance is therefore always real, and its click selects the destination with a
        // one-shot segment request instead of pushing a page id nobody contributes.
        val downloadsPageAvailable = true

        scope.page(
            PageContribution(PageIds.HF_SEARCH, labelRes = R.string.hf_search_title) {
                HfSearchPage(
                    session = searchSession,
                    prefetcher = prefetcher,
                    onOpenRepo = { repoId -> navigator.push(PageIds.HF_REPO, repoId) },
                    onBack = { navigator.back() },
                    onDisableOffline = { offline.setOfflineOnly(false) },
                )
            },
        )

        scope.page(
            PageContribution(PageIds.HF_REPO, labelRes = R.string.hf_repo_title) { argument ->
                val repoId = argument.orEmpty()
                // P1-23: this page starts transfers through the same bridge as the Library, so it
                // asks for POST_NOTIFICATIONS at the same point of need. Denial is non-fatal.
                val requestNotifications = rememberDownloadNotificationRequest()
                val session = remember(repoId) {
                    cachedRepo?.takeIf { it.first == repoId }?.second
                        ?: HfRepoSession(
                            repoId = repoId,
                            client = client,
                            probe = probe,
                            fitEngine = fitEngine,
                            policy = access,
                            tokenProvider = { tokenStore.token.value },
                            capacity = { deviceProbe.capacity() },
                            // The token is memory-only and belongs to this page's token store; the
                            // bridge keeps it beside the queued row so a gated file can start at all
                            // (P1-02). It is never written to the queue file.
                            enqueue = { entry -> enqueueThroughBridge(bridge, entry, tokenStore.token.value) },
                            start = { id, allowMetered ->
                                requestNotifications()
                                bridge.start(id, allowMetered)
                            },
                        ).also { cachedRepo = repoId to it }
                }
                HfRepoPage(
                    session = session,
                    token = tokenStore.token,
                    meteredPending = prompt.pending,
                    onMeteredAnswer = prompt::answer,
                    onSaveToken = tokenStore::set,
                    onDisableOffline = { offline.setOfflineOnly(false) },
                    onBack = { navigator.back() },
                    downloadsPageAvailable = downloadsPageAvailable,
                    onOpenDownloads = {
                        librarySegments.open(LibrarySegmentRequest.DOWNLOADS)
                        navigator.select("library")
                    },
                )
            },
        )
    }

    /**
     * The one download path: map the bridge's answer onto the page's honest notice. Nothing here
     * starts bytes itself on Wi-Fi - [DownloadBridge.enqueue] pumps the queue, which is the whole
     * point of handing it a synthetic entry instead of driving the downloader.
     */
    private fun enqueueThroughBridge(
        bridge: DownloadBridge,
        entry: CatalogueEntry,
        authorization: String?,
    ): HfEnqueueOutcome =
        when (bridge.enqueue(entry, authorization)) {
            is EnqueueResult.Added -> HfEnqueueOutcome.ADDED
            is EnqueueResult.Duplicate -> HfEnqueueOutcome.DUPLICATE
            is EnqueueResult.AlreadyInstalled -> HfEnqueueOutcome.INSTALLED
            is EnqueueResult.Invalid -> HfEnqueueOutcome.REJECTED
        }

    private companion object {
        const val USER_AGENT = "Sirrak"
        const val HOST = "huggingface.co"

        /** Anonymously capped JSON calls: search pages, repo card and file list. */
        const val ENDPOINT_SEARCH = "hf_search"

        /** The capped GGUF header probe (at most 12 MB, Wi-Fi first, audited per request). */
        const val ENDPOINT_PROBE = "hf_probe"
    }
}

/**
 * P1-23: asks once for POST_NOTIFICATIONS when a Hugging Face page is about to start a transfer,
 * exactly as the Library does for a curated row. A denial is non-fatal: the transfer still runs and
 * the Library's in-app progress chip remains the fallback indicator.
 */
@Composable
private fun rememberDownloadNotificationRequest(): () -> Unit {
    val context = LocalContext.current
    var asked by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    return remember(context, launcher) {
        {
            if (!asked) {
                asked = true
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) runCatching { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }
            }
        }
    }
}