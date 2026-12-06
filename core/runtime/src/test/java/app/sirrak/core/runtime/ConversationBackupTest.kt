package app.sirrak.core.runtime

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The JSON exit door must be able to come back in: export, decode, same conversation. */
class ConversationBackupTest {

    private val conversation = Conversation(
        id = "c-1",
        title = "خطة السفر",
        createdAt = 1_000L,
        updatedAt = 2_000L,
        turns = listOf(
            ChatTurn(Role.USER, "كيف الطقس؟"),
            ChatTurn(Role.ASSISTANT, "مشمس.\nخذ قبعة."),
        ),
        systemPrompt = "أجب بالعربية",
    )

    @Test
    fun `json export round-trips through fromJson`() {
        val decoded = ConversationExport.fromJson(ConversationExport.json(conversation))

        assertEquals(conversation, decoded)
    }

    @Test
    fun `round-trip keeps an Arabic transcript byte-for-byte`() {
        val decoded = ConversationExport.fromJson(ConversationExport.json(conversation))!!

        assertEquals("مشمس.\nخذ قبعة.", decoded.turns.last().text)
        assertEquals("أجب بالعربية", decoded.systemPrompt)
    }

    @Test
    fun `fromJson rejects unreadable or incomplete input`() {
        assertNull(ConversationExport.fromJson("not json at all"))
        assertNull(ConversationExport.fromJson("{}"))
        assertNull(ConversationExport.fromJson("{\"id\":\"\"}"))
        assertNull(ConversationExport.fromJson(Json.parseToJsonElement("{\"id\":\"c\",\"turns\":42}").toString()))
    }

    @Test
    fun `round-trip keeps the answering model and the previous attempt`() {
        // docs/58 W3: both attempts travel in the backup, so a restored conversation shows the
        // retry exactly as the reader left it instead of dropping one answer.
        val retried = conversation.copy(
            turns = listOf(
                ChatTurn(Role.USER, "كيف الطقس؟"),
                ChatTurn(
                    role = Role.ASSISTANT,
                    text = "مشمس الآن.",
                    modelName = "LFM2.5 350M Instruct",
                    previousAttempt = PreviousAttempt(
                        text = "الجو صافٍ.",
                        modelName = "Qwen2.5 0.5B Instruct",
                    ),
                ),
            ),
        )

        val decoded = ConversationExport.fromJson(ConversationExport.json(retried))!!

        assertEquals("LFM2.5 350M Instruct", decoded.turns[1].modelName)
        assertEquals("الجو صافٍ.", decoded.turns[1].previousAttempt?.text)
        assertEquals("Qwen2.5 0.5B Instruct", decoded.turns[1].previousAttempt?.modelName)
    }

    @Test
    fun `a 1_5_0 backup with no attempt keys still imports`() {
        // The format is additive: an older export has neither key and must keep importing unchanged.
        val oldBackup = """{"schemaVersion":1,"id":"c-old","title":"قديمة","createdAt":1,"updatedAt":2,"systemPrompt":null,"turns":[{"role":"USER","text":"سؤال"},{"role":"ASSISTANT","text":"جواب"}]}"""

        val decoded = ConversationExport.fromJson(oldBackup)

        assertEquals("جواب", decoded?.turns?.last()?.text)
        assertNull(decoded?.turns?.last()?.modelName)
        assertNull(decoded?.turns?.last()?.previousAttempt)
    }
}