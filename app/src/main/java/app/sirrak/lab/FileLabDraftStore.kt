package app.sirrak.lab

import app.sirrak.core.lab.LabDraft
import app.sirrak.core.lab.LabDraftCodec
import app.sirrak.core.lab.LabDraftStore
import java.io.File

/**
 * 2.2.5 (J-P0-2): the file behind the Lab drafts. The format and its tolerances live in
 * [LabDraftCodec] in :core:lab; this class only owns where the file is and how it is replaced.
 *
 * A rewrite goes to a sibling temp file and is renamed over the target, so a process death during a
 * write leaves either the old file or the new one, never half of either. Failing to persist a draft is
 * not allowed to take the Lab down: the in-memory list keeps working and the next write retries.
 */
class FileLabDraftStore(filesDir: File) : LabDraftStore {

    private val target = File(File(filesDir, DIRECTORY), FILE_NAME)

    override fun load(): List<LabDraft> {
        val raw = runCatching { target.readText(Charsets.UTF_8) }.getOrNull()
        return LabDraftCodec.decode(raw)
    }

    override fun save(drafts: List<LabDraft>) {
        val encoded = LabDraftCodec.encode(drafts)
        runCatching {
            target.parentFile?.mkdirs()
            val temp = File(target.parentFile, target.name + ".tmp")
            temp.writeText(encoded, Charsets.UTF_8)
            if (!temp.renameTo(target)) {
                target.writeText(encoded, Charsets.UTF_8)
                temp.delete()
            }
        }
    }

    private companion object {
        const val DIRECTORY = "lab"
        const val FILE_NAME = "drafts.json"
    }
}
