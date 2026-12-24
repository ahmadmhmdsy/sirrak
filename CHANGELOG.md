# Changelog

All notable changes to Sirrak are recorded here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/). Version numbers follow Semantic Versioning:
`1.0.0-rcN` is a release candidate for `1.0.0`, not a stable release, and pre-release suffixes are never
reused for different content.

## [2.10.1] - 2026-12-24

A repair release (versionCode 45): fixes found by reviewing 2.10.0. No permission, network endpoint or
setting is added. Full record: [docs/95](docs/95-2.10.1-release-record.md).

### Fixed

- **The optional Arabic OCR package installs again.** Its recogniser was replaced on Hugging Face on
  2026-12-14 under the same file name, so every new install since then stopped with a verification error.
  The app now downloads the exact revision it was tested with. The curated chat models that carry a published
  checksum are pinned the same way, so a later change by a publisher cannot break them.
- **A model download that fills up the device says so.** It used to blame the connection; it now asks for
  free space, and Retry continues from the part already downloaded.
- **A slow model load no longer writes into the wrong chat.** "Ask again", "Continue" and "Retry with another
  model" could replace a finished answer in a chat opened while the model was loading, or run two answers at
  once. They now finish in their own chat or do nothing. "Ask again" in a chat whose answer is finished only
  loads the model.
- **Opening a new chat no longer marks the last finished answer as incomplete.** The wrong mark (present since
  at least 2.5.0) hid Copy, offered "Continue" and left the answer out of what the model remembers of that
  chat. Answers already marked by mistake are shown as finished again when the chat is opened.
- **A document whose import ends after you open another chat** joins the chat it was picked in.
- **The crash pause works on Android 9 and 10.** The count of closures was reset at every start and by every
  successful load, so a model that kept closing the app was never paused there.
- **A repeated crash is now described as repeated** when the model loads well and closes the app while
  answering. The count ends when an answer completes, or with another model or app version.
- **Memory kills on phones that cannot report them** count towards the pause: two in a row pause the model.
- **Moving the device clock forward** is no longer mistaken for a restart, which skipped the crash notice.
- **Retry works while a model is paused:** it loads the model and answers, instead of failing again.
- **The model button names the paused model** instead of showing "on hold" twice.
- **With the separate model process on,** Android no longer restarts an unused engine process after a crash.

### Removed

- **Llama 3.2 1B from the suggested models.** The repository it named cannot be reached, so its download
  could never start. The other five suggestions are unchanged, and any GGUF file can still be found through
  search, a link or import.

## [2.10.0] - 2026-12-23

The whole-app release: it ships the [whole-app plan](docs/89-whole-app-plan.md) — releases 2.7.1, 2.8, 2.9
and 2.10 — in one cut (versionCode 44). Saving becomes honest, the remaining 2.6.0 audit and accessibility
items land with reduced-motion support, an isolated engine process option sits behind the engine seam (off by
default), and dictation, OCR, document-search and embedding engines gain the same crash protection with
restart/retry notices. No permission or network endpoint is added; the offline promise and the five declared
network features are unchanged. Full record: [docs/94](docs/94-2.10.0-release-record.md).

### Added

- **2.8 — a 36-task Arabic evaluation with machine checks** ([docs/2.8-arabic-eval](docs/2.8-arabic-eval/README.md)):
  36 tasks fixed before any run and checked by machine only. The recommended Qwen 1.5B is BELOW MARK with the
  shipped prompt (overall 19/36); a format-wording trial was also below and reverted. No claim is made that
  the answers are good, and AC-10 stays open.
- **2.8 — contributor path and advisory CI:** `scripts/doctor.ps1` checks the JDK, SDK and toolchain and names
  the exact missing package; [docs/91](docs/91-emulator-and-device-testing.md),
  [docs/92](docs/92-adding-a-model.md), [docs/93](docs/93-example-plugin.md) and the rewritten
  [docs/05](docs/05-architecture.md) document the current setup, adding a model, an example plugin and the
  architecture. Non-required CI jobs check copy, claims, store assets and repository metadata, build a debug
  APK with the native toolchain, and run the Ubuntu portability job (`ui-regression.ps1 -SelfCheck`, site
  rebuild, script parse checks) plus an opt-in macOS leg (`SIRRAK_MACOS_CI`).
- **2.9 — an isolated chat-engine process option** behind the engine seam (protocol in
  [docs/90](docs/90-isolated-engine-protocol.md)): request ids, large data by file descriptor, images,
  statistics, model facts and a connected-no-model state. It ships **off** by default; the in-process engine
  stays the default until physical-phone evidence exists. When the isolated engine dies the app stays open,
  says the model stopped and keeps what was written. A debug build switch without the native engine
  (`-PsirrakNativeEngine=false`) is available for UI contributors and refused by release tasks.
- **2.10 — the same crash protection for the auxiliary engines:** with the isolation option on, dictation,
  OCR, document-search and embedding engines run in the isolated process, report a named reason on process
  loss and offer restart/retry with user-facing notices. Engine-exit diagnostics events record a reason only,
  never content.

### Changed

- **2.7.1 — honest saving for every JSON store.** One shared atomic writer (unique temp file, sync, atomic
  replace, never truncates the target, reports failure) now serves the stores. Every chat write — save,
  create, rename, index, import — returns saved/gone/failed on an IO thread. A failed save shows the "not
  saved" banner, Retry saves it, and the in-memory list does not update as if the write worked; leaving an
  unsaved chat asks, low storage warns, chats an earlier process left half-saved are offered for recovery,
  and chat models that crashed the engine are held behind an explicit user choice instead of reloading
  silently.
- **2.8 — the remaining 2.6.0 audit fixes:** Lab recent work names a failure; readiness shows «جاهز» /
  «يُحمَّل…» / «تعذّر التحميل» / «يحتاج نموذجًا» / «يحتاج محركًا» (Ready / Loading… / Couldn't load / Needs a
  model / Needs an engine); the 20-draft retention notice, source-line labels, reopening a stored result,
  OCR remove confirmation, permission copy, accessibility P2 items, V-09..V-14 polish and reduced-motion
  support. Tests were added for previously under-covered modules (privacy, Whisper, settings, models,
  engines).
- **The release gate is honest about its own evidence:** SKIPPED is not a pass, a changed artifact hash fails
  even with a valid signature, release tasks refuse a build without the native engine, and the JVM test floor
  follows the suite. The UI and release gate scripts can run on Linux and macOS through CI; on the 2.10.0
  release all four required CI jobs and the Ubuntu portability and debug-APK jobs passed, the macOS leg is
  opt-in (`SIRRAK_MACOS_CI`) after GitHub cancelled the queued macOS job, and the full signed Linux/macOS
  gate capture stays open.
- **2.9 internal cleanup:** `ChatStore.kt` was split along save, stream and document scope with no behaviour
  change.

### Fixed

- **2.10 — engine loss no longer takes the app with it.** When an auxiliary engine process dies, the app
  process stays open, the affected task reports its named reason, and retry reaches a fresh process; the
  diagnostics event keeps the reason only.

### Tests

- 1,723 JVM tests, 0 failures, 0 errors, 2 skipped; Android lint 0 errors, 61 reviewed warnings. Store
  validator 79/79 checks, claims PASS, copy lint PASS, site 282/282 checks, screenshot regression 5/5 screens
  at distance 0 against refreshed baselines, and `scripts/release-check.ps1` 14/14 gates PASS.
- Device evidence on x86_64 API 36 emulators only: `HeldModelDeviceTest` 4/4, `UnsavedChatDeviceTest` 3/3,
  `LongChatStrictModeDeviceTest` 1/1, `EngineContractTest` 1/1, `EngineIsolationDeviceTest` 5/5 (including a
  real SIGKILL during load and after two streamed tokens) and `AuxEngineIsolationDeviceTest` 4/4.

### Not in this release

- **No physical phone and no external testers this cycle.** Internal testing only on x86_64 API 36
  emulators, so AC-7 (phone measurement and TalkBack), AC-8 (first-use sessions) and AC-10 (blind Arabic
  rating) stay open. The isolated engine therefore ships off by default.
- **The Arabic evaluation answers are below the marks.** Machine checks only; the model's answers are not
  claimed to be good, and a wording trial that did not improve the result was reverted.
- **The full signed Linux/macOS gate capture has not run.** The scripts and CI jobs exist: CI runs the
  platform-independent checks on ubuntu and a Linux clean-checkout debug-APK build; the macOS leg is opt-in
  (`SIRRAK_MACOS_CI`) because GitHub cancelled the queued macOS job, and a signed `release-check.ps1` /
  `ui-regression.ps1` capture with an emulator ran only on Windows.
- **F-Droid is not published** and **Google Play is not pursued** (decision 0002); no new permission or
  network endpoint was added.

## [2.7.0] - 2026-12-14

A UI/UX refinement release built from the four 2.6.0 audits. It changes the interfaces a reader
touches every day — the chat composer and header, the persona row, the Updates page, the Lab
surfaces and large-text navigation — and adds no feature, permission, network endpoint, module or
dependency. The offline promise is unchanged. Full record: [docs/88](docs/88-2.7.0-release-record.md).

### Changed

- Chat composer: the two slot actions (calculator, mic) share one toolbar row through `SlotRow`
  instead of stacking in a `SlotList` column; the bar returns to its intended height and the
  attach, tools and send controls sit on one 48 dp baseline (screens V-01).
- Chat header: `ModelChip` gives the model name its own line and the status its own line, each
  single-line with an ellipsis, so a long model name is not squeezed to «LFM2.5 3…» by a status
  that keeps its natural width (screens V-03).
- Chat persona row: a wrapping `FlowRow` with 48 dp-minimum chips and a 280 dp name cap replaces
  the hard-clipped horizontal strip. The first four seats stay on the first screen; «المزيد» opens
  the sheet with all five (screens V-08).
- Chat empty state: at 200% text the reading area uses the compact variant, so the suggestion hint
  and first card are not cut at the scroll edge.
- Settings → Updates: the page always shows the current version and the last check answer; the
  switch now reads «التحقق التلقائي» and controls both consent and the automatic on-open check;
  «التحقق الآن» is visibly disabled while the switch is off with an explanation (screens V-02).
  The last verdict — available, up to date or failed — is persisted and restored after a restart
  (interaction P1-I-3). Turning the switch off cancels an in-flight request and neither stores nor
  announces its answer (P2-I-4). A failed browser hand-off is reported instead of crashing
  (P2-I-12). Checks and outcomes are announced once (a11y P1-03).
- Settings → About and Updates: `SettingsSection` takes an optional title; the app bar already
  names these pages, so the duplicate second typeface is gone (screens V-05).
- Lab list: the QA-process footer is removed and each task card states its prerequisite once
  (screens V-06, V-07). Running drafts get a stop action in Recent work and in the open dialog.
- Lab OCR: the optional 7.5 MB engine download is a tonal action, leaving the task picker as the
  page's only filled primary (screens V-04); the engine section is a heading and its install,
  removal, cancellation and failure transitions are announced (a11y P1-02); the percentage is no
  longer a per-percent live region — the phase is (P1-01).
- Lab runs: a reopened OCR or text page attaches to the live run instead of starting a second job;
  starting the same kind while one is running returns the live draft; the two text tasks share one
  guard because they share the chat engine (interaction P1-I-1, P1-I-2).
- Large text: navigation labels use the small label style at 1.5x and above, so all four
  destination names stay complete at 200% (a11y P1-04); 1.3x and 2.0x baselines are recaptured
  with the changed screens.

### Fixed

- The Updates page no longer prints a stored «آخر تحقق» next to «لم يُجرَ تحقق بعد».
- A release link that no installed app can open no longer crashes the Updates page.
- The OCR engine block no longer exposes a progress percentage as an accessibility live region.

### Not in this release

- The 2.6.0 audits' remaining P2/P3 items (Recent work failure reasons and source labels, draft
  eviction, reopening a stored result, OCR remove confirmation, permission copy, the P3 polish
  list). They are recorded in the audits and remain the next UI/UX slice.
