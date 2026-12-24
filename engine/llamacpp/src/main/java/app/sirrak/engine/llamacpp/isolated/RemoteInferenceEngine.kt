package app.sirrak.engine.llamacpp.isolated

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.ParcelFileDescriptor
import app.sirrak.core.runtime.ChatTurn
import app.sirrak.core.runtime.EngineCapabilities
import app.sirrak.core.runtime.EngineChunk
import app.sirrak.core.runtime.EngineReasons
import app.sirrak.core.runtime.EngineStats
import app.sirrak.core.runtime.EngineStatus
import app.sirrak.core.runtime.GenerationOptions
import app.sirrak.core.runtime.ImageInput
import app.sirrak.core.runtime.InstalledModel
import app.sirrak.core.runtime.ModelFacts
import app.sirrak.core.runtime.ModelHost
import app.sirrak.core.runtime.TemplateChoice
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 2.9 (docs/89 step 4a/4b, docs/90): the process-isolated engine, client half. It implements the
 * same [ModelHost] seam as the in-process `LlamaCppEngine` and talks to [IsolatedEngineService] in
 * `<applicationId>:engine` only through [EngineWire]. A native abort kills the engine process, not
 * the app; this client sees binder death, reports [EngineReasons.PROCESS_LOST] and a later [load]
 * reconnects into a fresh process.
 *
 * State is explicit: [isConnected] means the service is bound, [modelLoaded] means the service
 * reported a resident model, and a bound process without a model is "connected, no model" — never
 * ready. [load] is the only transition to Ready. A generation failure is a terminal chunk only; the
 * loaded model stays Ready and the next request still runs (docs/90 §5).
 *
 * Both real engines are driven by the same device contract suite (EngineContractTest).
 */
