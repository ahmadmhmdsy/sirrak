package app.sirrak.downloads

import app.sirrak.core.models.CatalogueEntry
import app.sirrak.core.models.DownloadPhase
import app.sirrak.core.models.DownloadProgress
import app.sirrak.core.models.DownloadQueue
import app.sirrak.core.models.DownloadQueueService
import app.sirrak.core.models.DownloadReasons
import app.sirrak.core.models.DownloadTask
import app.sirrak.core.models.DownloadTaskPhase
import app.sirrak.core.models.EnqueueResult
import app.sirrak.core.models.ModelCatalogueProvider
import app.sirrak.core.models.QueueStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * The one downloader the bridge is allowed to drive.
 *
 * It is a host-owned adapter over the network engine, not the engine itself, for two reasons: the
 * bridge stays pure Kotlin (so this file's logic is JVM-testable and does not import `android.*`),
 * and the engine can be replaced without teaching the queue about it.
 *
 * [unmetered] is read at every start decision because the bridge must never begin a transfer the user
 * did not consent to: a metered connection means "wait for the UI", not "guess".
 */
interface DownloadPort {
    val progress: StateFlow<DownloadProgress?>
    val unmetered: Boolean

    /**
     * Starts one transfer. [authorization] is the Hugging Face token for a gated repository; it is
     * memory-only and flowing it here is what makes a gated download work at all (P1-02) - before,
     * the token stopped at the browse page and the transfer answered 401.
     */
    fun start(entry: CatalogueEntry, allowMetered: Boolean, authorization: String = "")
    fun pause()
    fun resume()
    fun cancel()
    fun clear()

    /**
     * SI-P0-1: the bytes [entry] would really resume from: its staging `.part` file, or 0 when the file
     * no longer exists. -1 means "this port cannot tell", and the bridge then leaves a row's byte count
     * alone rather than inventing a number. A displayed percentage is a promise that the next start
     * continues from there; a queue row whose part file was deleted must not keep claiming it.
     */
    fun partialBytes(entry: CatalogueEntry): Long = -1L
}

/**
 * P1-14: what a start attempt actually did. The screen decides from this answer instead of a network
 * snapshot taken when the consent dialog opened, so the metered question is decided by the transfer
 * that is about to run. [Started] also says which link it really uses, so the UI can state the truth
 * ("started on Wi-Fi", "started on mobile data with your permission") instead of promising a
 * one-shot decision it cannot keep.
 */
sealed interface StartOutcome {
    data class Started(val onMeteredNetwork: Boolean) : StartOutcome

    /** The connection is metered and no consent is held: the row stays QUEUED and the UI must ask. */
    data class MeteredNeedsConsent(val task: DownloadTask) : StartOutcome

    /** Another row is transferring; the user needs to wait, not to retry blindly. */
    data class Busy(val task: DownloadTask) : StartOutcome

    /** The row is not queued any more (paused, cancelled, already started by the pump). */
    data class NotQueued(val task: DownloadTask?) : StartOutcome

    /** The port refused or the queue write failed; the row now carries its stable failure code. */
    data class Failed(val task: DownloadTask?) : StartOutcome

    /**
     * SI-P0-1: a policy seam refused the start before any byte moved (currently the offline-only switch).
     * The row stays QUEUED, so the user can change the policy and tap again; the screen says which policy
     * answered instead of leaving the tap silent.
     */
    data class Blocked(val task: DownloadTask, val reason: String) : StartOutcome
}

/**
 * The host-side owner of the persisted [DownloadQueue], and the only code that drives a single
 * [DownloadPort]. The screen and the adoption coordinator talk to this bridge, never to both sides
 * directly.
 *
 * Why a bridge exists at all: the queue records durable intent (what the user asked for, what is
 * installed, what must be resumed later), while the downloader knows how to move bytes for exactly
 * one transfer. Before this, the screen held the only copy of that state, so a second request was
 * silently dropped (G3) and process death lost everything (G5). The bridge is the seam that turns
 * "move one transfer" into "one visible row per request, one running at a time, all of it saved".
 *
 * What it does not do: verification, import into the model store and cleanup belong to the adoption
 * coordinator. The downloader's INSTALLED snapshot is ignored here; the coordinator finishes the job
 * and calls [markInstalled] (or [markFailed]) so the queue row matches reality.
 *
 * Threading: [DownloadQueue] is synchronous and not thread-safe, while the progress collector and the
 * host both call in from different dispatchers, so every read-modify-write goes through one lock. The
 * lock only protects the queue; where possible the downloader is called outside it.
 *
 * Store failures are not swallowed. A failed write reaches the caller *after* the in-memory list and
 * [tasks] flow were refreshed, so the UI shows what the queue actually holds, and the next successful
 * write persists the full snapshot again. The one exception is progress ticks from the collector:
 * those are best-effort, because a transient disk error must not kill the only observer of a running
 * transfer.
 */
class DownloadBridge(
    private val store: QueueStore,
    private val port: DownloadPort,
    private val catalogue: ModelCatalogueProvider,
    private val clock: () -> Long,
    scope: CoroutineScope,
    /** C1-O1/P2: the coalescer's timing seam; production schedules on [scope], tests drive it by hand. */
    scheduler: WriteScheduler = ScopeWriteScheduler(scope),
    /**
     * SI-P0-1: the policy seam that must be consulted before a transfer starts, at this bridge rather
     * than only inside the downloader. Production passes the same [app.sirrak.core.models.NetworkPolicy]
     * the port reads; a non-null answer parks the pump and answers a start with [StartOutcome.Blocked].
     */
    private val blockedReason: () -> String? = { null },
) : DownloadQueueService {
    /** SI-P0-1: rows whose displayed bytes are a resume point the next start will use. */
    private val resumablePhases = setOf(
        DownloadTaskPhase.QUEUED,
        DownloadTaskPhase.PAUSED,
        DownloadTaskPhase.FAILED,
    )


    /**
     * C1-O1/P2: the bridge sits between the queue and the disk. [DownloadQueue] still persists every
     * mutation, but the wrapper lets the bridge mark the progress-tick writes: those are coalesced to
     * at most one leading and one trailing write per [CoalescingQueueStore.WINDOW_MILLIS], while every
     * phase change, failure, cancel, remove and load repair writes through immediately. The queue stays
     * pure - it owns no clock and knows nothing about throttling; the wrapper is the only new timing seam.
     */
    private val writes = CoalescingQueueStore(store, clock, scheduler)
    private val queue = DownloadQueue(writes, clock)
    private val lock = Any()

    /**
     * Gated-repository tokens for queued rows, keyed by task id. Deliberately memory-only: docs/31
     * forbids persisting secrets, and a lost token after process death degrades honestly (the next
     * attempt answers 401 and the row names "token required", P1-02/P1-03).
     */
    private val tokens = mutableMapOf<String, String>()

    /**
     * 1.4.0: the user's "download on mobile data" answer covers the whole queue they can see, not one
     * row. It is memory-only on purpose: a process restart must ask again, because mobile-data consent
     * is not durable intent. It is cleared when the queue drains and whenever the user pauses, cancels
     * or removes the active row, so the automatic hand-off can never keep spending data after the user
     * intervened. [pump] is the only reader; [startWithOutcome] is the only writer.
     */
    @Volatile
    private var meteredConsent = false

    /**
     * P1-16: the codes the last [load] could not restore (corrupt snapshot, unreadable store, skipped
     * rows). A flow rather than only the callback keeps the warning row visible across recomposition
     * and process start; it clears only when the user clears the list or a later load is clean.
     */
    private val mutableRestoreProblems = MutableStateFlow<List<String>>(emptyList())
    private val mutableTasks = MutableStateFlow<List<DownloadTask>>(emptyList())
    private val tasksFlow = mutableTasks.asStateFlow()

    init {
        scope.launch {
            port.progress.collect { progress ->
                if (progress != null) {
                    runCatching { onProgress(progress) }
                }
            }
        }
    }

    /**
     * The rows to render, refreshed after every mutation: running first, then waiting, then
     * paused/verifying, then finished, stable by creation time within a phase. Same order as
     * [DownloadQueue.tasks], so the UI never re-implements it.
     */
    override fun tasks(): StateFlow<List<DownloadTask>> = tasksFlow

    /**
     * M3a 3.4: the port's live snapshot, forwarded unchanged so the Downloads row and the header chip
     * can show the measured speed and ETA. It is transient by design: the durable state stays in
     * [tasks], so this flow never rewrites a row and a lost sample cannot change a phase.
     */
    val progress: StateFlow<DownloadProgress?> get() = port.progress

    /** The running row, or null when the queue is idle. */
    override fun active(): DownloadTask? = mutate { queue.active() }

    /**
     * Reads the saved queue and repairs what process death can leave behind.
     *
     * A persisted ACTIVE row means "was running when the process died"; there is no transfer behind
     * it any more, and docs/31 forbids silently resuming bytes the user did not re-authorise. So it
     * becomes PAUSED with its byte count intact and [DownloadTask.interrupted] set (B5): the next
     * start continues from the partial file, but only after a tap, and until then the row says the app
     * stopped it rather than pretending the user asked for a pause. A failed repair write is tolerated
     * the same way the queue tolerates it — the row is PAUSED in memory and the next start tries to
     * save again — because a broken disk must not crash app startup. [problems] carries the queue's
     * stable codes (corrupt snapshot, unreadable store, duplicate active rows) so the host can log them
     * without this class owning a logger.
     */
    fun load(problems: (List<String>) -> Unit) {
        val codes = mutate {
            val codes = queue.load()
            queue.tasks()
                .filter { it.phase == DownloadTaskPhase.ACTIVE }
                .forEach { runCatching { queue.markInterrupted(it.id) } }
            // SI-P0-1: the row's byte count is the resume point it promises. After a restart, a staging
            // directory cleanup or a cancel through another layer, the .part file may be gone while the
            // serialized row still names its old bytes. Reconcile every unfinished row with the bytes on
            // disk: 0 when there is nothing to resume, the real length when it differs. A port that cannot
            // answer (-1) keeps the saved value, because guessing would be a worse lie than the stale one.
            queue.tasks()
                .filter { it.phase in resumablePhases }
                .forEach { task ->
                    val actual = runCatching { port.partialBytes(entryFor(task)) }.getOrDefault(-1L)
                    if (actual >= 0L && actual != task.downloadedBytes) {
                        runCatching { queue.reconcileBytes(task.id, actual) }
                    }
                }
            codes
        }
        mutableRestoreProblems.value = codes
        problems(codes)
        // 1.4.0: a QUEUED row is durable intent the user already expressed, so a process start on an
        // unmetered network hands it the free slot without another tap. PAUSED/interrupted rows are
        // deliberately not started here: those bytes need the user's re-authorisation (B5).
        pump()
    }

    /**
     * P1-16: non-empty when the saved list could not be read or some rows were skipped. The Downloads
     * segment renders one warning row (files on disk are unaffected) with a clear action.
     */
    fun restoreProblems(): StateFlow<List<String>> = mutableRestoreProblems

    /**
     * Adds [entry] as one visible row and persists it before returning. The task id is the catalogue
     * id, so one request per entry maps to one row; a second request returns the existing row instead
     * of a second transfer nobody can tell apart (defect G3).
     *
     * A projector is a second file of the same entry, so its caller passes a synthetic entry with a
     * distinct id (for example `"<entry.id>:mmproj"`), the projector's file name and size; the bridge
     * then uses that id as the task id and rebuilds the downloader entry from the row if the
     * catalogue does not list it.
     *
     * On a successful add the bridge pumps: on Wi-Fi the transfer starts without another tap, on a
     * metered connection the row stays QUEUED so the UI can ask for consent first.
     */
    fun enqueue(entry: CatalogueEntry, authorization: String? = null): EnqueueResult {
        val result = mutate {
            val now = clock()
            val added = queue.enqueue(
                DownloadTask(
                    id = entry.id,
                    entryId = entry.id,
                    displayName = entry.displayName,
                    repo = entry.repo,
                    fileName = entry.fileName,
                    sizeBytes = entry.sizeBytes,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            // Attach the token even when the row already exists: a retry after a 401 may be the first
            // time the user supplied one. Rows are keyed by entry id, so this cannot cross files.
            if (!authorization.isNullOrBlank()) tokens[entry.id] = authorization
            added
        }
        if (result is EnqueueResult.Added) pump()
        return result
    }

    /**
     * P0-4: the one call a host surface makes when it has already asked the metered question.
     * [allowMetered] is the user's answer, not a guess: on an unmetered network the row starts on its
     * own, on a metered one it starts only when [allowMetered] is true. A declined answer leaves the
     * row QUEUED (visible, honest) instead of failing or retrying silently.
     */
    override fun requestDownload(
        entry: CatalogueEntry,
        allowMetered: Boolean,
        authorization: String?,
    ): EnqueueResult {
        val result = enqueue(entry, authorization)
        if (result is EnqueueResult.Added && allowMetered) start(entry.id, allowMetered = true)
        return result
    }

    /** Whether the transfer policy would ask the user before starting: the host's consent gate. */
    override fun metered(): Boolean = !port.unmetered

    /**
     * Starts one QUEUED task after an explicit user action. [allowMetered] is that consent: without
     * it a metered connection refuses the start and the row stays QUEUED.
     *
     * Refused (false) when another task is already running, when the connection is metered and
     * consent was not given, or when the id is not a QUEUED row. A port that refuses to start, or a
     * store that fails while the row is handed over, is recorded as an IO failure so the row never
     * sits ACTIVE with no transfer behind it.
     */
    fun start(id: String, allowMetered: Boolean): Boolean =
        startWithOutcome(id, allowMetered) is StartOutcome.Started

    /**
     * P1-14: the decision is taken at the transfer, from the port's current policy, not from the UI's
     * earlier network snapshot. A metered connection without consent refuses the start and leaves the
     * row QUEUED, so the screen can re-ask with the real state; a row that is running elsewhere or no
     * longer queued is named instead of failing silently.
     */
    fun startWithOutcome(id: String, allowMetered: Boolean): StartOutcome {
        var token: String? = null
        var entry: CatalogueEntry? = null
        val decision = mutate {
            val task = queue.tasks().firstOrNull { it.id == id }
                ?: return@mutate StartOutcome.NotQueued(null)
            if (queue.active() != null) return@mutate StartOutcome.Busy(task)
            if (task.phase != DownloadTaskPhase.QUEUED) return@mutate StartOutcome.NotQueued(task)
            // SI-P0-1: the same policy the pump reads, asked at the tap as well, so a start never relies
            // on the downloader's later refusal to keep the row honest.
            blockedReason()?.let { blocked -> return@mutate StartOutcome.Blocked(task, blocked) }
            if (!port.unmetered && !allowMetered) {
                return@mutate StartOutcome.MeteredNeedsConsent(task)
            }
            if (!startInQueue(id)) return@mutate StartOutcome.NotQueued(task)
            token = tokens[id]
            entry = entryFor(task)
            StartOutcome.Started(onMeteredNetwork = !port.unmetered)
        }
        if (decision !is StartOutcome.Started) return decision
        val resolved = entry
        if (resolved == null) {
            mutate { queue.fail(id, DownloadReasons.IO) }
            return StartOutcome.Failed(mutate { queue.tasks().firstOrNull { it.id == id } })
        }
        val started = runCatching { port.start(resolved, allowMetered, token.orEmpty()) }
        if (started.isFailure) {
            mutate { queue.fail(id, DownloadReasons.IO) }
            return StartOutcome.Failed(mutate { queue.tasks().firstOrNull { it.id == id } })
        }
        // 1.4.0: the explicit "download on mobile data" answer also authorises the queued rows behind
        // this one; a metered automatic start after it is still the user's decision, not a new spend.
        if (decision.onMeteredNetwork && allowMetered) meteredConsent = true
        return decision
    }

    /**
     * 1.4.0: the queue's automatic hand-off. One transfer at a time stays the rule; when the slot is
     * free this starts the head of the waiting list, but only on a network the user approved:
     * an unmetered link always qualifies, a metered one only while [meteredConsent] holds from an
     * explicit in-process "download on mobile data" answer. A failed or cancelled row never blocks the
     * rows behind it; a failure is left visible for the user and is not retried silently.
     *
     * Idle is the only place [meteredConsent] is dropped here, so consent cannot outlive the queue it
     * covered; pause/cancel/remove drop it earlier, and a process restart starts without it.
     */
    fun pump() {
        val plan = mutate {
            when {
                queue.active() != null || portRunning() -> PumpPlan.WAITING
                queue.tasks().none { it.phase == DownloadTaskPhase.QUEUED } -> PumpPlan.IDLE
                // SI-P0-1: a policy seam blocks the whole queue, not one row. The queued row keeps its
                // place and its bytes; no transfer is attempted until the policy changes.
                blockedReason() != null -> PumpPlan.WAITING
                !port.unmetered && !meteredConsent -> PumpPlan.WAITING
                else -> {
                    val head = queue.tasks().first { it.phase == DownloadTaskPhase.QUEUED }
                    PumpPlan.Start(head, allowMetered = !port.unmetered)
                }
            }
        }
        when (plan) {
            PumpPlan.IDLE -> {
                meteredConsent = false
                return
            }

            PumpPlan.WAITING -> return

            is PumpPlan.Start -> {
                start(plan.task.id, plan.allowMetered)
                // The start may have failed or raced another caller; only a queue with no work left
                // drops the consent, so "started the last row" keeps it while that row finishes.
                val idle = mutate {
                    queue.active() == null && queue.tasks().none { it.phase == DownloadTaskPhase.QUEUED }
                }
                if (idle) meteredConsent = false
            }
        }
    }

    /**
     * P1-16: the user's "clear list" on the restore warning. Drops the unreadable rows and writes an
     * empty snapshot; false when the store refuses, and the warning stays visible because the next
     * restart would otherwise resurrect the same rows.
     */
    fun clearRestoreProblems(): Boolean = runCatching {
        mutate {
            queue.reset()
            tokens.clear()
            mutableRestoreProblems.value = emptyList()
        }
    }.isSuccess

    /**
     * P1-04: the system said an unmetered network is back (registerNetworkCallback in the host). A
     * row that failed only because it was started on mobile data is re-queued and pumped; every other
     * failure keeps its row and waits for the user, so a broken URL is not retried behind their back.
     */
    fun onNetworkAvailable() {
        val notUnmetered = mutate {
            queue.tasks()
                .filter { it.phase == DownloadTaskPhase.FAILED && it.errorCode == DownloadReasons.NOT_UNMETERED }
                .map { it.id }
        }
        notUnmetered.forEach { runCatching { mutate { queue.retry(it) } } }
        pump()
    }

    /**
     * Pauses a running task (or parks a queued one) and keeps its bytes for a later resume. Pausing
     * the active row is a user intervention, so it also ends the automatic metered consent and frees
     * the slot for the next waiting row under the remaining policy (unmetered only, in that case).
     */
    fun pause(id: String): Boolean {
        var wasActive = false
        val paused = mutate {
            wasActive = queue.active()?.id == id
            val paused = queue.pause(id)
            if (paused && wasActive) port.pause()
            paused
        }
        if (paused && wasActive) {
            meteredConsent = false
            pump()
        }
        return paused
    }

    /** Re-queues a paused task; on Wi-Fi it may start again immediately, metered it waits. */
    fun resume(id: String): Boolean {
        val resumed = mutate { queue.resume(id) }
        if (resumed) pump()
        return resumed
    }

    /**
     * Cancels a task, wipes its resume point and hands the slot to the next QUEUED row. Cancelling
     * the active row is a user intervention: the automatic metered consent ends, so the remaining
     * rows auto-start only on an unmetered link.
     */
    override fun cancel(id: String): Boolean {
        var wasActive = false
        val cancelled = mutate {
            wasActive = queue.active()?.id == id
            val ok = queue.cancel(id)
            if (ok) tokens.remove(id)
            if (ok && wasActive) port.cancel()
            ok
        }
        if (cancelled) {
            if (wasActive) meteredConsent = false
            pump()
        }
        return cancelled
    }

    /** Re-queues a failed or cancelled task; on Wi-Fi it may start again immediately, metered it waits. */
    fun retry(id: String): Boolean {
        val retried = mutate { queue.retry(id) }
        if (retried) pump()
        return retried
    }

    /** Removes a row; removing the running one also stops its transfer and its metered consent. */
    fun remove(id: String): Boolean {
        var wasActive = false
        val removed = mutate {
            wasActive = queue.active()?.id == id
            val ok = queue.remove(id)
            if (ok) tokens.remove(id)
            if (ok && wasActive) port.cancel()
            ok
        }
        if (removed) {
            if (wasActive) meteredConsent = false
            pump()
        }
        return removed
    }

    /** Drops INSTALLED and CANCELLED rows; returns how many were dropped. */
    fun clearFinished(): Int = mutate { queue.clearFinished() }

    /**
     * Records that the adoption coordinator imported the file, and the store path it imported it to.
     * This is the only place a row becomes INSTALLED; the downloader's own INSTALLED snapshot is not
     * enough, because the import can still fail. The freed slot is pumped, so a queued download can
     * continue on Wi-Fi.
     */
    fun markInstalled(id: String, installedPath: String? = null): Boolean {
        val installed = mutate {
            val ok = queue.install(id, installedPath)
            if (ok) tokens.remove(id)
            ok
        }
        if (installed) pump()
        return installed
    }

    /**
     * Prunes INSTALLED rows whose file [isPresent] says the model store no longer owns — the stale
     * catalogue card after a delete. Runs under the same lock as [markInstalled], so an adoption in
     * flight cannot interleave; it removes rows only, never starts or cancels a transfer, so it needs
     * no pump. Returns the removed ids (empty when every installed row is still real).
     */
    fun reconcileInstalled(isPresent: (DownloadTask) -> Boolean): List<String> = mutate {
        val removed = queue.reconcileInstalled(isPresent)
        removed.forEach { tokens.remove(it) }
        removed
    }

    /**
     * Records that the adoption coordinator could not finish a verified download. [code] is a stable
     * lowercase reason code (for example `import_failed`), never user-facing text. 1.4.0: the freed
     * slot is handed to the next QUEUED row under the same network rule as every other hand-off; the
     * failed row stays FAILED and visible, and is never retried silently.
     */
    fun markFailed(id: String, code: String, downloadedBytes: Long? = null): Boolean {
        val failed = mutate { queue.fail(id, code, downloadedBytes) }
        if (failed) pump()
        return failed
    }

    /** The row for [entryId], so app-side callers can show the same honest failure code the queue keeps. */
    fun task(entryId: String): DownloadTask? = mutate {
        queue.tasks().firstOrNull { it.entryId == entryId }
    }

    private fun onProgress(progress: DownloadProgress) {
        mutate { handleProgress(progress) }
        // A terminal failure frees the single transfer slot; the queue moves on to the next waiting
        // row, while the failed row keeps its stable reason on screen.
        if (progress.phase == DownloadPhase.FAILED) pump()
    }

    private fun handleProgress(progress: DownloadProgress) {
        when (progress.phase) {
            DownloadPhase.QUEUED, DownloadPhase.DOWNLOADING ->
                taskFor(progress.entryId, DownloadTaskPhase.ACTIVE)?.let {
                    // C1-O1/P2: bytes move many times a second; only this path is coalesced. The phase
                    // changes below write through at once, so the durable row never lies about its phase.
                    writes.coalescingProgress { queue.updateProgress(it.id, progress.bytesDownloaded) }
                }

            DownloadPhase.VERIFYING -> taskFor(progress.entryId, DownloadTaskPhase.ACTIVE)?.let {
                queue.beginVerify(it.id)
            }

            DownloadPhase.PAUSED -> taskFor(
                progress.entryId,
                DownloadTaskPhase.ACTIVE,
                DownloadTaskPhase.QUEUED,
            )?.let { queue.pause(it.id) }

            DownloadPhase.FAILED -> taskFor(
                progress.entryId,
                DownloadTaskPhase.ACTIVE,
                DownloadTaskPhase.VERIFYING,
                DownloadTaskPhase.QUEUED,
            )?.let {
                // P1-15: the downloader reports the bytes actually left on disk. A verification
                // failure deleted the .part file, so the row must show 0% and the retry must be
                // described as a restart from zero, not as a completion stuck at ~100%.
                queue.fail(
                    it.id,
                    progress.reason ?: DownloadReasons.IO,
                    downloadedBytes = progress.bytesDownloaded,
                )
            }

            // INSTALLED is the coordinator's signal; it imports the file and reports back through
            // markInstalled/markFailed. IDLE is also not a row: a user cancel is an action that calls
            // cancel(id), not a phase the downloader reports.
            DownloadPhase.INSTALLED, DownloadPhase.IDLE -> Unit
        }
    }

    private fun taskFor(entryId: String, vararg phases: DownloadTaskPhase): DownloadTask? =
        queue.tasks().firstOrNull { it.entryId == entryId && it.phase in phases }

    /** [DownloadQueue.start], but a failed save does not leave an ACTIVE row with nothing behind it. */
    private fun startInQueue(id: String): Boolean = try {
        queue.start(id)
    } catch (error: Exception) {
        // The row is ACTIVE in memory but the save failed; park it as a failure before rethrowing.
        runCatching { queue.fail(id, DownloadReasons.IO) }
        throw error
    }

    /**
     * Rebuilds the downloader's entry from the row. Curated entries are looked up so their checksum
     * survives to verification; a synthetic projector row is not in the catalogue, and the row
     * already carries everything the downloader needs (repo, file name, size), so it is rebuilt as
     * is. Honest limit: such a synthesized entry carries no checksum, so only its size is verified.
     */
    private fun entryFor(task: DownloadTask): CatalogueEntry {
        val curated = runCatching {
            catalogue.catalogue().models.firstOrNull { it.id == task.entryId }
        }.getOrNull()
        return curated ?: CatalogueEntry(
            id = task.entryId,
            displayName = task.displayName,
            repo = task.repo,
            fileName = task.fileName,
            sizeBytes = task.sizeBytes,
        )
    }

    private fun portRunning(): Boolean = when (port.progress.value?.phase) {
        DownloadPhase.QUEUED, DownloadPhase.DOWNLOADING, DownloadPhase.VERIFYING -> true
        else -> false
    }

    /**
     * One serialized read-modify-write of the queue. The refresh lives in `finally`: when a store
     * write throws, the caller still gets the exception, but the flow never shows a stale list, so a
     * failed save cannot turn into a UI that contradicts memory.
     */
    private inline fun <T> mutate(block: () -> T): T = synchronized(lock) {
        try {
            block()
        } finally {
            mutableTasks.value = queue.tasks()
        }
    }
}

/** What [DownloadBridge.pump] found when it looked at the queue; it is decided under the queue lock. */
private sealed interface PumpPlan {
    data object IDLE : PumpPlan
    data object WAITING : PumpPlan
    data class Start(val task: DownloadTask, val allowMetered: Boolean) : PumpPlan
}

/** A scheduled write that has not run yet; [cancel] makes room for a newer, immediate snapshot. */
fun interface ScheduledWrite {
    fun cancel()
}

/**
 * C1-O1/P2: the only timing dependency of the queue-write coalescer.
 *
 * Production schedules the trailing progress write on the bridge's coroutine scope; tests drive a fake
 * implementation by hand, so "many progress ticks produce few writes" and "the trailing write always
 * lands" are asserted without sleeping or racing a real clock.
 */
interface WriteScheduler {
    /** Runs [action] once, no earlier than [delayMillis] from now; the handle cancels it before then. */
    fun schedule(delayMillis: Long, action: () -> Unit): ScheduledWrite
}

/** The production seam: one coroutine delay on the host's scope, invisible to the queue. */
private class ScopeWriteScheduler(private val scope: CoroutineScope) : WriteScheduler {
    override fun schedule(delayMillis: Long, action: () -> Unit): ScheduledWrite {
        val job = scope.launch {
            delay(delayMillis)
            action()
        }
        return ScheduledWrite { job.cancel() }
    }
}

/**
 * C1-O1/P2: whole-snapshot write coalescer for the download queue. Pass-through by construction, so
 * [DownloadQueue] keeps its pure "every mutation persists" contract and gains no wall clock.
 *
 * A write made inside [coalescingProgress] is a progress-only change: it is buffered and written at
 * most once per [WINDOW_MILLIS], leading and trailing. Every other write - phase change, failure,
 * cancel/remove, add, load repair - is a full current snapshot and goes to the delegate immediately;
 * it supersedes the buffered tick instead of waiting behind it, so ordering on disk can never go
 * backwards. The trailing write is scheduled, not dropped, so the last byte count of a burst still
 * reaches the disk; a process killed inside the window loses at most that window of progress, never a
 * phase, and the existing load-time repair turns a persisted ACTIVE row back into an honest PAUSED one.
 *
 * Failure rules match the bridge's existing contract: an immediate write throws exactly as before (a
 * lost phase is a lie about state), while the trailing progress write is best-effort, because a
 * transient disk error must not kill the only observer of a running transfer.
 */
private class CoalescingQueueStore(
    private val delegate: QueueStore,
    private val clock: () -> Long,
    private val scheduler: WriteScheduler,
) : QueueStore {

    private val lock = Any()
    private var lastWriteAt: Long? = null
    private var pendingText: String? = null
    private var pendingTimer: ScheduledWrite? = null

    /**
     * True only for the synchronous span of a progress-only queue mutation: all queue writes happen
     * under the bridge's own lock, on that same thread, so no volatile/atomic publication is needed.
     */
    private var coalescing = false

    /** Marks the writes [block] causes as progress-only; everything outside it writes through. */
    fun coalescingProgress(block: () -> Unit) {
        coalescing = true
        try {
            block()
        } finally {
            coalescing = false
        }
    }

    override fun read(): String? = delegate.read()

    override fun write(text: String) {
        if (coalescing) progressWrite(text) else immediateWrite(text)
    }

    private fun progressWrite(text: String) = synchronized(lock) {
        pendingText = text
        val now = clock()
        val last = lastWriteAt
        if (last == null || now - last >= WINDOW_MILLIS) {
            writeBuffered()
        } else {
            scheduleTrailing(now, last)
        }
    }

    private fun immediateWrite(text: String) = synchronized(lock) {
        // The newest full snapshot already contains whatever tick was buffered: the timer is replaced,
        // never raced, so a stale snapshot can never land after this one.
        pendingText = text
        writeBuffered()
    }

    /** Writes the newest snapshot now and clears any buffered tick; throws like the delegate does. */
    private fun writeBuffered() {
        pendingTimer?.cancel()
        pendingTimer = null
        val text = pendingText ?: return
        pendingText = null
        lastWriteAt = clock()
        delegate.write(text)
    }

    private fun scheduleTrailing(now: Long, last: Long) {
        if (pendingTimer != null) return
        val delayMillis = (last + WINDOW_MILLIS - now).coerceAtLeast(1L)
        pendingTimer = scheduler.schedule(delayMillis) { flushTrailing() }
    }

    private fun flushTrailing() {
        synchronized(lock) {
            pendingTimer = null
            val text = pendingText ?: return
            pendingText = null
            lastWriteAt = clock()
            runCatching { delegate.write(text) }
        }
    }

    companion object {
        /**
         * Two progress writes per second is the C1-O1 bound. Phase changes do not use this: they are
         * always immediate, so a visible state change is never delayed by the throttle.
         */
        const val WINDOW_MILLIS = 500L
    }
}

