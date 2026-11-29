package app.sirrak

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * C4 row 6 (docs/50 §7.3): the «another download is running» sentence is a statement about the queue,
 * so it must disappear with the queue state it names instead of staying until the next request. The
 * rendering is covered by the emulator journey; the rule itself is plain Kotlin and is proven here.
 */
class QueuedDownloadNoticeTest {

    private val sentence = "another download is running"

    @Test
    fun `the sentence stays while the transfer it named is still the active one`() {
        val notice = QueuedDownloadNotice()
        notice.show(sentence, activeTaskId = "task-a")

        val cleared = notice.onQueueChanged(activeTaskId = "task-a", queuedCount = 1)

        assertFalse("the described condition is still true, so nothing may clear yet", cleared)
        assertEquals(sentence, notice.message)
    }

    @Test
    fun `the automatic hand-off starting retires the sentence`() {
        val notice = QueuedDownloadNotice()
        notice.show(sentence, activeTaskId = "task-a")

        val cleared = notice.onQueueChanged(activeTaskId = "task-b", queuedCount = 0)

        assertTrue("a new active transfer means the queued request started", cleared)
        assertNull(notice.message)
    }

    @Test
    fun `an idle queue retires the sentence`() {
        val notice = QueuedDownloadNotice()
        notice.show(sentence, activeTaskId = "task-a")

        val cleared = notice.onQueueChanged(activeTaskId = null, queuedCount = 0)

        assertTrue("nothing is running and nothing is waiting, so the sentence is stale", cleared)
        assertNull(notice.message)
    }

    @Test
    fun `the timer used to bound how long it stays on screen can clear it`() {
        val notice = QueuedDownloadNotice()
        notice.show(sentence, activeTaskId = "task-a")

        notice.clear()

        assertNull(notice.message)
        assertFalse(notice.onQueueChanged(activeTaskId = null, queuedCount = 0))
    }

    @Test
    fun `a second queued request re-arms the sentence against the new active transfer`() {
        val notice = QueuedDownloadNotice()
        notice.show(sentence, activeTaskId = "task-a")
        notice.show(sentence, activeTaskId = "task-b")

        assertFalse(notice.onQueueChanged(activeTaskId = "task-b", queuedCount = 2))
        assertEquals(sentence, notice.message)
    }

    @Test
    fun `an empty notice never reports a clear`() {
        val notice = QueuedDownloadNotice()

        assertFalse(notice.onQueueChanged(activeTaskId = null, queuedCount = 0))
        assertNull(notice.message)
    }
}
