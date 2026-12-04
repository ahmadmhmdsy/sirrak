package app.sirrak.media

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * AC-11/M6: the type gate that runs before the retention sheet. A .zip must never become a shelf
 * document (U-19), the extractor-supported formats must stay importable, and names are matched
 * case-insensitively without trusting the picker's MIME claim.
 */
class MediaImportTypesTest {

    @Test
    fun `a zip can never become a document or an image`() {
        assertFalse(MediaImportTypes.accepts(MediaKind.DOCUMENT, "archive.zip"))
        assertFalse(MediaImportTypes.accepts(MediaKind.DOCUMENT, "photo.png"))
        assertFalse(MediaImportTypes.accepts(MediaKind.IMAGE, "archive.zip"))
        assertFalse(MediaImportTypes.accepts(MediaKind.IMAGE, "notes.pdf"))
    }

    @Test
    fun `every extractor format is accepted as a document`() {
        for (name in listOf("book.pdf", "letter.docx", "novel.epub", "notes.txt", "readme.md", "notes.markdown")) {
            assertTrue(name, MediaImportTypes.accepts(MediaKind.DOCUMENT, name))
        }
    }

    @Test
    fun `image names are matched by extension case-insensitively`() {
        for (name in listOf("PHOTO.PNG", "scan.JPG", "shot.jpeg", "pic.WebP")) {
            assertTrue(name, MediaImportTypes.accepts(MediaKind.IMAGE, name))
        }
    }

    @Test
    fun `a name without a usable extension is refused for documents and images`() {
        assertFalse(MediaImportTypes.accepts(MediaKind.DOCUMENT, "README"))
        assertFalse(MediaImportTypes.accepts(MediaKind.DOCUMENT, "file."))
        assertFalse(MediaImportTypes.accepts(MediaKind.IMAGE, "image"))
    }

    @Test
    fun `audio is left to the decoder rather than guessed from a name`() {
        assertTrue(MediaImportTypes.accepts(MediaKind.AUDIO, "recording.m4a"))
        assertTrue(MediaImportTypes.accepts(MediaKind.AUDIO, "voice"))
    }

    @Test
    fun `the extension is the last dot segment and trimmed`() {
        assertTrue(MediaImportTypes.accepts(MediaKind.DOCUMENT, "notes.final.pdf"))
        assertTrue(MediaImportTypes.accepts(MediaKind.DOCUMENT, "notes .PDF"))
        assertFalse(MediaImportTypes.accepts(MediaKind.DOCUMENT, "pdf"))
    }
}
