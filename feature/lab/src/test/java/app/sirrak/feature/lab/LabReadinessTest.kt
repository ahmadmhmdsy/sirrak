package app.sirrak.feature.lab

import app.sirrak.core.design.PillTone
import app.sirrak.core.lab.LabAudioAvailability
import app.sirrak.core.lab.LabAudioFailure
import app.sirrak.core.lab.LabDraft
import app.sirrak.core.lab.LabDraftKind
import app.sirrak.core.lab.LabDraftStatus
import app.sirrak.core.lab.LabOcrFailure
import app.sirrak.core.lab.LabOcrPackageFailure
import app.sirrak.core.lab.LabOcrPackageState
import app.sirrak.core.lab.LabTasks
import app.sirrak.core.lab.LabTextFailure
import app.sirrak.core.lab.LabTextTask
import app.sirrak.core.runtime.EngineCallPhase
import app.sirrak.core.runtime.EngineHold
import app.sirrak.core.runtime.EngineHoldCause
import app.sirrak.core.runtime.EngineStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * F-5 / F-6 / UI-8 / UI-9 / P2-03..P2-07 / V-12 / V-14, Lab side. No Compose host exists in this
 * module, so the decisions are pure helpers in LabTaskState.kt and this class pins the state
 * mapping, the one-announcement-per-change rule, the failure-id copy, the sample and draft copy,
 * and the wiring guards that the screens actually use them.
 */
class LabReadinessTest {

    private val hold = EngineHold(
        modelKey = "model-key",
        modelName = "Test model",
        cause = EngineHoldCause.NATIVE_CRASH,
        phase = EngineCallPhase.ANSWERING,
    )
    private val engineStates = listOf<EngineStatus>(
        EngineStatus.Unloaded,
        EngineStatus.Loading("Test model"),
        EngineStatus.Ready("Test model"),
        EngineStatus.Failed("reason"),
        EngineStatus.OnHold(hold),
    )
    private val textTasks = listOf(LabTasks.TASHKEEL_ID, LabTasks.TRANSLATE_EN_AR_ID)

    // ---- UI-8: readiness mapping -------------------------------------------------------------

    @Test
    fun `ocr is ready in every engine and audio state`() {
        for (engine in engineStates) {
            for (audio in listOf(LabAudioAvailability.Ready, LabAudioAvailability.MissingModel, LabAudioAvailability.MissingEngine)) {
                assertEquals(
                    "OCR uses the bundled engine, so nothing external can gate it",
                    LabReadiness.READY,
                    LabReadinessRules.of(LabTasks.OCR_ID, engine, audio),
                )
            }
        }
    }

    @Test
    fun `audio maps its three availability states to ready, needs model and needs engine`() {
        for (engine in engineStates) {
            assertEquals(LabReadiness.READY, LabReadinessRules.of(LabTasks.AUDIO_TRANSCRIBE_ID, engine, LabAudioAvailability.Ready))
            assertEquals(LabReadiness.NEEDS_MODEL, LabReadinessRules.of(LabTasks.AUDIO_TRANSCRIBE_ID, engine, LabAudioAvailability.MissingModel))
            assertEquals(LabReadiness.NEEDS_ENGINE, LabReadinessRules.of(LabTasks.AUDIO_TRANSCRIBE_ID, engine, LabAudioAvailability.MissingEngine))
        }
    }

    @Test
    fun `text tasks show ready, loading, failed and needs model from the engine state`() {
        val audio = LabAudioAvailability.Ready
        for (taskId in textTasks) {
            assertEquals(taskId, LabReadiness.READY, LabReadinessRules.of(taskId, EngineStatus.Ready("m"), audio))
            assertEquals(taskId, LabReadiness.LOADING, LabReadinessRules.of(taskId, EngineStatus.Loading("m"), audio))
            assertEquals(taskId, LabReadiness.FAILED, LabReadinessRules.of(taskId, EngineStatus.Failed("why"), audio))
            assertEquals("an on-hold model is not ready, so the row says it could not load", LabReadiness.FAILED, LabReadinessRules.of(taskId, EngineStatus.OnHold(hold), audio))
            assertEquals(taskId, LabReadiness.NEEDS_MODEL, LabReadinessRules.of(taskId, EngineStatus.Unloaded, audio))
        }
    }

