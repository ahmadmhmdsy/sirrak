package app.sirrak.isolation

import android.content.Context
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File

/**
 * Staging files for requests/responses too large for a Binder Bundle (audio, page images, embedding
 * batches). Both processes are the same app with the same cacheDir; files live in
 * [AuxEngineProtocol.CACHE_DIR] and the service refuses any path outside that directory.
 */
internal object AuxEngineWire {

    private const val MAX_STRING_BYTES = 8 * 1024 * 1024
    private const val MAX_TEXTS = 4096
    private const val MAX_VECTOR_BYTES = 64 * 1024 * 1024

    fun dir(context: Context): File = File(context.cacheDir, AuxEngineProtocol.CACHE_DIR)

    fun writeBytes(context: Context, prefix: String, bytes: ByteArray): File? = runCatching {
        val directory = dir(context).apply { mkdirs() }
        val file = File.createTempFile(prefix + "-", ".bin", directory)
        file.outputStream().use { it.write(bytes) }
        file
    }.getOrNull()

    fun newFile(context: Context, prefix: String): File {
        val directory = dir(context).apply { mkdirs() }
        return File(directory, prefix + "-" + System.nanoTime() + "-" + Thread.currentThread().id + ".bin")
    }

    /** Canonical file for [path], or null when blank or outside the staging directory. */
    fun staged(context: Context, path: String?): File? {
        if (path.isNullOrBlank()) return null
        return runCatching {
            val root = dir(context).canonicalFile
            val file = File(path).canonicalFile
            if (file.parentFile == root) file else null
        }.getOrNull()
    }

    fun writeTexts(context: Context, texts: List<String>): File? = runCatching {
        val file = newFile(context, "embed-in")
        DataOutputStream(file.outputStream().buffered()).use { out ->
            out.writeInt(texts.size)
            for (text in texts) {
                val bytes = text.toByteArray(Charsets.UTF_8)
                out.writeInt(bytes.size)
                out.write(bytes)
            }
        }
        file
    }.getOrNull()

    fun readTexts(file: File): List<String> {
        DataInputStream(file.inputStream().buffered()).use { input ->
            val count = input.readInt()
            if (count < 0 || count > MAX_TEXTS) throw IllegalArgumentException("embedding batch size out of range: " + count)
            val texts = ArrayList<String>(count)
            repeat(count) {
                val size = input.readInt()
                if (size < 0 || size > MAX_STRING_BYTES) throw IllegalArgumentException("embedding text size out of range: " + size)
                val bytes = ByteArray(size)
                input.readFully(bytes)
                texts += String(bytes, Charsets.UTF_8)
            }
            return texts
        }
    }

    fun writeVectors(file: File, vectors: List<FloatArray>) {
        DataOutputStream(file.outputStream().buffered()).use { out ->
            out.writeInt(vectors.size)
            for (vector in vectors) {
                out.writeInt(vector.size)
                for (value in vector) out.writeFloat(value)
            }
        }
    }

    fun readVectors(file: File): List<FloatArray> {
        if (!file.isFile) throw IllegalStateException("embedding reply is missing")
        if (file.length() > MAX_VECTOR_BYTES) throw IllegalStateException("embedding reply is too large")
        DataInputStream(file.inputStream().buffered()).use { input ->
            val count = input.readInt()
            if (count < 0 || count > MAX_TEXTS) throw IllegalStateException("embedding vector count out of range: " + count)
            val vectors = ArrayList<FloatArray>(count)
            repeat(count) {
                val dimensions = input.readInt()
                if (dimensions <= 0 || dimensions > 65536) throw IllegalStateException("embedding vector size out of range: " + dimensions)
                val vector = FloatArray(dimensions)
                for (index in 0 until dimensions) vector[index] = input.readFloat()
                vectors += vector
            }
            return vectors
        }
    }

    /** Deletes leftovers a killed process could not remove; called when a client connects. */
    fun prune(context: Context) {
        runCatching {
            val cutoff = System.currentTimeMillis() - 60 * 60 * 1000L
            dir(context).listFiles()?.forEach { if (it.lastModified() < cutoff) it.delete() }
        }
    }
}
