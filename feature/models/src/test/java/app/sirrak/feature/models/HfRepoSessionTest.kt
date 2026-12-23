package app.sirrak.feature.models

import app.sirrak.core.models.CatalogueEntry
import app.sirrak.core.models.DeviceCapacity
import app.sirrak.core.models.FitStatus
import app.sirrak.core.models.GgufProbe
import app.sirrak.core.models.GgufProbeCodes
import app.sirrak.core.models.GgufProbeResponse
import app.sirrak.core.models.GgufProbeTransport
import app.sirrak.core.models.HfAccessPolicy
import app.sirrak.core.models.HfCallKind
import app.sirrak.core.models.HfClient
import app.sirrak.core.models.HfCodes
import app.sirrak.core.models.HfHttpResponse
import app.sirrak.core.models.HfRepoFile
import app.sirrak.core.models.HfResourceEvidence
import app.sirrak.core.models.HfResourceKind
import app.sirrak.core.models.HfTransport
import app.sirrak.core.models.ModelFitEngine
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The repo page's remembered state, driven through the real [HfClient], [GgufProbe] and
 * [ModelFitEngine] over fake sockets: the file list and card, token/policy outcomes, the capped
 * probe and its metered gate, per-file selection, and the download hand-off's consent and queue
 * outcomes. No socket opens and no model file exists on disk.
 */
class HfRepoSessionTest {

    private class MutableAccess(
        var blocked: String? = null,
        var unmetered: Boolean = true,
        var meteredAnswer: Boolean = true,
    ) : HfAccessPolicy {
        val confirmations = mutableListOf<HfCallKind>()
        override fun blockedReason(): String? = blocked
        override fun isUnmetered(): Boolean = unmetered
        override suspend fun confirmMetered(kind: HfCallKind): Boolean {
            confirmations += kind
            return meteredAnswer
        }
    }

    private class FakeTransport(
        private val handler: suspend (String, String?) -> HfHttpResponse,
    ) : HfTransport {
        val calls = mutableListOf<Pair<String, String?>>()
        override suspend fun get(url: String, authorization: String?): HfHttpResponse {
            calls += url to authorization
            return handler(url, authorization)
        }
    }

    private class FakeProbeTransport(
        private val handler: (String, String, String?) -> GgufProbeResponse,
    ) : GgufProbeTransport {
        val calls = mutableListOf<Triple<String, String, String?>>()
        override suspend fun get(url: String, rangeHeader: String, authorization: String?): GgufProbeResponse {
            calls += Triple(url, rangeHeader, authorization)
            return handler(url, rangeHeader, authorization)
        }
    }

    private class Fixture(
        var tree: HfHttpResponse = ok(treeBody()),
        var detail: HfHttpResponse = ok(cardBody()),
        var probe: GgufProbeResponse = GgufProbeResponse(status = 206, bytes = ggufHeader()),
    ) {
        val access = MutableAccess()
        val transport = FakeTransport { url, _ ->
            when {
                url.contains("/tree/") -> tree
                url.endsWith("/api/models/$REPO") -> detail
                else -> HfHttpResponse(status = 404, body = "not found")
            }
        }
        val probeTransport = FakeProbeTransport { _, _, _ -> probe }
        val enqueued = mutableListOf<CatalogueEntry>()
        val starts = mutableListOf<Pair<String, Boolean>>()
        var capacity: DeviceCapacity = roomyCapacity()
        var token: String? = null
        var enqueueOutcome: HfEnqueueOutcome = HfEnqueueOutcome.ADDED
        var startResult: Boolean = true

        val session = HfRepoSession(
            repoId = REPO,
            client = HfClient(transport, access),
            probe = GgufProbe(transport = probeTransport),
            fitEngine = ModelFitEngine(),
            policy = access,
            tokenProvider = { token },
            capacity = { capacity },
            enqueue = {
                enqueued += it
                enqueueOutcome
            },
            start = { id, consent ->
                starts += id to consent
                startResult
            },
        )

        fun row(path: String): HfRepoFile = session.files.first { it.path == path }
    }

    // ------------------------------------------------------------------ load