- Physical-phone and TalkBack verification; external testers; Google Play. Device testing remains
  deferred by the owner (T-003, T-016), and no Play account exists.

## [2.6.0] - 2026-12-14

A maintenance and trust release. The licence registry, the model catalogue and the files actually
bundled in the APK are now checked against one another, and every component carries a licence class
that the release gate can judge. There is no user-facing feature change: the Lab, the chat, the
network promise and every screen are the 2.5.0 ones. Full record: [docs/87](docs/87-2.6.0-release-record.md).

### Added

- `LicenceClass` in `:core:runtime`: nine ids (`permissive`, `attribution`, `share-alike`,
  `code-copyleft`, `noncommercial`, `no-derivatives`, `openrail`, `research-only`, `custom`), each
  declaring whether it may be bundled and whether it is banned from a release. `LicenceEntry` gains a
  required `licenceClass` and an optional `bundledPaths` list; `LicenceRules.validate` rejects a blank or
  unknown class and a path that is absolute, escapes the repository or names a missing file.
- `LicenceRules.releaseProblems` rejects a banned class on a bundled row or on a licence id the model
  catalogue selects; `LicenceRules.catalogueProblems` requires every catalogue `licenceId` to resolve to
  a registry row. The SBOM component publishes the class as `sirrak:licenceClass`.
- Three registry rows: `lfm2.5-350m` (LFM Open License v1.0, `custom`, external only, with the USD 10M
  free-commercial threshold in its note), `arabic-char-chat-28m` (Apache-2.0, `permissive`) and
  `arabic-ocr-nano` (MIT code and CC BY-SA 4.0 weights, `share-alike`, external only, with the three
  downloaded files named).
- `BundledAssetCoverageTest`: scans the four bundled binary roots (8 files) and fails when a file has
  no bundled registry row with licence evidence, when a declared `bundledPaths` entry is missing, or
  when a shipped licence text is unreferenced.
- `LicenceCatalogueAssetTest`: the six catalogue selections carry five distinct `licenceId`s, every one
  resolves to a registry row, the release scan is empty, and each model's licence text matches its row.
- `scripts/licence-report.ps1`: prints the class counts, catalogue ids, bundled coverage and shipped
  texts, and exits 1 on any problem. It is gate 13 in `scripts/release-check.ps1`.

### Changed

- The registry grows from 30 to 33 rows; every row now has a class. The duplicate
  `OFL-IBM-Plex-Sans-Arabic.txt` was removed because it was byte-identical to `OFL-IBM-Plex.txt`.
- `catalog/models_catalogue.json`: every model selection names a `licenceId`; the Llama registry licence
  text is aligned with the catalogue's `Llama 3.2 Community Licence`.
- `NOTICE` and `sbom.cdx.json` were regenerated from the registry; both are drift-tested.
- Public copy: Play is described as not pursued this cycle (no account, owner decision 2026-12-13), the
  licence count is 33, the test counts are current, the site's Lab section names all four offline tasks,
  and `docs/27` is labelled historical with this record as the current one.

### Tests

- 16 new JVM tests: 7 `LicenceClassTest`, 4 `LicenceCatalogueAssetTest`, 4 `BundledAssetCoverageTest`
  and 1 `CatalogueJsonTest` case for a catalogue row without a `licenceId`. Total 1,447, 0 failures.

### Limits

- The gate covers declared registry rows, catalogue ids and the four bundled binary roots; it does not
  enumerate the transitive Maven/Gradle dependency graph.
- No physical phone, external tester or Google Play submission was involved. Every device statement is
  emulator-only, and the 2.7.0 UI/UX work (the screen, interaction and accessibility P1s in
  [docs/audit-2.6/](docs/audit-2.6/)) is not in this release.

## [2.5.0] - 2026-12-13

The Lab gains its two text-to-text tasks: Arabic **tashkeel** (diacritisation) and
**English-to-Arabic translation**. Both run on the chat model the reader already imported, so they
work entirely offline like the rest of the Lab: no new dependency, no new endpoint, no extra model
download and no permission. The five-feature network promise is unchanged. The copy states what
they are: the model's judgement, not a deterministic rule - the result is editable, copyable and
shareable, and a small model can be wrong. Full record: [docs/86](docs/86-2.5.0-release-record.md).

### Added

- The Lab registry grows from two tasks to four, in reading order: OCR, audio transcription,
  tashkeel and English-to-Arabic translation. Each card declares its own title, summary and limits;
  the two text cards say they need a loaded chat model and that the result is the model's
  judgement.
- `LabTextTask`, `LabTextRequest`, `LabTextFailure` (`empty_input`, `input_too_long`,
  `model_not_ready`, `no_output`, `engine_failed`) and `LabTextRules` in `:core:lab`: one 400
  character input cap, a 768-token output ceiling, a low-temperature parameter set, and one
  transport-noise cleanup that strips a wrapping code fence, one leading label, an echoed input
  before the instruction's arrow and one quote pair, while keeping every letter and diacritic the
  model produced.
- `LabTextRunner` in `:feature:lab`: one generation through the existing
  `InferenceEngine` seam (the same `stream(prompt, history, options)` the chat sends), no engine
  type check and no second model. No loaded model is `model_not_ready`, never an empty answer.
- Two Lab pages (`lab.tashkeel`, `lab.translation`) on one shared screen: input field with a live
  character counter and the visible cap, Run, Stop, a working note that the run continues in the
  background, named failures, and an editable result with the existing copy/share actions. The
  engine gate offers **Open Library** instead of failing after a tap.
- The draft store learns two kinds (`TASHKEEL`, `TRANSLATION`). The reader's input is kept as the
  draft source, so reopening the task from Recent work shows both the text and its result.
- `DestinationIds` in `:core:runtime`: a cross-feature jump (Lab -> Library) names a stable id
  instead of a literal string.

### Changed

- The Lab list now shows four cards; the two new pages are pushed over the tab and back returns to
  the list like the 2.2.0 pages.
- The Lab plugin now requires `InferenceEngine`, so it installs after the engine provider and reads
  the engine's live status for the two text cards and pages.
- The About row shows 2.5.0.

### Tests

- 17 new JVM tests: 7 `LabTextTasksTest` (ids, caps, request tidying, cleanup idempotence and
  letter preservation, echo-arrow and quote stripping), 7 `LabTextRunnerTest` (model gate, belt
  validation, request parameters, engine failure, engine `no_output` vs a real failure, empty
  output, cancellation reaching `stop()`), and 3 `LabRunsTest` cases (kinds and sources, refusal
  codes, stop). `LabTasksTest` pins the four-task order and the six new copy
  keys.

### Limits

- Tashkeel and translation are the model's output. A 28M-350M model can be wrong, omit diacritics or
  mistranslate; the page says so and the result is editable before it is copied. The tasks need a
  chat model already imported, and they run at the speed of that model on the phone.

## [2.4.0] - 2026-12-12

The out-of-Play update watcher: an optional, off-by-default check of the project's public GitHub
releases, built for an APK installed outside Google Play. The app now declares five network
features: the four that start with a tap, and one optional update check that runs only while the
reader has switched it on. No new dependency, no telemetry, no account and no self-install. Full
record: [docs/85](docs/85-2.4.0-release-record.md).

### Added

- `core:runtime` update contracts: `UpdateRelease`, `UpdateCheckResult` (`UpToDate`,
  `Available`, `Failed`), the `offline_only | network | http | unreadable` failure ids,
  `UpdateChecker`, `UpdateSettings` and `UpdateVersions`/`isNewer` for strict semantic
  comparison.
- `GitHubUpdateChecker` in `:app`: one GET to GitHub's public `releases/latest` on
  `api.github.com` with the app's user agent, a 128 KiB response cap, 10 s/15 s timeouts, and a
  `STARTED`/`COMPLETED`/`FAILED` record in the on-device network log; offline-only refuses before
  a socket opens. Drafts and pre-releases are ignored; a release is announced only when its version
  is strictly newer than the installed one.
- Settings → Updates (door order 38): an off-by-default switch, a live door summary, Check now,
  the last-checked time, the result state and a link to the release page. On first enable the app
  asks the Android 13+ notification permission once and runs one check immediately.
- A separate `app_updates` notification channel. "A newer release is available" opens the public
  release page in the browser; the app never downloads or installs an update itself.
- `update_check` as the fifth declared endpoint in `app.json` (`api.github.com`,
  `userInitiated: false`, localised purpose in Settings → Privacy & data → Network log).

### Changed

- The About row shows 2.4.0; the Settings door list gains `settings.updates` between Advanced and
  About.
- `ClaimDivergenceTest` accepts a mixed endpoint set and still fails when the generated claim set
  or the public copy drifts.

### Tests

- 15 new JVM tests (5 `UpdateVersionsTest`, 6 `GitHubReleaseParserTest`, 4
  `UpdateServiceTest`) and 1 emulator test (`UpdateNotificationDeviceTest`: the posted
  announcement carries the release-page intent and its title), plus updated `AppConfigTest`
  (five endpoints, `update_check` is not user-initiated) and `ClaimDivergenceTest`.

### Limits

- The check reads the latest published GitHub release only; drafts and pre-releases are ignored, so
  a release must be published with the expected tag and assets. It does not use Play In-App Updates,
  downloads nothing and installs nothing.
- The on-open check runs at most once every 12 hours while enabled; a manual Check now always runs.
  With the switch off, no request is made, and offline-only blocks the check like every other
  request.

## [2.3.0] - 2026-12-12

The first feature release after the 2.2.9 trust series: it ships ONNX Runtime support behind the OCR
seam, the optional downloadable Arabic OCR Nano package in Lab → OCR, and the founder's 28M Arabic
Char Chat model as an explicitly experimental Library entry. No new permission, endpoint, telemetry,
ABI or store target: the app still makes four user-initiated network requests. Full record:
[docs/84](docs/84-2.3.0-release-record.md).

### Added

- **ONNX Runtime support behind the OCR engine.** `engine:ocr` gained the Arabic OCR Nano port —
  bidi/NFC reordering, the character table, the grayscale page, detector post-processing, reading
  order, CTC line decoding and the `LabOcrService` implementation. ONNX Runtime is the **1.28.2** the
  already-shipped sherpa-onnx 2.0.1 AAR packages (still exactly one `libonnxruntime.so` in the APK);
  the port reaches it through the project's own JNI bridge `libsirrak_onnx.so`, which resolves the
  ORT C API with `dlopen`/`dlsym` from the vendored 1.28.2 C headers (MIT). No Gradle module,
  dependency, endpoint or licence was added.
- **The Arabic OCR Nano package is optional, verified, resumable and removable.** Lab → OCR offers
  one download: the three published files (detector, recogniser, vocabulary) from the project's
  Hugging Face repository, 7,464,151 B total. The installer streams each file through the audited
  `model_download` transport, keeps a cancelled `.part` and resumes it with a range request,
  verifies byte count **and** SHA-256, requires 16 MiB of free space beyond the package, refuses
  every fetch under offline-only, stages the package and moves it into app-private storage only after
  all digests match; removing the engine deletes it whole. The page names the source repository and
  the CC BY-SA-4.0 weight licence, and never claims better accuracy.
- **A host router keeps the built-in engine as the fallback.** The Lab still names only
  `LabOcrService`; the app prefers the installed Nano package, opens it lazily, serialises
  extraction behind one mutex, and falls back to Tesseract4Android when the Nano path reports a typed
  failure. With no package installed the page reads exactly as in 2.2.x.
- **The founder's 28M Arabic Char Chat model is a curated, experimental Library entry.** The sixth
  catalogue entry (`ahmadsy/arabic-char-chat-28m`, Q8_0 GGUF, 35,755,328 B, Apache-2.0, 512-token
  context) carries an experimental badge in the row and a note in the detail sheet, shows its source
  link, and is filtered out before `ModelRecommender` chooses a recommendation. It is neither
  bundled nor the app-wide default.
