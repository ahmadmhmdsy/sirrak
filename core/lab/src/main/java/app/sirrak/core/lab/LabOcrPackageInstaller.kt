package app.sirrak.core.lab

import app.sirrak.core.models.DownloadTransport
import app.sirrak.core.models.NetworkPolicy
import app.sirrak.core.models.StorageProbe
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One file of the optional OCR Nano package: where it comes from and what it must be. */
data class OcrPackageFile(
    val name: String,
    val url: String,
    val sizeBytes: Long,
    val sha256: String,
)

/**
 * The published Arabic OCR Nano package, as the app downloads it (2.3.0).
 *
 * The package on Hugging Face ships an fp32 and an int8 pair. The app installs the fp32 pair: on the
 * shared reference page the two read the same text, and the fp32 pair measured 3.4 s against 8.2 s on
 * the x86_64 emulator (docs/84 §4). Weights are CC BY-SA 4.0 and the model code is MIT; both are the
 * founder's own repositories and are linked from the Lab page so the user can check the source.
 */
object ArabicOcrNanoPackage {

    const val REPO = "ahmadsy/arabic-ocr-nano"

    /** The model card and weight files. */
    const val MODEL_URL = "https://huggingface.co/ahmadsy/arabic-ocr-nano"

    /** The original model and pipeline code. */
    const val SOURCE_URL = "https://github.com/ahmadmhmdsy/arabic-ocr-nano"

    const val LICENCE_LABEL = "CC BY-SA 4.0"

    /**
     * The repository commit the sizes and digests below were read from. The files are fetched from this
     * commit and never from `main`: when `main` was retrained under the same file names, every install
     * failed its digest check. Moving to newer weights means changing this and the digests together.
     */
    const val REVISION = "106d5ed45afb0e384c35172f36d7074131563ddd"

    private const val BASE =
        "https://huggingface.co/" + REPO + "/resolve/" + REVISION + "/arabic_ocr_nano/weights/"

    val files: List<OcrPackageFile> = listOf(
        OcrPackageFile(
            name = "det.onnx",
            url = BASE + "det.onnx",
            sizeBytes = 3_719_869L,
            sha256 = "3e94fd4676dfd9849d24218c6192a51cb5ddc0055899afea92c7bfcd7575a332",
        ),
        OcrPackageFile(
            name = "rec.onnx",
            url = BASE + "rec.onnx",
            sizeBytes = 3_736_662L,
            sha256 = "71117eb17bbd5a29ddf716b4aec1e9be3aa67d164a569b3c4e94aeeace5ed73f",
        ),
        OcrPackageFile(
            name = "vocab.json",
            url = BASE + "vocab.json",
            sizeBytes = 7_620L,
            sha256 = "669a3c3a1126d72f4c51345946fd25f986ef1aa4781755c9aab0f17c6d5745fb",
        ),
    )

    val totalBytes: Long = files.sumOf { it.sizeBytes }
}

/**
 * Downloads and owns the optional Arabic OCR Nano package.
 *
 * One transfer at a time, three files, each verified against the size and SHA-256 the release
 * publishes before any file is moved into the installed directory. A transfer writes `.part` files
 * under a staging directory and keeps them on cancellation, so a retry resumes at the byte it stopped
 * at instead of starting over. A failed digest deletes that file's part: it can never be resumed into
 * a package that would then be trusted.
 *
 * Honest limits: the download runs while the app process is alive (the host starts its foreground
 * service through [onActiveChanged]); there is no background scheduler and no metered-connection gate
 * beyond the privacy screen's offline-only switch, because this package is a few megabytes and the
 * user explicitly tapped download.
 */
