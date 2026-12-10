package app.sirrak

import app.sirrak.core.models.DownloadHttpException
import app.sirrak.core.models.DownloadTransport
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Why one source fetch refused the file; each caller maps these onto its own public sentences. */
internal enum class SourceFetchError {
    INVALID_URL,
    NETWORK,
    NOT_FOUND,
    GATED,
    TOO_LARGE,
    INTEGRITY,
}

/** What one fetch produced: the complete file on disk, or a stable refusal. Cancellation throws. */
internal sealed interface SourceFetch {
    class Downloaded(val file: File) : SourceFetch

    class Failed(val error: SourceFetchError) : SourceFetch
}

/**
 * The single HTTP-to-file helper shared by the speech and the embedding download paths: a GET through
 * [DownloadTransport], the byte cap, SHA-256 verification when the source published a digest, and
 * cleanup of the partial file on every refusal or cancellation.
 *
 * It deliberately returns a transport-neutral error instead of a reason string: speech and embeddings
 * each localise their own words, and neither module has to import the other. It never throws except
 * cancellation.
 */
internal suspend fun fetchSourceToFile(
    transport: DownloadTransport,
    url: String,
    target: File,
    expectedBytes: Long,
    sha256: String?,
    capBytes: Long,
    authorization: String?,
    onProgress: (received: Long, total: Long) -> Unit,
    onVerifying: () -> Unit,
): SourceFetch {
    if (!url.startsWith("https://", ignoreCase = true)) {
        return SourceFetch.Failed(SourceFetchError.INVALID_URL)
    }
    val response = try {
        transport.open(url, 0L, authorization)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (answered: DownloadHttpException) {
        return SourceFetch.Failed(httpFetchError(answered.status))
    } catch (failed: IOException) {
        return SourceFetch.Failed(SourceFetchError.NETWORK)
    } catch (failed: Exception) {
        return SourceFetch.Failed(SourceFetchError.NETWORK)
    } ?: return SourceFetch.Failed(SourceFetchError.NETWORK)

    val digest = sha256?.let { runCatching { MessageDigest.getInstance("SHA-256") }.getOrNull() }
    val total = expectedBytes.takeIf { it > 0L }
        ?: response.contentLength?.takeIf { it > 0L }
        ?: 0L
    var received = 0L
    target.delete()
    try {
        FileOutputStream(target).use { output ->
            val buffer = ByteArray(COPY_BUFFER_BYTES)
            while (true) {
                currentCoroutineContext().ensureActive()
                val read = response.body.read(buffer)
                if (read < 0) break
                if (read == 0) continue
                received += read
                if (received > capBytes) {
                    target.delete()
                    return SourceFetch.Failed(SourceFetchError.TOO_LARGE)
                }
                if (expectedBytes > 0L && received > expectedBytes) {
                    target.delete()
                    return SourceFetch.Failed(SourceFetchError.INTEGRITY)
                }
                output.write(buffer, 0, read)
                digest?.update(buffer, 0, read)
                onProgress(received, total)
            }
        }
    } catch (cancelled: CancellationException) {
        target.delete()
        throw cancelled
    } catch (failed: IOException) {
        target.delete()
        return SourceFetch.Failed(SourceFetchError.NETWORK)
    } finally {
        runCatching { response.body.close() }
    }

    onVerifying()
    if (received == 0L) {
        target.delete()
        return SourceFetch.Failed(SourceFetchError.INTEGRITY)
    }
    if (expectedBytes > 0L && received != expectedBytes) {
        target.delete()
        return SourceFetch.Failed(SourceFetchError.INTEGRITY)
    }
    if (digest != null && !sha256.isNullOrBlank()) {
        val actual = digest.digest().joinToString("") { byte -> String.format(Locale.US, "%02x", byte) }
        val expected = sha256.trim().removePrefix("sha256:")
        if (!actual.equals(expected, ignoreCase = true)) {
            target.delete()
            return SourceFetch.Failed(SourceFetchError.INTEGRITY)
        }
    }
    return SourceFetch.Downloaded(target)
}

private fun httpFetchError(status: Int): SourceFetchError = when (status) {
    404, 410 -> SourceFetchError.NOT_FOUND
    401, 403 -> SourceFetchError.GATED
    else -> SourceFetchError.NETWORK
}

private const val COPY_BUFFER_BYTES = 64 * 1024
