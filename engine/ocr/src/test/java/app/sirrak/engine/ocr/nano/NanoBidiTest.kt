package app.sirrak.engine.ocr.nano

import org.junit.Assert.assertEquals
import org.junit.Test

class NanoBidiTest {

    private fun arabic(letter: Char): NanoUnit = NanoUnit(letter.toString(), 0)

    private fun plain(character: Char): NanoUnit = NanoUnit(character.toString(), null)

    @Test
    fun pureArabicIsItsOwnScanOrder() {
        val logical = listOf(arabic('ا'), arabic('ب'), arabic('ج'))
        assertEquals(logical, NanoBidi.toScanOrder(logical))
        assertEquals(logical, NanoBidi.fromScanOrder(logical))
    }

    @Test
    fun digitRunIsReversedInScanOrder() {
        val logical = listOf(arabic('ا'), arabic('ب'), plain('0'), plain('1'))
        val scan = NanoBidi.toScanOrder(logical)
        assertEquals(listOf(arabic('ا'), arabic('ب'), plain('1'), plain('0')), scan)
        assertEquals(logical, NanoBidi.fromScanOrder(scan))
    }

    @Test
    fun mixedLineRoundTripsThroughBothOrders() {
        val cases = listOf(
            listOf(arabic('ا'), plain('0'), arabic('ب'), plain('1')),
            listOf(plain('A'), plain('B'), arabic('ا'), arabic('ب')),
            listOf(arabic('ا'), plain('0'), plain('0'), plain('1'), arabic('ب')),
            listOf(arabic('ا'), arabic('ب'), plain(' '), arabic('ج'), plain('1'), plain('2')),
        )
        for (logical in cases) {
            assertEquals(logical, NanoBidi.fromScanOrder(NanoBidi.toScanOrder(logical)))
        }
    }

    @Test
    fun latinRunAtTheStartIsReversedWhenScanned() {
        val logical = listOf(plain('A'), plain('B'), arabic('ا'))
        val scan = NanoBidi.toScanOrder(logical)
        assertEquals(listOf(plain('B'), plain('A'), arabic('ا')), scan)
        assertEquals(logical, NanoBidi.fromScanOrder(scan))
    }
}
