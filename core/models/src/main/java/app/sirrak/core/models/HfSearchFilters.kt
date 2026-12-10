package app.sirrak.core.models

/**
 * The resource families the in-app Hugging Face browser can search. The family is the page's
 * promise about what the user is looking for; [HfSearchTask] turns it into a closed Hub recipe.
 *
 * [id] is stable state (it may be shown in diagnostics), never a network value: every parameter
 * that reaches the Hub comes from the enums below, so no caller text can slip into the URL.
 */
enum class HfResourceKind(
    val id: String,
) {
    /** Chat and vision GGUF models: the only kind this build can actually import and run. */
    CHAT_GGUF("chat_gguf"),

    /** Speech-to-text resources (Whisper family and sherpa-onnx family). Read-only discovery. */
    SPEECH_RECOGNITION("speech_recognition"),

    /** LiteRT-LM (`.litertlm`) resources and general embedding models. Read-only discovery. */
    EMBEDDINGS("embeddings");

    /** The chip a fresh selection of this kind starts on: the broadest honest recipe. */
    fun defaultTask(): HfSearchTask = when (this) {
        CHAT_GGUF -> HfSearchTask.CHAT_ALL
        SPEECH_RECOGNITION -> HfSearchTask.SPEECH_ALL
        EMBEDDINGS -> HfSearchTask.EMBEDDINGS_LITERTLM
    }
}

/**
 * One task/subtype choice inside a [HfResourceKind] and the exact closed Hub parameters it implies.
 * All [tags] are Hub tags the public models API accepts as a comma-separated `filter` (ANDed),
 * and [pipelineTag] is the API's own `pipeline_tag` value. Nothing here is user text.
 *
 * The recipes were checked against the public API on 2026-12-10: `filter=gguf`,
 * `filter=automatic-speech-recognition`, `filter=whisper`, `filter=sherpa-onnx`,
 * `filter=litertlm`, `pipeline_tag=...`, `sort=lastModified`, `direction=-1` and
 * comma-separated tag ANDs (for example `filter=gguf,ar`) all answer normally.
 */
enum class HfSearchTask(
    val id: String,
    val kind: HfResourceKind,
    /** Hub `pipeline_tag` value, or null when the recipe does not constrain the task field. */
    val pipelineTag: String? = null,
    /** Hub tag filters ANDed together; each value is a fixed tag, never caller text. */
    val tags: List<String> = emptyList(),
) {
    /** Every GGUF model, exactly the recipe the browser shipped with. */
    CHAT_ALL("chat_all", HfResourceKind.CHAT_GGUF, tags = listOf("gguf")),

    /** Text-generation GGUF models. */
    CHAT_TEXT("chat_text", HfResourceKind.CHAT_GGUF, pipelineTag = "text-generation", tags = listOf("gguf")),

    /** Vision-language GGUF models. */
    CHAT_VISION("chat_vision", HfResourceKind.CHAT_GGUF, pipelineTag = "image-text-to-text", tags = listOf("gguf")),

    /** All models tagged as automatic speech recognition. */
    SPEECH_ALL("speech_all", HfResourceKind.SPEECH_RECOGNITION, tags = listOf("automatic-speech-recognition")),

    /** Whisper-family speech recognition models. */
    SPEECH_WHISPER("speech_whisper", HfResourceKind.SPEECH_RECOGNITION, tags = listOf("automatic-speech-recognition", "whisper")),

    /** sherpa-onnx family speech recognition models that publish the tag. */
    SPEECH_SHERPA("speech_sherpa", HfResourceKind.SPEECH_RECOGNITION, tags = listOf("automatic-speech-recognition", "sherpa-onnx")),

    /** LiteRT-LM resources (the Hub's `litertlm` tag), the container this build plans to import. */
    EMBEDDINGS_LITERTLM("embeddings_litertlm", HfResourceKind.EMBEDDINGS, tags = listOf("litertlm")),

    /** General embedding models by their Hub task. */
    EMBEDDINGS_GENERAL("embeddings_general", HfResourceKind.EMBEDDINGS, pipelineTag = "feature-extraction");

    companion object {
        /** The task chips of [kind], in display order, with the kind's default first. */
        fun forKind(kind: HfResourceKind): List<HfSearchTask> = entries.filter { it.kind == kind }
    }
}