    @Test
    fun `the five readiness states keep their exact labels and tones`() {
        assertEquals(R.string.lab_ready, LabReadiness.READY.labelRes)
        assertEquals(PillTone.OK, LabReadiness.READY.tone)
        assertEquals(R.string.lab_loading, LabReadiness.LOADING.labelRes)
        assertEquals(PillTone.NEUTRAL, LabReadiness.LOADING.tone)
        assertEquals(R.string.lab_load_failed, LabReadiness.FAILED.labelRes)
        assertEquals(PillTone.BLOCK, LabReadiness.FAILED.tone)
        assertEquals(R.string.lab_needs_model, LabReadiness.NEEDS_MODEL.labelRes)
        assertEquals(PillTone.WARN, LabReadiness.NEEDS_MODEL.tone)
        assertEquals(R.string.lab_needs_engine, LabReadiness.NEEDS_ENGINE.labelRes)
        assertEquals(PillTone.WARN, LabReadiness.NEEDS_ENGINE.tone)
        assertEquals(5, LabReadiness.entries.size)
    }

    // ---- UI-8 / P2-04: one announcement per change -------------------------------------------

    @Test
    fun `the first readiness snapshot is silent and an unchanged state never re-announces`() {
        val first = mapOf(LabTasks.OCR_ID to LabReadiness.READY, LabTasks.TASHKEEL_ID to LabReadiness.NEEDS_MODEL)
        assertEquals(
            "opening the screen is not a change",
            emptyList<String>(),
            LabReadinessRules.announcements(emptyMap(), first, { it }, { it.name }),
        )
        assertEquals(
            "the same state must not speak again",
            emptyList<String>(),
            LabReadinessRules.announcements(first, first, { it }, { it.name }),
        )
    }

    @Test
    fun `a changed readiness announces the task title and the new state once`() {
        val previous = mapOf(
            LabTasks.OCR_ID to LabReadiness.READY,
            LabTasks.TASHKEEL_ID to LabReadiness.NEEDS_MODEL,
            LabTasks.TRANSLATE_EN_AR_ID to LabReadiness.NEEDS_MODEL,
        )
        val current = mapOf(
            LabTasks.OCR_ID to LabReadiness.READY,
            LabTasks.TASHKEEL_ID to LabReadiness.LOADING,
            LabTasks.TRANSLATE_EN_AR_ID to LabReadiness.NEEDS_MODEL,
        )
        val announced = LabReadinessRules.announcements(
            previous,
            current,
            title = { id -> "title:" + id },
            state = { readiness -> "state:" + readiness.name },
        )
        assertEquals(listOf("title:" + LabTasks.TASHKEEL_ID + ": state:LOADING"), announced)
    }

    @Test
    fun `each changed row of a multi-row change is announced exactly once`() {
        val previous = mapOf(
            LabTasks.TASHKEEL_ID to LabReadiness.LOADING,
            LabTasks.TRANSLATE_EN_AR_ID to LabReadiness.LOADING,
            LabTasks.OCR_ID to LabReadiness.READY,
        )
        val current = mapOf(
            LabTasks.TASHKEEL_ID to LabReadiness.FAILED,
            LabTasks.TRANSLATE_EN_AR_ID to LabReadiness.READY,
            LabTasks.OCR_ID to LabReadiness.READY,
        )
        val announced = LabReadinessRules.announcements(previous, current, { it }, { it.name })
        assertEquals(listOf(LabTasks.TASHKEEL_ID + ": FAILED", LabTasks.TRANSLATE_EN_AR_ID + ": READY"), announced)
        assertEquals("no duplicate announcement for one change", announced.size, announced.toSet().size)
    }

    // ---- P2-05: text page gate copy -----------------------------------------------------------

    @Test
    fun `the text gate names the real engine state instead of calling everything no model`() {
        assertNull(LabTextGate.message(EngineStatus.Ready("m")))
        assertEquals(R.string.lab_text_needs_model, LabTextGate.message(EngineStatus.Unloaded))
        assertEquals(R.string.lab_text_engine_loading, LabTextGate.message(EngineStatus.Loading("m")))
        assertEquals(R.string.lab_text_engine_failed, LabTextGate.message(EngineStatus.Failed("why")))
        assertEquals(R.string.lab_text_engine_failed, LabTextGate.message(EngineStatus.OnHold(hold)))

        assertFalse("waiting or running gives the reader nothing to do in the Library", LabTextGate.offersLibrary(EngineStatus.Ready("m")))
        assertFalse(LabTextGate.offersLibrary(EngineStatus.Loading("m")))
        assertTrue(LabTextGate.offersLibrary(EngineStatus.Unloaded))
        assertTrue(LabTextGate.offersLibrary(EngineStatus.Failed("why")))
        assertTrue(LabTextGate.offersLibrary(EngineStatus.OnHold(hold)))
        assertEquals(
            "every gate state has one unique message resource",
            3,
            setOf(
                LabTextGate.message(EngineStatus.Unloaded),
                LabTextGate.message(EngineStatus.Loading("m")),
                LabTextGate.message(EngineStatus.Failed("why")),
            ).size,
        )
    }

    // ---- F-5 / P2-I-5: a failed draft names its reason -----------------------------------------

