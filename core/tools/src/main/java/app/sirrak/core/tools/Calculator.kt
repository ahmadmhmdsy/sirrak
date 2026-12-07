package app.sirrak.core.tools

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * A closed arithmetic grammar (+ - * /, parentheses, unary minus) over decimal numbers. Nothing is
 * handed to a scripting engine and nothing is looked up; the same input always produces the same
 * bytes, which is what the recompute acceptance asks for (docs/58 Part 3).
 */
internal object CalculatorParser {
    private val mc = MathContext(20, RoundingMode.HALF_UP)

    fun evaluate(raw: String): String {
        val cleaned = TextNumbers.normalize(raw)
            .replace(",", "")
            .replace("\u066C", "")
            .filterNot { it.isWhitespace() }
        require(cleaned.isNotEmpty()) { "empty expression" }
        val parser = Parser(cleaned, mc)
        return TextNumbers.format(parser.parse())
    }

    private class Parser(private val text: String, private val mc: MathContext) {
        private var pos = 0

        fun parse(): BigDecimal {
            val value = expression()
            require(pos == text.length) { "unexpected input" }
            return value
        }

        private fun expression(): BigDecimal {
            var value = term()
            while (true) {
                val op = peek()
                if (op != '+' && op != '-') return value
                pos++
                val right = term()
                value = if (op == '+') value.add(right, mc) else value.subtract(right, mc)
            }
        }

        private fun term(): BigDecimal {
            var value = factor()
            while (true) {
                val op = peek()
                if (op != '*' && op != '/') return value
                pos++
                val right = factor()
                value = if (op == '*') value.multiply(right, mc) else value.divide(right, mc)
            }
        }

        private fun factor(): BigDecimal = when (peek()) {
            '-' -> {
                pos++
                factor().negate(mc)
            }
            '+' -> {
                pos++
                factor()
            }
            '(' -> {
                pos++
                val value = expression()
                require(peek() == ')') { "missing close parenthesis" }
                pos++
                value
            }
            else -> number()
        }

        private fun number(): BigDecimal {
            val start = pos
            while (pos < text.length && (text[pos].isDigit() || text[pos] == '.')) pos++
            require(start != pos) { "expected a number" }
            val token = text.substring(start, pos)
            require(token.count { it == '.' } <= 1) { "bad number" }
            return token.toBigDecimalOrNull() ?: throw IllegalArgumentException("bad number")
        }

        private fun peek(): Char? = if (pos < text.length) text[pos] else null
    }
}

/** The calculator button behind the 1.8 tool row. */
object CalculatorTool : Tool {
    override val spec: ToolSpec = ToolSpec(
        id = Tools.CALCULATOR,
        name = "Calculator",
        description = "Arithmetic over decimal numbers: +, -, *, / and parentheses; no variables or functions.",
    )

    override fun execute(request: ToolRequest): String {
        val calculation = request as? ToolRequest.Calculator
            ?: throw IllegalArgumentException("calculator request expected")
        return CalculatorParser.evaluate(calculation.expression)
    }
}
