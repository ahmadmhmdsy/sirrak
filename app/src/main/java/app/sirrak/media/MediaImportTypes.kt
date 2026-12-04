package app.sirrak.media

import java.util.Locale

/**
 * AC-11/M6: what the media shelf accepts **before** the retention sheet.
 *
 * The picker's MIME filter is a hint, not a guarantee: a provider can report a generic type, and
 * DocumentsUI still lists files outside the filter in some folders. U-19's .zip case is exactly that
 * — a file stored as a document that no extractor can ever index. This check refuses such a pick
 * while the user is still in the picker result, so the shelf never creates a dead record.
 *
 * The document set mirrors the formats the RAG extractor registry can actually extract, so the check
 * cannot drift from the pipeline. Images are validated for the same reason (the shelf previews them);
 * audio is decoded by Whisper, which proves the format itself.
 */
object MediaImportTypes {

    /** Formats [app.sirrak.core.rag.DocumentFormats] can extract in this build. */
    val DOCUMENT_EXTENSIONS: Set<String> = setOf("pdf", "docx", "epub", "txt", "md", "markdown")

    /** Formats the image preview decodes. */
    val IMAGE_EXTENSIONS: Set<String> = setOf("png", "jpg", "jpeg", "webp")

    /** The lower-case extension after the last dot, or "" when the name has none. */
    fun extensionOf(displayName: String): String {
        val dot = displayName.lastIndexOf('.')
        if (dot < 0 || dot == displayName.length - 1) return ""
        return displayName.substring(dot + 1).trim().lowercase(Locale.US)
    }

    /** True when [kind] can import a file with this display name. */
    fun accepts(kind: MediaKind, displayName: String): Boolean {
        val extension = extensionOf(displayName)
        return when (kind) {
            MediaKind.DOCUMENT -> extension in DOCUMENT_EXTENSIONS
            MediaKind.IMAGE -> extension in IMAGE_EXTENSIONS
            MediaKind.AUDIO -> true
        }
    }
}
