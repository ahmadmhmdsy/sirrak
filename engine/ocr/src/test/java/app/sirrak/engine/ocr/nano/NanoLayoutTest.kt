package app.sirrak.engine.ocr.nano

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NanoLayoutTest {

    @Test
    fun groupsBoxesIntoRowsAndOrdersEachRowRightToLeft() {
        val wide = NanoBox(0, 0, 100, 20)
        val narrow = NanoBox(50, 0, 90, 18)
        val rows = NanoLayout.rowsOf(listOf(narrow, wide))
        assertEquals(1, rows.size)
        assertEquals(listOf(wide, narrow), rows[0])
    }

    @Test
    fun separatesRowsByVerticalCentre() {
        val first = NanoBox(0, 0, 100, 20)
        val second = NanoBox(0, 60, 100, 80)
        val rows = NanoLayout.rowsOf(listOf(second, first))
        assertEquals(2, rows.size)
        assertEquals(listOf(first), rows[0])
        assertEquals(listOf(second), rows[1])
    }

    @Test
    fun readsRightColumnBeforeLeftColumn() {
        // Long lines (> 8 x line height) on both sides, so neither the table nor the verse
        // heuristic can claim the gutter: this is a two-column page.
        val rightColumn = listOf(
            NanoBox(500, 0, 800, 20),
            NanoBox(500, 30, 810, 50),
            NanoBox(500, 60, 790, 80),
        )
        val leftColumn = listOf(
            NanoBox(0, 0, 400, 20),
            NanoBox(0, 30, 420, 50),
            NanoBox(0, 60, 390, 80),
        )
        val ordered = NanoLayout.readingOrder(listOf(rightColumn, leftColumn), 20f)
        val flattened = ordered.flatten()
        assertEquals(6, flattened.size)
        assertTrue(flattened.subList(0, 3).all { it.left >= 500 })
        assertTrue(flattened.subList(3, 6).all { it.left < 500 })
    }

    @Test
    fun tightensInkFreeTopAndBottomRows() {
        val width = 100
        val height = 30
        val pixels = IntArray(width * height) { 255 }
        for (y in 10..14) {
            for (x in 0 until width) pixels[y * width + x] = 0
        }
        val page = NanoGrayPage(width, height, pixels)
        val tightened = NanoLayout.tighten(page, listOf(listOf(NanoBox(0, 0, width, height))))
        assertEquals(1, tightened.size)
        assertEquals(10, tightened[0][0].top)
        assertEquals(15, tightened[0][0].bottom)
    }

    @Test
    fun countsTwoTextBandsInABimodalPage() {
        val width = 100
        val height = 100
        val pixels = IntArray(width * height) { 255 }
        for (y in 10..19) for (x in 0 until width) pixels[y * width + x] = 0
        for (y in 60..69) for (x in 0 until width) pixels[y * width + x] = 0
        val page = NanoGrayPage(width, height, pixels)
        assertEquals(2, NanoLayout.textBands(page))
    }

    @Test
    fun blankPageHasNoTextBands() {
        val page = NanoGrayPage(20, 20, IntArray(400) { 255 })
        assertEquals(0, NanoLayout.textBands(page))
    }
}