    @Test
    fun `every ocr failure id maps to its own sentence and the shared engine id reads as ocr`() {
        assertEquals(R.string.lab_ocr_error_model, LabFailureCopy.message(LabOcrFailure.MODEL_MISSING.id, LabDraftKind.OCR))
        assertEquals(R.string.lab_ocr_error_image, LabFailureCopy.message(LabOcrFailure.IMAGE_UNREADABLE.id, LabDraftKind.OCR))
        assertEquals(R.string.lab_ocr_error_memory, LabFailureCopy.message(LabOcrFailure.OUT_OF_MEMORY.id, LabDraftKind.OCR))
        assertEquals(R.string.lab_ocr_error_engine, LabFailureCopy.message(LabOcrFailure.ENGINE_FAILED.id, LabDraftKind.OCR))
        assertEquals(R.string.lab_draft_failed, LabFailureCopy.message("no-such-failure", LabDraftKind.OCR))
        assertEquals(R.string.lab_draft_failed, LabFailureCopy.message(null, LabDraftKind.OCR))
        assertEquals("an audio id on an OCR draft is not guessed", R.string.lab_draft_failed, LabFailureCopy.message(LabAudioFailure.TOO_LONG.id, LabDraftKind.OCR))
    }

    @Test
    fun `every audio failure id maps to its own sentence`() {
        val expected = mapOf(
            LabAudioFailure.UNSUPPORTED to R.string.lab_audio_error_unsupported,
            LabAudioFailure.TOO_LONG to R.string.lab_audio_error_too_long,
            LabAudioFailure.TOO_LARGE to R.string.lab_audio_error_too_large,
            LabAudioFailure.DECODE_FAILED to R.string.lab_audio_error_decode,
            LabAudioFailure.NO_SPEECH to R.string.lab_audio_error_no_speech,
            LabAudioFailure.FAILED to R.string.lab_audio_error_failed,
            LabAudioFailure.CANCELLED to R.string.lab_audio_cancelled,
        )
        assertEquals(LabAudioFailure.entries.size, expected.size)
        for ((failure, res) in expected) {
            assertEquals(failure.name, res, LabFailureCopy.message(failure.id, LabDraftKind.AUDIO))
        }
        assertEquals("one sentence per audio failure", expected.size, expected.values.toSet().size)
        assertEquals(R.string.lab_draft_failed, LabFailureCopy.message("no-such-failure", LabDraftKind.AUDIO))
        assertEquals(R.string.lab_draft_failed, LabFailureCopy.message(null, LabDraftKind.AUDIO))
    }

    @Test
    fun `every text failure id maps to its own sentence for both text tasks`() {
        val expected = mapOf(
            LabTextFailure.EMPTY_INPUT to R.string.lab_text_failure_empty_input,
            LabTextFailure.INPUT_TOO_LONG to R.string.lab_text_failure_too_long,
            LabTextFailure.MODEL_NOT_READY to R.string.lab_text_failure_model_not_ready,
            LabTextFailure.NO_OUTPUT to R.string.lab_text_failure_no_output,
            LabTextFailure.ENGINE_FAILED to R.string.lab_text_failure_engine,
        )
        assertEquals(LabTextFailure.entries.size, expected.size)
        for (kind in listOf(LabDraftKind.TASHKEEL, LabDraftKind.TRANSLATION)) {
            for ((failure, res) in expected) {
                assertEquals(kind.name + "/" + failure.name, res, LabFailureCopy.message(failure.id, kind))
            }
            assertEquals(R.string.lab_draft_failed, LabFailureCopy.message("no-such-failure", kind))
            assertEquals(R.string.lab_draft_failed, LabFailureCopy.message(null, kind))
        }
    }

    @Test
    fun `the shared engine_failed id reads as the text failure on a text draft, not the ocr sentence`() {
        assertEquals("engine_failed", LabOcrFailure.ENGINE_FAILED.id)
        assertEquals("engine_failed", LabTextFailure.ENGINE_FAILED.id)
        assertEquals(
            "the kind chooses the sentence when two enums share an id",
            R.string.lab_text_failure_engine,
            LabFailureCopy.message("engine_failed", LabDraftKind.TASHKEEL),
        )
        assertEquals(R.string.lab_text_failure_engine, LabFailureCopy.message("engine_failed", LabDraftKind.TRANSLATION))
        assertEquals(R.string.lab_ocr_error_engine, LabFailureCopy.message("engine_failed", LabDraftKind.OCR))
        assertNotEquals(
            "a text run must never print the OCR image error",
            LabFailureCopy.message("engine_failed", LabDraftKind.OCR),
            LabFailureCopy.message("engine_failed", LabDraftKind.TASHKEEL),
        )
    }

