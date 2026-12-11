package app.sirrak.backup

import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * 1.9 A-7: one user-controlled backup file.
 *
 * The format is deliberately boring: a ZIP with [BackupFormat.MANIFEST_ENTRY] first and the app's own
 * private data under [BackupFormat.DATA_PREFIX]. The manifest lists every entry with its exact size
 * and SHA-256, so restore can prove the file was not truncated or edited before it writes anything.
 * Only whitelisted app-private areas are ever archived ([BackupFormat.ALLOWED_ROOTS]); model weights,
 * voice packs, diagnostics and caches are not user history and are never included.
 *
 * Everything here is Android-free so the round-trip, the refusal cases and the traversal guard run as
 * plain JVM tests. The Android layer only supplies real files and applies the restored settings.
 */
object BackupFormat {
    /** Bumped only when an older app could misread a newer file. */
    const val SCHEMA_VERSION = 1

    const val MANIFEST_ENTRY = "manifest.json"
    const val DATA_PREFIX = "data/"

    /** Bounds that keep a hostile or accidental file from exhausting storage or memory. */
    const val MAX_ENTRIES = 20_000
    const val MAX_TOTAL_BYTES = 512L * 1024L * 1024L
    const val MAX_ENTRY_BYTES = 256L * 1024L * 1024L
    const val MAX_PATH_CHARS = 512

    /**
     * The only app-private areas a backup may carry. They are exactly what the user created: chats and
     * their attachments, the media shelf, and the document index built from those files.
     */
    val ALLOWED_ROOTS = listOf("conversations/", "attachments/", "media/", "rag/")

    /** A generation-defaults file that is user settings, not a model artifact. */
    const val MODEL_SETTINGS_FILE = "model_settings.json"

    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    /**
     * True only for a relative path this format may carry. Rejects absolute paths, backslashes, empty
     * or dot segments and every root outside [ALLOWED_ROOTS]; this is the single place the whitelist
     * lives, used by both writer and reader.
     */
    fun isAllowedPath(relative: String): Boolean {
        if (relative.isBlank() || relative.length > MAX_PATH_CHARS) return false
        if (relative.startsWith("/") || relative.contains('\\') || relative.contains('\u0000')) return false
        val parts = relative.split('/')
        if (parts.any { it.isEmpty() || it == "." || it == ".." }) return false
        if (relative == MODEL_SETTINGS_FILE) return true
        return ALLOWED_ROOTS.any { relative.startsWith(it) }
    }

    /** Human-readable size for the page; one decimal, megabytes above 1 MB otherwise kilobytes. */
    fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return bytes.toString() + " B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(java.util.Locale.US, "%.0f", kb) + " KB"
        return String.format(java.util.Locale.US, "%.1f", kb / 1024.0) + " MB"
    }
}

@Serializable
data class BackupEntry(
    val path: String,
    val sizeBytes: Long,
    val sha256: String,
)

/**
 * The curated settings a backup carries. Every field is optional: a malformed or absent value is
 * skipped during restore, so one bad key cannot make the whole file useless.
 */
@Serializable
data class BackupSettings(
    val themeMode: String? = null,
    val themePackId: String? = null,
    val fontScaleId: String? = null,
    val language: String? = null,
    val systemPrompt: String? = null,
    val modelAdvanced: Boolean? = null,
    val responseLanguage: String? = null,
    val offlineOnly: Boolean? = null,
)

@Serializable
data class BackupManifest(
    val schemaVersion: Int = BackupFormat.SCHEMA_VERSION,
    val createdAt: String,
    val appVersionName: String,
    val appVersionCode: Int,
    val packageName: String,
    val settings: BackupSettings? = null,
    val entries: List<BackupEntry> = emptyList(),
) {
    val totalBytes: Long get() = entries.sumOf { it.sizeBytes }
}

/** One file on disk that the backup should carry, addressed by its path under the app files root. */
class BackupSource(
    val relativePath: String,
    val file: File,
) {
    init {
        require(BackupFormat.isAllowedPath(relativePath)) {
            "backup source is outside the allowed roots: " + relativePath
        }
    }
}

