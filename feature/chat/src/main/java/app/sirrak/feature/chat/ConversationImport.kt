package app.sirrak.feature.chat

import android.content.Context
import android.net.Uri
import app.sirrak.core.runtime.Conversation
import app.sirrak.core.runtime.ConversationExport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/**
 * 3.1: the inbound half of the backup exit door. Reading a picked file is Android work (SAF stream,
 * size cap); decoding is a pure function over the bytes, so the JVM tests walk the same path the
 * device does without touching the framework.
 *
 * The cap is checked before decoding and again while reading, so a huge or hostile file is refused
 * with a typed reason instead of being loaded into memory first.
 */
internal object ConversationImport {
    /** Hard ceiling for a picked backup; anything larger is refused before decoding. */
    const val MAX_BYTES = 5 * 1024 * 1024

    /**
     * SAF filter: the backup format first, then everything else. Some file providers label a JSON
     * backup as octet-stream or text/plain, and refusing to show it would make a valid backup
     * unimportable; the decoder is the real gate, not the picker.
     */
    val MIME_TYPES = arrayOf("application/json", "*/*")

    /** What one picked file produced: a decoded conversation, or a typed reason it did not. */
    sealed interface Parsed {
        data class Loaded(val conversation: Conversation) : Parsed
        data class Rejected(val reason: ConversationImportRejection) : Parsed
    }

    /** Reads and decodes the picked document off the main thread; never throws. */
    suspend fun load(context: Context, uri: Uri): Parsed = withContext(Dispatchers.IO) {
        when (val read = read(context, uri)) {
            is Read.Bytes -> decode(read.bytes)
            Read.TooLarge -> Parsed.Rejected(ConversationImportRejection.TOO_LARGE)
            Read.Unreadable -> Parsed.Rejected(ConversationImportRejection.UNREADABLE)
        }
    }

    /**
     * Decodes backup bytes written by [ConversationExport.json] (or an older transcript of the same
     * shape). Unreadable, oversized and empty files are typed refusals, never exceptions: the file is
     * user-supplied and may be anything.
     */
    fun decode(bytes: ByteArray): Parsed {
        if (bytes.size > MAX_BYTES) return Parsed.Rejected(ConversationImportRejection.TOO_LARGE)
        val raw = runCatching { bytes.toString(Charsets.UTF_8) }.getOrNull()
            ?: return Parsed.Rejected(ConversationImportRejection.UNREADABLE)
        val conversation = ConversationExport.fromJson(raw)
            ?: return Parsed.Rejected(ConversationImportRejection.UNREADABLE)
        // "Imported" must mean something the user can reopen: a backup with no usable turn is an
        // empty row, not a restore.
        val usable = conversation.turns.any { it.text.isNotBlank() || it.attachments.isNotEmpty() }
        return if (usable) {
            Parsed.Loaded(conversation)
        } else {
            Parsed.Rejected(ConversationImportRejection.EMPTY)
        }
    }

    private sealed interface Read {
        data class Bytes(val bytes: ByteArray) : Read
        data object TooLarge : Read
        data object Unreadable : Read
    }

    /** Reads at most [MAX_BYTES]; stops as soon as one byte more proves the file is too large. */
    private fun read(context: Context, uri: Uri): Read = try {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val out = ByteArrayOutputStream()
            val chunk = ByteArray(CHUNK_BYTES)
            var total = 0
            while (true) {
                val count = stream.read(chunk)
                if (count < 0) break
                total += count
                if (total > MAX_BYTES) return Read.TooLarge
                out.write(chunk, 0, count)
            }
            Read.Bytes(out.toByteArray())
        } ?: Read.Unreadable
    } catch (cancelled: kotlinx.coroutines.CancellationException) {
        throw cancelled
    } catch (failure: Throwable) {
        // A provider may fail after the picker accepted it (revoked grant, IO error); the caller
        // shows the same typed refusal as an unreadable file.
        Read.Unreadable
    }

    private const val CHUNK_BYTES = 8 * 1024
}

/**
 * Why an import produced no conversation. The UI maps each value to one localised sentence, so a
 * refusal is always explained instead of being a silent dead tap.
 */
enum class ConversationImportRejection {
    /** The picked file is larger than [ConversationImport.MAX_BYTES]. */
    TOO_LARGE,

    /** The bytes are not a readable backup document. */
    UNREADABLE,

    /** The backup decoded but carries no usable turn. */
    EMPTY,

    /** No conversation library is composed (single-transcript seam). */
    NO_LIBRARY,

    /** An answer is streaming; switching transcripts now is refused, exactly like history open. */
    BUSY,

    /** The library refused to store the new conversation. */
    SAVE_FAILED,

    /** There is no room for the new conversation; freeing space fixes it. */
    DISK_FULL,
}

/** Outcome of [ChatStore.importConversation]: the new conversation's id and imported turn count. */
sealed interface ConversationImportResult {
    data class Imported(val conversationId: String, val messageCount: Int) : ConversationImportResult
    data class Rejected(val reason: ConversationImportRejection) : ConversationImportResult
}
