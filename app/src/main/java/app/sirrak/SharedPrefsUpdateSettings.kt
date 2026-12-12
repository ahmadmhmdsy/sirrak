package app.sirrak

import android.content.Context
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

    override fun setEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
        _enabled.value = enabled
    }

    override fun recordChecked(atMs: Long, notifiedVersion: String?) {
        prefs.edit().putLong(KEY_LAST_CHECKED, atMs).apply()
        _lastCheckedAtMs.value = atMs
        if (notifiedVersion != null) {
            prefs.edit().putString(KEY_NOTIFIED_VERSION, notifiedVersion).apply()
            _notifiedVersion.value = notifiedVersion
        }
    }

    private companion object {
        const val PREFS_NAME = "sirrak_updates"
        const val KEY_ENABLED = "enabled.v1"
        const val KEY_LAST_CHECKED = "last_checked.v1"
        const val KEY_NOTIFIED_VERSION = "notified_version.v1"
    }
}
