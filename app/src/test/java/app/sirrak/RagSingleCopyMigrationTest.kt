package app.sirrak

import app.sirrak.core.rag.RagChunk
import app.sirrak.core.rag.RagDocument
import app.sirrak.core.rag.RagDocumentStatus
import app.sirrak.core.rag.RagOrigin
import app.sirrak.media.FileMediaStore
import app.sirrak.media.MediaAccess
import app.sirrak.media.MediaKind
import app.sirrak.media.MediaPolicy
import app.sirrak.media.MediaRecord
import app.sirrak.media.MediaRetention
import app.sirrak.media.MediaSnapshot
import app.sirrak.media.MediaTranscriptStatus
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * docs/58 Part 3 RAG debt, first half: one stored copy.
 *
 * The tests build the real 1.5–1.8 layout on a populated store — a media record plus a RAG document
 * that owns a second identical file — then prove the migration links the document, reclaims exactly
 * that second copy, survives a rerun, refuses a mismatched pair, and can be rolled back byte-for-byte.
 */
class RagSingleCopyMigrationTest {

    private val root: File = Files.createTempDirectory("sirrak-single-copy").toFile()
    private val media = FileMediaStore(root)
    private val rag = FileRagStore(root)

    @After
    fun cleanup() {
        root.deleteRecursively()
    }

    private fun document(id: String, size: Long) = RagDocument(
        id = id,
        displayName = "تقرير.pdf",
        formatId = "pdf",
        sizeBytes = size,
        importedAt = 1L,
        pageCount = 1,
        chunkCount = 1,
        status = RagDocumentStatus.EXTRACTED,
    )

    /** Seeds the double-stored state: media file plus a RAG original with the same bytes. */
    private fun seedDuplicate(id: String = "d-1", bytes: ByteArray = "نص المستند ".repeat(40).toByteArray()): MediaRecord {
        val stored = media.writeMedia(id = "m-1", displayName = "تقرير.pdf") {
            ByteArrayInputStream(bytes)
        }
        val record = MediaRecord(
            id = "m-1",
            kind = MediaKind.DOCUMENT,
            displayName = "تقرير.pdf",
            sizeBytes = stored.sizeBytes,
            retention = MediaRetention.KEEP,
            access = MediaAccess.GRANTED,
            createdAt = 1L,
            fileName = stored.fileName,
            mimeType = "application/pdf",
            indexedDocumentId = id,
        )
        media.write(MediaSnapshot(policy = MediaPolicy.Default, records = listOf(record)))
        rag.writeOriginal(id, "pdf", { ByteArrayInputStream(bytes) }, 1_000_000L)
        rag.writeIndex(
            document(id, bytes.size.toLong()),
            listOf(RagChunk("c-1", id, 0, "نص المستند", 1)),
            vectors = null,
            dimensions = 0,
        )
        return record
    }

    /**
     * The user-visible bytes: everything except the migration's own journal, which is bookkeeping a
     * user never sees. Storage-delta assertions must ignore it or they would count the receipt.
     */
    private fun dirBytes(): Long =
        root.walkTopDown()
            .filter { it.isFile && it.name != "single-copy-migration.json" }
            .sumOf { it.length() }

    private fun migration() = RagSingleCopyMigration(root, rag, media, clock = { 42L })

    @Test
    fun migrateLinksTheDocumentAndReclaimsExactlyTheDuplicate() {
        val record = seedDuplicate()
        val before = dirBytes()
        val duplicateBytes = rag.originalSize("d-1")
        assertTrue(duplicateBytes > 0L)

        val report = migration().migrate()

        assertTrue(report.problems.toString(), report.ok)
        assertEquals(1, report.linked.size)
        assertEquals(duplicateBytes, report.bytesReclaimed)
        assertEquals("d-1", report.linked.single().documentId)
        assertEquals(record.id, report.linked.single().recordId)
        assertEquals(record.fileName, report.linked.single().fileName)

        val linked = rag.metadata("d-1")!!
        assertEquals(RagOrigin.media(record.id, record.fileName), linked.origin)
        assertTrue(linked.isLinked)
        assertNull("the second copy is gone", rag.originalFile("d-1"))
        assertNotNull("the shelf copy still exists", media.fileOf(record))
        // The duplicate is gone; the document metadata grew by its origin link, so the visible
        // shrink is the file minus a few dozen bytes of JSON. The exact reclaim is asserted above.
        val shrink = before - dirBytes()
        assertTrue("shrink=$shrink duplicate=$duplicateBytes", shrink in (duplicateBytes - 64)..duplicateBytes)
        assertTrue(File(root, "rag/single-copy-migration.json").isFile)
    }

    @Test
    fun secondRunIsANoOp() {
        seedDuplicate()
        val first = migration().migrate()
        assertTrue(first.ok)
        val after = dirBytes()

        val second = migration().migrate()

        assertTrue(second.ok)
        assertEquals(0, second.linked.size)
        assertEquals(0L, second.bytesReclaimed)
        assertEquals(after, dirBytes())
    }

    @Test
    fun rollbackRestoresTheOriginalByteForByte() {
        val record = seedDuplicate()
        val before = dirBytes()

        val migrated = migration().migrate()
        assertTrue(migrated.ok)
        assertNull(rag.originalFile("d-1"))

        val rolledBack = migration().rollback()

        assertTrue(rolledBack.problems.toString(), rolledBack.ok)
        assertEquals(RagSingleCopyMigration.STATE_ROLLED_BACK, rolledBack.state)
        val document = rag.metadata("d-1")!!
        assertNull("the link is cleared", document.origin)
        val restored = rag.originalFile("d-1")
        assertNotNull("the original is back", restored)
        assertTrue("bytes are identical", restored!!.readBytes().contentEquals(media.fileOf(record)!!.readBytes()))
        assertEquals(before, dirBytes())
    }

    @Test
    fun mismatchedCopiesAreKeptAndReported() {
        seedDuplicate()
        // The shelf copy changes behind the RAG document's back: linking would lose the real original.
        val record = media.snapshot().records.single()
        media.deleteFiles(record)
        media.writeMedia(id = record.id, displayName = record.displayName) {
            ByteArrayInputStream("بيانات أخرى".toByteArray())
        }
        val before = dirBytes()

        val report = migration().migrate()

        assertFalse(report.ok)
        assertEquals(1, report.problems.size)
        assertEquals(0, report.linked.size)
        assertNotNull("the RAG original is not deleted on doubt", rag.originalFile("d-1"))
        assertNull(rag.metadata("d-1")!!.origin)
        assertEquals(before, dirBytes())
    }

    @Test
    fun documentsWithoutAShelfOwnerAreUntouched() {
        rag.writeOriginal("d-2", "txt", { ByteArrayInputStream("نص".toByteArray()) }, 1_000_000L)
        rag.writeIndex(
            document("d-2", 6L).copy(displayName = "مستقل.txt", formatId = "txt"),
            listOf(RagChunk("c-2", "d-2", 0, "نص", 1)),
            vectors = null,
            dimensions = 0,
        )

        val report = migration().migrate()

        assertTrue(report.ok)
        assertEquals(0, report.linked.size)
        assertNotNull(rag.originalFile("d-2"))
        assertNull(rag.metadata("d-2")!!.origin)
    }
}
