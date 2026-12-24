package app.sirrak.feature.chat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.sirrak.core.rag.ExtractionSource
import app.sirrak.core.rag.RagDocument
import app.sirrak.core.rag.RagHit
import app.sirrak.core.rag.RagImportRejection
import app.sirrak.core.rag.RagImportResult
import app.sirrak.core.rag.RagService
import app.sirrak.core.rag.RagStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * M8 document grounding, split out of [ChatStore] (docs/89 2.9 step 11) without a behaviour change.
 *
 * Owns the RAG library mirror, import state and the per-conversation document scope. Kept as plain
 * ids: the library owns text, chunks and vectors, so a deleted document simply drops out instead of
 * leaving a dangling copy in the transcript. The scope is persisted on the conversation through
 * [onScopeChanged], so reopening a chat restores exactly the documents it was grounded in.
 *
 * The store stays the only owner of `current` and persistence; this class only reports a scope
 * change and reads the conversation id for conversation-owned imports.
 */
internal class ChatDocuments(
    private val rag: RagService?,
    private val appScope: CoroutineScope?,
    private val currentConversationId: () -> String?,
    private val media: ConversationMediaGateway?,
    private val onScopeChanged: (List<String>) -> Unit,
    /** Adds a document to a conversation that is no longer on screen: (conversation id, document id). */
    private val addToStoredScope: suspend (String, String) -> Unit = { _, _ -> },
) {
    /** The RAG library as last observed; empty when no [RagService] is composed. */
    private val libraryDocuments = mutableStateListOf<RagDocument>()
    val documents: List<RagDocument> get() = libraryDocuments

    /** Aggregate RAG readiness (embedding state plus library counts); null without a service. */
    var ragStatus by mutableStateOf<RagStatus?>(null)
        private set

    /** True while a document import/embed/index pass is running; the picker shows it inline. */
    var importingDocument by mutableStateOf(false)
        private set

    /** Stable rejection code of the last failed import (see [RagImportRejection]); cleared on retry. */
    var documentImportRejection by mutableStateOf<String?>(null)
        private set

    private val scopedDocuments = mutableStateListOf<String>()

    /** Documents that ground the conversation on screen, in pick order. */
    val scope: List<String> get() = scopedDocuments

    /** Whether document grounding can run now (an embedding model is installed and ready). */
    val documentsAvailable: Boolean get() = rag != null && ragStatus?.documentsAvailable == true

    /** Localised-in-UI availability of the document scope picker. */
    val ragEnabled: Boolean get() = rag != null

    /** True when a RAG service is composed and at least one document is in scope. */
    val hasScope: Boolean get() = rag != null && scopedDocuments.isNotEmpty()

    /**
     * Subscribes to the RAG service's library and readiness. The store mirrors them as Compose state
     * (Compose cannot observe a StateFlow without a lifecycle) and prunes a conversation scope when a
     * document disappears, so a deleted document cannot keep costing a retrieval round trip. Without
     * an app-owned scope (tests, previews) the values are read once and refreshed by [refresh]
     * instead of being observed.
     */
    fun observe() {
        val service = rag ?: return
        refreshDocuments(service.documents.value)
        ragStatus = service.status.value
        val scope = appScope ?: return
        scope.launch {
            service.documents.collect { refreshDocuments(it) }
        }
        scope.launch {
            service.status.collect { ragStatus = it }
        }
    }

    /** Re-reads library state for callers outside the observed flow (tests, one-shot refreshes). */
    fun refresh() {
        val service = rag ?: return
        refreshDocuments(service.documents.value)
        ragStatus = service.status.value
    }

    private fun refreshDocuments(documents: List<RagDocument>) {
        libraryDocuments.clear()
        libraryDocuments.addAll(documents)
        val known = documents.mapTo(HashSet()) { it.id }
        val dropped = scopedDocuments.filterNot { it in known }
        if (dropped.isNotEmpty()) {
            scopedDocuments.removeAll(dropped)
            persistScope()
        }
    }

    /**
     * Adds a document to the conversation's grounding scope. Only a known library document is
     * accepted: a stale id from a picker must not silently widen retrieval to the whole library.
     */
    fun add(documentId: String) {
        val service = rag ?: return
        if (service.findDocument(documentId) == null) return
        if (documentId in scopedDocuments) return
        scopedDocuments += documentId
        persistScope()
    }

    /** Adds every READY document; the cross-document ask in one tap. */
    fun selectAllReady() {
        val ready = libraryDocuments.filter { it.isReady }.map { it.id }
        if (ready.isEmpty()) return
        scopedDocuments.clear()
        scopedDocuments.addAll(ready)
        persistScope()
    }

    /** Removes one document from the scope; the transcript keeps its old citations untouched. */
    fun remove(documentId: String) {
        if (scopedDocuments.remove(documentId)) persistScope()
    }

    /** Drops the whole scope, returning the conversation to ungrounded answers. */
    fun clear() {
        if (scopedDocuments.isEmpty()) return
        scopedDocuments.clear()
        persistScope()
    }

    /** Replaces the scope with the one stored on a conversation being opened; reports nothing. */
    fun restore(documentIds: List<String>) {
        scopedDocuments.clear()
        scopedDocuments.addAll(documentIds)
    }

    /**
     * Imports a document and, on success, adds it to this conversation's scope.
     *
     * With a [media] gateway and a real conversation id, the import is conversation-owned:
     * [temporary] = true stores it as ONCE for this chat (deleted with the chat) and false keeps it in
     * the Library. Without the gateway the pre-1.8 path runs unchanged (shared library, no owner).
     *
     * Returns false when no import service is composed or an import is already running; the outcome
     * arrives through [documents] (success) or [documentImportRejection] (a stable code).
     */
    fun importDocument(
        source: ExtractionSource,
        callerScope: CoroutineScope,
        temporary: Boolean = false,
    ): Boolean {
        val service = rag ?: return false
        if (importingDocument) return false
        val gateway = media
        val owner = currentConversationId()
        importingDocument = true
        documentImportRejection = null
        (appScope ?: callerScope).launch {
            val outcome: Any? = runCatching {
                if (gateway != null && owner != null) {
                    gateway.importDocument(owner, source, temporary)
                } else {
                    service.import(source)
                }
            }.getOrNull()
            importingDocument = false
            when (outcome) {
                is RagImportResult.Imported -> addTo(owner, outcome.document.id)
                is RagImportResult.Rejected -> documentImportRejection = outcome.reason.name
                is ConversationMediaGateway.Result.Imported -> {
                    val documentId = outcome.documentId
                    if (documentId != null) {
                        addTo(owner, documentId)
                    } else {
                        documentImportRejection = "media-index-failed"
                    }
                }
                is ConversationMediaGateway.Result.Rejected -> documentImportRejection = outcome.code
                null -> documentImportRejection = RagImportRejection.CORRUPT.name
            }
        }
        return true
    }

    /** An import can outlast the reader's visit: the document joins the chat it was picked in. */
    private suspend fun addTo(owner: String?, documentId: String) {
        if (owner == null || owner == currentConversationId()) add(documentId) else addToStoredScope(owner, documentId)
    }

    /** Dismisses the last import rejection; the picker keeps the user in place to try again. */
    fun dismissError() {
        documentImportRejection = null
    }

    /** Records a failure that happened before the import started (e.g. an unreadable picker result). */
    fun reportError(reason: String) {
        documentImportRejection = reason
    }

    /** Grounded retrieval over the current scope; empty without a service or on a retrieval failure. */
    suspend fun retrieve(question: String): List<RagHit> = rag?.retrieve(question, scope.toList()).orEmpty()

    /** Persists the scope on the conversation on screen; the transcript is written by the same path. */
    private fun persistScope() {
        onScopeChanged(scopedDocuments.toList())
    }
}