class RemoteInferenceEngine(
    context: Context,
    override val displayName: String = "llama.cpp isolated",
) : ModelHost {

    private val appContext = context.applicationContext

    override val id: String = ID

    private val _status = MutableStateFlow<EngineStatus>(EngineStatus.Unloaded)
    override val status: StateFlow<EngineStatus> = _status.asStateFlow()

    @Volatile
    private var facts: ModelFacts? = null

    @Volatile
    private var loadedContext: Int? = null

    @Volatile
    private var loadedCapabilities: EngineCapabilities = EngineCapabilities.TextOnly

    override val modelFacts: ModelFacts? get() = facts
    override val loadedContextTokens: Int? get() = loadedContext
    override val capabilities: EngineCapabilities get() = loadedCapabilities

    private val incoming = Messenger(
        Handler(Looper.getMainLooper()) { message ->
            route(message)
            true
        },
    )

    @Volatile
    private var remote: Messenger? = null

    @Volatile
    private var connection: ServiceConnection? = null

    @Volatile
    private var bound = false

    @Volatile
    private var pendingHello: CompletableDeferred<EngineServiceState?>? = null

    @Volatile
    private var helloRequestId: Long = 0L

    @Volatile
    private var activeLoad: ActiveLoad? = null

    @Volatile
    private var activeGeneration: ActiveGeneration? = null

    @Volatile
    private var modelLoadedFlag: Boolean = false

    @Volatile
    private var templates: List<String> = emptyList()

    private val pendingPreviews = ConcurrentHashMap<Long, CompletableDeferred<String?>>()
    private val requestIds = AtomicLong(0L)

    /** PID of the bound engine process, or -1 before the first bind or after process loss. */
    @Volatile
    var remotePid: Int = -1
        private set

    /** Name of the bound engine process (e.g. `app.sirrak:engine`), or null before the first bind. */
    @Volatile
    var remoteProcessName: String? = null
        private set

    /** True while the service is bound, whether or not it has a model. */
    val isConnected: Boolean get() = remote != null

    /** True when the service reported a resident model that this client made Ready. */
    val modelLoaded: Boolean get() = modelLoadedFlag

    /** docs/90 §7: bound and reachable but with no resident model. */
    val connectedNoModel: Boolean get() = isConnected && !modelLoadedFlag

    /**
     * Binds the engine process and asks for its state ([EngineProtocol.MSG_HELLO]). After this
     * returns, a service that restarted with no model is "connected, no model" and status is
     * [EngineStatus.Unloaded]; a service that still holds a model is adopted as [EngineStatus.Ready].
     * A service that does not answer within [timeoutMs] is left connected with no model assumed.
     */
    suspend fun connect(timeoutMs: Long = EngineProtocol.CONNECT_TIMEOUT_MS) {
        if (remote != null) return
        val ready = CompletableDeferred<Unit>()
        var serviceConnection: ServiceConnection? = null
        val created = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                if (connection !== serviceConnection) return
                if (service == null) {
                    if (!ready.isCompleted) ready.completeExceptionally(IllegalStateException("engine service returned no binder"))
                    return
                }
                remote = Messenger(service)
                if (!ready.isCompleted) ready.complete(Unit)
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                if (connection === serviceConnection) onRemoteLost()
            }

            override fun onBindingDied(name: ComponentName?) {
                if (connection === serviceConnection) onRemoteLost()
            }

            override fun onNullBinding(name: ComponentName?) {
                if (connection === serviceConnection) {
                    connection = null
                    bound = false
                    if (!ready.isCompleted) ready.completeExceptionally(IllegalStateException("engine service returned a null binding"))
                }
            }
        }
        serviceConnection = created
        connection = created
        val didBind = runCatching {
            appContext.bindService(
                Intent(appContext, IsolatedEngineService::class.java),
                created,
                Context.BIND_AUTO_CREATE,
            )
        }.getOrDefault(false)
        bound = didBind
        if (!didBind) {
            connection = null
            throw IllegalStateException("engine process service could not be bound")
        }
        try {
            withTimeout(timeoutMs) { ready.await() }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: Throwable) {
            if (connection === created) {
                connection = null
                bound = false
                remote = null
                runCatching { appContext.unbindService(created) }
            }
            throw IllegalStateException("engine process did not connect", failure)
        }
        prunePayloadDir()
        val hello = CompletableDeferred<EngineServiceState?>()
        pendingHello = hello
        val id = nextRequestId()
        helloRequestId = id
        val sent = send(
            EngineProtocol.MSG_HELLO,
            Bundle().apply { putLong(EngineProtocol.KEY_REQUEST_ID, id) },
        )
        if (!sent) {
            pendingHello = null
            throw IllegalStateException("engine process could not be asked for its state")
        }
        val state = try {
            withTimeoutOrNull(timeoutMs) { hello.await() }
        } finally {
            pendingHello = null
        }
        if (state != null) {
            applyServiceState(state)
        } else {
            // Connected but silent: assume no model rather than pretending a ready engine.
            clearModelState()
            if (_status.value is EngineStatus.Failed) _status.value = EngineStatus.Unloaded
        }
    }

    override suspend fun load(model: InstalledModel, contextTokens: Int) {
        clearModelState()
        _status.value = EngineStatus.Loading(model.displayName)
        try {
            connect()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: Throwable) {
            _status.value = EngineStatus.Failed(EngineReasons.LOAD_FAILED)
            return
        }
        // The HELLO state may describe a still-resident old model; the load below replaces it.
        if (_status.value !is EngineStatus.Loading) _status.value = EngineStatus.Loading(model.displayName)
        val id = nextRequestId()
        val outcome = CompletableDeferred<Boolean>()
        val active = ActiveLoad(id, model, outcome)
        activeLoad = active
        val sent = send(
            EngineProtocol.MSG_LOAD,
            Bundle().apply { EngineWire.putLoadRequest(this, id, model, contextTokens) },
        )
        if (!sent) {
            if (activeLoad === active) activeLoad = null
            clearModelState()
            if (outcome.isCompleted) {
                // route already reported PROCESS_LOST
            } else {
                _status.value = EngineStatus.Failed(EngineReasons.PROCESS_LOST)
            }
            return
        }
        val ok = withTimeoutOrNull(EngineProtocol.LOAD_TIMEOUT_MS) { outcome.await() }
        if (activeLoad === active) activeLoad = null
        if (ok != true && _status.value is EngineStatus.Loading) {
            clearModelState()
            _status.value = EngineStatus.Failed(EngineReasons.LOAD_FAILED)
        }
    }

    override fun unload() {
        val staleGeneration = activeGeneration
        val staleLoad = activeLoad
        activeGeneration = null
        activeLoad = null
        staleLoad?.outcome?.complete(false)
        staleGeneration?.let { gen ->
            send(EngineProtocol.MSG_STOP, Bundle().apply { putLong(EngineProtocol.KEY_REQUEST_ID, gen.id) })
            gen.end.complete(Terminal.Lost(EngineReasons.NO_MODEL))
        }
        clearModelState()
        _status.value = EngineStatus.Unloaded
        if (remote != null) {
            val id = nextRequestId()
            send(EngineProtocol.MSG_UNLOAD, Bundle().apply { putLong(EngineProtocol.KEY_REQUEST_ID, id) })
        }
    }

    override fun close() {
        val conn = connection
        connection = null
        bound = false
        remote = null
        pendingHello?.complete(null)
        pendingHello = null
        activeLoad?.outcome?.complete(false)
        activeLoad = null
        activeGeneration?.end?.complete(Terminal.Lost(EngineReasons.PROCESS_LOST))
        activeGeneration = null
        pendingPreviews.values.forEach { it.complete(null) }
        pendingPreviews.clear()
        if (conn != null) runCatching { appContext.unbindService(conn) }
        clearModelState()
        _status.value = EngineStatus.Unloaded
    }

    override fun stop() {
        val gen = activeGeneration ?: return
        send(EngineProtocol.MSG_STOP, Bundle().apply { putLong(EngineProtocol.KEY_REQUEST_ID, gen.id) })
    }

    override fun builtinTemplates(): List<String> = templates

    override suspend fun previewPrompt(
        systemPrompt: String,
        prompt: String,
        history: List<ChatTurn>,
        choice: TemplateChoice,
    ): String? {
        if (!modelLoadedFlag || remote == null) return null
        val id = nextRequestId()
        val result = CompletableDeferred<String?>()
        pendingPreviews[id] = result
        val sent = send(
            EngineProtocol.MSG_PREVIEW,
            Bundle().apply {
                EngineWire.putPreviewRequest(
                    this,
                    id,
                    systemPrompt,
                    prompt,
                    history,
                    (choice as? TemplateChoice.Builtin)?.name,
                )
            },
        )
        if (!sent) {
            pendingPreviews.remove(id)
            return null
        }
        return try {
            withTimeoutOrNull(EngineProtocol.PREVIEW_TIMEOUT_MS) { result.await() }
        } finally {
            pendingPreviews.remove(id)
        }
    }

    override fun stream(prompt: String, history: List<ChatTurn>): Flow<EngineChunk> =
        stream(prompt, history, GenerationOptions())

    override fun stream(
        prompt: String,
        history: List<ChatTurn>,
        options: GenerationOptions,
    ): Flow<EngineChunk> = generate(prompt, history, emptyList(), options)

    override fun streamWithImages(
        prompt: String,
        history: List<ChatTurn>,
        images: List<ImageInput>,
        options: GenerationOptions,
    ): Flow<EngineChunk> = generate(prompt, history, images, options)

    private fun generate(
        prompt: String,
        history: List<ChatTurn>,
        images: List<ImageInput>,
        options: GenerationOptions,
    ): Flow<EngineChunk> = channelFlow {
        if (!modelLoadedFlag || remote == null) {
            trySend(EngineChunk.Failed(EngineReasons.NO_MODEL))
            close()
            return@channelFlow
        }
        if (images.isNotEmpty() && !loadedCapabilities.images) {
            // Same refusal as the in-process engine, before any native work and without unloading.
            trySend(EngineChunk.Failed(EngineReasons.VISION_UNAVAILABLE))
            close()
            return@channelFlow
        }
        val id = nextRequestId()
        val end = CompletableDeferred<Terminal>()
        val active = ActiveGeneration(id, end) { piece ->
            trySend(EngineChunk.Delta(piece))
        }
        val bytes = try {
            withContext(Dispatchers.Default) {
                EnginePayload.encode(
                    GenerationPayload(
                        prompt = prompt,
                        history = history,
                        options = options,
                        // Only the first image is used today, matching the in-process engine (M9).
                        images = images.take(1),
                    ),
                )
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: Throwable) {
            trySend(EngineChunk.Failed(EngineReasons.GENERATION_FAILED))
            close()
            return@channelFlow
        }
        activeGeneration = active
        val sent = sendWithPayload(id, bytes)
        if (!sent) {
            if (activeGeneration === active) activeGeneration = null
            trySend(EngineChunk.Failed(if (remote == null) EngineReasons.PROCESS_LOST else EngineReasons.GENERATION_FAILED))
            close()
            return@channelFlow
        }
        try {
            val terminal = withTimeoutOrNull(EngineProtocol.GENERATION_TIMEOUT_MS) { end.await() }
            when (terminal) {
                is Terminal.Done -> trySend(EngineChunk.Completed(emptyList(), terminal.stats))
                is Terminal.Lost -> trySend(EngineChunk.Failed(terminal.reason))
                null -> {
                    // Timed out waiting for the engine process: stop it and report a failed answer;
                    // the engine itself was not told anything about the model state.
                    send(EngineProtocol.MSG_STOP, Bundle().apply { putLong(EngineProtocol.KEY_REQUEST_ID, id) })
                    trySend(EngineChunk.Failed(EngineReasons.GENERATION_FAILED))
                }
            }
        } finally {
            if (activeGeneration === active) activeGeneration = null
            // Aligned with the request id: a stop for this answer cannot stop the next one.
            send(EngineProtocol.MSG_STOP, Bundle().apply { putLong(EngineProtocol.KEY_REQUEST_ID, id) })
            close()
        }
    }

    /** Test hook: asks the (debuggable) engine process to die like a native abort would. */
    fun simulateCrash() {
        send(EngineProtocol.MSG_SIMULATE_CRASH)
    }

    private fun route(message: Message) {
        val data = message.data ?: return
        when (message.what) {
            EngineProtocol.MSG_STATE -> {
                val id = EngineWire.requestId(data)
                if (id == helloRequestId) {
                    pendingHello?.complete(EngineWire.readState(data))
                }
            }

            EngineProtocol.MSG_LOADED -> {
                val id = EngineWire.requestId(data)
                val load = activeLoad ?: return
                if (load.id != id) return
                val state = EngineWire.readState(data)
                remotePid = state.pid
                remoteProcessName = state.processName
                modelLoadedFlag = true
                facts = state.facts
                loadedContext = state.loadedContextTokens
                loadedCapabilities = state.capabilities
                templates = state.templates
                _status.value = EngineStatus.Ready(state.modelName ?: load.model.displayName)
                load.outcome.complete(true)
            }

            EngineProtocol.MSG_LOAD_FAILED -> {
                val id = EngineWire.requestId(data)
                val load = activeLoad ?: return
                if (load.id != id) return
                clearModelState()
                _status.value = EngineStatus.Failed(EngineWire.reason(data, EngineReasons.LOAD_FAILED))
                load.outcome.complete(false)
            }

            EngineProtocol.MSG_TOKEN -> {
                val id = EngineWire.requestId(data)
                val gen = activeGeneration ?: return
                if (gen.id != id) return
                val delta = data.getString(EngineProtocol.KEY_DELTA).orEmpty()
                if (delta.isNotEmpty()) gen.onToken(delta)
            }

            EngineProtocol.MSG_COMPLETED -> {
                val id = EngineWire.requestId(data)
                val gen = activeGeneration ?: return
                if (gen.id != id) return
                gen.end.complete(Terminal.Done(EngineWire.readStats(data)))
            }

            EngineProtocol.MSG_GENERATION_FAILED -> {
                val id = EngineWire.requestId(data)
                val gen = activeGeneration ?: return
                if (gen.id != id) return
                // A generation failure is terminal for this answer only: the model stays Ready.
                gen.end.complete(Terminal.Lost(EngineWire.reason(data, EngineReasons.GENERATION_FAILED)))
            }

            EngineProtocol.MSG_TEMPLATES_RESULT -> {
                val list = EngineWire.readTemplates(data)
                if (list.isNotEmpty() || templates.isEmpty()) templates = list
            }

            EngineProtocol.MSG_PREVIEW_RESULT -> {
                val id = EngineWire.requestId(data)
                pendingPreviews.remove(id)?.complete(EngineWire.previewText(data))
            }

            EngineProtocol.MSG_UNLOADED -> Unit
            else -> Unit
        }
    }

    private fun applyServiceState(state: EngineServiceState) {
        remotePid = state.pid
        remoteProcessName = state.processName
        templates = state.templates
        if (state.modelLoaded) {
            modelLoadedFlag = true
            facts = state.facts
            loadedContext = state.loadedContextTokens
            loadedCapabilities = state.capabilities
            _status.value = EngineStatus.Ready(state.modelName ?: displayName)
        } else {
            clearModelState()
            // "Connected, no model": Unloaded unless a load or failure is already in flight.
            if (_status.value !is EngineStatus.Loading) _status.value = EngineStatus.Unloaded
        }
    }

    private fun clearModelState() {
        modelLoadedFlag = false
        facts = null
        loadedContext = null
        loadedCapabilities = EngineCapabilities.TextOnly
    }

    private fun onRemoteLost() {
        // Without this the system keeps the dead binding and restarts an engine process nobody uses.
        connection?.let { lost -> runCatching { appContext.unbindService(lost) } }
        connection = null
        bound = false
        remote = null
        remotePid = -1
        remoteProcessName = null
        pendingHello?.complete(null)
        pendingHello = null
        val load = activeLoad
        activeLoad = null
        load?.outcome?.complete(false)
        val generation = activeGeneration
        activeGeneration = null
        pendingPreviews.values.forEach { it.complete(null) }
        pendingPreviews.clear()
        clearModelState()
        _status.value = EngineStatus.Failed(EngineReasons.PROCESS_LOST)
        generation?.end?.complete(Terminal.Lost(EngineReasons.PROCESS_LOST))
    }

    private fun send(what: Int, data: Bundle? = null): Boolean {
        val target = remote ?: return false
        val message = Message.obtain(null, what)
        message.data = data ?: Bundle()
        message.replyTo = incoming
        return runCatching { target.send(message) }.isSuccess
    }

    /** Writes the payload file, sends its descriptor, then closes and deletes the local copy. */
    private fun sendWithPayload(requestId: Long, bytes: ByteArray): Boolean {
        val target = remote ?: return false
        val file = try {
            writePayloadFile(bytes)
        } catch (failure: Throwable) {
            return false
        }
        val pfd = runCatching {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        }.getOrNull()
        if (pfd == null) {
            file.delete()
            return false
        }
        return try {
            val message = Message.obtain(null, EngineProtocol.MSG_GENERATE)
            message.data = Bundle().apply { EngineWire.putGenerationRequest(this, requestId, pfd) }
            message.replyTo = incoming
            runCatching { target.send(message) }.isSuccess
        } finally {
            runCatching { pfd.close() }
            file.delete()
        }
    }

    private fun writePayloadFile(bytes: ByteArray): File {
        val dir = File(appContext.cacheDir, PAYLOAD_DIR)
        if (!dir.isDirectory) dir.mkdirs()
        val file = File(dir, "gen-" + nextRequestId() + ".bin")
        file.outputStream().use { it.write(bytes) }
        return file
    }

    private fun prunePayloadDir() {
        runCatching {
            val dir = File(appContext.cacheDir, PAYLOAD_DIR)
            val cutoff = System.currentTimeMillis() - PAYLOAD_MAX_AGE_MS
            dir.listFiles()?.forEach { if (it.lastModified() < cutoff) it.delete() }
        }
    }

    private fun nextRequestId(): Long = requestIds.incrementAndGet()

    private class ActiveLoad(
        val id: Long,
        val model: InstalledModel,
        val outcome: CompletableDeferred<Boolean>,
    )

    private class ActiveGeneration(
        val id: Long,
        val end: CompletableDeferred<Terminal>,
        val onToken: (String) -> Unit,
    )

    private sealed interface Terminal {
        class Done(val stats: EngineStats?) : Terminal
        class Lost(val reason: String) : Terminal
    }

    companion object {
        const val ID = "llamacpp-isolated"
        private const val PAYLOAD_DIR = "engine-wire"
        private const val PAYLOAD_MAX_AGE_MS = 60 * 60 * 1000L
    }
}
