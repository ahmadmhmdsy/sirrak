# Interaction and affordance audit — Sirrak 2.2.0

**Seat:** interaction and affordance auditor (delegated; read-only on source and assets).
**Build audited:** `app.sirrak` 2.2.0 (versionCode 29), repository `E:\android_apps\sirrak`, branch `main` at the v2.2.0 release. The `v2.2.0` tag points at commit `3de118e`; `HEAD` (`6c87c4f`) differs from it only in `CHANGELOG.md`, `docs/71-2.2.0-release-record.md` and `store/store-spec.json` (`git diff --stat 3de118e..HEAD`), so every app-code citation below holds for both release states; the uncommitted batch in the working tree shifts some line numbers in the files it touches, so citations are to the 2.2.0 code, not to the dirty tree.

> **Working-tree state at hand-off (2026-12-11; last observed ~13:58).** While this audit was being written, the working tree acquired and then **grew an uncommitted 2.2.1 fix batch**: `LabPlugin.kt`, `LabAudioScreen.kt`, `HfPlugin.kt`, `LibraryPlugin.kt`, `LibraryScreen.kt`, `AppComposition.kt`, new `LibrarySegmentRequest.kt`, `core/runtime/Pages.kt`, `NavigationTest.kt`, `LabAudioDeviceTest.kt`, the Lab AR/EN strings, the HF AR/EN copy, `PRIVACY.md`, `CONTRIBUTING.md`, `docs/60` and `store/README.md`. It is not part of 2.2.0, it was not audited as new code, and it may still change; findings it touches are marked **`[2.2.1 in progress]`**, and every judgement below describes 2.2.0 as shipped, not that batch.

**Deliverable home:** this file. One new file; no other write was made.
**Date of audit:** 2026-12-11, 13:20–13:50 +03:00.
**Method:** every interactive control in the Lab, the Library download desk and the download-notification path was traced from its composable to its handler to the state machine that answers it, then to the copy the user sees. Where a control's outcome depends on timing, an engine call or a device, that is stated and marked **needs device repro**. Arabic strings are quoted from `res/values/strings.xml` at the audited commit, not retyped from memory.

