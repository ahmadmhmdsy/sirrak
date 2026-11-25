package app.sirrak.engine.llamacpp.hourglass

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

/**
 * Minimal GGUF v3 reader for the `hourglass-char` architecture (arabic-char-chat-28m). Pure Kotlin, no
 * Android and no native code, so the parity test runs on the JVM.
 *
 * Supports F32, F16 and Q8_0 tensors. Q8_0 weights stay int8 in memory and matvecs dequantise per
 * 32-value block, so the 28M-parameter model costs about 30 MB of heap. llama.cpp cannot load this
 * architecture, which is why the engine routes it here instead of through JNI.
 */
class HourglassGguf private constructor(
    val kv: Map<String, Any>,
    val tensors: Map<String, Tensor>,
) {
    /** A row-major [rows] x [cols] matrix (torch layout); exactly one storage form is set. */
    class Tensor(
        val rows: Int,
        val cols: Int,
        val f: FloatArray? = null,
        val q: ByteArray? = null,
        val d: FloatArray? = null,
        val h: ShortArray? = null,
    )

    val architecture: String? get() = kv[KEY_ARCH] as? String

    fun int(key: String): Int = (kv[key] as Number).toInt()
    fun float(key: String): Float = (kv[key] as Number).toFloat()
    fun string(key: String): String? = kv[key] as? String

    companion object {
        const val ARCH = "hourglass-char"
        private const val KEY_ARCH = "general.architecture"
        private const val GGML_F32 = 0
        private const val GGML_F16 = 1
        private const val GGML_Q8_0 = 8

        /** Reads only the architecture key; null for anything that is not a readable GGUF v3 header. */
        fun peekArchitecture(file: File): String? = runCatching {
            RandomAccessFile(file, "r").use { raf ->
                val len = minOf(raf.length(), 64L * 1024)
                val buf = raf.channel.map(FileChannel.MapMode.READ_ONLY, 0, len).order(ByteOrder.LITTLE_ENDIAN)
                Reader(buf).header(onlyArch = true)[KEY_ARCH] as? String
            }
        }.getOrNull()

        fun read(file: File): HourglassGguf =
            RandomAccessFile(file, "r").use { raf ->
                val buf = raf.channel.map(FileChannel.MapMode.READ_ONLY, 0, raf.length()).order(ByteOrder.LITTLE_ENDIAN)
                parse(buf)
            }

        fun parse(buf: ByteBuffer): HourglassGguf {
            buf.order(ByteOrder.LITTLE_ENDIAN)
            val r = Reader(buf)
            val kv = r.header(onlyArch = false)
            val infos = (0 until r.tensorCount).map {
                val name = r.str()
                val nd = r.u32()
                val dims = LongArray(nd) { r.u64() }
                TensorInfo(name, dims, r.u32(), r.u64())
            }
            val align = (kv["general.alignment"] as? Number)?.toInt() ?: 32
            val base = r.pos + ((align - r.pos % align) % align)
            val tensors = HashMap<String, Tensor>(infos.size * 2)
            for (ti in infos) {
                val n = ti.dims.fold(1L) { a, b -> a * b }.toInt()
                val cols = ti.dims[0].toInt()
                val rows = n / cols
                val o = base + ti.off.toInt()
                tensors[ti.name] = when (ti.type) {
                    GGML_F32 -> Tensor(rows, cols, f = FloatArray(n) { buf.getFloat(o + 4 * it) })
                    // Kept as raw halves: the guard matrix is 2.9M values and is only gathered by row.
                    GGML_F16 -> Tensor(rows, cols, h = ShortArray(n) { buf.getShort(o + 2 * it) })
                    GGML_Q8_0 -> {
                        val nb = n / 32
                        val q = ByteArray(n)
                        val d = FloatArray(nb)
                        for (b in 0 until nb) {
                            val bo = o + 34 * b
                            d[b] = halfToFloat(buf.getShort(bo))
                            for (i in 0 until 32) q[32 * b + i] = buf.get(bo + 2 + i)
                        }
                        Tensor(rows, cols, q = q, d = d)
                    }
                    else -> throw IllegalArgumentException("unsupported tensor type ${ti.type} for ${ti.name}")
                }
            }
            return HourglassGguf(kv, tensors)
        }

        /** IEEE half to float; Float.float16ToFloat needs a newer Android API than minSdk 28. */
        fun halfToFloat(h: Short): Float {
            val bits = h.toInt() and 0xFFFF
            val s = if (bits and 0x8000 != 0) -1f else 1f
            val e = (bits shr 10) and 0x1F
            val f = bits and 0x3FF
            return when (e) {
                0 -> s * Math.scalb(f / 1024f, -14)
                31 -> if (f != 0) Float.NaN else s * Float.POSITIVE_INFINITY
                else -> s * Math.scalb(1f + f / 1024f, e - 15)
            }
        }
    }

    private class TensorInfo(val name: String, val dims: LongArray, val type: Int, val off: Long)

    private class Reader(val b: ByteBuffer) {
        var pos = 0
        var tensorCount = 0

        fun u32(): Int { val v = b.getInt(pos); pos += 4; return v }
        fun u64(): Long { val v = b.getLong(pos); pos += 8; return v }
        fun str(): String {
            val n = u64().toInt()
            val bytes = ByteArray(n)
            for (i in 0 until n) bytes[i] = b.get(pos + i)
            pos += n
            return String(bytes, Charsets.UTF_8)
        }

        fun value(t: Int): Any = when (t) {
            0 -> (b.get(pos++).toInt() and 0xFF)
            1 -> b.get(pos++).toInt()
            2 -> { val v = b.getShort(pos).toInt() and 0xFFFF; pos += 2; v }
            3 -> { val v = b.getShort(pos).toInt(); pos += 2; v }
            4 -> u32().toLong() and 0xFFFFFFFFL
            5 -> u32()
            6 -> { val v = b.getFloat(pos); pos += 4; v }
            7 -> b.get(pos++).toInt() != 0
            8 -> str()
            9 -> { val et = u32(); val n = u64().toInt(); List(n) { value(et) } }
            10, 11 -> u64()
            12 -> { val v = b.getDouble(pos); pos += 8; v }
            else -> throw IllegalArgumentException("gguf value type $t")
        }

        fun header(onlyArch: Boolean): Map<String, Any> {
            val magic = String(ByteArray(4) { b.get(it) }, Charsets.US_ASCII)
            require(magic == "GGUF") { "not a GGUF file" }
            pos = 4
            val ver = u32()
            require(ver == 3) { "GGUF version $ver" }
            tensorCount = u64().toInt()
            val nkv = u64().toInt()
            val kv = LinkedHashMap<String, Any>()
            for (i in 0 until nkv) {
                val k = str()
                kv[k] = value(u32())
                if (onlyArch && k == KEY_ARCH) return kv
            }
            return kv
        }
    }
}
