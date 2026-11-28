package app.sirrak.core.models

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * B4: the pure auto-resume decision. These are the cases the Android onboarding screen feeds in from
 * the lifecycle and the connectivity callback, kept on the JVM so the rules cannot drift from the UI.
 */
class DownloadAutoResumeTest {

    private fun should(
        reason: String?,
        foreground: Boolean = true,
        unmetered: Boolean = true,
        alreadyAutoResumed: Boolean = false,
    ): Boolean = DownloadAutoResume.shouldAutoResume(reason, foreground, unmetered, alreadyAutoResumed)

    @Test
    fun meteredParkInForegroundOnWifiResumesOnce() {
        assertTrue(should(DownloadReasons.NOT_UNMETERED))
        assertFalse(should(DownloadReasons.NOT_UNMETERED, alreadyAutoResumed = true))
    }

    @Test
    fun everyOtherReasonIsNeverAutoResumed() {
        val reasons = listOf(
            null,
            DownloadReasons.NETWORK,
            DownloadReasons.HTTP,
            DownloadReasons.CHECKSUM,
            DownloadReasons.STORAGE_LOW,
            DownloadReasons.IO,
            DownloadReasons.CANCELLED,
            DownloadReasons.INVALID_MODEL,
            DownloadReasons.HTTP_AUTH,
            DownloadReasons.HTTP_NOT_FOUND,
            DownloadReasons.HTTP_RATE_LIMITED,
            DownloadReasons.HTTP_SERVER,
            DownloadReasons.RANGE_UNSUPPORTED,
            DownloadReasons.OFFLINE_MODE,
            DownloadReasons.http(429),
            DownloadReasons.http(503),
        )
        reasons.forEach { reason ->
            assertFalse("must not auto-resume $reason", should(reason))
        }
    }

    @Test
    fun aBackgroundScreenNeverAutoResumes() {
        assertFalse(should(DownloadReasons.NOT_UNMETERED, foreground = false))
    }

    @Test
    fun aMeteredLinkNeverAutoResumes() {
        assertFalse(should(DownloadReasons.NOT_UNMETERED, unmetered = false))
    }

    @Test
    fun autoResumeReplaysTheSameConsentAnswer() {
        // The only answer on record for a NOT_UNMETERED park is "no metered transfer"; the replay must
        // pass that same answer instead of turning it into permission.
        assertFalse(DownloadAutoResume.allowMeteredForAutoResume())
    }
}
