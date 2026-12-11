package app.sirrak

import app.sirrak.core.models.DownloadHttpException
import app.sirrak.core.models.DownloadTransport
import app.sirrak.core.models.HfClient
import app.sirrak.core.models.HfCodes
import app.sirrak.core.models.HfResult
import app.sirrak.core.models.NetworkPolicy
import app.sirrak.core.privacy.OfflineModeStore
import app.sirrak.core.speech.SpeechArchive
import app.sirrak.core.speech.SpeechArchiveInspection
import app.sirrak.core.speech.SpeechArchiveResult
import app.sirrak.core.speech.SpeechArchiveSource
import app.sirrak.core.speech.SpeechDownloadFile
import app.sirrak.core.speech.SpeechDownloadPlan
import app.sirrak.core.speech.SpeechImportException
import app.sirrak.core.speech.SpeechInstallOutcome
import app.sirrak.core.speech.SpeechInstallState
import app.sirrak.core.speech.SpeechLimits
import app.sirrak.core.speech.SpeechModelFile
import app.sirrak.core.speech.SpeechModelInstaller
import app.sirrak.core.speech.SpeechModelSourceHost
import app.sirrak.core.speech.SpeechModelStore
import app.sirrak.core.speech.SpeechReasons
import app.sirrak.core.speech.SpeechRemoteFile
import app.sirrak.core.speech.SpeechRepo
import app.sirrak.core.speech.SpeechRepoListing
import app.sirrak.core.speech.SpeechSourceLimits
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 2.1.0 speech acquisition, host half: the two seams [app.sirrak.feature.voice.SpeechSourceSheet]
 * needs to download a Whisper set from a Hugging Face repository or a direct .zip link.
 *
 * Everything byte-related is here and nowhere else: the Hub listing goes through the existing
 * [HfClient] (same anonymous budget, offline switch and audit entry as the model browser), a
 * repository download or archive inspection goes through [DownloadTransport] (manual redirects, so a
 * token never follows the CDN hop, and one on-device audit entry per request), and the verified files
 * go through the same [SpeechModelStore] the file picker uses. Nothing is bundled.
 *
 * Honest limits:
 * - One install at a time. A second install request cancels the first before it starts.
 * - Downloads run in this app process, not a foreground service. Android may end the process when the
 *   app is in the background; a partial model can never appear, because the store import is atomic,
 *   but the bytes would be fetched again. The sheet shows the progress while it is open.
 * - The archive source is zip only, because the JDK reads exactly that one format. Everything the
 *   parser refuses (.tar.bz2 and friends) is refused with its own sentence before any socket opens.
 */
