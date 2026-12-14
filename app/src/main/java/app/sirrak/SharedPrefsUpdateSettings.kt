package app.sirrak

import android.content.Context
import android.content.SharedPreferences
import app.sirrak.core.runtime.UpdateCheckResult
import app.sirrak.core.runtime.UpdateFailureReason
import app.sirrak.core.runtime.UpdateRelease
import app.sirrak.core.runtime.UpdateSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Persisted state of the opt-in update check. One small preference file, read once at construction
 * and written on every change; nothing is ever sent from here.
 *
 * Defaults: **off**, never checked, nothing announced. That is the founder's lock for 2.4.0 - the
 * fifth network endpoint cannot be contacted until the user turns this on.
 *
 * 2.6.0 interaction P1-I-3: the last answer is persisted too, not only the last-checked time. Before
 * this the page could print "last checked: ..." directly above "not checked yet" after a restart,
 * and an available release disappeared until the next 12-hour window. Only the verdict and the
 * version/URL it needs are stored; the release body never is.
 */
class SharedPrefsUpdateSettings(context: Context) : UpdateSettings {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _enabled = MutableStateFlow(prefs.getBoolean(KEY_ENABLED, false))
    override val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val _lastCheckedAtMs = MutableStateFlow(
        prefs.getLong(KEY_LAST_CHECKED, 0L).takeIf { it > 0L },
    )
    override val lastCheckedAtMs: StateFlow<Long?> = _lastCheckedAtMs.asStateFlow()

    private val _notifiedVersion = MutableStateFlow(
        prefs.getString(KEY_NOTIFIED_VERSION, null)?.takeIf { it.isNotBlank() },
    )
    override val notifiedVersion: StateFlow<String?> = _notifiedVersion.asStateFlow()

    private val _lastResult = MutableStateFlow(loadLastResult(prefs))
    override val lastResult: StateFlow<UpdateCheckResult?> = _lastResult.asStateFlow()

    override fun setEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
        _enabled.value = enabled
    }

    override fun recordChecked(
        atMs: Long,
        notifiedVersion: String?,
        result: UpdateCheckResult?,
    ) {
        val editor = prefs.edit().putLong(KEY_LAST_CHECKED, atMs)
        if (notifiedVersion != null) editor.putString(KEY_NOTIFIED_VERSION, notifiedVersion)
        if (result != null) {
            // Clear the other verdict's fields first: a later check must not read yesterday's URL.
            editor
                .remove(KEY_LAST_VERSION)
                .remove(KEY_LAST_TAG)
                .remove(KEY_LAST_URL)
                .remove(KEY_LAST_FAILURE)
            when (result) {
                is UpdateCheckResult.Available -> editor
                    .putString(KEY_LAST_KIND, KIND_AVAILABLE)
                    .putString(KEY_LAST_VERSION, result.release.versionName)
                    .putString(KEY_LAST_TAG, result.release.tagName)
                    .putString(KEY_LAST_URL, result.release.releaseUrl)

                is UpdateCheckResult.UpToDate -> editor
                    .putString(KEY_LAST_KIND, KIND_CURRENT)
                    .putString(KEY_LAST_VERSION, result.currentVersion)

                is UpdateCheckResult.Failed -> editor
                    .putString(KEY_LAST_KIND, KIND_FAILED)
                    .putString(KEY_LAST_FAILURE, result.reason.id)
            }
        }
        editor.apply()
        _lastCheckedAtMs.value = atMs
        if (notifiedVersion != null) _notifiedVersion.value = notifiedVersion
        if (result != null) _lastResult.value = result
    }

    private companion object {
        const val PREFS_NAME = "sirrak_updates"
        const val KEY_ENABLED = "enabled.v1"
        const val KEY_LAST_CHECKED = "last_checked.v1"
        const val KEY_NOTIFIED_VERSION = "notified_version.v1"
        const val KEY_LAST_KIND = "last_answer_kind.v1"
        const val KEY_LAST_VERSION = "last_answer_version.v1"
        const val KEY_LAST_TAG = "last_answer_tag.v1"
        const val KEY_LAST_URL = "last_answer_url.v1"
        const val KEY_LAST_FAILURE = "last_answer_failure.v1"

        const val KIND_AVAILABLE = "available"
        const val KIND_CURRENT = "up_to_date"
        const val KIND_FAILED = "failed"

        /**
         * Tolerant read: an unknown kind, a missing version or a non-GitHub URL means no answer, not
         * a crash and not a fabricated verdict. The app itself only ever writes these keys.
         */
        fun loadLastResult(prefs: SharedPreferences): UpdateCheckResult? =
            when (prefs.getString(KEY_LAST_KIND, null)) {
                KIND_AVAILABLE -> {
                    val version = prefs.getString(KEY_LAST_VERSION, null)?.takeIf { it.isNotBlank() }
                    val url = prefs.getString(KEY_LAST_URL, null)
                        ?.takeIf { it.startsWith("https://github.com/") }
                    if (version != null && url != null) {
                        UpdateCheckResult.Available(
                            UpdateRelease(
                                versionName = version,
                                tagName = prefs.getString(KEY_LAST_TAG, null)?.takeIf { it.isNotBlank() }
                                    ?: "v$version",
                                releaseUrl = url,
                            ),
                        )
                    } else {
                        null
                    }
                }

                KIND_CURRENT -> prefs.getString(KEY_LAST_VERSION, null)
                    ?.takeIf { it.isNotBlank() }
                    ?.let { UpdateCheckResult.UpToDate(it) }

                KIND_FAILED -> prefs.getString(KEY_LAST_FAILURE, null)
                    ?.let { UpdateFailureReason.fromId(it) }
                    ?.let { UpdateCheckResult.Failed(it) }

                else -> null
            }
    }
}
