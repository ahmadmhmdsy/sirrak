package app.sirrak.feature.voice

import app.sirrak.core.speech.SpeechArchiveInspection
import app.sirrak.core.speech.SpeechDownloadPlan
import app.sirrak.core.speech.SpeechInstallOutcome
import app.sirrak.core.speech.SpeechInstallState
import app.sirrak.core.speech.SpeechLinkResult
import app.sirrak.core.speech.SpeechModelInstaller
import app.sirrak.core.speech.SpeechModelSourceHost
import app.sirrak.core.speech.SpeechModelVariant
import app.sirrak.core.speech.SpeechPlans
import app.sirrak.core.speech.SpeechReasons
import app.sirrak.core.speech.SpeechRepo
import app.sirrak.core.speech.SpeechRepoListing
import app.sirrak.core.speech.SpeechRepoParse
import app.sirrak.core.speech.SpeechSourceParser
import app.sirrak.core.speech.SpeechVariantDetection
import app.sirrak.core.speech.SpeechWhisperSets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The three sources the "Add a speech model" sheet offers. Order is the order it shows them. */
enum class SpeechSourceOption { FILE, HUGGING_FACE, LINK }

/**
 * Everything the acquisition sheet renders. It is deliberately plain data (no Compose types), so the
 * whole source flow can be unit-tested with a fake host and a fake installer, and a preview can drive
 * any state without network or storage.
 *
 * [variants] is what the last successful check found, in the detector's order. [sourceLabel] is the
 * normalised source (a repo id or an archive file name) shown above the variants; it is data, never a
 * sentence. [error] is a stable [SpeechReasons] code the sheet localises.
 */
data class SpeechAcquisitionUiState(
    val open: Boolean = false,
    val option: SpeechSourceOption? = null,
    val repoText: String = "",
    val linkText: String = "",
    val checking: Boolean = false,
    val variants: List<SpeechModelVariant> = emptyList(),
    val sourceLabel: String? = null,
    val error: String? = null,
    val installing: Boolean = false,
    val progress: SpeechInstallState = SpeechInstallState.Idle,
) {
    /** True while either a check or an install is in flight; the sheet disables its controls. */
    val busy: Boolean get() = checking || installing
}

/**
 * The pure flow controller for the acquisition sheet. It parses the field with the core rules, asks
 * [SpeechModelSourceHost] for the raw listing, runs [SpeechWhisperSets] on it and builds a
 * [SpeechDownloadPlan] only for the variant the user picked; the actual download/import is the
 * installer's. No Android or Compose type appears here, so the flow is a plain JVM test.
 *
 * A null [sources] or [installer] means the host has not wired the network path yet: the sheet still
 * opens, and choosing a network source reports [SpeechReasons.SOURCE_UNAVAILABLE] instead of
 * pretending to fetch. "From files" never needs either seam.
 */
