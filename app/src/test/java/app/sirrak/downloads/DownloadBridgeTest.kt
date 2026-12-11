package app.sirrak.downloads

import app.sirrak.core.models.CatalogueEntry
import app.sirrak.core.models.DownloadPhase
import app.sirrak.core.models.DownloadProgress
import app.sirrak.core.models.DownloadQueue
import app.sirrak.core.models.DownloadQueueService
import app.sirrak.core.models.DownloadQueueCodes
import app.sirrak.core.models.DownloadQueueSnapshot
import app.sirrak.core.models.DownloadReasons
import app.sirrak.core.models.DownloadTask
import app.sirrak.core.models.DownloadTaskPhase
import app.sirrak.core.models.EnqueueResult
import app.sirrak.core.models.ModelCatalogue
import app.sirrak.core.models.ModelCatalogueProvider
import app.sirrak.core.models.QueueStore
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * P2: the host bridge between the durable queue and the one running transfer.
 *
 * Plain JVM tests: the store is in memory, the downloader is a fake [DownloadPort] owning the
 * [MutableStateFlow] the test emits on, and the collector runs on [Dispatchers.Unconfined] so an
 * emission is handled before the assertion that follows it. That mirrors the production host's
 * serialization without Robolectric, a network or an Android device.
 */
class DownloadBridgeTest {

    /** C1-O1/P2: the fake wall clock the bridge's throttle reads; tests move it by hand. */
    private var now = 1_000L
    private val store = MemoryStore()
    private val port = FakeDownloadPort()
    private val scheduler = FakeWriteScheduler { now }
    private val first = catalogueEntry("model-a")
    private val second = catalogueEntry("model-b")
    private lateinit var scope: CoroutineScope
    private lateinit var bridge: DownloadBridge

