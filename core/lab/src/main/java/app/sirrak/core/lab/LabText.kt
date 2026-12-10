package app.sirrak.core.lab

/**
 * Cleanup applied to extracted text before it reaches the user's editor.
 *
 * It removes transport noise only - Windows line endings, bidi control characters a recogniser can
 * emit around right-to-left runs, non-breaking spaces, tabs and runs of spaces, and empty lines. It
 * deliberately does **not** normalise Arabic orthography: diacritics (tashkeel), tatweel and the
 * exact letters the engine read stay as they are, because the user edits and copies this text and a
 * silent spelling change would be a lie about what the page said (docs/69 §3.3).
 */
object LabText {

    /** Bidi/format controls that carry no visible glyph and make copied text behave unexpectedly. */
    private val FORMAT_CONTROLS = setOf(
        '؜', // Arabic letter mark
        '​', // zero width space
        '‎', // left-to-right mark
        '‏', // right-to-left mark
        '‪', '‫', '‬', '‭', '‮', // embedding / override
        '⁦', '⁧', '⁨', '⁩', // isolates
    )

    /**
     * Returns [raw] as display-ready lines joined by '\n': no leading or trailing whitespace, one
     * space between words, no blank lines, no bidi controls. Idempotent.
     */
    fun tidy(raw: String): String = lines(raw).joinToString("\n")

    /** [tidy]'s line list; an empty or whitespace-only input yields an empty list. */
    fun lines(raw: String): List<String> {
        if (raw.isEmpty()) return emptyList()
        return raw.replace("\r\n", "\n").replace('\r', '\n')
            .split('\n')
            .map(::cleanLine)
            .filter { it.isNotEmpty() }
    }

    private fun cleanLine(line: String): String {
        val withoutControls = StringBuilder(line.length)
        for (character in line) {
            if (character in FORMAT_CONTROLS) continue
            withoutControls.append(if (character == '\u00A0' || character == '\t') ' ' else character)
        }
        val collapsed = StringBuilder(withoutControls.length)
        var previousWasSpace = false
        for (character in withoutControls) {
            val isSpace = character == ' '
            if (isSpace && previousWasSpace) continue
            collapsed.append(character)
            previousWasSpace = isSpace
        }
        return collapsed.toString().trim()
    }
}
