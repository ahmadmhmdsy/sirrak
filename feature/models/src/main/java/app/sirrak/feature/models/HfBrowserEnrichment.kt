package app.sirrak.feature.models

import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.sirrak.core.models.DeviceCapacity
import app.sirrak.core.models.FitStatus
import app.sirrak.core.models.GgufArchitecture
import app.sirrak.core.models.HfRepoFile
import app.sirrak.core.models.HfRepoInfo
import app.sirrak.core.models.HfResult
import app.sirrak.core.models.ModelFitEngine
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive

/**
 * The Hub's `pipeline_tag` reduced to the closed set the browser can label in both locales.
 * Anything the app has no honest label for stays [hfTaskKind] == null and is omitted from the UI;
 * guessing a task from the model name would be invented information.
 */
enum class HfTaskKind {
    TEXT_GENERATION,
    TEXT2TEXT_GENERATION,
    IMAGE_TEXT_TO_TEXT,
    AUTOMATIC_SPEECH_RECOGNITION,
    TEXT_TO_SPEECH,
    FEATURE_EXTRACTION,
    SENTENCE_SIMILARITY,
    SUMMARIZATION,
    TRANSLATION,
    QUESTION_ANSWERING,
    FILL_MASK,
    IMAGE_CLASSIFICATION,
}

/** The localised label of this task kind; every kind has one in AR and EN. */
@StringRes
fun HfTaskKind.labelRes(): Int = when (this) {
    HfTaskKind.TEXT_GENERATION -> R.string.hf_task_text_generation
    HfTaskKind.TEXT2TEXT_GENERATION -> R.string.hf_task_text2text
    HfTaskKind.IMAGE_TEXT_TO_TEXT -> R.string.hf_task_image_text_to_text
    HfTaskKind.AUTOMATIC_SPEECH_RECOGNITION -> R.string.hf_task_asr
    HfTaskKind.TEXT_TO_SPEECH -> R.string.hf_task_tts
    HfTaskKind.FEATURE_EXTRACTION -> R.string.hf_task_feature_extraction
    HfTaskKind.SENTENCE_SIMILARITY -> R.string.hf_task_sentence_similarity
    HfTaskKind.SUMMARIZATION -> R.string.hf_task_summarization
    HfTaskKind.TRANSLATION -> R.string.hf_task_translation
    HfTaskKind.QUESTION_ANSWERING -> R.string.hf_task_question_answering
    HfTaskKind.FILL_MASK -> R.string.hf_task_fill_mask
    HfTaskKind.IMAGE_CLASSIFICATION -> R.string.hf_task_image_classification
}

/**
 * Maps a Hub `pipeline_tag` to a label the browser can show. Matching is case-insensitive and
 * trim-tolerant because the Hub has published both spellings; an unknown tag is null, never a guess.
 */
fun hfTaskKind(pipelineTag: String?): HfTaskKind? =
    when (pipelineTag?.trim()?.lowercase()) {
        "text-generation" -> HfTaskKind.TEXT_GENERATION
        "text2text-generation" -> HfTaskKind.TEXT2TEXT_GENERATION
        "image-text-to-text" -> HfTaskKind.IMAGE_TEXT_TO_TEXT
        "automatic-speech-recognition" -> HfTaskKind.AUTOMATIC_SPEECH_RECOGNITION
        "text-to-speech" -> HfTaskKind.TEXT_TO_SPEECH
        "feature-extraction" -> HfTaskKind.FEATURE_EXTRACTION
        "sentence-similarity" -> HfTaskKind.SENTENCE_SIMILARITY
        "summarization" -> HfTaskKind.SUMMARIZATION
        "translation" -> HfTaskKind.TRANSLATION
        "question-answering" -> HfTaskKind.QUESTION_ANSWERING
        "fill-mask" -> HfTaskKind.FILL_MASK
        "image-classification" -> HfTaskKind.IMAGE_CLASSIFICATION
        else -> null
    }

