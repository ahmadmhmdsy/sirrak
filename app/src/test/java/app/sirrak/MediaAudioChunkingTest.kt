package app.sirrak

import app.sirrak.core.speech.DictationLanguage
import app.sirrak.core.speech.SpeechModel
import app.sirrak.core.speech.SpeechModelStore
import app.sirrak.core.speech.SpeechModelFile
import app.sirrak.core.speech.TranscriptionEngine
import app.sirrak.core.speech.TranscriptionResult
import app.sirrak.core.speech.TranscriptionStatus
import app.sirrak.media.MediaTranscriptionResult
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression for the shipped 2.1.0 defect: the pinned AAR truncates one recogniser call at 29.5 s, and
 * the Media Library used to call it once with the whole file. A fake decoder + fake engine prove the
 * app-side path now windows and keeps the tail; the real decoder is exercised on the emulator in M4.
 */
class MediaAudioChunkingTest {

    private val rate = 16_000
    private val model = SpeechModel(
        id = "fake-model",
        displayName = "Fake",
        engineId = "fake",
        encoderPath = "encoder.onnx",
        decoderPath = "decoder.onnx",
        tokensPath = "tokens.txt",
        sizeBytes = 1L,
    )

    private class FakeStore(private val model: SpeechModel) : SpeechModelStore {
        override val models = MutableStateFlow(listOf(model))
        override val selected = MutableStateFlow<SpeechModel?>(model)
        override fun select(modelId: String?) = Unit
        override suspend fun import(files: List<SpeechModelFile>) = error("not used")
        override fun delete(model: SpeechModel) = Unit
    }

    private class FakeEngine : TranscriptionEngine {
        override val id = "fake"
        override val displayName = "Fake"
        override val status = MutableStateFlow(TranscriptionStatus.READY)
        override val loadedModelId = MutableStateFlow<String?>("fake-model")
        var calls = 0
            private set

        override suspend fun load(model: SpeechModel) = Unit
        override suspend fun load(model: SpeechModel, language: DictationLanguage) = Unit
        override fun unload() = Unit

        override suspend fun transcribe(wav: ByteArray, language: DictationLanguage): TranscriptionResult {
            calls++
            return TranscriptionResult.Success("part$calls", null, 20_000L, 1L)
        }
    }

    private fun transcriber(
        engine: FakeEngine,
        seconds: Int,
    ): AndroidAudioTranscriber = AndroidAudioTranscriber(
        engine = { engine },
        models = { FakeStore(model) },
        decode = {
            AudioDecodeResult.Decoded(
                samples = ShortArray(seconds * rate),
                sampleRate = rate,
                durationMs = seconds * 1_000L,
            )
        },
    )

    @Test
    fun audioLongerThanTheEngineCeilingKeepsItsTail() = runBlocking {
        val engine = FakeEngine()
        val result = transcriber(engine, seconds = 60).transcribe(File("audio.m4a")) {}
        assertTrue("transcription must succeed: " + result, result is MediaTranscriptionResult.Success)
        val text = (result as MediaTranscriptionResult.Success).text
        assertEquals("a 60 s file at 20 s / 1 s is four windows", 4, engine.calls)
        assertTrue("the last window must reach the transcript, not be dropped at 29.5 s: " + text, text.contains("part4"))
        assertTrue("every window's text must be merged: " + text, text.contains("part1") && text.contains("part2"))
    }

    @Test
    fun aFileShorterThanOneWindowStaysOneCall() = runBlocking {
        val engine = FakeEngine()
        val result = transcriber(engine, seconds = 12).transcribe(File("audio.ogg")) {}
        assertTrue(result is MediaTranscriptionResult.Success)
        assertEquals(1, engine.calls)
        assertEquals("part1", (result as MediaTranscriptionResult.Success).text)
    }
}
