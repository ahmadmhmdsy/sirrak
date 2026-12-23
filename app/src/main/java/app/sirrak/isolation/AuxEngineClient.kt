package app.sirrak.isolation

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Message
import android.os.Messenger
import android.util.Log
import app.sirrak.BuildConfig
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** One reply copied out of the recycled Binder Message. */
internal data class AuxReply(val what: Int, val data: Bundle)

internal sealed interface AuxOutcome {
    data class Reply(val reply: AuxReply) : AuxOutcome
    data object ProcessLost : AuxOutcome
    data object Timeout : AuxOutcome
}

/**
 * Client half of [IsolatedAuxEngineService] (2.10 step 13, X4/AC-12). One instance owns one binding
 * to `<applicationId>:engine`. Requests carry a fresh id and wait for the reply with the same id;
 * binder death completes every pending request as [AuxOutcome.ProcessLost] and drops the binding, so
 * the next request binds a fresh engine process. This is the reconnect/retry path.
 *
 * Replies arrive on a private HandlerThread, never the main looper: the embedding provider contract
 * is blocking and must also work when called from a worker thread while the main looper is idle.
 *
 * [debugCrashOnce] is a debug-only device-test hook: when true (and [BuildConfig.DEBUG]), the first
 * request carries [AuxEngineProtocol.KEY_DEBUG_CRASH] and the service kills its own process while
 * handling it. The arm is consumed before sending, so a retry is a normal request.
 */
