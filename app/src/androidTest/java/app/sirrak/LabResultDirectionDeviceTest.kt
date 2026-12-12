package app.sirrak

import android.graphics.Bitmap
import android.graphics.Color
import android.util.Log
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.sirrak.core.design.LocalAppContext
import app.sirrak.core.design.SirrakTheme
import app.sirrak.core.lab.LabImage
import app.sirrak.core.lab.LabOcrResult
import app.sirrak.core.lab.LabOcrService
import app.sirrak.core.runtime.AppConfig
import app.sirrak.core.runtime.AppContext
import app.sirrak.core.runtime.ThemeMode
import app.sirrak.feature.lab.LabOcrScreen
import app.sirrak.feature.lab.LAB_RESULT_FIELD_TAG
import app.sirrak.feature.lab.R as LabR
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A11Y-P1-06: the Lab result field follows its content, not the page chrome. Both tests run the page
 * with a fake engine (the OCR engine itself is covered by LabOcrScreenDeviceTest), capture the real
 * field pixels and read the ink centroid: English text must sit on the left half, Arabic on the right.
 * The forced-RTL field this replaces put the English centroid on the right, so the assertion is a
 * regression guard, not a proxy. Captures are written to the app's external files directory for the
 * release record's evidence.
 */
@RunWith(AndroidJUnit4::class)
class LabResultDirectionDeviceTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val extractLabel = context.getString(LabR.string.lab_ocr_extract)

    @Test
    fun anEnglishResultIsLaidOutLeftToRight() {
        showResult(ENGLISH)
        val centroid = captureField("english-result.png")
        Log.i(TAG, "english ink centroid=$centroid")
        assertTrue(
            "an English result must be laid out LTR (ink centroid $centroid was not on the left half)",
            centroid < 0.5f,
        )
    }

    @Test
    fun anArabicResultIsLaidOutRightToLeft() {
        showResult(ARABIC)
        val centroid = captureField("arabic-result.png")
        Log.i(TAG, "arabic ink centroid=$centroid")
        assertTrue(
            "an Arabic result must stay RTL (ink centroid $centroid was not on the right half)",
            centroid > 0.5f,
        )
    }

    private fun showResult(text: String) {
        val engine = object : LabOcrService {
            override suspend fun extract(image: LabImage): LabOcrResult =
                LabOcrResult(text, text.lines(), 1, 1, 0L)
        }
        val bytes = InstrumentationRegistry.getInstrumentation().context.assets
            .open("tess/msa_clean.png").use { it.readBytes() }
        compose.setContent {
            CompositionLocalProvider(LocalAppContext provides AppContext(AppConfig())) {
                SirrakTheme(mode = ThemeMode.LIGHT) {
                    LabOcrScreen(
                        engine = engine,
                        onBack = {},
                        initialImage = LabImage(bytes, "image/png"),
                    )
                }
            }
        }
        compose.onNode(hasText(extractLabel) and hasClickAction()).performClick()
        compose.waitUntil(timeoutMillis = 30_000L) {
            compose.onAllNodesWithTag(LAB_RESULT_FIELD_TAG).fetchSemanticsNodes().isNotEmpty()
        }
    }

    /** Saves the field as a PNG artifact and returns the x centre of its dark ink as a fraction. */
    private fun captureField(fileName: String): Float {
        val bitmap = compose.onNodeWithTag(LAB_RESULT_FIELD_TAG).captureToImage().asAndroidBitmap()
        val directory = File(context.getExternalFilesDir(null), "lab-direction").apply { mkdirs() }
        val target = File(directory, fileName)
        FileOutputStream(target).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        Log.i(TAG, "capture=" + target.absolutePath)
        var sum = 0.0
        var count = 0
        for (y in 0 until bitmap.height step 2) {
            for (x in 0 until bitmap.width step 2) {
                val pixel = bitmap.getPixel(x, y)
                val luminance = (0.299 * Color.red(pixel) + 0.587 * Color.green(pixel) +
                    0.114 * Color.blue(pixel)) / 255.0
                if (luminance < 0.6) {
                    sum += x
                    count++
                }
            }
        }
        return if (count == 0) 0.5f else (sum / count / bitmap.width).toFloat()
    }

    private companion object {
        const val TAG = "LabResultDirection"
        const val ENGLISH = "The quick brown fox jumps over the lazy dog. " +
            "This page was photographed in English and the extracted text must read left to right."
        const val ARABIC = "القياس والاستنباط في أصول الفقه: النص المستخرج من الصفحة العربية " +
            "يُقرأ من اليمين إلى اليسار، وهذا هو الأصل في واجهة التطبيق."
    }
}
