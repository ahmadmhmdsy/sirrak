package app.sirrak

import app.sirrak.core.lab.LabDraft
import app.sirrak.core.lab.LabDraftKind
import app.sirrak.core.lab.LabDraftStatus
import app.sirrak.core.rag.EmbeddingProvider
import app.sirrak.core.rag.EmbeddingProviderFactory
import app.sirrak.core.rag.RagChunk
import app.sirrak.core.rag.RagDocument
import app.sirrak.core.rag.RagDocumentStatus
import app.sirrak.core.runtime.AttachmentImport
import app.sirrak.core.runtime.AttachmentSource
import app.sirrak.core.runtime.ChatTurn
import app.sirrak.core.runtime.InstalledModel
import app.sirrak.core.runtime.ModelFingerprint
import app.sirrak.core.runtime.ModelSettings
import app.sirrak.core.runtime.Role
import app.sirrak.downloads.QueueFileStore
import app.sirrak.lab.FileLabDraftStore
import app.sirrak.media.FileMediaStore
import app.sirrak.media.MediaAccess
import app.sirrak.media.MediaKind
import app.sirrak.media.MediaPolicy
import app.sirrak.media.MediaRecord
import app.sirrak.media.MediaRetention
import app.sirrak.media.MediaSnapshot
import app.sirrak.media.MediaStorageException
import app.sirrak.storage.AtomicFiles
import app.sirrak.storage.FaultyFileOps
import app.sirrak.storage.FaultyFileOps.Step
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * 2.7.1 AC-2: every store that writes through [AtomicFiles] takes the seam as a constructor parameter
 * (the production default is unchanged), and at every step of the atomic write — temp create, half
 * written temp, fsync, rename — the store is left with either the old or the new content, readable
 * by a fresh instance, with no torn file. A later clean write must work too.
 *
 * [ConversationRecoveryTest] already loops [Step] over the chat library's save/rename path; the
 * library row here is the same proof seen through the store seam, so the whole family is pinned in
 * one place. Each case runs in its own directory, and every row covers all four steps.
 */
class StoreFaultStepTest {

    @get:Rule
    val temp = TemporaryFolder()

    private class StoreCase(
        val name: String,
        val run: (Step, FaultyFileOps, File) -> Unit,
    )

    private val cases = listOf(
        StoreCase("FileConversationStore") { step, ops, dir -> conversationStore(step, ops, dir) },
        StoreCase("FileModelSettingsStore") { step, ops, dir -> modelSettingsStore(step, ops, dir) },
        StoreCase("FileAttachmentStore") { step, ops, dir -> attachmentStore(step, ops, dir) },
        StoreCase("FingerprintModelIdentity") { step, ops, dir -> fingerprintIdentity(step, ops, dir) },
        StoreCase("FileLabDraftStore") { step, ops, dir -> labDraftStore(step, ops, dir) },
        StoreCase("FileRagStore.index") { step, ops, dir -> ragStoreIndex(step, ops, dir) },
        StoreCase("FileRagStore.original") { step, ops, dir -> ragStoreOriginal(step, ops, dir) },
        StoreCase("RagSingleCopyMigration") { step, ops, dir -> singleCopyMigration(step, ops, dir) },
        StoreCase("FileMediaStore.index") { step, ops, dir -> mediaStoreIndex(step, ops, dir) },
        StoreCase("QueueFileStore") { step, ops, dir -> queueStore(step, ops, dir) },
        StoreCase("FileEmbeddingModelStore") { step, ops, dir -> embeddingModelStore(step, ops, dir) },
        StoreCase("FileConversationLibrary") { step, ops, dir -> conversationLibrary(step, ops, dir) },
    )

    @Test
    fun `every store keeps the old or new content at every atomic write step`() {
        val failures = ArrayList<String>()
        for (case in cases) {
            for (step in Step.entries) {
                val dir = File(temp.root, "${case.name}-$step").apply { mkdirs() }
                try {
                    case.run(step, FaultyFileOps(), dir)
                } catch (error: Throwable) {
                    failures += "${case.name} at $step: ${error.message ?: error::class.java.name}"
                }
            }
        }
        if (failures.isNotEmpty()) {
            fail("AC-2 fault-step failures:\n" + failures.joinToString("\n"))
        }
    }

