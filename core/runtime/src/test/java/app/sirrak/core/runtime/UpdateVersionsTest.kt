package app.sirrak.core.runtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateVersionsTest {

    @Test
    fun numericCoreAcceptsTagsAndPlainVersions() {
        assertEquals("2.4.0", UpdateVersions.core("v2.4.0"))
        assertEquals("2.4.0", UpdateVersions.core("2.4.0"))
        assertEquals("2.4.0", UpdateVersions.core("V2.4.0"))
        assertEquals("2.4.0", UpdateVersions.core("v2.4.0-rc1"))
        assertEquals("2.4.0", UpdateVersions.core("2.4.0+20261212"))
        assertNull(UpdateVersions.core("latest"))
        assertNull(UpdateVersions.core("v"))
        assertNull(UpdateVersions.core("2.x.0"))
    }

    @Test
    fun newerPatchMinorAndMajorAreDetected() {
        assertTrue(UpdateVersions.isNewer("2.3.1", "2.3.0"))
        assertTrue(UpdateVersions.isNewer("2.4.0", "2.3.9"))
        assertTrue(UpdateVersions.isNewer("3.0.0", "2.99.99"))
        assertTrue(UpdateVersions.isNewer("v2.4.0", "2.3.0"))
    }

    @Test
    fun sameAndOlderVersionsAreNotAnnounced() {
        assertFalse(UpdateVersions.isNewer("2.3.0", "2.3.0"))
        assertFalse(UpdateVersions.isNewer("2.2.9", "2.3.0"))
        assertFalse(UpdateVersions.isNewer("v2.3.0", "2.3.0"))
    }

    @Test
    fun differentComponentCountsCompareByValue() {
        assertTrue(UpdateVersions.isNewer("2.4", "2.3.9"))
        assertFalse(UpdateVersions.isNewer("2.3", "2.3.0"))
        assertTrue(UpdateVersions.isNewer("2.3.0.1", "2.3.0"))
    }

    @Test
    fun unparsableValuesNeverCountAsNewer() {
        assertFalse(UpdateVersions.isNewer("", "2.3.0"))
        assertFalse(UpdateVersions.isNewer("latest", "2.3.0"))
        assertFalse(UpdateVersions.isNewer("2.4.0", "not-a-version"))
    }
}
