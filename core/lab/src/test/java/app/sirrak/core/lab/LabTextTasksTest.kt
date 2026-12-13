package app.sirrak.core.lab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the 2.5.0 text tasks' rules: the caps the page prints, the request that reaches the model and
 * the cleanup that turns one raw answer into the paragraph the reader edits.
 */
class LabTextTasksTest {

    @Test
    fun taskIdsMatchTheRegistrySoAPageAndItsDraftNeverDisagree() {
        assertEquals(LabTasks.TASHKEEL_ID, LabTextTask.TASHKEEL.taskId)
        assertEquals(LabTasks.TRANSLATE_EN_AR_ID, LabTextTask.TRANSLATE_EN_AR.taskId)
        assertEquals(2, LabTextTask.entries.size)
    }

    @Test
    fun anEmptyOrOversizedInputIsRefusedBeforeTheEngineIsAsked() {
        assertEquals(LabTextFailure.EMPTY_INPUT, LabTextRules.validate(""))
        assertEquals(LabTextFailure.EMPTY_INPUT, LabTextRules.validate("   \n\t "))
        assertNull(LabTextRules.validate("نص"))
        val atLimit = "ا".repeat(LabTextRules.MAX_INPUT_CHARS)
        assertNull(LabTextRules.validate(atLimit))
        val overLimit = "ا".repeat(LabTextRules.MAX_INPUT_CHARS + 1)
        assertEquals(LabTextFailure.INPUT_TOO_LONG, LabTextRules.validate(overLimit))
    }

    @Test
    fun theLimitIsSmallEnoughForOnePhoneSizedRunAndNoSmallerThanASentence() {
        // The card prints this cap; a value below a sentence would make the task useless, and the
        // generation ceiling must stay above the input cap or the answer only fits the prompt.
        assertTrue(LabTextRules.MAX_INPUT_CHARS in 200..600)
        assertTrue(LabTextRules.MAX_OUTPUT_TOKENS > LabTextRules.MAX_INPUT_CHARS)
        assertTrue(LabTextRules.TEMPERATURE in 0f..0.5f)
    }

    @Test
    fun theRequestCarriesTheTaskPromptAndTidiedInput() {
        val asked = LabTextRules.request(LabTextTask.TASHKEEL, "  النص\r\n\r\n  العربي  ")
        assertEquals("النص\nالعربي", asked.prompt)
        assertEquals(LabTextPrompts.system(LabTextTask.TASHKEEL), asked.system)
        assertTrue(asked.system.isNotBlank())
        assertTrue(
            "the two tasks must not share one instruction",
            LabTextPrompts.system(LabTextTask.TASHKEEL) != LabTextPrompts.system(LabTextTask.TRANSLATE_EN_AR),
        )
    }

    @Test
    fun cleanupRemovesTransportNoiseAndKeepsTheModelsLetters() {
        val fenced = "\u0060\u0060\u0060\nالنص المشكَّل: كَتَبَ الطَّالِبُ الدَّرْسَ.\n\u0060\u0060\u0060"
        assertEquals("كَتَبَ الطَّالِبُ الدَّرْسَ.", LabTextRules.clean(fenced))
        assertEquals("كَتَبَ", LabTextRules.clean("\"كَتَبَ\""))
        // A leading label is dropped; cleanup never translates or rewrites the model's words.
        assertEquals("book", LabTextRules.clean("Output: book"))
        // Tashkeel, tatweel and the exact letters are kept: cleanup is transport-only (docs/69 §3.3).
        assertEquals("مَـدْرَسَة", LabTextRules.clean("  مَـدْرَسَة  "))
    }

    @Test
    fun anEchoedInputBeforeTheExamplesArrowIsDropped() {
        // Device walk 2026-12-13: the model answered «input ← result», copying the example arrow.
        assertEquals(
            "كَتَابِ الطَّالِبِ الدَّرْسَ",
            LabTextRules.clean("كتب الطالب الدرس ← كَتَابِ الطَّالِبِ الدَّرْسَ"),
        )
        // The second walk answered «input ← "result"»: quote stripping must run after the arrow.
        assertEquals(
            "كِتَابٌ جَدِيدٌ",
            LabTextRules.clean("كتاب جديد ← \"كِتَابٌ جَدِيدٌ\""),
        )
        // The instruction's arrow is transport noise wherever the model copies it: a long echoed
        // prefix before it must not stop the strip (device walk 19:30: the prefix was half the line).
        val longEcho = "كتب الطالب الدرس في المدرسة ثم كتبه مرة أخرى في دفتره " + " ← كَتَبَ"
        assertEquals("كَتَبَ", LabTextRules.clean(longEcho))
        // An arrow with nothing after it is not a separator and stays.
        assertEquals("نص ←", LabTextRules.clean("نص ←"))
    }

    @Test
    fun cleanupIsIdempotentAndAnEmptyAnswerStaysEmpty() {
        val once = LabTextRules.clean("النص: \"  كَتَبَ  \"")
        assertEquals(once, LabTextRules.clean(once))
        assertEquals("", LabTextRules.clean("   "))
        assertEquals("", LabTextRules.clean("\u0060\u0060\u0060\n\u0060\u0060\u0060"))
    }
}
