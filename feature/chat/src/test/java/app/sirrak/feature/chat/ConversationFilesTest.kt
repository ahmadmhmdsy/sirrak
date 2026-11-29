package app.sirrak.feature.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * docs/48 §7.3 row 9 / docs/50 §2 row 9: repeated exports must get distinct, Windows-safe,
 * human-readable names. The MediaStore write itself is Android-only, so the collision and
 * sanitising rules are pure functions tested here on the JVM.
 */
class ConversationFilesTest {

    /** One fixed instant: every call below "exports in the same minute". */
    private val now = 1_765_000_000_000L

    private val unsafe = Regex("[\\\\/:*?\"<>|\\u0000-\\u001F\\u007F]")

    @Test
    fun `a name keeps the title human-readable and carries the export minute`() {
        val name = ConversationFiles.fileNameFor("خطة السفر", "c-1", "md", now)

        assertTrue(name, Regex("^خطة السفر-\\d{8}-\\d{4}\\.md$").matches(name))
    }

    @Test
    fun `two exports in the same minute get distinct names`() {
        val first = ConversationFiles.fileNameFor("خطة السفر", "c-1", "md", now)
        val second = ConversationFiles.uniqueName(
            ConversationFiles.fileNameFor("خطة السفر", "c-1", "md", now),
            setOf(first),
        )

        assertNotEquals(first, second)
        assertTrue(second, second.endsWith(".md"))
        assertTrue(second, second.length <= 60)
    }

    @Test
    fun `every repeated export gets its own counter`() {
        val taken = linkedSetOf<String>()
        repeat(5) {
            val candidate = ConversationFiles.uniqueName(
                ConversationFiles.fileNameFor("خطة السفر", "c-1", "json", now),
                taken,
            )
            assertTrue("duplicate: " + candidate, taken.add(candidate))
            assertTrue(candidate, candidate.length <= 60)
            assertTrue(candidate, candidate.endsWith(".json"))
        }
        assertEquals(5, taken.size)
    }

    @Test
    fun `different titles that normalise to one stem still get distinct names`() {
        val slashed = ConversationFiles.fileNameFor("تقرير/2026", "a", "md", now)
        val colon = ConversationFiles.fileNameFor("تقرير:2026", "b", "md", now)
        assertEquals("same stem expected before uniquifying", slashed, colon)

        val second = ConversationFiles.uniqueName(colon, setOf(slashed))

        assertNotEquals(slashed, second)
        assertTrue(second, Regex("^تقرير-2026-\\d{8}-\\d{4}-2\\.md$").matches(second))
    }

    @Test
    fun `path and Windows-reserved characters are folded away`() {
        val name = ConversationFiles.fileNameFor("a/b\\c:d*e?f\"g<h>i|j\nk", "id", "json", now)
        val stem = name.removeSuffix(".json")

        assertFalse(name, unsafe.containsMatchIn(name))
        assertFalse(name, stem.startsWith(".") || stem.endsWith(".") || stem.endsWith(" "))
        assertFalse("double space: " + name, name.contains("  "))
    }

    @Test
    fun `trailing dots and spaces are dropped`() {
        val name = ConversationFiles.fileNameFor("تقرير. ", "id", "md", now)

        assertTrue(name, name.startsWith("تقرير-"))
        assertFalse(name, name.contains(".."))
        assertFalse(name, name.endsWith(". "))
    }

    @Test
    fun `a long title still fits the whole name inside the limit`() {
        val title = "ا".repeat(500)
        val first = ConversationFiles.fileNameFor(title, "id", "json", now)

        assertTrue("length=" + first.length, first.length <= 60)
        val second = ConversationFiles.uniqueName(first, setOf(first))
        assertTrue("length=" + second.length, second.length <= 60)
        assertTrue(second, second.endsWith(".json"))
    }

    @Test
    fun `a blank title falls back to the stable id`() {
        val name = ConversationFiles.fileNameFor("   ", "abc-123", "md", now)

        assertTrue(name, name.startsWith("sirrak-abc-123-"))
        assertTrue(name, name.endsWith(".md"))
    }

    @Test
    fun `a free name is returned unchanged and an odd extension is sanitised`() {
        val name = ConversationFiles.fileNameFor("عنوان", "id", "md", now)
        assertEquals(name, ConversationFiles.uniqueName(name, emptySet()))
        val odd = ConversationFiles.fileNameFor("عنوان", "id", "../x", now)
        assertTrue(odd, odd.endsWith(".x"))
        assertFalse(odd, odd.contains("/"))
    }
}
