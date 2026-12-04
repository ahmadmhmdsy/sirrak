package app.sirrak

import app.sirrak.core.models.DownloadTask
import app.sirrak.core.models.DownloadTaskPhase
import app.sirrak.core.runtime.InstalledModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * AC-8: the completed-download record is derived from the persisted queue row and the installed
 * model, not from a transient event. A row is a record only when it says INSTALLED and its recorded
 * path is the file the store lists; a failed, active or path-less row is not a readiness claim.
 */
class CompletedDownloadsTest {

    private fun model(path: String = "/data/user/0/app.sirrak/files/models/model.gguf") = InstalledModel(
        id = "model",
        displayName = "Model",
        path = path,
        sizeBytes = 200L * 1024 * 1024,
        quantization = "Q4_K_M",
    )

    private fun task(
        id: String = "task-1",
        phase: DownloadTaskPhase = DownloadTaskPhase.INSTALLED,
        installedPath: String? = "/data/user/0/app.sirrak/files/models/model.gguf",
    ) = DownloadTask(
        id = id,
        entryId = "entry",
        displayName = "Model",
        repo = "org/model-GGUF",
        fileName = "model.gguf",
        sizeBytes = 200L * 1024 * 1024,
        downloadedBytes = 200L * 1024 * 1024,
        phase = phase,
        installedPath = installedPath,
        createdAt = 1L,
        updatedAt = 2L,
    )

    @Test
    fun `an installed row whose path matches the store is the record`() {
        val record = completedDownloadFor(listOf(task()), model())
        assertEquals("task-1", record?.id)
    }

    @Test
    fun `the last matching installed row wins after a re-download`() {
        val older = task(id = "old", installedPath = model().path)
        val newer = task(id = "new", installedPath = model().path)
        assertEquals("new", completedDownloadFor(listOf(older, newer), model())?.id)
    }

    @Test
    fun `unfinished, failed and path-less rows are not a completed record`() {
        assertNull(
            completedDownloadFor(
                listOf(
                    task(id = "active", phase = DownloadTaskPhase.ACTIVE),
                    task(id = "failed", phase = DownloadTaskPhase.FAILED),
                    task(id = "legacy", installedPath = null),
                ),
                model(),
            ),
        )
    }

    @Test
    fun `a row for another path does not describe this installed model`() {
        val other = task(installedPath = "/data/user/0/app.sirrak/files/models/other.gguf")
        assertNull(completedDownloadFor(listOf(other), model()))
    }
}
