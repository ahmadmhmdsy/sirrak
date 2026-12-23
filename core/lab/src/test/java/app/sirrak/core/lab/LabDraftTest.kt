package app.sirrak.core.lab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun upsertAtTheLimitRemovesTheOldestFinishedAndKeepsARunningDraft() {
        // UI-9: the 20 stored records are d1 (oldest, still running) .. d20. Starting d21 must drop
        // the oldest finished record (d2), not the running one.
        val stored = (1..20).map {
            draft(
                "d$it",
                status = if (it == 1) LabDraftStatus.RUNNING else LabDraftStatus.DONE,
                at = it.toLong(),
            )
        }
        val next = LabDraftRules.upsert(stored, draft("d21", at = 21L))
        assertEquals(LabDraftRules.MAX_DRAFTS, next.size)
        assertEquals("d21", next.first().id)
        assertTrue("the running draft must survive the cap", next.any { it.id == "d1" })
        assertFalse("the oldest finished record is the one removed", next.any { it.id == "d2" })
        assertTrue(next.any { it.id == "d20" })
        // A running draft arriving when the list is already full is kept as well.
        val withNewRunning = LabDraftRules.upsert(
            (1..20).map { draft("e$it", at = it.toLong()) },
            draft("e21", status = LabDraftStatus.RUNNING, at = 21L),
        )
        assertEquals(LabDraftRules.MAX_DRAFTS, withNewRunning.size)
        assertEquals("e21", withNewRunning.first().id)
        assertFalse(withNewRunning.any { it.id == "e1" })
    }

    @Test
    fun codecAndManualCapNeverDropARunningDraft() {
        val withRunningAtTheBottom = (1..21).map {
            draft(
                "d$it",
                status = if (it == 1) LabDraftStatus.RUNNING else LabDraftStatus.DONE,
                at = it.toLong(),
            )
        }
        val capped = LabDraftRules.cap(withRunningAtTheBottom)
        assertEquals(LabDraftRules.MAX_DRAFTS, capped.size)
        assertTrue(capped.any { it.id == "d1" })
        assertFalse(capped.any { it.id == "d2" })
        val decoded = LabDraftCodec.decode(LabDraftCodec.encode(withRunningAtTheBottom))
        assertEquals(LabDraftRules.MAX_DRAFTS, decoded.size)
        assertTrue(decoded.any { it.id == "d1" })
        assertFalse(decoded.any { it.id == "d2" })
        // More than 20 records all RUNNING is unreachable in the app; if it is handed in, no live
        // job is sacrificed to the cap.
        val allRunning = (1..21).map { draft("r$it", status = LabDraftStatus.RUNNING, at = it.toLong()) }
        assertEquals(21, LabDraftRules.cap(allRunning).size)
    }

    @Test
    fun theLimitNoticeAppearsOnlyWhenTheListHasReachedTwenty() {
        val nineteen = (1..19).map { draft("d$it", at = it.toLong()) }
        assertFalse(LabDraftRules.showsLimitNotice(nineteen))
        val twenty = nineteen + draft("d20", at = 20L)
        assertTrue(LabDraftRules.showsLimitNotice(twenty))
        assertTrue(LabDraftRules.showsLimitNotice(twenty + draft("d21", at = 21L)))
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
