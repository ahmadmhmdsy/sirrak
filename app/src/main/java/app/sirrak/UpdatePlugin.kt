package app.sirrak

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sirrak.core.design.AnnounceOnce
import app.sirrak.core.design.SettingsDivider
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
import app.sirrak.core.runtime.UpdateCheckResult
import app.sirrak.core.runtime.UpdateFailureReason
import app.sirrak.core.runtime.UpdateSettings

/**
 * The opt-in update check as a Settings door plus its page (2.4.0). It lives in the app module
 * because it is the host's own concern, not a feature: the APK is distributed outside Play, so the
 * app offers one honest, switchable check of the founder's public GitHub releases.
 *
 * The door's live summary and the page read the same [UpdateService] and [UpdateSettings]; nothing
 * here owns state. The switch is off by default, so a fresh install shows an off row and makes no
 * request until the reader taps it.
 */
class UpdatePlugin : Plugin {
    override val id: String = "updates"

    override val requires: List<Class<*>> = listOf(
        UpdateService::class.java,
        UpdateSettings::class.java,
        AppNavigator::class.java,
    )

    override fun install(scope: PluginScope) {
        val service = scope.service(UpdateService::class.java)
        val settings = scope.service(UpdateSettings::class.java)
        val navigator = scope.service(AppNavigator::class.java)
        scope.door(
            SettingsDoor(
                id = "updates",
                labelRes = R.string.settings_updates,
                order = 38,
                summary = { updateDoorSummary(settings, service) },
                onClick = { navigator.push(PageIds.SETTINGS_UPDATES) },
            ),
        )
        scope.page(
            PageContribution(PageIds.SETTINGS_UPDATES, labelRes = R.string.settings_updates) {
                SettingsPageScaffold(
                    title = stringResource(R.string.settings_updates),
                    onBack = { navigator.back() },
                ) {
                    UpdateSection(service, settings)
                }
            },
        )
    }
}

/** The door summary as a composable so it re-reads the live flows every time Settings composes. */
@Composable
private fun updateDoorSummary(settings: UpdateSettings, service: UpdateService): String {
    val enabled by settings.enabled.collectAsStateWithLifecycle()
    val checking by service.checking.collectAsStateWithLifecycle()
    val state by service.state.collectAsStateWithLifecycle()
    if (!enabled) return stringResource(R.string.update_door_off)
    if (checking) return stringResource(R.string.update_door_checking)
    return when (val result = state) {
        is UpdateCheckResult.Available -> stringResource(
            R.string.update_door_available,
            result.release.versionName,
        )
        is UpdateCheckResult.UpToDate -> stringResource(R.string.update_door_current)
        is UpdateCheckResult.Failed -> stringResource(R.string.update_door_failed)
        null -> stringResource(R.string.update_door_not_checked)
    }
}

