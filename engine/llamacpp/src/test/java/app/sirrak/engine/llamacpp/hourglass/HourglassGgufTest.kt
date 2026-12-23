package app.sirrak.engine.llamacpp.hourglass

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.ByteBuffer

/**
 * The pure-JVM GGUF reader the hourglass decoder depends on: header and metadata typing, the three
 * tensor storage forms, alignment, and the rejections that keep a non-GGUF or unsupported file from
 * being decoded as weights.
 */
class HourglassGgufTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun read(builder: TestGguf.Builder): HourglassGguf {
        val bytes = builder.bytes()
        return HourglassGguf.parse(ByteBuffer.wrap(bytes))
    }

    @Test
    fun `parses every scalar key-value type it declares`() {
        val gguf = read(
            TestGguf.Builder()
                .string("general.architecture", "hourglass-char")
                .string("general.name", "tiny-test")
                .u8("k.u8", 200)
                .u16("k.u16", 60_000)
                .u32("k.u32", 0xFFFF_FFF0.toInt())
                .i32("k.i32", -7)
                .f32("k.f32", 0.5f)
                .bool("k.bool", true)
                .u64("k.u64", 0x1_0000_0002L)
                .f64("k.f64", 2.5)
                .strings("k.list", listOf("a", "b"))
                .u32s("k.nums", listOf(1, 2, 3)),
        )

        assertEquals("hourglass-char", gguf.architecture)
        assertEquals("tiny-test", gguf.string("general.name"))
        assertEquals(200, gguf.kv["k.u8"])
        assertEquals(60_000, gguf.kv["k.u16"])
        assertEquals(0xFFFF_FFF0L, (gguf.kv["k.u32"] as Number).toLong())
        assertEquals(-7, gguf.kv["k.i32"])
        assertEquals(0.5f, gguf.float("k.f32"))
        assertEquals(true, gguf.kv["k.bool"])
        assertEquals(0x1_0000_0002L, gguf.kv["k.u64"])
        assertEquals(2.5, gguf.kv["k.f64"])
        assertEquals(listOf("a", "b"), gguf.kv["k.list"])
        assertEquals("u32 arrays are read as unsigned longs", listOf(1L, 2L, 3L), gguf.kv["k.nums"])
        assertNull("a non-string value is not exposed as a string", gguf.string("k.u32"))
    }

    @Test
    fun `int and float accessors read numeric values and fail on a missing key`() {
        val gguf = read(TestGguf.Builder().u32("n", 42).f32("f", 1.25f))

        assertEquals(42, gguf.int("n"))
        assertEquals(1.25f, gguf.float("f"))
        assertTrue(runCatching { gguf.int("missing") }.exceptionOrNull() is NullPointerException)
    }

    @Test
    fun `parses an F32 tensor row-major`() {
        val gguf = read(
            TestGguf.Builder().tensor(
                "w.f32", listOf(2L, 2L), TestGguf.GGML_F32,
                TestGguf.f32(1f, 2f, 3f, 4f),
            ),
        )

        val t = gguf.tensors.getValue("w.f32")
        assertEquals(2, t.rows)
        assertEquals(2, t.cols)
        assertArrayEquals(floatArrayOf(1f, 2f, 3f, 4f), t.f!!, 0f)
        assertNull(t.q)
        assertNull(t.h)
    }

    @Test
    fun `parses an F16 tensor as raw halves without decoding them`() {
        val gguf = read(
            TestGguf.Builder().tensor(
                "w.f16", listOf(4L), TestGguf.GGML_F16,
                TestGguf.f16(0x3C00, 0x4000, 0xBC00, 0x0000),
            ),
        )

        val t = gguf.tensors.getValue("w.f16")
        assertEquals(1, t.rows)
        assertEquals(4, t.cols)
        assertArrayEquals(shortArrayOf(0x3C00.toShort(), 0x4000.toShort(), 0xBC00.toShort(), 0x0000.toShort()), t.h)
        assertNull(t.f)
    }

    @Test
    fun `parses Q8_0 blocks into int8 values and per-block scales`() {
        val q0 = ByteArray(32) { (it - 16).toByte() }
        val q1 = ByteArray(32) { (31 - it).toByte() }
        val gguf = read(
            TestGguf.Builder().tensor(
                "w.q8", listOf(32L, 2L), TestGguf.GGML_Q8_0,
                // Each 34-byte block is its f16 scale followed by 32 int8 quants (scales 0.5 and 2.0).
                TestGguf.f16(0x3800) + q0 + TestGguf.f16(0x4000) + q1,
            ),
        )

        val t = gguf.tensors.getValue("w.q8")
        assertEquals(2, t.rows)
        assertEquals(32, t.cols)
        assertArrayEquals(floatArrayOf(0.5f, 2.0f), t.d!!, 0f)
        assertArrayEquals(q0 + q1, t.q)
        assertNull(t.f)
        assertNull(t.h)
    }

    @Test
    fun `a tensor dimension of one produces a single column per value`() {
        val gguf = read(
            TestGguf.Builder().tensor(
                "bias", listOf(1L, 3L), TestGguf.GGML_F32,
                TestGguf.f32(0.1f, 0.2f, 0.3f),
            ),
        )

        val t = gguf.tensors.getValue("bias")
        assertEquals(3, t.rows)
        assertEquals(1, t.cols)
        assertArrayEquals(floatArrayOf(0.1f, 0.2f, 0.3f), t.f!!, 0f)
    }

    @Test
    fun `general alignment controls where tensor data starts`() {
        // Two tensors with raw sizes that are not multiples of either alignment; both must be read
        // back from their aligned offsets.
        for (alignment in listOf(8, 16, 32, 64, 128)) {
            val gguf = read(
                TestGguf.Builder()
                    .apply { this.alignment = alignment }
                    .u32("general.alignment", alignment)
                    .tensor("a", listOf(3L), TestGguf.GGML_F32, TestGguf.f32(1f, 2f, 3f))
                    .tensor("b", listOf(2L), TestGguf.GGML_F32, TestGguf.f32(4f, 5f)),
            )

            assertArrayEquals("alignment $alignment tensor a", floatArrayOf(1f, 2f, 3f), gguf.tensors.getValue("a").f!!, 0f)
            assertArrayEquals("alignment $alignment tensor b", floatArrayOf(4f, 5f), gguf.tensors.getValue("b").f!!, 0f)
        }
    }

    @Test
    fun `default alignment is 32 when the file does not declare one`() {
        val gguf = read(
            TestGguf.Builder()
                .tensor("a", listOf(1L), TestGguf.GGML_F32, TestGguf.f32(9f))
                .tensor("b", listOf(2L), TestGguf.GGML_F32, TestGguf.f32(8f, 7f)),
        )

        assertArrayEquals(floatArrayOf(9f), gguf.tensors.getValue("a").f!!, 0f)
        assertArrayEquals(floatArrayOf(8f, 7f), gguf.tensors.getValue("b").f!!, 0f)
    }

    @Test
    fun `an empty tensor list is read as an empty map`() {
        val gguf = read(TestGguf.Builder().string("general.architecture", "hourglass-char"))

        assertTrue(gguf.tensors.isEmpty())
        assertEquals("hourglass-char", gguf.architecture)
    }

    @Test
    fun `rejects a file whose magic is not GGUF`() {
        val bytes = TestGguf.Builder().string("general.architecture", "hourglass-char").bytes()
        bytes[0] = 'X'.code.toByte()

        val error = runCatching { HourglassGguf.parse(ByteBuffer.wrap(bytes)) }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
        assertEquals("not a GGUF file", error?.message)
    }

    @Test
    fun `rejects a version other than 3 and names the version it saw`() {
        val bytes = TestGguf.Builder().apply { version = 2 }.string("general.architecture", "hourglass-char").bytes()

        val error = runCatching { HourglassGguf.parse(ByteBuffer.wrap(bytes)) }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
        assertEquals("GGUF version 2", error?.message)
    }

    @Test
    fun `rejects a tensor type it cannot decode and names both the type and tensor`() {
        // Type 2 is Q4_0: a real GGUF tensor type this reader intentionally does not support.
        val bytes = TestGguf.Builder()
            .string("general.architecture", "hourglass-char")
            .tensor("bad.weight", listOf(32L), 2, ByteArray(32))
            .bytes()

        val error = runCatching { HourglassGguf.parse(ByteBuffer.wrap(bytes)) }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
        assertEquals("unsupported tensor type 2 for bad.weight", error?.message)
    }

    @Test
    fun `rejects a key-value type it does not know`() {
        val bytes = TestGguf.Builder()
            .kv("weird", 99, TestGguf.le32(0))
            .string("general.architecture", "hourglass-char")
            .bytes()

        val error = runCatching { HourglassGguf.parse(ByteBuffer.wrap(bytes)) }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
        assertEquals("gguf value type 99", error?.message)
    }

    @Test
    fun `peekArchitecture reads the architecture from a file and is null for a non-GGUF file`() {
        val dir = tmp.newFolder("peek")
        val good = File(dir, "good.gguf").apply {
            writeBytes(TestGguf.Builder().string("general.architecture", "hourglass-char").bytes())
        }
        val other = File(dir, "other.gguf").apply {
            writeBytes(TestGguf.Builder().string("general.architecture", "llama").bytes())
        }
        val junk = File(dir, "junk.gguf").apply { writeBytes(ByteArray(8)) }
        val v2 = File(dir, "v2.gguf").apply {
            writeBytes(TestGguf.Builder().apply { version = 2 }.string("general.architecture", "hourglass-char").bytes())
        }

        assertEquals("hourglass-char", HourglassGguf.peekArchitecture(good))
        assertEquals("llama", HourglassGguf.peekArchitecture(other))
        assertNull(HourglassGguf.peekArchitecture(junk))
        assertNull(HourglassGguf.peekArchitecture(v2))
        assertNull(HourglassGguf.peekArchitecture(File(dir, "absent.gguf")))
    }

    @Test
    fun `peekArchitecture still answers when only the metadata prefix is readable`() {
        val dir = tmp.newFolder("peek-prefix")
        // A file cut off right after the architecture value still answers the routing question;
        // tensor infos are never needed to choose the hourglass decoder.
        val full = TestGguf.Builder()
            .string("general.architecture", "hourglass-char")
            .tensor("w", listOf(4L), TestGguf.GGML_F32, TestGguf.f32(1f, 2f, 3f, 4f))
            .bytes()
        val cut = File(dir, "cut.gguf").apply { writeBytes(full.copyOfRange(0, full.size - 8)) }

        assertEquals("hourglass-char", HourglassGguf.peekArchitecture(cut))
    }

    @Test
    fun `read maps a file and returns the same metadata and weights as parse`() {
        val dir = tmp.newFolder("read")
        val bytes = TestGguf.Builder()
            .string("general.architecture", "hourglass-char")
            .string("general.name", "file-model")
            .tensor("w", listOf(2L, 2L), TestGguf.GGML_F32, TestGguf.f32(1f, 2f, 3f, 4f))
            .bytes()
        val file = File(dir, "model.gguf").apply { writeBytes(bytes) }

        val fromFile = HourglassGguf.read(file)
        val fromBytes = HourglassGguf.parse(ByteBuffer.wrap(bytes))

        assertEquals("file-model", fromFile.string("general.name"))
        assertArrayEquals(
            fromBytes.tensors.getValue("w").f!!,
            fromFile.tensors.getValue("w").f!!,
            0f,
        )
    }

    @Test
    fun `halfToFloat decodes normal, zero, subnormal, infinite and NaN halves`() {
        assertEquals(1.0f, HourglassGguf.halfToFloat(0x3C00.toShort()), 0f)
        assertEquals(2.0f, HourglassGguf.halfToFloat(0x4000.toShort()), 0f)
        assertEquals(-1.0f, HourglassGguf.halfToFloat(0xBC00.toShort()), 0f)
        assertEquals(-2.0f, HourglassGguf.halfToFloat(0xC000.toShort()), 0f)
        assertEquals(65504.0f, HourglassGguf.halfToFloat(0x7BFF.toShort()), 0f)
        assertEquals(0.0f, HourglassGguf.halfToFloat(0x0000.toShort()), 0f)
        assertEquals(Float.POSITIVE_INFINITY, HourglassGguf.halfToFloat(0x7C00.toShort()))
        assertEquals(Float.NEGATIVE_INFINITY, HourglassGguf.halfToFloat(0xFC00.toShort()))
        assertTrue(HourglassGguf.halfToFloat(0x7E00.toShort()).isNaN())
        assertTrue(HourglassGguf.halfToFloat(0x7C01.toShort()).isNaN())
    }

    @Test
    fun `halfToFloat keeps the sign of negative zero and decodes subnormals`() {
        val negZero = HourglassGguf.halfToFloat(0x8000.toShort())
        assertEquals(0.0f, negZero, 0f)
        assertEquals(Float.NEGATIVE_INFINITY, 1f / negZero)

        // Smallest subnormal: 2^-24; largest subnormal: 1023 * 2^-24.
        assertEquals(5.9604645E-8f, HourglassGguf.halfToFloat(0x0001.toShort()), 0f)
        assertEquals(6.097555E-5f, HourglassGguf.halfToFloat(0x03FF.toShort()), 0f)
        // Smallest normal: 2^-14.
        assertEquals(6.1035156E-5f, HourglassGguf.halfToFloat(0x0400.toShort()), 0f)
    }
}
