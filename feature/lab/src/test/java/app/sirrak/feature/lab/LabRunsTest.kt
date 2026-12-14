package app.sirrak.feature.lab

import app.sirrak.core.lab.LabAudioAvailability
import app.sirrak.core.lab.LabAudioFailure
import app.sirrak.core.lab.LabAudioPhase
import app.sirrak.core.lab.LabAudioResult
import app.sirrak.core.lab.LabAudioService
import app.sirrak.core.lab.LabDraft
import app.sirrak.core.lab.LabDraftKind
import app.sirrak.core.lab.LabDraftStatus
import app.sirrak.core.lab.LabDraftStore
import app.sirrak.core.lab.LabImage
import app.sirrak.core.lab.LabOcrException
import app.sirrak.core.lab.LabOcrFailure
import app.sirrak.core.lab.LabOcrResult
import app.sirrak.core.lab.LabOcrService
import app.sirrak.core.lab.LabTextFailure
import app.sirrak.core.lab.LabTextTask
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LabRunsTest {

    private val image = LabImage(byteArrayOf(1, 2, 3), "image/png")

    private class FakeStore(initial: List<LabDraft> = emptyList()) : LabDraftStore {
        // Written from the run scope (Dispatchers.Default) and read from the test thread.
        @Volatile
        var loaded: List<LabDraft> = initial
        override fun load(): List<LabDraft> = loaded
        override fun save(drafts: List<LabDraft>) {
            loaded = drafts
        }
    }

    private class FakeOcr(
        private val answer: () -> LabOcrResult,
    ) : LabOcrService {
        override suspend fun extract(image: LabImage): LabOcrResult = answer()
    }

    private class GatedOcr : LabOcrService {
        val gate = CompletableDeferred<Unit>()
        override suspend fun extract(image: LabImage): LabOcrResult {
            gate.await()
            return LabOcrResult("متأخر", listOf("متأخر"), 10, 10, 9L)
        }
    }

    private class FakeAudio(
        private val answer: () -> LabAudioResult,
    ) : LabAudioService {
        override fun availability() = LabAudioAvailability.Ready
        override suspend fun transcribe(
            uri: String,
            onPhase: (LabAudioPhase) -> Unit,
            onProgress: (done: Int, total: Int) -> Unit,
        ): LabAudioResult = answer()
    }

    private class FakeText(
        private val answer: suspend (LabTextTask, String) -> LabTextOutcome,
    ) : TextTaskRunner {
        override suspend fun run(task: LabTextTask, input: String): LabTextOutcome = answer(task, input)
    }

    private fun runs(
        store: LabDraftStore,
        ocr: LabOcrService = FakeOcr { LabOcrResult("نص", listOf("نص"), 10, 10, 1L) },
        audio: LabAudioService = FakeAudio { LabAudioResult.Done("كلام", 2, 1_000L) },
        text: TextTaskRunner = FakeText { _, _ -> LabTextOutcome.Done("نص") },
        scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    ) = LabRuns(
        ocr = ocr,
        audio = audio,
        textRunner = text,
        store = store,
        scope = scope,
        clock = { 1_000L },
        ids = { "id-1" },
    )


    private suspend fun awaitDraft(
        drafts: StateFlow<List<LabDraft>>,
        id: String,
        predicate: (LabDraft) -> Boolean,
    ): LabDraft = withTimeout(5_000L) {
        var found = drafts.value.firstOrNull { it.id == id && predicate(it) }
        while (found == null) {
            delay(10L)
            found = drafts.value.firstOrNull { it.id == id && predicate(it) }
        }
        found
    }

    private suspend fun awaitStored(
        store: FakeStore,
        id: String,
        predicate: (LabDraft) -> Boolean,
    ): LabDraft = withTimeout(5_000L) {
        var found = store.loaded.firstOrNull { it.id == id && predicate(it) }
        while (found == null) {
            delay(10L)
            found = store.loaded.firstOrNull { it.id == id && predicate(it) }
        }
        found
    }

    @Test
    fun aRunOutlivesTheCallerAndLandsInTheStore() = runBlocking {
        val store = FakeStore()
        val ocr = GatedOcr()
        val runs = runs(store, ocr = ocr)
        val id = runs.startOcr(image)
        // The engine cannot finish before this assertion, so RUNNING is observed, not raced.
        assertEquals(LabDraftStatus.RUNNING, runs.drafts.value.first { it.id == id }.status)
        ocr.gate.complete(Unit)
        val done = awaitDraft(runs.drafts, id) { it.status != LabDraftStatus.RUNNING }
        assertEquals(LabDraftStatus.DONE, done.status)
        assertEquals("متأخر", done.text)
        assertEquals(LabDraftKind.OCR, done.kind)
        // Persistence happens after the visible state change; wait for the write, do not race it.
        val stored = awaitStored(store, id) { true }
        assertEquals("متأخر", stored.text)
    }

    @Test
    fun aKnownEngineFailureIsSavedWithItsCode() = runBlocking {
        val store = FakeStore()
        val runs = runs(
            store,
            ocr = FakeOcr { throw LabOcrException(LabOcrFailure.OUT_OF_MEMORY, "too big") },
        )
        val id = runs.startOcr(image)
        val failed = awaitDraft(runs.drafts, id) { it.status == LabDraftStatus.FAILED }
        assertEquals(LabOcrFailure.OUT_OF_MEMORY.id, failed.failureId)
        assertEquals("", failed.text)
    }

    @Test
    fun anUnexpectedCrashIsAFailureNotACrash() = runBlocking {
        val runs = runs(FakeStore(), ocr = FakeOcr { error("engine exploded") })
        val id = runs.startOcr(image)
        val failed = awaitDraft(runs.drafts, id) { it.status == LabDraftStatus.FAILED }
        assertEquals(LabOcrFailure.ENGINE_FAILED.id, failed.failureId)
    }

    @Test
    fun audioResultsAndRefusalsLandInTheirOwnDrafts() = runBlocking {
        val store = FakeStore()
        val runs = runs(
            store,
            audio = FakeAudio { LabAudioResult.Failed(LabAudioFailure.TOO_LONG) },
        )
        val failedId = runs.startAudio("content://audio/1")
        val failed = awaitDraft(runs.drafts, failedId) { it.status == LabDraftStatus.FAILED }
        assertEquals(LabAudioFailure.TOO_LONG.id, failed.failureId)
        assertEquals(LabDraftKind.AUDIO, failed.kind)
        assertEquals("content://audio/1", failed.source)
    }

    @Test
    fun cancellingStopsTheRunAndKeepsTheCancelledRecord() = runBlocking {
        val store = FakeStore()
        val ocr = GatedOcr()
        val runs = runs(store, ocr = ocr)
        val id = runs.startOcr(image)
        runs.cancel(id)
        val cancelled = awaitDraft(runs.drafts, id) { it.status == LabDraftStatus.CANCELLED }
        assertEquals(LabDraftStatus.CANCELLED, cancelled.status)
        assertEquals(LabDraftStatus.CANCELLED, awaitStored(store, id) { true }.status)
        ocr.gate.complete(Unit)
        delay(200L)
        assertEquals(LabDraftStatus.CANCELLED, runs.drafts.value.single { it.id == id }.status)
    }

    @Test
    fun cancellingAFinishedJobChangesNothing() = runBlocking {
        val store = FakeStore()
        val runs = runs(store)
        val id = runs.startOcr(image)
        awaitDraft(runs.drafts, id) { it.status == LabDraftStatus.DONE }
        runs.cancel(id)
        assertEquals(LabDraftStatus.DONE, runs.drafts.value.single { it.id == id }.status)
    }

    @Test
    fun anEditedTextIsKeptAndFlushed() = runBlocking {
        val store = FakeStore()
        val runs = runs(store)
        val id = runs.startOcr(image)
        awaitDraft(runs.drafts, id) { it.status == LabDraftStatus.DONE }
        runs.updateText(id, "نص معدَّل")
        runs.updateText(id, "نص معدَّل أكثر")
        withTimeout(5_000L) {
            while (store.loaded.first { draft -> draft.id == id }.text != "نص معدَّل أكثر") delay(20L)
        }
        assertEquals("نص معدَّل أكثر", runs.drafts.value.first { it.id == id }.text)
    }

    @Test
    fun aRunningRecordFromTheLastProcessStartsInterrupted() {
        val stale = LabDraft(
            id = "old",
            kind = LabDraftKind.OCR,
            status = LabDraftStatus.RUNNING,
            createdAtEpochMs = 10L,
        )
        val store = FakeStore(listOf(stale))
        val runs = runs(store)
        assertEquals(LabDraftStatus.INTERRUPTED, runs.drafts.value.single().status)
        assertEquals(LabDraftStatus.INTERRUPTED, store.loaded.single().status)
    }

    @Test
    fun discardingRemovesTheDraftAndRewritesTheFile() {
        val done = LabDraft(
            id = "old",
            kind = LabDraftKind.OCR,
            status = LabDraftStatus.DONE,
            createdAtEpochMs = 10L,
            text = "kept until discarded",
        )
        val store = FakeStore(listOf(done))
        val runs = runs(store)
        runs.discard("old")
        assertTrue(runs.drafts.value.isEmpty())
        assertTrue(store.loaded.isEmpty())
        assertNull(runs.drafts.value.firstOrNull())
    }

    @Test
    fun textTasksKeepTheirInputAndTheirOwnKind() = runBlocking {
        val store = FakeStore()
        val seen = mutableListOf<LabTextTask>()
        val runs = runs(
            store,
            text = FakeText { task, input ->
                seen += task
                LabTextOutcome.Done("خرج:$input")
            },
        )
        val tashkeelId = runs.startTashkeel("  النص العربي  ")
        val tashkeel = awaitDraft(runs.drafts, tashkeelId) { it.status == LabDraftStatus.DONE }
        assertEquals(LabDraftKind.TASHKEEL, tashkeel.kind)
        assertEquals("النص العربي", tashkeel.source)
        assertEquals("خرج:  النص العربي  ", tashkeel.text)
        val translationId = runs.startTranslation("Hello world")
        val translation = awaitDraft(runs.drafts, translationId) { it.status == LabDraftStatus.DONE }
        assertEquals(LabDraftKind.TRANSLATION, translation.kind)
        assertEquals("Hello world", translation.source)
        assertEquals(listOf(LabTextTask.TASHKEEL, LabTextTask.TRANSLATE_EN_AR), seen)
    }

    @Test
    fun aTextRefusalKeepsItsCodeAndAShortSource() = runBlocking {
        val runs = runs(
            FakeStore(),
            text = FakeText { _, _ -> LabTextOutcome.Failed(LabTextFailure.INPUT_TOO_LONG) },
        )
        val id = runs.startTranslation("too long")
        val failed = awaitDraft(runs.drafts, id) { it.status == LabDraftStatus.FAILED }
        assertEquals(LabTextFailure.INPUT_TOO_LONG.id, failed.failureId)
        assertEquals("too long", failed.source)
        assertEquals(LabDraftKind.TRANSLATION, failed.kind)
    }

    @Test
    fun startingOcrWhileOneRunsReturnsTheLiveDraft() = runBlocking {
        // P1-I-2: one engine, one run; a reopen must attach to the live extraction, not start a
        // second job whose stop() would cancel the first.
        val ocr = GatedOcr()
        val runs = runs(FakeStore(), ocr = ocr)
        val first = runs.startOcr(image)
        val second = runs.startOcr(image)
        assertEquals(first, second)
        assertEquals(1, runs.drafts.value.count { it.kind == LabDraftKind.OCR })
        ocr.gate.complete(Unit)
        awaitDraft(runs.drafts, first) { it.status == LabDraftStatus.DONE }
        Unit
    }

    @Test
    fun startingOneTextTaskWhileTheOtherRunsReturnsTheLiveDraft() = runBlocking {
        // The two text tasks share the chat engine, so the guard spans both kinds.
        val gate = CompletableDeferred<Unit>()
        val seen = CopyOnWriteArrayList<LabTextTask>()
        val runs = runs(
            FakeStore(),
            text = FakeText { task, _ ->
                seen += task
                gate.await()
                LabTextOutcome.Done("never")
            },
        )
        val tashkeel = runs.startTashkeel("نص")
        // The runner is launched, not executed inline; let it enter the fake before starting again.
        withTimeout(5_000L) { while (seen.isEmpty()) delay(10L) }
        val translation = runs.startTranslation("text")
        assertEquals(tashkeel, translation)
        assertEquals(listOf(LabTextTask.TASHKEEL), seen)
        gate.complete(Unit)
        awaitDraft(runs.drafts, tashkeel) { it.status == LabDraftStatus.DONE }
        Unit
    }

    @Test
    fun stoppingATextRunKeepsTheCancelledRecord() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val runs = runs(
            FakeStore(),
            text = FakeText { _, _ ->
                gate.await()
                LabTextOutcome.Done("never")
            },
        )
        val id = runs.startTashkeel("نص")
        runs.cancel(id)
        val cancelled = awaitDraft(runs.drafts, id) { it.status == LabDraftStatus.CANCELLED }
        assertEquals(LabDraftStatus.CANCELLED, cancelled.status)
    }
}