**Severity** (from the brief; the 1.1.0 audit's definitions in `docs/33-ux-audit-1.1.0.md:17` are the same ladder):
**P0** blocks the user or looks broken. **P1** confusing, slow or untrustworthy; the user may not discover the path. **P2** friction or hesitation; extra work.
Every finding also carries **Proposed disposition:** `fix-now` / `needs-design` / `defer` / `no-action`.

**Tally: P0 × 1, P1 × 5, P2 × 8 (14 findings, F-01 to F-14).** Two are already addressed by the uncommitted 2.2.1 batch that was in flight while this report was written (F-01, F-05); the other twelve describe 2.2.0 as shipped.

**Honest limit of this seat:** no device was touched. `emulator-5558` is an exclusive resource (`context/docs/08-coordination.md:71`) and was in use by the fresh-install runner for this task (Lead brief), so this pass produced **no screenshots and no taps**. What follows is a code-evidence audit: every claim below is a claim about what the shipped code does, supported by `path:line` and, where the release record measured the timing, by that measurement. Anything I could not establish from the repo is labelled as such.

---

## 1. Scope: what was traced

| Traced end-to-end (composable → handler → state) | Where |
|---|---|
| Lab task list and both task cards | `feature/lab/src/main/java/app/sirrak/feature/lab/LabScreen.kt`; `LabPlugin.kt` |
| Lab OCR page: gallery, camera, extract, retry, another image, editor, copy, share | `LabOcrScreen.kt`; `LabOcrRunner.kt`; `LabResultField.kt` |
| Lab audio page: open model door, picker, transcribe, cancel, retry, another file, editor, copy, share | `LabAudioScreen.kt`; `LabAudioRunner.kt`; `AndroidLabAudioService.kt`; `core/speech/LongAudio.kt` |
| Library, models segment: download CTA, task rows inside model cards, metered/tight-fit/delete dialogs, import, HF door | `app/src/main/java/app/sirrak/LibraryScreen.kt`; `LibraryPlugin.kt` |
| Library, downloads segment: queue rows (start/pause/resume/cancel/retry/remove), installed rows, notification-off card, restore warning | same file |
| Download bridge state transitions behind every queue button | `app/src/main/java/app/sirrak/downloads/DownloadBridge.kt`; `core/models` queue |
| Download notifications: progress notification action, result notifications, permission recovery | `DownloadService.kt`; `DownloadNotifications.kt`; `DownloadResultsNotifier.kt` |
| Voice settings: speech-model picker, add/select/delete rows (the Lab audio prerequisite) | `feature/voice/.../VoiceSettingsSection.kt`; `VoicePlugin.kt` |
| Shell page rendering and the "pushed page has no contributor" path | `SirrakApp.kt`; `core/runtime/Destinations.kt`; `core/design/Shell.kt` |
| Lab device-test coverage of the interactions above | `app/src/androidTest/java/app/sirrak/LabAudioDeviceTest.kt`, `LabOcrScreenDeviceTest.kt` |

**Not traced in this pass** (no finding is claimed about them): chat composer and answer actions beyond the shell wiring, chat history, the media shelf, onboarding, appearance/privacy/tools/about/backup/diagnostics pages, read-aloud, HF search page controls beyond the repo-page download block. Those belong to the other seats; I note them only so the boundary is explicit.

**Precedent used, not re-litigated:** `docs/33-ux-audit-1.1.0.md:23` names the 1.1.0 shape — the first run "sends the user to the room where the fix is not" — and `:35` records the instance (a failure's own «فتح الإعدادات» button pointing at the one screen with no model management). F-01 below is that class, shipped again in a new feature. That is why it is P0 and not copy polish.

---

## 2. Interaction inventory

One row per control (or per tight group of controls that share a handler). "Feedback" is what the user sees **before** the next state arrives; "Gap" is what this audit found, with the finding id when one was filed.

| # | Surface | Control (shipped Arabic) | Handler → state | Immediate feedback | Gap |
|---|---|---|---|---|---|
| 1 | Lab list | Task card «استخراج النص من صورة» | `LabPlugin.kt:47` pushes `LAB_OCR` | Press ripple, page push | none; card looks enabled and is |
| 2 | Lab list | Task card «تحويل ملف صوتي إلى نص» | `LabPlugin.kt:48` pushes `LAB_AUDIO` | Press ripple, page push | status pill claims «جاهز» regardless of the speech model (F-06) |
| 3 | Lab OCR | «رجوع» (top bar) | `PageScaffold` onBack → `navigator.back()` (`:161-165`) | page closes | during extraction it is the only way out and is not named as cancel (F-07) |
| 4 | Lab OCR | «اختيار صورة» | `GetContent` launcher `:96-106` | buttons disabled while `accepting`; no busy word | no visible "reading the image" state; picker cancel is silent (accepted, §4) |
| 5 | Lab OCR | «التقاط صورة» | `TakePicture` launcher `:108-120`, `capture()` `:122-136` | camera app opens; `ActivityNotFoundException` → «لا يوجد تطبيق كاميرا على هذا الجهاز.» | camera cancel silent (accepted); temp file left on cancel (storage, not this seat) |
| 6 | Lab OCR | «استخراج النص» | `startExtraction()` `:155-159` → `LabOcrRunner.extract` `:38-53` | Working branch `:191-205`: spinner + «جارٍ استخراج النص…» + note | no cancel; Working state has no in-place escape (F-07) |
| 7 | Lab OCR | «حاول مرة أخرى» (Failed) | same handler `:230-232` | re-enters Working | none |
| 8 | Lab OCR | «صورة أخرى» (visible in every state) | `:235-241` sets `image = null`; calls `runner.reset()` | image cleared instantly, source pickers return | reset is a no-op while Working (`LabOcrRunner.kt:55-58`), so the run is **not** cancelled (F-07) |
| 9 | Lab OCR | «نسخ» | `LabResultActions` (`LabResultField.kt`) → clipboard | inline «نُسخ النص» for 1.8 s | works; not a live region (a11y seat) |
| 10 | Lab OCR | «مشاركة» | `ACTION_SEND` chooser | chooser opens | none observed |
| 11 | Lab OCR | result editor | RTL-forced field, `minLines = 6` | text appears after Done | edits live only in `remember`; lost on «صورة أخرى»/back with no confirm (F-09), lost on activity recreation (F-13) |
| 12 | Lab audio | «رجوع» | `PageScaffold` → `navigator.back()` `:109-113` | page closes | during a run it abandons the run with no warning (F-02 note); state not restored (F-13) |
| 13 | Lab audio | «فتح المكتبة» (missing model) | `onOpenModels` wired to `navigator.push(PageIds.MODELS)` at `LabPlugin.kt:67` | **page stack closes, user returns to the Lab list** | the pushed id has no page contributor; copy sends them to the wrong room anyway (F-01) |
| 14 | Lab audio | «اختيار ملف صوتي» | `OpenDocument` `audio/*` `:75-82` | file row appears: «الملف المختار» + name | picker cancel silent (accepted); no busy because reading is deferred to transcribe |
| 15 | Lab audio | «تحويل إلى نص» | `start()` `:89-93` → `LabAudioRunner.transcribe` `:39-70` | Working: «جارٍ فك ترميز الصوت…» then «الجزء i من n» + bar | none |
| 16 | Lab audio | «إلغاء» (Working) | `cancel()` `:95-98` = `job?.cancel()` | **nothing changes** until the blocking step returns; button stays enabled | no cancelling state, second tap no-ops, latency can be the whole decode or header step (F-02) |
| 17 | Lab audio | «حاول مرة أخرى» (Failed/Cancelled) | `start()` `:214-216`, `:229-231` | re-enters Working from zero | retry is a restart; string says only "try again" (acceptable) |
| 18 | Lab audio | «صوت آخر» (Done/Failed/Cancelled) | `anotherFile()` `:100-107`, `:203-205`, `:217-219` | file row clears instantly | edited transcript is discarded with no confirm (F-09) |
| 19 | Lab audio | «نسخ» / «مشاركة» | shared `LabResultActions` | inline «نُسخ النص»; chooser | same a11y note as OCR |
| 20 | Lab audio | result editor | shared `LabResultEditor` | text appears after Done | lost on «صوت آخر»/back (F-09), on recreation (F-13) |
| 21 | Lab audio | MissingEngine branch | text only, `:133-137` | «محرك تحويل الكلام غير متاح في هذا البناء.» | deliberate: no action a user can take (accepted, §4) |
| 22 | Library models | segment buttons «النماذج / التنزيلات / الوسائط» | `segment` state `:529-531` | selection changes instantly | none |
| 23 | Library models | active-download chip | `ActiveDownloadChip` `:507-521`, tap → `segment = 1` | chip labels name + percent; tap opens التنزيلات | none |
| 24 | Library models | catalogue «تنزيل» | `start(entry)` `:407-416` → permission → enqueue+start; row replaces the CTA | dialogs are the feedback; row appears | after the OS permission answer the flow continues; a lost `pendingTransfer` on recreation is a theoretical silent path (F-13 note) |
| 25 | Library models | «جرّب نموذجًا أصغر» (won't run) | opens `SmallerModelsDialog` `:719-737` | dialog with lighter entries | none |
| 26 | Library models | «استيراد ملف GGUF» | picker `:296-315`; note «جارٍ استيراد الملف…» while copying | note on the card | picker cancel silent; wrong file → «تعذّر استيراد الملف: ليس ملف GGUF صالحًا.» (good) |
| 27 | Library models | «حذف» installed model | confirm dialog `:653-672`; failure dialog `:673-683` | dialog first; file removed or failure card | destructive action is confirmed (good) |
| 28 | Library models | in-card task body: «إيقاف مؤقت / متابعة / إلغاء / إعادة المحاولة / إزالة / بدء» | `DownloadTaskBody` `:1567-1682` → bridge | row phase changes synchronously (`DownloadBridge` mutates queue then emits) | cancel discards progress without confirmation (F-04); queued detail copy false in the metered-declined state (F-11) |
| 29 | Library downloads | installed row «على الجهاز» | `InstalledModelCard(onOpen = {})` at `:1085-1091` — **empty handler** | none: the row is a 56 dp `Role.Button` clickable row | dead button; the identical card in النماذج opens model detail (F-03) |
| 30 | Library downloads | «حذف» on an installed row | confirm dialog, same as models | dialog first | none |
| 31 | Library downloads | queue rows | same `DownloadTaskBody` | same | F-04, F-11 |
| 32 | Library downloads | restore-warning «مسح القائمة» | `onClear = { bridge.clearRestoreProblems() }` `:595` | warning disappears **only if the store write succeeds**; return value ignored | on failure the tap looks dead (F-14) |
| 33 | Library (all segments) | notification-off card «فتح إعدادات الإشعارات» | `DownloadNotifications.openSettings` `:574-580`, `:1782-1805` | system settings opens | none; the card is only shown when a task exists (good) |
| 34 | Library | adoption banner «إغلاق» | `adoption::dismiss` `:581-587` | banner disappears | none |
| 35 | Shade | progress notification action «إلغاء» | `ACTION_CANCEL` → `bridge.cancel(active)` `DownloadService.kt:51-63`, `:144` | notification removed; row in app becomes «أُلغي» | no confirmation; same destructive semantics as F-04; no pause action (noted, §4) |
| 36 | Shade | completed/failed result notification tap | `PendingIntent` to `MainActivity` only `DownloadNotifications.kt:178-199` | app comes forward (where the user left it; chat if cold) | does not reach the Library/download row the notification is about (F-10) |
| 37 | HF repo page | «تنزيل النموذج» | `DownloadSection` `:1077-1140` → `session.downloadNow()` → bridge | inline notice, e.g. «أُضيف إلى التنزيلات. تابع التقدّم من صفحة التنزيلات.» | the page it names ("صفحة التنزيلات") is not reachable from here; the «عرض التنزيلات» button never renders (F-05) |
| 38 | HF repo page | «عرض التنزيلات» | `onOpenDownloads` `:1129-1138` gated by `downloadsPageAvailable` | never shown | `downloadsPageAvailable` is always false: `PageIds.DOWNLOADS` has no contributor (F-05) |
| 39 | Settings › الصوت | «إضافة نموذج إملاء» | `SettingsRow(onClick = { if (!busyAny) acquisition.open() })` `VoiceSettingsSection.kt:115-118` | sheet opens when idle; **nothing** when busy | busy rows keep the enabled look and silently ignore taps (F-12) |
| 40 | Settings › الصوت | installed model row (select) | `if (!busyAny && selected?.id != model.id) models.select(...)` `:129-131` | selection changes when idle | same silent no-op while busy (F-12) |
| 41 | Settings › الصوت | «إضافة نموذج إملاء» → picker | `OpenMultipleDocuments` `:75-96` | importing note; error note explicitly (`speechReasonLabel`, `:168`) | **cancelling the picker is shown as an error** «لم يتم اختيار ملفات.» (F-08) |
| 42 | Settings › الصوت | delete model icon | confirm dialog `:178-198` | dialog first | none |
| 43 | App shell | any pushed page whose id has no contributor | `SirrakApp.kt:67-75`: `find` returns null → `LaunchedEffect { navigator.closePages() }` | **all pages close**, destination reappears | a composition bug is disguised as a back tap; this is the mechanism that turns F-01 into a dead end (F-01) |

---

## 3. Findings

### P0 — blocks the user, or looks broken

#### F-01 — The audio task's only recovery action is a dead end, and its copy sends the user to the wrong room

**What the user sees.** A fresh install (speech weights are never bundled: `VoiceSettingsSection.kt:43-46` says so) opens المختبر → «تحويل ملف صوتي إلى نص». The page shows «تحويل الكلام يحتاج نموذجًا صوتيًا. نزّله من المكتبة أولًا.» and one button, «فتح المكتبة» (`LabAudioScreen.kt:123-131`; strings `feature/lab/src/main/res/values/strings.xml:47-48`). They tap it. The app does not open the Library: the task page closes and they are back on the Lab task list, as if they had pressed back. If they ever reached it with more pages on the stack, every page beneath is closed too (`SirrakApp.kt:67-75` → `Destinations.kt:77-79`).

**What the user thinks is happening.** "The button does nothing / the app is broken." Then, following the sentence, they go to المكتبة themselves — and the Library has no speech-model section at all: it manages GGUF chat models, downloads and media (`LibraryPlugin.kt:63-89`, `LibraryScreen.kt` has zero speech references). So they conclude the app tells them to download something from a place that does not sell it.

**Good or bad.** Bad, P0. This blocks the entire audio task on every fresh install, and it contradicts the product's own routing. The mechanism is exact: `LabPlugin.kt:67` pushes `PageIds.MODELS`, which is `"library.models"` (`core/runtime/Pages.kt:25`) — **no module registers a page with that id**. The Library is a bottom destination with three segments, not a page. The three library page ids (`MODELS`, `DOWNLOADS`, `MEDIA`; `Pages.kt:25-27`) are declared, yet no module contributes a page for any of them: `MODELS` is only ever pushed (`LabPlugin.kt:67`), `DOWNLOADS` is only ever asked about (`HfPlugin.kt:121`), and all three appear only in navigation tests. Repo-wide, the only page contributors are Settings, Privacy, Lab, About, Backup, Diagnostics, HF search/repo, model detail, Rag advanced, Voice, Tools. When a pushed id resolves to nothing, the shell does not report it: it calls `closePages()` (`SirrakApp.kt:74`), which is indistinguishable from a back tap.

The copy is wrong in the same direction: speech models are installed in **الإعدادات › الصوت** — `VoicePlugin.kt:98-112` contributes the settings door labelled «الصوت» (`settings_voice_title`), and `VoicePlugin.kt:113-129` opens `VoiceSettingsSection`, whose action is «إضافة نموذج إملاء» (`VoiceSettingsSection.kt:115-118`; string `feature/voice/.../strings.xml:15`). The Lab card copy repeats the wrong home too: `lab_task_audio_limits` says «...تحويل الكلام يحتاج تنزيل نموذج من المكتبة أولًا.» (`feature/lab/.../strings.xml:17`), and the same wrong location is repeated in the release-record smoke evidence (`docs/71-2.2.0-release-record.md:117-118`).

**Why the release gate did not catch it.** The device test named `aMissingSpeechModelSendsTheUserToTheLibrary` does not test the Library: it hands the screen a fake `onOpenModels` lambda and asserts only that the lambda ran (`app/src/androidTest/java/app/sirrak/LabAudioDeviceTest.kt:146-171`, stub at `:162`, assert at `:170`). The release record then cites `LabAudioDeviceTest 4/4` as evidence (`docs/71:120`). The seam is proven; the host route behind it was never executed. The smoke run recorded the presence of the button ("with the Library action", `docs/71:117-118`) without pressing it.

**[2.2.1 in progress — addressed as observed at ~13:58.]** The in-flight batch now does what steps 1-3 below recommend. `LabPlugin.kt` pushes `PageIds.SETTINGS_VOICE`; the button string is renamed `lab_audio_open_settings` «فتح إعدادات الصوت»; both sentences now end «... من الإعدادات › الصوت أولًا.» (AR and EN); `LabAudioDeviceTest` is renamed `aMissingSpeechModelSendsTheUserToTheVoiceSettings`; and `core/runtime/Pages.kt` deletes the dead `MODELS`/`DOWNLOADS`/`MEDIA` ids, so the old push no longer compiles — the structural guard step 3 asks for, enforced by the type system rather than by a test. The 2.2.0 judgement above stands as the release-audit record; if the batch lands as observed, F-01 closes in 2.2.1 and only `docs/71:70` and `:117-118` still carry the old sentence.

**Smallest honest fix (fix-now).**
1. `feature/lab/src/main/java/app/sirrak/feature/lab/LabPlugin.kt:67` — push the page that exists: `navigator.push(PageIds.SETTINGS_VOICE)` (guard the call with `scope.hasPage(PageIds.SETTINGS_VOICE)` if a composition can omit voice). After installing a model there and pressing back, the Lab audio page recomposes and re-reads availability (`LabAudioScreen.kt:67`), so the state becomes Ready with no extra plumbing — and the task context is preserved, which the destination-select route in the working tree loses.
2. Reword the two shipped sentences to the room the model is actually in: `lab_audio_need_model` and `lab_task_audio_limits` (AR + EN) → «نزّله من الإعدادات › الصوت أولًا» / "download one from Settings › Voice first". Fix `docs/71:70` and the smoke sentence at `:117-118` at the same time, and correct the test name/comment.
3. Add the guard that would have caught it: a composition test that installs the real plugin manifest and asserts `container.pages.find(id) != null` for **every** id a shipped surface pushes (start with `MODELS`, `DOWNLOADS`, `MEDIA` — today that test fails for all three). The shell's null-page fallback should also log an error and, in debug, fail loudly rather than silently close the stack (`SirrakApp.kt:67-75`).
4. Optional design follow-up (not the minimum): add a real speech-model door to the Library later, then the original copy can become true.

**Proposed disposition:** fix-now (route + two strings + doc line + guard test; about 10 source lines and a test).

---

### P1 — confusing, slow, or untrustworthy

#### F-02 — Lab audio: «إلغاء» changes nothing on screen until the blocking step returns

**What the user sees.** During «جارٍ فك ترميز الصوت…» or the window loop, the page offers one «إلغاء» button (`LabAudioScreen.kt:191-193`). Tapping it calls `job?.cancel()` and nulls the handle (`:95-98`). The screen does not change: same spinner, same sentence, same enabled button. The state only becomes «أُلغي التحويل. لم يُحفظ أي ملف.» when the coroutine reaches a cancellation point and the runner catches it (`LabAudioRunner.kt:63-65`).

**What the user thinks is happening.** "The cancel button is fake / the app is stuck." Because the button stays enabled (`LabAudioScreen.kt:191-193` has no `enabled =` guard), they tap it again; the second tap does nothing at all now, because `job` is null (`:97`).

**Good or bad.** Bad, P1. The mechanism: the decode phase is one blocking call inside `withContext(Dispatchers.IO)` (`AndroidLabAudioService.kt:60-65`), and the window loop checks cancellation only between windows (`core/speech/LongAudio.kt:90-99`, `isCancelled()` at `:128-133`). A cancelled `withContext` still waits for its block to return before it can throw, so the UI stays in Working for the length of the current blocking step. How long that is matters: the release record measures about **16 s for the header refusal of the 701 s fixture alone** (`docs/71:65`), and the record itself calls cancellation "cooperative" (`docs/71:69`) — cooperative is true, but it is not *visible*, and the UI never says a cancellation is in progress.

**Smallest honest fix (fix-now).**
- Add a local `cancelling` state set synchronously in `cancel()`; disable the button, and show a short «جارٍ الإلغاء…» (with the same spinner) until Cancelled arrives. That alone removes the "fake button" reading.
- In `AndroidLabAudioService.transcribe`, check `ensureActive()` after the decode completes and before model load/transcribe, so a cancel during decode does not spend further time loading the model.
- Keep the cooperative window check; document in the code and in the copy that a running recognition window cannot be interrupted mid-call (the honest limit), if the measured latency stays noticeable.
- Test: a runner/screen test with a service whose first call suspends until tested can pin "cancel shows cancelling immediately".
**Needs device repro** for the exact latency on a phone-sized file; the 16 s figure is for the refusal path and the emulator.

**Proposed disposition:** fix-now.

#### F-03 — Library › التنزيلات › «على الجهاز»: the installed row is a button that does nothing

**What the user sees.** In المكتبة → التنزيلات, the "على الجهاز" section (`LibraryScreen.kt:1072-1094`) renders the same `InstalledModelCard` used in النماذج: a 56 dp row, clickable with `Role.Button` (`core/design/Settings.kt:68-79`), a «حذف» button on the trailing edge. Tapping the row: nothing. No page, no sheet, no note.

**What the user thinks is happening.** "The row is broken / the app ignores me." The same-looking row in النماذج opens the model detail page.

**Good or bad.** Bad, P1 — a tap that is silently ignored on a control that presents itself as tappable, and the inconsistency makes the app look unreliable rather than merely incomplete. Cause: the downloads segment builds the card with `onOpen = {}` (`LibraryScreen.kt:1085-1091`), while the models segment passes `onOpenModel` → `navigator.push(PageIds.MODEL_DETAIL, model.id)` (`:943-959`, `:619-620`). The downloads segment does not receive a navigator/onOpen parameter at all (`:1031-1042`). It also passes `selected = false` even for the active model (`:1087`), so selection is invisible there — same cause, smaller consequence.

**Smallest honest fix (fix-now).** Either (a) thread an `onOpenModel: (InstalledModel) -> Unit` through `libraryDownloadsSegment` and pass the same push as the models segment; or (b) if opening detail from التنزيلات is not wanted, render the card non-clickable there (`onClick = null`) so it stops advertising a tap. (a) is one parameter and one call; the row then behaves like itself.

**Proposed disposition:** fix-now.

#### F-04 — «إلغاء» on a running download throws away the progress without asking; the reversible control sits next to it

**What the user sees.** On a running multi-gigabyte transfer the Downloads row shows «إيقاف مؤقت» and «إلغاء» side by side (`LibraryScreen.kt:1639-1646`; strings `library_download_pause`, `library_download_cancel`). Tapping «إلغاء» immediately turns the row into «أُلغي» with «إعادة المحاولة» / «إزالة» (`:1673-1680`), and nothing on the row ever said what would be lost.

**What the user thinks is happening.** Most users read «إلغاء» next to «إيقاف مؤقت» as "stop this one"; at worst they expect to be able to resume, because the screen's own note says «تنزيل واحد في كل مرة. تُتابع الملفات من حيث توقفت بعد عودة التطبيق.» (`library_download_note`, string :377). In fact cancel "wipes its resume point" (`DownloadBridge.kt:407-411`, doc comment on `cancel`), so «إعادة المحاولة» starts again from zero — a data cost the user never agreed to. The same destructive call is one tap away in the system shade (`DownloadService.kt:51-63`, `:144`).

**Good or bad.** Bad, P1 — a destructive, irreversible action with no confirmation, distinguished from the reversible action only by wording, and the screen's note actively suggests resumability. The seat brief names exactly this: "destructive actions without confirmation or unclear reversal."

**Smallest honest fix (fix-now).** On cancel of a row with `downloadedBytes > 0` (or phase ACTIVE/PAUSED/VERIFYING), show a short confirm dialog naming what is dropped — e.g. «إلغاء التنزيل؟ سيُحذف ما نُزّل (X من Y) ولا يمكن متابعته من هنا.» — and keep «إيقاف مؤقت» as the safe option; or make cancel keep the `.part` file and say «يمكنك متابعته لاحقًا». Either is small; the copy-only version is the smallest. Verify in a device/JVM test that cancel of a preloaded row calls the confirm path and that retry after cancel starts at 0 (that last fact is the one that makes the dialog honest — **needs device repro** to see the visible byte counter reset).

**Proposed disposition:** fix-now (dialog), or `needs-design` if the product wants cancel to become resumable instead.

#### F-05 — HF repo page: the download confirmation points at a "downloads page" that cannot be reached from there, and its button is compiled out

**What the user sees.** On the HF repo page, after tapping «تنزيل النموذج» the page shows one of the `hf_download_notice_*` sentences. For the common queue case it says «أُضيف إلى التنزيلات. تابع التقدّم من صفحة التنزيلات.» (`feature/models/src/main/res/values/hf_strings.xml:156`). There is no progress on that page, and the button that should take them there — «عرض التنزيلات» (`:165`) — is gated behind `downloadsPageAvailable` (`HfBrowseScreens.kt:1129-1138`), which is computed as `scope.hasPage(PageIds.DOWNLOADS)` (`HfPlugin.kt:121`). No module registers that page, so the flag is always false and the button never renders. When the start fails, the copy is worse: «أُضيف التنزيل لكن تعذّر بدؤه. أعد المحاولة من صفحة التنزيلات.» (`hf_strings.xml:164`) — directions to a page the app does not have.

**What the user thinks is happening.** "Where is this downloads page?" They may conclude the download was lost, or wait on the page expecting progress. The transfer is real (the queue row exists in المكتبة → التنزيلات, and the progress notification may exist), but nothing on the screen connects to it.

**Good or bad.** Bad, P1 by the same pattern as F-01: a shipped sentence names a destination the shipped app cannot open. It is not P0 because the download itself starts and the Library is one tab away with a visible chips/rows surface.

**[2.2.1 in progress — addressed.]** The uncommitted batch makes the door real: `downloadsPageAvailable = true` in the tree, `onOpenDownloads` records a one-shot `LibrarySegmentRequest` for the «التنزيلات» segment and selects the Library destination, and both notices now say «... من المكتبة ← التنزيلات.» (`feature/models/src/main/res/values/hf_strings.xml:156,164`). The analysis above stands as the 2.2.0 record. Residual friction: the tab select clears the page stack, so returning to the HF repo after checking progress means re-entering search; not worth its own finding.

**Smallest honest fix (fix-now).** Stop modelling Library segments as pages. Route `onOpenDownloads` to the Library destination: `navigator.select("library")` (the destination id is `"library"`, `LibraryPlugin.kt:65`), and always show the button; or keep it a page-only door and reword the notices to «...من المكتبة › التنزيلات», dropping the button until a real page exists. Add the same "pushed/opened id exists" guard test proposed in F-01. Note the dead ids `DOWNLOADS`/`MEDIA`/`MODELS` in `Pages.kt:25-27` should either gain contributors or be removed — a declared id that every surface must guess about is what produced F-01 and F-05.

**Proposed disposition:** fix-now.

#### F-06 — Lab cards say «جاهز» even when the task's own first screen says it needs a download

**What the user sees.** The task list shows a neutral pill «جاهز» on both cards (`LabScreen.kt:100-108`; string `lab_ready`, `:7`). The audio card's own limits line says a model must be downloaded first (`lab_task_audio_limits`, `:17`). Tapping the card proves the pill wrong: the page's first state is «تحويل الكلام يحتاج نموذجًا صوتيًا...» (`LabAudioScreen.kt:123-131`). The release smoke itself records "the Lab task list rendered both cards («جاهز»)" (`docs/71:114`) next to the missing-model state of the audio page (`:117`).

**What the user thinks is happening.** "The app said ready; now it says I must download something. Which is it?"

**Good or bad.** P2: the limits line does disclose the prerequisite, so a careful reader is not lied to; the pill is the part that over-claims. It is a trust paper-cut, not a blocked path.

**Smallest honest fix (`needs-design`, small).** Make the pill mean what it says: pass per-task availability into `LabScreen` (the Lab plugin already holds the two services; `LabPlugin.kt:31-33`) and show «يحتاج نموذجًا» for the audio card until `LabAudioService.availability() == Ready`, or — cheapest and still honest — change the neutral label to «متاحة» ("available") which is true for both cards. Prefer the first if the status pill is expected to be a status.

**Proposed disposition:** needs-design.

#### F-07 — Lab OCR: no cancel in the Working state, and the only visible button does not cancel the run

**What the user sees.** During extraction the page shows a spinner, «جارٍ استخراج النص…» and «تعمل القراءة على جهازك. قد تستغرق الصفحة الكبيرة بضع ثوانٍ.» (`LabOcrScreen.kt:191-205`). There is no «إلغاء». The only other control is «صورة أخرى» (`:235-241`), visible in every state. Tapping it clears the image and calls `runner.reset()`; the comment claims "the failure text and the run state are cleared" (`:236`), but `reset()` is deliberately ignored while Working (`LabOcrRunner.kt:55-58`). The old run keeps going. If the user picks a new image before it finishes, the page renders the new preview and the old run's Working spinner, and when the old run completes the Done branch fills the editor with the old page's text under the new image (`:150-153` sets `editorText` from whatever result arrives).

**What the user thinks is happening.** "It is reading the new image" — and then it shows text off the previous one: "it extracted the wrong page / it is lying."

**Good or bad.** Bad but narrow, P2. The measured extraction is 2,983 ms (`docs/71:55`), so the race needs the user to be back from the picker within that window; the mismatch is real when it happens, but not the common path. Independently of the race, the Working state has no in-place cancel: the back arrow is the escape, and nothing says so (the code comment says "cancellable by leaving the page", `:58-61`, which is a design decision recorded only for developers).

**Smallest honest fix (fix-now, small).**
- Keep the run's `Job` in the screen (the audio screen already does this pattern, `LabAudioScreen.kt:73,89-98`) and make «صورة أخرى» cancel it before reset, or make `LabOcrRunner.reset()` cancel the in-flight coroutine instead of ignoring the call.
- While Working, disable «صورة أخرى» (it cannot honestly do what its label says) and add an explicit «إلغاء» / «رجوع» line that cancels the run; otherwise there is no visible way to stop it.
- Test: a runner test that reset during Working ends in Idle and the late result is dropped.
**Needs device repro** to demonstrate the image/result mismatch window.

**Proposed disposition:** fix-now.

#### F-08 — Dictation: cancelling the file picker is reported as an import failure

**What the user sees.** In الإعدادات › الصوت, «إضافة نموذج إملاء» opens `OpenMultipleDocuments` (`VoiceSettingsSection.kt:75-81`). Pressing back in the picker returns an empty list, which the screen treats as `SpeechReasons.IMPORT_EMPTY` and renders «لم يتم اختيار ملفات.» under the card (`:168`; `SpeechStrings.kt:22`; string `feature/voice/.../strings.xml:87`).

**What the user thinks is happening.** "I cancelled and the app says something failed — is the model import broken?"

**Good or bad.** Bad, P2. A no-op should be a no-op; the picker cancel is not an error state. The empty-list result is the same for cancel and for a weird provider returning nothing, so treating it as silence loses nothing.

**Smallest honest fix (fix-now, one line).** In the picker callback, `if (uris.isEmpty()) return@rememberLauncherForActivityResult` — no failure note; keep the failure note for files that were chosen but rejected by `filesFrom`.

**Proposed disposition:** fix-now.

#### F-09 — Lab results: one tap on «صوت آخر» / «صورة أخرى» / back discards the edited text with no confirmation

**What the user sees.** With a finished result the editor holds the text (and the result-note says «عدّل النص قبل نسخه أو مشاركته», `lab_audio_result_note`). The page also shows «صوت آخر» / «صورة أخرى» next to Copy/Share, and the top bar shows «رجوع». Tapping either clears the result and the typed corrections instantly — `anotherFile()` / the another-image block clear the editor and reset the run (`LabAudioScreen.kt:100-107,203-205`; `LabOcrScreen.kt:235-241`), and back leaves the page entirely. There is no draft, no undo, no question.

**What the user thinks is happening.** "I lost the transcript I just corrected." This is particularly costly in these two tasks because editing the machine output is the whole point of the result step — the release record calls the result "editable text" twice (`docs/71:54`) and the card copy promises «النص نتيجة قابلة للتعديل» (`lab_task_ocr_limits`).

**Good or bad.** P2 (`needs-design`): losing unsaved edits on navigation is normal editor behaviour, but here the destructive action is a peer button in the action row with no warning, and corrections to OCR/transcripts are manually expensive. It is not P1 because the result is one tap from Copy/Share and the user is in control of the tap that clears it.

**Smallest honest fix (needs-design, small).** Confirm only when the editor differs from the engine output: «هل تريد تجاهل التعديلات؟» with «متابعة / تجاهل». Or keep the last result in memory for an undo snackbar while a new file/image is chosen. Both respect the "one fact, one home" preference for not adding a second draft store.

**Proposed disposition:** needs-design.

#### F-10 — Tapping a "download finished" notification does not take the user to the finished thing

**What the user sees.** The result notification's text says the model is ready in the Library: «اكتمل تنزيل %1$s وهو جاهز في المكتبة.» (`app/src/main/res/values/strings.xml:284`; `DownloadNotifications.kt:119-136`). Tapping it opens the app at whatever screen it was on; after a cold start that is the chat destination, because the navigator starts with no destination and the shell falls back to the first one (`Shell.kt:69`; `AppNavigator(initial = null)`, `AppComposition.kt:96`). `MainActivity` has no branch for download intents — it only handles share/new-chat/assist (`MainActivity.kt:44-66`) — and the notification carries no action or extra (`DownloadNotifications.kt:180-185`).

**What the user thinks is happening.** "I tapped 'finished' and got dumped in the chat; where is the model?" The model is in المكتبة → النماذج, and the row is in التنزيلات, but nothing in the notification's tap path goes there.

**Good or bad.** P2: the notification's copy only promises the app opens (and it does — the channel description says «يفتح التطبيق عند النقر», `strings.xml:282`), so this is a discoverability miss rather than a lie. It becomes more noticeable precisely in the case the notification exists for: the user is outside the app when it finishes.

**Smallest honest fix (fix-now, small).** Give the result `PendingIntent` an explicit action/extra (e.g. `ACTION_OPEN_LIBRARY`) and handle it in `MainActivity.ingest` with `navigator.select("library")`. Landing on المكتبة (models list, where the installed row is visible) is enough; a segment deep link would need a segment-request channel and can be deferred. Progress notification: same treatment or none.

**Proposed disposition:** fix-now (Library destination), segment deep-link deferred.

#### F-11 — A QUEUED download row promises an automatic start that will not happen yet

**What the user sees.** Every row in phase QUEUED renders the same body: a progress line «سيبدأ تلقائيًا بعد انتهاء التنزيل الحالي.» (`LibraryScreen.kt:1583-1590`; `library_download_queued_detail`, string :381) and «بدء» / «إلغاء». But a row can be QUEUED with **no active transfer**: when the start attempt answers `StartOutcome.MeteredNeedsConsent` the row deliberately stays QUEUED (`DownloadBridge.kt:277-292`), and if the user dismisses the metered dialog the row keeps saying it will start after "the current download" — while the only thing it is waiting for is Wi-Fi (or a new explicit tap). The "بدء" button next to it is the honest path, but the sentence above it is not.

**What the user thinks is happening.** "It will start by itself in a moment" — and they wait on mobile data; nothing starts; «يبقى في القائمة حتى Wi-Fi» was never shown in this state (that sentence exists only on the HF page, `hf_download_notice_declined`). This is the same class of defect the 1.1.0 audit recorded for the old queue (`docs/33:37`: «يبقى حتى Wi-Fi» never auto-resumes), so it deserves to be fixed as a state-copy bug, not filed as polish.

**Good or bad.** P1: the row states a false future, which is a trust break on the download desk. It does not block the user — the «بدء» button is right there, and the metered dialog explained the constraint once.

**Smallest honest fix (fix-now, small).** Make the QUEUED body depend on queue state: if `bridge.active() == null` (or the last start answer was `MeteredNeedsConsent`) show a waiting-for-network sentence such as «بانتظار Wi-Fi؛ يمكنك بدء التنزيل الآن من الزر أدناه.» and keep the current sentence only when another transfer owns the slot. The data is already on the screen: `bridge.active()` and `bridge.metered()` are used at `LibraryScreen.kt:354`, and the queue list is the same `tasks` the segment receives; it is a parameter plus one string in AR/EN. Add a small test on the chooser function rather than the composable.

**Proposed disposition:** fix-now.

#### F-12 — Settings › الصوت while busy: rows keep the enabled look and silently ignore taps

**What the user sees.** While an import or install is running (`busyAny`, `VoiceSettingsSection.kt:72-73`), the card shows the working note (`:167`), but the action rows are still rendered exactly as when idle: «إضافة نموذج إملاء» (`:115-118`), each installed model row (`:121-143`), and the delete icon (`:133-135`). Their handlers begin with `if (!busyAny)` and simply return, so a tap moves nothing: no ripple conclusion other than the press, no disabled tint, no sentence. The same card is the one place a user must go to make the Lab audio task work (F-01), so the silent tap lands at the worst moment.

**What the user thinks is happening.** "Taps only work sometimes / the app is not responding to me."

**Good or bad.** P2: transient and the working note is visible, but "sometimes a button does nothing" is exactly the class this seat exists for. The clean fix is an affordance, not logic: disable the controls while `busyAny` (Material disabled tint, `enabled = false`, no-op ripple semantics) instead of leaving them looking live.

**Smallest honest fix (fix-now, small).** Add an `enabled` parameter to `SettingsRow` (it currently derives "is a button" only from `onClick != null`, `Settings.kt:68-79`), or wrap the action rows with the disabled visual and a null handler while busy; keep the working note. Same pattern for the delete `IconButton`.

**Proposed disposition:** fix-now.

#### F-13 — Lab page state is not saved: a configuration change returns to the same page emptied

**What the user sees.** The Lab task pages hold everything in `remember`: the picked image bytes (`LabOcrScreen.kt:78-83`), the picked audio URI and name and the edited text (`LabAudioScreen.kt:69-73`), the runner (`:64`), even the editor contents — none is `rememberSaveable`. The manifest declares no `android:configChanges` and no fixed orientation (`app/src/androidMain/AndroidManifest.xml` → `app/src/main/AndroidManifest.xml:52-56`; the mergeable node is the activity with only `launchMode="singleTop"`), so a rotation, a system font-size change, a dark-mode switch or a locale change recreates the activity. The navigator is an `AppContext` service (`AppComposition.kt:96`), so it survives and still points at `LAB_AUDIO`/`LAB_OCR` — the page reappears, but with no image/file/result, because the composable's `remember` state started fresh. A run that was in flight is gone; no message is shown.

**What the user thinks is happening.** "I rotated the phone and the app deleted my image / my typed corrections / my running transcription." On a foldable or tablet where rotation is normal, this is not an edge; on a phone it is rarer but deterministic.

**Good or bad.** P2 (`needs-design`): data loss of work the user performed, but only on a configuration change, and the page does not lie about it — it simply returns to its empty state. The cost is user trust and repeated work. Note that fixing it is not a one-line `rememberSaveable`: image bytes are too large for a Bundle, and `GetContent` URIs are not persistable. The honest minimum is to save the *editor text* and the *picked URI/name* (`rememberSaveable` strings), and, for the run itself, either accept "the run was interrupted" with a visible note after recreation or re-run it explicitly. For the OCR image, the app can keep the last image bytes in a container-scoped holder (or re-show "اختر الصورة مرة أخرى" with a one-line explanation instead of silently emptying the page).

**Smallest honest fix (needs-design).** `rememberSaveable` for `editorText`, audio `uri`/`displayName`, OCR `preview` is impossible — store the bytes behind a small `LabSessionState` in the app container (the same pattern as other app-owned state) and read it on composition; if that is too big for this release, at least show «أُعيد فتح الصفحة — أعد اختيار الملف» when a page is recreated with no state, so the empty screen is explained. **Needs device repro** to demonstrate on the emulator (rotate while a result is shown).

**Proposed disposition:** needs-design (saveable editor + URI strings now, container state later).

#### F-14 — «مسح القائمة» on the restore warning can look dead when the store refuses the write

**What the user sees.** The warning card for an unreadable download list shows «مسح القائمة» (`RestoreProblemCard`, `LibraryScreen.kt:1212-1233`, wired at `:592-599`). The handler is `onClear = { bridge.clearRestoreProblems() }` — it ignores the `Boolean` result (`DownloadBridge.kt:352-363` returns false when the store refuses). On failure the card stays exactly as it was; no sentence is added, so the tap's only visible outcome is nothing. The user may tap repeatedly; a restart resurrects the same warning, which the bridge comment says is exactly what the write is fighting (`DownloadBridge.kt:352-355`).

**What the user thinks is happening.** "The clear button does not work." It is not a lie (the card is still true), but the tap is unanswered.

**Good or bad.** P2, low frequency (store write failure). Unlike F-03 this is a failure path, not a designed dead handler; the same file shows the better pattern already — delete failures get a dialog (`:673-683`).

**Smallest honest fix (fix-now, tiny).** Capture the return value and show a short note when false («تعذّر مسح القائمة؛ الملفات لم تتأثر. أعد المحاولة.») — one string in AR/EN and one branch, mirroring the existing delete-failure pattern.

**Proposed disposition:** defer (rare path) — or fix-now if a string can be spent.

---

## 4. Checked and deliberately not filed

These were examined and deliberately not raised; recording them keeps the report from looking like it missed them.

1. **Lab audio MissingEngine state is text-only with no button** (`LabAudioScreen.kt:133-137`). It is a build/composition fault a user cannot repair; a button would be a false promise. Current behaviour (name the limit, no action) is honest. *no-action.*
2. **Pickers that return nothing (cancel) are silent** on the OCR, audio and import pickers. Silence is the correct response to a cancel; only the dictation picker violates it (F-08).
3. **Copy confirmation is inline text for 1.8 s, not a live region** (`LabResultField.kt`). Real, but it is an accessibility finding and belongs to the a11y seat; the interaction itself (button → immediate «نُسخ النص») is correct.
4. **Progress notification has no «إيقاف مؤقت» action, only «إلغاء»** (`DownloadService.kt:144`). Parity gap with the in-app pause; no shipped copy promises pause from the shade. *defer.*
5. **Lab OCR camera-cancel leaves a zero-byte file in `cacheDir/captures`** (`LabOcrScreen.kt:108-120`). Storage hygiene, not an interaction the user sees; belongs to the storage seat.
6. **The Lab task card's arrow icon carries the content description «فتح المهمة» while the whole card is the button.** TalkBack may merge or duplicate; not observable without a device and it is the a11y seat's call, so not filed here.
7. **The release record calls the OCR picker the Photo Picker** (`docs/71:53`) while the code uses `ActivityResultContracts.GetContent()` (`LabOcrScreen.kt:96`). Whether API 36 surfaces the photo picker through GET_CONTENT is device/OEM behaviour I cannot settle from the repo; flagged as a doc/code cross-check in §6, not as a finding.

---

## 5. Minimal fix list, in order

| Order | Fix | Files / lines | Size | Finding |
|---|---|---|---|---|
| 1 | Route the audio missing-model button to the page that exists (`SETTINGS_VOICE`), reword the two strings + docs, add the "pushed id exists" guard test | `LabPlugin.kt:67`; `feature/lab/.../values/strings.xml:17,47-48`; `values-en` same; `docs/71:70,117-120`; new composition test | ~10 lines + 1 test | F-01 (P0) |
| 2 | Show a cancelling state immediately in the audio task; disable the button; add `ensureActive` after decode | `LabAudioScreen.kt:95-98,191-193`; `AndroidLabAudioService.kt:60-67`; one AR/EN string | ~15 lines + 2 strings | F-02 |
| 3 | Open the model detail from the downloads segment's installed row (or remove its clickability) | `LibraryScreen.kt:1031-1042,1085-1091` (+ navigator param) | ~8 lines | F-03 |
| 4 | Confirm cancellation of a running download and name the lost progress | `LibraryScreen.kt:1639-1646` + dialog; 2-4 AR/EN strings | ~25 lines + strings | F-04 |
| 5 | Make the QUEUED row's sentence depend on whether a transfer is actually running; add a waiting-for-network string | `LibraryScreen.kt:1583-1590`; 1 AR/EN string | ~10 lines + 2 strings | F-11 |
| 6 | Route HF's "show downloads" to the Library destination and always show it (or reword the notices) | `HfPlugin.kt:121,169-170`; `HfBrowseScreens.kt:1077-1140`; `hf_strings.xml:156,164-165` | ~10 lines + copy | F-05 |
| 7 | Cancel the OCR run instead of ignoring reset while Working; disable «صورة أخرى» during Working and offer a real cancel | `LabOcrScreen.kt:155-159,235-241`; `LabOcrRunner.kt:38-58` | ~12 lines | F-07 |
| 8 | Make dictation picker cancel a no-op | `VoiceSettingsSection.kt:75-81` | 1 line | F-08 |
| 9 | Disable (not silently ignore) Voice settings rows while busy | `VoiceSettingsSection.kt:115-143`; `core/design/Settings.kt:68-79` (`enabled` param) | ~15 lines | F-12 |
| 10 | Give the result notification a Library action | `DownloadNotifications.kt:178-199`; `MainActivity.kt:44-66` | ~8 lines | F-10 |
| 11 | Persist editor text + picked file identity across recreation; explain the emptied page when bytes cannot be restored | `LabOcrScreen.kt:78-83`; `LabAudioScreen.kt:69-73` | medium / design | F-13 |
| 12 | Confirm discard of edited Lab results, or offer undo | both Lab screens + 2 strings | small / design | F-09 |
| 13 | Make the Lab status pill truthful per task, or rename «جاهز» → «متاحة» | `LabScreen.kt:107`; `LabPlugin.kt:43-52`; one AR/EN string | tiny / design choice | F-06 |
| 14 | Surface a failure note when clearing the restore warning fails | `LibraryScreen.kt:592-599`; 1 AR/EN string | tiny | F-14 |

**State in the working tree at hand-off (~13:58):** item 1 is implemented in flight (push to `SETTINGS_VOICE`, both sentences reworded, button renamed, dead ids deleted in `Pages.kt`, test renamed) — if that lands, F-01 closes and the guard is stronger than proposed, because the old id no longer exists. Item 6 is implemented in flight (flag, route through `LibrarySegmentRequest`, copy reworded) and appears complete; see F-05. Items 2-5 and 7-14 have no changes in the tree.

Ordering rationale: 1 unblocks a shipped task on fresh installs; 2-5 remove the "tap does nothing / tap destroys work" readings on the Lab and the download desk; 3 is the smallest true dead-button on an older surface; 6 repeats the pattern of 1. Items 7-14 are cleanups that can follow the P0/P1 batch.

---

## 6. Cross-checks against the recorded truth

These are places where the shipped interaction and a recorded claim disagree; the report files the interaction defect, the owning doc/seat should correct the record.

1. **`docs/71-2.2.0-release-record.md:70`** — "Model missing | The page says a speech model is needed and offers the Library action" — the action exists but cannot reach the Library (F-01); the model's home is Settings › الصوت. The in-flight 2.2.1 batch admits the defect ("2.2.0 device defect C1", and `Pages.kt` names F-01/F-05) and rewords the UI, but `docs/71` has no correction yet.
2. **`docs/71:117-118`** — the smoke sentence records the button ("with the Library action") without pressing it; and **`:120`** counts `LabAudioDeviceTest 4/4` as evidence although the missing-model test stubs the action (`LabAudioDeviceTest.kt:146-171`). The release record's "Model missing" row and the "Library action" wording should be corrected with the fix. The in-flight batch renames the test to `...VoiceSettings` but keeps the stubbed lambda, so it still proves the seam, not the host route; the dead-id class is instead removed at compile time by `Pages.kt`, which is a reasonable substitute provided a composition test still asserts the `SETTINGS_VOICE` contributor that the new push relies on.
3. **`docs/71:69`** — "Cancellation is cooperative and returns Cancelled" — true at the service boundary; the UI has no cancelling state and the button stays live, which is the interaction defect F-02. The claim is accurate about the engine, incomplete about the screen.
4. **`docs/71:65`** — "a longer file is refused from the container header before decoding, in about 16 s" — used here as the measured evidence that a cancel during the refusal/decode window can go visibly unanswered for a comparable time.
5. **`docs/33-ux-audit-1.1.0.md:23,35`** — the 1.1.0 shape "sends the user to the room where the fix is not" (`:23`), recorded at `:35` as a failure's own button pointing at the screen with no model management, is the same pattern as F-01 (and the smaller F-05). This is a recurrence of a known class in a new surface, not a new idea.
6. **`docs/71:53`** — "Gallery through the Photo Picker" vs `ActivityResultContracts.GetContent()` at `LabOcrScreen.kt:96`. The contract is a fact of the repo; what the user sees depends on the OS. Noted in §4.7; needs a device pass before either the doc or the code is called wrong.
7. **`docs/71:114`** — "both cards «جاهز»" is recorded as a pass; F-06 argues that for the audio card this is exactly the pill that contradicts the next screen.

---

## 7. What this report cannot claim (honest limits)

- **No device run.** No screenshots, no taps, no measured latencies from this audit. The 2,983 ms and ~16 s figures are quoted from `docs/71:55,65`; whether the cancel latency in F-02 is 2 s or 20 s on the emulator is unmeasured here. **needs device repro** for F-02's latency, F-07's image/result race, F-04's visible restart-from-zero, F-13's recreation, and F-12's busy window.
- **No TalkBack/ripple/animation evidence.** Focus order, merged semantics, announcements and motion are not observable from the repo; the a11y and motion seats own those.
- **No phone, thermal, battery, camera or real-audio evidence.** Everything is emulator-class or code-class.
- **RTL at 200 % text scale** was not captured; layout overflow under scaling is outside this pass.
- **Not traced:** chat, history, media shelf, onboarding, the other settings pages, read-aloud (see §1). A finding in those surfaces would need its own trace.
- **Dispositions are proposals only.** This file does not edit code, docs, tests or assets, and makes no commit.
- **The uncommitted 2.2.1 batch was observed, not audited.** Its new code (`LibrarySegmentRequest`, the reworked HF/Lab doors) is outside this 2.2.0 report; only the released tree was traced.

---

*End of report. Evidence base: the audited tree at `3de118e`; `docs/71-2.2.0-release-record.md`; `docs/33-ux-audit-1.1.0.md`; `app/src/main/java/app/sirrak/**`, `feature/lab/**`, `feature/voice/**`, `feature/models/**`, `core/lab/**`, `core/speech/LongAudio.kt`, `core/runtime/Pages.kt`, `core/runtime/Destinations.kt`, `core/design/Shell.kt`, `core/design/Settings.kt`, and the app/feature string resources, all at that commit.*