    @Test
    fun `every real failure id has a distinct non-generic sentence inside its kind`() {
        val generic = R.string.lab_draft_failed
        val mapped = buildList {
            LabOcrFailure.entries.forEach { add(LabFailureCopy.message(it.id, LabDraftKind.OCR)) }
            LabAudioFailure.entries.forEach { add(LabFailureCopy.message(it.id, LabDraftKind.AUDIO)) }
            LabTextFailure.entries.forEach { add(LabFailureCopy.message(it.id, LabDraftKind.TASHKEEL)) }
        }
        assertTrue("no real failure may fall back to the generic line", mapped.none { it == generic })
        assertEquals("the generic line is only for unknown ids", generic, LabFailureCopy.message("unknown", LabDraftKind.TASHKEEL))
        assertEquals("a duplicate id must not reuse the same copy", mapped.size, mapped.toSet().size)
    }

    // ---- P2-I-6: draft source label and value --------------------------------------------------

    @Test
    fun `a text draft keeps its whole text and is labelled as text, an audio draft shows the file name`() {
        assertEquals(R.string.lab_draft_source_text, LabDraftSourceCopy.labelRes(LabDraftKind.TASHKEEL))
        assertEquals(R.string.lab_draft_source_text, LabDraftSourceCopy.labelRes(LabDraftKind.TRANSLATION))
        assertEquals(R.string.lab_draft_source, LabDraftSourceCopy.labelRes(LabDraftKind.AUDIO))

        val slashed = draft(LabDraftKind.TASHKEEL, source = "  sentence with / a slash و عربي  ")
        assertEquals("a text source is never split at a slash", "sentence with / a slash و عربي", LabDraftSourceCopy.value(slashed))
        assertEquals("sentence with / a slash و عربي", LabDraftSourceCopy.value(draft(LabDraftKind.TRANSLATION, source = "sentence with / a slash و عربي")))
        assertNull(LabDraftSourceCopy.value(draft(LabDraftKind.TASHKEEL, source = "   ")))

        val audio = draft(LabDraftKind.AUDIO, source = "content://media/external/audio/media/lecture.mp3")
        assertEquals("lecture.mp3", LabDraftSourceCopy.value(audio))
        assertNull(LabDraftSourceCopy.value(draft(LabDraftKind.AUDIO, source = null)))
        assertNull("an OCR image is never kept as a source row", LabDraftSourceCopy.value(draft(LabDraftKind.OCR, source = "content://image/1")))
    }

    @Test
    fun `a draft status change announces once and the first state is silent`() {
        assertNull(draftStatusAnnouncement(null, LabDraftStatus.RUNNING, "تشكيل", "قيد التشغيل"))
        assertNull(draftStatusAnnouncement(LabDraftStatus.RUNNING, LabDraftStatus.RUNNING, "تشكيل", "قيد التشغيل"))
        assertEquals(
            "تشكيل: فشل",
            draftStatusAnnouncement(LabDraftStatus.RUNNING, LabDraftStatus.FAILED, "تشكيل", "فشل"),
        )
        assertEquals(
            "تشكيل: تم",
            draftStatusAnnouncement(LabDraftStatus.INTERRUPTED, LabDraftStatus.DONE, "تشكيل", "تم"),
        )
    }

    // ---- V-14: sample line and clipboard shortcut ----------------------------------------------

    @Test
    fun `each text task has its own sample and the tashkeel sample is unvocalised`() {
        assertEquals(R.string.lab_text_sample_tashkeel, LabTextSample.sampleRes(LabTextTask.TASHKEEL))
        assertEquals(R.string.lab_text_sample_translate, LabTextSample.sampleRes(LabTextTask.TRANSLATE_EN_AR))
        assertNotEquals(LabTextSample.sampleRes(LabTextTask.TASHKEEL), LabTextSample.sampleRes(LabTextTask.TRANSLATE_EN_AR))

        val tashkeel = labString("values/strings.xml", "lab_text_sample_tashkeel")
        val translate = labString("values/strings.xml", "lab_text_sample_translate")
        val diacritics = ('ً'..'ْ') + 'ٰ'
        assertTrue("the tashkeel sample is Arabic", tashkeel.any { it in '؀'..'ۿ' })
        assertTrue(
            "the tashkeel sample must be unvocalised so the task has something to add: " + tashkeel,
            tashkeel.none { it in diacritics },
        )
        assertTrue("the translation sample is English", translate.isNotBlank() && translate.all { it.code < 0x600 })
        assertEquals(translate, labString("values-en/strings.xml", "lab_text_sample_translate"))
        assertEquals(tashkeel, labString("values-en/strings.xml", "lab_text_sample_tashkeel"))
    }

