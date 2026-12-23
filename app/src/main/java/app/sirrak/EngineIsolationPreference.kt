package app.sirrak

import android.content.Context
import app.sirrak.engine.llamacpp.LlamaCppEngine

/**
 * 2.9 (docs/89 step 4b, docs/90 §8): the persisted app-start choice between the in-process engine
 * (off) and the isolated engine process (on). The composition reads it once at startup; switching
 * takes effect the next time the app opens, never live.
 *
 * [DEFAULT_ENABLED] is **false** because docs/89 step 4b allows on-by-default only when the engine
 * contract suite passes on both engines on a device, and that device run has not happened yet
 * (AC-3 open). Flip this one line with the contract-suite evidence.
 */
class EngineIsolationPreference(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, DEFAULT_ENABLED)
        set(value) {
            prefs.edit().putBoolean(KEY_ENABLED, value).apply()
        }

    companion object {
        const val PREFS_NAME = "sirrak_engine_isolation"
        const val KEY_ENABLED = "run_model_separately"
        const val DEFAULT_ENABLED = false

        /** Only a provider with an isolated host may run in the engine process. */
        val ALLOWLIST: Set<String> = setOf(LlamaCppEngine.ID)

        fun isAllowlisted(provider: String): Boolean = provider in ALLOWLIST
    }
}
