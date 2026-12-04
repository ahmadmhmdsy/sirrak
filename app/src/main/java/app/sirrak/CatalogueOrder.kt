package app.sirrak

import app.sirrak.core.models.CatalogueEntry
import app.sirrak.core.models.DeviceCapacity
import app.sirrak.core.models.DeviceProfile
import app.sirrak.core.models.FitStatus
import app.sirrak.core.models.FitVerdict
import app.sirrak.core.models.ModelCatalogue
import app.sirrak.core.models.ModelFitEngine
import app.sirrak.core.models.ModelRecommender

/**
 * What the Library's Models segment should show, in order, for the device in front of the user.
 *
 * AC-5/M4: the segment used to open with the first catalogue entry, which on a phone that cannot run
 * it was a 1.1 GB "won't run" card above every model that works. The order is now: the recommender's
 * choice when its own fit verdict permits it, then the remaining entries in catalogue order, and the
 * entries this device cannot run last. The recommender still owns *which* model is preferred (the
 * catalogue order is the product decision); this function only refuses to put a blocked model above a
 * usable one. [verdicts] is returned with the order so the cards, the chip and the test all judge from
 * the same arithmetic.
 */
internal data class DeviceCatalogueOrder(
    val entries: List<CatalogueEntry>,
    val recommendedId: String?,
    val verdicts: Map<String, FitVerdict>,
)

/** The one fit verdict the Library and the test share; the requested context is the shipped default. */
internal fun catalogueVerdict(
    entry: CatalogueEntry,
    fitEngine: ModelFitEngine,
    capacity: DeviceCapacity,
): FitVerdict = fitEngine.evaluate(
    fileBytes = entry.sizeBytes,
    architecture = entry.fitArchitecture(),
    requestedContext = ModelFitEngine.DEFAULT_CONTEXT,
    capacity = capacity,
)

/**
 * Buckets the catalogue for this device: the recommended entry that fits first, then the other
 * entries that are not predicted to fail, then the "won't run" entries. A recommendation whose fit
 * verdict says WONT_RUN is replaced by the first entry in catalogue order that is not blocked, so the
 * card the user is told to start with is never one the card itself says cannot run.
 */
internal fun fitFirstCatalogue(
    entries: List<CatalogueEntry>,
    capacity: DeviceCapacity,
    fitEngine: ModelFitEngine = ModelFitEngine(),
    profile: DeviceProfile = DeviceProfile(
        totalRamMb = capacity.totalRamMb,
        availableStorageBytes = capacity.availableStorageBytes,
        sdkInt = capacity.sdkInt,
        abis = capacity.abis,
    ),
): DeviceCatalogueOrder {
    if (entries.isEmpty()) return DeviceCatalogueOrder(emptyList(), null, emptyMap())
    val verdicts = entries.associate { entry -> entry.id to catalogueVerdict(entry, fitEngine, capacity) }
    val blocked = { entry: CatalogueEntry -> verdicts.getValue(entry.id).status == FitStatus.WONT_RUN }
    val recommended = ModelRecommender.recommend(ModelCatalogue(models = entries), profile).entry
    val chosen = recommended?.takeIf { !blocked(it) } ?: entries.firstOrNull { !blocked(it) }
    val ordered = buildList {
        chosen?.let { add(it) }
        entries.forEach { entry -> if (entry.id != chosen?.id && !blocked(entry)) add(entry) }
        entries.forEach { entry -> if (blocked(entry)) add(entry) }
    }
    return DeviceCatalogueOrder(ordered, chosen?.id, verdicts)
}
