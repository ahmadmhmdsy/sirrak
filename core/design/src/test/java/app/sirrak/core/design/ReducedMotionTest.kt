package app.sirrak.core.design

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * AC-5 reduced motion: the rules that decide what the two authored animations do when Android's
 * "Remove animations" setting (Animator duration scale 0) is on, plus a wiring guard that both
 * animations read them. No Compose/device host exists in this module's JVM suite, so the decision
 * logic is pure and tested here; the rendered frames remain an emulator/device check.
 */
class ReducedMotionTest {

    @Test
    fun `animator scale zero means reduced and the normal one means full motion`() {
        assertTrue(ReducedMotion.isReduced(ReducedMotion.OFF_SCALE))
        assertTrue("a zero or negative scale is no motion", ReducedMotion.isReduced(-1f))
        assertFalse("the normal 1x scale keeps the authored motion", ReducedMotion.isReduced(ReducedMotion.DEFAULT_SCALE))
        assertFalse("half speed is still motion", ReducedMotion.isReduced(0.5f))
        assertEquals(1f, ReducedMotion.DEFAULT_SCALE, 0f)
        assertEquals(0f, ReducedMotion.OFF_SCALE, 0f)
    }

    @Test
    fun `the inking star holds still under reduced motion and turns otherwise`() {
        assertEquals(0f, ReducedMotion.inkingRotationDegrees(reduced = true, animatedDegrees = 137f), 0f)
        assertEquals(137f, ReducedMotion.inkingRotationDegrees(reduced = false, animatedDegrees = 137f), 0f)
    }

    @Test
    fun `a destination change is an instant swap under reduced motion and animated otherwise`() {
        assertEquals(MotionTransition.NONE, ReducedMotion.destinationTransition(reduced = true))
        assertEquals(MotionTransition.ANIMATED, ReducedMotion.destinationTransition(reduced = false))
    }

    @Test
    fun `the inking star reads the motion preference and starts no endless turn when reduced`() {
        val source = designSource("Chat.kt")
        assertTrue("InkingMark must read LocalReducedMotion", source.contains("LocalReducedMotion.current"))
        assertTrue("the rotation must come from the reduced-motion rule", source.contains("ReducedMotion.inkingRotationDegrees("))
        assertTrue("reduced motion must skip the infinite transition", source.contains("if (reduced) return 0f"))
        assertTrue("the animated branch is the only rememberInfiniteTransition", source.contains("rememberInfiniteTransition(label = \"inking\")"))
    }

    @Test
    fun `the shell provides the system preference and skips the destination animation when reduced`() {
        val source = designSource("Shell.kt")
        assertTrue("the shell must read the live system preference", source.contains("rememberReducedMotion()"))
        assertTrue("the shell must provide it to destination content", source.contains("LocalReducedMotion provides reducedMotion"))
        val decision = source.indexOf("ReducedMotion.destinationTransition(reducedMotion) == MotionTransition.NONE")
        val animation = source.indexOf("AnimatedContent(")
        assertTrue("the shell must branch on the reduced-motion rule", decision >= 0)
        assertTrue("AnimatedContent must be in the non-reduced branch after the decision", animation > decision)
    }

    @Test
    fun `the preference is read from and observed through the system animator scale`() {
        val source = designSource("ReducedMotion.kt")
        assertTrue(source.contains("Settings.Global.ANIMATOR_DURATION_SCALE"))
        assertTrue("a settings change must apply without restarting", source.contains("registerContentObserver"))
        assertTrue("the observer must be unregistered", source.contains("unregisterContentObserver"))
        assertTrue("an unreadable setting falls back to full motion", source.contains("getOrDefault(DEFAULT_SCALE)"))
    }

    private fun designSource(name: String): String {
        val candidates = listOf(
            File("src/main/java/app/sirrak/core/design/$name"),
            File("core/design/src/main/java/app/sirrak/core/design/$name"),
        )
        val file = candidates.firstOrNull { it.isFile }
        assertTrue(
            "could not locate design source $name from ${File(".").absolutePath}",
            file != null,
        )
        return file!!.readText()
    }
}
