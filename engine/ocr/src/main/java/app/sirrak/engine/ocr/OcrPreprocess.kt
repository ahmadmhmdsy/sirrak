package app.sirrak.engine.ocr

/**
 * The platform-neutral half of the OCR pipeline: the illumination flattening that made Tesseract
 * pass the Step Zero gates (docs/70 §2.1), plus the downscale rule that keeps a phone photo inside
 * the memory budget. Pure Kotlin over an ARGB IntArray, so the JVM tests cover the maths; the
 * Bitmap adapter and TessBaseAPI live in [TesseractOcrEngine] and are covered by the device test.
 */
object OcrPreprocess {

    /** Wide box blur (~97 px at the measured scale) that estimates the page illumination. */
    const val DEFAULT_BLUR_RADIUS = 48

    /**
     * Long side the engine works at. The Step Zero pages are 3508 px long and passed at full size;
     * a 12 MP phone photo is scaled down to this instead of being processed at 4000+ px.
     */
    const val DEFAULT_MAX_LONG_SIDE = 3500

    data class ImageSize(val width: Int, val height: Int)

    /** Scales [width] x [height] down so its long side is [maxLongSide]; never upscales. */
    fun fitWithin(width: Int, height: Int, maxLongSide: Int): ImageSize {
        require(width > 0 && height > 0) { "image size must be positive: ${width}x${height}" }
        require(maxLongSide > 0) { "maxLongSide must be positive: $maxLongSide" }
        val longSide = maxOf(width, height)
        if (longSide <= maxLongSide) return ImageSize(width, height)
        val scale = maxLongSide.toDouble() / longSide
        return ImageSize(
            width = (width * scale).toInt().coerceAtLeast(1),
            height = (height * scale).toInt().coerceAtLeast(1),
        )
    }

    /**
     * Divides a greyscale page by a wide box-blurred copy of itself (the prototype's "illum" step):
     * a photographed page's illumination gradient is removed without binarising, so Tesseract's own
     * thresholding keeps the thin Arabic strokes. Returns **opaque grey ARGB** pixels.
     *
     * [argb] is used as the output buffer so peak memory stays at two full-page arrays; callers that
     * still need the original colours must copy it first. Throws [IllegalArgumentException] for a
     * mismatched size or a non-positive radius, and lets [OutOfMemoryError] propagate for the engine
     * to translate into its named failure.
     */
    fun flattenIllumination(
        argb: IntArray,
        width: Int,
        height: Int,
        radius: Int = DEFAULT_BLUR_RADIUS,
    ): IntArray {
        require(width > 0 && height > 0) { "image size must be positive: ${width}x${height}" }
        require(argb.size == width * height) { "argb size ${argb.size} != ${width}x${height}" }
        require(radius > 0) { "radius must be positive: $radius" }
        val pixels = width * height
        val window = 2 * radius + 1
        for (index in 0 until pixels) argb[index] = greyscaleValue(argb[index])
        val horizontal = ShortArray(pixels)
        for (y in 0 until height) {
            val row = y * width
            var sum = 0
            for (x in -radius..radius) sum += argb[row + x.coerceIn(0, width - 1)]
            for (x in 0 until width) {
                horizontal[row + x] = (sum / window).toShort()
                sum -= argb[row + (x - radius).coerceIn(0, width - 1)]
                sum += argb[row + (x + radius + 1).coerceIn(0, width - 1)]
            }
        }
        val background = ShortArray(height)
        for (x in 0 until width) {
            var sum = 0
            for (y in -radius..radius) sum += horizontal[y.coerceIn(0, height - 1) * width + x]
            for (y in 0 until height) {
                background[y] = (sum / window).toShort()
                sum -= horizontal[(y - radius).coerceIn(0, height - 1) * width + x]
                sum += horizontal[(y + radius + 1).coerceIn(0, height - 1) * width + x]
            }
            for (y in 0 until height) {
                val index = y * width + x
                val grey = argb[index]
                val backgroundValue = background[y].toInt().coerceAtLeast(1)
                val value = (grey * 255 / backgroundValue).coerceIn(0, 255)
                argb[index] = (0xFF shl 24) or (value shl 16) or (value shl 8) or value
            }
        }
        return argb
    }

    /** Rec. 601 luma plus an opaque alpha, i.e. the grey the pipeline uses for one source pixel. */
    internal fun greyscaleValue(argb: Int): Int {
        val red = (argb shr 16) and 0xFF
        val green = (argb shr 8) and 0xFF
        val blue = argb and 0xFF
        return (red * 299 + green * 587 + blue * 114) / 1000
    }
}