/** The value after `prefix` in one tag, trimmed and lowercased; null when absent/empty. */
private fun String.valueAfterTagPrefix(prefix: String): String? {
    val trimmed = trim()
    if (!trimmed.startsWith(prefix, ignoreCase = true)) return null
    return trimmed.substring(prefix.length).trim().takeIf { it.isNotEmpty() }?.lowercase()
}

/** The first tag value after `prefix`, trimmed and lowercased, or null when no tag carries it. */
private fun List<String>.tagValue(prefix: String): String? =
    asSequence().mapNotNull { it.valueAfterTagPrefix(prefix) }.firstOrNull()

/** The declared licence id (`apache-2.0`) from the Hub tags, or null. */
fun hfLicenceSlug(tags: List<String>): String? = tags.tagValue("license:")

/**
 * The model this one was derived from (`base_model:Qwen/Qwen2.5-0.5B`). The Hub also emits a
 * relation marker (`base_model:finetune:org/name`), which is stripped so the card shows a repo id
 * the user can recognise and search for.
 */
fun hfBaseModelTag(tags: List<String>): String? {
    val raw = tags.asSequence()
        .map { it.trim() }
        .firstOrNull { it.startsWith("base_model:", ignoreCase = true) }
        ?.substring("base_model:".length)
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
        ?: return null
    val withoutRelation = listOf("finetune:", "adapter:", "merge:", "quantized:", "sparse:")
        .firstOrNull { raw.startsWith(it, ignoreCase = true) }
        ?.let { raw.substring(it.length) }
        ?: raw
    return withoutRelation.trim().takeIf { it.isNotEmpty() }
}

/** The declared language codes (`ar`, `en`) in Hub order, de-duplicated, capped for one line. */
fun hfLanguageCodes(
    tags: List<String>,
    max: Int = HfBrowserEnrichment.MAX_LANGUAGE_CODES,
): List<String> =
    tags.mapNotNull { tag -> tag.valueAfterTagPrefix("language:") }
        .distinct()
        .take(max)

/**
 * What the browser is allowed to say about fit BEFORE a header probe. The search response has no
 * file sizes and no KV numbers, so only a lower bound is knowable: the smallest GGUF plus the fixed
 * runtime overhead. If even that exceeds the usable RAM the answer is an honest no; otherwise the
 * answer is "may fit, open the repository to verify" - never "runs".
 */
enum class HfFitHint {
    /** Nothing to judge yet (no file, no sizes, or no device measurement). */
    UNKNOWN,

    /** The lower bound fits the usable RAM: a real possibility, not a promise. */
    LIKELY_FIT,

    /** Even weights + overhead exceed the usable RAM: it cannot fit on this phone. */
    NO_FIT,
}

/** One file's estimated cost after a header probe; [estimated] is always true by construction. */
data class HfFileEstimate(
    val path: String,
    val status: FitStatus,
    /** Weights + KV + overhead from [ModelFitEngine], for a "about 1.4 GB" line. */
    val totalBytes: Long,
)

/** The structured model-card summary, built only from fields the model-info response already has. */
data class HfCardSummary(
    val task: HfTaskKind?,
    val licence: String?,
    val languages: List<String>,
    val baseModel: String?,
    val lastUpdated: String?,
)

/** The pure enrichment rules: tags to labels, sizes to an honest hint, metadata to a card summary. */
object HfBrowserEnrichment {

    /** Most language codes shown on one line before the rest are dropped silently. */
    const val MAX_LANGUAGE_CODES = 4

