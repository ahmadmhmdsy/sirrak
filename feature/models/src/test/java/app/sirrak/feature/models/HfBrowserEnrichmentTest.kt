package app.sirrak.feature.models

import app.sirrak.core.models.DeviceCapacity
import app.sirrak.core.models.FitStatus
import app.sirrak.core.models.GgufArchitecture
import app.sirrak.core.models.HfRepoFile
import app.sirrak.core.models.HfRepoInfo
import app.sirrak.core.models.HfResult
import app.sirrak.core.models.ModelFitEngine
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The pure half of the 1.4.0 browser enrichment: Hub tags to honest labels, sizes to a lower-bound
 * fit hint, metadata to a structured card summary, and the bounded/cancellable prefetcher that
 * spends at most eight repo-info calls per search page. No Android, no network, no Compose.
 */
class HfBrowserEnrichmentTest {

    private val mb = 1024L * 1024L

    private fun capacity(
        totalRamMb: Int = 4_000,
        availableRamMb: Int = 2_000,
        memoryThresholdMb: Int = 100,
    ) = DeviceCapacity(
        totalRamMb = totalRamMb,
        availableRamMb = availableRamMb,
        memoryThresholdMb = memoryThresholdMb,
        isLowRamDevice = false,
        availableStorageBytes = 8_000L * mb,
        sdkInt = 34,
        abis = listOf("arm64-v8a"),
    )

    private fun architecture(context: Int = 32_768) = GgufArchitecture(
        name = "qwen2",
        layerCount = 24,
        headCount = 14,
        kvHeadCounts = List(24) { 2 },
        embeddingLength = 896,
        contextTokens = context,
    )

    private fun file(path: String, sizeMb: Long) =
        HfRepoFile(path = path, sizeBytes = sizeMb * mb, sha256 = null)

    private fun info(
        task: String? = null,
        tags: List<String> = emptyList(),
        license: String? = null,
        lastModified: String? = null,
    ) = HfRepoInfo(
        id = "org/model-GGUF",
        gated = false,
        license = license,
        architecture = "qwen2",
        contextTokens = 32_768,
        chatTemplate = null,
        task = task,
        tags = tags,
        lastModified = lastModified,
    )

    // --- tags -> labels -------------------------------------------------------------------------

    @Test
    fun `known pipeline tags map to the closed task set`() {
        assertEquals(HfTaskKind.TEXT_GENERATION, hfTaskKind("text-generation"))
        assertEquals(HfTaskKind.IMAGE_TEXT_TO_TEXT, hfTaskKind("image-text-to-text"))
        assertEquals(
            HfTaskKind.AUTOMATIC_SPEECH_RECOGNITION,
            hfTaskKind("automatic-speech-recognition"),
        )
        assertEquals(HfTaskKind.TEXT_TO_SPEECH, hfTaskKind("text-to-speech"))
    }

    @Test
    fun `task mapping tolerates case and spaces and refuses to guess`() {
        assertEquals(HfTaskKind.TEXT_GENERATION, hfTaskKind("  Text-Generation "))
        assertNull(hfTaskKind(null))
        assertNull(hfTaskKind(""))
        assertNull(hfTaskKind("time-series-forecasting"))
        assertNull(hfTaskKind("made-up-task"))
    }

    @Test
    fun `every task kind has its own non-zero label resource`() {
        val ids = HfTaskKind.values().map { it.labelRes() }
        assertTrue(ids.none { it == 0 })
        assertEquals("a label must not be shared by two tasks", ids.size, ids.toSet().size)
    }

    @Test
    fun `licence comes from the license tag and never from a name`() {
        assertEquals(
            "apache-2.0",
            hfLicenceSlug(listOf("gguf", "License:Apache-2.0", "text-generation")),
        )
        assertNull(hfLicenceSlug(listOf("gguf", "text-generation")))
        assertNull(hfLicenceSlug(listOf("license:")))
        assertNull(hfLicenceSlug(emptyList()))
    }

    @Test
    fun `base model tag drops the relation marker`() {
        assertEquals(
            "Qwen/Qwen2.5-0.5B",
            hfBaseModelTag(listOf("base_model:Qwen/Qwen2.5-0.5B")),
        )
        assertEquals(
            "org/parent",
            hfBaseModelTag(listOf("base_model:finetune:org/parent")),
        )
        assertNull(hfBaseModelTag(listOf("gguf")))
    }

