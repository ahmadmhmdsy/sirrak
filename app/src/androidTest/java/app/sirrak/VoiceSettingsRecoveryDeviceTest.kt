package app.sirrak

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.sirrak.core.design.LocalAppContext
import app.sirrak.core.design.SettingsRow
import app.sirrak.core.design.SirrakTheme
import app.sirrak.core.runtime.AppConfig
import app.sirrak.core.runtime.AppContext
import app.sirrak.core.runtime.ThemeMode
import app.sirrak.core.speech.DictationLanguage
import app.sirrak.core.speech.DictationMode
import app.sirrak.core.speech.DictationSettings
import app.sirrak.core.speech.SpeechModel
import app.sirrak.core.speech.SpeechModelFile
import app.sirrak.core.speech.SpeechModelStore
import app.sirrak.core.speech.TranscriptionEngine
import app.sirrak.core.speech.TranscriptionResult
import app.sirrak.core.speech.TranscriptionStatus
import app.sirrak.feature.voice.VoiceSettingsSection
import app.sirrak.feature.voice.R as VoiceR
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * SC-N-03: a speech engine that failed to load used to be a dead end in Settings > Voice — the row
 * said «تعذّر التحميل», named no reason and offered no retry, so delete-and-re-import was the only
 * discoverable recovery. The card now says what failed and retries the load in place. The second
 * test pins the affordance the F-12 fix relies on: a settings row can be disabled, not just a no-op.
 */
@RunWith(AndroidJUnit4::class)
class VoiceSettingsRecoveryDeviceTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val model = SpeechModel(
        id = "whisper-recovery-test",
        displayName = "Whisper recovery test",
        engineId = "sherpa-whisper",
        encoderPath = "/tmp/encoder.onnx",
        decoderPath = "/tmp/decoder.onnx",
        tokensPath = "/tmp/tokens.txt",
        sizeBytes = 1_048_576,
    )

    private class FakeEngine : TranscriptionEngine {
        override val id: String = "fake-engine"
        override val displayName: String = "Fake engine"
        override val status = MutableStateFlow(TranscriptionStatus.FAILED)
        override val loadedModelId = MutableStateFlow<String?>(null)
        var loads = 0

        override suspend fun load(model: SpeechModel) = load(model, DictationLanguage.AUTO)

        override suspend fun load(model: SpeechModel, language: DictationLanguage) {
            loads++
            loadedModelId.value = model.id
            status.value = TranscriptionStatus.READY
        }

        override fun unload() {
            loadedModelId.value = null
            status.value = TranscriptionStatus.UNLOADED
        }

        override suspend fun transcribe(wav: ByteArray, language: DictationLanguage): TranscriptionResult =
            TranscriptionResult.Failure(app.sirrak.core.speech.SpeechReasons.TRANSCRIPTION_FAILED)
    }

    private class FakeStore(initial: SpeechModel) : SpeechModelStore {
        override val models: StateFlow<List<SpeechModel>> = MutableStateFlow(listOf(initial))
        override val selected: StateFlow<SpeechModel?> = MutableStateFlow(initial)
        override fun select(modelId: String?) = Unit
        override suspend fun import(files: List<SpeechModelFile>): Result<SpeechModel> =
            Result.failure(UnsupportedOperationException("the recovery test never imports"))
        override fun delete(model: SpeechModel) = Unit
    }

    private class FakeSettings : DictationSettings {
        override val language = MutableStateFlow(DictationLanguage.AUTO)
        override val mode = MutableStateFlow(DictationMode.TOGGLE)
        override fun setLanguage(language: DictationLanguage) = Unit
        override fun setMode(mode: DictationMode) = Unit
    }

    @Test
    fun aFailedEngineLoadNamesTheReasonAndRetriesInPlace() {
        val engine = FakeEngine()
        compose.setContent {
            CompositionLocalProvider(LocalAppContext provides AppContext(AppConfig())) {
                SirrakTheme(mode = ThemeMode.SYSTEM) {
                    VoiceSettingsSection(
                        engine = engine,
                        models = FakeStore(model),
                        settings = FakeSettings(),
                    )
                }
            }
        }

        compose.onNodeWithText(context.getString(VoiceR.string.dictation_reason_engine_load))
            .assertIsDisplayed()
        compose.onNodeWithText(context.getString(VoiceR.string.dictation_retry_load)).performClick()
        compose.waitUntil(5_000) { engine.status.value == TranscriptionStatus.READY }
        compose.onNodeWithText(context.getString(VoiceR.string.dictation_status_ready))
            .assertIsDisplayed()
        org.junit.Assert.assertEquals(1, engine.loads)
    }

    @Test
    fun aDisabledSettingsRowIsAnnouncedAsDisabled() {
        val label = "row that is refused while a write runs"
        compose.setContent {
            CompositionLocalProvider(LocalAppContext provides AppContext(AppConfig())) {
                SirrakTheme(mode = ThemeMode.SYSTEM) {
                    SettingsRow(label = label, onClick = {}, enabled = false)
                }
            }
        }
        compose.onNodeWithText(label).assertIsDisplayed().assertIsNotEnabled()
    }
}
