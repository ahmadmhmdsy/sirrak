package app.sirrak

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.sirrak.core.runtime.UpdateRelease

/**
 * One notification channel for the optional update check. Deliberately separate from the download
 * channels: a reader may want release news without download progress, and Android's per-channel
 * switches then stay meaningful.
 *
 * The tap opens the public release page in the browser rather than a Play Store listing, because the
 * APK this project ships is installed outside Play (the founder's requirement for 2.4.0). The
 * notification carries no text from the release body; the page is the source.
 */
object UpdateNotifications {

    const val CHANNEL = "app_updates"

    /** One slot per release: a later release replaces the previous announcement. */
    const val AVAILABLE_ID = 4110

    fun createChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL) != null) return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL,
                context.getString(R.string.update_notification_channel),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.update_notification_channel_description)
                setSound(null, null)
                enableVibration(false)
                setShowBadge(true)
            },
        )
    }

    /** True when the announcement would actually be seen; the settings page says so when it is not. */
    fun enabled(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        val manager = context.getSystemService(NotificationManager::class.java) ?: return true
        val channel = manager.getNotificationChannel(CHANNEL) ?: return true
        return channel.importance != NotificationManager.IMPORTANCE_NONE
    }

    /** The browser intent the tap sends; separate so a JVM test can prove its target. */
    internal fun releasePageIntent(release: UpdateRelease): Intent =
        Intent(Intent.ACTION_VIEW, Uri.parse(release.releaseUrl))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Posts the "newer release" announcement; a denied permission makes this a silent no-op. */
    fun available(context: Context, release: UpdateRelease) {
        if (!enabled(context)) return
        val open = releasePageIntent(release)
        val pending = PendingIntent.getActivity(
            context,
            0,
            open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle(context.getString(R.string.update_notification_title, release.versionName))
            .setContentText(context.getString(R.string.update_notification_text))
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(context.getString(R.string.update_notification_text)),
            )
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(AVAILABLE_ID, notification)
        }
    }
}
