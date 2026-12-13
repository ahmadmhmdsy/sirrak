# Interaction and state review — 2.3.0–2.5.0 surfaces

Task: T-57 — interaction/state review of the 2.3.0–2.5.0 surfaces (Lab OCR Nano package,
Lab text tasks, the optional update check, the four-card Lab list).
Auditor: interaction-auditor. Date: 2026-12-13. Timebox: single pass, read-only.
Repository: `E:\android_apps\sirrak`, HEAD `0729320` (2.5.0 release area), working tree clean
apart from the untracked context pack at audit start. No app code, Gradle, git, app data or emulator
state was changed; the only write is this file.

Working-tree note: the tree was clean at audit start; during the review an unrelated task's uncommitted edits
appeared (`core/runtime/src/main/java/app/sirrak/core/runtime/Licences.kt`, `Sbom.kt`,
`core/runtime/src/test/java/app/sirrak/core/runtime/LicencesTest.kt` and new licence tests). No reviewed
surface overlaps those files, and every line anchor below was captured at HEAD `0729320` as read at audit
start.

## Method and evidence rules

- Every defect below is a **control → handler → state → surface** trace at HEAD `0729320`, cited as
  `file:line`. Severity follows the project ladder: P0 blocks or looks broken, P1 confuses, slows or
  makes the app untrustworthy, P2 is friction.
- Evidence label per finding: **[code-path]** means the trace was read in source and no device run was
  needed to establish the defect; **[device needed]** means the code path is proven but the visible
  consequence (timing, engine reaction, OS behaviour) still needs a device check.
- Device evidence is **quoted from the shipped release records**, not invented: docs/84 (2.3.0),
  docs/85 (2.4.0), docs/86 (2.5.0). I did not drive the emulator myself: per docs/02-environment the
  emulator `sirrak36` (`emulator-5558`) is a shared exclusive resource and the screen auditor has
  priority; this review is code + tests + release records. Physical phone is still open (T-003) and
  TalkBack is still unverified (T-016), so no device claim here is a phone claim.
- Exact Arabic strings are quoted from `feature/lab/src/main/res/values/strings.xml` and
  `app/src/main/res/values/strings.xml`; the English UI is a translation with the same keys.

## Verdict

**No P0 defect found** in these four areas. The run owner, draft persistence, Nano package
verification/fallback and the update-switch defaults are structurally sound. What fails is the
**return path**: the Lab is designed around "you may leave the page" but has no way back into a running
or finished job, and the update page loses its in-memory result on every process restart while keeping
the persisted "last checked" line.

| Severity | Count | Ids |
|---|---|---|
| P0 | 0 | — |
| P1 | 3 | I-1, I-2, I-3 |
| P2 | 10 | I-4 … I-13 |

Cross-cutting root cause: **a Lab run is addressed only by the page that started it.** The app-scoped
owner (`LabRuns`) survives navigation — correctly — but both task pages remember only a local
`activeId` created in their own composition, never "the RUNNING draft of my kind". Every P1 and two P2
findings follow from that one asymmetry.

---

## Area (a) — Lab OCR Nano package: install / cancel / resume / remove / fallback

### Controls traced

Lab root card "استخراج النص من صورة" → `LabPlugin.kt:94-103` → `LabOcrScreen`; the optional engine block
renders only when the host provides `LabOcrPackages` (`LabOcrScreen.kt:101-104, 382-395`,
`OcrEngineSection` 438-535). Commands: `install` / `cancel` / `remove` / source link. Host binding:
`AppComposition.kt:472-485` (audited `model_download` transport, `DownloadService` kept alive while
active, one `LabOcrEngines` choosing Nano vs Tesseract). Installer is a pure-JVM state machine
(`LabOcrPackageInstaller.kt`), seam in `core/lab/LabOcrPackages.kt`, engine choice and fallback in
`app/LabOcrEngines.kt:45-77`.

### What works (verified, no defect)

- **State machine is honest and monotonic per run.** `runId` guards every publish so a cancelled run
  cannot write the next run's state (`LabOcrPackageInstaller.kt:113-115, 316-320`); the state that the
  section renders is exactly the state that ran (`LabOcrPackages.kt:12-27`).
