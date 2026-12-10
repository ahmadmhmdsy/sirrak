package app.sirrak.core.speech

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechArchiveTest {

    private fun zip(entries: List<Pair<String, ByteArray>>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun whisperZip(prefix: String = ""): ByteArray = zip(
        listOf(
            prefix + "readme.md" to "model".toByteArray(),
            prefix + "tiny.en-encoder.int8.onnx" to ByteArray(64),
            prefix + "tiny.en-decoder.int8.onnx" to ByteArray(128),
            prefix + "tiny.en-tokens.txt" to ByteArray(16),
        ),
    )

    private fun withTempZip(bytes: ByteArray, block: (File) -> Unit) {
        val file = File.createTempFile("speech-archive", ".zip")
        try {
            file.writeBytes(bytes)
            block(file)
        } finally {
            file.delete()
        }
    }

    @Test
    fun `a zip with a whisper set is detected`() {
        withTempZip(whisperZip()) { file ->
            val result = SpeechArchive.inspect(file) as SpeechArchiveResult.Detected

            assertEquals(1, result.variants.size)
            assertEquals("int8", result.variants[0].precision)
            // The archive's own entries are reported too: the install plan imports them by last name.
            assertEquals(4, result.entries.size)
            assertTrue(result.variants[0].files.any { it.fileName == "tiny.en-decoder.int8.onnx" })
        }
    }

    @Test
    fun `nested entry paths are flattened for role detection`() {
        withTempZip(whisperZip(prefix = "whisper-small/")) { file ->
            val result = SpeechArchive.inspect(file) as SpeechArchiveResult.Detected
            val variant = result.variants.single()

            assertEquals("whisper-small/tiny.en-encoder.int8.onnx", variant.files.first { it.fileName.contains("encoder") }.path)
            assertEquals("tiny.en-encoder.int8.onnx", variant.files.first { it.fileName.contains("encoder") }.fileName)
        }
    }

    @Test
    fun `unrelated files in the archive are ignored`() {
        withTempZip(whisperZip()) { file ->
            val result = SpeechArchive.inspect(file) as SpeechArchiveResult.Detected

            assertEquals(1, result.variants.size)
        }
    }

    @Test
    fun `a tar bz2 payload is refused as an unsupported archive`() {
        withTempZip("BZh91AY&SY".toByteArray()) { file ->
            assertEquals(
                SpeechReasons.SOURCE_UNSUPPORTED_ARCHIVE,
                (SpeechArchive.inspect(file) as SpeechArchiveResult.Rejected).reason,
            )
        }
    }

    @Test
    fun `a gzip payload is refused as unsupported too`() {
        withTempZip(byteArrayOf(0x1F, 0x8B.toByte(), 0x08, 0x00)) { file ->
            assertEquals(
                SpeechReasons.SOURCE_UNSUPPORTED_ARCHIVE,
                (SpeechArchive.inspect(file) as SpeechArchiveResult.Rejected).reason,
            )
        }
    }

    @Test
    fun `a non archive payload is invalid, not unsupported`() {
        withTempZip("this is not a zip".toByteArray()) { file ->
            assertEquals(
                SpeechReasons.SOURCE_ARCHIVE_INVALID,
                (SpeechArchive.inspect(file) as SpeechArchiveResult.Rejected).reason,
            )
        }
    }

    @Test
    fun `an empty zip has no files`() {
        withTempZip(zip(emptyList())) { file ->
            assertEquals(
                SpeechReasons.SOURCE_ARCHIVE_EMPTY,
                (SpeechArchive.inspect(file) as SpeechArchiveResult.Rejected).reason,
            )
        }
    }

    @Test
    fun `a zip without tokens names the missing role`() {
        val bytes = zip(
            listOf(
                "tiny.en-encoder.int8.onnx" to ByteArray(8),
                "tiny.en-decoder.int8.onnx" to ByteArray(8),
            ),
        )
        withTempZip(bytes) { file ->
            assertEquals(
                SpeechReasons.SOURCE_MISSING_TOKENS,
                (SpeechArchive.inspect(file) as SpeechArchiveResult.Rejected).reason,
            )
        }
    }

    @Test
    fun `a traversal entry is refused before import`() {
        val bytes = zip(
            listOf(
                "../evil-encoder.int8.onnx" to ByteArray(8),
                "tiny.en-encoder.int8.onnx" to ByteArray(8),
                "tiny.en-decoder.int8.onnx" to ByteArray(8),
                "tiny.en-tokens.txt" to ByteArray(8),
            ),
        )
        withTempZip(bytes) { file ->
            assertEquals(
                SpeechReasons.SOURCE_ARCHIVE_UNSAFE_PATH,
                (SpeechArchive.inspect(file) as SpeechArchiveResult.Rejected).reason,
            )
        }
    }

    @Test
    fun `a corrupt zip is invalid`() {
        withTempZip(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x00, 0x00, 0x00)) { file ->
            assertEquals(
                SpeechReasons.SOURCE_ARCHIVE_INVALID,
                (SpeechArchive.inspect(file) as SpeechArchiveResult.Rejected).reason,
            )
        }
    }

    @Test
    fun `an archive past the entry ceiling is refused`() {
        val entries = (1..SpeechSourceLimits.MAX_ARCHIVE_ENTRIES + 1).map { index ->
            "file-$index.txt" to ByteArray(0)
        }
        withTempZip(zip(entries)) { file ->
            assertEquals(
                SpeechReasons.SOURCE_TOO_LARGE,
                (SpeechArchive.inspect(file) as SpeechArchiveResult.Rejected).reason,
            )
        }
    }

    @Test
    fun `the stream path detects the same variants`() {
        val result = SpeechArchive.inspect(ByteArrayInputStream(whisperZip())) as SpeechArchiveResult.Detected

        assertEquals(1, result.variants.size)
        assertEquals("int8", result.variants[0].precision)
    }

    @Test
    fun `a stream that is not a zip is refused`() {
        val result = SpeechArchive.inspect(ByteArrayInputStream("plain".toByteArray()))

        assertEquals(SpeechReasons.SOURCE_ARCHIVE_INVALID, (result as SpeechArchiveResult.Rejected).reason)
    }
}
