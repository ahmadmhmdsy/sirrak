package app.sirrak.feature.models

import app.sirrak.core.models.CatalogueEntry
import app.sirrak.core.models.FitStatus
import app.sirrak.core.models.FitVerdict
import app.sirrak.core.models.GgufMetadata
import app.sirrak.core.models.HfRepoFile
import app.sirrak.core.models.HfRepoInfo

/** What the download button may do after a fit verdict; the copy differs per case. */
enum class HfDownloadDecision {
    /** The file is predicted to fit: one tap downloads it. */
    ALLOWED,

    /** The file should load but the margin is thin: warn, then download only after a yes. */
    CONFIRM_TIGHT,

    /** A blocking reason: the button must not download, and the reason is shown instead. */
    BLOCKED,

    /** No header was read: download is allowed, but the screen must state it is unverified. */
    ALLOWED_UNVERIFIED,

    /** The repository declares no licence: docs/58 W2 forbids an automatic download. */
    BLOCKED_LICENCE,
}

/** How the persisted download queue took one synthetic entry; the screen explains each case. */
enum class HfEnqueueOutcome {
    /** A new row was added. */
    ADDED,

    /** The same file is already in the list; the existing row is the truth. */
    DUPLICATE,

    /** The file is already installed, so no second copy is requested. */
    INSTALLED,

    /** The queue refused the row (for example a broken store); nothing will download. */
    REJECTED,
}

/**
 * The pure rules of the P3 browser, kept out of the composables so they can be tested on the JVM:
 * which files the repo page offers, what a repo file becomes as a synthetic catalogue entry for the
 * download bridge, and what a fit verdict permits.
 *
 * A synthetic entry is honestly partial: the repository card and the probe only know what the Hub
 * and the header state, so a field that was not measured stays null instead of being invented. The
 * downloader verifies the file when the LFS oid is present and only checks the size otherwise.
 */
object HfBrowseLogic {

    /**
     * The published files a model download can target: `.gguf` only, case-insensitively, sorted so
     * two openings of the same repo list the same order. Directories are already dropped by
     * [app.sirrak.core.models.HfClient.files].
     */
    fun ggufFiles(files: List<HfRepoFile>): List<HfRepoFile> =
        files.filter { it.path.endsWith(".gguf", ignoreCase = true) }.sortedBy { it.path }

    /**
     * AC-7/M8: the GGUF files that could be the model itself, for a fit hint. A repository can also
     * publish an mmproj projector for a vision model, split the weights into `-00001-of-00004`
     * shards, or ship an importance matrix for quantization; none is a model this app can download
     * and run as one file, and a 100 MB projector (or matrix) would make every repo look usable.
     * The hint judges the smallest runnable file, or stays silent.
     */
    fun runnableGgufFiles(files: List<HfRepoFile>): List<HfRepoFile> =
        ggufFiles(files).filterNot { file ->
            val name = file.path.substringAfterLast('/').lowercase()
            name.startsWith("mmproj") || name.contains("imatrix") || SPLIT_SHARD.containsMatchIn(name)
        }

    /**
     * The quantization label read from the file name ("Q4_K_M", "Q8_0", "IQ2_XXS"), or empty when
     * the name does not carry one. It is a label, not a measurement: the header probe is what proves
     * the file, and an unlabelled file honestly shows no quantization.
     */
    fun quantizationFromPath(path: String): String {
        val name = path.substringAfterLast('/')
        val base = if (name.contains('.')) name.substringBeforeLast('.') else name
        val afterDot = if (base.contains('.')) base.substringAfterLast('.') else null
        val afterDash = base.substringAfterLast('-').takeIf { it != base }
        val candidate = (afterDot ?: afterDash).orEmpty().uppercase()
        return candidate.takeIf { QUANTIZATION.matches(it) }.orEmpty()
    }

    /**
     * One catalogue entry for [file], derived from the Hub card and (when it ran) the header probe.
     * The id is deterministic per repo and path, so asking twice maps to one queue row instead of
     * two indistinguishable transfers.
     */
    fun syntheticEntry(
        repoId: String,
        file: HfRepoFile,
        info: HfRepoInfo?,
        metadata: GgufMetadata?,
    ): CatalogueEntry {
        val architecture = metadata?.architecture
        val measuredContext = architecture?.contextTokens?.takeIf { it > 0 } ?: 0
        val hubContext = info?.contextTokens?.takeIf { it > 0 } ?: 0
        return CatalogueEntry(
            id = "hf:$repoId:${file.path}",
            displayName = file.path.substringAfterLast('/'),
            repo = repoId,
            fileName = file.path,
            sizeBytes = file.sizeBytes,
            sha256 = file.sha256,
            parameterLabel = "",
            quantization = quantizationFromPath(file.path),
            contextTokens = if (measuredContext > 0) measuredContext else hubContext,
            architecture = architecture?.name,
            layerCount = architecture?.layerCount,
            headCount = architecture?.headCount,
            kvHeadCount = architecture?.kvHeadCounts?.distinct()?.singleOrNull(),
            embeddingLength = architecture?.embeddingLength,
            licence = info?.license.orEmpty(),
            gated = info?.gated ?: false,
        )
    }

    /**
     * The one rule the download button follows; the screen only decides how to phrase it.
     *
     * docs/58 W2: an unknown licence is a blocking state before any fit arithmetic, because the app
     * cannot know what the user would be accepting. The default keeps the historical call sites (and
     * their tests) explicit: a caller that has no licence information says so by passing false.
     */
    fun downloadDecision(
        verdict: FitVerdict,
        licenceKnown: Boolean = true,
    ): HfDownloadDecision = when {
        !licenceKnown -> HfDownloadDecision.BLOCKED_LICENCE
        verdict.status == FitStatus.RUNS -> HfDownloadDecision.ALLOWED
        verdict.status == FitStatus.TIGHT -> HfDownloadDecision.CONFIRM_TIGHT
        verdict.status == FitStatus.WONT_RUN -> HfDownloadDecision.BLOCKED
        else -> HfDownloadDecision.ALLOWED_UNVERIFIED
    }

    private val QUANTIZATION = Regex("^I?Q[0-9][A-Z0-9_]*$")

    /** llama.cpp split naming: `model-00002-of-00004.gguf`. A shard alone is not a model. */
    private val SPLIT_SHARD = Regex("-\\d{5}-of-\\d{5}\\.gguf$")
}
