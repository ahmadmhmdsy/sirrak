package app.sirrak

import android.util.Log
import app.sirrak.core.privacy.NetworkAudit
import app.sirrak.core.privacy.NetworkOutcome
import app.sirrak.core.privacy.OfflineModeStore
import app.sirrak.core.runtime.UpdateCheckResult
import app.sirrak.core.runtime.UpdateChecker
import app.sirrak.core.runtime.UpdateFailureReason
import app.sirrak.core.runtime.UpdateRelease
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The opt-in update check (2.4.0): one GET of the public GitHub Releases API, no account, no token
 * and no user data. It exists because the founder ships the APK outside Google Play, where the store
 * cannot tell him that a newer release is waiting.
 *
 * Privacy: the request goes through the same on-device [NetworkAudit] as every other network seam
 * and is refused entirely while the user's offline-only switch is on. The only thing that leaves the
 * device is the HTTP request itself; the User-Agent names the app and its version, exactly as a
 * browser names itself.
 */
class GitHubUpdateChecker(
    private val audit: NetworkAudit,
    private val offlineMode: OfflineModeStore,
    private val userAgent: String,
    private val releasesUrl: String = RELEASES_URL,
    private val connectTimeoutMs: Int = 10_000,
    private val readTimeoutMs: Int = 15_000,
) : UpdateChecker {

    override suspend fun latest(currentVersion: String): UpdateCheckResult = withContext(Dispatchers.IO) {
        // PRV-2: offline-only means no socket at all, not a failed socket.
        if (offlineMode.isOfflineOnly()) return@withContext UpdateCheckResult.Failed(
            UpdateFailureReason.OFFLINE_ONLY,
        )
        val host = runCatching { URL(releasesUrl).host }.getOrDefault(ENDPOINT_HOST)
        audit.record(ENDPOINT_ID, host, outcome = NetworkOutcome.STARTED)
        Log.i(TAG, "update check GET $releasesUrl")
        try {
            val body = fetch(releasesUrl)
            audit.record(ENDPOINT_ID, host, bytes = body.length.toLong(), outcome = NetworkOutcome.COMPLETED)
            val result = GitHubReleaseParser.parse(body, currentVersion)
            Log.i(TAG, "update check -> " + result.describe())
            result
        } catch (http: HttpStatusException) {
            audit.record(ENDPOINT_ID, host, outcome = NetworkOutcome.FAILED)
            Log.w(TAG, "update check HTTP " + http.status)
            UpdateCheckResult.Failed(UpdateFailureReason.HTTP)
        } catch (error: IOException) {
            audit.record(ENDPOINT_ID, host, outcome = NetworkOutcome.FAILED)
            Log.w(TAG, "update check network failure: " + error.javaClass.simpleName)
            UpdateCheckResult.Failed(UpdateFailureReason.NETWORK)
        }
    }

    private fun fetch(url: String): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("X-GitHub-Api-Version", API_VERSION)
            setRequestProperty("User-Agent", userAgent)
        }
        try {
            val status = connection.responseCode
            if (status !in 200..299) throw HttpStatusException(status)
            val stream = connection.inputStream
            return stream.use { input ->
                val buffer = ByteArray(8 * 1024)
                val out = StringBuilder()
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                    // A release body is text; 128 KiB is far more than the fields we read and bounds
                    // a hostile or misconfigured answer instead of trusting Content-Length.
                    if (total > MAX_BODY_BYTES) throw IOException("release answer exceeded " + MAX_BODY_BYTES)
                    out.append(String(buffer, 0, read, Charsets.UTF_8))
                }
                out.toString()
            }
        } finally {
            connection.disconnect()
        }
    }

    private class HttpStatusException(val status: Int) : IOException("HTTP " + status)

    companion object {
        /** The endpoint id declared in app.json and shown in the privacy screen and network log. */
        const val ENDPOINT_ID = "update_check"

        /** Host of the public API, named here so a test can compare it with app.json. */
        const val ENDPOINT_HOST = "api.github.com"

        /** The founder's public repository; the releases page is the install path outside Play. */
        const val REPOSITORY = "ahmadmhmdsy/sirrak"

        const val RELEASES_URL = "https://api.github.com/repos/" + REPOSITORY + "/releases/latest"

        private const val API_VERSION = "2022-11-28"
        private const val MAX_BODY_BYTES = 128 * 1024
        private const val TAG = "SirrakUpdates"
    }
}

/**
 * Reads one GitHub "latest release" document into a typed answer. Pure and testable: no Android, no
 * socket. A draft or prerelease is never announced; an unparsable document is a typed failure
 * instead of an exception that could crash the settings page.
 */
object GitHubReleaseParser {

    private val json = Json { ignoreUnknownKeys = true }

    fun parse(raw: String, currentVersion: String): UpdateCheckResult {
        val release = runCatching { json.decodeFromString<GitHubReleaseDto>(raw) }.getOrNull()
            ?: return UpdateCheckResult.Failed(UpdateFailureReason.UNREADABLE)
        if (release.draft || release.prerelease) {
            return UpdateCheckResult.UpToDate(currentVersion)
        }
        val tag = release.tag_name.trim()
        val version = app.sirrak.core.runtime.UpdateVersions.core(tag)
            ?: return UpdateCheckResult.Failed(UpdateFailureReason.UNREADABLE)
        val url = release.html_url.trim()
        if (url.isEmpty() || !url.startsWith("https://")) {
            return UpdateCheckResult.Failed(UpdateFailureReason.UNREADABLE)
        }
        return if (app.sirrak.core.runtime.UpdateVersions.isNewer(version, currentVersion)) {
            UpdateCheckResult.Available(
                UpdateRelease(
                    versionName = version,
                    tagName = tag,
                    releaseUrl = url,
                    publishedAt = release.published_at,
                ),
            )
        } else {
            UpdateCheckResult.UpToDate(currentVersion)
        }
    }
}

@Serializable
internal data class GitHubReleaseDto(
    val tag_name: String = "",
    val html_url: String = "",
    val published_at: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
)

internal fun UpdateCheckResult.describe(): String = when (this) {
    is UpdateCheckResult.UpToDate -> "up to date (" + currentVersion + ")"
    is UpdateCheckResult.Available -> "available (" + release.versionName + ")"
    is UpdateCheckResult.Failed -> "failed (" + reason.id + ")"
}
