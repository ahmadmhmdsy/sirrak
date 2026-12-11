package app.sirrak

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import app.sirrak.core.models.DownloadPhase
import app.sirrak.core.models.DownloadProgress
import app.sirrak.core.models.ModelCatalogueProvider
import app.sirrak.core.models.ModelDownloader
import app.sirrak.core.runtime.GgufFile
import app.sirrak.downloads.DownloadBridge
import app.sirrak.downloads.DownloadEta
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * P3.4: keeps the process alive for the duration of a model download, so leaving the app no longer
 * pauses it. The downloader stays pure Kotlin: it reports activity through its `onActiveChanged`
 * seam and this host-owned service owns the foreground promotion, the progress notification and the
 * cancel action. It stops itself as soon as the download reaches any terminal state, so it can never
 * outlive the transfer it was started for.
 */
class DownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observing = false
    private var lastKey: String? = null

    override fun onCreate() {
        super.onCreate()
        // 2.1.0: the channels are created once by the application too; the service only guarantees
        // they exist before it promotes itself, so a long-lived process cannot outlive the code path
        // that first created them.
        DownloadNotifications.createChannels(this)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CANCEL) {
            // Cancel through the bridge, not the raw downloader: only the bridge knows which durable
            // row owns this transfer, and a direct cancel would leave that row ACTIVE for ever.
            runCatching {
                val app = application as SirrakApplication
                val bridge = app.container.service(DownloadBridge::class.java)
                val queued = bridge.active()
                if (queued != null) {
                    bridge.cancel(queued.id)
                } else {
                    // 2.2.1: the first-run screen starts its transfer on the raw downloader, outside
                    // the queue. With no bridge row to own the cancel, stop that transfer here instead
                    // of leaving the tap unanswered while bytes keep arriving.
                    val direct = app.container.service(ModelDownloader::class.java)
                    if (direct.progress.value?.isActive() == true) direct.cancel()
                }
            }
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }
        // Promote immediately: the notification must exist within the startForegroundService window
        // even if the first progress snapshot has not arrived yet.
        promote(buildNotification(progress = null))
        observe()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        requested.set(false)
        super.onDestroy()
    }

    private fun downloader(): ModelDownloader? = runCatching {
        (application as SirrakApplication).container.service(ModelDownloader::class.java)
    }.getOrNull()

    private fun observe() {
        if (observing) return
        val downloader = downloader() ?: run {
            stopSelf()
            return
        }
        observing = true
        scope.launch {
            downloader.progress.collect { progress ->
                if (progress == null || !progress.isActive()) {
                    stopForegroundCompat()
                    stopSelf()
                } else {
                    show(progress)
                }
            }
        }
    }

    private fun show(progress: DownloadProgress) {
        val key = "${progress.entryId}:${progress.phase}:${progress.percent}"
        if (key == lastKey) return
        lastKey = key
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify(NOTIFICATION_ID, buildNotification(progress))
    }

    private fun promote(notification: Notification) {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
    }

    private fun stopForegroundCompat() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    }

    private fun buildNotification(progress: DownloadProgress?): Notification {
        val cancel = PendingIntent.getService(
            this,
            1,
            Intent(this, DownloadService::class.java).setAction(ACTION_CANCEL),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val title = getString(R.string.download_notification_title)
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle(title)
            .setContentText(notificationText(progress))
            .setContentIntent(open)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setSilent(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, getString(R.string.download_notification_cancel), cancel)
        if (progress == null || progress.totalBytes <= 0L) {
            builder.setProgress(0, 0, true)
        } else {
            builder.setProgress(1000, (progress.fraction * 1000f).toInt().coerceIn(0, 1000), false)
        }
        return builder.build()
    }

    private fun notificationText(progress: DownloadProgress?): String {
        if (progress == null) return getString(R.string.download_notification_preparing)
        val name = runCatching {
            val catalogue = (application as SirrakApplication)
                .container
                .service(ModelCatalogueProvider::class.java)
                .catalogue()
            catalogue.models.firstOrNull { it.id == progress.entryId }?.displayName
        }.getOrNull().orEmpty().ifBlank { progress.entryId }
        return when (progress.phase) {
            DownloadPhase.VERIFYING -> getString(R.string.download_notification_verifying, name)
            // B5-2: without a total size there is no percentage; say the size is unknown and show the
            // bytes that arrived instead of printing "0%". M3a 3.4: with a measured speed the same
            // percent line gains the compact "2.4 MB/s · ~3 min" element the screen shows; the
            // name/percent part is unchanged and show()'s key still throttles updates by percent.
            else -> if (progress.totalBytes > 0L) {
                val live = liveLine(progress)
                if (live != null) {
                    getString(
                        R.string.download_notification_text_live,
                        name,
                        DownloadEta.percent(progress.fraction),
                        live,
                    )
                } else {
                    getString(
                        R.string.download_notification_text,
                        name,
                        DownloadEta.percent(progress.fraction),
                    )
                }
            } else {
                getString(
                    R.string.download_notification_size_unknown,
                    name,
                    GgufFile.formatSize(progress.bytesDownloaded),
                )
            }
        }
    }

    /**
     * M3a 3.4: the live speed/ETA line, or null when it cannot be measured honestly (not downloading,
     * no measured speed, unknown total). Null keeps the compact name/percent text with no second part.
     */
    private fun liveLine(progress: DownloadProgress): String? {
        if (progress.phase != DownloadPhase.DOWNLOADING) return null
        return DownloadEta.line(
            bytesDownloaded = progress.bytesDownloaded,
            totalBytes = progress.totalBytes,
            bytesPerSecond = progress.bytesPerSecond,
            units = DownloadEta.Units(
                megabytePerSecond = getString(R.string.download_speed_mb),
                kilobytePerSecond = getString(R.string.download_speed_kb),
                bytePerSecond = getString(R.string.download_speed_b),
                seconds = getString(R.string.download_eta_seconds),
                minutes = getString(R.string.download_eta_minutes),
            ),
        )
    }

    private fun DownloadProgress.isActive(): Boolean =
        phase == DownloadPhase.QUEUED ||
            phase == DownloadPhase.DOWNLOADING ||
            phase == DownloadPhase.VERIFYING

    companion object {
        private const val CHANNEL_ID = "model_downloads"
        private const val NOTIFICATION_ID = 4101
        private const val ACTION_CANCEL = "app.sirrak.action.CANCEL_DOWNLOAD"

        // The downloader reports "active" on every progress snapshot, so the host must start the
        // service at most once per transfer. Android 12+ also refuses a second foreground-service
        // start from the background; deduplicating here keeps that request out of the log entirely.
        private val requested = java.util.concurrent.atomic.AtomicBoolean(false)

        /**
         * Asks the host to keep the process alive while a download runs. Safe to call repeatedly; the
         * service stops itself on any terminal download state and clears the flag in [onDestroy].
         */
        fun start(context: Context) {
            if (!requested.compareAndSet(false, true)) return
            val intent = Intent(context, DownloadService::class.java)
            val started = runCatching { context.startForegroundService(intent) }.isSuccess
            if (!started) requested.set(false)
        }
    }
}
