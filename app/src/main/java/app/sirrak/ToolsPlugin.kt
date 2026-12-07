package app.sirrak

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sirrak.core.design.SettingsPageScaffold
import app.sirrak.core.runtime.AppNavigator
import app.sirrak.core.runtime.ComposerTextRequests
import app.sirrak.core.runtime.PageContribution
import app.sirrak.core.runtime.PageIds
import app.sirrak.core.runtime.Plugin
import app.sirrak.core.runtime.PluginScope
import app.sirrak.core.runtime.SettingsDoor
import app.sirrak.core.runtime.Slots
import app.sirrak.core.tools.ToolFlag
import app.sirrak.feature.chat.ToolsComposerButton
import app.sirrak.feature.chat.ToolsPanel
import app.sirrak.feature.chat.ToolsPanelController
import app.sirrak.feature.chat.ToolsSettings
import app.sirrak.feature.chat.ToolsSettingsSection

/**
 * 1.8 tool platform composition. The host owns the storage and the executor; the chat feature owns
 * the row and the panel; Settings owns the OFF/buttons switch. The three deterministic tools are
 * buttons only — no model-chosen call exists in this build (docs/04 AGT-2, docs/58 Part 3).
 */
class ToolsPlugin(private val application: Application) : Plugin {

    override val id: String = "tools"

    override val requires: List<Class<*>> = listOf(
        ComposerTextRequests::class.java,
        AppNavigator::class.java,
    )

    override fun install(scope: PluginScope) {
        val settings = SharedPrefsToolsSettings(application)
        scope.provide(ToolsSettings::class.java, settings)
        val controller = ToolsPanelController(settings)
        scope.provide(ToolsPanelController::class.java, controller)
        val requests = scope.service(ComposerTextRequests::class.java)
        val navigator = scope.service(AppNavigator::class.java)

        // Next to the mic and the attach button; hidden while tools are OFF.
        scope.slotList(Slots.ChatComposerTrailing, order = 10) {
            ToolsComposerButton(controller = controller, settings = settings)
        }
        // Above the composer, like the dictation strip; an insert appends the result to the draft
        // through the host channel, so the panel never owns the text field.
        scope.slotList(Slots.ChatComposerAbove, order = 20) {
            ToolsPanel(
                controller = controller,
                settings = settings,
                onInsert = { value -> requests.append(value) },
            )
        }
        scope.door(
            SettingsDoor(
                id = "tools",
                labelRes = R.string.settings_tools_title,
                order = 30,
                summary = {
                    val flag by settings.flag.collectAsStateWithLifecycle()
                    stringResource(
                        if (flag == ToolFlag.OFF) {
                            R.string.settings_tools_summary_off
                        } else {
                            R.string.settings_tools_summary_buttons
                        },
                    )
                },
                onClick = { navigator.push(PageIds.SETTINGS_TOOLS) },
            ),
        )
        scope.page(
            PageContribution(PageIds.SETTINGS_TOOLS, labelRes = R.string.settings_tools_title) {
                SettingsPageScaffold(
                    title = stringResource(R.string.settings_tools_title),
                    onBack = { navigator.back() },
                ) {
                    ToolsSettingsSection(settings = settings)
                }
            },
        )
    }
}
