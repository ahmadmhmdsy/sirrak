package app.sirrak

/**
 * AC-6/M5: the GGUF import has one labelled entry, and the picker is typed before it opens.
 *
 * The document picker offers these MIME types, but a provider may still hand back a file chosen under
 * "All files", or a renamed archive. [isGgufFileName] therefore checks the display name before a
 * single byte is copied. The GGUF header and magic are validated by the model store, which is what
 * surfaces `library_import_failed` (C9) when the content is not a model after all; the pre-check is
 * about not starting an import that is predictable from the name alone.
 */
internal val MODEL_IMPORT_MIME_TYPES = arrayOf(
    "application/octet-stream",
    "application/x-gguf",
    "application/gguf",
)

/** True only for a display name that ends in `.gguf`; ZIP archives and images are not models. */
internal fun isGgufFileName(name: String?): Boolean =
    name?.trim()?.endsWith(".gguf", ignoreCase = true) == true