internal class AuxEngineClient(
    context: Context,
    debugCrashOnce: Boolean = false,
) {
    private val appContext = context.applicationContext
    private val requestIds = AtomicLong(0L)
    private val pending = ConcurrentHashMap<Long, CompletableDeferred<AuxReply?>>()
    private val connectMutex = Mutex()

    private val thread = HandlerThread("aux-engine-client").apply { start() }
    private val incoming = Messenger(
        Handler(thread.looper) { message ->
            route(message)
            true
        },
    )

    @Volatile
    private var remote: Messenger? = null

    @Volatile
    private var connection: ServiceConnection? = null

    @Volatile
    private var binder: IBinder? = null

    @Volatile
    private var bound = false

    @Volatile
    private var deathRecipient: IBinder.DeathRecipient? = null

    @Volatile
    private var crashArmed: Boolean = debugCrashOnce && BuildConfig.DEBUG

    @Volatile
    private var closed = false

    /** PID of the bound engine process, or -1 before the first bind and after process loss. */
    @Volatile
    var remotePid: Int = -1
        private set

    /** Name of the bound engine process (for example `app.sirrak:engine`), or null. */
    @Volatile
    var remoteProcessName: String? = null
        private set

    /** Last PID reported by any bound engine process, kept across process loss for diagnostics. */
    @Volatile
    var lastKnownPid: Int = -1
        private set

    /** Last process name reported by any bound engine process, kept across process loss. */
    @Volatile
    var lastKnownProcessName: String? = null
        private set

    val isConnected: Boolean get() = remote != null

    /** Sends one request and awaits the reply with its id, or reports death/timeout. */
    suspend fun request(what: Int, timeoutMs: Long, fill: Bundle.() -> Unit = {}): AuxOutcome {
        if (closed) return AuxOutcome.ProcessLost
        if (!ensureConnected()) return AuxOutcome.ProcessLost
        val id = requestIds.incrementAndGet()
        val crash = crashArmed.also { if (it) crashArmed = false }
        val data = Bundle().apply {
            putLong(AuxEngineProtocol.KEY_REQUEST_ID, id)
            if (crash) putBoolean(AuxEngineProtocol.KEY_DEBUG_CRASH, true)
            fill()
        }
        val target = remote ?: return AuxOutcome.ProcessLost
        val deferred = CompletableDeferred<AuxReply?>()
        pending[id] = deferred
        if (!trySend(target, what, data)) {
            pending.remove(id)
            handleLost(connection)
            return AuxOutcome.ProcessLost
        }
        val reply = try {
            withTimeoutOrNull(timeoutMs) { deferred.await() }
        } finally {
            pending.remove(id)
        }
        return when {
            reply != null -> AuxOutcome.Reply(reply)
            remote == null -> AuxOutcome.ProcessLost
            else -> AuxOutcome.Timeout
        }
    }

    /** Fire-and-forget message (unload/close); ignored when no service is bound. */
    fun sendOneWay(what: Int, fill: Bundle.() -> Unit = {}): Boolean {
        if (closed) return false
        val target = remote ?: return false
        val data = Bundle().apply {
            putLong(AuxEngineProtocol.KEY_REQUEST_ID, requestIds.incrementAndGet())
            fill()
        }
        return trySend(target, what, data)
    }

    fun close() {
        if (closed) return
        closed = true
        releaseConnection()
        val lost = pending.values.toList()
        pending.clear()
        lost.forEach { it.complete(null) }
        runCatching { thread.quitSafely() }
    }

    private suspend fun ensureConnected(): Boolean = connectMutex.withLock {
        if (closed) return@withLock false
        if (remote != null && bound) return@withLock true
        val ready = CompletableDeferred<Unit>()
        var created: ServiceConnection? = null
        created = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                if (connection !== created) return
                if (service == null) {
                    if (!ready.isCompleted) ready.completeExceptionally(IllegalStateException("aux engine service returned no binder"))
                    return
                }
                binder = service
                val recipient = IBinder.DeathRecipient { if (connection === created) handleLost(created) }
                deathRecipient = recipient
                runCatching { service.linkToDeath(recipient, 0) }
                remote = Messenger(service)
                bound = true
                if (!ready.isCompleted) ready.complete(Unit)
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                if (connection === created) handleLost(created)
            }

            override fun onBindingDied(name: ComponentName?) {
                if (connection === created) handleLost(created)
            }

            override fun onNullBinding(name: ComponentName?) {
                if (connection !== created) return
                if (!ready.isCompleted) ready.completeExceptionally(IllegalStateException("aux engine service returned a null binding"))
                handleLost(created)
            }
        }
        connection = created
        val didBind = runCatching {
            appContext.bindService(
                Intent(appContext, IsolatedAuxEngineService::class.java),
                created,
                Context.BIND_AUTO_CREATE,
            )
        }.getOrDefault(false)
        if (!didBind) {
            if (connection === created) connection = null
            bound = false
            return@withLock false
        }
        val connected = try {
            withTimeoutOrNull(AuxEngineProtocol.CONNECT_TIMEOUT_MS) {
                ready.await()
                true
            } ?: false
        } catch (failure: Throwable) {
            Log.w(TAG, "aux engine service did not connect", failure)
            false
        }
        if (!connected) {
            handleLost(created)
            return@withLock false
        }
        AuxEngineWire.prune(appContext)
        // HELLO returns pid/process name and proves the fresh service handler is answering.
        val id = requestIds.incrementAndGet()
        val hello = CompletableDeferred<AuxReply?>()
        pending[id] = hello
        val target = remote
        val sent = target != null && trySend(target, AuxEngineProtocol.MSG_HELLO, Bundle().apply {
            putLong(AuxEngineProtocol.KEY_REQUEST_ID, id)
        })
        if (!sent) {
            pending.remove(id)
            handleLost(created)
            return@withLock false
        }
        val reply = try {
            withTimeoutOrNull(AuxEngineProtocol.CONNECT_TIMEOUT_MS) { hello.await() }
        } finally {
            pending.remove(id)
        }
        if (reply == null) {
            handleLost(created)
            return@withLock false
        }
        if (reply.what == AuxEngineProtocol.MSG_STATE) {
            remotePid = reply.data.getInt(AuxEngineProtocol.KEY_PID, -1)
            remoteProcessName = reply.data.getString(AuxEngineProtocol.KEY_PROCESS)
            if (remotePid > 0) lastKnownPid = remotePid
            remoteProcessName?.let { lastKnownProcessName = it }
        }
        true
    }

    private fun route(message: Message) {
        val data = message.data ?: return
        val id = data.getLong(AuxEngineProtocol.KEY_REQUEST_ID, 0L)
        val copy = Bundle(data)
        if (message.what == AuxEngineProtocol.MSG_STATE) {
            remotePid = copy.getInt(AuxEngineProtocol.KEY_PID, -1)
            remoteProcessName = copy.getString(AuxEngineProtocol.KEY_PROCESS)
            if (remotePid > 0) lastKnownPid = remotePid
            remoteProcessName?.let { lastKnownProcessName = it }
        }
        pending.remove(id)?.complete(AuxReply(message.what, copy))
    }

    private fun trySend(target: Messenger, what: Int, data: Bundle): Boolean {
        val message = Message.obtain(null, what)
        message.data = data
        message.replyTo = incoming
        return runCatching { target.send(message) }.isSuccess
    }

    /** Drops the binding for [which] (or any when null) and completes pending requests as lost. */
    private fun handleLost(which: ServiceConnection?) {
        val current = connection
        if (which != null && current !== which) return
        if (current == null && remote == null && !bound) return
        releaseConnection(current)
        val lost = pending.values.toList()
        pending.clear()
        lost.forEach { it.complete(null) }
    }

    private fun releaseConnection(which: ServiceConnection? = connection) {
        if (connection === which) connection = null
        bound = false
        remote = null
        val b = binder
        binder = null
        val recipient = deathRecipient
        deathRecipient = null
        if (b != null && recipient != null) runCatching { b.unlinkToDeath(recipient, 0) }
        if (which != null) runCatching { appContext.unbindService(which) }
        remotePid = -1
        remoteProcessName = null
    }

    private companion object {
        const val TAG = "SirrakAuxEngine"
    }
}
