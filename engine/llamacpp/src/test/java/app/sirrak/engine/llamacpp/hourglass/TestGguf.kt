package app.sirrak.engine.llamacpp.hourglass

import java.io.ByteArrayOutputStream

/**
 * Builds tiny in-memory GGUF v3 files so the pure-Kotlin reader and guard can be exercised without
 * shipping a 28M-parameter model. Layout follows the GGUF v3 spec: header, key/value pairs, tensor
 * infos, then alignment-padded tensor data.
 */
internal object TestGguf {

    const val GGML_F32 = 0
    const val GGML_F16 = 1
    const val GGML_Q8_0 = 8

    private const val U8 = 0
    private const val U16 = 2
    private const val U32 = 4
    private const val I32 = 5
    private const val F32 = 6
    private const val BOOL = 7
    private const val STRING = 8
    private const val ARRAY = 9
    private const val U64 = 10
    private const val F64 = 12

    fun le16(v: Int): ByteArray = byteArrayOf((v and 0xFF).toByte(), ((v shr 8) and 0xFF).toByte())
    fun le32(v: Int): ByteArray = byteArrayOf(
        (v and 0xFF).toByte(), ((v shr 8) and 0xFF).toByte(),
        ((v shr 16) and 0xFF).toByte(), ((v shr 24) and 0xFF).toByte(),
    )
    fun le64(v: Long): ByteArray = ByteArray(8) { ((v shr (8 * it)) and 0xFF).toByte() }
    fun f32(vararg values: Float): ByteArray = values.fold(ByteArray(0)) { a, v -> a + le32(v.toRawBits()) }
    fun f64(v: Double): ByteArray = le64(v.toRawBits())
    fun f16(vararg halfBits: Int): ByteArray = halfBits.fold(ByteArray(0)) { a, v -> a + le16(v) }
    fun bytes(vararg values: Int): ByteArray = ByteArray(values.size) { values[it].toByte() }

    fun ggufString(value: String): ByteArray {
        val raw = value.toByteArray(Charsets.UTF_8)
        return le64(raw.size.toLong()) + raw
    }

    class Builder {
        private val kvs = ArrayList<ByteArray>()
        private val tensors = ArrayList<Tensor>()

        var magic: String = "GGUF"
        var version: Int = 3
        var alignment: Int = 32

        fun kv(key: String, type: Int, payload: ByteArray): Builder = apply {
            kvs += ggufString(key) + le32(type) + payload
        }

        fun string(key: String, value: String): Builder = kv(key, STRING, ggufString(value))
        fun u8(key: String, value: Int): Builder = kv(key, U8, byteArrayOf(value.toByte()))
        fun u16(key: String, value: Int): Builder = kv(key, U16, le16(value))
        fun u32(key: String, value: Int): Builder = kv(key, U32, le32(value))
        fun i32(key: String, value: Int): Builder = kv(key, I32, le32(value))
        fun f32(key: String, value: Float): Builder = kv(key, F32, le32(value.toRawBits()))
        fun bool(key: String, value: Boolean): Builder = kv(key, BOOL, byteArrayOf(if (value) 1 else 0))
        fun u64(key: String, value: Long): Builder = kv(key, U64, le64(value))
        fun f64(key: String, value: Double): Builder = kv(key, F64, f64(value))

        fun strings(key: String, values: List<String>): Builder =
            kv(key, ARRAY, le32(STRING) + le64(values.size.toLong()) + values.fold(ByteArray(0)) { a, s -> a + ggufString(s) })

        fun u32s(key: String, values: List<Int>): Builder =
            kv(key, ARRAY, le32(U32) + le64(values.size.toLong()) + values.fold(ByteArray(0)) { a, v -> a + le32(v) })

        fun tensor(name: String, dims: List<Long>, type: Int, raw: ByteArray): Builder = apply {
            tensors += Tensor(name, dims, type, raw)
        }

        fun bytes(): ByteArray {
            val out = ByteArrayOutputStream()
            out.write(magic.toByteArray(Charsets.US_ASCII))
            out.write(le32(version))
            out.write(le64(tensors.size.toLong()))
            out.write(le64(kvs.size.toLong()))
            for (k in kvs) out.write(k)

            val offsets = LongArray(tensors.size)
            var dataSize = 0L
            for ((i, t) in tensors.withIndex()) {
                offsets[i] = dataSize
                dataSize += padded(t.raw.size)
            }
            for ((i, t) in tensors.withIndex()) {
                out.write(ggufString(t.name))
                out.write(le32(t.dims.size))
                for (d in t.dims) out.write(le64(d))
                out.write(le32(t.type))
                out.write(le64(offsets[i]))
            }
            while (out.size() % alignment != 0) out.write(0)
            for (t in tensors) {
                out.write(t.raw)
                while (t.raw.size % alignment != 0 && out.size() % alignment != 0) out.write(0)
                while (out.size() % alignment != 0) out.write(0)
            }
            return out.toByteArray()
        }

        private fun padded(size: Int): Long {
            val rem = size % alignment
            return (size + if (rem == 0) 0 else alignment - rem).toLong()
        }
    }

    class Tensor(val name: String, val dims: List<Long>, val type: Int, val raw: ByteArray)
}
