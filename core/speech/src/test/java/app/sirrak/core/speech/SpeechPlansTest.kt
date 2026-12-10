package app.sirrak.core.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechPlansTest {

    private fun variant(files: List<SpeechRemoteFile>): SpeechModelVariant = SpeechModelVariant(
        id = "tiny.en-int8",
        baseName = "tiny.en",
        precision = "int8",
        files = files,
        totalBytes = files.sumOf { it.sizeBytes },
    )

    private fun file(path: String, size: Long) = SpeechRemoteFile(path = path, sizeBytes = size)

    @Test
    fun `a repository plan builds resolver URLs and keeps sizes and digests`() {
        val plan = SpeechPlans.repository(
            SpeechRepo("owner/whisper-tiny", revision = "main"),
            variant(
                listOf(
                    file("tiny.en-encoder.int8.onnx", 10),
                    file("sub dir/tiny.en-tokens.txt", 20),
                ),
            ),
        )

        assertEquals(2, plan.files.size)
        assertNull(plan.archive)
        assertEquals(
            "https://huggingface.co/owner/whisper-tiny/resolve/main/tiny.en-encoder.int8.onnx",
            plan.files[0].url,
        )
        // A space in a repo path is %20, never the + a query string would use.
        assertEquals(
            "https://huggingface.co/owner/whisper-tiny/resolve/main/sub%20dir/tiny.en-tokens.txt",
            plan.files[1].url,
        )
        assertEquals("tiny.en-tokens.txt", plan.files[1].fileName)
        assertEquals(20L, plan.files[1].expectedBytes)
        assertEquals(30L, plan.totalBytes)
    }

    @Test
    fun `a repository plan uses an explicit revision`() {
        val plan = SpeechPlans.repository(
            SpeechRepo("owner/model", revision = "dev"),
            variant(listOf(file("model-encoder.int8.onnx", 1))),
        )

        assertEquals(
            "https://huggingface.co/owner/model/resolve/dev/model-encoder.int8.onnx",
            plan.files.single().url,
        )
    }

    @Test
    fun `an archive plan keeps the link and the variant entries`() {
        val plan = SpeechPlans.archive(
            url = "https://github.com/owner/repo/releases/download/v1/whisper.zip",
            fileName = "whisper.zip",
            variant = variant(
                listOf(
                    file("whisper-small/small-encoder.int8.onnx", 10),
                    file("whisper-small/small-decoder.int8.onnx", 20),
                    file("whisper-small/small-tokens.txt", 30),
                ),
            ),
        )

        assertTrue(plan.isArchive)
        assertEquals(1, plan.files.size)
        assertEquals("whisper.zip", plan.files.single().fileName)
        assertEquals(0L, plan.files.single().expectedBytes)
        assertEquals(3, plan.archive!!.entries.size)
        assertEquals("whisper-small/small-tokens.txt", plan.archive!!.entries[2])
    }
}
