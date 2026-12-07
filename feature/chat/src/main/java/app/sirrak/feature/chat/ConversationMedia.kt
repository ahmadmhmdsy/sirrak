package app.sirrak.feature.chat

import app.sirrak.core.rag.ExtractionSource

/**
 * 1.8 W1: the seam that lets a chat import a document as conversation-owned media.
 *
 * The feature module must not know the media shelf, the RAG store or the Android file system, so the
 * host supplies this gateway. Two promises live on the other side of it:
 *
 *  - an item imported *Temporary* for a chat is deleted when that chat is deleted, and a crash that
 *    misses the cascade is repaired by the host's startup reconciliation;
 *  - an item imported *Keep* stays in the Library after the chat is deleted (the link is dropped, the
 *    bytes and the index are not), because KEEP is the user's durable decision.
 *
 * Null in [ChatStore] keeps tests and previews exactly as they were: documents import straight into
 * the RAG library with no conversation owner.
 */
interface ConversationMediaGateway {

    /** Outcome of one conversation-owned import. */
    sealed interface Result {
        /**
         * The item is stored. [documentId] is the RAG document the assistant can retrieve, or null when
         * the item was stored but could not be indexed (the caller reports a stable failure code).
         */
        data class Imported(val documentId: String?) : Result

        /** Nothing was stored; [code] is one of the stable media or RAG rejection codes. */
        data class Rejected(val code: String) : Result
    }

    /**
     * Stores [source] for [conversationId] and indexes it when the policy allows. [temporary] maps to
     * the ONCE retention (dies with the chat); false maps to KEEP (stays in the Library).
     */
    suspend fun importDocument(
        conversationId: String,
        source: ExtractionSource,
        temporary: Boolean,
    ): Result

    /**
     * The conversation-end cascade. Deletes every Temporary item imported for [conversationId] and
     * unbinds every Keep item imported there. Non-suspend on purpose: deleting a chat is a synchronous
     * UI action and must not wait on storage; implementations kick the work off on their own scope and
     * a crash between the two steps is repaired by startup reconciliation.
     */
    fun deleteForConversation(conversationId: String)
}
