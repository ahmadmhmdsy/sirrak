package app.sirrak.core.speech

import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Decoded mono PCM, ready for windowed transcription. */
data class DecodedAudio(val samples: ShortArray, val sampleRate: Int) {
    /** Duration of the whole recording, computed from the samples themselves, never from a container field. */
    val durationMs: Long
        get() = if (sampleRate <= 0) 0L else samples.size.toLong() * 1_000L / sampleRate
}

/**
 * The window policy for long audio (docs/70 §5, docs/69 §10.4). The pinned sherpa-onnx 2.0.1 AAR truncates
 * every recogniser call at 29.5 s, so a whole-file call silently loses everything after the first 29.5 s.
 * A 20 s window with a 1 s overlap stays well inside that ceiling and gives the merger a real overlap to
 * fold, not a guess: the overlap is transcribed twice, and the duplicate suffix is dropped on merge.
 */
data class LongAudioPolicy(
    val windowMs: Int = 20_000,
    val overlapMs: Int = 1_000,
) {
    init {
        require(windowMs > 0) { "windowMs must be positive" }
        require(overlapMs >= 0 && overlapMs < windowMs) { "overlapMs must be within [0, windowMs)" }
    }

    /** Inclusive ranges of samples, end-aligned so the tail of a recording is always transcribed. */
    fun windows(totalSamples: Int, sampleRate: Int): List<IntRange> {
        if (totalSamples <= 0 || sampleRate <= 0) return emptyList()
        val window = (windowMs.toLong() * sampleRate / 1_000L).coerceAtLeast(1L).toInt()
        if (totalSamples <= window) return listOf(0 until totalSamples)
        val overlap = (overlapMs.toLong() * sampleRate / 1_000L).toInt()
        val stride = (window - overlap).coerceAtLeast(1)
        val ranges = ArrayList<IntRange>()
        var start = 0
        while (start < totalSamples) {
            val endExclusive = minOf(start + window, totalSamples)
            ranges += start until endExclusive
            if (endExclusive == totalSamples) break
            start += stride
        }
        return ranges
    }
}

/** What a windowed transcription produced; typed so the UI names a state, not an exception. */
sealed interface LongTranscription {
    data class Done(
        val text: String,
        val language: DictationLanguage?,
        val chunks: Int,
        val durationMs: Long,
    ) : LongTranscription

    data class Failed(val reason: String, val chunksDone: Int) : LongTranscription

    data object Cancelled : LongTranscription
}

/**
 * Transcribes a decoded recording chunk by chunk through the existing [TranscriptionEngine] seam.
 *
 * No new engine and no new model: each 20 s window becomes a valid PCM16 WAV and the engine answers it
 * exactly as it answers a dictation turn. Cancellation is checked between windows and returns
 * [LongTranscription.Cancelled] rather than throwing, so the caller's UI can say "cancelled" without
 * mistaking it for a failure.
 */
class LongAudioTranscriber(
    private val engine: TranscriptionEngine,
    private val policy: LongAudioPolicy = LongAudioPolicy(),
) {

    suspend fun transcribe(
        audio: DecodedAudio,
        language: DictationLanguage = DictationLanguage.AUTO,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): LongTranscription {
        if (audio.samples.isEmpty() || audio.sampleRate <= 0) {
            return LongTranscription.Failed(SpeechReasons.NO_SPEECH, 0)
        }
        val ranges = policy.windows(audio.samples.size, audio.sampleRate)
        if (ranges.isEmpty()) return LongTranscription.Failed(SpeechReasons.NO_SPEECH, 0)

        val parts = ArrayList<String>(ranges.size)
        var detected: DictationLanguage? = null
        var completed = 0
        for ((index, range) in ranges.withIndex()) {
            if (isCancelled()) return LongTranscription.Cancelled
            val chunk = audio.samples.copyOfRange(range.first, range.last + 1)
            val wav = WavCodec.writePcm16(chunk, audio.sampleRate)
            val result = try {
                engine.transcribe(wav, language)
            } catch (cancelled: CancellationException) {
                return LongTranscription.Cancelled
            } catch (unexpected: Throwable) {
                return LongTranscription.Failed(SpeechReasons.TRANSCRIPTION_FAILED, completed)
            }
            when (result) {
                is TranscriptionResult.Success -> {
                    completed++
                    val text = result.text.trim()
                    if (text.isNotEmpty()) {
                        parts += text
                        if (detected == null) detected = result.language
                    }
                }
                is TranscriptionResult.Failure -> {
                    if (result.reason == SpeechReasons.NO_SPEECH) {
                        completed++
                    } else {
                        return LongTranscription.Failed(result.reason, completed)
                    }
                }
            }
            onProgress(index + 1, ranges.size)
        }
        val text = TranscriptMerger.mergeAll(parts)
        return if (text.isEmpty()) {
            LongTranscription.Failed(SpeechReasons.NO_SPEECH, completed)
        } else {
            LongTranscription.Done(text, detected, ranges.size, audio.durationMs)
        }
    }

    private suspend fun isCancelled(): Boolean = try {
        currentCoroutineContext().ensureActive()
        false
    } catch (cancelled: CancellationException) {
        true
    }
}

/**
 * Folds window transcripts into one page. Adjacent windows overlap by one second, so the same words are
 * usually produced twice at the seam; the merger drops the longest suffix/prefix word overlap (bounded to
 * 12 words, which is longer than a whisper window can repeat at 1 s), keeps the first window's spelling,
 * and joins everything else with a single space. It never invents or deletes words outside that seam.
 */
object TranscriptMerger {
    private const val MAX_OVERLAP_WORDS = 12
    private const val WHITESPACE = "\\s+"
    private val EDGE_PUNCTUATION = charArrayOf(
        '.', ',', ';', ':', '!', '?', '؟', '،', '؛', '…',
        '"', '\'', '«', '»', '(', ')', '[', ']', '{', '}', '–', '—',
    )

    fun mergeAll(parts: List<String>): String = parts.fold("") { carried, part -> append(carried, part) }

    fun append(carried: String, incoming: String): String {
        val left = carried.trim()
        val right = incoming.trim()
        if (left.isEmpty()) return right
        if (right.isEmpty()) return left
        val leftWords = left.split(Regex(WHITESPACE)).filter { it.isNotEmpty() }
        val rightWords = right.split(Regex(WHITESPACE)).filter { it.isNotEmpty() }
        val limit = minOf(MAX_OVERLAP_WORDS, leftWords.size, rightWords.size)
        for (count in limit downTo 1) {
            val suffix = leftWords.subList(leftWords.size - count, leftWords.size)
            val prefix = rightWords.subList(0, count)
            if (suffix.indices.all { normalize(suffix[it]) == normalize(prefix[it]) }) {
                val remainder = rightWords.drop(count)
                return if (remainder.isEmpty()) left else left + " " + remainder.joinToString(" ")
            }
        }
        return left + " " + right
    }

    /** Comparison form only: diacritics, tatweel, edge punctuation, case and Arabic-Indic digits folded. */
    private fun normalize(word: String): String {
        val folded = buildString(word.length) {
            word.forEach { character ->
                when {
                    character == '\u0640' -> Unit
                    Character.getType(character) == Character.NON_SPACING_MARK.toInt() -> Unit
                    character in '\u0660'..'\u0669' -> append('0' + (character - '\u0660'))
                    character in '\u06F0'..'\u06F9' -> append('0' + (character - '\u06F0'))
                    else -> append(character)
                }
            }
        }
        return folded.trim().trim(*EDGE_PUNCTUATION).lowercase(Locale.ROOT)
    }
}
