package app.sirrak

import android.app.Application
import android.os.Process
import app.sirrak.core.runtime.AppContext
import app.sirrak.diagnostics.DiagnosticsService

/** Owns the composition root for the process; the UI only ever sees the [AppContext]. */
class SirrakApplication : Application() {

    lateinit var container: AppContext
        private set

    override fun onCreate() {
        super.onCreate()
        // ADR-4: only the UI process composes the app graph. The isolated engine process
        // (<applicationId>:engine) is started by the service and must not duplicate repositories,
        // watchers or a second native engine instance while it runs inference requests.
        if (Application.getProcessName() != packageName) return
        // 2.1.0: both download channels exist before the first transfer, so Android settings lists
        // them and a denied/blocked switch can be explained by the Library instead of looking broken.
        DownloadNotifications.createChannels(this)
        // 2.4.0: the optional update check owns a separate channel so release news can be muted
        // without touching download progress.
        UpdateNotifications.createChannel(this)
        container = AppComposition.build(this)
        installCrashRecorder()
    }

    /**
     * 1.9 A-4: the crash record is one whitelisted event (exception class + top method name), written
     * to the bounded ring, then the previous handler still runs. Nothing is caught: the process dies
     * exactly as it would have, and the next launch can report the crash through ApplicationExitInfo
     * and the ring.
     */
    private fun installCrashRecorder() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                if (this::container.isInitialized) {
                    container.service(DiagnosticsService::class.java).recordCrash(throwable)
                }
            }
            if (previous != null) {
                previous.uncaughtException(thread, throwable)
            } else {
                Process.killProcess(Process.myPid())
                kotlin.system.exitProcess(10)
            }
        }
    }

    override fun onTerminate() {
        if (this::container.isInitialized) container.close()
        super.onTerminate()
    }
}
