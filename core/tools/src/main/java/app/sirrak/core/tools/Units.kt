package app.sirrak.core.tools

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * Exact-factor unit conversion for the units button: length and mass use their SI-defined factors,
 * temperature uses the three standard scales. No locale state, no lookup service; the same input
 * produces the same output (docs/58 Part 3).
 */
object Units {
    enum class Dimension { LENGTH, MASS, TEMPERATURE }

    data class Unit(val id: String, val dimension: Dimension, val factorToBase: BigDecimal)

    private val mc = MathContext(20, RoundingMode.HALF_UP)
    private val nine = BigDecimal(9)
    private val five = BigDecimal(5)
    private val thirtyTwo = BigDecimal(32)
    private val kelvinOffset = BigDecimal("273.15")

    private val units: List<Unit> = listOf(
        Unit("mm", Dimension.LENGTH, BigDecimal("0.001")),
        Unit("cm", Dimension.LENGTH, BigDecimal("0.01")),
        Unit("m", Dimension.LENGTH, BigDecimal.ONE),
        Unit("km", Dimension.LENGTH, BigDecimal("1000")),
        Unit("in", Dimension.LENGTH, BigDecimal("0.0254")),
        Unit("ft", Dimension.LENGTH, BigDecimal("0.3048")),
        Unit("yd", Dimension.LENGTH, BigDecimal("0.9144")),
        Unit("mi", Dimension.LENGTH, BigDecimal("1609.344")),
        Unit("mg", Dimension.MASS, BigDecimal("0.000001")),
        Unit("g", Dimension.MASS, BigDecimal("0.001")),
        Unit("kg", Dimension.MASS, BigDecimal.ONE),
        Unit("t", Dimension.MASS, BigDecimal("1000")),
        Unit("oz", Dimension.MASS, BigDecimal("0.028349523125")),
        Unit("lb", Dimension.MASS, BigDecimal("0.45359237")),
        Unit("c", Dimension.TEMPERATURE, BigDecimal.ONE),
        Unit("f", Dimension.TEMPERATURE, BigDecimal.ONE),
        Unit("k", Dimension.TEMPERATURE, BigDecimal.ONE),
    )

    private val byId: Map<String, Unit> = units.associateBy { it.id }

    fun ids(): List<String> = units.map { it.id }

    fun convert(valueText: String, fromId: String, toId: String): String {
        val from = byId[fromId.trim().lowercase()] ?: throw IllegalArgumentException("unknown unit")
        val to = byId[toId.trim().lowercase()] ?: throw IllegalArgumentException("unknown unit")
        require(from.dimension == to.dimension) { "units are not compatible" }
        val value = TextNumbers.parseDecimal(valueText)
        val base = toBase(value, from)
        return TextNumbers.format(fromBase(base, to))
    }

    private fun toBase(value: BigDecimal, unit: Unit): BigDecimal = when (unit.dimension) {
        Dimension.TEMPERATURE -> when (unit.id) {
            "c" -> value
            "f" -> value.subtract(thirtyTwo).multiply(five).divide(nine, mc)
            "k" -> value.subtract(kelvinOffset)
            else -> throw IllegalArgumentException("unknown unit")
        }
        else -> value.multiply(unit.factorToBase, mc)
    }

    private fun fromBase(base: BigDecimal, unit: Unit): BigDecimal = when (unit.dimension) {
        Dimension.TEMPERATURE -> when (unit.id) {
            "c" -> base
            "f" -> base.multiply(nine).divide(five, mc).add(thirtyTwo)
            "k" -> base.add(kelvinOffset)
            else -> throw IllegalArgumentException("unknown unit")
        }
        else -> base.divide(unit.factorToBase, mc)
    }
}

/** The units button behind the 1.8 tool row. */
object UnitsTool : Tool {
    override val spec: ToolSpec = ToolSpec(
        id = Tools.UNITS,
        name = "Units",
        description = "Length, mass and temperature conversion with exact SI-defined factors; no network.",
    )

    override fun execute(request: ToolRequest): String {
        val conversion = request as? ToolRequest.UnitConversion
            ?: throw IllegalArgumentException("unit request expected")
        return Units.convert(conversion.value, conversion.from, conversion.to)
    }
}
