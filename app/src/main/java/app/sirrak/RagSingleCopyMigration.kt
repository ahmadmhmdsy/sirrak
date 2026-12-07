package app.sirrak

import app.sirrak.core.rag.RagDocument
import app.sirrak.core.rag.RagOrigin
import app.sirrak.media.FileMediaStore
import app.sirrak.media.MediaKind
import app.sirrak.media.MediaRecord
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * The 1.8 single-copy migration for documents that were indexed before the RAG library learned to
 * link to the media shelf: those documents hold both the shelf file and a RAG copy of the same bytes.
 *
 * The migration is deliberately boring and reversible:
 *
 *  1. find the shelf record whose [MediaRecord.indexedDocumentId] is the document;
 *  2. hash both files and require equality — a mismatch is a problem report, never a deletion;
 *  3. record the link in the document metadata (the commit point) and in a journal under
 *     filesDir/rag/single-copy-migration.json (written before the metadata so a rollback can always
 *     rebuild the original);
 *  4. delete the now-redundant RAG copy, which is the storage win the release gate measures.
 *
 * [rollback] reads the journal, re-copies each owner file back through [FileRagStore.restoreOriginal]
 * and clears the link. It verifies the recorded SHA-256 first, so a changed owner file can never be
 * written back as if it were the original. New imports never create a duplicate: they arrive linked.
 */