    @Test
    fun `load lists only GGUF files sorted, selects the first and reads the card`() = runBlocking {
        val fixture = Fixture()

        fixture.session.load()

        assertEquals(HfRepoPhase.LOADED, fixture.session.phase)
        assertNull(fixture.session.failure)
        assertNull(fixture.session.blockedReason)
        assertEquals(3, fixture.session.listedFileCount)
        assertEquals(listOf("a-q4_k_m.gguf", "b-q8_0.gguf"), fixture.session.files.map { it.path })
        assertEquals("a-q4_k_m.gguf", fixture.session.selectedPath)
        assertEquals(400_000_000L, fixture.session.selectedFile()?.sizeBytes)
        assertEquals("apache-2.0", fixture.session.info?.license)
        assertEquals("qwen2", fixture.session.info?.architecture)
        assertEquals(HfResourceKind.CHAT_GGUF, fixture.session.resource?.kind)
        assertEquals(HfResourceEvidence.FILE_NAME, fixture.session.resource?.evidence)
        assertTrue(fixture.session.resource?.verified == true)
        assertNull(fixture.session.readOnlyKind)
        assertEquals(HfProbePhase.IDLE, fixture.session.probePhase)
        assertNull(fixture.session.metadata)
        assertEquals(0, fixture.session.probeBytesRead)
        assertFalse(fixture.session.probeRanged)

        // Before a probe the architecture is unknown: the verdict says so instead of guessing.
        assertEquals(FitStatus.UNKNOWN, fixture.session.verdict?.status)
        assertEquals(HfDownloadDecision.ALLOWED_UNVERIFIED, fixture.session.decision())
        assertEquals(setOf("a-q4_k_m.gguf", "b-q8_0.gguf"), fixture.session.fileEstimates().keys)
        assertEquals(listOf("https://huggingface.co/api/models/$REPO/tree/main?recursive=true", "https://huggingface.co/api/models/$REPO"), fixture.transport.calls.map { it.first })
        assertTrue("an open repo sends no token", fixture.transport.calls.all { it.second == null })
    }

    @Test
    fun `a gated repository asks for a token and reload sends the saved one`() = runBlocking {
        val fixture = Fixture(tree = HfHttpResponse(status = 401, body = """{"error":"GatedRepo"}"""))
        fixture.session.load()

        assertEquals(HfRepoPhase.TOKEN_REQUIRED, fixture.session.phase)
        assertNull(fixture.session.failure)
        assertNull(fixture.session.blockedReason)
        assertTrue(fixture.session.files.isEmpty())
        assertNull(fixture.session.selectedPath)
        assertEquals(0, fixture.session.listedFileCount)
        assertNull(fixture.session.info)
        assertEquals("gated, not a generic failure", 1, fixture.transport.calls.size)

        fixture.token = "hf_saved_token"
        fixture.tree = ok(treeBody())
        fixture.session.reload()

        assertEquals(HfRepoPhase.LOADED, fixture.session.phase)
        assertEquals(listOf("a-q4_k_m.gguf", "b-q8_0.gguf"), fixture.session.files.map { it.path })
        assertEquals("hf_saved_token", fixture.transport.calls[1].second)
        assertEquals("the card call also sends the token", "hf_saved_token", fixture.transport.calls[2].second)
    }

    @Test
    fun `a policy block stops the load before any socket opens`() = runBlocking {
        val fixture = Fixture()
        fixture.access.blocked = "offline_mode"

        fixture.session.load()

        assertEquals(HfRepoPhase.BLOCKED, fixture.session.phase)
        assertEquals("offline_mode", fixture.session.blockedReason)
        assertNull(fixture.session.failure)
        assertTrue(fixture.session.files.isEmpty())
        assertNull(fixture.session.selectedPath)
        assertEquals(0, fixture.session.listedFileCount)
        assertTrue("offline must not open the transport", fixture.transport.calls.isEmpty())
        assertTrue("a load never asks the metered prompt", fixture.access.confirmations.isEmpty())
    }