    @Test
    fun `language codes are de-duplicated and capped for one line`() {
        val tags = listOf(
            "language:ar", "language:en", "language:AR", "language:fr",
            "language:de", "gguf",
        )
        assertEquals(listOf("ar", "en", "fr", "de"), hfLanguageCodes(tags))
        assertEquals(listOf("ar", "en"), hfLanguageCodes(tags, max = 2))
        assertEquals(emptyList<String>(), hfLanguageCodes(listOf("license:mit")))
    }

    // --- size -> honest hint -------------------------------------------------------------------

    @Test
    fun `a hint needs a measured device and a sized file`() {
        assertEquals(HfFitHint.UNKNOWN, HfBrowserEnrichment.fitHint(null, capacity()))
        assertEquals(HfFitHint.UNKNOWN, HfBrowserEnrichment.fitHint(0L, capacity()))
        assertEquals(
            HfFitHint.UNKNOWN,
            HfBrowserEnrichment.fitHint(400L * mb, DeviceCapacity.unknown()),
        )
    }

    @Test
    fun `the lower bound decides yes or no, and equality still fits`() {
        // usable = 2000 - 2*100 = 1800 MB; overhead = 300 MB.
        assertEquals(
            HfFitHint.LIKELY_FIT,
            HfBrowserEnrichment.fitHint(1_500L * mb, capacity()),
        )
        // 1500 + 300 = 1800 exactly: the floor does fit, so the honest answer is "may fit".
        assertEquals(
            HfFitHint.LIKELY_FIT,
            HfBrowserEnrichment.fitHint(1_500L * mb, capacity(), overheadBytes = 300L * mb),
        )
        assertEquals(
            HfFitHint.NO_FIT,
            HfBrowserEnrichment.fitHint(1_501L * mb, capacity()),
        )
    }

    @Test
    fun `a device with no usable headroom is a no, not a shrug`() {
        assertEquals(
            HfFitHint.NO_FIT,
            HfBrowserEnrichment.fitHint(400L * mb, capacity(availableRamMb = 150)),
        )
    }

    // --- repo page estimates -------------------------------------------------------------------

    @Test
    fun `per-file estimates keep the file order and use the measured header`() {
        val engine = ModelFitEngine()
        val files = listOf(file("a-Q4_K_M.gguf", 400), file("a-Q8_0.gguf", 3_000))
        val estimates = HfBrowserEnrichment.fileEstimates(
            files = files,
            architecture = architecture(),
            capacity = capacity(),
            engine = engine,
        )
        assertEquals(listOf("a-Q4_K_M.gguf", "a-Q8_0.gguf"), estimates.keys.toList())
        assertEquals(FitStatus.RUNS, estimates.getValue("a-Q4_K_M.gguf").status)
        assertEquals(FitStatus.WONT_RUN, estimates.getValue("a-Q8_0.gguf").status)
        // The estimate is the full resident cost, never just the file size.
        assertTrue(estimates.getValue("a-Q4_K_M.gguf").totalBytes > 400L * mb)
    }

    @Test
    fun `without a probe every estimate is unknown, never a guess`() {
        val estimates = HfBrowserEnrichment.fileEstimates(
            files = listOf(file("a-Q4_K_M.gguf", 400)),
            architecture = null,
            capacity = capacity(),
            engine = ModelFitEngine(),
        )
        assertEquals(FitStatus.UNKNOWN, estimates.getValue("a-Q4_K_M.gguf").status)
    }

    // --- structured card summary ---------------------------------------------------------------

    @Test
    fun `the card summary is built only from declared fields`() {
        val summary = HfBrowserEnrichment.cardSummary(
            info(
                task = "text-generation",
                tags = listOf(
                    "license:apache-2.0",
                    "language:ar",
                    "language:en",
                    "base_model:Qwen/Qwen2.5-0.5B-Instruct",
                ),
                lastModified = "2025-11-01T10:00:00.000Z",
            ),
        )
        assertEquals(HfTaskKind.TEXT_GENERATION, summary?.task)
        assertEquals("apache-2.0", summary?.licence)
        assertEquals(listOf("ar", "en"), summary?.languages)
        assertEquals("Qwen/Qwen2.5-0.5B-Instruct", summary?.baseModel)
        assertEquals("2025-11-01T10:00:00.000Z", summary?.lastUpdated)
    }

    @Test
    fun `the declared licence wins over the tag and absence stays absent`() {
        val declared = HfBrowserEnrichment.cardSummary(
            info(tags = listOf("license:apache-2.0"), license = "mit"),
        )
        assertEquals("mit", declared?.licence)

        val bare = HfBrowserEnrichment.cardSummary(info())
        assertNull(bare?.task)
        assertNull(bare?.licence)
        assertEquals(emptyList<String>(), bare?.languages)
        assertNull(bare?.baseModel)
        assertNull(bare?.lastUpdated)

        assertNull(HfBrowserEnrichment.cardSummary(null))
    }

