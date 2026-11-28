package app.sirrak.feature.chat

import app.sirrak.core.runtime.Attachment
import app.sirrak.core.runtime.AttachmentKind
import app.sirrak.core.runtime.ChatTurn
import app.sirrak.core.runtime.Citation
import app.sirrak.core.runtime.Conversation
import app.sirrak.core.runtime.ConversationExport
import app.sirrak.core.runtime.Role
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 3.1 inbound backup path: decoding is a pure function over bytes, so these walk exactly the steps
 * the device does after the SAF picker, without Android. Every malformed input is a typed refusal,
 * never an exception.
 */
class ConversationImportTest {

    private fun conversation(turns: List<ChatTurn>, title: String? = "نسخة") = Conversation(
        id = "file-id",
        title = title,
        createdAt = 1_500L,
        updatedAt = 2_500L,
        turns = turns,
    )

    private fun bytes(raw: String) = raw.toByteArray(Charsets.UTF_8)

    private fun loaded(bytes: ByteArray): Conversation =
        (ConversationImport.decode(bytes) as ConversationImport.Parsed.Loaded).conversation

    @Test
    fun `a backup round-trips through export and decode keeping text timestamps and order`() {
        val original = conversation(
            listOf(
                ChatTurn(Role.USER, "ما عاصمة اليابان؟"),
                ChatTurn(Role.ASSISTANT, "طوكيو."),
            ),
        )

        val restored = loaded(bytes(ConversationExport.json(original)))

        assertEquals(
            listOf(Role.USER to "ما عاصمة اليابان؟", Role.ASSISTANT to "طوكيو."),
            restored.turns.map { it.role to it.text },
        )
        assertEquals(1_500L, restored.createdAt)
        assertEquals(2_500L, restored.updatedAt)
        assertEquals("نسخة", restored.title)
    }

    @Test
    fun `answer state flags and citation numbers survive the backup`() {
        val citation = Citation("d1", "ch1", "ملف.pdf", 2, "مقتطف")
        val original = conversation(
            listOf(
                ChatTurn(Role.USER, "سؤال"),
                ChatTurn(
                    role = Role.ASSISTANT,
                    text = "جزئي",
                    citations = listOf(citation),
                    stopped = true,
                    truncated = true,
                    citationsRetrieved = true,
                    citationNumbers = listOf(1),
                ),
            ),
        )

        val answer = loaded(bytes(ConversationExport.json(original))).turns[1]

        assertTrue(answer.stopped)
        assertTrue(answer.truncated)
        assertTrue(answer.citationsRetrieved)
        assertEquals(listOf(1), answer.citationNumbers)
        assertEquals(listOf(citation), answer.citations)
    }

    @Test
    fun `attachment metadata survives the backup`() {
        val attachment = Attachment(
            id = "a1",
            kind = AttachmentKind.SHARED_TEXT,
            displayName = "نص.txt",
            mimeType = "text/plain",
            sizeBytes = 42L,
            extractedText = "محتوى",
        )
        val original = conversation(
            listOf(ChatTurn(Role.USER, "سؤال", attachments = listOf(attachment))),
        )

        assertEquals(listOf(attachment), loaded(bytes(ConversationExport.json(original))).turns[0].attachments)
    }

    @Test
    fun `unparseable bytes are refused as unreadable`() {
        val unreadable = ConversationImport.Parsed.Rejected(ConversationImportRejection.UNREADABLE)

        assertEquals(unreadable, ConversationImport.decode(bytes("{ not a backup")))
        assertEquals(unreadable, ConversationImport.decode(bytes("")))
        assertEquals(unreadable, ConversationImport.decode(bytes("[]")))
        assertEquals(unreadable, ConversationImport.decode(byteArrayOf(0xC3.toByte(), 0x28)))
    }

    @Test
    fun `an oversized document is refused before decoding`() {
        val oversized = ByteArray(ConversationImport.MAX_BYTES + 1)

        assertEquals(
            ConversationImport.Parsed.Rejected(ConversationImportRejection.TOO_LARGE),
            ConversationImport.decode(oversized),
        )
    }

    @Test
    fun `a backup with no usable turn is refused as empty`() {
        val empty = ConversationImport.Parsed.Rejected(ConversationImportRejection.EMPTY)

        assertEquals(
            empty,
            ConversationImport.decode(bytes(ConversationExport.json(conversation(emptyList())))),
        )
        assertEquals(
            empty,
            ConversationImport.decode(bytes(ConversationExport.json(conversation(listOf(ChatTurn(Role.USER, "   ")))))),
        )
    }

    @Test
    fun `a file that is valid JSON but not a backup is unreadable`() {
        assertEquals(
            ConversationImport.Parsed.Rejected(ConversationImportRejection.UNREADABLE),
            ConversationImport.decode(bytes("{\"id\":\"x\"}")),
        )
    }

    @Test
    fun `the picker offers json first and every document as a fallback`() {
        assertArrayEquals(arrayOf("application/json", "*/*"), ConversationImport.MIME_TYPES)
    }
}
