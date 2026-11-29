package app.sirrak

import app.sirrak.core.models.CatalogueEntry
import app.sirrak.core.models.DownloadTask
import app.sirrak.core.models.DownloadTaskPhase
import app.sirrak.core.runtime.InstalledModel
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The single definition of "this installed file is the catalogue entry" shared by the Library's hide
 * filter and the download queue's reconciler. If the two ever disagreed, the catalogue would show an
 * entry whose download the queue still calls installed (the 1.3.0 stale-card bug).
 */
class InstalledMatchTest {

    private val entry = CatalogueEntry(
        id = "model-a",
        displayName = "Model A",
        repo = "org/model-a-GGUF",
        fileName = "model-a-q4.gguf",
        sizeBytes = 1_000,
    )

    @Test
    fun `a curated entry matches a model imported under its display name`() {
        assertTrue(InstalledMatch.entryMatchesModel(entry, model("/models/Model A.gguf", "Model A")))
    }

    @Test
    fun `a curated entry matches a model imported under its downloaded file name`() {
        assertTrue(InstalledMatch.entryMatchesModel(entry, model("/models/model-a-q4.gguf", "Imported A")))
    }

    @Test
    fun `a different model does not hide the catalogue entry`() {
        assertFalse(InstalledMatch.entryMatchesModel(entry, model("/models/Other.gguf", "Other")))
    }

    @Test
    fun `a row with a recorded path is judged by that path, not by a lookalike name`() {
        val row = task(installedPath = "/models/Model A.gguf")
        assertTrue(InstalledMatch.isOnDevice(row, listOf(model("/models/Model A.gguf", "Renamed A"))))
        assertFalse(InstalledMatch.isOnDevice(row, listOf(model("/models/Model A-2.gguf", "Model A"))))
    }

    @Test
    fun `a legacy row is kept when any installed model matches its display name or file name`() {
        val row = task(installedPath = null)
        assertTrue(InstalledMatch.isOnDevice(row, listOf(model("/models/Model A.gguf", "Model A"))))
        assertTrue(InstalledMatch.isOnDevice(row, listOf(model("/models/model-a-q4.gguf", "Imported A"))))
        assertFalse(InstalledMatch.isOnDevice(row, listOf(model("/models/Other.gguf", "Other"))))
    }

    @Test
    fun `an empty device has nothing on it`() {
        assertFalse(InstalledMatch.isOnDevice(task(installedPath = "/models/gone.gguf"), emptyList()))
    }

    private fun model(path: String, displayName: String) = InstalledModel(
        id = path,
        displayName = displayName,
        path = path,
        sizeBytes = 1_000,
        quantization = null,
    )

    private fun task(installedPath: String?) = DownloadTask(
        id = "model-a",
        entryId = "model-a",
        displayName = "Model A",
        repo = "org/model-a-GGUF",
        fileName = "model-a-q4.gguf",
        sizeBytes = 1_000,
        downloadedBytes = 1_000,
        phase = DownloadTaskPhase.INSTALLED,
        installedPath = installedPath,
        createdAt = 1_000,
        updatedAt = 1_000,
    )
}