    // --- the bounded prefetcher ----------------------------------------------------------------

    private class FakeSource(
        private val filesByRepo: Map<String, List<Long>> = emptyMap(),
        private val namedFilesByRepo: Map<String, List<HfRepoFile>> = emptyMap(),
        private val failing: Set<String> = emptySet(),
        private val blocked: Set<String> = emptySet(),
        private val blocking: Set<String> = emptySet(),
        private val delayMs: Long = 0,
    ) : HfRepoFileSource {
        val requests = mutableListOf<String>()
        var inFlight = 0
        var maxInFlight = 0

        override suspend fun files(repoId: String): HfResult<List<HfRepoFile>> {
            requests += repoId
            inFlight += 1
            maxInFlight = maxOf(maxInFlight, inFlight)
            try {
                if (delayMs > 0) delay(delayMs)
                if (repoId in blocking) awaitCancellation()
                if (repoId in failing) return HfResult.Failure("network", retryable = true)
                if (repoId in blocked) return HfResult.Blocked("offline")
                namedFilesByRepo[repoId]?.let { return HfResult.Success(it) }
                val sizes = filesByRepo[repoId].orEmpty()
                return HfResult.Success(
                    sizes.mapIndexed { index, size ->
                        HfRepoFile(path = "m-$index.gguf", sizeBytes = size, sha256 = null)
                    },
                )
            } finally {
                inFlight -= 1
            }
        }
    }

    @Test
    fun `the plan is de-duplicated, ordered and capped`() {
        val prefetcher = HfRepoPrefetcher(FakeSource(), ::capacity)
        val plan = prefetcher.plan(
            listOf("a/one", "a/one", " ", "b/two", "c/three"),
            cap = 2,
        )
        assertEquals(listOf("a/one", "b/two"), plan)
    }

    @Test
    fun `a page spends at most the cap and never re-asks a settled repo`() = runBlocking {
        val source = FakeSource(filesByRepo = (1..20).associate { "org/m$it" to listOf(400L * mb) })
        val prefetcher = HfRepoPrefetcher(source, ::capacity)
        prefetcher.prefetch((1..20).map { "org/m$it" })
        assertEquals(HfRepoPrefetcher.DEFAULT_CAP, source.requests.size)
        assertEquals(HfHintState.READY, prefetcher.hintOf("org/m1").state)

        // A re-composition must not re-ask a repo this session already settled; it may only
        // spend its own cap on rows that have not been asked yet.
        prefetcher.prefetch((1..20).map { "org/m$it" })
        assertEquals(source.requests.size, source.requests.distinct().size)
        assertEquals(2 * HfRepoPrefetcher.DEFAULT_CAP, source.requests.size)
        assertEquals(HfHintState.PENDING, prefetcher.hintOf("org/m20").state)
    }

    @Test
    fun `at most two repo calls are in flight at once`() = runBlocking {
        val source = FakeSource(
            filesByRepo = (1..8).associate { "org/m$it" to listOf(400L * mb) },
            delayMs = 20,
        )
        HfRepoPrefetcher(source, ::capacity).prefetch((1..8).map { "org/m$it" })
        assertEquals(8, source.requests.size)
        assertTrue(
            "expected <= 2 in flight, saw " + source.maxInFlight,
            source.maxInFlight <= HfRepoPrefetcher.DEFAULT_CONCURRENCY,
        )
    }

    @Test
    fun `a hint uses the smallest GGUF the repo lists`() = runBlocking {
        val source = FakeSource(
            filesByRepo = mapOf(
                "org/fits" to listOf(3_200L * mb, 400L * mb),
                "org/huge" to listOf(3_200L * mb, 1_600L * mb),
            ),
        )
        val prefetcher = HfRepoPrefetcher(source, ::capacity)
        prefetcher.prefetch(listOf("org/fits", "org/huge"))
        assertEquals(HfFitHint.LIKELY_FIT, prefetcher.hintOf("org/fits").hint)
        assertEquals(HfFitHint.NO_FIT, prefetcher.hintOf("org/huge").hint)
    }

    @Test
    fun `a READY hint carries the smallest file's real size and its name label`() = runBlocking {
        val source = FakeSource(
            namedFilesByRepo = mapOf(
                "org/quantized" to listOf(
                    file("mmproj-model-f16.gguf", 100L),
                    file("model-Q8_0.gguf", 900L),
                    file("model-Q4_K_M.gguf", 500L),
                ),
            ),
        )
        val prefetcher = HfRepoPrefetcher(source, ::capacity)
        prefetcher.prefetch(listOf("org/quantized"))

        val hint = prefetcher.hintOf("org/quantized")
        assertEquals(HfHintState.READY, hint.state)
        assertEquals("the projector must not become the size fact", 500L * mb, hint.smallestBytes)
        assertEquals("the quantisation is the file-name label, not a measurement", "Q4_K_M", hint.quantization)
    }

