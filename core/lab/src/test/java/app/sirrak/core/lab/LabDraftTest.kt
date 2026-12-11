package app.sirrak.core.lab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LabDraftTest {

    private fun draft(
        id: String,
        status: LabDraftStatus = LabDraftStatus.DONE,
        kind: LabDraftKind = LabDraftKind.OCR,
        at: Long = 1_000L,
        text: String = "",
        failureId: String? = null,
    ) = LabDraft(
        id = id,
        kind = kind,
        status = status,
        createdAtEpochMs = at,
        updatedAtEpochMs = at,
        text = text,
        failureId = failureId,
    )

    @Test
    fun roundTripKeepsEveryFieldNewestFirst() {
        val older = draft("a", status = LabDraftStatus.FAILED, at = 1_000L, failureId = "engine_failed")
        val newer = draft(
            "b",
            kind = LabDraftKind.AUDIO,
            at = 2_000L,
            text = "سطر أول\nسطر ثانٍ",
        ).copy(source = "content://media/audio/42")
        val decoded = LabDraftCodec.decode(LabDraftCodec.encode(listOf(older, newer)))
        assertEquals(listOf("b", "a"), decoded.map { it.id })
        assertEquals(LabDraftKind.AUDIO, decoded[0].kind)
        assertEquals("سطر أول\nسطر ثانٍ", decoded[0].text)
        assertEquals("engine_failed", decoded[1].failureId)
        assertEquals("content://media/audio/42", decoded[0].source)
        assertNull(decoded[1].source)
    }

    @Test
    fun missingForeignAndCorruptFilesDecodeToAnEmptyList() {
        assertTrue(LabDraftCodec.decode(null).isEmpty())
        assertTrue(LabDraftCodec.decode("").isEmpty())
        assertTrue(LabDraftCodec.decode("not json").isEmpty())
        assertTrue(LabDraftCodec.decode("""{"schemaVersion":99,"drafts":[]}""").isEmpty())
        assertTrue(LabDraftCodec.decode("""{"schemaVersion":1}""").isEmpty())
    }

    @Test
    fun oneUnreadableDraftDoesNotDiscardTheRest() {
        val good = LabDraftCodec.encode(listOf(draft("keep")))
        val broken = good.replace("\"kind\":\"OCR\"", "\"kind\":\"VIDEO\"")
        // The broken entry is the only entry here; a second encoded file proves the survivor rule.
        assertTrue(LabDraftCodec.decode(broken).isEmpty())
        val mixed = good.dropLast(2) + ",{\"id\":\"bad\",\"kind\":\"VIDEO\",\"status\":\"DONE\",\"createdAtEpochMs\":5}]}"
        assertEquals(listOf("keep"), LabDraftCodec.decode(mixed).map { it.id })
    }

    @Test
    fun decodeDropsDuplicateIdsAndCapsTheList() {
        val many = (1..25).map { draft("d" + it, at = it.toLong()) }
        val decoded = LabDraftCodec.decode(LabDraftCodec.encode(many))
        assertEquals(LabDraftRules.MAX_DRAFTS, decoded.size)
        assertEquals("d25", decoded.first().id)
        val duplicated = LabDraftCodec.decode(
            """{"schemaVersion":1,"drafts":[{"id":"x","kind":"OCR","status":"DONE","createdAtEpochMs":1},""" +
                """{"id":"x","kind":"OCR","status":"DONE","createdAtEpochMs":2}]}""",
        )
        assertEquals(1, duplicated.size)
    }

    @Test
    fun aRunningRecordFromAnEarlierProcessIsInterrupted() {
        val drafts = listOf(
            draft("running", status = LabDraftStatus.RUNNING),
            draft("done", status = LabDraftStatus.DONE, text = "kept"),
        )
        val repaired = LabDraftRules.interruptStale(drafts, nowEpochMs = 5_000L)
        assertEquals(LabDraftStatus.INTERRUPTED, repaired[0].status)
        assertEquals(5_000L, repaired[0].updatedAtEpochMs)
        assertEquals(LabDraftStatus.DONE, repaired[1].status)
        assertEquals("kept", repaired[1].text)
        val cancelled = LabDraftRules.interruptStale(
            listOf(draft("cancelled", status = LabDraftStatus.CANCELLED)),
            nowEpochMs = 9_000L,
        )
        assertEquals(LabDraftStatus.CANCELLED, cancelled.single().status)
        assertEquals(1_000L, cancelled.single().updatedAtEpochMs)
    }

    @Test
    fun upsertReplacesByIdAndRemoveDropsTheRow() {
        val list = listOf(draft("a", text = "old"), draft("b"))
        val replaced = LabDraftRules.upsert(list, draft("a", text = "new"))
        assertEquals(listOf("a", "b"), replaced.map { it.id })
        assertEquals("new", replaced[0].text)
        assertEquals(listOf("b"), LabDraftRules.remove(replaced, "a").map { it.id })
    }
}