    // ---- per-store cases -------------------------------------------------------------------------

    private fun conversationStore(step: Step, ops: FaultyFileOps, dir: File) {
        fun store() = FileConversationStore(dir, AtomicFiles(ops))
        val v1 = listOf(ChatTurn(Role.USER, "v1"), ChatTurn(Role.ASSISTANT, "answer one"))
        val v2 = listOf(ChatTurn(Role.USER, "v2"), ChatTurn(Role.ASSISTANT, "answer two"))
        val v3 = listOf(ChatTurn(Role.USER, "v3"))
        store().save(v1)
        ops.fault = step
        val error = runCatching { store().save(v2) }.exceptionOrNull()
        ops.fault = null
        assertTrue("expected IOException at $step, got $error", error is IOException)
        val read = store().load()
        assertTrue("step $step: content is neither v1 nor v2: $read", read == v1 || read == v2)
        store().save(v3)
        assertEquals(v3, store().load())
    }

    private fun modelSettingsStore(step: Step, ops: FaultyFileOps, dir: File) {
        fun store() = FileModelSettingsStore(dir, AtomicFiles(ops))
        val one = settings("sha256:one", 0.4f)
        val two = settings("sha256:two", 0.7f)
        val three = settings("sha256:three", 0.2f)
        store().put(one)
        ops.fault = step
        val error = runCatching { store().put(two) }.exceptionOrNull()
        ops.fault = null
        assertNull("settings write failures are swallowed at $step; put must not throw", error)
        val read = store().settings.value
        assertTrue(
            "step $step: settings are neither v1 nor v2: $read",
            read == mapOf(one.modelKey to one) || read == mapOf(one.modelKey to one, two.modelKey to two),
        )
        store().put(three)
        assertEquals(read + (three.modelKey to three), store().settings.value)
    }

    private fun attachmentStore(step: Step, ops: FaultyFileOps, dir: File) {
        var ids = 0
        fun store() = FileAttachmentStore(
            root = dir,
            clock = { 1_000L },
            nextId = { "a" + ids++ },
            files = AtomicFiles(ops),
        )
        val first = store().import("chat", source("one.txt", "one"))
        val stored1 = (first as AttachmentImport.Stored).attachment
        ops.fault = step
        val error = runCatching { store().import("chat", source("two.txt", "two")) }.exceptionOrNull()
        ops.fault = null
        assertTrue("expected IOException at $step, got $error", error is IOException)
        val reopened = store()
        val listed = reopened.list("chat")
        assertTrue(
            "step $step: list holds ${listed.size} attachments; expected one or two",
            listed.size == 1 || listed.size == 2,
        )
        assertEquals("the first attachment must survive", stored1.id, listed[0].id)
        listed.forEach { attachment ->
            val bytes = reopened.open("chat", attachment)?.use { it.readBytes() }
            assertNotNull("step $step: attachment ${attachment.id} is unreadable", bytes)
            assertTrue(
                "step $step: attachment ${attachment.id} holds unexpected bytes",
                bytes!!.contentEquals("one".toByteArray()) || bytes.contentEquals("two".toByteArray()),
            )
        }
        if (listed.size == 2) {
            val second = reopened.open("chat", listed[1])!!.use { it.readBytes() }
            assertTrue("step $step: second attachment is torn", second.contentEquals("two".toByteArray()))
        }
        val stored3 = (reopened.import("chat", source("three.txt", "three")) as AttachmentImport.Stored).attachment
        val after = store().list("chat")
        assertTrue("a later clean import must be added", after.any { it.id == stored3.id })
    }

