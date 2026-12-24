package app.sirrak.core.runtime

/**
 * 2.7.1 (docs/89 step 3, finding 5): the rules that tell a model crash from an ordinary closed app.
 *
 * A crash marker records a phase, a model key, the process id, the app version and the start time,
 * never chat text or file names. It is written just before a native call and removed when that call
 * returns; a process that dies inside the native call leaves it behind for the next start.
 *
 * A background memory kill or a swiped-away app has no marker (the marker only exists while a load or
 * an answer is inside native code), so a healthy model is never held for those. When the platform
 * cannot say why the process died (Android 9 and 10), the model is held only after two such closures
 * in a row.
 */
enum class EngineCallPhase { LOADING, ANSWERING }

/** Why the model is on hold; the UI picks its sentence from this and the phase. */
enum class EngineHoldCause {
    /** The system reported a native crash or abort in the process that was loading/answering. */
    NATIVE_CRASH,

    /** The process was killed for memory while a load or an answer was running. */
    LOW_MEMORY,

    /** Twice in a row, no exit reason was available (Android 9 and 10) or only that it was killed. */
    UNEXPLAINED,
}

/**
 * The hold the engine reports for one model. [repeated] is true when the held model closed the app
 * again after the user chose to retry it: the notice then says it happened again and leads with
 * choosing another model.
 */
data class EngineHold(
    val modelKey: String,
    val modelName: String,
    val cause: EngineHoldCause,
    val phase: EngineCallPhase,
    val repeated: Boolean = false,
)

/** What the system says happened to a previous process, mapped from ApplicationExitInfo by the host. */
enum class EngineExitReason {
    NATIVE_CRASH,
    LOW_MEMORY,

    /**
     * 2.10.1: killed on a phone that cannot report memory kills. Memory is the likely cause but not
     * certain, so it counts like an unexplained closure: two in a row hold the model.
     */
    KILLED,
    USER_CLOSED,
    KOTLIN_CRASH,
    ANR,
    UPDATED,
    OTHER,
}

/** One exit record of a process of this app, with the platform's process id. */
data class EngineExit(val pid: Int, val reason: EngineExitReason, val timestampMs: Long)

/** What the guard persists just before a native call. No chat text and no file names. */
data class EngineCallMarker(
    val modelKey: String,
    val modelName: String,
    val phase: EngineCallPhase,
    val pid: Int,
    val appVersion: String,
    val startedAt: Long,
    /** The device's boot counter at the call, or null when the platform would not say. */
    val bootCount: Int? = null,
)

/** The outcome of reading one marker against the system's exit records. */
sealed interface HoldDecision {
    /** No blame: clear the marker; a previous hold stays until the model loads or changes. */
    data object Clear : HoldDecision

    /** Hold the model; [EngineHold.repeated] is added by the guard from the hold it already had. */
    data class Hold(val hold: EngineHold) : HoldDecision

    /** No usable reason once: count it, hold only when the next one is also unexplained. */
    data class Strike(val strikes: Int) : HoldDecision
}

object CrashHoldRules {
    /** How many unexplained closures in a row hold a model where exit reasons cannot be read. */
    const val STRIKES_TO_HOLD = 2

    /** The exit record of the process that wrote [marker], if the system kept one. */
    fun matchingExit(marker: EngineCallMarker, exits: List<EngineExit>?): EngineExit? =
        exits?.filter { it.pid == marker.pid }?.maxByOrNull { it.timestampMs }

    /**
     * The exit table of docs/89 Phase 3, finding 5. [exits] is null when the platform has no exit
     * history to read (Android 9 and 10). [priorStrikes] is the count of unexplained closures already
     * counted; a version change clears the marker without blaming the model.
     */
    fun decide(
        marker: EngineCallMarker,
        exits: List<EngineExit>?,
        currentVersion: String,
        priorStrikes: Int,
        deviceRebooted: Boolean = false,
    ): HoldDecision {
        if (marker.appVersion != currentVersion) return HoldDecision.Clear
        // A reboot cleared the platform's exit history, so "nothing to read" here is a reboot, not a
        // crash: clear the marker without blame, as the exit table says.
        if (deviceRebooted) return HoldDecision.Clear
        val exit = matchingExit(marker, exits)
        if (exit != null && exit.reason != EngineExitReason.KILLED) {
            return when (exit.reason) {
                EngineExitReason.NATIVE_CRASH, EngineExitReason.LOW_MEMORY -> HoldDecision.Hold(
                    EngineHold(
                        modelKey = marker.modelKey,
                        modelName = marker.modelName,
                        cause = if (exit.reason == EngineExitReason.NATIVE_CRASH) {
                            EngineHoldCause.NATIVE_CRASH
                        } else {
                            EngineHoldCause.LOW_MEMORY
                        },
                        phase = marker.phase,
                    ),
                )
                // Swiped away, stopped, updated, not responding, a Kotlin crash: clear, no blame.
                EngineExitReason.KILLED,
                EngineExitReason.USER_CLOSED,
                EngineExitReason.KOTLIN_CRASH,
                EngineExitReason.ANR,
                EngineExitReason.UPDATED,
                EngineExitReason.OTHER,
                -> HoldDecision.Clear
            }
        }
        val strikes = priorStrikes + 1
        return if (strikes >= STRIKES_TO_HOLD) {
            HoldDecision.Hold(
                EngineHold(
                    modelKey = marker.modelKey,
                    modelName = marker.modelName,
                    cause = EngineHoldCause.UNEXPLAINED,
                    phase = marker.phase,
                ),
            )
        } else {
            HoldDecision.Strike(strikes)
        }
    }
}

/**
 * The seam the engine calls around its native calls. [beforeLoad] and [beforeAnswer] run on the
 * engine's background thread immediately before the native call and must be durable when they
 * return; [afterLoad] and [afterAnswer] run immediately after the native call returns, not when the
 * coroutine is cancelled, so a stopped answer never looks like a crash. The default methods keep
 * fake engines and tests that never hold a model source-compatible.
 */
interface NativeCallGuard {
    fun beforeLoad(model: InstalledModel)

    fun afterLoad(model: InstalledModel)

    fun beforeAnswer()

    fun afterAnswer()

    /** The persisted hold that applies to [modelKey], or null when the model is not held. */
    fun holdFor(modelKey: String): EngineHold? = null

    /** A load of [modelKey] started: a hold for another model is a model change and is cleared. */
    fun onLoadStarted(modelKey: String) {}

    /** The load of [modelKey] returned successfully: the model is no longer on hold. */
    fun onLoadSucceeded(modelKey: String) {}

    object None : NativeCallGuard {
        override fun beforeLoad(model: InstalledModel) = Unit
        override fun afterLoad(model: InstalledModel) = Unit
        override fun beforeAnswer() = Unit
        override fun afterAnswer() = Unit
    }
}
