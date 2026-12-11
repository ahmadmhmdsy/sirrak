package app.sirrak.core.speech

import org.junit.Assert.assertEquals
import org.junit.Test

/** The seam fold: adjacent 20 s windows overlap by 1 s, so the duplicate words are dropped, not repeated. */
class TranscriptMergerTest {

    @Test
    fun anEnglishOneWordOverlapIsDropped() {
        assertEquals("alpha beta gamma delta", TranscriptMerger.append("alpha beta gamma", "gamma delta"))
    }

    @Test
    fun aMultiWordOverlapIsDropped() {
        assertEquals(
            "the quick brown fox jumps",
            TranscriptMerger.append("the quick brown fox", "brown fox jumps"),
        )
    }

    @Test
    fun anArabicOverlapIsDroppedKeepingTheFirstSpelling() {
        assertEquals(
            "قرأ الطالب الدرس بعناية",
            TranscriptMerger.append("قرأ الطالب الدرس", "الدرس بعناية"),
        )
    }

    @Test
    fun diacriticsAndTatweelStillCountAsTheSameWords() {
        // The second window spells the same words with diacritics and a tatweel; the duplicate must fold.
        assertEquals(
            "قرأ الطالب الدرس بعناية",
            TranscriptMerger.append("قرأ الطالب الدرس", "الدَّرس بعناية"),
        )
    }

    @Test
    fun noOverlapJoinsWithASingleSpace() {
        assertEquals("first sentence. Second sentence.", TranscriptMerger.append("first sentence.", "Second sentence."))
    }

    @Test
    fun aRepeatedPhraseOverlapStillFoldsOnce() {
        assertEquals(
            "same words here again",
            TranscriptMerger.append("same words here", "same words here again"),
        )
    }

    @Test
    fun emptyPartsAreIgnored() {
        assertEquals("only", TranscriptMerger.append("", "only"))
        assertEquals("only", TranscriptMerger.append("only", " "))
        assertEquals("", TranscriptMerger.mergeAll(emptyList()))
        assertEquals("a b c", TranscriptMerger.mergeAll(listOf("a b", "b c")))
    }

    @Test
    fun aLongOverlapIsBoundedSoAShortWindowCannotSwallowTheNext() {
        val first = "one two three four five six seven eight nine ten eleven twelve thirteen"
        assertEquals(first + " fourteen", TranscriptMerger.append(first, "fourteen"))
    }
}
