package app.sirrak.feature.voice

import app.sirrak.core.speech.SpeechReasons

/**
 * Pure decisions behind the dictation strips, kept out of the composables so they are plain JVM tests.
 */

/**
 * True only for a microphone-permission failure: that is the one failure whose fix lives in the
 * system app-settings page, so it is the only one that offers the "Open settings" action.
 */
internal fun wantsSettingsAction(reason: String?): Boolean = reason == SpeechReasons.NO_PERMISSION

/**
 * Clamps a recorder reading (normally 0f..1f) to the fraction the decorative meter can draw. A
 * non-finite reading draws nothing instead of a full bar, so a bad source can never fake loud input.
 */
internal fun meterFraction(level: Float): Float =
    if (level.isFinite()) level.coerceIn(0f, 1f) else 0f
