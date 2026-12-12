package app.sirrak.core.models

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * The reader is tested against synthetic safetensors bytes, never a downloaded checkpoint: the
 * fixture builder writes the same 8-byte little-endian length, UTF-8 JSON header and row-major data
 * section that the format defines, so every malformed case is reproducible and fast.
 */
class SafetensorsFileTest {

    @get:Rule
    val temporary = TemporaryFolder()

    // ------------------------------------------------------------------ happy path

    @Test
    fun `the header length is read as a little-endian long and the data section starts after it`() {
        val header = jsonHeader(tensorEntry("a", "F32", "[1]", 0, 4))
        val file = safetensors(header, f32Bytes(1f))

        SafetensorsFile.open(file).use { parsed ->
            assertEquals(header.toByteArray(Charsets.UTF_8).size.toLong(), parsed.headerLength)
            assertEquals(8L + parsed.headerLength, parsed.dataOffset)
            assertEquals(file, parsed.path)
            assertEquals(Files.size(file), parsed.fileSize)
        }
    }

    @Test
    fun `metadata and tensor metadata are parsed from the header`() {
        val header = jsonHeader(
            metadataEntry("format" to "pt", "producer" to "test"),
            tensorEntry("f32", "F32", "[2,2]", 0, 16),
        )
        val file = safetensors(header, f32Bytes(0f, 1f, 2f, 3f))

        SafetensorsFile.open(file).use { parsed ->
            assertEquals(mapOf("format" to "pt", "producer" to "test"), parsed.metadata)
            val tensor = parsed.tensor("f32")
            assertEquals(SafetensorsDtype.F32, tensor.dtype)
            assertEquals(listOf(2L, 2L), tensor.shape)
            assertEquals(4L, tensor.elementCount)
            assertEquals(16L, tensor.byteLength)
            assertEquals(0L, tensor.dataOffset)
            assertEquals(16L, tensor.dataEnd)
        }
    }

    @Test
    fun `F32 tensors are read row-major`() {
        val file = safetensors(
            jsonHeader(tensorEntry("f32", "F32", "[2,2]", 0, 16)),
            f32Bytes(0f, 1f, 2f, 3f),
        )

        SafetensorsFile.open(file).use { parsed ->
            assertArrayEquals(floatArrayOf(0f, 1f, 2f, 3f), parsed.readFloats("f32"), 0f)
        }
    }

    @Test
    fun `a scalar is a zero-dimensional tensor with one element`() {
        val file = safetensors(
            jsonHeader(tensorEntry("scalar", "F32", "[]", 0, 4)),
            f32Bytes(42.5f),
        )

        SafetensorsFile.open(file).use { parsed ->
            val tensor = parsed.tensor("scalar")
            assertEquals(emptyList<Long>(), tensor.shape)
            assertEquals(1L, tensor.elementCount)
            assertArrayEquals(floatArrayOf(42.5f), parsed.readFloats("scalar"), 0f)
        }
    }

    @Test
    fun `F16 and BF16 tensors are widened to floats`() {
        val f16Bits = intArrayOf(0x3c00, 0xb800, 0x0001)
        val bf16Bits = intArrayOf(0x3f80, 0xc000)
        val data = f32Bytes(0f) + halfBytes(f16Bits) + halfBytes(bf16Bits)
        val file = safetensors(
            jsonHeader(
                tensorEntry("f32", "F32", "[1]", 0, 4),
                tensorEntry("f16", "F16", "[3]", 4, 10),
                tensorEntry("bf16", "BF16", "[2]", 10, 14),
            ),
            data,
        )

        SafetensorsFile.open(file).use { parsed ->
            assertArrayEquals(floatArrayOf(1f, -0.5f, 5.9604645e-8f), parsed.readFloats("f16"), 0f)
            assertArrayEquals(floatArrayOf(1f, -2f), parsed.readFloats("bf16"), 0f)
        }
    }

    @Test
    fun `a float slice is read without decoding the whole tensor`() {
        val file = safetensors(
            jsonHeader(tensorEntry("f32", "F32", "[2,3]", 0, 24)),
            f32Bytes(0f, 1f, 2f, 3f, 4f, 5f),
        )

        SafetensorsFile.open(file).use { parsed ->
            assertArrayEquals(floatArrayOf(2f, 3f, 4f), parsed.readFloatChunk("f32", 2L, 3), 0f)
            assertArrayEquals(floatArrayOf(5f), parsed.readFloatChunk("f32", 5L, 1), 0f)
            assertArrayEquals(FloatArray(0), parsed.readFloatChunk("f32", 6L, 0), 0f)
        }
    }

