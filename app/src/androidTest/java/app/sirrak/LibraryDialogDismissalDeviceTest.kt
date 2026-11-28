package app.sirrak

import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * B6-O3: the confirmation dialog keeps its modal surface and every dismissal path is proven — the
 * explicit cancel, the confirm button (exactly once), the system back gesture and a tap outside.
 *
 * The dialog under test is the real [TightFitConfirmDialog] used by the Library, not a copy: the
 * production host below closes it exactly the way the Library does, then records which exit ran.
 * These are device tests because dismissal depends on the platform Dialog window (outside touch and
 * back are delivered by the window manager), which a JVM test cannot host.
 */
@RunWith(AndroidJUnit4::class)
class LibraryDialogDismissalDeviceTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val title = context.getString(R.string.library_fit_tight_confirm_title)
    private val confirmLabel = context.getString(R.string.library_fit_tight_confirm)
    private val cancelLabel = context.getString(R.string.library_fit_cancel)

    private class Exits {
        val confirmed = AtomicInteger()
        val dismissed = AtomicInteger()
    }

    @Composable
    private fun DialogHost(exits: Exits) {
        var open by remember { mutableStateOf(true) }
        if (open) {
            TightFitConfirmDialog(
                fileBytesLabel = "4.0 GB",
                footprintMb = 3_000L,
                onConfirm = {
                    open = false
                    exits.confirmed.incrementAndGet()
                },
                onDismiss = {
                    open = false
                    exits.dismissed.incrementAndGet()
                },
            )
        }
    }

    private fun showDialog(exits: Exits) {
        compose.setContent { DialogHost(exits) }
        compose.onNodeWithText(title).assertIsDisplayed()
    }

    @Test
    fun cancelButtonDismissesWithoutConfirming() {
        val exits = Exits()
        showDialog(exits)

        compose.onNodeWithText(cancelLabel).performClick()
        compose.waitForIdle()

        compose.onNodeWithText(title).assertDoesNotExist()
        assertEquals(0, exits.confirmed.get())
        assertEquals(1, exits.dismissed.get())
    }

    @Test
    fun confirmButtonRunsItsActionExactlyOnce() {
        val exits = Exits()
        showDialog(exits)

        compose.onNodeWithText(confirmLabel).performClick()
        compose.waitForIdle()

        compose.onNodeWithText(title).assertDoesNotExist()
        assertEquals(1, exits.confirmed.get())
        assertEquals(0, exits.dismissed.get())
    }

    @Test
    fun systemBackDismissesAsCancel() {
        val exits = Exits()
        showDialog(exits)

        // Delivered on the instrumentation thread, like a real back gesture to the dialog window.
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.waitUntil(timeoutMillis = 2_000L) { exits.dismissed.get() == 1 }

        compose.onNodeWithText(title).assertDoesNotExist()
        assertEquals(0, exits.confirmed.get())
        assertEquals(1, exits.dismissed.get())
    }

    @Test
    fun tapOutsideDismissesAsCancel() {
        val exits = Exits()
        showDialog(exits)

        tapOutsideDialog()
        compose.waitUntil(timeoutMillis = 2_000L) { exits.dismissed.get() == 1 }

        compose.onNodeWithText(title).assertDoesNotExist()
        assertEquals(0, exits.confirmed.get())
        assertEquals(1, exits.dismissed.get())
    }

    /** A tap on the dimmed area: outside the dialog content, inside the screen. */
    private fun tapOutsideDialog() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val now = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, 6f, 240f, 0)
        val up = MotionEvent.obtain(now, now + 16L, MotionEvent.ACTION_UP, 6f, 240f, 0)
        try {
            instrumentation.sendPointerSync(down)
            instrumentation.sendPointerSync(up)
        } finally {
            down.recycle()
            up.recycle()
        }
    }
}
