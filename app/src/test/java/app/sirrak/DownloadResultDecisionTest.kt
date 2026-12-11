package app.sirrak

import app.sirrak.core.models.DownloadReasons
import app.sirrak.core.models.DownloadTaskPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 2.1.0: the result-notification decision. The 2026-12-10 report was about a silent finish; these
 * cases make sure the fix cannot alert on history, cannot miss a real result, and never turns a
 * queue rejection into a false "transfer failed" claim.
 */
class DownloadResultDecisionTest {

    @Test
    fun `a completed import is a result`() {
        assertEquals(
            DownloadResultKind.COMPLETED,
            downloadResultFor(DownloadTaskPhase.ACTIVE, DownloadTaskPhase.INSTALLED),
        )
        assertEquals(
            DownloadResultKind.COMPLETED,
            downloadResultFor(DownloadTaskPhase.VERIFYING, DownloadTaskPhase.INSTALLED),
        )
    }

    @Test
    fun `a running row that fails is a result`() {
        assertEquals(
            DownloadResultKind.FAILED,
            downloadResultFor(DownloadTaskPhase.ACTIVE, DownloadTaskPhase.FAILED),
        )
        assertEquals(
            DownloadResultKind.FAILED,
            downloadResultFor(DownloadTaskPhase.VERIFYING, DownloadTaskPhase.FAILED),
        )
    }

    @Test
    fun `a queued row that failed was still an attempt the user asked for`() {
        // 2.1.0: the report was "retry did nothing and said nothing". A row rejected before bytes move
        // (offline mode, a refused start) is exactly when a result is most needed, so it notifies too.
        assertEquals(
            DownloadResultKind.FAILED,
            downloadResultFor(DownloadTaskPhase.QUEUED, DownloadTaskPhase.FAILED),
        )
    }

    @Test
    fun `an import failure is its own result, not a failed download`() {
        // SI-P1-3: the transfer had finished and verified; only the store rejected it.
        assertEquals(
            DownloadResultKind.NOT_INSTALLED,
            downloadResultFor(
                DownloadTaskPhase.VERIFYING,
                DownloadTaskPhase.FAILED,
                DownloadReasons.IMPORT_FAILED,
            ),
        )
        // Same phases without the code still mean a transfer failure.
        assertEquals(
            DownloadResultKind.FAILED,
            downloadResultFor(DownloadTaskPhase.VERIFYING, DownloadTaskPhase.FAILED, "network"),
        )
    }

    @Test
    fun `history and unchanged phases are silent`() {
        assertNull(downloadResultFor(null, DownloadTaskPhase.INSTALLED))
        assertNull(downloadResultFor(null, DownloadTaskPhase.FAILED))
        assertNull(downloadResultFor(DownloadTaskPhase.ACTIVE, DownloadTaskPhase.ACTIVE))
        assertNull(downloadResultFor(DownloadTaskPhase.FAILED, DownloadTaskPhase.QUEUED))
        assertNull(downloadResultFor(DownloadTaskPhase.ACTIVE, DownloadTaskPhase.CANCELLED))
    }
}