- **Resume is real, not just promised.** Cancelled `.part` files are kept (`LabOcrPackageInstaller.kt:146-154`)
  and the next install starts from bytes on disk with a `Range` request, restarting the file from zero
  when the server ignores Range (`:167-178, 230-262`). Partial bytes survive process death too, because
  the staging directory is the truth (`:173-178`).
- **Verification gates install.** Size and SHA-256 per file before any move; a digest failure deletes
  only that file (`:208-223, 301-314`).
- **Fallback is three-deep and silent-by-design.** Not installed → Tesseract; installed but unloadable
  (missing ORT symbol, incomplete files) → Tesseract with a log line, page still answers
  (`LabOcrEngines.kt:45-56, 59-77`); copy states "tried first, falls back"
  (`strings.xml:111`), never "more accurate".
- **Install/remove are disabled while this page is Working** (`LabOcrScreen.kt:386, 463, 508, 521`).
- Device evidence: download → verify → install → ORT load → one page read on the signed 2.3.0 APK was
  walked by hand (docs/84 §2.6); installer and Nano engine ran instrumented (docs/84 §3,
  `OcrNanoInstallDeviceTest`, `NanoOcrDeviceTest`). The cancel/resume/remove **UI** path was not
  walked; docs/84 §4 explicitly leaves background/foreground download behaviour and the TalkBack walk
  unreviewed.

### Defects

#### P2-I-10 — Remove is a one-tap destructive action; Verifying cannot be cancelled; cancel/resume has no copy
**[code-path]**

- `onRemove = packages::remove` is wired straight to a `TextButton` with no confirmation dialog
  (`LabOcrScreen.kt:508-511`); `remove()` deletes the installed directory and any staging bytes at once
  (`LabOcrPackageInstaller.kt:156-165`). The accent is on recovery, not on confirming: "إزالة المحرك"
  destroys a 7.5 MB package that needs network to restore.
- The `Verifying` state offers **no cancel** (`LabOcrScreen.kt:491-497`), although the installer accepts
  `cancel()` in that state too (`LabOcrPackageInstaller.kt:148`); the state carries `totalBytes`
  (`LabOcrPackages.kt:19-20`) that the UI never uses, so there is no progress either.
- Cancel returns to the plain absent state with no line saying that received bytes are kept and the
  next download continues from there; the resume benefit is invisible (`LabOcrScreen.kt:453-469` vs
  installer `:167-178`).

Impact: an accidental remove costs a metered download; a stalled/slow verification cannot be aborted
even though the domain supports it. Fix direction: confirm dialog with package size on remove; a
cancel in `Verifying`; one resume line after cancel ("استؤنف من حيث توقف").

Also noted, not counted separately: the offline refusal tells the reader to switch offline-only off in
Privacy (`strings.xml:115`) but offers no door there; retry is the only action.

---

## Area (b) — Lab text tasks (تشكيل / ترجمة)

### Controls traced

Lab root cards → `LabPlugin.kt:119-143` → `LabTextScreen` (one screen, two tasks,
`feature/lab/LabTextScreen.kt`). Handler chain: model gate `:132-134, 160-178`; input + counter + cap
`:195-223`; run/stop `:230-240`; working note `:242-256`; failure/stopped `:259-273`; editable
result + copy/share `:275-281`. Run: `LabTextScreen.start() :102-111` → `LabRuns.startTashkeel/Translation`
(`LabRuns.kt:85-102`) → `LabTextRunner` on `InferenceEngine`. Draft record:
`core/lab/LabDraft.kt`; rules:`core/lab/LabTextTasks.kt`.

### What works (verified, no defect)

- **400-character rule is visible before and during typing.** The card prints it
  (`LabScreen.kt:359-361`, `strings.xml:125,128`), the field prints `"%1$d / %2$d حرف"` with the
  current count and turns the counter red past the cap, and Run is disabled when over the cap or blank
  (`LabTextScreen.kt:195, 209-222, 236`). Validation still enforces it below the UI
  (`LabTextTasks.kt:65-69`) and again in the runner (`LabTextRunner.kt:40`).
