package app.sirrak.core.models

import app.sirrak.core.runtime.GgufFile
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class DownloadPhase {
    IDLE,
    QUEUED,
    DOWNLOADING,
    PAUSED,
    VERIFYING,
    INSTALLED,
    FAILED,
}

/**
 * Immutable snapshot of the single download the app runs at a time. [file] is set only when the phase
 * is [DownloadPhase.INSTALLED]: the verified GGUF in the staging directory, ready to be imported by
 * the model store.
 */
data class DownloadProgress(
    val entryId: String,
    val phase: DownloadPhase,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = 0L,
    val bytesPerSecond: Long = 0L,
    val reason: String? = null,
    val file: File? = null,
) {
    val fraction: Float
        get() = when {
            totalBytes <= 0L -> 0f
            else -> (bytesDownloaded.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0f, 1f)
        }

    val percent: Int get() = (fraction * 100f).toInt()
}

/** Stable failure reasons; the UI maps them to localised strings (never shows raw codes). */
object DownloadReasons {
    const val NOT_UNMETERED = "not_unmetered"
    const val STORAGE_LOW = "storage_low"
    const val NETWORK = "network"

    /** A non-2xx answer with no narrower meaning; [http] picks the specific code when it can. */
    const val HTTP = "http"

    /** 401/403: the file is gated or private, so the missing or stale token is the real reason. */
    const val HTTP_AUTH = "http_auth"

    /** 404/410: the resolver has no such file (deleted, renamed or a bad repository path). */
    const val HTTP_NOT_FOUND = "http_not_found"

    /** 408/429: the server is timing out or rate-limiting, so "wait, then retry" is the fix. */
    const val HTTP_RATE_LIMITED = "http_rate_limited"

    /** 5xx: the server failed, not the connection; retrying later is the honest advice. */
    const val HTTP_SERVER = "http_server"

    const val CHECKSUM = "checksum"
    const val IO = "io"
    const val CANCELLED = "cancelled"
    const val INVALID_MODEL = "invalid_model"
    const val RANGE_UNSUPPORTED = "range_unsupported"
    /** PRV-2: the user switched the app to offline-only; no download may start. */
    const val OFFLINE_MODE = "offline_mode"

    /**
     * SI-P1-3: the bytes arrived and verified, but the import into the model store failed. The
     * transfer phase is over, so a retry really starts a new download: the row says so and re-downloads
     * from zero instead of pretending to resume a file the coordinator deleted.
     */
    const val IMPORT_FAILED = "import_failed"

    /**
     * The narrowest stable code for an HTTP status. "Download failed: network" was a lie when the
     * server actually answered 401/404/429 (P0-7): the row must name what the server said.
     */
    fun http(status: Int): String = when (status) {
        401, 403 -> HTTP_AUTH
        404, 410 -> HTTP_NOT_FOUND
        408, 429 -> HTTP_RATE_LIMITED
        in 500..599 -> HTTP_SERVER
        else -> HTTP
    }
}

/** Whether the current connection is acceptable for a large download (ONB-3 Wi-Fi-only default). */
interface NetworkPolicy {
    fun isUnmetered(): Boolean

    /**
     * A hard block that wins over the metered policy — the privacy screen's offline-only switch.
     * Null means no hard block. A default keeps every existing fake and adapter source-compatible.
     */
    fun blockedReason(): String? = null
}

/** Free space on the volume that will hold the download. */
interface StorageProbe {
    fun freeBytes(): Long
}

/** A readable response body plus what the server told us about range support and size. */
interface TransportStream {
    fun read(buffer: ByteArray): Int
    fun close()
}

data class TransportResponse(
    val body: TransportStream,
    val contentLength: Long?,
    val supportsRange: Boolean,
)

/**
 * The only network seam in the app. [authorization] carries a Hugging Face access token for gated
 * repositories (memory only, never persisted); it is null for the curated catalogue.
 */
interface DownloadTransport {
    suspend fun open(url: String, offset: Long, authorization: String? = null): TransportResponse?
}

/**
 * A non-2xx answer from the download server. Extending [IOException] keeps every existing transport
 * and test fake source-compatible, while the status lets the downloader report the real reason instead
 * of collapsing every answer into "network" (P0-7).
 */
class DownloadHttpException(
    val status: Int,
    val url: String,
) : IOException("HTTP $status for $url")

