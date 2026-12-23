package app.sirrak.feature.chat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.sirrak.core.runtime.ChatTurn
import app.sirrak.core.runtime.Conversation
import app.sirrak.core.runtime.ConversationLibrary
import app.sirrak.core.runtime.ConversationStore
import app.sirrak.core.runtime.Role
import kotlinx.coroutines.CoroutineScope

/**
 * The saving half of [ChatStore], split out for docs/89 2.9 step 11 without a behaviour change.
 *
 * Owns the one [ConversationSaver] queue, the save status of the chat on screen, the low-level
 * write and the leave-while-unsaved handshake (UI-1). The store keeps the transcript state, the
 * snapshot builder and the single low-space warning; this class only reports through callbacks, so
 * its rules stay exactly those the 2.7.1 tests pin:
 *
 *  - A failed write is reported, never hidden; [saver] is the only writer.
 *  - Leaving waits for the chat's own write, retries a failed one once, and asks only when it
 *    still fails; [leaveUnsaved] is the only path that gives the unsaved part up.
 *  - A write never touches `current` on its own: [onSnapshot] is called by the store only after a
 *    fresh snapshot was built, exactly as [ChatStore.persist] did before the split.
 */
internal class ChatPersistence(
    private val library: ConversationLibrary?,
    private val single: ConversationStore?,
    scope: CoroutineScope?,
    private val conversationId: () -> String?,
    private val snapshot: () -> Conversation?,
    private val singleTurns: () -> List<ChatTurn>,
    private val onSnapshot: (Conversation) -> Unit,
    private val onStoreScope: (suspend () -> Unit) -> Unit,
    private val onSaved: () -> Unit,
    private val onSaveFailure: (Exception) -> Unit,
    private val isStreaming: () -> Boolean,
    private val stopStreaming: () -> Unit,
    private val repersist: () -> Unit,
) {
    /** The one write queue; exposed to [ChatStore] for create/rename/import/index operations. */
    val saver = ConversationSaver(
        write = ::writeChat,
        scope = scope,
        onFailure = onSaveFailure,
        onSaved = onSaved,
    )

    /** The chat the save status below describes: the one on screen, or the single transcript. */
    private val savedId: String? get() = if (library != null) conversationId() else ChatStore.SINGLE_CHAT_ID

    /**
     * P0-5: why the chat on screen is not on disk, or null when it is (or is still being written for
     * the first time). Only a thrown write error counts: the library's `false` answer means the id is
     * unknown (the draft was already replaced and deleted), which loses no transcript.
     */
    val saveProblem: SaveProblem? get() = saver.status(savedId).problem
    val saveFailure: Boolean get() = saveProblem != null

    /** A write of the chat on screen is under way; the notice's retry is disabled meanwhile. */
    val saving: Boolean get() = saver.status(savedId).saving

    /**
     * 2.7.1 (UI-3): true when the chat on disk ends with the user's question and no write of this
     * chat is failing. Only then may the recovery notice say "Your question is saved.": the same
     * session may have failed to save, so the sentence is about the file, not about intent.
     */
    val questionOnDisk: Boolean
        get() = saveProblem == null && snapshot()?.turns?.lastOrNull()?.role == Role.USER

    /** UI-1: leaving would lose messages that could not be saved; the screen asks before it happens. */
    var leaveBlocked by mutableStateOf(false)
        private set
    private var leaving: Leaving? = null

    private class Leaving(val proceed: () -> Unit, val onStay: () -> Unit)

    /**
     * Writes the durable transcript through [saver]. Successful turns only: a failed or still-streaming
     * answer is a transient UI state, and the question alone is what a restart must keep. The store's
     * snapshot builder and [onSnapshot] keep the in-memory conversation and draft materialisation
     * exactly where they were before the split.
     */
    fun persist() {
        if (library == null) {
            if (single == null) return
            saver.submit(Conversation(ChatStore.SINGLE_CHAT_ID, null, 0L, 0L, singleTurns()))
            return
        }
        val chat = snapshot() ?: return
        onSnapshot(chat)
        saver.submit(chat)
    }

    /** The one write behind [saver]; the library owns file names and timestamps. */
    private fun writeChat(chat: Conversation): Boolean {
        library?.let { return it.save(chat) }
        single?.save(chat.turns)
        return true
    }

    /**
     * UI-1: runs [proceed] once the chat on screen is safely on disk. A pending write is waited for
     * and a failed one retried; if it still fails, [leaveBlocked] asks the user first. [onStay] runs
     * when they stay. With nothing unsaved, [proceed] runs before this returns.
     */
    fun leaveSafely(onStay: () -> Unit = {}, proceed: () -> Unit) {
        val id = savedId
        // A second tap while the first is still waiting must not leave twice.
        if (leaving != null) return onStay()
        // Leaving ends the stream anyway; ending it here makes its last words part of this check.
        if (isStreaming()) stopStreaming()
        if (id == null || (!saving && !saveFailure)) return proceed()
        leaving = Leaving(proceed, onStay)
        onStoreScope { finishLeaving(id) }
    }

    private suspend fun finishLeaving(id: String) {
        if (saver.settled(id) != null) {
            leaveBlocked = true
            return
        }
        leaveBlocked = false
        val pending = leaving
        leaving = null
        pending?.proceed?.invoke()
    }

    /** UI-1 «أعد الحفظ»: leaves as soon as the save works, else keeps asking. */
    fun retryLeaving() {
        val id = savedId ?: return
        if (leaving != null && !saving) onStoreScope { finishLeaving(id) }
    }

    /** UI-1 «غادر دون حفظ»: the only path that gives up the unsaved part. */
    fun leaveUnsaved() {
        val pending = leaving ?: return
        leaving = null
        leaveBlocked = false
        val id = savedId
        id?.let(saver::abandon)
        pending.proceed()
        // The target would not open, so nobody left: this chat must go on being saved.
        if (id != null && savedId == id) {
            saver.admit(id)
            repersist()
        }
    }

    fun stayHere() {
        val pending = leaving ?: return
        leaving = null
        leaveBlocked = false
        pending.onStay()
    }
}
