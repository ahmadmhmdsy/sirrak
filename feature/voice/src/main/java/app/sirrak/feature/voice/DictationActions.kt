package app.sirrak.feature.voice

import app.sirrak.core.speech.SpeechReasons

/**
 * Pure decisions behind the dictation strips, kept out of the composables so they are plain JVM tests.
 */

/** Where a dictation failure can be repaired, if anywhere. */
internal enum class FailureRoute {
    /** Nothing the app can show; the strip keeps Dismiss only. */
    NONE,

    /** The microphone grant lives in the system app-settings page. */
    APP_SETTINGS,

    /** A failed engine load is repaired in Settings > Voice (the model list and the retry). */
    VOICE_SETTINGS,

    /** 2.10 step 13 (X4): the isolated engine stopped; record again to retry after reconnect. */
    RETRY,
}

/**
 * Only failures the user can actually repair carry a route. A denied microphone can be re-enabled
 * in the system app settings; a failed speech-engine load is retried in Settings > Voice. Every
 * other failure is a strip with Dismiss, not a dead-end button.
 */
internal fun failureRoute(reason: String?): FailureRoute = when (reason) {
    SpeechReasons.NO_PERMISSION -> FailureRoute.APP_SETTINGS
    SpeechReasons.ENGINE_LOAD_FAILED -> FailureRoute.VOICE_SETTINGS
    SpeechReasons.PROCESS_LOST -> FailureRoute.RETRY
    else -> FailureRoute.NONE
}

/**
 * Clamps a recorder reading (normally 0f..1f) to the fraction the decorative meter can draw. A
 * non-finite reading draws nothing instead of a full bar, so a bad source can never fake loud input.
 */
internal fun meterFraction(level: Float): Float =
    if (level.isFinite()) level.coerceIn(0f, 1f) else 0f
