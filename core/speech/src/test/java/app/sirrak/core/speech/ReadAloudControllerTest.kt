package app.sirrak.core.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * M13 read-aloud state machine and the docs/58 TTS-B no-dead-button rule. The fake synthesizer
 * lets each test decide exactly when the engine answers, so slow and stale callbacks are covered.
 */
class ReadAloudControllerTest {

    private class FakeSynthesizer : SpeechSynthesizer {
        var ready: ((String) -> Unit)? = null
        var unavailable: ((ReadAloudUnavailable) -> Unit)? = null
        var done: (() -> Unit)? = null
        var error: (() -> Unit)? = null
        val spoken = mutableListOf<String>()
        var stops = 0
        var starts = 0
        var shutdowns = 0

        override fun start(
            onReady: (engineLabel: String) -> Unit,
            onUnavailable: (ReadAloudUnavailable) -> Unit,
        ) {
            starts++
            ready = onReady
            unavailable = onUnavailable
        }

        override fun speak(text: String, onDone: () -> Unit, onError: () -> Unit) {
            spoken += text
            done = onDone
            error = onError
        }

        override fun stop() {
            stops++
        }

        override fun shutdown() {
            shutdowns++
        }
    }

    private fun controllerWith(state: ReadAloudState, fake: FakeSynthesizer): ReadAloudController {
        val controller = ReadAloudController(fake)
        controller.start()
        when (state) {
            is ReadAloudState.Ready -> fake.ready!!.invoke(state.engineLabel)
            is ReadAloudState.Unavailable -> fake.unavailable!!.invoke(state.reason)
            else -> Unit
        }
        return controller
    }

    @Test
    fun `binds to checking and becomes ready when the engine reports an Arabic voice`() {
        val fake = FakeSynthesizer()
        val controller = ReadAloudController(fake)
        controller.start()
        assertEquals(ReadAloudState.Checking, controller.state.value)
        fake.ready!!.invoke("Google Speech Services")
        assertEquals(ReadAloudState.Ready("Google Speech Services"), controller.state.value)
        assertEquals(1, fake.starts)
    }

    @Test
    fun `start is idempotent so recomposition cannot rebind the engine`() {
        val fake = FakeSynthesizer()
        val controller = ReadAloudController(fake)
        controller.start()
        controller.start()
        assertEquals(1, fake.starts)
    }

    @Test
    fun `no engine becomes unavailable and the action is hidden`() {
        val fake = FakeSynthesizer()
        val controller = controllerWith(ReadAloudState.Unavailable(ReadAloudUnavailable.NO_ENGINE), fake)
        assertEquals(ReadAloudState.Unavailable(ReadAloudUnavailable.NO_ENGINE), controller.state.value)
        assertEquals(ReadAloudActionKind.Hidden, controller.state.value.actionFor("m1"))
    }

    @Test
    fun `an engine without Arabic data is unavailable and its action is hidden`() {
        val fake = FakeSynthesizer()
        val controller = controllerWith(ReadAloudState.Unavailable(ReadAloudUnavailable.NO_ARABIC_VOICE), fake)
        assertEquals(
            ReadAloudState.Unavailable(ReadAloudUnavailable.NO_ARABIC_VOICE),
            controller.state.value,
        )
        assertEquals(ReadAloudActionKind.Hidden, controller.state.value.actionFor("m1"))
    }

    @Test
    fun `an Arabic voice that needs the network is unavailable and its action is hidden`() {
        val fake = FakeSynthesizer()
        val controller = controllerWith(
            ReadAloudState.Unavailable(ReadAloudUnavailable.NO_OFFLINE_ARABIC_VOICE),
            fake,
        )
        assertEquals(
            ReadAloudState.Unavailable(ReadAloudUnavailable.NO_OFFLINE_ARABIC_VOICE),
            controller.state.value,
        )
        assertEquals(ReadAloudActionKind.Hidden, controller.state.value.actionFor("m1"))
        controller.speak("m1", "نص")
        assertTrue(fake.spoken.isEmpty())
    }

    @Test
    fun `checking hides the action instead of showing a spinner or a dead button`() {
        val controller = ReadAloudController(FakeSynthesizer())
        assertEquals(ReadAloudActionKind.Hidden, controller.state.value.actionFor("m1"))
    }

    @Test
    fun `a ready answer shows play, speaking it shows stop, and stop returns to ready`() {
        val fake = FakeSynthesizer()
        val controller = controllerWith(ReadAloudState.Ready("System"), fake)
        assertEquals(ReadAloudActionKind.Play, controller.state.value.actionFor("m1"))
        controller.speak("m1", "مرحبا")
        assertEquals(ReadAloudState.Speaking("m1", "System"), controller.state.value)
        assertEquals(ReadAloudActionKind.Stop, controller.state.value.actionFor("m1"))
        assertEquals(ReadAloudActionKind.Play, controller.state.value.actionFor("m2"))
        controller.stop()
        assertEquals(ReadAloudState.Ready("System"), controller.state.value)
        assertEquals(1, fake.stops)
    }

