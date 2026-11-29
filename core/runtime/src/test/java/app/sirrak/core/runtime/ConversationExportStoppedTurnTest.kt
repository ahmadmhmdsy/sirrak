package app.sirrak.core.runtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * docs/48 §7.3 row 11 / docs/50 §2 row 11: a stopped partial answer is real text the user chose to
 * keep. Exporting it must not turn it into a user turn or claim a clean finish, and a stop before
 * the first token must export only the question and never label it as an answer.
 */
class ConversationExportStoppedTurnTest {

    private val stoppedMarker = "توقّفت الإجابة هنا، فهي غير مكتملة."

    private val stoppedPartial = Conversation(
        id = "c-1",
        title = "خطة السفر",
        createdAt = 1_000L,
        updatedAt = 2_000L,
        turns = listOf(
            ChatTurn(Role.USER, "اشرح لي"),
            ChatTurn(Role.ASSISTANT, "هذا جزء من الإجابة", stopped = true),
        ),
    )

    @Test
    fun `json keeps the stopped partial as an assistant turn with its marker`() {
        val json = ConversationExport.json(stoppedPartial)

        assertTrue(json, json.contains("\"role\":\"ASSISTANT\""))
        assertTrue(json, json.contains("\"stopped\":true"))
        assertEquals(stoppedPartial, ConversationExport.fromJson(json))
    }

    @Test
    fun `markdown renders the stopped partial under the assistant label with its marker`() {
        val markdown = ConversationExport.markdown(stoppedPartial, "خطة السفر", "أنا", "سراق", stoppedMarker)

        val answerAt = markdown.indexOf("**سراق**")
        val partialAt = markdown.indexOf("هذا جزء من الإجابة")
        val markerAt = markdown.indexOf(stoppedMarker)
        assertTrue(answerAt >= 0)
        assertTrue(partialAt > answerAt)
        assertTrue(markerAt > partialAt)
        assertEquals(1, Regex("\\*\\*أنا\\*\\*").findAll(markdown).count())
    }

    @Test
    fun `markdown without a marker keeps the plain transcript for callers that have no copy yet`() {
        val markdown = ConversationExport.markdown(stoppedPartial, "خطة السفر", "أنا", "سراق")

        assertTrue(markdown, markdown.contains("هذا جزء من الإجابة"))
        assertFalse(markdown, markdown.contains(stoppedMarker))
    }

    @Test
    fun `a stop before the first token exports only the question and no answer label`() {
        val interrupted = stoppedPartial.copy(turns = listOf(ChatTurn(Role.USER, "اشرح لي")))

        val json = ConversationExport.json(interrupted)
        val decoded = ConversationExport.fromJson(json)
        assertEquals(listOf(ChatTurn(Role.USER, "اشرح لي")), decoded?.turns)
        assertFalse(json, json.contains("ASSISTANT"))
        assertTrue(json, json.contains("\"role\":\"USER\""))

        val markdown = ConversationExport.markdown(interrupted, "خطة السفر", "أنا", "سراق")
        assertTrue(markdown, markdown.contains("**أنا**"))
        assertFalse(markdown, markdown.contains("**سراق**"))
    }
}
