package app.sirrak

import android.util.Log
import app.sirrak.core.runtime.CrashHoldRules
import app.sirrak.core.runtime.EngineCallMarker
import app.sirrak.core.runtime.EngineCallPhase
import app.sirrak.core.runtime.EngineExit
import app.sirrak.core.runtime.EngineHold
import app.sirrak.core.runtime.EngineHoldCause
import app.sirrak.core.runtime.HoldDecision
import app.sirrak.core.runtime.InstalledModel
import app.sirrak.core.runtime.NativeCallGuard
import app.sirrak.storage.AtomicFiles
import java.io.File
import java.io.StringReader
import java.io.StringWriter
import java.util.Properties

/**
 * 2.7.1 (docs/89 step 3, findings 5 and 6): the one crash guard around every chat-model load and
 * answer. The engine calls it immediately around its native calls; the guard writes a marker before
 * the call and removes it after the native call returns. The marker holds only a phase, a model key
 * and display name, the process id, the app version and the start time — never chat text or file
 * names.
 *
 * On the next start [evaluate] reads the marker against the platform's exit records
 * ([exitFacts]); [CrashHoldRules] turns that into hold, strike or clear. A hold is persisted in its
 * own file and is cleared only by a successful load or a model change, so a failed retry keeps the
 * notice. Diagnostics receive one [engine_exit] reason per evaluated marker and nothing else.
 *
 * 2.10.1: a successful load ends the hold, because the model is usable again, but not the memory of
 * the closure. A model that loads well and closes the app while answering would otherwise look new
 * every time. That memory ([suspectKey]) ends when an answer returns, or with another model or version.
 *
 * Thread-safe: [beforeLoad]/[afterLoad] run on the engine's load thread, [beforeAnswer]/[afterAnswer]
 * on its generation thread, and the load/answer paths share the engine's own mutexes, so the
 * synchronized sections here never wait on each other.
 */
