package app.sirrak.engine.ocr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * The illumination flattening is the preprocessing step the Step Zero device test measured; these
 * tests pin its contract (opaque grey output, background normalisation, thin strokes staying dark)
 * without needing Android.
 */
class OcrPreprocessTest {

    @Test
    fun lumaFollowsRec601() {
        assertEquals(76, OcrPreprocess.greyscaleValue(0xFFFF0000.toInt()))
        assertEquals(149, OcrPreprocess.greyscaleValue(0xFF00FF00.toInt()))
        assertEquals(29, OcrPreprocess.greyscaleValue(0xFF0000FF.toInt()))
        assertEquals(255, OcrPreprocess.greyscaleValue(0xFFFFFFFF.toInt()))
        assertEquals(0, OcrPreprocess.greyscaleValue(0xFF000000.toInt()))
    }

    @Test
    fun uniformPageBecomesOpaqueWhite() {
        val pixels = page(20, 10) { 128 }
        val flattened = OcrPreprocess.flattenIllumination(pixels, 20, 10, radius = 4)
        assertSame("the input buffer is reused as the output", pixels, flattened)
        flattenToArgb(flattened).forEachIndexed { index, value ->
            assertEquals("pixel $index red", 255, (value shr 16) and 0xFF)
            assertEquals("pixel $index green", 255, (value shr 8) and 0xFF)
            assertEquals("pixel $index blue", 255, value and 0xFF)
            assertEquals("pixel $index alpha", 255, (value ushr 24) and 0xFF)
        }
    }

    @Test
    fun uniformBlackStaysBlack() {
        val pixels = page(8, 8) { 0 }
        val flattened = OcrPreprocess.flattenIllumination(pixels, 8, 8, radius = 2)
        flattenToArgb(flattened).forEach { value ->
            assertEquals(0, value and 0xFF)
            assertEquals(255, (value ushr 24) and 0xFF)
        }
    }

    @Test
    fun illuminationGradientIsFlattenedTowardsWhite() {
        val width = 400
        val height = 60
        val pixels = page(width, height) { x -> 40 + (x * 180) / (width - 1) }
        val flattened = OcrPreprocess.flattenIllumination(pixels, width, height, radius = 16)
        flattenToArgb(flattened).forEachIndexed { index, value ->
            val grey = value and 0xFF
            assertTrue("pixel $index after flattening was $grey, expected a light page", grey > 200)
        }
    }

    @Test
    fun thinDarkStrokeStaysDarkOnALightPage() {
        val width = 240
        val height = 80
        val strokeStart = 100
        val strokeEnd = 108
        val pixels = page(width, height) { x -> if (x in strokeStart until strokeEnd) 40 else 230 }
        val flattened = OcrPreprocess.flattenIllumination(pixels, width, height, radius = 16)
        val values = flattenToArgb(flattened)
        val stroke = (height / 2) * width + (strokeStart + strokeEnd) / 2
        val background = (height / 2) * width + 20
        assertTrue("stroke pixel = " + (values[stroke] and 0xFF), (values[stroke] and 0xFF) < 120)
        assertTrue("background pixel = " + (values[background] and 0xFF), (values[background] and 0xFF) > 240)
    }

    @Test
    fun tinyPagesDoNotThrow() {
        val one = IntArray(1) { 0xFF808080.toInt() }
        val flattened = OcrPreprocess.flattenIllumination(one, 1, 1, radius = 48)
        assertEquals(255, flattened[0] and 0xFF)
        val row = IntArray(5) { 0xFF404040.toInt() }
        OcrPreprocess.flattenIllumination(row, 5, 1, radius = 48)
    }

    @Test
    fun radiusLargerThanThePageStillNormalises() {
        val pixels = page(3, 3) { 200 }
        val flattened = OcrPreprocess.flattenIllumination(pixels, 3, 3, radius = 100)
        flattenToArgb(flattened).forEach { assertEquals(255, it and 0xFF) }
    }

