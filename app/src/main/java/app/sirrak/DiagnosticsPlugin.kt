package app.sirrak

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.sirrak.core.design.SettingsNote
import app.sirrak.core.design.SettingsPageScaffold
import app.sirrak.core.design.SettingsRow
import app.sirrak.core.design.SettingsSection
import app.sirrak.core.design.SettingsSwitchRow
import app.sirrak.core.runtime.AppNavigator
import app.sirrak.core.runtime.PageContribution
import app.sirrak.core.runtime.PageIds
import app.sirrak.core.runtime.Plugin
import app.sirrak.core.runtime.PluginScope
import app.sirrak.core.runtime.SettingsDoor
import app.sirrak.diagnostics.DiagnosticsService

/**
 * 1.9 A-4: the diagnostics surface (docs/59 §5 A-4). One tap builds a bounded, whitelisted local
 * report and hands it to the system share sheet; the app itself never sends it and no network code is
 * involved. The report contents are decided in `diagnostics/DiagnosticsReport.kt`, not here.
 */
class DiagnosticsPlugin(
    /** Shown as the share subject; the feature cannot read the app's R.string from a page body. */
    private val appLabel: String = "Sirrak",
) : Plugin {

    override val id: String = "diagnostics"

    override val requires: List<Class<*>> = listOf(
        DiagnosticsService::class.java,
        AppNavigator::class.java,
    )

    override fun install(scope: PluginScope) {
        val diagnostics = scope.service(DiagnosticsService::class.java)
        val navigator = scope.service(AppNavigator::class.java)

        scope.door(
            SettingsDoor(
                id = "diagnostics",
                labelRes = R.string.diagnostics_title,
                order = 45,
                summary = { stringResource(R.string.diagnostics_summary) },
                onClick = { navigator.push(PageIds.SETTINGS_DIAGNOSTICS) },
            ),
        )
        scope.page(
            PageContribution(PageIds.SETTINGS_DIAGNOSTICS, labelRes = R.string.diagnostics_title) {
                SettingsPageScaffold(
                    title = stringResource(R.string.diagnostics_title),
                    onBack = { navigator.back() },
                ) {
                    DiagnosticsSection(diagnostics = diagnostics, appLabel = appLabel)
                }
            },
        )
    }
}

/** What happened when the user asked for the report; the page states it instead of assuming a share. */
internal enum class DiagnosticsShareOutcome { SHARED, COPIED, FAILED }

@Composable
internal fun DiagnosticsSection(
    diagnostics: DiagnosticsService,
    appLabel: String,
) {
    val context = LocalContext.current
    val isolation = remember(context) { EngineIsolationPreference(context) }
    // 2.9 (UI-7): the saved switch; the composition reads it on the next app start, never live.
    var runModelSeparately by remember { mutableStateOf(isolation.enabled) }
    var outcome by remember { mutableStateOf<DiagnosticsShareOutcome?>(null) }
    Column(Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
        SettingsSection(title = stringResource(R.string.diagnostics_title)) {
            SettingsSwitchRow(
                label = stringResource(R.string.diagnostics_isolation_label),
                checked = runModelSeparately,
                onCheckedChange = { enabled ->
                    runModelSeparately = enabled
                    isolation.enabled = enabled
                },
                description = stringResource(R.string.diagnostics_isolation_helper),
            )
            SettingsNote(stringResource(R.string.diagnostics_isolation_next_open))
            SettingsRow(
                label = stringResource(R.string.diagnostics_action),
                onClick = {
                    outcome = runCatching {
                        shareReport(
                            context = context,
                            report = diagnostics.buildReport(),
                            subject = appLabel + " · " + context.getString(R.string.diagnostics_share_subject),
                        )
                    }.getOrDefault(DiagnosticsShareOutcome.FAILED)
                },
            )
            SettingsNote(stringResource(R.string.diagnostics_events, diagnostics.eventCount()))
            SettingsNote(stringResource(R.string.diagnostics_note))
        }
        outcome?.let { result ->
            val message = when (result) {
                DiagnosticsShareOutcome.SHARED -> R.string.diagnostics_shared
                DiagnosticsShareOutcome.COPIED -> R.string.diagnostics_copied
                DiagnosticsShareOutcome.FAILED -> R.string.diagnostics_failed
            }
            SettingsNote(stringResource(message))
        }
    }
}

/**
 * Offers the report to the system share sheet; with no handler it copies the text so the user still
 * gets their report (the same honest fallback the privacy feature uses for AI reports).
 */
internal fun shareReport(context: Context, report: String, subject: String): DiagnosticsShareOutcome {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, report)
    }
    val chooser = Intent.createChooser(send, null).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // Sirrak accepts shared text as a draft, so without this the report would offer "share it to
        // Sirrak"; a diagnostics report belongs to the user's chosen support channel, not back into
        // the app it describes.
        putExtra(
            Intent.EXTRA_EXCLUDE_COMPONENTS,
            arrayOf(ComponentName(context, MainActivity::class.java)),
        )
    }
    if (runCatching { context.startActivity(chooser) }.isSuccess) return DiagnosticsShareOutcome.SHARED
    val clipboard = context.getSystemService(ClipboardManager::class.java)
        ?: return DiagnosticsShareOutcome.FAILED
    return runCatching {
        clipboard.setPrimaryClip(ClipData.newPlainText(subject, report))
        DiagnosticsShareOutcome.COPIED
    }.getOrDefault(DiagnosticsShareOutcome.FAILED)
}
