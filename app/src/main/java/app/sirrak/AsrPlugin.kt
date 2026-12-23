package app.sirrak

import android.app.Application
import android.content.Context
import app.sirrak.core.models.HfClient
import app.sirrak.core.privacy.NetworkAudit
import app.sirrak.core.privacy.OfflineModeStore
import app.sirrak.core.runtime.Plugin
import app.sirrak.core.runtime.PluginScope
import app.sirrak.core.speech.AudioRecorder
import app.sirrak.core.speech.DictationController
import app.sirrak.core.speech.DictationSettings
import app.sirrak.core.speech.SpeechModelInstaller
import app.sirrak.core.speech.SpeechModelSourceHost
import app.sirrak.core.speech.SpeechModelStore
import app.sirrak.core.speech.TranscriptionEngine
import app.sirrak.engine.whisper.SherpaWhisperEngine
import app.sirrak.isolation.RemoteTranscriptionEngine
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/**
 * M10 speech composition: the host picks the concrete engine, recorder and stores, and provides them
 * under their seams. No feature module names sherpa-onnx or AudioRecord.
 *
 * 2.1.0 adds the two acquisition seams: a Hugging Face/link source host and a background installer,
 * both built on the app's real network policy, on-device audit and model store. They are constructed
 * here (not in the feature) because only the host may touch HTTP, the filesystem or notifications;
 * the Settings card just renders their state.
 *
 * The controller gets its own scope so a transcription in flight survives a recomposition and is
 * cancelled only when the whole graph is disposed (reverse order, before the engine's native release).
 */
class AsrPlugin(private val application: Application) : Plugin {

    override val id: String = "asr"

    /** The acquisition seams reuse the Hub client, token, audit and offline switch of the host. */
    override val requires: List<Class<*>> = listOf(
        Context::class.java,
        HfClient::class.java,
        HfTokenStore::class.java,
        NetworkAudit::class.java,
        OfflineModeStore::class.java,
    )

    override fun install(scope: PluginScope) {
        val context = scope.service(Context::class.java)
        // 2.10 step 13 (X4/AC-12): when the app-start isolation switch is on, dictation runs in the
        // :engine process behind the remote wrapper; off (default) keeps the in-process engine.
        val engine: TranscriptionEngine = if (EngineIsolationPreference(application).enabled) {
            RemoteTranscriptionEngine(application)
        } else {
            SherpaWhisperEngine()
        }
        val store = FileSpeechModelStore(application)
        val settings = SharedPrefsDictationSettings(application)
        val recorder = PcmAudioRecorder { AndroidPcmSource(application) }
        val controllerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val controller = DictationController(
            recorder = recorder,
            engine = engine,
            models = store,
            settings = settings,
            scope = controllerScope,
        )

        // 2.1.0 acquisition: a speech model can come from files (the Settings picker) or from a Hub
        // repository / a .zip link (these two seams). The bytes go through the same transport, audit
        // endpoint and Wi-Fi/offline rules as a model download, and the result is imported through the
        // same store as the picker, so both paths end in one place.
        val tokenStore = scope.service(HfTokenStore::class.java)
        val audit = scope.service(NetworkAudit::class.java)
        val offline = scope.service(OfflineModeStore::class.java)
        val network = AndroidNetworkPolicy(application, offline)
        val transport = HttpDownloadTransport(audit = audit, endpointId = "model_download")
        val archiveCache = SpeechArchiveCache(File(application.cacheDir, SPEECH_CACHE_DIR))
        val acquisitionScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val sources = AppSpeechModelSourceHost(
            client = scope.service(HfClient::class.java),
            tokenProvider = { tokenStore.token.value },
            transport = transport,
            cache = archiveCache,
        )
        val installer = AppSpeechModelInstaller(
            store = store,
            transport = transport,
            network = network,
            offline = offline,
            cache = archiveCache,
            stagingDir = File(context.cacheDir, SPEECH_STAGING_DIR),
            scope = acquisitionScope,
            tokenProvider = { tokenStore.token.value },
            onCompleted = { name -> DownloadNotifications.speechCompleted(application, name) },
            onFailed = { name -> DownloadNotifications.speechFailed(application, name) },
        )

        scope.provide(TranscriptionEngine::class.java, engine)
        scope.provide(SpeechModelStore::class.java, store)
        scope.provide(DictationSettings::class.java, settings)
        scope.provide(AudioRecorder::class.java, recorder)
        scope.provide(DictationController::class.java, controller)
        scope.provide(SpeechModelSourceHost::class.java, sources)
        scope.provide(SpeechModelInstaller::class.java, installer)

        // Reverse-order disposal: stop the coroutine scopes first, then release the native recognizer.
        scope.effect {
            controllerScope.cancel()
            acquisitionScope.cancel()
            archiveCache.clear()
            runCatching { engine.unload() }
            (engine as? AutoCloseable)?.let { remote -> runCatching { remote.close() } }
        }
    }

    private companion object {
        const val SPEECH_CACHE_DIR = "speech_sources"
        const val SPEECH_STAGING_DIR = "speech_downloads"
    }
}