package app.sirrak

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * AC-6/M5: the import entry is one action; the picker is typed to model files, and a document that
 * cannot be a GGUF is refused from its display name before an import starts. The header itself is
 * still validated by the model store, whose failure shows C9.
 */
class ModelImportTest {

    @Test
    fun `the picker asks for model files and never for every file`() {
        assertTrue(MODEL_IMPORT_MIME_TYPES.contains("application/octet-stream"))
        assertTrue(MODEL_IMPORT_MIME_TYPES.any { it.contains("gguf", ignoreCase = true) })
        assertFalse(MODEL_IMPORT_MIME_TYPES.contains("*/*"))
        assertTrue(MODEL_IMPORT_MIME_TYPES.isNotEmpty())
    }

    @Test
    fun `only gguf display names reach the model store`() {
        assertTrue(isGgufFileName("qwen2.5-0.5b-instruct-q4_k_m.gguf"))
        assertTrue(isGgufFileName("LFM2.5-350M-Q4_K_M.GGUF"))
        assertTrue(isGgufFileName("  spaced.gguf  "))
        assertFalse(isGgufFileName("model.gguf.zip"))
        assertFalse(isGgufFileName("screenshot.png"))
        assertFalse(isGgufFileName("archive.zip"))
        assertFalse(isGgufFileName("model"))
        assertFalse(isGgufFileName("model.gguf.part"))
        assertFalse(isGgufFileName(null))
    }

    @Test
    fun `the C8 sheet body explains the file type in both locales`() {
        val arabic = resource("values", "library_import_body")
        val english = resource("values-en", "library_import_body")
        assertTrue(arabic.contains("GGUF"))
        assertTrue(arabic.contains("ZIP"))
        assertTrue(english.contains("GGUF"))
        assertTrue(english.contains("ZIP"))
        // The 12 MB probe note is a different sheet; the model import must not promise a check.
        assertFalse(english.contains("12 MB"))
    }

    private fun resource(dir: String, key: String): String {
        val candidates = listOf(
            File("src/main/res/$dir/strings.xml"),
            File("app/src/main/res/$dir/strings.xml"),
        )
        val file = candidates.firstOrNull { it.isFile }
            ?: throw AssertionError("resource file not found from ${File(".").absolutePath}")
        val pattern = Regex("<string name=\"$key\">(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
        return pattern.find(file.readText())?.groupValues?.get(1)
            ?: throw AssertionError("$key missing from ${file.path}")
    }
}