- **Research records and host tooling.** [docs/82](docs/82-ocr-nano-host-experiment.md) gained the
  Android follow-up, [docs/83](docs/83-safetensors-host-experiment.md) and `tools/safetensors`
  record the founder checkpoints, and `tools/ocr-nano` keeps the reproducible host pipeline and
  golden fixtures. The pure-JVM `SafetensorsFile` reader (21 tests) is research support only: the
  phone runtime stays GGUF.

### Changed

- **fp32 is the shipped OCR pair, because it measured 2.4× faster here.** On the same committed page
  (2480×3508, 20 lines) through the same engine, int8 took 8.21 s and fp32 3.36 s (2.86 s best), with
  identical raw CER (0.49 %) and marks-removed CER 0.25 % versus 0.37 % — one mark, not robustness.
  The installer therefore advertises the 7,464,151-byte fp32 package; [docs/82](docs/82-ocr-nano-host-experiment.md)
  §15 records the table and the file-size alternative.
- **The release notes and all version-bearing copy read 2.3.0 / versionCode 39**; the signed APK is
  165,183,133 B (157.53 MiB) and the Play AAB is 73,959,039 B (70.53 MiB).

### Tests

- JVM suite grows from 1,339 to **1,399 tests, 0 failures, 0 errors** (lint 0 errors / 61 warnings):
  33 new `engine:ocr` port tests (43 in that module), 6 `core:lab` installer tests, 21
  `core:models` safetensors reader tests — 60 new tests in all — and the updated catalogue-order and
  model-card suites.
- `NanoOcrDeviceTest` (2, updated): the installed package reads the shared page 20/20 lines at raw
  CER 0.49 % and marks-removed CER 0.37 %, 2.86 s on the emulator; a missing package maps to
  `model_missing`.
- `OcrNanoInstallDeviceTest` (new, 2): the real Hugging Face download (7,464,151 B), size and digest
  verification, install, page read at raw CER 0.49 % and the offline-only refusal with
  `offline_mode`.
- Screenshot baselines regenerated at 1.0, 1.3 and 2.0 from the signed 2.3.0 build (5/5 screens,
  distance 0).

### Limits

- The update watcher is **not** in this release; it is planned for 2.4.0. 2.3.0 has no update check,
  no notification and no fifth endpoint.
- Instrumentation runs on debug builds; the release binary's OCR path was walked by hand (download
  through the UI, extraction, no fallback warning) and its native payload is gated, but the shipped
  minified binary is not driven by connected tests.
- Every device claim is an emulator claim; the package was not tested on a physical phone.
- One clean page is measured, not photographs or multi-column layouts.

## [2.2.9] - 2026-12-12

The ninth trust release after the 2.2.0 audit ruling ([docs/72](docs/72-audit-2.2-council.md)): it closes ranked program item 13 and the deliverable part of item 14. No new feature, endpoint, permission, model, dependency or licence; every device claim is an emulator claim on sirrak36.

### Fixed

- **The OCR editor stays above the soft keyboard (A11Y-P1-04).** The shared `PageScaffold` puts its body column under `Modifier.imePadding()`, so a Lab OCR page whose result field takes focus is inset above the on-screen keyboard instead of being covered by it. Every pushed page that uses the scaffold inherits the inset; pages with their own scroll container keep their behaviour. The API 36 AOSP emulator has no soft keyboard, so the inset is proven at the modifier level and the keyboard walk stays an evidence debt.
- **The Lab result field keeps its own direction on an English UI (A11Y-P1-06).** The field now carries `textStyle = typography.bodyLarge.copy(textDirection = TextDirection.Content)` inside RTL chrome, so extracted Arabic aligns by its first strong character while the surrounding labels stay in the interface direction. Device-proven on the release-signed build by an ink centroid of 0.467 in the English context versus 0.528 in the Arabic one.
- **Attached images are decoded off the main thread (PM-P1-2).** `ChatStore.prepareImageInputs` wraps the staging-file read and the image preparation in `withContext(Dispatchers.Default)`, so the chat does not wait behind a photo decode; the vision tests assert the `DefaultDispatcher-worker` thread.
- **The language segmented values no longer ellipsize.** «تلقائي — لغة رسالتك» / "Automatic — your message language" are now «تلقائي» / "Automatic"; the explanatory sentence under the control is unchanged.
- **The Lab audio card prints its real limits (A11Y-P2-01).** The card rendered the raw `%1$d` / `%2$d` placeholders because the limits string was formatted without its arguments; it now formats the one limits owner (`LabAudioLimits`: 10 minutes / 100 MiB) in both languages, and a device test asserts the formatted line and the disappearance of the placeholder.

### Changed

- **Cold start is measured on the release build (PM-P1-1).** Five cold launches of the final signed build gave `TotalTime` 2330, 1796, 1712, 1665 and 1664 ms (the first after install is the outlier; the steady value is ≈1.7 s). No startup work moved, so these are the baseline the next performance work must beat.
- **Text-scale screenshot baselines, and the artifact they expose (A11Y-P1-03).** `scripts/ui-regression.ps1` gained `-FontScale`: 1.3× and 2.0× runs write their own checked-in baselines and restore the device font scale, and navigation taps by accessibility text so the bar and segmented control are hit at any scale. All three baselines (1.0, 1.3, 2.0) are committed. The 200 % artifact itself is not fixed — the bottom-navigation label «الإعدادات» ellipsizes to «الإعداد…» — so the item is narrowed and carried to 2.3.0.
- **Store screenshots have real 2.2.9 provenance (CC-P1-2).** All eight Play frames were re-captured from the final signed APK on emulator-5554 (1080×2400), `store/screenshots/README.md` now records the artifact digest, the capture device and date, per-frame acquisition notes and the digest of every file, and the 720×1280 site copies were regenerated from them.
- **Data-safety text and claims corrected (CC-P1-5, CC-P1-3).** A pasted direct-link model download shares the `model_download` endpoint id with catalogue downloads, so the data-safety table now places it in that row instead of claiming a separate `direct_link` log entry; the four user-initiated features and the two that send user input are stated exactly. Version-bearing claims read 2.2.9 / versionCode 38 and are re-validated by the claim, store and site gates.

### Tests

- `LabResultDirectionDeviceTest` (new, 2): the OCR result field re-aligns by content in an English direction context and in an Arabic one.
- `LabOcrScreenDeviceTest` (3): the Lab task list prints the audio limits from `LabAudioLimits` and the page keeps its announced states.
- Connected suite on the release-signed, R8-disabled build of the same source: 9/9 PASS. TessOcr device runs: printed page listening 20 lines / CER 1.26 %, photo page 20 lines / CER 1.13 %. The JVM suite grows from 1,338 to 1,339 tests, 0 failures: `ChatStoreVisionTest` gains one case asserting image preparation runs on the default dispatcher.
- Checked-in baselines: `scripts/ui-baseline/font-130/` and `font-200/` (5 screens each) and a corrected design-scale `library-media` capture.

## [2.2.8] - 2026-12-11

The eighth trust release after the 2.2.0 audit ruling ([docs/72](docs/72-audit-2.2-council.md)): it closes ranked program items 11 and 12. No new feature, endpoint, permission, model or licence; every device claim is an emulator claim on sirrak36.

### Fixed

- **Busy voice rows stop accepting taps (IX-F-12, SC-C-16).** Importing model files, installing one from a source and deleting one are writes, and the Settings → Voice card accepted a second tap in the middle of any of them: a duplicate import could start on top of a running job, a selection could change while the engine was opening a file, and a tap on a busy row looked accepted but did nothing. The card now has one busy rule — file import, engine retry and the acquisition controller's `installing` state — and feeds it as `enabled` to the add-model row, every installed model row, their delete buttons, the retry row and the source sheet's file option. `SettingsRow` gained an `enabled` argument that drops the handler, paints the row at the disabled alpha and adds `Modifier.semantics { disabled() }`, so TalkBack reports the row as disabled instead of silently ignoring the tap.
- **A failed dictation-engine load says why and retries in place (SC-N-03).** A model the engine could not open left Settings → Voice on «تعذّر التحميل» with no reason and no action, and the chat strip's settings door pointed at the app's notification settings even for a load failure. The card now shows the load-failure reason as a polite live region and a «إعادة محاولة التحميل» row that calls the engine's own `load(model, language)` while the page stays open; the retry shares the busy rule. In the chat strip, the settings action is derived from the failure code: permission failures keep the app-settings door, an engine-load failure offers «فتح إعدادات الصوت» and pushes Settings → Voice, and every other code has no door.
- **Cancelling the model picker is silent (IX-F-08).** Choosing no file used to print «لم يتم اختيار ملفات.». An empty picker result is a cancel, not a failure, so the import callback now returns before setting any failure; a file that was chosen but cannot be read still gets its own note. Device walk: the system picker's back button returns to the Voice page with no failure line.
- **A finished download opens Library › Downloads (IX-F-10).** The download notices for a completed, not-installed or failed model opened the app at its last destination, so the row they were about was not on screen. Their pending intents now carry a stable landing key (`NotificationLanding.LIBRARY_DOWNLOADS`), the completed/not-installed/failed notices pass it, and the host resolves it on `onCreate` and `onNewIntent` by opening `LibrarySegmentRequest.DOWNLOADS` and selecting the Library. Unknown or absent keys are ignored; speech-model and embedding results keep the plain open. Device walks: a plain cold start and an unknown key land on Home; `library.downloads` lands on Library › «التنزيلات» both cold and warm.

### Tests

- `NotificationLandingTest` (new, 3): landing keys resolve to their destination and segment, unknown/absent keys are ignored, keys stay unique.
- `DictationActionsTest` (5): each failure reason maps to its route; a null reason maps to none.
- `VoiceSettingsRecoveryDeviceTest` (new, 2): a failed engine load names its reason and retries in place with one load; a disabled settings row is announced as disabled. Suite grows from 1,333 to 1,338 tests.

## [2.2.7] - 2026-12-11

The seventh trust release after the 2.2.0 audit ruling ([docs/72](docs/72-audit-2.2-council.md)): it closes ranked program items 9 and 10. No new feature, endpoint, permission, model or licence; every device claim is an emulator claim on sirrak36.

### Fixed

- **The Lab speaks every OCR phase, not only its audio task (A11Y-P1-02).** The OCR page announced nothing to TalkBack: a run that started, finished, failed or found no text changed silently. Each phase now goes through the shared `AnnounceOnce` primitive the chat and audio surfaces use, the visible working line, the failure line, the empty-result line and the preview-failure line are polite live regions, and the copy confirmation in `LabResultActions` is one too, so both Lab tasks read it without moving focus.
- **An OCR run can be stopped from its own page (IX-F-07, A11Y-P2-07).** The only way out used to be leaving the page, which kept the run alive in the app scope and left the working screen with no stop. The working state now shows «إلغاء»: the app-scoped owner cancels the draft (the page-scoped fallback cancels its own job), the page says the extraction was cancelled, and «صورة أخرى» stays disabled while a run is in flight instead of discarding it.
- **A preview that cannot be decoded says so (SC-N-04).** The page used to leave an unexplained gap above an enabled action; it now names the failure in one line.
- **Lab audio re-reads availability when it resumes (SC-N-08).** Availability was one snapshot per composition, so a speech model installed from Settings while the page was open never reached the card. The page now re-reads it on `ON_RESUME`, the same pattern the Library uses for a system setting.

### Tests

- `LabOcrRunnerTest` (+1): a cancelled run returns to idle instead of spinning.
- `LabOcrScreenDeviceTest` (+2): the working line, failure line and copy confirmation carry polite live-region semantics; «صورة أخرى» is disabled during a run; cancel returns the page to idle with a live-region sentence; a failed extraction is a live region.
- `LabAudioAvailabilityDeviceTest` (new, 1): an availability snapshot is refreshed when the page resumes. Suite grows from 1,332 to 1,333 tests.

## [2.2.6] - 2026-12-11

The sixth trust release after the 2.2.0 audit ruling ([docs/72](docs/72-audit-2.2-council.md)): it closes ranked program item 6, the residual of `SI-P0-1`. No new feature, endpoint, permission, model or licence; every device claim is an emulator claim on sirrak36.

### Fixed

