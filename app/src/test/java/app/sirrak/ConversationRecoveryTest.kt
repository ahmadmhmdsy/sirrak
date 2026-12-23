package app.sirrak

import app.sirrak.core.runtime.AttachmentImport
import app.sirrak.core.runtime.AttachmentSource
import app.sirrak.core.runtime.ChatTurn
import app.sirrak.core.runtime.Role
import app.sirrak.core.runtime.UnfinishedChats
import app.sirrak.storage.AtomicFiles
import app.sirrak.storage.FaultyFileOps
import app.sirrak.storage.FaultyFileOps.Step
import java.io.File
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** What happens to a chat when a write fails, and to what a killed process left behind. */
class ConversationRecoveryTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val ops = FaultyFileOps()
    private var now = 1_000L
    private var ids = 0
    private val attachments by lazy { FileAttachmentStore(tmp.root) }
    private val dir get() = File(tmp.root, "conversations")

    /** A new instance is a new process: that is when leftovers are looked for. */
    private fun library() = FileConversationLibrary(
        dir = tmp.root,
        clock = { now },
        nextId = { "c-" + (ids++) },
        attachments = attachments,
        files = AtomicFiles(ops, sweepLeftovers = false),
    )

    private fun FileConversationLibrary.put(id: String, vararg texts: String) {
        now += 1_000L
        save(find(id)!!.copy(turns = texts.map { ChatTurn(Role.USER, it) }))
    }

    private fun texts(library: FileConversationLibrary, id: String) = library.find(id)?.turns?.map { it.text }

    /** The state a kill leaves behind: [texts] written to the temp file, the old transcript in place. */
    private fun unfinishedVersion(id: String, vararg texts: String) {
        val file = File(dir, "$id.json")
        val before = file.readBytes()
        library().put(id, *texts)
        file.copyTo(File(dir, "$id.json.tmp"), overwrite = true)
        file.writeBytes(before)
        File(dir, "index.json").delete()
    }

    private val copyTitle: (String) -> String = { "نسخة: $it" }

    @Test
    fun `a failed save throws and changes neither the disk nor the list`() {
        val library = library()
        val id = library.create().id
        library.put(id, "أول")
        Step.entries.forEach { step ->
            ops.fault = step
            assertThrows(IOException::class.java) { library.put(id, "أول", "ثان") }
            assertThrows(IOException::class.java) { library.rename(id, "عنوان") }
            ops.fault = null
            assertEquals("step $step", listOf("أول"), texts(library, id))
            assertEquals(1, library.list().single().messageCount)
            assertNull(library.list().single().title)
            assertTrue(library.search("ثان").isEmpty())
            assertEquals("step $step", listOf("أول"), texts(library(), id))
        }
        library.put(id, "أول", "ثان")
        assertEquals(listOf("أول", "ثان"), texts(library(), id))
    }

    @Test
    fun `an unknown chat is gone, not failed`() {
        val library = library()
        val conversation = library.create()
        library.delete(conversation.id)
        ops.fault = Step.CREATE
        assertFalse(library.save(conversation))
        assertFalse(library.rename(conversation.id, "x"))
    }

    @Test
    fun `a new chat still opens on a full disk and its first save reports it`() {
        val library = library()
        ops.fault = Step.CREATE
        val asked = library.create().copy(turns = listOf(ChatTurn(Role.USER, "سؤال")))
        assertThrows(IOException::class.java) { library.save(asked) }
        ops.fault = null
        assertTrue(library.save(asked))
        assertEquals(listOf("سؤال"), texts(library(), asked.id))
    }

    @Test
    fun `the old single chat stays unmarked until it is really imported`() {
        val legacy = File(tmp.root, "conversation.json")
        FileConversationStore(tmp.root).save((1..250).map { ChatTurn(Role.USER, "t$it") })
        ops.fault = Step.REPLACE
        assertTrue(library().list().isEmpty())
        assertTrue(legacy.isFile)

        ops.fault = null
        assertEquals(250, library().list().single().messageCount)
        assertFalse(legacy.exists())
    }

    @Test
    fun `a chat that exists only as a leftover is asked about and restored`() {
        val id = library().create().id
        library().put(id, "مهم")
        File(dir, "$id.json").renameTo(File(dir, "$id.json.tmp"))
        File(dir, "index.json").delete()

        val library = library()
        assertTrue("nothing returns without asking", library.list().isEmpty())
        assertEquals(UnfinishedChats(recoverable = 1), library.unfinished())
        assertTrue(library.restoreUnfinished(null, copyTitle).isEmpty)
        assertEquals(listOf("مهم"), texts(library, id))
        assertTrue(library().unfinished().isEmpty)
    }

    @Test
    fun `discard deletes the leftovers and never the saved chat`() {
        val id = library().create().id
        library().put(id, "أول")
        unfinishedVersion(id, "أول", "ثان")

        val library = library()
        assertEquals(1, library.unfinished().recoverable)
        library.discardUnfinished()

        assertTrue(library.unfinished().isEmpty)
        assertEquals(listOf("أول"), texts(library(), id))
        assertFalse(File(dir, "$id.json.tmp").exists())
    }

    @Test
    fun `a leftover that only adds turns replaces the saved version`() {
        val id = library().create().id
        library().put(id, "أول")
        unfinishedVersion(id, "أول", "ثان")

        val library = library()
        library.restoreUnfinished(null, copyTitle)

        assertEquals(1, library.list().size)
        assertEquals(listOf("أول", "ثان"), texts(library, id))
    }

    @Test
    fun `two different versions both survive and the older is the named copy`() {
        val id = library().create().id
        library().put(id, "أ", "ب")
        unfinishedVersion(id, "أ", "ج")

        val library = library()
        library.restoreUnfinished(null, copyTitle)

        assertEquals(listOf("أ", "ج"), texts(library, id))
        val copy = library.list().single { it.id != id }
        assertEquals("نسخة: أ", copy.title)
        assertEquals(listOf("أ", "ب"), texts(library, copy.id))
    }

    @Test
    fun `the chat on screen is not replaced`() {
        val id = library().create().id
        library().put(id, "أ")
        unfinishedVersion(id, "أ", "ب")

        val library = library()
        library.restoreUnfinished(id, copyTitle)

        assertEquals(listOf("أ"), texts(library, id))
        assertEquals(2, library.list().size)
    }

    @Test
    fun `the copy owns its attachments`() {
        val id = library().create().id
        val stored = (
            attachments.import(
                id,
                AttachmentSource("ملف.txt", "text/plain", 4L) { "نص".byteInputStream() },
            ) as AttachmentImport.Stored
            ).attachment
        now += 1_000L
        library().let { it.save(it.find(id)!!.copy(turns = listOf(ChatTurn(Role.USER, "أ", listOf(stored))))) }
        unfinishedVersion(id, "ب")

        val library = library()
        library.restoreUnfinished(null, copyTitle)
        val copy = library.list().single { it.id != id }
        attachments.deleteConversation(id)

        val kept = library.find(copy.id)!!.turns.single().attachments.single()
        assertNotNull(attachments.open(copy.id, kept))
        assertEquals("نص", attachments.open(copy.id, kept)!!.use { it.readBytes().decodeToString() })
    }

    @Test
    fun `a leftover stays when restoring it fails`() {
        val id = library().create().id
        library().put(id, "أ")
        unfinishedVersion(id, "أ", "ب")
        val library = library()
        ops.fault = Step.HALF_WRITTEN

        assertEquals(1, library.restoreUnfinished(null, copyTitle).recoverable)

        ops.fault = null
        assertTrue(library.restoreUnfinished(null, copyTitle).isEmpty)
        assertEquals(listOf("أ", "ب"), texts(library, id))
    }

    @Test
    fun `an unreadable leftover is reported once and its file kept`() {
        library().create()
        File(dir, "lost.json.tmp").writeText("{\"schemaVersion\":2,\"id\":\"lo")

        val library = library()
        assertEquals(UnfinishedChats(unreadable = 1), library.unfinished())
        library.discardUnfinished()
        assertEquals("discard is only about readable chats", 1, library.unfinished().unreadable)
        library.keepUnreadable()

        assertTrue(library.unfinished().isEmpty)
        assertTrue(library().unfinished().isEmpty)
        assertTrue(dir.list()!!.any { it.startsWith("lost.json") })
    }

    @Test
    fun `nothing is asked about an empty draft, an old copy or a half file beside a good chat`() {
        val empty = library().create().id
        File(dir, "$empty.json").renameTo(File(dir, "$empty.json.tmp"))
        val good = library().create().id
        library().put(good, "أ")
        File(dir, "$good.json").copyTo(File(dir, "$good.json.tmp"))
        val other = library().create().id
        library().put(other, "ب")
        File(dir, "$other.json.tmp").writeText("{\"sche")

        assertTrue(library().unfinished().isEmpty)
        assertTrue(dir.list()!!.none { it.endsWith(".tmp") })
    }

    @Test
    fun `a deleted chat cannot come back from its leftover`() {
        val id = library().create().id
        library().put(id, "أ")
        unfinishedVersion(id, "أ", "ب")

        assertTrue(library().delete(id))

        assertTrue(library().unfinished().isEmpty)
        assertTrue(library().list().none { it.id == id })
    }

    @Test
    fun `a save in progress is not a leftover`() {
        val library = library()
        val id = library.create().id
        library.put(id, "أ")
        File(dir, "$id.json").copyTo(File(dir, "$id.json.tmp"))

        assertTrue(library.unfinished().isEmpty)
        assertTrue(File(dir, "$id.json.tmp").exists())
    }
}
