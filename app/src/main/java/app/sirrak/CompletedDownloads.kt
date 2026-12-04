package app.sirrak

import app.sirrak.core.models.DownloadTask
import app.sirrak.core.models.DownloadTaskPhase
import app.sirrak.core.runtime.InstalledModel

/**
 * AC-8: a download that finished leaves a record. The queue keeps the `INSTALLED` row (with the
 * path it became) across restarts, and the model store keeps the file and the selection, so the
 * record is derived from two persisted facts instead of a session-only flag. A row whose file the
 * queue pruned, or whose path no longer matches an installed model, is not shown.
 */
internal fun completedDownloadFor(
    tasks: List<DownloadTask>,
    model: InstalledModel,
): DownloadTask? = tasks.lastOrNull { task ->
    task.phase == DownloadTaskPhase.INSTALLED && task.installedPath == model.path
}