- **Offline-only now owns every transfer, not only the model download.** Turning the switch on cancelled the queue's active download (2.2.1), but a speech-model install and an embedding install run on their own acquisition scopes and kept issuing the remaining file GETs. The privacy switch now cancels both owners as well, and each cleans its partial file; the speech installer and the embedding acquirer also re-check the policy before every fetch, so a late cancellation cannot leak another request.
- **The download queue consults the same policy before it starts.** The bridge is given the policy seam and answers a start with a typed "blocked" outcome instead of handing the transfer to the downloader to fail; the queued row keeps its place and its bytes, and the Library says «التطبيق في وضع عدم الاتصال.» rather than leaving the tap silent. Leaving offline-only releases the parked queue.
- **A queue row's byte count now matches the bytes on disk.** After a restart, a staging cleanup or a cancel through another layer, the serialized row could still name bytes whose `.part` file was gone, so the Library promised a resume point that did not exist. The port now reports the staging file length (or 0), and the bridge reconciles every unfinished row after loading the queue; a row with no file shows 0 B, and a port that cannot tell leaves the saved value alone (SI-P0-1).

### Tests

- `DownloadBridgeTest` (+2): a blocking policy parks the pump and answers a start with the typed outcome, then releases the same row when the policy clears; loading a queue replaces stale bytes with the staging file's real length.
- `StartReportClassificationTest` (+1): a blocked start is classified as its own sentence, not as a queue event.
- `DownloadQueueTest` (+2): reconciling may move a waiting row's bytes down to the file, and never touches a running row.
- `SpeechInstallerPolicyTest` (new, 2): flipping offline-only between two files stops the remaining GET and clears staging; cancelling while the first GET is in flight stops the install with one request. Suite grows from 1,325 to 1,332 tests.

## [2.2.5] - 2026-12-11

The fifth trust release after the 2.2.0 audit ruling ([docs/72](docs/72-audit-2.2-council.md)): it closes ranked program item 5 (`J-P0-2`). No new feature, endpoint, permission, model or licence; every device claim is an emulator claim on sirrak36.

### Fixed

- **A Lab job no longer dies with its page.** OCR and audio-file transcription used to run inside the page composition: system back cancelled the engine, rotation restarted or discarded the work, process death kept nothing, and an edited result existed only in a composition variable. The runs now belong to the app: a serialized draft (kind, status, source, text, known failure id) is written to one atomic file, the Lab list shows the last jobs with their real status, and a draft opens a dialog with the full text, copy and share. A record left RUNNING by an earlier process is shown as interrupted instead of pretending to still work; the audio source URI is kept for a retry; a cancelled job is recorded as cancelled (J-P0-2).
- **The audio leave guard tells the truth.** With an app-scoped run, leaving the page no longer cancels the transcription, so the confirmation now says the work continues in the background and appears under Recent work; the cancel button stays, and cancelling records the cancelled draft.

### Tests

- `LabDraftTest` (6): round trip including the audio source, tolerant decode of missing/foreign/corrupt files, one unreadable entry does not discard the rest, duplicate ids and the 20-record cap, interruption of a stale RUNNING record, upsert/remove.
- `LabRunsTest` (9): a run survives its caller and lands in the store, known and unknown engine failures keep their reason, the audio draft keeps its source URI, an edited text is debounced and flushed, cancelling stops the run and keeps the cancelled record, cancelling a finished job changes nothing, a stale RUNNING record starts interrupted, discard rewrites the file. Suite grows from 1,310 to 1,325 tests.

## [2.2.4] - 2026-12-11

The fourth trust release after the 2.2.0 audit ruling ([docs/72](docs/72-audit-2.2-council.md)): it closes ranked program item 8 (`SI-P1-4`). No new feature, endpoint, permission, model or licence; every device claim is an emulator claim on sirrak36.

### Fixed

- **A failed restore can no longer leave half the data replaced while claiming nothing changed.** The verified files used to be written onto the live data one by one; a write failure at any entry ended the restore, but every earlier file had already been overwritten, and the page said «لم يتغيّر شيء». The move is now journaled: each existing target is renamed into a rollback directory before its replacement is renamed in, and any later failure replays the journal in reverse before the user is told the restore failed. A target that is not a regular file is refused before it is touched (SI-P1-4).
- **A restore that cannot fit is refused before it starts.** `BackupArchive.restore` now preflights the free space of the data directory against the archive plus a 32 MiB margin and refuses with `STORAGE_LOW`; the failure copy became direction-specific, so `RESTORE_WRITE_FAILED` says the previous data was put back and the new `RESTORE_ROLLBACK_FAILED` is the only sentence that does not promise an untouched app.

### Tests

- `BackupArchiveTest`: a blocked target (a directory where a file must go) makes the second entry fail after the first was moved; the first original is restored and no partial new file remains; the free-space margin is checked at the boundary. Suite grows from 11 to 13 tests.

## [2.2.3] - 2026-12-11

The third trust release after the 2.2.0 audit ruling ([docs/72](docs/72-audit-2.2-council.md)): it closes ranked program items 3 (`J-P0-1`) and 7 (`SI-P1-3`). No new feature, endpoint, permission, model or licence; every device claim is an emulator claim on sirrak36.

### Fixed

- **The first-run model download is now an ordinary queued transfer.** Onboarding used to call the downloader directly, so its transfer had no durable row: no Library › Downloads entry, no pause, no survival of a process death, no result notification, and the adoption of the finished file lived in a feature module. A new core seam, `DownloadQueueService`, lets `feature/models` enqueue through the host `DownloadBridge` instead; `ModelAdoptionCoordinator` remains the only adoption owner. A confirmed skip cancels that same row, and the byte count, pause and resume are the queue's (J-P0-1).
- **An install failure is no longer called a download failure.** A verified download whose import is rejected kept its ~100 % bar even though the staging file was deleted, and the app said «لم يكتمل التنزيل» with a generic reason. The row now records `import_failed` with zero bytes, names the real stage, offers «إعادة التنزيل» (the transfer really restarts), and posts a distinct «تم التنزيل لكن لم يُثبَّت» result notification (SI-P1-3).

### Tests

- `DownloadBridgeTest`: the feature-facing `DownloadQueueService` seam enqueues, starts, exposes and cancels the host row; suite 44 tests.
- `DownloadResultDecisionTest`: an `import_failed` transition is `NOT_INSTALLED`, not a failed download; suite 5 tests.

## [2.2.2] - 2026-12-11

The second trust release after the 2.2.0 audit ruling ([docs/72](docs/72-audit-2.2-council.md)): it closes the open P0 and the two first-viewport gaps the council ranked next. No new feature, endpoint, permission, model or licence; every device claim is an emulator claim on sirrak36.

### Fixed

- **A READY transcript no longer hides that it may cover only 29.5 s.** Audio items transcribed before 2.2.0 stored their text without recording how much of the file it covered, so a longer item showed «النص جاهز» and fed that fragment to the assistant. `MediaRecord` gains `transcriptCoverage`: absent in old index files (they load unchanged as `UNKNOWN`, no migration), written as `COMPLETE` by every new successful transcription. An unverified row says so in its status line, opens with an explanation, and offers the re-transcribe action; re-running removes the old retrieval document first, then indexes the new full transcript (state-integrity P0-2).
- **Onboarding's decisive action is always on screen.** Step 3 used to put «تنزيل النموذج الموصى به» below the first viewport at 640 dp, so the page read as information and the only way forward was an unprompted scroll. The step content now scrolls above a pinned action bar holding download/finish, back and later; the download action is disabled while a transfer is active (fresh-install C2; screens C-02).
- **«احصل على نموذج» lands on a model.** With nothing installed, Library › Models used to open on the engine card, empty rows and a notification note, with the first catalogue card below the fold. The catalogue section now comes first in that state, so the first card and its download action are visible without scrolling; the engine and on-device empty card follow it (fresh-install C3; screens C-03).

### Tests

- `MediaStoreTest`: an index file without `transcriptCoverage` loads as `UNKNOWN`; a `COMPLETE` value round-trips.
- `MediaLibraryTest`: a new audio import records `COMPLETE`; retrying a legacy `UNKNOWN` record removes its stale RAG document, replaces the text and records `COMPLETE`.

## [2.2.1] - 2026-12-11

The trust patch after the eight-seat 2.2.0 audit (reports in [docs/audit-2.2/](docs/audit-2.2/), ruling in [docs/72](docs/72-audit-2.2-council.md)): every fix below removes a moment where the shipped app disagreed with what it showed the user. The feature work 2.2.0 shipped is unchanged; no endpoint, permission, model, catalogue row or licence changed. Every device claim below is an emulator claim on sirrak36; no physical-phone behaviour is asserted.

### Fixed

- **The Lab audio dead end.** The missing-model action pushed a page id no plugin contributes, so the shell silently closed the stack and the tap returned the reader to the Lab list — while the sentence beside it named the Library, which cannot provide a speech model at all. The button now opens **Settings › Voice**, where «إضافة نموذج إملاء» actually lives, and both sentences say so (audit fresh-install P0 C1; interaction F-01; a11y P0).
- **Leaving a running transcription.** System back and the page back button now ask before discarding a run; confirming cancels it and keeps no text. «إلغاء» immediately shows «جارٍ الإلغاء…» and disables itself, and cancellation is honoured at the first suspension boundary after decoding instead of running on silently (journey P0-2; interaction F-02; perf P1-3/P1-4).
- **The first-run download cannot become a phantom.** Skipping onboarding while its transfer is running now asks first, and confirming cancels the transfer; the notification «إلغاء» action also cancels a first-run transfer that no queue row owns, instead of doing nothing while bytes kept arriving (journey P0-1, phase 1 moments 5–8).
- **Offline-only mode no longer leaves a running row.** The switch cancels through the persisted queue when a row owns the transfer, so the Library cannot show an ACTIVE download that no service is serving (journey P1-2).
- **Library › Downloads rows act.** An installed row opens the same model detail page as النماذج instead of being a button that does nothing (interaction F-03). «إلغاء» asks first and says that pause keeps the downloaded bytes (F-04). A queued row no longer promises an automatic start when no download is running (F-11).
- **The Hugging Face downloads notice and button.** The notice names Library › Downloads, and the button that had been compiled out opens that segment (interaction F-05).
- **Honest readiness and spelling.** The Lab audio card says «يحتاج نموذجًا» instead of «جاهز» until a speech model is installed (a11y P1-01); the card 10/100 limits use formatted numbers instead of Arabic-Indic digits; «سرّاق» ("thief") is corrected to «سِرِّك» in four voice consent/read-aloud strings, and the missing-kasra spelling in onboarding is corrected; the Privacy screen and onboarding now count **four** user-started network purposes, matching About and the shipped policy (screens N-01, N-02).
- **The Lab speaks to TalkBack.** Start, phase change, completion, failure and cancellation of an audio transcription are announced once through the shared accessibility primitive, and the result/error text is a polite live region (a11y P1-02).

### Changed

- Version 2.2.2 (versionCode 31); the hosted product version follows the build.
- Three dead page ids (MODELS, DOWNLOADS, MEDIA) are removed from the page registry, so the class of "push an id nobody contributes" now fails at compile time instead of silently closing the page stack.

### Tests

- The JVM suite and gate numbers are recorded in [docs/73](docs/73-2.2.1-release-record.md); the five-screen UI baseline was refreshed for the Lab card copy. The new JVM test is LibrarySegmentRequestTest (one-shot request, newest wins, out-of-range refused); the Lab device test was renamed to assert the Settings › Voice destination.

### Not shipped - recorded, not hidden

- The remaining audit P1/P2 findings are ranked in [docs/72](docs/72-audit-2.2-council.md) for 2.2.2: onboarding step-3 CTA below the first viewport, Library models first viewport, silent OCR preview failure and no OCR cancel, dictation picker-cancel shown as an import failure, notification tap not landing on the Library, busy voice rows ignoring taps, Lab availability read once per composition, and the actionless speech-load failure row.
- Emulator-only: TalkBack announcements were added from the shared primitive and code review, not listened to on a device; no physical-phone performance, thermal, battery, keyboard or voice-quality claim is made.

