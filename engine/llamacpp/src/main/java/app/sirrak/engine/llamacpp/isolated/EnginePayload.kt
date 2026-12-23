package app.sirrak.engine.llamacpp.isolated

import app.sirrak.core.runtime.ChatTurn
import app.sirrak.core.runtime.GenerationOptions
import app.sirrak.core.runtime.GenerationParams
import app.sirrak.core.runtime.ImageInput
import app.sirrak.core.runtime.Role
import app.sirrak.core.runtime.SamplingMode
import app.sirrak.core.runtime.TemplateChoice
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException

/** A generation request payload that violates the protocol bounds; rejected before native code. */
class EnginePayloadException(message: String) : IllegalArgumentException(message)

/**
 * Everything a generation request carries besides routing metadata. `prompt`, history, options and
 * images travel as one binary payload, never as Bundle fields: the Binder transaction limit is about
 * 1 MB and a long chat or one image exceeds it.
 */
class GenerationPayload(
    val prompt: String,
    val history: List<ChatTurn>,
    val options: GenerationOptions,
    val images: List<ImageInput> = emptyList(),
)

/**
 * Versioned binary codec for [GenerationPayload] (docs/90 §3): big-endian [DataOutputStream] with
 * length-prefixed UTF-8 and byte arrays. The decoder validates every length against fixed limits
 * before allocating and rejects any truncated, malformed or oversized payload; there is no partial
 * or defaulted decode. Pure Kotlin: the service reads the payload from the file descriptor the
 * client sent, and JVM unit tests round-trip and fuzz it without a device.
 */
object EnginePayload {

    private val MAGIC = byteArrayOf('S'.code.toByte(), 'R'.code.toByte(), 'K'.code.toByte(), 'E'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte())
    const val VERSION = 1

    const val MAX_PAYLOAD_BYTES = 32 * 1024 * 1024
    const val MAX_STRING_BYTES = 8 * 1024 * 1024
    const val MAX_HISTORY_TURNS = 512
    const val MAX_STOPS = 4
    const val MAX_IMAGES = 4
    const val MAX_IMAGE_BYTES = 24 * 1024 * 1024
    const val MAX_MIME_CHARS = 128

