package app.sirrak.engine.llamacpp.isolated

import android.app.Service
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.ParcelFileDescriptor
import android.os.Process
import android.util.Log
import app.sirrak.core.runtime.EngineCapabilities
import app.sirrak.core.runtime.EngineChunk
import app.sirrak.core.runtime.EngineReasons
import app.sirrak.core.runtime.EngineStatus
import app.sirrak.core.runtime.InstalledModel
import app.sirrak.core.runtime.TemplateChoice
import app.sirrak.engine.llamacpp.LlamaCppEngine
import java.io.File
import kotlinx.coroutines.CancellationException as CancelCancellation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 2.9 (docs/89 step 4a, docs/90): the engine process half of the isolated engine. It hosts
 * `LlamaCppEngine` in `<applicationId>:engine` (declared in this module's manifest) and serves the
 * request-id protocol in [EngineProtocol] over a [Messenger]. A native abort in llama.cpp kills this
 * process only; the app process sees binder death as [EngineReasons.PROCESS_LOST] and can load again
 * into a fresh process.
 *
 * State machine (docs/90 §6): idle (no model) → loading → ready | idle(failure); ready stays ready
 * across a generation/prompt failure (only a failed LOAD or process death changes it); unload returns
 * to idle. Load/unload are queued on a single state operation channel in arrival order so a fast
 * unload-then-load sequence cannot overtake itself. Generation requests are superseded by id: the
 * service answers only for the active generation id, and STOP names the id it stops.
 *
 * A separate process contains crashes. It is not a security sandbox: same uid, app-private service.
 */
class IsolatedEngineService : Service() {

    private val engine by lazy {
        LlamaCppEngine(
            engineDisplayName = DISPLAY_NAME,
            defaultSystemPrompt = DEFAULT_SYSTEM_PROMPT,
            defaultContextTokens = DEFAULT_CONTEXT_TOKENS,
            defaultMaxTokens = DEFAULT_MAX_TOKENS,
        )
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val stateOps = Channel<StateOp>(Channel.UNLIMITED)
    private val stateLoop = scope.launch {
        for (op in stateOps) {
            when (op) {
                is StateOp.Load -> runLoad(op)
                is StateOp.Unload -> runUnload(op)
            }
        }
    }

    @Volatile
    private var generation: Job? = null

    @Volatile
    private var activeGenerationId: Long = 0L

    @Volatile
    private var loadedModel: InstalledModel? = null

    private sealed interface StateOp {
        class Load(
            val requestId: Long,
            val model: InstalledModel,
            val contextTokens: Int,
            val reply: Messenger?,
        ) : StateOp

        class Unload(val requestId: Long, val reply: Messenger?) : StateOp
    }

    private val handler = Handler(Looper.getMainLooper()) { message ->
        // Message data is copied before any coroutine is launched: the Looper recycles the Message
        // (and clears its Bundle) as soon as this handler returns.
        val data = message.data
        when (message.what) {
            EngineProtocol.MSG_HELLO -> {
                val requestId = EngineWire.requestId(data)
                val state = currentState()
                send(message.replyTo, EngineProtocol.MSG_STATE) {
                    EngineWire.putLoaded(this, requestId, state)
                }
            }

            EngineProtocol.MSG_LOAD -> {
                val request = EngineWire.readLoadRequest(data)
                val reply = message.replyTo
                if (request == null) {
                    send(reply, EngineProtocol.MSG_LOAD_FAILED) {
                        putLong(EngineProtocol.KEY_REQUEST_ID, EngineWire.requestId(data))
                        EngineWire.putReason(this, EngineReasons.LOAD_FAILED)
                    }
                } else {
                    stateOps.trySend(StateOp.Load(request.requestId, request.model, request.contextTokens, reply))
                }
            }

            EngineProtocol.MSG_GENERATE -> {
                val request = EngineWire.readGenerationRequest(data)
                startGeneration(request, message.replyTo)
            }

            EngineProtocol.MSG_STOP -> {
                val requestId = EngineWire.requestId(data)
                // Only the named generation is stopped; a late stop for an old answer is ignored.
                if (requestId == activeGenerationId) engine.stop()
            }

            EngineProtocol.MSG_UNLOAD -> {
                val requestId = EngineWire.requestId(data)
                val reply = message.replyTo
                stopActiveGeneration()
                stateOps.trySend(StateOp.Unload(requestId, reply))
            }

            EngineProtocol.MSG_SIMULATE_CRASH -> simulateCrashIfDebuggable()

            EngineProtocol.MSG_TEMPLATES -> {
                val requestId = EngineWire.requestId(data)
                val reply = message.replyTo
                scope.launch {
                    val templates = runCatching { engine.builtinTemplates() }.getOrDefault(emptyList())
                    send(reply, EngineProtocol.MSG_TEMPLATES_RESULT) {
                        putLong(EngineProtocol.KEY_REQUEST_ID, requestId)
                        EngineWire.putTemplates(this, templates)
                    }
                }
            }

            EngineProtocol.MSG_PREVIEW -> {
                val request = EngineWire.readPreviewRequest(data)
                val reply = message.replyTo
                scope.launch {
                    val choice = request.templateName
                        ?.let { TemplateChoice.Builtin(it) }
                        ?: TemplateChoice.ModelDefault
                    val text = runCatching {
                        engine.previewPrompt(request.systemPrompt, request.prompt, request.history, choice)
                    }.getOrNull()
                    send(reply, EngineProtocol.MSG_PREVIEW_RESULT) {
                        EngineWire.putPreviewResult(this, request.requestId, text)
                    }
                }
            }

            else -> Log.w(TAG, "unknown message " + message.what)
        }
        true
    }

    private val messenger = Messenger(handler)

    override fun onBind(intent: Intent?): IBinder = messenger.binder

    override fun onDestroy() {
        stateOps.close()
        generation?.cancel()
        activeGenerationId = 0L
        stateLoop.cancel()
        scope.cancel()
        engine.close()
        super.onDestroy()
    }

    private suspend fun runLoad(op: StateOp.Load) {
        loadedModel = null
        engine.load(op.model, op.contextTokens)
        val ready = engine.status.value is EngineStatus.Ready
        if (ready) {
            loadedModel = op.model
            val state = currentState()
            send(op.reply, EngineProtocol.MSG_LOADED) {
                EngineWire.putLoaded(this, op.requestId, state)
            }
        } else {
            val reason = (engine.status.value as? EngineStatus.Failed)?.reason
                ?: EngineReasons.LOAD_FAILED
            send(op.reply, EngineProtocol.MSG_LOAD_FAILED) {
                putLong(EngineProtocol.KEY_REQUEST_ID, op.requestId)
                EngineWire.putReason(this, reason)
            }
        }
    }

    private suspend fun runUnload(op: StateOp.Unload) {
        engine.unload()
        loadedModel = null
        send(op.reply, EngineProtocol.MSG_UNLOADED) {
            putLong(EngineProtocol.KEY_REQUEST_ID, op.requestId)
        }
    }

    private fun stopActiveGeneration() {
        engine.stop()
        generation?.cancel()
        generation = null
        activeGenerationId = 0L
    }

    private fun startGeneration(request: EngineWire.GenerationRequest, reply: Messenger?) {
        val requestId = request.requestId
        // A new generation supersedes any previous one; the old id stops being accepted at once.
        generation?.cancel()
        engine.stop()
        activeGenerationId = requestId
        val pfd = request.payload
        if (pfd == null) {
            activeGenerationId = 0L
            send(reply, EngineProtocol.MSG_GENERATION_FAILED) {
                putLong(EngineProtocol.KEY_REQUEST_ID, requestId)
                EngineWire.putReason(this, EngineReasons.GENERATION_FAILED)
            }
            return
        }
        if (reply == null) {
            runCatching { pfd.close() }
            activeGenerationId = 0L
            return
        }
        generation = scope.launch {
            try {
                val payload = withContext(Dispatchers.IO) {
                    val bytes = try {
                        readPayloadBytes(pfd)
                    } finally {
                        runCatching { pfd.close() }
                    }
                    EnginePayload.decode(bytes)
                }
                val flow = if (payload.images.isEmpty()) {
                    engine.stream(payload.prompt, payload.history, payload.options)
                } else {
                    engine.streamWithImages(payload.prompt, payload.history, payload.images, payload.options)
                }
                flow.collect { chunk ->
                    if (activeGenerationId != requestId) return@collect
                    when (chunk) {
                        is EngineChunk.Delta -> send(reply, EngineProtocol.MSG_TOKEN) {
                            putLong(EngineProtocol.KEY_REQUEST_ID, requestId)
                            putString(EngineProtocol.KEY_DELTA, chunk.text)
                        }

                        is EngineChunk.Completed -> send(reply, EngineProtocol.MSG_COMPLETED) {
                            putLong(EngineProtocol.KEY_REQUEST_ID, requestId)
                            EngineWire.putStats(this, chunk.stats)
                        }

                        is EngineChunk.Failed -> send(reply, EngineProtocol.MSG_GENERATION_FAILED) {
                            putLong(EngineProtocol.KEY_REQUEST_ID, requestId)
                            EngineWire.putReason(this, chunk.reason)
                        }
                    }
                }
            } catch (cancellation: CancelCancellation) {
                throw cancellation
            } catch (failure: Throwable) {
                Log.e(TAG, "generation failed in the engine process", failure)
                if (activeGenerationId == requestId) {
                    send(reply, EngineProtocol.MSG_GENERATION_FAILED) {
                        putLong(EngineProtocol.KEY_REQUEST_ID, requestId)
                        EngineWire.putReason(this, EngineReasons.GENERATION_FAILED)
                    }
                }
            } finally {
                if (activeGenerationId == requestId) activeGenerationId = 0L
            }
        }
    }

    private fun readPayloadBytes(pfd: ParcelFileDescriptor): ByteArray {
        val input = ParcelFileDescriptor.AutoCloseInputStream(pfd)
        return input.use { stream ->
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = stream.read(buffer)
                if (read < 0) break
                if (out.size() + read > EnginePayload.MAX_PAYLOAD_BYTES) {
                    throw EnginePayloadException("generation payload exceeds limit")
                }
                out.write(buffer, 0, read)
            }
            out.toByteArray()
        }
    }

    /** Bounded snapshot of what the service currently has, for HELLO and LOADED. */
    private fun currentState(): EngineServiceState {
        val model = loadedModel
        val templates = runCatching { engine.builtinTemplates() }.getOrDefault(emptyList())
        return if (model != null && engine.status.value is EngineStatus.Ready) {
            EngineServiceState(
                pid = Process.myPid(),
                processName = processName(),
                modelLoaded = true,
                modelKey = model.id,
                modelName = model.displayName,
                facts = engine.modelFacts,
                loadedContextTokens = engine.loadedContextTokens,
                capabilities = engine.capabilities,
                templates = templates,
            )
        } else {
            EngineServiceState(
                pid = Process.myPid(),
                processName = processName(),
                modelLoaded = false,
                capabilities = EngineCapabilities.TextOnly,
                templates = templates,
            )
        }
    }

    /** Debug-only: a real native abort would SIGABRT this process; the test asks for the same death. */
    private fun simulateCrashIfDebuggable() {
        val debuggable = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (!debuggable) {
            Log.w(TAG, "crash simulation is ignored in a release build")
            return
        }
        Log.e(TAG, "simulating a native abort in " + processName() + " (pid=" + Process.myPid() + ")")
        Process.killProcess(Process.myPid())
    }

    private fun send(target: Messenger?, what: Int, fill: Bundle.() -> Unit = {}) {
        if (target == null) return
        val message = Message.obtain(null, what)
        message.data = Bundle().apply(fill)
        runCatching { target.send(message) }
            .onFailure { Log.w(TAG, "could not reply to client", it) }
    }

    private fun processName(): String =
        runCatching { File("/proc/self/cmdline").readText().substringBefore('\u0000') }
            .getOrDefault(applicationContext.packageName + EngineProtocol.PROCESS_SUFFIX)

    private companion object {
        const val TAG = "SirrakEngineProcess"
        const val DISPLAY_NAME = "llama.cpp isolated"
        const val DEFAULT_SYSTEM_PROMPT = "You are Sirrak, a concise on-device assistant."
        const val DEFAULT_CONTEXT_TOKENS = 2048
        const val DEFAULT_MAX_TOKENS = 96
    }
}
