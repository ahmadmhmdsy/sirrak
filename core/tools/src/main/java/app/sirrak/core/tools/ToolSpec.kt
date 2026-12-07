package app.sirrak.core.tools

/**
 * The declared surface of one local tool (docs/04 AGT-2, docs/59 §8.4). The flags are part of the
 * contract, not documentation: the executor refuses a tool that claims the network, and the three
 * tools shipped in 1.8 are deterministic by construction.
 */
data class ToolSpec(
    val id: String,
    val name: String,
    val description: String,
    val network: Boolean = false,
    val deterministic: Boolean = true,
)

/** Stable tool ids; they are also the tags a conversation's allowlist stores. */
object Tools {
    const val CALCULATOR = "calculator"
    const val DATE = "date"
    const val UNITS = "units"
}

/** One executable tool. [execute] throws [IllegalArgumentException] for bad arguments. */
interface Tool {
    val spec: ToolSpec

    fun execute(request: ToolRequest): String
}

/** The curated registry: only tools listed here can ever run, whatever a caller asks for. */
class ToolRegistry(private val tools: List<Tool> = defaultTools()) {
    private val byId = tools.associateBy { it.spec.id }

    fun spec(id: String): ToolSpec? = byId[id]?.spec

    fun ids(): List<String> = tools.map { it.spec.id }

    fun all(): List<ToolSpec> = tools.map { it.spec }

    fun execute(request: ToolRequest): String {
        val tool = byId[request.toolId]
            ?: throw IllegalArgumentException("unknown tool ${request.toolId}")
        return tool.execute(request)
    }

    companion object {
        fun defaultTools(): List<Tool> = listOf(CalculatorTool, DateTool, UnitsTool)
    }
}

/** Capability probe: what this build can offer. The three built-ins need no device capability. */
object ToolProbe {
    fun available(registry: ToolRegistry = ToolRegistry()): List<ToolSpec> =
        registry.all().filter { !it.network }

    fun isAvailable(id: String, registry: ToolRegistry = ToolRegistry()): Boolean =
        registry.spec(id)?.let { !it.network } == true
}
