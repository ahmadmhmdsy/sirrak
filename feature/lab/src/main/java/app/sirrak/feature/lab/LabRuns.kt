package app.sirrak.feature.lab

import app.sirrak.core.lab.LabAudioFailure
import app.sirrak.core.lab.LabAudioResult
import app.sirrak.core.lab.LabAudioService
import app.sirrak.core.lab.LabDraft
import app.sirrak.core.lab.LabDraftKind
import app.sirrak.core.lab.LabDraftRules
import app.sirrak.core.lab.LabDraftStatus
import app.sirrak.core.lab.LabDraftStore
import app.sirrak.core.lab.LabImage
import app.sirrak.core.lab.LabOcrException
import app.sirrak.core.lab.LabOcrFailure
import app.sirrak.core.lab.LabOcrService
import app.sirrak.core.lab.LabRunService
import app.sirrak.core.lab.LabText
import app.sirrak.core.lab.LabTextFailure
import app.sirrak.core.lab.LabTextTask
import java.util.UUID
import java.util.concurrent.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 2.2.5 (J-P0-2): the Lab's one app-scoped run owner. 2.2.0 ran the engine inside the page's
 * [androidx.compose.runtime.rememberCoroutineScope], so the back gesture cancelled the work, rotation
 * restarted it, process death erased the result, and an edited text existed only in a composition
 * variable. This class keeps every job as a [LabDraft] in [store], launches it on the app scope handed
 * in by the host, and only ever updates a record it created.
 */