    @Test
    fun invalidArgumentsAreRejected() {
        assertThrowsIllegalArgument { OcrPreprocess.flattenIllumination(IntArray(3), 2, 2, 1) }
        assertThrowsIllegalArgument { OcrPreprocess.flattenIllumination(IntArray(4), 2, 2, 0) }
        assertThrowsIllegalArgument { OcrPreprocess.flattenIllumination(IntArray(0), 0, 0, 1) }
        assertThrowsIllegalArgument { OcrPreprocess.fitWithin(0, 10, 100) }
        assertThrowsIllegalArgument { OcrPreprocess.fitWithin(10, 10, 0) }
    }

    @Test
    fun fitWithinScalesTheLongSideAndNeverUpscales() {
        assertEquals(OcrPreprocess.ImageSize(3500, 2625), OcrPreprocess.fitWithin(4000, 3000, 3500))
        assertEquals(OcrPreprocess.ImageSize(2625, 3500), OcrPreprocess.fitWithin(3000, 4000, 3500))
        assertEquals(OcrPreprocess.ImageSize(800, 600), OcrPreprocess.fitWithin(800, 600, 3500))
        assertEquals(OcrPreprocess.ImageSize(3500, 3500), OcrPreprocess.fitWithin(3500, 3500, 3500))
        val tall = OcrPreprocess.fitWithin(1, 5000, 3500)
        assertEquals(3500, tall.height)
        assertEquals(1, tall.width)
    }

    @Test
    fun matchesTheStepZeroPrototypePixelForPixel() {
        val width = 160
        val height = 90
        val random = java.util.Random(2026L)
        val source = IntArray(width * height) {
            val grey = 60 + random.nextInt(160)
            (0xFF shl 24) or (grey shl 16) or (grey shl 8) or grey
        }
        val expected = referenceFlatten(source.copyOf(), width, height, radius = 8)
        val actual = OcrPreprocess.flattenIllumination(source.copyOf(), width, height, radius = 8)
        for (index in expected.indices) {
            assertEquals("pixel $index", expected[index], actual[index])
        }
    }

    /**
     * The straightforward Int-array implementation the Step Zero device test ran (docs/70 §4). The
     * shipped engine uses ShortArray buffers to bound peak memory; this test proves the optimisation
     * did not change a single pixel of the measured pipeline.
     */
    private fun referenceFlatten(pixels: IntArray, width: Int, height: Int, radius: Int): IntArray {
        val grey = IntArray(pixels.size) { OcrPreprocess.greyscaleValue(pixels[it]) }
        val horizontal = IntArray(grey.size)
        val window = 2 * radius + 1
        for (y in 0 until height) {
            val row = y * width
            var sum = 0
            for (x in -radius..radius) sum += grey[row + x.coerceIn(0, width - 1)]
            for (x in 0 until width) {
                horizontal[row + x] = sum / window
                sum -= grey[row + (x - radius).coerceIn(0, width - 1)]
                sum += grey[row + (x + radius + 1).coerceIn(0, width - 1)]
            }
        }
        val background = IntArray(grey.size)
        for (x in 0 until width) {
            var sum = 0
            for (y in -radius..radius) sum += horizontal[y.coerceIn(0, height - 1) * width + x]
            for (y in 0 until height) {
                background[y * width + x] = sum / window
                sum -= horizontal[(y - radius).coerceIn(0, height - 1) * width + x]
                sum += horizontal[(y + radius + 1).coerceIn(0, height - 1) * width + x]
            }
        }
        return IntArray(pixels.size) { index ->
            val backgroundValue = background[index].coerceAtLeast(1)
            val value = (grey[index] * 255 / backgroundValue).coerceIn(0, 255)
            (0xFF shl 24) or (value shl 16) or (value shl 8) or value
        }
    }

    private fun page(width: Int, height: Int, value: (x: Int) -> Int): IntArray =
        IntArray(width * height) { index ->
            val grey = value(index % width)
            (0xFF shl 24) or (grey shl 16) or (grey shl 8) or grey
        }

    private fun flattenToArgb(pixels: IntArray): IntArray = pixels

    private inline fun assertThrowsIllegalArgument(block: () -> Unit) {
        try {
            block()
            fail("expected IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
            // expected
        }
    }
}
