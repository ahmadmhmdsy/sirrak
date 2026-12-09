package app.sirrak

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import app.sirrak.core.runtime.GenerationContinuation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 2.0 B1: bounded continuation of an answer that is already streaming.
 *
 * The chat store reports streaming through [GenerationContinuation]; when the user leaves the app
 * while an answer is still arriving, [MainActivity] starts this foreground service. It shows one
 * visible notification with a Stop action and keeps the process alive until the answer settles or a
 * hard five-minute bound is reached. It never starts inference, never asks the model anything and
 * never writes a new turn: the only work it can continue is a turn the user already sent.
 *
 * The service type is `specialUse` with a stated subtype, the only honest type available: inference
 * is not a data transfer, media playback or location job. On API 34+ the type and its permission are
 * required; below that the attribute is ignored and the notification is the only difference from a
 * plain service.
 */
class ContinuationService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())
    private var observing = false

    private val hardStop = Runnable {
        // The answer is marked stopped by the same path as the on-screen Stop button; the user sees
        // an incomplete answer, never a lost one. The bound exists so background compute cannot run
        // without a visible limit.
        finishGeneration()
    }

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            finishGeneration()
            return START_NOT_STICKY
        }
        // Promote immediately: the notification must exist within the startForegroundService window.
        promote(buildNotification())
        if (!observe()) return START_NOT_STICKY
        handler.removeCallbacks(hardStop)
        handler.postDelayed(hardStop, hardTimeoutMs(intent))
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(hardStop)
        scope.cancel()
        requested.set(false)
        super.onDestroy()
    }

    /**
     * Debug builds accept a shorter bound so the hard-stop path can be exercised without a
     * five-minute wait; release builds always use [TIMEOUT_MS]. The extra is never passed by the app
     * itself, only by the instrumented test in the release record.
     */
    private fun hardTimeoutMs(intent: Intent?): Long {
        if (BuildConfig.DEBUG && intent != null) {
            val override = intent.getLongExtra(EXTRA_DEBUG_TIMEOUT_MS, 0L)
            if (override in 1..TIMEOUT_MS) return override
        }
        return TIMEOUT_MS
    }

    private fun generation(): GenerationContinuation? = runCatching {
        (application as SirrakApplication).container.service(GenerationContinuation::class.java)
    }.getOrNull()

    /** @return true when a generation was still active and is now observed. */
    private fun observe(): Boolean {
        if (observing) return true
        val continuation = generation() ?: run {
            stopSelf()
            return false
        }
        observing = true
        scope.launch {
            continuation.active.collect { active ->
                if (!active) {
                    stopForegroundCompat()
                    stopSelf()
                }
            }
        }
        if (!continuation.active.value) {
            stopForegroundCompat()
            stopSelf()
            return false
        }
        return true
    }

    private fun finishGeneration() {
        handler.removeCallbacks(hardStop)
        runCatching { generation()?.requestStop() }
        stopForegroundCompat()
        stopSelf()
    }

    private fun promote(notification: Notification) {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
    }

    private fun stopForegroundCompat() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    }

    private fun buildNotification(): Notification {
        val stop = PendingIntent.getService(
            this,
            1,
            Intent(this, ContinuationService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_new_chat)
            .setContentTitle(getString(R.string.continuation_notification_title))
            .setContentText(getString(R.string.continuation_notification_text))
            .setContentIntent(open)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setSilent(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, getString(R.string.continuation_notification_stop), stop)
            .build()
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.continuation_notification_channel),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.continuation_notification_channel_description)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        private const val CHANNEL_ID = "answer_continuation"
        private const val NOTIFICATION_ID = 4102
        private const val ACTION_STOP = "app.sirrak.action.STOP_CONTINUATION"

        /** The plan's bound: an answer may be kept going for at most five minutes in the background. */
        internal const val TIMEOUT_MS = 5 * 60 * 1000L

        /** Debug-only extra used by the release record's hard-stop check; release builds ignore it. */
        internal const val EXTRA_DEBUG_TIMEOUT_MS = "app.sirrak.extra.DEBUG_CONTINUATION_TIMEOUT_MS"

        // Start at most one instance, and only from a state where the system allows it. mainActivity
        // calls this from onStop, which the platform treats as a transition from a user-visible state.
        private val requested = AtomicBoolean(false)

        /** Asks for the bounded continuation; a denied background start is not fatal. */
        fun start(context: Context) {
            if (!requested.compareAndSet(false, true)) return
            val started = runCatching {
                context.startForegroundService(Intent(context, ContinuationService::class.java))
            }.isSuccess
            if (!started) requested.set(false)
        }

        /** Drops the notification when the app is visible again; the process is safe without it. */
        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, ContinuationService::class.java)) }
        }
    }
}