    private fun fingerprintIdentity(step: Step, ops: FaultyFileOps, dir: File) {
        val files = AtomicFiles(ops)
        val modelA = File(dir, "a.gguf").apply { writeBytes(ByteArray(2048) { 1 }) }
        val modelB = File(dir, "b.gguf").apply { writeBytes(ByteArray(2048) { 2 }) }
        val cache = File(dir, "model-fingerprints.json")
        val a = InstalledModel("a", "Model A", modelA.absolutePath, modelA.length(), "Q4_K_M")
        val b = InstalledModel("b", "Model B", modelB.absolutePath, modelB.length(), "Q4_K_M")
        val keyA = FingerprintModelIdentity(cache, files).keyFor(a)
        ops.fault = step
        val error = runCatching { FingerprintModelIdentity(cache, files).keyFor(b) }.exceptionOrNull()
        ops.fault = null
        assertNull("cache write failures are swallowed at $step; keyFor must not throw", error)
        val raw = cache.readText()
        val entries = Json.parseToJsonElement(raw).jsonObject["entries"]!!.jsonArray
        assertTrue("step $step: cache holds ${entries.size} entries", entries.size == 1 || entries.size == 2)
        val hashes = AtomicInteger()
        val fresh = FingerprintModelIdentity(cache, files) { target ->
            hashes.incrementAndGet()
            ModelFingerprint.of(target)
        }
        assertEquals("the old key must still be cached", keyA, fresh.keyFor(a))
        assertEquals("A must be read from the cache", 0, hashes.get())
        assertEquals(ModelFingerprint.of(modelB), fresh.keyFor(b))
        assertEquals(
            "B must be cached iff the new content was committed at $step",
            if (entries.size == 2) 0 else 1,
            hashes.get(),
        )
    }

    private fun labDraftStore(step: Step, ops: FaultyFileOps, dir: File) {
        fun store() = FileLabDraftStore(dir, AtomicFiles(ops))
        val v1 = listOf(draft("d1", "v1"))
        val v2 = listOf(draft("d2", "v2"))
        val v3 = listOf(draft("d3", "v3"))
        store().save(v1)
        ops.fault = step
        val error = runCatching { store().save(v2) }.exceptionOrNull()
        ops.fault = null
        assertNull("draft write failures are swallowed at $step; save must not throw", error)
        val read = store().load()
        assertTrue("step $step: drafts are neither v1 nor v2: $read", read == v1 || read == v2)
        store().save(v3)
        assertEquals(v3, store().load())
    }

    private fun ragStoreIndex(step: Step, ops: FaultyFileOps, dir: File) {
        fun store() = FileRagStore(dir, AtomicFiles(ops))
        val doc1 = ragDocument("d1", "first.pdf", RagDocumentStatus.READY, 2_000L)
        val doc2 = ragDocument("d1", "second.pdf", RagDocumentStatus.EXTRACTED, null)
        val chunks1 = listOf(RagChunk("c1", "d1", 0, "first chunk", 1))
        val chunks2 = listOf(RagChunk("c2", "d1", 0, "second chunk", 1))
        val vectors1 = mapOf("c1" to floatArrayOf(1f, 0f))
        val vectors2 = mapOf("c2" to floatArrayOf(0f, 1f))
        store().writeIndex(doc1, chunks1, vectors1, 2)
        ops.fault = step
        val error = runCatching { store().writeIndex(doc2, chunks2, vectors2, 2) }.exceptionOrNull()
        ops.fault = null
        assertTrue("expected RagStorageException at $step, got $error", error is RagStorageException)
        val fresh = store()
        val meta = fresh.metadata("d1")
        val chunks = fresh.chunks("d1")
        val vectors = fresh.vectors("d1")
        when (meta) {
            doc1 -> {
                assertEquals("step $step: old chunks must match the old metadata", chunks1, chunks)
                assertNotNull("step $step: old vectors must be readable", vectors)
                assertEquals(2, vectors!!.dimensions)
                assertArrayEquals(floatArrayOf(1f, 0f), vectors.byChunkId["c1"], 0f)
            }
            doc2 -> {
                assertEquals("step $step: new chunks must match the new metadata", chunks2, chunks)
                assertNotNull("step $step: new vectors must be readable", vectors)
                assertEquals(2, vectors!!.dimensions)
                assertArrayEquals(floatArrayOf(0f, 1f), vectors.byChunkId["c2"], 0f)
            }
            else -> fail("step $step: metadata is neither old nor new: $meta")
        }
        val doc3 = doc1.copy(displayName = "third.pdf")
        fresh.writeIndex(doc3, chunks1, vectors1, 2)
        assertEquals(doc3, store().metadata("d1"))
        assertEquals(chunks1, store().chunks("d1"))
    }

