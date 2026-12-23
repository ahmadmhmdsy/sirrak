package app.sirrak.engine.whisper

import app.sirrak.core.speech.DictationLanguage
import app.sirrak.core.speech.SpeechLimits
import app.sirrak.core.speech.SpeechModel
import app.sirrak.core.speech.SpeechReasons
import app.sirrak.core.speech.TranscriptionResult
import app.sirrak.core.speech.TranscriptionStatus
import app.sirrak.core.speech.WavCodec
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * The M10 speech engine's JVM-testable contract: its state machine, the file gate before a native
 * recognizer is built, and the WAV/energy gates that run before any native decode. The recognizer
 * itself needs the Android sherpa-onnx native library, so the success path is device-test territory;
 * these tests drive every branch that must work (or fail typed) without it.
 */
class SherpaWhisperEngineTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun model(
        encoder: String = File(tmp.root, "encoder.onnx").absolutePath,
        decoder: String = File(tmp.root, "decoder.onnx").absolutePath,
        tokens: String = File(tmp.root, "tokens.txt").absolutePath,
    ) = SpeechModel(
        id = "whisper-small-int8",
        displayName = "Whisper Small",
        engineId = SherpaWhisperEngine.ID,
        encoderPath = encoder,
        decoderPath = decoder,
        tokensPath = tokens,
        sizeBytes = 500_000_000L,
    )

    private fun nonEmpty(name: String): String =
        File(tmp.root, name).apply { writeBytes(byteArrayOf(1, 2, 3)) }.absolutePath

    @Test
    fun `identity and idle state before any load`() {
        val engine = SherpaWhisperEngine()

        assertEquals("sherpa-whisper", engine.id)
        assertEquals("sherpa-onnx Whisper", engine.displayName)
        assertEquals(4, SherpaWhisperEngine.DEFAULT_THREADS)
        assertEquals(TranscriptionStatus.UNLOADED, engine.status.value)
        assertNull(engine.loadedModelId.value)
    }

    @Test
    fun `unload before a load is a harmless reset`() {
        val engine = SherpaWhisperEngine()

        engine.unload()
        engine.unload()

        assertEquals(TranscriptionStatus.UNLOADED, engine.status.value)
        assertNull(engine.loadedModelId.value)
    }

    @Test
    fun `load refuses a missing or empty encoder, decoder or tokens file`() = runBlocking {
        val good = nonEmpty("good.bin")
        val empty = File(tmp.root, "empty.bin").apply { writeBytes(ByteArray(0)) }.absolutePath
        val missing = File(tmp.root, "missing.bin").absolutePath
        val cases = listOf(
            "missing encoder" to model(encoder = missing, decoder = good, tokens = good),
            "empty encoder" to model(encoder = empty, decoder = good, tokens = good),
            "missing decoder" to model(encoder = good, decoder = missing, tokens = good),
            "empty decoder" to model(encoder = good, decoder = empty, tokens = good),
            "missing tokens" to model(encoder = good, decoder = good, tokens = missing),
            "empty tokens" to model(encoder = good, decoder = good, tokens = empty),
        )

        for ((label, bad) in cases) {
            val engine = SherpaWhisperEngine()
            val thrown = runCatching { engine.load(bad, DictationLanguage.AUTO) }.exceptionOrNull()

            assertTrue("$label must be refused as a typed error", thrown is IllegalStateException)
            assertTrue(
                "$label message names the rule, got ${thrown?.message}",
                thrown?.message.orEmpty().contains("speech model file missing or empty"),
            )
            assertTrue(
                "$label message names the offending path",
                thrown?.message.orEmpty().contains(bad.encoderPath) ||
                    thrown?.message.orEmpty().contains(bad.decoderPath) ||
                    thrown?.message.orEmpty().contains(bad.tokensPath),
            )
            assertEquals("$label leaves status FAILED", TranscriptionStatus.FAILED, engine.status.value)
            assertNull("$label loads no model id", engine.loadedModelId.value)
        }
    }

    @Test
    fun `unload clears the failed state a refused load left behind`() = runBlocking {
        val engine = SherpaWhisperEngine()
        val bad = model(encoder = File(tmp.root, "nope.onnx").absolutePath, decoder = nonEmpty("d"), tokens = nonEmpty("t"))
        runCatching { engine.load(bad) }
        assertEquals(TranscriptionStatus.FAILED, engine.status.value)

        engine.unload()

        assertEquals(TranscriptionStatus.UNLOADED, engine.status.value)
        assertNull(engine.loadedModelId.value)
    }

    @Test
    fun `valid files the JVM cannot hand to the native recognizer fail typed and load nothing`() = runBlocking {
        val engine = SherpaWhisperEngine()
        val good = model(encoder = nonEmpty("encoder.onnx"), decoder = nonEmpty("decoder.onnx"), tokens = nonEmpty("tokens.txt"))

        // The recognizer is native; the unit-test JVM has no Android native library to build it.
        // The contract is that the engine reports the failure instead of claiming a loaded model.
        val thrown = runCatching { engine.load(good, DictationLanguage.ARABIC) }.exceptionOrNull()

        assertNotNull("the native recognizer cannot be built on the JVM", thrown)
        assertEquals(TranscriptionStatus.FAILED, engine.status.value)
        assertNull(engine.loadedModelId.value)
    }

    @Test
    fun `transcribe rejects bytes that are not a WAV with a typed failure`() = runBlocking {
        val result = SherpaWhisperEngine().transcribe("not a wav file".toByteArray(), DictationLanguage.AUTO)

        assertEquals(TranscriptionResult.Failure(SpeechReasons.TRANSCRIPTION_FAILED), result)
    }

    @Test
    fun `transcribe without a loaded model reports no model before it looks at the audio level`() = runBlocking {
        val engine = SherpaWhisperEngine()
        val silence = WavCodec.writePcm16(ShortArray(SpeechLimits.TARGET_SAMPLE_RATE / 4), 16_000)
        val loud = WavCodec.writePcm16(ShortArray(SpeechLimits.TARGET_SAMPLE_RATE / 4) { 12_000 }, 16_000)

        assertEquals(TranscriptionResult.Failure(SpeechReasons.NO_MODEL), engine.transcribe(silence, DictationLanguage.AUTO))
        assertEquals(TranscriptionResult.Failure(SpeechReasons.NO_MODEL), engine.transcribe(loud, DictationLanguage.ARABIC))
        assertEquals(TranscriptionStatus.UNLOADED, engine.status.value)
    }

    /** Seeds the loaded model without building the native recognizer; the silence gate sits before it. */
    private fun SherpaWhisperEngine.seedLoadedModel(model: SpeechModel) {
        val field = SherpaWhisperEngine::class.java.getDeclaredField("loadedModel")
        field.isAccessible = true
        field.set(this, model)
    }

    @Test
    fun `silence below the rms floor is rejected as no speech`() = runBlocking {
        val engine = SherpaWhisperEngine()
        val loaded = model()
        engine.seedLoadedModel(loaded)
        // A constant amplitude of 10 is RMS 10, below SpeechLimits.SILENCE_RMS (32).
        val quiet = WavCodec.writePcm16(ShortArray(4_000) { 10 }, 16_000)

        assertEquals(
            TranscriptionResult.Failure(SpeechReasons.NO_SPEECH),
            engine.transcribe(quiet, DictationLanguage.AUTO),
        )
    }

    @Test
    fun `a quiet recording at another sample rate is resampled and still rejected as silence`() = runBlocking {
        val engine = SherpaWhisperEngine()
        engine.seedLoadedModel(model())
        val quiet8k = WavCodec.writePcm16(ShortArray(2_000) { -8 }, 8_000)

        assertEquals(
            TranscriptionResult.Failure(SpeechReasons.NO_SPEECH),
            engine.transcribe(quiet8k, DictationLanguage.ENGLISH),
        )
    }

    @Test
    fun `audio at the rms floor is not treated as silence`() = runBlocking {
        val engine = SherpaWhisperEngine()
        engine.seedLoadedModel(model())
        // RMS is exactly SpeechLimits.SILENCE_RMS, and the gate rejects only below it.
        val atFloor = WavCodec.writePcm16(ShortArray(4_000) { SpeechLimits.SILENCE_RMS.toInt().toShort() }, 16_000)

        // It reaches the recognizer, which the JVM cannot build, so the decode fails typed rather
        // than being misreported as silence.
        assertEquals(
            TranscriptionResult.Failure(SpeechReasons.TRANSCRIPTION_FAILED),
            engine.transcribe(atFloor, DictationLanguage.AUTO),
        )
    }

    @Test
    fun `a recognizer failure during transcribe is returned as a typed failure, never thrown`() = runBlocking {
        val engine = SherpaWhisperEngine()
        engine.seedLoadedModel(model())
        val loud = WavCodec.writePcm16(ShortArray(4_000) { 12_000 }, 16_000)

        val result = runCatching { engine.transcribe(loud, DictationLanguage.ARABIC) }.getOrNull()

        assertEquals(TranscriptionResult.Failure(SpeechReasons.TRANSCRIPTION_FAILED), result)
    }
}
