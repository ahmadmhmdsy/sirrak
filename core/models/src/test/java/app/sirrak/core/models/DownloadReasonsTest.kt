package app.sirrak.core.models

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The typed reason mapping is what makes a failed row name the real server answer (P0-7). These are
 * plain assertions so a future transport or status change cannot silently collapse back to "network".
 */
class DownloadReasonsTest {

    @Test
    fun mapsEachRefusalToTheNarrowestStableCode() {
        assertEquals(DownloadReasons.HTTP_AUTH, DownloadReasons.http(401))
        assertEquals(DownloadReasons.HTTP_AUTH, DownloadReasons.http(403))
        assertEquals(DownloadReasons.HTTP_NOT_FOUND, DownloadReasons.http(404))
        assertEquals(DownloadReasons.HTTP_NOT_FOUND, DownloadReasons.http(410))
        assertEquals(DownloadReasons.HTTP_RATE_LIMITED, DownloadReasons.http(408))
        assertEquals(DownloadReasons.HTTP_RATE_LIMITED, DownloadReasons.http(429))
        assertEquals(DownloadReasons.HTTP_SERVER, DownloadReasons.http(500))
        assertEquals(DownloadReasons.HTTP_SERVER, DownloadReasons.http(503))
        assertEquals(DownloadReasons.HTTP, DownloadReasons.http(418))
        assertEquals(DownloadReasons.HTTP, DownloadReasons.http(0))
    }

    @Test
    fun keepsTheStatusOnTheTypedException() {
        val error = DownloadHttpException(429, "https://huggingface.co/org/repo/resolve/main/file.gguf")
        assertEquals(429, error.status)
        assertEquals("https://huggingface.co/org/repo/resolve/main/file.gguf", error.url)
    }

    @Test
    fun failsWithTheHonestOnDiskByteCount() {
        // P1-15: the downloader deleted the .part file before reporting the failure, so the row must
        // be able to carry 0 even though the queue used to keep the old ~100% figure.
        val queue = DownloadQueue(InMemoryStore())
        queue.enqueue(
            DownloadTask(
                id = "a",
                entryId = "a",
                displayName = "A",
                repo = "org/a",
                fileName = "a.gguf",
                sizeBytes = 100L,
                createdAt = 1L,
                updatedAt = 1L,
            ),
        )
        assertEquals(true, queue.start("a"))
        assertEquals(true, queue.fail("a", DownloadReasons.CHECKSUM, downloadedBytes = 0L))
        assertEquals(0L, queue.tasks().first().downloadedBytes)
    }

    private class InMemoryStore : QueueStore {
        private var text: String? = null

        override fun read(): String? = text

        override fun write(text: String) {
            this.text = text
        }
    }
}
