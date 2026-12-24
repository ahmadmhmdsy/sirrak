package app.sirrak

import app.sirrak.core.models.CatalogueEntry
import app.sirrak.core.models.CatalogueJson
import app.sirrak.core.models.DeviceCapacity
import app.sirrak.core.models.FitStatus
import app.sirrak.core.models.ModelFitEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * AC-5/M4: on a phone whose usable RAM budget is 795 MB, the Models segment must not open on the
 * 1.1 GB "won't run" card. The fixture is fixed (not the live probe, which drifts between 795 and
 * 883 MB) so the order cannot flip between runs.
 */
class CatalogueOrderTest {

    /** totalRam 2048, available 995, watermark 100 → usableRamMb = 795 exactly. */
    private val capacity = DeviceCapacity(
        totalRamMb = 2_048,
        availableRamMb = 995,
        memoryThresholdMb = 100,
        isLowRamDevice = false,
        availableStorageBytes = 8L * 1024 * 1024 * 1024,
        sdkInt = 34,
        abis = listOf("arm64-v8a"),
    )

    private val fitEngine = ModelFitEngine()

    @Test
    fun `every shipped digest is read from a pinned commit and never from a moving branch`() {
        val commit = Regex("[0-9a-f]{40}")
        catalogue().models.forEach { entry ->
            if (entry.sha256 != null) assertTrue(entry.id, commit.matches(entry.revision))
            entry.visionProjector?.let { projector ->
                if (projector.sha256 != null) assertTrue(entry.id + " projector", commit.matches(projector.revision))
            }
        }
    }

    @Test
    fun `the fixture really is the 795 MB budget the change brief names`() {
        assertEquals(795, capacity.usableRamMb)
    }

    @Test
    fun `the catalogue opens on the runnable model and no blocked card precedes it`() {
        val order = fitFirstCatalogue(catalogue().models, capacity, fitEngine)

        assertEquals("lfm2.5-350m-instruct-q4_k_m", order.recommendedId)
        assertEquals(order.recommendedId, order.entries.first().id)
        // The curated LFM entry now carries the kv-heads its GGUF header declares per layer (the
        // largest value, 8), so the verdict is measured rather than unknown: it still opens the
        // catalogue because it fits the 795 MB budget.
        assertEquals(FitStatus.RUNS, order.verdicts.getValue(order.entries.first().id).status)

        // The 1.1 GB Qwen is on the device's blocked list, and it cannot appear before a runnable card.
        assertEquals(
            FitStatus.WONT_RUN,
            order.verdicts.getValue("qwen2.5-1.5b-instruct-q4_k_m").status,
        )
        assertEquals(4, order.entries.indexOfFirst {
            order.verdicts.getValue(it.id).status == FitStatus.WONT_RUN
        })
        assertTrue(
            "every non-blocked entry must come before the first blocked one",
            order.entries.take(4).none { order.verdicts.getValue(it.id).status == FitStatus.WONT_RUN },
        )
        // The other entries keep catalogue order among themselves.
        assertEquals(
            listOf(
                "qwen2.5-0.5b-instruct-q4_k_m",
                "smolvlm-500m-instruct-q8_0",
                // The curated 28M entry is runnable on this budget and appended last, so it lands
                // after the other runnable cards and before the blocked one.
                "arabic-char-chat-28m-q8_0",
                "qwen2.5-1.5b-instruct-q4_k_m",
            ),
            order.entries.drop(1).map { it.id },
        )
    }

    @Test
    fun `a recommendation the fit engine blocks yields to the first runnable entry`() {
        // The recommender prefers catalogue order and RAM floors, not the fit engine's arithmetic;
        // this entry passes the RAM floor but its footprint cannot fit the 795 MB budget.
        val tooLarge = entry("too-large", sizeBytes = 1_000L * 1024 * 1024, minRamMb = 2_048)
        val runnable = entry("runnable", sizeBytes = 200L * 1024 * 1024, minRamMb = 2_048)
        val order = fitFirstCatalogue(listOf(tooLarge, runnable), capacity, fitEngine)

        assertEquals(FitStatus.WONT_RUN, order.verdicts.getValue("too-large").status)
        assertEquals("runnable", order.recommendedId)
        assertEquals(listOf("runnable", "too-large"), order.entries.map { it.id })
    }

    @Test
    fun `an empty catalogue produces an empty order`() {
        val order = fitFirstCatalogue(emptyList(), capacity, fitEngine)
        assertTrue(order.entries.isEmpty())
        assertEquals(null, order.recommendedId)
    }

    private fun entry(id: String, sizeBytes: Long, minRamMb: Int): CatalogueEntry = CatalogueEntry(
        id = id,
        displayName = id,
        repo = "org/$id-GGUF",
        fileName = "$id.gguf",
        sizeBytes = sizeBytes,
        ramMb = 500,
        minRamMb = minRamMb,
    )

    private fun catalogue(): app.sirrak.core.models.ModelCatalogue {
        val candidates = listOf(
            File("src/main/assets/catalog/models_catalogue.json"),
            File("app/src/main/assets/catalog/models_catalogue.json"),
        )
        val file = candidates.firstOrNull { it.isFile }
            ?: throw AssertionError("catalogue asset not found from ${File(".").absolutePath}")
        return CatalogueJson.parse(file.readText()).getOrThrow()
    }
    @Test
    fun `the fit-first order holds across device classes`() {
        // docs/58 W6 fit-first audit: the property is asserted for every plausible budget, not just
        // the one screenshot device, so a future catalogue edit cannot put a blocked card first.
        listOf(2_048, 3_072, 4_096, 6_144, 8_192).forEach { totalMb ->
            val device = capacity.copy(
                totalRamMb = totalMb,
                availableRamMb = totalMb * 3 / 4,
                availableStorageBytes = 64L * 1024 * 1024 * 1024,
            )
            val order = fitFirstCatalogue(catalogue().models, device, fitEngine)
            val statuses = order.entries.map { order.verdicts.getValue(it.id).status }
            val firstBlocked = statuses.indexOfFirst { it == FitStatus.WONT_RUN }
            if (firstBlocked >= 0) {
                assertTrue(
                    totalMb.toString() + " MB: a blocked card precedes a usable one",
                    statuses.drop(firstBlocked).all { it == FitStatus.WONT_RUN },
                )
            }
            order.recommendedId?.let { id ->
                assertTrue(
                    totalMb.toString() + " MB: the recommended card is blocked",
                    order.verdicts.getValue(id).status != FitStatus.WONT_RUN,
                )
            }
        }
    }
}