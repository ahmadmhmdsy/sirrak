package app.sirrak.core.speech

import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.util.Collections
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

/** What reading a downloaded archive found: the Whisper variants inside it, or one stable refusal. */
sealed interface SpeechArchiveResult {
    /** The zip's file entries and every Whisper variant they form; [fileName] is the archive's name. */
    data class Detected(
        val fileName: String,
        val entries: List<SpeechRemoteFile>,
        val variants: List<SpeechModelVariant>,
    ) : SpeechArchiveResult

    data class Rejected(val reason: String) : SpeechArchiveResult
}

/**
 * The zip rule for the link source. The JDK can read exactly one archive format, zip, so the rule is
 * explicit about everything else: a `.tar.bz2` (or gzip/tar/7z/rar) payload is refused as an
 * unsupported archive even when the URL ends in `.zip`, and a file that is not a zip at all is
 * refused as invalid. Contents are validated before anything is imported: traversal paths, absurd
 * entry counts and oversized archives are refusals, and the file-set rule still has to find encoder,
 * decoder and tokens.
 *
 * Two entry points: [inspect] a downloaded [File] (the host's path, reads only the central directory)
 * and [inspect] an [InputStream] (tests and streaming hosts). Neither extracts anything to disk.
 */
object SpeechArchive {

    private const val ZIP_LOCAL_HEADER = 0x504B0304
    private const val ZIP_EMPTY = 0x504B0506
    private const val ZIP_DATA_DESCRIPTOR = 0x504B0708
    private const val GZIP_MAGIC_FIRST = 0x1F
    private const val GZIP_MAGIC_SECOND = 0x8B
    private const val BZIP2_MAGIC_TEXT = "BZh"

    /** Reads a downloaded archive from disk, using the central directory so no payload is inflated. */
    fun inspect(file: File): SpeechArchiveResult {
        val header = readHeader(file) ?: return SpeechArchiveResult.Rejected(SpeechReasons.SOURCE_ARCHIVE_INVALID)
        when (val kind = magicOf(header)) {
            Magic.BZIP2, Magic.GZIP -> return SpeechArchiveResult.Rejected(
                SpeechReasons.SOURCE_UNSUPPORTED_ARCHIVE,
            )
            Magic.NOT_ARCHIVE -> return SpeechArchiveResult.Rejected(
                SpeechReasons.SOURCE_ARCHIVE_INVALID,
            )
            Magic.ZIP, Magic.EMPTY_ZIP -> Unit
        }
        val scan = try {
            ZipFile(file).use { zip -> collectEntries(Collections.list(zip.entries())) }
        } catch (invalid: ZipException) {
            return SpeechArchiveResult.Rejected(SpeechReasons.SOURCE_ARCHIVE_INVALID)
        } catch (io: IOException) {
            return SpeechArchiveResult.Rejected(SpeechReasons.SOURCE_ARCHIVE_INVALID)
        }
        return when (scan) {
            EntryScan.Unsafe -> SpeechArchiveResult.Rejected(SpeechReasons.SOURCE_ARCHIVE_UNSAFE_PATH)
            EntryScan.TooLarge -> SpeechArchiveResult.Rejected(SpeechReasons.SOURCE_TOO_LARGE)
            is EntryScan.Files -> finish(file.name, scan.entries)
        }
    }