## [2.2.0] - 2026-12-11

The Lab release (plan: [docs/69](docs/69-lab-2.2.0-plan.md); record: [docs/71](docs/71-2.2.0-release-record.md)): a fourth bottom tab for offline extraction tasks, started with two tasks — reading text from an image and turning a saved audio file into text — plus the fix for the Library's 29.5-second audio truncation. Translation is deferred to 2.3 behind its quality gate and image generation is out of scope. Every device claim below is an emulator claim on sirrak36; no physical-phone behaviour is asserted.

### Added

- **The Lab tab.** A fourth destination between Library and Settings, listing only tasks implemented in this build. No disabled card, no "coming soon" row, no placeholder page. `feature/lab` registers the task list and both task pages; a missing task can no longer leave a dead card behind.
- **Text from an image.** Gallery or camera input, Tesseract 4.9.0 on the device, Rec. 601 grey with a 48 px box-blur illumination flattening, long side capped at 3,500 px, single-block page segmentation. The Arabic model (1,432,056 B) is bundled in the APK and installed into app-private storage on first use; no download and no network request is involved. The result is editable text with copy and share.
- **Text from an audio file.** One file (wav, m4a, mp3, ogg) up to 10 minutes and 100 MB, decoded on the device to PCM16, transcribed in 20-second windows with a 1-second overlap, joined by suffix/prefix overlap de-duplication (12 words, folded diacritics/tatweel/digits/punctuation). Progress is "part i of n" with a determinate bar, the task is cancellable, and the file is not kept.
- **A bounded long-audio policy.** `LongAudioPolicy` and `TranscriptMerger` live in `core/speech` with their own tests, so the window arithmetic and the merge are unit-tested rather than buried in the screen.

### Changed

- **Version 2.2.0 (versionCode 29).** The universal APK carries the OCR native libraries and grows to about 156 MiB; a per-device Play install grows by about 9 MB on arm64.
- **The Library's Media transcription uses the same windowed transcriber.** A long recording now produces a full transcript instead of a 29.5-second fragment.
- **The UI regression baseline is four-tab and five-screen.** `lab-tasks` was added; the tab tap fractions are 0.125 / 0.375 / 0.625 / 0.875 of the width in RTL order.
- **Store and site copy** describe the Lab, the two tasks and the bundled 1.4 MB reading model, and the old "no model is bundled" sentence is corrected to "no chat or speech model is bundled".

### Fixed

- **Long audio stopped at 29.5 seconds.** The pinned sherpa-onnx 2.0.1 AAR accepts at most 3,000 frames of 10 ms (minus 50 frames of padding), so the offline recogniser returned only the first 29.5 seconds of any longer input. The windowed path removes the ceiling: a 120 s fixture yields 7 windows and the full 1,102 characters, and a 531.7 s fixture yields 28 windows and 4,961 characters with the recording's tail present.

### Tests

- 1,301 JVM tests, 0 failures, 0 errors (minimum 950); lint 0 errors / 60 warnings. New coverage: `LongAudioTest` (window arithmetic and end alignment), `TranscriptMergerTest` (overlap folding and de-duplication), `LabAudioTest` (failure ids and limits), `LabAudioRunnerTest` (runner states), `MediaAudioChunkingTest` (a 60 s file produces four windows plus `part4`), plus the Lab OCR and copy tests committed with the task shell.
- Device instrumentation on `emulator-5558`: `LabAudioDeviceTest` 4/4 (URI decode with four windows, an 11.8-minute file refused in under 8 s before the engine is called, missing-model Library callback, page render/copy), `LabOcrScreenDeviceTest` 2/2, `TessOcrDeviceTest` 3/3.
- Release gates: `release-check.ps1 -Serial emulator-5558` 12/12 gates and 1,301 JVM tests; store 79 checks; site 282 checks; five-screen dHash at distance 0; `claims.ps1 -Check` and `check-copy.ps1` green.

### Not shipped - recorded, not hidden

- **Translation is not in 2.2.** It is deferred to 2.3 behind the E3 quality gate; no translation UI ships in this release.
- **Image generation is out of scope** and not planned into 2.3.
- **Arabic OCR quality is measured only on committed fixtures.** A real book page, receipt or low-light photo may be worse; the copy avoids promising a perfect copy, and the app says tables, multi-column pages and handwriting are out of scope.
- **The E4 memory target (≤250 MB RSS) was not demonstrated.** Instrumented process peaks were 488 MB (engine test) and 572 MB (UI test) for OCR and 745 MB RSS for the audio path; these are upper bounds including the test harness, recorded as not proven in docs/71 §7.
- **No physical phone was measured.** Speed, thermal behaviour, battery use and real-camera photos remain unmeasured under the emulator-only decision.

## [2.1.0] - 2026-12-10

The founder-report release (plan: [docs/66](docs/66-2.1.0-download-feedback-and-model-sources.md); record: [docs/67](docs/67-2.1.0-release-record.md)): the three gaps he reported after testing 2.0.0 on 2026-12-10 — downloads that reported nothing when they started or finished, speech and embedding models that could only be imported from files the user was assumed to already own, and a Hugging Face browser without filters. Every device claim below is an emulator claim on sirrak36; no physical-phone behaviour is asserted.

### Added

- **Download results you can see.** A finished or failed download now posts one silent, auto-cancel notification, separate from the progress notification: success names the model and opens the app, failure says the download did not finish and opens the download row. The Library states the same outcome in-app. The decision is pure and unit-tested (`DownloadResultDecisionTest`), and the notifier is seeded on start so a process launch never announces old rows.
- **Notification-permission recovery.** When notifications are denied, blocked at app level, or the download channel is off, the Downloads page carries one persistent card that says what is lost and a button that opens this app's notification settings; a start attempt in that state says plainly that the transfer continues in-app only.
- **Consent-aware retry and resume.** Retry and resume go through the same classifier as a first start: started on Wi-Fi, waiting for Wi-Fi, or the metered-consent dialog. A retry can no longer silently do nothing on mobile data.
- **Speech model sources.** The dictation card offers three sources: files on the device, a Hugging Face repository, or a direct `.zip` link. A repository is listed through the Hub API; the sherpa-onnx Whisper set is detected from the file list with explicit precision variants; the archive is checked for the named files, size and SHA-256 before the existing store imports it atomically and selects the model. Result notifications name the installed model. Wi-Fi-only and offline mode are explicit refusals; `.tar.bz2` is refused with a specific unsupported-format sentence.
- **Embedding model sources.** The Advanced card offers the same three sources for the single `.litertlm` file the existing store already validates; only `.litertlm` is listed, a link must be https and end in `.litertlm`, the 1.2 GB cap applies, and the display name is kept instead of showing the fixed file name.
- **Hugging Face discovery.** Search is filtered by resource kind (chat GGUF, speech, embeddings) and by task, language and sort, plus a speech technique (Whisper / sherpa-onnx) for the speech kind. Every state (loading, empty, error, read-only) is localised in Arabic and English; resources the app cannot install yet are shown read-only, never with a download button.
- **A fourth user-initiated network request** is declared for a pasted direct link in the endpoint registry (`app.json`), the generated claim set, Play data-safety, the website policy (version 4) and `PRIVACY.md`; a direct-link request never carries the Hugging Face token.

### Changed

- Version 2.1.0 (versionCode 28).
- The dictation status row says an installed model "loads on first use" instead of a bare "not loaded"; the model, size and language rows are unchanged.
- An installed embedding model shows the name it was imported with instead of the fixed internal file name.

### Tests

- 1,235 JVM tests, 0 failures, 0 errors (minimum 950 from `store/store-spec.json`); the new tests are `DownloadResultDecisionTest` (4), `EmbeddingSourceParserTest` (7), the Hugging Face revision/status cases in `HfClientTest` (3) and the embedding display-name case (1), together with the 9 new `SpeechArchive`/`SpeechVariants`/`SpeechSources` cases committed with the acquisition core.
- Emulator evidence (docs/67 §5, `build/evidence-2.1/`, git-ignored): denied/granted notification paths, progress/completion/failure notifications, retry on restored Wi-Fi, Hugging Face repository listing and install of Whisper `csukuangfj/sherpa-onnx-whisper-tiny` (98.8 MiB) with notification 4105, embedding `litert-community/embeddinggemma-2-740m-litert-lm` (485 MB) with notification 4107 and the load-check, direct-link and offline refusals, and the Hugging Face speech filters with results.

### Not shipped - recorded, not hidden

- Other hubs (Ollama, ModelScope) and GitHub releases that publish only archives other than `.zip` are not supported; the link dialog says so instead of failing obscurely.
- No speech engine other than the existing sherpa-onnx Whisper integration and no embedding format other than `.litertlm` is claimed.
- Multi-file speech packages are downloaded and verified as one package on an app-owned scope; leaving Settings does not cancel a started install, but process death re-downloads (no partial install is ever left behind).

### Limits

- Emulator-only: no phone performance, thermal, battery, keyboard, TalkBack or voice-quality claim.
- Notification text follows the device locale (English on `sirrak36`) while in-app UI is Arabic — the same known nuance as model-download notifications.
- The Hugging Face budget is anonymous and debounced; a large result set is loaded page by page and "more results" is explicit.

## [2.0.0] - 2026-12-09

The platform release under the emulator-only decision (design and refusals: [docs/64](docs/64-2.0.0-platform-amendment.md); record: [docs/65](docs/65-2.0.0-release-record.md)): **bounded continuation** is the one new major surface, and the other three approved 2.0 items are refused or deferred with the condition that would reopen each instead of being claimed. Every device claim below is an emulator claim on sirrak36; no physical-phone behaviour is asserted.

### Added

- **Bounded continuation.** If an answer is still streaming when you leave the app, a foreground service finishes it under one silent low-importance notification with **Stop**. It starts only on the transition out of a visible activity and only while a turn is streaming, hard-stops after five minutes, never starts inference, never asks the model anything and never writes a new turn. Stop and the hard bound use the same store path as the on-screen Stop button, so the partial answer is kept as stopped, not lost. If notification permission is denied Android suppresses the notification and the service still runs; a refused background start is silent and nothing crashes.
- FOREGROUND_SERVICE_SPECIAL_USE with a declared specialUse service subtype that states this exact contract; no other permission, endpoint or service changed.

### Changed

- Version 2.0.0 (versionCode 27). No other endpoint, permission, catalogue or licence change from 1.9.0.

### Not shipped - recorded, not hidden

- **GPU A/B refused for 2.0:** the approved admission condition (a second measured device and the phone SoC named) is unmet; an emulator host GPU is not a phone GPU. CPU-only stays.
- **ROLE_ASSISTANT session surface deferred:** its device matrix and Play pre-review cannot exist under the emulator-only, GitHub-only decision. The 1.9 ACTION_ASSIST entry remains the assistant surface.
- **Image generation closed as negative** at the model-licence step: no candidate that fits the 6 GB target is licence-clean for shipping, so no engine, model, catalogue row or UI ships and no copy claims it.

### Tests

- 3 new JVM tests (ChatStoreContinuationTest) pin the seam: inactive before a send, active while streaming, inactive after it settles; the host stop goes through the store stop path and keeps the partial answer as stopped.
- Emulator pass (docs/60 section 2.0): notification and Stop action, background completion, the hard bound with a debug-only 15-second override, and the denied-notification path. The full test count and gate results are in [docs/65](docs/65-2.0.0-release-record.md).

### Limits

- The shipped bound is a five-minute constant; the same stop path was exercised on the emulator with a debug-only 15-second override. Five minutes of background decoding was not thermally or battery-measured on a phone - no phone exists in this programme.
- Notification copy follows the device locale, exactly as model-download notifications already do; the in-app language is separate.
- All numbers and screenshots are emulator-only.

## [1.9.0] - 2026-12-09

The measured release (plan [docs/58](docs/58-pocketpal-parity-plan.md) §17; record [docs/63](docs/63-1.9.0-release-record.md)): the four 1.8 deferrals, the two measured additions (A-2, A-7), the assistant entry, and the consequence of T5 — the model-chosen tool loop stays off. Every device claim below is an emulator claim on `sirrak36`; no physical-phone behaviour is asserted.

