package app.sirrak

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.sirrak.core.design.LocalAppContext
import app.sirrak.core.design.SirrakTheme
import app.sirrak.core.lab.LabAudioAvailability
import app.sirrak.core.lab.LabAudioFailure
import app.sirrak.core.lab.LabAudioPhase
import app.sirrak.core.lab.LabAudioResult
import app.sirrak.core.lab.LabAudioService
import app.sirrak.core.runtime.AppConfig
import app.sirrak.core.runtime.AppContext
import app.sirrak.core.runtime.ThemeMode
import app.sirrak.core.speech.DictationLanguage
import app.sirrak.core.speech.SpeechModel
import app.sirrak.core.speech.SpeechModelFile
import app.sirrak.core.speech.SpeechModelStore
import app.sirrak.core.speech.TranscriptionEngine
import app.sirrak.core.speech.TranscriptionResult
import app.sirrak.core.speech.TranscriptionStatus
import app.sirrak.core.speech.WavCodec
import app.sirrak.feature.lab.LabAudioScreen
import app.sirrak.feature.lab.R as LabR
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runners.model.InitializationError
import org.junit.runner.RunWith

/**
 * M4 end-to-end proof for the Lab audio task: the host service decodes a real 60 s WAV picked through a
 * content URI and transcribes it in four windows (the regression for the 29.5 s AAR truncation), and the
 * page renders the result, copies it and routes a missing model to the Library. The recogniser is a fake
 * engine here - a real Whisper model on this emulator is optional evidence, not the acceptance boundary.
 */
@RunWith(AndroidJUnit4::class)
class LabAudioDeviceTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val engine = FakeEngine()
    private val model = SpeechModel(
        id = "fake-model",
        displayName = "Fake",
        engineId = "fake",
        encoderPath = "encoder.onnx",
        decoderPath = "decoder.onnx",
        tokensPath = "tokens.txt",
        sizeBytes = 1L,
    )
    private val store = FakeStore(model)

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
            return TranscriptionResult.Success("part" + calls, null, 20_000L, 1L)
        }
    }

    private class FakeStore(private val model: SpeechModel) : SpeechModelStore {
        override val models = MutableStateFlow(listOf(model))
        override val selected = MutableStateFlow<SpeechModel?>(model)
        override fun select(modelId: String?) = Unit
        override suspend fun import(files: List<SpeechModelFile>) = error("not used")
        override fun delete(model: SpeechModel) = Unit
    }

    private fun longWavUri(seconds: Int): String {
        val directory = File(context.cacheDir, "captures").apply { mkdirs() }
        val file = File(directory, "lab-audio-test.wav")
        val samples = ShortArray(seconds * 16_000)
        file.writeBytes(WavCodec.writePcm16(samples, 16_000))
        return FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file).toString()
    }

    @Test
    fun theServiceDecodesAndWindowsALongPickedFile() = runBlocking {
        val service = AndroidLabAudioService(
            context = context,
            engine = { engine },
            models = { store },
            language = { DictationLanguage.AUTO },
        )
        assertEquals(LabAudioAvailability.Ready, service.availability())
        var chunks = 0 to 0
        val result = service.transcribe(
            uri = longWavUri(seconds = 60),
            onPhase = {},
            onProgress = { done, total -> chunks = done to total },
        )
        assertTrue("the service must transcribe the picked file: " + result, result is LabAudioResult.Done)
        val done = result as LabAudioResult.Done
        assertEquals("a 60 s file must be four 20 s / 1 s windows", 4, done.chunks)
        assertEquals(4, engine.calls)
        assertTrue("the tail window must be transcribed, not truncated at 29.5 s: " + done.text, done.text.contains("part4"))
        assertEquals(4 to 4, chunks)
        assertTrue("the decoded duration must be near 60 s, was " + done.durationMs, done.durationMs in 58_000L..61_000L)
    }

    @Test
    fun aFileOverTheTenMinuteLimitIsRefusedBeforeItIsDecoded() = runBlocking {
        val service = AndroidLabAudioService(
            context = context,
            engine = { engine },
            models = { store },
            language = { DictationLanguage.AUTO },
        )
        val started = System.currentTimeMillis()
        val result = service.transcribe(uri = longWavUri(seconds = 601), onPhase = {}, onProgress = { _, _ -> })
        val elapsed = System.currentTimeMillis() - started
        assertEquals("a 601 s file must be named too long: " + result, LabAudioResult.Failed(LabAudioFailure.TOO_LONG), result)
        assertEquals("the recogniser must not run for a refused file", 0, engine.calls)
        assertTrue("the refusal must come from the container header, not after decoding, took " + elapsed + " ms", elapsed < 8_000L)
    }

    @Test
    fun aMissingSpeechModelSendsTheUserToTheVoiceSettings() {
        var openedVoiceSettings = false
        compose.setContent {
            CompositionLocalProvider(LocalAppContext provides AppContext(AppConfig())) {
                SirrakTheme(mode = ThemeMode.SYSTEM) {
                    LabAudioScreen(
                        service = object : LabAudioService {
                            override fun availability() = LabAudioAvailability.MissingModel
                            override suspend fun transcribe(
                                uri: String,
                                onPhase: (LabAudioPhase) -> Unit,
                                onProgress: (done: Int, total: Int) -> Unit,
                            ) = LabAudioResult.Failed(app.sirrak.core.lab.LabAudioFailure.FAILED)
                        },
                        onBack = {},
                        onOpenSpeechSettings = { openedVoiceSettings = true },
                    )
                }
            }
        }
        compose.onNodeWithText(context.getString(LabR.string.lab_audio_open_settings))
            .performScrollTo()
            .performClick()
        assertTrue("the button must open Settings > Voice", openedVoiceSettings)
    }

    @Test
    fun thePageShowsTheTranscriptionAndCopiesIt() {
        val service = object : LabAudioService {
            override fun availability() = LabAudioAvailability.Ready
            override suspend fun transcribe(
                uri: String,
                onPhase: (LabAudioPhase) -> Unit,
                onProgress: (done: Int, total: Int) -> Unit,
            ): LabAudioResult {
                onPhase(LabAudioPhase.TRANSCRIBING)
                onProgress(1, 2)
                onProgress(2, 2)
                return LabAudioResult.Done("هذا نص تجريبي من ملف صوتي طويل.", 2, 45_000L)
            }
        }
        compose.setContent {
            CompositionLocalProvider(LocalAppContext provides AppContext(AppConfig())) {
                SirrakTheme(mode = ThemeMode.SYSTEM) {
                    LabAudioScreen(
                        service = service,
                        onBack = {},
                        onOpenSpeechSettings = {},
                        initialUri = "content://test/recording",
                        initialName = "recording.wav",
                    )
                }
            }
        }
        compose.onNode(hasText(context.getString(LabR.string.lab_audio_transcribe)) and hasClickAction())
            .performScrollTo()
            .performClick()
        compose.onNode(hasSetTextAction()).performScrollTo()
        val fieldText = compose.onNode(hasSetTextAction())
            .fetchSemanticsNode()
            .config[SemanticsProperties.EditableText]
            .text
        assertTrue("the page must show the transcription: " + fieldText, fieldText.contains("نص تجريبي"))
        compose.onNodeWithText(context.getString(LabR.string.lab_result_copy))
            .performScrollTo()
            .performClick()
        compose.onNodeWithText(context.getString(LabR.string.lab_result_copied))
            .performScrollTo()
            .assertIsDisplayed()
    }
}