class RagSingleCopyMigration(
    rootDir: File,
    private val rag: FileRagStore,
    private val media: FileMediaStore,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    private val journalFile = File(File(rootDir, FileRagStore.ROOT_DIR), JOURNAL_FILE)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /** One linked document, enough to undo the link without guessing. */
    @Serializable
    data class LinkedEntry(
        val documentId: String,
        val recordId: String,
        val fileName: String,
        val originalFileName: String,
        val sizeBytes: Long,
        val sha256: String,
    )

    /** What one migrate/rollback run did, for the log line, the tests and the release record. */
    data class Report(
        val state: String,
        val linked: List<LinkedEntry>,
        val bytesReclaimed: Long,
        val problems: List<String>,
    ) {
        val ok: Boolean get() = problems.isEmpty()
        val changed: Boolean get() = linked.isNotEmpty()
    }

    /** Links every duplicate it can prove; safe to call on every start (a completed run is a no-op). */
    fun migrate(): Report {
        val journal = readJournal()
        if (journal.state == STATE_COMPLETED || journal.state == STATE_ROLLED_BACK) {
            return Report(journal.state, emptyList(), 0L, emptyList())
        }
        val records = media.snapshot().records
        val recordsByDocument = records
            .mapNotNull { record -> record.indexedDocumentId?.let { it to record } }
            .toMap()
        val entries = LinkedHashMap<String, LinkedEntry>()
        journal.entries.forEach { entries[it.documentId] = it }
        val problems = ArrayList<String>()
        var reclaimed = 0L
        var changed = false
        for (document in rag.list()) {
            if (document.origin != null) {
                // Half-applied earlier run: the metadata is the commit point, the local copy is leftover.
                val leftover = rag.originalFile(document.id) ?: continue
                val record = recordsByDocument[document.id]
                val owner = record?.let { ownerFile(it) }
                if (owner == null || !sameBytes(leftover, owner)) {
                    problems += "leftover original for " + document.id + " does not match its owner; kept"
                    continue
                }
                if (rag.deleteOriginal(document.id) > 0L) {
                    reclaimed += leftover.length()
                    changed = true
                }
                continue
            }
            val record = recordsByDocument[document.id]
            val original = rag.originalFile(document.id)
            if (record == null || original == null) continue
            val owner = ownerFile(record)
            if (owner == null) {
                problems += "document " + document.id + ": media record has no stored file"
                continue
            }
            val digest = sha256(original)
            if (digest != sha256(owner)) {
                problems += "document " + document.id + ": copies differ; kept the RAG original"
                continue
            }
            val entry = LinkedEntry(
                documentId = document.id,
                recordId = record.id,
                fileName = originFileName(record),
                originalFileName = original.name,
                sizeBytes = original.length(),
                sha256 = digest,
            )
            // Journal first: the rollback recipe must exist before the metadata points away from the copy.
            entries[document.id] = entry
            writeJournal(JournalDto(state = STATE_IN_PROGRESS, updatedAt = clock(), entries = entries.values.toList()))
            val linked = document.copy(origin = RagOrigin.media(record.id, entry.fileName))
            rag.writeMetadata(linked)
            val freed = rag.deleteOriginal(document.id)
            if (freed <= 0L) {
                problems += "document " + document.id + ": linked but the local copy could not be removed"
            }
            reclaimed += freed
            changed = true
        }
        writeJournal(JournalDto(state = STATE_COMPLETED, updatedAt = clock(), entries = entries.values.toList()))
        return Report(STATE_COMPLETED, entries.values.toList(), reclaimed, problems)
    }

    /**
     * Restores every linked document to owning its bytes again. Refused per document (not globally)
     * when the owner file is gone or no longer hashes to the recorded value.
     */
    fun rollback(): Report {
        val journal = readJournal()
        if (journal.entries.isEmpty()) return Report(journal.state, emptyList(), 0L, emptyList())
        val problems = ArrayList<String>()
        var restored = 0
        for (entry in journal.entries) {
            val document = rag.metadata(entry.documentId)
            if (document == null) {
                problems += "document " + entry.documentId + " is gone; nothing to restore"
                continue
            }
            val record = media.snapshot().records.firstOrNull { it.id == entry.recordId }
            val owner = record?.let { ownerFile(it) }
            if (owner == null || sha256(owner) != entry.sha256) {
                problems += "owner file for " + entry.documentId + " is gone or changed; not restored"
                continue
            }
            if (rag.originalFile(entry.documentId) == null) {
                val ok = rag.restoreOriginal(entry.documentId, entry.originalFileName) { owner.inputStream() }
                if (!ok) {
                    problems += "could not restore the original of " + entry.documentId
                    continue
                }
                val restoredFile = rag.originalFile(entry.documentId)
                if (restoredFile == null || sha256(restoredFile) != entry.sha256) {
                    problems += "restored original of " + entry.documentId + " failed verification"
                    restoredFile?.delete()
                    continue
                }
            }
            rag.writeMetadata(document.copy(origin = null))
            restored += 1
        }
        writeJournal(JournalDto(state = STATE_ROLLED_BACK, updatedAt = clock(), entries = journal.entries))
        val bytes = journal.entries.sumOf { it.sizeBytes }
        return Report(STATE_ROLLED_BACK, journal.entries, if (restored > 0) bytes else 0L, problems)
    }

    // ---- plumbing --------------------------------------------------------------------------------

    private fun ownerFile(record: MediaRecord): File? = when (record.kind) {
        MediaKind.DOCUMENT -> media.fileOf(record)
        MediaKind.AUDIO -> media.transcriptOf(record)
        MediaKind.IMAGE -> null
    }

    private fun originFileName(record: MediaRecord): String = when (record.kind) {
        MediaKind.AUDIO -> record.transcriptFileName.orEmpty()
        else -> record.fileName
    }

    private fun sameBytes(left: File, right: File): Boolean =
        left.length() == right.length() && sha256(left) == sha256(right)

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(BUFFER)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { byte -> "%02x".format(byte) }
    }

    private fun readJournal(): JournalDto {
        if (!journalFile.isFile) return JournalDto()
        return runCatching { json.decodeFromString<JournalDto>(journalFile.readText()) }
            .getOrElse { JournalDto() }
    }

    private fun writeJournal(dto: JournalDto) {
        journalFile.parentFile?.mkdirs()
        val temp = File(journalFile.parentFile, journalFile.name + ".tmp")
        try {
            temp.writeText(json.encodeToString(dto))
            if (!temp.renameTo(journalFile)) {
                journalFile.delete()
                temp.renameTo(journalFile)
            }
        } finally {
            temp.delete()
        }
    }

    @Serializable
    private data class JournalDto(
        val version: Int = 1,
        val state: String = STATE_IN_PROGRESS,
        val updatedAt: Long = 0L,
        val entries: List<LinkedEntry> = emptyList(),
    )

    internal companion object {
        const val JOURNAL_FILE = "single-copy-migration.json"
        const val STATE_IN_PROGRESS = "IN_PROGRESS"
        const val STATE_COMPLETED = "COMPLETED"
        const val STATE_ROLLED_BACK = "ROLLED_BACK"
        const val BUFFER = 64 * 1024
    }
}
