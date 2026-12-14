package app.sirrak.core.runtime

import kotlinx.coroutines.flow.StateFlow

/**
 * One stable release the optional update check found. Only the fields the app shows are kept: the
 * version, the tag it came from, the public release page and when GitHub published it. The release
 * body is deliberately not stored: the app links to the page instead of rendering untrusted HTML.
 */
data class UpdateRelease(
    val versionName: String,
    val tagName: String,
    val releaseUrl: String,
    val publishedAt: String? = null,
)

/** The answer of one check. Typed, so the UI can name exactly why it has nothing to show. */
sealed interface UpdateCheckResult {
    data class UpToDate(val currentVersion: String) : UpdateCheckResult

    data class Available(val release: UpdateRelease) : UpdateCheckResult

    data class Failed(val reason: UpdateFailureReason) : UpdateCheckResult
}

/** Why a check produced no answer. The ids are stable for tests and the network log. */
enum class UpdateFailureReason(val id: String) {
    /** The user's offline-only switch is on; no request was attempted. */
    OFFLINE_ONLY("offline_only"),

    /** The request could not be made (no network, DNS, timeout, TLS). */
    NETWORK("network"),

    /** GitHub answered with a non-2xx status. */
    HTTP("http"),

    /** The answer arrived but could not be read as a stable release. */
    UNREADABLE("unreadable"),
    ;

    companion object {
        fun fromId(id: String): UpdateFailureReason? = entries.firstOrNull { it.id == id }
    }
}

/**
 * The network seam of the opt-in update check. Pure JVM: the app owns the HTTP client, the offline
 * switch and the network log; a test can substitute an answer without a socket.
 */
interface UpdateChecker {
    suspend fun latest(currentVersion: String): UpdateCheckResult
}

/**
 * Persisted state of the optional check. Off by default (the founder's lock): the app makes no
 * update request until the user turns this on, and turning it off silences both the manual action
 * and the on-open check.
 */
interface UpdateSettings {
    val enabled: StateFlow<Boolean>

    /** Epoch milliseconds of the last completed check; null when it never ran. */
    val lastCheckedAtMs: StateFlow<Long?>

    /** The version already announced by a notification, so one release is never posted twice. */
    val notifiedVersion: StateFlow<String?>

    /**
     * The last answer, persisted across process restarts (2.6.0 interaction P1-I-3). Only the
     * verdict and the version/URL it needs are stored, never the release body. Null means no answer
     * is on record, which is not the same as "a check never ran" — [lastCheckedAtMs] owns that.
     */
    val lastResult: StateFlow<UpdateCheckResult?>

    fun setEnabled(enabled: Boolean)

    /**
     * Records a completed check. [result] is persisted as the last answer; a null result keeps the
     * previous answer (the notification-only update never invents a second answer).
     */
    fun recordChecked(
        atMs: Long,
        notifiedVersion: String? = null,
        result: UpdateCheckResult? = null,
    )
}

/**
 * Version comparison for the update check. GitHub tags are `vX.Y.Z`; this app's version is
 * `X.Y.Z`. A tag with a suffix (`-rc1`, `+build`) compares by its numeric core only, and the
 * checker never announces a GitHub prerelease because `/releases/latest` excludes them.
 */
object UpdateVersions {

    /** Returns the numeric core ("2.4.0") of a tag or version name, or null when it has none. */
    fun core(raw: String): String? {
        val parts = numericParts(raw) ?: return null
        return parts.joinToString(".")
    }

    /** True when [candidate] is a strictly newer release than [current]. */
    fun isNewer(candidate: String, current: String): Boolean {
        val left = numericParts(candidate) ?: return false
        val right = numericParts(current) ?: return false
        val size = maxOf(left.size, right.size)
        for (index in 0 until size) {
            val a = left.getOrElse(index) { 0 }
            val b = right.getOrElse(index) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    /** All numeric components of the version core, in order; null for a value without one. */
    private fun numericParts(raw: String): List<Int>? {
        val trimmed = raw.trim().removePrefix("v").removePrefix("V")
        val core = trimmed.substringBefore('-').substringBefore('+')
        if (core.isEmpty()) return null
        val pieces = core.split('.')
        if (pieces.size > 4) return null
        val parts = pieces.map { piece ->
            if (piece.isEmpty() || piece.any { !it.isDigit() }) return null
            piece.toIntOrNull() ?: return null
        }
        return parts
    }
}
