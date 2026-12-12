package app.sirrak.engine.ocr.nano

import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The Nano page detector's geometry: preprocess a page to the model input, then turn its two
 * probability maps into text-line boxes.
 *
 * Port of the reference OurDet post-processing (detector.py _grown, assign="max", the frozen
 * v0.1 path): threshold core + full maps, drop weak/tiny cores, grow every core through the
 * text mask, then bound the grown core and group boxes into rows. Every step is unit-tested
 * against a synthetic probability map; only the model session lives outside this file.
 */
internal object NanoDetector {

    /** Page height the detector consumes; 1024 is the reference IN_H. */
    const val INPUT_HEIGHT = 1024

    private const val THRESHOLD = 0.5f
    private const val THRESHOLD_FULL = 0.5f
    private const val CONFIDENCE = 0.8f
    private const val MIN_HEIGHT = 0.5f
    private const val MIN_WIDTH = 1.0f

    /** Ink tensor for one page plus the scale the output maps back through. */
    class Input(val ink: FloatArray, val height: Int, val width: Int, val ratio: Double)

    fun input(page: NanoGrayPage): Input {
        var gray = page
        var sourceHeight = page.height
        if (page.width > 1.4 * sourceHeight) {
            // Wide strips (a single line photographed alone): pad below to a page-like aspect so
            // the page keeps a page-like scale instead of blowing one line up to 1024px tall.
            val targetHeight = ceil(page.width / 1.4).toInt()
            gray = page.paddedBottom(max(0, targetHeight - sourceHeight), page.median().toInt().coerceIn(0, 255))
            sourceHeight = gray.height
        }
        val ratio = INPUT_HEIGHT.toDouble() / sourceHeight
        val width = max(16, (page.width * ratio).roundToInt())
        val scaled = gray.resized(width, INPUT_HEIGHT)
        val padHeight = (16 - scaled.height % 16) % 16
        val padWidth = (16 - scaled.width % 16) % 16
        val padded = if (padWidth > 0) scaled.paddedRight(padWidth, 255) else scaled
        val both = if (padHeight > 0) padded.paddedBottom(padHeight, 255) else padded
        val ink = FloatArray(both.pixels.size) { (255 - both.pixels[it]) / 255.0f }
        return Input(ink, both.height, both.width, ratio)
    }

    /**
     * Boxes grouped into rows, top to bottom and right to left, in page pixel coordinates.
     *
     * [logits] is the model's [2][outHeight][outWidth] class logits, flattened, for the input
     * [input]; [outHeight]/[outWidth] are half its height and width.
     */
    fun rowsFromLogits(
        logits: FloatArray,
        outHeight: Int,
        outWidth: Int,
        pageWidth: Int,
        pageHeight: Int,
        ratio: Double,
        input: Input,
    ): List<List<NanoBox>> {
        val mapSize = outHeight * outWidth
        require(logits.size >= 2 * mapSize) { "detector logits are smaller than two output maps" }
        require(outHeight * 2 == input.height && outWidth * 2 == input.width) {
            "detector output does not match the prepared input"
        }
        val core = FloatArray(mapSize) { sigmoid(logits[it]) }
        val full = FloatArray(mapSize) { sigmoid(logits[mapSize + it]) }
        val thresholded = BooleanArray(mapSize) { core[it] > THRESHOLD }
        val labels = connectedComponents(thresholded, outWidth, outHeight, core)
        val count = labels.count
        if (count > 1) {
            val mean = DoubleArray(count)
            for (label in 1 until count) mean[label] = labels.sums[label].toDouble() / max(1, labels.areas[label])
            val wideHeights = ArrayList<Int>()
            for (label in 1 until count) {
                if (labels.widths[label] > 4 * labels.heights[label]) wideHeights.add(labels.heights[label])
            }
            val median = median(wideHeights)
            val bad = BooleanArray(count)
            for (label in 1 until count) {
                bad[label] = mean[label] < CONFIDENCE || labels.heights[label] < MIN_HEIGHT * median
            }
            for (pixel in 0 until mapSize) {
                val label = labels.values[pixel]
                if (label > 0 && bad[label]) labels.values[pixel] = 0
            }
        }
        val textMask = BooleanArray(mapSize) { full[it] > THRESHOLD_FULL || labels.values[it] > 0 }
        grow(labels.values, textMask, outWidth, outHeight)
        val scale = 2.0 / ratio
        val boxes = ArrayList<NanoBox>()
        val minX = IntArray(count) { outWidth }
        val minY = IntArray(count) { outHeight }
        val maxX = IntArray(count) { -1 }
        val maxY = IntArray(count) { -1 }
        val pixels = IntArray(count)
        for (y in 0 until outHeight) {
            val rowOffset = y * outWidth
            for (x in 0 until outWidth) {
                val label = labels.values[rowOffset + x]
                if (label <= 0) continue
                pixels[label]++
                if (x < minX[label]) minX[label] = x
                if (x > maxX[label]) maxX[label] = x
                if (y < minY[label]) minY[label] = y
                if (y > maxY[label]) maxY[label] = y
            }
        }
        for (label in 1 until count) {
            if (pixels[label] < 3) continue
            val left = minX[label] * scale
            val right = (maxX[label] + 1) * scale
            val top = minY[label] * scale
            val bottom = (maxY[label] + 1) * scale
            val height = bottom - top
            if (right - left < MIN_WIDTH * height && height * (right - left) < 4 * scale * scale * 9) {
                continue
            }
            boxes.add(
                NanoBox(
                    left = max(0, left.toInt()),
                    top = max(0, top.toInt()),
                    right = min(pageWidth, right.toInt()),
                    bottom = min(pageHeight, bottom.toInt()),
                ),
            )
        }
        return NanoLayout.rowsOf(boxes)
    }

