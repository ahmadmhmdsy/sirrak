package app.sirrak

import app.sirrak.core.models.DownloadTask
import app.sirrak.core.models.DownloadTaskPhase
import app.sirrak.downloads.StartOutcome
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * C4 rows 6+10 (docs/50 §7.3): a download tap produces one sentence. The trap this locks down is that
 * DownloadBridge.enqueue already pumps the queue, so on an approved network the row the user just asked
 * for is the active one by the time the screen re-checks the start; a second startWithOutcome then comes
 * back as Busy naming that same row. Reporting that as "another download is running, queued" is the old
 * residual-6 error in new clothes. Only a different active row is a queue event.
 */
class StartReportClassificationTest {

    private fun task(id: String, phase: DownloadTaskPhase) = DownloadTask(
        id = id,
        entryId = id,
        displayName = id,
        repo = "org/$id",
        fileName = "$id.gguf",
        sizeBytes = 1_000L,
        phase = phase,
        createdAt = 0L,
        updatedAt = 0L,
    )

    @Test
    fun `the row the pump just started reports a start, not a queue event`() {
        val row = task("qwen", DownloadTaskPhase.ACTIVE)

        val report = classifyStartOutcome(StartOutcome.Busy(row), activeTask = row, metered = false)

        assertEquals(StartReport.Started(onMeteredNetwork = false), report)
    }

    @Test
    fun `the same self-start on a metered connection keeps the honest network`() {
        val row = task("qwen", DownloadTaskPhase.VERIFYING)

        val report = classifyStartOutcome(StartOutcome.Busy(row), activeTask = row, metered = true)

        assertEquals(StartReport.Started(onMeteredNetwork = true), report)
    }

    @Test
    fun `a second row behind a different active transfer stays queued`() {
        val other = task("other", DownloadTaskPhase.ACTIVE)
        val waiting = task("qwen", DownloadTaskPhase.QUEUED)

        val report = classifyStartOutcome(StartOutcome.Busy(waiting), activeTask = other, metered = false)

        assertEquals(StartReport.Queued(waiting), report)
    }

    @Test
    fun `a Busy naming a row that does not hold the slot is still queued`() {
        val waiting = task("qwen", DownloadTaskPhase.QUEUED)

        val report = classifyStartOutcome(StartOutcome.Busy(waiting), activeTask = waiting, metered = false)

        assertEquals(StartReport.Queued(waiting), report)
    }

    @Test
    fun `metered without consent asks for the dialog`() {
        val row = task("qwen", DownloadTaskPhase.QUEUED)

        val report = classifyStartOutcome(StartOutcome.MeteredNeedsConsent(row), activeTask = null, metered = true)

        assertEquals(StartReport.NeedsConsent(row), report)
    }

    @Test
    fun `a direct start passes its network through`() {
        val report = classifyStartOutcome(StartOutcome.Started(onMeteredNetwork = true), activeTask = null, metered = false)

        assertEquals(StartReport.Started(onMeteredNetwork = true), report)
    }

    @Test
    fun `a blocked start names the policy and does not read as a queue event`() {
        val row = task("qwen", DownloadTaskPhase.QUEUED)

        val report = classifyStartOutcome(
            StartOutcome.Blocked(row, app.sirrak.core.models.DownloadReasons.OFFLINE_MODE),
            activeTask = null,
            metered = false,
        )

        assertEquals(StartReport.Blocked(app.sirrak.core.models.DownloadReasons.OFFLINE_MODE), report)
    }

    @Test
    fun `an attempt that produced no transfer has nothing to say`() {
        assertEquals(StartReport.None, classifyStartOutcome(StartOutcome.NotQueued(null), null, metered = true))
        assertEquals(StartReport.None, classifyStartOutcome(StartOutcome.Failed(null), null, metered = true))
    }
}