### Added

- **Share text into a fresh draft.** An `ACTION_SEND text/plain` from any app opens a new chat with the text in the composer. It is never auto-sent, the warm path is delivered to the running instance, and no permission or endpoint is involved.
- **Quick-settings tile.** A `TileService` opens a new, empty chat from the shade. It holds no inference, no service and no permission, and uses the PendingIntent launch on API 34+.
- **Local diagnostics report (A-4).** Settings can build a plain-text report from the device state the app already keeps (engine, models, storage, network log tail, settings) with an explicit share step; nothing is uploaded.
- **Two-model comparison with measured stats (A-2).** The retry door can re-ask the same question on another installed model; each attempt keeps its own engine-measured tokens, prefill and speed, and both sides print those numbers instead of estimates.
- **Full local backup and restore (A-7).** One versioned ZIP the user names and keeps, holding chats, attachments, the Library shelf, the document index and the main settings. The format is whitelisted: model weights, voice packs, the embedding bundle and the diagnostics log are never walked. Restore checks schema, package, newer-app refusal, paths, sizes and SHA-256 before it writes, extracts to staging, and shows a preview first; a failed restore changes nothing.
- **Assistant entry (`ACTION_ASSIST`).** Declaring the filter makes Sirrak a candidate in the system "Digital assistant app" picker; the user chooses it there, Android shows its own consent screen, and the gesture opens a new chat. No overlay, no VoiceInteractionService, no recognition service, no role request in code, and assist extras are ignored rather than read.

### Changed

- **The tool loop stays off.** 1.8's T5 gate failed (1.5B decision 27/40; 0.5B format 16/26 and decision 23/40); 1.9 ships the below-gate branch, so the three tools remain behind explicit buttons and no model-issued tool call is shown.
- Local search (A-3) now shows the matched excerpt and stops re-reading the transcript files on every query.

### Fixed

- The per-answer measurement line no longer disappears after a cold reopen: the durable transcript carries its own optional stats block (the export path already did), and the real-file round-trip test is the regression.
- The quick-settings tile's deprecated Intent launch is now guarded to pre-API 34 and lint-suppressed only there, so the release gate has 0 errors.

### Tests

- **1,134 JVM tests, 0 failures** across 13 modules (candidate tree); the release gates, copy lint, site/store/repo validators and the emulator regression run are recorded in docs/63. Device evidence for every 1.9 surface is in [docs/60](docs/60-emulator-only-evidence.md).

### Limits

- The backup excludes model weights, voice packs, the embedding bundle and diagnostics by rule (docs/59 §4.7); restore replaces matching paths and never merges two histories.
- The assistant entry is available only where the system offers the choice and the user makes it; the app does not request, prompt for or take over the role.
- All numbers and screenshots come from the emulator; there is no phone performance, thermal, battery, keyboard, TalkBack or voice-quality evidence.

## [1.8.0] - 2026-12-07

The moat-repair release (plan [docs/58](docs/58-pocketpal-parity-plan.md) Part 3 and §17; record [docs/62](docs/62-1.8.0-release-record.md)): one stored copy per document, five curated Arabic personas, three deterministic local tools behind explicit buttons, and two more release gates. T5 was measured on the emulator and **did not pass**, so the model-chosen tool loop stays off and 1.9 ships without it. Every device claim below is an emulator claim on `sirrak36`; no physical-phone behaviour is asserted.

### Added

- **One stored copy per document.** A document imported twice is now one file with one index: a migration moves existing duplicates to the single-copy layout (journal + SHA-256 check before deleting a byte), new imports never duplicate, and deleting media deletes its document with it. Documents attached to a chat are temporary by default and are removed with the chat; keeping one leaves it in the library.
- **Five curated Arabic personas.** معلّم، باحث، كاتب، مترجم and ملخّص are content records with a prompt, a greeting, three suggested questions and a recommended model, localised in Arabic and English. A seat writes the conversation's system prompt (it wins over the app/model default), is shown as a badge, and survives a cold relaunch; hand-editing the prompt drops the seat instead of silently reapplying it. No accounts, avatars or marketplace.
- **Three deterministic local tools behind explicit buttons.** Calculator (decimal arithmetic), Hijri↔Gregorian date conversion (arithmetic tabular calendar, may differ by a day or two from sighting calendars) and unit conversion (length, mass, temperature) recompute locally and show their result; there is no network tool and the curated allowlist is enforced by the executor.
- **Two more release gates.** A native-payload allowlist and a dead-code check now fail the release check when an unexpected native library or an unreachable production symbol appears.

### Changed

- Importing a document that already exists reuses the stored copy and reports it as the same document; the library no longer shows two rows for one file.
- The scanned-PDF limit is now explicit: extraction handles text-layer PDFs, DOCX, EPUB, Markdown and text, and **scanned PDFs are unsupported** (no Arabic-capable on-device OCR engine ships); the app says so instead of returning an empty result.

### Measured

- **T5 tool gate: failed.** 40 Arabic prompts per model through the shipped engine, greedy decoding, no grammar constraint: Qwen2.5-1.5B-Instruct format 26/26 but decision 27/40 (67.5%); Qwen2.5-0.5B-Instruct format 16/26 (61.5%) and decision 23/40 (57.5%); 0 allowlist violations. The gate needs ≥90% format and ≥70% decision on two models ([docs/t5-1.8](docs/t5-1.8/README.md), raw answers committed). Consequence: the model-chosen tool loop is not enabled; tools stay behind explicit buttons.

### Deferred

- The share target, the quick-settings tile, the A-3 local-search defect fix and the A-4 diagnostics export are not in 1.8.0. They are deferred in the docs/59 §8.4 drop order (A-4, then share target, then A-3) and re-slotted after this release; no public copy claims them.

### Tests

- New JVM tests cover the single-copy migration and rollback, the media document lifecycle, the persona content records and precedence matrix, the three tools and the allowlist executor, and the two new release checks. Device evidence is the emulator set in [docs/60](docs/60-emulator-only-evidence.md).

### Limits

- Tools are deterministic and local but not model-selected in this release; the T5 numbers are emulator measurements of shown models, not phone claims, and the date conversion is arithmetic Hijri rather than a sighting calendar.

## [1.7.0] - 2026-12-07

The read-aloud release (plan [docs/58](docs/58-pocketpal-parity-plan.md) Part 2; record [docs/61](docs/61-1.7.0-release-record.md)): answers can be read aloud by the speech engine the user already has installed, never by a voice Sirrak ships and never by a network voice. This is the fallback branch of the approved plan with a recorded amendment (§6 of the record) and is marked experimental pending founder ratification. Every device claim below is an emulator claim on `sirrak36`; no physical-phone behaviour is asserted.

### Added

- **Read an answer aloud with the device's own voice.** An answer action plays or stops speech; it appears only when an installed Arabic voice can synthesize offline (the docs/59 §4.4 rule, unit-tested as a pure selection function). Settings names the installed engine, or the exact obstacle with a Re-check button; a synthetic-speech disclosure says no voice is shipped and nothing is sent to a server. Leaving the app stops the audio, and a slow or missing engine leaves no dead button: the state is `Checking`/`Unavailable` and the action is absent.
- **Recovery without a restart.** Installing an engine or voice and tapping Re-check moves the card from unavailable to ready in one rebind; the same path returns cleanly when nothing is installed.

### Fixed

- **Read-aloud would have silently vanished on every Android 11+ phone.** The app targets Android 11+, where package visibility hides text-to-speech engines unless the manifest declares `<queries><intent><action android:name="android.intent.action.TTS_SERVICE" /></intent></queries>`. Without it `TextToSpeech` initialises with `ERROR` even on a device with a working engine; the defect was found only by device verification on the emulator, and the declaration is now in the manifest.

### Tests

- 22 new JVM tests: 16 for the controller (states, play/stop/toggle, replacing an utterance, stale callbacks, refresh, 20 sequential plays) and 6 for the offline voice selection.

### Unchanged

- Privacy, accounts and telemetry are unchanged: no new endpoint, permission, engine or licence; no voice data is shipped and no network voice is used. The GPL eSpeak NG build used to exercise the ready path on the emulator is test furniture and is not in any artifact.

### Limits

- System voices differ per device; a phone whose only Arabic voice is network-marked sees the unavailable state. Voice quality depends on the device engine and is not claimed; the emulator run has no audible audio and no listening evidence.

## [1.6.0] - 2026-12-06

The evidence release (plan [docs/58](docs/58-pocketpal-parity-plan.md); record [docs/56](docs/56-1.5.0-release-record.md) §14): every public claim is checkable, and every model card answers the buying question before a download starts. Published on the founder's emulator-only decision: every device claim below is an emulator claim, and no physical-phone behaviour is asserted.

### Added

- **A model card that answers the buying question.** Before download, a card names the licence with its source link, the quantization, the context window, the languages, the repository and the download size. On this device it adds a measured tokens-per-second range from three stored runs, the first-token time, the date and the device label; a spread wider than 15% shows a range instead of a single number, and a result older than 90 days from another device is marked stale. A model the catalogue cannot identify keeps every unknown visibly unknown.
- **Retry on another model without destroying the first answer.** A finished answer offers a picker filtered to models that fit this device. The app moves the engine to the chosen model, keeps the replaced answer as data on the turn, and shows both answers with the model that produced each one; a refused, failed-to-load or failed-to-generate retry restores the old answer and prints a typed reason. The engine returns to the original model after the attempt.
- **A nonce-delimited fence for document sources.** Answers built from the Library place every retrieved source in a per-request fenced block with an explicit instruction that the block is data. Six Arabic and English injection cases and a golden prompt pin the behaviour; the 24 legacy retrieval cases are unchanged.
- **A public evaluation page.** The deterministic retrieval/text suite grew from 24 to 42 cases and the site publishes every item, n, the configuration hash, the pass criteria and a "what this does not measure" section. The page fails the build when n differs from 40 and exposes the SHA-256 of the frozen items.

### Changed

- **One claim set, generated.** The endpoint registry, policy version and flavour now generate the site enumeration, the store answer sheet and the audit rows; a divergence test and a regeneration diff in the release check fail when a claim drifts. Play's console form cannot be generated, so it is transcribed, dated and hash-pinned in the repository.
- **A catalogue ordered by fit and honest about time.** Blocked models stay below runnable ones, the recommended model carries its verdict, a model with no declared licence cannot be downloaded automatically, and a catalogue row estimates the first token from the connection's own bandwidth while saying that it is only an estimate.
- **Notification permission explained in place.** A denied `POST_NOTIFICATIONS` shows its rationale next to the downloads that would use it instead of failing silently.

### Fixed

- **The previous attempt survives success, failure, a restart and an export.** The transcript file now
  writes and reads the answering model's name and the replaced attempt (the fields the success path holds in
  memory), so a cold reopen shows the same byline and the same "المحاولة السابقة" block it showed before the
  restart; the JSON backup writes both attempts with their model names, a 1.5.0 backup still imports (the
  absent fields read as unknown), and Markdown export marks the previous attempt.
- **A retried answer names its model, not the backend.** The provenance label was taken from the engine's
  display name ("llama.cpp") instead of the loaded model's own label, and the picker's exclusion likewise
  compared against the backend name; both now use the loaded model label, so the byline says
  "qwen2.5 0.5b instruct" and the model that already answered is never offered again.
- **A model switch or a new question can no longer crash the native engine.** Stopping a generation only
  cancels the Kotlin collector; the JNI call keeps running on its own thread, so the next generation or a
  model unload right after a stop could compute on or free the same llama.cpp context (the W7 loop caught
  this as a native SIGSEGV in `ggml_compute_forward_mul_mat`). Native generation, load/unload and prompt
  rendering are now serialised, and a load/unload drains an in-flight generation before freeing the model.
  Verified by the 30-minute W7 loop on the fixed build.

### Unchanged

- Privacy, accounts and telemetry are unchanged: the same three user-started network features, no new endpoint, permission, engine or licence.



