package app.sirrak.engine.ocr

import android.content.Context
import app.sirrak.core.lab.LabOcrException
import app.sirrak.core.lab.LabOcrFailure
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * Puts the bundled traineddata where TessBaseAPI expects it: `<filesDir>/tessdata/<language>.traineddata`.
 *
 * The asset ships inside the APK (docs/70 §3), so this is not a download: the first extraction
 * copies it once, atomically (.tmp then rename), and later runs reuse it. A copy shorter than the
 * asset is discarded rather than handed to the engine.
 */
internal class TessdataInstaller(private val context: Context) {

    /** Returns the data root TessBaseAPI.init takes: the parent that contains `tessdata/`. */
    fun ensure(assetPath: String, language: String): File {
        val directory = File(context.filesDir, "tessdata")
        if (!directory.isDirectory && !directory.mkdirs()) {
            throw LabOcrException(LabOcrFailure.MODEL_MISSING, "cannot create " + directory.absolutePath)
        }
        val target = File(directory, language + ".traineddata")
        val assetLength = assetLength(assetPath)
        if (target.isFile && target.length() == assetLength && assetLength > 0L) return context.filesDir

        val temporary = File(directory, language + ".traineddata.tmp")
        try {
            context.assets.open(assetPath).use { input ->
                FileOutputStream(temporary).use { output ->
                    input.copyTo(output)
                    output.flush()
                    output.fd.sync()
                }
            }
        } catch (io: IOException) {
            temporary.delete()
            throw LabOcrException(LabOcrFailure.MODEL_MISSING, "cannot copy " + assetPath, io)
        }
        if (temporary.length() != assetLength) {
            temporary.delete()
            throw LabOcrException(
                LabOcrFailure.MODEL_MISSING,
                "short traineddata copy: " + temporary.length() + " of " + assetLength + " bytes",
            )
        }
        if (!temporary.renameTo(target)) {
            try {
                temporary.copyTo(target, overwrite = true)
            } finally {
                temporary.delete()
            }
        }
        return context.filesDir
    }

    private fun assetLength(assetPath: String): Long = try {
        context.assets.open(assetPath).use { it.available().toLong() }
    } catch (io: IOException) {
        throw LabOcrException(LabOcrFailure.MODEL_MISSING, "missing bundled asset " + assetPath, io)
    }
}