class EngineCrashGuard(
    filesDir: File,
    private val appVersion: String,
    private val exitFacts: () -> List<EngineExit>?,
    private val clock: () -> Long = System::currentTimeMillis,
    private val processId: () -> Int = { android.os.Process.myPid() },
    private val onEngineExit: (String) -> Unit = {},
    private val files: AtomicFiles = AtomicFiles(sync = true),
    /** Wall-clock time of the last device boot, or null when unknown; a later boot clears the marker. */
    private val bootedAt: () -> Long? = { null },
    /** The device's boot counter, or null when unreadable. Unlike [bootedAt], a clock change cannot move it. */
    private val bootCount: () -> Int? = { null },
) : NativeCallGuard {

    private val directory = File(filesDir, DIR_NAME)
    private val markerFile = File(directory, MARKER_FILE)
    private val stateFile = File(directory, STATE_FILE)
    private val lock = Any()

    /** The hold persisted from the last evaluation, or null. */
    private var hold: EngineHold? = null

    /** The model that last closed the app and has not finished an answer since, or null. */
    private var suspectKey: String? = null

    /** Unexplained closures of [suspectKey] counted in a row. */
    private var strikes: Int = 0

    /** True when [suspectKey] was already held once: the next closure is a repeat. */
    private var heldBefore: Boolean = false

    /** The last model a native load was started for; the answer marker names it. */
    private var currentLoad: InstalledModel? = null

    init {
        readState()
    }

    /**
     * Reads the marker an earlier process left behind (when one exists) and decides what it means.
     * Call once at startup, before the engine tries to load anything. Returns the hold that applies
     * now, or null. Repeated calls are safe: the marker is removed by the first one.
     */
    fun evaluate(): EngineHold? = synchronized(lock) {
        val marker = readMarker()
        if (marker == null) {
            // A run with no engine activity breaks a chain of unexplained closures. An existing hold
            // stays: only a successful load or a model change clears it.
            if (hold == null && strikes != 0) {
                strikes = 0
                writeState()
            }
            return@synchronized hold
        }
        val exits = runCatching { exitFacts() }.getOrNull()
        val rebooted = rebootedSince(marker)
        val sameSuspect = suspectKey == marker.modelKey
        val repeated = sameSuspect && heldBefore
        // One more unexplained closure is enough for a model that was already held.
        val priorStrikes = if (repeated) CrashHoldRules.STRIKES_TO_HOLD - 1 else if (sameSuspect) strikes else 0
        val decision = CrashHoldRules.decide(marker, exits, appVersion, priorStrikes, rebooted)
        val event: String?
        when (decision) {
            HoldDecision.Clear -> {
                val exit = CrashHoldRules.matchingExit(marker, exits)
                if (rebooted && marker.appVersion == appVersion) {
                    // A reboot is not the model's fault: the marker goes, an earlier hold stays.
                    strikes = 0
                    event = REASON_REBOOTED
                } else if (marker.appVersion != appVersion) {
                    // Another app version wrote the marker: the engine may have changed, so nothing
                    // is blamed and an old hold does not survive an upgrade.
                    forget()
                    event = REASON_VERSION_CHANGED
                } else {
                    // Swiped away, stopped, updated, not responding, a Kotlin crash: no blame. An
                    // existing hold stays; a known benign closure breaks the unexplained chain.
                    strikes = 0
                    event = exit?.reason?.name?.lowercase()
                }
                writeState()
            }
            is HoldDecision.Strike -> {
                suspectKey = marker.modelKey
                strikes = decision.strikes
                heldBefore = false
                event = CrashHoldRules.matchingExit(marker, exits)?.reason?.name?.lowercase() ?: REASON_NO_EXIT_INFO
                writeState()
            }
            is HoldDecision.Hold -> {
                hold = decision.hold.copy(repeated = repeated)
                suspectKey = decision.hold.modelKey
                strikes = 0
                heldBefore = true
                event = when (decision.hold.cause) {
                    EngineHoldCause.NATIVE_CRASH -> REASON_NATIVE_CRASH
                    EngineHoldCause.LOW_MEMORY -> REASON_LOW_MEMORY
                    EngineHoldCause.UNEXPLAINED -> REASON_UNEXPLAINED
                }
                writeState()
            }
        }
        deleteMarker()
        event?.let { reason -> runCatching { onEngineExit(reason) } }
        hold
    }

    override fun holdFor(modelKey: String): EngineHold? = synchronized(lock) {
        hold?.takeIf { it.modelKey == modelKey }
    }

    /** The user moved to another model or to none: a hold for another model is a model change. */
    fun onModelChanged(modelKey: String?) = synchronized(lock) {
        // The host also calls this at every start with the model already selected: that is no change,
        // and the closures counted so far must survive it.
        forgetOthers(modelKey)
    }

    override fun onLoadStarted(modelKey: String) = synchronized(lock) {
        forgetOthers(modelKey)
    }

    override fun onLoadSucceeded(modelKey: String) = synchronized(lock) {
        if (hold != null) {
            hold = null
            writeState()
        }
    }

    private fun forgetOthers(modelKey: String?) {
        val otherHeld = hold != null && hold?.modelKey != modelKey
        val otherSuspect = suspectKey != null && suspectKey != modelKey
        if (otherHeld || otherSuspect) {
            forget()
            writeState()
        }
    }

    private fun forget() {
        hold = null
        suspectKey = null
        strikes = 0
        heldBefore = false
    }

    private fun rebootedSince(marker: EngineCallMarker): Boolean {
        val then = marker.bootCount
        val now = runCatching { bootCount() }.getOrNull()
        if (then != null && now != null) return then != now
        return runCatching { bootedAt() }.getOrNull()?.let { it > marker.startedAt } == true
    }

    override fun beforeLoad(model: InstalledModel) {
        synchronized(lock) {
            currentLoad = model
            writeMarker(
                EngineCallMarker(
                    modelKey = model.id,
                    modelName = model.displayName,
                    phase = EngineCallPhase.LOADING,
                    pid = processId(),
                    appVersion = appVersion,
                    startedAt = clock(),
                    bootCount = runCatching { bootCount() }.getOrNull(),
                ),
            )
        }
    }

    override fun afterLoad(model: InstalledModel) {
        synchronized(lock) {
            // currentLoad stays: the answer marker needs the model that a successful load made ready.
            deleteMarker()
        }
    }

    override fun beforeAnswer() {
        synchronized(lock) {
            val model = currentLoad ?: return
            writeMarker(
                EngineCallMarker(
                    modelKey = model.id,
                    modelName = model.displayName,
                    phase = EngineCallPhase.ANSWERING,
                    pid = processId(),
                    appVersion = appVersion,
                    startedAt = clock(),
                    bootCount = runCatching { bootCount() }.getOrNull(),
                ),
            )
        }
    }

    override fun afterAnswer() {
        synchronized(lock) {
            deleteMarker()
            // The native answer came back, so this model is not closing the app any more.
            if (hold == null && suspectKey != null) {
                forget()
                writeState()
            }
        }
    }

    // ---- marker file --------------------------------------------------------------------------

    private fun writeMarker(marker: EngineCallMarker) {
        val text = encode(
            "modelKey" to marker.modelKey,
            "modelName" to marker.modelName,
            "phase" to marker.phase.name,
            "pid" to marker.pid.toString(),
            "appVersion" to marker.appVersion,
            "startedAt" to marker.startedAt.toString(),
            "bootCount" to marker.bootCount?.toString().orEmpty(),
        )
        runCatching { files.write(markerFile, text) }
            .onFailure { error -> Log.w(TAG, "could not write the engine crash marker", error) }
    }

    private fun readMarker(): EngineCallMarker? {
        if (!markerFile.isFile) return null
        return runCatching {
            val props = Properties().also { it.load(StringReader(markerFile.readText())) }
            EngineCallMarker(
                modelKey = props.getProperty("modelKey") ?: return@runCatching null,
                modelName = props.getProperty("modelName") ?: return@runCatching null,
                phase = EngineCallPhase.valueOf(props.getProperty("phase") ?: return@runCatching null),
                pid = props.getProperty("pid")?.toIntOrNull() ?: return@runCatching null,
                appVersion = props.getProperty("appVersion") ?: return@runCatching null,
                startedAt = props.getProperty("startedAt")?.toLongOrNull() ?: return@runCatching null,
                bootCount = props.getProperty("bootCount")?.toIntOrNull(),
            )
        }.getOrNull()
    }

    private fun deleteMarker() {
        if (markerFile.exists()) runCatching { markerFile.delete() }
    }

    // ---- hold state ---------------------------------------------------------------------------

    private fun readState() {
        if (!stateFile.isFile) return
        runCatching {
            val props = Properties().also { it.load(StringReader(stateFile.readText())) }
            // Nothing recorded by another app version survives the upgrade: the engine may have
            // changed, so the model gets a clean start. A missing version is an older state file,
            // treated the same way.
            if (props.getProperty("appVersion") != appVersion) return
            val key = props.getProperty("modelKey")
            val name = props.getProperty("modelName")
            val cause = props.getProperty("cause")
            val phase = props.getProperty("phase")
            suspectKey = props.getProperty("suspectKey") ?: key
            strikes = props.getProperty("strikes")?.toIntOrNull()?.coerceAtLeast(0) ?: 0
            heldBefore = props.getProperty("heldBefore")?.toBooleanStrictOrNull() ?: (key != null)
            if (key != null && name != null && cause != null && phase != null) {
                hold = EngineHold(
                    modelKey = key,
                    modelName = name,
                    cause = EngineHoldCause.valueOf(cause),
                    phase = EngineCallPhase.valueOf(phase),
                    repeated = props.getProperty("repeated")?.toBooleanStrictOrNull() ?: false,
                )
            }
        }
    }

    private fun writeState() {
        val props = LinkedHashMap<String, String>()
        props["appVersion"] = appVersion
        props["strikes"] = strikes.toString()
        suspectKey?.let { props["suspectKey"] = it }
        props["heldBefore"] = heldBefore.toString()
        hold?.let { current ->
            props["modelKey"] = current.modelKey
            props["modelName"] = current.modelName
            props["cause"] = current.cause.name
            props["phase"] = current.phase.name
            props["repeated"] = current.repeated.toString()
        }
        runCatching { files.write(stateFile, encode(*props.toList().toTypedArray())) }
            .onFailure { error -> Log.w(TAG, "could not write the engine hold state", error) }
    }

    private fun encode(vararg pairs: Pair<String, String>): String {
        val props = Properties()
        for ((key, value) in pairs) props.setProperty(key, value)
        val writer = StringWriter()
        props.store(writer, null)
        return writer.toString()
    }

    private companion object {
        const val TAG = "EngineCrashGuard"
        const val DIR_NAME = "engine-guard"
        const val MARKER_FILE = "call.marker"
        const val STATE_FILE = "hold.state"
        const val REASON_VERSION_CHANGED = "version_changed"
        const val REASON_REBOOTED = "rebooted"
        const val REASON_NO_EXIT_INFO = "no_exit_info"
        const val REASON_NATIVE_CRASH = "native_crash"
        const val REASON_LOW_MEMORY = "low_memory"
        const val REASON_UNEXPLAINED = "unexplained"
    }
}