    @Test
    fun `a half-precision slice starts on its own two-byte boundary`() {
        val file = safetensors(
            jsonHeader(tensorEntry("f16", "F16", "[4]", 0, 8)),
            halfBytes(intArrayOf(0x3c00, 0x4000, 0x4200, 0x4400)),
        )

        SafetensorsFile.open(file).use { parsed ->
            assertArrayEquals(floatArrayOf(3f, 4f), parsed.readFloatChunk("f16", 2L, 2), 0f)
        }
    }

    @Test
    fun `raw bytes are available for dtypes that are not converted to float`() {
        val file = safetensors(
            jsonHeader(tensorEntry("counts", "I64", "[1]", 0, 8)),
            longBytes(7L),
        )

        SafetensorsFile.open(file).use { parsed ->
            assertArrayEquals(longBytes(7L), parsed.readRawBytes("counts", 0L, 8))
            val failure = assertThrows(SafetensorsUnsupportedDtypeException::class.java) {
                parsed.readFloats("counts")
            }
            assertEquals(SafetensorsDtype.I64, failure.dtype)
        }
    }

    // ------------------------------------------------------------------ malformed headers

    @Test
    fun `a header that points past the end of the file is rejected`() {
        val file = rawFile(le64(100L) + "{}".toByteArray())

        val failure = formatFailure { SafetensorsFile.open(file) }

        assertEquals("header_length", failure.reason)
    }

    @Test
    fun `a file shorter than the eight-byte length is rejected`() {
        val file = temporary.newFile().toPath()
        Files.write(file, byteArrayOf(1, 2, 3))

        val failure = formatFailure { SafetensorsFile.open(file) }

        assertEquals("header_length", failure.reason)
    }

    @Test
    fun `a header that is not a JSON object is rejected`() {
        val file = rawFile(le64(2L) + "[]".toByteArray())

        val failure = formatFailure { SafetensorsFile.open(file) }

        assertEquals("header_json", failure.reason)
    }

    @Test
    fun `unknown dtypes are rejected with the tensor name and the raw dtype`() {
        val file = safetensors(jsonHeader(tensorEntry("mystery", "F7", "[1]", 0, 1)), byteArrayOf(0))

        val failure = assertThrows(UnknownSafetensorsDtypeException::class.java) {
            SafetensorsFile.open(file)
        }

        assertEquals("unknown_dtype", failure.reason)
        assertEquals("F7", failure.dtype)
        assertTrue(failure.message!!.contains("mystery"))
    }

    @Test
    fun `a declared byte length that does not match the shape is rejected`() {
        val file = safetensors(jsonHeader(tensorEntry("bad", "F32", "[2]", 0, 4)), f32Bytes(1f))

        val failure = formatFailure { SafetensorsFile.open(file) }

        assertEquals("data_offsets", failure.reason)
    }

    @Test
    fun `a negative shape dimension is rejected`() {
        val file = safetensors(jsonHeader(tensorEntry("bad", "F32", "[-1]", 0, 0)), ByteArray(0))

        val failure = formatFailure { SafetensorsFile.open(file) }

        assertEquals("shape", failure.reason)
    }

    @Test
    fun `a duplicate byte range is rejected`() {
        val file = safetensors(
            jsonHeader(
                tensorEntry("a", "F32", "[1]", 0, 4),
                tensorEntry("b", "F32", "[1]", 0, 4),
            ),
            f32Bytes(1f),
        )

        val failure = formatFailure { SafetensorsFile.open(file) }

        assertEquals("duplicate_offsets", failure.reason)
    }

    @Test
    fun `overlapping byte ranges are rejected`() {
        val file = safetensors(
            jsonHeader(
                tensorEntry("a", "F32", "[2]", 0, 8),
                tensorEntry("b", "F32", "[2]", 4, 12),
            ),
            f32Bytes(0f, 1f, 2f),
        )

        val failure = formatFailure { SafetensorsFile.open(file) }

        assertEquals("overlapping_offsets", failure.reason)
    }