    @Test
    fun `a tree failure is FAILED with its code and loads no files`() = runBlocking {
        val fixture = Fixture(tree = HfHttpResponse(status = 500, body = "boom"))

        fixture.session.load()

        assertEquals(HfRepoPhase.FAILED, fixture.session.phase)
        assertEquals(HfCodes.HTTP_ERROR, fixture.session.failure)
        assertNull(fixture.session.blockedReason)
        assertTrue(fixture.session.files.isEmpty())
        assertNull(fixture.session.selectedPath)
        assertEquals(0, fixture.session.listedFileCount)
        assertNull(fixture.session.info)
        assertNull(fixture.session.decision())

        fixture.tree = ok(treeBody())
        fixture.session.reload()
        assertEquals(HfRepoPhase.LOADED, fixture.session.phase)
        assertNull(fixture.session.failure)
        assertEquals(2, fixture.session.files.size)
    }

    @Test
    fun `a failed card call still lists and classifies from file names, and an undeclared licence blocks`() = runBlocking {
        val fixture = Fixture(detail = HfHttpResponse(status = 500, body = "boom"))

        fixture.session.load()

        assertEquals(HfRepoPhase.LOADED, fixture.session.phase)
        assertNull("a missing card is not a failed page", fixture.session.failure)
        assertNull(fixture.session.info)
        assertEquals(listOf("a-q4_k_m.gguf", "b-q8_0.gguf"), fixture.session.files.map { it.path })
        assertEquals(HfResourceKind.CHAT_GGUF, fixture.session.resource?.kind)
        assertEquals(HfResourceEvidence.FILE_NAME, fixture.session.resource?.evidence)
        assertTrue(fixture.session.resource?.verified == true)
        assertEquals("no card means no declared licence", HfDownloadDecision.BLOCKED_LICENCE, fixture.session.decision())

        fixture.probe = GgufProbeResponse(status = 206, bytes = ggufHeader())
        fixture.session.probeSelected()
        assertEquals(HfProbePhase.DONE, fixture.session.probePhase)
        assertEquals(FitStatus.RUNS, fixture.session.verdict?.status)
        assertEquals("a verified running model without a licence is still blocked", HfDownloadDecision.BLOCKED_LICENCE, fixture.session.decision())
    }

    @Test
    fun `a licence declared only in repository tags counts as known`() = runBlocking {
        val tags = """["gguf","license:mit"]"""
        val fixture = Fixture(
            detail = ok("""{"id":"$REPO","gated":false,"tags":$tags,"gguf":{"architecture":"qwen2","context_length":4096}}"""),
        )

        fixture.session.load()
        fixture.session.probeSelected()

        assertNull(fixture.session.info?.license)
        assertEquals(FitStatus.RUNS, fixture.session.verdict?.status)
        assertEquals(HfDownloadDecision.ALLOWED, fixture.session.decision())
    }

    @Test
    fun `a non-GGUF repository is read-only and offers no probe or download`() = runBlocking {
        val tree = """[{"type":"file","path":"model.litertlm","size":1000},{"type":"file","path":"tokenizer.json","size":10}]"""
        val detail = """{"id":"$REPO","gated":false,"cardData":{"license":"apache-2.0"},"tags":["litertlm"]}"""
        val fixture = Fixture(tree = ok(tree), detail = ok(detail))

        fixture.session.load()

        assertEquals(HfRepoPhase.LOADED, fixture.session.phase)
        assertEquals(2, fixture.session.listedFileCount)
        assertTrue("no GGUF row is offered for import", fixture.session.files.isEmpty())
        assertNull(fixture.session.selectedPath)
        assertEquals(HfResourceKind.EMBEDDINGS, fixture.session.resource?.kind)
        assertEquals(HfResourceKind.EMBEDDINGS, fixture.session.readOnlyKind)

        fixture.session.probeSelected()
        fixture.session.downloadNow()

        assertEquals("a read-only repo has no file to probe", HfProbePhase.IDLE, fixture.session.probePhase)
        assertTrue(fixture.probeTransport.calls.isEmpty())
        assertTrue(fixture.enqueued.isEmpty())
        assertNull(fixture.session.notice)
    }

    // ------------------------------------------------------------------ probe