    @Before
    fun setUp() {
        scope = CoroutineScope(Dispatchers.Unconfined + SupervisorJob())
        bridge = DownloadBridge(store, port, FakeCatalogue(first, second), { now }, scope, scheduler)
        bridge.load { }
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

    @Test
    fun `enqueue adds one queued row and a second request returns it instead of a second transfer`() {
        val added = bridge.enqueue(first)
        assertTrue(added is EnqueueResult.Added)
        assertEquals(listOf("model-a"), bridge.tasks().value.map { it.id })
        assertEquals(DownloadTaskPhase.QUEUED, bridge.tasks().value.single().phase)
        assertEquals(1, store.writes)

        val duplicate = bridge.enqueue(first)
        assertTrue(duplicate is EnqueueResult.Duplicate)
        assertEquals(1, bridge.tasks().value.size)
    }

    @Test
    fun `an unmetered pump starts the head and refuses a second concurrent transfer`() {
        bridge.enqueue(first)
        bridge.enqueue(second)
        assertTrue(port.starts.isEmpty())

        port.unmetered = true
        bridge.pump()

        assertEquals(listOf("model-a"), port.starts.map { it.entry.id })
        assertEquals(DownloadTaskPhase.ACTIVE, task("model-a").phase)
        assertEquals(1, task("model-a").attempts)
        assertEquals(DownloadTaskPhase.QUEUED, task("model-b").phase)

        bridge.pump()
        assertEquals(1, port.starts.size)
        assertFalse(bridge.start("model-b", allowMetered = true))
        assertEquals(DownloadTaskPhase.QUEUED, task("model-b").phase)
    }

    @Test
    fun `a metered connection leaves a new request queued until the user consents`() {
        bridge.enqueue(first)
        bridge.pump()
        assertTrue(port.starts.isEmpty())
        assertEquals(DownloadTaskPhase.QUEUED, task("model-a").phase)

        assertFalse(bridge.start("model-a", allowMetered = false))
        assertEquals(DownloadTaskPhase.QUEUED, task("model-a").phase)

        assertTrue(bridge.start("model-a", allowMetered = true))
        assertEquals(listOf(true), port.starts.map { it.allowMetered })
        assertEquals(DownloadTaskPhase.ACTIVE, task("model-a").phase)
        assertEquals(1, task("model-a").attempts)
    }

    @Test
    fun `enqueue on an unmetered connection starts without another tap`() {
        port.unmetered = true
        assertTrue(bridge.enqueue(first) is EnqueueResult.Added)
        assertEquals(listOf("model-a"), port.starts.map { it.entry.id })
        assertEquals(DownloadTaskPhase.ACTIVE, task("model-a").phase)
    }

    @Test
    fun `the feature-facing queue service enqueues, starts and cancels the host row`() {
        // J-P0-1: the onboarding screen reaches the queue through this core interface because it may
        // not depend on the app module. The seam must expose the same row lifecycle as the bridge.
        val service: DownloadQueueService = bridge
        port.unmetered = true
        val added = service.requestDownload(first, allowMetered = false)
        assertTrue(added is EnqueueResult.Added)
        assertEquals(listOf("model-a"), service.tasks().value.map { it.id })
        assertEquals(DownloadTaskPhase.ACTIVE, service.tasks().value.single().phase)
        assertEquals(listOf("model-a"), port.starts.map { it.entry.id })
        assertEquals("model-a", service.active()?.id)
        assertFalse(service.metered())

        assertTrue(service.cancel("model-a"))
        assertEquals(DownloadTaskPhase.CANCELLED, service.tasks().value.single().phase)
        assertNull(service.active())
    }

    @Test
    fun `progress updates the running row and clamps it inside the file`() {
        port.unmetered = true
        bridge.enqueue(first)

        port.emit(downloadProgress("model-a", DownloadPhase.DOWNLOADING, bytes = 400))
        assertEquals(400L, task("model-a").downloadedBytes)
        assertEquals(0.4f, task("model-a").fraction, 0.0001f)

        port.emit(downloadProgress("model-a", DownloadPhase.DOWNLOADING, bytes = 5_000))
        assertEquals(1_000L, task("model-a").downloadedBytes)

        port.emit(downloadProgress("model-a", DownloadPhase.DOWNLOADING, bytes = 100))
        assertEquals(1_000L, task("model-a").downloadedBytes)
    }

    @Test
    fun `a verifying transfer moves the row without touching its bytes`() {
        port.unmetered = true
        bridge.enqueue(first)
        port.emit(downloadProgress("model-a", DownloadPhase.DOWNLOADING, bytes = 900))
        port.emit(downloadProgress("model-a", DownloadPhase.VERIFYING, bytes = 900))

        assertEquals(DownloadTaskPhase.VERIFYING, task("model-a").phase)
        assertEquals(900L, task("model-a").downloadedBytes)
    }

    @Test
    fun `the bridge forwards the live progress the speed and eta line reads`() {
        port.unmetered = true
        bridge.enqueue(first)
        assertNull(bridge.progress.value)

        port.emit(
            DownloadProgress(
                entryId = "model-a",
                phase = DownloadPhase.DOWNLOADING,
                bytesDownloaded = 400L,
                totalBytes = 1_000L,
                bytesPerSecond = 250L,
            ),
        )

        // M3a 3.4: the screen reads this exact snapshot, including the measured speed.
        assertEquals("model-a", bridge.progress.value?.entryId)
        assertEquals(400L, bridge.progress.value?.bytesDownloaded)
        assertEquals(250L, bridge.progress.value?.bytesPerSecond)

        // The forward is live: the next phase shows up in the same flow.
        port.emit(downloadProgress("model-a", DownloadPhase.VERIFYING, bytes = 400))
        assertEquals(DownloadPhase.VERIFYING, bridge.progress.value?.phase)
    }

    @Test
    fun `a failed transfer records its stable reason and keeps the bytes`() {
        port.unmetered = true
        bridge.enqueue(first)
        port.emit(downloadProgress("model-a", DownloadPhase.DOWNLOADING, bytes = 250))
        port.emit(
            downloadProgress(
                "model-a",
                DownloadPhase.FAILED,
                bytes = 250,
                reason = DownloadReasons.NETWORK,
            ),
        )

        val row = task("model-a")
        assertEquals(DownloadTaskPhase.FAILED, row.phase)
        assertEquals(DownloadReasons.NETWORK, row.errorCode)
        assertEquals(250L, row.downloadedBytes)
    }

    @Test
    fun `the adoption coordinator can mark a task installed or failed`() {
        port.unmetered = true
        bridge.enqueue(first)
        bridge.enqueue(second)
        port.emit(downloadProgress("model-a", DownloadPhase.DOWNLOADING, bytes = 800))
        port.emit(downloadProgress("model-a", DownloadPhase.VERIFYING, bytes = 800))
        // The real downloader publishes INSTALLED when the file is verified; the bridge ignores that
        // snapshot, and the coordinator imports the file and only then reports back through markInstalled.
        port.emit(downloadProgress("model-a", DownloadPhase.INSTALLED, bytes = 1_000))

        assertTrue(bridge.markInstalled("model-a"))
        assertEquals(DownloadTaskPhase.INSTALLED, task("model-a").phase)
        assertEquals(1_000L, task("model-a").downloadedBytes)
        // The freed slot continues the queue on Wi-Fi without another tap.
        assertEquals(listOf("model-a", "model-b"), port.starts.map { it.entry.id })

        port.emit(downloadProgress("model-b", DownloadPhase.VERIFYING, bytes = 0))
        assertTrue(bridge.markFailed("model-b", "import_failed"))
        assertEquals(DownloadTaskPhase.FAILED, task("model-b").phase)
        assertEquals("import_failed", task("model-b").errorCode)

        val reloaded = DownloadBridge(store, FakeDownloadPort(), FakeCatalogue(first, second), { now }, scope)
        reloaded.load { }
        val rows = reloaded.tasks().value.associateBy { it.id }
        assertEquals(DownloadTaskPhase.INSTALLED, rows.getValue("model-a").phase)
        assertEquals("import_failed", rows.getValue("model-b").errorCode)
    }

    @Test
    fun `pausing stops the transfer and resuming on Wi-Fi starts it again`() {
        port.unmetered = true
        bridge.enqueue(first)
        port.emit(downloadProgress("model-a", DownloadPhase.DOWNLOADING, bytes = 600))

        assertTrue(bridge.pause("model-a"))
        assertEquals(1, port.pauses)
        assertEquals(DownloadTaskPhase.PAUSED, task("model-a").phase)
        assertEquals(600L, task("model-a").downloadedBytes)

        // The downloader's own PAUSED snapshot must not move an already parked row.
        port.emit(downloadProgress("model-a", DownloadPhase.PAUSED))
        assertEquals(600L, task("model-a").downloadedBytes)

        assertTrue(bridge.resume("model-a"))
        assertEquals(DownloadTaskPhase.ACTIVE, task("model-a").phase)
        assertEquals(2, port.starts.size)
    }

    @Test
    fun `cancelling the running task clears the slot and starts the next queued row`() {
        port.unmetered = true
        bridge.enqueue(first)
        bridge.enqueue(second)
        port.emit(downloadProgress("model-a", DownloadPhase.DOWNLOADING, bytes = 500))

        assertTrue(bridge.cancel("model-a"))

        assertEquals(1, port.cancels)
        assertEquals(listOf("model-a", "model-b"), port.starts.map { it.entry.id })
        assertEquals(DownloadTaskPhase.CANCELLED, task("model-a").phase)
        assertEquals(0L, task("model-a").downloadedBytes)
        assertEquals(DownloadTaskPhase.ACTIVE, task("model-b").phase)
    }

    @Test
    fun `the tasks flow reflects every mutation`() {
        assertEquals(emptyList<DownloadTask>(), bridge.tasks().value)
        bridge.enqueue(first)
        assertEquals(listOf("model-a"), bridge.tasks().value.map { it.id })

        port.unmetered = true
        bridge.pump()
        assertEquals(DownloadTaskPhase.ACTIVE, bridge.tasks().value.single().phase)

        assertTrue(bridge.pause("model-a"))
        assertEquals(DownloadTaskPhase.PAUSED, bridge.tasks().value.single().phase)

        assertTrue(bridge.resume("model-a"))
        assertEquals(DownloadTaskPhase.ACTIVE, bridge.tasks().value.single().phase)

        assertTrue(bridge.cancel("model-a"))
        assertEquals(DownloadTaskPhase.CANCELLED, bridge.tasks().value.single().phase)

        assertEquals(1, bridge.clearFinished())
        assertTrue(bridge.tasks().value.isEmpty())
    }

    @Test
    fun `load parks a persisted active task instead of silently resuming it`() {
        val queue = DownloadQueue(store, { now })
        queue.load()
        assertTrue(queue.enqueue(persistedTask("model-a")) is EnqueueResult.Added)
        assertTrue(queue.start("model-a"))
        assertTrue(queue.updateProgress("model-a", 300))

        val problems = mutableListOf<List<String>>()
        bridge.load { problems += it }

        assertEquals(listOf(emptyList<String>()), problems)
        assertEquals(DownloadTaskPhase.PAUSED, task("model-a").phase)
        assertEquals(300L, task("model-a").downloadedBytes)
        // B5: the row says the app stopped it, not that the user asked for a pause.
        assertTrue(task("model-a").interrupted)
        assertTrue(port.starts.isEmpty())
        assertNull(bridge.active())

        // ...and the statement stops being true as soon as the transfer moves again.
        assertTrue(bridge.resume("model-a"))
        assertFalse(task("model-a").interrupted)
    }

    @Test
    fun `load reports a broken snapshot and starts empty`() {
        store.text = "not json"
        val problems = mutableListOf<List<String>>()
        bridge.load { problems += it }

        assertEquals(listOf(listOf(DownloadQueueCodes.CORRUPT_QUEUE)), problems)
        assertTrue(bridge.tasks().value.isEmpty())
    }

    @Test
    fun `load repairs a snapshot with two active rows to no running row`() {
        store.text = Json.encodeToString(
            DownloadQueueSnapshot(tasks = listOf(activeTask("model-a"), activeTask("model-b"))),
        )
        val problems = mutableListOf<List<String>>()
        bridge.load { problems += it }

        assertEquals(listOf(listOf(DownloadQueueCodes.DUPLICATE_ACTIVE)), problems)
        assertEquals(2, bridge.tasks().value.size)
        assertTrue(bridge.tasks().value.all { it.phase == DownloadTaskPhase.PAUSED })
        // Both rows died with the previous process: the extra one was demoted by the queue, the
        // surviving one repaired by the bridge, so both must carry the interrupted flag.
        assertTrue(bridge.tasks().value.all { it.interrupted })
        assertNull(bridge.active())
    }

    @Test
    fun `a store write failure surfaces and leaves a coherent in memory list`() {
        store.failWrites = true
        val thrown = assertThrows(IllegalStateException::class.java) { bridge.enqueue(first) }
        assertEquals("disk full", thrown.message)

        // The failed save neither swallowed the error nor corrupted what the UI already shows.
        assertEquals(listOf("model-a"), bridge.tasks().value.map { it.id })
        assertEquals(DownloadTaskPhase.QUEUED, bridge.tasks().value.single().phase)

        // The next successful write persists the whole snapshot, including the unsaved row.
        store.failWrites = false
        assertTrue(bridge.cancel("model-a"))
        val reloaded = DownloadBridge(store, FakeDownloadPort(), FakeCatalogue(first), { now }, scope)
        reloaded.load { }
        assertEquals(DownloadTaskPhase.CANCELLED, reloaded.tasks().value.single().phase)
    }

    @Test
    fun `progress for an entry the queue does not hold is ignored`() {
        port.unmetered = true
        bridge.enqueue(first)
        port.emit(downloadProgress("ghost", DownloadPhase.DOWNLOADING, bytes = 100))

        assertEquals(DownloadTaskPhase.ACTIVE, task("model-a").phase)
        assertEquals(0L, task("model-a").downloadedBytes)
    }

    @Test
    fun `a port that refuses to start leaves a failed row instead of a stuck running row`() {
        port.unmetered = true
        port.failStarts = true

        bridge.enqueue(first)

        assertEquals(DownloadTaskPhase.FAILED, task("model-a").phase)
        assertEquals(DownloadReasons.IO, task("model-a").errorCode)
        assertNull(bridge.active())
    }

    @Test
    fun `a synthetic projector row starts even when the catalogue does not list it`() {
        port.unmetered = true
        val projector = CatalogueEntry(
            id = "model-a:mmproj",
            displayName = "Model A vision",
            repo = "org/model-a-GGUF",
            fileName = "mmproj-model-a.gguf",
            sizeBytes = 200L,
        )

        assertTrue(bridge.enqueue(projector) is EnqueueResult.Added)

        val started = port.starts.single().entry
        assertEquals("model-a:mmproj", started.id)
        assertEquals("mmproj-model-a.gguf", started.fileName)
        assertEquals(200L, started.sizeBytes)
        assertEquals(DownloadTaskPhase.ACTIVE, task("model-a:mmproj").phase)
    }

    @Test
    fun `resuming a parked row on a metered connection waits for consent`() {
        port.unmetered = true
        bridge.enqueue(first)
        assertTrue(bridge.pause("model-a"))
        port.unmetered = false

        assertTrue(bridge.resume("model-a"))
        assertEquals(DownloadTaskPhase.QUEUED, task("model-a").phase)
        assertEquals(1, port.starts.size)

        assertTrue(bridge.start("model-a", allowMetered = true))
        assertEquals(2, port.starts.size)
        assertEquals(DownloadTaskPhase.ACTIVE, task("model-a").phase)
    }

    @Test
    fun `the file store round trips a queue through a real file`() {
        val directory = Files.createTempDirectory("sirrak-download-queue").toFile()
        try {
            val file = File(directory, "download_queue.json")
            val store = QueueFileStore(file)
            assertNull(store.read())

            val queue = DownloadQueue(store, { now })
            queue.load()
            assertTrue(queue.enqueue(persistedTask("model-a")) is EnqueueResult.Added)
            assertTrue(file.exists())
            assertFalse(File(directory, "download_queue.json.tmp").exists())

            val reloaded = DownloadQueue(QueueFileStore(file), { now })
            assertEquals(emptyList<String>(), reloaded.load())
            assertEquals(listOf("model-a"), reloaded.tasks().map { it.id })
            assertEquals(DownloadTaskPhase.QUEUED, reloaded.tasks().single().phase)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun `the file store replaces an existing snapshot atomically`() {
        val directory = Files.createTempDirectory("sirrak-download-queue").toFile()
        try {
            val file = File(directory, "download_queue.json")
            val store = QueueFileStore(file)

            store.write("first")
            store.write("second")

            assertEquals("second", store.read())
            assertFalse(File(directory, "download_queue.json.tmp").exists())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun `start reports the real metered state instead of trusting the caller`() {
        bridge.enqueue(first)

        val refused = bridge.startWithOutcome("model-a", allowMetered = false)
        assertTrue(refused is StartOutcome.MeteredNeedsConsent)
        assertEquals("model-a", (refused as StartOutcome.MeteredNeedsConsent).task.id)
        assertEquals(DownloadTaskPhase.QUEUED, task("model-a").phase)

        port.unmetered = true
        assertEquals(
            StartOutcome.Started(onMeteredNetwork = false),
            bridge.startWithOutcome("model-a", allowMetered = true),
        )
        assertEquals(DownloadTaskPhase.ACTIVE, task("model-a").phase)
    }

    @Test
    fun `a consented start on a metered network names the link it really used`() {
        bridge.enqueue(first)

        assertEquals(
            StartOutcome.Started(onMeteredNetwork = true),
            bridge.startWithOutcome("model-a", allowMetered = true),
        )
        assertEquals(listOf(true), port.starts.map { it.allowMetered })
    }

    @Test
    fun `starting a queued row while another transfer runs is named busy`() {
        port.unmetered = true
        bridge.enqueue(first)
        bridge.enqueue(second)

        val outcome = bridge.startWithOutcome("model-b", allowMetered = true)
        assertTrue(outcome is StartOutcome.Busy)
        assertEquals("model-b", (outcome as StartOutcome.Busy).task.id)
        assertEquals(1, port.starts.size)
    }

    @Test
    fun `load keeps the readable rows when one stored row is malformed`() {
        store.text = """{"schemaVersion":1,"tasks":[${Json.encodeToString(persistedTask("model-a"))},{"id":42}]}"""
        bridge.load { }

        assertEquals(listOf(DownloadQueueCodes.corruptRows(1)), bridge.restoreProblems().value)
        assertEquals(listOf("model-a"), bridge.tasks().value.map { it.id })
    }

    @Test
    fun `clearing a corrupt list empties the store and hides the warning`() {
        store.text = "not json"
        bridge.load { }
        assertTrue(bridge.restoreProblems().value.isNotEmpty())

        assertTrue(bridge.clearRestoreProblems())
        assertTrue(bridge.restoreProblems().value.isEmpty())
        assertTrue(bridge.tasks().value.isEmpty())

        val reloaded = DownloadBridge(store, FakeDownloadPort(), FakeCatalogue(first), { now }, scope)
        reloaded.load { }
        assertTrue(reloaded.tasks().value.isEmpty())
        assertTrue(reloaded.restoreProblems().value.isEmpty())
    }


    // C1-O1/P2: the queue snapshot is written at most twice per second for progress, and always
    // immediately for a phase change. Every test below uses the injected fake clock and scheduler, so
    // the assertions are deterministic instead of timing-dependent.
    @Test
    fun `many progress ticks coalesce to at most two writes per second`() {
        port.unmetered = true
        bridge.enqueue(first)
        val baseline = store.writes

        now = 1_010L
        repeat(100) { index ->
            now = 1_010L + index * 10L
            port.emit(downloadProgress("model-a", DownloadPhase.DOWNLOADING, bytes = (index + 1) * 10L))
            scheduler.runDue()
        }

        // The old behaviour wrote the whole JSON snapshot for every tick (100 writes). The coalescer
        // writes once per 500 ms window, and the run ends exactly on a window boundary.
        assertEquals(2, store.writes - baseline)
        assertEquals(1_000L, snapshot().tasks.single().downloadedBytes)
    }

    @Test
    fun `the trailing progress write lands after the burst stops`() {
        port.unmetered = true
        bridge.enqueue(first)
        val baseline = store.writes

        now = 1_100L
        port.emit(downloadProgress("model-a", DownloadPhase.DOWNLOADING, bytes = 250))
        now = 1_300L
        port.emit(downloadProgress("model-a", DownloadPhase.DOWNLOADING, bytes = 600))
        // Both ticks are inside the first window: the in-memory row is current, the disk waits.
        assertEquals(baseline, store.writes)
        assertEquals(600L, task("model-a").downloadedBytes)
        assertEquals(1, scheduler.pending)

        now = 1_500L
        scheduler.runDue()
        assertEquals(baseline + 1, store.writes)
        assertEquals(600L, snapshot().tasks.single().downloadedBytes)

        // A fired timer cannot write twice.
        scheduler.runDue()
        assertEquals(baseline + 1, store.writes)
    }

    @Test
    fun `a phase change writes immediately and drops the buffered tick`() {
        port.unmetered = true
        bridge.enqueue(first)
        now = 1_100L
        port.emit(downloadProgress("model-a", DownloadPhase.DOWNLOADING, bytes = 400))
        val buffered = store.writes

        now = 1_200L
        port.emit(downloadProgress("model-a", DownloadPhase.VERIFYING, bytes = 400))

        // The phase is on disk before any trailing timer could run.
        assertEquals(DownloadTaskPhase.VERIFYING, snapshot().tasks.single().phase)
        assertEquals(buffered + 1, store.writes)
        assertEquals(0, scheduler.pending)
        scheduler.runDue()
        assertEquals(buffered + 1, store.writes)
    }

    @Test
    fun `a failure writes immediately with its reason`() {
        port.unmetered = true
        bridge.enqueue(first)
        now = 1_100L
        port.emit(downloadProgress("model-a", DownloadPhase.DOWNLOADING, bytes = 300))
        val buffered = store.writes

        now = 1_200L
        port.emit(
            downloadProgress(
                "model-a",
                DownloadPhase.FAILED,
                bytes = 0,
                reason = DownloadReasons.NETWORK,
            ),
        )

        val row = snapshot().tasks.single()
        assertEquals(DownloadTaskPhase.FAILED, row.phase)
        assertEquals(DownloadReasons.NETWORK, row.errorCode)
        assertEquals(buffered + 1, store.writes)
        assertEquals(0, scheduler.pending)
    }

    @Test
    fun `removing a row writes immediately`() {
        port.unmetered = true
        bridge.enqueue(first)
        now = 1_100L
        port.emit(downloadProgress("model-a", DownloadPhase.DOWNLOADING, bytes = 300))
        val buffered = store.writes

        now = 1_200L
        assertTrue(bridge.remove("model-a"))

        assertTrue(snapshot().tasks.isEmpty())
        assertEquals(buffered + 1, store.writes)
    }

    @Test
    fun `markInstalled records the adopted path on the row`() {
        port.unmetered = true
        bridge.enqueue(first)
        port.emit(downloadProgress("model-a", DownloadPhase.VERIFYING, bytes = 900))

        assertTrue(bridge.markInstalled("model-a", "/models/Model a.gguf"))

        assertEquals("/models/Model a.gguf", task("model-a").installedPath)
        assertEquals(DownloadTaskPhase.INSTALLED, task("model-a").phase)
    }

    @Test
    fun `reconciling prunes a stale installed row so the entry can be queued again`() {
        port.unmetered = true
        bridge.enqueue(first)
        port.emit(downloadProgress("model-a", DownloadPhase.VERIFYING, bytes = 900))
        assertTrue(bridge.markInstalled("model-a", "/models/Model a.gguf"))
        assertTrue(bridge.enqueue(first) is EnqueueResult.AlreadyInstalled)

        val removed = bridge.reconcileInstalled { false }

        assertEquals(listOf("model-a"), removed)
        assertTrue(bridge.tasks().value.isEmpty())
        assertTrue(bridge.enqueue(first) is EnqueueResult.Added)
    }

    @Test
    fun `reconciling keeps an installed row whose file is still present`() {
        port.unmetered = true
        bridge.enqueue(first)
        port.emit(downloadProgress("model-a", DownloadPhase.VERIFYING, bytes = 900))
        assertTrue(bridge.markInstalled("model-a", "/models/Model a.gguf"))

        assertEquals(emptyList<String>(), bridge.reconcileInstalled { true })
        assertEquals(listOf("model-a"), bridge.tasks().value.map { it.id })
        assertEquals(DownloadTaskPhase.INSTALLED, task("model-a").phase)
    }

    @Test
    fun `a finished transfer hands the slot to the next queued row on Wi-Fi`() {
        port.unmetered = true
        bridge.enqueue(first)
        bridge.enqueue(second)
        assertEquals(listOf("model-a"), port.starts.map { it.entry.id })

        port.emit(downloadProgress("model-a", DownloadPhase.VERIFYING, bytes = 900))
        // The adoption coordinator clears the downloader snapshot before it records the install.
        port.clear()
        assertTrue(bridge.markInstalled("model-a", "/models/a.gguf"))

        assertEquals(listOf("model-a", "model-b"), port.starts.map { it.entry.id })
        assertEquals(DownloadTaskPhase.INSTALLED, task("model-a").phase)
        assertEquals(DownloadTaskPhase.ACTIVE, task("model-b").phase)
    }

    @Test
    fun `a failed transfer lets the queue move on without retrying it silently`() {
        port.unmetered = true
        bridge.enqueue(first)
        bridge.enqueue(second)

        port.emit(downloadProgress("model-a", DownloadPhase.FAILED, reason = DownloadReasons.NETWORK))

        assertEquals(DownloadTaskPhase.FAILED, task("model-a").phase)
        assertEquals(DownloadReasons.NETWORK, task("model-a").errorCode)
        assertEquals(listOf("model-a", "model-b"), port.starts.map { it.entry.id })
        assertEquals(DownloadTaskPhase.ACTIVE, task("model-b").phase)
    }

    @Test
    fun `an adoption failure hands the slot to the next queued row`() {
        port.unmetered = true
        bridge.enqueue(first)
        bridge.enqueue(second)

        assertTrue(bridge.markFailed("model-a", "import_failed"))

        assertEquals(DownloadTaskPhase.FAILED, task("model-a").phase)
        assertEquals("import_failed", task("model-a").errorCode)
        assertEquals(DownloadTaskPhase.ACTIVE, task("model-b").phase)
    }

    @Test
    fun `load starts the waiting queue on Wi-Fi without another tap`() {
        store.text = Json.encodeToString(
            DownloadQueueSnapshot(tasks = listOf(persistedTask("model-a"), persistedTask("model-b"))),
        )
        port.unmetered = true
        val restarted = DownloadBridge(store, port, FakeCatalogue(first, second), { now }, scope, scheduler)
        restarted.load { }

        assertEquals(listOf("model-a"), port.starts.map { it.entry.id })
        assertEquals(DownloadTaskPhase.ACTIVE, restarted.tasks().value.first { it.id == "model-a" }.phase)
        assertEquals(DownloadTaskPhase.QUEUED, restarted.tasks().value.first { it.id == "model-b" }.phase)
    }

    @Test
    fun `a link that turns metered mid-transfer does not auto-advance without consent`() {
        port.unmetered = true
        bridge.enqueue(first)
        bridge.enqueue(second)
        assertTrue(task("model-a").phase == DownloadTaskPhase.ACTIVE)

        // Wi-Fi dropped: the next row must not start on mobile data just because it was queued.
        port.unmetered = false
        port.clear()
        assertTrue(bridge.markInstalled("model-a", "/models/a.gguf"))

        assertEquals(listOf("model-a"), port.starts.map { it.entry.id })
        assertEquals(DownloadTaskPhase.QUEUED, task("model-b").phase)
    }

    @Test
    fun `a consented metered start also covers the queued rows behind it`() {
        bridge.enqueue(first)
        bridge.enqueue(second)
        assertTrue(bridge.start("model-a", allowMetered = true))

        assertTrue(bridge.markInstalled("model-a", "/models/a.gguf"))

        assertEquals(listOf("model-a", "model-b"), port.starts.map { it.entry.id })
        assertEquals(listOf(true, true), port.starts.map { it.allowMetered })
        assertEquals(DownloadTaskPhase.ACTIVE, task("model-b").phase)
    }

    @Test
    fun `metered consent ends when the queue drains and is not reused for a later request`() {
        bridge.enqueue(first)
        bridge.enqueue(second)
        assertTrue(bridge.start("model-a", allowMetered = true))
        assertTrue(bridge.markInstalled("model-a"))
        assertTrue(bridge.markInstalled("model-b"))
        assertEquals(DownloadTaskPhase.INSTALLED, task("model-b").phase)

        bridge.enqueue(catalogueEntry("model-c"))
        bridge.pump()

        assertEquals(listOf("model-a", "model-b"), port.starts.map { it.entry.id })
        assertEquals(DownloadTaskPhase.QUEUED, task("model-c").phase)
    }

    @Test
    fun `a policy that blocks transfers parks the pump and answers a tap`() {
        var blocked: String? = DownloadReasons.OFFLINE_MODE
        val gated = DownloadBridge(
            store,
            port,
            FakeCatalogue(first, second),
            { now },
            scope,
            scheduler,
        ) { blocked }
        gated.load { }
        port.unmetered = true

        gated.enqueue(first)

        // No row was started and none was failed: the queued row keeps its place and its bytes.
        assertTrue(port.starts.isEmpty())
        assertEquals(DownloadTaskPhase.QUEUED, gated.tasks().value.single().phase)

        val outcome = gated.startWithOutcome("model-a", allowMetered = true)
        assertTrue(outcome is StartOutcome.Blocked)
        assertEquals(DownloadReasons.OFFLINE_MODE, (outcome as StartOutcome.Blocked).reason)
        assertTrue(port.starts.isEmpty())
        assertEquals(DownloadTaskPhase.QUEUED, gated.tasks().value.single().phase)

        // Turning the policy off must let the same row start; the parked state was not a failure.
        blocked = null
        gated.pump()
        assertEquals(listOf("model-a"), port.starts.map { it.entry.id })
        assertEquals(DownloadTaskPhase.ACTIVE, gated.tasks().value.single().phase)
    }

    @Test
    fun `load replaces a row's bytes with the part file that really exists`() {
        store.write(
            Json.encodeToString(
                DownloadQueueSnapshot(
                    tasks = listOf(
                        persistedTask("model-a").copy(
                            phase = DownloadTaskPhase.PAUSED,
                            downloadedBytes = 700L,
                        ),
                        persistedTask("model-b").copy(
                            phase = DownloadTaskPhase.FAILED,
                            downloadedBytes = 400L,
                            errorCode = DownloadReasons.NETWORK,
                        ),
                    ),
                ),
            ),
        )
        port.partial = { entry ->
            when (entry.id) {
                "model-a" -> 0L
                "model-b" -> 250L
                else -> 0L
            }
        }

        val reloaded = DownloadBridge(store, port, FakeCatalogue(first, second), { now }, scope, scheduler)
        reloaded.load { }

        val rows = reloaded.tasks().value.associateBy { it.id }
        assertEquals(0L, rows.getValue("model-a").downloadedBytes)
        assertEquals(250L, rows.getValue("model-b").downloadedBytes)
    }

    @Test
    fun `cancelling the active metered row ends the automatic consent`() {
        bridge.enqueue(first)
        bridge.enqueue(second)
        assertTrue(bridge.start("model-a", allowMetered = true))

        assertTrue(bridge.cancel("model-a"))

        assertEquals(listOf("model-a"), port.starts.map { it.entry.id })
        assertEquals(DownloadTaskPhase.QUEUED, task("model-b").phase)
    }

    private fun snapshot(): DownloadQueueSnapshot =
        Json.decodeFromString(store.text ?: error("nothing was written"))

    private fun task(id: String): DownloadTask = bridge.tasks().value.first { it.id == id }

    private fun catalogueEntry(id: String, sizeBytes: Long = 1_000L) = CatalogueEntry(
        id = id,
        displayName = "Model $id",
        repo = "org/$id-GGUF",
        fileName = "$id.gguf",
        sizeBytes = sizeBytes,
    )

    private fun persistedTask(id: String) = DownloadTask(
        id = id,
        entryId = id,
        displayName = "Model $id",
        repo = "org/$id-GGUF",
        fileName = "$id.gguf",
        sizeBytes = 1_000L,
        createdAt = now,
        updatedAt = now,
    )

    private fun activeTask(id: String) = persistedTask(id).copy(
        downloadedBytes = 100L,
        phase = DownloadTaskPhase.ACTIVE,
    )

    private fun downloadProgress(
        entryId: String,
        phase: DownloadPhase,
        bytes: Long = 0L,
        reason: String? = null,
    ) = DownloadProgress(
        entryId = entryId,
        phase = phase,
        bytesDownloaded = bytes,
        totalBytes = 1_000L,
        bytesPerSecond = 0L,
        reason = reason,
    )
}

/**
 * The production store writes a file; this one only needs the same contract, plus the failure switch
 * that proves a failed save is surfaced instead of swallowed.
 */
private class MemoryStore(var text: String? = null) : QueueStore {
    var writes = 0
        private set
    var failWrites = false

    override fun read(): String? = text

    override fun write(text: String) {
        if (failWrites) throw IllegalStateException("disk full")
        this.text = text
        writes++
    }
}

/**
 * C1-O1/P2: a hand-driven scheduler, so the coalescing tests assert the exact write count without
 * sleeping. The production implementation is one coroutine delay on the host scope.
 */
private class FakeWriteScheduler(private val clock: () -> Long) : WriteScheduler {

    private class Timer(val dueAt: Long, val action: () -> Unit) {
        var cancelled = false
    }

    private val timers = mutableListOf<Timer>()

    /** Timers still waiting to run (scheduled and not cancelled). */
    val pending: Int
        get() = timers.count { !it.cancelled }

    override fun schedule(delayMillis: Long, action: () -> Unit): ScheduledWrite {
        val timer = Timer(clock() + delayMillis, action)
        timers += timer
        return ScheduledWrite { timer.cancelled = true }
    }

    /** Runs every timer due at the current fake time and forgets it. */
    fun runDue() {
        val due = timers.filter { !it.cancelled && it.dueAt <= clock() }
        due.forEach { timer ->
            timers.remove(timer)
            timer.action()
        }
    }
}

private class FakeCatalogue(vararg entries: CatalogueEntry) : ModelCatalogueProvider {
    private val models = entries.toList()

    override fun catalogue(): ModelCatalogue = ModelCatalogue(models = models)
}

/**
 * Stands in for the host's adapter over the single network downloader. It owns the same
 * [MutableStateFlow] contract, so the bridge's collector is exercised for real, and it records the
 * calls the bridge makes so a test can assert the queue's single-transfer invariant.
 */
private class FakeDownloadPort(
    override var unmetered: Boolean = false,
) : DownloadPort {
    override val progress = MutableStateFlow<DownloadProgress?>(null)
    val starts = mutableListOf<Start>()
    var pauses = 0
        private set
    var cancels = 0
        private set
    var failStarts = false

    /** SI-P0-1: what the port says is on disk; -1 means "cannot tell", the interface default. */
    var partial: (CatalogueEntry) -> Long = { -1L }

    override fun partialBytes(entry: CatalogueEntry): Long = partial(entry)

    override fun start(entry: CatalogueEntry, allowMetered: Boolean, authorization: String) {
        if (failStarts) throw IllegalStateException("no transport")
        starts += Start(entry, allowMetered, authorization)
    }

    override fun pause() {
        pauses++
        progress.value = progress.value?.copy(phase = DownloadPhase.PAUSED)
    }

    override fun resume() = Unit

    override fun cancel() {
        cancels++
        progress.value = null
    }

    override fun clear() {
        progress.value = null
    }

    fun emit(value: DownloadProgress) {
        progress.value = value
    }

    data class Start(
        val entry: CatalogueEntry,
        val allowMetered: Boolean,
        val authorization: String,
    )
}
