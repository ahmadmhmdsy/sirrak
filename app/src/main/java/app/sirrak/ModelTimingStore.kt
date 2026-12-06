package app.sirrak

import android.content.Context
import android.os.Build
import app.sirrak.core.design.SirrakFormat
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** One completed generation run, measured by the engine's own clocks. */
data class TimingRun(
    val ttftMs: Long,
    val tokensPerSecond: Double,
    val generatedTokens: Int,
    val measuredAtEpochMs: Long,
)

/** The three-run measurement stored for one installed file, with the context it ran under. */
data class StoredModelTiming(
    val fileName: String,
    val deviceLabel: String,
    val engineLabel: String,
    val contextTokens: Int,
    val runs: List<TimingRun>,
)

/** docs/58 W2: a card may show a measurement, say it is old/wrong-device, or say it has none. */
enum class TimingState { NONE, MEASURED, STALE }

/** What the card prints; [tokensPerSecond] and [tokensPerSecondRange] are mutually exclusive. */
data class TimingSummary(
    val state: TimingState,
    val tokensPerSecond: Double? = null,
    val tokensPerSecondRange: ClosedFloatingPointRange<Double>? = null,
    val ttftMs: Long? = null,
    val measuredAtEpochMs: Long? = null,
    val deviceLabel: String? = null,
    val runCount: Int = 0,
)

/**
 * docs/58 W2: the pure rules behind a measured model card. Three stored runs are the evidence; a
 * spread above 15% is published as a range instead of a single number, and a measurement taken on
 * another device or more than 90 days ago is STALE rather than silently current.
 */
object ModelTimingMath {
    const val SPREAD_RATIO = 0.15
    const val STALE_AFTER_MS = 90L * 24L * 60L * 60L * 1000L

    fun summarize(
        timing: StoredModelTiming?,
        nowEpochMs: Long,
        currentDeviceLabel: String,
    ): TimingSummary {
        if (timing == null || timing.runs.isEmpty()) return TimingSummary(TimingState.NONE)
        val newest = timing.runs.maxOf { it.measuredAtEpochMs }
        val stale = timing.deviceLabel != currentDeviceLabel ||
            nowEpochMs - newest > STALE_AFTER_MS
        val state = if (stale) TimingState.STALE else TimingState.MEASURED
        val valid = timing.runs.filter { it.tokensPerSecond > 0.0 }
        val ttft = timing.runs.map { it.ttftMs }.filter { it > 0L }.sorted()
            .let { values -> if (values.isEmpty()) null else values[values.size / 2] }
        if (valid.isEmpty()) {
            return TimingSummary(state, ttftMs = ttft, measuredAtEpochMs = newest, deviceLabel = timing.deviceLabel, runCount = timing.runs.size)
        }
        val sorted = valid.map { it.tokensPerSecond }.sorted()
        val min = sorted.first()
        val max = sorted.last()
        val spread = if (min > 0.0) (max - min) / min else 0.0
        val single = if (spread <= SPREAD_RATIO) sorted[sorted.size / 2] else null
        val range = if (single == null) min..max else null
        return TimingSummary(
            state = state,
            tokensPerSecond = single,
            tokensPerSecondRange = range,
            ttftMs = ttft,
            measuredAtEpochMs = newest,
            deviceLabel = timing.deviceLabel,
            runCount = timing.runs.size,
        )
    }
}

/** Latin-digit formatting for the timing line; the words around it come from resources. */
object ModelTimingFormat {
    fun tokensPerSecond(value: Double): String = oneDecimal(value)

    fun range(range: ClosedFloatingPointRange<Double>): String =
        oneDecimal(range.start) + "–" + oneDecimal(range.endInclusive)

    /** Milliseconds to whole deciseconds of a second: 940 ms is 0.9 s. */
    fun ttft(ttftMs: Long?): String? {
        if (ttftMs == null || ttftMs <= 0L) return null
        return oneDecimal(ttftMs / 1000.0)
    }

    /** ISO date in Latin digits; the card adds the locale's date wording. */
    fun date(epochMs: Long?): String? {
        if (epochMs == null || epochMs <= 0L) return null
        val format = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return SirrakFormat.latinDigits(format.format(java.util.Date(epochMs)))
    }

    private fun oneDecimal(value: Double): String {
        val tenths = Math.round(abs(value) * 10.0)
        val text = (tenths / 10).toString() + "." + (tenths % 10)
        return if (value < 0) "-" + text else text
    }
}