    @Test
    fun `probeSelected reads the header, records the ranged read and turns the verdict into runs`() = runBlocking {
        val header = ggufHeader()
        val fixture = Fixture(probe = GgufProbeResponse(status = 206, bytes = header))
        fixture.session.load()
        assertEquals(FitStatus.UNKNOWN, fixture.session.verdict?.status)

        fixture.session.probeSelected()

        assertEquals(HfProbePhase.DONE, fixture.session.probePhase)
        assertNull(fixture.session.probeFailure)
        assertNull(fixture.session.probeBlockedReason)
        val meta = fixture.session.metadata
        assertNotNull("the probe must keep the parsed header", meta)
        assertEquals("qwen2", meta!!.architecture?.name)
        assertEquals(24, meta.architecture?.layerCount)
        assertEquals(14, meta.architecture?.headCount)
        assertEquals(listOf(2), meta.architecture?.kvHeadCounts)
        assertEquals(896, meta.architecture?.embeddingLength)
        assertEquals(4096, meta.architecture?.contextTokens)
        assertTrue(meta.complete)
        assertEquals(header.size, fixture.session.probeBytesRead)
        assertTrue(fixture.session.probeRanged)

        val verdict = fixture.session.verdict
        assertNotNull(verdict)
        assertEquals(FitStatus.RUNS, verdict!!.status)
        assertTrue(verdict.reasons.isEmpty())
        assertEquals(ModelFitEngine.DEFAULT_CONTEXT, verdict.requestedContext)
        assertEquals(4096, verdict.suggestedContext)
        assertEquals(HfDownloadDecision.ALLOWED, fixture.session.decision())

        val call = fixture.probeTransport.calls.single()
        assertEquals("https://huggingface.co/$REPO/resolve/main/a-q4_k_m.gguf", call.first)
        assertEquals(GgufProbe.rangeHeader(), call.second)
        assertNull(call.third)
        assertTrue("an unmetered probe never asks", fixture.access.confirmations.isEmpty())
    }

    @Test
    fun `a probe failure is reported and keeps the unverified verdict until a retry succeeds`() = runBlocking {
        val fixture = Fixture(probe = GgufProbeResponse(status = 416))
        fixture.session.load()

        fixture.session.probeSelected()

        assertEquals(HfProbePhase.FAILED, fixture.session.probePhase)
        assertEquals(GgufProbeCodes.RANGE_UNSUPPORTED, fixture.session.probeFailure)
        assertNull(fixture.session.probeBlockedReason)
        assertNull(fixture.session.metadata)
        assertEquals(0, fixture.session.probeBytesRead)
        assertFalse(fixture.session.probeRanged)
        assertEquals(FitStatus.UNKNOWN, fixture.session.verdict?.status)
        assertEquals(HfDownloadDecision.ALLOWED_UNVERIFIED, fixture.session.decision())

        fixture.probe = GgufProbeResponse(status = 206, bytes = ggufHeader())
        fixture.session.probeSelected()

        assertEquals(HfProbePhase.DONE, fixture.session.probePhase)
        assertNull(fixture.session.probeFailure)
        assertEquals("qwen2", fixture.session.metadata?.architecture?.name)
        assertEquals(FitStatus.RUNS, fixture.session.verdict?.status)
    }

    @Test
    fun `a declined metered probe is blocked before the transport`() = runBlocking {
        val fixture = Fixture()
        fixture.session.load()
        fixture.access.unmetered = false
        fixture.access.meteredAnswer = false

        fixture.session.probeSelected()

        assertEquals(HfProbePhase.BLOCKED, fixture.session.probePhase)
        assertEquals(HfCodes.METERED_DECLINED, fixture.session.probeBlockedReason)
        assertNull(fixture.session.probeFailure)
        assertEquals(listOf(HfCallKind.PROBE), fixture.access.confirmations)
        assertTrue("a declined probe must not open the transport", fixture.probeTransport.calls.isEmpty())
        assertNull(fixture.session.metadata)
        assertEquals(FitStatus.UNKNOWN, fixture.session.verdict?.status)
    }