class LabOcrPackageInstaller(
    rootDir: File,
    private val transport: DownloadTransport,
    private val networkPolicy: NetworkPolicy,
    private val storage: StorageProbe,
    private val scope: CoroutineScope,
    private val files: List<OcrPackageFile> = ArabicOcrNanoPackage.files,
    private val onActiveChanged: (Boolean) -> Unit = {},
) : LabOcrPackages {

    private val installedDir = File(rootDir, INSTALLED_DIRECTORY)
    private val stagingDir = File(rootDir, STAGING_DIRECTORY)

    private val _state = MutableStateFlow<LabOcrPackageState>(
        if (isComplete(installedDir)) LabOcrPackageState.Installed else LabOcrPackageState.Absent,
    )
    override val state: StateFlow<LabOcrPackageState> = _state.asStateFlow()

    override val downloadBytes: Long = files.sumOf { it.sizeBytes }

    @Volatile
    private var job: Job? = null

    /** Every start/cancel/remove bumps the id; a cancelled coroutine must not write the next run's state. */
    @Volatile
    private var runId: Int = 0

    @Synchronized
    override fun install() {
        // A transfer already running owns the staging files; only a stopped state may start another.
        if (_state.value is LabOcrPackageState.Downloading || _state.value is LabOcrPackageState.Verifying) return
        if (_state.value is LabOcrPackageState.Installed && isComplete(installedDir)) return
        runId += 1
        val id = runId
        val previous = job
        _state.value = resumedState()
        onActiveChanged(true)
        job = scope.launch {
            // A cancelled attempt may still be closing a file. Join it before this run touches the
            // same .part paths, so a fast cancel-then-retry cannot interleave two writers.
            previous?.cancelAndJoin()
            try {
                run(id)
            } catch (cancelled: CancellationException) {
                // cancel() owns the state: it may already have set Absent for the next attempt.
                if (id == runId) _state.value = LabOcrPackageState.Absent
                throw cancelled
            } finally {
                if (id == runId) {
                    job = null
                    onActiveChanged(false)
                }
            }
        }
    }

    @Synchronized
    override fun cancel() {
        if (_state.value !is LabOcrPackageState.Downloading && _state.value !is LabOcrPackageState.Verifying) return
        runId += 1
        // The reference stays until the next install joins it; see install().
        job?.cancel()
        _state.value = LabOcrPackageState.Absent
        onActiveChanged(false)
    }

    @Synchronized
    override fun remove() {
        runId += 1
        // Keep the reference: a later install joins the cancelled transfer before reusing its paths.
        job?.cancel()
        runCatching { installedDir.deleteRecursively() }
        runCatching { stagingDir.deleteRecursively() }
        _state.value = LabOcrPackageState.Absent
        onActiveChanged(false)
    }

    /** Progress that includes bytes already on disk from an interrupted attempt. */
    private fun resumedState(): LabOcrPackageState {
        val received = files.sumOf { file -> receivedBytes(file).coerceAtMost(file.sizeBytes) }
        return LabOcrPackageState.Downloading(received, downloadBytes)
    }

    private fun receivedBytes(file: OcrPackageFile): Long {
        val done = File(stagingDir, file.name)
        if (done.isFile && done.length() == file.sizeBytes) return file.sizeBytes
        val part = File(stagingDir, file.name + PART_SUFFIX)
        return if (part.isFile) part.length() else 0L
    }

    private suspend fun run(id: Int) = withContext(Dispatchers.IO) {
        val blocked = networkPolicy.blockedReason()
        if (blocked != null) {
            publish(id, LabOcrPackageState.Failed(LabOcrPackageFailure.OFFLINE))
            return@withContext
        }
        if (storage.freeBytes() < downloadBytes + STORAGE_MARGIN_BYTES) {
            publish(id, LabOcrPackageState.Failed(LabOcrPackageFailure.STORAGE))
            return@withContext
        }
        if (!stagingDir.isDirectory && !stagingDir.mkdirs()) {
            publish(id, LabOcrPackageState.Failed(LabOcrPackageFailure.STORAGE))
            return@withContext
        }

        var completed = files.sumOf { file -> if (isCompleteStaged(file)) file.sizeBytes else 0L }
        for (file in files) {
            if (!isActive(id)) return@withContext
            if (isCompleteStaged(file)) continue
            val transferred = download(id, file, completed)
            if (transferred == null) return@withContext
            completed += file.sizeBytes
            publish(
                id,
                LabOcrPackageState.Downloading(completed.coerceAtMost(downloadBytes), downloadBytes),
            )
        }

        publish(id, LabOcrPackageState.Verifying(downloadBytes))
        for (file in files) {
            if (!isActive(id)) return@withContext
            val staged = File(stagingDir, file.name)
            if (staged.length() != file.sizeBytes || !sha256(staged).equals(file.sha256, ignoreCase = true)) {
                runCatching { staged.delete() }
                publish(id, LabOcrPackageState.Failed(LabOcrPackageFailure.CHECKSUM))
                return@withContext
            }
        }

        if (!installStaged()) {
            publish(id, LabOcrPackageState.Failed(LabOcrPackageFailure.STORAGE))
            return@withContext
        }
        publish(id, LabOcrPackageState.Installed)
    }

    /**
     * Downloads one file, resuming from its part. Returns the bytes now on disk for it, or null when
     * the transfer failed (the failure is already published).
     */
    private suspend fun download(id: Int, file: OcrPackageFile, completedBytes: Long): Long? {
        val part = File(stagingDir, file.name + PART_SUFFIX)
        var offset = if (part.isFile) part.length().coerceAtMost(file.sizeBytes) else 0L
        if (offset >= file.sizeBytes) {
            // The part is already the full size; the install step renames it after verification.
            val done = File(stagingDir, file.name)
            if (!done.isFile) runCatching { part.renameTo(done) }
            return file.sizeBytes
        }
        var response = try {
            transport.open(file.url, offset)
        } catch (failure: IOException) {
            null
        }
        if (response == null) {
            publish(id, LabOcrPackageState.Failed(LabOcrPackageFailure.NETWORK))
            return null
        }
        if (offset > 0L && !response.supportsRange) {
            // A server that ignores Range would append from zero; restart the file honestly.
            runCatching { response.body.close() }
            runCatching { part.delete() }
            offset = 0L
            response = try {
                transport.open(file.url, 0L)
            } catch (failure: IOException) {
                null
            }
            if (response == null) {
                publish(id, LabOcrPackageState.Failed(LabOcrPackageFailure.NETWORK))
                return null
            }
        }

        val opened = response
        try {
            FileOutputStream(part, offset > 0L).use { output ->
                val buffer = ByteArray(BUFFER_BYTES)
                var received = offset
                publish(id, LabOcrPackageState.Downloading(completedBytes + received, downloadBytes))
                while (true) {
                    if (!isActive(id)) return null
                    val read = opened.body.read(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                    received += read
                    if (received > file.sizeBytes) {
                        // More bytes than the release published: a wrong or truncated file, not a page.
                        runCatching { part.delete() }
                        publish(id, LabOcrPackageState.Failed(LabOcrPackageFailure.CHECKSUM))
                        return null
                    }
                    publish(id, LabOcrPackageState.Downloading(completedBytes + received, downloadBytes))
                }
            }
        } catch (failure: IOException) {
            publish(id, LabOcrPackageState.Failed(LabOcrPackageFailure.NETWORK))
            return null
        } finally {
            runCatching { opened.body.close() }
        }
        if (part.length() != file.sizeBytes) {
            publish(id, LabOcrPackageState.Failed(LabOcrPackageFailure.NETWORK))
            return null
        }
        val done = File(stagingDir, file.name)
        if (part.renameTo(done)) return file.sizeBytes
        publish(id, LabOcrPackageState.Failed(LabOcrPackageFailure.STORAGE))
        return null
    }

    /** Moves verified staging files into the installed directory; an old package is replaced whole. */
    private fun installStaged(): Boolean {
        if (!installedDir.deleteRecursively() && installedDir.exists()) return false
        if (!installedDir.mkdirs()) return false
        for (file in files) {
            val staged = File(stagingDir, file.name)
            val target = File(installedDir, file.name)
            if (staged.renameTo(target)) continue
            if (!runCatching { staged.copyTo(target, overwrite = true) }.isSuccess) return false
            runCatching { staged.delete() }
        }
        runCatching { stagingDir.deleteRecursively() }
        return isComplete(installedDir)
    }

    private fun publish(id: Int, next: LabOcrPackageState) {
        if (id == runId) _state.value = next
    }

    private fun isActive(id: Int): Boolean = id == runId

    private fun isCompleteStaged(file: OcrPackageFile): Boolean {
        val done = File(stagingDir, file.name)
        return done.isFile && done.length() == file.sizeBytes
    }

    private fun isComplete(directory: File): Boolean = files.all { file ->
        val installed = File(directory, file.name)
        installed.isFile && installed.length() == file.sizeBytes
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(BUFFER_BYTES)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
    }

    companion object {
        /** The installed package directory, shared by the installer and the engine that opens it. */
        const val INSTALLED_DIRECTORY = "lab_ocr_nano"

        private const val STAGING_DIRECTORY = "lab_ocr_nano_parts"
        const val PART_SUFFIX = ".part"
        const val BUFFER_BYTES = 64 * 1024

        /** Headroom for the installed copy plus the staging copy during the move. */
        const val STORAGE_MARGIN_BYTES = 16L * 1024L * 1024L
    }
}