- **Run/stop on the page is honest.** Stop sets `CANCELLED` synchronously and cancels the job
  (`LabRuns.kt:128-141`), the runner calls `engine.stop()` before rethrowing
  (`LabTextRunner.kt:70-75`), and the page shows «أُوقف التشغيل. يمكنك إعادة المحاولة.»
  (`strings.xml:138`). The terminal state cannot be overwritten by a late finish
  (`LabRuns.kt:181-210` only updates a RUNNING draft).
- **The result is the durable record, edits included.** The editor writes into the draft
  (`LabTextScreen.kt:145-148` → `LabRuns.updateText :104-121`, 300 ms debounce on the app scope); a
  rotation does not reset it because `activeId` is saveable (`:75-88`).
- **Failure copy is distinct and mapped in one place.** `MODEL_NOT_READY` / `NO_OUTPUT` /
  `ENGINE_FAILED` / `EMPTY_INPUT` / `INPUT_TOO_LONG` each have their own line
  (`LabTextScreen.kt:286-295`, `strings.xml:139-143`); the LFM2.5 zero-token case produced the
  `no_output` line on device (docs/86 §4).
- **Leaving is allowed and the job truly survives navigation**: the run lives on the app scope
  (`LabRuns.init :53-59`; `LabPlugin.kt:56-63`), not in the page. Device walk confirms leaving while
  in flight is allowed (docs/86 §4.7).
- **Recent work is capped at 20 and survives process death.** `MAX_DRAFTS = 20`
  (`LabDraft.kt:60-64`); a RUNNING record found after restart is honestly rewritten as INTERRUPTED
  (`:67-74`, `LabRuns.kt:53-59`).
- Device evidence: the full page was walked on the signed 2.5.0 APK with a 0.5B model — empty field,
  counter, disabled Run, run, editable result, نسخ/مشاركة (docs/86 §4.2-§4.6). **No text-task device
  test exists** (the `LabText*` tests are JVM only; `app/src/androidTest` has no LabText page test), so
  everything below that needs UI-state observation is labelled accordingly.

### Defects

#### P1-I-1 — A run that continues in the background cannot be stopped; the page cannot reattach to it
**[code-path + device needed for the exact stop feeling]**

Trace: the page invites the reader to leave («يمكنك مغادرة الصفحة؛ يكمل العمل في الخلفية…»,
`strings.xml:133`; OCR variant `:22`), and leaving is genuinely safe. But:

- the page's whole run state hangs on `activeId`, a `rememberSaveable` created only by `start()`
  (`LabTextScreen.kt:75, 79-80, 107-110`); `LabRunService` exposes no "find my running draft"
  (`LabDraft.kt:128-151`). Reopening the task therefore composes **Idle**: blank input, Run button, no
  working banner, no Stop — while the app-scoped job is still generating.
- the only other surface, Recent work, is a row plus a read-only dialog: open and delete
  (`LabScreen.kt:204-266, 125-181`). There is **no stop** there.
- so the only way to stop a background text run is the trash icon → confirm, i.e. discard
  (`LabScreen.kt:257-263, 183-200` → `LabRuns.discard :123-126`, which cancels first).
- the same hole exists on the OCR page (`LabOcrScreen.kt:115, 121-139`): reopen mid-run shows the
  pick-image state again, so a second extraction can be started, and package remove becomes enabled
  while the earlier extraction still runs.

Impact: the copy promises "the run continues, the result is under Recent work", which is true — but
between leaving and completion the reader has no stop, and on a 0.5B emulator a run measured
268–1,050 s for 9–105 tokens (docs/86 §4.7). That is a trust problem: an expensive operation with a
visible «جارٍ» row and no off switch. Device needs: one walk — start a run, leave, expect whether a
reopened page should show it; then confirm no stop exists in Recent work (the code says none).

#### P1-I-2 — No single-run guard: two text runs can be in flight, and stop is process-wide
**[code-path + device needed for the observable engine outcome]**

