package app.sirrak.engine.ocr.nano

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Line recognition preprocessing and CTC decoding for Nano.
 *
 * Port of the reference recognizer (recognizer.py Ours, ONNX path): each box crop is stretched to
 * 32px, padded to a multiple of 4 columns with white, batched with its page neighbours, and the
 * network's frame logits are collapsed with CTC (blank 0, repeats collapsed). The model reads the
 * line on a horizontally flipped image, so the collapsed tokens are reversed and passed through
 * [NanoVocab.decode], which restores logical order including left-to-right runs (digits, Latin).
 */
internal object NanoRecognizer {

    /** Line height the recogniser was trained on. */
    const val LINE_HEIGHT = 32

    private const val MIN_LINE_WIDTH = 8

    /** One batched recogniser input: [count] lines of [LINE_HEIGHT] rows, padded to [width] columns. */
    class Batch(val ink: FloatArray, val count: Int, val width: Int, val widths: IntArray)

    /** Resizes, pads and packs [crops] into one model input. */
    fun batch(crops: List<NanoGrayPage>): Batch {
        require(crops.isNotEmpty()) { "cannot recognise an empty batch" }
        val resized = ArrayList<NanoGrayPage>(crops.size)
        for (crop in crops) {
            require(crop.height > 0) { "crop has no height" }
            val targetWidth = max(MIN_LINE_WIDTH, (crop.width * LINE_HEIGHT.toDouble() / crop.height).roundToInt())
            resized.add(crop.resized(targetWidth, LINE_HEIGHT))
        }
        var width = resized.maxOf { it.width }
        width += (4 - width % 4) % 4
        val ink = FloatArray(resized.size * LINE_HEIGHT * width)
        val widths = IntArray(resized.size)
        for (index in resized.indices) {
            val line = resized[index]
            widths[index] = line.width
            val offset = index * LINE_HEIGHT * width
            for (y in 0 until LINE_HEIGHT) {
                for (x in 0 until line.width) {
                    ink[offset + y * width + x] = (255 - line[x, y]) / 255.0f
                }
            }
        }
        return Batch(ink, resized.size, width, widths)
    }

    /**
     * Collapses the [Batch]'s flat logits into one string per line.
     *
     * [logits] is [count][width/2][vocab.size], the recogniser output. Frames past a line's own
     * width (the padding) are ignored, exactly like the reference's `row[:w // 2]`.
     */
    fun decode(logits: FloatArray, batch: Batch, vocab: NanoVocab): List<String> {
        val frames = batch.width / 2
        val classes = vocab.size
        require(logits.size == batch.count * frames * classes) {
            "recogniser output has " + logits.size + " values, expected " + (batch.count * frames * classes)
        }
        val out = ArrayList<String>(batch.count)
        for (line in 0 until batch.count) {
            val lineFrames = min(frames, batch.widths[line] / 2)
            val ids = ArrayList<Int>(lineFrames)
            var last = 0
            for (frame in 0 until lineFrames) {
                val offset = (line * frames + frame) * classes
                var best = 0
                var bestLogit = logits[offset]
                for (token in 1 until classes) {
                    val logit = logits[offset + token]
                    if (logit > bestLogit) {
                        bestLogit = logit
                        best = token
                    }
                }
                if (best != 0 && best != last) ids.add(best)
                last = best
            }
            ids.reverse()
            out.add(vocab.decode(ids.toIntArray()))
        }
        return out
    }
}