/** Why a backup cannot be created or restored; the page maps this to localised copy. */
enum class BackupFailure {
    /** The chosen file is not a readable ZIP. */
    NOT_A_BACKUP,

    /** The file was written by a newer app; an old app must not guess at its layout. */
    NEWER_APP,

    /** The manifest names a path outside the whitelist or a malformed field. */
    UNSAFE_ENTRY,

    /** The data exceeds the documented per-file or total limits. */
    TOO_LARGE,

    /** A file's bytes do not match the size/hash recorded in the manifest. */
    HASH_MISMATCH,

    /** The destination could not be written. */
    WRITE_FAILED,

    /** 2.2.4 (SI-P1-4): the free space cannot hold the verified restore plus its journal. */
    STORAGE_LOW,

    /** A restore write failed after the move began; every journaled original is back in place. */
    RESTORE_WRITE_FAILED,

    /** A restore write failed and the journal could not be replayed; the data may be partial. */
    RESTORE_ROLLBACK_FAILED,
}

/** A typed backup failure with a stable [reason]; the message is for logs, not the reader. */
class BackupException(
    val reason: BackupFailure,
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

/** What a restore would do, shown to the user before anything is written. */
data class BackupInspection(
    val manifest: BackupManifest,
)

/** Result of a completed restore: every entry was verified and moved into place. */
data class BackupRestoreResult(
    val manifest: BackupManifest,
    val writtenFiles: Int,
    val writtenBytes: Long,
)

/**
 * Builds and reads the archive. The writer hashes every source before it writes the manifest, then
 * streams the same bytes once; the reader extracts to a staging directory, re-hashes every entry and
 * only then moves files into the app's files root, so a failed restore leaves no partial history.
 */
object BackupArchive {

    private const val COPY_BUFFER = 64 * 1024

    /**
     * 2.2.4 (SI-P1-4): spare space a restore leaves untouched. The staged files are renamed into the
     * files root, so the archive itself is the only new copy on disk; the margin absorbs a partially
     * written temp file and the stores' own atomic writes right after the restart.
     */
    internal const val MIN_FREE_BYTES = 32L * 1024L * 1024L

    /** True when [availableBytes] can hold a [neededBytes] restore plus [MIN_FREE_BYTES]. */
    internal fun hasRoomFor(availableBytes: Long, neededBytes: Long): Boolean =
        neededBytes <= 0L || (availableBytes > 0L && availableBytes >= neededBytes + MIN_FREE_BYTES)

    fun create(
        output: File,
        sources: List<BackupSource>,
        settings: BackupSettings?,
        createdAt: String,
        appVersionName: String,
        appVersionCode: Int,
        packageName: String,
    ): BackupManifest {
        val entries = ArrayList<BackupEntry>(sources.size)
        val seen = HashSet<String>()
        var total = 0L
        sources.forEach { source ->
            val relative = source.relativePath
            if (!BackupFormat.isAllowedPath(relative) || !seen.add(relative)) {
                throw BackupException(BackupFailure.UNSAFE_ENTRY, "duplicate or disallowed path: " + relative)
            }
            val size = source.file.length()
            if (size <= 0L || size > BackupFormat.MAX_ENTRY_BYTES) {
                throw BackupException(BackupFailure.TOO_LARGE, "entry out of bounds: " + relative)
            }
            total += size
            if (total > BackupFormat.MAX_TOTAL_BYTES || entries.size >= BackupFormat.MAX_ENTRIES) {
                throw BackupException(BackupFailure.TOO_LARGE, "backup exceeds the documented limits")
            }
            entries += BackupEntry(relative, size, sha256Of(source.file))
        }
        val manifest = BackupManifest(
            createdAt = createdAt,
            appVersionName = appVersionName,
            appVersionCode = appVersionCode,
            packageName = packageName,
            settings = settings,
            entries = entries,
        )
        runCatching {
            writeArchive(output, manifest, sources)
        }.onFailure { error ->
            output.delete()
            if (error is BackupException) throw error
            throw BackupException(BackupFailure.WRITE_FAILED, "could not write the archive", error)
        }
        return manifest
    }

    fun inspect(file: File, expectedPackage: String): BackupInspection {
        readManifest(file, expectedPackage).let { return BackupInspection(it) }
    }

    /**
     * Restores [file] into [targetRoot]. Each entry is extracted under [stagingDir] while streaming,
     * its exact size and hash are verified against the manifest, and only a fully verified archive is
     * moved into the destination. [expectedPackage] and the app-version check refuse a file written by
     * a different app or a newer release.
     */
    fun restore(
        file: File,
        expectedPackage: String,
        currentAppVersionCode: Int,
        targetRoot: File,
        stagingDir: File,
        rollbackDir: File,
    ): BackupRestoreResult {
        val manifest = readManifest(file, expectedPackage)
        if (manifest.appVersionCode > currentAppVersionCode) {
            throw BackupException(
                BackupFailure.NEWER_APP,
                "backup was written by app version code " + manifest.appVersionCode,
            )
        }
        if (manifest.entries.isEmpty()) {
            return BackupRestoreResult(manifest, 0, 0L)
        }
        // 2.2.4: preflight the one number the user can act on before a single byte is extracted.
        val spaceDir = if (targetRoot.isDirectory) targetRoot else targetRoot.parentFile ?: targetRoot
        val usable = spaceDir.usableSpace
        if (usable > 0L && !hasRoomFor(usable, manifest.totalBytes)) {
            throw BackupException(
                BackupFailure.STORAGE_LOW,
                "the restore needs " + manifest.totalBytes + " B plus " + MIN_FREE_BYTES + " B free",
            )
        }
        stagingDir.deleteRecursively()
        if (!stagingDir.mkdirs()) {
            throw BackupException(BackupFailure.WRITE_FAILED, "could not create the restore staging directory")
        }
        try {
            extractVerified(file, manifest, stagingDir)
            return moveIntoPlace(manifest, stagingDir, targetRoot, rollbackDir)
        } finally {
            stagingDir.deleteRecursively()
        }
    }

    private fun writeArchive(output: File, manifest: BackupManifest, sources: List<BackupSource>) {
        output.parentFile?.mkdirs()
        ZipOutputStream(output.outputStream().buffered()).use { zip ->
            zip.putNextEntry(ZipEntry(BackupFormat.MANIFEST_ENTRY))
            zip.write(BackupFormat.json.encodeToString(manifest).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            sources.forEach { source ->
                zip.putNextEntry(ZipEntry(BackupFormat.DATA_PREFIX + source.relativePath))
                source.file.inputStream().buffered().use { input -> input.copyTo(zip, COPY_BUFFER) }
                zip.closeEntry()
            }
        }
    }

    private fun readManifest(file: File, expectedPackage: String): BackupManifest {
        if (!file.isFile || file.length() <= 0L) {
            throw BackupException(BackupFailure.NOT_A_BACKUP, "the backup file is missing or empty")
        }
        val manifest = try {
            ZipFile(file).use { zip ->
                val entry = zip.getEntry(BackupFormat.MANIFEST_ENTRY)
                    ?: throw BackupException(BackupFailure.NOT_A_BACKUP, "manifest.json is missing")
                val text = zip.getInputStream(entry).use { it.readBytes().toString(Charsets.UTF_8) }
                if (text.length > 1_000_000) {
                    throw BackupException(BackupFailure.UNSAFE_ENTRY, "manifest is too large")
                }
                BackupFormat.json.decodeFromString<BackupManifest>(text)
            }
        } catch (error: BackupException) {
            throw error
        } catch (error: Throwable) {
            throw BackupException(BackupFailure.NOT_A_BACKUP, "the file is not a Sirrak backup", error)
        }
        if (manifest.schemaVersion != BackupFormat.SCHEMA_VERSION) {
            throw BackupException(
                BackupFailure.NOT_A_BACKUP,
                "unsupported backup schema " + manifest.schemaVersion,
            )
        }
        if (manifest.packageName != expectedPackage) {
            throw BackupException(BackupFailure.NOT_A_BACKUP, "the backup belongs to another app")
        }
        if (manifest.entries.size > BackupFormat.MAX_ENTRIES) {
            throw BackupException(BackupFailure.TOO_LARGE, "too many entries")
        }
        var total = 0L
        val seen = HashSet<String>()
        manifest.entries.forEach { entry ->
            if (!BackupFormat.isAllowedPath(entry.path) || !seen.add(entry.path)) {
                throw BackupException(BackupFailure.UNSAFE_ENTRY, "disallowed path: " + entry.path)
            }
            if (entry.sizeBytes <= 0L || entry.sizeBytes > BackupFormat.MAX_ENTRY_BYTES) {
                throw BackupException(BackupFailure.UNSAFE_ENTRY, "entry size out of bounds: " + entry.path)
            }
            total += entry.sizeBytes
            if (total > BackupFormat.MAX_TOTAL_BYTES) {
                throw BackupException(BackupFailure.TOO_LARGE, "backup exceeds the documented limits")
            }
            if (entry.sha256.length != 64 || entry.sha256.any { it !in "0123456789abcdefABCDEF" }) {
                throw BackupException(BackupFailure.UNSAFE_ENTRY, "malformed hash for " + entry.path)
            }
        }
        return manifest
    }

    private fun extractVerified(file: File, manifest: BackupManifest, stagingDir: File) {
        val expected = manifest.entries.associateBy { it.path }
        val digest = MessageDigest.getInstance("SHA-256")
        ZipFile(file).use { zip ->
            expected.values.forEach { entry ->
                val zipEntry = zip.getEntry(BackupFormat.DATA_PREFIX + entry.path)
                    ?: throw BackupException(BackupFailure.HASH_MISMATCH, "missing entry: " + entry.path)
                if (zipEntry.size >= 0L && zipEntry.size != entry.sizeBytes) {
                    throw BackupException(BackupFailure.HASH_MISMATCH, "size mismatch: " + entry.path)
                }
                val target = stagingFile(stagingDir, entry.path)
                target.parentFile?.mkdirs()
                var copied = 0L
                digest.reset()
                zip.getInputStream(zipEntry).use { input ->
                    target.outputStream().buffered().use { output ->
                        val buffer = ByteArray(COPY_BUFFER)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            copied += read
                            if (copied > entry.sizeBytes) {
                                throw BackupException(BackupFailure.HASH_MISMATCH, "oversized entry: " + entry.path)
                            }
                            digest.update(buffer, 0, read)
                            output.write(buffer, 0, read)
                        }
                    }
                }
                if (copied != entry.sizeBytes) {
                    throw BackupException(BackupFailure.HASH_MISMATCH, "truncated entry: " + entry.path)
                }
                if (!hex(digest.digest()).equals(entry.sha256, ignoreCase = true)) {
                    throw BackupException(BackupFailure.HASH_MISMATCH, "hash mismatch: " + entry.path)
                }
            }
        }
    }

    /**
     * Moves the verified staging files into [targetRoot]. 2.2.4 (SI-P1-4): the move is journaled.
     * Every existing target is renamed into [rollbackDir] before its replacement is renamed in, so a
     * failure at any later entry replays the journal and the page can honestly say the previous data
     * is back. A target that is not a regular file is refused before it is touched.
     */
    private fun moveIntoPlace(
        manifest: BackupManifest,
        stagingDir: File,
        targetRoot: File,
        rollbackDir: File,
    ): BackupRestoreResult {
        val root = runCatching { targetRoot.canonicalFile }.getOrElse {
            throw BackupException(BackupFailure.WRITE_FAILED, "the data directory is not accessible", it)
        }
        if (!root.isDirectory && !root.mkdirs()) {
            throw BackupException(BackupFailure.WRITE_FAILED, "the data directory is not writable")
        }
        val journal = ArrayList<Pair<File, File?>>(manifest.entries.size)
        var written = 0
        var bytes = 0L
        try {
            manifest.entries.forEach { entry ->
                val source = stagingFile(stagingDir, entry.path)
                val target = File(root, entry.path).canonicalFile
                if (!target.startsWith(root) || !BackupFormat.isAllowedPath(entry.path)) {
                    throw BackupException(BackupFailure.UNSAFE_ENTRY, "entry escapes the data directory: " + entry.path)
                }
                target.parentFile?.mkdirs()
                val original = if (target.exists()) {
                    if (!target.isFile) {
                        throw BackupException(
                            BackupFailure.RESTORE_WRITE_FAILED,
                            "target is not a regular file: " + entry.path,
                        )
                    }
                    val saved = stagingFile(rollbackDir, entry.path)
                    saved.parentFile?.mkdirs()
                    if (!moveFile(target, saved)) {
                        throw BackupException(
                            BackupFailure.RESTORE_WRITE_FAILED,
                            "could not preserve the current file: " + entry.path,
                        )
                    }
                    saved
                } else {
                    null
                }
                journal += target to original
                if (!moveFile(source, target)) {
                    throw BackupException(
                        BackupFailure.RESTORE_WRITE_FAILED,
                        "could not restore " + entry.path,
                    )
                }
                written += 1
                bytes += entry.sizeBytes
            }
        } catch (error: Throwable) {
            val rolledBack = rollback(journal)
            val reason = when {
                error is BackupException && error.reason == BackupFailure.UNSAFE_ENTRY ->
                    BackupFailure.UNSAFE_ENTRY
                rolledBack -> BackupFailure.RESTORE_WRITE_FAILED
                else -> BackupFailure.RESTORE_ROLLBACK_FAILED
            }
            throw BackupException(
                reason,
                "the restore did not complete: " + (error.message ?: error.javaClass.simpleName),
                error,
            )
        }
        return BackupRestoreResult(manifest, written, bytes)
    }

    /**
     * Renames [source] onto [target]. Same-volume renames are atomic and need no extra space, which is
     * why a restore does not duplicate the archive. A cross-volume move copies to a temp file first and
     * renames that, so a half-written target is never visible. Returns false instead of throwing; the
     * caller turns it into the typed refusal.
     */
    private fun moveFile(source: File, target: File): Boolean {
        target.parentFile?.mkdirs()
        if (source.renameTo(target)) return true
        val temp = File(target.parentFile, target.name + ".sirrak-move")
        return try {
            source.inputStream().use { input ->
                temp.outputStream().use { output -> input.copyTo(output, COPY_BUFFER) }
            }
            val moved = temp.renameTo(target)
            if (moved) source.delete()
            moved
        } catch (error: Throwable) {
            false
        } finally {
            temp.delete()
        }
    }

    /** Replays the move journal backwards; true only when every touched target is back as it was. */
    private fun rollback(journal: List<Pair<File, File?>>): Boolean {
        var complete = true
        journal.asReversed().forEach { (target, original) ->
            runCatching {
                if (target.exists() && !target.delete()) throw java.io.IOException("could not remove " + target.name)
                if (original != null) {
                    target.parentFile?.mkdirs()
                    if (!moveFile(original, target)) throw java.io.IOException("could not put back " + target.name)
                }
            }.onFailure { complete = false }
        }
        return complete
    }

    private fun stagingFile(stagingDir: File, relative: String): File =
        relative.split('/').fold(stagingDir) { parent, part -> File(parent, part) }

    private fun sha256Of(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(COPY_BUFFER)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return hex(digest.digest())
    }

    private fun hex(bytes: ByteArray): String {
        val out = StringBuilder(bytes.size * 2)
        bytes.forEach { byte ->
            val value = byte.toInt() and 0xff
            out.append(HEX[value ushr 4]).append(HEX[value and 0x0f])
        }
        return out.toString()
    }

    private val HEX = "0123456789abcdef".toCharArray()
}