    private fun ragStoreOriginal(step: Step, ops: FaultyFileOps, dir: File) {
        fun store() = FileRagStore(dir, AtomicFiles(ops))
        val bytes1 = "original one".toByteArray()
        val bytes2 = "original two, longer".toByteArray()
        val bytes3 = "third".toByteArray()
        store().writeOriginal("d1", "txt", { ByteArrayInputStream(bytes1) }, 1_000_000L)
        ops.fault = step
        runCatching { store().writeOriginal("d1", "txt", { ByteArrayInputStream(bytes2) }, 1_000_000L) }
        ops.fault = null
        val fresh = store()
        val read = fresh.originalStream("d1")?.use { it.readBytes() }
        assertNotNull("step $step: the original must stay readable", read)
        assertTrue(
            "step $step: original bytes are neither old nor new (${read!!.size} bytes)",
            read.contentEquals(bytes1) || read.contentEquals(bytes2),
        )
        assertEquals("step $step: original size must match its bytes", read.size.toLong(), fresh.originalSize("d1"))
        fresh.writeOriginal("d1", "txt", { ByteArrayInputStream(bytes3) }, 1_000_000L)
        assertTrue(store().originalStream("d1")!!.use { it.readBytes() }.contentEquals(bytes3))
    }

    private fun singleCopyMigration(step: Step, ops: FaultyFileOps, dir: File) {
        val media = FileMediaStore(dir)
        val rag = FileRagStore(dir)
        val bytes = "duplicate document bytes".repeat(10).toByteArray()
        val stored = media.writeMedia("m-1", "report.pdf") { ByteArrayInputStream(bytes) }
        val record = MediaRecord(
            id = "m-1",
            kind = MediaKind.DOCUMENT,
            displayName = "report.pdf",
            sizeBytes = stored.sizeBytes,
            retention = MediaRetention.KEEP,
            access = MediaAccess.GRANTED,
            createdAt = 1L,
            fileName = stored.fileName,
            mimeType = "application/pdf",
            indexedDocumentId = "d-1",
        )
        media.write(MediaSnapshot(policy = MediaPolicy.Default, records = listOf(record)))
        rag.writeOriginal("d-1", "pdf", { ByteArrayInputStream(bytes) }, 1_000_000L)
        rag.writeIndex(
            ragDocument("d-1", "report.pdf", RagDocumentStatus.EXTRACTED, null),
            listOf(RagChunk("c-1", "d-1", 0, "chunk", 1)),
            vectors = null,
            dimensions = 0,
        )
        val journal = File(File(dir, "rag"), "single-copy-migration.json")
        val first = RagSingleCopyMigration(dir, rag, media, clock = { 42L }).migrate()
        assertTrue("clean migration: ${first.problems}", first.ok)
        val v1 = journal.readText()
        assertEquals("COMPLETED", Json.parseToJsonElement(v1).jsonObject["state"]!!.jsonPrimitive.content)

        ops.fault = step
        val error = runCatching {
            RagSingleCopyMigration(dir, rag, media, clock = { 43L }, files = AtomicFiles(ops)).rollback()
        }.exceptionOrNull()
        ops.fault = null
        assertTrue("expected IOException at $step, got $error", error is IOException)
        assertEquals("step $step: the old journal must be intact", v1, journal.readText())

        val retried = RagSingleCopyMigration(dir, rag, media, clock = { 44L }).rollback()
        assertTrue("clean rollback retry: ${retried.problems}", retried.ok)
        assertEquals("ROLLED_BACK", retried.state)
        val state = Json.parseToJsonElement(journal.readText()).jsonObject["state"]!!.jsonPrimitive.content
        assertEquals("ROLLED_BACK", state)
        val restored = rag.metadata("d-1")
        assertNotNull("the document metadata must still be readable", restored)
        assertNull("the link is cleared", restored!!.origin)
        assertNotNull("the restored original is back", rag.originalFile("d-1"))
        assertTrue(rag.originalStream("d-1")!!.use { it.readBytes() }.contentEquals(bytes))
    }

