package app.sirrak

import app.sirrak.core.models.DownloadTransport
import app.sirrak.core.models.HfClient
import app.sirrak.core.models.HfCodes
import app.sirrak.core.models.HfResult
import app.sirrak.core.models.NetworkPolicy
import app.sirrak.core.privacy.OfflineModeStore
import app.sirrak.core.speech.SpeechRepo
import app.sirrak.core.speech.SpeechRepoParse
import app.sirrak.core.speech.SpeechSourceLimits
import app.sirrak.core.speech.SpeechSourceParser
import java.io.File
import java.io.FileInputStream
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 2.1.0 embedding acquisition: the same three sources the dictation card offers, for the single
 * `.litertlm` file the embedding provider loads. File import stays where it was (the system picker);
 * this file adds the Hub listing, the direct-link check and the download/import state machine.
 *
 * Honest limits: one `.litertlm` file per source, https only, 1.2 GB ceiling (the store refuses
 * anything above it anyway), Wi-Fi-only unless the device is unmetered, and no offline mode. Bytes go
 * through the same [DownloadTransport], audit endpoint and incomplete-file cleanup as a model download,
 * and the imported file is probed by [FileEmbeddingModelStore] before it replaces anything.
 */
class EmbeddingAcquisitionHost(
    private val client: HfClient,
    private val tokenProvider: () -> String?,
    private val transport: DownloadTransport,
    private val network: NetworkPolicy,
    private val offline: OfflineModeStore,
    private val cacheDir: File,
) {

    /** Lists every `.litertlm` file in the repository; the reader picks the file, not a whole set. */
    suspend fun listRepository(input: String): EmbeddingRepoListing {
        val repo = when (val parsed = SpeechSourceParser.huggingFaceRepo(input)) {
            is SpeechRepoParse.Rejected -> return EmbeddingRepoListing.Rejected(repoReason(parsed.reason))
            is SpeechRepoParse.Ready -> parsed.repo
        }
        return when (val result = client.filesAt(repo.id, repo.revision, tokenProvider())) {
            is HfResult.Success -> {
                val files = result.value
                    .filter { file -> file.sizeBytes > 0L && file.path.endsWith(LITERTLM, ignoreCase = true) }
                    .take(MAX_LISTED_FILES)
                    .map { file ->
                        EmbeddingRemoteFile(
                            path = file.path,
                            sizeBytes = file.sizeBytes,
                            url = resolveUrl(repo, file.path),
                            sha256 = file.sha256,
                        )
                    }
                if (files.isEmpty()) {
                    EmbeddingRepoListing.Rejected(EmbeddingSourceReasons.NO_FILE)
                } else {
                    EmbeddingRepoListing.Ready(repo = repo, files = files)
                }
            }

            is HfResult.Blocked -> EmbeddingRepoListing.Rejected(
                if (result.reason == OFFLINE_BLOCKED) {
                    EmbeddingSourceReasons.OFFLINE
                } else {
                    EmbeddingSourceReasons.NETWORK
                },
            )

            is HfResult.Failure -> EmbeddingRepoListing.Rejected(failureReason(result))
        }
    }

    /** Downloads one already-verified model file into the cache directory. */
    suspend fun download(
        file: EmbeddingRemoteFile,
        onProgress: (received: Long, total: Long) -> Unit,
        onVerifying: () -> Unit,
    ): EmbeddingFetch {
        if (offline.isOfflineOnly()) return EmbeddingFetch.Failed(EmbeddingSourceReasons.OFFLINE)
        if (!network.isUnmetered()) return EmbeddingFetch.Failed(EmbeddingSourceReasons.METERED)
        cacheDir.mkdirs()
        val target = File(cacheDir, "embedding-" + System.nanoTime() + ".litertlm")
        return when (
            val fetched = fetchSourceToFile(
                transport = transport,
                url = file.url,
                target = target,
                expectedBytes = file.sizeBytes,
                sha256 = file.sha256,
                capBytes = MAX_MODEL_BYTES,
                authorization = tokenFor(file.url),
                onProgress = onProgress,
                onVerifying = onVerifying,
            )
        ) {
            is SourceFetch.Downloaded -> EmbeddingFetch.Ready(fetched.file)
            is SourceFetch.Failed -> EmbeddingFetch.Failed(fetchReason(fetched.error))
        }
    }

    /** Downloads a direct link the reader pasted after [EmbeddingSourceParser] accepted it. */
    suspend fun download(link: EmbeddingLink, onProgress: (Long, Long) -> Unit, onVerifying: () -> Unit): EmbeddingFetch =
        download(
            file = EmbeddingRemoteFile(
                path = link.fileName,
                sizeBytes = 0L,
                url = link.url,
                sha256 = null,
            ),
            onProgress = onProgress,
            onVerifying = onVerifying,
        )

    fun discard(file: File) {
        runCatching { file.delete() }
    }

    private fun tokenFor(url: String): String? {
        val host = runCatching { URL(url).host }.getOrNull() ?: return null
        return if (host.equals(HUGGING_FACE_HOST, ignoreCase = true)) tokenProvider() else null
    }

    private fun repoReason(reason: String): String = when (reason) {
        app.sirrak.core.speech.SpeechReasons.SOURCE_EMPTY -> EmbeddingSourceReasons.EMPTY
        else -> EmbeddingSourceReasons.INVALID_REPO
    }

    private fun failureReason(failure: HfResult.Failure): String = when {
        failure.code == HfCodes.GATED -> EmbeddingSourceReasons.GATED
        failure.code == HfCodes.INVALID_REPO -> EmbeddingSourceReasons.INVALID_REPO
        failure.status == 404 || failure.status == 410 -> EmbeddingSourceReasons.NOT_FOUND
        else -> EmbeddingSourceReasons.NETWORK
    }

    private fun fetchReason(error: SourceFetchError): String = when (error) {
        SourceFetchError.INVALID_URL -> EmbeddingSourceReasons.INVALID_LINK
        SourceFetchError.NETWORK -> EmbeddingSourceReasons.NETWORK
        SourceFetchError.NOT_FOUND -> EmbeddingSourceReasons.NOT_FOUND
        SourceFetchError.GATED -> EmbeddingSourceReasons.GATED
        SourceFetchError.TOO_LARGE -> EmbeddingSourceReasons.TOO_LARGE
        SourceFetchError.INTEGRITY -> EmbeddingSourceReasons.INTEGRITY
    }

    private fun resolveUrl(repo: SpeechRepo, path: String): String {
        val encoded = path.split('/').joinToString("/") { segment ->
            URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
        }
        return "https://" + HUGGING_FACE_HOST + "/" + repo.id + "/resolve/" + repo.revision + "/" + encoded
    }

    companion object {
        /** The embedding store refuses a larger file, so this source refuses it before the socket. */
        const val MAX_MODEL_BYTES = 1_200_000_000L
        private const val MAX_LISTED_FILES = 100
        private const val LITERTLM = ".litertlm"
        private const val HUGGING_FACE_HOST = "huggingface.co"
        private const val OFFLINE_BLOCKED = "offline_mode"
    }
}

