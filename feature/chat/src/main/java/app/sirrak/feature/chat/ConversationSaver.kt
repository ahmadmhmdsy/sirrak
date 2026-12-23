package app.sirrak.feature.chat

import androidx.compose.runtime.mutableStateMapOf
import app.sirrak.core.runtime.Conversation
import java.io.IOException
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Why a chat is not on disk; the two causes have different sentences and different remedies. */
enum class SaveProblem { DISK_FULL, OTHER }

/** The three outcomes of one chat write. They stay apart: [Gone] loses nothing, [Failed] does. */
sealed interface SaveResult {
    data object Saved : SaveResult

    /** The library no longer knows the id: an unused chat that was replaced, or a deleted one. */
    data object Gone : SaveResult
    data class Failed(val problem: SaveProblem) : SaveResult
}

/**
 * Writes chats one at a time per chat, and keeps one result per chat. A save for one chat can
 * therefore neither cancel nor hide the result of another, which one shared version counter did.
 *
 * Within a chat only the newest snapshot matters: an older one that has not started is skipped, since
 * the newer holds everything it had. Call it from the main thread; only [write] leaves it. Without a
 * [scope] every call finishes before it returns, so tests can assert on the store directly.
 */
internal class ConversationSaver(
    private val write: (Conversation) -> Boolean,
    private val scope: CoroutineScope?,
    private val onFailure: (Exception) -> Unit = {},
    private val onSaved: () -> Unit = {},
) {
    data class Status(val problem: SaveProblem? = null, val saving: Boolean = false)

    private class Slot {
        val lock = Any()
        val requested = AtomicLong()
        var newest: Conversation? = null
        var job: Job? = null
        var abandoned = false
    }

    private val slots = mutableMapOf<String, Slot>()
    private val statuses = mutableStateMapOf<String, Status>()
    private val io = if (scope == null) Dispatchers.Unconfined else Dispatchers.IO

    fun status(id: String?): Status = id?.let { statuses[it] } ?: Status()

    /** Queues [conversation]; its result replaces the chat's status when it is still the newest. */
    fun submit(conversation: Conversation) {
        val id = conversation.id
        val slot = slots.getOrPut(id, ::Slot)
        if (slot.abandoned) return
        val version = slot.requested.incrementAndGet()
        slot.newest = conversation
        statuses[id] = status(id).copy(saving = true)
        // A host that is shutting down has cancelled its scope; the last save must still happen.
        val owner = scope?.takeIf { it.isActive } ?: return settle(id, slot, version, attempt(slot, conversation))
        slot.job = owner.launch {
            val result = withContext(io) { attempt(slot, conversation) { version == slot.requested.get() } }
            settle(id, slot, version, result)
        }
    }

    /**
     * Writes [conversation] for a caller that shows the result itself (rename, chat settings). A
     * failure here is not "messages lost", so it leaves the chat's status alone. When a newer snapshot
     * was queued meanwhile, [onOverlap] must submit the merged state again.
     */
    suspend fun saveNow(conversation: Conversation, onOverlap: () -> Unit = {}): SaveResult {
        val id = conversation.id
        val slot = slots.getOrPut(id, ::Slot)
        slot.job?.join()
        val before = slot.requested.get()
        val result = withContext(io) { attempt(slot, conversation) } ?: SaveResult.Gone
        if (slot.requested.get() != before) {
            onOverlap()
        } else if (result == SaveResult.Saved) {
            slot.newest = conversation
            statuses.remove(id)
        }
        return result
    }

    /** Waits for the chat's pending write, retries a failed one once, and returns what is still wrong. */
    suspend fun settled(id: String): SaveProblem? {
        slots[id]?.job?.join()
        if (status(id).problem != null) {
            slots[id]?.newest?.let(::submit)
            slots[id]?.job?.join()
        }
        return status(id).problem
    }

    /** Waits until nothing queued for [id] is still being written. */
    suspend fun idle(id: String) {
        slots[id]?.job?.join()
    }

    /** The user chose to lose the unsaved part: nothing more is written until [admit]. */
    fun abandon(id: String) {
        val slot = slots.getOrPut(id, ::Slot)
        slot.abandoned = true
        slot.requested.incrementAndGet()
        slot.newest = null
        statuses.remove(id)
    }

    /** [id] is on screen again, holding what is on disk. */
    fun admit(id: String) {
        slots[id]?.abandoned = false
        statuses.remove(id)
    }

    /** Runs [delete] after any write already under way, so a late write cannot bring history back. */
    fun withdraw(id: String, delete: () -> Unit) {
        val slot = slots.getOrPut(id, ::Slot)
        slot.requested.incrementAndGet()
        slot.newest = null
        statuses.remove(id)
        synchronized(slot.lock, delete)
    }

    private fun settle(id: String, slot: Slot, version: Long, result: SaveResult?) {
        if (version != slot.requested.get() || result == null) return
        if (result is SaveResult.Failed) {
            statuses[id] = Status(problem = result.problem)
        } else {
            statuses.remove(id)
            if (result == SaveResult.Saved) onSaved()
        }
    }

    /** Null when [stillNewest] says a newer snapshot took over while this one waited. */
    private fun attempt(
        slot: Slot,
        conversation: Conversation,
        stillNewest: () -> Boolean = { true },
    ): SaveResult? = synchronized(slot.lock) {
        if (!stillNewest()) return@synchronized null
        saveResultOf(onFailure) { write(conversation) }
    }
}

/** Runs one library write and names its outcome; only storage errors count as a failed save. */
internal fun saveResultOf(onFailure: (Exception) -> Unit = {}, write: () -> Boolean): SaveResult = try {
    if (write()) SaveResult.Saved else SaveResult.Gone
} catch (error: IOException) {
    onFailure(error)
    SaveResult.Failed(problemOf(error))
} catch (error: SecurityException) {
    onFailure(error)
    SaveResult.Failed(SaveProblem.OTHER)
}

/** Android reports a full disk (or a used-up quota) only in the message of the I/O error. */
internal fun problemOf(error: Throwable): SaveProblem {
    val full = generateSequence(error) { it.cause }.take(8).any { cause ->
        val message = cause.message.orEmpty()
        FULL_DISK_MARKS.any { message.contains(it, ignoreCase = true) }
    }
    return if (full) SaveProblem.DISK_FULL else SaveProblem.OTHER
}

private val FULL_DISK_MARKS = listOf("ENOSPC", "EDQUOT", "No space left", "not enough space on the disk")