    fun encode(payload: GenerationPayload): ByteArray {
        val prompt = payload.prompt.toByteArray(Charsets.UTF_8)
        checkString("prompt", prompt)
        require(payload.history.size <= MAX_HISTORY_TURNS) { "history has too many turns" }
        require(payload.images.size <= MAX_IMAGES) { "too many images" }
        val history = payload.history.map { it.text.toByteArray(Charsets.UTF_8).also { b -> checkString("history text", b) } }
        payload.history.forEach { turn ->
            require(turn.role == Role.USER || turn.role == Role.ASSISTANT) { "unknown role" }
        }
        val options = payload.options
        val systemPrompt = options.systemPrompt?.toByteArray(Charsets.UTF_8)?.also { checkString("systemPrompt", it) }
        val template = (options.template as? TemplateChoice.Builtin)?.name
            ?.also { require(it.isNotBlank()) { "blank template name" } }
            ?.toByteArray(Charsets.UTF_8)?.also { checkString("template", it) }
        val params = options.params.clamped()
        require(params.stop.size <= MAX_STOPS) { "too many stop sequences" }
        val stops = params.stop.map { it.toByteArray(Charsets.UTF_8).also { b -> checkString("stop sequence", b) } }
        val images = payload.images.map { image ->
            require(image.bytes.isNotEmpty()) { "empty image" }
            require(image.bytes.size <= MAX_IMAGE_BYTES) { "image too large" }
            require(image.mimeType.length <= MAX_MIME_CHARS && image.mimeType.isNotBlank()) { "bad image MIME type" }
            image.mimeType.toByteArray(Charsets.UTF_8).also { checkString("image MIME", it) } to image.bytes
        }

        val bytes = ByteArrayOutputStream()
        try {
            DataOutputStream(bytes).use { out ->
                out.write(MAGIC)
                out.writeInt(VERSION)
                writeString(out, prompt)
                out.writeInt(history.size)
                payload.history.forEachIndexed { index, turn ->
                    out.writeByte(if (turn.role == Role.USER) 0 else 1)
                    writeString(out, history[index])
                }
                out.writeBoolean(systemPrompt != null)
                if (systemPrompt != null) writeString(out, systemPrompt)
                out.writeBoolean(template != null)
                if (template != null) writeString(out, template)
                out.writeFloat(params.temperature)
                out.writeFloat(params.topP)
                out.writeInt(params.topK)
                out.writeInt(params.maxTokens)
                out.writeFloat(params.repeatPenalty)
                out.writeInt(params.repeatLastN)
                out.writeFloat(params.presencePenalty)
                out.writeFloat(params.frequencyPenalty)
                out.writeFloat(params.minP)
                out.writeFloat(params.typicalP)
                out.writeInt(params.seed)
                out.writeInt(stops.size)
                stops.forEach { writeString(out, it) }
                writeString(out, params.samplingMode.name.toByteArray(Charsets.UTF_8))
                out.writeFloat(params.mirostatTau)
                out.writeFloat(params.mirostatEta)
                out.writeFloat(params.xtcProbability)
                out.writeFloat(params.xtcThreshold)
                out.writeFloat(params.dryMultiplier)
                out.writeFloat(params.topNSigma)
                out.writeInt(images.size)
                images.forEach { (mime, data) ->
                    writeString(out, mime)
                    out.writeInt(data.size)
                    out.write(data)
                }
            }
        } catch (failure: IOException) {
            throw EnginePayloadException("could not encode generation payload: " + failure.message)
        }
        val encoded = bytes.toByteArray()
        if (encoded.size > MAX_PAYLOAD_BYTES) throw EnginePayloadException("generation payload exceeds limit")
        return encoded
    }

