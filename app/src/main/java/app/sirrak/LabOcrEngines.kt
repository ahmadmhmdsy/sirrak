package app.sirrak

import android.content.Context
import android.util.Log
import app.sirrak.core.lab.LabImage
import app.sirrak.core.lab.LabOcrException
import app.sirrak.core.lab.LabOcrPackageState
import app.sirrak.core.lab.LabOcrPackageInstaller
import app.sirrak.core.lab.LabOcrPackages
import app.sirrak.core.lab.LabOcrResult
import app.sirrak.core.lab.LabOcrService
import app.sirrak.engine.ocr.TesseractOcrEngine
import app.sirrak.engine.ocr.nano.NanoOcrEngine
import app.sirrak.engine.ocr.nano.NanoOcrModel
import java.io.File
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The Lab's OCR binding in 2.3.0: the optional Arabic OCR Nano package when it is installed, and the
 * built-in Tesseract engine otherwise.
 *
 * The feature keeps naming only [LabOcrService]; this host class owns the choice and the native
 * lifecycle. A package that is installed but cannot be loaded (a broken foreign file, an ABI without
 * the ONNX bridge) falls back to the built-in engine instead of failing the page: [packages] still
 * says "installed", so the Lab section states that the Nano engine is tried first, never that it
 * always answers.
 *
 * The engine is opened lazily on the first page after install and released when the package is
 * removed or replaced. One mutex serialises extractions, exactly like the built-in engine does, so a
 * page cannot race the native session.
 */
class LabOcrEngines(
    context: Context,
    private val packages: LabOcrPackages,
) : LabOcrService, AutoCloseable {

    private val appContext = context.applicationContext
    private val builtIn = TesseractOcrEngine(appContext)

    /** Serialises an extraction against another one and against a re-open of the Nano engine. */
    private val mutex = Mutex()
    private var nano: NanoOcrEngine? = null

    override suspend fun extract(image: LabImage): LabOcrResult = mutex.withLock {
        val engine = nanoEngine()
        if (engine == null) return@withLock builtIn.extract(image)
        try {
            engine.extract(image)
        } catch (known: LabOcrException) {
            // A verified package can still fail to load on a device (missing ORT symbol, vanished
            // file). The page is still readable with the built-in engine, so answer rather than fail.
            Log.w(TAG, "Arabic OCR Nano failed (" + known.failure.id + "); reading with the built-in engine")
            builtIn.extract(image)
        }
    }

    /** The Nano engine when its package is installed and loadable; otherwise null. Caller holds [mutex]. */
    private fun nanoEngine(): NanoOcrEngine? {
        if (packages.state.value !is LabOcrPackageState.Installed) {
            closeNano()
            return null
        }
        nano?.let { return it }
        val model = NanoOcrModel.inDirectory(File(appContext.filesDir, LabOcrPackageInstaller.INSTALLED_DIRECTORY))
        if (model.missing().isNotEmpty()) {
            Log.w(TAG, "installed OCR Nano package is incomplete: " + model.missing())
            return null
        }
        return try {
            NanoOcrEngine(model).also { engine -> nano = engine }
        } catch (failure: Throwable) {
            // UnsatisfiedLinkError and OutOfMemoryError both mean this engine cannot answer here.
            Log.w(TAG, "Arabic OCR Nano could not be opened; using the built-in engine", failure)
            null
        }
    }

    private fun closeNano() {
        nano?.let { engine ->
            runCatching { engine.close() }.onFailure { Log.w(TAG, "closing the OCR Nano engine failed", it) }
        }
        nano = null
    }

    override fun close() {
        // The graph owns one instance; close is called when the composition goes away.
        nano?.let { engine -> runCatching { engine.close() } }
        nano = null
    }

    private companion object {
        const val TAG = "SirrakLabOcr"
    }
}