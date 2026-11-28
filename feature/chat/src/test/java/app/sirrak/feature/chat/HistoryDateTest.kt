package app.sirrak.feature.chat

import java.text.DateFormat
import java.util.Date
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * C3-O1.3: a library row shows the date of the conversation's last change, rendered by the platform
 * locale-aware date formatter. [app.sirrak.core.runtime.ConversationSummary] has no createdAt field,
 * so the row physically cannot fall back to the creation time.
 */
class HistoryDateTest {

    private val november14 = 1_700_000_000_000L

    @Test
    fun `the row shows a date, not a time`() {
        val text = historyDate(november14, Locale.US)

        assertTrue("a date is expected: $text", text.contains("2023"))
        assertFalse("the row is a date row, so no clock time: $text", text.contains(":"))
    }

    @Test
    fun `the row date follows the locale`() {
        val us = historyDate(november14, Locale.US)
        val ar = historyDate(november14, Locale.forLanguageTag("ar"))

        assertNotEquals("the row must not hardcode an English date", us, ar)
    }

    @Test
    fun `the row date is the updated time it is given`() {
        // Same conversation day vs a day two months later: the rendered row must move with updatedAt.
        val now = historyDate(november14, Locale.US)
        val later = historyDate(november14 + 60L * 24 * 60 * 60 * 1_000, Locale.US)

        assertNotEquals(now, later)
        assertEquals(
            DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.US).format(Date(november14)),
            now,
        )
    }
}
