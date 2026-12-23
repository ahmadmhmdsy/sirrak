package app.sirrak.diagnostics

import app.sirrak.storage.AtomicFiles
import java.io.File

/**
 * 1.9 A-4: the whitelist and bounds of the local diagnostics ring (docs/59 §5 A-4).
 *
 * The ring is deliberately not a log sink: only the codes below exist, and a code's event may carry
 * only the fields named here. Anything else is dropped on write *and* on read, so a file produced by
 * an older build, hand-edited, or containing a prompt/path/token can never reach a report.
 */
internal object DiagnosticsSchema {

    /** Bumped only when a reader would have to interpret old reports differently. */
    const val VERSION: Int = 1

    const val MAX_FIELD_CHARS: Int = 160
    const val MAX_EVENTS: Int = 200
    const val MAX_LOG_CHARS: Int = 32_000
    const val MAX_REPORT_CHARS: Int = 64_000

    object Codes {
        const val APP_START = "app_start"
        const val PROCESS_EXIT = "process_exit"
        const val UNCAUGHT_EXCEPTION = "uncaught_exception"
        const val SAVE_FAILED = "save_failed"
        const val ENGINE_EXIT = "engine_exit"
    }

    /** The complete event vocabulary: code to the exact fields it may carry. */
    val EVENT_FIELDS: Map<String, Set<String>> = mapOf(
        Codes.APP_START to setOf("versionName", "versionCode", "flavour"),
        Codes.PROCESS_EXIT to setOf("reason", "timestampMs", "importance"),
        Codes.UNCAUGHT_EXCEPTION to setOf("exceptionClass", "topFrame"),
        Codes.SAVE_FAILED to setOf("store", "exceptionClass"),
        Codes.ENGINE_EXIT to setOf("reason"),
    )

    fun isAllowed(code: String): Boolean = EVENT_FIELDS.containsKey(code)
}

/** One bounded ring entry; [fields] only ever holds keys allowed for [code]. */
internal data class DiagnosticsEvent(
    val timestampMs: Long,
    val code: String,
    val fields: Map<String, String> = emptyMap(),
)

/**
 * A bounded, append-only ring persisted as one small text file. [record] is safe to call from a crash
 * handler: it never throws and never accepts content.
 *
 * Plain-text encoding keeps the report path free of a serializer on the crash path; the report itself
 * is built from the parsed, re-sanitised entries, never from the raw file.
 */
internal class DiagnosticsLog(
    private val file: File,
    private val clock: () -> Long = System::currentTimeMillis,
    private val maxEvents: Int = DiagnosticsSchema.MAX_EVENTS,
    private val maxChars: Int = DiagnosticsSchema.MAX_LOG_CHARS,
) {

    private val lock = Any()
    private val files = AtomicFiles(sync = false)
    private val events = ArrayList<DiagnosticsEvent>()

    init {
        runCatching { load() }
    }

    /** Records one whitelisted event; false when the code is unknown (nothing is written). */
    fun record(code: String, fields: Map<String, String> = emptyMap()): Boolean = synchronized(lock) {
        val allowed = DiagnosticsSchema.EVENT_FIELDS[code] ?: return false
        val clean = LinkedHashMap<String, String>()
        for ((key, value) in fields) {
            if (key !in allowed) continue
            val sanitized = sanitizeValue(value)
            if (sanitized.isNotEmpty()) clean[key] = sanitized
        }
        events += DiagnosticsEvent(clock(), code, clean)
        trim()
        persist()
        true
    }

    /** A store write failed: which store and what kind of error, never a file name or a message. */
    fun recordSaveFailure(store: String, error: Exception) {
        record(
            DiagnosticsSchema.Codes.SAVE_FAILED,
            mapOf("store" to store, "exceptionClass" to error.javaClass.name),
        )
    }

    /** The engine guard's one reason per evaluated crash marker: a reason code, never a model or a prompt. */
    fun recordEngineExit(reason: String) {
        record(DiagnosticsSchema.Codes.ENGINE_EXIT, mapOf("reason" to reason))
    }

    /** The newest [limit] events, oldest first. */
    fun tail(limit: Int = maxEvents): List<DiagnosticsEvent> = synchronized(lock) {
        val from = (events.size - limit).coerceAtLeast(0)
        events.subList(from, events.size).toList()
    }

    fun size(): Int = synchronized(lock) { events.size }

    private fun load() {
        if (!file.isFile) return
        val parsed = ArrayList<DiagnosticsEvent>()
        file.forEachLine { line ->
            val event = parseLine(line) ?: return@forEachLine
            parsed += event
        }
        events.clear()
        events += parsed
        trim()
    }

    /** Parses one stored line through the same whitelist as writes; anything else is dropped. */
    private fun parseLine(line: String): DiagnosticsEvent? {
        if (line.isBlank()) return null
        val parts = line.split('\t')
        if (parts.size < 2) return null
        val timestamp = parts[0].toLongOrNull() ?: return null
        val code = parts[1]
        val allowed = DiagnosticsSchema.EVENT_FIELDS[code] ?: return null
        val fields = LinkedHashMap<String, String>()
        for (part in parts.drop(2)) {
            val separator = part.indexOf('=')
            if (separator <= 0) continue
            val key = part.substring(0, separator)
            if (key !in allowed) continue
            val value = sanitizeValue(part.substring(separator + 1))
            if (value.isNotEmpty()) fields[key] = value
        }
        return DiagnosticsEvent(timestamp, code, fields)
    }

    private fun trim() {
        while (events.size > maxEvents) events.removeAt(0)
        while (events.size > 1 && encodedChars() > maxChars) events.removeAt(0)
    }

    private fun encodedChars(): Long = events.sumOf { encodedLine(it).length.toLong() + 1 }

    private fun persist() {
        runCatching {
            files.write(file, events.joinToString(separator = "\n", postfix = "\n") { encodedLine(it) })
        }
    }

    private fun encodedLine(event: DiagnosticsEvent): String = buildString {
        append(event.timestampMs)
        append('\t')
        append(event.code)
        for ((key, value) in event.fields) {
            append('\t')
            append(key)
            append('=')
            append(value)
        }
    }

    private fun sanitizeValue(raw: String): String = raw
        .replace('\t', ' ')
        .replace('\n', ' ')
        .replace('\r', ' ')
        .trim()
        .take(DiagnosticsSchema.MAX_FIELD_CHARS)
}
