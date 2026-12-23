package app.sirrak.feature.chat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.sirrak.core.runtime.EngineStats
import app.sirrak.core.runtime.GenerationSpeed
import app.sirrak.core.runtime.TokenEstimate
import kotlin.math.roundToInt

/**
 * The streaming clock and live statistics of [ChatStore], split out for docs/89 2.9 step 11 without
 * a behaviour change: which wait stage a turn is in, when it started, when its first token arrived,
 * and the live/settled speed the wait line and the answer footer show (P0-6).
 *
 * The store still owns the turn itself; it reports tokens and engine stats here, and reads the
 * Compose state exposed below through its unchanged public properties and functions.
 */
internal class ChatTurnClock(private val clock: () -> Long) {
    /** P0-6: what the current turn is doing, for the wait line; null when nothing is in flight. */
    var stage by mutableStateOf<ChatStore.Stage?>(null)
        private set

    /** Wall clock when [stage] began, so the wait line can count seconds instead of guessing. */
    var stageSince by mutableStateOf(0L)
        private set

    /** Wall clock when the whole turn began (queueing included); 0 when idle. */
    var turnStartedAt by mutableStateOf(0L)
        private set

    /** Wall clock when the first token arrived; null before it. */
    var firstTokenAt by mutableStateOf<Long?>(null)
        private set

    /** Tokens decoded so far in the current answer, for the live speed while it streams. */
    var liveTokens by mutableStateOf(0)
        private set

    /** P0-6: the engine's measured prefill time of the last answer, for a realistic wait estimate. */
    var lastPrefillMs by mutableStateOf(0.0)
        private set

    /** Approximate output speed of the last completed answer; null until one finishes. */
    var lastSpeed by mutableStateOf<Float?>(null)
        private set

    /** Estimated tokens in the last completed answer; null until one finishes. */
    var lastCompletionTokens by mutableStateOf<Int?>(null)
        private set

    /** Starts the clock for one turn; the wait line's elapsed counts from here. */
    fun beginTurn() {
        turnStartedAt = clock()
        firstTokenAt = null
        liveTokens = 0
    }

    /** The queued turn starts when the model is ready: the wait line's elapsed restarts here. */
    fun turnBeganAtModelReady() {
        turnStartedAt = clock()
    }

    /** Clears the live timing of a turn that is no longer running. */
    fun resetTurnTiming() {
        turnStartedAt = 0L
        firstTokenAt = null
        liveTokens = 0
    }

    fun beginStage(next: ChatStore.Stage) {
        stage = next
        stageSince = clock()
    }

    fun endStage() {
        stage = null
    }

    /**
     * P0-6: the first token ends the silent wait; the stage line switches to "writing" and the live
     * speed starts counting from here, not from the send.
     */
    fun onFirstToken() {
        if (firstTokenAt != null) return
        firstTokenAt = clock()
        beginStage(ChatStore.Stage.WRITING)
    }

    /** Tokens decoded so far in the current answer, for the live speed while it streams. */
    fun updateLiveTokens(count: Int) {
        liveTokens = count
    }

    /** P0-6: the engine's measured prefill time of the current answer. */
    fun recordPrefill(prefillMs: Double) {
        lastPrefillMs = prefillMs
    }

    /**
     * P0-6: report the engine's measured generation speed, the same number as its STATS line; the
     * estimate stays only for engines that measure nothing.
     */
    fun recordEngineStats(stats: EngineStats, text: String) {
        lastCompletionTokens = stats.generatedTokens.takeIf { it > 0 } ?: TokenEstimate.tokens(text)
        lastSpeed = stats.tokensPerSecond.toFloat()
    }

    /**
     * P0-6: generation-only speed. The engine's tok/s measures generation, so prefill time is excluded
     * here too; the old number divided the whole request (including a ~27 s prefill) and read ~3x low.
     */
    fun recordSpeed(text: String, startedAt: Long) {
        val generationStart = firstTokenAt ?: startedAt
        val duration = (clock() - generationStart).coerceAtLeast(0L)
        lastCompletionTokens = liveTokens.takeIf { it > 0 } ?: TokenEstimate.tokens(text)
        lastSpeed = GenerationSpeed.tokensPerSecond(text, duration)
    }

    /** P0-6: live generation speed while a stream runs; the settled number comes from [recordSpeed]. */
    fun liveSpeed(): Float? {
        val start = firstTokenAt ?: return null
        val elapsed = (clock() - start).coerceAtLeast(1L)
        if (liveTokens <= 0) return null
        return liveTokens * 1_000f / elapsed
    }

    /** P0-6: rough seconds left, from the last answer's length and the current generation speed. */
    fun etaSeconds(): Int? {
        val speed = liveSpeed() ?: return null
        if (speed <= 0.05f) return null
        val expected = (lastCompletionTokens ?: DEFAULT_EXPECTED_TOKENS)
            .coerceAtLeast(liveTokens + 1)
        return ((expected - liveTokens) / speed).roundToInt().coerceAtLeast(0)
    }

    private companion object {
        /** P0-6: expected answer length when nothing longer has been measured yet. */
        const val DEFAULT_EXPECTED_TOKENS = 96
    }
}