class SpeechAcquisitionController(
    private val sources: SpeechModelSourceHost?,
    private val installer: SpeechModelInstaller?,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(SpeechAcquisitionUiState())
    val state: StateFlow<SpeechAcquisitionUiState> = _state.asStateFlow()

    private var repo: SpeechRepo? = null
    private var archiveUrl: String? = null
    private var archiveFileName: String? = null

    /** Monotonic token: a result for an older request (or a closed sheet) is dropped. */
    private var generation = 0

    init {
        installer?.let { current ->
            scope.launch {
                current.state.collect { progress ->
                    _state.value = _state.value.copy(progress = progress)
                }
            }
        }
    }

    fun open() {
        if (_state.value.open) return
        _state.value = SpeechAcquisitionUiState(open = true)
    }

    /** Closes the sheet. An install in flight is never silently abandoned. */
    fun close() {
        if (_state.value.installing) return
        generation++
        _state.value = SpeechAcquisitionUiState()
    }

    /** Returns from a source pane to the chooser, dropping that pane's result. */
    fun back() {
        if (_state.value.busy) return
        generation++
        _state.value = SpeechAcquisitionUiState(open = true)
    }

    /** Chooses a source pane. [SpeechSourceOption.FILE] is owned by the caller (the SAF picker). */
    fun choose(option: SpeechSourceOption) {
        if (_state.value.busy || option == SpeechSourceOption.FILE) return
        generation++
        repo = null
        archiveUrl = null
        archiveFileName = null
        _state.value = _state.value.copy(
            option = option,
            checking = false,
            variants = emptyList(),
            sourceLabel = null,
            error = null,
        )
    }

    fun setRepoText(text: String) {
        if (_state.value.busy) return
        _state.value = _state.value.copy(repoText = text, error = null)
    }

    fun setLinkText(text: String) {
        if (_state.value.busy) return
        _state.value = _state.value.copy(linkText = text, error = null)
    }

    /** Validates the current field, fetches the listing and detects every Whisper variant. */
    fun check() {
        val current = _state.value
        if (current.busy) return
        if (sources == null || installer == null) {
            _state.value = current.copy(error = SpeechReasons.SOURCE_UNAVAILABLE)
            return
        }
        when (current.option) {
            SpeechSourceOption.HUGGING_FACE -> checkRepo(current)
            SpeechSourceOption.LINK -> checkLink(current)
            SpeechSourceOption.FILE, null -> Unit
        }
    }

    private fun checkRepo(current: SpeechAcquisitionUiState) {
        when (val parsed = SpeechSourceParser.huggingFaceRepo(current.repoText)) {
            is SpeechRepoParse.Rejected -> {
                _state.value = current.copy(error = parsed.reason, variants = emptyList())
            }
            is SpeechRepoParse.Ready -> {
                repo = parsed.repo
                archiveUrl = null
                archiveFileName = null
                val token = ++generation
                _state.value = current.copy(checking = true, error = null, variants = emptyList(), sourceLabel = null)
                scope.launch {
                    val listing = sources!!.listRepository(parsed.repo)
                    if (token != generation) return@launch
                    _state.value = when (listing) {
                        is SpeechRepoListing.Rejected -> _state.value.copy(
                            checking = false,
                            error = listing.reason,
                        )
                        is SpeechRepoListing.Ready -> when (
                            val detection = SpeechWhisperSets.detect(listing.files)
                        ) {
                            is SpeechVariantDetection.Rejected -> _state.value.copy(
                                checking = false,
                                error = detection.reason,
                            )
                            is SpeechVariantDetection.Detected -> _state.value.copy(
                                checking = false,
                                variants = detection.variants,
                                sourceLabel = parsed.repo.id,
                            )
                        }
                    }
                }
            }
        }
    }

    private fun checkLink(current: SpeechAcquisitionUiState) {
        when (val link = SpeechSourceParser.link(current.linkText)) {
            is SpeechLinkResult.Rejected -> {
                _state.value = current.copy(error = link.reason, variants = emptyList())
            }
            is SpeechLinkResult.Zip -> {
                repo = null
                archiveUrl = link.url
                archiveFileName = link.fileName
                val token = ++generation
                _state.value = current.copy(checking = true, error = null, variants = emptyList(), sourceLabel = null)
                scope.launch {
                    val inspection = sources!!.inspectArchive(link.url, link.fileName)
                    if (token != generation) return@launch
                    _state.value = when (inspection) {
                        is SpeechArchiveInspection.Rejected -> _state.value.copy(
                            checking = false,
                            error = inspection.reason,
                        )
                        is SpeechArchiveInspection.Ready -> _state.value.copy(
                            checking = false,
                            variants = inspection.variants,
                            sourceLabel = inspection.fileName,
                        )
                    }
                }
            }
        }
    }

    /**
     * Starts installing [variant]. The plan is the only thing handed to the installer; the sheet then
     * renders the installer's progress. A successful install closes the sheet because the store's
     * model list updates underneath it; a failure keeps the sheet open with its reason.
     */
    fun install(variant: SpeechModelVariant) {
        val current = _state.value
        if (current.busy) return
        val currentInstaller = installer
        if (currentInstaller == null || sources == null) {
            _state.value = current.copy(error = SpeechReasons.SOURCE_UNAVAILABLE)
            return
        }
        if (!variant.installable) {
            _state.value = current.copy(error = variant.rejection ?: SpeechReasons.INSTALL_FAILED)
            return
        }
        val plan: SpeechDownloadPlan? = when (current.option) {
            SpeechSourceOption.HUGGING_FACE -> repo?.let { SpeechPlans.repository(it, variant) }
            SpeechSourceOption.LINK -> {
                val url = archiveUrl
                val name = archiveFileName
                if (url != null && name != null) SpeechPlans.archive(url, name, variant) else null
            }
            else -> null
        }
        if (plan == null) {
            _state.value = current.copy(error = SpeechReasons.SOURCE_UNAVAILABLE)
            return
        }
        val token = ++generation
        _state.value = current.copy(installing = true, error = null)
        scope.launch {
            val outcome = currentInstaller.install(plan)
            if (token != generation) return@launch
            _state.value = when (outcome) {
                is SpeechInstallOutcome.Installed -> SpeechAcquisitionUiState()
                is SpeechInstallOutcome.Failed -> _state.value.copy(
                    installing = false,
                    error = outcome.reason,
                )
                is SpeechInstallOutcome.Cancelled -> _state.value.copy(installing = false)
            }
        }
    }

    /** Stops the install in flight; the store's atomic import leaves no partial model behind. */
    fun cancelInstall() {
        if (!_state.value.installing) return
        generation++
        installer?.cancel()
        _state.value = _state.value.copy(
            installing = false,
            progress = SpeechInstallState.Idle,
            error = null,
        )
    }

    fun dismissError() {
        if (_state.value.busy) return
        _state.value = _state.value.copy(error = null)
    }
}