    @Test
    fun `the sample and paste actions have copy and the empty clipboard has its own notice`() {
        for (name in listOf("lab_text_sample_action", "lab_text_paste_action", "lab_text_paste_empty")) {
            assertTrue("missing Arabic " + name, labString("values/strings.xml", name).isNotBlank())
            assertTrue("missing English " + name, labString("values-en/strings.xml", name).isNotBlank())
        }
        assertNotEquals(labString("values/strings.xml", "lab_text_sample_action"), labString("values/strings.xml", "lab_text_paste_action"))
        assertEquals("جرّب نصًا", labString("values/strings.xml", "lab_text_sample_action"))
        assertEquals("Try a sample", labString("values-en/strings.xml", "lab_text_sample_action"))
        assertEquals("لصق", labString("values/strings.xml", "lab_text_paste_action"))
        assertEquals("Paste", labString("values-en/strings.xml", "lab_text_paste_action"))
    }

    // ---- V-12: one page-body top rhythm --------------------------------------------------------

    @Test
    fun `the lab page rhythm is the settings rhythm, ten dp under the hairline`() {
        assertEquals(10f, LabPageRhythm.top.value, 0f)
        assertEquals(20f, LabPageRhythm.horizontal.value, 0f)
        assertEquals(14f, LabPageRhythm.bottom.value, 0f)
        // SettingsPageScaffold opens with 4 dp and the first settings block adds 6 dp vertically.
        val settings = repoFile("core/design/src/main/java/app/sirrak/core/design/Page.kt").readText()
        val settingsPage = repoFile("feature/settings/src/main/java/app/sirrak/feature/settings/SettingsScreen.kt").readText()
        assertTrue("SettingsPageScaffold's top padding moved", settings.contains(".padding(top = 4.dp)"))
        assertTrue("the settings body rhythm moved", settingsPage.contains(".padding(horizontal = 20.dp, vertical = 6.dp)"))
        for (screen in listOf("LabOcrScreen.kt", "LabTextScreen.kt", "LabAudioScreen.kt")) {
            val source = repoFile("feature/lab/src/main/java/app/sirrak/feature/lab/" + screen).readText()
            assertTrue(screen + " must use the shared page rhythm", source.contains("top = LabPageRhythm.top"))
            assertTrue(screen + " must use the shared horizontal rhythm", source.contains("start = LabPageRhythm.horizontal"))
            assertFalse(screen + " must not keep the old 18 dp top", source.contains("vertical = 18.dp"))
        }
    }

    // ---- copy: UI-8, UI-9, P2-03, P2-05 --------------------------------------------------------

    @Test
    fun `the ui-8 pill words match the spec in both languages`() {
        assertEquals("جاهز", labString("values/strings.xml", "lab_ready"))
        assertEquals("Ready", labString("values-en/strings.xml", "lab_ready"))
        assertEquals("يُحمَّل…", labString("values/strings.xml", "lab_loading"))
        assertEquals("Loading…", labString("values-en/strings.xml", "lab_loading"))
        assertEquals("تعذّر التحميل", labString("values/strings.xml", "lab_load_failed"))
        assertEquals("Couldn't load", labString("values-en/strings.xml", "lab_load_failed"))
        assertEquals("يحتاج نموذجًا", labString("values/strings.xml", "lab_needs_model"))
        assertEquals("Needs a model", labString("values-en/strings.xml", "lab_needs_model"))
        assertEquals("يحتاج محركًا", labString("values/strings.xml", "lab_needs_engine"))
        assertEquals("Needs an engine", labString("values-en/strings.xml", "lab_needs_engine"))
    }

    @Test
    fun `the ui-9 draft limit notice and the p2-03 result label match the spec`() {
        assertEquals("نحتفظ بآخر 20 عملًا. العمل التالي يحذف الأقدم.", labString("values/strings.xml", "lab_drafts_limit"))
        assertEquals("We keep the last 20 items. The next one removes the oldest.", labString("values-en/strings.xml", "lab_drafts_limit"))
        assertEquals("النص", labString("values/strings.xml", "lab_result_label"))
        assertEquals("Text", labString("values-en/strings.xml", "lab_result_label"))
        val hintArabic = labString("values/strings.xml", "lab_result_hint")
        val hintEnglish = labString("values-en/strings.xml", "lab_result_hint")
        assertTrue("the instruction stays as supporting text, not the field label", hintArabic.isNotBlank() && hintArabic != "النص")
        assertTrue(hintEnglish.isNotBlank() && hintEnglish != "Text")
    }

