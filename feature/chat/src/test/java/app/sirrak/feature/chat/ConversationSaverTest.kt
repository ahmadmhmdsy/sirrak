package app.sirrak.feature.chat

import app.sirrak.core.runtime.ChatTurn
import app.sirrak.core.runtime.Conversation
import app.sirrak.core.runtime.Role
import java.io.IOException
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2.7.1 AC-1: [ConversationSaver] keeps one result per chat, distinguishes a full disk from other
 * storage failures, treats "gone" as its own outcome, coalesces snapshots, retries once on settle,
 * honours abandon/admit and withdraw, and still performs the last save when the host scope is gone.
 *
 * Timing is driven by latches, never by sleeps: each in-flight write that a test needs to hold opens
 * a gate, and the assertions only run after the relevant job has joined.
 */
class ConversationSaverTest {

    // ---- one result per chat ---------------------------------------------------------------------

    @Test
    fun `a failure in one chat does not mark another chat as failed`() {
        val saver = ConversationSaver(
            write = { conversation ->
                if (conversation.id == "a") throw IOException("disk full: ENOSPC")
                true
            },
            scope = null,
        )

        saver.submit(conversation("a", "question a"))
        saver.submit(conversation("b", "question b"))

        assertEquals(SaveProblem.DISK_FULL, saver.status("a").problem)
        assertFalse(saver.status("a").saving)
        assertNull("chat B was saved and must not carry A's failure", saver.status("b").problem)
        assertFalse(saver.status("b").saving)
        assertNull(saver.status("missing").problem)
        assertFalse(saver.status("missing").saving)
    }

    @Test
    fun `results stay per chat while two chats write at once`() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val aStarted = CountDownLatch(1)
            val aRelease = CountDownLatch(1)
            val saver = ConversationSaver(
                write = { conversation ->
                    if (conversation.id == "a") {
                        aStarted.countDown()
                        assertTrue("chat A was never released", aRelease.await(5, TimeUnit.SECONDS))
                        throw IOException("No space left on device")
                    }
                    true
                },
                scope = scope,
            )

            saver.submit(conversation("a", "question a"))
            assertTrue(aStarted.await(5, TimeUnit.SECONDS))
            saver.submit(conversation("b", "question b"))
            runBlocking { saver.idle("b") }

            assertNull("B's clean result must be visible while A is still writing", saver.status("b").problem)
            assertFalse(saver.status("b").saving)
            assertTrue("A is still writing", saver.status("a").saving)

            aRelease.countDown()
            runBlocking { saver.idle("a") }

