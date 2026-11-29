package app.sirrak.feature.chat

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The exit door for a conversation: the system share sheet, or a real file in the public Downloads
 * collection on API 29+. No storage permission, no network, no provider: the receiving app or the
 * file manager owns the copy from then on. Kept in one place so every export format behaves the same.
 */
internal object ConversationFiles {
    const val MIME_MARKDOWN = "text/markdown"
    const val MIME_JSON = "application/json"

    /** Opens the share sheet with the transcript as text; the chooser title is localised by the caller. */
    fun share(context: Context, chooserTitle: String, subject: String, body: String, mimeType: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
        }
        context.startActivity(Intent.createChooser(send, chooserTitle))
    }

    /**
     * Writes [content] under Download/Sirrak. The requested name is first made unique against what
     * this app already stored there, so repeated exports never overwrite each other and the user
     * always gets the file name the toast/chooser references (providers otherwise silently append
     * " (1)"). Returns false on older APIs or failure; the caller then falls back to [share] rather
     * than pretending the export happened.
     */
    fun saveToDownloads(context: Context, fileName: String, mimeType: String, content: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        return runCatching {
            val uniqueName = uniqueName(fileName, storedNames(context))
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, uniqueName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Sirrak")
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false
            resolver.openOutputStream(uri)?.use { it.write(content.toByteArray(Charsets.UTF_8)) } ?: return false
            true
        }.getOrDefault(false)
    }

    /**
     * A safe, human-readable file name: the display title when there is one, the stable id otherwise,
     * plus the export minute so two exports of the same conversation ask for different names. Path
     * separators, Windows-reserved and control characters are folded away and trailing dots/spaces are
     * dropped; the whole name (stem + stamp + extension) stays within [MAX_NAME_LENGTH], so a long
     * Arabic title cannot produce an unusable name in any file manager.
     */
    fun fileNameFor(
        title: String,
        id: String,
        extension: String,
        now: Long = System.currentTimeMillis(),
    ): String {
        val ext = "." + extension.filter { it.isLetterOrDigit() }.ifEmpty { "txt" }
        val stamp = "-" + STAMP.format(Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()))
        val roomForBase = (MAX_NAME_LENGTH - ext.length - stamp.length).coerceAtLeast(1)
        return safeBase(title, id, roomForBase) + stamp + ext
    }

    /**
     * The first free name: [fileName] itself when it is not [taken], otherwise a "-2", "-3", ...
     * counter inserted before the extension. The stem is trimmed so the counter can never push the
     * whole name past [MAX_NAME_LENGTH]. Pure, because the collision rules are tested on the JVM
     * without a MediaStore.
     */
    fun uniqueName(fileName: String, taken: Set<String>): String {
        if (fileName !in taken) return fileName
        val dot = fileName.lastIndexOf('.')
        val stem = if (dot > 0) fileName.substring(0, dot) else fileName
        val ext = if (dot > 0) fileName.substring(dot) else ""
        var counter = 2
        while (true) {
            val suffix = "-" + counter
            val room = (MAX_NAME_LENGTH - ext.length - suffix.length).coerceAtLeast(1)
            val candidate = stem.take(room).trimEnd(' ', '.', '-') + suffix + ext
            if (candidate !in taken) return candidate
            counter++
        }
    }

    /** The title (or stable id) reduced to one Windows-safe stem of at most [limit] characters. */
    private fun safeBase(title: String, id: String, limit: Int): String {
        val fallback = "sirrak-" + id
        val raw = title.trim().ifEmpty { fallback }
        val folded = raw
            .replace(FORBIDDEN, "-")
            .replace(CONTROL, "-")
            .replace(WHITESPACE, " ")
            .trim()
            .trimEnd('.', ' ')
            .take(limit)
            .trimEnd(' ', '.', '-')
        return folded.ifEmpty {
            fallback.take(limit).trimEnd(' ', '.', '-').ifEmpty { "sirrak" }
        }
    }

    /** Display names already in Download/Sirrak; an unreadable provider just means "none known". */
    private fun storedNames(context: Context): Set<String> = runCatching {
        val projection = arrayOf(MediaStore.Downloads.DISPLAY_NAME)
        val selection = MediaStore.Downloads.RELATIVE_PATH + " LIKE ?"
        val args = arrayOf(Environment.DIRECTORY_DOWNLOADS + "/Sirrak%")
        context.contentResolver.query(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            args,
            null,
        )?.use { cursor ->
            val column = cursor.getColumnIndex(MediaStore.Downloads.DISPLAY_NAME)
            if (column < 0) return@use emptySet()
            buildSet {
                while (cursor.moveToNext()) cursor.getString(column)?.let(::add)
            }
        } ?: emptySet()
    }.getOrDefault(emptySet())

    private val FORBIDDEN = Regex("[\\\\/:*?\"<>|]")
    /** Control characters are not legal in a Windows file name either. */
    private val CONTROL = Regex("[\\u0000-\\u001F\\u007F]")
    private val WHITESPACE = Regex("\\s+")
    private val STAMP: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm", Locale.ROOT)
    private const val MAX_NAME_LENGTH = 60
}
