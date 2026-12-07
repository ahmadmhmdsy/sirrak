package app.sirrak.diagnostics

import java.time.Instant
import java.util.UUID

/**
 * 1.9 A-4: the app-side seam for the local report. It records only whitelisted events and renders a
 * report from the current [DiagnosticsFacts]; it never sends anything itself. The UI plugin asks for
 * the text and the user decides whether to share it.
 */
internal class DiagnosticsService(
    private val log: DiagnosticsLog,
    private val facts: () -> DiagnosticsFacts,
    private val reportId: () -> String = { UUID.randomUUID().toString() },
    private val now: () -> Instant = { Instant.now() },
) {

    fun recordStart(versionName: String, versionCode: Int, flavour: String) {
        log.record(
            DiagnosticsSchema.Codes.APP_START,
            mapOf(
                "versionName" to versionName,
                "versionCode" to versionCode.toString(),
                "flavour" to flavour,
            ),
        )
    }

    /**
     * Records a crash as the exception class and the top frame's method name. Messages and stack
     * frames are deliberately not recorded: a message can carry a prompt or a path, and frames carry
     * file paths. The handler stays allocation-light because it runs on the crashing thread.
     */
    fun recordCrash(throwable: Throwable) {
        val topFrame = throwable.stackTrace.firstOrNull()?.methodName ?: "unknown"
        log.record(
            DiagnosticsSchema.Codes.UNCAUGHT_EXCEPTION,
            mapOf(
                "exceptionClass" to throwable.javaClass.name,
                "topFrame" to topFrame,
            ),
        )
    }

    fun eventCount(): Int = log.size()

    /** True when the ring is empty; the page says so instead of implying recent activity. */
    fun isEmpty(): Boolean = log.size() == 0

    fun buildReport(): String = DiagnosticsReport.build(
        facts = facts(),
        events = log.tail(),
        reportId = reportId(),
        generatedAt = now(),
    )
}
