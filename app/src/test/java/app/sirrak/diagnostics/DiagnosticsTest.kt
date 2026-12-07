package app.sirrak.diagnostics

import java.io.File
import java.nio.file.Files
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.9 A-4: the report is a support artefact, so the tests are about what it *cannot* contain as much
 * as about what it does. The canary values below stand in for a prompt, a model path and a token; a
 * report that contains any of them is a privacy regression, not a formatting nit.
 */
class DiagnosticsTest {

    private val canaryPrompt = "CANARY_PROMPT_كم تكلفة هذا المشروع؟"
    private val canaryPath = "/data/user/0/app.sirrak/files/models/CANARY-owner-name.gguf"
    private val canaryToken = "CANARY_TOKEN_sk-live-do-not-leak"

    private fun tempFile(name: String = "events.log"): File =
        Files.createTempDirectory("diagnostics-test").resolve(name).toFile()

    private fun fakeFacts(): DiagnosticsFacts = DiagnosticsFacts(
        app = AppFactsDto("1.9.0", 26, "libre", "ar-IQ"),
        device = DeviceFactsDto(
            manufacturer = "Google",
            model = "sdk_gphone64_x86_64",
            device = "emu64x",
            apiLevel = 36,
            abis = listOf("x86_64"),
            totalRamMb = 4096,
            freeStorageMb = 8192,
            densityDpi = 320,
            screenWidthDp = 360,
            screenHeightDp = 640,
        ),
        power = PowerFactsDto("LIGHT", 87, true),
        engine = EngineFactsDto("llamacpp", modelSelected = true, modelQuantization = "Q4_K_M", modelSizeMb = 491),
        exits = listOf(ExitFactsDto("ANR", 1_700_000_000_000, "FOREGROUND")),
        exitsAvailable = true,
    )

    @Test
    fun `unknown codes and fields are dropped on write`() {
        val file = tempFile()
        val log = DiagnosticsLog(file, clock = { 1_000L })

        assertFalse("a content-shaped code must be refused", log.record("prompt", mapOf("text" to canaryPrompt)))
        assertEquals(0, log.size())

        assertTrue(
            log.record(
                DiagnosticsSchema.Codes.APP_START,
                mapOf("versionName" to "1.9.0", "prompt" to canaryPrompt, "path" to canaryPath),
            ),
        )
        val event = log.tail().single()
        assertEquals(setOf("versionName"), event.fields.keys)
        assertFalse(file.readText().contains("CANARY_PROMPT"))
    }

    @Test
    fun `the ring keeps the newest events and survives a reload`() {
        val file = tempFile()
        val log = DiagnosticsLog(file, clock = { 1_000L }, maxEvents = 3, maxChars = 4_096)
        repeat(5) { log.record(DiagnosticsSchema.Codes.APP_START, mapOf("versionName" to "v$it")) }

        assertEquals(3, log.size())
        val values = log.tail(10).map { it.fields["versionName"] }
        assertEquals(listOf("v2", "v3", "v4"), values)
        assertEquals(3, file.readLines().count { it.isNotBlank() })

        val reloaded = DiagnosticsLog(file, { 2_000L }, maxEvents = 3, maxChars = 4_096)
        assertEquals(values, reloaded.tail(10).map { it.fields["versionName"] })
    }

