package app.sirrak.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import app.sirrak.core.runtime.ImageSizing
import java.io.File

/**
 * The EXIF orientation of a stored image expressed as operations to apply before display:
 * rotate first, then mirror. Keeping this mapping pure (no Android types) lets the JVM pin all eight
 * EXIF cases while the Android decoder only applies a Matrix.
 */
data class ExifTransform(
    val rotationDegrees: Int = 0,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
) {
    val isIdentity: Boolean
        get() = rotationDegrees % 360 == 0 && !flipHorizontal && !flipVertical

    companion object {
        val Identity = ExifTransform()
    }
}

/** EXIF tag 0x0112 -> orientation transform; unknown values mean "show the decoded pixels as-is". */
object ExifOrientation {

    fun transformFor(orientation: Int): ExifTransform = when (orientation) {
        2 -> ExifTransform(flipHorizontal = true)                    // FLIP_HORIZONTAL
        3 -> ExifTransform(rotationDegrees = 180)                    // ROTATE_180
        4 -> ExifTransform(flipVertical = true)                      // FLIP_VERTICAL
        5 -> ExifTransform(rotationDegrees = 90, flipHorizontal = true)  // TRANSPOSE
        6 -> ExifTransform(rotationDegrees = 90)                     // ROTATE_90
        7 -> ExifTransform(rotationDegrees = 270, flipHorizontal = true) // TRANSVERSE
        8 -> ExifTransform(rotationDegrees = 270)                    // ROTATE_270
        else -> ExifTransform.Identity                              // 1 and unknown
    }
}

/**
 * Reads stored media images for the shelf preview and the full-screen viewer.
 *
 * Both entry points decode a bounded bitmap, never the camera original:
 *  - the viewer uses [ImageSizing.sampleSize] with [VIEWER_MAX_PX], so a 4000 px image is decoded at
 *    2000 px and a 12 MP image cannot allocate a 48 MB ARGB buffer on a low-RAM phone;
 *  - the row thumbnail uses a sample that keeps a small preview above [THUMBNAIL_PX] instead of
 *    loading a full-size image for a 44 dp square.
 *
 * EXIF orientation is applied to the decoded bitmap before it is handed to Compose. A file that is
 * missing, unreadable or undecodable returns null: the row keeps its placeholder and can still be
 * deleted, and the viewer shows the localised failure sentence instead of crashing.
 */
object MediaImageDecoder {

    /** Longest decoded side for the full-screen viewer. */
    const val VIEWER_MAX_PX = 2048

    private const val THUMBNAIL_PX = 96

    /** Decodes an upright, bounded bitmap for the full-screen viewer; null when it cannot be decoded. */
    fun decodeForViewer(file: File): Bitmap? = decodeBounded(file, viewerBound = true)

    /** Decodes an upright, small bitmap for the 44 dp row thumbnail; null when it cannot be decoded. */
    fun decodeThumbnail(file: File): Bitmap? = decodeBounded(file, viewerBound = false)

    private fun decodeBounded(file: File, viewerBound: Boolean): Bitmap? {
        if (!file.isFile) return null

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { BitmapFactory.decodeFile(file.absolutePath, bounds) }
        val width = bounds.outWidth
        val height = bounds.outHeight
        if (width <= 0 || height <= 0) return null

        val sample = if (viewerBound) {
            ImageSizing.sampleSize(width, height, VIEWER_MAX_PX)
        } else {
            thumbnailSample(width, height)
        }
        val decoded = runCatching {
            BitmapFactory.decodeFile(
                file.absolutePath,
                BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                },
            )
        }.getOrNull() ?: return null

        return runCatching { applyExifOrientation(file, decoded) }.getOrElse { decoded }
    }

    /**
     * Thumbnails only need roughly [THUMBNAIL_PX] px in the length; unlike [ImageSizing.sampleSize],
     * the sample must not be chosen by a "still at least max" rule, because the decoded bitmap is
     * immediately cropped into a 44 dp square and a full-size image would be wasteful.
     */
    private fun thumbnailSample(width: Int, height: Int): Int {
        val longest = maxOf(width, height)
        var sample = 1
        while (sample <= Int.MAX_VALUE / 2 && longest / (sample * 2) >= THUMBNAIL_PX * 2) {
            sample *= 2
        }
        return sample
    }

    private fun applyExifOrientation(file: File, bitmap: Bitmap): Bitmap {
        val orientation = runCatching {
            ExifInterface(file).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        val transform = ExifOrientation.transformFor(orientation)
        if (transform.isIdentity) return bitmap

        val matrix = Matrix().apply {
            if (transform.rotationDegrees != 0) postRotate(transform.rotationDegrees.toFloat())
            if (transform.flipHorizontal) postScale(-1f, 1f)
            if (transform.flipVertical) postScale(1f, -1f)
        }
        val oriented = Bitmap.createBitmap(
            bitmap,
            0,
            0,
            bitmap.width,
            bitmap.height,
            matrix,
            true,
        )
        if (oriented !== bitmap) bitmap.recycle()
        return oriented
    }
}
