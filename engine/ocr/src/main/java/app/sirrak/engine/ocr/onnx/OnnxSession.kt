package app.sirrak.engine.ocr.onnx

import java.io.File

/** A stable failure from the ONNX seam; the message is for logs, never the only UI surface. */
class OnnxException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** One named input or output of a loaded ONNX model, with the dimensions the graph declared. */
data class OnnxTensorInfo(val name: String, val shape: LongArray) {
    /** Element count when every dimension is static; 0 for a dynamic shape, which this seam refuses to run. */
    val elementCount: Long
        get() = shape.fold(1L) { total, dimension -> if (dimension <= 0L) return 0L else total * dimension }
}

/**
 * A loaded ONNX model, backed by the ONNX Runtime native library already packaged for sherpa-onnx.
 *
 * The first consumer is the optional Arabic OCR Nano engine (detector + recognizer), so the API is
 * deliberately narrow: float32 tensors, one input, one output. The class is a thin lifecycle owner -
 * every call delegates to JNI, and [close] releases the native session exactly once.
 */
class OnnxSession private constructor(handle: Long) : AutoCloseable {
    private var handle: Long = handle

    val inputNames: List<String> = OnnxNative.nativeInputNames(handle).toList()
    val outputNames: List<String> = OnnxNative.nativeOutputNames(handle).toList()
    val inputTensors: List<OnnxTensorInfo> =
        inputNames.zip(OnnxNative.nativeInputShapes(handle)) { name, shape -> OnnxTensorInfo(name, shape) }
    val outputTensors: List<OnnxTensorInfo> =
        outputNames.zip(OnnxNative.nativeOutputShapes(handle)) { name, shape -> OnnxTensorInfo(name, shape) }

    /** Runs one float32 input tensor and returns the first (and only) requested output as a flat array. */
    fun run(inputName: String, input: FloatArray, shape: LongArray, outputName: String): FloatArray {
        check(handle != 0L) { "onnx session is closed" }
        require(shape.isNotEmpty()) { "shape must not be empty" }
        require(shape.all { it > 0L }) { "every shape dimension must be positive" }
        val expected = shape.fold(1L) { total, dimension -> total * dimension }
        require(expected == input.size.toLong()) {
            "input has " + input.size + " floats but the shape needs " + expected
        }
        return try {
            OnnxNative.nativeRun(handle, inputName, input, shape, outputName)
        } catch (failure: IllegalStateException) {
            throw OnnxException(failure.message ?: "onnx run failed", failure)
        }
    }

    override fun close() {
        val current = handle
        if (current == 0L) return
        handle = 0L
        OnnxNative.nativeCloseSession(current)
    }

    companion object {
        /** Loads [file] and returns a session; the caller owns it and must [close] it. */
        fun load(file: File, intraThreads: Int = defaultThreads()): OnnxSession {
            OnnxRuntime.ensureInitialized()
            require(file.isFile) { "model file is missing: " + file }
            require(file.length() > 0L) { "model file is empty: " + file }
            val raw = try {
                OnnxNative.nativeCreateSession(file.absolutePath, intraThreads)
            } catch (failure: IllegalStateException) {
                throw OnnxException(failure.message ?: "onnx model could not be loaded", failure)
            }
            if (raw == 0L) throw OnnxException("onnx model could not be loaded: " + file.name)
            return try {
                OnnxSession(raw)
            } catch (failure: Throwable) {
                OnnxNative.nativeCloseSession(raw)
                throw failure
            }
        }

        private fun defaultThreads(): Int =
            Runtime.getRuntime().availableProcessors().coerceIn(1, 4)
    }
}

/**
 * Initialisation of the ONNX seam, once per process.
 *
 * sherpa-onnx's AAR packages libonnxruntime.so; loading it by name first makes the native handle
 * deterministic and lets the bridge's dlopen find the already-loaded library. A missing or
 * incompatible runtime becomes one [OnnxException] with the native version in the message, cached so
 * a page retry does not repeat the work.
 */
object OnnxRuntime {
    private enum class State { UNINITIALIZED, READY, FAILED }

    private val lock = Any()
    private var state: State = State.UNINITIALIZED
    private var failure: String? = null
    private var version: String = ""

    /** The ORT version string once initialisation succeeded; empty before that. */
    val runtimeVersion: String
        get() {
            ensureInitialized()
            return version
        }

    /** Throws [OnnxException] when the ONNX seam is unavailable on this device. */
    fun ensureInitialized() {
        if (state == State.READY) return
        synchronized(lock) {
            if (state == State.READY) return
            if (state == State.FAILED) throw OnnxException(failure ?: "onnxruntime is unavailable")
            val problem = try {
                // The ORT shared library comes from the pinned sherpa-onnx AAR (the speech engine
                // already ships it). Loading it here keeps the failure mode a clear message rather
                // than a wrong-library crash inside JNI.
                runCatching { System.loadLibrary("onnxruntime") }
                System.loadLibrary("sirrak_onnx")
                OnnxNative.nativeInit()
            } catch (error: Throwable) {
                error.message ?: error.javaClass.simpleName
            }
            if (problem == null) {
                state = State.READY
                version = runCatching { OnnxNative.nativeVersion() }.getOrDefault("")
            } else {
                state = State.FAILED
                failure = problem
                throw OnnxException(problem)
            }
        }
    }
}
