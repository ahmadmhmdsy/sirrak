package app.sirrak.engine.ocr.nano

/**
 * A single-channel 8-bit page: the Nano pipeline works on the same grey page the reference
 * implementation does (PIL "L"), so box coordinates and ink masks match it one to one.
 *
 * Pure Kotlin over an [IntArray] on purpose: every geometric step below is unit-tested on the
 * JVM, and the Android Bitmap decode is the only device-only piece.
 */
internal class NanoGrayPage(val width: Int, val height: Int, val pixels: IntArray) {

    init {
        require(pixels.size == width * height) { "pixel buffer is not width*height" }
    }

    operator fun get(x: Int, y: Int): Int = pixels[y * width + x]

    fun copy(): NanoGrayPage = NanoGrayPage(width, height, pixels.copyOf())

    fun inverted(): NanoGrayPage = NanoGrayPage(width, height, IntArray(pixels.size) { 255 - pixels[it] })

    /** True median grey level (numpy's np.median semantics, including the mean of two middles). */
    fun median(): Double {
        val histogram = histogram(pixels)
        val target = (pixels.size - 1) / 2
        var seen = 0
        var first = -1
        for (value in 0..255) {
            seen += histogram[value]
            if (first < 0 && seen > target) first = value
            if (pixels.size % 2 == 0) {
                if (seen > target + 1) return (first + value) / 2.0
            } else if (first >= 0) {
                return first.toDouble()
            }
        }
        return first.toDouble()
    }

    /** Otsu threshold over the whole page (the value, not the mask). */
    fun otsu(): Int = otsu(histogram(pixels), pixels.size)

    /**
     * cv2.INTER_AREA for a downscale, bilinear otherwise: box interiors keep their mean ink and
     * thin strokes do not alias away, which is what the detector's 1024px input needs.
     */
    fun resized(targetWidth: Int, targetHeight: Int): NanoGrayPage {
        require(targetWidth > 0 && targetHeight > 0) { "resize target must be positive" }
        if (targetWidth == width && targetHeight == height) return this
        val scaleX = width.toDouble() / targetWidth
        val scaleY = height.toDouble() / targetHeight
        return if (scaleX >= 1.0 && scaleY >= 1.0) resizedArea(targetWidth, targetHeight, scaleX, scaleY)
        else resizedBilinear(targetWidth, targetHeight)
    }

    private fun resizedArea(targetWidth: Int, targetHeight: Int, scaleX: Double, scaleY: Double): NanoGrayPage {
        val out = IntArray(targetWidth * targetHeight)
        for (ty in 0 until targetHeight) {
            val sourceTop = ty * scaleY
            val sourceBottom = (ty + 1) * scaleY
            val yFirst = sourceTop.toInt().coerceIn(0, height - 1)
            val yLast = (sourceBottom.toInt() + if (sourceBottom > sourceBottom.toInt().toDouble()) 0 else -1).coerceIn(0, height - 1)
            for (tx in 0 until targetWidth) {
                val sourceLeft = tx * scaleX
                val sourceRight = (tx + 1) * scaleX
                var sum = 0.0
                var weight = 0.0
                for (sy in yFirst..yLast) {
                    val overlapY = (minOf(sourceBottom, (sy + 1).toDouble()) - maxOf(sourceTop, sy.toDouble())).coerceAtLeast(0.0)
                    if (overlapY <= 0.0) continue
                    val rowOffset = sy * width
                    for (sx in sourceLeft.toInt()..(sourceRight.toInt() + 1).coerceAtMost(width - 1)) {
                        val overlapX = (minOf(sourceRight, (sx + 1).toDouble()) - maxOf(sourceLeft, sx.toDouble())).coerceAtLeast(0.0)
                        if (overlapX <= 0.0) continue
                        val w = overlapX * overlapY
                        sum += pixels[rowOffset + sx] * w
                        weight += w
                    }
                }
                out[ty * targetWidth + tx] = if (weight <= 0.0) 255 else (sum / weight + 0.5).toInt().coerceIn(0, 255)
            }
        }
        return NanoGrayPage(targetWidth, targetHeight, out)
    }

