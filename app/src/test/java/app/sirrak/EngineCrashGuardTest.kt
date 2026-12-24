package app.sirrak

import app.sirrak.core.runtime.EngineCallPhase
import app.sirrak.core.runtime.EngineExit
import app.sirrak.core.runtime.EngineExitReason
import app.sirrak.core.runtime.EngineHoldCause
import app.sirrak.core.runtime.InstalledModel
import app.sirrak.core.runtime.NativeCallGuard
import app.sirrak.diagnostics.AndroidExitFacts
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2.7.1 (docs/89 step 3, AC-4): the guard across restarts, with a fake process id, clock and exit
 * history. Covers the marker's lifetime around the native call, each exit-table outcome, the
 * two-in-a-row rule on Android 9/10, hold persistence, repeat detection, and that the marker carries
 * no path or chat text.
 */
class EngineCrashGuardTest {

    private val root: File = Files.createTempDirectory("engine-guard-test").toFile()
    private val model = InstalledModel(
        id = "model-1",
        displayName = "Qwen 2.5 0.5B",
        path = "C:/private/files/models/qwen-2.5-0.5b-q4.gguf",
        sizeBytes = 491_400_032L,
        quantization = "Q4_K_M",
    )
    private val other = model.copy(id = "model-2", displayName = "Gemma 3 270M", path = "C:/private/files/models/gemma.gguf")
    private var now = 10_000L
    private var pid = 100

    private fun guard(
        exits: List<EngineExit>? = emptyList(),
        version: String = "2.7.1",
        events: MutableList<String> = mutableListOf(),
        bootedAt: Long? = null,
        dir: File = root,
    ) = EngineCrashGuard(
        filesDir = dir,
        appVersion = version,
        exitFacts = { exits },
        clock = { now++ },
        processId = { pid },
        onEngineExit = { events += it },
        bootedAt = { bootedAt },
    )

    private fun crash(reason: EngineExitReason, atPid: Int = pid) =
        listOf(EngineExit(atPid, reason, 20_000L))

    private fun nextProcess() {
        pid += 1
    }

    @Test
    fun `a process killed inside a native load is held on the next start`() {
        val first = guard()
        first.beforeLoad(model) // the process dies inside nativeLoadModel: afterLoad never runs
        nextProcess()
        val events = mutableListOf<String>()
        val second = guard(exits = crash(EngineExitReason.NATIVE_CRASH, atPid = 100), events = events)
        val hold = second.evaluate()
        assertNotNull(hold)
        assertEquals(model.id, hold!!.modelKey)
        assertEquals(model.displayName, hold.modelName)
        assertEquals(EngineHoldCause.NATIVE_CRASH, hold.cause)
        assertEquals(EngineCallPhase.LOADING, hold.phase)
        assertFalse(hold.repeated)
        assertEquals(listOf("native_crash"), events)
    }

    @Test
    fun `a process killed inside a native answer is held for the answer notice`() {
        val first = guard()
        first.beforeLoad(model)
        first.afterLoad(model)
        first.beforeAnswer() // dies inside nativeGenerate: afterAnswer never runs
        nextProcess()
        val second = guard(exits = crash(EngineExitReason.NATIVE_CRASH, atPid = 100))
        val hold = second.evaluate()
        assertNotNull(hold)
        assertEquals(EngineCallPhase.ANSWERING, hold!!.phase)
        assertEquals(EngineHoldCause.NATIVE_CRASH, hold.cause)
    }

    @Test
    fun `after the native call returns the marker is gone even if a crash record exists`() {
        val first = guard()
        first.beforeLoad(model)
        first.afterLoad(model)
        nextProcess()
        val second = guard(exits = crash(EngineExitReason.NATIVE_CRASH, atPid = 100))
        assertNull(second.evaluate())
    }

    @Test
    fun `the guard never holds a model for a swipe, a stop, an update, an ANR or a Kotlin crash`() {
        EngineExitReason.values()
            .filter {
                it != EngineExitReason.NATIVE_CRASH && it != EngineExitReason.LOW_MEMORY
            }
            .forEach { reason ->
                val dir = Files.createTempDirectory("guard-benign").toFile()
                val first = guard(dir = dir)
                first.beforeLoad(model)
                nextProcess()
                val second = guard(exits = crash(reason, atPid = 100), dir = dir)
                assertNull("$reason must not hold the model", second.evaluate())
            }
    }

