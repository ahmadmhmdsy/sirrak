package app.sirrak

import app.sirrak.core.runtime.UpdateCheckResult
import app.sirrak.core.runtime.UpdateChecker
import app.sirrak.core.runtime.UpdateRelease
import app.sirrak.core.runtime.UpdateSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateServiceTest {

    private class FakeSettings(enabled: Boolean = true) : UpdateSettings {
        private val _enabled = MutableStateFlow(enabled)
        override val enabled: StateFlow<Boolean> = _enabled.asStateFlow()
        private val _lastChecked = MutableStateFlow<Long?>(null)
        override val lastCheckedAtMs: StateFlow<Long?> = _lastChecked.asStateFlow()
        private val _notified = MutableStateFlow<String?>(null)
        override val notifiedVersion: StateFlow<String?> = _notified.asStateFlow()

        override fun setEnabled(enabled: Boolean) {
            _enabled.value = enabled
        }

        override fun recordChecked(atMs: Long, notifiedVersion: String?) {
            _lastChecked.value = atMs
            if (notifiedVersion != null) _notified.value = notifiedVersion
        }
    }

    private class FakeChecker(
        var result: UpdateCheckResult,
    ) : UpdateChecker {
        var calls = 0
        override suspend fun latest(currentVersion: String): UpdateCheckResult {
            calls++
            return result
        }
    }

    private val release = UpdateRelease(
        versionName = "2.4.0",
        tagName = "v2.4.0",
        releaseUrl = "https://github.com/ahmadmhmdsy/sirrak/releases/tag/v2.4.0",
    )

    @Test
    fun aNewerReleaseIsStoredAndAnnouncedOnce() = runBlocking {
        val settings = FakeSettings()
        val checker = FakeChecker(UpdateCheckResult.Available(release))
        val announced = mutableListOf<UpdateRelease>()
        val service = UpdateService(
            settings = settings,
            checker = checker,
            currentVersion = "2.3.0",
            scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined),
            clock = { 1_000L },
            onAvailable = { announced += it },
        )

        val result = service.runCheck()

        assertEquals(UpdateCheckResult.Available(release), result)
        assertEquals(1_000L, settings.lastCheckedAtMs.value)
        assertEquals("2.4.0", settings.notifiedVersion.value)
        assertEquals(listOf(release), announced)
        assertEquals(result, service.state.value)
        assertFalse(service.checking.value)

        // The same release a second time is not announced again.
        service.runCheck()
        assertEquals(1, announced.size)
    }

    @Test
    fun upToDateRecordsTheCheckAndDoesNotAnnounce() = runBlocking {
        val settings = FakeSettings()
        val service = UpdateService(
            settings = settings,
            checker = FakeChecker(UpdateCheckResult.UpToDate("2.3.0")),
            currentVersion = "2.3.0",
            scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined),
            clock = { 5L },
            onAvailable = { error("nothing to announce") },
        )
        service.runCheck()
        assertEquals(5L, settings.lastCheckedAtMs.value)
        assertNull(settings.notifiedVersion.value)
    }

    @Test
    fun anOfflineRefusalDoesNotRecordACheck() = runBlocking {
        val settings = FakeSettings()
        val service = UpdateService(
            settings = settings,
            checker = FakeChecker(UpdateCheckResult.Failed(app.sirrak.core.runtime.UpdateFailureReason.OFFLINE_ONLY)),
            currentVersion = "2.4.0",
            scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined),
            clock = { 9L },
            onAvailable = { error("nothing to announce") },
        )
        val result = service.runCheck()
        assertTrue(result is UpdateCheckResult.Failed)
        // Nothing was sent, so the page must not claim a check happened; the next app open retries.
        assertNull(settings.lastCheckedAtMs.value)
        assertTrue(UpdateService.openCheckDue(enabled = true, lastCheckedAtMs = null, nowMs = 10L))
    }

    @Test
    fun openCheckRespectsTheSwitchAndTheInterval() {
        assertFalse(UpdateService.openCheckDue(enabled = false, lastCheckedAtMs = null, nowMs = 10L))
        assertTrue(UpdateService.openCheckDue(enabled = true, lastCheckedAtMs = null, nowMs = 10L))
        val last = 1_000_000L
        assertFalse(
            UpdateService.openCheckDue(
                enabled = true,
                lastCheckedAtMs = last,
                nowMs = last + UpdateService.OPEN_CHECK_INTERVAL_MS - 1,
            ),
        )
        assertTrue(
            UpdateService.openCheckDue(
                enabled = true,
                lastCheckedAtMs = last,
                nowMs = last + UpdateService.OPEN_CHECK_INTERVAL_MS,
            ),
        )
        // A clock that moved backwards must not silence the check for a whole day.
        assertTrue(UpdateService.openCheckDue(enabled = true, lastCheckedAtMs = 10_000L, nowMs = 5_000L))
    }
}
