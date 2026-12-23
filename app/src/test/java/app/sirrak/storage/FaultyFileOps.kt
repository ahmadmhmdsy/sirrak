package app.sirrak.storage

import java.io.File
import java.io.IOException
import java.io.OutputStream

/** Real file operations that fail at one chosen step, the way a full disk or a killed app would. */
class FaultyFileOps(var fault: Step? = null) : FileOps {

    enum class Step { CREATE, HALF_WRITTEN, SYNC, REPLACE }

    override fun write(file: File, sync: Boolean, content: (OutputStream) -> Unit) {
        if (fault == Step.CREATE) throw IOException("write failed: ENOSPC (No space left on device)")
        RealFileOps.write(file, sync, content)
        if (fault == Step.HALF_WRITTEN) {
            file.writeBytes(file.readBytes().let { it.copyOf(it.size / 2) })
            throw IOException("write failed: ENOSPC (No space left on device)")
        }
        if (fault == Step.SYNC && sync) throw IOException("sync failed")
    }

    override fun sync(file: File) {
        if (fault == Step.SYNC) throw IOException("sync failed")
        RealFileOps.sync(file)
    }

    override fun replace(source: File, target: File) {
        if (fault == Step.REPLACE) throw IOException("rename refused")
        RealFileOps.replace(source, target)
    }

    override fun delete(file: File): Boolean = RealFileOps.delete(file)
}