class AppSpeechModelSourceHost(
    private val client: HfClient,
    private val tokenProvider: () -> String?,
    private val transport: DownloadTransport,
    private val cache: SpeechArchiveCache,
) : SpeechModelSourceHost {

    /** Lists the repository at the revision the reader named; `main` is only the default. */
    override suspend fun listRepository(repo: SpeechRepo): SpeechRepoListing {
        val result = client.filesAt(repo.id, repo.revision, tokenProvider())
        return when (result) {
            is HfResult.Success -> SpeechRepoListing.Ready(
                repo = repo,
                files = result.value.map { file ->
                    SpeechRemoteFile(
                        path = file.path,
                        sizeBytes = file.sizeBytes,
                        sha256 = file.sha256,
                    )
                },
            )

            is HfResult.Blocked -> SpeechRepoListing.Rejected(blockedReason(result.reason))

            is HfResult.Failure -> SpeechRepoListing.Rejected(failureReason(result))
        }
    }

    /**
     * Downloads the link under the archive cap, inspects the zip and keeps the file for the install
     * that follows (the reader picked a variant from this very listing). A refusal deletes the file.
     */
    override suspend fun inspectArchive(url: String, fileName: String): SpeechArchiveInspection {
        val archive = cache.fileFor(url) ?: run {
            val target = cache.newDownloadFile()
            when (
                val fetched = fetchToFile(
                    transport = transport,
                    url = url,
                    target = target,
                    expectedBytes = 0L,
                    sha256 = null,
                    capBytes = SpeechSourceLimits.MAX_ARCHIVE_BYTES,
                    authorization = tokenFor(url),
                    notFoundReason = SpeechReasons.SOURCE_LINK_NOT_FOUND,
                    onProgress = { _, _ -> Unit },
                    onVerifying = {},
                )
            ) {
                is FetchResult.Failed -> return SpeechArchiveInspection.Rejected(fetched.reason)
                is FetchResult.Downloaded -> fetched.file
            }
        }

        return when (val inspected = SpeechArchive.inspect(archive)) {
            is SpeechArchiveResult.Rejected -> {
                cache.clear()
                SpeechArchiveInspection.Rejected(inspected.reason)
            }

            is SpeechArchiveResult.Detected -> {
                cache.put(url, archive)
                SpeechArchiveInspection.Ready(fileName = fileName, variants = inspected.variants)
            }
        }
    }

    /** Maps the client's blocked codes onto the speech sentences; offline mode is its own. */
    private fun blockedReason(reason: String): String = when (reason) {
        "offline_mode" -> SpeechReasons.SOURCE_OFFLINE
        else -> SpeechReasons.SOURCE_UNAVAILABLE
    }

    /**
     * Maps a Hub failure onto the honest speech sentence. The 404 case is why [HfResult.Failure]
     * carries the status: a mistyped repository name must say "not found", not "check your connection".
     */
    private fun failureReason(failure: HfResult.Failure): String = when {
        failure.code == HfCodes.GATED -> SpeechReasons.SOURCE_REPO_GATED
        failure.code == HfCodes.INVALID_REPO -> SpeechReasons.SOURCE_INVALID_REPO
        failure.status == 404 || failure.status == 410 -> SpeechReasons.SOURCE_REPO_NOT_FOUND
        else -> SpeechReasons.SOURCE_NETWORK_FAILED
    }

    private fun tokenFor(url: String): String? {
        val host = runCatching { URL(url).host }.getOrNull() ?: return null
        return if (host.equals(HUGGING_FACE_HOST, ignoreCase = true)) tokenProvider() else null
    }
}

/**
 * One downloaded archive kept between "check" and "install", keyed by its URL. A check downloads the
 * zip to list its variants; the install that follows must not fetch the same bytes twice. The cache
 * holds at most one file, so leaving the sheet and checking another link cannot grow it.
 */
class SpeechArchiveCache(private val dir: File) {

    private val lock = Any()
    private var cachedUrl: String? = null
    private var cachedFile: File? = null

    fun fileFor(url: String): File? = synchronized(lock) {
        cachedFile?.takeIf { cachedUrl == url && it.isFile && it.length() > 0L }
    }

    fun put(url: String, file: File) = synchronized(lock) {
        clearLocked()
        cachedUrl = url
        cachedFile = file
    }

    fun clear() = synchronized(lock) { clearLocked() }

    /** An unused target in the cache directory; the caller owns it until [put]. */
    fun newDownloadFile(): File {
        dir.mkdirs()
        return File(dir, "source-" + System.nanoTime() + ".zip")
    }

    private fun clearLocked() {
        runCatching { cachedFile?.delete() }
        cachedFile = null
        cachedUrl = null
    }
}

/**
 * 2.1.0 speech acquisition, install half: download, verify, extract, import and select.
 *
 * The store import is atomic (directory rename), so a cancelled install leaves no half model; every
 * failure is a stable [SpeechReasons] code the sheet localises. The work runs on [scope], which the
 * host owns for the life of the app graph: leaving the Settings page does not kill a download that
 * already started, and the result is reported through the same notification channel as a model
 * download. [cancel] stops the work in flight.
 */
