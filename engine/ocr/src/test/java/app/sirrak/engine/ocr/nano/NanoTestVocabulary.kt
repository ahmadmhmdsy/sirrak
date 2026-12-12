package app.sirrak.engine.ocr.nano

/**
 * A small vocabulary in the exact shape the model package ships (vocab.json), so the JVM tests
 * exercise the real parser and decoder without redistributing the founder's model files.
 */
internal object NanoTestVocabulary {

    val letters = listOf('ا', 'ب', 'ج')
    val extras = listOf('0', '1', ' ')

    const val MARK_CLASSES = 15

    val size: Int get() = 1 + letters.size * MARK_CLASSES + extras.size

    fun idOf(letter: Char, mark: Int): Int {
        val index = letters.indexOf(letter)
        require(index >= 0) { "unknown test letter" }
        require(mark in 0 until MARK_CLASSES) { "unknown mark class" }
        return 1 + index * MARK_CLASSES + mark
    }

    fun idOfExtra(character: Char): Int {
        val index = extras.indexOf(character)
        require(index >= 0) { "unknown test extra" }
        return 1 + letters.size * MARK_CLASSES + index
    }

    fun json(): String {
        val text = StringBuilder()
        text.append("{\"blank\":0,\"tokens\":[\"<blank>\"")
        for (letter in letters) {
            for (mark in 0 until MARK_CLASSES) {
                text.append(",[\"").append(letter).append("\",").append(mark).append("]")
            }
        }
        for (extra in extras) {
            text.append(",[\"").append(extra).append("\",null]")
        }
        text.append("]}")
        return text.toString()
    }

    fun vocab(): NanoVocab = NanoVocab.parse(json())
}