- `LabRuns.start()` takes no lock, checks no other RUNNING draft and keeps no single-run flag
  (`LabRuns.kt:143-179`; jobs are a plain `HashMap` `:221`). Both text pages own their own `activeId`
  (`LabTextScreen.kt:75`), so: start تشكيل → back → open ترجمة → start; or, through P1-I-1, reopen the
  same page mid-run and start again. Both calls land on the same engine.
- The engine seam has one process-wide best-effort `stop()` (`Contracts.kt:211-212`); the runner calls
  it on cancellation (`LabTextRunner.kt:70-75`), so stopping one run can stop the other's generation,
  and two concurrent `stream()` calls have no documented serialisation contract
  (`Contracts.kt:187-213`).
- This is reachable with normal navigation, no hidden state. A double-tap on Run inside one frame is a
  narrower variant of the same missing guard (the button only disappears after the next recomposition).

Impact: results can fail or be attributed wrongly, and Stop can act on the wrong generation; that is a
correctness/trust issue, not just performance. Device needs: start two overlapping runs and record
whether the engine serialises, fails, or streams both; also whether Stop stops the wrong one.

#### P2-I-5 — Recent work never names why a draft failed
**[code-path]**

`failureId` is persisted on the draft (`LabDraft.kt:31-33`) but the list and dialog render only the
status pill «تعذّر» and the generic «لم يكتمل العمل.» (`LabScreen.kt:269-283, 159-167`;
`strings.xml:15`). The per-reason advice (shorten input, add model, try again) exists only in the page
(`LabTextScreen.kt:259-265`). A reader who comes back to Recent work cannot tell a model-gate failure
from a no-output failure, so the only action is to open the task and re-run blindly — and for OCR the
image is not kept either (`LabDraft.kt:25-29`).

#### P2-I-6 — The draft source line is labelled "الملف" for text tasks and cut at the last slash
**[code-path]**

`source` stores the submitted text for text tasks (`LabRuns.kt:90-96`) and the URI for audio. The
dialog displays `source.substringAfterLast('/')` under the label «الملف: %1$s»
(`LabScreen.kt:147-157`; `strings.xml:29`). A text source containing "/" shows only the tail
("A/B test" → "B test"), and every text draft is described as a file. Fix: label the source by kind
("النص: …") and do not split text sources.

#### P2-I-7 — Discard is the only stop for a background run, and its dialog talks only about deletion
**[code-path]**

The confirm body is «سيُحذف النص المحفوظ نهائيًا. المهمة نفسها تبقى متاحة.» (`strings.xml:19`;
`LabScreen.kt:183-200`). `discard()` cancels a RUNNING job first (`LabRuns.kt:123-126`), so the
dialog is also the stop action for a running job, but its words describe a finished saved text and
never mention cancelling work in progress. This compounds P1-I-1; at minimum the body must branch on
status (running: "سيُلغى العمل الجاري").

#### P2-I-8 — The 20-draft cap silently deletes the oldest result
**[code-path]**

`MAX_DRAFTS = 20` (`LabDraft.kt:60-64`) trims on every upsert (`:76-80`) and on encode/decode
(`:96-117`). The Lab list shows whatever survives with no count, no "older drafts are removed" line and
no warning when the 21st starts. Given that Recent work is presented as the durable home of results,
silent eviction of the oldest one is a state-loss the reader cannot see.

#### P2-I-9 — A stored result can be read and copied, never re-opened in the editor
**[code-path]**

The dialog is read-only: `SelectionContainer` + Copy/Share (`LabScreen.kt:159-179`), and the page
always starts empty because it has no draft lookup (`LabTextScreen.kt:75`; OCR: `LabOcrScreen.kt:124-139`).
So "editable result that persists" is true only while the page that produced it is still on the stack;
after leaving, the edit path is gone and only copy/share remains. Same root as P1-I-1; fixing reattachment
fixes this for stored results too (open DONE draft → editor).

---

## Area (c) — Optional update check (2.4.0)

### Controls traced