    /**
     * Reads an archive from a stream. Sizes the zip does not declare in its local header are measured
     * while the stream is consumed, with the same uncompressed ceiling as the file path, so a streamed
     * zip bomb cannot run unbounded.
     */
    fun inspect(input: InputStream): SpeechArchiveResult {
        val stream = if (input.markSupported()) input else BufferedInputStream(input)
        val header = ByteArray(4)
        stream.mark(4)
        val read = readFully(stream, header)
        stream.reset()
        if (read < 4) return SpeechArchiveResult.Rejected(SpeechReasons.SOURCE_ARCHIVE_INVALID)
        when (magicOf(header)) {
            Magic.BZIP2, Magic.GZIP -> return SpeechArchiveResult.Rejected(
                SpeechReasons.SOURCE_UNSUPPORTED_ARCHIVE,
            )
            Magic.NOT_ARCHIVE -> return SpeechArchiveResult.Rejected(
                SpeechReasons.SOURCE_ARCHIVE_INVALID,
            )
            Magic.ZIP, Magic.EMPTY_ZIP -> Unit
        }

        val entries = ArrayList<SpeechRemoteFile>()
        var total = 0L
        try {
            ZipInputStream(stream).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (!entry.isDirectory && !entry.name.endsWith("/")) {
                        if (entries.size >= SpeechSourceLimits.MAX_ARCHIVE_ENTRIES) {
                            return SpeechArchiveResult.Rejected(SpeechReasons.SOURCE_TOO_LARGE)
                        }
                        if (unsafeName(entry.name)) {
                            return SpeechArchiveResult.Rejected(SpeechReasons.SOURCE_ARCHIVE_UNSAFE_PATH)
                        }
                        val size = if (entry.size >= 0) {
                            entry.size
                        } else {
                            countEntry(zip) ?: return SpeechArchiveResult.Rejected(
                                SpeechReasons.SOURCE_ARCHIVE_INVALID,
                            )
                        }
                        if (size > SpeechSourceLimits.MAX_ARCHIVE_UNCOMPRESSED_BYTES) {
                            return SpeechArchiveResult.Rejected(SpeechReasons.SOURCE_TOO_LARGE)
                        }
                        total += size
                        if (total > SpeechSourceLimits.MAX_ARCHIVE_UNCOMPRESSED_BYTES) {
                            return SpeechArchiveResult.Rejected(SpeechReasons.SOURCE_TOO_LARGE)
                        }
                        entries += SpeechRemoteFile(path = entry.name, sizeBytes = size)
                    }
                    zip.closeEntry()
                }
            }
        } catch (invalid: ZipException) {
            return SpeechArchiveResult.Rejected(SpeechReasons.SOURCE_ARCHIVE_INVALID)
        } catch (io: IOException) {
            return SpeechArchiveResult.Rejected(SpeechReasons.SOURCE_ARCHIVE_INVALID)
        }
        return finish(ARCHIVE_NAME, entries)
    }

    /** The size of one undeclared streamed entry, or null when it exceeds the archive ceiling. */
    private fun countEntry(zip: ZipInputStream): Long? {
        var counted = 0L
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = zip.read(buffer)
            if (read < 0) return counted
            counted += read
            if (counted > SpeechSourceLimits.MAX_ARCHIVE_UNCOMPRESSED_BYTES) return null
        }
    }

    private fun collectEntries(entries: List<ZipEntry>): EntryScan {
        val files = ArrayList<SpeechRemoteFile>()
        var total = 0L
        for (entry in entries) {
            if (entry.isDirectory || entry.name.endsWith("/")) continue
            if (files.size >= SpeechSourceLimits.MAX_ARCHIVE_ENTRIES) return EntryScan.TooLarge
            if (unsafeName(entry.name)) return EntryScan.Unsafe
            val size = entry.size.coerceAtLeast(0L)
            if (size > SpeechSourceLimits.MAX_ARCHIVE_UNCOMPRESSED_BYTES) return EntryScan.TooLarge
            total += size
            if (total > SpeechSourceLimits.MAX_ARCHIVE_UNCOMPRESSED_BYTES) return EntryScan.TooLarge
            files += SpeechRemoteFile(path = entry.name, sizeBytes = size)
        }
        return EntryScan.Files(files)
    }

    private sealed interface EntryScan {
        data class Files(val entries: List<SpeechRemoteFile>) : EntryScan
        data object TooLarge : EntryScan
        data object Unsafe : EntryScan
    }

    private fun finish(fileName: String, entries: List<SpeechRemoteFile>): SpeechArchiveResult {
        if (entries.isEmpty()) return SpeechArchiveResult.Rejected(SpeechReasons.SOURCE_ARCHIVE_EMPTY)
        return when (val detection = SpeechWhisperSets.detect(entries)) {
            is SpeechVariantDetection.Rejected -> SpeechArchiveResult.Rejected(detection.reason)
            is SpeechVariantDetection.Detected -> SpeechArchiveResult.Detected(
                fileName = fileName,
                entries = entries,
                variants = detection.variants,
            )
        }
    }

    /**
     * True for names that could escape a destination directory. The model store only ever uses the
     * last path segment, but validating the archive itself is what makes that claim safe.
     */
    private fun unsafeName(name: String): Boolean {
        val normalized = name.replace('\\', '/')
        if (normalized.startsWith("/")) return true
        if (DRIVE_PATH.containsMatchIn(normalized)) return true
        return normalized.split('/').any { segment -> segment == ".." || segment == "." }
    }

    private fun readHeader(file: File): ByteArray? = try {
        FileInputStream(file).use { input ->
            val header = ByteArray(4)
            val read = readFully(input, header)
            if (read < 4) null else header
        }
    } catch (io: IOException) {
        null
    }

    private fun readFully(input: InputStream, buffer: ByteArray): Int {
        var offset = 0
        while (offset < buffer.size) {
            val read = input.read(buffer, offset, buffer.size - offset)
            if (read < 0) break
            offset += read
        }
        return offset
    }

    private enum class Magic { ZIP, EMPTY_ZIP, GZIP, BZIP2, NOT_ARCHIVE }

    private fun magicOf(header: ByteArray): Magic {
        if (header.size < 4) return Magic.NOT_ARCHIVE
        if (((header[0].toInt() and 0xFF) == GZIP_MAGIC_FIRST) &&
            ((header[1].toInt() and 0xFF) == GZIP_MAGIC_SECOND)
        ) {
            return Magic.GZIP
        }
        val value = (header[0].toInt() and 0xFF) shl 24 or
            ((header[1].toInt() and 0xFF) shl 16) or
            ((header[2].toInt() and 0xFF) shl 8) or
            (header[3].toInt() and 0xFF)
        return when (value) {
            ZIP_LOCAL_HEADER, ZIP_DATA_DESCRIPTOR -> Magic.ZIP
            ZIP_EMPTY -> Magic.EMPTY_ZIP
            else -> if (String(header.copyOfRange(0, 3), Charsets.US_ASCII) == BZIP2_MAGIC_TEXT) {
                Magic.BZIP2
            } else {
                Magic.NOT_ARCHIVE
            }
        }
    }

    private val DRIVE_PATH = Regex("^[A-Za-z]:/")
    private const val ARCHIVE_NAME = "archive.zip"
}