/** One `.litertlm` file in a listed repository. */
data class EmbeddingRemoteFile(
    val path: String,
    val sizeBytes: Long,
    val url: String,
    val sha256: String? = null,
) {
    /** The bare file name the imported model is labelled with. */
    val fileName: String get() = path.substringAfterLast('/')
}

/** A link the reader pasted; only https and a `.litertlm` path are accepted. */
data class EmbeddingLink(val url: String, val fileName: String, val host: String)

sealed interface EmbeddingLinkResult {
    data class Ready(val link: EmbeddingLink) : EmbeddingLinkResult

    data class Rejected(val reason: String) : EmbeddingLinkResult
}

/** Pure link rules; it never performs I/O, so the dialog can refuse before any socket opens. */
object EmbeddingSourceParser {

    fun link(input: String): EmbeddingLinkResult {
        val text = input.trim()
        if (text.isEmpty()) return EmbeddingLinkResult.Rejected(EmbeddingSourceReasons.EMPTY)
        if (text.length > SpeechSourceLimits.MAX_URL_LENGTH) {
            return EmbeddingLinkResult.Rejected(EmbeddingSourceReasons.INVALID_LINK)
        }
        val uri = try {
            URI(text)
        } catch (invalid: Exception) {
            return EmbeddingLinkResult.Rejected(EmbeddingSourceReasons.INVALID_LINK)
        }
        if (!uri.isAbsolute || uri.scheme?.lowercase(Locale.US) != "https") {
            return EmbeddingLinkResult.Rejected(EmbeddingSourceReasons.INVALID_LINK)
        }
        if (uri.userInfo != null || (uri.port != -1 && uri.port != 443)) {
            return EmbeddingLinkResult.Rejected(EmbeddingSourceReasons.INVALID_LINK)
        }
        val host = uri.host?.lowercase(Locale.US)
        if (host.isNullOrBlank()) return EmbeddingLinkResult.Rejected(EmbeddingSourceReasons.INVALID_LINK)
        val path = uri.path.orEmpty()
        val name = path.substringAfterLast('/')
        if (!name.lowercase(Locale.US).endsWith(".litertlm")) {
            return EmbeddingLinkResult.Rejected(EmbeddingSourceReasons.LINK_FORMAT)
        }
        return EmbeddingLinkResult.Ready(EmbeddingLink(url = text, fileName = name, host = host))
    }
}

/** Stable reason codes the embedding UI localises; never shown raw. */
object EmbeddingSourceReasons {
    const val OFFLINE = "embedding-source-offline"
    const val METERED = "embedding-source-metered"
    const val NETWORK = "embedding-source-network"
    const val NOT_FOUND = "embedding-source-not-found"
    const val GATED = "embedding-source-gated"
    const val INVALID_REPO = "embedding-source-invalid-repo"
    const val NO_FILE = "embedding-source-no-file"
    const val INVALID_LINK = "embedding-source-invalid-link"
    const val LINK_FORMAT = "embedding-source-link-format"
    const val TOO_LARGE = "embedding-source-too-large"
    const val INTEGRITY = "embedding-source-integrity"
    const val EMPTY = "embedding-source-empty"
}

