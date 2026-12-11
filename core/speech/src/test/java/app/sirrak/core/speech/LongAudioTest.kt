package app.sirrak.core.speech

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The 29.5 s defect in one seam: window planning and chunk-by-chunk transcription with a fake engine. */
class LongAudioTest {

    private val rate = 16_000
    private val policy = LongAudioPolicy()

    /** A fake engine that answers each window from a script and records what it received. */
    private class FakeEngine(
        vararg answers: TranscriptionResult,
        private val gate: CompletableDeferred<Unit>? = null,
    ) : TranscriptionEngine {
        override val id = "fake"
        override val displayName = "Fake"
        override val status = MutableStateFlow(TranscriptionStatus.READY)
        override val loadedModelId = MutableStateFlow<String?>("fake-model")
        var calls = 0
            private set
        val chunkSamples = ArrayList<Int>()
        val chunkRates = ArrayList<Int>()
        private val queue = ArrayDeque(answers.toList())

        override suspend fun load(model: SpeechModel) = Unit
        override fun unload() = Unit

        override suspend fun transcribe(wav: ByteArray, language: DictationLanguage): TranscriptionResult {
            // Count the call before any gate so a cancellation test never waits for an answer that will not come.
            calls++
            gate?.await()
            val audio = WavCodec.read(wav)
            assertTrue("each window must be a valid PCM16 WAV", audio != null)
            chunkSamples += audio!!.samples.size
            chunkRates += audio.sampleRate
            return queue.removeFirstOrNull() ?: TranscriptionResult.Failure(SpeechReasons.NO_SPEECH)
        }
    }

    private fun silence(seconds: Int): DecodedAudio =
        DecodedAudio(ShortArray(seconds * rate), rate)

    @Test
    fun oneShortRecordingIsOneWindow() {
        val ranges = policy.windows(10 * rate, rate)
        assertEquals(listOf(0 until 10 * rate), ranges)
    }

    @Test
    fun emptyAudioHasNoWindows() {
        assertTrue(policy.windows(0, rate).isEmpty())
        assertTrue(policy.windows(5 * rate, 0).isEmpty())
    }

    @Test
    fun windowsCoverEverythingAndNeverExceedTheWindow() {
        val total = 45 * rate
        val ranges = policy.windows(total, rate)
        assertEquals("a 45 s recording at 20 s / 1 s is three windows", 3, ranges.size)
        val covered = BooleanArray(total)
        ranges.forEach { range ->
            assertTrue("a window must be non-empty", range.first <= range.last)
            assertTrue("a window must stay below the 29.5 s ceiling", range.count() <= 20 * rate + 1)
            (range.first..range.last).forEach { covered[it] = true }
        }
        assertTrue("every sample must be transcribed at least once", covered.all { it })
        assertEquals("the last window must end on the final sample", total - 1, ranges.last().last)
    }

    @Test
    fun aShortTailStillGetsItsOwnWindow() {
        val total = 21 * rate
        val ranges = policy.windows(total, rate)
        assertEquals(2, ranges.size)
        assertEquals(total - 1, ranges.last().last)
        assertTrue("the tail window must be shorter than a full window", ranges.last().count() < 20 * rate)
    }

    @Test
    fun threeWindowsAreTranscribedMergedAndCounted() = runBlocking {
        val engine = FakeEngine(
            TranscriptionResult.Success("alpha beta gamma", DictationLanguage.ARABIC, 20_000L, 1L),
            TranscriptionResult.Success("beta gamma delta", DictationLanguage.ARABIC, 20_000L, 1L),
            TranscriptionResult.Success("delta epsilon", DictationLanguage.ARABIC, 20_000L, 1L),
        )
        val progress = ArrayList<Pair<Int, Int>>()
        val result = LongAudioTranscriber(engine, policy).transcribe(silence(45)) { done, total ->
            progress += done to total
        }
        assertEquals(
            LongTranscription.Done("alpha beta gamma delta epsilon", DictationLanguage.ARABIC, 3, 45_000L),
            result,
        )
        assertEquals(3, engine.calls)
        assertEquals(listOf(1 to 3, 2 to 3, 3 to 3), progress)
        assertTrue("every chunk must be a 16 kHz PCM16 WAV", engine.chunkRates.all { it == rate })
        assertTrue("no chunk may be empty", engine.chunkSamples.all { it > 0 })
    }

    @Test
    fun aNoSpeechWindowIsSkippedRatherThanFailingThePage() = runBlocking {
        val engine = FakeEngine(
            TranscriptionResult.Failure(SpeechReasons.NO_SPEECH),
            TranscriptionResult.Success("only words", null, 20_000L, 1L),
            TranscriptionResult.Failure(SpeechReasons.NO_SPEECH),
        )
        val result = LongAudioTranscriber(engine, policy).transcribe(silence(45))
        assertEquals(LongTranscription.Done("only words", null, 3, 45_000L), result)
    }

    @Test
    fun allWindowsSilentIsAnHonestNoSpeechFailure() = runBlocking {
        val engine = FakeEngine(
            TranscriptionResult.Failure(SpeechReasons.NO_SPEECH),
            TranscriptionResult.Failure(SpeechReasons.NO_SPEECH),
            TranscriptionResult.Failure(SpeechReasons.NO_SPEECH),
        )
        val result = LongAudioTranscriber(engine, policy).transcribe(silence(45))
        assertEquals(LongTranscription.Failed(SpeechReasons.NO_SPEECH, 3), result)
    }

    @Test
    fun aRealFailureStopsAndKeepsTheChunksDone() = runBlocking {
        val engine = FakeEngine(
            TranscriptionResult.Success("first", null, 20_000L, 1L),
            TranscriptionResult.Failure(SpeechReasons.TRANSCRIPTION_FAILED),
            TranscriptionResult.Success("never reached", null, 20_000L, 1L),
        )
        val result = LongAudioTranscriber(engine, policy).transcribe(silence(45))
        assertEquals(LongTranscription.Failed(SpeechReasons.TRANSCRIPTION_FAILED, 1), result)
        assertEquals(2, engine.calls)
    }

    @Test
    fun emptyAudioNeverReachesTheEngine() = runBlocking {
        val engine = FakeEngine()
        val result = LongAudioTranscriber(engine, policy).transcribe(DecodedAudio(ShortArray(0), rate))
        assertEquals(LongTranscription.Failed(SpeechReasons.NO_SPEECH, 0), result)
        assertEquals(0, engine.calls)
    }

    @Test
    fun cancellationReturnsCancelledInsteadOfAFailure() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val engine = FakeEngine(
            TranscriptionResult.Success("never", null, 20_000L, 1L),
            gate = gate,
        )
        var result: LongTranscription? = null
        val job = launch { result = LongAudioTranscriber(engine, policy).transcribe(silence(45)) }
        while (engine.calls == 0) yield()
        job.cancel()
        job.join()
        assertFalse("cancellation is not a failure", result is LongTranscription.Failed)
        assertEquals(LongTranscription.Cancelled, result)
    }
}