    @Test
    fun `a metered probe runs only after an explicit yes`() = runBlocking {
        val fixture = Fixture()
        fixture.session.load()
        fixture.access.unmetered = false
        fixture.access.meteredAnswer = true

        fixture.session.probeSelected()

        assertEquals(listOf(HfCallKind.PROBE), fixture.access.confirmations)
        assertEquals(HfProbePhase.DONE, fixture.session.probePhase)
        assertTrue(fixture.session.probeRanged)
        assertEquals("qwen2", fixture.session.metadata?.architecture?.name)
        assertEquals(FitStatus.RUNS, fixture.session.verdict?.status)
    }

    @Test
    fun `an offline switch blocks the probe without prompting or calling`() = runBlocking {
        val fixture = Fixture()
        fixture.session.load()
        fixture.access.blocked = "offline_mode"

        fixture.session.probeSelected()

        assertEquals(HfProbePhase.BLOCKED, fixture.session.probePhase)
        assertEquals("offline_mode", fixture.session.probeBlockedReason)
        assertTrue("offline must beat the metered prompt", fixture.access.confirmations.isEmpty())
        assertTrue(fixture.probeTransport.calls.isEmpty())
    }

    @Test
    fun `switching files clears the previous probe state and re-evaluates the fit without a borrowed header`() = runBlocking {
        val fixture = Fixture()
        fixture.session.load()
        fixture.session.probeSelected()
        assertEquals(HfProbePhase.DONE, fixture.session.probePhase)
        assertEquals(FitStatus.RUNS, fixture.session.verdict?.status)

        fixture.session.select(fixture.row("b-q8_0.gguf"))

        assertEquals("b-q8_0.gguf", fixture.session.selectedPath)
        assertEquals(HfProbePhase.IDLE, fixture.session.probePhase)
        assertNull(fixture.session.metadata)
        assertEquals(0, fixture.session.probeBytesRead)
        assertFalse(fixture.session.probeRanged)
        assertNull(fixture.session.probeFailure)
        assertNull(fixture.session.probeBlockedReason)
        assertEquals(
            "the second file has no header of its own yet, so its verdict is UNKNOWN",
            FitStatus.UNKNOWN,
            fixture.session.verdict?.status,
        )
        assertEquals(HfDownloadDecision.ALLOWED_UNVERIFIED, fixture.session.decision())
        assertEquals(300_000_000L, fixture.session.selectedFile()?.sizeBytes)

        val before = fixture.session.probePhase
        fixture.session.select(fixture.row("b-q8_0.gguf"))
        assertEquals("re-selecting the same file is a no-op", before, fixture.session.probePhase)
        assertEquals("b-q8_0.gguf", fixture.session.selectedPath)
    }

    @Test
    fun `probing the second file uses its own path and size`() = runBlocking {
        val fixture = Fixture(probe = GgufProbeResponse(status = 206, bytes = ggufHeader()))
        fixture.session.load()
        fixture.session.select(fixture.row("b-q8_0.gguf"))

        fixture.session.probeSelected()

        assertEquals("https://huggingface.co/$REPO/resolve/main/b-q8_0.gguf", fixture.probeTransport.calls.single().first)
        val expectedQ8 = 300_000_000L
        assertEquals(expectedQ8, fixture.session.verdict?.footprint?.fileBytes)
        assertEquals(FitStatus.RUNS, fixture.session.verdict?.status)
    }

    // ------------------------------------------------------------------ download hand-off

    @Test
    fun `downloadNow queues an added file on an unmetered connection without a prompt`() = runBlocking {
        val fixture = Fixture()
        fixture.session.load()
        fixture.session.probeSelected()

        fixture.session.downloadNow()

        assertEquals(1, fixture.enqueued.size)
        val entry = fixture.enqueued.single()
        assertEquals("hf:$REPO:a-q4_k_m.gguf", entry.id)
        assertEquals("a-q4_k_m.gguf", entry.displayName)
        assertEquals(REPO, entry.repo)
        assertEquals("a-q4_k_m.gguf", entry.fileName)
        assertEquals(400_000_000L, entry.sizeBytes)
        assertEquals(SHA_A, entry.sha256)
        assertEquals("Q4_K_M", entry.quantization)
        assertEquals(4096, entry.contextTokens)
        assertEquals("qwen2", entry.architecture)
        assertEquals(24, entry.layerCount)
        assertEquals(14, entry.headCount)
        assertEquals(2, entry.kvHeadCount)
        assertEquals(896, entry.embeddingLength)
        assertEquals("apache-2.0", entry.licence)
        assertFalse(entry.gated)
        assertTrue("unmetered downloads start on their own", fixture.starts.isEmpty())
        assertEquals(HfDownloadNotice.QUEUED, fixture.session.notice)
        assertTrue("an unmetered download never asks", fixture.access.confirmations.isEmpty())
    }