Hotfix for a defect found in the first emulator run of the published 1.5.0 APK. The full acceptance record is [docs/56](docs/56-1.5.0-release-record.md) §13.

### Fixed

- **Sending after scrolling up follows the new turn.** Chat kept `followLatest` false after the reader scrolled away from the tail, so a question sent from that position was appended below the fold; the reader saw only the meter change and the answer was not visible until the conversation was reopened. A send is now the reader's own gesture and resumes following, while the P1-05 rule still keeps streamed tokens from yanking a reader who only scrolls. Reproduced on emulator-5556 before the fix and verified there after it.
- **Closing the keyboard no longer loses the bottom of the conversation.** The follow effect now also keys on IME visibility, so a layout change under the list re-pins the true bottom while following; before the fix, dismissing the keyboard could leave the newest answer just below the fold with no user scroll. Verified on emulator-5556: the same conversation is byte-identical before opening and after closing the keyboard.

## [1.5.0] - 2026-12-05

The truth-and-first-run release approved on 4 Dec 2026 ([docs/55](docs/55-ui-ux-review-change-brief.md); record [docs/56](docs/56-1.5.0-release-record.md)): the P0 prompt refusal is fixed at the emitter, the no-model state and the catalogue end in a labelled acquisition path, the document shelf names its formats and leaves a receipt, the false unmetered and F-Droid claims are gone, and the composer keeps clear of the system navigation strip on the emulator. Published 5 Dec 2026 on the founder's emulator-only decision; the physical-phone claims were removed rather than presumed (docs/56 §7, §12).

### Added

- **A labelled way out of the no-model state.** Chat shows «احصل على نموذج» that opens Library → Models, retry stays unavailable until a model is ready, and the onboarding sentence now describes an action that exists.
- **A fit-first catalogue.** Library → Models opens on the recommended model with C6 «مناسب لجهازك», and a fixed 795 MB capacity fixture keeps a model the device cannot run below a runnable one.
- **One typed model import.** The import entry opens the C8 sheet that names .gguf and device terms; the picker filters GGUF and rejects ZIP or images before import, with C9 on failure.
- **A completed download that stays visible.** C14 «جاهز» and C15 «تم التنزيل — جاهز للاستخدام» mark the installed row and survive a relaunch.
- **A receipt for a saved document.** C12 shows the stored name and size built from the list record, C13 gives failure its own sentence, and the media shelf names the accepted formats with C10 before the picker.
- **Named budget labels.** C2 «إجمالي السياق», C3 «المتاح للسؤال» and C4 «المحجوز للإجابة» name the three numbers that used to look contradictory.

### Changed

- **The prompt refusal prints the enforced budget.** The P0 message is fixed where the engine emitted it: C5 now prints the prompt budget and total context, the offered recovery no longer re-sends the identical prompt, and no user-visible string contains a hardcoded 2048.
- **The HF fit hint judges a runnable file.** The two approved hints stay, the estimate now comes from a file the device could run (not the smallest .gguf or an importance matrix), and an unknown estimate leaves the row silent instead of inventing a third label.
- **The probe note tells the truth.** C16 replaces «عبر اتصال غير محدود» with the 12 MB read, the fields detected and the skip option; the probe still runs only on user action.
- **The GitHub APK names its channel.** C17 «GitHub (APK)» replaces F-Droid in the shipped libre build; F-Droid stays planned, not published.
- **The composer stays clear of the navigation strip on the emulator.** The bottom bar hides only when the IME actually covers the window, so mic, attach and send stay above the 3-button navigation bar in emulator captures. The physical-phone capture for U-02 is impossible under the 2026-12-05 decision, so no phone claim is made; the claim reopens only if the founder's own test exposes a defect.
- **Latin values in Arabic strings are bidi-isolated**, and the night palette was re-measured: the token table passes 28 pairs (worst body 5.90:1, worst UI 3.98:1) and pixel probes stay above 7.58:1.

### Fixed

- **Dead first-run actions are gone**: no-model retry no longer re-enters Unloaded, and the CTA that onboarding promised is rendered.
- **A ZIP can no longer become an unindexable document**: the format and the file are checked before the retention sheet, and a mismatched pick is refused with C11.
- **Success and nothing are distinguishable**: a saved document, a completed download and a failed import each have their own sentence.
- **The probe no longer claims unmetered traffic**, and the About screen no longer claims an F-Droid publication that does not exist.

### Release

- **Version 1.5.0 (versionCode 21)**, signed minified libre build (arm64-v8a + x86_64) and a signed Play AAB, both listed with their sizes and SHA-256 in [docs/56](docs/56-1.5.0-release-record.md) §4 and pinned in `store/store-spec.json`. Emulator-verified on emulator-5556 from the published GitHub APK; no physical-phone claim is made under the 2026-12-05 decision. Released 2026-12-05.

## [1.4.0] - 2026-11-30

The UX/copy train approved for 1.4.0 in [docs/50](docs/50-1.4.0-scope-and-queue-decision.md): the eight residuals batched out of 1.3.1, the download queue's auto-advance contract, the Hugging Face browser enrichment, and the one media slice the Qiyas council allowed into this release — a conditional image viewer ([docs/51](docs/51-media-support-council.md) D1). 1.5.0 keeps the conversation-bound media core, audio downloads and library attachment; OCR and image indexing stay research-only.

### Added

- **The download queue advances by itself.** One transfer runs at a time, as before; when it finishes, fails, is cancelled or paused, the next queued row starts on an approved network without another tap. An explicit metered consent covers the queued batch in memory and ends when the queue drains, pauses or is cancelled; a paused or interrupted row still needs the user's own action. The rule and its consent matrix are [docs/50](docs/50-1.4.0-scope-and-queue-decision.md) §3.
- **The Hugging Face browser explains a repo before the download.** Search rows carry the Hub-declared task and licence, and a bounded, cached, cancellable prefetch adds only «جارٍ تقدير التوافق…», «لا يناسب جهازك تقديرًا» or «قد يناسب — افتح المستودع للتحقق» — never a claim that it works. The repo page adds a structured model-card summary (task, licence, languages, base model, last update, with «غير معلن» for absent fields), and after a successful header probe shows per-file «تقديري» estimates and RUNS/TIGHT/WONT_RUN chips.
- **Stored images open.** Tapping an image in Library → Media opens a full-screen viewer with a localised close control and system BACK, fit-to-screen plus 1–4× pinch zoom and double-tap reset. Decoding is bounded to 2048 px and applies all eight EXIF orientations, so a portrait photo is upright in the viewer and in its thumbnail; an undecodable file shows a typed failure sentence instead of a crash.

### Changed

- **A stopped answer is marked in the Markdown export too**, using the same existing sentence as the chat marker; the JSON backup already carried the stopped state and is now pinned by round-trip tests.
- **The queued-request sentence is derived from the queue**, not stored: «هناك تنزيل آخر قيد التشغيل. أُضيف طلبك إلى قائمة الانتظار وسيبدأ تلقائيًا بعد انتهائه.» disappears when the transfer it described ends, and a start that has already won the slot is reported as started, not as waiting.
- **Arabic prose uses Latin digits**, and the footprint/fit numbers go through the shared formatter with Arabic grouping and exact AR/EN placeholders.

### Fixed

- **Deleting a model tells the truth on every screen.** The model store now returns whether the GGUF file really went away; the Library, the settings panel, the model page and the models manager keep a surviving model and show the localised failure dialog, and only clear the selection after a real delete. A projector-only leftover counts as the model being gone.
- **BACK from conversation history returns to the chat** instead of finishing the activity.
- **One missing-answer semantic**: a question saved without an answer says exactly that and no longer claims the answer was interrupted.
- **Export file names cannot collide**: title + minute stamp, Windows-safe characters and a 60-character cap, with a -2/-3 counter checked against the Download/Sirrak folder.

### Release

- **Version 1.4.0 (versionCode 20)**, signed minified libre build, arm64 + x86_64, over the preserved 1.3.1 state without clearing data (FD-16: emulator-verified, no arm64 phone run). The image viewer is verified on the signed build; OCR, audio and conversation-bound media are not part of this release.

## [1.3.1] - 2026-11-29

Patch release for one user-facing state-integrity defect: after an installed model was deleted, its catalogue card still said «تم التنزيل والتحقّق.» and could not download the model again. The fix is the council-ruled Option C in [docs/48](docs/48-stale-model-card-council-and-decision-sheet.md) §5: the persisted download row became a validated reference to the model store instead of a second copy of the truth.

### Fixed

- **A deleted model can be downloaded again.** The persisted download row records the store path at adoption (`installedPath`), and a reconciler prunes only `INSTALLED` rows whose file the model store no longer owns. The catalogue card returns to its normal Download state instead of a dead "downloaded and verified" label whose tap answered `AlreadyInstalled`.
- **Every delete path is covered.** Reconciliation runs after the queue loads — so the first launch after upgrading repairs rows written by 1.1.x–1.3.0 — and on every `ModelStore.models` emission, so deletion from the model page, the Library panel, the storage manager or any future call site cannot leave a ghost row. Queued, paused, running and failed transfers are never touched.
- **One definition of "on device".** The Library's hide filter and the reconciler now share `InstalledMatch`; a legacy row without a recorded path is judged by the same display-name/file-name rule and is kept on any live match.

### Release

- **Version 1.3.1 (versionCode 19)**, signed minified libre build, arm64 + x86_64, built and verified on the API 36 emulator over an in-place 1.3.0 state without clearing data (FD-16: emulator-verified, no arm64 phone run). 1.3.0 (versionCode 18) remains available with its known issue documented.

## [1.3.0] - 2026-11-29

The M3a slice of the no-phone 1.3.0 program ([docs/45](docs/45-combined-implementation-plan.md) §M3a, ruled in [docs/43](docs/43-tier-c-solutions-council.md) §7): exported transcripts can come back, a question can be corrected and re-sent, dictation shows its input level and offers a way out of a denied microphone, and a running download says how fast it is going and how long it will take. The D1-measured startup program (M3b) stays parked until an arm64 phone run exists (FD-16); D3's device-aware recommendation stays parked with it.

### Added

- **Import a conversation.** History → options → «استيراد محادثة» restores a JSON backup exported from the chat menu as a new conversation: the backup's turns, timestamps and state markers come back, the file is size-capped, and an invalid, oversized or empty file is refused with a sentence instead of a crash. Importing the same file twice leaves two conversations; nothing is overwritten.
- **Edit a question and resend it.** Every question in the transcript carries «تحرير وإعادة الإرسال»: the answer and everything after the edited question are replaced, and the edited question is sent again from the earlier context. The dialog states what is replaced before the tap. A question with attachments is refused with a reason instead of losing its files silently.
- **Dictation signal and an exit door.** While recording, the strip shows a live input-level bar (decorative, not announced on every tick). If the microphone permission is denied, the failure strip now offers «فتح الإعدادات» straight to the app's settings page, next to Dismiss.
- **Download speed and ETA.** The active Downloads row, the chip below the Library header and the foreground notification show the measured speed (MB/s, kB/s or B/s) and the estimated remaining time; when the size or the speed is unknown, no time is invented and only the real bytes are shown.

### Changed

- **Backup JSON now carries answer state.** Exported transcripts include the stopped, truncated, cited-retrieved and citation-number fields, so a restored answer shows the same markers it had before export. Old backups still decode (absent fields mean false), and the schema version is unchanged.

### Fixed

- **Percentages in the download surfaces keep Latin digits** in the Arabic UI: the row, the chip and the notification no longer render Arabic-Indic digits next to the new Latin-digit speed line (the % signs are ASCII, and the value still truncates so a running transfer never reads 100%).
- **A flaky library test is deterministic:** the corrupt-transcript test now makes its corruption newer than the cached index signature's millisecond, matching the sibling cache test instead of racing it.

### Release

- **Version 1.3.0 (versionCode 18)**, signed minified libre build, arm64 + x86_64, built and verified on the API 36 emulator (FD-16: emulator-verified, no arm64 phone run; the phone-only rows in [docs/44](docs/44-tier-d-e-solutions-council.md) §5 stay open). 1.2.0 (versionCode 17) remains the previous release.

