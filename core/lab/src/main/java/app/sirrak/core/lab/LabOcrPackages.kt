package app.sirrak.core.lab

import kotlinx.coroutines.flow.StateFlow

/**
 * State of the optional Arabic OCR Nano package (2.3.0).
 *
 * The package is three files the app downloads once: a page detector, a line recogniser and the
 * 642-token vocabulary. Nothing is bundled, so the built-in engine stays the default until the user
 * asks for the download; a complete, verified package makes the Lab prefer the Nano engine.
 */
sealed interface LabOcrPackageState {
    /** Not installed and no transfer running. */
    data object Absent : LabOcrPackageState

    /** A transfer is running; [bytesDownloaded] and [totalBytes] are measured, never estimated. */
    data class Downloading(val bytesDownloaded: Long, val totalBytes: Long) : LabOcrPackageState

    /** Every byte arrived; the files are being checked before they are used. */
    data class Verifying(val totalBytes: Long) : LabOcrPackageState

    /** All three files are present, size-checked and SHA-256 verified. */
    data object Installed : LabOcrPackageState

    /** The last transfer stopped without installing; [failure] names the cause for the UI. */
    data class Failed(val failure: LabOcrPackageFailure) : LabOcrPackageState
}

/** Why an OCR Nano package transfer failed, in terms the task screen can name. */
enum class LabOcrPackageFailure {
    /** The privacy screen's offline-only switch blocks every transfer. */
    OFFLINE,

    /** The connection failed or the server answered a non-2xx status. */
    NETWORK,

    /** The device does not have the free space the package needs. */
    STORAGE,

    /** Bytes arrived, but a file did not match the digest the release published. */
    CHECKSUM,
    ;

    /** Stable id for logs and tests; never shown to the user. */
    val id: String get() = name.lowercase()
}

/**
 * The Lab's seam over the optional OCR Nano package. The host owns the paths, the network policy and
 * the transport; the feature only renders [state] and calls the three commands.
 */
interface LabOcrPackages {
    val state: StateFlow<LabOcrPackageState>

    /** Exact bytes the download will transfer; the sum of the three published files. */
    val downloadBytes: Long

    /** Starts the transfer unless one is already running or the package is installed. */
    fun install()

    /** Stops a running transfer and keeps the bytes already received for the next attempt. */
    fun cancel()

    /** Deletes the installed package; the Lab falls back to the built-in engine. */
    fun remove()
}
