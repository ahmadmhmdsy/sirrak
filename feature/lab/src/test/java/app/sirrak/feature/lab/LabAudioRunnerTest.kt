package app.sirrak.feature.lab

import app.sirrak.core.lab.LabAudioAvailability
import app.sirrak.core.lab.LabAudioFailure
import app.sirrak.core.lab.LabAudioPhase
import app.sirrak.core.lab.LabAudioResult
import app.sirrak.core.lab.LabAudioService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The audio run state machine: phases, chunk progress, named failures and cancellation. */
class LabAudioRunnerTest {

    private val result = LabAudioResult.Done("نص", 3, 45_000L)

    private class FakeService(
        var result: LabAudioResult? = null,
        var error: Throwable? = null,
        var gate: CompletableDeferred<Unit>? = null,
        var phases: List<LabAudioPhase> = emptyList(),
        var progress: List<Pair<Int, Int>> = emptyList(),
    ) : LabAudioService {
        var calls = 0
        override fun availability(): LabAudioAvailability = LabAudioAvailability.Ready
        override suspend fun transcribe(
            uri: String,
            onPhase: (LabAudioPhase) -> Unit,
            onProgress: (done: Int, total: Int) -> Unit,
        ): LabAudioResult {
            calls++
            phases.forEach(onPhase)
            progress.forEach { (done, total) -> onProgress(done, total) }
            gate?.await()
            error?.let { throw it }
            return result ?: error("fake service has no result")
        }
    }

    @Test
    fun startsIdle() {
        assertEquals(LabAudioUiState.Idle, LabAudioRunner(FakeService()).state.value)
    }

    @Test
    fun aRunReportsChunkProgressAndEndsDone() = runBlocking {
        val service = FakeService(
            result = result,
            phases = listOf(LabAudioPhase.DECODING, LabAudioPhase.TRANSCRIBING),
            progress = listOf(1 to 3, 2 to 3, 3 to 3),
        )
        val runner = LabAudioRunner(service)
        runner.transcribe("content://audio/1")
        assertEquals(LabAudioUiState.Done(result), runner.state.value)
        assertEquals(1, service.calls)
    }

    @Test
    fun aNamedFailureIsShownByName() = runBlocking {
        val runner = LabAudioRunner(FakeService(result = LabAudioResult.Failed(LabAudioFailure.TOO_LONG)))
        runner.transcribe("content://audio/1")
        assertEquals(LabAudioUiState.Failed(LabAudioFailure.TOO_LONG), runner.state.value)
    }

    @Test
    fun anUnexpectedFailureBecomesTheGenericFailure() = runBlocking {
        val runner = LabAudioRunner(FakeService(error = IllegalStateException("boom")))
        runner.transcribe("content://audio/1")
        assertEquals(LabAudioUiState.Failed(LabAudioFailure.FAILED), runner.state.value)
    }

    @Test
    fun resetAfterARunReturnsToIdle() = runBlocking {
        val runner = LabAudioRunner(FakeService(result = result))
        runner.transcribe("content://audio/1")
        runner.reset()
        assertEquals(LabAudioUiState.Idle, runner.state.value)
    }

    @Test
    fun aCancelledJobIsItsOwnStateNotAFailure() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val service = FakeService(result = result, gate = gate)
        val runner = LabAudioRunner(service)
        val job = launch { runner.transcribe("content://audio/1") }
        while (runner.state.value !is LabAudioUiState.Working) yield()
        job.cancel()
        job.join()
        assertEquals(LabAudioUiState.Cancelled, runner.state.value)
    }

    @Test
    fun oneRunAtATimeAndResetIsIgnoredMidRun() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val service = FakeService(result = result, gate = gate)
        val runner = LabAudioRunner(service)
        val job = launch { runner.transcribe("content://audio/1") }
        while (runner.state.value !is LabAudioUiState.Working) yield()
        runner.reset()
        assertTrue("reset must not interrupt a run", runner.state.value is LabAudioUiState.Working)
        runner.transcribe("content://audio/2")
        assertEquals("a second transcribe must not start a second run", 1, service.calls)
        gate.complete(Unit)
        job.join()
        assertEquals(LabAudioUiState.Done(result), runner.state.value)
    }
}
