package app.sirrak

import android.content.Context
import app.sirrak.core.models.DownloadReasons
import app.sirrak.core.models.DownloadTask
import app.sirrak.core.models.DownloadTaskPhase
import app.sirrak.downloads.DownloadBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * 2.1.0: the "finished" and "failed" half of the download feedback the 2.0.0 device test found
 * missing. It watches the persisted queue (the same list the Downloads page renders) and posts one
 * result notification per transition into INSTALLED or FAILED.
 *
 * Why here and not inside the foreground service: [app.sirrak.DownloadService] sees only the
 * downloader, and the downloader reaching VERIFIED is not "installed" — the import into the model
 * store can still fail, and the service stops before that happens. The queue is the honest source:
 * INSTALLED is written only after the store accepted the file, and FAILED carries the stable reason
 * the row shows.
 *
 * The first emission is seeded without notifying. A process start can load days-old INSTALLED rows
 * from disk; replaying a "download complete" alert for them would be a false claim about now.
 */
class DownloadResultsNotifier(
    private val context: Context,
    bridge: DownloadBridge,
    scope: CoroutineScope,
) {

    private val lastPhases = mutableMapOf<String, DownloadTaskPhase>()
    private var seeded = false

    init {
        scope.launch {
            bridge.tasks().collect { tasks -> onTasks(tasks) }
        }
    }

    private fun onTasks(tasks: List<DownloadTask>) {
        if (!seeded) {
            tasks.forEach { lastPhases[it.id] = it.phase }
            seeded = true
            return
        }
        tasks.forEach { task ->
            when (downloadResultFor(lastPhases[task.id], task.phase, task.errorCode)) {
                DownloadResultKind.COMPLETED ->
                    DownloadNotifications.completed(context, task.displayName)

                DownloadResultKind.FAILED ->
                    DownloadNotifications.failed(context, task.displayName)

                DownloadResultKind.NOT_INSTALLED ->
                    DownloadNotifications.notInstalled(context, task.displayName)

                null -> Unit
            }
            lastPhases[task.id] = task.phase
        }
        val present = tasks.mapTo(HashSet()) { it.id }
        lastPhases.keys.retainAll(present)
    }

}

/** What the reader should be told about one queue-row transition; null means "nothing". */
internal enum class DownloadResultKind { COMPLETED, FAILED, NOT_INSTALLED }

/**
 * The pure decision behind [DownloadResultsNotifier], kept as a top-level function so the JVM tests
 * cover every transition without an Android Context: a loaded history row never alerts, an import is
 * the only success, and any row the user queued or that was running and then failed is reported. A
 * queued row can fail before bytes move (offline mode, a refused start), and that silent failure was
 * exactly the 2026-12-10 report.
 */
internal fun downloadResultFor(
    previous: DownloadTaskPhase?,
    current: DownloadTaskPhase,
    errorCode: String? = null,
): DownloadResultKind? = when {
    previous == null || previous == current -> null
    current == DownloadTaskPhase.INSTALLED -> DownloadResultKind.COMPLETED
    // SI-P1-3: the transfer succeeded and only the install step failed. "Download did not finish"
    // was false for this code, so it gets its own result sentence instead of the failure one.
    current == DownloadTaskPhase.FAILED && errorCode == DownloadReasons.IMPORT_FAILED ->
        DownloadResultKind.NOT_INSTALLED
    current == DownloadTaskPhase.FAILED && previous in ATTEMPTED_PHASES -> DownloadResultKind.FAILED
    else -> null
}

/** Phases that mean "the user asked for this download and it was attempted". */
private val ATTEMPTED_PHASES = setOf(
    DownloadTaskPhase.QUEUED,
    DownloadTaskPhase.ACTIVE,
    DownloadTaskPhase.VERIFYING,
)

