package app.sirrak

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 2.2.1: the Library segment request must survive until the Library composes, then clear. */
class LibrarySegmentRequestTest {

    @Test
    fun `take is one-shot`() {
        val request = LibrarySegmentRequest()
        assertNull(request.take())
        request.open(LibrarySegmentRequest.DOWNLOADS)
        assertEquals(1, request.take())
        assertNull(request.take())
    }

    @Test
    fun `the newest request wins`() {
        val request = LibrarySegmentRequest()
        request.open(LibrarySegmentRequest.DOWNLOADS)
        request.open(LibrarySegmentRequest.MEDIA)
        assertEquals(2, request.take())
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects an unknown segment`() {
        LibrarySegmentRequest().open(3)
    }
}
