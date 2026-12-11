package app.sirrak

import android.util.Log
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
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
import app.sirrak.core.lab.LabImage
import app.sirrak.core.lab.LabTasks
import app.sirrak.core.runtime.AppConfig
import app.sirrak.core.runtime.AppContext
import app.sirrak.core.runtime.ThemeMode
import app.sirrak.engine.ocr.TesseractOcrEngine
import app.sirrak.feature.lab.LabOcrScreen
import app.sirrak.feature.lab.LabScreen
import app.sirrak.feature.lab.R as LabR
import java.io.File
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
    private val taskTitle = context.getString(LabR.string.lab_task_ocr_title)

    @Test
    fun taskListOpensTheOcrTask() {
        var opened: String? = null
        compose.setContent {
            CompositionLocalProvider(LocalAppContext provides AppContext(AppConfig())) {
                SirrakTheme(mode = ThemeMode.SYSTEM) {
                    LabScreen(tasks = listOf(LabTasks.OCR_ID), onOpenTask = { opened = it })
                }
            }
        }
        compose.onNodeWithText(taskTitle).assertIsDisplayed()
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
