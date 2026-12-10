package app.sirrak.core.speech

import java.util.Locale

/**
 * One file a source offers before anything is downloaded. [path] is the repo-relative path (or the zip
 * entry name), [sizeBytes] is the host's real byte count where it knows one and 0 where it does not,
 * and [sha256] is only present when the source publishes a digest the host can verify.
 */
data class SpeechRemoteFile(
    val path: String,
    val sizeBytes: Long,
    val sha256: String? = null,
) {
    /** The file name the model store imports under; a repo path or zip entry is flattened to this. */
    val fileName: String get() = path.substringAfterLast('/')
}

/**
 * One complete, installable Whisper file set the source publishes: an encoder, a decoder, the tokens
 * vocabulary and, when the source has one, a joiner. [precision] is the qualifier the file names state
 * (`int8`, `fp16`, ...) or null when they state none; the UI must show it honestly instead of
 * guessing, because [files] is the only compatibility proof.
 *
 * [rejection] is non-null when the set was detected but cannot be installed (today: a file exceeds
 * [SpeechLimits.MAX_MODEL_FILE_BYTES]). The variant stays in the list so the user sees it, with the
 * reason, instead of a list that silently hides one of the published variants.
 */
data class SpeechModelVariant(
    /** Stable within one detection: base name plus precision, lower-case. */
    val id: String,
    /** The prefix the file names share, e.g. `tiny.en`; empty when the names carry no prefix. */
    val baseName: String,
    /** The precision qualifier the file names state, lower-case; null when they state none. */
    val precision: String?,
    /** The files to import, in role order: encoder, decoder, joiner (if any), tokens. */
    val files: List<SpeechRemoteFile>,
    /** Sum of [files]' sizes; what the row shows and the install plan reports. */
    val totalBytes: Long,
    /** A stable [SpeechReasons] code when the set cannot be installed, else null. */
    val rejection: String? = null,
) {
    /** Number of files the variant would import; shown next to its size. */
    val fileCount: Int get() = files.size

    /** True when nothing about this variant prevents an install. */
    val installable: Boolean get() = rejection == null

    /** Human size label for the variant row; same formatting rule as an installed model's size. */
    val totalSizeLabel: String get() = speechSizeLabel(totalBytes)

    /** The file carrying [role], or null when the variant does not include that role. */
    fun fileFor(role: SpeechFileRole): SpeechRemoteFile? = when (role) {
        SpeechFileRole.ENCODER -> files.firstOrNull { it.isRole("encoder") }
        SpeechFileRole.DECODER -> files.firstOrNull { it.isRole("decoder") }
        SpeechFileRole.TOKENS -> files.firstOrNull { it.fileName.lowercase(Locale.US).endsWith("tokens.txt") }
    }

    private fun SpeechRemoteFile.isRole(role: String): Boolean {
        val name = fileName.lowercase(Locale.US)
        return name.contains(role) && name.endsWith(".onnx")
    }
}

/** The result of reading a file list: every detected variant, or one stable refusal. */
sealed interface SpeechVariantDetection {
    data class Detected(val variants: List<SpeechModelVariant>) : SpeechVariantDetection

    data class Rejected(val reason: String) : SpeechVariantDetection
}

/**
 * The file-set rule for a dictation model. It reads only the names the source publishes; that is the
 * honest limit of a listing, so the rule never claims compatibility from a repo title or a URL. A
 * repository may publish several precisions side by side (sherpa-onnx repos publish int8 and fp32
 * encoders/decoders with one tokens file); every complete set is returned, never one silently chosen.
 *
 * A Whisper set is: encoder + decoder + tokens, plus a joiner when the source publishes one. Missing
 * pieces are named exactly ([SpeechReasons.SOURCE_MISSING_ENCODER] and friends); a source with real
 * but mismatched pieces is [SpeechReasons.SOURCE_MIXED_PRECISION], not "missing".
 */
object SpeechWhisperSets {

    private enum class Role { ENCODER, DECODER, JOINER, TOKENS }

    private data class SetFile(
        val role: Role,
        val base: String,
        val precision: String,
        val file: SpeechRemoteFile,
    ) {
        val key: Pair<String, String> get() = base to precision
    }

    private val TOKENS_PATTERN = Regex("^(?:(.*?)[._-])?tokens\\.txt$", RegexOption.IGNORE_CASE)
    private val ENCODER_PATTERN = onnxPattern("encoder")
    private val DECODER_PATTERN = onnxPattern("decoder")
    private val JOINER_PATTERN = onnxPattern("joiner")

