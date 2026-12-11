package app.sirrak.backup

import android.content.Context
import android.net.Uri
import app.sirrak.core.privacy.OfflineModeStore
import app.sirrak.core.runtime.AppLanguage
import app.sirrak.core.runtime.ResponseLanguage
import app.sirrak.core.runtime.SettingsService
import app.sirrak.core.runtime.ThemeMode
import java.io.File
import java.time.Instant
import java.util.UUID

/** A backup that was fully written to the user's chosen document. */
data class BackupCreated(val manifest: BackupManifest)

/** A restore that finished writing files and applying settings. */
data class BackupRestored(
    val result: BackupRestoreResult,
    val settingsApplied: Boolean,
)

/**
 * 1.9 A-7: the Android half of backup/restore. It owns three things the pure format cannot: which
 * real directories are user history, how a SAF document is read and written, and which settings are
 * curated into the file.
 *
 * The directories are exactly [BackupFormat.ALLOWED_ROOTS]; model weights, voice packs, diagnostics
 * and caches are never walked, so they cannot leak into a backup by accident. Restore is two-phase:
 * [BackupArchive.restore] verifies every byte in a staging directory before moving anything into the
 * app's files root, and settings are applied only after the files succeeded.
 */
class AndroidBackupService(
    private val context: Context,
    private val filesDir: File,
    private val settings: SettingsService,
    private val offlineMode: OfflineModeStore,
    private val appVersionName: String,
    private val appVersionCode: Int,
    private val now: () -> Instant = Instant::now,
) {

    /** Writes one archive to the document the user created; the document is the only output. */
    fun createBackup(target: Uri): BackupCreated {
        val archive = File(context.cacheDir, "sirrak-backup-" + UUID.randomUUID() + ".zip")
        try {
            val manifest = BackupArchive.create(
                output = archive,
                sources = gatherSources(),
                settings = snapshotSettings(),
                createdAt = now().toString(),
                appVersionName = appVersionName,
                appVersionCode = appVersionCode,
                packageName = context.packageName,
            )
            val output = context.contentResolver.openOutputStream(target)
                ?: throw BackupException(BackupFailure.WRITE_FAILED, "the chosen document is not writable")
            output.use { sink -> archive.inputStream().use { it.copyTo(sink) } }
            return BackupCreated(manifest)
        } finally {
            archive.delete()
        }
    }

    /** Validates a chosen document without writing anything, so the page can show what it holds. */
    fun inspectBackup(source: Uri): BackupInspection {
        val archive = copyToCache(source)
        try {
            return BackupArchive.inspect(archive, context.packageName)
        } finally {
            archive.delete()
        }
    }

    /** Restores a chosen document and applies the curated settings after the files are in place. */
    fun restoreBackup(source: Uri): BackupRestored {
        val archive = copyToCache(source)
        val staging = File(context.cacheDir, "sirrak-restore-" + UUID.randomUUID())
        // 2.2.4 (SI-P1-4): the journaled move keeps the previous files here until the whole restore
        // succeeded, so a failed write can put them back instead of claiming nothing changed.
        val rollback = File(context.cacheDir, "sirrak-rollback-" + UUID.randomUUID())
        try {
            val result = BackupArchive.restore(
                file = archive,
                expectedPackage = context.packageName,
                currentAppVersionCode = appVersionCode,
                targetRoot = filesDir,
                stagingDir = staging,
                rollbackDir = rollback,
            )
            val applied = applySettings(result.manifest.settings)
            return BackupRestored(result, applied)
        } finally {
            archive.delete()
            staging.deleteRecursively()
            rollback.deleteRecursively()
        }
    }

    /**
     * What counts as user history: the four app-private areas, walked in a stable order. Hidden and
     * in-flight temp files are skipped; a store's atomically-written temp file is not user data.
     */
    internal fun gatherSources(): List<BackupSource> {
        val sources = ArrayList<BackupSource>()
        val root = runCatching { filesDir.canonicalFile }.getOrElse { filesDir }
        BackupFormat.ALLOWED_ROOTS.map { it.removeSuffix("/") }.forEach { area ->
            val dir = File(root, area)
            if (!dir.isDirectory) return@forEach
            dir.walkTopDown().filter { it.isFile }.sortedBy { it.path }.forEach { file ->
                if (file.name.startsWith(".") || file.name.endsWith(".tmp")) return@forEach
                val relative = file.relativeTo(root).invariantSeparatorsPath
                if (!BackupFormat.isAllowedPath(relative)) return@forEach
                sources += BackupSource(relative, file)
            }
        }
        val modelSettings = File(root, BackupFormat.MODEL_SETTINGS_FILE)
        if (modelSettings.isFile && modelSettings.length() > 0L) {
            sources += BackupSource(BackupFormat.MODEL_SETTINGS_FILE, modelSettings)
        }
        return sources
    }

    /** The curated settings, read from the same services the Settings page writes through. */
    internal fun snapshotSettings(): BackupSettings = BackupSettings(
        themeMode = settings.themeMode.value.name.lowercase(),
        themePackId = settings.themePackId.value,
        fontScaleId = settings.fontScaleId.value,
        language = settings.language.value.tag,
        systemPrompt = settings.systemPrompt.value,
        modelAdvanced = settings.modelAdvanced.value,
        responseLanguage = settings.responseLanguage.value.id,
        offlineOnly = offlineMode.isOfflineOnly(),
    )

    /**
     * Applies only keys the backup carries. A removed theme pack or an unknown language id resolves
     * through the same setters the Settings page uses, so a restored file cannot leave the app in a
     * state its own UI could not produce.
     */
    internal fun applySettings(snapshot: BackupSettings?): Boolean {
        if (snapshot == null) return false
        var applied = false
        snapshot.themeMode?.let { raw ->
            ThemeMode.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }?.let {
                settings.setThemeMode(it)
                applied = true
            }
        }
        snapshot.themePackId?.takeIf { it.isNotBlank() }?.let {
            settings.setThemePack(it)
            applied = true
        }
        snapshot.fontScaleId?.takeIf { it.isNotBlank() }?.let {
            settings.setFontScale(it)
            applied = true
        }
        snapshot.language?.takeIf { it.isNotBlank() }?.let {
            settings.setLanguage(AppLanguage.fromTag(it))
            applied = true
        }
        if (snapshot.systemPrompt != null) {
            settings.setSystemPrompt(snapshot.systemPrompt)
            applied = true
        }
        snapshot.modelAdvanced?.let {
            settings.setModelAdvanced(it)
            applied = true
        }
        snapshot.responseLanguage?.takeIf { it.isNotBlank() }?.let {
            settings.setResponseLanguage(ResponseLanguage.fromId(it))
            applied = true
        }
        snapshot.offlineOnly?.let {
            offlineMode.setOfflineOnly(it)
            applied = true
        }
        return applied
    }

    /**
     * Copies the chosen document into the private cache first: the archive format needs random access
     * for hashes and entry sizes, and a SAF stream is neither seekable nor reusable.
     */
    private fun copyToCache(source: Uri): File {
        val cache = File(context.cacheDir, "sirrak-picked-" + UUID.randomUUID() + ".zip")
        try {
            val input = context.contentResolver.openInputStream(source)
                ?: throw BackupException(BackupFailure.NOT_A_BACKUP, "the chosen document is not readable")
            input.use { stream ->
                cache.outputStream().buffered().use { sink ->
                    var total = 0L
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = stream.read(buffer)
                        if (read < 0) break
                        total += read
                        // The archive itself may compress, so the on-disk file is bounded by the same
                        // documented total; anything larger is not a backup this app wrote.
                        if (total > BackupFormat.MAX_TOTAL_BYTES) {
                            throw BackupException(BackupFailure.TOO_LARGE, "chosen file is too large")
                        }
                        sink.write(buffer, 0, read)
                    }
                }
            }
            return cache
        } catch (error: BackupException) {
            cache.delete()
            throw error
        } catch (error: Throwable) {
            cache.delete()
            throw BackupException(BackupFailure.NOT_A_BACKUP, "could not read the chosen document", error)
        }
    }
}
