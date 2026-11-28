package app.sirrak.feature.chat

import app.sirrak.core.design.MarkdownBlock
import app.sirrak.core.design.MarkdownParser
import app.sirrak.core.runtime.Citation

/**
 * P1-06/P1-10: text-level helpers for a settled answer — the words a reader actually sees, and the
 * provenance numbers its inline [n] markers point at.
 *
 * The rendered answer is Markdown ([app.sirrak.core.design.MarkdownText] paints it); the clipboard
 * and the share sheet must carry the same prose, not the punctuation of the source. The parser is the
 * renderer's own ([MarkdownParser]), so what this function returns cannot drift from what was drawn.
 */
internal fun renderedAnswerText(markdown: String): String {
    val blocks = MarkdownParser.parse(markdown)
    if (blocks.isEmpty()) return markdown.trim()
    val out = StringBuilder()
    fun appendBlock(text: String) {
        if (text.isBlank()) return
        if (out.isNotEmpty()) out.append("\n\n")
        out.append(text)
    }
    blocks.forEach { block ->
        when (block) {
            is MarkdownBlock.Heading -> appendBlock(inlinePlainText(block.text))
            is MarkdownBlock.Paragraph -> appendBlock(inlinePlainText(block.text))
            // A fenced block is already the text the reader sees; its markers are content, not styling.
            is MarkdownBlock.CodeBlock -> {
                val code = block.code.trimEnd()
                if (code.isNotBlank()) {
                    if (out.isNotEmpty()) out.append("\n\n")
                    out.append(code)
                }
            }
            is MarkdownBlock.BulletList -> appendBlock(
                block.items.joinToString("\n") { "• " + inlinePlainText(it) },
            )
            is MarkdownBlock.OrderedList -> appendBlock(
                block.items.mapIndexed { index, item -> "${block.start + index}. " + inlinePlainText(item) }
                    .joinToString("\n"),
            )
            is MarkdownBlock.Quote -> appendBlock(inlinePlainText(block.text))
            is MarkdownBlock.Table -> {
                val rows = block.rows.joinToString("\n") { row ->
                    row.joinToString(" | ") { inlinePlainText(it) }
                }
                val header = block.header.joinToString(" | ") { inlinePlainText(it) }
                appendBlock(if (rows.isBlank()) header else header + "\n" + rows)
            }
            MarkdownBlock.Rule -> Unit
        }
    }
    return out.toString().trim()
}

/** Inline styling removed the way it is painted: emphasis markers, code ticks and link targets. */
internal fun inlinePlainText(text: String): String {
    var line = IMAGE.replace(text) { it.groupValues[1] }
    line = LINK.replace(line) { it.groupValues[1] }
    line = CODE.replace(line) { it.groupValues[1] }
    line = line.replace("**", "").replace("__", "").replace("~~", "")
    line = STAR.replace(line) { it.groupValues[1] }
    line = UNDERSCORE.replace(line) { it.groupValues[1] }
    return line.trim()
}

/**
 * P1-10: one settled answer's provenance. [numbers] is aligned with [citations] (the source number
 * the model wrote as [n]); [retrieved] marks the honest fallback where the model cited nothing and
 * every retrieved source is listed as "retrieved, not cited" instead of pretending to be a citation.
 */
internal data class AnswerCitations(
    val citations: List<Citation> = emptyList(),
    val numbers: List<Int> = emptyList(),
    val retrieved: Boolean = false,
)

/**
 * P1-10: the source numbers in [answer]'s [n] markers, first mention first, deduplicated — but only
 * when they account for every citation in a restored turn (the store keeps the exact numbers for a
 * live answer; this is the fallback for a conversation read back from disk, where the numbers were
 * not part of the saved format). An incomplete mapping returns empty instead of guessing: a chip must
 * never point at the wrong [n].
 */
internal fun citedNumbersIn(answer: String, citationCount: Int): List<Int> {
    if (answer.isEmpty() || citationCount <= 0) return emptyList()
    val numbers = ArrayList<Int>(citationCount)
    for (match in MARKER.findAll(answer)) {
        val number = match.groupValues[1].toIntOrNull() ?: continue
        if (number !in 1..99 || number in numbers) continue
        numbers += number
        if (numbers.size == citationCount) break
    }
    return if (numbers.size == citationCount) numbers else emptyList()
}

/** P1-10: whether the answer refers to numbered sources at all ("the model cited something"). */
internal fun answerCitesSources(answer: String): Boolean = MARKER.containsMatchIn(answer)

private val MARKER = Regex("\\[([0-9]{1,2})]")
private val IMAGE = Regex("!\\[([^]]*)]\\([^)]*\\)")
private val LINK = Regex("\\[([^]]*)]\\([^)]*\\)")
private val CODE = Regex("`([^`]*)`")
private val STAR = Regex("\\*([^*\\n]+)\\*")
private val UNDERSCORE = Regex("(?<![\\p{L}\\p{N}])_([^_\\n]+)_(?![\\p{L}\\p{N}])")
