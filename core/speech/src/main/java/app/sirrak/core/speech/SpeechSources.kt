package app.sirrak.core.speech

import java.net.URI
import java.net.URISyntaxException
import java.util.Locale

/**
 * Bounds shared by every acquisition source. They are data, so a host and the pure logic agree on what
 * "too large" or "too many" means without either side hard-coding its own copy.
 */
object SpeechSourceLimits {
    /** A Hub repo tree is flat; anything past this is not a model repository a user can pick from. */
    const val MAX_LISTED_FILES = 20_000
    /** A zip of a Whisper set needs a handful of entries; more reads as a wrong archive. */
    const val MAX_ARCHIVE_ENTRIES = 512
    /** Uncompressed ceiling for a zip: an installable variant is at most three 600 MiB files. */
    const val MAX_ARCHIVE_UNCOMPRESSED_BYTES = 2L * 1024L * 1024L * 1024L
    /** The host must refuse to download a larger archive before validating it. */
    const val MAX_ARCHIVE_BYTES = 2L * 1024L * 1024L * 1024L
    /** A URL longer than this is a mistake, not a source. */
    const val MAX_URL_LENGTH = 2_048
}

/**
 * A Hugging Face repository reference: the Hub id `owner/name` and the revision the files are read
 * from. Both the UI and the host pass this type, so a URL never has to be re-parsed twice.
 */
data class SpeechRepo(val id: String, val revision: String = "main") {
    /** `owner` from `owner/name`; retained for display, never for a URL. */
    val owner: String get() = id.substringBefore('/')

    /** `name` from `owner/name`; the host's file listing is addressed by [id], not by this. */
    val name: String get() = id.substringAfter('/')
}

/** The result of normalising the Hugging Face field: either a repo or a stable refusal. */
sealed interface SpeechRepoParse {
    data class Ready(val repo: SpeechRepo) : SpeechRepoParse

    data class Rejected(val reason: String) : SpeechRepoParse
}

/** The result of classifying a direct link. Only [Zip] is accepted for the link source. */
sealed interface SpeechLinkResult {
    /**
     * A direct `.zip` archive. [host] is only for display and the privacy note; the host verifies the
     * link again before it fetches it, because a link is user input.
     */
    data class Zip(val url: String, val fileName: String, val host: String) : SpeechLinkResult

    data class Rejected(val reason: String) : SpeechLinkResult
}

/**
 * The pure rules behind the two network-backed sources. They never perform I/O: the Hugging Face
 * field is normalised to a [SpeechRepo] (an id or a repo URL), and the link field is classified into
 * an accepted zip or one named refusal. A refusal is a stable [SpeechReasons] code, so the UI can say
 * why — for example that the JDK cannot open `.tar.bz2` — instead of failing generically.
 */
object SpeechSourceParser {

    private const val HUGGING_FACE_HOST = "huggingface.co"
    private const val HUGGING_FACE_SHORT_HOST = "hf.co"

    private val REPO_ID = Regex("^[A-Za-z0-9][A-Za-z0-9._-]*/[A-Za-z0-9][A-Za-z0-9._-]*$")
    private val REVISION = Regex("^[A-Za-z0-9._-]{1,100}$")

    // Archive types java.util.zip cannot read (bzip2 needs a third-party library, gzip/tar are not a
    // zip). They are named so the message can be honest about what is supported instead of "invalid".
    private val UNSUPPORTED_ARCHIVE_SUFFIXES = listOf(
        ".tar.bz2", ".tbz2", ".tbz", ".tar.gz", ".tgz", ".tar.xz", ".txz",
        ".tar", ".bz2", ".gz", ".xz", ".7z", ".rar",
    )

