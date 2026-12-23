package app.sirrak.feature.models

import app.sirrak.core.models.HfAccessPolicy
import app.sirrak.core.models.HfCallKind
import app.sirrak.core.models.HfClient
import app.sirrak.core.models.HfCodes
import app.sirrak.core.models.HfHttpResponse
import app.sirrak.core.models.HfSearchFilters
import app.sirrak.core.models.HfSearchLanguage
import app.sirrak.core.models.HfSearchSort
import app.sirrak.core.models.HfSearchTask
import app.sirrak.core.models.HfResourceKind
import app.sirrak.core.models.HfTransport
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The remembered search page's state machine, driven through the real [HfClient] over a fake
 * transport: debounce repetition, chip recipes, failure/blocked handling, cursor paging and the
 * offline recovery path. No socket opens, so the anonymous Hub budget is never spent.
 */
class HfSearchSessionTest {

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
        private val handler: suspend (String) -> HfHttpResponse,
    ) : HfTransport {
        val urls = mutableListOf<String>()
        override suspend fun get(url: String, authorization: String?): HfHttpResponse {
            urls += url
            return handler(url)
        }
    }

    private class Fixture(
        handler: suspend (String) -> HfHttpResponse,
    ) {
        val access = MutableAccess()
        val transport = FakeTransport(handler)
        val requests = mutableListOf<Pair<String, HfCallKind>>()
        val client = HfClient(transport, access) { url, kind -> requests += url to kind }
        val session = HfSearchSession(client)
    }

    private fun pageBody(vararg ids: String): String =
        ids.joinToString(",", "[", "]") {
            """{"id":"$it","downloads":10,"likes":1,"gated":false,"lastModified":"2026-12-01T00:00:00Z"}"""
        }

    private fun rows(session: HfSearchSession): List<String> = session.results.map { it.id }

    private fun link(next: String): Map<String, String> = mapOf("Link" to "<$next>; rel=\"next\"")

    private fun ok(body: String, headers: Map<String, String> = emptyMap()) =
        HfHttpResponse(status = 200, body = body, headers = headers)

    private val searched = "https://huggingface.co/api/models?search=qwen&filter=gguf&sort=downloads&direction=-1&limit=20"

    @Test
    fun `a blank query clears the remembered page without a call`() = runBlocking {
        val fixture = Fixture { ok(pageBody("org/a-GGUF")) }
        fixture.session.onQueryChange("qwen")

        fixture.session.onDebouncedQuery()
        assertEquals(listOf("org/a-GGUF"), rows(fixture.session))
        assertEquals(HfSearchPhase.LOADED, fixture.session.phase)

        fixture.session.onQueryChange("   ")
        fixture.session.onDebouncedQuery()

        assertTrue(fixture.session.results.isEmpty())
        assertNull(fixture.session.nextCursor)
        assertEquals(HfSearchPhase.IDLE, fixture.session.phase)
        assertNull(fixture.session.failure)
        assertNull(fixture.session.blockedReason)
        assertNull(fixture.session.pagingFailure)
        assertEquals("a blank field must not open the transport", 1, fixture.transport.urls.size)
    }

    @Test
    fun `a successful search trims the query and keeps the rows and next cursor`() = runBlocking {
        val next = "https://huggingface.co/api/models?search=qwen&limit=20&cursor=c1"
        val fixture = Fixture { ok(pageBody("org/a-GGUF", "org/b-GGUF"), link(next)) }
        fixture.session.onQueryChange("  qwen  ")

        fixture.session.onDebouncedQuery()

        assertEquals(listOf("org/a-GGUF", "org/b-GGUF"), rows(fixture.session))
        assertEquals(next, fixture.session.nextCursor)
        assertEquals(HfSearchPhase.LOADED, fixture.session.phase)
        assertNull(fixture.session.failure)
        assertNull(fixture.session.blockedReason)
        assertNull(fixture.session.pagingFailure)
        assertEquals(searched, fixture.transport.urls.single())
        assertEquals(listOf(searched to HfCallKind.SEARCH), fixture.requests)
        assertEquals("the field keeps what was typed", "  qwen  ", fixture.session.query)
    }

    @Test
    fun `the same debounced query is not repeated but an explicit retry is`() = runBlocking {
        var calls = 0
        val fixture = Fixture {
            calls++
            ok(pageBody("org/page-$calls-GGUF"))
        }
        fixture.session.onQueryChange("qwen")
        fixture.session.onDebouncedQuery()
        assertEquals(listOf("org/page-1-GGUF"), rows(fixture.session))

        fixture.session.onDebouncedQuery()
        fixture.session.onQueryChange("qwen")
        fixture.session.onDebouncedQuery()
        assertEquals("returning to the same query must not spend another call", 1, fixture.transport.urls.size)
        assertEquals(listOf("org/page-1-GGUF"), rows(fixture.session))

        fixture.session.retry()

        assertEquals(2, fixture.transport.urls.size)
        assertEquals(listOf("org/page-2-GGUF"), rows(fixture.session))
        assertEquals(HfSearchPhase.LOADED, fixture.session.phase)
    }

    @Test
    fun `changing a chip re-runs the same query with the new closed recipe`() = runBlocking {
        val fixture = Fixture { ok(pageBody("org/r-GGUF")) }
        fixture.session.onQueryChange("qwen")
        fixture.session.onDebouncedQuery()

        fixture.session.setKind(HfResourceKind.SPEECH_RECOGNITION)
        fixture.session.onDebouncedQuery()
        assertTrue(fixture.transport.urls[1].contains("filter=automatic-speech-recognition"))
        assertTrue(!fixture.transport.urls[1].contains("filter=gguf"))
        assertEquals(HfSearchTask.SPEECH_ALL, fixture.session.filters.task)
        assertEquals(listOf("org/r-GGUF"), rows(fixture.session))

        fixture.session.setTask(HfSearchTask.SPEECH_SHERPA)
        fixture.session.onDebouncedQuery()
        assertTrue(fixture.transport.urls[2].contains("filter=automatic-speech-recognition,sherpa-onnx"))

        fixture.session.setLanguage(HfSearchLanguage.ARABIC)
        fixture.session.onDebouncedQuery()
        assertTrue(fixture.transport.urls[3].contains("filter=automatic-speech-recognition,sherpa-onnx,ar"))

        fixture.session.setSort(HfSearchSort.LAST_MODIFIED)
        fixture.session.onDebouncedQuery()
        assertTrue(fixture.transport.urls[4].contains("sort=lastModified"))
        assertTrue(fixture.transport.urls[4].contains("direction=-1"))
        assertTrue(fixture.transport.urls[4].contains("limit=20"))

        fixture.session.resetChips()
        fixture.session.onDebouncedQuery()
        val resetUrl = fixture.transport.urls[5]
        assertTrue(resetUrl.contains("search=qwen"))
        assertTrue(resetUrl.contains("filter=automatic-speech-recognition&sort=downloads&direction=-1"))
        assertEquals(HfSearchTask.SPEECH_ALL, fixture.session.filters.task)
        assertNull(fixture.session.filters.language)
        assertEquals(6, fixture.transport.urls.size)
        fixture.session.onDebouncedQuery()
        assertEquals(
            "the reset recipe was already fetched, so a second debounce is free",
            6,
            fixture.transport.urls.size,
        )
    }

    @Test
    fun `a failed search drops stale rows and cursor and exposes the failure code for retry`() = runBlocking {
        var calls = 0
        val fixture = Fixture {
            calls++
            if (calls == 1) HfHttpResponse(status = 503, body = "busy")
            else ok(pageBody("org/a-GGUF"), link("https://huggingface.co/api/models?search=qwen&limit=20&cursor=c1"))
        }
        fixture.session.onQueryChange("qwen")

        fixture.session.onDebouncedQuery()

        assertEquals(HfSearchPhase.FAILED, fixture.session.phase)
        assertEquals(HfCodes.HTTP_ERROR, fixture.session.failure)
        assertTrue(fixture.session.results.isEmpty())
        assertNull(fixture.session.nextCursor)
        assertNull(fixture.session.blockedReason)
        assertNull(fixture.session.pagingFailure)

        fixture.session.retry()

        assertEquals(HfSearchPhase.LOADED, fixture.session.phase)
        assertNull(fixture.session.failure)
        assertEquals(listOf("org/a-GGUF"), rows(fixture.session))
        assertEquals("https://huggingface.co/api/models?search=qwen&limit=20&cursor=c1", fixture.session.nextCursor)
        assertEquals(2, fixture.transport.urls.size)
    }

    @Test
    fun `a rate-limited search surfaces the rate_limited code`() = runBlocking {
        val fixture = Fixture {
            HfHttpResponse(status = 429, body = "", headers = mapOf("Retry-After" to "30"))
        }
        fixture.session.onQueryChange("qwen")

        fixture.session.onDebouncedQuery()

        assertEquals(HfSearchPhase.FAILED, fixture.session.phase)
        assertEquals(HfCodes.RATE_LIMITED, fixture.session.failure)
        assertTrue(fixture.session.results.isEmpty())
    }

    @Test
    fun `a policy block surfaces its reason without a call and the offline retry recovers`() = runBlocking {
        val fixture = Fixture { ok(pageBody("org/a-GGUF")) }
        fixture.access.blocked = "offline_mode"
        fixture.session.onQueryChange("qwen")

        fixture.session.onDebouncedQuery()

        assertEquals(HfSearchPhase.BLOCKED, fixture.session.phase)
        assertEquals("offline_mode", fixture.session.blockedReason)
        assertNull(fixture.session.failure)
        assertTrue(fixture.session.results.isEmpty())
        assertNull(fixture.session.nextCursor)
        assertTrue("a blocked search must not open the transport", fixture.transport.urls.isEmpty())
        assertTrue("search never asks the metered prompt", fixture.access.confirmations.isEmpty())

        fixture.access.blocked = null
        fixture.session.retryAfterOffline()

        assertEquals(HfSearchPhase.LOADED, fixture.session.phase)
        assertNull(fixture.session.blockedReason)
        assertEquals(listOf("org/a-GGUF"), rows(fixture.session))
        assertEquals(1, fixture.transport.urls.size)

        fixture.session.onQueryChange(" ")
        fixture.session.retryAfterOffline()
        assertEquals(HfSearchPhase.IDLE, fixture.session.phase)
        assertTrue(fixture.session.results.isEmpty())
        assertEquals("a blank offline retry must not call", 1, fixture.transport.urls.size)
    }

    @Test
    fun `loadMore appends the next page, advances the cursor, and stops queueing once complete`() = runBlocking {
        val c1 = "https://huggingface.co/api/models?search=qwen&limit=20&cursor=c1"
        val c2 = "https://huggingface.co/api/models?search=qwen&limit=20&cursor=c2"
        val fixture = Fixture { url ->
            when {
                url.contains("cursor=c1") -> ok(pageBody("org/b-GGUF"), link(c2))
                url.contains("cursor=c2") -> ok(pageBody("org/c-GGUF"))
                else -> ok(pageBody("org/a-GGUF"), link(c1))
            }
        }
        fixture.session.onQueryChange("qwen")
        fixture.session.onDebouncedQuery()
        assertEquals(listOf("org/a-GGUF"), rows(fixture.session))

        fixture.session.loadMore()

        assertEquals(listOf("org/a-GGUF", "org/b-GGUF"), rows(fixture.session))
        assertEquals(c2, fixture.session.nextCursor)
        assertEquals(HfSearchPhase.LOADED, fixture.session.phase)
        assertNull(fixture.session.pagingFailure)

        fixture.session.loadMore()

        assertEquals(listOf("org/a-GGUF", "org/b-GGUF", "org/c-GGUF"), rows(fixture.session))
        assertNull(fixture.session.nextCursor)
        assertEquals(HfSearchPhase.LOADED, fixture.session.phase)

        fixture.session.loadMore()
        assertEquals("no cursor means no page call", 3, fixture.transport.urls.size)
        assertEquals(listOf(c1, c2), fixture.transport.urls.drop(1))
    }

    @Test
    fun `loadMore does nothing before a page exists or after a chip changed the recipe`() = runBlocking {
        val c1 = "https://huggingface.co/api/models?search=qwen&limit=20&cursor=c1"
        val fixture = Fixture { url ->
            if (url.contains("cursor=c1")) ok(pageBody("org/b-GGUF"))
            else ok(pageBody("org/a-GGUF"), link(c1))
        }
        fixture.session.onQueryChange("qwen")

        fixture.session.loadMore()
        assertEquals("nothing to page before the first search", 0, fixture.transport.urls.size)
        assertEquals(HfSearchPhase.IDLE, fixture.session.phase)

        fixture.session.onDebouncedQuery()
        fixture.session.setSort(HfSearchSort.LIKES)
        fixture.session.loadMore()

        assertEquals("an old cursor must not append to a new recipe", 1, fixture.transport.urls.size)
        assertEquals(listOf("org/a-GGUF"), rows(fixture.session))
        assertEquals(HfSearchPhase.LOADED, fixture.session.phase)
        assertEquals(c1, fixture.session.nextCursor)
    }

    @Test
    fun `a failed next page keeps the rows and cursor and reports the paging failure`() = runBlocking {
        val c1 = "https://huggingface.co/api/models?search=qwen&limit=20&cursor=c1"
        var pageCalls = 0
        val fixture = Fixture { url ->
            if (url.contains("cursor=c1")) {
                pageCalls++
                if (pageCalls == 1) HfHttpResponse(status = 500, body = "boom")
                else ok(pageBody("org/b-GGUF"))
            } else {
                ok(pageBody("org/a-GGUF"), link(c1))
            }
        }
        fixture.session.onQueryChange("qwen")
        fixture.session.onDebouncedQuery()

        fixture.session.loadMore()

        assertEquals(listOf("org/a-GGUF"), rows(fixture.session))
        assertEquals(c1, fixture.session.nextCursor)
        assertEquals(HfCodes.HTTP_ERROR, fixture.session.pagingFailure)
        assertEquals(HfSearchPhase.LOADED, fixture.session.phase)
        assertNull(fixture.session.failure)

        fixture.session.loadMore()

        assertEquals(listOf("org/a-GGUF", "org/b-GGUF"), rows(fixture.session))
        assertNull(fixture.session.nextCursor)
        assertNull(fixture.session.pagingFailure)
        assertEquals(HfSearchPhase.LOADED, fixture.session.phase)
    }

    @Test
    fun `a policy block during paging is a paging failure and keeps the current page`() = runBlocking {
        val c1 = "https://huggingface.co/api/models?search=qwen&limit=20&cursor=c1"
        val fixture = Fixture { ok(pageBody("org/a-GGUF"), link(c1)) }
        fixture.session.onQueryChange("qwen")
        fixture.session.onDebouncedQuery()
        fixture.access.blocked = "offline_mode"

        fixture.session.loadMore()

        assertEquals(listOf("org/a-GGUF"), rows(fixture.session))
        assertEquals(c1, fixture.session.nextCursor)
        assertEquals("a blocked page reports the client's blocked code", "blocked:offline_mode", fixture.session.pagingFailure)
        assertEquals(HfSearchPhase.LOADED, fixture.session.phase)
        assertEquals("a blocked page call must not open the transport", 1, fixture.transport.urls.size)
    }

    @Test
    fun `search filters start at the shipped GGUF recipe and know when a chip is active`() {
        val session = HfSearchSession(HfClient(FakeTransport { ok("[]") }, MutableAccess()))

        assertEquals(HfSearchFilters(), session.filters)
        assertTrue(!session.filters.hasActiveChips)
        assertEquals(HfSearchPhase.IDLE, session.phase)
        assertEquals("", session.query)
        assertTrue(session.results.isEmpty())
    }
}
