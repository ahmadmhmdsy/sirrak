package app.sirrak.engine.ocr.onnx

/**
 * The raw JNI surface of libsirrak_onnx.so. Nothing outside [OnnxSession]/[OnnxRuntime] may touch it:
 * it hands out raw native sessions and translates native failures into [IllegalStateException].
 *
 * The C++ side resolves the ONNX Runtime C API from the libonnxruntime.so that the pinned sherpa-onnx
 * AAR already packages, so the APK contains exactly one ONNX Runtime native library.
 */
internal object OnnxNative {
    init {
        System.loadLibrary("sirrak_onnx")
    }

    /** Returns null on success, or a human-readable reason when the ORT library cannot be used. */
    external fun nativeInit(): String?

    external fun nativeVersion(): String

    external fun nativeCreateSession(modelPath: String, intraThreads: Int): Long

    external fun nativeInputNames(handle: Long): Array<String>

    external fun nativeOutputNames(handle: Long): Array<String>

    external fun nativeInputShapes(handle: Long): Array<LongArray>

    external fun nativeOutputShapes(handle: Long): Array<LongArray>

    external fun nativeRun(
        handle: Long,
        inputName: String,
        input: FloatArray,
        shape: LongArray,
        outputName: String,
    ): FloatArray

    external fun nativeCloseSession(handle: Long)
}