    @Test
    fun `the p2-05 gate copy sends the reader to the library and back to the task, never to a dead end`() {
        val arabic = labString("values/strings.xml", "lab_text_needs_model")
        val english = labString("values-en/strings.xml", "lab_text_needs_model")
        assertTrue("Arabic copy must name the Library", arabic.contains("المكتبة"))
        assertTrue("Arabic copy must say to reopen the task from the Lab", arabic.contains("ثم افتح المهمة من المختبر"))
        assertFalse("Arabic copy must not say 'come back here'", arabic.contains("عد إلى هنا"))
        assertTrue("English copy must name the Library", english.contains("Library"))
        assertTrue("English copy must say to open the task from the Lab", english.contains("then open the task from the Lab"))
        assertFalse("English copy must not say 'come back here'", english.contains("come back here"))
        for (name in listOf("lab_text_engine_loading", "lab_text_engine_failed")) {
            assertTrue(name + " Arabic", labString("values/strings.xml", name).isNotBlank())
            assertTrue(name + " English", labString("values-en/strings.xml", name).isNotBlank())
        }
    }

    @Test
    fun `the lab copy carries no arabic-indic digits and keeps numbers formatted by sirrak-format`() {
        for (path in listOf("values/strings.xml", "values-en/strings.xml")) {
            val text = repoFile("feature/lab/src/main/res/" + path).readText()
            val arabicIndic = text.filter { it in '٠'..'٩' || it in '۰'..'۹' }
            assertEquals("Arabic-Indic digits leaked into " + path, "", arabicIndic)
        }
        for (name in listOf(
            "lab_task_audio_limits", "lab_audio_limits", "lab_task_tashkeel_limits",
            "lab_task_translate_limits", "lab_text_counter", "lab_ocr_engine_downloading",
        )) {
            assertTrue(name + " must take a formatted string, not an int", labString("values/strings.xml", name).contains("%1\$s"))
            assertTrue(name + " (EN) must take a formatted string, not an int", labString("values-en/strings.xml", name).contains("%1\$s"))
        }
    }

    // ---- wiring guards -------------------------------------------------------------------------

    @Test
    fun `the lab list renders the five-state pill, the limit notice and silent draft pills`() {
        val screen = repoSource("LabScreen.kt")
        assertTrue(screen.contains("LabReadinessRules.of("))
        assertTrue(screen.contains("LabReadinessPill("))
        assertTrue(screen.contains("LabReadinessRules.announcements("))
        assertTrue(screen.contains("LabDraftRules.showsLimitNotice(drafts)"))
        assertTrue(screen.contains("LabNotice("))
        assertTrue(screen.contains("LabStatusPill("))
        val pillCalls = Regex("StatusPill\\(").findAll(screen).count()
        val silentPillCalls = Regex("LabStatusPill\\(").findAll(screen).count()
        assertEquals("every pill on the Lab list must be the silent LabStatusPill", pillCalls, silentPillCalls)
        assertTrue("the silent pill must actually be rendered", silentPillCalls > 0)
        assertTrue("draft status changes announce once", screen.contains("draftStatusAnnouncement("))
        assertTrue("P2-04: the recent-work title is a heading", screen.contains("headingSemantics()"))
        assertTrue("P2-04: the draft source is bidi-isolated", screen.contains("bidiIsolated(value)"))
        val plugin = repoSource("LabPlugin.kt")
        assertTrue(plugin.contains("engineStatus = engineStatus"))
        assertTrue(plugin.contains("audioAvailability = audio.availability()"))
    }

    @Test
    fun `the lab inputs no longer force rtl and the result field uses label plus supporting text`() {
        for (screen in listOf("LabTextScreen.kt", "LabResultField.kt", "LabOcrScreen.kt", "LabAudioScreen.kt")) {
            val source = repoSource(screen)
            assertFalse(screen + " still forces a layout direction", source.contains("LocalLayoutDirection"))
            assertFalse(screen + " still provides Rtl", source.contains("provides Rtl"))
        }
        val result = repoSource("LabResultField.kt")
        assertTrue(result.contains("label = { Text(stringResource(R.string.lab_result_label)) }"))
        assertTrue(result.contains("supportingText = { Text(stringResource(R.string.lab_result_hint)) }"))
        assertTrue("the result follows its content direction", result.contains("TextDirection.Content"))
        val text = repoSource("LabTextScreen.kt")
        assertTrue("V-14 sample action", text.contains("R.string.lab_text_sample_action"))
        assertTrue("V-14 paste action", text.contains("R.string.lab_text_paste_action"))
        assertTrue("actions share a FlowRow", text.contains("FlowRow("))
        assertTrue("P2-05 gate states", text.contains("LabTextGate.message(engineStatus)"))
        assertTrue("samples come from the sample helper", text.contains("LabTextSample.sampleRes("))
    }

