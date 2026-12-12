package app.sirrak.engine.ocr.nano

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NanoVocabTest {

    @Test
    fun parsesTheModelVocabularyShape() {
        val vocab = NanoTestVocabulary.vocab()
        assertEquals(NanoTestVocabulary.size, vocab.size)
    }

    @Test
    fun rendersDiacriticsInNfcOrder() {
        val vocab = NanoTestVocabulary.vocab()
        val fathaThenShadda = "\u064E".let { fatha -> "\u0651".let { shadda -> "\u0628" + fatha + shadda } }
        assertEquals(fathaThenShadda, vocab.unitsToText(listOf(NanoUnit("\u0628", 9))))
    }

    @Test
    fun bareLetterHasNoMark() {
        val vocab = NanoTestVocabulary.vocab()
        assertEquals("\u0628", vocab.unitsToText(listOf(NanoUnit("\u0628", 0))))
    }

    @Test
    fun decodesLogicalArabicOrder() {
        val vocab = NanoTestVocabulary.vocab()
        val ids = intArrayOf(
            NanoTestVocabulary.idOf('ا', 0),
            NanoTestVocabulary.idOf('ب', 0),
            NanoTestVocabulary.idOf('ج', 0),
        )
        assertEquals("ابج", vocab.decode(ids))
    }

    @Test
    fun decodePutsADigitRunBackIntoLogicalOrder() {
        val vocab = NanoTestVocabulary.vocab()
        // Scan order of the logical text "اب01": the digits are read reversed by the scanner.
        val ids = intArrayOf(
            NanoTestVocabulary.idOf('ا', 0),
            NanoTestVocabulary.idOf('ب', 0),
            NanoTestVocabulary.idOfExtra('1'),
            NanoTestVocabulary.idOfExtra('0'),
        )
        assertEquals("اب01", vocab.decode(ids))
    }

    @Test
    fun dropsTheBlankAndOutOfRangeIds() {
        val vocab = NanoTestVocabulary.vocab()
        val ids = intArrayOf(0, NanoTestVocabulary.idOf('ا', 0), vocab.size + 5, NanoTestVocabulary.idOf('ب', 0))
        assertEquals("اب", vocab.decode(ids))
    }

    @Test
    fun rejectsAVocabularyWithoutTheBlankToken() {
        val bad = "{\"blank\":0,\"tokens\":[[\"ا\",0]]}"
        var threw = false
        try {
            NanoVocab.parse(bad)
        } catch (expected: IllegalArgumentException) {
            threw = true
        }
        assertTrue(threw)
    }
}
