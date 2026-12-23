package app.sirrak.feature.lab

import app.sirrak.core.lab.LabImage
import app.sirrak.core.lab.LabOcrException
import app.sirrak.core.lab.LabOcrFailure
import app.sirrak.core.lab.LabOcrResult
import app.sirrak.core.lab.LabOcrService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The OCR run state machine: one run at a time, named failures, reset refused mid-run. */
class LabOcrRunnerTest {

    private val image = LabImage(byteArrayOf(1, 2, 3), "image/png")
    private val result = LabOcrResult("سطر", listOf("سطر"), 100, 200, 5L)

    private class FakeService(
        var result: LabOcrResult? = null,
        var error: Throwable? = null,
        var gate: CompletableDeferred<Unit>? = null,
    ) : LabOcrService {
        var calls = 0
        override suspend fun extract(image: LabImage): LabOcrResult {
            calls++
            gate?.await()
            error?.let { throw it }
            return result ?: error("fake service has no result")
        }
    }

    @Test
    fun startsIdle() {
        assertEquals(LabOcrUiState.Idle, LabOcrRunner(FakeService()).state.value)
    }

    @Test
    fun successfulRunEndsDoneWithTheEngineText() = runBlocking {
        val service = FakeService(result = result)
        val runner = LabOcrRunner(service)
        runner.extract(image)
        assertEquals(LabOcrUiState.Done(result), runner.state.value)
        assertEquals(1, service.calls)
    }

    @Test
    fun knownFailureIsNamedForTheScreen() = runBlocking {
        val runner = LabOcrRunner(
            FakeService(error = LabOcrException(LabOcrFailure.OUT_OF_MEMORY, "oom")),
        )
        runner.extract(image)
        assertEquals(LabOcrUiState.Failed(LabOcrFailure.OUT_OF_MEMORY), runner.state.value)
    }

    @Test
    fun processLostFailureIsNamedForTheScreen() = runBlocking {
        // 2.10 step 13 (X4/AC-12): a dead isolated OCR engine keeps its own failure id.
        val runner = LabOcrRunner(
            FakeService(error = LabOcrException(LabOcrFailure.PROCESS_LOST, "OCR engine process died")),
        )
        runner.extract(image)
        assertEquals(LabOcrUiState.Failed(LabOcrFailure.PROCESS_LOST), runner.state.value)
    }

    @Test
    fun unknownFailureBecomesTheGenericEngineFailure() = runBlocking {
        val runner = LabOcrRunner(FakeService(error = IllegalStateException("boom")))
        runner.extract(image)
        assertEquals(LabOcrUiState.Failed(LabOcrFailure.ENGINE_FAILED), runner.state.value)
    }

    @Test
    fun resetAfterARunReturnsToIdle() = runBlocking {
        val runner = LabOcrRunner(FakeService(result = result))
        runner.extract(image)
        runner.reset()
        assertEquals(LabOcrUiState.Idle, runner.state.value)
    }

    @Test
    fun aCancelledRunReturnsToIdleInsteadOfSpinning() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val runner = LabOcrRunner(FakeService(result = result, gate = gate))
        val job = launch { runner.extract(image) }
        while (runner.state.value !is LabOcrUiState.Working) yield()
        job.cancel()
        job.join()
        assertEquals(LabOcrUiState.Idle, runner.state.value)
    }

    @Test
    fun oneRunAtATimeAndResetIsIgnoredMidRun() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val service = FakeService(result = result, gate = gate)
        val runner = LabOcrRunner(service)
        val job = launch { runner.extract(image) }
        while (runner.state.value !is LabOcrUiState.Working) yield()
        runner.reset()
        assertTrue("reset must not interrupt a run", runner.state.value is LabOcrUiState.Working)
        runner.extract(image)
        assertEquals("a second extract must not start a second run", 1, service.calls)
        gate.complete(Unit)
        job.join()
        assertEquals(LabOcrUiState.Done(result), runner.state.value)
        assertEquals(1, service.calls)
    }
}