class AppSpeechModelInstaller(
    private val store: SpeechModelStore,
    private val transport: DownloadTransport,
    private val network: NetworkPolicy,
    private val offline: OfflineModeStore,
    private val cache: SpeechArchiveCache,
    private val stagingDir: File,
    private val scope: CoroutineScope,
    private val tokenProvider: () -> String?,
    private val onCompleted: (String) -> Unit = {},
    private val onFailed: (String) -> Unit = {},
) : SpeechModelInstaller {

    private val mutable = MutableStateFlow<SpeechInstallState>(SpeechInstallState.Idle)
    override val state: StateFlow<SpeechInstallState> = mutable.asStateFlow()

    /** Serialises installs; cancellation of the caller never releases it while cleanup runs. */
    private val gate = Mutex()
    private var job: Job? = null

    init {
        stagingDir.mkdirs()
    }

    override suspend fun install(plan: SpeechDownloadPlan): SpeechInstallOutcome {
        job?.cancel()
        val answer = CompletableDeferred<SpeechInstallOutcome>()
        val started = scope.launch {
            val outcome = try {
                gate.withLock { execute(plan) }
            } catch (cancelled: CancellationException) {
                SpeechInstallOutcome.Cancelled
            } catch (broken: Throwable) {
                // The seam promises never to throw: a broken disk or a bad zip becomes one sentence.
                fail(plan, SpeechReasons.INSTALL_FAILED)
            }
            answer.complete(outcome)
        }
        job = started
        return try {
            answer.await()
        } finally {
            if (job === started) job = null
        }
    }

    override fun cancel() {
        job?.cancel()
        mutable.value = SpeechInstallState.Idle
    }

    private suspend fun execute(plan: SpeechDownloadPlan): SpeechInstallOutcome {
        try {
            cleanupStaging()
            if (offline.isOfflineOnly()) return fail(plan, SpeechReasons.SOURCE_OFFLINE)
            if (!network.isUnmetered()) return fail(plan, SpeechReasons.SOURCE_METERED)
            val required = requiredBytes(plan)
            if (required > 0L && stagingDir.usableSpace < required + SPACE_MARGIN_BYTES) {
                return fail(plan, SpeechReasons.IMPORT_TOO_LARGE)
            }
            return if (plan.archive != null) installArchive(plan) else installRepository(plan)
        } finally {
            cleanupStaging()
            cache.clear()
        }
    }

    private suspend fun installRepository(plan: SpeechDownloadPlan): SpeechInstallOutcome {
        val names = ArrayList<String>()
        for (file in plan.files) {
            val name = flatName(file.fileName) ?: return fail(plan, SpeechReasons.INSTALL_FAILED)
            if (name in names) return fail(plan, SpeechReasons.SOURCE_DUPLICATE_ROLE)
            names += name
            val target = File(stagingDir, name)
            val fetched = download(plan, file, target)
            if (fetched is FetchResult.Failed) return fail(plan, fetched.reason)
        }
        return importAndSelect(plan)
    }

    private suspend fun download(
        plan: SpeechDownloadPlan,
        file: SpeechDownloadFile,
        target: File,
    ): FetchResult {
        // SI-P0-1: the switch must win at the owner of the fetch, not only in the host hook. If the
        // host cancelled a little late, the next file still refuses before its socket is opened; the
        // failure is the same SOURCE_OFFLINE sentence the check-time path uses.
        if (offline.isOfflineOnly()) return FetchResult.Failed(SpeechReasons.SOURCE_OFFLINE)
        mutable.value = SpeechInstallState.Downloading(
            fileName = target.name,
            receivedBytes = 0L,
            totalBytes = file.expectedBytes,
        )
        return fetchToFile(
            transport = transport,
            url = file.url,
            target = target,
            expectedBytes = file.expectedBytes,
            sha256 = file.sha256,
            capBytes = SpeechLimits.MAX_MODEL_FILE_BYTES,
            authorization = tokenFor(file.url),
            notFoundReason = SpeechReasons.SOURCE_REPO_NOT_FOUND,
            onProgress = { received, total ->
                mutable.value = SpeechInstallState.Downloading(target.name, received, total)
            },
            onVerifying = { mutable.value = SpeechInstallState.Verifying(target.name) },
        )
    }

    private suspend fun installArchive(plan: SpeechDownloadPlan): SpeechInstallOutcome {
        val archive = plan.archive ?: return fail(plan, SpeechReasons.INSTALL_FAILED)
        val zipFile = cache.fileFor(archive.url) ?: downloadArchive(plan, archive)
        if (zipFile is FetchResult.Failed) return fail(plan, zipFile.reason)
        val file = (zipFile as FetchResult.Downloaded).file

        // The bytes are cached from the check, but install re-reads the central directory: the plan
        // must be applied to the file that is actually on disk, never to an earlier listing.
        when (val inspected = SpeechArchive.inspect(file)) {
            is SpeechArchiveResult.Rejected -> return fail(plan, inspected.reason)
            is SpeechArchiveResult.Detected -> Unit
        }

        mutable.value = SpeechInstallState.Installing
        val names = LinkedHashMap<String, File>()
        try {
            ZipFile(file).use { zip ->
                var total = 0L
                for (entryName in archive.entries) {
                    val entry = zip.getEntry(entryName)
                        ?: return fail(plan, SpeechReasons.SOURCE_ARCHIVE_INVALID)
                    if (entry.isDirectory) return fail(plan, SpeechReasons.SOURCE_ARCHIVE_INVALID)
                    val name = flatName(entry.name)
                        ?: return fail(plan, SpeechReasons.SOURCE_ARCHIVE_UNSAFE_PATH)
                    if (names.containsKey(name)) return fail(plan, SpeechReasons.SOURCE_DUPLICATE_ROLE)
                    val target = File(stagingDir, name)
                    var written = 0L
                    zip.getInputStream(entry).use { input ->
                        target.outputStream().use { output ->
                            val buffer = ByteArray(COPY_BUFFER_BYTES)
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val read = input.read(buffer)
                                if (read < 0) break
                                written += read
                                total += read
                                if (written > SpeechLimits.MAX_MODEL_FILE_BYTES) {
                                    return fail(plan, SpeechReasons.SOURCE_TOO_LARGE)
                                }
                                if (total > SpeechSourceLimits.MAX_ARCHIVE_UNCOMPRESSED_BYTES) {
                                    return fail(plan, SpeechReasons.SOURCE_TOO_LARGE)
                                }
                                output.write(buffer, 0, read)
                            }
                        }
                    }
                    if (written == 0L) return fail(plan, SpeechReasons.SOURCE_ARCHIVE_EMPTY)
                    names[name] = target
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (broken: IOException) {
            return fail(plan, SpeechReasons.SOURCE_ARCHIVE_INVALID)
        }
        return importAndSelect(plan)
    }

    private suspend fun downloadArchive(
        plan: SpeechDownloadPlan,
        archive: SpeechArchiveSource,
    ): FetchResult {
        // SI-P0-1: same owner-side policy check before the one archive GET.
        if (offline.isOfflineOnly()) return FetchResult.Failed(SpeechReasons.SOURCE_OFFLINE)
        val target = cache.newDownloadFile()
        mutable.value = SpeechInstallState.Downloading(archive.fileName, 0L, plan.variant.totalBytes)
        val fetched = fetchToFile(
            transport = transport,
            url = archive.url,
            target = target,
            expectedBytes = 0L,
            sha256 = null,
            capBytes = SpeechSourceLimits.MAX_ARCHIVE_BYTES,
            authorization = tokenFor(archive.url),
            notFoundReason = SpeechReasons.SOURCE_LINK_NOT_FOUND,
            onProgress = { received, total ->
                mutable.value = SpeechInstallState.Downloading(
                    fileName = archive.fileName,
                    receivedBytes = received,
                    totalBytes = if (total > 0L) total else plan.variant.totalBytes,
                )
            },
            onVerifying = { mutable.value = SpeechInstallState.Verifying(archive.fileName) },
        )
        if (fetched is FetchResult.Downloaded) cache.put(archive.url, fetched.file)
        return fetched
    }

    private suspend fun importAndSelect(plan: SpeechDownloadPlan): SpeechInstallOutcome {
        val files = stagingDir.listFiles()?.filter { it.isFile && it.length() > 0L }.orEmpty()
            .map { file ->
                SpeechModelFile(name = file.name, sizeBytes = file.length()) { FileInputStream(file) }
            }
        if (files.size < 3) return fail(plan, SpeechReasons.IMPORT_FAILED)

        mutable.value = SpeechInstallState.Installing
        val imported = store.import(files)
        imported.exceptionOrNull()?.let { error ->
            val reason = (error as? SpeechImportException)?.reason ?: SpeechReasons.INSTALL_FAILED
            return fail(plan, reason)
        }
        val model = imported.getOrNull() ?: return fail(plan, SpeechReasons.INSTALL_FAILED)
        store.select(model.id)
        mutable.value = SpeechInstallState.Done(model)
        onCompleted(model.displayName)
        return SpeechInstallOutcome.Installed(model)
    }

    private fun fail(plan: SpeechDownloadPlan, reason: String): SpeechInstallOutcome {
        mutable.value = SpeechInstallState.Failed(reason)
        onFailed(displayName(plan))
        return SpeechInstallOutcome.Failed(reason)
    }


    private fun tokenFor(url: String): String? {
        val host = runCatching { URL(url).host }.getOrNull() ?: return null
        return if (host.equals(HUGGING_FACE_HOST, ignoreCase = true)) tokenProvider() else null
    }

    private fun requiredBytes(plan: SpeechDownloadPlan): Long =
        if (plan.isArchive) plan.variant.totalBytes else plan.totalBytes

    private fun cleanupStaging() {
        runCatching {
            stagingDir.listFiles()?.forEach { file -> if (file.isFile) file.delete() }
        }
    }

    private fun displayName(plan: SpeechDownloadPlan): String {
        val base = plan.variant.baseName.replace('-', ' ').trim().ifBlank { "Whisper" }
        val precision = plan.variant.precision
        return if (precision.isNullOrBlank()) base else "$base ($precision)"
    }
}

/** What one file fetch produced; a stable refusal or the complete file on disk. */
private sealed interface FetchResult {
    class Downloaded(val file: File) : FetchResult

    class Failed(val reason: String) : FetchResult
}

/**
 * One HTTP GET into [target], with the byte cap, the audit entry and cancellation honoured.
 *
 * The transport follows redirects by hand and drops a token when the host changes, so this loop only
 * has to enforce the contract the pure seams promise: never exceed [capBytes], never accept a short or
 * long answer as complete, verify the LFS SHA-256 when the Hub published one, and delete the partial
 * file on every failure or cancellation. It never throws except cancellation.
 */
private suspend fun fetchToFile(
    transport: DownloadTransport,
    url: String,
    target: File,
    expectedBytes: Long,
    sha256: String?,
    capBytes: Long,
    authorization: String?,
    notFoundReason: String,
    onProgress: (received: Long, total: Long) -> Unit,
    onVerifying: () -> Unit,
): FetchResult = when (
    val fetched = fetchSourceToFile(
        transport = transport,
        url = url,
        target = target,
        expectedBytes = expectedBytes,
        sha256 = sha256,
        capBytes = capBytes,
        authorization = authorization,
        onProgress = onProgress,
        onVerifying = onVerifying,
    )
) {
    is SourceFetch.Downloaded -> FetchResult.Downloaded(fetched.file)
    is SourceFetch.Failed -> FetchResult.Failed(speechFetchReason(fetched.error, notFoundReason))
}

/** The speech sentence for a transport-neutral refusal; 404/410 depends on which source was read. */
private fun speechFetchReason(error: SourceFetchError, notFoundReason: String): String = when (error) {
    SourceFetchError.INVALID_URL -> SpeechReasons.SOURCE_INVALID_URL
    SourceFetchError.NETWORK -> SpeechReasons.SOURCE_NETWORK_FAILED
    SourceFetchError.NOT_FOUND -> notFoundReason
    SourceFetchError.GATED -> SpeechReasons.SOURCE_REPO_GATED
    SourceFetchError.TOO_LARGE -> SpeechReasons.SOURCE_TOO_LARGE
    SourceFetchError.INTEGRITY -> SpeechReasons.INSTALL_FAILED
}


/** A safe flat file name for the staging directory; null when the source name is unusable. */
private fun flatName(raw: String): String? {
    val name = raw.replace('\\', '/').substringAfterLast('/').trim()
    if (name.isEmpty() || name == "." || name == ".." || "../" in name) return null
    return name
}

private const val HUGGING_FACE_HOST = "huggingface.co"
private const val COPY_BUFFER_BYTES = 64 * 1024
private const val SPACE_MARGIN_BYTES = 64L * 1024L * 1024L