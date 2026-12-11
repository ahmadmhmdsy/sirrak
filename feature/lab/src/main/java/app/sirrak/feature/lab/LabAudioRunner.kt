package app.sirrak.feature.lab

import app.sirrak.core.lab.LabAudioFailure
import app.sirrak.core.lab.LabAudioPhase
import app.sirrak.core.lab.LabAudioResult
import app.sirrak.core.lab.LabAudioService
import java.util.concurrent.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What the audio task screen is showing right now. */
sealed interface LabAudioUiState {
    data object Idle : LabAudioUiState

    /** Decoding is indeterminate; chunking reports finished windows of the planned total. */
    data class Working(
        val phase: LabAudioPhase,
        val done: Int = 0,
        val total: Int = 0,
    ) : LabAudioUiState

    data class Done(val result: LabAudioResult.Done) : LabAudioUiState

    data class Failed(val failure: LabAudioFailure) : LabAudioUiState

    data object Cancelled : LabAudioUiState
}

/**
 * The audio task state machine, the same shape as [LabOcrRunner]: one run at a time, every failure named,
 * and cancellation shown as its own state so a cancelled job never looks like a broken engine.
 */
class LabAudioRunner(private val service: LabAudioService) {

    private val mutableState = MutableStateFlow<LabAudioUiState>(LabAudioUiState.Idle)
    val state: StateFlow<LabAudioUiState> = mutableState.asStateFlow()

    suspend fun transcribe(uri: String) {
        if (mutableState.value is LabAudioUiState.Working) return
        var phase = LabAudioPhase.DECODING
        var done = 0
        var total = 0
        mutableState.value = LabAudioUiState.Working(phase, done, total)
        try {
            val result = service.transcribe(
                uri = uri,
                onPhase = { next ->
                    phase = next
                    mutableState.value = LabAudioUiState.Working(phase, done, total)
                },
                onProgress = { finished, planned ->
                    done = finished
                    total = planned
                    mutableState.value = LabAudioUiState.Working(phase, done, total)
                },
            )
            mutableState.value = when (result) {
                is LabAudioResult.Done -> LabAudioUiState.Done(result)
                is LabAudioResult.Failed -> LabAudioUiState.Failed(result.failure)
                LabAudioResult.Cancelled -> LabAudioUiState.Cancelled
            }
        } catch (cancelled: CancellationException) {
            mutableState.value = LabAudioUiState.Cancelled
            throw cancelled
        } catch (unexpected: Throwable) {
            // The screen may only name known reasons; an unexpected engine crash is a named failure.
            mutableState.value = LabAudioUiState.Failed(LabAudioFailure.FAILED)
        }
    }

    /** Returns to idle; ignored while a run is in flight so a late answer cannot reopen the form. */
    fun reset() {
        if (mutableState.value !is LabAudioUiState.Working) mutableState.value = LabAudioUiState.Idle
    }
}