    @Test
    fun `an offset range outside the data section is rejected`() {
        val file = safetensors(jsonHeader(tensorEntry("a", "F32", "[2]", 0, 8)), f32Bytes(1f))

        val failure = formatFailure { SafetensorsFile.open(file) }

        assertEquals("data_offsets", failure.reason)
    }

    @Test
    fun `a missing tensor names the lookup`() {
        val file = safetensors(jsonHeader(tensorEntry("a", "F32", "[1]", 0, 4)), f32Bytes(1f))

        SafetensorsFile.open(file).use { parsed ->
            val failure = assertThrows(SafetensorsTensorNotFoundException::class.java) {
                parsed.tensor("absent")
            }
            assertEquals("absent", failure.tensorName)
        }
    }

    @Test
    fun `a slice outside the tensor is rejected instead of truncated`() {
        val file = safetensors(jsonHeader(tensorEntry("a", "F32", "[2]", 0, 8)), f32Bytes(1f, 2f))

        SafetensorsFile.open(file).use { parsed ->
            assertThrows(SafetensorsRangeException::class.java) {
                parsed.readFloatChunk("a", 1L, 2)
            }
            assertThrows(SafetensorsRangeException::class.java) {
                parsed.readFloatChunk("a", -1L, 1)
            }
        }
    }

    // ------------------------------------------------------------------ conversion helpers

    @Test
    fun `the binary16 conversion covers normals, subnormals and specials`() {
        assertEquals(1f, floatFromFloat16Bits(0x3c00), 0f)
        assertEquals(-2f, floatFromFloat16Bits(0xc000), 0f)
        assertEquals(65504f, floatFromFloat16Bits(0x7bff), 0f)
        assertEquals(5.9604645e-8f, floatFromFloat16Bits(0x0001), 0f)
        assertEquals(Float.POSITIVE_INFINITY, floatFromFloat16Bits(0x7c00), 0f)
        assertEquals(Float.NEGATIVE_INFINITY, floatFromFloat16Bits(0xfc00), 0f)
        assertTrue(floatFromFloat16Bits(0x7e00).isNaN())
        assertEquals(Int.MIN_VALUE, floatFromFloat16Bits(0x8000).toRawBits())
    }

    @Test
    fun `the bfloat16 conversion is the high half of the float`() {
        assertEquals(1f, floatFromBf16Bits(0x3f80), 0f)
        assertEquals(-1f, floatFromBf16Bits(0xbf80), 0f)
        assertEquals(3.140625f, floatFromBf16Bits(0x4049), 0f)
    }

    // ------------------------------------------------------------------ fixture helpers

    private fun safetensors(header: String, data: ByteArray): Path =
        rawFile(le64(header.toByteArray(Charsets.UTF_8).size.toLong()) + header.toByteArray(Charsets.UTF_8) + data)

    private fun rawFile(bytes: ByteArray): Path {
        val file = temporary.newFile().toPath()
        Files.write(file, bytes)
        return file
    }

    private fun jsonHeader(vararg entries: String): String = entries.joinToString(prefix = "{", postfix = "}")

    private fun metadataEntry(vararg pairs: Pair<String, String>): String =
        "\"__metadata__\":{" + pairs.joinToString(",") { (key, value) -> "\"" + key + "\":\"" + value + "\"" } + "}"

    private fun tensorEntry(name: String, dtype: String, shape: String, start: Int, end: Int): String =
        "\"" + name + "\":{\"dtype\":\"" + dtype + "\",\"shape\":" + shape + ",\"data_offsets\":[" + start + "," + end + "]}"

    private fun le64(value: Long): ByteArray =
        ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(value).array()

    private fun f32Bytes(vararg values: Float): ByteArray {
        val buffer = ByteBuffer.allocate(values.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        values.forEach(buffer::putFloat)
        return buffer.array()
    }

    private fun longBytes(value: Long): ByteArray =
        ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(value).array()

    private fun halfBytes(bits: IntArray): ByteArray {
        val buffer = ByteBuffer.allocate(bits.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        bits.forEach { buffer.putShort(it.toShort()) }
        return buffer.array()
    }

    private fun formatFailure(block: () -> Unit): SafetensorsFormatException {
        try {
            block()
        } catch (failure: SafetensorsFormatException) {
            return failure
        }
        fail("expected a SafetensorsFormatException")
        throw AssertionError("unreachable")
    }
}
