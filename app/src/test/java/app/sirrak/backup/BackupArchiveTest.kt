package app.sirrak.backup

import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/**
 * 1.9 A-7: the pure-file half of backup/restore. These tests use real files and the real ZIP reader,
 * so a format change cannot pass by only satisfying an in-memory fake. Device behaviour (SAF pickers,
 * settings application, the restart) is verified separately on the emulator (docs/60).
 */
class BackupArchiveTest {

    private lateinit var root: File

    @Before
    fun setUp() {
        root = Files.createTempDirectory("sirrak-backup-test").toFile()
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    @Test
    fun roundTripCoversEveryAllowedArea() {
        val sources = listOf(
            source("conversations/index.json", "{\"active\":\"c-a\"}"),
            source("conversations/c-a.json", "{\"id\":\"c-a\",\"title\":\"سؤال عن بوليصة\"}"),
            source("attachments/c-a/a1.pdf", "PDF-BYTES"),
            source("media/index.json", "{\"records\":[]}"),
            source("media/files/m1.png", "PNG-BYTES"),
            source("rag/documents/d1/meta.json", "{\"id\":\"d1\"}"),
            source("model_settings.json", "{\"temperature\":0.7}"),
        )
        val archive = File(root, "backup.zip")
        val manifest = BackupArchive.create(
            output = archive,
            sources = sources,
            settings = BackupSettings(
                themeMode = "dark",
                language = "ar",
                systemPrompt = "كن موجزًا",
                offlineOnly = true,
            ),
            createdAt = "2026-12-07T20:00:00Z",
            appVersionName = "1.9.0",
            appVersionCode = 26,
            packageName = PACKAGE,
        )

        assertEquals(BackupFormat.SCHEMA_VERSION, manifest.schemaVersion)
        assertEquals(sources.size, manifest.entries.size)
        assertEquals(sources.sumOf { it.length() }, manifest.entries.sumOf { it.sizeBytes })
        assertTrue(manifest.entries.all { it.sha256.length == 64 })

        val inspection = BackupArchive.inspect(archive, PACKAGE)
        assertEquals("2026-12-07T20:00:00Z", inspection.manifest.createdAt)
        assertEquals("dark", inspection.manifest.settings?.themeMode)
        assertEquals("كن موجزًا", inspection.manifest.settings?.systemPrompt)
        assertEquals(true, inspection.manifest.settings?.offlineOnly)

        val target = File(root, "restored")
        val result = BackupArchive.restore(
            file = archive,
            expectedPackage = PACKAGE,
            currentAppVersionCode = 26,
            targetRoot = target,
            stagingDir = File(root, "staging"),
            rollbackDir = File(root, "rollback"),
        )

        assertEquals(sources.size, result.writtenFiles)
        sources.forEach { source ->
            val restored = File(target, source.relativePath)
            assertTrue("missing " + source.relativePath, restored.isFile)
            assertEquals(source.file.readText(), restored.readText(Charsets.UTF_8))
        }
        assertFalse(File(root, "staging").exists())
    }

    @Test
    fun restoreRefusesANewerAppAndWritesNothing() {
        val archive = File(root, "newer.zip")
        BackupArchive.create(
            output = archive,
            sources = listOf(source("conversations/c-a.json", "{}")),
            settings = null,
            createdAt = "2026-12-07T20:00:00Z",
            appVersionName = "2.0.0",
            appVersionCode = 40,
            packageName = PACKAGE,
        )
        val target = File(root, "restored")
        try {
            BackupArchive.restore(archive, PACKAGE, 26, target, File(root, "staging"), File(root, "rollback"))
            fail("expected a newer-app refusal")
        } catch (error: BackupException) {
            assertEquals(BackupFailure.NEWER_APP, error.reason)
        }
        assertFalse(target.exists())
    }

    @Test
    fun restoreRefusesAForeignPackage() {
        val archive = File(root, "foreign.zip")
        BackupArchive.create(
            output = archive,
            sources = listOf(source("conversations/c-a.json", "{}")),
            settings = null,
            createdAt = "2026-12-07T20:00:00Z",
            appVersionName = "1.9.0",
            appVersionCode = 26,
            packageName = "com.example.other",
        )
        try {
            BackupArchive.inspect(archive, PACKAGE)
            fail("expected a foreign-package refusal")
        } catch (error: BackupException) {
            assertEquals(BackupFailure.NOT_A_BACKUP, error.reason)
        }
    }

    @Test
    fun createRefusesPathsOutsideTheWhitelist() {
        listOf(
            "models/qwen.gguf",
            "speech_models/whisper.bin",
            "diagnostics/events.log",
            "conversations/../escape.json",
            "conversations//double.json",
            "/absolute.json",
        ).forEach { path ->
            try {
                BackupSource(path, File(root, "x"))
                fail("accepted a disallowed path: " + path)
            } catch (expected: IllegalArgumentException) {
                // require() in BackupSource; the format owns the single whitelist.
            }
        }
        assertTrue(BackupFormat.isAllowedPath("conversations/c-a.json"))
        assertTrue(BackupFormat.isAllowedPath("attachments/c-a/a1.pdf"))
        assertTrue(BackupFormat.isAllowedPath("model_settings.json"))
        assertFalse(BackupFormat.isAllowedPath("conversations/../escape.json"))
        assertFalse(BackupFormat.isAllowedPath("models/qwen.gguf"))
    }

    @Test
    fun createRefusesAnOversizedSingleEntry() {
        val big = File(root, "ragged.bin")
        java.io.RandomAccessFile(big, "rw").use { it.setLength(BackupFormat.MAX_ENTRY_BYTES + 1L) }
        try {
            BackupArchive.create(
                output = File(root, "big.zip"),
                sources = listOf(BackupSource("media/files/big.bin", big)),
                settings = null,
                createdAt = "2026-12-07T20:00:00Z",
                appVersionName = "1.9.0",
                appVersionCode = 26,
                packageName = PACKAGE,
            )
            fail("an oversized entry must be refused")
        } catch (error: BackupException) {
            assertEquals(BackupFailure.TOO_LARGE, error.reason)
        }
    }

    @Test
    fun createRefusesADuplicatePath() {
        val one = sourceFile("one.json", "{}")
        try {
            BackupArchive.create(
                output = File(root, "dup.zip"),
                sources = listOf(
                    BackupSource("conversations/c-a.json", one),
                    BackupSource("conversations/c-a.json", one),
                ),
                settings = null,
                createdAt = "2026-12-07T20:00:00Z",
                appVersionName = "1.9.0",
                appVersionCode = 26,
                packageName = PACKAGE,
            )
            fail("a duplicate path must be refused")
        } catch (error: BackupException) {
            assertEquals(BackupFailure.UNSAFE_ENTRY, error.reason)
        }
    }

    @Test
    fun restoreRefusesTamperedBytesAndLeavesTheDestinationUntouched() {
        val archive = File(root, "tampered.zip")
        BackupArchive.create(
            output = archive,
            sources = listOf(source("conversations/c-a.json", "original transcript")),
            settings = null,
            createdAt = "2026-12-07T20:00:00Z",
            appVersionName = "1.9.0",
            appVersionCode = 26,
            packageName = PACKAGE,
        )
        rewriteDataEntry(archive, "conversations/c-a.json", "edited transcript")
        val target = File(root, "restored")
        try {
            BackupArchive.restore(archive, PACKAGE, 26, target, File(root, "staging"), File(root, "rollback"))
            fail("tampered bytes must be refused")
        } catch (error: BackupException) {
            assertEquals(BackupFailure.HASH_MISMATCH, error.reason)
        }
        assertFalse(File(target, "conversations/c-a.json").exists())
    }

    @Test
    fun restoreRefusesAManifestThatNamesATraversalPath() {
        val archive = File(root, "traversal.zip")
        val entries = buildJsonArray {
            add(buildJsonObject {
                put("path", "../escape.json")
                put("sizeBytes", 2)
                put("sha256", "00".repeat(32))
            })
        }
        val manifest = buildJsonObject {
            put("schemaVersion", BackupFormat.SCHEMA_VERSION)
            put("createdAt", "2026-12-07T20:00:00Z")
            put("appVersionName", "1.9.0")
            put("appVersionCode", 26)
            put("packageName", PACKAGE)
            put("entries", entries)
        }
        rawZip(
            archive,
            mapOf(
                BackupFormat.MANIFEST_ENTRY to BackupFormat.json.encodeToString(JsonObject.serializer(), manifest),
                BackupFormat.DATA_PREFIX + "x" to "{}",
            ),
        )
        try {
            BackupArchive.inspect(archive, PACKAGE)
            fail("a traversal path must be refused")
        } catch (error: BackupException) {
            assertEquals(BackupFailure.UNSAFE_ENTRY, error.reason)
        }
    }

    @Test
    fun inspectRefusesAFileThatIsNotAZip() {
        val notZip = File(root, "notes.txt")
        notZip.writeText("this is not a backup")
        try {
            BackupArchive.inspect(notZip, PACKAGE)
            fail("a non-zip file must be refused")
        } catch (error: BackupException) {
            assertEquals(BackupFailure.NOT_A_BACKUP, error.reason)
        }
    }

    @Test
    fun emptyHistoryStillProducesAValidRestorableBackup() {
        val archive = File(root, "empty.zip")
        val manifest = BackupArchive.create(
            output = archive,
            sources = emptyList(),
            settings = BackupSettings(language = "en"),
            createdAt = "2026-12-07T20:00:00Z",
            appVersionName = "1.9.0",
            appVersionCode = 26,
            packageName = PACKAGE,
        )
        assertTrue(manifest.entries.isEmpty())
        val result = BackupArchive.restore(archive, PACKAGE, 26, File(root, "restored"), File(root, "staging"), File(root, "rollback"))
        assertEquals(0, result.writtenFiles)
        assertNotNull(result.manifest.settings)
    }

    @Test
    fun formatBytesStaysHumanAndBounded() {
        assertEquals("512 B", BackupFormat.formatBytes(512))
        assertEquals("2 KB", BackupFormat.formatBytes(2 * 1024L))
        assertEquals("1.5 MB", BackupFormat.formatBytes((1.5 * 1024 * 1024).toLong()))
    }

    @Test
    fun restoreReplaysItsJournalWhenALaterFileCannotBeWritten() {
        // 2.2.4 (SI-P1-4): the old copy phase wrote file by file and could leave half a restore while
        // the page claimed nothing changed. The journal now puts every earlier original back.
        val archive = File(root, "rollback.zip")
        BackupArchive.create(
            output = archive,
            sources = listOf(
                source("conversations/a.json", "new-a"),
                source("conversations/z.json", "new-z"),
            ),
            settings = null,
            createdAt = "2026-12-07T20:00:00Z",
            appVersionName = "1.9.0",
            appVersionCode = 26,
            packageName = PACKAGE,
        )
        val target = File(root, "restored")
        val existing = File(target, "conversations/a.json")
        existing.parentFile?.mkdirs()
        existing.writeText("old-a")
        // A directory where the second entry must become a file: a real failure after the first
        // journaled move, so the rollback path is exercised with no mocking.
        assertTrue(File(target, "conversations/z.json").mkdirs())
        try {
            BackupArchive.restore(
                file = archive,
                expectedPackage = PACKAGE,
                currentAppVersionCode = 26,
                targetRoot = target,
                stagingDir = File(root, "staging"),
                rollbackDir = File(root, "rollback"),
            )
            fail("a blocked target must fail the restore")
        } catch (error: BackupException) {
            assertEquals(BackupFailure.RESTORE_WRITE_FAILED, error.reason)
        }
        assertEquals("old-a", existing.readText(Charsets.UTF_8))
        assertTrue(File(target, "conversations/z.json").isDirectory)
        assertFalse(File(target, "conversations/z.json.sirrak-move").exists())
    }

    @Test
    fun freeSpacePreflightKeepsAWorkingMargin() {
        val needed = 100L * 1024L * 1024L
        assertTrue(BackupArchive.hasRoomFor(needed + BackupArchive.MIN_FREE_BYTES, needed))
        assertFalse(BackupArchive.hasRoomFor(needed + BackupArchive.MIN_FREE_BYTES - 1L, needed))
        assertFalse(BackupArchive.hasRoomFor(0L, needed))
        assertTrue(BackupArchive.hasRoomFor(0L, 0L))
    }

    // ---- helpers -------------------------------------------------------------------------------

    private fun sourceFile(name: String, text: String): File {
        val file = File(root, name)
        file.parentFile?.mkdirs()
        file.writeText(text, Charsets.UTF_8)
        return file
    }

    private fun source(relative: String, text: String): BackupSource =
        BackupSource(relative, sourceFile("src-" + relative.replace('/', '_'), text))

    private fun rewriteDataEntry(archive: File, relative: String, text: String) {
        val entries = LinkedHashMap<String, ByteArray>()
        ZipFile(archive).use { zip ->
            zip.entries().asSequence().forEach { entry ->
                entries[entry.name] = zip.getInputStream(entry).use { it.readBytes() }
            }
        }
        entries[BackupFormat.DATA_PREFIX + relative] = text.toByteArray(Charsets.UTF_8)
        ZipOutputStream(archive.outputStream()).use { zip ->
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
    }

    private fun rawZip(archive: File, entries: Map<String, String>) {
        ZipOutputStream(archive.outputStream()).use { zip ->
            entries.forEach { (name, text) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
    }

    private fun BackupSource.length(): Long = file.length()

    private companion object {
        const val PACKAGE = "app.sirrak"
    }
}