    private fun mediaStoreIndex(step: Step, ops: FaultyFileOps, dir: File) {
        fun store() = FileMediaStore(dir, AtomicFiles(ops))
        val bytes = "media bytes".toByteArray()
        val first = store()
        val stored = first.writeMedia("m-1", "report.pdf") { ByteArrayInputStream(bytes) }
        val record1 = MediaRecord(
            id = "m-1",
            kind = MediaKind.DOCUMENT,
            displayName = "report.pdf",
            sizeBytes = stored.sizeBytes,
            retention = MediaRetention.KEEP,
            access = MediaAccess.GRANTED,
            createdAt = 10L,
            fileName = stored.fileName,
            mimeType = "application/pdf",
        )
        val snapshot1 = MediaSnapshot(policy = MediaPolicy.Default, records = listOf(record1))
        first.write(snapshot1)
        val record2 = record1.copy(displayName = "second.pdf", retention = MediaRetention.ONCE)
        val snapshot2 = MediaSnapshot(
            policy = MediaPolicy(defaultRetention = MediaRetention.ONCE),
            records = listOf(record2),
        )
        ops.fault = step
        val error = runCatching { store().write(snapshot2) }.exceptionOrNull()
        ops.fault = null
        assertTrue("expected MediaStorageException at $step, got $error", error is MediaStorageException)
        val read = store().snapshot()
        assertTrue("step $step: snapshot is neither v1 nor v2: $read", read == snapshot1 || read == snapshot2)
        val record3 = record1.copy(displayName = "third.pdf")
        val snapshot3 = MediaSnapshot(policy = MediaPolicy.Default, records = listOf(record3))
        store().write(snapshot3)
        assertEquals(snapshot3, store().snapshot())
    }

    private fun queueStore(step: Step, ops: FaultyFileOps, dir: File) {
        val file = File(dir, "queue.json")
        // QueueFileStore writes through AtomicFiles(sync = false): the sync step is not part of this store.
        fun store() = QueueFileStore(file, AtomicFiles(ops, sync = false))
        store().write("[\"v1\"]")
        ops.fault = step
        val error = runCatching { store().write("[\"v2\"]") }.exceptionOrNull()
        ops.fault = null
        if (step == Step.SYNC) {
            assertNull("sync=false skips the SYNC step, so the write succeeds", error)
        } else {
            assertTrue("expected IOException at $step, got $error", error is IOException)
        }
        val read = store().read()
        assertTrue("step $step: queue is neither v1 nor v2: $read", read == "[\"v1\"]" || read == "[\"v2\"]")
        store().write("[\"v3\"]")
        assertEquals("[\"v3\"]", store().read())
    }

    private fun embeddingModelStore(step: Step, ops: FaultyFileOps, dir: File) {
        val modelFile = File(File(File(dir, "rag"), "embedding"), "embedding.litertlm")
        fun store() = FileEmbeddingModelStore(
            rootDir = dir,
            factory = FakeEmbeddingFactory(),
            files = AtomicFiles(ops),
        )
        val bytes1 = ByteArray(1024) { 1 }
        val bytes2 = ByteArray(2048) { 2 }
        val bytes3 = ByteArray(512) { 3 }
        runBlocking {
            val imported = store().import("one.litertlm", bytes1.size.toLong()) { ByteArrayInputStream(bytes1) }
            assertTrue("clean import must succeed: $imported", imported is EmbeddingModelImport.Imported)
            assertTrue(modelFile.readBytes().contentEquals(bytes1))

            ops.fault = step
            val outcome = store().import("two.litertlm", bytes2.size.toLong()) { ByteArrayInputStream(bytes2) }
            ops.fault = null
            val after = modelFile.readBytes()
            assertTrue(
                "step $step: model file is neither old nor new (${after.size} bytes)",
                after.contentEquals(bytes1) || after.contentEquals(bytes2),
            )
            if (step == Step.CREATE || step == Step.HALF_WRITTEN) {
                assertTrue(
                    "step $step: temp-file failures are recovered by copying again: $outcome",
                    outcome is EmbeddingModelImport.Imported,
                )
            } else {
                assertEquals(
                    "step $step: a failed final commit is reported as a storage failure",
                    EmbeddingModelImport.Rejected(FileEmbeddingModelStore.REASON_STORAGE),
                    outcome,
                )
            }
            val third = store().import("three.litertlm", bytes3.size.toLong()) { ByteArrayInputStream(bytes3) }
            assertTrue("a later clean import must succeed: $third", third is EmbeddingModelImport.Imported)
            assertTrue("the later clean import is on disk", modelFile.readBytes().contentEquals(bytes3))
        }
    }

