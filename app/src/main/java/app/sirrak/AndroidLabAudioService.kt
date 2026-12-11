package app.sirrak

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import app.sirrak.core.lab.LabAudioAvailability
import app.sirrak.core.lab.LabAudioFailure
import app.sirrak.core.lab.LabAudioLimits
import app.sirrak.core.lab.LabAudioPhase
import app.sirrak.core.lab.LabAudioResult
import app.sirrak.core.lab.LabAudioService
import app.sirrak.core.speech.DecodedAudio
import app.sirrak.core.speech.DictationLanguage
import app.sirrak.core.speech.LongAudioTranscriber
import app.sirrak.core.speech.LongTranscription
import app.sirrak.core.speech.SpeechModelStore
import app.sirrak.core.speech.SpeechReasons
import app.sirrak.core.speech.TranscriptionEngine
import app.sirrak.media.MediaReasons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * The host side of the Lab audio task: a picked URI in, a transcript out, through the same decoder and
 * the same windowed [LongAudioTranscriber] the Media Library now uses.
 *
 * The service owns the limits (100 MB declared size, 10 minutes of audio), maps every platform failure
 * to a [LabAudioFailure] code the feature can localise, and loads the selected speech model only when it
 * differs from the loaded one. It never writes, copies or keeps the picked file.
 */
class AndroidLabAudioService(
    private val context: Context,
    private val engine: () -> TranscriptionEngine?,
    private val models: () -> SpeechModelStore?,
    private val language: () -> DictationLanguage,
) : LabAudioService {

    override fun availability(): LabAudioAvailability {
        if (engine() == null) return LabAudioAvailability.MissingEngine
        if (models()?.selected?.value == null) return LabAudioAvailability.MissingModel
        return LabAudioAvailability.Ready
    }

    override suspend fun transcribe(
        uri: String,
        onPhase: (LabAudioPhase) -> Unit,
        onProgress: (done: Int, total: Int) -> Unit,
    ): LabAudioResult {
        val parsed = runCatching { Uri.parse(uri) }.getOrNull()
        if (parsed == null || parsed.scheme.isNullOrBlank()) {
            return LabAudioResult.Failed(LabAudioFailure.UNSUPPORTED)
        }
        val declaredBytes = declaredSize(parsed)
        if (declaredBytes != null && declaredBytes > LabAudioLimits.MAX_BYTES) {
            Log.i(TAG, "LAB_AUDIO_REJECTED reason=too-large bytes=" + declaredBytes)
            return LabAudioResult.Failed(LabAudioFailure.TOO_LARGE)
        }

        onPhase(LabAudioPhase.DECODING)
        val decoded = withContext(Dispatchers.IO) { AudioFileDecoder.decodeToPcm(context, parsed) }
        // F-02: decoding is a blocking platform call, so a cancel requested meanwhile only lands at
        // this suspension boundary. Honour it here instead of loading a model and starting a window.
        currentCoroutineContext().ensureActive()
        val audio = when (decoded) {
            is AudioDecodeResult.Failed -> return decodeFailure(decoded.reason)
            is AudioDecodeResult.Decoded -> decoded
        }
        if (audio.durationMs > LabAudioLimits.MAX_DURATION_MS) {
            return LabAudioResult.Failed(LabAudioFailure.TOO_LONG)
        }
        Log.i(
            TAG,
            "LAB_AUDIO_DECODED samples=" + audio.samples.size + " rate=" + audio.sampleRate +
                " duration_ms=" + audio.durationMs,
        )

        val engine = engine() ?: return LabAudioResult.Failed(LabAudioFailure.FAILED)
        val model = models()?.selected?.value ?: return LabAudioResult.Failed(LabAudioFailure.FAILED)
        val chosenLanguage = language()
        if (engine.loadedModelId.value != model.id) {
            val loaded = runCatching { engine.load(model, chosenLanguage) }.isSuccess
            if (!loaded) {
                Log.e(TAG, "LAB_AUDIO_MODEL_LOAD_FAILED model=" + model.id)
                return LabAudioResult.Failed(LabAudioFailure.FAILED)
            }
        }

        onPhase(LabAudioPhase.TRANSCRIBING)
        val outcome = LongAudioTranscriber(engine).transcribe(
            audio = DecodedAudio(audio.samples, audio.sampleRate),
            language = chosenLanguage,
            onProgress = onProgress,
        )
        return when (outcome) {
            is LongTranscription.Done -> {
                val text = outcome.text.trim()
                if (text.isEmpty()) {
                    LabAudioResult.Failed(LabAudioFailure.NO_SPEECH)
                } else {
                    Log.i(
                        TAG,
                        "LAB_AUDIO_TRANSCRIBED chars=" + text.length + " chunks=" + outcome.chunks +
                            " duration_ms=" + outcome.durationMs,
                    )
                    LabAudioResult.Done(text, outcome.chunks, outcome.durationMs)
                }
            }
            is LongTranscription.Failed ->
                if (outcome.reason == SpeechReasons.NO_SPEECH) {
                    LabAudioResult.Failed(LabAudioFailure.NO_SPEECH, outcome.chunksDone)
                } else {
                    LabAudioResult.Failed(LabAudioFailure.FAILED, outcome.chunksDone)
                }
            LongTranscription.Cancelled -> LabAudioResult.Cancelled
        }
    }

    private fun decodeFailure(reason: String): LabAudioResult = when (reason) {
        MediaReasons.AUDIO_TOO_LONG -> LabAudioResult.Failed(LabAudioFailure.TOO_LONG)
        MediaReasons.DECODE_FAILED -> LabAudioResult.Failed(LabAudioFailure.UNSUPPORTED)
        else -> LabAudioResult.Failed(LabAudioFailure.DECODE_FAILED)
    }

    /** The picker's declared size, when the provider exposes one; unknown size is not a refusal. */
    private fun declaredSize(uri: Uri): Long? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) {
                null
            } else {
                val index = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (index < 0 || cursor.isNull(index)) null else cursor.getLong(index)
            }
        }
    }.getOrNull()

    private companion object {
        const val TAG = "SirrakLab"
    }
}
