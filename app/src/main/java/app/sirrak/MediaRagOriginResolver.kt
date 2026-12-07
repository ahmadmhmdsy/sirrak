package app.sirrak

import app.sirrak.core.rag.RagOrigin
import app.sirrak.core.rag.RagOriginResolver
import app.sirrak.media.MediaKind
import app.sirrak.media.MediaLibrary
import java.io.File
import java.io.InputStream

/**
 * Resolves a linked RAG document back to its one stored copy on the media shelf.
 *
 * The lookup is by record id *and* file name: a shelf record never changes its stored file name, so a
 * stale link can only fail closed (size 0 / null) instead of reading a different file. The supplier
 * is a function because the repository is constructed before the media library, which in turn needs
 * the repository for indexing; the lambda is only called later, on a reindex.
 */
class MediaRagOriginResolver(
    private val library: () -> MediaLibrary?,
) : RagOriginResolver {

    override fun sizeOf(origin: RagOrigin): Long = fileOf(origin)?.length() ?: 0L

    override fun open(origin: RagOrigin): InputStream? =
        fileOf(origin)?.let { file -> runCatching { file.inputStream() }.getOrNull() }

    private fun fileOf(origin: RagOrigin): File? {
        if (origin.kind != RagOrigin.MEDIA) return null
        val media = library() ?: return null
        val record = media.records.value.firstOrNull { it.id == origin.id } ?: return null
        val expectedName = when (record.kind) {
            MediaKind.AUDIO -> record.transcriptFileName
            else -> record.fileName
        }
        if (expectedName != origin.fileName) return null
        return when (record.kind) {
            MediaKind.AUDIO -> media.transcriptFile(record)
            else -> media.file(record)
        }
    }
}
