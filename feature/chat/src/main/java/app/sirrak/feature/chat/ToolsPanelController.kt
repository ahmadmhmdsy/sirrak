package app.sirrak.feature.chat

import app.sirrak.core.tools.InvocationSource
import app.sirrak.core.tools.ToolAccess
import app.sirrak.core.tools.ToolExecutor
import app.sirrak.core.tools.ToolOutcome
import app.sirrak.core.tools.ToolRequest
import app.sirrak.core.tools.Tools
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The three tabs of the composer tool panel; the order is the display order. */
enum class ToolTab { CALCULATOR, DATE, UNITS }

/** One executed request and its outcome, kept for the result card. */
data class ToolRun(val request: ToolRequest, val outcome: ToolOutcome)

/**
 * UI state for the 1.8 tool row: open/closed, the selected tab and the last result. Execution goes
 * through the host's [ToolExecutor] with a user invocation and the conversation's allowlist, so the
 * panel cannot bypass the OFF flag, the allowlist or the loop lock; it only chooses arguments.
 */
class ToolsPanelController(
    private val settings: ToolsSettings,
    private val executor: ToolExecutor = ToolExecutor(),
    private val allowlist: Set<String> = setOf(Tools.CALCULATOR, Tools.DATE, Tools.UNITS),
) {
    private val _open = MutableStateFlow(false)
    val open: StateFlow<Boolean> = _open.asStateFlow()

    private val _tab = MutableStateFlow(ToolTab.CALCULATOR)
    val tab: StateFlow<ToolTab> = _tab.asStateFlow()

    private val _lastRun = MutableStateFlow<ToolRun?>(null)
    val lastRun: StateFlow<ToolRun?> = _lastRun.asStateFlow()

    fun toggle() {
        if (_open.value) close() else open()
    }

    fun open() {
        _open.value = true
        _lastRun.value = null
    }

    fun close() {
        _open.value = false
        _lastRun.value = null
    }

    fun selectTab(tab: ToolTab) {
        _tab.value = tab
        _lastRun.value = null
    }

    /** Runs one button request; a refusal is shown, never swallowed. */
    fun run(request: ToolRequest): ToolOutcome {
        val outcome = executor.execute(
            request,
            ToolAccess(
                flag = settings.flag.value,
                allowlist = allowlist,
                source = InvocationSource.USER,
            ),
        )
        _lastRun.value = ToolRun(request, outcome)
        return outcome
    }
}
