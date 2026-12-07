package app.sirrak

import app.sirrak.core.rag.ExtractionSource
import app.sirrak.feature.chat.ConversationMediaGateway
import app.sirrak.media.MediaImportResult
import app.sirrak.media.MediaLibrary
import app.sirrak.media.MediaRetention
import app.sirrak.media.MediaSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * 1.8 W1: the host side of a conversation-owned document import.
 *
 * The chat feature names [ConversationMediaGateway]; this class is the only place that knows the media
 * shelf and the retention rules. The mapping is deliberately thin:
 *
 *  - Temporary for this chat -> ONCE + conversationId, so the item (and its linked RAG document) is
 *    deleted when the conversation is deleted and would be repaired by reconciliation if a crash
 *    skipped the cascade;
 *  - Keep in the Library -> KEEP + conversationId, so the item survives the chat and only loses the
 *    link.
 *
 * The shelf owns the bytes; the RAG document links to them (single copy). [deleteForConversation] is
 * fire-and-forget by contract: deleting a chat must not wait on storage, and reconciliation is the
 * safety net for a process death between the two deletions.
 */
class MediaConversationGateway(
    private val media: MediaLibrary,
    private val scope: CoroutineScope,
) : ConversationMediaGateway {

    override suspend fun importDocument(
        conversationId: String,
        source: ExtractionSource,
        temporary: Boolean,
    ): ConversationMediaGateway.Result {
        val shelfSource = MediaSource(
            displayName = source.displayName,
            mimeType = source.mimeType,
            sizeBytes = source.sizeBytes,
            open = source.openStream,
        )
        val outcome = media.importDocument(
            source = shelfSource,
            retention = if (temporary) MediaRetention.ONCE else MediaRetention.KEEP,
            conversationId = conversationId,
        )
        return when (outcome) {
            is MediaImportResult.Imported ->
                ConversationMediaGateway.Result.Imported(outcome.record.indexedDocumentId)
            is MediaImportResult.Rejected ->
                ConversationMediaGateway.Result.Rejected(outcome.reason)
        }
    }

    override fun deleteForConversation(conversationId: String) {
        scope.launch { runCatching { media.deleteConversation(conversationId) } }
    }
}
