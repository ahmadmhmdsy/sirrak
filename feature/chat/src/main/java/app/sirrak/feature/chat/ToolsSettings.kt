package app.sirrak.feature.chat

import app.sirrak.core.tools.ToolFlag
import kotlinx.coroutines.flow.StateFlow

/**
 * The local-tools switch. The host owns the storage; the composer row and the Settings page read the
 * same flow, so turning tools off closes the row on the next frame (docs/59 §8.4).
 */
interface ToolsSettings {
    val flag: StateFlow<ToolFlag>

    fun setFlag(flag: ToolFlag)
}
