package app.sirrak.core.models

import java.io.Closeable
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.nio.charset.CodingErrorAction
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * The element types declared by the safetensors format.
 *
 * The enum names are the exact strings that appear in a header. [bytesPerElement] is null for the
 * packed sub-byte types, whose expected byte length is computed from [bitsPerElement].
 *
 * The reader can turn [F32], [F16] and [BF16] into Kotlin [Float]s. The integer and F64 types are
 * parsed and bounds-checked so an inventory can describe a file, but they have no float accessor
 * here; a caller that needs them should read the raw bytes. The packed types are recognised so the
 * header can be validated, but they are not decoded either.
 */
enum class SafetensorsDtype(
    val id: String,
    val bytesPerElement: Int?,
    val bitsPerElement: Int,
) {
    F32("F32", 4, 32),
    F16("F16", 2, 16),
    BF16("BF16", 2, 16),
    F64("F64", 8, 64),
    BOOL("BOOL", 1, 8),
    U8("U8", 1, 8),
    I8("I8", 1, 8),
    U16("U16", 2, 16),
    I16("I16", 2, 16),
    U32("U32", 4, 32),
    I32("I32", 4, 32),
    U64("U64", 8, 64),
    I64("I64", 8, 64),
    F8_E4M3("F8_E4M3", 1, 8),
    F8_E5M2("F8_E5M2", 1, 8),
    F8_E8M0("F8_E8M0", 1, 8),
    F4("F4", null, 4),
    F6_E2M3("F6_E2M3", null, 6),
    F6_E3M2("F6_E3M2", null, 6),
    ;

    companion object {
        /** Returns the declared type, or throws an explicit format failure for an unknown id. */
        fun parse(raw: String, tensorName: String): SafetensorsDtype =
            values().firstOrNull { it.id == raw }
                ?: throw UnknownSafetensorsDtypeException(raw, tensorName)
    }
}

/**
 * One tensor entry from a safetensors header. Offsets are relative to the start of the data section,
 * as the format defines them. The span is half-open: [dataOffset] is the first byte and
 * [dataOffset] + [byteLength] is one past the last byte.
 */
data class SafetensorsTensor(
    val name: String,
    val dtype: SafetensorsDtype,
    val shape: List<Long>,
    val dataOffset: Long,
    val byteLength: Long,
) {
    /** The number of scalar elements; a scalar has shape [] and one element. */
    val elementCount: Long = shape.fold(1L) { product, dimension -> product * dimension }

    /** The last byte offset (exclusive) relative to the data section. */
    val dataEnd: Long get() = dataOffset + byteLength
}

/** The exception family every failure from this reader belongs to. */
sealed class SafetensorsException(message: String, cause: Throwable? = null) : IOException(message, cause)

/** The bytes are not a valid safetensors file, or a header invariant does not hold. */
open class SafetensorsFormatException(
    val reason: String,
    message: String,
    cause: Throwable? = null,
) : SafetensorsException(message, cause)

/** The header names a dtype this reader does not know. */
class UnknownSafetensorsDtypeException(
    val dtype: String,
    tensorName: String,
) : SafetensorsFormatException(
    reason = "unknown_dtype",
    message = "tensor '" + tensorName + "' declares unknown dtype '" + dtype + "'",
)

/** The file is well formed but this code cannot convert the tensor's dtype to floats. */
class SafetensorsUnsupportedDtypeException(
    val dtype: SafetensorsDtype,
    tensorName: String,
) : SafetensorsException(
    "tensor '" + tensorName + "' has dtype " + dtype.id + ", which this reader cannot convert to floats",
)

/** The caller asked for a tensor name that is not in the header. */
class SafetensorsTensorNotFoundException(val tensorName: String) :
    SafetensorsException("tensor '" + tensorName + "' is not present in this file")

/** A requested element or byte range is outside the tensor. */
class SafetensorsRangeException(message: String) : SafetensorsException(message)