    private fun conversationLibrary(step: Step, ops: FaultyFileOps, dir: File) {
        var ids = 0
        // The library runs with sweepLeftovers=false in production; faults are still scoped to this write.
        fun library() = FileConversationLibrary(
            dir = dir,
            clock = { 1_000L },
            nextId = { "c-${ids++}" },
            files = AtomicFiles(ops, sweepLeftovers = false),
        )
        val lib = library()
        val created = lib.create()
        val v1 = created.copy(turns = listOf(ChatTurn(Role.USER, "v1")))
        assertTrue(lib.save(v1))
        val v2 = created.copy(turns = listOf(ChatTurn(Role.USER, "v2")))
        ops.fault = step
        val error = runCatching { lib.save(v2) }.exceptionOrNull()
        ops.fault = null
        assertTrue("expected IOException at $step, got $error", error is IOException)
        val fresh = library()
        assertTrue("the chat stays listed after a failed save", fresh.list().any { it.id == created.id })
        val read = fresh.find(created.id)
        assertNotNull("the saved chat must stay loadable", read)
        assertTrue(
            "step $step: turns are neither v1 nor v2: ${read!!.turns}",
            read.turns == v1.turns || read.turns == v2.turns,
        )
        assertTrue("a later clean save must work", fresh.save(v2))
        assertEquals(v2.turns, library().find(created.id)!!.turns)
    }

    // ---- fixtures --------------------------------------------------------------------------------

    private fun settings(key: String, temperature: Float): ModelSettings = ModelSettings(
        modelKey = key,
        params = app.sirrak.core.runtime.GenerationParams(temperature = temperature),
        touchedParams = listOf("temperature"),
        systemPrompt = null,
        template = null,
        userModifiedAt = 1L,
    )

    private fun source(name: String, text: String): AttachmentSource {
        val bytes = text.toByteArray()
        return AttachmentSource(name, "text/plain", bytes.size.toLong()) { ByteArrayInputStream(bytes) }
    }

    private fun draft(id: String, text: String): LabDraft = LabDraft(
        id = id,
        kind = LabDraftKind.OCR,
        status = LabDraftStatus.DONE,
        createdAtEpochMs = 1_000L,
        updatedAtEpochMs = 1_000L,
        text = text,
    )

    private fun ragDocument(
        id: String,
        name: String,
        status: RagDocumentStatus,
        indexedAt: Long?,
    ): RagDocument = RagDocument(
        id = id,
        displayName = name,
        formatId = "pdf",
        sizeBytes = 2_000L,
        importedAt = 1_000L,
        pageCount = 1,
        chunkCount = 1,
        status = status,
        indexedAt = indexedAt,
        embeddingModelId = "fake-embedding",
    )

    private class FakeEmbeddingFactory : EmbeddingProviderFactory {
        override fun open(modelPath: String): EmbeddingProvider = object : EmbeddingProvider {
            override val modelId: String = "fake-embedding"
            override val dimensions: Int = 8
            override fun embed(texts: List<String>): List<FloatArray> = texts.map { FloatArray(dimensions) }
            override fun close() = Unit
        }
    }
}