sealed interface EmbeddingRepoListing {
    data class Ready(val repo: SpeechRepo, val files: List<EmbeddingRemoteFile>) : EmbeddingRepoListing

    data class Rejected(val reason: String) : EmbeddingRepoListing
}

sealed interface EmbeddingFetch {
    class Ready(val file: File) : EmbeddingFetch

    class Failed(val reason: String) : EmbeddingFetch
}

/** What the Settings card renders while a source install runs. */
sealed interface EmbeddingAcquireState {
    data object Idle : EmbeddingAcquireState

    data class Downloading(val fileName: String, val receivedBytes: Long, val totalBytes: Long) : EmbeddingAcquireState

    data class Verifying(val fileName: String) : EmbeddingAcquireState

    data object Importing : EmbeddingAcquireState

    data class Done(val displayName: String) : EmbeddingAcquireState

    data class Failed(val reason: String) : EmbeddingAcquireState
}

sealed interface EmbeddingAcquireRequest {
    val displayName: String

    data class FromRepo(val file: EmbeddingRemoteFile) : EmbeddingAcquireRequest {
        override val displayName: String get() = file.fileName
    }

    data class FromLink(val link: EmbeddingLink) : EmbeddingAcquireRequest {
        override val displayName: String get() = link.fileName
    }
}

/**
 * Runs one download + import on an app-owned scope, so leaving the Settings page does not cancel a
 * transfer that already started; the result is reported by notification and by the card when the
 * reader comes back. The store import is atomic and probes the file, so a bad download never replaces
 * the working model.
 */
class EmbeddingAcquirer(
    private val host: EmbeddingAcquisitionHost,
    private val store: FileEmbeddingModelStore,
    private val scope: CoroutineScope,
    private val onCompleted: (String) -> Unit = {},
    private val onFailed: (String) -> Unit = {},
) {

    private val mutable = MutableStateFlow<EmbeddingAcquireState>(EmbeddingAcquireState.Idle)
    val state: StateFlow<EmbeddingAcquireState> = mutable.asStateFlow()

    private var job: Job? = null

    fun start(request: EmbeddingAcquireRequest) {
        if (state.value.installing) return
        job?.cancel()
        mutable.value = EmbeddingAcquireState.Downloading(request.displayName, 0L, 0L)
        job = scope.launch {
            val outcome = try {
                acquire(request)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (broken: Throwable) {
                EmbeddingAcquireState.Failed(FileEmbeddingModelStore.REASON_IMPORT)
            }
            when (outcome) {
                is EmbeddingAcquireState.Done -> {
                    mutable.value = outcome
                    onCompleted(outcome.displayName)
                }

                is EmbeddingAcquireState.Failed -> {
                    mutable.value = outcome
                    onFailed(request.displayName)
                }

                else -> mutable.value = outcome
            }
        }
    }

    fun cancel() {
        job?.cancel()
        job = null
        mutable.value = EmbeddingAcquireState.Idle
    }

    private suspend fun acquire(request: EmbeddingAcquireRequest): EmbeddingAcquireState {
        val fetched = when (request) {
            is EmbeddingAcquireRequest.FromRepo -> host.download(
                file = request.file,
                onProgress = { received, total ->
                    mutable.value = EmbeddingAcquireState.Downloading(request.displayName, received, total)
                },
                onVerifying = { mutable.value = EmbeddingAcquireState.Verifying(request.displayName) },
            )

            is EmbeddingAcquireRequest.FromLink -> host.download(
                link = request.link,
                onProgress = { received, total ->
                    mutable.value = EmbeddingAcquireState.Downloading(request.displayName, received, total)
                },
                onVerifying = { mutable.value = EmbeddingAcquireState.Verifying(request.displayName) },
            )
        }
        val file = when (fetched) {
            is EmbeddingFetch.Failed -> return EmbeddingAcquireState.Failed(fetched.reason)
            is EmbeddingFetch.Ready -> fetched.file
        }
        try {
            mutable.value = EmbeddingAcquireState.Importing
            val imported = store.import(
                displayName = request.displayName,
                declaredSizeBytes = file.length(),
                openStream = { FileInputStream(file) },
            )
            return when (imported) {
                is EmbeddingModelImport.Rejected -> EmbeddingAcquireState.Failed(imported.reason)
                is EmbeddingModelImport.Imported -> EmbeddingAcquireState.Done(imported.model.displayName)
            }
        } finally {
            host.discard(file)
        }
    }
}

private val EmbeddingAcquireState.installing: Boolean
    get() = this is EmbeddingAcquireState.Downloading ||
        this is EmbeddingAcquireState.Verifying ||
        this is EmbeddingAcquireState.Importing
