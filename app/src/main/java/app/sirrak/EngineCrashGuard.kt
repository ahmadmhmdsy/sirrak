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
) : NativeCallGuard {

    private val directory = File(filesDir, DIR_NAME)
    private val markerFile = File(directory, MARKER_FILE)
    private val stateFile = File(directory, STATE_FILE)
    private val lock = Any()

    /** The hold persisted from the last evaluation, or null. */
    private var hold: EngineHold? = null

    /** The app version that recorded [hold]; a hold does not survive an app upgrade. */
    private var holdVersion: String? = null

    /** Unexplained closures counted in a row; only meaningful while no hold exists. */
    private var strikes: Int = 0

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
        val rebooted = runCatching { bootedAt() }.getOrNull()
            ?.let { bootTime -> bootTime > marker.startedAt } == true
        val decision = CrashHoldRules.decide(marker, exits, appVersion, strikes, rebooted)
        val prior = hold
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
                    hold = null
                    strikes = 0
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
                strikes = decision.strikes
                event = REASON_NO_EXIT_INFO
                writeState()
            }
            is HoldDecision.Hold -> {
                val repeated = prior != null && prior.modelKey == decision.hold.modelKey
                hold = decision.hold.copy(repeated = repeated)
                strikes = 0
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
        val changed = hold != null && hold?.modelKey != modelKey
        if (changed) hold = null
        // Moving on is also a deliberate end to an unexplained-closure chain.
        if (changed || strikes != 0) {
            strikes = 0
            writeState()
        }
    }

    override fun onLoadStarted(modelKey: String) = synchronized(lock) {
        if (hold != null && hold?.modelKey != modelKey) {
            hold = null
            writeState()
        }
    }

    override fun onLoadSucceeded(modelKey: String) = synchronized(lock) {
        if (hold != null || strikes != 0) {
            hold = null
            strikes = 0
            writeState()
        }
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
                ),
            )
        }
    }

    override fun afterAnswer() {
        synchronized(lock) { deleteMarker() }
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
            strikes = props.getProperty("strikes")?.toIntOrNull()?.coerceAtLeast(0) ?: 0
            val key = props.getProperty("modelKey")
            val name = props.getProperty("modelName")
            val cause = props.getProperty("cause")
            val phase = props.getProperty("phase")
            val version = props.getProperty("appVersion")
            // A hold recorded by another app version does not survive the upgrade: the engine may
            // have changed, so the model gets a clean start. A missing version is an older state
            // file, treated the same way.
            if (key != null && name != null && cause != null && phase != null && version == appVersion) {
                holdVersion = version
                hold = EngineHold(
                    modelKey = key,
                    modelName = name,
                    cause = EngineHoldCause.valueOf(cause),
                    phase = EngineCallPhase.valueOf(phase),
                    repeated = props.getProperty("repeated")?.toBooleanStrictOrNull() ?: false,
                )
            } else if (key != null) {
                strikes = 0
            }
        }
    }

    private fun writeState() {
        val props = LinkedHashMap<String, String>()
        props["strikes"] = strikes.toString()
        hold?.let { current ->
            props["appVersion"] = appVersion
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
