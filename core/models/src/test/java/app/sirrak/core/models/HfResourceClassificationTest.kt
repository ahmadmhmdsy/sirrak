package app.sirrak.core.models

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The classifier is the browser's honesty boundary: a declared task/tag can only ever be
 * "unverified", while a file name proves the container. These tests pin that ordering.
 */
class HfResourceClassificationTest {

    @Test
    fun `a GGUF file name proves the chat family and is verified`() {
        val result = HfResourceClassifier.classify(
            pipelineTag = null,
            tags = emptyList(),
            fileNames = listOf("README.md", "model-Q4_K_M.gguf"),
        )

        assertEquals(HfResourceKind.CHAT_GGUF, result.kind)
        assertEquals(HfResourceEvidence.FILE_NAME, result.evidence)
        assertTrue(result.verified)
    }

    @Test
    fun `a LiteRT file name proves the embeddings family when no GGUF exists`() {
        val result = HfResourceClassifier.classify(
            pipelineTag = "text-generation",
            tags = listOf("litertlm"),
            fileNames = listOf("model.litertlm", "tokenizer.model"),
        )

        assertEquals(HfResourceKind.EMBEDDINGS, result.kind)
        assertEquals(HfResourceEvidence.FILE_NAME, result.evidence)
        assertTrue(result.verified)
    }

    @Test
    fun `a mixed repo is judged by the container this build can import`() {
        val result = HfResourceClassifier.classify(
            pipelineTag = null,
            tags = emptyList(),
            fileNames = listOf("model.litertlm", "model.Q8_0.gguf"),
        )

        assertEquals(HfResourceKind.CHAT_GGUF, result.kind)
        assertTrue(result.verified)
    }

    @Test
    fun `a declared speech task classifies as speech but never as verified`() {
        val result = HfResourceClassifier.classify("automatic-speech-recognition", emptyList())

        assertEquals(HfResourceKind.SPEECH_RECOGNITION, result.kind)
        assertEquals(HfResourceEvidence.PIPELINE_TAG, result.evidence)
        assertFalse(result.verified)
    }

    @Test
    fun `embedding task ids classify as embeddings without a file read`() {
        listOf("feature-extraction", "sentence-similarity").forEach { task ->
            val result = HfResourceClassifier.classify(task, emptyList())
            assertEquals("task $task", HfResourceKind.EMBEDDINGS, result.kind)
            assertFalse(result.verified)
        }
    }

    @Test
    fun `generation task ids classify as the chat family without a file read`() {
        listOf("text-generation", "text2text-generation", "image-text-to-text").forEach { task ->
            val result = HfResourceClassifier.classify(task, emptyList())
            assertEquals("task $task", HfResourceKind.CHAT_GGUF, result.kind)
            assertEquals(HfResourceEvidence.PIPELINE_TAG, result.evidence)
            assertFalse("a declaration must never read as verified", result.verified)
        }
    }

    @Test
    fun `a declared task outranks a contradicting tag`() {
        val result = HfResourceClassifier.classify(
            pipelineTag = "automatic-speech-recognition",
            tags = listOf("gguf"),
        )

        assertEquals(HfResourceKind.SPEECH_RECOGNITION, result.kind)
        assertEquals(HfResourceEvidence.PIPELINE_TAG, result.evidence)
    }

    @Test
    fun `tags classify a repo when the task field is absent or unknown`() {
        val whisper = HfResourceClassifier.classify(null, listOf("whisper", "audio"))
        assertEquals(HfResourceKind.SPEECH_RECOGNITION, whisper.kind)
        assertEquals(HfResourceEvidence.REPO_TAG, whisper.evidence)
        assertFalse(whisper.verified)

        val sherpa = HfResourceClassifier.classify("", listOf("sherpa-onnx"))
        assertEquals(HfResourceKind.SPEECH_RECOGNITION, sherpa.kind)

        val litertlm = HfResourceClassifier.classify(null, listOf("litertlm", "text-generation"))
        assertEquals(HfResourceKind.EMBEDDINGS, litertlm.kind)
        assertEquals(HfResourceEvidence.REPO_TAG, litertlm.evidence)

        val gguf = HfResourceClassifier.classify(null, listOf("gguf", "qwen"))
        assertEquals(HfResourceKind.CHAT_GGUF, gguf.kind)
        assertFalse(gguf.verified)
    }

    @Test
    fun `speech tags outrank a gguf tag when only declarations exist`() {
        val result = HfResourceClassifier.classify(null, listOf("gguf", "whisper"))

        assertEquals(HfResourceKind.SPEECH_RECOGNITION, result.kind)
        assertEquals(HfResourceEvidence.REPO_TAG, result.evidence)
    }

    @Test
    fun `no usable evidence is an explicit unknown, not a guess`() {
        val result = HfResourceClassifier.classify(null, listOf("arxiv:1234", "en"), emptyList())

        assertNull(result.kind)
        assertEquals(HfResourceEvidence.NONE, result.evidence)
        assertFalse(result.verified)
    }

    @Test
    fun `case, spaces and directory paths are tolerated`() {
        val result = HfResourceClassifier.classify(
            pipelineTag = "  Automatic-Speech-Recognition  ",
            tags = emptyList(),
            fileNames = listOf("sub/  MODEL.GGUF  "),
        )

        // The container wins because it is the stronger evidence, even with a speech declaration.
        assertEquals(HfResourceKind.CHAT_GGUF, result.kind)
        assertTrue(result.verified)

        val litertlm = HfResourceClassifier.classify(null, emptyList(), listOf("sub/model.LITERTLM"))
        assertEquals(HfResourceKind.EMBEDDINGS, litertlm.kind)
        assertTrue(litertlm.verified)
    }
}
