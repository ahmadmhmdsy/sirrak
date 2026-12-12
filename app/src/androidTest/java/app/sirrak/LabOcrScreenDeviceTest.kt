package app.sirrak

import android.util.Log
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.sirrak.core.design.LocalAppContext
import app.sirrak.core.design.SirrakTheme
import app.sirrak.core.lab.LabAudioLimits
import app.sirrak.core.lab.LabImage
import app.sirrak.core.lab.LabOcrException
import app.sirrak.core.lab.LabOcrFailure
import app.sirrak.core.lab.LabOcrResult
import app.sirrak.core.lab.LabOcrService
import app.sirrak.core.lab.LabTasks
import app.sirrak.core.runtime.AppConfig
import app.sirrak.core.runtime.AppContext
import app.sirrak.core.runtime.ThemeMode
import app.sirrak.engine.ocr.TesseractOcrEngine
import app.sirrak.feature.lab.LabOcrScreen
import app.sirrak.feature.lab.LabScreen
import app.sirrak.feature.lab.R as LabR
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * M2 end-to-end UI proof for the Lab: the task list opens the OCR page, and the page's own button runs
 * the real :engine:ocr engine behind the :core:lab seam on a bundled sample page, then copies the
 * editable result. The system pickers are separate activities and are not part of this test; the page
 * receives the bundled page through its [LabOcrScreen] test seam instead.
 */
