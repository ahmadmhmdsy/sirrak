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
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/**
 * 2.1.0: one owner for every download notification and for the question "can the user see one?".
 *
 * Before this, the progress channel was created lazily by [DownloadService] and no result was ever
 * posted: the service removed its notification on any terminal phase and the only "finished" signal
 * was a Libraries-only banner. Two consequences were visible in the 2026-12-10 device report: a
 * finish could be completely silent, and a denied POST_NOTIFICATIONS grant hid every download signal
 * with nothing in the app explaining it.
 *
 * The result channel is deliberately separate from the progress channel: the progress notification is
 * ongoing and silent, while a result should stay in the shade until the reader opens or dismisses it.
 * Both are silent (importance DEFAULT with no sound) so a download never interrupts dictation or a
 * written answer.
 */
object DownloadNotifications {

    /** The ongoing progress notification channel; the id predates 2.1.0 and must not change. */
    const val PROGRESS_CHANNEL = "model_downloads"

    /** A completed/failed transfer, auto-cancelled when tapped; separate switch in Android settings. */
    const val RESULTS_CHANNEL = "download_results"

    /** One result slot per outcome: a later result replaces the previous one instead of stacking. */
    const val COMPLETED_ID = 4103
    const val FAILED_ID = 4104

    /** SI-P1-3: the bytes arrived but the install was rejected; not a download failure. */
    const val NOT_INSTALLED_ID = 4109

    /**
     * IX-F-10: the extra a result notification carries so its tap lands on the in-app place the
     * result belongs to. Absent means an ordinary app open.
     */
    const val EXTRA_LANDING = "app.sirrak.extra.NOTIFICATION_LANDING"

    /** Speech models get their own slots: installing a Whisper set must not overwrite a model result. */
    const val SPEECH_COMPLETED_ID = 4105
    const val SPEECH_FAILED_ID = 4106

    /** Embedding models get their own slots too, for the same reason. */
    const val EMBEDDING_COMPLETED_ID = 4107
    const val EMBEDDING_FAILED_ID = 4108

    /**
     * Creates both channels. Called from [SirrakApplication] so Android settings lists them even before
     * a first download, and from the service before it promotes itself.
     */
    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(PROGRESS_CHANNEL) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    PROGRESS_CHANNEL,
                    context.getString(R.string.download_notification_channel),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = context.getString(R.string.download_notification_channel_description)
                    setShowBadge(false)
                },
            )
        }
        if (manager.getNotificationChannel(RESULTS_CHANNEL) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    RESULTS_CHANNEL,
                    context.getString(R.string.download_result_channel),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = context.getString(R.string.download_result_channel_description)
                    setSound(null, null)
                    enableVibration(false)
                    setShowBadge(false)
                },
            )
        }
    }

    /**
     * True when every download notification would actually be seen: Android 13+ runtime grant, the
     * app's own switch, and neither download channel blocked. Both channels count, because a card that
     * promised working notifications while the progress one was blocked would be its own silent lie.
     */
    fun enabled(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        val manager = context.getSystemService(NotificationManager::class.java) ?: return true
        return listOf(PROGRESS_CHANNEL, RESULTS_CHANNEL).all { id ->
            val channel = manager.getNotificationChannel(id) ?: return@all true
            channel.importance != NotificationManager.IMPORTANCE_NONE
        }
    }

    /** Opens this app's notification settings, where a denied grant or a blocked channel is fixed. */
    fun openSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .setData(Uri.fromParts("package", context.packageName, null))
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    /** A verified download was imported into the model store. Tapping lands on Library > Downloads. */
    fun completed(context: Context, displayName: String) {
        post(
            context = context,
            id = COMPLETED_ID,
            title = context.getString(R.string.download_result_completed_title),
            text = context.getString(R.string.download_result_completed_text, displayName),
            landing = NotificationLanding.LIBRARY_DOWNLOADS,
        )
    }

    /** SI-P1-3: the download finished; only the import into the model store failed. */
    fun notInstalled(context: Context, displayName: String) {
        post(
            context = context,
            id = NOT_INSTALLED_ID,
            title = context.getString(R.string.download_result_not_installed_title),
            text = context.getString(R.string.download_result_not_installed_text, displayName),
            landing = NotificationLanding.LIBRARY_DOWNLOADS,
        )
    }

    /** A transfer failed before the bytes were complete; the row keeps the stable reason. */
    fun failed(context: Context, displayName: String) {
        post(
            context = context,
            id = FAILED_ID,
            title = context.getString(R.string.download_result_failed_title),
            text = context.getString(R.string.download_result_failed_text, displayName),
            landing = NotificationLanding.LIBRARY_DOWNLOADS,
        )
    }

    /** A speech model downloaded from a source and is now the selected dictation model. */
    fun speechCompleted(context: Context, displayName: String) {
        post(
            context = context,
            id = SPEECH_COMPLETED_ID,
            title = context.getString(R.string.download_result_speech_completed_title),
            text = context.getString(R.string.download_result_speech_completed_text, displayName),
        )
    }

    /** A speech install stopped with a stable reason; the Settings card shows the sentence. */
    fun speechFailed(context: Context, displayName: String) {
        post(
            context = context,
            id = SPEECH_FAILED_ID,
            title = context.getString(R.string.download_result_speech_failed_title),
            text = context.getString(R.string.download_result_speech_failed_text, displayName),
        )
    }

    /** An embedding model downloaded from a source and passed the load probe. */
    fun embeddingCompleted(context: Context, displayName: String) {
        post(
            context = context,
            id = EMBEDDING_COMPLETED_ID,
            title = context.getString(R.string.download_result_embedding_completed_title),
            text = context.getString(R.string.download_result_embedding_completed_text, displayName),
        )
    }

    /** An embedding download or import was rejected; the Advanced card shows the sentence. */
    fun embeddingFailed(context: Context, displayName: String) {
        post(
            context = context,
            id = EMBEDDING_FAILED_ID,
            title = context.getString(R.string.download_result_embedding_failed_title),
            text = context.getString(R.string.download_result_embedding_failed_text, displayName),
        )
    }

    /**
     * [landing] names where the tap should arrive; null keeps the plain app open that speech and
     * embedding results use, because their surfaces live in Settings and RAG rather than the Library.
     */
    private fun post(
        context: Context,
        id: Int,
        title: String,
        text: String,
        landing: NotificationLanding? = null,
    ) {
        if (!enabled(context)) return
        val openIntent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (landing != null) openIntent.putExtra(EXTRA_LANDING, landing.key)
        val open = PendingIntent.getActivity(
            context,
            id,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, RESULTS_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(id, notification)
        }
    }
}