    @Test
    fun `a process killed for memory while no native call was marked leaves no hold`() {
        nextProcess()
        val second = guard(exits = listOf(EngineExit(100, EngineExitReason.LOW_MEMORY, 20_000L)))
        assertNull(second.evaluate())
    }

    @Test
    fun `memory pressure inside a load holds the model with the memory cause`() {
        val first = guard()
        first.beforeLoad(model)
        nextProcess()
        val second = guard(exits = crash(EngineExitReason.LOW_MEMORY, atPid = 100))
        val hold = second.evaluate()
        assertNotNull(hold)
        assertEquals(EngineHoldCause.LOW_MEMORY, hold!!.cause)
    }

    @Test
    fun `without exit history the model is held only after two closures in a row`() {
        val first = guard(exits = null)
        first.beforeLoad(model)
        nextProcess()
        val firstEvents = mutableListOf<String>()
        val second = guard(exits = null, events = firstEvents)
        assertNull(second.evaluate())
        assertEquals(listOf("no_exit_info"), firstEvents)
        // The next run closes the same way while loading again.
        second.beforeLoad(model)
        nextProcess()
        val events = mutableListOf<String>()
        val third = guard(exits = null, events = events)
        val hold = third.evaluate()
        assertNotNull(hold)
        assertEquals(EngineHoldCause.UNEXPLAINED, hold!!.cause)
        assertEquals(listOf("unexplained"), events)
    }

    @Test
    fun `a normal start between two unexplained closures breaks the chain`() {
        val first = guard(exits = null)
        first.beforeLoad(model)
        nextProcess()
        val second = guard(exits = null)
        assertNull(second.evaluate()) // strike 1
        assertEquals(null, second.evaluate()) // a start with no marker resets the chain
        second.beforeLoad(model)
        nextProcess()
        val third = guard(exits = null)
        assertNull(third.evaluate()) // only a first strike again
    }

    @Test
    fun `a version change clears the marker and any old hold`() {
        val first = guard()
        first.beforeLoad(model)
        nextProcess()
        val second = guard(exits = crash(EngineExitReason.NATIVE_CRASH, atPid = 100))
        assertNotNull(second.evaluate())
        // The same persisted hold, read by an upgraded app with no marker: cleared, not carried.
        assertNull(guard(exits = emptyList(), version = "2.8.0").evaluate())
        // A second crash under 2.7.1, then an upgrade while the marker is still on disk: the
        // upgraded app clears the marker without blame.
        val old = guard(exits = emptyList())
        old.beforeLoad(model)
        val events = mutableListOf<String>()
        val upgraded = guard(
            exits = crash(EngineExitReason.NATIVE_CRASH, atPid = pid),
            version = "2.8.0",
            events = events,
        )
        assertNull(upgraded.evaluate())
        assertEquals(listOf("version_changed"), events)
        assertNull(guard(version = "2.8.0").evaluate())
    }

    @Test
    fun `a reboot while loading clears without blame, and an earlier hold stays`() {
        val first = guard()
        first.beforeLoad(model)
        nextProcess()
        val second = guard(
            exits = null,
            bootedAt = 50_000L, // booted after the marker was written at 10_000
        )
        assertNull(second.evaluate())
        // A real hold from before the retry is not erased by a reboot during the retry.
        val thirdDir = Files.createTempDirectory("guard-reboot").toFile()
        val a = guard(dir = thirdDir)
        a.beforeLoad(model)
        nextProcess()
        val b = guard(
            dir = thirdDir,
            exits = crash(EngineExitReason.NATIVE_CRASH, atPid = pid - 1),
            bootedAt = 5_000L, // boot predates the marker: not a reboot
        )
        assertNotNull(b.evaluate())
        b.beforeLoad(model)
        nextProcess()
        val c = guard(dir = thirdDir, exits = null, bootedAt = 50_000L)
        val hold = c.evaluate()
        assertNotNull("the old hold survives a reboot during retry", hold)
        assertEquals(EngineHoldCause.NATIVE_CRASH, hold!!.cause)
    }

