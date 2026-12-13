package app.sirrak.core.lab

/**
 * 2.5.0: the two text-to-text Lab tasks. Both run on the chat model the reader already imported
 * through the one [app.sirrak.core.runtime.InferenceEngine] seam; nothing is downloaded for them and
 * no endpoint is added, so the Lab stays inside the shipped five-feature network promise.
 *
 * A task is a prompt, an input cap and a cleanup rule - not a model. The copy on the task page must
 * keep saying that a small model may be wrong: tashkeel and translation are the model's judgement,
 * never a deterministic rule, and the reader edits the result before copying it (docs/86).
 */
enum class LabTextTask {
    TASHKEEL,
    TRANSLATE_EN_AR,
    ;

    /** The registry id of the same task in [LabTasks]; the page and the draft use this string. */
    val taskId: String
        get() = when (this) {
            TASHKEEL -> LabTasks.TASHKEEL_ID
            TRANSLATE_EN_AR -> LabTasks.TRANSLATE_EN_AR_ID
        }
}

/** One model request: the fixed Arabic system instruction and the reader's text as the user turn. */
data class LabTextRequest(
    val system: String,
    val prompt: String,
)

/** Why a text task did not produce a result; ids are stable and never shown raw. */
enum class LabTextFailure(val id: String) {
    EMPTY_INPUT("empty_input"),
    INPUT_TOO_LONG("input_too_long"),

    /** No chat model is loaded; the page says so before the button is offered, and this is the belt. */
    MODEL_NOT_READY("model_not_ready"),

    /** The engine finished without text (or only formatting); retrying a shorter input is the honest advice. */
    NO_OUTPUT("no_output"),

    ENGINE_FAILED("engine_failed"),
    ;
}

/**
 * The one owner of the text tasks' limits and text rules. The values are deliberately small: the
 * heuristic cap keeps one run inside a phone-sized generation (the default 512-token ceiling and a
 * slow CPU), and the page prints this cap on the card and under the field so the promise is visible.
 */
object LabTextRules {
    /** Characters of one input, counted as the reader typed them (not after cleanup). */
    const val MAX_INPUT_CHARS: Int = 400

    /** The generation ceiling for one run; the engine may stop earlier at its own limit. */
    const val MAX_OUTPUT_TOKENS: Int = 768

    /** Low temperature: these are constrained rewrites, not creative writing. */
    const val TEMPERATURE: Float = 0.2f
    const val TOP_P: Float = 0.9f
    const val TOP_K: Int = 20
    const val REPEAT_PENALTY: Float = 1.1f

    /** Why this input cannot run, or null when it can. */
    fun validate(raw: String): LabTextFailure? {
        if (raw.isBlank()) return LabTextFailure.EMPTY_INPUT
        if (raw.length > MAX_INPUT_CHARS) return LabTextFailure.INPUT_TOO_LONG
        return null
    }

    /** Builds the request for a validated input; the caller has already run [validate]. */
    fun request(task: LabTextTask, input: String): LabTextRequest = LabTextRequest(
        system = LabTextPrompts.system(task),
        prompt = LabText.tidy(input),
    )

    private val LABELS = listOf(
        "النص المشكَّل",
        "النص المشكل",
        "النص",
        "الترجمة",
        "الإجابة",
        "الخرج",
        "Output",
        "Translation",
        "Result",
        "Text",
    )

    /**
     * Turns raw model output into the paragraph the reader edits. It removes transport noise only -
     * a wrapping code fence, one leading label such as «النص المشكَّل:», one pair of wrapping quotes -
     * then applies [LabText.tidy]. Diacritics, tatweel and the model's own letters are kept: a silent
     * orthography change would be a claim about the text that the model never made.
     */
    fun clean(raw: String): String {
        var text = raw.trim()
        if (text.startsWith("```")) {
            val firstNewline = text.indexOf('\n')
            if (firstNewline >= 0) text = text.substring(firstNewline + 1).trimStart()
            val closing = text.lastIndexOf("```")
            if (closing >= 0) text = text.substring(0, closing)
            text = text.trim()
        }
        text = stripLeadingLabel(text)
        text = stripEchoedInput(text)
        text = stripWrappingQuotes(text)
        return LabText.tidy(text)
    }

    /**
     * The 2.5.0 device walk: a small model copied the prompt's example arrow and answered
     * «input ← result». The arrow is transport noise from the instruction, not the reading, so
     * everything before the first arrow is dropped, whenever both sides carry text; an arrow the reader typed themselves is not
     * in the input cap's ordinary prose and this only runs on model output, never on their text.
     */
    private fun stripEchoedInput(raw: String): String {
        val arrow = raw.indexOfAny(charArrayOf('←', '→'))
        if (arrow <= 0) return raw
        val answer = raw.substring(arrow + 1).trimStart()
        return if (answer.isEmpty()) raw else answer
    }

    private fun stripLeadingLabel(raw: String): String {
        val colon = raw.indexOfAny(charArrayOf(':', '：'))
        if (colon < 0 || colon > 24) return raw
        val label = raw.substring(0, colon).trim().trim('*', '_', ' ').trim()
        return if (LABELS.any { it.equals(label, ignoreCase = true) }) {
            raw.substring(colon + 1).trimStart()
        } else {
            raw
        }
    }

    private fun stripWrappingQuotes(raw: String): String {
        val pairs = listOf('"' to '"', '\'' to '\'', '«' to '»', '“' to '”', '`' to '`')
        if (raw.length < 2) return raw
        val first = raw.first()
        val last = raw.last()
        val pair = pairs.firstOrNull { it.first == first && it.second == last } ?: return raw
        return raw.substring(1, raw.length - 1).trim()
    }
}

/**
 * The fixed instructions. They are Arabic because the model is asked to work on Arabic, and are not
 * localised per UI language: the reader may run the task from an English UI and still needs the same
 * output. Both instructions forbid commentary so the result stays one editable paragraph.
 */
object LabTextPrompts {
    fun system(task: LabTextTask): String = when (task) {
        // The 2.5.0 device walk showed that a 0.5B model given only a rule echoes the user text and
        // quotes the instruction back (docs/86). One worked pair is the shortest change that keeps a
        // tiny model on the rewrite task; the rules stay first so the example never becomes the task.
        LabTextTask.TASHKEEL -> "أنت أداة تشكيل عربية. ضع الحركات (الفتحة والضمة والكسرة والسكون " +
            "والتنوين والشدة) على حروف كل كلمة في نص المستخدم، وأعد النص نفسه مشكَّلًا فقط، بلا شرح " +
            "ولا اقتباس ولا ترجمة.\n" +
            "مثال: «كتاب جديد» ← «كِتَابٌ جَدِيدٌ»."

        LabTextTask.TRANSLATE_EN_AR -> "أنت مترجم من الإنجليزية إلى العربية الفصحى. ترجم نص المستخدم " +
            "إلى العربية، وحافظ على المعنى والأسماء والأرقام، وأعد الترجمة العربية فقط بلا شرح ولا " +
            "مقدمة ولا ترجمة عكسية ولا اقتباس.\n" +
            "مثال: «Good morning» ← «صباح الخير»."
    }
}
