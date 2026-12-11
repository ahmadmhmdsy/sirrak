package app.sirrak

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.sirrak.backup.AndroidBackupService
import app.sirrak.backup.BackupFailure
import app.sirrak.backup.BackupFormat
import app.sirrak.backup.BackupInspection
import app.sirrak.backup.BackupManifest
import app.sirrak.core.design.SettingsDivider
import app.sirrak.core.design.SettingsNote
import app.sirrak.core.design.SettingsPageScaffold
import app.sirrak.core.design.SettingsRow
import app.sirrak.core.design.SettingsSection
import app.sirrak.core.runtime.AppNavigator
import app.sirrak.core.runtime.PageContribution
import app.sirrak.core.runtime.PageIds
import app.sirrak.core.runtime.Plugin
import app.sirrak.core.runtime.PluginScope
import app.sirrak.core.runtime.SettingsDoor
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 1.9 A-7: one Settings door for the whole local backup (docs/58 §17, docs/59 §5 A-7).
 *
 * The feature stays small on purpose: create writes one archive to a document the user picks with the
 * system picker; restore validates the file, shows what it holds, and only then writes. Neither action
 * touches the network. After a restore the app is closed so the next launch reads the restored stores:
 * they load in their constructors, so a restart is the honest way to make every screen agree.
 */
class BackupPlugin : Plugin {

    override val id: String = "backup"

    override val requires: List<Class<*>> = listOf(
        AndroidBackupService::class.java,
        AppNavigator::class.java,
    )

    override fun install(scope: PluginScope) {
        val backup = scope.service(AndroidBackupService::class.java)
        val navigator = scope.service(AppNavigator::class.java)

        scope.door(
            SettingsDoor(
                id = "backup",
                labelRes = R.string.backup_title,
                order = 47,
                summary = { stringResource(R.string.backup_summary) },
                onClick = { navigator.push(PageIds.SETTINGS_BACKUP) },
            ),
        )
        scope.page(
            PageContribution(PageIds.SETTINGS_BACKUP, labelRes = R.string.backup_title) {
                SettingsPageScaffold(
                    title = stringResource(R.string.backup_title),
                    onBack = { navigator.back() },
                ) {
                    BackupSection(backup = backup)
                }
            },
        )
    }
}

/** What the page says after an action; the strings carry the numbers, not the state machine. */
internal sealed interface BackupStatus {
    data object Working : BackupStatus

    data class Created(val files: Int, val bytes: Long) : BackupStatus

    data class Restored(val files: Int, val bytes: Long, val settingsApplied: Boolean) : BackupStatus

    data class Failed(val messageRes: Int) : BackupStatus
}

/** A validated archive awaiting the user's confirmation. */
internal data class PendingRestore(val uri: Uri, val manifest: BackupManifest)