/**
 * A read-only, bounds-checked reader for one safetensors file.
 *
 * Format summary (all integers little-endian): the first eight bytes are an unsigned header length
 * [headerLength], followed by exactly that many UTF-8 JSON bytes, followed by the data section.
 * Every object entry except __metadata__ is a tensor with a dtype, a shape and a data_offsets pair
 * interpreted relative to the data section.
 *
 * [open] validates the whole header before returning: legal JSON, known dtypes, non-negative shape
 * dimensions, exact byte lengths, non-overlapping tensor spans and every span inside the file. A
 * malformed file fails with a [SafetensorsFormatException] that names the reason; it is never
 * silently truncated or partially accepted.
 *
 * Reads are positional and chunked, so a 100 MB embedding matrix can be consumed one window at a
 * time without copying the whole file into memory. Instances are safe to read from several threads
 * (FileChannel positional reads are independent), but the instance must not be used after [close].
 */
class SafetensorsFile private constructor(
    private val channel: FileChannel,
    val path: Path,
    val fileSize: Long,
    val headerLength: Long,
    val dataOffset: Long,
    val metadata: Map<String, String>,
    val tensors: Map<String, SafetensorsTensor>,
) : Closeable {

    /** Returns the named tensor or throws [SafetensorsTensorNotFoundException]. */
    fun tensor(name: String): SafetensorsTensor =
        tensors[name] ?: throw SafetensorsTensorNotFoundException(name)

    /** Reads the whole tensor as floats; prefer [readFloatChunk] for tensors larger than a few MB. */
    fun readFloats(name: String): FloatArray {
        val tensor = tensor(name)
        if (tensor.elementCount > Int.MAX_VALUE) {
            throw SafetensorsRangeException(
                "tensor '" + name + "' has " + tensor.elementCount + " elements; read it in chunks",
            )
        }
        return readFloatChunk(name, 0L, tensor.elementCount.toInt())
    }

    /**
     * Reads [elementCount] elements starting at [fromElement] and returns them as floats.
     *
     * The byte range is derived from the dtype, so the read is aligned even for F16/BF16 tensors and
     * a slice that starts in the middle of a row is valid. The requested range must fit inside the
     * tensor; a bad range is a [SafetensorsRangeException], not a short array.
     */
    fun readFloatChunk(name: String, fromElement: Long, elementCount: Int): FloatArray {
        val tensor = tensor(name)
        if (fromElement < 0 || elementCount < 0) {
            throw SafetensorsRangeException("tensor '" + name + "': negative element offset or count")
        }
        val endElement = fromElement + elementCount.toLong()
        if (endElement < fromElement || endElement > tensor.elementCount) {
            throw SafetensorsRangeException(
                "tensor '" + name + "' range [" + fromElement + ", " + endElement + ") is outside " +
                    tensor.elementCount + " elements",
            )
        }
        return when (tensor.dtype) {
            SafetensorsDtype.F32 -> readF32(tensor, fromElement, elementCount)
            SafetensorsDtype.F16 -> readHalf(tensor, fromElement, elementCount, isBf16 = false)
            SafetensorsDtype.BF16 -> readHalf(tensor, fromElement, elementCount, isBf16 = true)
            else -> throw SafetensorsUnsupportedDtypeException(tensor.dtype, name)
        }
    }

    /** Reads raw stored bytes from a tensor; this works for every dtype the header validated. */
    fun readRawBytes(name: String, fromByte: Long, byteCount: Int): ByteArray {
        val tensor = tensor(name)
        if (fromByte < 0 || byteCount < 0 || fromByte > tensor.byteLength - byteCount) {
            throw SafetensorsRangeException(
                "tensor '" + name + "' byte range [" + fromByte + ", " + (fromByte + byteCount) +
                    ") is outside " + tensor.byteLength + " bytes",
            )
        }
        val bytes = ByteArray(byteCount)
        readFully(ByteBuffer.wrap(bytes), dataOffset + tensor.dataOffset + fromByte)
        return bytes
    }

    private fun readF32(tensor: SafetensorsTensor, fromElement: Long, elementCount: Int): FloatArray {
        val bytes = readBytes(tensor, fromElement, elementCount, bytesPerElement = 4)
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
        return FloatArray(elementCount) { buffer.get() }
    }

    private fun readHalf(
        tensor: SafetensorsTensor,
        fromElement: Long,
        elementCount: Int,
        isBf16: Boolean,
    ): FloatArray {
        val bytes = readBytes(tensor, fromElement, elementCount, bytesPerElement = 2)
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        return FloatArray(elementCount) {
            val bits = buffer.get().toInt() and 0xffff
            if (isBf16) floatFromBf16Bits(bits) else floatFromFloat16Bits(bits)
        }
    }

    private fun readBytes(
        tensor: SafetensorsTensor,
        fromElement: Long,
        elementCount: Int,
        bytesPerElement: Int,
    ): ByteArray {
        if (elementCount.toLong() * bytesPerElement > Int.MAX_VALUE) {
            throw SafetensorsRangeException(
                "tensor '" + tensor.name + "' chunk of " + elementCount + " elements is too large",
            )
        }
        val byteOffset = tensor.dataOffset + fromElement * bytesPerElement
        val bytes = ByteArray(elementCount * bytesPerElement)
        readFully(ByteBuffer.wrap(bytes), dataOffset + byteOffset)
        return bytes
    }

    private fun readFully(destination: ByteBuffer, filePosition: Long) {
        var position = filePosition
        while (destination.hasRemaining()) {
            val read = channel.read(destination, position)
            if (read < 0) {
                throw SafetensorsFormatException(
                    reason = "truncated_data",
                    message = "file ended while reading at byte " + position + " (file size " + fileSize + ")",
                )
            }
            position += read
        }
    }

    override fun close() {
        channel.close()
    }

    companion object {
        /** JSON headers larger than this are not a model this app can use; reject before allocation. */
        const val MAX_HEADER_BYTES: Long = 64L * 1024 * 1024

        private val json = Json { ignoreUnknownKeys = false }

        /** Opens [path] read-only and validates its safetensors header and every tensor span. */
        fun open(path: Path): SafetensorsFile {
            val channel = FileChannel.open(path, StandardOpenOption.READ)
            try {
                return readHeader(channel, path)
            } catch (failed: Throwable) {
                channel.close()
                throw failed
            }
        }

        private fun readHeader(channel: FileChannel, path: Path): SafetensorsFile {
            val fileSize = channel.size()
            if (fileSize < 8L) {
                throw malformed("header_length", "file is " + fileSize + " bytes, shorter than the 8-byte header length")
            }
            val lengthBytes = ByteArray(8)
            readExactly(channel, 0L, lengthBytes)
            val headerLength = readUnsignedLongLe(lengthBytes)
            if (headerLength < 2L) {
                throw malformed("header_length", "header length " + headerLength + " is too small for a JSON object")
            }
            if (headerLength > MAX_HEADER_BYTES) {
                throw malformed(
                    "header_length",
                    "header length " + headerLength + " exceeds the " + MAX_HEADER_BYTES + "-byte limit",
                )
            }
            val dataOffset = 8L + headerLength
            if (dataOffset > fileSize) {
                throw malformed(
                    "header_length",
                    "header length " + headerLength + " points past the end of a " + fileSize + "-byte file",
                )
            }

            val headerBytes = ByteArray(headerLength.toInt())
            readExactly(channel, 8L, headerBytes)
            val root = parseJson(decodeUtf8(headerBytes))
            val builder = LinkedHashMap<String, SafetensorsTensor>()
            var metadata: Map<String, String> = emptyMap()
            for ((name, element) in root) {
                if (name == METADATA_KEY) {
                    metadata = parseMetadata(element)
                    continue
                }
                builder[name] = parseTensor(name, element)
            }

            validateSpans(builder.values, fileSize - dataOffset)
            return SafetensorsFile(
                channel = channel,
                path = path,
                fileSize = fileSize,
                headerLength = headerLength,
                dataOffset = dataOffset,
                metadata = metadata,
                tensors = java.util.Collections.unmodifiableMap(builder),
            )
        }

        private fun parseJson(text: String): JsonObject {
            val element = try {
                json.parseToJsonElement(text)
            } catch (invalid: SerializationException) {
                throw malformed("header_json", "header is not valid JSON: " + invalid.message, invalid)
            } catch (invalid: IllegalArgumentException) {
                throw malformed("header_json", "header is not valid JSON: " + invalid.message, invalid)
            }
            return element as? JsonObject
                ?: throw malformed("header_json", "header root must be a JSON object")
        }

        private fun decodeUtf8(bytes: ByteArray): String {
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            return try {
                decoder.decode(ByteBuffer.wrap(bytes)).toString()
            } catch (invalid: java.nio.charset.CharacterCodingException) {
                throw malformed("header_utf8", "header is not valid UTF-8", invalid)
            }
        }

        private fun parseMetadata(element: JsonElement): Map<String, String> {
            val objectValue = element as? JsonObject
                ?: throw malformed("metadata", "__metadata__ must be a JSON object")
            return objectValue.mapValues { (key, value) ->
                (value as? JsonPrimitive)?.takeIf { it.isString }?.content
                    ?: throw malformed("metadata", "metadata '" + key + "' must be a string")
            }
        }

        private fun parseTensor(name: String, element: JsonElement): SafetensorsTensor {
            if (name.isBlank()) throw malformed("tensor_name", "tensor names must not be blank")
            val objectValue = element as? JsonObject
                ?: throw malformed("tensor", "tensor '" + name + "' must be a JSON object")
            val dtypeText = (objectValue["dtype"] as? JsonPrimitive)?.takeIf { it.isString }?.content
                ?: throw malformed("tensor", "tensor '" + name + "' is missing a string dtype")
            val dtype = SafetensorsDtype.parse(dtypeText, name)

            val shapeArray = objectValue["shape"] as? JsonArray
                ?: throw malformed("tensor", "tensor '" + name + "' is missing a shape array")
            val shape = shapeArray.map { dimension ->
                val value = (dimension as? JsonPrimitive)?.longOrNull
                    ?: throw malformed("shape", "tensor '" + name + "' has a non-integer shape dimension")
                if (value < 0) throw malformed("shape", "tensor '" + name + "' has a negative shape dimension")
                value
            }
            val elementCount = multiplyShape(name, shape)

            val offsetsArray = objectValue["data_offsets"] as? JsonArray
                ?: throw malformed("data_offsets", "tensor '" + name + "' is missing data_offsets")
            if (offsetsArray.size != 2) {
                throw malformed("data_offsets", "tensor '" + name + "' data_offsets must hold exactly two integers")
            }
            val start = (offsetsArray[0] as? JsonPrimitive)?.longOrNull
                ?: throw malformed("data_offsets", "tensor '" + name + "' has a non-integer data offset")
            val end = (offsetsArray[1] as? JsonPrimitive)?.longOrNull
                ?: throw malformed("data_offsets", "tensor '" + name + "' has a non-integer data offset")
            if (start < 0 || end < 0) {
                throw malformed("data_offsets", "tensor '" + name + "' has a negative data offset")
            }
            if (end < start) {
                throw malformed("data_offsets", "tensor '" + name + "' data_offsets end is before its start")
            }
            val byteLength = end - start
            val expectedBytes = expectedByteLength(dtype, elementCount)
            if (byteLength != expectedBytes) {
                throw malformed(
                    "data_offsets",
                    "tensor '" + name + "' stores " + byteLength + " bytes but " + dtype.id +
                        " with shape " + shape + " needs " + expectedBytes,
                )
            }
            return SafetensorsTensor(name, dtype, shape, start, byteLength)
        }

        private fun multiplyShape(name: String, shape: List<Long>): Long {
            var product = 1L
            for (dimension in shape) {
                if (dimension != 0L && product > Long.MAX_VALUE / dimension) {
                    throw malformed("shape", "tensor '" + name + "' shape is too large")
                }
                product *= dimension
            }
            return product
        }

        private fun expectedByteLength(dtype: SafetensorsDtype, elementCount: Long): Long {
            val bytesPerElement = dtype.bytesPerElement
            if (bytesPerElement != null) {
                if (elementCount > Long.MAX_VALUE / bytesPerElement) {
                    throw malformed("shape", "tensor is too large")
                }
                return elementCount * bytesPerElement
            }
            val bits = dtype.bitsPerElement
            if (elementCount > (Long.MAX_VALUE - 7L) / bits) {
                throw malformed("shape", "packed tensor is too large")
            }
            return (elementCount * bits + 7L) / 8L
        }

        private fun validateSpans(tensors: Collection<SafetensorsTensor>, dataSectionBytes: Long) {
            val sorted = tensors.sortedWith(compareBy<SafetensorsTensor> { it.dataOffset }.thenBy { it.dataEnd })
            val seen = HashSet<Pair<Long, Long>>()
            var previousEnd = 0L
            for (tensor in sorted) {
                if (tensor.dataEnd < tensor.dataOffset) {
                    throw malformed(
                        "data_offsets",
                        "tensor '" + tensor.name + "' byte range overflows a signed 64-bit offset",
                    )
                }
                if (tensor.dataOffset > dataSectionBytes || tensor.dataEnd > dataSectionBytes) {
                    throw malformed(
                        "data_offsets",
                        "tensor '" + tensor.name + "' ends at byte " + tensor.dataEnd +
                            " but the data section has " + dataSectionBytes + " bytes",
                    )
                }
                if (seen.add(tensor.dataOffset to tensor.dataEnd).not()) {
                    throw malformed(
                        "duplicate_offsets",
                        "tensor '" + tensor.name + "' repeats byte range [" + tensor.dataOffset +
                            ", " + tensor.dataEnd + ")",
                    )
                }
                if (tensor.dataOffset < previousEnd) {
                    throw malformed(
                        "overlapping_offsets",
                        "tensor '" + tensor.name + "' overlaps the previous tensor at byte " + tensor.dataOffset,
                    )
                }
                if (tensor.byteLength > 0) previousEnd = tensor.dataEnd
            }
        }

        private fun readExactly(channel: FileChannel, position: Long, destination: ByteArray) {
            val buffer = ByteBuffer.wrap(destination)
            var offset = position
            while (buffer.hasRemaining()) {
                val read = channel.read(buffer, offset)
                if (read < 0) throw malformed("truncated", "file ended while reading at byte " + offset)
                offset += read
            }
        }

        private fun readUnsignedLongLe(bytes: ByteArray): Long {
            var value = 0L
            for (index in 0..7) {
                value = value or ((bytes[index].toLong() and 0xffL) shl (8 * index))
            }
            return value
        }

        private fun malformed(reason: String, message: String, cause: Throwable? = null) =
            SafetensorsFormatException(reason, message, cause)

        private const val METADATA_KEY = "__metadata__"
    }
}

/** Converts an IEEE 754 binary16 bit pattern to the nearest float. */
internal fun floatFromFloat16Bits(bits: Int): Float {
    val sign = bits and 0x8000
    val exponent = (bits ushr 10) and 0x1f
    val mantissa = bits and 0x3ff
    val magnitude = when {
        exponent == 0 -> if (mantissa == 0) 0f else Math.scalb(mantissa.toFloat(), -24)
        exponent == 0x1f -> if (mantissa == 0) Float.POSITIVE_INFINITY else Float.NaN
        else -> Math.scalb(1024f + mantissa, exponent - 25)
    }
    return if (sign != 0) -magnitude else magnitude
}

/** Converts a bfloat16 bit pattern to a float: bfloat16 is the high half of an IEEE float. */
internal fun floatFromBf16Bits(bits: Int): Float = Float.fromBits((bits and 0xffff) shl 16)
