package app.sirrak.feature.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P1-06/P1-10: what the reader gets when an answer is copied, shared or its markers are matched to
 * source chips. The functions are pure and markdown-only, so no store or engine is involved.
 */
class AnswerTextTest {

    @Test
    fun `rendered text drops markdown syntax and keeps the words`() {
        val markdown = """
            ## الخلاصة

            هذا **نص مهم** وفيه [رابط](https://example.com) و`كود`.

            - نقطة أولى
            - نقطة ثانية

            1. واحدة
            2. اثنتان

            > اقتباس

            ---
        """.trimIndent()

        val plain = renderedAnswerText(markdown)

        assertFalse(plain.contains("##"))
        assertFalse(plain.contains("**"))
        assertFalse(plain.contains("https://example.com"))
        assertFalse(plain.contains("`"))
        assertTrue(plain.contains("الخلاصة"))
        assertTrue(plain.contains("هذا نص مهم وفيه رابط وكود."))
        assertTrue(plain.contains("نقطة أولى"))
        assertTrue(plain.contains("واحدة"))
        assertTrue(plain.contains("اقتباس"))
    }

    @Test
    fun `rendered text keeps fenced code content`() {
        val markdown = "```kotlin\nval x = 1\n```"

        val plain = renderedAnswerText(markdown)

        assertTrue(plain.contains("val x = 1"))
        assertFalse(plain.contains("```"))
    }

    @Test
    fun `underscore inside a word is not italics`() {
        assertEquals("snake_case_name", renderedAnswerText("snake_case_name"))
        assertEquals("كلمة مميزة", renderedAnswerText("كلمة _مميزة_"))
    }

    @Test
    fun `cited numbers follow first mention without duplicates`() {
        val answer = "أولاً [2] ثم [1] ثم [2] وأخيراً [3]."

        assertEquals(listOf(2, 1, 3), citedNumbersIn(answer, citationCount = 3))
    }

    @Test
    fun `cited numbers are empty when they cannot be matched exactly`() {
        // A restored turn: the saved answer cites two markers but three chips were saved, so
        // numbering by position would be a guess; the chips stay unnumbered instead.
        assertEquals(emptyList<Int>(), citedNumbersIn("[1] و[2]", citationCount = 3))
        assertEquals(emptyList<Int>(), citedNumbersIn("بلا مراجع", citationCount = 2))
        assertEquals(emptyList<Int>(), citedNumbersIn("[0]", citationCount = 0))
    }

    @Test
    fun `answer cites sources only when a marker is present`() {
        assertTrue(answerCitesSources("نص [1]"))
        assertTrue(answerCitesSources("نص [2]"))
        assertFalse(answerCitesSources("نص بلا مراجع"))
    }

    @Test
    fun `empty answer renders empty`() {
        assertEquals("", renderedAnswerText(""))
        assertEquals("", renderedAnswerText("   \n  "))
    }
}