    @Test
    fun `the draft dialog names the failed reason and shortens an audio source without splitting text`() {
        val screen = repoSource("LabScreen.kt")
        assertTrue(screen.contains("LabFailureCopy.message(draft.failureId, draft.kind)"))
        assertTrue(screen.contains("LabDraftSourceCopy.labelRes("))
        assertTrue(screen.contains("LabDraftSourceCopy.value("))
        val audio = repoSource("LabAudioScreen.kt")
        assertTrue("V-14 audio attach effect", audio.contains("displayNameOf("))
        assertTrue("audio limits use formatted counts", audio.contains("SirrakFormat.count("))
        val ocr = repoSource("LabOcrScreen.kt")
        assertTrue("P2-I-3 remove confirmation", ocr.contains("lab_ocr_engine_remove_title"))
        assertTrue("P2-07 sizes use the decimal formatter", ocr.contains("SirrakFormat.megabytes("))
        assertTrue("P2-07 download percent uses the formatter", ocr.contains("SirrakFormat.percent("))
    }

    @Test
    fun `the task pages reattach through the shared rule`() {
        for (screen in listOf("LabTextScreen.kt", "LabOcrScreen.kt", "LabAudioScreen.kt")) {
            assertTrue(screen + " must reattach through LabAttachRules", repoSource(screen).contains("LabAttachRules.attach("))
        }
    }

    @Test
    fun `p2-i-10 the verifying state cancels and removing an installed engine asks first with its size`() {
        val ocr = repoSource("LabOcrScreen.kt")
        assertTrue(ocr.contains("LabOcrEngineNotices.showsResumeNotice(prior, state)"))
        assertTrue(ocr.contains("LabOcrEngineNotices.notice(prior, state)"))
        val verifying = ocr.substring(ocr.indexOf("is LabOcrPackageState.Verifying ->"), ocr.indexOf("LabOcrPackageState.Installed ->"))
        assertTrue("verifying offers cancel", verifying.contains("TextButton(onClick = onCancel)"))
        assertTrue("the cancelled-transfer notice is a ruled row", ocr.contains("LabNotice(text = cancelledText)"))
        val installed = ocr.substring(ocr.indexOf("LabOcrPackageState.Installed ->"), ocr.indexOf("is LabOcrPackageState.Failed ->"))
        assertTrue("remove asks first", installed.contains("confirmRemove = true"))
        assertFalse("remove is not a direct one-tap onRemove", installed.contains("onClick = onRemove"))
        assertTrue("the confirmation dialog names the package size", ocr.contains("R.string.lab_ocr_engine_remove_body"))
        assertTrue(ocr.contains("R.string.lab_ocr_engine_remove_confirm"))
        assertTrue(ocr.contains("R.string.lab_ocr_engine_remove_keep"))
    }

    // ---- P2-I-10: OCR engine cancel/remove notices ---------------------------------------------

    @Test
    fun `the resume notice appears only after a cancelled transfer, not on open or after remove`() {
        assertTrue(LabOcrEngineNotices.showsResumeNotice(LabOcrPackageState.Downloading(1, 10), LabOcrPackageState.Absent))
        assertTrue(LabOcrEngineNotices.showsResumeNotice(LabOcrPackageState.Verifying(10), LabOcrPackageState.Absent))
        assertFalse("opening the page on Absent is not a cancel", LabOcrEngineNotices.showsResumeNotice(null, LabOcrPackageState.Absent))
        assertFalse("removing an installed engine is not a cancel", LabOcrEngineNotices.showsResumeNotice(LabOcrPackageState.Installed, LabOcrPackageState.Absent))
        assertFalse(LabOcrEngineNotices.showsResumeNotice(LabOcrPackageState.Failed(LabOcrPackageFailure.NETWORK), LabOcrPackageState.Absent))
        assertFalse(LabOcrEngineNotices.showsResumeNotice(LabOcrPackageState.Downloading(1, 10), LabOcrPackageState.Downloading(2, 10)))
    }

    @Test
    fun `the engine block announces install, removal and failure once and is silent on first open`() {
        assertNull(LabOcrEngineNotices.notice(null, LabOcrPackageState.Installed))
        assertNull(LabOcrEngineNotices.notice(LabOcrPackageState.Installed, LabOcrPackageState.Installed))
        assertEquals(LabOcrEngineNotice.INSTALLED, LabOcrEngineNotices.notice(LabOcrPackageState.Downloading(1, 10), LabOcrPackageState.Installed))
        assertEquals(LabOcrEngineNotice.REMOVED, LabOcrEngineNotices.notice(LabOcrPackageState.Installed, LabOcrPackageState.Absent))
        assertNull("a cancel is spoken by the resume ruled row, not twice", LabOcrEngineNotices.notice(LabOcrPackageState.Downloading(1, 10), LabOcrPackageState.Absent))
        assertEquals(LabOcrEngineNotice.FAILED, LabOcrEngineNotices.notice(LabOcrPackageState.Verifying(10), LabOcrPackageState.Failed(LabOcrPackageFailure.CHECKSUM)))
    }