/**
 * docs/58 W2: the persisted three-run measurements, one record per installed GGUF file name. It
 * lives on the host (a service) so the Library cards and the model page read the same store. The
 * record is plain delimited text; the parsing rules are pure and there is no serialization plugin in
 * this module's runtime path.
 */
class ModelTimingStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _timings = MutableStateFlow(readAll())

    /** Current records keyed by GGUF file name; Compose collects this for card refreshes. */
    val timings: StateFlow<Map<String, StoredModelTiming>> = _timings.asStateFlow()

    fun summary(
        fileName: String?,
        currentDeviceLabel: String = deviceLabel(),
        nowEpochMs: Long = System.currentTimeMillis(),
    ): TimingSummary = ModelTimingMath.summarize(
        timing = fileName?.let { _timings.value[it] },
        nowEpochMs = nowEpochMs,
        currentDeviceLabel = currentDeviceLabel,
    )

    /** Replaces the record for [timing]'s file: one measurement session is exactly three runs. */
    fun record(timing: StoredModelTiming) {
        if (timing.fileName.isBlank() || timing.runs.isEmpty()) return
        prefs.edit().putString(key(timing.fileName), encode(timing)).apply()
        _timings.value = readAll()
    }

    fun clear(fileName: String) {
        prefs.edit().remove(key(fileName)).apply()
        _timings.value = readAll()
    }

    private fun key(fileName: String): String = "timing:" + fileName

    private fun readAll(): Map<String, StoredModelTiming> {
        val result = LinkedHashMap<String, StoredModelTiming>()
        prefs.all.forEach { (key, raw) ->
            if (!key.startsWith("timing:") || raw !is String) return@forEach
            decode(key.removePrefix("timing:"), raw)?.let { result[it.fileName] = it }
        }
        return result
    }

    private fun encode(timing: StoredModelTiming): String = listOf(
        clean(timing.deviceLabel),
        clean(timing.engineLabel),
        timing.contextTokens.toString(),
        timing.runs.joinToString(RUN_SEPARATOR) { run ->
            listOf(
                run.ttftMs.toString(),
                run.tokensPerSecond.toString(),
                run.generatedTokens.toString(),
                run.measuredAtEpochMs.toString(),
            ).joinToString(FIELD_SEPARATOR)
        },
    ).joinToString(RECORD_SEPARATOR)

    private fun decode(fileName: String, raw: String): StoredModelTiming? {
        val parts = raw.split(RECORD_SEPARATOR)
        if (parts.size < 4) return null
        val runs = parts[3].split(RUN_SEPARATOR).mapNotNull { runText ->
            val fields = runText.split(FIELD_SEPARATOR)
            if (fields.size != 4) return@mapNotNull null
            val ttft = fields[0].toLongOrNull() ?: return@mapNotNull null
            val tps = fields[1].toDoubleOrNull() ?: return@mapNotNull null
            val generated = fields[2].toIntOrNull() ?: return@mapNotNull null
            val at = fields[3].toLongOrNull() ?: return@mapNotNull null
            TimingRun(ttft, tps, generated, at)
        }
        if (runs.isEmpty()) return null
        return StoredModelTiming(
            fileName = fileName,
            deviceLabel = parts[0],
            engineLabel = parts[1],
            contextTokens = parts[2].toIntOrNull() ?: 0,
            runs = runs,
        )
    }

    private fun clean(value: String): String = value.replace(RECORD_SEPARATOR, " ")
        .replace(RUN_SEPARATOR, " ")
        .replace(FIELD_SEPARATOR, " ")

    companion object {
        private const val PREFS_NAME = "model_timings"
        private const val RECORD_SEPARATOR = "\u001F"
        private const val RUN_SEPARATOR = "\u001E"
        private const val FIELD_SEPARATOR = "\u001D"

        /**
         * The device the numbers were measured on. An emulator is named as one: no timing taken here
         * may ever be presented as a phone measurement (docs/56 binding rule).
         */
        fun deviceLabel(): String {
            val emulator = Build.FINGERPRINT.startsWith("generic") ||
                Build.FINGERPRINT.contains("emulator", ignoreCase = true) ||
                Build.MODEL.contains("sdk_gphone", ignoreCase = true) ||
                Build.HARDWARE.contains("goldfish", ignoreCase = true) ||
                Build.HARDWARE.contains("ranchu", ignoreCase = true)
            val kind = if (emulator) "emulator" else "device"
            return kind + " · " + Build.MANUFACTURER + " " + Build.MODEL + " · API " + Build.VERSION.SDK_INT
        }
    }
}
