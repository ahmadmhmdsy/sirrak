package app.sirrak

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The direct-link rules are pure, so every refusal is tested without a socket: https only, a
 * `.litertlm` path only, no embedded credentials and no non-default port. These codes are what the
 * dialog localises, so a renamed code would be a copy change, not a cleanup.
 */
class EmbeddingSourceParserTest {

    @Test
    fun acceptsAnHttpsLitertlmLink() {
        val result = EmbeddingSourceParser.link(
            "https://huggingface.co/org/repo/resolve/main/model-740m.litertlm",
        )

        val ready = result as EmbeddingLinkResult.Ready
        assertEquals("model-740m.litertlm", ready.link.fileName)
        assertEquals("huggingface.co", ready.link.host)
    }

    @Test
    fun keepsAQueryStringInTheDownloadUrlButNotInTheFileName() {
        val result = EmbeddingSourceParser.link(
            "https://example.org/files/model.litertlm?download=1",
        )

        val ready = result as EmbeddingLinkResult.Ready
        assertEquals("model.litertlm", ready.link.fileName)
        assertTrue(ready.link.url.endsWith("?download=1"))
    }

    @Test
    fun acceptsAnUppercaseSuffix() {
        val result = EmbeddingSourceParser.link("https://example.org/Model.LITERTLM")
        assertTrue(result is EmbeddingLinkResult.Ready)
    }

    @Test
    fun rejectsHttp() {
        assertEquals(
            EmbeddingLinkResult.Rejected(EmbeddingSourceReasons.INVALID_LINK),
            EmbeddingSourceParser.link("http://example.org/model.litertlm"),
        )
    }

    @Test
    fun rejectsAZipBecauseTheEmbeddingStoreLoadsOneFile() {
        assertEquals(
            EmbeddingLinkResult.Rejected(EmbeddingSourceReasons.LINK_FORMAT),
            EmbeddingSourceParser.link("https://example.org/model.zip"),
        )
    }

    @Test
    fun rejectsEmbeddedCredentials() {
        assertEquals(
            EmbeddingLinkResult.Rejected(EmbeddingSourceReasons.INVALID_LINK),
            EmbeddingSourceParser.link("https://user:pass@example.org/model.litertlm"),
        )
    }

    @Test
    fun rejectsANonDefaultPort() {
        assertEquals(
            EmbeddingLinkResult.Rejected(EmbeddingSourceReasons.INVALID_LINK),
            EmbeddingSourceParser.link("https://example.org:8443/model.litertlm"),
        )
    }

    @Test
    fun rejectsEmptyAndOversizedInput() {
        assertEquals(
            EmbeddingLinkResult.Rejected(EmbeddingSourceReasons.EMPTY),
            EmbeddingSourceParser.link("   "),
        )
        assertEquals(
            EmbeddingLinkResult.Rejected(EmbeddingSourceReasons.INVALID_LINK),
            EmbeddingSourceParser.link("https://example.org/" + "a".repeat(2_100) + ".litertlm"),
        )
    }
}
