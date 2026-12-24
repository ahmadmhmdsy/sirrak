package app.sirrak

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.sirrak.core.runtime.UpdateRelease
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The tap on the update announcement must open the public release page in a browser; the app never
 * installs anything itself. Runs on the emulator because a JVM test cannot build a real Intent.
 */
@RunWith(AndroidJUnit4::class)
class UpdateNotificationDeviceTest {

    @Test
    fun postedNotificationCarriesTheReleasePageIntent() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            instrumentation.uiAutomation.grantRuntimePermission(
                context.packageName,
                Manifest.permission.POST_NOTIFICATIONS,
            )
        }
        UpdateNotifications.createChannel(context)
        val release = UpdateRelease(
            versionName = "9.9.9",
            tagName = "v9.9.9",
            releaseUrl = "https://github.com/ahmadmhmdsy/sirrak/releases/tag/v9.9.9",
        )
        val page = UpdateNotifications.releasePageIntent(release)
        assertEquals(Intent.ACTION_VIEW, page.action)
        assertEquals(release.releaseUrl, page.dataString)
        assertTrue(page.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)

        UpdateNotifications.available(context, release)
        val manager = context.getSystemService(NotificationManager::class.java)
        // Posting is asynchronous: the system may list the notification a moment after notify() returns.
        val deadline = SystemClock.elapsedRealtime() + 5_000L
        var posted = manager.activeNotifications.firstOrNull { it.id == UpdateNotifications.AVAILABLE_ID }
        while (posted == null && SystemClock.elapsedRealtime() < deadline) {
            SystemClock.sleep(50)
            posted = manager.activeNotifications.firstOrNull { it.id == UpdateNotifications.AVAILABLE_ID }
        }
        assertNotNull("the update notification was not posted", posted)
        assertEquals(UpdateNotifications.CHANNEL, posted!!.notification.channelId)
        assertNotNull("the announcement has no tap target", posted.notification.contentIntent)
        assertTrue(posted.notification.extras.getCharSequence("android.title").toString().contains("9.9.9"))
        manager.cancel(UpdateNotifications.AVAILABLE_ID)
    }
}
