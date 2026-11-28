package app.sirrak

import app.sirrak.core.models.DownloadHttpException
import app.sirrak.core.models.DownloadTransport
import app.sirrak.core.models.TransportResponse
import app.sirrak.core.models.TransportStream
import app.sirrak.core.privacy.NetworkAudit
import app.sirrak.core.privacy.NetworkOutcome
import android.util.Log
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The real transport behind [app.sirrak.core.models.ModelDownloader]: HTTP(S) with range requests so a
 * paused or interrupted download resumes at the exact byte. Everything here is I/O only - retry,
 * checksum, storage and licence policy stay in the pure-JVM downloader, where they are unit-tested.
 *
 * Redirects are followed here by hand rather than by [HttpURLConnection]: the resolver answers a gated
 * or very large file with a 302 to a CDN, and P0-7 needed the final URL, the hop count and the HTTP
 * status in the log instead of a silent "network" failure. The Authorization header is only sent to
 * the host it was typed for, so a redirect to the CDN (whose URL is signed) cannot leak the token.
 *
 * Honest limits: no proxy configuration, no certificate pinning and no background scheduler; the
 * download runs while the app process is alive and resumes from the .part file on the next start.
 * Hosting is Hugging Face's public resolver (doc 17 F7): one GET per file, redirects followed, no
 * analytics. [authorization] is used only when the user typed a token for a gated repository and is
 * never persisted by this class.
 */
class HttpDownloadTransport(
    private val connectTimeoutMs: Int = 20_000,
    private val readTimeoutMs: Int = 30_000,
    private val userAgent: String = "Sirrak/0.1 (Android; on-device model downloader)",
    /** PRV-2: every call through this transport is recorded on-device, never sent anywhere. */
    private val audit: NetworkAudit? = null,
    private val endpointId: String = "model_download",
) : DownloadTransport {

    override suspend fun open(
        url: String,
        offset: Long,
        authorization: String?,
    ): TransportResponse? = withContext(Dispatchers.IO) {
        val token = authorization?.takeIf { it.isNotBlank() }
        // A token belongs to the repository host it was typed for. The CDN hop is a signed URL that
        // does not need it, so dropping it there is both correct and the safe default.
        val tokenHost = runCatching { URL(url).host }.getOrNull()
        Log.i(
            TAG,
            "download GET $url range=" + (if (offset > 0L) "bytes=$offset-" else "none") +
                " ua=$userAgent redirects=manual",
        )
        openFollowingRedirects(
            current = url,
            offset = offset,
            token = token,
            tokenHost = tokenHost,
            hop = 0,
        )
    }

    /**
     * One GET hop, retried by hand for redirects. Split out of [open] rather than written as a loop
     * with an inner try/catch: the recursion keeps "a throw means no response" readable, and a hop
     * that answers 3xx never shares a connection with the hop it points at.
     */
    private fun openFollowingRedirects(
        current: String,
        offset: Long,
        token: String?,
        tokenHost: String?,
        hop: Int,
    ): TransportResponse? {
        if (hop > MAX_REDIRECTS) {
            Log.w(TAG, "download gave up after $MAX_REDIRECTS redirects for $current")
            record(current, bytes = 0L, outcome = NetworkOutcome.FAILED)
            return null
        }
        val target = URL(current)
        val connection = (target.openConnection() as HttpURLConnection).apply {
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            instanceFollowRedirects = false
            setRequestProperty("Accept-Encoding", "identity")
            setRequestProperty("User-Agent", userAgent)
            if (offset > 0L) setRequestProperty("Range", "bytes=$offset-")
            if (token != null && target.host == tokenHost) {
                setRequestProperty("Authorization", "Bearer $token")
            }
        }
        try {
            val code = connection.responseCode
            val location = connection.getHeaderField("Location")
            if (code in REDIRECT_CODES) {
                connection.disconnect()
                if (location.isNullOrBlank()) {
                    Log.w(TAG, "download HTTP $code with no usable redirect (hop=$hop) for $current")
                    record(current, bytes = 0L, outcome = NetworkOutcome.FAILED)
                    return null
                }
                val next = runCatching { URL(target, location).toString() }.getOrDefault(location)
                Log.i(TAG, "download HTTP $code redirect hop=$hop $current -> $next")
                return openFollowingRedirects(next, offset, token, tokenHost, hop + 1)
            }
            if (code !in 200..299) {
                Log.w(
                    TAG,
                    "download HTTP $code range=" + (if (offset > 0L) "bytes=$offset-" else "none") +
                        " final=$current",
                )
                throw DownloadHttpException(code, current)
            }
            val supportsRange = offset > 0L && code == HttpURLConnection.HTTP_PARTIAL
            val contentLength = connection.contentLengthLong.takeIf { it >= 0L }
            val contentType = connection.contentType
            Log.i(
                TAG,
                "download HTTP $code range=" + (if (offset > 0L) "bytes=$offset-" else "none") +
                    " length=$contentLength supportsRange=$supportsRange" +
                    " type=$contentType final=$current",
            )
            record(current, bytes = contentLength ?: 0L, outcome = NetworkOutcome.COMPLETED)
            val input = connection.inputStream
            return TransportResponse(
                contentLength = contentLength,
                supportsRange = supportsRange,
                body = object : TransportStream {
                    override fun read(buffer: ByteArray): Int = input.read(buffer)

                    override fun close() {
                        runCatching { input.close() }
                        connection.disconnect()
                    }
                },
            )
        } catch (rejection: DownloadHttpException) {
            record(current, bytes = 0L, outcome = NetworkOutcome.FAILED)
            connection.disconnect()
            throw rejection
        } catch (error: IOException) {
            record(current, bytes = 0L, outcome = NetworkOutcome.FAILED)
            connection.disconnect()
            throw error
        }
    }

    /** Host is parsed from the URL, so the audit log never depends on a hardcoded host list. */
    private fun record(url: String, bytes: Long, outcome: NetworkOutcome) {
        val recorder = audit ?: return
        val host = runCatching { URL(url).host }.getOrDefault(url)
        runCatching { recorder.record(endpointId, host, bytes = bytes, outcome = outcome) }
    }

    private companion object {
        const val TAG = "SirrakDownload"

        /** 301, 302, 303, 307, 308: the resolver's CDN hand-off and any scheme repair. */
        val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
        const val MAX_REDIRECTS = 5
    }
}
