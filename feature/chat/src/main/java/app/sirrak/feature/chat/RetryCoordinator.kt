package app.sirrak.feature.chat

import app.sirrak.core.runtime.AttemptStats
import app.sirrak.core.runtime.PreviousAttempt

/**
 * docs/58 W3: how well a candidate model fits this device. The host maps its own fit verdict onto
 * this small enum so the picker logic stays in :feature:chat and stays testable on the JVM.
 */
enum class RetryFit {
    /** The model fits and is expected to run. */
    FITS,
    /** The model fits with a warning; still a legal choice, clearly labelled. */
    TIGHT,
    /** The model did not fit: it cannot be chosen for a retry. */
    REFUSED,
    /** The device could not be measured: treated as refused rather than silently offered. */
    UNKNOWN,
}

/** A model a retry can switch to; [displayName] is shown as-is (model names are not translated). */
data class RetryCandidate(
    val modelId: String,
    val displayName: String,
    val fit: RetryFit,
) {
    /** docs/58 W3: a refused or unmeasured model cannot be chosen. */
    val selectable: Boolean get() = fit == RetryFit.FITS || fit == RetryFit.TIGHT
}

/**
 * The host seam a non-destructive retry needs: which models exist, which one is loaded, and how to
 * move the engine to another model. The app implements it with ModelStore + the loaded engine; the
 * store keeps the two attempts as data, so nothing here assumes two models can be resident.
 */
interface RetryModelHost {
    /** Every installed model with its fit verdict for this device. */
    fun candidates(): List<RetryCandidate>

    /** The id of the model the engine holds now, or null when nothing is loaded. */
    fun currentModelId(): String?

    /**
     * Loads [modelId] and returns true only when the engine is Ready afterwards. False leaves the
     * caller to keep the old answer and report a typed failure instead of a half-switched state.
     */
    suspend fun switchTo(modelId: String): Boolean

    /** Puts the previously loaded model back; failures are reported, never thrown. */
    suspend fun switchBack(modelId: String): Boolean

    /**
     * 2.7.1 (UI-2/UI-3): loads the model the store has selected, which is the user's explicit
     * "Try it again" / "Ask again" after the app closed inside it. Returns true only when the engine
     * is Ready afterwards. The default keeps hosts that predate the crash hold source-compatible.
     */
    suspend fun loadSelected(): Boolean = false
}

/**
 * docs/58 W3 pure rules: which candidates a retry may offer and whether the action exists at all.
 * Kept out of the 1,800-line store so the same rules are tested on their own.
 */
object RetryCoordinator {

    /**
     * The picker's rows: only models that fit, de-duplicated by id, in the host's order, and never
     * the model that already holds the answer. The loaded model is matched by id and by display
     * name because an imported file can be described by the catalogue while the engine reports the
     * file's own name (for example "… instruct q4 k m 2"); that mismatch must not offer a retry on
     * the model the answer came from.
     */
    fun selectable(
        candidates: List<RetryCandidate>,
        currentModelId: String? = null,
        loadedDisplayName: String? = null,
    ): List<RetryCandidate> = candidates.filter { candidate ->
        candidate.selectable &&
            candidate.modelId != currentModelId &&
            !sameLoadedModel(candidate.displayName, loadedDisplayName)
    }.distinctBy { it.modelId }

    /** True when [displayName] names the model the engine reports as loaded. */
    private fun sameLoadedModel(displayName: String, loadedDisplayName: String?): Boolean {
        val loaded = normalizeName(loadedDisplayName ?: return false)
        val candidate = normalizeName(displayName)
        if (loaded.isEmpty() || candidate.isEmpty()) return false
        return loaded.startsWith(candidate) || candidate.startsWith(loaded)
    }

    private fun normalizeName(name: String): String = name
        .lowercase()
        .removeSuffix(".gguf")
        .replace(Regex("[^a-z0-9.]+"), " ")
        .trim()

    /**
     * A retry is offered only when a host exists, some other model fits, and the last turn is a
     * finished answer that can carry a previous attempt.
     */
    fun canOffer(host: RetryModelHost?, hasFinishedAnswer: Boolean): Boolean =
        host != null && hasFinishedAnswer && selectable(host.candidates()).isNotEmpty()

    /**
     * The previous attempt recorded when a retry replaces [answerText] written by [modelName].
     * [stats] is that attempt's own measurement (docs/59 A-2), null when its engine measured nothing.
     */
    fun previousAttempt(
        answerText: String,
        modelName: String,
        stopped: Boolean,
        truncated: Boolean,
        stats: AttemptStats? = null,
    ): PreviousAttempt = PreviousAttempt(
        text = answerText,
        modelName = modelName,
        stopped = stopped,
        truncated = truncated,
        stats = stats,
    )
}