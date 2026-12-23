package app.sirrak.diagnostics

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.os.SystemClock
import androidx.annotation.RequiresApi
import app.sirrak.core.runtime.EngineExit
import app.sirrak.core.runtime.EngineExitReason

/**
 * 2.7.1 (docs/89 step 3): the platform's own account of how earlier processes of this app ended.
 * Android 11 (API 30) is the first version that keeps it; older versions return null ("nothing to
 * read"), never an empty list that would claim the process ended cleanly. Only the process id, the
 * mapped reason and the time leave this file; no process name, description or file is read.
 */
internal object AndroidExitFacts {

    /** The app's exit records, newest first as the platform returns them, or null when unreadable. */
    fun read(context: Context): List<EngineExit>? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val manager = context.getSystemService(ActivityManager::class.java) ?: return null
        return runCatching {
            manager.getHistoricalProcessExitReasons(context.packageName, 0, MAX_RECORDS).map { info ->
                EngineExit(
                    pid = info.pid,
                    reason = reasonOf(info),
                    timestampMs = info.timestamp,
                )
            }
        }.getOrNull()
    }

    /** Wall-clock time of the last boot; a marker older than this belongs to a previous boot. */
    fun bootTimeMs(): Long = System.currentTimeMillis() - SystemClock.elapsedRealtime()

    @RequiresApi(Build.VERSION_CODES.R)
    private fun reasonOf(info: ApplicationExitInfo): EngineExitReason = when (info.reason) {
        // A native crash or abort in the engine, or a signal that is a crash rather than a kill.
        ApplicationExitInfo.REASON_CRASH_NATIVE -> EngineExitReason.NATIVE_CRASH
        ApplicationExitInfo.REASON_SIGNALED ->
            if (info.status in NATIVE_CRASH_SIGNALS) EngineExitReason.NATIVE_CRASH else EngineExitReason.OTHER
        ApplicationExitInfo.REASON_LOW_MEMORY -> EngineExitReason.LOW_MEMORY
        // A managed-code crash: the engine did not crash the process natively, so the model is not blamed.
        ApplicationExitInfo.REASON_CRASH -> EngineExitReason.KOTLIN_CRASH
        ApplicationExitInfo.REASON_ANR -> EngineExitReason.ANR
        ApplicationExitInfo.REASON_USER_REQUESTED,
        ApplicationExitInfo.REASON_USER_STOPPED,
        -> EngineExitReason.USER_CLOSED
        ApplicationExitInfo.REASON_PACKAGE_UPDATED -> EngineExitReason.UPDATED
        else -> EngineExitReason.OTHER
    }

    private const val MAX_RECORDS = 32

    /** SIGILL, SIGTRAP, SIGABRT, SIGBUS, SIGFPE, SIGSEGV; a SIGKILL stays OTHER (a kill, not a crash). */
    private val NATIVE_CRASH_SIGNALS = setOf(4, 5, 6, 7, 8, 11)
}
