package app.sirrak.feature.chat

import app.sirrak.core.tools.Rejection
import app.sirrak.core.tools.ToolFlag
import app.sirrak.core.tools.ToolOutcome
import app.sirrak.core.tools.ToolRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolsPanelControllerTest {

    private class FakeSettings(initial: ToolFlag = ToolFlag.BUTTONS) : ToolsSettings {
        private val _flag = MutableStateFlow(initial)
        override val flag: StateFlow<ToolFlag> = _flag

        override fun setFlag(flag: ToolFlag) {
            _flag.value = flag
        }
    }

    private fun controller(flag: ToolFlag = ToolFlag.BUTTONS): ToolsPanelController =
        ToolsPanelController(FakeSettings(flag))

    private fun value(controller: ToolsPanelController): String? =
        (controller.lastRun.value?.outcome as? ToolOutcome.Success)?.value

    @Test
    fun toggleOpensAndClosesAndClearsTheResult() {
        val controller = controller()
        assertFalse(controller.open.value)
        controller.toggle()
        assertTrue(controller.open.value)
        controller.run(ToolRequest.Calculator("2+2"))
        controller.toggle()
        assertFalse(controller.open.value)
        assertNull(controller.lastRun.value)
    }

    @Test
    fun switchingTabsClearsTheOldResult() {
        val controller = controller()
        controller.open()
        controller.run(ToolRequest.Calculator("2+2"))
        controller.selectTab(ToolTab.DATE)
        assertEquals(ToolTab.DATE, controller.tab.value)
        assertNull(controller.lastRun.value)
    }

    @Test
    fun calculatorResultIsDeterministic() {
        val controller = controller()
        controller.run(ToolRequest.Calculator("١٤ + ٢٨"))
        assertEquals("42", value(controller))
        controller.run(ToolRequest.Calculator("(12+8)*3"))
        assertEquals("60", value(controller))
    }

    @Test
    fun dateAndUnitsResultsAreRenderedVerbatim() {
        val controller = controller()
        controller.run(ToolRequest.DateConversion(app.sirrak.core.tools.CalendarKind.GREGORIAN, "2023-07-19"))
        assertEquals("1445-01-01", value(controller))
        controller.run(ToolRequest.UnitConversion("1", "m", "mm"))
        assertEquals("1000", value(controller))
    }

    @Test
    fun invalidInputIsRejectedNotCrashed() {
        val controller = controller()
        controller.run(ToolRequest.Calculator("not math"))
        assertEquals(
            ToolOutcome.Rejected(app.sirrak.core.tools.Tools.CALCULATOR, Rejection.INVALID_ARGUMENTS),
            controller.lastRun.value?.outcome,
        )
    }

    @Test
    fun offFlagRefusesEveryButton() {
        val controller = controller(flag = ToolFlag.OFF)
        controller.run(ToolRequest.Calculator("2+2"))
        assertEquals(
            ToolOutcome.Rejected(app.sirrak.core.tools.Tools.CALCULATOR, Rejection.DISABLED),
            controller.lastRun.value?.outcome,
        )
    }
}
