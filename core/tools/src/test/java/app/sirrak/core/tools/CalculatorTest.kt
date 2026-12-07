package app.sirrak.core.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CalculatorTest {
    private fun calc(expression: String): String =
        CalculatorTool.execute(ToolRequest.Calculator(expression))

    @Test
    fun precedenceAndParentheses() {
        assertEquals("14", calc("2+3*4"))
        assertEquals("20", calc("(2+3)*4"))
        assertEquals("6", calc("-3*-2"))
        assertEquals("7", calc("  7  "))
        assertEquals("1002", calc("1,000 + 2"))
    }

    @Test
    fun arabicDigitsAndSymbols() {
        assertEquals("15", calc("١٢ + ٣"))
        assertEquals("20", calc("٤ × ٥"))
        assertEquals("5", calc("١٠ ÷ ٢"))
    }

    @Test
    fun decimalResultsArePlainText() {
        assertEquals("2.5", calc("10/4"))
        assertEquals("0.3", calc("0.1+0.2"))
        assertEquals("0.33333333333333333333", calc("1/3"))
        assertEquals("0", calc("5-5"))
    }

    @Test
    fun rejectsMalformedInput() {
        assertThrows(IllegalArgumentException::class.java) { calc("abc") }
        assertThrows(IllegalArgumentException::class.java) { calc("(1+2") }
        assertThrows(IllegalArgumentException::class.java) { calc("2**3") }
        assertThrows(IllegalArgumentException::class.java) { calc("") }
        assertThrows(IllegalArgumentException::class.java) { calc("1.2.3") }
    }

    @Test
    fun divisionByZeroIsRejected() {
        assertThrows(ArithmeticException::class.java) { calc("1/0") }
    }
}
