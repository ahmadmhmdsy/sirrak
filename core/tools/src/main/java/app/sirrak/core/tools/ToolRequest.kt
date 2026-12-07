package app.sirrak.core.tools

/** A request a visible button can build; the model loop of 1.9 will build the same type. */
sealed interface ToolRequest {
    val toolId: String

    data class Calculator(val expression: String) : ToolRequest {
        override val toolId: String = Tools.CALCULATOR
    }

    data class DateConversion(val from: CalendarKind, val date: String) : ToolRequest {
        override val toolId: String = Tools.DATE
    }

    data class UnitConversion(val value: String, val from: String, val to: String) : ToolRequest {
        override val toolId: String = Tools.UNITS
    }
}

enum class CalendarKind { HIJRI, GREGORIAN }