    @Test
    fun `a hold survives restarts and is cleared only by a successful load or a model change`() {
        val first = guard()
        first.beforeLoad(model)
        nextProcess()
        val second = guard(exits = crash(EngineExitReason.NATIVE_CRASH, atPid = 100))
        assertNotNull(second.evaluate())
        // Restart with no marker: the hold is still reported.
        val third = guard(exits = emptyList())
        assertNotNull(third.evaluate())
        assertEquals(model.id, third.holdFor(model.id)?.modelKey)
        // A failed retry does not clear it.
        third.beforeLoad(model)
        third.afterLoad(model)
        assertNotNull(third.holdFor(model.id))
        // Selecting another model is a model change.
        third.onModelChanged(other.id)
        assertNull(third.holdFor(model.id))
        // And the cleared state persists.
        assertNull(guard(exits = emptyList()).evaluate())
    }

    @Test
    fun `a successful load clears the persisted hold`() {
        val first = guard()
        first.beforeLoad(model)
        nextProcess()
        val second = guard(exits = crash(EngineExitReason.NATIVE_CRASH, atPid = 100))
        assertNotNull(second.evaluate())
        second.onLoadStarted(model.id)
        assertNotNull("starting the same model is not a model change", second.holdFor(model.id))
        second.onLoadSucceeded(model.id)
        assertNull(second.holdFor(model.id))
        assertNull(guard().evaluate())
    }

    @Test
    fun `starting a load of another model clears the old hold`() {
        val first = guard()
        first.beforeLoad(model)
        nextProcess()
        val second = guard(exits = crash(EngineExitReason.NATIVE_CRASH, atPid = 100))
        assertNotNull(second.evaluate())
        second.onLoadStarted(other.id)
        assertNull(second.holdFor(model.id))
    }

    @Test
    fun `a retry that closes again marks the hold as repeated`() {
        val first = guard()
        first.beforeLoad(model)
        nextProcess()
        val second = guard(exits = crash(EngineExitReason.NATIVE_CRASH, atPid = 100))
        val firstHold = second.evaluate()
        assertNotNull(firstHold)
        assertFalse(firstHold!!.repeated)
        // The user's "Try it again" runs the guarded load and the process dies inside it once more.
        second.beforeLoad(model)
        nextProcess()
        val third = guard(exits = crash(EngineExitReason.NATIVE_CRASH, atPid = 101))
        val secondHold = third.evaluate()
        assertNotNull(secondHold)
        assertTrue(secondHold!!.repeated)
        assertEquals(EngineHoldCause.NATIVE_CRASH, secondHold.cause)
    }

    @Test
    fun `the marker records a phase, model key, process id, version and start time, never a path or text`() {
        val first = guard()
        first.beforeLoad(model)
        val markerFile = File(root, "engine-guard/call.marker")
        assertTrue(markerFile.isFile)
        val text = markerFile.readText()
        assertTrue(text.contains(model.id))
        assertTrue(text.contains(model.displayName))
        assertTrue(text.contains("LOADING"))
        assertTrue(text.contains("100"))
        assertTrue(text.contains("2.7.1"))
        assertFalse("the marker must never contain the model path", text.contains(model.path))
        assertFalse(text.contains("qwen-2.5-0.5b-q4.gguf"))
        first.afterLoad(model)
        assertFalse(markerFile.exists())
    }

    @Test
    fun `the answer marker is removed when the native call returns`() {
        val first = guard()
        first.beforeLoad(model)
        first.afterLoad(model)
        first.beforeAnswer()
        val markerFile = File(root, "engine-guard/call.marker")
        assertTrue(markerFile.readText().contains("ANSWERING"))
        first.afterAnswer()
        assertFalse(markerFile.exists())
        nextProcess()
        assertNull(guard(exits = crash(EngineExitReason.NATIVE_CRASH, atPid = 100)).evaluate())
    }

    @Test
    fun `diagnostics receive only a reason code for the closure`() {
        val events = mutableListOf<String>()
        val first = guard(events = events)
        first.beforeLoad(model)
        nextProcess()
        guard(exits = crash(EngineExitReason.USER_CLOSED, atPid = 100), events = events).evaluate()
        assertEquals(listOf("user_closed"), events)
        assertTrue(events.none { it.contains(model.id) || it.contains(model.displayName) })
    }

    @Test
    fun `the default guard is a no-op seam for tests and previews`() {
        assertNull(NativeCallGuard.None.holdFor("anything"))
        NativeCallGuard.None.beforeLoad(model)
        NativeCallGuard.None.beforeAnswer()
        NativeCallGuard.None.afterAnswer()
    }

