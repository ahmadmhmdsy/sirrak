package app.sirrak.engine.ocr.nano

import java.io.File
import java.io.IOException

/**
 * The three files of one installed Arabic OCR Nano package.
 *
 * They travel together and are versioned by their hashes in the installer: a detector and a
 * recogniser from different packages would read each other's output shapes and fail on the first
 * page, so [NanoOcrEngine] refuses an incomplete set with MODEL_MISSING before loading anything.
 */
data class NanoOcrModel(
    val detector: File,
    val recognizer: File,
    val vocabulary: File,
) {

    /** Names of the files that are missing or empty; empty when the package is complete. */
    fun missing(): List<String> = listOf(detector, recognizer, vocabulary)
        .filter { !it.isFile || it.length() == 0L }
        .map { it.name }

    /** Reads vocab.json; a package whose vocabulary does not parse is a package fault, not a page fault. */
    @Throws(IOException::class)
    fun readVocabulary(): String = vocabulary.readText(Charsets.UTF_8)

    companion object {
        // The fp32 pair is the installed package (2.3.0): the int8 pair reads the same on the
        // reference page but measured 2.4x slower on the emulator, so size alone did not earn it.
        const val DETECTOR_FILE = "det.onnx"
        const val RECOGNIZER_FILE = "rec.onnx"
        const val VOCABULARY_FILE = "vocab.json"

        /** The package layout the installer writes: three named files in one directory. */
        fun inDirectory(directory: File): NanoOcrModel = NanoOcrModel(
            detector = File(directory, DETECTOR_FILE),
            recognizer = File(directory, RECOGNIZER_FILE),
            vocabulary = File(directory, VOCABULARY_FILE),
        )
    }
}