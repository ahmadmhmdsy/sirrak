package app.sirrak

import app.sirrak.core.runtime.AppConfigLoader
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * docs/58 W1: the endpoint registry in app.json is the only source of the network claim set.
 * This test fails three ways when an endpoint is added, removed or changed without regenerating
 * the committed claim set and updating the public copy -- that is the point of the package.
 */
class ClaimDivergenceTest {

    private val repositoryRoot = File("..")
    private val configText = File("src/main/assets/config/app.json").readText()
    private val config = AppConfigLoader.parse(configText)
    private val claims = Json.parseToJsonElement(
        File(repositoryRoot, "store/claims/endpoints.json").readText(),
    ).jsonObject

    private val countWords = mapOf(1 to "one", 2 to "two", 3 to "three", 4 to "four", 5 to "five", 6 to "six")
    private val countWordsAr = mapOf(1 to "واحدة", 2 to "اثنتان", 3 to "ثلاث", 4 to "أربع", 5 to "خمس", 6 to "ست")

    @Test
    fun committedClaimSetMatchesTheShippedEndpointRegistry() {
        val endpoints = config.privacy.endpoints
        assertEquals("endpointCount", endpoints.size, claims["endpointCount"]!!.jsonPrimitive.int)
        val rows = claims["endpoints"]!!.jsonArray
        assertEquals(endpoints.size, rows.size)
        endpoints.forEachIndexed { index, endpoint ->
            val row = rows[index].jsonObject
            assertEquals(endpoint.id, row["id"]!!.jsonPrimitive.content)
            assertEquals(endpoint.host, row["host"]!!.jsonPrimitive.content)
            assertEquals(endpoint.purpose, row["purpose"]!!.jsonPrimitive.content)
            assertEquals(endpoint.whenUsed, row["whenUsed"]!!.jsonPrimitive.content)
            assertEquals(endpoint.userInitiated, row["userInitiated"]!!.jsonPrimitive.boolean)
        }
    }

    @Test
    fun generatedMarkdownNamesEveryEndpoint() {
        val markdown = File(repositoryRoot, "store/claims/endpoints.md").readText()
        val n = config.privacy.endpoints.size
        val mixed = config.privacy.endpoints.any { !it.userInitiated }
        if (mixed) {
            assertTrue(markdown.contains("declares $n kinds of network request"))
        } else {
            assertTrue(markdown.contains("exactly $n kind(s)"))
        }
        config.privacy.endpoints.forEach { endpoint ->
            assertTrue("missing ${endpoint.id} in claims markdown", markdown.contains("| ${endpoint.id} |"))
            assertTrue("missing ${endpoint.host} in claims markdown", markdown.contains(endpoint.host))
        }
    }

    @Test
    fun publicCopyStatesTheSameEndpointCount() {
        val n = config.privacy.endpoints.size
        val word = countWords[n] ?: error("add the word for $n endpoints to this test")
        val policies = File(repositoryRoot, "website/content/policies.json").readText()
        assertTrue(
            "website policy no longer says 'Network features are $word'",
            policies.contains("Network features are $word"),
        )
        assertTrue(
            "website policy no longer says the Arabic count for $n endpoints",
            policies.contains("الميزات الشبكية " + (countWordsAr[n] ?: error("missing Arabic word"))),
        )
    }

    @Test
    fun dataSafetyAnswersUseTheSameEndpointCountAndHosts() {
        val n = config.privacy.endpoints.size
        val word = countWords[n] ?: error("add the word for $n endpoints to this test")
        val dataSafety = File(repositoryRoot, "store/play/data-safety.md").readText()
        assertTrue(
            "store data-safety no longer says '$word network features'",
            dataSafety.contains("$word network features"),
        )
        config.privacy.endpoints.map { it.host }.distinct().forEach { host ->
            assertTrue("host $host missing from store data-safety answers", dataSafety.contains(host))
        }
    }
}