    // ---- P2-I-9 / P1-I-1: reattach rules --------------------------------------------------------

    @Test
    fun `a live run wins over a stored result, otherwise the newest finished result of the page kind opens`() {
        val storedOcr = stateDraft("ocr-done", LabDraftKind.OCR, LabDraftStatus.DONE, 300)
        val liveText = stateDraft("text-live", LabDraftKind.TRANSLATION, LabDraftStatus.RUNNING, 200)
        val drafts = listOf(
            storedOcr,
            liveText,
            stateDraft("tash-done", LabDraftKind.TASHKEEL, LabDraftStatus.DONE, 100),
        )

        assertEquals("a live run wins", "text-live", LabAttachRules.attach(drafts, LabAttachRules.textKinds, LabDraftKind.TASHKEEL)?.id)
        assertEquals(
            "otherwise the newest DONE of the page's kind",
            "tash-done",
            LabAttachRules.attach(listOf(storedOcr, stateDraft("tash-done", LabDraftKind.TASHKEEL, LabDraftStatus.DONE, 100)), LabAttachRules.textKinds, LabDraftKind.TASHKEEL)?.id,
        )
        assertEquals("OCR opens its own newest DONE result", "ocr-done", LabAttachRules.attach(drafts, setOf(LabDraftKind.OCR), LabDraftKind.OCR)?.id)
        assertEquals(
            "audio attaches only to audio",
            "audio-done",
            LabAttachRules.attach(listOf(storedOcr, stateDraft("audio-done", LabDraftKind.AUDIO, LabDraftStatus.DONE, 50)), setOf(LabDraftKind.AUDIO), LabDraftKind.AUDIO)?.id,
        )
    }

    @Test
    fun `failed, interrupted, cancelled and other-kind drafts are never reattached as a result`() {
        val drafts = listOf(
            stateDraft("ocr-failed", LabDraftKind.OCR, LabDraftStatus.FAILED, 500),
            stateDraft("ocr-interrupted", LabDraftKind.OCR, LabDraftStatus.INTERRUPTED, 400),
            stateDraft("ocr-cancelled", LabDraftKind.OCR, LabDraftStatus.CANCELLED, 300),
            stateDraft("tash-done", LabDraftKind.TASHKEEL, LabDraftStatus.DONE, 200),
            stateDraft("audio-done", LabDraftKind.AUDIO, LabDraftStatus.DONE, 100),
        )
        assertNull("no OCR run or done result to reopen", LabAttachRules.attach(drafts, setOf(LabDraftKind.OCR), LabDraftKind.OCR))
        assertEquals("a TASHKEEL page reopens its own result only", "tash-done", LabAttachRules.attach(drafts, LabAttachRules.textKinds, LabDraftKind.TASHKEEL)?.id)
        assertNull("a TRANSLATION page has no stored result of its own", LabAttachRules.attach(drafts, LabAttachRules.textKinds, LabDraftKind.TRANSLATION))
    }

    // ---- helpers -------------------------------------------------------------------------------

    private fun stateDraft(id: String, kind: LabDraftKind, status: LabDraftStatus, createdAt: Long): LabDraft =
        LabDraft(id = id, kind = kind, status = status, createdAtEpochMs = createdAt)

    private fun draft(kind: LabDraftKind, source: String?): LabDraft = LabDraft(
        id = "draft-" + kind.name,
        kind = kind,
        status = LabDraftStatus.FAILED,
        createdAtEpochMs = 1_000L,
        source = source,
        failureId = null,
    )

    private fun repoSource(name: String): String =
        repoFile("feature/lab/src/main/java/app/sirrak/feature/lab/" + name).readText()

    private fun labString(relativePath: String, name: String): String {
        val file = repoFile("feature/lab/src/main/res/" + relativePath)
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = document.getElementsByTagName("string")
        for (index in 0 until nodes.length) {
            val node = nodes.item(index)
            if (node.attributes?.getNamedItem("name")?.nodeValue == name) {
                // Android XML escaping: the checked-in file writes an apostrophe as \' , the
                // rendered string is a plain apostrophe.
                return node.textContent.replace("\\'", "'")
            }
        }
        throw AssertionError("no string '$name' in $relativePath")
    }

    private fun repoFile(relativePath: String): File {
        val candidates = listOf(File(relativePath), File("../" + relativePath), File("../../" + relativePath))
        val file = candidates.firstOrNull { it.isFile }
        assertTrue(
            "could not locate $relativePath from ${File(".").absolutePath}",
            file != null,
        )
        return file!!
    }
}
