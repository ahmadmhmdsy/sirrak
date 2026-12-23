package app.sirrak.engine.llamacpp.isolated

import app.sirrak.core.runtime.ChatTurn
import app.sirrak.core.runtime.GenerationOptions
import app.sirrak.core.runtime.GenerationParams
import app.sirrak.core.runtime.ImageInput
import app.sirrak.core.runtime.Role
import app.sirrak.core.runtime.SamplingMode
import app.sirrak.core.runtime.TemplateChoice
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * 2.9 (docs/89 step 4a, docs/90 sections 2-4): pure-JVM tests for the isolated-engine protocol's
 * fixed vocabulary and the generation payload codec — the part of the isolation seam that does not
 * need a device or Android runtime. The end-to-end engine contract lives in
 * app/src/androidTest/.../EngineContractTest.kt and needs a device.
 */
class EnginePayloadTest {

    @Test
    fun protocolIdsAreDistinctAndDirectionallySeparated() {
        val client = listOf(
            EngineProtocol.MSG_HELLO,
            EngineProtocol.MSG_LOAD,
            EngineProtocol.MSG_GENERATE,
            EngineProtocol.MSG_STOP,
            EngineProtocol.MSG_UNLOAD,
            EngineProtocol.MSG_SIMULATE_CRASH,
            EngineProtocol.MSG_TEMPLATES,
            EngineProtocol.MSG_PREVIEW,
        )
        val service = listOf(
            EngineProtocol.MSG_STATE,
            EngineProtocol.MSG_LOADED,
            EngineProtocol.MSG_LOAD_FAILED,
            EngineProtocol.MSG_TOKEN,
            EngineProtocol.MSG_COMPLETED,
            EngineProtocol.MSG_GENERATION_FAILED,
            EngineProtocol.MSG_UNLOADED,
            EngineProtocol.MSG_TEMPLATES_RESULT,
            EngineProtocol.MSG_PREVIEW_RESULT,
        )
        val all = EngineProtocol.allMessageIds
        assertEquals("every defined id must be listed", (client + service).toSet(), all.toSet())
        assertEquals("message ids must be distinct", all.size, all.toSet().size)
        assertTrue("client ids must stay below 100", client.all { it in 1..99 })
        assertTrue("service ids must be 100 or above", service.all { it >= 100 })
        assertFalse("0 must never be a message id", all.contains(0))
        assertEquals(":engine", EngineProtocol.PROCESS_SUFFIX)
        assertEquals("requestId", EngineProtocol.KEY_REQUEST_ID)
        assertEquals("payload", EngineProtocol.KEY_PAYLOAD)
        assertTrue(EngineProtocol.CONNECT_TIMEOUT_MS > 0)
        assertTrue(EngineProtocol.LOAD_TIMEOUT_MS > 0)
        assertTrue(EngineProtocol.GENERATION_TIMEOUT_MS > 0)
        assertTrue(EngineProtocol.PREVIEW_TIMEOUT_MS > 0)
        assertTrue(EngineProtocol.TEMPLATES_TIMEOUT_MS > 0)
        assertTrue(EngineProtocol.UNLOAD_TIMEOUT_MS > 0)
    }

    @Test
    fun richPayloadRoundTripsLosslesslyAndReEncodesIdentically() {
        val payload = richPayload()
        val encoded = EnginePayload.encode(payload)
        val decoded = EnginePayload.decode(encoded)

        assertEquals(payload.prompt, decoded.prompt)
        assertEquals(payload.history.size, decoded.history.size)
        assertEquals(payload.history, decoded.history)
        assertEquals(payload.options, decoded.options)
        assertEquals(TemplateChoice.Builtin("chatml"), decoded.options.template)
        assertEquals(SamplingMode.MIROSTAT_V2, decoded.options.params.samplingMode)
        assertEquals(listOf("</s>", "###"), decoded.options.params.stop)
        assertEquals("نظام عربي\nwith a newline", decoded.options.systemPrompt)
        assertEquals(1, decoded.images.size)
        assertArrayEquals(payload.images[0].bytes, decoded.images[0].bytes)
        assertEquals("image/png", decoded.images[0].mimeType)
        assertArrayEquals("re-encode of a decoded payload must be byte-identical", encoded, EnginePayload.encode(decoded))
    }

    @Test
    fun defaultOptionsRoundTripAndKeepNullSystemPromptAndModelTemplate() {
        val payload = GenerationPayload(prompt = "hello", history = emptyList(), options = GenerationOptions())
        val decoded = EnginePayload.decode(EnginePayload.encode(payload))
        assertEquals("hello", decoded.prompt)
        assertTrue(decoded.history.isEmpty())
        assertEquals(GenerationOptions(), decoded.options)
        assertNull(decoded.options.systemPrompt)
        assertEquals(TemplateChoice.ModelDefault, decoded.options.template)
        assertTrue(decoded.images.isEmpty())
    }

