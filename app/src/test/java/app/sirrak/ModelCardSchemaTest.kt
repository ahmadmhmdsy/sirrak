package app.sirrak

import app.sirrak.core.models.CatalogueJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * docs/58 W2 acceptance: every catalogue row carries the facts the model card promises — a declared
 * licence and its source, quantization, context and languages — and the shipped asset still parses
 * through the production validator. A row that fails this test would put an unlicensed model behind
 * a licence claim on the card.
 */
class ModelCardSchemaTest {

    private fun catalogueJson(): String {
        val candidates = listOf(
            File("src/main/assets/catalog/models_catalogue.json"),
            File("app/src/main/assets/catalog/models_catalogue.json"),
        )
        val file = candidates.firstOrNull { it.isFile }
            ?: throw AssertionError("catalogue asset not found from " + File(".").absolutePath)
        return file.readText()
    }

    @Test
    fun `the shipped catalogue passes the production schema`() {
        val catalogue = CatalogueJson.parse(catalogueJson()).getOrThrow()
        assertTrue("the catalogue must not be empty", catalogue.models.isNotEmpty())
        assertEquals(emptyList<String>(), CatalogueJson.validationErrors(catalogue))
    }

    @Test
    fun `every catalogue row declares licence, source, quantization, context and languages`() {
        val catalogue = CatalogueJson.parse(catalogueJson()).getOrThrow()
        catalogue.models.forEach { entry ->
            assertTrue(entry.id + ": licence must be declared", entry.licence.isNotBlank())
            val licenceUrl = entry.licenceUrl.orEmpty()
            assertTrue(entry.id + ": licence source must be an https URL", licenceUrl.startsWith("https://"))
            assertTrue(entry.id + ": quantization must be declared", entry.quantization.isNotBlank())
            assertTrue(entry.id + ": context tokens must be positive", entry.contextTokens > 0)
            assertTrue(entry.id + ": languages must be declared", entry.languages.isNotEmpty())
            assertTrue(entry.id + ": repository must be declared", entry.repo.isNotBlank())
            assertTrue(entry.id + ": download size must be positive", entry.sizeBytes > 0L)
        }
    }
}
