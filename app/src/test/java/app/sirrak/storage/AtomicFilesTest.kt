package app.sirrak.storage

import java.io.File
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AtomicFilesTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun names() = tmp.root.list().orEmpty().toList()

    @Test
    fun `a write creates the directory and leaves only the target`() {
        val target = File(tmp.root, "a/b/state.json")

        AtomicFiles().write(target, "مرحبا")

        assertEquals("مرحبا", target.readText())
        assertEquals(listOf("state.json"), target.parentFile!!.list()!!.toList())
    }

    @Test
    fun `a failure at any step keeps the old content and leaves no temp file`() {
        val target = tmp.newFile("state.json").apply { writeText("old") }
        FaultyFileOps.Step.entries.forEach { step ->
            assertThrows(IOException::class.java) { AtomicFiles(FaultyFileOps(step)).write(target, "new") }
            assertEquals("step $step", "old", target.readText())
            assertEquals("step $step", listOf("state.json"), names())
        }
    }

    @Test
    fun `an error in the content writer is reported as a failed write`() {
        val target = tmp.newFile("state.json").apply { writeText("old") }

        assertThrows(IOException::class.java) { AtomicFiles().write(target) { error("boom") } }

        assertEquals("old", target.readText())
        assertEquals(listOf("state.json"), names())
    }

    @Test
    fun `commit moves the filled file and a failed one keeps the target`() {
        val target = tmp.newFile("bytes.bin").apply { writeText("old") }
        val temp = tmp.newFile("staged").apply { writeText("new") }
        AtomicFiles().commit(temp, target)
        assertEquals("new", target.readText())
        assertFalse(temp.exists())

        val second = tmp.newFile("staged2").apply { writeText("newer") }
        assertThrows(IOException::class.java) {
            AtomicFiles(FaultyFileOps(FaultyFileOps.Step.REPLACE)).commit(second, target)
        }
        assertEquals("new", target.readText())
        assertFalse(second.exists())
    }

    @Test
    fun `the first write sweeps earlier leftovers of this target only`() {
        val target = File(tmp.root, "state.json")
        tmp.newFile("state.json.tmp")
        tmp.newFile("state.json.0b8f3c1e-6a5d-4f0e-9c53-5d6a6d1f7a10.tmp")
        tmp.newFile("other.json.tmp")
        tmp.newFile("state.json.backup.tmp")

        AtomicFiles().write(target, "x")

        assertEquals(setOf("state.json", "other.json.tmp", "state.json.backup.tmp"), names().toSet())
    }

    @Test
    fun `leftovers are kept when the store asks for that`() {
        tmp.newFile("chat.json.tmp")

        AtomicFiles(sweepLeftovers = false).write(File(tmp.root, "chat.json"), "x")

        assertTrue(File(tmp.root, "chat.json.tmp").exists())
    }
}