    @Test
    fun emptyPromptAndHistoryAreCarriedWithoutDefaults() {
        val payload = GenerationPayload(prompt = "", history = emptyList(), options = GenerationOptions(params = GenerationParams(maxTokens = 128)))
        val decoded = EnginePayload.decode(EnginePayload.encode(payload))
        assertEquals("", decoded.prompt)
        assertEquals(128, decoded.options.params.maxTokens)
    }

    @Test
    fun encodeRejectsInputsBeyondTheProtocolBounds() {
        // Stop sequences beyond the app's own range are removed by GenerationParams.clamped()
        // before encoding, so the encoder never emits more than the protocol allows.
        val clampedStops = EnginePayload.decode(
            EnginePayload.encode(payload(options = GenerationOptions(params = GenerationParams(stop = listOf("a", "b", "c", "d", "e"))))),
        )
        assertEquals(listOf("a", "b", "c", "d"), clampedStops.options.params.stop)
        expectThrows<IllegalArgumentException>("five images") {
            EnginePayload.encode(payload(images = List(EnginePayload.MAX_IMAGES + 1) { ImageInput(byteArrayOf(1), "image/png") }))
        }
        expectThrows<IllegalArgumentException>("empty image bytes") {
            EnginePayload.encode(payload(images = listOf(ImageInput(ByteArray(0), "image/png"))))
        }
        expectThrows<IllegalArgumentException>("oversized image") {
            EnginePayload.encode(payload(images = listOf(ImageInput(ByteArray(EnginePayload.MAX_IMAGE_BYTES + 1), "image/png"))))
        }
        expectThrows<IllegalArgumentException>("oversized MIME type") {
            EnginePayload.encode(payload(images = listOf(ImageInput(byteArrayOf(1), "x".repeat(EnginePayload.MAX_MIME_CHARS + 1)))))
        }
        expectThrows<IllegalArgumentException>("blank MIME type") {
            EnginePayload.encode(payload(images = listOf(ImageInput(byteArrayOf(1), "  "))))
        }
        expectThrows<IllegalArgumentException>("blank forced template name") {
            EnginePayload.encode(payload(options = GenerationOptions(template = TemplateChoice.Builtin("   "))))
        }
        expectThrows<IllegalArgumentException>("too many history turns") {
            EnginePayload.encode(payload(history = List(EnginePayload.MAX_HISTORY_TURNS + 1) { ChatTurn(Role.USER, "x") }))
        }
    }

    @Test
    fun decodeRejectsMalformedHeadersBeforeReadingPayloadData() {
        val valid = EnginePayload.encode(GenerationPayload("hi", emptyList(), GenerationOptions()))
        val magic = valid.copyOfRange(0, 6)

        expectThrows<EnginePayloadException>("empty payload") { EnginePayload.decode(ByteArray(0)) }
        expectThrows<EnginePayloadException>("wrong magic") {
            EnginePayload.decode(valid.copyOf().also { it[0] = 'X'.code.toByte() })
        }
        expectThrows<EnginePayloadException>("wrong version") {
            EnginePayload.decode(valid.copyOf().also { setInt(it, 6, EnginePayload.VERSION + 1) })
        }
        expectThrows<EnginePayloadException>("declared string length over limit") {
            EnginePayload.decode(craft { out ->
                out.write(magic)
                out.writeInt(EnginePayload.VERSION)
                out.writeInt(EnginePayload.MAX_STRING_BYTES + 1)
            })
        }
        expectThrows<EnginePayloadException>("history count over limit") {
            EnginePayload.decode(craft { out ->
                out.write(magic)
                out.writeInt(EnginePayload.VERSION)
                out.writeInt(2); out.write("hi".toByteArray(Charsets.UTF_8))
                out.writeInt(EnginePayload.MAX_HISTORY_TURNS + 1)
            })
        }
        expectThrows<EnginePayloadException>("unknown turn role") {
            EnginePayload.decode(craft { out ->
                out.write(magic)
                out.writeInt(EnginePayload.VERSION)
                out.writeInt(2); out.write("hi".toByteArray(Charsets.UTF_8))
                out.writeInt(1); out.writeByte(9)
            })
        }
        expectThrows<EnginePayloadException>("non-finite temperature") {
            EnginePayload.decode(craft { out ->
                out.write(magic)
                out.writeInt(EnginePayload.VERSION)
                out.writeInt(2); out.write("hi".toByteArray(Charsets.UTF_8))
                out.writeInt(0)
                out.writeBoolean(false)
                out.writeBoolean(false)
                out.writeFloat(Float.NaN)
            })
        }
        expectThrows<EnginePayloadException>("trailing byte") {
            EnginePayload.decode(valid + byteArrayOf(0))
        }
        // Layout of the default 'hi' payload: magic(6)+version(4)+prompt(4+2)+historyCount(4)
        // +systemFlag(1)+templateFlag(1)+11 params words(44); then stopCount, then the sampling
        // string, six experimental floats, then imageCount.
        val stopCountOffset = 6 + 4 + 4 + 2 + 4 + 1 + 1 + 11 * 4
        assertEquals(0, readInt(valid, stopCountOffset))
        expectThrows<EnginePayloadException>("stop count over limit") {
            EnginePayload.decode(valid.copyOf().also { setInt(it, stopCountOffset, EnginePayload.MAX_STOPS + 1) })
        }
        val imageCountOffset = stopCountOffset + 4 + (4 + "DEFAULT".length) + 6 * 4
        assertEquals(0, readInt(valid, imageCountOffset))
        expectThrows<EnginePayloadException>("image count over limit") {
            EnginePayload.decode(valid.copyOf().also { setInt(it, imageCountOffset, EnginePayload.MAX_IMAGES + 1) })
        }
        expectThrows<EnginePayloadException>("blank image MIME in payload") {
            EnginePayload.decode(valid.copyOf().also { setInt(it, imageCountOffset, 1) } + craft { out -> out.writeInt(0) })
        }
    }