/**
 * MOD-1/MOD-2 downloader: one download at a time, resumable through a .part file, SHA-256 verified
 * when the catalogue provides a digest, GGUF-validated before hand-off, gated by Wi-Fi policy and a
 * storage pre-check. Downloads land in [stagingDir]; importing them into the model store is the app's
 * job, so the downloader never touches installed models.
 *
 * Honest limits: no background service/notification (the download runs while the app is alive; leaving
 * the app pauses it and the .part file resumes next time), and a server that ignores Range restarts
 * from zero instead of corrupting the file.
 */
class ModelDownloader(
    private val transport: DownloadTransport,
    private val networkPolicy: NetworkPolicy,
    private val storage: StorageProbe,
    private val scope: CoroutineScope,
    private val stagingDir: File,
    private val wifiOnly: () -> Boolean = { true },
    private val storageMarginBytes: Long = ModelRecommender.STORAGE_MARGIN_BYTES,
    private val maxAttempts: Int = 3,
    private val retryDelayMs: Long = 400L,
    /**
     * P3.4 background seam: called from downloader threads when a run becomes active (queued,
     * downloading, verifying) or idle (paused, installed, failed, cancelled). The Android host turns
     * this into a foreground service so the process survives backgrounding; the downloader itself
     * stays pure Kotlin. Implementations must be cheap, non-blocking and must never call back into
     * the downloader.
     */
    private val onActiveChanged: (Boolean) -> Unit = {},
) {

    private data class Request(
        val entry: CatalogueEntry,
        val url: String,
        val authorization: String?,
        val projector: CatalogueProjector?,
        /** Set only after the user explicitly accepted a metered connection for this request. */
        val allowMetered: Boolean = false,
    )

    private val _progress = MutableStateFlow<DownloadProgress?>(null)
    val progress: StateFlow<DownloadProgress?> = _progress.asStateFlow()

    private var job: Job? = null
    private var lastRequest: Request? = null

    // Every start/pause/resume/cancel bumps the run id. A cancelled coroutine can still be inside a
    // blocking read, so it must never write progress or a failure over the state of the next run.
    @Volatile
    private var runId: Int = 0

    @Synchronized
    fun start(
        entry: CatalogueEntry,
        url: String = entry.downloadUrl,
        authorization: String? = null,
        allowMetered: Boolean = false,
    ) {
        enqueue(Request(entry, url, authorization, projector = null, allowMetered = allowMetered))
    }

    @Synchronized
    fun startProjector(
        entry: CatalogueEntry,
        projector: CatalogueProjector,
        authorization: String? = null,
    ) {
        val repo = projector.repo ?: entry.repo
        enqueue(
            Request(
                entry,
                "https://huggingface.co/$repo/resolve/${projector.revision}/${projector.fileName}",
                authorization,
                projector,
            ),
        )
    }

    @Synchronized
    fun pause() {
        val current = _progress.value ?: return
        if (current.phase != DownloadPhase.DOWNLOADING && current.phase != DownloadPhase.QUEUED) return
        runId++
        // Keep the job reference: resume() joins it, so the next run cannot append to the .part file
        // while the cancelled run is still inside a blocking read.
        job?.cancel()
        _progress.value = current.copy(phase = DownloadPhase.PAUSED, bytesPerSecond = 0L)
        publishActivity()
    }

    /** Resumes the paused or retryable failed request from the .part file offset. */
    @Synchronized
    fun resume() {
        val request = lastRequest ?: return
        val current = _progress.value
        val resumable = current == null ||
            current.phase == DownloadPhase.PAUSED ||
            (current.phase == DownloadPhase.FAILED && current.reason in RETRYABLE_REASONS)
        if (!resumable) return
        enqueue(request)
    }

    @Synchronized
    fun cancel() {
        runId++
        job?.cancel()
        lastRequest?.let { request -> partFile(request).delete() }
        _progress.value = null
        publishActivity()
    }

    /** Clears the finished/installed snapshot without touching the verified file. */
    @Synchronized
    fun clear() {
        if (_progress.value?.phase == DownloadPhase.DOWNLOADING) return
        _progress.value = null
        publishActivity()
    }

    /**
     * SI-P0-1: the bytes the next start of [entry] would resume from — its staging `.part` file — or 0
     * when that file is gone. The queue stores the byte count it displayed, but the file can disappear
     * between sessions (staging cleanup, another cancel); the host bridge calls this after load so the
     * row never claims progress it cannot continue from. Read-only: it starts nothing and creates nothing.
     */
    @Synchronized
    fun partialBytes(entry: CatalogueEntry): Long {
        val part = partFile(Request(entry, entry.downloadUrl, authorization = null, projector = null))
        return if (part.exists()) part.length() else 0L
    }

    private fun enqueue(request: Request) {
        val current = _progress.value
        if (current?.phase == DownloadPhase.QUEUED ||
            current?.phase == DownloadPhase.DOWNLOADING ||
            current?.phase == DownloadPhase.VERIFYING
        ) {
            return
        }
        lastRequest = request
        val previous = job
        previous?.cancel()
        val id = ++runId
        // Report active before the first progress emit so the host can promote to a foreground
        // service while the download is still queued; idle is reported from every terminal path.
        runCatching { onActiveChanged(true) }
        job = scope.launch {
            try {
                // Wait for an invalidated run to leave its blocking read before appending again.
                previous?.join()
                runDownload(request, id)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                fail(request, DownloadReasons.IO, id)
            }
        }
    }

    private suspend fun runDownload(request: Request, id: Int) = withContext(Dispatchers.IO) {
        val entry = request.entry
        val expectedSize = request.projector?.sizeBytes ?: entry.sizeBytes
        val expectedSha = request.projector?.sha256 ?: entry.sha256
        stagingDir.mkdirs()
        val part = partFile(request)
        val finalFile = finalFile(request)

        networkPolicy.blockedReason()?.let { blocked ->
            fail(request, blocked, id)
            return@withContext
        }
        // ONB-3: the default is Wi-Fi only. A metered run is allowed only when the screen asked the
        // user and they said yes; the request remembers that answer across pause/resume.
        if (!request.allowMetered && wifiOnly() && !networkPolicy.isUnmetered()) {
            fail(request, DownloadReasons.NOT_UNMETERED, id)
            return@withContext
        }
        val remaining = (expectedSize - part.length()).coerceAtLeast(0L)
        if (storage.freeBytes() < remaining + storageMarginBytes) {
            fail(request, DownloadReasons.STORAGE_LOW, id)
            return@withContext
        }

        var offset = part.length()
        emit(id, DownloadProgress(entry.id, DownloadPhase.QUEUED, offset, expectedSize))
        var attempt = 0
        while (isActive && runId == id) {
            attempt++
            try {
                val response = transport.open(request.url, offset, request.authorization)
                if (response == null) {
                    fail(request, DownloadReasons.HTTP, id)
                    return@withContext
                }
                if (offset > 0L && !response.supportsRange) {
                    // The server ignored Range: restart cleanly instead of appending a second copy.
                    part.delete()
                    offset = 0L
                    emit(id, DownloadProgress(entry.id, DownloadPhase.QUEUED, 0L, expectedSize))
                }
                val total = when {
                    response.contentLength != null && response.contentLength >= 0L -> offset + response.contentLength
                    expectedSize > 0L -> expectedSize
                    else -> 0L
                }
                var windowBytes = 0L
                var windowStartedAt = System.currentTimeMillis()
                var lastEmit = 0L
                onDisk(response) { FileOutputStream(part, true) }.use { output ->
                    val buffer = ByteArray(BUFFER_BYTES)
                    while (isActive && runId == id) {
                        val read = response.body.read(buffer)
                        if (read < 0) break
                        if (read == 0) continue
                        onDisk(response) { output.write(buffer, 0, read) }
                        offset += read
                        windowBytes += read
                        val now = System.currentTimeMillis()
                        val elapsed = now - windowStartedAt
                        if (elapsed >= 250L) {
                            emit(
                                id,
                                DownloadProgress(
                                    entryId = entry.id,
                                    phase = DownloadPhase.DOWNLOADING,
                                    bytesDownloaded = offset,
                                    totalBytes = total,
                                    bytesPerSecond = windowBytes * 1000L / elapsed.coerceAtLeast(1L),
                                ),
                            )
                            windowBytes = 0L
                            windowStartedAt = now
                            lastEmit = now
                        } else if (now - lastEmit >= 120L) {
                            emit(
                                id,
                                DownloadProgress(
                                    entryId = entry.id,
                                    phase = DownloadPhase.DOWNLOADING,
                                    bytesDownloaded = offset,
                                    totalBytes = total,
                                    bytesPerSecond = windowBytes * 1000L / elapsed.coerceAtLeast(1L),
                                ),
                            )
                            lastEmit = now
                        }
                    }
                    output.flush()
                }
                response.body.close()
                break
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (answer: DownloadHttpException) {
                // The server answered: a bare "network" retry would hide what it said. 5xx is worth
                // retrying; every other status will answer the same way, so the row names it at once.
                if (answer.status >= 500 && attempt < maxAttempts) {
                    offset = part.length()
                    delay(retryDelayMs)
                    continue
                }
                fail(request, DownloadReasons.http(answer.status), id)
                return@withContext
            } catch (error: StagingWriteException) {
                // The connection is fine: asking for it again cannot free space on this device.
                val full = storage.freeBytes() < (expectedSize - part.length()).coerceAtLeast(1L)
                fail(request, if (full) DownloadReasons.STORAGE_LOW else DownloadReasons.IO, id)
                return@withContext
            } catch (error: IOException) {
                if (attempt >= maxAttempts) {
                    fail(request, DownloadReasons.NETWORK, id)
                    return@withContext
                }
                offset = part.length()
                if (offset <= 0L) part.delete()
                delay(retryDelayMs)
            }
        }
        if (!isActive || runId != id) return@withContext

        emit(id, DownloadProgress(entry.id, DownloadPhase.VERIFYING, part.length(), expectedSize))
        if (expectedSize > 0L && part.length() != expectedSize) {
            part.delete()
            fail(request, DownloadReasons.NETWORK, id)
            return@withContext
        }
        if (expectedSha != null) {
            val actual = sha256(part)
            if (!actual.equals(expectedSha, ignoreCase = true)) {
                part.delete()
                fail(request, DownloadReasons.CHECKSUM, id)
                return@withContext
            }
        }
        if (!GgufFile.isValid(part)) {
            part.delete()
            fail(request, DownloadReasons.INVALID_MODEL, id)
            return@withContext
        }
        finalFile.delete()
        if (!part.renameTo(finalFile)) {
            fail(request, DownloadReasons.IO, id)
            return@withContext
        }
        emit(
            id,
            DownloadProgress(
                entryId = entry.id,
                phase = DownloadPhase.INSTALLED,
                bytesDownloaded = finalFile.length(),
                totalBytes = finalFile.length(),
                file = finalFile,
            ),
        )
    }

    /**
     * Writes progress only while [id] is still the current run, so a paused run cannot overwrite it.
     * Synchronized with pause()/cancel(): the id check and the write must be one atomic step, or a
     * cancelled download can slip a DOWNLOADING snapshot in just after the PAUSED state.
     */
    @Synchronized
    private fun emit(id: Int, progress: DownloadProgress) {
        if (runId == id) {
            _progress.value = progress
            publishActivity()
        }
    }

    @Synchronized
    private fun fail(request: Request, reason: String, id: Int) {
        if (runId != id) return
        val part = partFile(request)
        _progress.value = DownloadProgress(
            entryId = request.entry.id,
            phase = DownloadPhase.FAILED,
            bytesDownloaded = if (part.exists()) part.length() else 0L,
            totalBytes = request.projector?.sizeBytes ?: request.entry.sizeBytes,
            reason = reason,
        )
        publishActivity()
    }

    /** Mirrors [DownloadProgress] to the keep-alive seam; only phase changes matter to the host. */
    private fun publishActivity() {
        val phase = _progress.value?.phase
        val active = phase == DownloadPhase.QUEUED ||
            phase == DownloadPhase.DOWNLOADING ||
            phase == DownloadPhase.VERIFYING
        runCatching { onActiveChanged(active) }
    }

    /** Marks a failure of the staging file, which would otherwise look like a dropped connection. */
    private class StagingWriteException(cause: IOException) : IOException(cause)

    private inline fun <T> onDisk(response: TransportResponse, block: () -> T): T = try {
        block()
    } catch (error: IOException) {
        runCatching { response.body.close() }
        throw StagingWriteException(error)
    }

    private fun partFile(request: Request): File {
        val suffix = if (request.projector != null) PROJECTOR_SUFFIX else MODEL_SUFFIX
        return File(stagingDir, stagingName(request.entry.id) + suffix + PART_SUFFIX)
    }

    private fun finalFile(request: Request): File {
        val suffix = if (request.projector != null) PROJECTOR_SUFFIX else MODEL_SUFFIX
        return File(stagingDir, stagingName(request.entry.id) + suffix)
    }

    /**
     * The on-disk stem for [id]. Curated ids are already filename-safe and are returned unchanged, so
     * their existing .part files resume exactly where they were. A synthetic entry is not safe: the HF
     * browser builds an id like "hf:<owner>/<repo>:<file>", and a slash in
     * File(stagingDir, id + ".gguf.part") points at a directory that does not exist, so every HF
     * transfer died as a retried IOException writing zero bytes (P0-7). Unsafe characters become '_'
     * and a short hash of the original id keeps two ids that sanitise alike from sharing one resume
     * file (and therefore from corrupting each other's bytes).
     */
    private fun stagingName(id: String): String {
        val safe = id.map { char ->
            when {
                char in 'a'..'z' || char in 'A'..'Z' || char in '0'..'9' -> char
                char == '.' || char == '_' || char == '-' -> char
                else -> '_'
            }
        }.joinToString("")
        val stem = safe.trim('.').ifEmpty { "entry" }
        return if (stem == id) stem else stem + "-" + idStableHash(id)
    }

    /** FNV-1a 32-bit: stable across processes and JDKs, unlike any hashCode shortcut. */
    private fun idStableHash(id: String): String {
        var hash = -2128831035 // 0x811c9dc5
        for (char in id) {
            hash = hash xor char.code
            hash *= 16777619
        }
        return hash.toUInt().toString(16).padStart(8, '0')
    }

    companion object {
        private const val BUFFER_BYTES = 64 * 1024
        private const val MODEL_SUFFIX = ".gguf"
        private const val PROJECTOR_SUFFIX = ".mmproj.gguf"
        private const val PART_SUFFIX = ".part"
        private val RETRYABLE_REASONS = setOf(DownloadReasons.NETWORK, DownloadReasons.HTTP, DownloadReasons.STORAGE_LOW)

        /** Lowercase hex SHA-256 of a file, streamed so a 1 GB model never sits in memory. */
        fun sha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(BUFFER_BYTES)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().joinToString("") { byte -> "%02x".format(byte) }
        }
    }
}