    /**
     * The search-row hint. [smallestFileBytes] is the smallest GGUF the repo lists (null when the
     * file list has not answered); [capacity] is the measured device snapshot. The KV cache is not
     * included because no header was read, so a [HfFitHint.LIKELY_FIT] means "the floor fits".
     */
    fun fitHint(
        smallestFileBytes: Long?,
        capacity: DeviceCapacity,
        overheadBytes: Long = ModelFitEngine.DEFAULT_OVERHEAD_BYTES,
    ): HfFitHint {
        if (smallestFileBytes == null || smallestFileBytes <= 0L) return HfFitHint.UNKNOWN
        // A device report that measured nothing cannot support a verdict either way.
        if (capacity.totalRamMb <= 0) return HfFitHint.UNKNOWN
        val usableMb = capacity.usableRamMb
        if (usableMb <= 0) return HfFitHint.NO_FIT
        val lowerBoundMb = (smallestFileBytes + overheadBytes) / ModelFitEngine.MB
        return if (lowerBoundMb > usableMb) HfFitHint.NO_FIT else HfFitHint.LIKELY_FIT
    }

    /**
     * Per-file estimates for the repo page, keyed by path and in the same order as [files]. Before a
     * probe [architecture] is null, the engine answers UNKNOWN and the row keeps its size only.
     */
    fun fileEstimates(
        files: List<HfRepoFile>,
        architecture: GgufArchitecture?,
        capacity: DeviceCapacity,
        engine: ModelFitEngine,
        requestedContext: Int = ModelFitEngine.DEFAULT_CONTEXT,
    ): Map<String, HfFileEstimate> =
        files.associate { file ->
            val verdict = engine.evaluate(
                fileBytes = file.sizeBytes,
                architecture = architecture,
                requestedContext = requestedContext,
                capacity = capacity,
            )
            file.path to HfFileEstimate(
                path = file.path,
                status = verdict.status,
                totalBytes = verdict.footprint.totalBytes,
            )
        }

    /**
     * The card summary; null when the card itself did not load. Every field is optional on purpose:
     * a missing declaration is shown as "not declared", never filled in from the model name.
     */
    fun cardSummary(info: HfRepoInfo?): HfCardSummary? {
        if (info == null) return null
        return HfCardSummary(
            task = hfTaskKind(info.task),
            // The card's declared licence wins; the tag is the fallback the Hub always publishes.
            licence = info.license?.trim()?.takeIf { it.isNotEmpty() } ?: hfLicenceSlug(info.tags),
            languages = hfLanguageCodes(info.tags),
            baseModel = hfBaseModelTag(info.tags),
            lastUpdated = info.lastModified?.takeIf { it.isNotBlank() },
        )
    }
}

/** The one Hub call the prefetcher needs, as a seam so the pure cap/cache rules can be tested. */
fun interface HfRepoFileSource {
    suspend fun files(repoId: String): HfResult<List<HfRepoFile>>
}

/** What the search row may show for one repo's hint; PENDING is "not asked yet". */
enum class HfHintState {
    /** Not requested (beyond the cap, or the row is not in the first page): the row shows nothing. */
    PENDING,

    /** One repo-info call is in flight for this row: «جارٍ تقدير التوافق…». */
    ESTIMATING,

    /** The hint is known (it may still be [HfFitHint.UNKNOWN] when the repo lists no sized GGUF). */
    READY,

    /** The call failed or was blocked; the row stays neutral and says nothing about fit. */
    UNAVAILABLE,
}

/**
 * One repo's hint state plus, once known, the hint itself and the honest size facts behind it: the
 * smallest runnable GGUF's real byte count and the quantisation label its file name carries. Both
 * are null when unknown; [quantization] is a name label, never a measurement.
 */
data class HfRepoHint(
    val state: HfHintState,
    val hint: HfFitHint? = null,
    /** Real size of the smallest runnable GGUF the repo lists, or null when not known. */
    val smallestBytes: Long? = null,
    /** Quantisation label from that file's name ("Q4_K_M"), or null when it carries none. */
    val quantization: String? = null,
)