## [1.2.0] - 2026-11-28

The 28M feature train: the approved Tier B state-integrity set ([docs/42](docs/42-tier-b-solutions-council.md) §7), the 1.2.0 slice of the Tier C audit ([docs/43](docs/43-tier-c-solutions-council.md) §7) and one small model that imports by hand, tracked milestone by milestone in [docs/45](docs/45-combined-implementation-plan.md). Tier C's native English rewrite ships here; its restore-before-edit-and-resend and the D1-measured startup program stay in 1.3.0 by decision. Tier A stays frozen at 1.1.2.

### Added

- **Every answer reopens with its true state.** Stopped and truncated answers keep their markers, citation numbers and the retrieved-sources label after a restart; the library index caches summaries behind a transcript signature and rebuilds from the files when the signature changes.
- **One silent resume for a parked download.** When a download was paused because the connection is metered and Wi-Fi returns while the model screen is in front, the app retries it once — same consent, same answer, once per park, and never in the background.
- **"Try a smaller model"** on a won't-run card opens the lighter catalogue entries with this device's memory numbers.
- **Conversation menu:** export a transcript, keep a draft per conversation (drafts survive switching and are pruned with their chat), and a new chat enters the library only once it has content.
- **A 28M character-chat model can be imported by hand** (download the file yourself, then import it in the Library). It is not in the curated catalogue: the catalogue entry waits for a real-phone fit check.
- **One shared formatter** keeps counts, percentages, byte sizes and ledger timestamps in Latin digits in Arabic UI; About names the channel ("F-Droid" / "Google Play") instead of the build token.
- **`scripts/check-copy.ps1`** — copy lint for unused resources, absolute network/privacy claims, and AR/EN resource-name parity, documented in `scripts/README.md`.

### Changed

- **English is rewritten natively** instead of translated literally (tokens/s units, "running on your device", "Ask something like"); the approved Arabic starter-deck hint is untouched.
- **Cheap performance wins:** lazy Library lists with stable keys, debounced search that runs off the main thread, a bounded markdown re-parse rate while streaming, download-progress writes coalesced to one per half second, and the model warms after the first frame instead of blocking it.
- **Every engine failure now says what happened and the one next step**, from one shared table used by the chat, the engine chip and the model page (thirteen reasons, sentence plus remedy).
- **Accessibility:** Library section titles are headings, the attachments bottom sheet is announced as a dialog, and citation chips have 48 dp touch targets with a button role.
- **The F-Droid description, repository docs and website policy** name the three user-started network requests (download, index search, capped header probe) instead of an absolute claim.

### Fixed

- Snackbar sentences in the Library follow the in-app language; the English «Another download is running» sentence no longer leaks into the Arabic UI.
- Cancel stays available while a download verifies.
- A download whose source reported no size says «الحجم غير معروف بعد» and shows real bytes instead of an invented 0 %, in the screen and in the notification.
- A download stopped by the app closing says so and offers to continue where it left off.
- The tight-fit confirmation dialog's four dismissal paths (cancel, confirm, system back, tap outside) are covered by a Compose device test that runs on the emulator.
- Removed 15 dead string resources and stopped sending the raw flavour token to the About screen.

### Release

- **Version 1.2.0 (versionCode 17)**, signed minified libre build, arm64 + x86_64, built and verified on the API 36 emulator (FD-16: no arm64 phone was available; the phone-only rows stay open and explicitly marked in docs/44 §5). 1.1.2 (versionCode 16) remains the previous patch, unchanged.

## [1.1.2] - 2026-11-28

The approved Tier A patch from the tiered backlog ([docs/40](docs/40-issue-backlog-by-tier.md) §1, ruling [docs/41](docs/41-tier-a-solutions-council.md)): small honesty fixes that make the model decision and the Arabic promise legible. No new features, no model changes.

### Fixed

- **The language-mismatch notice appears once, under the newest answer.** It used to be rendered under every answer in a loaded transcript, so reopening a long chat could show it many times; it now belongs to the last answer only and is announced as a live region.
- **The tight-fit download confirmation names both costs:** «حجم التنزيل … ويحتاج عند التشغيل إلى نحو … ميغابايت من الذاكرة، بما فيها السياق الافتراضي؛ قد يوقفه النظام أثناء المحادثة. هل تريد التنزيل؟»
- **Won't-run explains itself with numbers** — what the model needs against what is actually available — and suggests the smaller model.
- **Fit verdicts state their freshness:** «الحالة محسوبة من الذاكرة المتاحة الآن.» so a snapshot of free memory does not read as a permanent property.
- **The catalogue card states the two numbers the decision needs:** download size and run-time memory footprint, next to the existing verdict.
- **The Arabic starter deck is labelled:** the deck now says the questions are Arabic and that the answer follows the question's language (AR «أسئلة عربية جاهزة؛ الإجابة تتبع لغة سؤالك.» / EN "Arabic starter questions — the answer follows your question's language.").

### Changed

- **Version 1.1.2** (versionCode 16), built from the 1.1.1 tree plus this patch; signed minified release build, installed and checked on emulator-5556.
- Verification add-on (test-only): a fake conversation library that refuses writes now proves the save-failure banner/retry/export contract in unit tests; no product behaviour changed.

## [1.1.1] - 2026-11-27

The UX-fix round from the 1.1.0 front-end audit: every P0 and every P1 the audit filed against the
shipped build is fixed, and the surfaces that used to end in silence or a dead end now name the
problem and offer the next step. Audit: [docs/33-ux-audit-1.1.0.md](docs/33-ux-audit-1.1.0.md);
plan: [docs/35-ux-audit-1.1.0-fix-plan.md](docs/35-ux-audit-1.1.0-fix-plan.md); build record:
[docs/36-ux-audit-1.1.0-fix-record.md](docs/36-ux-audit-1.1.0-fix-record.md).

### Fixed

- **Never a blank or false-success answer.** A prompt or an attachment that does not fit the context
  window now fails with a typed \u0060PROMPT_TOO_LONG\u0060 error and «تعديل السؤال»; queued attachments count against
  the meter; the engine emits exactly one terminal event instead of an empty completion.
- **The first answer is legible.** Per-stage words, elapsed time, a rough ETA and live
  generation-only tokens/second replace the silent wait; the settled speed comes from engine stats.
- **No dead end after a failure.** No-model, loading and load-failed turn states read differently and
  the CTA opens the Library, where a model can actually be obtained; a failed conversation save shows
  a retry/export banner; an unreadable conversation and a corrupt download store get a named card
  instead of an empty screen.
- **First-run truth.** The demo-engine promise is gone, onboarding step 3 states the real prerequisite,
  and a first-run download on mobile data asks for consent at the point of transfer.
- **Answer actions.** Copy sends rendered text, answers are selectable and shareable, regenerate keeps
  the previous answer until the new one succeeds, and a stopped turn is marked
  «توقّفت الإجابة هنا، فهي غير مكتملة.» with Continue/Retry.
- **Arabic expectation-setting.** Models under 1B are labelled limited for Arabic, ≥1.5B is recommended
  on 6 GB+ devices, onboarding can smoke-test the installed model with one Arabic prompt, and an Arabic
  question answered in Latin script gets a mismatch notice with an «أعد الإجابة بالعربية» action.
- **Downloads are honest and visible.** Hugging Face downloads work (staging-path fix with typed HTTP
  errors), a download chip with percent / VERIFYING / unknown-size shows on every Library segment, the
  notification permission is requested at the first transfer, and "waiting for Wi-Fi" actually resumes.
- **Arabic, RTL and accessibility.** Bidi-isolated metadata, corrected Arabic line spacing, pinned
  ordered-list markers, capped 200 % text scaling, screen headings, accessible names, live
  announcements, contrast at or above 4.5:1, per-app language config, and corrected privacy claims.

### Changed

- **Version 1.1.1** (versionCode 15), built from the same tree as the 1.1.0 UX rework plus this fix
  round. Release signing and R8 shrinking were re-verified with a signed release install.

### Known limits in this build

- Citation numbering and the truncation notice are computed live; after reopening a conversation they
  fall back to text-derived values (the persisted schema is unchanged in 1.1.1).
- The Arabic/Latin mismatch notice is a conservative heuristic: it nudges, it does not enforce.
- The oversized-prompt pre-flight is a chars/4 estimate, not a tokenizer call.

## [1.1.0] - 2026-11-25

The UX rework from the six-area product review: the app now tells the truth about its state and routes
you to the fix instead of showing a dead end, the Library is one shelf, Settings is six doors, and a
model can be acquired from Hugging Face without leaving the app. Council record and decisions:
[docs/31-ux-rework-council.md](docs/31-ux-rework-council.md); build record:
[docs/32-ux-rework-build-record.md](docs/32-ux-rework-build-record.md).

### Added

- **Library (النماذج / التنزيلات / الوسائط)** — one device shelf in three segments. **Models** lists the
  curated catalogue with an honest per-device verdict (runs / tight / won't run / not verified), GGUF
  import and a per-model page that owns its context and generation settings. **Downloads** is the
  persisted queue: one transfer at a time, pause/resume/cancel/retry, progress survives an app restart,
  and the background notification goes through the same queue. **Media** holds documents (indexed for
  cited answers), images and audio; audio is transcribed on the device by Whisper into a text item —
  the recording never leaves the phone.
- **Keep-or-once media retention with agent access control** — every media item asks whether to keep it
  or use it once; a once-only item is never indexed and is deleted when its session ends. A per-item
  access switch and policy defaults decide what the agent may read.
- **In-app Hugging Face import** — search the public GGUF index, open a repository, inspect a file, and
  get a fit verdict before downloading. The 8–12 MB capped GGUF header probe returns real architecture
  numbers plus a **تقديري** estimate of memory; a model that will not fit is blocked with its reason, a
  tight fit needs an explicit confirmation, and an unprobed model reads "not verified", never "runs".
  Gated repositories keep their token in memory only. Search, file list and probe are audited as
  `hf_search` and `hf_probe` in the network log and covered by the privacy policy.
- **Settings doors with live summaries** — the single long scroll is now six doors: appearance & reading,
  language, privacy & network, voice, advanced and about. Each door shows a live one-line summary and
  opens a page; language is chosen inline.

### Changed

- **The model chip tells the truth in four states** — no model loaded (with a button to the Library),
  downloading, selected but not loaded, and failed. Its sheet routes to the model's own page or the
  Library instead of a dead end.
- **Model management moved out of Settings into the Library**; the fake catalogue cards and the old
  download-manager surface are gone.
- **Version 1.1.0** (versionCode 14), the first build from the reworked UI. Policy version 2 records the
  two new Hugging Face endpoints; both policies, the store copy, the website and the screenshots were
  refreshed from this tree.

### Known limits in this build

- Media-to-chat wiring is V1: once-only items are deleted at app close/restart (no conversation link
  yet), images are view-only and never indexed, and indexed documents are stored once for the shelf and
  once for retrieval.
- Discovering more results in Hugging Face search, concurrency beyond one active download, and OCR are
  deliberately out of scope for this build.

## [1.0.0-rc2] - 2026-11-24

### Added

- **A compact 2 GB tier in the curated catalogue.** LFM2.5 350M Instruct (GGUF Q4_K_M, 218.7 MiB, `minRamMb 2048`) gives
  2 GB phones a fitting recommendation instead of "nothing fits". The row carries the Hugging Face LFS SHA-256 value and
  Arabic/English descriptions. The default recommendation is unchanged: Qwen2.5 0.5B still wins for 3 GB+ devices.
  Qwen3.5 0.8B was evaluated and rejected after the device gate: it loads (arch `qwen35`, 1,659 ms on the emulator) but
  llama.cpp's template application turns its thinking mode on by default, so answers start with a `<think>` block — the
  row stays out until the engine can pass `enable_thinking=false`.
- **[docs/29-small-models-council.md](docs/29-small-models-council.md)**: the Qiyas council record for formats and small
  models — GGUF as the only native text format, the verified candidate table (including Jais-3-0.9B rejected for its