Settings door `updates` order 38 → `UpdatePlugin.kt:62-70`; page `SettingsPageScaffold` →
`UpdateSection` (`UpdatePlugin.kt:103-172`). Switch: `settings.setEnabled` then, when turning on,
notification permission request and one immediate `service.check()` (`:119-132, 183-190`). Manual
"التحقق الآن" disabled while checking (`:133-140`). Service: `UpdateService.kt` — off by default via
`SharedPrefsUpdateSettings.kt:21-22`, one in-flight job (`:54-57`, mutex `:41, 60`), 12-hour on-open
gate (`:48-51, 89-94`), offline-only refusal not recorded (`:64-70`), one announcement per version
(`:72-77`). On-open hook: `MainActivity.kt:29-33`. Network seam: `GitHubUpdateChecker.kt:38-61`
(offline-only checked before the socket `:40-43`; audited started/completed `:44-48`; endpoint
`update_check` / `api.github.com` `:99-109`). Notification: `UpdateNotifications.kt:26-95`.

### What works (verified, no defect)

- **Off by default is real and persisted.** `prefs.getBoolean(..., false)` and no request while off
  (`SharedPrefsUpdateSettings.kt:21-22`; `UpdateService.kt:48-51`); device walk: fresh install shows
  «متوقف», no request (docs/85 §4.1).
- **Offline-only is a refusal, not a failed socket.** Reason `OFFLINE_ONLY` (`UpdateService.kt:27-29`),
  message «الوضع بلا اتصال فقط مفعّل؛ لم يُرسَل أي طلب.» (`strings.xml:540`), last-checked not moved and
  no network-log row — device-walked and unit-tested (docs/85 §4.4; `UpdateServiceTest.kt:97-113`).
- **12-hour on-open gate and one in flight.** Pure decision function, backwards-clock safe
  (`UpdateService.kt:89-94`), pinned by `UpdateServiceTest.kt:115-136`; a manual check always runs.
  Device caveat: the on-open trigger inside the window is unit-tested only (docs/85 §4.5).
- **One announcement per version, notification never installs.** `notifiedVersion` gate
  (`UpdateService.kt:72-77`); channel `app_updates` with no sound/vibration, one slot per release, tap
  carries `ACTION_VIEW` to the release's public URL (`UpdateNotifications.kt:26-95`); emulator test
  proves the intent, URL and version title (docs/85 §2.5, §3). End-to-end newer-release branch was never
  device-observed (docs/85 §4.5) — it remains [device needed].
- **Permission denial is stated honestly.** `update_notifications_blocked` note when notifications
  cannot be shown (`UpdatePlugin.kt:167-169`, `strings.xml:545`).
- Also checked, no defect: door summary reads live state for off/checking/available/current/failed
  (`UpdatePlugin.kt:86-101`); one endpoint added and claims updated (docs/85 §2.6); channel is created
  at process start even before opt-in (`SirrakApplication.kt:25`) — acceptable for a shipped feature,
  noted only.

### Defects

#### P1-I-3 — After a restart the page contradicts itself, and a found update is forgotten
**[code-path + device needed for one restart walk]**

- `lastCheckedAtMs` and `notifiedVersion` persist (`SharedPrefsUpdateSettings.kt:24-32`), but the
  answer itself is memory-only: `_state = MutableStateFlow(null)` (`UpdateService.kt:35-36`).
- The page prints the last-checked note whenever it exists (`UpdatePlugin.kt:141-145`) **and** the
  null-state note «لم يُجرَ تحقق بعد» when no answer is in memory (`:162`); the door summary likewise
  falls back to «لم يُجرَ تحقق بعد» (`:99`).
- After any process restart within the 12-hour window, no on-open check fires (`UpdateService.kt:48-51,
  89-94`), so the page can show **"آخر تحقق: 12 ديسمبر، 11:27 م" right above «لم يُجرَ تحقق بعد»** for up
  to 12 h. If the previous answer was «الإصدار 2.5.0 متاح», it disappears from the page too; the
  notification is its only trace and `notifiedVersion` prevents re-announcing it.
