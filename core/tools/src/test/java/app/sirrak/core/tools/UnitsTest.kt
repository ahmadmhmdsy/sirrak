package app.sirrak.core.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class UnitsTest {
    private fun convert(value: String, from: String, to: String): String =
        UnitsTool.execute(ToolRequest.UnitConversion(value, from, to))

    @Test
    fun convertsLength() {
        assertEquals("1.609344", convert("1", "mi", "km"))
        assertEquals("1000", convert("1", "m", "mm"))
        assertTrue(kotlin.math.abs(convert("10", "km", "mi").toDouble() - 6.213711922373339) < 1e-9)
        assertTrue(kotlin.math.abs(convert("١٠", "km", "mi").toDouble() - 6.213711922373339) < 1e-9)
    }

    @Test
    fun convertsMass() {
        assertEquals("1000", convert("1", "t", "kg"))
        assertTrue(kotlin.math.abs(convert("1", "kg", "lb").toDouble() - 2.2046226218487757) < 1e-9)
    }

    @Test
    fun convertsTemperature() {
        assertEquals("212", convert("100", "c", "f"))
        assertEquals("0", convert("32", "f", "c"))
        assertEquals("273.15", convert("0", "c", "k"))
        assertEquals("-40", convert("-40", "f", "c"))
    }

    @Test
    fun rejectsUnknownUnitsMismatchedDimensionsAndBadValues() {
        assertThrows(IllegalArgumentException::class.java) { convert("1", "nope", "m") }
        assertThrows(IllegalArgumentException::class.java) { convert("1", "kg", "m") }
        assertThrows(IllegalArgumentException::class.java) { convert("abc", "m", "km") }
    }
}
