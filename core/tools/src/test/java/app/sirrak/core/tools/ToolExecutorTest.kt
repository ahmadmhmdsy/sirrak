package app.sirrak.core.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolExecutorTest {
    private val allTools = setOf(Tools.CALCULATOR, Tools.DATE, Tools.UNITS)

    private fun access(
        flag: ToolFlag = ToolFlag.BUTTONS,
        allowlist: Set<String> = allTools,
        source: InvocationSource = InvocationSource.USER,
    ) = ToolAccess(flag, allowlist, source)

    @Test
    fun unknownFlagTextFallsBackToButtons() {
        assertEquals(ToolFlag.BUTTONS, resolveToolFlag(null))
        assertEquals(ToolFlag.BUTTONS, resolveToolFlag(""))
        assertEquals(ToolFlag.BUTTONS, resolveToolFlag("garbage"))
        assertEquals(ToolFlag.BUTTONS, resolveToolFlag(" buttons "))
        assertEquals(ToolFlag.OFF, resolveToolFlag("OFF"))
        assertEquals(ToolFlag.LOOP, resolveToolFlag("loop"))
    }

    @Test
    fun offDeniesEverything() {
        val outcome = ToolExecutor().execute(
            ToolRequest.Calculator("2+2"),
            access(flag = ToolFlag.OFF),
        )
        assertEquals(ToolOutcome.Rejected(Tools.CALCULATOR, Rejection.DISABLED), outcome)
    }

    @Test
    fun buttonsAllowUserInvocationsOnly() {
        val executor = ToolExecutor()
        assertEquals(
            ToolOutcome.Success(Tools.CALCULATOR, "4"),
            executor.execute(ToolRequest.Calculator("2+2"), access()),
        )
        assertEquals(
            ToolOutcome.Rejected(Tools.CALCULATOR, Rejection.MODEL_REQUIRES_LOOP),
            executor.execute(
                ToolRequest.Calculator("2+2"),
                access(source = InvocationSource.MODEL),
            ),
        )
    }

    @Test
    fun loopStaysClosedUntilPermittedAndT5() {
        val request = ToolRequest.Calculator("2+2")
        val modelAccess = access(flag = ToolFlag.LOOP, source = InvocationSource.MODEL)
        assertEquals(
            ToolOutcome.Rejected(Tools.CALCULATOR, Rejection.LOOP_NOT_PERMITTED),
            ToolExecutor(loopPermitted = false).execute(request, modelAccess),
        )
        assertEquals(
            ToolOutcome.Success(Tools.CALCULATOR, "4"),
            ToolExecutor(loopPermitted = true).execute(request, modelAccess),
        )
    }

    @Test
    fun allowlistIsEnforced() {
        val outcome = ToolExecutor().execute(
            ToolRequest.Calculator("2+2"),
            access(allowlist = setOf(Tools.DATE)),
        )
        assertEquals(ToolOutcome.Rejected(Tools.CALCULATOR, Rejection.NOT_ALLOWED), outcome)
    }

    @Test
    fun unregisteredToolIsRejected() {
        val outcome = ToolExecutor(ToolRegistry(emptyList())).execute(
            ToolRequest.Calculator("2+2"),
            access(),
        )
        assertEquals(ToolOutcome.Rejected(Tools.CALCULATOR, Rejection.UNKNOWN_TOOL), outcome)
    }

    @Test
    fun networkToolIsRejectedEvenWhenItSneaksIntoTheRegistry() {
        val networkTool = object : Tool {
            override val spec = ToolSpec(
                id = Tools.CALCULATOR,
                name = "Network calculator",
                description = "test fixture",
                network = true,
            )

            override fun execute(request: ToolRequest): String = "unreachable"
        }
        val outcome = ToolExecutor(ToolRegistry(listOf(networkTool))).execute(
            ToolRequest.Calculator("2+2"),
            access(),
        )
        assertEquals(ToolOutcome.Rejected(Tools.CALCULATOR, Rejection.NETWORK_REFUSED), outcome)
    }

    @Test
    fun invalidArgumentsAreRejectedNotCrashed() {
        val outcome = ToolExecutor().execute(
            ToolRequest.Calculator("not math"),
            access(),
        )
        assertEquals(ToolOutcome.Rejected(Tools.CALCULATOR, Rejection.INVALID_ARGUMENTS), outcome)
    }

    @Test
    fun everyToolRecomputesIdentically() {
        val executor = ToolExecutor()
        val requests = listOf(
            ToolRequest.Calculator("(12+8)*3"),
            ToolRequest.DateConversion(CalendarKind.GREGORIAN, "2026-12-07"),
            ToolRequest.UnitConversion("12.5", "kg", "lb"),
        )
        requests.forEach { request ->
            assertTrue(ToolRecompute.verify(executor, request, access()))
        }
    }

    @Test
    fun probeListsExactlyTheThreeDeterministicTools() {
        val available = ToolProbe.available()
        assertEquals(allTools, available.map { it.id }.toSet())
        assertTrue(available.all { it.deterministic && !it.network })
        assertTrue(ToolProbe.isAvailable(Tools.DATE))
        assertFalse(ToolProbe.isAvailable("not_a_tool"))
    }
}
