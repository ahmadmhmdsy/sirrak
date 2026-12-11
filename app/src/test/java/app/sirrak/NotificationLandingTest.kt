package app.sirrak

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * IX-F-10: a download result notification must land where its row lives. The routing table is pure,
 * so the destination, the segment and the key round-trip are proven without an Android Context.
 */
class NotificationLandingTest {

    @Test
    fun `a download result lands on the Library downloads segment`() {
        val landing = NotificationLanding.fromKey(NotificationLanding.LIBRARY_DOWNLOADS.key)
        assertEquals(NotificationLanding.LIBRARY_DOWNLOADS, landing)
        assertEquals("library", landing!!.destination)
        assertEquals(LibrarySegmentRequest.DOWNLOADS, landing.segment)
    }

    @Test
    fun `an absent or unknown landing is an ordinary open`() {
        assertNull(NotificationLanding.fromKey(null))
        assertNull(NotificationLanding.fromKey(""))
        assertNull(NotificationLanding.fromKey("library.media"))
        assertNull(NotificationLanding.fromKey("app.sirrak.extra.NOTIFICATION_LANDING"))
    }

    @Test
    fun `every landing key is unique and names a real destination`() {
        val keys = NotificationLanding.entries.map { it.key }
        assertEquals(keys.size, keys.toSet().size)
        keys.forEach { key -> assert(key.isNotBlank()) }
        NotificationLanding.entries.forEach { landing ->
            assertEquals("library", landing.destination)
            val segment = landing.segment
            assert(segment != null && segment in 0..2)
        }
    }
}