    @Test
    fun `downloadNow asks before a metered transfer and starts it only after a yes`() = runBlocking {
        val fixture = Fixture()
        fixture.session.load()
        fixture.access.unmetered = false
        fixture.access.meteredAnswer = true

        fixture.session.downloadNow()

        assertEquals(1, fixture.enqueued.size)
        assertEquals(listOf(HfCallKind.DOWNLOAD), fixture.access.confirmations)
        assertEquals(listOf("hf:$REPO:a-q4_k_m.gguf" to true), fixture.starts)
        assertEquals(HfDownloadNotice.STARTED, fixture.session.notice)
        fixture.session.clearNotice()
        assertNull(fixture.session.notice)

        fixture.startResult = false
        fixture.session.downloadNow()
        assertEquals("another transfer owns the slot", HfDownloadNotice.WAITING_FOR_OTHER, fixture.session.notice)
        assertEquals(2, fixture.enqueued.size)
        assertEquals(2, fixture.starts.size)
    }

    @Test
    fun `a declined metered download leaves its queue row waiting and does not start it`() = runBlocking {
        val fixture = Fixture()
        fixture.session.load()
        fixture.access.unmetered = false
        fixture.access.meteredAnswer = false

        fixture.session.downloadNow()

        assertEquals(1, fixture.enqueued.size)
        assertEquals(listOf(HfCallKind.DOWNLOAD), fixture.access.confirmations)
        assertTrue("a declined transfer must not start", fixture.starts.isEmpty())
        assertEquals(HfDownloadNotice.DECLINED_METERED, fixture.session.notice)
    }

    @Test
    fun `downloadNow reports offline without enqueueing or prompting`() = runBlocking {
        val fixture = Fixture()
        fixture.session.load()
        fixture.access.blocked = "offline_mode"
        fixture.access.unmetered = false

        fixture.session.downloadNow()

        assertTrue(fixture.enqueued.isEmpty())
        assertTrue(fixture.starts.isEmpty())
        assertTrue(fixture.access.confirmations.isEmpty())
        assertEquals(HfDownloadNotice.OFFLINE, fixture.session.notice)
        assertEquals("offline_mode", fixture.session.blockedReason)
    }

    @Test
    fun `each queue refusal maps to its own notice and skips the consent gate`() = runBlocking {
        val fixture = Fixture()
        fixture.session.load()
        fixture.access.unmetered = false
        fixture.access.meteredAnswer = true
        val expected = mapOf(
            HfEnqueueOutcome.DUPLICATE to HfDownloadNotice.DUPLICATE,
            HfEnqueueOutcome.INSTALLED to HfDownloadNotice.INSTALLED,
            HfEnqueueOutcome.REJECTED to HfDownloadNotice.REJECTED,
        )
        for ((outcome, notice) in expected) {
            fixture.enqueueOutcome = outcome

            fixture.session.downloadNow()

            assertEquals("outcome $outcome", notice, fixture.session.notice)
            assertTrue("a refused row must not ask for consent", fixture.access.confirmations.isEmpty())
            assertTrue("a refused row must not start", fixture.starts.isEmpty())
        }
        assertEquals(3, fixture.enqueued.size)
    }

    @Test
    fun `a blocking verdict refuses the download before enqueue or consent`() = runBlocking {
        val fixture = Fixture()
        fixture.session.load()
        fixture.session.probeSelected()
        assertEquals(FitStatus.RUNS, fixture.session.verdict?.status)

        fixture.capacity = blockedCapacity()
        fixture.session.refreshVerdict()

        assertEquals(FitStatus.WONT_RUN, fixture.session.verdict?.status)
        assertEquals(HfDownloadDecision.BLOCKED, fixture.session.decision())
        fixture.access.unmetered = false
        fixture.access.meteredAnswer = true
        fixture.session.downloadNow()

        assertTrue(fixture.enqueued.isEmpty())
        assertTrue(fixture.starts.isEmpty())
        assertTrue(fixture.access.confirmations.isEmpty())
        assertNull(fixture.session.notice)
    }

