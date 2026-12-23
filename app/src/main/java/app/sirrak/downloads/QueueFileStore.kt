package app.sirrak.downloads

import app.sirrak.core.models.QueueStore
import app.sirrak.storage.AtomicFiles
import java.io.File

/**
 * [QueueStore] backed by one JSON file in app-private storage.
 *
 * The queue's only recovery from a broken snapshot is "start empty", so a write cut short by process
 * death must not leave half-written JSON behind: [write] goes through [AtomicFiles], so a crash leaves
 * either the previous list or the new one.
 *
 * It is plain `java.io`, with the file passed in rather than an Android `Context`, so the persistence
 * can be tested on a JVM with a temp directory. Callers place it with
 * `QueueFileStore(File(context.filesDir, "download_queue.json"))`.
 *
 * Honest limit: the queue is rewritten on every progress tick, so it is not forced to the device; a
 * sudden power loss can lose the newest snapshot (the queue then starts one progress tick older), never a torn one.
 */
class QueueFileStore(
    private val file: File,
    private val files: AtomicFiles = AtomicFiles(sync = false),
) : QueueStore {


    /** Null before the first write, so "first launch" stays distinguishable from "empty queue". */
    override fun read(): String? = if (file.exists()) file.readText() else null

    /**
     * Replaces the snapshot atomically. I/O failures are thrown and never swallowed: a list that
     * silently fails to save would claim a durability it does not have, which is the exact lie this
     * rework removes from the screen.
     */
    override fun write(text: String) {
        files.write(file, text)
    }
}
