package app.sirrak

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.sirrak.core.design.LocalAppContext
import app.sirrak.core.design.SirrakTheme
import app.sirrak.core.lab.LabAudioAvailability
import app.sirrak.core.lab.LabAudioPhase
import app.sirrak.core.lab.LabAudioResult
import app.sirrak.core.lab.LabAudioService
import app.sirrak.core.runtime.AppConfig
import app.sirrak.core.runtime.AppContext
import app.sirrak.core.runtime.ThemeMode
import app.sirrak.feature.lab.LabAudioScreen
import app.sirrak.feature.lab.R as LabR
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * SC-N-08: Lab audio's availability is read again when the page resumes. The speech model is installed
 * in Settings, which sits on top of this page, so a snapshot taken at composition left the card saying
 * "needs a model" after the user had just installed one.
 */
@RunWith(AndroidJUnit4::class)
class LabAudioAvailabilityDeviceTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val missingModelLabel = context.getString(LabR.string.lab_audio_need_model)
    private val readyLabel = context.getString(LabR.string.lab_audio_empty)

    private class FakeService(var current: LabAudioAvailability) : LabAudioService {
        override fun availability(): LabAudioAvailability = current

        override suspend fun transcribe(
            uri: String,
            onPhase: (LabAudioPhase) -> Unit,
            onProgress: (done: Int, total: Int) -> Unit,
        ): LabAudioResult = error("the availability test never transcribes")
    }

    @Test
    fun availabilityIsReadAgainWhenThePageResumes() {
        val service = FakeService(LabAudioAvailability.MissingModel)
        compose.setContent {
            CompositionLocalProvider(LocalAppContext provides AppContext(AppConfig())) {
                SirrakTheme(mode = ThemeMode.SYSTEM) {
                    LabAudioScreen(service = service, onBack = {}, onOpenSpeechSettings = {})
                }
            }
        }
        compose.onNodeWithText(missingModelLabel).assertIsDisplayed()

        // The user installs the model behind the page; coming back is the resume the page now observes.
        service.current = LabAudioAvailability.Ready
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)

        compose.onNodeWithText(readyLabel).assertIsDisplayed()
    }
}