    /**
     * Normalises the Hugging Face field. Accepted forms are `owner/name` and a repo URL on
     * `huggingface.co` (or the `hf.co` short host), optionally with `/tree/<revision>`. A URL to a
     * file, a dataset or a gated token page is refused with [SpeechReasons.SOURCE_INVALID_REPO]: the
     * field takes a repository, and the host lists its files.
     */
    fun huggingFaceRepo(input: String): SpeechRepoParse {
        val text = input.trim()
        if (text.isEmpty()) return SpeechRepoParse.Rejected(SpeechReasons.SOURCE_EMPTY)
        if (text.length > SpeechSourceLimits.MAX_URL_LENGTH) {
            return SpeechRepoParse.Rejected(SpeechReasons.SOURCE_INVALID_REPO)
        }
        if (!text.contains("://")) return parseRepoId(text)

        val uri = try {
            URI(text)
        } catch (invalid: URISyntaxException) {
            return SpeechRepoParse.Rejected(SpeechReasons.SOURCE_INVALID_REPO)
        }
        if (!uri.isAbsolute || uri.scheme?.lowercase(Locale.US) != "https") {
            return SpeechRepoParse.Rejected(SpeechReasons.SOURCE_INVALID_REPO)
        }
        if (uri.userInfo != null || (uri.port != -1 && uri.port != 443)) {
            return SpeechRepoParse.Rejected(SpeechReasons.SOURCE_INVALID_REPO)
        }
        val host = uri.host?.lowercase(Locale.US) ?: return SpeechRepoParse.Rejected(SpeechReasons.SOURCE_INVALID_REPO)
        if (host != HUGGING_FACE_HOST && host != HUGGING_FACE_SHORT_HOST) {
            return SpeechRepoParse.Rejected(SpeechReasons.SOURCE_INVALID_REPO)
        }
        val segments = uri.path.orEmpty().split('/').filter { it.isNotEmpty() }
        return when {
            segments.size == 2 -> finishRepo(segments[0] + "/" + segments[1], "main")
            segments.size == 4 && segments[2] == "tree" -> {
                val revision = segments[3]
                if (!REVISION.matches(revision)) {
                    SpeechRepoParse.Rejected(SpeechReasons.SOURCE_INVALID_REPO)
                } else {
                    finishRepo(segments[0] + "/" + segments[1], revision)
                }
            }
            else -> SpeechRepoParse.Rejected(SpeechReasons.SOURCE_INVALID_REPO)
        }
    }

    /**
     * Classifies the link field. Only an `https` `.zip` URL is accepted: the archive is the only
     * single-link container the JDK can read, and the file-set rule still has to find the Whisper
     * files inside it. A single `.onnx` or `.txt` link is refused with [SpeechReasons.SOURCE_SINGLE_FILE]
     * because one file is not a Whisper set; `.tar.bz2` is refused as unsupported rather than
     * pretending a link is malformed.
     */
    fun link(input: String): SpeechLinkResult {
        val text = input.trim()
        if (text.isEmpty()) return SpeechLinkResult.Rejected(SpeechReasons.SOURCE_EMPTY)
        if (text.length > SpeechSourceLimits.MAX_URL_LENGTH) {
            return SpeechLinkResult.Rejected(SpeechReasons.SOURCE_INVALID_URL)
        }
        val uri = try {
            URI(text)
        } catch (invalid: URISyntaxException) {
            return SpeechLinkResult.Rejected(SpeechReasons.SOURCE_INVALID_URL)
        }
        if (!uri.isAbsolute) return SpeechLinkResult.Rejected(SpeechReasons.SOURCE_INVALID_URL)
        if (uri.scheme?.lowercase(Locale.US) != "https") {
            return SpeechLinkResult.Rejected(SpeechReasons.SOURCE_UNSUPPORTED_SCHEME)
        }
        if (uri.userInfo != null || (uri.port != -1 && uri.port != 443)) {
            return SpeechLinkResult.Rejected(SpeechReasons.SOURCE_INVALID_URL)
        }
        val host = uri.host?.lowercase(Locale.US) ?: return SpeechLinkResult.Rejected(SpeechReasons.SOURCE_INVALID_URL)
        val path = uri.path.orEmpty()
        val fileName = path.substringAfterLast('/')
        if (fileName.isBlank()) return SpeechLinkResult.Rejected(SpeechReasons.SOURCE_NOT_ARCHIVE)

        val lower = fileName.lowercase(Locale.US)
        if (lower.endsWith(".zip")) {
            return SpeechLinkResult.Zip(url = text, fileName = fileName, host = host)
        }
        if (UNSUPPORTED_ARCHIVE_SUFFIXES.any { lower.endsWith(it) }) {
            return SpeechLinkResult.Rejected(SpeechReasons.SOURCE_UNSUPPORTED_ARCHIVE)
        }
        if (lower.endsWith(".onnx") || lower.endsWith(".txt")) {
            return SpeechLinkResult.Rejected(SpeechReasons.SOURCE_SINGLE_FILE)
        }
        // A Hub repo/blob page pasted into the wrong field is a common mistake: name it, so the UI can
        // point at the Hugging Face tab instead of calling a valid page an invalid URL.
        if (host == HUGGING_FACE_HOST || host == HUGGING_FACE_SHORT_HOST) {
            return SpeechLinkResult.Rejected(SpeechReasons.SOURCE_HUGGINGFACE_IN_LINK)
        }
        return SpeechLinkResult.Rejected(SpeechReasons.SOURCE_NOT_ARCHIVE)
    }

    private fun parseRepoId(text: String): SpeechRepoParse {
        if (!REPO_ID.matches(text)) return SpeechRepoParse.Rejected(SpeechReasons.SOURCE_INVALID_REPO)
        return finishRepo(text, "main")
    }

    private fun finishRepo(id: String, revision: String): SpeechRepoParse {
        if (!REPO_ID.matches(id)) return SpeechRepoParse.Rejected(SpeechReasons.SOURCE_INVALID_REPO)
        return SpeechRepoParse.Ready(SpeechRepo(id = id, revision = revision))
    }
}