@RunWith(AndroidJUnit4::class)
class LabOcrScreenDeviceTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val testAssets = InstrumentationRegistry.getInstrumentation().context.assets
    private val extractLabel = context.getString(LabR.string.lab_ocr_extract)
    private val copyLabel = context.getString(LabR.string.lab_result_copy)
    private val copiedLabel = context.getString(LabR.string.lab_result_copied)
    private val extractingLabel = context.getString(LabR.string.lab_ocr_extracting)
    private val cancelLabel = context.getString(LabR.string.lab_ocr_cancel)
    private val cancelledLabel = context.getString(LabR.string.lab_ocr_cancelled)
    private val anotherLabel = context.getString(LabR.string.lab_ocr_another)
    private val modelErrorLabel = context.getString(LabR.string.lab_ocr_error_model)
    private val taskTitle = context.getString(LabR.string.lab_task_ocr_title)

    @Test
    fun taskListOpensTheOcrTask() {
        var opened: String? = null
        compose.setContent {
            CompositionLocalProvider(LocalAppContext provides AppContext(AppConfig())) {
                SirrakTheme(mode = ThemeMode.SYSTEM) {
                    LabScreen(
                        tasks = listOf(LabTasks.OCR_ID, LabTasks.AUDIO_TRANSCRIBE_ID),
                        onOpenTask = { opened = it },
                    )
                }
            }
        }
        compose.onNodeWithText(taskTitle).assertIsDisplayed()
        // A11Y-P2-01: the audio card's limits line carries real numbers from LabAudioLimits; the
        // shipped 2.2.8 card printed the raw "%1$d / %2$d" placeholders instead of 10 and 100. The
        // expected text is built from the same resource and limits the card uses, so the assertion
        // does not depend on the app language or digit localisation.
        val audioLimits = context.getString(
            LabR.string.lab_task_audio_limits,
            (LabAudioLimits.MAX_DURATION_MS / 60_000L).toInt(),
            (LabAudioLimits.MAX_BYTES / (1024L * 1024L)).toInt(),
        )
        compose.onAllNodes(hasText(audioLimits, substring = true)).fetchSemanticsNodes()
            .let { assertTrue("the audio card must print its formatted limits: " + audioLimits, it.isNotEmpty()) }
        compose.onAllNodes(hasText("%1$", substring = true)).assertCountEquals(0)
        compose.onNodeWithText(taskTitle).performClick()
        compose.waitForIdle()
        assertTrue("the card must open the registered task id", opened == LabTasks.OCR_ID)
    }

    @Test
    fun thePageRunsTheRealEngineAndCopiesTheEditedResult() {
        val bytes = testAssets.open("tess/msa_clean.png").use { it.readBytes() }
        compose.setContent {
            CompositionLocalProvider(LocalAppContext provides AppContext(AppConfig())) {
                SirrakTheme(mode = ThemeMode.SYSTEM) {
                    LabOcrScreen(
                        engine = TesseractOcrEngine(context),
                        onBack = {},
                        initialImage = LabImage(bytes, "image/png"),
                    )
                }
            }
        }
        // The page title carries the same words as the button; pick the clickable one.
        compose.onNode(hasText(extractLabel) and hasClickAction()).assertIsDisplayed().performClick()

        // The engine needs a few seconds on the emulator; the page shows an indeterminate state.
        compose.waitUntil(timeoutMillis = 90_000L) {
            compose.onAllNodesWithText(copyLabel).fetchSemanticsNodes().isNotEmpty()
        }
        // The result field is editable and holds the engine's Arabic text before copying.
        val fieldText = compose.onNode(hasSetTextAction())
            .fetchSemanticsNode()
            .config[SemanticsProperties.EditableText]
            .text
        assertTrue("the extracted text is too short: " + fieldText, fieldText.length >= 15)
        assertTrue(
            "the extracted text must contain Arabic letters, not a placeholder",
            fieldText.any { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.ARABIC },
        )
        // E4 evidence: app-process peak RSS during the real page run (instrumentation process; upper bound).
        Log.i(TAG, "ocr ui rssPeakKb=" + peakRssKb() + " textChars=" + fieldText.length)
        compose.onNodeWithText(copyLabel).performScrollTo().performClick()
        compose.onNodeWithText(copiedLabel).performScrollTo().assertIsDisplayed()
        // a11y P1-02: the confirmation is a polite live region, so TalkBack reads it without focus.
        compose.onNodeWithText(copiedLabel).assert(
            SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite),
        )
    }

    @Test
    fun theWorkingStateIsAnnouncedAndTheRunCanBeStopped() {
        val gate = CompletableDeferred<Unit>()
        val engine = object : LabOcrService {
            override suspend fun extract(image: LabImage): LabOcrResult {
                gate.await()
                return LabOcrResult("نص تجريبي", listOf("نص تجريبي"), 1, 1, 0L)
            }
        }
        val bytes = testAssets.open("tess/msa_clean.png").use { it.readBytes() }
        compose.setContent {
            CompositionLocalProvider(LocalAppContext provides AppContext(AppConfig())) {
                SirrakTheme(mode = ThemeMode.SYSTEM) {
                    LabOcrScreen(engine = engine, onBack = {}, initialImage = LabImage(bytes, "image/png"))
                }
            }
        }
        compose.onNode(hasText(extractLabel) and hasClickAction()).assertIsDisplayed().performClick()
        compose.waitUntil(timeoutMillis = 20_000L) {
            compose.onAllNodesWithText(extractingLabel).fetchSemanticsNodes().isNotEmpty()
        }
        // a11y P1-02: start is a polite live region.
        compose.onNodeWithText(extractingLabel).assert(
            SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite),
        )
        // SC-N-04: another image stays unavailable while the run is in flight.
        compose.onNodeWithText(anotherLabel).performScrollTo().assertIsNotEnabled()
        // IX-F-07: the page can stop its own run without leaving.
        compose.onNodeWithText(cancelLabel).performScrollTo().performClick()
        compose.waitUntil(timeoutMillis = 20_000L) {
            compose.onAllNodesWithText(cancelledLabel).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(cancelledLabel).performScrollTo().assertIsDisplayed().assert(
            SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite),
        )
        compose.onAllNodesWithText(extractingLabel).assertCountEquals(0)
        gate.complete(Unit)
    }

    @Test
    fun aFailedExtractionIsAnnouncedByALiveRegion() {
        val engine = object : LabOcrService {
            override suspend fun extract(image: LabImage): LabOcrResult =
                throw LabOcrException(LabOcrFailure.MODEL_MISSING, "no model on this device")
        }
        val bytes = testAssets.open("tess/msa_clean.png").use { it.readBytes() }
        compose.setContent {
            CompositionLocalProvider(LocalAppContext provides AppContext(AppConfig())) {
                SirrakTheme(mode = ThemeMode.SYSTEM) {
                    LabOcrScreen(engine = engine, onBack = {}, initialImage = LabImage(bytes, "image/png"))
                }
            }
        }
        compose.onNode(hasText(extractLabel) and hasClickAction()).assertIsDisplayed().performClick()
        compose.waitUntil(timeoutMillis = 20_000L) {
            compose.onAllNodesWithText(modelErrorLabel).fetchSemanticsNodes().isNotEmpty()
        }
        // a11y P1-02: failure is a polite live region too.
        compose.onNodeWithText(modelErrorLabel).assert(
            SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite),
        )
    }

    private fun peakRssKb(): Long = runCatching {
        File("/proc/self/status").readLines()
            .firstOrNull { it.startsWith("VmHWM:") }
            ?.filter { it.isDigit() }
            ?.toLongOrNull()
    }.getOrNull() ?: 0L

    private companion object {
        const val TAG = "LabOcrScreenDeviceTest"
    }
}
