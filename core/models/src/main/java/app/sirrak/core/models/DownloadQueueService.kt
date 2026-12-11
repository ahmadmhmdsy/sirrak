package app.sirrak.core.models

import kotlinx.coroutines.flow.StateFlow

/**
 * J-P0-1: the host seam a feature uses to put a transfer into the one persisted download queue.
 *
 * The queue itself lives in the app module (`app.sirrak.downloads.DownloadBridge`) because it needs
 * the host's Android download port, and a feature module may not depend on the app. Before this
 * interface, the first-run screen started [ModelDownloader] directly: the bytes moved, but no queue
 * row existed, Library could not show or cancel the transfer, the result notification had nothing to
 * report, and the screen held a second adoption path that raced the host coordinator. Enqueueing here
 * gives that transfer the same row, the same cancellation, the same notification and the same
 * staging-to-store adoption as every later download.
 *
 * A bare test or preview host may have no queue service; production always provides it.
 */
interface DownloadQueueService {

    /** Rows to render, refreshed after every queue mutation (running, waiting, paused, finished). */
    fun tasks(): StateFlow<List<DownloadTask>>

    /**
     * Adds [entry] as one durable row and lets the bridge start it when the policy allows: on an
     * unmetered link immediately, on a metered one only when [allowMetered] is the user's answer.
     * The id is the catalogue id, so a second request returns the existing row instead of a second
     * transfer.
     */
    fun requestDownload(
        entry: CatalogueEntry,
        allowMetered: Boolean,
        authorization: String? = null,
    ): EnqueueResult

    /** Cancels one row (and its transfer when it is the active one). Returns false when it is not found. */
    fun cancel(id: String): Boolean

    /** The running row, or null when the queue is idle. */
    fun active(): DownloadTask?

    /** Whether the transfer policy would ask before starting (metered link or offline-only mode). */
    fun metered(): Boolean
}
