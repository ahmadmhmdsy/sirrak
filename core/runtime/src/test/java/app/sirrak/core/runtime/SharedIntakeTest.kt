package app.sirrak.core.runtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 1.9 T6: the Activity hands external entry points through this state, so the rules are pure. */
class SharedIntakeTest {

    @Test
    fun `blank input is ignored and a taken text is gone`() {
        val intake = SharedIntake()

        assertNull(intake.takeText())
        intake.offerText("   ")
        assertNull(intake.pendingText)

        intake.offerText("  مرحبا من تطبيق آخر  ")
        assertEquals("مرحبا من تطبيق آخر", intake.pendingText)
        assertEquals("مرحبا من تطبيق آخر", intake.takeText())
        assertNull(intake.takeText())
    }

    @Test
    fun `a very long share is capped instead of refused`() {
        val intake = SharedIntake()

        intake.offerText("x".repeat(SharedIntake.MAX_TEXT_CHARS + 500))

        assertEquals(SharedIntake.MAX_TEXT_CHARS, intake.pendingText?.length)
    }

    @Test
    fun `new chat requests accumulate until the screen drains them`() {
        val intake = SharedIntake()

        intake.requestNewChat()
        intake.requestNewChat()

        assertEquals(2, intake.takeNewChatRequests())
        assertEquals(0, intake.takeNewChatRequests())
    }
}
