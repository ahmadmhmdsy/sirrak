package app.sirrak.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the EXIF orientation mapping the viewer and thumbnail share. These are the cases the pre-fix
 * baseline got wrong for a camera photo: orientation 6 must rotate, not be shown sideways.
 */
class MediaImageDecoderTest {

    @Test
    fun normalIsIdentity() {
        val transform = ExifOrientation.transformFor(1)
        assertEquals(0, transform.rotationDegrees)
        assertFalse(transform.flipHorizontal)
        assertFalse(transform.flipVertical)
        assertTrue(transform.isIdentity)
    }

    @Test
    fun rotatesForOrientationsThreeSixAndEight() {
        assertEquals(180, ExifOrientation.transformFor(3).rotationDegrees)
        assertEquals(90, ExifOrientation.transformFor(6).rotationDegrees)
        assertEquals(270, ExifOrientation.transformFor(8).rotationDegrees)
        assertFalse(ExifOrientation.transformFor(3).isIdentity)
        assertFalse(ExifOrientation.transformFor(6).isIdentity)
        assertFalse(ExifOrientation.transformFor(8).isIdentity)
    }

    @Test
    fun mirrorsForFlippedOrientations() {
        assertTrue(ExifOrientation.transformFor(2).flipHorizontal)
        assertTrue(ExifOrientation.transformFor(4).flipVertical)

        val transpose = ExifOrientation.transformFor(5)
        assertEquals(90, transpose.rotationDegrees)
        assertTrue(transpose.flipHorizontal)

        val transverse = ExifOrientation.transformFor(7)
        assertEquals(270, transverse.rotationDegrees)
        assertTrue(transverse.flipHorizontal)
    }

    @Test
    fun unknownOrientationFallsBackToIdentity() {
        assertTrue(ExifOrientation.transformFor(0).isIdentity)
        assertTrue(ExifOrientation.transformFor(9).isIdentity)
        assertTrue(ExifOrientation.transformFor(-1).isIdentity)
    }
}
