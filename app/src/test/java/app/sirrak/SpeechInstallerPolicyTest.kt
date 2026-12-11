package app.sirrak

import app.sirrak.core.models.DownloadTransport
import app.sirrak.core.models.NetworkPolicy
import app.sirrak.core.models.TransportResponse
import app.sirrak.core.models.TransportStream
import app.sirrak.core.privacy.InMemoryOfflineModeStore
import app.sirrak.core.speech.SpeechDownloadFile
import app.sirrak.core.speech.SpeechDownloadPlan
import app.sirrak.core.speech.SpeechInstallOutcome
import app.sirrak.core.speech.SpeechModel
import app.sirrak.core.speech.SpeechModelFile
import app.sirrak.core.speech.SpeechModelStore
import app.sirrak.core.speech.SpeechModelVariant
import app.sirrak.core.speech.SpeechReasons
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SI-P0-1: the offline-only switch must stop a speech install at the owner of the fetch, not only at
 * the start of the run.
 *
 * These are the two windows the audit names: (a) the switch is flipped between two files of a
 * multi-file install, and the remaining GET must never open; (b) the host hook calls [cancel] while a
 * GET is in flight, and the install must answer Cancelled without a second request.
 */
class SpeechInstallerPolicyTest {

    private val root = Files.createTempDirectory("sirrak-speech-policy").toFile()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val offline = InMemoryOfflineModeStore()

    @After
    fun tearDown() {
        scope.cancel()
        root.deleteRecursively()
    }

    private fun installer(
        transport: DownloadTransport,
        onFailed: (String) -> Unit = {},
    ) = AppSpeechModelInstaller(
        store = FakeSpeechStore(),
        transport = transport,
        network = object : NetworkPolicy {
            override fun isUnmetered(): Boolean = true
        },
        offline = offline,
        cache = SpeechArchiveCache(File(root, "cache")),
        stagingDir = File(root, "staging"),
        scope = scope,
        tokenProvider = { null },
        onFailed = onFailed,
    )

    private fun plan() = SpeechDownloadPlan(
        variant = SpeechModelVariant(
            id = "tiny",
            baseName = "tiny.en",
            precision = null,
            files = emptyList(),
            totalBytes = 7L,
        ),
        files = listOf(
            SpeechDownloadFile("https://example.test/encoder.onnx", "encoder.onnx", 4L),
            SpeechDownloadFile("https://example.test/tokens.txt", "tokens.txt", 3L),
        ),
    )

    @Test
    fun flippingOfflineBetweenFilesStopsTheRemainingGet() = runBlocking {
        lateinit var transport: FakeTransport
        transport = FakeTransport(
            bodies = mapOf(
                "https://example.test/encoder.onnx" to ByteArray(4) { 1 },
                "https://example.test/tokens.txt" to ByteArray(3) { 2 },
            ),
            onOpen = { opened ->
                if (opened == 1) offline.setOfflineOnly(true)
            },
        )

        val outcome = installer(transport).install(plan())

        assertEquals(
            SpeechReasons.SOURCE_OFFLINE,
            (outcome as SpeechInstallOutcome.Failed).reason,
        )
        assertEquals(listOf("https://example.test/encoder.onnx"), transport.calls)
        assertTrue(File(root, "staging").listFiles().orEmpty().isEmpty())
    }

    @Test
    fun cancellingWhileTheFirstGetIsInFlightStopsTheInstall() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val transport = FakeTransport(
            bodies = mapOf(
                "https://example.test/encoder.onnx" to ByteArray(4) { 1 },
                "https://example.test/tokens.txt" to ByteArray(3) { 2 },
            ),
            beforeOpen = { gate.await() },
        )
        val target = installer(transport)
        val pending = async { target.install(plan()) }
        withTimeout(5_000L) {
            while (transport.calls.size < 1) delay(10L)
        }

        target.cancel()

        assertEquals(SpeechInstallOutcome.Cancelled, pending.await())
        assertEquals(listOf("https://example.test/encoder.onnx"), transport.calls)
    }

    private class FakeTransport(
        private val bodies: Map<String, ByteArray>,
        private val beforeOpen: suspend () -> Unit = {},
        private val onOpen: (Int) -> Unit = {},
    ) : DownloadTransport {
        val calls = mutableListOf<String>()

        override suspend fun open(
            url: String,
            offset: Long,
            authorization: String?,
        ): TransportResponse {
            calls += url
            beforeOpen()
            onOpen(calls.size)
            val bytes = bodies[url] ?: throw IOException("no body for " + url)
            val input = ByteArrayInputStream(bytes)
            return TransportResponse(
                body = object : TransportStream {
                    override fun read(buffer: ByteArray): Int = input.read(buffer)

                    override fun close() = input.close()
                },
                contentLength = bytes.size.toLong(),
                supportsRange = false,
            )
        }
    }

    private class FakeSpeechStore : SpeechModelStore {
        override val models = MutableStateFlow<List<SpeechModel>>(emptyList())
        override val selected = MutableStateFlow<SpeechModel?>(null)

        override fun select(modelId: String?) = Unit

        override suspend fun import(files: List<SpeechModelFile>): Result<SpeechModel> =
            Result.failure(IllegalStateException("the offline test must never import"))

        override fun delete(model: SpeechModel) = Unit
    }
}