    @Test
    fun everyTruncatedPrefixIsRejectedAsPayloadError() {
        val full = EnginePayload.encode(
            GenerationPayload(
                prompt = "short prompt",
                history = listOf(ChatTurn(Role.USER, "q"), ChatTurn(Role.ASSISTANT, "a")),
                options = GenerationOptions(
                    params = GenerationParams(stop = listOf("</s>")),
                    template = TemplateChoice.Builtin("chatml"),
                    systemPrompt = "sys",
                ),
                images = listOf(ImageInput(byteArrayOf(1, 2, 3, 4, 5), "image/png")),
            ),
        )
        for (cut in 0 until full.size) {
            try {
                EnginePayload.decode(full.copyOf(cut))
                fail("a prefix of " + cut + " bytes decoded; a truncated request must never be accepted")
            } catch (expected: EnginePayloadException) {
                // Every proper prefix is a truncated request and must throw EnginePayloadException.
            }
        }
    }

    private fun richPayload(): GenerationPayload {
        val history = (0 until 200).map { index ->
            val role = if (index % 2 == 0) Role.USER else Role.ASSISTANT
            ChatTurn(role, "turn " + index + " — نص عربي " + (if (index % 7 == 0) "🙂" else ""))
        }
        val imageBytes = ByteArray(64 * 1024 + 3) { (it % 251).toByte() }
        return GenerationPayload(
            prompt = "اشرح السماء\nفي سطرين 🙂",
            history = history,
            options = GenerationOptions(
                params = GenerationParams(
                    temperature = 0.35f,
                    topP = 0.9f,
                    topK = 40,
                    maxTokens = 128,
                    repeatPenalty = 1.1f,
                    repeatLastN = 64,
                    presencePenalty = 0.1f,
                    frequencyPenalty = 0.2f,
                    minP = 0.05f,
                    typicalP = 0.95f,
                    seed = 42,
                    stop = listOf("</s>", "###"),
                    samplingMode = SamplingMode.MIROSTAT_V2,
                    mirostatTau = 5f,
                    mirostatEta = 0.1f,
                    xtcProbability = 0f,
                    xtcThreshold = 0.1f,
                    dryMultiplier = 0f,
                    topNSigma = -1f,
                ),
                template = TemplateChoice.Builtin("chatml"),
                systemPrompt = "نظام عربي\nwith a newline",
            ),
            images = listOf(ImageInput(imageBytes, "image/png")),
        )
    }

    private fun payload(
        prompt: String = "hello",
        history: List<ChatTurn> = emptyList(),
        options: GenerationOptions = GenerationOptions(),
        images: List<ImageInput> = emptyList(),
    ) = GenerationPayload(prompt, history, options, images)

    private inline fun <reified T : Throwable> expectThrows(label: String, block: () -> Unit) {
        try {
            block()
            fail(label + ": expected " + T::class.java.simpleName + " but nothing was thrown")
        } catch (failure: Throwable) {
            if (failure !is T) throw failure
        }
    }

    private fun craft(block: (DataOutputStream) -> Unit): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use(block)
        return bytes.toByteArray()
    }

    private fun setInt(bytes: ByteArray, offset: Int, value: Int) {
        bytes[offset] = (value ushr 24).toByte()
        bytes[offset + 1] = (value ushr 16).toByte()
        bytes[offset + 2] = (value ushr 8).toByte()
        bytes[offset + 3] = value.toByte()
    }

    private fun readInt(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)
}