    private fun resizedBilinear(targetWidth: Int, targetHeight: Int): NanoGrayPage {
        val out = IntArray(targetWidth * targetHeight)
        val scaleX = width.toDouble() / targetWidth
        val scaleY = height.toDouble() / targetHeight
        for (ty in 0 until targetHeight) {
            val sourceY = ((ty + 0.5) * scaleY - 0.5).coerceIn(0.0, (height - 1).toDouble())
            val y0 = sourceY.toInt()
            val y1 = (y0 + 1).coerceAtMost(height - 1)
            val fy = sourceY - y0
            for (tx in 0 until targetWidth) {
                val sourceX = ((tx + 0.5) * scaleX - 0.5).coerceIn(0.0, (width - 1).toDouble())
                val x0 = sourceX.toInt()
                val x1 = (x0 + 1).coerceAtMost(width - 1)
                val fx = sourceX - x0
                val top = pixels[y0 * width + x0] * (1.0 - fx) + pixels[y0 * width + x1] * fx
                val bottom = pixels[y1 * width + x0] * (1.0 - fx) + pixels[y1 * width + x1] * fx
                out[ty * targetWidth + tx] = (top * (1.0 - fy) + bottom * fy + 0.5).toInt().coerceIn(0, 255)
            }
        }
        return NanoGrayPage(targetWidth, targetHeight, out)
    }

    /** Crops to [left]..[right)x[top]..[bottom) with the rectangle clipped to the page. */
    fun crop(left: Int, top: Int, right: Int, bottom: Int): NanoGrayPage {
        val x0 = left.coerceIn(0, width)
        val y0 = top.coerceIn(0, height)
        val x1 = right.coerceIn(x0, width)
        val y1 = bottom.coerceIn(y0, height)
        val w = x1 - x0
        val h = y1 - y0
        val out = IntArray(w * h)
        for (y in 0 until h) System.arraycopy(pixels, (y0 + y) * width + x0, out, y * w, w)
        return NanoGrayPage(w, h, out)
    }

    /** Rows below [top] appended at the page width, filled with [fill] (reference pad for strips). */
    fun paddedBottom(extraRows: Int, fill: Int): NanoGrayPage {
        val out = IntArray(width * (height + extraRows)) { fill }
        System.arraycopy(pixels, 0, out, 0, pixels.size)
        return NanoGrayPage(width, height + extraRows, out)
    }

    fun paddedRight(extraColumns: Int, fill: Int): NanoGrayPage {
        val out = IntArray((width + extraColumns) * height) { fill }
        for (y in 0 until height) {
            System.arraycopy(pixels, y * width, out, y * (width + extraColumns), width)
        }
        return NanoGrayPage(width + extraColumns, height, out)
    }

    /** Ink mask by Otsu: true where the pixel is at or below the threshold (THRESH_BINARY_INV). */
    fun inkMask(): BooleanArray {
        val threshold = otsu()
        return BooleanArray(pixels.size) { pixels[it] <= threshold }
    }

    companion object {

        fun histogram(pixels: IntArray): IntArray {
            val histogram = IntArray(256)
            for (pixel in pixels) histogram[pixel.coerceIn(0, 255)]++
            return histogram
        }

        /** Global Otsu threshold from a 256-bin histogram. */
        fun otsu(histogram: IntArray, total: Int): Int {
            if (total <= 0) return 127
            var sum = 0.0
            for (value in 0..255) sum += value.toDouble() * histogram[value]
            var sumBackground = 0.0
            var weightBackground = 0
            var best = 0.0
            var threshold = 127
            for (value in 0..255) {
                weightBackground += histogram[value]
                if (weightBackground == 0) continue
                val weightForeground = total - weightBackground
                if (weightForeground == 0) break
                sumBackground += value.toDouble() * histogram[value]
                val meanBackground = sumBackground / weightBackground
                val meanForeground = (sum - sumBackground) / weightForeground
                val between = weightBackground.toDouble() * weightForeground * (meanBackground - meanForeground) * (meanBackground - meanForeground)
                if (between > best) {
                    best = between
                    threshold = value
                }
            }
            return threshold
        }
    }
}
