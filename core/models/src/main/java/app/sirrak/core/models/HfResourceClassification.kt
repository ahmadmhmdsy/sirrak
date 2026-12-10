package app.sirrak.core.models

/** What one classification was built from, strongest evidence first. */
enum class HfResourceEvidence {
    /** A file name proves the container (`.gguf` or `.litertlm`); nothing weaker is "verified". */
    FILE_NAME,

    /** The Hub's declared `pipeline_tag` names the task, but no file was read. */
    PIPELINE_TAG,

    /** A repository tag names the family, but neither the task field nor a file agreed. */
    REPO_TAG,

    /** No usable evidence; [HfResourceClassification.kind] is null. */
    NONE,
}

/**
 * One repo's resource family and the evidence behind it. [verified] is true only when a file name
 * proves the container; a declared task or tag stays "unverified" by construction, because this app
 * has not opened the files and must not claim compatibility it cannot see.
 */
data class HfResourceClassification(
    /** The family, or null when nothing the classifier trusts named one. */
    val kind: HfResourceKind?,
    val evidence: HfResourceEvidence,
    /** True only for [HfResourceEvidence.FILE_NAME]; declarations are never verified. */
    val verified: Boolean = false,
)

/**
 * Maps what the Hub publishes about a repo to one of the three resource families the browser serves.
 * The rules are ordered so a file name outranks every declaration: the container is what tells this
 * build whether it could ever import the resource, while `pipeline_tag` and tags are uploader
 * declarations it must show as unverified.
 *
 * Honest limits, on purpose:
 * - Only `.gguf` and `.litertlm` are file evidence; no other extension proves a family.
 * - A Whisper GGUF has both containers' signals; `.gguf` wins because it is the family the current
 *   importer handles, and the UI still shows the declared ASR task beside it.
 * - Speech resources are never "verified": this build has no speech importer to check them against.
 */
object HfResourceClassifier {

    /** Tags that name the speech family when the task field is missing or unrecognised. */
    private val SPEECH_TAGS = setOf("whisper", "sherpa-onnx", "asr", "automatic-speech-recognition")

    /** Tags that name the LiteRT family when no file list is available yet. */
    private val LITERTLM_TAGS = setOf("litertlm")

    private val GGUF_SUFFIX = ".gguf"
    private val LITERTLM_SUFFIX = ".litertlm"

    /**
     * Classifies one repo. [fileNames] are paths from the Hub file tree (empty when only a search
     * row is known); [pipelineTag] and [tags] are the Hub's declarations.
     */
    fun classify(
        pipelineTag: String?,
        tags: List<String>,
        fileNames: List<String> = emptyList(),
    ): HfResourceClassification {
        val files = fileNames.map { it.trim().lowercase() }
        // Container evidence first: it is the only signal this app can call verified.
        if (files.any { it.endsWith(GGUF_SUFFIX) }) {
            return HfResourceClassification(HfResourceKind.CHAT_GGUF, HfResourceEvidence.FILE_NAME, verified = true)
        }
        if (files.any { it.endsWith(LITERTLM_SUFFIX) }) {
            return HfResourceClassification(HfResourceKind.EMBEDDINGS, HfResourceEvidence.FILE_NAME, verified = true)
        }

        val byPipeline = pipelineKind(pipelineTag)
        if (byPipeline != null) {
            return HfResourceClassification(byPipeline, HfResourceEvidence.PIPELINE_TAG)
        }

        val normalizedTags = tags.map { it.trim().lowercase() }
        val byTag = when {
            normalizedTags.any { it in SPEECH_TAGS } -> HfResourceKind.SPEECH_RECOGNITION
            normalizedTags.any { it in LITERTLM_TAGS } -> HfResourceKind.EMBEDDINGS
            "gguf" in normalizedTags -> HfResourceKind.CHAT_GGUF
            else -> null
        }
        return if (byTag == null) {
            HfResourceClassification(kind = null, evidence = HfResourceEvidence.NONE)
        } else {
            HfResourceClassification(byTag, HfResourceEvidence.REPO_TAG)
        }
    }

    /** The family a closed, recognised task id implies; null for a task the browser does not know. */
    private fun pipelineKind(pipelineTag: String?): HfResourceKind? =
        when (pipelineTag?.trim()?.lowercase()) {
            "automatic-speech-recognition" -> HfResourceKind.SPEECH_RECOGNITION
            "feature-extraction", "sentence-similarity" -> HfResourceKind.EMBEDDINGS
            "text-generation", "text2text-generation", "image-text-to-text" -> HfResourceKind.CHAT_GGUF
            else -> null
        }
}