- This combination is exactly what the 2.4.0 page was built to avoid ("say when it checked, say what
  it found"). Fix: persist the last answer (version/verdict, not the body) or derive the page's "no
  answer yet" line from `lastCheckedAtMs == null` so the two lines cannot disagree.

#### P2-I-4 — Turning the switch off does not cancel an in-flight check; it can still notify after opt-out
**[code-path + device needed]**

`setEnabled(false)` only persists the flag (`SharedPrefsUpdateSettings.kt:34-37`); it does not cancel
the job (`UpdateService.kt:54-57`), gate `runCheck`, or suppress `onAvailable` (`:72-77`). A check
started by the enabling tap can finish seconds later, record last-checked, and post the
"new version" notification although the switch is now off (`UpdateNotifications.kt:70-95`). The
window is small but it is precisely the opt-out moment; docs/85 §2.3 promises only "no request after
that point", so the copy is technically true while the notification is not.

#### P2-I-12 — "فتح صفحة الإصدار" opens a URL unguarded and can crash without a browser handler
**[code-path]**

`uriHandler.openUri(result.release.releaseUrl)` (`UpdatePlugin.kt:152-155`) has no `runCatching`;
`LocalUriHandler` on Android throws when no activity handles `ACTION_VIEW`. The same pattern on the
OCR page is guarded and shows a message (`LabOcrScreen.kt:390-393`). Rare on phones, real on stripped
builds/emulators; one line fixes it.

#### P2-I-13 — "The permission is asked once" is not what the code does
**[code-path]**

Every time the switch is turned on while POST_NOTIFICATIONS is not granted, the app launches the
permission request (`UpdatePlugin.kt:122-130, 183-190`), not only the first time; docs/85 §2.4 and the
description say "first time… once". Android eventually auto-denies silently, but the promise and the
code should agree (track "asked once" in the update prefs or soften the copy).

---

## Area (d) — Four-card Lab list readiness

### Controls traced

`LabScreen` renders `LabTasks.ordered.filter { it.id in tasks }` (`LabScreen.kt:73`), so the order is
pinned: OCR, audio transcript, tashkeel, translation (`LabTasks.kt:51-57`); each card prints a
readiness pill and one limits line (`LabScreen.kt:302-380`), and the footer says a task is added only
after it passes the app tests (`LabScreen.kt:116-120`, `strings.xml:6`). Readiness inputs come from
`LabPlugin.kt:77-78`: `audioReady = audio.availability() == Ready`, `textReady = engineStatus is Ready`.
Device evidence: with a chat model loaded the walk read OCR **جاهز**, audio **يحتاج نموذجًا**, tashkeel
**جاهز**, translation **جاهز**, each text card with its 400-character limit and the model-judgement line
(docs/86 §4.1).

### Defects

#### P2-I-11 — Readiness collapses distinct states: "loading" and "engine missing" both read as «يحتاج نموذجًا»
**[code-path]**

- `EngineStatus` has `Unloaded`, `Loading`, `Ready`, `Failed` (`core/runtime/Models.kt:36-41`), but
  the Lab passes only `engineStatus is Ready` (`LabPlugin.kt:78`). While a model is loading (status
  `Loading` occurs in the app — `app/Panels.kt:78, 119`) both text cards claim a model is **needed**
  and the page gate (`LabTextScreen.kt:132-134, 160-178`) sends the reader to the Library, where the
  model is already installed and loading. `Failed` gets the same "add a model" advice even when the
  right action is remove/re-import.
- `LabAudioAvailability` distinguishes `MissingModel` and `MissingEngine`
  (`core/lab/LabAudio.kt:24-31`), but the boolean drops that difference, so a build with no speech
  engine would tell the reader to download a model that cannot help; the page already has a separate
  «محرك تحويل الكلام غير متاح في هذا البناء» line (`strings.xml:79`).
- OCR is always «جاهز» because Tesseract is bundled, which is correct as long as it loads; no defect.

Impact: a transient/loaded state is presented as a missing piece, sending the reader to a page where
nothing is wrong — the 2.2.1 class of defect ("ready pill promises a dead task" / loading shown as no
model), now inverted. Fix: pass a readiness enum from the host (Unloaded/Loading/Ready/Failed/EngineAbsent)
and give the gate distinct copy for loading and failed.

---

## Top 10 fixes, in order

1. **Give every Lab task page a way back to its run** (P1-I-1, P2-I-9): on compose, attach to the newest
   RUNNING draft of this kind (and, for a task page, the newest DONE draft when no run is active); render
   Working/Done from the draft, so Stop and the editor work after navigation. Same change in
   `LabTextScreen` and `LabOcrScreen`.
2. **One run at a time per engine seam** (P1-I-2): a guard in `LabRuns.start` (refuse or queue while a
   text draft is RUNNING), plus one stop control per draft.
3. **Persist the update answer** (P1-I-3): store verdict + version (never the body) or make the page's
   "no check yet" line depend on `lastCheckedAtMs`; door summary reads the same truth.
4. **Cancel or suppress a check when the switch is turned off** (P2-I-4): track the job in `setEnabled`
   and check `enabled` before `onAvailable`.
5. **Stop in Recent work** (P1-I-1/P2-I-7): a Stop action on a RUNNING row, and a status-aware discard body
   ("سيُلغى العمل الجاري" instead of "سيُحذف النص المحفوظ").
6. **Name the failure in Recent work** (P2-I-5): map `failureId` with the existing string resources in the
   row/dialog.
7. **Fix the source line** (P2-I-6): label by kind (نص/ملف) and stop splitting text at "/".
8. **Make the Nano package state machine complete in the UI** (P2-I-10): remove confirmation, cancel
   during Verifying, one resume line after cancel.
9. **Make readiness truthful** (P2-I-11): 4-state readiness enum for text and audio cards, distinct gate
   copy for Loading vs Unloaded vs Failed.
10. **Cheap robustness + honesty** (P2-I-8, P2-I-12, P2-I-13): warn once when the 21st draft evicts the
    oldest; guard `openUri` with `runCatching`; make the "asked once" permission claim match the code.

## Limits of this review

- Read-only, no emulator or Gradle run by me; docs/84–86 are the device record. No physical phone
  (T-003); no TalkBack listen (T-016), so screen-reader consequences of the reattachment and readiness
  findings are unverified.
- The two P1 interaction risks (I-1, I-2) are proven as **missing state/guards** in code; their visible
  engine behaviour (does a second stream fail or queue, does Stop stop the wrong run) still needs one
  emulator walk. I-3 needs one app restart walk to capture the contradictory page.
- No P0 was claimed; nothing in these four areas blocks use or looks broken on first contact.

## Six-line summary to the Lead

1. No P0. 3×P1 + 10×P2 across Lab OCR Nano, Lab text tasks, update watcher, four-card readiness; report at docs/audit-2.6/interaction.md (HEAD 0729320, read-only, code+tests+release records only).
2. P1 root cause: a Lab run is addressable only by the page that started it — leaving is invited by copy, but reopening shows Idle, so a running job has no Stop anywhere except deleting its draft; stored results also cannot be reopened into the editor.
3. P1 second: LabRuns.start has no single-run guard; two text runs (two pages, or same page after reopen) reach one engine whose stop() is process-wide — reachable by normal navigation, needs one device walk to record the engine outcome.
4. P1 third (updates): state is memory-only while last-checked persists, so after a restart within 12 h the page shows «آخر تحقق…» and «لم يُجرَ تحقق بعد» together and a found release vanishes; off-switch also does not cancel an in-flight check (P2).
5. Highest-value P2s: Recent work never shows failureId reasons; "الملف: …" label/slash-truncation for text sources; silent 20-draft eviction; Nano remove with no confirm and no cancel during Verifying; readiness pill shows Loading/MissingEngine as «يحتاج نموذجًا»; unguarded release-page openUri.
6. Fix order proposed: reattach pages + stop control → single-run guard → persist update answer → status-aware discard/failure copy → readiness enum → Nano confirm/cancel/resume copy. Everything is code-path verified; I-1/I-2/I-3 need one emulator walk each to confirm the visible behaviour.
