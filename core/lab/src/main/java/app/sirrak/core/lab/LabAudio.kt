package app.sirrak.core.lab

/**
 * The audio-file transcription seam the Lab owns and the app binds, next to [LabOcrService].
 *
 * It is Android-free on purpose: the task screen passes the picker's URI as a string, a JVM fake can
 * answer in feature tests, and :app opens it with MediaExtractor behind this interface.
 */
interface LabAudioService {
    /** Whether the task can run now; the screen uses this to offer the Library instead of a dead button. */
    fun availability(): LabAudioAvailability

    /** Decodes and transcribes one picked audio file; progress reports finished windows, never a fake %. */
    suspend fun transcribe(
        uri: String,
        onPhase: (LabAudioPhase) -> Unit,
        onProgress: (done: Int, total: Int) -> Unit,
    ): LabAudioResult
}

/** What the service is doing; decode is indeterminate and the chunk phase reports counts. */
enum class LabAudioPhase { DECODING, TRANSCRIBING }

sealed interface LabAudioAvailability {
    data object Ready : LabAudioAvailability

    /** The task needs a speech model from the Library; no download UI is duplicated in the Lab. */
    data object MissingModel : LabAudioAvailability

    /** The host has no recogniser at all (a build/composition problem, not a user action). */
    data object MissingEngine : LabAudioAvailability
}

/** Named failures the task screen can translate without reading an exception. */
enum class LabAudioFailure(val id: String) {
    UNSUPPORTED("lab-audio-unsupported"),
    TOO_LONG("lab-audio-too-long"),
    TOO_LARGE("lab-audio-too-large"),
    DECODE_FAILED("lab-audio-decode-failed"),
    NO_SPEECH("lab-audio-no-speech"),
    FAILED("lab-audio-failed"),
    CANCELLED("lab-audio-cancelled"),
}

sealed interface LabAudioResult {
    data class Done(val text: String, val chunks: Int, val durationMs: Long) : LabAudioResult

    data class Failed(val failure: LabAudioFailure, val chunksDone: Int = 0) : LabAudioResult

    data object Cancelled : LabAudioResult
}

/** One owner for the shipped limits so the card copy and the service cannot drift. */
object LabAudioLimits {
    /** The picked file's declared size ceiling; checked before any decode. */
    const val MAX_BYTES: Long = 100L * 1024L * 1024L

    /** Stated on the card and enforced by the decoder and the service. */
    const val MAX_DURATION_MS: Long = 10L * 60L * 1000L
}