@Composable
fun UpdateSection(service: UpdateService, settings: UpdateSettings) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val enabled by settings.enabled.collectAsStateWithLifecycle()
    val checking by service.checking.collectAsStateWithLifecycle()
    val state by service.state.collectAsStateWithLifecycle()
    val lastCheckedAtMs by settings.lastCheckedAtMs.collectAsStateWithLifecycle()
    var notifyRecheck by remember { mutableStateOf(0) }
    var linkFailed by remember { mutableStateOf(false) }
    // P1-03: speak a check when it starts and its outcome when it lands, not when a stored answer is
    // merely re-read on entering the page.
    var sawCheck by remember { mutableStateOf(false) }
    LaunchedEffect(checking) { if (checking) sawCheck = true }
    val announcement = if (!sawCheck) {
        null
    } else when {
        checking -> stringResource(R.string.update_door_checking)
        state is UpdateCheckResult.Available ->
            stringResource(R.string.update_door_available, (state as UpdateCheckResult.Available).release.versionName)
        state is UpdateCheckResult.UpToDate -> stringResource(R.string.update_door_current)
        state is UpdateCheckResult.Failed -> updateFailureText((state as UpdateCheckResult.Failed).reason)
        else -> null
    }
    announcement?.let { AnnounceOnce(it) }
    val canNotify = remember(enabled, state, notifyRecheck) { UpdateNotifications.enabled(context) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { notifyRecheck++ }

    Column(Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
        // V-05: the app bar already prints «التحديثات» in Amiri; no second Plex copy above the card.
        SettingsSection(title = null) {
            SettingsSwitchRow(
                label = stringResource(R.string.update_check_label),
                checked = enabled,
                onCheckedChange = { on ->
                    settings.setEnabled(on)
                    // I-13: this asks whenever it is turned on while POST_NOTIFICATIONS is not
                    // granted; there is no remembered "asked once" flag, and Android itself stops
                    // showing the dialog after repeated denials. The copy makes no "asked once"
                    // claim (update_check_description names only the 12-hour cadence), and the
                    // update_notifications_blocked note explains the outcome when it is off.
                    // Turning it off stops both triggers and cancels a request that is already in
                    // flight (P2-I-4).
                    if (on) {
                        requestNotificationPermissionIfNeeded(context, permissionLauncher::launch)
                        service.check()
                    } else {
                        service.cancel()
                    }
                },
                description = stringResource(R.string.update_check_description),
            )
            SettingsDivider()
            // V-02: the page always answers "which version am I on?" and "what is the update
            // state?", instead of hiding both behind the opt-in switch.
            SettingsRow(
                label = stringResource(R.string.about_version),
                value = BuildConfig.VERSION_NAME,
            )
            SettingsDivider()
            SettingsRow(
                label = stringResource(R.string.update_check_now),
                value = when {
                    checking -> stringResource(R.string.update_door_checking)
                    !enabled -> stringResource(R.string.update_door_off)
                    else -> null
                },
                enabled = enabled && !checking,
                onClick = if (enabled && !checking) {
                    ({ linkFailed = false; service.check() })
                } else {
                    null
                },
            )
            if (!enabled) {
                SettingsNote(stringResource(R.string.update_check_off_hint))
            }
            if (lastCheckedAtMs != null) {
                SettingsNote(
                    stringResource(R.string.update_last_checked, formatCheckedAt(context, lastCheckedAtMs!!)),
                )
            }
            when (val result = state) {
                is UpdateCheckResult.Available -> {
                    SettingsRow(
                        label = stringResource(R.string.update_available_row),
                        value = result.release.versionName,
                    )
                    SettingsRow(
                        label = stringResource(R.string.update_open_release),
                        onClick = {
                            // P2-I-12: a stripped build can have no browser; a failed link is a
                            // sentence here, not a crash.
                            linkFailed = runCatching {
                                uriHandler.openUri(result.release.releaseUrl)
                            }.isFailure
                        },
                    )
                    SettingsNote(stringResource(R.string.update_available_note))
                }
                is UpdateCheckResult.UpToDate -> SettingsNote(
                    stringResource(R.string.update_up_to_date, result.currentVersion),
                )
                is UpdateCheckResult.Failed -> SettingsNote(updateFailureText(result.reason))
                null -> SettingsNote(
                    stringResource(
                        if (lastCheckedAtMs == null) {
                            R.string.update_door_not_checked
                        } else {
                            R.string.update_previous_result_missing
                        },
                    ),
                )
            }
            if (linkFailed) SettingsNote(stringResource(R.string.update_link_failed))
            SettingsDivider()
            SettingsNote(stringResource(R.string.update_note))
            if (!canNotify && (enabled || state != null)) {
                SettingsNote(stringResource(R.string.update_notifications_blocked))
            }
        }
    }
}

@Composable
private fun updateFailureText(reason: UpdateFailureReason): String = when (reason) {
    UpdateFailureReason.OFFLINE_ONLY -> stringResource(R.string.update_failed_offline)
    UpdateFailureReason.NETWORK -> stringResource(R.string.update_failed_network)
    UpdateFailureReason.HTTP -> stringResource(R.string.update_failed_http)
    UpdateFailureReason.UNREADABLE -> stringResource(R.string.update_failed_unreadable)
}

/** Android 13+ needs the runtime notification permission before the result can be announced. */
private fun requestNotificationPermissionIfNeeded(context: Context, launch: (String) -> Unit) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val granted = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS,
    ) == PackageManager.PERMISSION_GRANTED
    if (!granted) launch(Manifest.permission.POST_NOTIFICATIONS)
}

/** "Last checked: <local medium date, short time>"; localised by the platform, never a raw epoch. */
private fun formatCheckedAt(context: Context, atMs: Long): String =
    DateUtils.formatDateTime(
        context,
        atMs,
        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH,
    )