    @Test
    fun `toggle plays the answer and a second toggle stops it`() {
        val fake = FakeSynthesizer()
        val controller = controllerWith(ReadAloudState.Ready("System"), fake)
        controller.toggle("m1", "نص")
        assertEquals(listOf("نص"), fake.spoken)
        controller.toggle("m1", "نص")
        assertEquals(ReadAloudState.Ready("System"), controller.state.value)
        assertEquals(1, fake.stops)
    }

    @Test
    fun `toggling another answer replaces the utterance instead of stacking audio`() {
        val fake = FakeSynthesizer()
        val controller = controllerWith(ReadAloudState.Ready("System"), fake)
        controller.toggle("m1", "الأول")
        controller.toggle("m2", "الثاني")
        assertEquals(listOf("الأول", "الثاني"), fake.spoken)
        assertEquals(ReadAloudState.Speaking("m2", "System"), controller.state.value)
    }

    @Test
    fun `completion returns to ready and a stale completion cannot flip a newer utterance`() {
        val fake = FakeSynthesizer()
        val controller = controllerWith(ReadAloudState.Ready("System"), fake)
        controller.speak("m1", "الأول")
        val firstDone = fake.done!!
        controller.speak("m2", "الثاني")
        firstDone.invoke()
        assertEquals(ReadAloudState.Speaking("m2", "System"), controller.state.value)
        fake.done!!.invoke()
        assertEquals(ReadAloudState.Ready("System"), controller.state.value)
    }

    @Test
    fun `speaking is refused when the engine is unavailable`() {
        val fake = FakeSynthesizer()
        val controller = controllerWith(ReadAloudState.Unavailable(ReadAloudUnavailable.NO_ENGINE), fake)
        controller.speak("m1", "نص")
        controller.toggle("m1", "نص")
        assertTrue(fake.spoken.isEmpty())
        assertEquals(ReadAloudState.Unavailable(ReadAloudUnavailable.NO_ENGINE), controller.state.value)
    }

    @Test
    fun `blank answers are never sent to the engine`() {
        val fake = FakeSynthesizer()
        val controller = controllerWith(ReadAloudState.Ready("System"), fake)
        controller.speak("m1", "   ")
        assertTrue(fake.spoken.isEmpty())
        assertEquals(ReadAloudState.Ready("System"), controller.state.value)
    }

    @Test
    fun `refresh releases the old engine and re-checks`() {
        val fake = FakeSynthesizer()
        val controller = controllerWith(ReadAloudState.Ready("Old"), fake)
        controller.refresh()
        assertEquals(1, fake.shutdowns)
        assertEquals(2, fake.starts)
        assertEquals(ReadAloudState.Checking, controller.state.value)
        fake.ready!!.invoke("New")
        assertEquals(ReadAloudState.Ready("New"), controller.state.value)
    }

    @Test
    fun `a callback from a previous binding cannot change the current state`() {
        val fake = FakeSynthesizer()
        val controller = controllerWith(ReadAloudState.Ready("Old"), fake)
        val oldReady = fake.ready!!
        controller.refresh()
        oldReady.invoke("Old")
        assertEquals(ReadAloudState.Checking, controller.state.value)
        fake.ready!!.invoke("New")
        assertEquals(ReadAloudState.Ready("New"), controller.state.value)
    }

    @Test
    fun `shutdown stops audio and returns to checking`() {
        val fake = FakeSynthesizer()
        val controller = controllerWith(ReadAloudState.Ready("System"), fake)
        controller.speak("m1", "نص")
        controller.shutdown()
        assertEquals(ReadAloudState.Checking, controller.state.value)
        assertEquals(1, fake.shutdowns)
        controller.speak("m2", "نص آخر")
        assertEquals(ReadAloudState.Checking, controller.state.value)
        assertEquals(1, fake.spoken.size)
    }

    @Test
    fun `twenty plays each replace the previous utterance and the last one stops clean`() {
        val fake = FakeSynthesizer()
        val controller = controllerWith(ReadAloudState.Ready("System"), fake)
        repeat(20) { index ->
            controller.toggle("m$index", "جملة رقم $index")
        }
        assertEquals(20, fake.spoken.size)
        assertEquals(ReadAloudState.Speaking("m19", "System"), controller.state.value)
        controller.toggle("m19", "جملة رقم 19")
        assertEquals(ReadAloudState.Ready("System"), controller.state.value)
        assertEquals(1, fake.stops)
    }
}
