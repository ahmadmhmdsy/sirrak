package app.sirrak.core.tools

/**
 * The three-state local tool flag (docs/59 §8.4). There is no remote flag, and an unknown value
 * resolves to BUTTONS: a corrupt setting must never silently turn tools off or open the loop.
 */
enum class ToolFlag { OFF, BUTTONS, LOOP }

/** Who started an invocation. In 1.8 only [USER] is reachable; [MODEL] stays behind T5. */
enum class InvocationSource { USER, MODEL }

/** Resolves a persisted setting; unrecognised text falls back to BUTTONS. */
fun resolveToolFlag(raw: String?): ToolFlag = when (raw?.trim()?.lowercase()) {
    "off" -> ToolFlag.OFF
    "loop" -> ToolFlag.LOOP
    "buttons" -> ToolFlag.BUTTONS
    else -> ToolFlag.BUTTONS
}

/** What one invocation may do: the flag, the conversation's allowlist, and who started it. */
data class ToolAccess(
    val flag: ToolFlag = ToolFlag.OFF,
    val allowlist: Set<String> = emptySet(),
    val source: InvocationSource = InvocationSource.USER,
)

sealed interface ToolOutcome {
    data class Success(val toolId: String, val value: String) : ToolOutcome

    data class Rejected(val toolId: String?, val reason: Rejection) : ToolOutcome
}

enum class Rejection {
    DISABLED,
    NOT_ALLOWED,
    UNKNOWN_TOOL,
    MODEL_REQUIRES_LOOP,
    LOOP_NOT_PERMITTED,
    NETWORK_REFUSED,
    INVALID_ARGUMENTS,
}

/**
 * Runs one request after the access checks. [loopPermitted] stays false until T5 passes (docs/04
 * AGT-2, docs/58 Part 3), so a build can carry the LOOP flag without ever running a model-chosen
 * tool. Execution is synchronous and serial: buttons are user-driven and the 1.8 surface has no
 * background caller.
 */
class ToolExecutor(
    private val registry: ToolRegistry = ToolRegistry(),
    private val loopPermitted: Boolean = false,
) {
    fun execute(request: ToolRequest, access: ToolAccess): ToolOutcome {
        val id = request.toolId
        if (access.flag == ToolFlag.OFF) return ToolOutcome.Rejected(id, Rejection.DISABLED)
        if (access.source == InvocationSource.MODEL) {
            if (access.flag != ToolFlag.LOOP) {
                return ToolOutcome.Rejected(id, Rejection.MODEL_REQUIRES_LOOP)
            }
            if (!loopPermitted) return ToolOutcome.Rejected(id, Rejection.LOOP_NOT_PERMITTED)
        }
        if (id !in access.allowlist) return ToolOutcome.Rejected(id, Rejection.NOT_ALLOWED)
        val spec = registry.spec(id) ?: return ToolOutcome.Rejected(id, Rejection.UNKNOWN_TOOL)
        if (spec.network) return ToolOutcome.Rejected(id, Rejection.NETWORK_REFUSED)
        return try {
            ToolOutcome.Success(id, registry.execute(request))
        } catch (invalid: IllegalArgumentException) {
            ToolOutcome.Rejected(id, Rejection.INVALID_ARGUMENTS)
        } catch (invalid: ArithmeticException) {
            ToolOutcome.Rejected(id, Rejection.INVALID_ARGUMENTS)
        }
    }
}

/** Acceptance helper (docs/58 Part 3): a tool must recompute byte-identical output. */
object ToolRecompute {
    fun verify(executor: ToolExecutor, request: ToolRequest, access: ToolAccess, runs: Int = 3): Boolean {
        val first = executor.execute(request, access)
        return (1 until runs).all { executor.execute(request, access) == first }
    }
}