    fun decode(bytes: ByteArray): GenerationPayload {
        if (bytes.isEmpty()) throw EnginePayloadException("empty payload")
        if (bytes.size > MAX_PAYLOAD_BYTES) throw EnginePayloadException("payload exceeds limit")
        val input = DataInputStream(ByteArrayInputStream(bytes))
        try {
            val magic = ByteArray(MAGIC.size)
            input.readFully(magic)
            if (!magic.contentEquals(MAGIC)) throw EnginePayloadException("not an engine payload")
            val version = input.readInt()
            if (version != VERSION) throw EnginePayloadException("unsupported payload version " + version)
            val prompt = readString(input, "prompt")
            val historyCount = input.readInt()
            if (historyCount !in 0..MAX_HISTORY_TURNS) throw EnginePayloadException("bad history count")
            val history = ArrayList<ChatTurn>(historyCount)
            repeat(historyCount) {
                val role = when (input.readUnsignedByte()) {
                    0 -> Role.USER
                    1 -> Role.ASSISTANT
                    else -> throw EnginePayloadException("bad turn role")
                }
                history += ChatTurn(role, readString(input, "history text"))
            }
            val systemPrompt = if (input.readBoolean()) readString(input, "systemPrompt") else null
            val template = if (input.readBoolean()) {
                val name = readString(input, "template")
                if (name.isBlank()) throw EnginePayloadException("blank template name")
                TemplateChoice.Builtin(name)
            } else {
                TemplateChoice.ModelDefault
            }
            val temperature = readFloat(input, "temperature")
            val topP = readFloat(input, "topP")
            val topK = input.readInt()
            val maxTokens = input.readInt()
            val repeatPenalty = readFloat(input, "repeatPenalty")
            val repeatLastN = input.readInt()
            val presencePenalty = readFloat(input, "presencePenalty")
            val frequencyPenalty = readFloat(input, "frequencyPenalty")
            val minP = readFloat(input, "minP")
            val typicalP = readFloat(input, "typicalP")
            val seed = input.readInt()
            val stopCount = input.readInt()
            if (stopCount !in 0..MAX_STOPS) throw EnginePayloadException("bad stop count")
            val stops = ArrayList<String>(stopCount)
            repeat(stopCount) { stops += readString(input, "stop sequence") }
            val samplingName = String(readStringBytes(input, "samplingMode"), Charsets.UTF_8)
            val samplingMode = SamplingMode.entries.firstOrNull { it.name == samplingName }
                ?: throw EnginePayloadException("bad sampling mode")
            val mirostatTau = readFloat(input, "mirostatTau")
            val mirostatEta = readFloat(input, "mirostatEta")
            val xtcProbability = readFloat(input, "xtcProbability")
            val xtcThreshold = readFloat(input, "xtcThreshold")
            val dryMultiplier = readFloat(input, "dryMultiplier")
            val topNSigma = readFloat(input, "topNSigma")
            val imageCount = input.readInt()
            if (imageCount !in 0..MAX_IMAGES) throw EnginePayloadException("bad image count")
            val images = ArrayList<ImageInput>(imageCount)
            repeat(imageCount) {
                val mime = readString(input, "image MIME")
                if (mime.isBlank() || mime.length > MAX_MIME_CHARS) throw EnginePayloadException("bad image MIME type")
                val size = input.readInt()
                if (size <= 0 || size > MAX_IMAGE_BYTES) throw EnginePayloadException("bad image size")
                if (size > input.available()) throw EnginePayloadException("truncated image")
                val data = ByteArray(size)
                input.readFully(data)
                images += ImageInput(data, mime)
            }
            if (input.read() != -1) throw EnginePayloadException("trailing payload bytes")
            val params = GenerationParams(
                temperature = temperature,
                topP = topP,
                topK = topK,
                maxTokens = maxTokens,
                repeatPenalty = repeatPenalty,
                repeatLastN = repeatLastN,
                presencePenalty = presencePenalty,
                frequencyPenalty = frequencyPenalty,
                minP = minP,
                typicalP = typicalP,
                seed = seed,
                stop = stops,
                samplingMode = samplingMode,
                mirostatTau = mirostatTau,
                mirostatEta = mirostatEta,
                xtcProbability = xtcProbability,
                xtcThreshold = xtcThreshold,
                dryMultiplier = dryMultiplier,
                topNSigma = topNSigma,
            ).clamped()
            return GenerationPayload(
                prompt = prompt,
                history = history,
                options = GenerationOptions(params = params, template = template, systemPrompt = systemPrompt),
                images = images,
            )
        } catch (failure: EOFException) {
            throw EnginePayloadException("truncated payload")
        } catch (failure: IOException) {
            throw EnginePayloadException("unreadable payload: " + failure.message)
        }
    }

    private fun checkString(name: String, bytes: ByteArray) {
        if (bytes.size > MAX_STRING_BYTES) throw EnginePayloadException(name + " exceeds limit")
    }

    private fun writeString(out: DataOutputStream, bytes: ByteArray) {
        out.writeInt(bytes.size)
        out.write(bytes)
    }

    private fun readString(input: DataInputStream, name: String): String =
        String(readStringBytes(input, name), Charsets.UTF_8)

    private fun readStringBytes(input: DataInputStream, name: String): ByteArray {
        val size = input.readInt()
        if (size < 0 || size > MAX_STRING_BYTES) throw EnginePayloadException(name + " length out of range")
        if (size > input.available()) throw EnginePayloadException(name + " is truncated")
        val bytes = ByteArray(size)
        input.readFully(bytes)
        return bytes
    }

    private fun readFloat(input: DataInputStream, name: String): Float {
        val value = input.readFloat()
        if (!value.isFinite()) throw EnginePayloadException(name + " is not finite")
        return value
    }
}