class LabRuns(
    private val ocr: LabOcrService,
    private val audio: LabAudioService,
    /** 2.5.0: the text tasks run on the chat engine; the host binds [LabTextRunner], tests bind a lambda. */
    private val textRunner: TextTaskRunner,
    private val store: LabDraftStore,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
    private val ids: () -> String = { UUID.randomUUID().toString() },
) : LabRunService {

    private val mutable: MutableStateFlow<List<LabDraft>>

    override val drafts: StateFlow<List<LabDraft>>

    init {
        // A RUNNING record found here belongs to a process that no longer exists. Saying so is the
        // honest state; pretending it is still working would be a lie no one could clear.
        // Interrupt first, then cap: a stale RUNNING record is history now, so the cap may replace it
        // with a newer record, while a live RUNNING record (never present here) would be kept.
        val loaded = LabDraftRules.cap(LabDraftRules.interruptStale(store.load(), clock()))
        mutable = MutableStateFlow(loaded)
        drafts = mutable.asStateFlow()
        store.save(mutable.value)
    }

    // 2.6.0 interaction P1-I-2: one run per task kind. A second page (or the same page reopened)
    // used to start a second job on the same engine whose stop() is process-wide, so stopping one
    // run could stop the other's generation. Starting again while one is live returns the live id
    // instead, which is also the page's reattachment handle.
    private fun running(kind: LabDraftKind): LabDraft? =
        mutable.value.firstOrNull { it.kind == kind && it.status == LabDraftStatus.RUNNING }

    private fun runningText(): LabDraft? =
        mutable.value.firstOrNull {
            it.status == LabDraftStatus.RUNNING &&
                (it.kind == LabDraftKind.TASHKEEL || it.kind == LabDraftKind.TRANSLATION)
        }

    override fun startOcr(image: LabImage): String {
        running(LabDraftKind.OCR)?.let { return it.id }
        return start(
            kind = LabDraftKind.OCR,
            fallbackFailureId = LabOcrFailure.ENGINE_FAILED.id,
        ) {
            try {
                RunOutcome.Done(ocr.extract(image).text)
            } catch (known: LabOcrException) {
                RunOutcome.Failed(known.failure.id)
            }
        }
    }

    override fun startAudio(uri: String): String {
        running(LabDraftKind.AUDIO)?.let { return it.id }
        return start(
            kind = LabDraftKind.AUDIO,
            fallbackFailureId = LabAudioFailure.FAILED.id,
            source = uri,
        ) {
            when (val result = audio.transcribe(uri, onPhase = {}, onProgress = { _, _ -> })) {
                is LabAudioResult.Done -> RunOutcome.Done(result.text)
                is LabAudioResult.Failed -> RunOutcome.Failed(result.failure.id)
                LabAudioResult.Cancelled -> RunOutcome.Stopped
            }
        }
    }

    override fun startTashkeel(text: String): String = startText(LabDraftKind.TASHKEEL, LabTextTask.TASHKEEL, text)

    override fun startTranslation(text: String): String =
        startText(LabDraftKind.TRANSLATION, LabTextTask.TRANSLATE_EN_AR, text)

    private fun startText(kind: LabDraftKind, task: LabTextTask, input: String): String {
        // The two text tasks share one chat engine, so the guard spans both kinds, not one.
        runningText()?.let { return it.id }
        return start(
            kind = kind,
            fallbackFailureId = LabTextFailure.ENGINE_FAILED.id,
            // The draft keeps what the reader submitted, so "open" on the Lab list can show the
            // source text next to the result (the audio draft keeps its URI the same way).
            source = LabText.tidy(input),
        ) {
            when (val outcome = textRunner.run(task, input)) {
                is LabTextOutcome.Done -> RunOutcome.Done(outcome.text)
                is LabTextOutcome.Failed -> RunOutcome.Failed(outcome.failure.id)
                LabTextOutcome.Stopped -> RunOutcome.Stopped
            }
        }
    }

    override fun updateText(id: String, text: String) {
        mutable.update { list ->
            list.map { draft ->
                if (draft.id == id && draft.status == LabDraftStatus.DONE) {
                    draft.copy(text = text, updatedAtEpochMs = clock())
                } else {
                    draft
                }
            }
        }
        // A keystroke must not write a file on the UI thread. The launch lands on the app scope and
        // the in-memory list is already current, so a lost write only shortens the last 300 ms of edits.
        persistJob?.cancel()
        persistJob = scope.launch {
            delay(EDIT_PERSIST_DELAY_MS)
            store.save(mutable.value)
        }
    }

    override fun discard(id: String) {
        cancel(id)
        update { LabDraftRules.remove(it, id) }
    }

    override fun cancel(id: String) {
        val running = mutable.value.firstOrNull { it.id == id && it.status == LabDraftStatus.RUNNING }
        if (running == null) return
        update { list ->
            list.map { draft ->
                if (draft.id == id) {
                    draft.copy(status = LabDraftStatus.CANCELLED, updatedAtEpochMs = clock())
                } else {
                    draft
                }
            }
        }
        jobs.remove(id)?.cancel()
    }

    private fun start(
        kind: LabDraftKind,
        fallbackFailureId: String,
        source: String? = null,
        block: suspend () -> RunOutcome,
    ): String {
        val id = ids()
        val now = clock()
        update {
            LabDraftRules.upsert(
                it,
                LabDraft(
                    id = id,
                    kind = kind,
                    status = LabDraftStatus.RUNNING,
                    createdAtEpochMs = now,
                    source = source,
                ),
            )
        }
        val job = scope.launch(start = CoroutineStart.LAZY) {
            val outcome = try {
                block()
            } catch (cancelled: CancellationException) {
                // The app scope survives navigation; only a shutting-down process can cancel this.
                RunOutcome.Stopped
            } catch (unexpected: Throwable) {
                // The list may only name known reasons; an engine crash is still a stopped job.
                RunOutcome.Failed(fallbackFailureId)
            }
            finish(id, outcome)
            jobs.remove(id)
        }
        jobs[id] = job
        job.start()
        return id
    }

    private fun finish(id: String, outcome: RunOutcome) {
        val now = clock()
        update { list ->
            list.map { draft ->
                if (draft.id != id || draft.status != LabDraftStatus.RUNNING) {
                    draft
                } else {
                    when (outcome) {
                        is RunOutcome.Done -> draft.copy(
                            status = LabDraftStatus.DONE,
                            text = outcome.text,
                            failureId = null,
                            updatedAtEpochMs = now,
                        )
                        is RunOutcome.Failed -> draft.copy(
                            status = LabDraftStatus.FAILED,
                            text = "",
                            failureId = outcome.failureId,
                            updatedAtEpochMs = now,
                        )
                        RunOutcome.Stopped -> draft.copy(
                            status = LabDraftStatus.INTERRUPTED,
                            failureId = null,
                            updatedAtEpochMs = now,
                        )
                    }
                }
            }
        }
    }

    private fun update(transform: (List<LabDraft>) -> List<LabDraft>) {
        mutable.update(transform)
        persistJob?.cancel()
        store.save(mutable.value)
    }

    private var persistJob: Job? = null


    private val jobs = HashMap<String, Job>()

    private companion object {
        /** Typing pause after which an edited text is flushed to the draft file. */
        const val EDIT_PERSIST_DELAY_MS = 300L
    }

    private sealed interface RunOutcome {
        data class Done(val text: String) : RunOutcome
        data class Failed(val failureId: String) : RunOutcome
        data object Stopped : RunOutcome
    }
}
