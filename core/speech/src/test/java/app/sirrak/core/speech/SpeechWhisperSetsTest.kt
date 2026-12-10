package app.sirrak.core.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechWhisperSetsTest {

    private fun file(path: String, size: Long = 1_000L) = SpeechRemoteFile(path = path, sizeBytes = size)

    private fun detected(files: List<SpeechRemoteFile>): List<SpeechModelVariant> =
        (SpeechWhisperSets.detect(files) as SpeechVariantDetection.Detected).variants

    private fun reason(files: List<SpeechRemoteFile>): String =
        (SpeechWhisperSets.detect(files) as SpeechVariantDetection.Rejected).reason

    private fun tinyRepoFiles(): List<SpeechRemoteFile> = listOf(
        file(".gitattributes", 1_691),
        file("test_wavs/0.wav", 212_044),
        file("tiny.en-decoder.int8.onnx", 89_853_865),
        file("tiny.en-decoder.onnx", 114_504_265),
        file("tiny.en-encoder.int8.onnx", 12_937_772),
        file("tiny.en-encoder.onnx", 37_647_080),
        file("tiny.en-tokens.txt", 835_554),
    )

    @Test
    fun `a real sherpa listing yields both precision variants and never picks one`() {
        val variants = detected(tinyRepoFiles())

        assertEquals(2, variants.size)
        assertEquals(listOf("int8", null), variants.map { it.precision })
        assertTrue(variants.all { it.fileCount == 3 })
        assertEquals("tiny.en", variants[0].baseName)
        assertTrue(variants.all { it.installable })
        // Every variant keeps the shared vocabulary file, whichever precision it belongs to.
        assertTrue(variants.all { it.fileFor(SpeechFileRole.TOKENS)?.fileName == "tiny.en-tokens.txt" })
        // The order is deterministic: the smaller set comes first.
        assertEquals("int8", variants[0].precision)
        assertTrue(variants[0].totalBytes < variants[1].totalBytes)
    }

    @Test
    fun `every variant carries its encoder and decoder, not a mixed pair`() {
        val variants = detected(tinyRepoFiles())
        val int8 = variants.first { it.precision == "int8" }
        val fp32 = variants.first { it.precision == null }

        assertEquals("tiny.en-encoder.int8.onnx", int8.fileFor(SpeechFileRole.ENCODER)?.fileName)
        assertEquals("tiny.en-decoder.int8.onnx", int8.fileFor(SpeechFileRole.DECODER)?.fileName)
        assertEquals("tiny.en-encoder.onnx", fp32.fileFor(SpeechFileRole.ENCODER)?.fileName)
        assertEquals("tiny.en-decoder.onnx", fp32.fileFor(SpeechFileRole.DECODER)?.fileName)
        assertEquals(
            12_937_772L + 89_853_865L + 835_554L,
            int8.totalBytes,
        )
    }

    @Test
    fun `two model families are grouped by base name`() {
        val variants = detected(
            listOf(
                file("tiny.en-encoder.int8.onnx"),
                file("tiny.en-decoder.int8.onnx"),
                file("tiny.en-tokens.txt"),
                file("small-encoder.int8.onnx"),
                file("small-decoder.int8.onnx"),
                file("small-tokens.txt"),
            ),
        )

        assertEquals(2, variants.size)
        assertEquals(setOf("tiny.en", "small"), variants.map { it.baseName }.toSet())
        val small = variants.first { it.baseName == "small" }
        assertEquals("small-tokens.txt", small.fileFor(SpeechFileRole.TOKENS)?.fileName)
        val tiny = variants.first { it.baseName == "tiny.en" }
        assertEquals("tiny.en-tokens.txt", tiny.fileFor(SpeechFileRole.TOKENS)?.fileName)
    }

    @Test
    fun `one unprefixed vocabulary file serves every variant`() {
        val variants = detected(
            listOf(
                file("encoder.int8.onnx"),
                file("decoder.int8.onnx"),
                file("tokens.txt"),
            ),
        )

        assertEquals(1, variants.size)
        assertEquals("", variants[0].baseName)
        assertEquals("int8", variants[0].precision)
        assertEquals("tokens.txt", variants[0].fileFor(SpeechFileRole.TOKENS)?.fileName)
        assertEquals("whisper-int8", variants[0].id)
    }

    @Test
    fun `a missing role is named exactly`() {
        assertEquals(
            SpeechReasons.SOURCE_MISSING_TOKENS,
            reason(listOf(file("tiny.en-encoder.int8.onnx"), file("tiny.en-decoder.int8.onnx"))),
        )
        assertEquals(
            SpeechReasons.SOURCE_MISSING_ENCODER,
            reason(listOf(file("tiny.en-decoder.int8.onnx"), file("tiny.en-tokens.txt"))),
        )
        assertEquals(
            SpeechReasons.SOURCE_MISSING_DECODER,
            reason(listOf(file("tiny.en-encoder.int8.onnx"), file("tiny.en-tokens.txt"))),
        )
    }

    @Test
    fun `encoder and decoder that do not share a precision are mixed, not missing`() {
        val result = reason(
            listOf(
                file("tiny.en-encoder.int8.onnx"),
                file("tiny.en-decoder.onnx"),
                file("tiny.en-tokens.txt"),
            ),
        )

        assertEquals(SpeechReasons.SOURCE_MIXED_PRECISION, result)
    }

    @Test
    fun `two files for one role are refused instead of guessed`() {
        // The same role file published twice in two directories is still one ambiguous role: the
        // rule refuses to choose which encoder is the model.
        val result = reason(
            listOf(
                file("a/tiny.en-encoder.int8.onnx"),
                file("b/tiny.en-encoder.int8.onnx"),
                file("tiny.en-decoder.int8.onnx"),
                file("tiny.en-tokens.txt"),
            ),
        )

        assertEquals(SpeechReasons.SOURCE_DUPLICATE_ROLE, result)
    }

    @Test
    fun `unrelated onnx files are not a whisper set`() {
        val result = reason(
            listOf(
                file("silero_vad.onnx"),
                file("README.md"),
                file("config.json"),
            ),
        )

        assertEquals(SpeechReasons.SOURCE_NO_WHISPER_FILES, result)
    }

    @Test
    fun `empty and unreadable listings are refused`() {
        assertEquals(SpeechReasons.SOURCE_EMPTY, reason(emptyList()))
    }

    @Test
    fun `a joiner is included when the source publishes one`() {
        val variants = detected(
            listOf(
                file("model-encoder.int8.onnx"),
                file("model-decoder.int8.onnx"),
                file("model-joiner.int8.onnx"),
                file("model-tokens.txt"),
            ),
        )

        assertEquals(1, variants.size)
        assertEquals(4, variants[0].fileCount)
        assertEquals(
            listOf("encoder", "decoder", "joiner", "tokens"),
            variants[0].files.map { it.fileName.substringAfter("model-").substringBefore('.') },
        )
    }

    @Test
    fun `an oversized variant is returned with an honest reason instead of vanishing`() {
        val variants = detected(
            listOf(
                file("big-encoder.int8.onnx", SpeechLimits.MAX_MODEL_FILE_BYTES + 1),
                file("big-decoder.int8.onnx"),
                file("big-tokens.txt"),
                file("tiny-encoder.int8.onnx"),
                file("tiny-decoder.int8.onnx"),
                file("tiny-tokens.txt"),
            ),
        )

        assertEquals(2, variants.size)
        val big = variants.first { it.baseName == "big" }
        assertEquals(SpeechReasons.SOURCE_TOO_LARGE, big.rejection)
        assertFalse(big.installable)
        val tiny = variants.first { it.baseName == "tiny" }
        assertTrue(tiny.installable)
        assertNull(tiny.rejection)
    }

    @Test
    fun `a vocabulary is never borrowed across model families`() {
        val variants = detected(
            listOf(
                file("tiny.en-encoder.int8.onnx"),
                file("tiny.en-decoder.int8.onnx"),
                file("tiny.en-tokens.txt"),
                file("small-encoder.int8.onnx"),
                file("small-decoder.int8.onnx"),
            ),
        )

        assertEquals(1, variants.size)
        assertEquals("tiny.en", variants[0].baseName)
    }

    @Test
    fun `vocabularies that match no variant are refused as ambiguous`() {
        val result = reason(
            listOf(
                file("encoder.int8.onnx"),
                file("decoder.int8.onnx"),
                file("alpha-tokens.txt"),
                file("beta-tokens.txt"),
            ),
        )

        assertEquals(SpeechReasons.SOURCE_AMBIGUOUS_TOKENS, result)
    }

    @Test
    fun `size labels round like the installed model row`() {
        val variants = detected(
            listOf(
                file("model-encoder.int8.onnx", 1_048_576L),
                file("model-decoder.int8.onnx", 0L),
                file("model-tokens.txt", 0L),
            ),
        )

        assertEquals("1.0 MiB", variants[0].totalSizeLabel)
    }
}
