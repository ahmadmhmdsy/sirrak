package app.sirrak.engine.ocr.nano

import org.junit.Assert.assertEquals
import org.junit.Test

class NanoRecognizerTest {

    private fun gray(width: Int, height: Int, value: Int): NanoGrayPage =
        NanoGrayPage(width, height, IntArray(width * height) { value })

    @Test
    fun padsLinesToAFourMultiple() {
        val batch = NanoRecognizer.batch(listOf(gray(40, 20, 0), gray(10, 20, 255)))
        assertEquals(2, batch.count)
        assertEquals(64, batch.width)
        assertEquals(64, batch.widths[0])
        assertEquals(16, batch.widths[1])
        assertEquals(2 * 32 * 64, batch.ink.size)
        assertEquals(1.0f, batch.ink[0], 0.0001f)
    }

    @Test
    fun collapsesRepeatsAndBlanksThenReversesTheScan() {
        val vocab = NanoTestVocabulary.vocab()
        val batch = NanoRecognizer.Batch(
            ink = FloatArray(32 * 8),
            count = 1,
            width = 8,
            widths = intArrayOf(8),
        )
        val frames = 4
        val logits = FloatArray(batch.count * frames * vocab.size) { -5.0f }
        fun setFrame(frame: Int, token: Int) {
            logits[frame * vocab.size + token] = 5.0f
        }
        setFrame(0, NanoTestVocabulary.idOf('ب', 0))
        setFrame(1, NanoTestVocabulary.idOf('ب', 0))
        setFrame(2, 0)
        setFrame(3, NanoTestVocabulary.idOf('ا', 0))
        val texts = NanoRecognizer.decode(logits, batch, vocab)
        assertEquals(listOf("اب"), texts)
    }

    @Test
    fun ignoresPaddingFramesPastTheLineWidth() {
        val vocab = NanoTestVocabulary.vocab()
        val batch = NanoRecognizer.Batch(
            ink = FloatArray(32 * 8),
            count = 1,
            width = 8,
            widths = intArrayOf(4),
        )
        val frames = 4
        val logits = FloatArray(batch.count * frames * vocab.size) { -5.0f }
        logits[0 * vocab.size + NanoTestVocabulary.idOf('ا', 0)] = 5.0f
        logits[2 * vocab.size + NanoTestVocabulary.idOf('ج', 0)] = 5.0f
        logits[3 * vocab.size + NanoTestVocabulary.idOf('ج', 0)] = 5.0f
        val texts = NanoRecognizer.decode(logits, batch, vocab)
        assertEquals(listOf("ا"), texts)
    }

    @Test
    fun rejectsAnEmptyBatch() {
        var threw = false
        try {
            NanoRecognizer.batch(emptyList())
        } catch (expected: IllegalArgumentException) {
            threw = true
        }
        org.junit.Assert.assertTrue(threw)
    }
}
