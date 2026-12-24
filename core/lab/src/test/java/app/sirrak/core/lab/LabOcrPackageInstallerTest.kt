package app.sirrak.core.lab

import app.sirrak.core.models.DownloadTransport
import app.sirrak.core.models.NetworkPolicy
import app.sirrak.core.models.StorageProbe
import app.sirrak.core.models.TransportResponse
import app.sirrak.core.models.TransportStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The OCR Nano installer is pure JVM: a fake transport serves bytes, a temp directory is the store,
 * and the test waits on the published state instead of sleeping on wall-clock guesses.
 */
class LabOcrPackageInstallerTest {

    private val root = File.createTempFile("ocr-package", "").let { file ->
        file.delete()
        file.mkdirs()
        file
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @After
    fun cleanUp() {
        scope.cancel()
        root.deleteRecursively()
    }

    @Test
    fun publishedPackageIsFetchedFromAPinnedCommit() {
        assertTrue(Regex("[0-9a-f]{40}").matches(ArabicOcrNanoPackage.REVISION))
        ArabicOcrNanoPackage.files.forEach { file ->
            assertTrue(file.url, file.url.contains("/resolve/" + ArabicOcrNanoPackage.REVISION + "/"))
        }
    }

    @Test
    fun installsVerifiedFilesAndReportsInstalled() {
        val payloads = mapOf(
            "https://example.test/det.bin" to "detector bytes".toByteArray(),
            "https://example.test/rec.bin" to "recogniser bytes".toByteArray(),
        )
        val installer = installer(manifest(payloads), ServingTransport(payloads))

        installer.install()

        val done = await(installer) { it is LabOcrPackageState.Installed }
        assertEquals(LabOcrPackageState.Installed, done)
        payloads.forEach { (url, bytes) ->
            val name = File(url).name
            val installed = File(root, "lab_ocr_nano/" + name)
            assertTrue("installed " + name, installed.isFile)
            assertEquals(bytes.size.toLong(), installed.length())
            assertTrue("content of " + name, installed.readBytes().contentEquals(bytes))
        }
        assertFalse("staging is cleaned up", File(root, "lab_ocr_nano_parts").exists())
    }

    @Test
    fun refusesAFileWhoseDigestDoesNotMatch() {
        val payloads = mapOf("https://example.test/det.bin" to "not the published bytes".toByteArray())
        val manifest = manifest(payloads).map { it.copy(sha256 = "00".repeat(32)) }
        val installer = installer(manifest, ServingTransport(payloads))

        installer.install()

        val failed = await(installer) { it is LabOcrPackageState.Failed }
        assertEquals(LabOcrPackageFailure.CHECKSUM, (failed as LabOcrPackageState.Failed).failure)
        assertFalse("nothing is installed", File(root, "lab_ocr_nano").exists())
    }

    @Test
    fun offlineOnlyBlocksEveryTransfer() {
        val payloads = mapOf("https://example.test/det.bin" to "bytes".toByteArray())
        val transport = ServingTransport(payloads)
        val installer = LabOcrPackageInstaller(
            rootDir = root,
            transport = transport,
            networkPolicy = object : NetworkPolicy {
                override fun isUnmetered() = true
                override fun blockedReason() = "offline_mode"
            },
            storage = object : StorageProbe {
                override fun freeBytes() = 1_000_000_000L
            },
            scope = scope,
            files = manifest(payloads),
        )

        installer.install()

        val failed = await(installer) { it is LabOcrPackageState.Failed }
        assertEquals(LabOcrPackageFailure.OFFLINE, (failed as LabOcrPackageState.Failed).failure)
        assertEquals(0, transport.opens)
    }

    @Test
    fun cancelKeepsTheReceivedBytesAndARetryResumesThem() {
        val payload = ByteArray(512 * 1024) { index -> (index % 251).toByte() }
        val payloads = mapOf("https://example.test/det.bin" to payload)
        val transport = ServingTransport(payloads, slowFirstOpen = true)
        val installer = installer(manifest(payloads), transport)

        installer.install()
        await(installer) { it is LabOcrPackageState.Downloading && it.bytesDownloaded > 0L }
        installer.cancel()
        assertEquals(LabOcrPackageState.Absent, installer.state.value)
        val part = File(root, "lab_ocr_nano_parts/det.bin.part")
        assertTrue("a cancelled transfer keeps its part", part.isFile && part.length() > 0L)
        // The cancelled coroutine closes its file asynchronously (install() joins it); let it settle
        // so the byte this test compares with is the byte the retry actually resumes from.
        Thread.sleep(200)
        val kept = part.length()

        installer.install()
        await(installer) { it is LabOcrPackageState.Installed }
        assertTrue("the retry fetched the rest, not the whole file", transport.offsets.any { it == kept })
        val installed = File(root, "lab_ocr_nano/det.bin")
        assertTrue("installed", installed.isFile)
        assertTrue("installed bytes match", installed.readBytes().contentEquals(payload))
    }

    @Test
    fun removeDeletesTheInstalledPackage() {
        val payloads = mapOf("https://example.test/det.bin" to "bytes".toByteArray())
        val installer = installer(manifest(payloads), ServingTransport(payloads))
        installer.install()
        await(installer) { it is LabOcrPackageState.Installed }

        installer.remove()

        assertEquals(LabOcrPackageState.Absent, installer.state.value)
        assertFalse(File(root, "lab_ocr_nano").exists())
    }

    @Test
    fun anInstalledPackageIsRecognisedOnTheNextStart() {
        val payloads = mapOf("https://example.test/det.bin" to "bytes".toByteArray())
        val first = installer(manifest(payloads), ServingTransport(payloads))
        first.install()
        await(first) { it is LabOcrPackageState.Installed }

        val second = installer(manifest(payloads), ServingTransport(payloads))

        assertEquals(LabOcrPackageState.Installed, second.state.value)
    }

    private fun installer(files: List<OcrPackageFile>, transport: DownloadTransport) = LabOcrPackageInstaller(
        rootDir = root,
        transport = transport,
        networkPolicy = object : NetworkPolicy {
            override fun isUnmetered() = true
        },
        storage = object : StorageProbe {
                override fun freeBytes() = 1_000_000_000L
            },
        scope = scope,
        files = files,
    )

    private fun manifest(payloads: Map<String, ByteArray>): List<OcrPackageFile> = payloads.map { (url, bytes) ->
        OcrPackageFile(
            name = File(url).name,
            url = url,
            sizeBytes = bytes.size.toLong(),
            sha256 = sha256(bytes),
        )
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }

    private fun await(
        installer: LabOcrPackageInstaller,
        timeoutMs: Long = 10_000L,
        predicate: (LabOcrPackageState) -> Boolean,
    ): LabOcrPackageState {
        val deadline = System.nanoTime() + timeoutMs * 1_000_000L
        while (System.nanoTime() < deadline) {
            val state = installer.state.value
            if (predicate(state)) return state
            Thread.sleep(5)
        }
        error("state did not reach the expected shape; last=" + installer.state.value)
    }

    /** Serves one slice per open and can slow or cut the first open so cancel/resume is testable. */
    private class ServingTransport(
        private val payloads: Map<String, ByteArray>,
        private val slowFirstOpen: Boolean = false,
    ) : DownloadTransport {
        var opens: Int = 0
            private set
        val offsets: MutableList<Long> = mutableListOf()

        override suspend fun open(url: String, offset: Long, authorization: String?): TransportResponse? {
            val payload = payloads[url] ?: return null
            opens += 1
            offsets += offset
            val slow = slowFirstOpen && opens == 1
            val from = offset.toInt()
            var sent = 0
            return TransportResponse(
                contentLength = payload.size.toLong(),
                supportsRange = true,
                body = object : TransportStream {
                    override fun read(buffer: ByteArray): Int {
                        if (from + sent >= payload.size) return -1
                        if (slow) Thread.sleep(25)
                        val length = minOf(buffer.size, payload.size - from - sent)
                        System.arraycopy(payload, from + sent, buffer, 0, length)
                        sent += length
                        return length
                    }

                    override fun close() = Unit
                },
            )
        }
    }
}