/**
 * Bounded, cancellable per-result fit hints for the first search page. The search response carries
 * no file sizes, so answering "does it fit?" costs one more repo-info call per result; this class
 * spends at most [cap] of them per page, runs at most [concurrency] at a time, caches every answer
 * (including failures) by repo id for the session, and never lets a failed hint break the page.
 *
 * The cap and the cache are policy, not UI: the anonymous budget is 500 API calls per five minutes
 * and a search page must not turn into twenty of them.
 */
class HfRepoPrefetcher(
    private val source: HfRepoFileSource,
    private val capacity: () -> DeviceCapacity,
    private val cap: Int = DEFAULT_CAP,
    private val concurrency: Int = DEFAULT_CONCURRENCY,
) {

    var hints by mutableStateOf<Map<String, HfRepoHint>>(emptyMap())
        private set

    /** The hint of [repoId]; PENDING means "not asked (yet)", which the UI renders as nothing. */
    fun hintOf(repoId: String): HfRepoHint = hints[repoId] ?: HfRepoHint(HfHintState.PENDING)

    /**
     * The ids this call would actually request: first page order, de-duplicated, capped, and with
     * everything already settled or in flight removed. Pure so the budget rule is testable.
     */
    fun plan(repoIds: List<String>, cap: Int = this.cap): List<String> =
        repoIds.asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .filter { it !in hints }
            .take(cap.coerceAtLeast(0))
            .toList()

    /**
     * Requests the hints for [repoIds] (at most [cap], at most [concurrency] at a time), updating
     * [hints] as each answer lands. Cancellation stops the remaining requests: the caller's scope
     * owns the page, so leaving it must not keep spending the budget.
     */
    suspend fun prefetch(repoIds: List<String>) {
        val targets = plan(repoIds)
        if (targets.isEmpty()) return
        mark(targets, HfRepoHint(HfHintState.ESTIMATING))
        try {
            targets.chunked(concurrency.coerceAtLeast(1)).forEach { chunk ->
                coroutineContext.ensureActive()
                val settled = coroutineScope {
                    chunk.map { id -> async { id to estimate(id) } }.awaitAll()
                }
                mark(settled)
            }
        } finally {
            // A cancelled run must not leave rows stuck on «جارٍ تقدير التوافق…» forever.
            val asked = targets.filter { hints[it]?.state == HfHintState.ESTIMATING }
            if (asked.isNotEmpty()) mark(asked, HfRepoHint(HfHintState.UNAVAILABLE))
        }
    }

    private suspend fun estimate(repoId: String): HfRepoHint {
        val result = try {
            source.files(repoId)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        val hint = when (result) {
            is HfResult.Success -> {
                // AC-7/M8: judge the smallest file that could be the model, not a projector or shard.
                val smallest = HfBrowseLogic.runnableGgufFiles(result.value)
                    .filter { it.sizeBytes > 0L }
                    .minByOrNull { it.sizeBytes }
                HfRepoHint(
                    state = HfHintState.READY,
                    hint = HfBrowserEnrichment.fitHint(smallest?.sizeBytes, capacity()),
                    // The same file list answers "how big is the smallest model" without a new call.
                    smallestBytes = smallest?.sizeBytes,
                    quantization = smallest?.let { HfBrowseLogic.quantizationFromPath(it.path) }
                        ?.takeIf { it.isNotEmpty() },
                )
            }
            // A blocked or failed hint is silent: the row shows no fit claim rather than a guess.
            else -> HfRepoHint(HfHintState.UNAVAILABLE)
        }
        return hint
    }

    private fun mark(entries: List<Pair<String, HfRepoHint>>) {
        if (entries.isEmpty()) return
        hints = hints + entries
    }

    private fun mark(ids: List<String>, hint: HfRepoHint) {
        if (ids.isEmpty()) return
        hints = hints + ids.associateWith { hint }
    }

    companion object {
        /** At most this many repo-info calls per search page. */
        const val DEFAULT_CAP = 8

        /** At most this many in flight; keeps the anon budget and the radio polite. */
        const val DEFAULT_CONCURRENCY = 2
    }
}
