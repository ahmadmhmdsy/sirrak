package app.sirrak.diagnostics

import java.time.Instant
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * 1.9 A-4: what a report may contain. Each field below is a decision, not a convenience:
 *
 * - device/app facts help reproduce a defect;
 * - power facts are the thermal/battery context the plan asks for;
 * - the engine line carries the provider and the model *class* (quantisation and size bucket), never
 *   the model file name or path, because an imported file can be named after its owner;
 * - exits are system-reported reasons (crash, ANR, low memory), not descriptions;
 * - events are the bounded ring, already whitelisted by [DiagnosticsSchema].
 *
 * There is no field for a prompt, a chat turn, a document, a file path, a token or an install id, so
 * a report cannot carry one even if a caller tries.
 */
@Serializable
internal data class DiagnosticsReportDto(
    val schemaVersion: Int = DiagnosticsSchema.VERSION,
    val reportId: String,
    val generatedAt: String,
    val app: AppFactsDto,
    val device: DeviceFactsDto,
    val power: PowerFactsDto,
    val engine: EngineFactsDto,
    val exits: List<ExitFactsDto>,
    val exitsAvailable: Boolean,
    val events: List<EventFactsDto>,
    val note: String,
)

@Serializable
internal data class AppFactsDto(
    val versionName: String,
    val versionCode: Int,
    val flavour: String,
    val locale: String,
)

@Serializable
internal data class DeviceFactsDto(
    val manufacturer: String,
    val model: String,
    val device: String,
    val apiLevel: Int,
    val abis: List<String>,
    val totalRamMb: Long,
    val freeStorageMb: Long,
    val densityDpi: Int,
    val screenWidthDp: Int,
    val screenHeightDp: Int,
)

@Serializable
internal data class PowerFactsDto(
    /** One of NONE, LIGHT, MODERATE, SEVERE, CRITICAL, EMERGENCY, SHUTDOWN or UNAVAILABLE. */
    val thermalStatus: String,
    val batteryPercent: Int?,
    val charging: Boolean?,
)

@Serializable
internal data class EngineFactsDto(
    /** The engine provider id from app.json (e.g. llamacpp or demo). */
    val provider: String,
    val modelSelected: Boolean,
    /** GGUF quantisation label when the selected file reports one; never the file name. */
    val modelQuantization: String? = null,
    /** Selected model size in whole MB, a coarse identity hint instead of a path or name. */
    val modelSizeMb: Long? = null,
)

@Serializable
internal data class ExitFactsDto(
    val reason: String,
    val timestampMs: Long,
    val importance: String? = null,
)

@Serializable
internal data class EventFactsDto(
    val timestampMs: Long,
    val code: String,
    val fields: Map<String, String>,
)

/** Everything the reporter may read from the device; a fake fills it in the JVM tests. */
internal data class DiagnosticsFacts(
    val app: AppFactsDto,
    val device: DeviceFactsDto,
    val power: PowerFactsDto,
    val engine: EngineFactsDto,
    val exits: List<ExitFactsDto>,
    val exitsAvailable: Boolean,
)

/** Maps the Android [android.app.ApplicationExitInfo] codes to stable names; unknown codes are OTHER. */
internal object DiagnosticsExitReason {
    fun nameOf(code: Int): String = when (code) {
        1 -> "EXIT_SELF"
        2 -> "SIGNALED"
        3 -> "LOW_MEMORY"
        4 -> "CRASH"
        5 -> "CRASH_NATIVE"
        6 -> "ANR"
        7 -> "INITIALIZATION_FAILURE"
        8 -> "PERMISSION_CHANGE"
        9 -> "EXCESSIVE_RESOURCE_USAGE"
        10 -> "USER_REQUESTED"
        11 -> "USER_STOPPED"
        12 -> "DEPENDENCY_DIED"
        13 -> "OTHER"
        14 -> "FREEZER"
        15 -> "PACKAGE_STATE_CHANGE"
        16 -> "PACKAGE_UPDATED"
        else -> "UNKNOWN"
    }

    /** Importance names are stable support vocabulary; an unknown bucket stays null, not a guess. */
    fun importanceNameOf(importance: Int): String? = when (importance) {
        100 -> "FOREGROUND"
        125 -> "FOREGROUND_SERVICE"
        130 -> "PERCEPTIBLE_PRE_26"
        150 -> "TOP_SLEEPING_PRE_28"
        200 -> "VISIBLE"
        230 -> "PERCEPTIBLE"
        300 -> "SERVICE"
        325 -> "TOP_SLEEPING"
        350 -> "CANT_SAVE_STATE"
        400 -> "BACKGROUND"
        500 -> "EMPTY"
        1000 -> "GONE"
        else -> null
    }
}

internal object DiagnosticsThermal {
    fun nameOf(status: Int): String = when (status) {
        0 -> "NONE"
        1 -> "LIGHT"
        2 -> "MODERATE"
        3 -> "SEVERE"
        4 -> "CRITICAL"
        5 -> "EMERGENCY"
        6 -> "SHUTDOWN"
        else -> "UNAVAILABLE"
    }
}

internal object DiagnosticsReport {

    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
    }

    const val NOTE: String =
        "Local Sirrak diagnostics. No prompts, chats, documents, file paths or tokens are included; " +
            "it leaves the device only when you choose to share it."

    /**
     * Builds the report from the current facts and the ring. The size is bounded before encoding:
     * events are dropped from the oldest end until the report fits [DiagnosticsSchema.MAX_REPORT_CHARS],
     * so a share never becomes an unbounded file.
     */
    fun build(
        facts: DiagnosticsFacts,
        events: List<DiagnosticsEvent>,
        reportId: String,
        generatedAt: Instant = Instant.now(),
    ): String {
        var kept = events
        while (true) {
            val dto = DiagnosticsReportDto(
                reportId = reportId,
                generatedAt = generatedAt.toString(),
                app = facts.app,
                device = facts.device,
                power = facts.power,
                engine = facts.engine,
                exits = facts.exits,
                exitsAvailable = facts.exitsAvailable,
                events = kept.map { EventFactsDto(it.timestampMs, it.code, it.fields) },
                note = NOTE,
            )
            val encoded = json.encodeToString(dto)
            if (encoded.length <= DiagnosticsSchema.MAX_REPORT_CHARS || kept.size <= 1) return encoded
            kept = kept.drop(1)
        }
    }
}
