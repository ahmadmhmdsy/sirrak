package app.sirrak.core.speech

import java.net.URLEncoder
import kotlinx.coroutines.flow.StateFlow

/**
 * One file to fetch for an install. [url] is absolute https; [fileName] is the name the model store
 * imports under (a repo path or zip entry is flattened); [expectedBytes] is the host's real size and
 * the progress denominator (0 when unknown); [sha256] is verified by the host when present.
 */
data class SpeechDownloadFile(
    val url: String,
    val fileName: String,
    val expectedBytes: Long,
    val sha256: String? = null,
)

/**
 * The part of an archive plan the host needs during install: where to fetch the zip and which entries
 * belong to the chosen variant. [entries] are full entry paths; the host imports them under their
 * last segment, exactly as the repo plan imports a repo file.
 */
data class SpeechArchiveSource(
    val url: String,
    val fileName: String,
    val entries: List<String>,
)

/**
 * What the installer is asked to install. Built by [SpeechPlans] from a detected
 * [SpeechModelVariant] the user picked; the host downloads, verifies and imports it through the
 * existing [SpeechModelStore], so the acquisition path and the file-picker path end in one store.
 *
 * For a repository plan [files] are the variant's files; for an archive plan [files] is the single
 * archive and [archive] names the entries to import.
 */
data class SpeechDownloadPlan(
    val variant: SpeechModelVariant,
    val files: List<SpeechDownloadFile>,
    val archive: SpeechArchiveSource? = null,
) {
    /** Expected download size; for an archive this is the archive's unknown compressed size (0). */
    val totalBytes: Long get() = files.sumOf { it.expectedBytes }

    val isArchive: Boolean get() = archive != null
}

/**
 * Builds the plan for a variant. The URL rules are data, so a host never invents a resolver URL: a
 * repo file becomes `https://huggingface.co/{owner}/{name}/resolve/{revision}/{path}` with every path
 * segment encoded, and an archive plan keeps the user's link plus the entry paths that form the set.
 */
object SpeechPlans {

    private const val HUGGING_FACE_RESOLVE = "https://huggingface.co"

    fun repository(repo: SpeechRepo, variant: SpeechModelVariant): SpeechDownloadPlan {
        val files = variant.files.map { file ->
            SpeechDownloadFile(
                url = HUGGING_FACE_RESOLVE + "/" + repo.id + "/resolve/" + repo.revision + "/" +
                    encodePath(file.path),
                fileName = file.fileName,
                expectedBytes = file.sizeBytes,
                sha256 = file.sha256,
            )
        }
        return SpeechDownloadPlan(variant = variant, files = files)
    }

    fun archive(url: String, fileName: String, variant: SpeechModelVariant): SpeechDownloadPlan {
        val archiveFile = SpeechDownloadFile(
            url = url,
            fileName = fileName,
            expectedBytes = 0,
            sha256 = null,
        )
        return SpeechDownloadPlan(
            variant = variant,
            files = listOf(archiveFile),
            archive = SpeechArchiveSource(
                url = url,
                fileName = fileName,
                entries = variant.files.map { it.path },
            ),
        )
    }

    /** Percent-encodes one repo path segment; a space is %20, never the + a query string would use. */
    private fun encodePath(path: String): String = path.split('/').joinToString("/") { segment ->
        URLEncoder.encode(segment, Charsets.UTF_8.name()).replace("+", "%20")
    }
}

/** The result of listing a Hub repo: its files, or one stable refusal (host or core code). */
sealed interface SpeechRepoListing {
    data class Ready(val repo: SpeechRepo, val files: List<SpeechRemoteFile>) : SpeechRepoListing

    data class Rejected(val reason: String) : SpeechRepoListing
}

/** The result of downloading and validating a link's archive: its variants, or a stable refusal. */
sealed interface SpeechArchiveInspection {
    data class Ready(val fileName: String, val variants: List<SpeechModelVariant>) : SpeechArchiveInspection

    data class Rejected(val reason: String) : SpeechArchiveInspection
}

/**
 * The host seam for the two network sources. The host owns the network (the Hub API call with its
 * audit entry and token policy; the archive download with its size cap) and hands the pure logic raw
 * file lists. Nothing here knows about HTTP, so the module stays plain-JVM testable.
 *
 * Contract:
 * - [listRepository] lists the repo's files at [SpeechRepo.revision]; map the Hub's paths, real sizes
 *   and LFS SHA-256 into [SpeechRemoteFile]. Return [SpeechRepoListing.Rejected] with a stable code
 *   ([SpeechReasons.SOURCE_REPO_NOT_FOUND], [SpeechReasons.SOURCE_REPO_GATED],
 *   [SpeechReasons.SOURCE_NETWORK_FAILED], ...) rather than throwing. Apply the app's network audit
 *   and token policy; never send the token to a non-Hub host.
 * - [inspectArchive] downloads the classified zip under [SpeechSourceLimits.MAX_ARCHIVE_BYTES],
 *   refuses a non-https URL again, then calls [SpeechArchive.inspect] on the downloaded file and maps
 *   the result. A rejection must use the core code the inspection returned. The temp file can be
 *   cached for the install that follows.
 */
interface SpeechModelSourceHost {
    suspend fun listRepository(repo: SpeechRepo): SpeechRepoListing

    suspend fun inspectArchive(url: String, fileName: String): SpeechArchiveInspection
}

/** Progress the settings sheet renders while [SpeechModelInstaller] works; one state at a time. */
sealed interface SpeechInstallState {
    data object Idle : SpeechInstallState

    /** At least one file has bytes reported; [totalBytes] is 0 when the source did not state a size. */
    data class Downloading(
        val fileName: String,
        val receivedBytes: Long,
        val totalBytes: Long,
    ) : SpeechInstallState

    /** A downloaded file is being checked against its expected size/checksum. */
    data class Verifying(val fileName: String) : SpeechInstallState

    /** Files are being written through [SpeechModelStore.import]; the store is atomic here. */
    data object Installing : SpeechInstallState

    data class Failed(val reason: String) : SpeechInstallState

    data class Done(val model: SpeechModel) : SpeechInstallState
}

/** How one install ended. The UI uses this to close the sheet or show the reason. */
sealed interface SpeechInstallOutcome {
    data class Installed(val model: SpeechModel) : SpeechInstallOutcome

    data class Failed(val reason: String) : SpeechInstallOutcome

    data object Cancelled : SpeechInstallOutcome
}

/**
 * The small seam the settings sheet calls to install a plan. The host implements it on top of the
 * existing [SpeechModelStore]: download each planned file, verify size and SHA-256 when known, import
 * the variant's files as [SpeechModelFile]s (flat file names, so [WhisperModelLayout] still owns the
 * trio rule), select the installed model, and report [state] as it goes. It must not throw across
 * this boundary: every failure is a [SpeechInstallOutcome.Failed] with a stable reason code and the
 * same reason in [SpeechInstallState.Failed]. [cancel] stops the work in flight; the store's atomic
 * import already guarantees no partial model is left behind.
 */
interface SpeechModelInstaller {
    val state: StateFlow<SpeechInstallState>

    suspend fun install(plan: SpeechDownloadPlan): SpeechInstallOutcome

    fun cancel()
}