            assertEquals(SaveProblem.DISK_FULL, saver.status("a").problem)
            assertNull("B's clean result must survive A's later failure", saver.status("b").problem)
            assertFalse(saver.status("b").saving)
        } finally {
            scope.cancel()
        }
    }

    // ---- outcome classification ------------------------------------------------------------------

    @Test
    fun `a full disk is named from the I O error's message and everything else is other`() {
        assertEquals(SaveProblem.DISK_FULL, problemOf(IOException("write failed: ENOSPC (No space left on device)")))
        assertEquals(SaveProblem.DISK_FULL, problemOf(IOException("quota exceeded", IOException("EDQUOT"))))
        assertEquals(SaveProblem.DISK_FULL, problemOf(IOException("There is not enough space on the disk.")))
        assertEquals(SaveProblem.DISK_FULL, problemOf(RuntimeException("outer", IOException("no space left"))))
        assertEquals(SaveProblem.OTHER, problemOf(IOException("Permission denied")))
        assertEquals(SaveProblem.OTHER, problemOf(SecurityException("denied")))
    }

    @Test
    fun `saveResultOf turns a thrown I O error into a failed result and calls onFailure`() {
        var failure: Exception? = null
        assertEquals(
            SaveResult.Failed(SaveProblem.DISK_FULL),
            saveResultOf(onFailure = { failure = it }) { throw IOException("ENOSPC") },
        )
        assertTrue(failure is IOException)

        var security: Exception? = null
        assertEquals(
            SaveResult.Failed(SaveProblem.OTHER),
            saveResultOf(onFailure = { security = it }) { throw SecurityException("denied") },
        )
        assertTrue(security is SecurityException)
    }

    @Test
    fun `saveResultOf keeps gone apart from failed and does not report it through onFailure`() {
        var failures = 0
        assertEquals(SaveResult.Gone, saveResultOf(onFailure = { failures++ }) { false })
        assertEquals(SaveResult.Saved, saveResultOf(onFailure = { failures++ }) { true })
        assertEquals("neither Saved nor Gone is a storage failure", 0, failures)
    }

    @Test
    fun `a non-storage exception is not swallowed as a failed save`() {
        val thrown = runCatching { saveResultOf { throw IllegalArgumentException("programming error") } }.exceptionOrNull()
        assertTrue("a bug must surface, not look like a full disk", thrown is IllegalArgumentException)
    }

    @Test
    fun `a gone chat is not a failed save`() {
        var failures = 0
        var saved = 0
        val saver = ConversationSaver(
            write = { false },
            scope = null,
            onFailure = { failures++ },
            onSaved = { saved++ },
        )

        saver.submit(conversation("deleted", "question"))

        assertNull("a gone chat lost nothing and has no problem", saver.status("deleted").problem)
        assertFalse(saver.status("deleted").saving)
        assertEquals(0, failures)
        assertEquals(0, saved)
    }

    @Test
    fun `a save reports its failure once and its success once through the callbacks`() {
        val failures = mutableListOf<Exception>()
        var saved = 0
        val saver = ConversationSaver(
            write = { conversation ->
                if (conversation.id == "a") throw IOException("ENOSPC")
                true
            },
            scope = null,
            onFailure = { failures += it },
            onSaved = { saved++ },
        )

        saver.submit(conversation("a", "question a"))
        assertEquals(1, failures.size)
        assertTrue(failures.single() is IOException)
        assertEquals(0, saved)

        saver.submit(conversation("b", "question b"))
        assertEquals("a success does not call onFailure", 1, failures.size)
        assertEquals(1, saved)
    }

    // ---- settled ---------------------------------------------------------------------------------

    @Test
    fun `settled retries a failed save once and returns null when the retry works`() {
        val attempts = AtomicInteger()
        var saved = 0
        val saver = ConversationSaver(
            write = {
                if (attempts.incrementAndGet() == 1) throw IOException("ENOSPC")
                true
            },
            scope = null,
            onSaved = { saved++ },
        )

        saver.submit(conversation("a", "question"))
        assertEquals(SaveProblem.DISK_FULL, saver.status("a").problem)
        assertEquals(1, attempts.get())

        val remaining = runBlocking { saver.settled("a") }

        assertNull("the retry succeeded, so nothing is left wrong", remaining)
        assertEquals("exactly one retry", 2, attempts.get())
        assertNull(saver.status("a").problem)
        assertFalse(saver.status("a").saving)
        assertEquals(1, saved)
    }

    @Test
    fun `settled returns the problem that is still there after its one retry`() {
        val attempts = AtomicInteger()
        val saver = ConversationSaver(
            write = {
                attempts.incrementAndGet()
                throw IOException("ENOSPC")
            },
            scope = null,
        )

        saver.submit(conversation("a", "question"))
        val remaining = runBlocking { saver.settled("a") }

        assertEquals(SaveProblem.DISK_FULL, remaining)
        assertEquals("settled must not loop on a persistent failure", 2, attempts.get())
        assertEquals(SaveProblem.DISK_FULL, saver.status("a").problem)
    }

    @Test
    fun `settled does not rewrite a chat that saved cleanly`() {
        val attempts = AtomicInteger()
        val saver = ConversationSaver(write = { attempts.incrementAndGet(); true }, scope = null)

        saver.submit(conversation("a", "question"))
        assertNull(runBlocking { saver.settled("a") })

        assertEquals(1, attempts.get())
        assertNull(saver.status("a").problem)
    }

    @Test
    fun `settled on a chat that never failed does nothing`() {
        val saver = ConversationSaver(write = { true }, scope = null)

        assertNull(runBlocking { saver.settled("never-seen") })
    }

    // ---- abandon / admit -------------------------------------------------------------------------

    @Test
    fun `abandon drops queued work and ignores later submits until admit`() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val started = CountDownLatch(1)
            val release = CountDownLatch(1)
            val writes = Collections.synchronizedList(mutableListOf<String>())
            val saver = ConversationSaver(
                write = { conversation ->
                    val text = conversation.turns.single().text
                    if (text == "first") {
                        started.countDown()
                        assertTrue("the in-flight write was never released", release.await(5, TimeUnit.SECONDS))
                    }
                    writes += text
                    true
                },
                scope = scope,
            )

            saver.submit(conversation("a", "first"))
            assertTrue(started.await(5, TimeUnit.SECONDS))
            saver.submit(conversation("a", "second"))
            saver.abandon("a")
            saver.submit(conversation("a", "third"))
            release.countDown()
            runBlocking { saver.idle("a") }

            assertEquals("queued and abandoned snapshots must not be written", listOf("first"), writes)
            assertNull("abandon clears the chat's status", saver.status("a").problem)
            assertFalse(saver.status("a").saving)

            saver.submit(conversation("a", "fourth"))
            runBlocking { saver.idle("a") }
            assertEquals("submits stay ignored while the chat is abandoned", listOf("first"), writes)

            saver.admit("a")
            saver.submit(conversation("a", "fifth"))
            runBlocking { saver.idle("a") }
            assertTrue("admit lets the chat be saved again", writes.contains("fifth"))
            assertNull(saver.status("a").problem)
            assertFalse(saver.status("a").saving)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `a fresh chat abandoned before any save clears a failure`() {
        val saver = ConversationSaver(write = { throw IOException("ENOSPC") }, scope = null)
        saver.submit(conversation("a", "question"))
        assertEquals(SaveProblem.DISK_FULL, saver.status("a").problem)

        saver.abandon("a")

        assertNull(saver.status("a").problem)
        assertFalse(saver.status("a").saving)
    }

    // ---- withdraw --------------------------------------------------------------------------------

    @Test
    fun `withdraw deletes only after the in-flight write and a queued write cannot resurrect the chat`() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val started = CountDownLatch(1)
            val release = CountDownLatch(1)
            val writes = Collections.synchronizedList(mutableListOf<String>())
            val disk = Collections.synchronizedMap(mutableMapOf<String, String>())
            val deletes = AtomicInteger()
            val saver = ConversationSaver(
                write = { conversation ->
                    val text = conversation.turns.single().text
                    if (text == "first") {
                        started.countDown()
                        assertTrue("the in-flight write was never released", release.await(5, TimeUnit.SECONDS))
                    }
                    writes += text
                    disk[conversation.id] = text
                    true
                },
                scope = scope,
            )

            saver.submit(conversation("a", "first"))
            assertTrue(started.await(5, TimeUnit.SECONDS))
            saver.submit(conversation("a", "queued"))

            val withdrawReturned = CountDownLatch(1)
            val withdrawer = Thread {
                saver.withdraw("a") {
                    deletes.incrementAndGet()
                    disk.remove("a")
                }
                withdrawReturned.countDown()
            }.apply { start() }

            assertFalse(
                "withdraw must wait for the write that is already under way",
                withdrawReturned.await(200, TimeUnit.MILLISECONDS),
            )
            assertEquals("nothing is deleted while the write is still running", 0, deletes.get())

            release.countDown()
            assertTrue("withdraw did not return after the write finished", withdrawReturned.await(5, TimeUnit.SECONDS))
            runBlocking { saver.idle("a") }

            assertEquals("exactly one delete", 1, deletes.get())
            assertNull("the late write must not leave the deleted chat on disk", disk["a"])
            assertEquals("the queued snapshot must not have been written", listOf("first"), writes)
            assertNull("withdraw clears the chat's status", saver.status("a").problem)
            assertFalse(saver.status("a").saving)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `withdraw clears a failure status and deletes immediately when nothing is in flight`() {
        val saver = ConversationSaver(write = { throw IOException("ENOSPC") }, scope = null)
        saver.submit(conversation("a", "question"))
        assertEquals(SaveProblem.DISK_FULL, saver.status("a").problem)

        var deleted = 0
        saver.withdraw("a") { deleted++ }

        assertEquals(1, deleted)
        assertNull(saver.status("a").problem)
        assertFalse(saver.status("a").saving)
    }

    // ---- coalescing ------------------------------------------------------------------------------

    @Test
    fun `a newer snapshot queued while the older one writes wins and the middle one is skipped`() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val started = CountDownLatch(1)
            val release = CountDownLatch(1)
            val writes = Collections.synchronizedList(mutableListOf<String>())
            val saved = AtomicInteger()
            val saver = ConversationSaver(
                write = { conversation ->
                    val text = conversation.turns.single().text
                    if (text == "old") {
                        started.countDown()
                        assertTrue("the first write was never released", release.await(5, TimeUnit.SECONDS))
                    }
                    writes += text
                    true
                },
                scope = scope,
                onSaved = { saved.incrementAndGet() },
            )

            saver.submit(conversation("a", "old"))
            assertTrue(started.await(5, TimeUnit.SECONDS))
            saver.submit(conversation("a", "newer"))
            saver.submit(conversation("a", "newest"))
            release.countDown()
            runBlocking { saver.idle("a") }

            assertEquals("the middle snapshot is skipped; the newest is the one written", listOf("old", "newest"), writes)
            assertEquals("only the newest success is reported", 1, saved.get())
            assertNull(saver.status("a").problem)
            assertFalse(saver.status("a").saving)
        } finally {
            scope.cancel()
        }
    }

    // ---- saveNow ---------------------------------------------------------------------------------

    @Test
    fun `saveNow reports gone without touching status`() {
        val saver = ConversationSaver(write = { false }, scope = null)

        val result = runBlocking { saver.saveNow(conversation("a", "rename")) }

        assertEquals(SaveResult.Gone, result)
        assertNull(saver.status("a").problem)
        assertFalse(saver.status("a").saving)
    }

    @Test
    fun `a failed saveNow leaves the chat's own failure status alone`() {
        var failure: Exception? = IOException("ENOSPC")
        val saver = ConversationSaver(write = { failure?.let { throw it }; true }, scope = null)

        saver.submit(conversation("a", "question"))
        assertEquals(SaveProblem.DISK_FULL, saver.status("a").problem)

        failure = IOException("rename refused")
        val result = runBlocking { saver.saveNow(conversation("a", "renamed")) }

        assertEquals(SaveResult.Failed(SaveProblem.OTHER), result)
        assertEquals(
            "a saveNow failure is not a lost message and must not replace the chat's status",
            SaveProblem.DISK_FULL,
            saver.status("a").problem,
        )
        assertFalse(saver.status("a").saving)
    }

    @Test
    fun `a failed saveNow on a chat with no failure status does not create one`() {
        val saver = ConversationSaver(write = { throw IOException("rename refused") }, scope = null)

        val result = runBlocking { saver.saveNow(conversation("a", "rename")) }

        assertEquals(SaveResult.Failed(SaveProblem.OTHER), result)
        assertNull(saver.status("a").problem)
        assertFalse(saver.status("a").saving)
    }

    @Test
    fun `saveNow calls onOverlap when a newer snapshot was queued while it wrote`() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val started = CountDownLatch(1)
            val release = CountDownLatch(1)
            val writes = Collections.synchronizedList(mutableListOf<String>())
            val overlaps = AtomicInteger()
            val saver = ConversationSaver(
                write = { conversation ->
                    val text = conversation.turns.single().text
                    if (text == "rename") {
                        started.countDown()
                        assertTrue("saveNow was never released", release.await(5, TimeUnit.SECONDS))
                    }
                    writes += text
                    true
                },
                scope = scope,
            )

            val saved = scope.async(Dispatchers.Default) {
                saver.saveNow(conversation("a", "rename")) { overlaps.incrementAndGet() }
            }
            assertTrue(started.await(5, TimeUnit.SECONDS))
            saver.submit(conversation("a", "newer"))
            release.countDown()

            assertEquals(SaveResult.Saved, runBlocking { saved.await() })
            runBlocking { saver.idle("a") }

            assertEquals("an overlapping snapshot must be re-submitted by the caller exactly once", 1, overlaps.get())
            assertEquals(listOf("rename", "newer"), writes)
            assertNull(saver.status("a").problem)
            assertFalse(saver.status("a").saving)
        } finally {
            scope.cancel()
        }
    }

    // ---- cancelled host scope --------------------------------------------------------------------

    @Test
    fun `a cancelled host scope still writes the last save synchronously on the caller's thread`() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default).apply { cancel() }
        val writes = mutableListOf<String>()
        var writeThread: String? = null
        val saved = AtomicInteger()
        val saver = ConversationSaver(
            write = { conversation ->
                writeThread = Thread.currentThread().name
                writes += conversation.turns.single().text
                true
            },
            scope = scope,
            onSaved = { saved.incrementAndGet() },
        )

        saver.submit(conversation("a", "last"))

        assertEquals("the write must have happened before submit returned", listOf("last"), writes)
        assertEquals(
            "the last save must run on the caller, not on a cancelled job",
            Thread.currentThread().name,
            writeThread,
        )
        assertEquals(1, saved.get())
        assertNull(saver.status("a").problem)
        assertFalse(saver.status("a").saving)
    }

    // ---- fixtures --------------------------------------------------------------------------------

    private fun conversation(id: String, text: String): Conversation = Conversation(
        id = id,
        title = null,
        createdAt = 1L,
        updatedAt = 1L,
        turns = listOf(ChatTurn(Role.USER, text)),
    )
}