    /** One run of the app as the host drives it: read the marker, load, and close mid-answer. */
    private fun runThatClosesWhileAnswering(exits: List<EngineExit>?) {
        val run = guard(exits = exits)
        run.evaluate()
        run.onModelChanged(model.id) // the host names the selected model at every start
        run.onLoadStarted(model.id)
        run.beforeLoad(model)
        run.afterLoad(model)
        run.onLoadSucceeded(model.id)
        run.beforeAnswer()
        nextProcess()
    }

    @Test
    fun `a model that loads well but closes the app at every answer is held without exit history`() {
        repeat(2) { runThatClosesWhileAnswering(exits = null) }
        val hold = guard(exits = null).evaluate()
        assertEquals(EngineHoldCause.UNEXPLAINED, hold?.cause)
        assertEquals(EngineCallPhase.ANSWERING, hold?.phase)
    }

    @Test
    fun `naming the selected model at start does not reset the closures counted while loading`() {
        repeat(2) {
            val run = guard(exits = null)
            run.evaluate()
            run.onModelChanged(model.id)
            run.beforeLoad(model)
            nextProcess()
        }
        assertNotNull(guard(exits = null).evaluate())
    }

    @Test
    fun `a second answer crash after a good reload says it happened again`() {
        runThatClosesWhileAnswering(exits = emptyList())
        val crash = crash(EngineExitReason.NATIVE_CRASH, atPid = pid - 1)
        assertFalse(guard(exits = crash).evaluate()!!.repeated)
        runThatClosesWhileAnswering(exits = emptyList())
        val again = guard(exits = crash(EngineExitReason.NATIVE_CRASH, atPid = pid - 1)).evaluate()
        assertTrue(again!!.repeated)
        assertTrue("the repeat survives a restart", guard().evaluate()!!.repeated)
    }

    @Test
    fun `an answer that returns ends the memory of the crash`() {
        runThatClosesWhileAnswering(exits = emptyList())
        val run = guard(exits = crash(EngineExitReason.NATIVE_CRASH, atPid = pid - 1))
        assertNotNull(run.evaluate())
        run.beforeLoad(model)
        run.afterLoad(model)
        run.onLoadSucceeded(model.id)
        run.beforeAnswer()
        run.afterAnswer()
        nextProcess()
        runThatClosesWhileAnswering(exits = emptyList())
        assertFalse(guard(exits = crash(EngineExitReason.NATIVE_CRASH, atPid = pid - 1)).evaluate()!!.repeated)
    }

    @Test
    fun `closures of two different models are not added together`() {
        guard(exits = null).beforeLoad(model)
        nextProcess()
        val second = guard(exits = null)
        assertNull(second.evaluate())
        second.onLoadStarted(other.id)
        second.beforeLoad(other)
        nextProcess()
        assertNull(guard(exits = null).evaluate())
    }

    @Test
    fun `a kill the phone cannot explain holds the model only the second time`() {
        guard().beforeLoad(model)
        nextProcess()
        val events = mutableListOf<String>()
        val second = guard(exits = crash(EngineExitReason.KILLED, atPid = pid - 1), events = events)
        assertNull(second.evaluate())
        assertEquals(listOf("killed"), events)
        second.beforeLoad(model)
        nextProcess()
        val hold = guard(exits = crash(EngineExitReason.KILLED, atPid = pid - 1)).evaluate()
        assertEquals(EngineHoldCause.UNEXPLAINED, hold?.cause)
    }

    @Test
    fun `a clock moved forward is not a reboot when the boot counter says otherwise`() {
        fun booted(count: Int, exits: List<EngineExit>) = EngineCrashGuard(
            filesDir = root, appVersion = "2.7.1", exitFacts = { exits }, clock = { now++ },
            processId = { pid }, bootedAt = { 50_000L }, bootCount = { count },
        )
        booted(7, emptyList()).beforeLoad(model)
        nextProcess()
        val same = booted(7, crash(EngineExitReason.NATIVE_CRASH, atPid = pid - 1))
        assertNotNull(same.evaluate())
        same.onModelChanged(null)
        same.beforeLoad(model)
        nextProcess()
        assertNull(booted(8, emptyList()).evaluate())
    }

    @Test
    fun `a kill signal counts only where memory kills are not reported by name`() {
        assertEquals(EngineExitReason.KILLED, AndroidExitFacts.signalReason(9, memoryKillsReported = false))
        assertEquals(EngineExitReason.OTHER, AndroidExitFacts.signalReason(9, memoryKillsReported = true))
        assertEquals(EngineExitReason.NATIVE_CRASH, AndroidExitFacts.signalReason(11, memoryKillsReported = false))
    }
}
