package app.sirrak.storage

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.nio.channels.FileChannel
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.util.UUID

/** The file operations one atomic write is made of, injected so a test can fail each of them. */
interface FileOps {
    /** Creates [file] and fills it; with [sync] the bytes are on the device when this returns. */
    fun write(file: File, sync: Boolean, content: (OutputStream) -> Unit)

    /** Forces an already written file to the device. */
    fun sync(file: File)

    /** Replaces [target] with [source] in one step. Throws, leaving [target] as it was, on failure. */
    fun replace(source: File, target: File)

    fun delete(file: File): Boolean
}

object RealFileOps : FileOps {
    override fun write(file: File, sync: Boolean, content: (OutputStream) -> Unit) {
        FileOutputStream(file).use { output ->
            val buffered = output.buffered()
            content(buffered)
            buffered.flush()
            if (sync) output.fd.sync()
        }
    }

    override fun sync(file: File) {
        FileChannel.open(file.toPath(), StandardOpenOption.WRITE).use { it.force(true) }
    }

    override fun replace(source: File, target: File) {
        try {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (unsupported: AtomicMoveNotSupportedException) {
            Files.move(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    override fun delete(file: File): Boolean = file.delete()
}

/**
 * The one way a store in this app replaces a file.
 *
 * The new content goes to a uniquely named sibling, is forced to the device and is then renamed over
 * the target. The target is never deleted, truncated or written in place, so whatever fails (a full
 * disk, a killed process, a refused rename) the previous content is still there. A failure is thrown
 * as an [IOException]; the store decides what the user hears about it.
 *
 * @param sync false only for data the app can rebuild, where a flush per write costs more than the
 *   newest entry is worth. The rename stays atomic either way.
 * @param sweepLeftovers removes temp files an earlier process left for a target, on this instance's
 *   first write to it. Conversations turn it off: there a leftover may be the only copy of a chat.
 */
class AtomicFiles(
    private val ops: FileOps = RealFileOps,
    private val sync: Boolean = true,
    private val sweepLeftovers: Boolean = true,
) {
    private val swept = HashSet<String>()

    fun write(target: File, text: String) = write(target) { it.write(text.toByteArray(Charsets.UTF_8)) }

    fun write(target: File, content: (OutputStream) -> Unit) {
        val directory = ensureParent(target)
        sweepOnce(directory, target)
        val temp = File(directory, target.name + "." + UUID.randomUUID() + TEMP_SUFFIX)
        guarded(temp, target) {
            ops.write(temp, sync, content)
            ops.replace(temp, target)
        }
    }

    /** Puts a temp file the caller already filled in place of [target]; [temp] is gone afterwards. */
    fun commit(temp: File, target: File) {
        ensureParent(target)
        guarded(temp, target) {
            if (sync) ops.sync(temp)
            ops.replace(temp, target)
        }
    }

    private inline fun guarded(temp: File, target: File, block: () -> Unit) {
        try {
            block()
        } catch (error: Throwable) {
            runCatching { ops.delete(temp) }
            if (error is IOException || error is Error) throw error
            throw IOException("could not write " + target.name, error)
        }
    }

    private fun ensureParent(target: File): File {
        val directory = target.absoluteFile.parentFile ?: throw IOException("no directory for " + target.name)
        if (!directory.isDirectory && !directory.mkdirs() && !directory.isDirectory) {
            throw IOException("cannot create the directory for " + target.name)
        }
        return directory
    }

    private fun sweepOnce(directory: File, target: File) {
        if (!sweepLeftovers) return
        synchronized(swept) {
            if (!swept.add(target.absolutePath)) return
            directory.listFiles { file -> isTempOf(file.name, target.name) }?.forEach { ops.delete(it) }
        }
    }

    companion object {
        const val TEMP_SUFFIX = ".tmp"

        /** True for `<target>.tmp`, the name versions before 2.7.1 used, and `<target>.<uuid>.tmp`. */
        fun isTempOf(name: String, targetName: String): Boolean {
            if (name == targetName + TEMP_SUFFIX) return true
            if (!name.startsWith("$targetName.") || !name.endsWith(TEMP_SUFFIX)) return false
            val middle = name.removePrefix("$targetName.").removeSuffix(TEMP_SUFFIX)
            return runCatching { UUID.fromString(middle) }.isSuccess
        }
    }
}