    private fun sigmoid(value: Float): Float = (1.0 / (1.0 + exp(-value.toDouble()))).toFloat()

    private fun median(values: List<Int>): Double {
        if (values.isEmpty()) return 0.0
        val sorted = values.sorted()
        val middle = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[middle].toDouble()
        else (sorted[middle - 1] + sorted[middle]) / 2.0
    }

    private class Components(
        val count: Int,
        val values: IntArray,
        val widths: IntArray,
        val heights: IntArray,
        val areas: IntArray,
        val sums: FloatArray,
    )

    /** 8-connected components of [mask]; label 0 is the background. */
    private fun connectedComponents(mask: BooleanArray, width: Int, height: Int, weights: FloatArray): Components {
        val labels = IntArray(mask.size)
        var count = 1
        val stack = IntArray(mask.size)
        for (start in mask.indices) {
            if (!mask[start] || labels[start] != 0) continue
            var top = 0
            stack[top++] = start
            labels[start] = count
            while (top > 0) {
                val current = stack[--top]
                val currentX = current % width
                val currentY = current / width
                for (deltaY in -1..1) {
                    val neighbourY = currentY + deltaY
                    if (neighbourY < 0 || neighbourY >= height) continue
                    for (deltaX in -1..1) {
                        val neighbourX = currentX + deltaX
                        if (neighbourX < 0 || neighbourX >= width) continue
                        val neighbour = neighbourY * width + neighbourX
                        if (!mask[neighbour] || labels[neighbour] != 0) continue
                        labels[neighbour] = count
                        stack[top++] = neighbour
                    }
                }
            }
            count++
        }
        val widths = IntArray(count)
        val heights = IntArray(count)
        val areas = IntArray(count)
        val sums = FloatArray(count)
        val minX = IntArray(count) { width }
        val minY = IntArray(count) { height }
        val maxX = IntArray(count) { -1 }
        val maxY = IntArray(count) { -1 }
        for (pixel in labels.indices) {
            val label = labels[pixel]
            if (label == 0) continue
            val x = pixel % width
            val y = pixel / width
            areas[label]++
            sums[label] += weights[pixel]
            if (x < minX[label]) minX[label] = x
            if (x > maxX[label]) maxX[label] = x
            if (y < minY[label]) minY[label] = y
            if (y > maxY[label]) maxY[label] = y
        }
        for (label in 1 until count) {
            widths[label] = maxX[label] - minX[label] + 1
            heights[label] = maxY[label] - minY[label] + 1
        }
        return Components(count, labels, widths, heights, areas, sums)
    }

    /** Grows core labels one pixel per pass into the text mask, keeping the highest label on ties. */
    private fun grow(labels: IntArray, textMask: BooleanArray, width: Int, height: Int) {
        val grown = IntArray(labels.size)
        for (pass in 0 until 64) {
            var added = false
            for (y in 0 until height) {
                val startY = max(0, y - 1)
                val endY = min(height - 1, y + 1)
                val rowOffset = y * width
                for (x in 0 until width) {
                    var best = 0
                    val startX = max(0, x - 1)
                    val endX = min(width - 1, x + 1)
                    for (neighbourY in startY..endY) {
                        val offset = neighbourY * width
                        for (neighbourX in startX..endX) {
                            val value = labels[offset + neighbourX]
                            if (value > best) best = value
                        }
                    }
                    grown[rowOffset + x] = best
                }
            }
            for (pixel in labels.indices) {
                if (labels[pixel] == 0 && textMask[pixel] && grown[pixel] > 0) {
                    labels[pixel] = grown[pixel]
                    added = true
                }
            }
            if (!added) break
        }
    }
}