    @Test
    fun `a tight verdict asks for confirmation before downloading`() = runBlocking {
        val fixture = Fixture()
        fixture.session.load()
        fixture.session.probeSelected()

        fixture.capacity = tightCapacity()
        fixture.session.refreshVerdict()

        assertEquals(FitStatus.TIGHT, fixture.session.verdict?.status)
        assertEquals(HfDownloadDecision.CONFIRM_TIGHT, fixture.session.decision())
        assertTrue(fixture.session.verdict?.needsConfirmation == true)
    }

    // ------------------------------------------------------------------ helpers

    private companion object {
        const val REPO = "org/repo-GGUF"
        val SHA_A = "11".repeat(32)
        val SHA_B = "22".repeat(32)

        fun ok(body: String): HfHttpResponse = HfHttpResponse(status = 200, body = body)

        fun treeBody(): String = """
            [
              {"type":"file","path":"b-q8_0.gguf","size":300000000,"lfs":{"oid":"$SHA_B","size":300000000}},
              {"type":"file","path":"a-q4_k_m.gguf","size":400000000,"lfs":{"oid":"$SHA_A","size":400000000}},
              {"type":"file","path":"tokenizer.json","size":1234}
            ]
        """.trimIndent()

        fun cardBody(): String =
            """{"id":"$REPO","gated":false,"cardData":{"license":"apache-2.0"},"gguf":{"architecture":"qwen2","context_length":4096}}"""

        fun roomyCapacity(): DeviceCapacity = DeviceCapacity(
            totalRamMb = 8192,
            availableRamMb = 6000,
            memoryThresholdMb = 300,
            isLowRamDevice = false,
            availableStorageBytes = 8L * 1024 * 1024 * 1024,
            sdkInt = 34,
            abis = listOf("arm64-v8a"),
        )

        /** usableRam = 1320 - 600 = 720 MB: the ~705 MB model fits but inside the 90% tight band. */
        fun tightCapacity(): DeviceCapacity = roomyCapacity().copy(availableRamMb = 1320)

        /** usableRam = 1100 - 600 = 500 MB: the ~705 MB model cannot fit. */
        fun blockedCapacity(): DeviceCapacity = roomyCapacity().copy(availableRamMb = 1100)

        fun le32(value: Int): ByteArray = byteArrayOf(
            (value and 0xFF).toByte(), ((value shr 8) and 0xFF).toByte(),
            ((value shr 16) and 0xFF).toByte(), ((value shr 24) and 0xFF).toByte(),
        )

        fun le64(value: Long): ByteArray = ByteArray(8) { ((value shr (8 * it)) and 0xFF).toByte() }

        fun writeString(out: ByteArrayOutputStream, value: String) {
            val raw = value.toByteArray(Charsets.UTF_8)
            out.write(le64(raw.size.toLong()))
            out.write(raw)
        }

        /** A complete-enough GGUF v3 metadata header for qwen2 so the probe and fit arithmetic run. */
        fun ggufHeader(): ByteArray {
            val arch = "qwen2"
            val out = ByteArrayOutputStream()
            out.write(byteArrayOf('G'.code.toByte(), 'G'.code.toByte(), 'U'.code.toByte(), 'F'.code.toByte()))
            out.write(le32(3))
            out.write(le64(0))
            val strings = listOf("general.architecture" to arch)
            val ints = listOf(
                "$arch.block_count" to 24,
                "$arch.attention.head_count" to 14,
                "$arch.attention.head_count_kv" to 2,
                "$arch.embedding_length" to 896,
                "$arch.context_length" to 4096,
            )
            out.write(le64((strings.size + ints.size).toLong()))
            for ((key, value) in strings) {
                writeString(out, key)
                out.write(le32(8))
                writeString(out, value)
            }
            for ((key, value) in ints) {
                writeString(out, key)
                out.write(le32(4))
                out.write(le32(value))
            }
            return out.toByteArray()
        }
    }
}