    @Test
    fun `size facts stay null when the files do not carry them`() = runBlocking {
        val source = FakeSource(
            namedFilesByRepo = mapOf(
                // A plain name and a named file without a quantization token.
                "org/plain" to listOf(file("model.gguf", 400L)),
                // Only projectors: no runnable model, so no size claim either.
                "org/projector" to listOf(file("mmproj-model-f16.gguf", 100L)),
            ),
        )
        val prefetcher = HfRepoPrefetcher(source, ::capacity)
        prefetcher.prefetch(listOf("org/plain", "org/projector"))

        val plain = prefetcher.hintOf("org/plain")
        assertEquals(400L * mb, plain.smallestBytes)
        assertNull("an unlabelled file has no quantization to show", plain.quantization)

        val projector = prefetcher.hintOf("org/projector")
        assertEquals(HfHintState.READY, projector.state)
        assertNull(projector.smallestBytes)
        assertNull(projector.quantization)
        assertEquals(HfFitHint.UNKNOWN, projector.hint)
    }

    @Test
    fun `the hint judges the smallest runnable file, not a projector, a shard or a matrix`() = runBlocking {
        val source = FakeSource(
            namedFilesByRepo = mapOf(
                // A 100 MB projector would make this look usable by the old smallest-file rule;
                // the 2.5 GB model is the thing that has to run and it cannot.
                "org/vision" to listOf(
                    file("mmproj-model-f16.gguf", 100L),
                    file("model-f16.gguf", 2_500L),
                    file("model-00001-of-00004.gguf", 650L),
                ),
                // Only projectors, shards and an importance matrix: no single runnable model file.
                "org/shards" to listOf(
                    file("mmproj-model-f16.gguf", 100L),
                    file("model-00001-of-00004.gguf", 650L),
                    file("imatrix_unsloth.gguf", 50L),
                ),
                // The live U-26 case: a 27B repo whose smallest file is a matrix, not weights.
                "org/matrix" to listOf(
                    file("model-27b-Q4_0.gguf", 16_000L),
                    file("imatrix_unsloth.gguf", 50L),
                ),
            ),
        )
        val prefetcher = HfRepoPrefetcher(source, ::capacity)
        prefetcher.prefetch(listOf("org/vision", "org/shards", "org/matrix"))

        assertEquals(HfFitHint.NO_FIT, prefetcher.hintOf("org/vision").hint)
        assertEquals(HfHintState.READY, prefetcher.hintOf("org/vision").state)
        // Silent, not a third state: UNKNOWN renders nothing, like a row with no answer.
        assertEquals(HfFitHint.UNKNOWN, prefetcher.hintOf("org/shards").hint)
        // «قد يناسب» must never be built from an auxiliary file beside multi-GB weights.
        assertEquals(HfFitHint.NO_FIT, prefetcher.hintOf("org/matrix").hint)
        assertEquals(HfHintState.READY, prefetcher.hintOf("org/matrix").state)
    }

    @Test
    fun `a failed or blocked hint is silent and never retried in the session`() = runBlocking {
        val source = FakeSource(
            failing = setOf("org/fail"),
            blocked = setOf("org/blocked"),
        )
        val prefetcher = HfRepoPrefetcher(source, ::capacity)
        prefetcher.prefetch(listOf("org/fail", "org/blocked"))
        assertEquals(HfHintState.UNAVAILABLE, prefetcher.hintOf("org/fail").state)
        assertEquals(HfHintState.UNAVAILABLE, prefetcher.hintOf("org/blocked").state)
        assertNull(prefetcher.hintOf("org/fail").hint)

        prefetcher.prefetch(listOf("org/fail", "org/blocked"))
        assertEquals(2, source.requests.size)
    }

    @Test
    fun `leaving the page cancels the remaining requests and unsticks the rows`() = runBlocking {
        val source = FakeSource(blocking = setOf("org/slow"))
        val prefetcher = HfRepoPrefetcher(source, ::capacity, cap = 1, concurrency = 1)

        val completed = withTimeoutOrNull(300) {
            prefetcher.prefetch(listOf("org/slow"))
            true
        }

        assertNull("the prefetch must be cancellable", completed)
        assertEquals(HfHintState.UNAVAILABLE, prefetcher.hintOf("org/slow").state)
    }
}