/**
 * A language chip. The public models API does not support a separate `language` parameter; it
 * filters languages through the same tag list, where the Hub publishes bare ISO codes (verified:
 * `filter=ar`, `filter=gguf,ar`). The code is fixed here, so no locale or user text reaches the URL.
 */
enum class HfSearchLanguage(
    /** The Hub's own language tag, a bare ISO 639-1 code. */
    val tag: String,
) {
    ARABIC("ar"),
    ENGLISH("en"),
}

/** The Hub's documented sort keys for model search. */
enum class HfSearchSort(
    val apiValue: String,
) {
    DOWNLOADS("downloads"),
    LIKES("likes"),
    LAST_MODIFIED("lastModified"),
}

/** Hub direction values: -1 descending, 1 ascending, matching the browser's shipped URL. */
enum class HfSearchDirection(
    val apiValue: String,
) {
    DESCENDING("-1"),
    ASCENDING("1"),
}

/**
 * One complete, whitelisted search request. Every field is an enum or a data class of enums, so a
 * caller can compose only recipes this app has verified; the free-text query stays separate in
 * [HfClient.search] and is the only value percent-encoded from caller input.
 *
 * The defaults reproduce the shipped GGUF browser exactly: `filter=gguf`, sort downloads,
 * descending, so [HfClient.search] without filters keeps its old URL.
 */
data class HfSearchFilters(
    val kind: HfResourceKind = HfResourceKind.CHAT_GGUF,
    /** The chip; when it belongs to another kind [effectiveTask] falls back to the kind's default. */
    val task: HfSearchTask = HfSearchTask.CHAT_ALL,
    val language: HfSearchLanguage? = null,
    val sort: HfSearchSort = HfSearchSort.DOWNLOADS,
    val direction: HfSearchDirection = HfSearchDirection.DESCENDING,
) {

    /** The task actually sent, so a stale task from a previous kind can never leak a recipe. */
    val effectiveTask: HfSearchTask
        get() = if (task.kind == kind) task else kind.defaultTask()

    /** The comma-separated `filter` value: task tags first, then the language tag. */
    val tagFilter: String
        get() = buildList {
            addAll(effectiveTask.tags)
            language?.let { add(it.tag) }
        }.joinToString(",")

    /** The `pipeline_tag` value, or null when the recipe does not constrain it. */
    val pipelineTag: String?
        get() = effectiveTask.pipelineTag

    /** True when a chip differs from the kind's fresh state, so the page can offer "clear". */
    val hasActiveChips: Boolean
        get() = effectiveTask != kind.defaultTask() ||
            language != null ||
            sort != HfSearchSort.DOWNLOADS ||
            direction != HfSearchDirection.DESCENDING

    /** Switches kind and resets the task chip to that kind's default; language and sort stay. */
    fun withKind(kind: HfResourceKind): HfSearchFilters =
        if (kind == this.kind) this else copy(kind = kind, task = kind.defaultTask())

    /** Selects [task]; a task from another kind switches to that kind first, never a broken pair. */
    fun withTask(task: HfSearchTask): HfSearchFilters =
        if (task.kind == kind) copy(task = task) else copy(kind = task.kind, task = task)

    fun withLanguage(language: HfSearchLanguage?): HfSearchFilters = copy(language = language)

    fun withSort(sort: HfSearchSort): HfSearchFilters = copy(sort = sort)

    fun withDirection(direction: HfSearchDirection): HfSearchFilters = copy(direction = direction)

    /** Clears the chips only: the chosen kind stays, task returns to its default, order to downloads. */
    fun resetChips(): HfSearchFilters = copy(
        task = kind.defaultTask(),
        language = null,
        sort = HfSearchSort.DOWNLOADS,
        direction = HfSearchDirection.DESCENDING,
    )
}
