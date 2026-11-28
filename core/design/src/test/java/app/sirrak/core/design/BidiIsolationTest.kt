package app.sirrak.core.design

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * I18N-04: a Latin token interpolated into Arabic prose must be direction-isolated, or bidi reorders
 * the token and the punctuation next to it (file names, versions and percentages flipped on device).
 * The helper is small on purpose — it is the one rule applied at any call site that composes such a
 * string.
 */
class BidiIsolationTest {

    private val fsi = '\u2068'
    private val pdi = '\u2069'

    @Test
    fun `a Latin insert is wrapped in first-strong isolates`() {
        val isolated = bidiIsolated("0.1.0-m4")
        assertEquals("\u2068" + "0.1.0-m4" + "\u2069", isolated)
        assertEquals(fsi, isolated.first())
        assertEquals(pdi, isolated.last())
    }

    @Test
    fun `the visible content is unchanged inside the isolates`() {
        val text = "qwen2.5-1.5b-instruct-q4_k_m.gguf"
        assertEquals(text, bidiIsolated(text).substring(1, text.length + 1))
    }

    @Test
    fun `Arabic text keeps its letters and gains only the boundary marks`() {
        val isolated = bidiIsolated("نموذج جاهز")
        assertEquals(fsi + "نموذج جاهز" + pdi, isolated)
        assertTrue(isolated.contains("نموذج جاهز"))
    }

    @Test
    fun `an empty value isolates to a bounded pair`() {
        assertEquals(2, bidiIsolated("").length)
    }

    @Test
    fun `isolating an already isolated value does not nest`() {
        // Call sites compose strings; a value isolated by an inner component must not collect a
        // second pair and leak a stray isolate into the clipboard or a screen reader utterance.
        val once = bidiIsolated("3.5")
        val twice = bidiIsolated(once)
        assertEquals(once, twice)
        assertEquals(1, twice.count { it == fsi })
        assertEquals(1, twice.count { it == pdi })
        assertFalse(twice.contains("" + fsi + fsi))
    }
}
