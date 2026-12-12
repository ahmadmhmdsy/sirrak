package app.sirrak.engine.ocr.nano

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class NanoGrayPageTest {

    @Test
    fun areaResizeAveragesWholeSourcePixels() {
        val pixels = intArrayOf(
            0, 10, 20, 30,
            40, 50, 60, 70,
            80, 90, 100, 110,
            120, 130, 140, 150,
        )
        val page = NanoGrayPage(4, 4, pixels)
        val half = page.resized(2, 2)
        assertArrayEquals(intArrayOf(25, 45, 105, 125), half.pixels)
    }

    @Test
    fun medianUsesNumpySemanticsForEvenSizes() {
        val page = NanoGrayPage(2, 2, intArrayOf(0, 0, 255, 255))
        assertEquals(127.5, page.median(), 0.001)
        val odd = NanoGrayPage(3, 1, intArrayOf(0, 128, 255))
        assertEquals(128.0, odd.median(), 0.001)
    }

    @Test
    fun otsuSplitsABimodalPage() {
        val page = NanoGrayPage(10, 10, IntArray(100) { if (it % 2 == 0) 10 else 240 })
        val threshold = page.otsu()
        assertEquals(true, threshold in 10 until 240)
    }

    @Test
    fun invertFlipsEverySample() {
        val page = NanoGrayPage(2, 1, intArrayOf(0, 255))
        assertArrayEquals(intArrayOf(255, 0), page.inverted().pixels)
    }

    @Test
    fun cropClipsToThePageAndPadExtendsIt() {
        val page = NanoGrayPage(3, 2, intArrayOf(1, 2, 3, 4, 5, 6))
        val crop = page.crop(1, 1, 5, 5)
        assertEquals(2, crop.width)
        assertEquals(1, crop.height)
        assertArrayEquals(intArrayOf(5, 6), crop.pixels)
        val padded = page.paddedRight(1, 255).paddedBottom(1, 7)
        assertEquals(4, padded.width)
        assertEquals(3, padded.height)
        assertEquals(255, padded[3, 0])
        assertEquals(7, padded[0, 2])
    }

    @Test
    fun resizeUpscalesWithBilinearInterpolation() {
        val page = NanoGrayPage(2, 2, intArrayOf(0, 100, 200, 255))
        val doubled = page.resized(4, 4)
        assertEquals(4, doubled.width)
        assertEquals(4, doubled.height)
        assertEquals(0, doubled[0, 0])
        assertEquals(255, doubled[3, 3])
    }
}
