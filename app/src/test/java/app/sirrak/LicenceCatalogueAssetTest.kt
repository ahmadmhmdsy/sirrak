package app.sirrak

import app.sirrak.core.models.CatalogueJson
import app.sirrak.core.runtime.LicenceClass
import app.sirrak.core.runtime.LicenceRegistry
import app.sirrak.core.runtime.LicenceRules
import java.io.File
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * T-002: the catalogue selects models, so every selected licence id must have a registry row and the
 * release scan must pass for those ids. This is the cross-asset test that a per-file parser cannot do.
 */
class LicenceCatalogueAssetTest {

    private val registryFile = File("src/main/assets/config/licences.json")
    private val catalogueFile = File("src/main/assets/catalog/models_catalogue.json")

    private val json = Json { ignoreUnknownKeys = false }

    private fun registry(): LicenceRegistry {
        assertTrue("missing asset ${registryFile.absolutePath}", registryFile.isFile)
        return json.decodeFromString<LicenceRegistry>(registryFile.readText())
    }

    private fun catalogueLicenceIds(): List<String> {
        assertTrue("missing asset ${catalogueFile.absolutePath}", catalogueFile.isFile)
        val catalogue = CatalogueJson.parse(catalogueFile.readText()).getOrThrow()
        assertEquals(emptyList<String>(), CatalogueJson.validationErrors(catalogue))
        return catalogue.models.map { it.licenceId }
    }

    @Test
    fun everyCatalogueEntryNamesARegistryLicence() {
        val registry = registry()
        val ids = catalogueLicenceIds()
        assertTrue("the catalogue should select at least one model", ids.isNotEmpty())
        assertEquals(emptyList<String>(), LicenceRules.catalogueProblems(registry, ids))
    }

    @Test
    fun shippedRegistryPassesTheReleaseLicenceGate() {
        val registry = registry()
        val problems = LicenceRules.releaseProblems(registry, catalogueLicenceIds().toSet())
        assertEquals(problems.toString(), emptyList<String>(), problems)
    }

    @Test
    fun everyCatalogueLicenceIdIsAnExternalModelRow() {
        val registry = registry()
        val byId = registry.entries.associateBy { it.id }
        catalogueLicenceIds().forEach { id ->
            val entry = byId[id] ?: error("catalogue licenceId '$id' has no registry row")
            assertEquals("catalogue licenceId '$id' must be a model row", "model", entry.kind)
            assertFalse("catalogue licenceId '$id' must not be bundled", entry.bundled)
            assertTrue("catalogue licenceId '$id' needs an https licence URL", entry.licenceUrl.startsWith("https://"))
        }
    }

    @Test
    fun catalogueLicenceTextMatchesTheRegistryRow() {
        val registry = registry()
        val byId = registry.entries.associateBy { it.id }
        val models = CatalogueJson.parse(catalogueFile.readText()).getOrThrow().models
        models.forEach { model ->
            val entry = byId.getValue(model.licenceId)
            assertEquals(
                "catalogue licence text for ${model.id} must agree with its registry row",
                normalized(entry.licence),
                normalized(model.licence),
            )
            assertFalse(
                "catalogue model ${model.id} carries a release-banned class",
                LicenceClass.fromId(entry.licenceClass)!!.bannedInRelease,
            )
        }
    }

    private fun normalized(value: String): String = value.lowercase().filter { it.isLetterOrDigit() }
}
