package app.sirrak

import app.sirrak.core.models.CatalogueEntry
import app.sirrak.core.models.DownloadTask
import app.sirrak.core.runtime.InstalledModel

/**
 * The single definition of "this installed file is that model", shared by the Library's catalogue
 * filter and the download queue's reconciler.
 *
 * Why one definition: in 1.3.0 the Library hid an entry using one rule while a persisted INSTALLED row
 * kept answering `AlreadyInstalled` using another, so after a delete the entry was visible but the
 * card still said "downloaded and verified" and the Download action was a silent no-op. If the hide
 * rule and the reconciler ever disagree again, that bug returns.
 *
 * New rows are judged by the absolute store path recorded at adoption ([DownloadTask.installedPath]),
 * which is causal. Rows written before that field existed have no path; they fall back to the same
 * display-name / file-name comparison the Library has always used, and any live match keeps the row
 * (a false keep is a visibly sane "already installed", a false prune is a duplicate download).
 */
object InstalledMatch {

    /** Whether [entry] is already represented by [model], so its catalogue card must stay hidden. */
    fun entryMatchesModel(entry: CatalogueEntry, model: InstalledModel): Boolean =
        model.displayName == entry.displayName || baseName(model.path) == entry.fileName

    /**
     * Whether a queue row refers to [model]. A row with a recorded path is judged only by that path:
     * a same-named different file must not keep a dead reference alive. A legacy row without a path
     * uses the conservative Library rule.
     */
    fun taskMatchesModel(task: DownloadTask, model: InstalledModel): Boolean {
        val recorded = task.installedPath
        if (recorded != null) return recorded == model.path
        return model.displayName == task.displayName || baseName(model.path) == task.fileName
    }

    /** Whether any installed model still backs [task]; false means the row is stale. */
    fun isOnDevice(task: DownloadTask, models: List<InstalledModel>): Boolean =
        models.any { taskMatchesModel(task, it) }

    private fun baseName(path: String): String = path.substringAfterLast('/').substringAfterLast('\\')
}