/** Adapter so the app's HttpURLConnection transport and tests share the [TransportStream] shape. */
class StreamTransportBody(private val input: InputStream) : TransportStream {
    override fun read(buffer: ByteArray): Int = input.read(buffer)
    override fun close() = input.close()
}

/**
 * B4: the one decision behind the lifecycle-gated auto-resume of a download that was parked only
 * because the link happened to be metered.
 *
 * The problem this solves: the user asked for a model, the server side is fine, but the transfer
 * stopped with [DownloadReasons.NOT_UNMETERED] because the phone was on mobile data and the user
 * either declined the metered question or the default Wi-Fi policy refused. When Wi-Fi comes back
 * while the download screen is still in the foreground, the honest (and cheapest) fix is one silent
 * retry with the consent answer the user already gave — not a new consent question, and never a
 * transfer started from a background callback.
 *
 * This is a pure function on purpose: the Android host owns the lifecycle and the connectivity
 * callback, and this object owns the rules, so the rules are unit-tested on the JVM instead of being
 * re-derived (and drifting) at each call site.
 */
object DownloadAutoResume {
    /**
     * True only when every one of these holds:
     * - the parked transfer failed for exactly [DownloadReasons.NOT_UNMETERED] (never for a storage,
     *   checksum, HTTP, range or policy failure — those are not fixed by a network change);
     * - the screen that owns the question is in the foreground ([foreground], checked again by the
     *   caller when the callback fires, so a callback racing a pause cannot start a transfer);
     * - the link that just came back is unmetered ([unmetered]);
     * - this specific park has not already been auto-resumed once ([alreadyAutoResumed]) so a flapping
     *   link cannot loop the transfer.
     *
     * The retry must reuse the same consent answer as the failed request: the park itself proves
     * allowMetered was false, so the replay is always allowMetered = false. Answering a consent
     * question is a user action; this object never turns a refusal into permission.
     */
    fun shouldAutoResume(
        reason: String?,
        foreground: Boolean,
        unmetered: Boolean,
        alreadyAutoResumed: Boolean,
    ): Boolean = reason == DownloadReasons.NOT_UNMETERED &&
        foreground &&
        unmetered &&
        !alreadyAutoResumed

    /**
     * The consent answer an auto-resume replays: only a request that was refused for being metered
     * exists here, and it exists because [allowMetered] was false. Auto-resume therefore always
     * resumes on the unmetered link with [allowMetered] = false and never asks again.
     */
    fun allowMeteredForAutoResume(): Boolean = false
}
