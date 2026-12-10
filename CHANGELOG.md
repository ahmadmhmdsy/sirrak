# Changelog

All notable changes to Sirrak are recorded here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/). Version numbers follow Semantic Versioning:
`1.0.0-rcN` is a release candidate for `1.0.0`, not a stable release, and pre-release suffixes are never
reused for different content.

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
  unsupported `k2-horizon` architecture), the open device falsification gate, and a safetensors→GGUF conversion guide.

### Changed

- **Arabic terminology normalized: an AI model is نموذج, not طراز.** "لا طراز" (the engine status that meant "no model
  selected or loaded", not a load failure) now reads **"لا يوجد نموذج"**, and "تعذّر تحميل الطراز" reads "تعذّر تحميل
  النموذج". Prompt copy is unified as **تعليمات** (تعليمات النظام/المحادثة/العامة/النهائية), the vision projector is
  **"ملحق الرؤية (mmproj)"** instead of "مشروع الرؤية", and the old calques are replaced by التكميم، الملفات غير المرتبطة،
  بنية المعالج (ABI), and المُرمِّز/مُفكِّك الترميز for encoder/decoder. 158 occurrences of طراز plus five related terms were
  removed from app strings, both READMEs, the website content, the store listing and the demo chat asset; one JVM test
  literal was updated. The dictionary evidence, Qiyas council transcript and the governing glossary are in
  [docs/30-arabic-terminology.md](docs/30-arabic-terminology.md).

- **Public surfaces refreshed for `1.0.0-rc2`.** The signed APK/AAB, the eight store screenshots, the screenshot
  regression baseline, the store listing, both READMEs and the generated website were rebuilt from the same tree.
  `1.0.0-rc1` keeps its tag, artifacts, screenshots and record untouched as history; the rc2 release is a new tag,
  never a re-tag.

Shipped as `1.0.0-rc2` (versionCode 13) on 2026-11-24: the signed artifacts were rebuilt and re-recorded, the
screenshots were recaptured from the rc2 build, and the store/site/README facts were refreshed from the same source.
On `1.0.0-rc1` the same model files could be imported through Settings → Models → Add from Hugging Face, but the
installed rc1 app still shows the old Arabic wording; that record stands. Publishing steps stay in
[docs/27-sirrak-launch-checklist.md](docs/27-sirrak-launch-checklist.md).

## [1.0.0-rc1] - 2026-11-23

First release candidate: versionCode 12, `minSdk 28` (Android 9+), `compileSdk`/`targetSdk` 36,
`arm64-v8a` and `x86_64`, Kotlin 2.0.21 and Jetpack Compose. Everything below runs on the phone; the app
has no account system, no advertising, no telemetry and no analytics.

### Added

- **On-device chat engine.** A vendored llama.cpp behind the `InferenceEngine` seam
  (`:engine:llamacpp`, `libsirrak_llm.so`), streaming tokens with stop, retry and regenerate, GGUF import
  from the Android document picker into a persistent model store, load/unload from Settings, automatic
  reload of the last model, context and sampling values from config, chat-template selection with prompt
  preview, seven bilingual prompt presets, global and per-model system prompts, and per-model settings
  keyed by model fingerprint. A deterministic demo engine remains the config-selectable fallback.
- **Conversation library.** Multiple chats with search, rename, delete-with-confirmation and automatic
  migration of the single-transcript store; Markdown and JSON export to `Downloads/Sirrak` or the share
  sheet; a token meter with truncation warnings and measured tokens per second; per-conversation system
  prompt and stop sequences; a persisted 85/100/115/130 % text size that scales `sp` only.
- **Dictation.** A pure-JVM speech policy module (`:core:speech`: recorder, transcription, model store and
  settings seams, WAV codec and resampler, Whisper three-file layout rule, silence filter, controller state
  machine) and a sherpa-onnx 2.0.1 Whisper engine (`:engine:whisper`, int8). Arabic, English and
  auto-detect are selectable; the transcript is appended to the composer and never sent on its own; audio
  never leaves the phone and model files stay in app-private storage.
- **Document retrieval.** A pure-JVM `:core:rag` module: PDF (page-aware), DOCX, EPUB, Markdown and text
  extraction, Arabic orthography normalisation, page-preserving chunking, and hybrid retrieval
  (EmbeddingGemma 2 270M vectors plus Arabic BM25, fused by reciprocal rank). Grounded answers cite a
  numbered, explicitly untrusted source block; citation chips open an excerpt sheet; a deterministic
  fallback covers small models that omit inline markers. The Library tab gained a documents list with SAF
  import, status, reindex and cascade delete.
- **Model manager.** A curated catalogue with a startup validator, a measured device profile and
  recommender with a storage warning below 3× the model size, licence consent, a three-step onboarding
  screen, resumable downloads (Range requests, `.part` staging, SHA-256 and GGUF magic verification,
  metered and storage gates), Hugging Face import with an optional token for gated repositories, installed
  and storage cards, and orphan cleanup.
- **Attachments and images.** One attachment seam (document, image, audio transcript, shared text) with
  streaming MIME/size validation, app-private per-conversation storage, cascade delete, and an
  untrusted-data prompt block; a capability-gated composer sheet where an unavailable backend explains
  itself instead of hiding. When the loaded model reports vision, images are decoded with a power-of-two
  sample, EXIF-oriented, scaled to 2048 px and answered by the engine through a paired `mmproj` projector.
- **Privacy surfaces.** A local network audit of declared and actual endpoints, bounded to the 50 newest
  entries; an offline-only switch enforced before any socket opens, which also cancels a running download;
  a local-first AI-output report queue with an explicit second-step share; and a licence registry that
  feeds Settings → About.
- **Theme packs.** Five data-only packs — Girih & Ink (default), Lapis Night, Turquoise Dawn, Madder Dusk
  and Paper — each a complete light and dark Material 3 palette with a live preview, applied instantly and
  remembered. A WCAG contrast gate checks every text and UI pair in every pack, runs in the test suite, and
  excludes decorative tokens by rule rather than by convention.
- **Accessibility, Arabic and RTL.** Arabic as the default interface language with English parity, RTL
  layout, 48 dp minimum touch targets, 200 % text scaling, TalkBack content descriptions, correct
  direction for mixed Arabic/Latin values, edge-to-edge insets and a WCAG contrast gate.
- **Distribution.** `libre` and `play` flavours built from one source, with `BuildConfig.STORE` shown in
  Settings → About; a release signed from a never-committed keystore; a `dataSync` foreground service for
  model downloads; a generated baseline profile; and a `libre` APK that contains no Play-only code.
- **Launch record.** A deterministic CycloneDX 1.5 SBOM (`sbom.cdx.json`) rendered from the licence
  registry; store graphics generated from the shipped palette, fonts and copy (512×512 icon and 1024×500
  feature graphic, hashes in `store/graphics/manifest.json`); F-Droid metadata, Play listing copy, data
  safety answers and eight screenshots; and three PowerShell gates — `scripts/validate-store.ps1`,
  `scripts/release-check.ps1` and `scripts/ui-regression.ps1`.
- **Arabic eval data.** `core/rag/src/test/resources/arabic/eval_cases.json` with 24 cases (12 orthography
  normalisations, 4 sentence-splitting contracts, 5 retrieval rankings, 3 negative controls), run by
  `ArabicEvalTest` in CI and on a monthly plan.

### Changed

- `targetSdk` moved to 36 with edge-to-edge insets and a generated baseline profile; `minSdk` stays at 28.
- The licence, NOTICE and SBOM surfaces now render from one asset registry
  (`app/src/main/assets/config/licences.json`) instead of hand-maintained licence lists.
- Store copy, platform limits, graphics hashes and the screenshot set are data (`store/store-spec.json`,
  `store/graphics/brand.json`), so a platform-limit change is an edit rather than a script change.
- Release signing reads `keystore.properties`; a checkout without it builds an unsigned release by design,
  so a missing key can never be mistaken for a signed artifact.
- The sherpa-onnx runtime ships as a pinned local AAR under `engine/whisper/libs`, so the build
  downloads no native dependency.
- Chat persistence moved from a single transcript file to the conversation library, with a one-time
  migration that keeps the old file as `conversation.json.migrated`.
- The JVM suite, the Arabic eval and lint now run in GitHub Actions on every push and pull request.

### Fixed

- A grounded prompt larger than `n_batch` aborted llama.cpp and killed the UI; native prefill is now
  chunked.
- R8 renamed the JNI-reflected sherpa-onnx recognizer config fields, so dictation worked in debug and
  failed only in the signed release with `NoSuchFieldError: decodingMethod`; a keep rule now pins the
  package.
- A silent input made Whisper hallucinate `(static)` into the composer; an RMS gate and a silence filter
  now reject it before the transcript is shown.
- A long projector filename squeezed a settings label into a one-character column; the row now weights,
  wraps and ellipsises both sides.
- Pausing and resuming a download could start two run loops; a run-id guard makes the older loop exit.
- Cleartext HTTP was released in every build; it is now confined to the debug manifest, where the loopback
  tests need it.

### Security

- No telemetry, analytics, crash reporting, accounts or ads; the only network feature is a model download
  the user starts, to the host declared in `app.json`.
- The offline-only switch refuses new network requests and cancels a running download before a socket is
  opened.
- Downloaded models are verified against the catalogue SHA-256 (and the GGUF magic) before installation.
- Chats, documents, extracted text, embeddings, model files, the network log and reports live in
  app-private storage; exports and shares leave only through an explicit user action.
- Keystore material is git-ignored and never committed; the release APK is v2-signed and the AAB is
  verified with `jarsigner` by the release gate.
- Vulnerability reports go to a private GitHub advisory, never a public issue; see
  [SECURITY.md](SECURITY.md).

### Notes

- **Quality evidence for this candidate:** 567 green JVM tests (`:app:testLibreDebugUnitTest` plus
  `testDebugUnitTest`), 24/24 Arabic eval cases, Android lint with 0 errors, a four-screen screenshot
  regression against committed baselines, the store validator and the release gate green on the signed
  artifacts.
- **Performance numbers are emulator numbers.** A 1.5B Q4_K_M model streams at about 4.5 tok/s with
  roughly 1.39 GB peak RSS on the API 36 x86_64 emulator; prompt prefill dominates time to first token.
  arm64 phone timings, thermals, battery and sunlight legibility are unmeasured.
- **One model, one context.** One model is loaded at a time into a 2048-token context, with no GPU or NPU
  offload.
- **The APK is universal** (`arm64-v8a` + `x86_64`, about 139 MiB) with no ABI splits, and signing is
  **v2 only** — no v3 or v4 signature yet.
- **F-Droid is planned, not published.** The pinned prebuilt sherpa-onnx AAR still needs a source build in
  the F-Droid recipe; the submission has not been opened.
- **Play is not published either.** The bundle is built and verified, but closed testing has not started.
  No store availability is claimed by this changelog, the README or the app.
- **Dictation quality is emulator-measured.** The Arabic replay gate scores 28.77 % WER (gate ≤ 35 %) and
  0.64 RTF on the emulator; the phone WER gate is still open.