    @Test
    fun `a stored file cannot smuggle content past the whitelist`() {
        val file = tempFile()
        // Simulates a log file written by an older build or edited by hand: an allowed code with an
        // extra field, and a code that does not exist at all.
        file.writeText(
            buildString {
                append("1700000000000\tapp_start\tversionName=1.9.0\tprompt=").append(canaryPrompt)
                append('\n')
                append("1700000000001\tchat_turn\ttext=").append(canaryPrompt)
                append('\n')
                append("1700000000002\tuncaught_exception\texceptionClass=java.lang.IllegalStateException\ttopFrame=send\tpath=")
                append(canaryPath)
                append('\n')
            },
        )

        val log = DiagnosticsLog(file, clock = { 3_000L })
        val report = DiagnosticsReport.build(
            facts = fakeFacts(),
            events = log.tail(),
            reportId = "test-report",
            generatedAt = Instant.parse("2026-12-07T00:00:00Z"),
        )

        assertFalse("a prompt must never reach a report", report.contains("CANARY_PROMPT"))
        assertFalse("a model path must never reach a report", report.contains("CANARY-owner-name"))
        assertFalse("an unknown code must never reach a report", report.contains("chat_turn"))
        assertTrue(report.contains("java.lang.IllegalStateException"))
        assertTrue(report.contains("\"schemaVersion\": 1"))
    }

    @Test
    fun `the report is bounded and keeps the newest events`() {
        val file = tempFile()
        val log = DiagnosticsLog(file, clock = { 1_000L })
        repeat(DiagnosticsSchema.MAX_EVENTS + 50) {
            log.record(DiagnosticsSchema.Codes.APP_START, mapOf("versionName" to "v$it"))
        }
        val report = DiagnosticsReport.build(fakeFacts(), log.tail(), "bounded", Instant.EPOCH)

        assertTrue(report.length <= DiagnosticsSchema.MAX_REPORT_CHARS)
        assertTrue("the newest event must survive the bound", report.contains("v" + (DiagnosticsSchema.MAX_EVENTS + 49)))
        assertFalse("the oldest event must be dropped", report.contains("\"v0\""))
    }

    @Test
    fun `crash recording keeps the class and the method but not the message`() {
        val log = DiagnosticsLog(tempFile(), clock = { 1_000L })
        val service = DiagnosticsService(log, ::fakeFacts, reportId = { "crash" }, now = { Instant.EPOCH })

        service.recordCrash(IllegalStateException(canaryPrompt + " " + canaryToken))
        val report = service.buildReport()

        assertTrue(report.contains("java.lang.IllegalStateException"))
        assertTrue(report.contains("\"topFrame\": \"crash recording keeps"))
        assertFalse("an exception message can carry a prompt or token", report.contains("CANARY_PROMPT"))
        assertFalse(report.contains("CANARY_TOKEN"))
    }

    @Test
    fun `model identity is quantisation and size, never a name`() {
        val report = DiagnosticsReport.build(fakeFacts(), emptyList(), "engine", Instant.EPOCH)

        assertTrue(report.contains("\"provider\": \"llamacpp\""))
        assertTrue(report.contains("\"modelQuantization\": \"Q4_K_M\""))
        assertTrue(report.contains("\"modelSizeMb\": 491"))
        assertFalse(report.contains(".gguf"))
        assertFalse(report.contains("CANARY_TOKEN"))
    }

    @Test
    fun `exit and thermal names are stable support vocabulary`() {
        assertEquals("ANR", DiagnosticsExitReason.nameOf(6))
        assertEquals("CRASH_NATIVE", DiagnosticsExitReason.nameOf(5))
        assertEquals("FREEZER", DiagnosticsExitReason.nameOf(14))
        assertEquals("PACKAGE_STATE_CHANGE", DiagnosticsExitReason.nameOf(15))
        assertEquals("PACKAGE_UPDATED", DiagnosticsExitReason.nameOf(16))
        assertEquals("UNKNOWN", DiagnosticsExitReason.nameOf(999))
        assertEquals("FOREGROUND", DiagnosticsExitReason.importanceNameOf(100))
        assertEquals("EMPTY", DiagnosticsExitReason.importanceNameOf(500))
        assertEquals("CANT_SAVE_STATE", DiagnosticsExitReason.importanceNameOf(350))
        assertNull(DiagnosticsExitReason.importanceNameOf(123_456))
        assertEquals("EMERGENCY", DiagnosticsThermal.nameOf(5))
        assertEquals("UNAVAILABLE", DiagnosticsThermal.nameOf(99))
    }
}