package app.sirrak.core.lab

import org.junit.Assert.assertEquals
import org.junit.Test

/** The cleanup contract for extracted text: transport noise out, the page's own letters untouched. */
class LabTextTest {

    @Test
    fun lineEndingsAreNormalised() {
        assertEquals("سطر أول\nسطر ثانٍ", LabText.tidy("سطر أول\r\nسطر ثانٍ"))
        assertEquals("سطر أول\nسطر ثانٍ", LabText.tidy("سطر أول\rسطر ثانٍ"))
    }

    @Test
    fun whitespaceNoiseIsCollapsedWithoutTouchingWords() {
        assertEquals("نص عربي", LabText.tidy("   نص\t\tعربي   "))
        assertEquals("نص عربي", LabText.tidy("نص\u00A0عربي"))
        assertEquals("نص عربي 12", LabText.tidy("نص  عربي   12"))
    }

    @Test
    fun emptyAndBlankInputProduceNoLines() {
        assertEquals("", LabText.tidy(""))
        assertEquals("", LabText.tidy("   \n\t\n  "))
        assertEquals(emptyList<String>(), LabText.lines("\n\n"))
    }

    @Test
    fun blankLinesBetweenTextAreDropped() {
        assertEquals("أولاً\nثانياً", LabText.tidy("أولاً\n\n\nثانياً\n"))
    }

    @Test
    fun bidiAndZeroWidthControlsAreRemovedButTextStaysInOrder() {
        val raw = "\u200Fالسلام عليكم\u200F 12.5%\u200E PDF\u200B"
        assertEquals("السلام عليكم 12.5% PDF", LabText.tidy(raw))
    }

    @Test
    fun arabicDiacriticsAndTatweelArePreserved() {
        val vocalised = "مُحَمَّدٌ"
        val withTatweel = "مـــحـــمـــد"
        assertEquals(vocalised, LabText.tidy(vocalised))
        assertEquals(withTatweel, LabText.tidy(withTatweel))
    }

    @Test
    fun digitsDatesPercentagesAndLatinRunsStayInPlace() {
        assertEquals("التاريخ 2026/12/10 بنسبة 85.5% في PDF", LabText.tidy("التاريخ 2026/12/10 بنسبة 85.5% في PDF"))
        assertEquals("Q3 2026 خطة", LabText.tidy("Q3  2026 خطة"))
    }

    @Test
    fun cleanupIsIdempotent() {
        val once = LabText.tidy("\u200F  نص\t\r\n\r\nعربي  \u200B")
        assertEquals(once, LabText.tidy(once))
    }
}