@Composable
internal fun BackupSection(backup: AndroidBackupService) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<BackupStatus?>(null) }
    var pending by remember { mutableStateOf<PendingRestore?>(null) }

    fun create(uri: Uri) {
        busy = true
        status = BackupStatus.Working
        scope.launch {
            val outcome = withContext(Dispatchers.IO) { runCatching { backup.createBackup(uri) } }
            busy = false
            status = outcome.fold(
                onSuccess = { BackupStatus.Created(it.manifest.entries.size, it.manifest.totalBytes) },
                onFailure = { BackupStatus.Failed(failureMessage(it)) },
            )
        }
    }

    fun inspect(uri: Uri) {
        busy = true
        status = BackupStatus.Working
        scope.launch {
            val outcome = withContext(Dispatchers.IO) { runCatching { backup.inspectBackup(uri) } }
            busy = false
            outcome.fold(
                onSuccess = { inspection: BackupInspection ->
                    pending = PendingRestore(uri, inspection.manifest)
                },
                onFailure = { status = BackupStatus.Failed(failureMessage(it)) },
            )
        }
    }

    fun restore(uri: Uri) {
        pending = null
        busy = true
        status = BackupStatus.Working
        scope.launch {
            val outcome = withContext(Dispatchers.IO) { runCatching { backup.restoreBackup(uri) } }
            busy = false
            status = outcome.fold(
                onSuccess = {
                    BackupStatus.Restored(
                        files = it.result.writtenFiles,
                        bytes = it.result.writtenBytes,
                        settingsApplied = it.settingsApplied,
                    )
                },
                onFailure = { BackupStatus.Failed(failureMessage(it)) },
            )
        }
    }

    val createLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri -> uri?.let(::create) }
    val openLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri -> uri?.let(::inspect) }

    Column(Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
        SettingsSection(title = stringResource(R.string.backup_title)) {
            SettingsRow(
                label = stringResource(R.string.backup_create_action),
                onClick = if (busy) {
                    null
                } else {
                    {
                        createLauncher.launch(
                            "sirrak-backup-" + LocalDate.now().toString() + "." + BACKUP_EXTENSION,
                        )
                    }
                },
            )
            SettingsDivider()
            SettingsRow(
                label = stringResource(R.string.backup_restore_action),
                onClick = if (busy) null else { { openLauncher.launch(arrayOf("*/*")) } },
            )
            when (val current = status) {
                is BackupStatus.Working -> SettingsNote(stringResource(R.string.backup_busy))
                is BackupStatus.Created -> {
                    SettingsDivider()
                    SettingsNote(stringResource(R.string.backup_created))
                    SettingsNote(
                        stringResource(
                            R.string.backup_created_detail,
                            current.files,
                            BackupFormat.formatBytes(current.bytes),
                        ),
                    )
                }
                is BackupStatus.Restored -> {
                    SettingsDivider()
                    SettingsNote(
                        stringResource(
                            R.string.backup_restored,
                            current.files,
                            BackupFormat.formatBytes(current.bytes),
                        ),
                    )
                    if (current.settingsApplied) {
                        SettingsNote(stringResource(R.string.backup_settings_restored))
                    }
                    SettingsNote(stringResource(R.string.backup_restart_note))
                    SettingsRow(
                        label = stringResource(R.string.backup_restart_action),
                        onClick = { closeForRestore(context) },
                    )
                }
                is BackupStatus.Failed -> {
                    SettingsDivider()
                    SettingsNote(stringResource(current.messageRes))
                }
                null -> Unit
            }
        }
        SettingsNote(stringResource(R.string.backup_note))
    }

    val plan = pending
    if (plan != null) {
        AlertDialog(
            onDismissRequest = { if (!busy) pending = null },
            title = { Text(stringResource(R.string.backup_preview_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.backup_preview_body,
                        plan.manifest.appVersionName,
                        plan.manifest.createdAt.take(10),
                        plan.manifest.entries.size,
                        BackupFormat.formatBytes(plan.manifest.totalBytes),
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = { restore(plan.uri) }) {
                    Text(stringResource(R.string.backup_confirm_restore))
                }
            },
            dismissButton = {
                TextButton(onClick = { pending = null }) {
                    Text(stringResource(R.string.backup_cancel))
                }
            },
        )
    }
}

/** The extension is our own so a user can tell a Sirrak backup from any other ZIP. */
private const val BACKUP_EXTENSION = "sirrakbak"

/**
 * Maps a typed archive failure to the sentence the page shows. 2.2.4 (SI-P1-4): a restore write
 * failure either replayed its journal (previous data is back) or could not; those are different
 * sentences, and only the second asks the reader to check space before retrying.
 */
internal fun failureMessage(error: Throwable): Int {
    val reason = (error as? app.sirrak.backup.BackupException)?.reason
    return when (reason) {
        BackupFailure.NOT_A_BACKUP -> R.string.backup_invalid
        BackupFailure.NEWER_APP -> R.string.backup_newer
        BackupFailure.UNSAFE_ENTRY -> R.string.backup_unsafe
        BackupFailure.TOO_LARGE -> R.string.backup_too_large
        BackupFailure.HASH_MISMATCH -> R.string.backup_hash_mismatch
        BackupFailure.WRITE_FAILED -> R.string.backup_write_failed
        BackupFailure.STORAGE_LOW -> R.string.backup_storage_low
        BackupFailure.RESTORE_WRITE_FAILED -> R.string.backup_restore_write_failed
        BackupFailure.RESTORE_ROLLBACK_FAILED -> R.string.backup_restore_rollback_failed
        null -> R.string.backup_failed
    }
}

/**
 * Closes the app so the next launch constructs the stores again from the restored files. The short
 * delay gives the setting writes queued with SharedPreferences.apply() their close callback before the
 * process is killed; without it a restored theme could be lost in the same second.
 */
internal fun closeForRestore(context: Context) {
    (context as? Activity)?.finishAffinity()
    Handler(Looper.getMainLooper()).postDelayed(
        {
            android.os.Process.killProcess(android.os.Process.myPid())
        },
        800L,
    )
}
