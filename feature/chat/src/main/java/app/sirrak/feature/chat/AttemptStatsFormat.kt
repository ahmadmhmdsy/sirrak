package app.sirrak.feature.chat

import app.sirrak.core.runtime.AttemptStats
import java.util.Locale

/**
 * docs/59 A-2: the numbers under one side of a two-model comparison. The engine's STATS line reports
 * one decimal at this scale, so the UI shows the same resolution and never rounds a measurement into
 * a different claim. A missing part is null, not "0.0": an engine that did not measure prefill must
 * not read as an instant prefill.
 */
internal object AttemptStatsFormat {

    /** Generation speed from the engine's own measurement, one decimal. */
    fun speed(stats: AttemptStats): String? =
        if (stats.tokensPerSecond > 0.0) oneDecimal(stats.tokensPerSecond) else null

    /** Prefill time in seconds, one decimal; null when the engine did not report it. */
    fun prefillSeconds(stats: AttemptStats): String? =
        if (stats.prefillMs > 0.0) oneDecimal(stats.prefillMs / 1000.0) else null

    fun oneDecimal(value: Double): String = String.format(Locale.US, "%.1f", value)
}
