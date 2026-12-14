package app.sirrak

import app.sirrak.core.runtime.UpdateCheckResult
import app.sirrak.core.runtime.UpdateChecker
import app.sirrak.core.runtime.UpdateFailureReason
import app.sirrak.core.runtime.UpdateRelease
import app.sirrak.core.runtime.UpdateSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Owns the optional update check: the enabled switch, the on-open and manual triggers, one in-flight
 * check at a time, the last answer for the settings page, and the one notification a newer release
 * earns. All of its state is observable; the UI never polls and never reads GitHub itself.
 *
 * Rate limit (honest copy): when the check is on, merely opening the app asks GitHub at most once
 * every [OPEN_CHECK_INTERVAL_MS]; a manual "check now" always runs. Turning the switch off stops
 * both triggers immediately and no request is made after that point.
 */
class UpdateService(
    private val settings: UpdateSettings,
    private val checker: UpdateChecker,
    private val currentVersion: String,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
    private val onAvailable: (UpdateRelease) -> Unit = {},
) {

    // P1-I-3: start from the persisted answer, so a restart cannot show "last checked" and "not
    // checked yet" together, and a found release stays visible after the process is gone.
    private val _state = MutableStateFlow<UpdateCheckResult?>(settings.lastResult.value)
    val state: StateFlow<UpdateCheckResult?> = _state.asStateFlow()

    private val _checking = MutableStateFlow(false)
    val checking: StateFlow<Boolean> = _checking.asStateFlow()

    private val mutex = Mutex()
    private var job: Job? = null

    /**
     * Called once from the activity's onCreate. Does nothing while the switch is off; otherwise it
     * respects the interval so opening the app ten times in a minute is still one request.
     */
    fun onAppOpened() {
        if (!openCheckDue(settings.enabled.value, settings.lastCheckedAtMs.value, clock())) return
        check()
    }

    /** The settings page's manual action; always runs, even inside the on-open interval. */
    fun check() {
        if (job?.isActive == true) return
        job = scope.launch { runCheck() }
    }

    /**
     * Stops an in-flight check (2.6.0 interaction P2-I-4). Turning the switch off must stop the
     * request it started, not merely hide the switch: a result that arrives after opt-out would
     * record a check and post a notification the user has just declined.
     */
    fun cancel() {
        job?.cancel()
        job = null
    }

    /** One check, serialised with any other. Exposed so a test drives it without a scope. */
    suspend fun runCheck(): UpdateCheckResult = mutex.withLock {
        _checking.value = true
        try {
            val result = checker.latest(currentVersion)
            // A refused offline-only check did not happen: recording it as "last checked" would lie
            // on the page and silence the next on-open check for twelve hours after nothing ran.
            if (result is UpdateCheckResult.Failed &&
                result.reason == UpdateFailureReason.OFFLINE_ONLY
            ) {
                _state.value = result
                return@withLock result
            }
            // The opt-out may have landed while the request was in flight. Its result is not an
            // answer the user asked for, so it is neither stored nor announced.
            if (!settings.enabled.value) return@withLock result
            val announce = result is UpdateCheckResult.Available &&
                settings.notifiedVersion.value != result.release.versionName
            settings.recordChecked(
                atMs = clock(),
                notifiedVersion = if (announce) (result as UpdateCheckResult.Available).release.versionName else null,
                result = result,
            )
            _state.value = result
            if (announce) onAvailable((result as UpdateCheckResult.Available).release)
            result
        } finally {
            _checking.value = false
        }
    }

    companion object {
        /** Opening the app twice inside this window makes one request, not two. */
        const val OPEN_CHECK_INTERVAL_MS = 12L * 60L * 60L * 1000L

        /** Pure decision behind [onAppOpened], so the interval is tested without a coroutine. */
        internal fun openCheckDue(enabled: Boolean, lastCheckedAtMs: Long?, nowMs: Long): Boolean {
            if (!enabled) return false
            if (lastCheckedAtMs == null) return true
            val since = nowMs - lastCheckedAtMs
            return since < 0L || since >= OPEN_CHECK_INTERVAL_MS
        }
    }
}
