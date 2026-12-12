package app.sirrak.engine.ocr.nano

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NanoDetectorTest {

    private fun emptyInput(height: Int, width: Int, ratio: Double): NanoDetector.Input =
        NanoDetector.Input(FloatArray(height * width), height, width, ratio)

    private fun logits(outWidth: Int, outHeight: Int): FloatArray =
        FloatArray(outWidth * outHeight * 2) { -3.0f }

    private fun setCore(
        map: FloatArray,
        outWidth: Int,
        outHeight: Int,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        logit: Float,
    ) {
        for (y in top..bottom) {
            for (x in left..right) {
                map[y * outWidth + x] = logit
            }
        }
    }

    private fun setFull(
        map: FloatArray,
        outWidth: Int,
        outHeight: Int,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        logit: Float,
    ) {
        val offset = outWidth * outHeight
        for (y in top..bottom) {
            for (x in left..right) {
                map[offset + y * outWidth + x] = logit
            }
        }
    }

    @Test
    fun detectsOneLineAtTheRightScale() {
        val outWidth = 40
        val outHeight = 20
        val map = logits(outWidth, outHeight)
        setCore(map, outWidth, outHeight, 5, 4, 14, 6, 3.0f)
        val rows = NanoDetector.rowsFromLogits(
            logits = map,
            outHeight = outHeight,
            outWidth = outWidth,
            pageWidth = 200,
            pageHeight = 100,
            ratio = 1.0,
            input = emptyInput(outHeight * 2, outWidth * 2, 1.0),
        )
        assertEquals(1, rows.size)
        assertEquals(1, rows[0].size)
        val box = rows[0][0]
        assertEquals(10, box.left)
        assertEquals(8, box.top)
        assertEquals(30, box.right)
        assertEquals(14, box.bottom)
    }

    @Test
    fun growsACoreIntoTheFullTextMask() {
        val outWidth = 40
        val outHeight = 20
        val map = logits(outWidth, outHeight)
        setCore(map, outWidth, outHeight, 5, 4, 9, 6, 3.0f)
        setFull(map, outWidth, outHeight, 10, 4, 14, 6, 3.0f)
        val rows = NanoDetector.rowsFromLogits(
            logits = map,
            outHeight = outHeight,
            outWidth = outWidth,
            pageWidth = 200,
            pageHeight = 100,
            ratio = 1.0,
            input = emptyInput(outHeight * 2, outWidth * 2, 1.0),
        )
        assertEquals(1, rows.size)
        assertEquals(30, rows[0][0].right)
    }

    @Test
    fun dropsAWeakCore() {
        val outWidth = 40
        val outHeight = 20
        val map = logits(outWidth, outHeight)
        setCore(map, outWidth, outHeight, 5, 4, 14, 6, 3.0f)
        setCore(map, outWidth, outHeight, 25, 12, 34, 14, 0.1f)
        val rows = NanoDetector.rowsFromLogits(
            logits = map,
            outHeight = outHeight,
            outWidth = outWidth,
            pageWidth = 200,
            pageHeight = 100,
            ratio = 1.0,
            input = emptyInput(outHeight * 2, outWidth * 2, 1.0),
        )
        assertEquals(1, rows.size)
        assertEquals(1, rows[0].size)
    }

    @Test
    fun dropsACoreMuchShorterThanTheWideLines() {
        val outWidth = 60
        val outHeight = 30
        val map = logits(outWidth, outHeight)
        setCore(map, outWidth, outHeight, 0, 2, 29, 5, 3.0f)
        setCore(map, outWidth, outHeight, 0, 12, 29, 15, 3.0f)
        setCore(map, outWidth, outHeight, 5, 25, 6, 25, 3.0f)
        val rows = NanoDetector.rowsFromLogits(
            logits = map,
            outHeight = outHeight,
            outWidth = outWidth,
            pageWidth = 300,
            pageHeight = 150,
            ratio = 1.0,
            input = emptyInput(outHeight * 2, outWidth * 2, 1.0),
        )
        assertEquals(2, rows.size)
    }

    @Test
    fun ordersTwoBoxesInARowRightToLeft() {
        val outWidth = 40
        val outHeight = 20
        val map = logits(outWidth, outHeight)
        setCore(map, outWidth, outHeight, 2, 4, 9, 6, 3.0f)
        setCore(map, outWidth, outHeight, 20, 4, 29, 6, 3.0f)
        val rows = NanoDetector.rowsFromLogits(
            logits = map,
            outHeight = outHeight,
            outWidth = outWidth,
            pageWidth = 200,
            pageHeight = 100,
            ratio = 1.0,
            input = emptyInput(outHeight * 2, outWidth * 2, 1.0),
        )
        assertEquals(1, rows.size)
        assertEquals(2, rows[0].size)
        assertEquals(60, rows[0][0].right)
        assertEquals(20, rows[0][1].right)
    }

    @Test
    fun rejectsLogitsSmallerThanTwoMaps() {
        var threw = false
        try {
            NanoDetector.rowsFromLogits(
                logits = FloatArray(4),
                outHeight = 20,
                outWidth = 40,
                pageWidth = 200,
                pageHeight = 100,
                ratio = 1.0,
                input = emptyInput(40, 80, 1.0),
            )
        } catch (expected: IllegalArgumentException) {
            threw = true
        }
        assertTrue(threw)
    }
}
