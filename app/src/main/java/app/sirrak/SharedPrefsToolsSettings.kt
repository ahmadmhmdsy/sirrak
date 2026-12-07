package app.sirrak

import android.content.Context
import app.sirrak.core.tools.ToolFlag
import app.sirrak.core.tools.resolveToolFlag
import app.sirrak.feature.chat.ToolsSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Local-tools preference, stored beside the other settings. The stored value is the stable id
 * ("off"/"buttons"/"loop"), so an unknown or corrupt value resolves to BUTTONS through
 * [resolveToolFlag] instead of silently disabling tools or opening the model loop.
 */
class SharedPrefsToolsSettings(context: Context) : ToolsSettings {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _flag = MutableStateFlow(resolveToolFlag(prefs.getString(KEY_FLAG, null)))
    override val flag: StateFlow<ToolFlag> = _flag.asStateFlow()

    override fun setFlag(flag: ToolFlag) {
        prefs.edit().putString(KEY_FLAG, flag.name.lowercase()).apply()
        _flag.value = flag
    }

    companion object {
        const val PREFS_NAME = "sirrak_tools"
        const val KEY_FLAG = "tools_flag"
    }
}