    /**
     * Detects every complete set in [files]. [files] is what the host listed (a Hub tree or the zip
     * entries); entries that play no role — test wavs, readmes, a VAD model — are ignored rather than
     * rejected. The result is deterministic: variants are ordered by size, then id.
     */
    fun detect(files: List<SpeechRemoteFile>): SpeechVariantDetection {
        if (files.isEmpty()) return SpeechVariantDetection.Rejected(SpeechReasons.SOURCE_EMPTY)
        if (files.size > SpeechSourceLimits.MAX_LISTED_FILES) {
            return SpeechVariantDetection.Rejected(SpeechReasons.SOURCE_TOO_LARGE)
        }

        val parsed = files.mapNotNull(::parse)
        val encoders = parsed.filter { it.role == Role.ENCODER }
        val decoders = parsed.filter { it.role == Role.DECODER }
        val joiners = parsed.filter { it.role == Role.JOINER }
        val tokens = parsed.filter { it.role == Role.TOKENS }

        if (encoders.isEmpty() && decoders.isEmpty() && tokens.isEmpty()) {
            return SpeechVariantDetection.Rejected(SpeechReasons.SOURCE_NO_WHISPER_FILES)
        }
        if (tokens.isEmpty()) return SpeechVariantDetection.Rejected(SpeechReasons.SOURCE_MISSING_TOKENS)
        if (encoders.isEmpty()) return SpeechVariantDetection.Rejected(SpeechReasons.SOURCE_MISSING_ENCODER)
        if (decoders.isEmpty()) return SpeechVariantDetection.Rejected(SpeechReasons.SOURCE_MISSING_DECODER)

        val encoderGroups = encoders.groupBy { it.key }
        val decoderGroups = decoders.groupBy { it.key }
        val joinerGroups = joiners.groupBy { it.key }
        val tokenGroups = tokens.groupBy { it.base }
        if (encoderGroups.values.any { it.size > 1 } ||
            decoderGroups.values.any { it.size > 1 } ||
            joinerGroups.values.any { it.size > 1 } ||
            tokenGroups.values.any { it.size > 1 }
        ) {
            return SpeechVariantDetection.Rejected(SpeechReasons.SOURCE_DUPLICATE_ROLE)
        }

        val pairs = encoderGroups.keys intersect decoderGroups.keys
        if (pairs.isEmpty()) {
            return SpeechVariantDetection.Rejected(SpeechReasons.SOURCE_MIXED_PRECISION)
        }

        val variants = pairs.mapNotNull { key ->
            val encoder = encoderGroups.getValue(key).single()
            val decoder = decoderGroups.getValue(key).single()
            val token = tokenGroups[key.first]?.singleOrNull() ?: tokenGroups[""]?.singleOrNull()
                ?: return@mapNotNull null
            val joiner = joinerGroups[key]?.singleOrNull()
            val ordered = listOfNotNull(encoder.file, decoder.file, joiner?.file, token.file)
            val total = ordered.sumOf { it.sizeBytes }
            val rejection = if (ordered.any { it.sizeBytes > SpeechLimits.MAX_MODEL_FILE_BYTES }) {
                SpeechReasons.SOURCE_TOO_LARGE
            } else {
                null
            }
            SpeechModelVariant(
                id = variantId(key.first, key.second),
                baseName = key.first,
                precision = key.second.ifBlank { null },
                files = ordered,
                totalBytes = total,
                rejection = rejection,
            )
        }

        if (variants.isEmpty()) {
            // Encoder and decoder pair up but no tokens file can be attributed to any variant: with
            // nothing matching by name the rule refuses to share a vocabulary across models.
            return SpeechVariantDetection.Rejected(SpeechReasons.SOURCE_AMBIGUOUS_TOKENS)
        }
        return SpeechVariantDetection.Detected(
            variants.sortedWith(compareBy({ it.totalBytes }, { it.id })),
        )
    }

    private fun parse(file: SpeechRemoteFile): SetFile? {
        val name = file.fileName
        if (name.isBlank()) return null
        val tokenMatch = TOKENS_PATTERN.matchEntire(name)
        if (tokenMatch != null) {
            return SetFile(Role.TOKENS, baseOf(tokenMatch.groupValues[1]), "", file)
        }
        val roles = listOf(
            Role.ENCODER to ENCODER_PATTERN,
            Role.DECODER to DECODER_PATTERN,
            Role.JOINER to JOINER_PATTERN,
        )
        for ((role, pattern) in roles) {
            val match = pattern.matchEntire(name) ?: continue
            return SetFile(
                role = role,
                base = baseOf(match.groupValues[1]),
                precision = match.groupValues[2].lowercase(Locale.US).takeIf { it.isNotBlank() } ?: "",
                file = file,
            )
        }
        return null
    }

    /** The base name in a role file's name, lower-cased; separators that only join the two parts go. */
    private fun baseOf(raw: String): String =
        raw.trim().trimEnd('.', '-', '_').lowercase(Locale.US)

    private fun variantId(base: String, precision: String): String {
        val name = base.ifBlank { "whisper" }
        return name + "-" + precision.ifBlank { "default" }
    }

    private fun onnxPattern(role: String): Regex =
        Regex("^(?:(.*?)[._-])?$role(?:[._-]([A-Za-z0-9_]+))?\\.onnx$", RegexOption.IGNORE_CASE)
}

/** Size formatting shared by a variant row and an installed model row; one rule, one label. */
internal fun speechSizeLabel(bytes: Long): String {
    val mib = bytes / (1024.0 * 1024.0)
    return if (mib >= 1024.0) {
        String.format(Locale.US, "%.1f GiB", mib / 1024.0)
    } else {
        String.format(Locale.US, "%.1f MiB", mib)
    }
}
