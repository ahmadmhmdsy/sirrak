package app.sirrak.feature.lab

import app.sirrak.core.lab.LabImage
import app.sirrak.core.lab.LabOcrException
import app.sirrak.core.lab.LabOcrFailure
import app.sirrak.core.lab.LabOcrResult
import app.sirrak.core.lab.LabOcrService
import java.util.concurrent.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What the OCR task screen is showing right now. */
sealed interface LabOcrUiState {
    /** No image picked yet (or the previous run was cleared). */
    data object Idle : LabOcrUiState

    /** An extraction is running; the screen shows an indeterminate progress state, never a fake %. */
    data object Working : LabOcrUiState

    /** The engine answered; the screen opens [result] in the editable field. */
    data class Done(val result: LabOcrResult) : LabOcrUiState

    /** The engine refused; the screen names [failure] instead of showing an exception message. */
    data class Failed(val failure: LabOcrFailure) : LabOcrUiState
}

/**
 * The OCR task state machine: one run at a time, every engine failure mapped to a named state, and
 * cancellation (the user left the page) returning to idle rather than leaving a spinning screen.
 * The screen owns the editable text; this runner owns only the run's lifecycle.
 */
class LabOcrRunner(private val service: LabOcrService) {

    private val mutableState = MutableStateFlow<LabOcrUiState>(LabOcrUiState.Idle)
    val state: StateFlow<LabOcrUiState> = mutableState.asStateFlow()

    /** Runs one extraction unless one is already running. */
    suspend fun extract(image: LabImage) {
        if (mutableState.value is LabOcrUiState.Working) return
        mutableState.value = LabOcrUiState.Working
        try {
            mutableState.value = LabOcrUiState.Done(service.extract(image))
        } catch (cancelled: CancellationException) {
            mutableState.value = LabOcrUiState.Idle
            throw cancelled
        } catch (known: LabOcrException) {
            mutableState.value = LabOcrUiState.Failed(known.failure)
        } catch (unexpected: Throwable) {
            // The screen may only name known reasons; an engine crash is still a failed extraction.
            mutableState.value = LabOcrUiState.Failed(LabOcrFailure.ENGINE_FAILED)
        }
    }

    /** Returns to idle; ignored while a run is in flight so a late answer cannot reopen the form. */
    fun reset() {
        if (mutableState.value !is LabOcrUiState.Working) mutableState.value = LabOcrUiState.Idle
    }
}
