<!-- /autoplan restore point: ~/.gstack/projects/ahmadmhmdsy-sirrak/main-autoplan-restore-20261222-182814.md -->
# Plan: Sirrak whole-app, releases 2.7.1 to 2.10

**Status:** released as 2.10.0 (versionCode 44) on 2026-12-23 — record [docs/94](94-2.10.0-release-record.md); green CI run `51416773701` on `5a4b1e1`; AC-1–AC-6, AC-9, AC-11–AC-14 pass (AC-3 and AC-12 on the emulator; AC-14 on Windows and on the ubuntu CI build); step 16's full Linux/macOS signed-gate capture, AC-7, AC-8 and AC-10 stay open — see Progress and Verification (2026-12-23)
**Owner:** lead
**Last updated:** 2026-12-23 (release cut of 2.10.0; base commit `4efeb83` plus the 2026-12-23 follow-ups)

## Goal

Finish the app: close every known issue listed here, over as many versions as it takes. The order is the
owner's choice of 2026-12-22: saving and bad-model protection first, then interface and answer quality,
then engine isolation. No phone and no testers are available this cycle, so AC-7, AC-8 and AC-10 stay
open and no release may claim them. The code work is finished when AC-1 to AC-6, AC-9 and AC-11
to AC-14 carry evidence. "No known issue" is the claim; "no issue" is not something emulator evidence can support.

Evidence class for everything in "Findings" is **code-reading** unless stated. No test, build or device
run was made while drafting this plan.

## Findings that drive the plan

| id | finding | evidence |
|---|---|---|
| F-1 | A failed chat save is reported as success. The library's writer catches every exception and only logs it, then `save` returns true. The chat screen raises its "not saved" banner only when `save` throws, so with the real store the banner cannot appear. Its tests use a fake that throws. | `app/src/main/java/app/sirrak/FileConversationLibrary.kt:123-139,393-409`; `feature/chat/.../ChatStore.kt:1668,1683`; `ChatStoreSaveFailureTest.kt:83` |
| F-2 | "Atomic" writes delete the good file first and rename second. A process kill between the two leaves only `<id>.json.tmp`, which the loader does not scan and backup skips. The same pattern is in the legacy chat store, model settings, attachments and the fingerprint cache. | `FileConversationLibrary.kt:398,209`; `FileConversationStore.kt:46`; `FileModelSettingsStore.kt:74`; `FileAttachmentStore.kt:227,293`; `FingerprintModelIdentity.kt:64`; `backup/AndroidBackupService.kt:111` |
| F-3 | Production chat inference runs inside the app process. The isolated `:engine` process is built and has a device test, but only that test uses it. The project's own rule says a public build may not let a native crash take the UI down. The JNI layer has no C++ `catch`. | `LlamaCppPlugin.kt:59`; `EngineIsolationDeviceTest.kt:53`; `docs/06-roadmap.md:466-468`; `docs/05-architecture.md` §15.6; `llama_jni.cpp` |
| F-4 | Embedding models have a persisted crash-loop marker; chat models do not. | `EmbeddingModelStore.kt:66` |
| F-5 | Lab findings still open: recent work does not name the failure (`failureId` is stored, the list prints a generic line); readiness is a yes/no that hides loading, failed and missing-engine; the 21st draft silently evicts the oldest; text and result fields force right-to-left on English. | `LabScreen.kt:308-321`; `LabPlugin.kt:77-78`; `LabDraft.kt:64-114`; `LabTextScreen.kt:229`; `LabResultField.kt:47` |
| F-6 | Other open audit items, not re-verified in 2.7.0 code: I-6, I-9, I-10, I-13, A11Y P2-03, P2-04, P2-05, P2-07, V-09 to V-14. | `docs/audit-2.6/*.md`, `docs/88` §3 |
| F-7 | CI runs JVM tests, the Arabic eval, lint and the site build. The repo already has copy, claims, store, licence and context-pack checks that CI never runs. | `.github/workflows/ci.yml`; `scripts/`; T-004 |
| F-8 | Test gaps by module (main lines, test lines): engine/whisper 229, 0; feature/privacy 888, 0; feature/settings 300, 0; engine/llamacpp 2,136, 98; feature/models 4,274, 728. | line counts, 2026-12-22 |
| F-9 | All device evidence is from an emulator. No recorded user has tried the app. No TalkBack listening pass exists. | T-003, T-010, T-016 |
| F-10 | `docs/05-architecture.md` describes Room, DataStore, Hilt and API 29; the app uses files, a hand-written container and API 28. `context/docs/01-project.md` says 16 modules (there are 19) and four request kinds (there are five). | `docs/05-architecture.md:3,13,46,178-184,228`; `settings.gradle.kts` |
| F-11 | Four files carry most change risk: `ChatStore.kt` 2,243 lines, `LibraryScreen.kt` 1,999, `ChatScreen.kt` 1,759, `HfBrowseScreens.kt` 1,531. | line counts, 2026-12-22 |

Fixed since the audits, so not in this plan: the in-app privacy statement now says five requests
(`values/strings.xml:12`, `values-en/strings.xml:15`).

## Acceptance criteria (pre-registered)

| # | criterion | gate that proves it | evidence class |
|---|---|---|---|
| AC-1 | With the real file store and a write that fails, the chat that failed shows the "not saved" banner, no other chat does, and Retry saves that chat and clears it | JVM test on the real store with injected file failures, plus an emulator walk | command |
| AC-2 | For every JSON store, a simulated kill at each write step leaves either the old or the new content readable | new JVM fault-step test, one per store | command |
| AC-3 | A native crash in the chat engine while loading or answering leaves the app open with a named reason and a retry | crash-during-load and crash-after-N-tokens device tests through the production plugin; a skipped test fails the gate | command |
| AC-4 | A model that crashed the engine is not loaded again without the user choosing it, and a healthy model is never held because the app was swiped away, stopped, or killed for memory | JVM test of the rules plus emulator walk | command |
| AC-5 | Every finding in F-5 and F-6 is fixed, or closed as "no longer present" with a file and line | JVM or Compose test per fix; UI baselines | command |
| AC-6 | CI runs the existing copy, claims and store checks as non-required jobs, and the context check if those files are published | a green CI run | artifact |
| AC-7 (OPEN, no phone) | First-token time, tokens per second and peak memory are recorded on one physical arm64 phone | a signed measurement record | artifact |
| AC-8 (OPEN, no testers) | Five Arabic speakers who are not the owner complete install, first model and first answer; every stop point is written down | session notes with no personal data | artifact |
| AC-9 | Public and in-repo documents match the code on storage, modules, API level, request count and process model | claims check plus review | command |
| AC-10 (OPEN, no raters) | 30 to 50 real Arabic tasks per recommended model, rated blind by native speakers, pass mark written down first | rating sheet with no personal data | artifact |
| AC-11 | The same Arabic tasks run on the emulator with checks a machine can make: answers in Arabic, not empty, not repeating, follows the format, cites the right passage. This does not show that answers are good | repeatable run with saved outputs | command |
| AC-12 | A native crash in dictation, OCR or document search leaves the app open with a named reason, or the crash cause is ruled out and recorded | device test per engine | command |
| AC-13 | A chat longer than 200 turns keeps every turn after save and reopen, and saving a 200-turn chat among 1,000 chats never writes on the main thread | JVM test plus a strict-mode device run | command |
| AC-14 | From a clean clone on Windows and on Linux, the documented commands alone give a debug APK and one passing test | CI job for Linux, a walk in a fresh folder for Windows | command |

## Scope and non-scope

- **Scope:** `app/`, `feature/chat`, `feature/lab`, `feature/models`, `engine/llamacpp`, `core/lab`,
  `core/runtime`, `core/models`, `core/rag`, `core/speech`, the other `engine/` modules,
  `.github/workflows/`, `scripts/`, `docs/`, `context/docs/`.
- **Non-scope:** new Lab tasks or model families, cloud features, accounts, telemetry, Play (decision
  0002), F-Droid's sherpa-onnx source build, a move to Room or Hilt.

## Steps

| release | # | step | owner | depends on | gate |
|---|---|---|---|---|---|
| 2.7.1 | 0 | Make the release check honest: a SKIPPED state that is not a pass, a changed file hash fails even when the signature is valid, and the test floor moves from 950 to the current count. Correct the setup text: phone APK flag, SDK path, Linux commands, which gates are Windows only | lead | none | the check fails on a skipped gate and on a wrong hash |
| 2.7.1 | 1 | One shared file writer in `:app`, grown from `QueueFileStore.kt`: unique temp name, sync, atomic replace, never truncate the target, report failure. File operations are injected so tests can fail each one. Move every store in F-2 to it, plus `FileLabDraftStore`, `FileRagStore`, the RAG migration journal and `MediaStore`. Deleting a chat also deletes its temp file. Recover chats left as `.json.tmp` off the main thread, after asking (X1) | lead | none | AC-2 |
| 2.7.1 | 2 | A `ConversationSaver` with one queue and one result per chat, on an IO thread. Every chat write (save, create, rename, index, import) returns saved, gone or failed. A failed save does not update the in-memory list. Leaving an unsaved chat waits for that chat's result, then asks. All turns stay on disk, only the engine's history is capped at 200. Low-space warning (X3). UI-1, UI-4, UI-5, UI-6 | lead | 1 | AC-1, AC-13 |
| 2.7.1 | 3 | `EngineCrashGuard`: one injected guard around every chat-model load and answer. Holds a model only on evidence of a native crash, not on every closed app (rules in Phase 3, finding 5). UI-2, UI-3 | lead | 1 | AC-4 |
| 2.8 | 5 | Every F-5 and F-6 finding, V-items included, after re-checking each in current code. UI-8, UI-9, and reduced motion | lead | 2.7.1 | AC-5 |
| 2.8 | 6 | Tests for the modules in F-8, starting with the privacy screens and Whisper | lead | 1 | JVM suite |
| 2.8 | 12 | Arabic task set and its machine checks; poor results change the recommended model or the wording | lead | none | AC-11 |
| 2.8 | 7 | Existing checks in CI as non-required jobs. The context check joins only if the owner publishes the context files | lead | owner yes (T-004) | AC-6 |
| 2.8 | 14 | Contributor path: `scripts/doctor.ps1`, a current emulator and device-test guide, an "add a model" guide, one complete example plugin, a current-state page for the architecture, and a non-required CI job that builds the debug APK | lead | 0; CI job needs owner yes | AC-14 |
| 2.9 | 4a | Protocol for the isolated engine, written before code: request ids, large data by file descriptor, images, answer statistics, model facts, prompt errors that do not unload the model, "connected, no model" state. Move load, unload, template and preview behind a `core:runtime` interface | lead | 3, 6 | contract suite on the in-process engine |
| 2.9 | 4b | Isolated engine in production, chosen when the app starts. On by default only if the contract suite passes on both engines; otherwise it ships off and AC-3 stays open. UI-7 | lead | 4a | AC-3 |
| 2.9 | 11 | Split `ChatStore.kt` along save, stream and document scope, where steps 2 and 4 touch it | lead | 2, 4b | JVM suite, no behaviour change |
| 2.9 | 15 | A build switch that leaves out the native engine for UI contributors, refused by release tasks. How to run the engine contract suite | lead | 4a | builds without the NDK, release refuses it |
| 2.10 | 13 | Dictation, OCR and document search engines: same protection as chat (X4) | lead | 4b | AC-12 |
| 2.10 | 16 | Release and UI gates run on Linux and macOS as well | lead | 0 | same result as on Windows |
| each | 8 | Documents match the code in that release | lead | that release | AC-9 |
| open | 9 | Physical phone measurement and TalkBack pass | owner | a phone | AC-7 |
| open | 10 | Five first-use sessions and the blind Arabic rating | owner | testers | AC-8, AC-10 |

The open rows block no release. Speed, memory and heat on real phones remain unknown until row 9 is done,
and isolation adds memory use, so 2.9 ships with the in-process engine still selectable. A separate process
contains crashes. It is not a security sandbox, and no text may call it one.

## Progress (2026-12-23)

State after the implementation session and the 2.10.0 release cut of 2026-12-23, starting from base
`4efeb83` and the commits named below. Every `PASS` was run in this checkout on 2026-12-23;
`OPEN` is not proven this cycle; `PARTIAL` names the half that is missing. Device evidence is from
`sirrak36` (Android 16 / API 36) and, for the Arabic runs, `sirrak36-6g` (same image, 6 GB RAM),
both x86_64 emulators; no phone and no testers were available. The release cut bumped the version to
2.10.0 / versionCode 44, rebuilt the signed artifacts, recorded them in `store/store-spec.json` and
`store/README.md`, refreshed the UI baselines and store/site screenshots from the signed build, and
ran `scripts/release-check.ps1 -Serial emulator-5558` to **14/14 PASS**. The release commit `0dc1945` was
tagged `v2.10.0`, pushed and released on GitHub; its CI run `51409863063` had all four required jobs
green and `debug-apk` green on ubuntu, while the non-required `claim-set` job exposed a Linux-only
claim-pin newline bug (fixed in the publication commit `a35fc5c`). That run `51412466883` then had every
required job and every non-advisory job green, but failed because GitHub queued the macOS leg for 15
minutes and cancelled it; the macOS leg is now opt-in (`SIRRAK_MACOS_CI=true`). The fix commit `5a4b1e1`
passed CI in run `51416773701` (conclusion **success**: required and non-required jobs green, macOS
skipped, advisory `repo-metadata` fails without failing the run), the Pages deploy `51416773481`
succeeded, and live `validate-repo.ps1` is **36 checks, 0 failed** — docs/94 §5.

### Steps

| release | # | step | status | evidence |
|---|---|---|---|---|
| 2.7.1 | 0 | honest release check | PASS | `e3b27e7`; `scripts/release-check.ps1` reports SKIPPED as not a pass, refuses a changed file hash and an engine switch-off build for release, test floor moved to the current suite; the full run of 2026-12-23 (below) proves both failures are live (no gate skipped; the changed release artifacts fail on hash drift against the 2.7.0 record) |
| 2.7.1 | 1 | shared writer, stores, recovery (AC-2) | PASS | `AtomicFiles` + `FileOps`/`FaultyFileOps` in `:app`; ten stores moved to it; `AtomicFilesTest` and `StoreFaultStepTest` (one case per store), `ConversationRecoveryTest`; JVM suite green |
| 2.7.1 | 2 | `ConversationSaver`, honest results, unsaved-chat flow, all turns kept (AC-1, AC-13) | PASS | `ConversationSaverTest` (22), `ChatSaveRealStoreTest` (real library, injected failures, failed save not shown as saved, Retry saves), `LongChatPersistenceTest` (220/222 turns, 200-turn history cap only in the engine); device: `UnsavedChatDeviceTest` 3/3 PASS and `LongChatStrictModeDeviceTest` 1/1 PASS on `emulator-5558` (StrictMode watched the main thread; 0 violations, no file op on main, 202 turns among 1,000 chats) |
| 2.7.1 | 3 | `EngineCrashGuard` and hold rules (AC-4) | PASS | `EngineCrashGuardTest`, `CrashHoldRulesTest`, UI-2/UI-3 Compose tests; device `HeldModelDeviceTest` 4/4 PASS on `emulator-5558` (real guard + real `LlamaCppEngine` + composed `ChatScreen`; one explicit retry load) |
| 2.8 | 5 | F-5/F-6 findings, UI-8/UI-9, reduced motion (AC-5) | PASS | `2c0b4fe`; tests per finding; `scripts/ui-regression.ps1` 5/5 screens PASS on `emulator-5558` (distances 3, 3, 0, 2, 2 against the 2.7.0 baseline); release cut: baselines refreshed at 1.0×/1.3×/2.0× from the signed 2.10.0 build and 5/5 at distance 0 |
| 2.8 | 6 | tests for under-covered modules | PASS | `2c0b4fe` and the full JVM suite; privacy, whisper, settings, models, llamacpp and engine-isolation modules gained tests |
| 2.8 | 12 | Arabic task set and machine checks (AC-11) | PASS, with a recorded wording change | `docs/2.8-arabic-eval/`: 36 tasks and marks fixed before any run, `score.ps1 -SelfTest` (correct answers pass, 20 mutations fail), saved runs under `baseline-no-system-prompt/`, `baseline-system-prompt/`, `run-1.5b-app-prompt/` and `run-1.5b-format-wording/`. Qwen 0.5B was BELOW MARK with and without the app prompt; the recommended Qwen 1.5B was BELOW MARK with the shipped prompt (overall 19/36, 0.528; format 15/22, content 12/26, three JSON tasks timed out). Follow-up per the step: one form-following paragraph was added to the app default system prompt and the 1.5B run repeated; it was BELOW MARK again (17/36, 0.472; all five answered JSON tasks fenced; 32 of 36 tasks recorded before the 180-minute harness deadline cut the run short, missing tasks scoring as failures — even if all four missing tasks had passed every check the verdict stays below: overall 0.583, arabic 0.923, format 0.636, content 0.654). On the 32 tasks both 1.5B runs answered, 17 passed in each, so the wording trial was reverted; the shipped prompt is the run-3 one. Verdict and records in `docs/2.8-arabic-eval/README.md`; runs archived in `baseline-no-system-prompt/`, `baseline-system-prompt/`, `run-1.5b-app-prompt/`, `run-1.5b-format-wording/`; `score.ps1 -SelfTest` PASS. Machine checks only; AC-10 stays open |
| 2.8 | 7 | checks in CI as non-required jobs (AC-6) | PASS | `.github/workflows/ci.yml` adds `copy-check`, `claims-check`, `store-validation`, `repo-validation`, `debug-apk`, `gate-portability` (ubuntu + macos) and the context check is deliberately absent (the context pack is untracked; docs/90 lines in the workflow header); local runs of the same scripts PASS. Release commit `0dc1945` (run `51409863063`): all four required jobs green, `debug-apk`, `store-validation`, `copy-lint` green; `claim-set`/ubuntu found a Linux-only claim-pin newline bug, fixed in the publication commit. Publication commit `a35fc5c` (run `51412466883`): all four required jobs and every non-advisory job green; GitHub queued the macOS leg for 15 min then cancelled it, failing the run on a non-required leg. `gate-portability-macos` is now opt-in (`SIRRAK_MACOS_CI=true`) and `gate-portability` runs on ubuntu only. Fix commit `5a4b1e1`, CI run `51416773701`: **success** — required and non-required jobs green, macOS skipped, advisory `repo-metadata` fails without failing the run; Pages deploy `51416773481`; live `validate-repo.ps1` 36/36 (docs/94 §5) |
| 2.8 | 14 | contributor path (AC-14) | PASS | `scripts/doctor.ps1`, `docs/91-emulator-and-device-testing.md`, `docs/92-adding-a-model.md`, `docs/93-example-plugin.md`, `docs/05-architecture.md` (current state); `doctor.ps1` PASS locally. A fresh `git clone` of `1ed23ea` in an empty folder, with only the documented commands, built the debug APK (2m 30s) and ran `AuxEngineWireTest` 4/4 (10 s) on Windows. Linux half: on `0dc1945` CI run `51409863063`, the ubuntu `Debug APK build` job built the debug APK from a clean checkout with the documented command and `JVM unit tests` passed the suite on ubuntu (see Verification and docs/94 §5) |
| 2.9 | 4a | isolated-engine protocol and interface (AC-3 contract half) | PASS | `docs/90-isolated-engine-protocol.md`; `EnginePayloadTest` 7 JVM tests; device `EngineContractTest` PASS on `emulator-5558` against both the in-process and isolated engine (1 test, 45.063 s in the combined run; the earlier isolated run took 185 s) |
| 2.9 | 4b | isolated engine in production, chosen at app start; UI-7 (AC-3) | PASS, default OFF | `4efeb83`; `EngineIsolationDeviceTest` 5/5 PASS on `emulator-5558` (73.887 s), including a real `SIGKILL` of the engine process while status was `Loading` and after 2 streamed tokens: `PROCESS_LOST` reported, UI process alive, retry loads and answers in a fresh process; UI-7 notice JVM tests. Default stays **off**: docs/89 §9 turns isolation on only after AC-3 and AC-7 pass, and AC-7 (phone) is open; `EngineIsolationPreference.DEFAULT_ENABLED = false` is the one line to flip. AC-3's crash device tests pass on the emulator |
| 2.9 | 11 | split `ChatStore.kt` | PASS | `b21f596`: `ChatStore` split into `ChatDocuments`, `ChatPersistence`, `ChatTurnClock`; full JVM suite green, no behaviour change |
| 2.9 | 15 | build switch without the native engine, refused for release | PASS | `4efeb83`; docs/90 §10: default build includes `libsirrak_llm.so`; `-PsirrakNativeEngine=false` builds the debug APK without it and release tasks refuse; evidence in docs/90 §10 |
| 2.10 | 13 | dictation, OCR and document-search engines: same protection as chat (X4, AC-12) | PASS on emulator device tests, with limits recorded | `1e97aec`; `app/src/main/java/app/sirrak/isolation/`: `AuxEngineProtocol`, `AuxEngineWire`, `AuxEngineClient`, `IsolatedAuxEngineService` (app manifest, `android:process=":engine"`), `AuxEngineRemotes` (`RemoteTranscriptionEngine`, `RemoteLabOcrService`, `RemoteEmbeddingProviderFactory`); `AppComposition` and `AsrPlugin` select the remote wrappers only when `EngineIsolationPreference` is on (default off, unchanged). Named reasons: `SpeechReasons.PROCESS_LOST` (`speech-process-lost`, dictation retry), `LabOcrFailure.PROCESS_LOST` (`process_lost`, existing OCR retry), `EmbeddingStatus.Failed("embedding_process_lost")` (no crash-loop marker; retry row added), AR/EN copy. JVM: `AuxEngineWireTest`, new cases in `DictationControllerTest`, `DictationActionsTest`, `LabOcrRunnerTest`, `LabOcrTest`, `EmbeddingModelStoreTest`, `AppCompositionTest`. Device: `AuxEngineIsolationDeviceTest` 4/4 PASS on `emulator-5558` (2026-12-23, re-run inside the 14-test combined suite; see Verification) — a Whisper load, an OCR extraction and an embedding open each die in `:engine` while in flight (debug-only `debugCrash` hook, `BuildConfig.DEBUG`), the app process stays alive, the production wrapper/controller/store reports the named reason, the engine PID differs from the app PID and ends in `:engine`, and retry reaches a fresh PID; OCR retry really extracts 20 lines from the bundled Arabic sample, Whisper and embedding retries get their normal load failure because no real model is staged. Limits: the death is hook-induced, not a native abort itself; no real Whisper/embedding model; the UI with the switch ON is not driven end-to-end on device (selection covered by compile + `AppCompositionTest`); the aux engines share `:engine` with chat. `docs/90` §12 |
| 2.10 | 16 | release and UI gates run on Linux and macOS as well | PARTIAL | `11114f7`: `release-check.ps1`, `ui-regression.ps1` (pure .NET PNG dHash; `-SelfCheck`), `doctor.ps1` are cross-platform; the `gate-portability` CI job runs the platform-independent checks on ubuntu (runs `51412466883` and `51416773701`, green) and the same checks on macOS are an opt-in job (`gate-portability-macos`, repository variable `SIRRAK_MACOS_CI=true`, skipped in the green run) after GitHub queued and then cancelled the macOS leg; `ui-regression.ps1 -SelfCheck` PASS locally (15/15 baselines). A full `release-check.ps1`/`ui-regression.ps1` capture on Linux or macOS was not run here and the macOS leg has not run (it needs the signed artifacts, keystore and a booted emulator, per the workflow header), so "same result as on Windows" is **OPEN** |
| each | 8 | documents match the code (AC-9) | PASS | `docs/05-architecture.md` rewritten to the real storage/container/API-28/five-request model; `docs/90`–`93`, `README*`, `CONTRIBUTING.md`, `scripts/README.md`; `check-copy.ps1`, `claims.ps1 -Check`, `validate-store.ps1`, `validate-repo.ps1` PASS on 2026-12-23 (see Verification) |
| open | 9 | physical phone measurement and TalkBack pass (AC-7) | OPEN — owner | no phone; every device number above is emulator-only |
| open | 10 | five first-use sessions and the blind Arabic rating (AC-8, AC-10) | OPEN — owner | no testers or native raters; the 36 tasks can serve as the rating sheet |

### Acceptance criteria (status)

| AC | status | evidence |
|---|---|---|
| AC-1 | PASS | `ChatSaveRealStoreTest` (real library, injected write failure, banner only on the failed chat, Retry saves) + device `UnsavedChatDeviceTest` 3/3 (real `ChatScreen`/`ChatStore`, blocking-failing library); the emulator walk is automated, not a manual walk |
| AC-2 | PASS | `AtomicFilesTest` and `StoreFaultStepTest` (one case per JSON store) in the JVM suite |
| AC-3 | PASS on emulator device tests | `EngineIsolationDeviceTest` 5/5: real `SIGKILL` during load and after 2 tokens → named `PROCESS_LOST`, UI process alive, retry answers; `HeldModelDeviceTest` 4/4 for the in-process crash-hold and retry UI. The shipped default is still the in-process engine (docs/89 §9, AC-7 open): an in-process native crash closes the app and the hold notice appears on the next start |
| AC-4 | PASS | `EngineCrashGuardTest` + `CrashHoldRulesTest` (JVM) and `HeldModelDeviceTest` 4/4 (device, production guard/engine/UI) |
| AC-5 | PASS | `2c0b4fe` tests per finding; `ui-regression.ps1` 5/5 screens on `emulator-5558`; release cut: 5/5 at distance 0 against the refreshed 2.10.0 baselines |
| AC-6 | PASS | workflow on `0dc1945`; all four required jobs green in CI runs `51409863063` and `51412466883`; non-required `claim-set`/ubuntu exposed a Linux-only claim-pin newline bug, fixed in the publication commit; the macOS leg is now opt-in after GitHub cancelled the queued job; green run `51416773701` on `5a4b1e1` (conclusion success; macOS skipped), Pages deploy `51416773481` and live `validate-repo.ps1` 36/36 are recorded in [docs/94](94-2.10.0-release-record.md) §5 |
| AC-7 | OPEN (no phone) | — |
| AC-8 | OPEN (no testers) | — |
| AC-9 | PASS | rewritten `docs/05-architecture.md`; checks listed under step 8 |
| AC-10 | OPEN (no raters) | — |
| AC-11 | PASS, below marks recorded | saved runs in `docs/2.8-arabic-eval/`; both models below the pre-registered marks; one form-following wording trial run and reverted (not better); machine checks only |
| AC-12 | PASS on emulator device tests, limits recorded | `AuxEngineIsolationDeviceTest` 4/4 on `emulator-5558`: process death in `:engine` during a Whisper load, an OCR extraction and an embedding open leaves the app open with a named reason and a retry that reconnects; OCR retries with real extraction, Whisper/embeddings only reach a normal load failure (no model staged). Death induced by a debug-only hook; native abort not reproduced; UI switch-ON path not driven end-to-end. `docs/90` §12 |
| AC-13 | PASS | `LongChatPersistenceTest` (JVM) + `LongChatStrictModeDeviceTest` 1/1 on `emulator-5558` (StrictMode, 0 main-thread disk writes, 202 turns among 1,000 chats) |
| AC-14 | PASS (Windows clean-clone walk + Linux CI build) | a fresh `git clone` of `1ed23ea` with only the documented commands built the debug APK and ran `AuxEngineWireTest` 4/4 on Windows (Verification); on Linux, CI run `51409863063`'s ubuntu `debug-apk` job built the debug APK from a clean checkout and `jvm-tests` passed the suite on ubuntu |

### Verification (2026-12-23, hand-off and release cut)

Commands run in this checkout on 2026-12-23 with JDK 21 and Android SDK 36; device numbers are from `sirrak36`
(API 36, x86_64, `emulator-5558`) and `sirrak36-6g` (same image, 6 GB, `emulator-5556`, Arabic runs only).
The release-cut rows are marked **(release cut)**; the earlier 12/14 run is kept below because it is why the
cut was needed.

| gate / command | result |
|---|---|
| `gradlew :app:testLibreDebugUnitTest testDebugUnitTest` | PASS, BUILD SUCCESSFUL 1m 16s; **1,723 tests, 0 failures, 0 errors, 2 skipped** (floor 1,451); the 2 skipped are the pre-existing `HourglassParityTest` assumptions on the host JVM. Includes `AuxEngineWireTest` and the new step-13 cases |
| `gradlew :app:lintLibreDebug` | PASS, 0 errors, 61 warnings |
| `gradlew :app:assembleLibreDebug` | PASS, `app-libre-debug.apk` 226,355,907 B |
| device: `AuxEngineIsolationDeviceTest,EngineContractTest,EngineIsolationDeviceTest,HeldModelDeviceTest` on `emulator-5558` | PASS, **14 tests, 0 failures, 0 skipped** in 104.114 s: `Aux` 4/4, `EngineContractTest` 1/1 (38.696 s), `EngineIsolationDeviceTest` 5/5, `HeldModelDeviceTest` 4/4. XML and log: `build/device-evidence/final-device-20261223-1758/` |
| `scripts/ui-regression.ps1 -Serial emulator-5558` | PASS, 5/5 screens, distances 3/3/0/2/2 against the committed 2.7.0 baseline (before the release cut). **(release cut)** Baselines refreshed from the signed 2.10.0 build at 1.0×, 1.3× and 2.0× on a clean install (onboarding skipped, no chat model), then `ui-regression.ps1` 5/5 at distance 0 at all three scales; provenance in `scripts/README.md` |
| `scripts/release-check.ps1 -Serial emulator-5558` (before the cut) | **FAIL, 12 of 14 gates PASS**. Before the version bump the rebuild of this tree was 165,446,951 B, sha256 `66894d35…` (APK) and 74,222,053 B, sha256 `d7a2acd0…` (AAB), both correctly signed (cert `4537ECEB…`) but different from the 2.7.0 record (165,263,683 B `BDBC6C72…`; 74,034,258 B `1F6B4943…`), so both `artifact-*` gates failed; recording new artifacts was owner-gated. The 2.7.0 record was left intact |
| `gradlew :app:assembleLibreRelease :app:bundlePlayRelease` **(release cut)** | PASS, BUILD SUCCESSFUL in 7m 35s; `app-libre-release.apk` 165,446,959 B sha256 `2F92DDA9F23F813E98AB7E83F972038833A6D539E62E0B1179E6E7F754419988`; `app-play-release.aab` 74,222,019 B sha256 `22EA8CA93B39C23CCDF0A6699847A2390419E208C116EB00379631486C3F7734`; version 2.10.0 / versionCode 44, recorded in `store/store-spec.json` and `store/README.md` |
| `scripts/release-check.ps1 -Serial emulator-5558` **(release cut)** | **PASS, 14 of 14 gates**, 0 failed, 0 skipped: gradle, jvm-tests (1,723, minimum 1,451), lint (0 errors, 61 warnings), artifact-apk-libre (165,446,959 B, sha256 `2f92dda9…`, v2-signed, cert `4537eceb…`), artifact-aab-play (74,222,019 B, sha256 `22ea8ca9…`, jarsigner valid), native-payload, store-assets (first run failed: the Arabic `whats_new.txt` was 548 chars for Play's 500 — trimmed to 449 and revalidated), claim-set, dead-code, licence-report, public-site-build, public-site (282 checks), ui-regression (5/5, distance 0). The first rerun failed ui-regression on `home` (28) and `library-models` (16) because the app still held the capture-time model and chat; after `pm clear` and skipping onboarding it passed 5/5 at distance 0. Report `build/release-check.json` |
| store/site screenshots **(release cut)** | eight frames recaptured at 1080×2400 from the signed 2.10.0 build on `emulator-5558` (store) and regenerated at 720×1280 (site); provenance and digests in `store/screenshots/README.md`; UI baselines refreshed at 1.0×/1.3×/2.0× |
| `scripts/check-copy.ps1` | PASS (8 modules, 3,124 resources, 1,556 refs; AR/EN parity, claim bans) |
| `scripts/claims.ps1 -Check` | PASS (5 endpoints; generated claim files and public copy agree) |
| `scripts/validate-store.ps1` | PASS (79 checks, version 2.7.0 before the cut; **(release cut)** 79 checks, version 2.10.0) |
| `scripts/validate-repo.ps1` (full, live) | PASS (36 checks, 0 failed) on the 2.7.0 release before the cut, and **(release cut)** PASS (36 checks, 0 failed) on 2.10.0 after the release push: GitHub repo settings and branch protection on `main`, the published `v2.10.0` release with every required asset whose GitHub-computed digests and sizes match `store/store-spec.json` (APK 165,446,959 B `sha256:2f92dda9…`, AAB 74,222,019 B `sha256:22ea8ca9…`, `SHA256SUMS` 177 B `sha256:876f872a…`), and all live site URLs returning 200 (site serves 2.10.0) |
| GitHub Actions CI, release commit `0dc1945` **(release cut)** | run [51409863063](https://github.com/ahmadmhmdsy/sirrak/actions/runs/51409863063): required jobs **JVM unit tests (libre debug)**, **Android lint (libre debug)**, **Arabic eval**, **Public site (build, validate, committed output)** all succeeded; non-required `Debug APK build` succeeded on ubuntu (Linux half of AC-14), `Store assets` and `Copy lint` succeeded; `Claim set` and ubuntu `Release/UI gate portability` failed on a Linux-only claim-pin newline and were fixed in the publication commit; `Repo metadata` (advisory) fails without `REPO_AUDIT_TOKEN`; the run was cancelled by the publication push's concurrency group while the macOS leg was queued. Pages deploy run [51409862947](https://github.com/ahmadmhmdsy/sirrak/actions/runs/51409862947) succeeded; live `llms.txt` says "Version 2.10.0 · release date 2026-12-23" |
| GitHub Actions CI, publication commit `a35fc5c` **(release cut)** | run [51412466883](https://github.com/ahmadmhmdsy/sirrak/actions/runs/51412466883): all four required jobs succeeded; `Copy lint`, `Store assets`, `Claim set`, `Debug APK build` and ubuntu `Release/UI gate portability` succeeded (the claim-pin fix works on Linux); `Repo metadata` (advisory) failed without `REPO_AUDIT_TOKEN` (continue-on-error); the macOS leg was queued 15 minutes and **cancelled by GitHub** before it started, and a cancelled non-required job fails the run → conclusion **failure**. `.github/workflows/ci.yml` then made macOS opt-in (`gate-portability-macos`, `SIRRAK_MACOS_CI=true`) and kept ubuntu in `gate-portability`; the green run on that fix is recorded in docs/94 §5. Pages deploy run [51412466885](https://github.com/ahmadmhmdsy/sirrak/actions/runs/51412466885) succeeded; live `validate-repo.ps1` 36/36 |
| GitHub Actions CI, macOS opt-in commit `5a4b1e1` **(release cut)** | run [51416773701](https://github.com/ahmadmhmdsy/sirrak/actions/runs/51416773701): conclusion **success** — all four required jobs and `Copy lint`, `Store assets`, `Claim set`, `Debug APK build`, ubuntu `Release/UI gate portability` green; `gate-portability-macos` skipped (opt-in variable unset); advisory `Repo metadata` failed without `REPO_AUDIT_TOKEN` and did not fail the run. Pages deploy [51416773481](https://github.com/ahmadmhmdsy/sirrak/actions/runs/51416773481) succeeded; live `validate-repo.ps1` 36/36 |
| `scripts/doctor.ps1` | PASS |
| `scripts/ui-regression.ps1 -SelfCheck` | PASS (all 15 baselines) |
| `docs/2.8-arabic-eval/score.ps1 -SelfTest` | PASS (correct answers pass, 20 mutations fail) |
| clean-clone walk on Windows (AC-14, step 14) | PASS: `git clone` of `1ed23ea` into an empty folder (0 untracked files), then the documented `gradlew :app:assembleLibreDebug` → BUILD SUCCESSFUL 2m 30s, `app-libre-debug.apk` 225,295,504 B, and `gradlew :app:testLibreDebugUnitTest --tests app.sirrak.isolation.AuxEngineWireTest` → BUILD SUCCESSFUL 10s, 4 tests 0 failures; JDK 21/SDK 36 from the environment as documented. Outside the checkout (`E:\android_apps\sirrak-clean-walk`, removed after the walk) |
| `context/scripts/validate-context.ps1` | PASS (0 errors, 1 warning: `.gitignore` has no `context/.dev/`); `rotate-context.ps1 -Check` both regions within cap |

Not run or not provable here: a full signed `release-check.ps1`/`ui-regression.ps1` capture (and screenshot
comparison) on Linux or macOS (step 16 stays PARTIAL; the ubuntu portability job runs the platform-independent
checks and `-SelfCheck`, the macOS leg is opt-in via `SIRRAK_MACOS_CI`, GitHub cancelled its first queued
request and it was skipped in the green run `51416773701`); a phone measurement (AC-7); first-use sessions
and native-speaker rating (AC-8, AC-10). The
release cut, tag, GitHub release, CI (AC-6), the Linux clean-clone build (AC-14) and the live repository
validation (36 checks) are done: version 2.10.0, artifacts recorded, gates 14/14 —
[docs/94](94-2.10.0-release-record.md) §5.

## UI specification

Rules: notices are ruled rows, not cards. At most two notices show at once. Error red is for loss only.
Names and sizes inside Arabic text use the existing bidi isolation. Every new notice uses `AnnounceOnce`,
because a live region on a newly inserted node says nothing (`Accessibility.kt:61-66`). Arabic wording
below is a draft: no native speaker outside the project has read it.

```
header:      wordmark                         model chip (Ready / Loading / On hold)
notice:      recovery after a crash (UI-2, UI-3)
body:        transcript, or the empty state
status slot: ONE of: save failed, else low space (UI-4, UI-5)
composer:    persona, meter, documents, attachments, text field
```

| id | when | what the user sees | actions |
|---|---|---|---|
| UI-1 | New chat, opening history, or shared text while the current chat is unsaved | The app retries the save. If it fails, a dialog: «هذه المحادثة غير محفوظة» / "This chat isn't saved". «إن غادرتها الآن فقدت ما لم يُحفظ منها.» / "If you leave now, you lose the unsaved part." | «أعد الحفظ» / "Save again"; «صدّر نسخة» / "Export a copy"; «غادر دون حفظ» / "Leave without saving" (red) |
| UI-2 | The app closed while loading a model | «أُغلق سِرِّك أثناء تحميل النموذج» / "Sirrak closed while loading the model". «لم نُعد تحميل %1$s تلقائيًا. محادثاتك المحفوظة باقية.» / "We did not reload %1$s automatically. Your saved chats are still here." The chip reads «موقوف مؤقتًا» / "On hold". The "Get a model" button shows only when no model is selected | «اختر نموذجًا آخر» / "Choose another model"; «جرّبه مرة أخرى» / "Try it again". No dismiss. Clears on a successful load or a model change |
| UI-3 | The app closed while answering and the system reports a native crash. Closed for lack of memory: «قد يكون هذا النموذج أكبر من ذاكرة جهازك.» / "This model may be too large for this phone's memory." Closed by the user: no notice | «أُغلق سِرِّك أثناء كتابة الإجابة. سؤالك محفوظ.» / "Sirrak closed while writing the answer. Your question is saved." The second sentence shows only when the question is on disk. The model is held as in UI-2 | «أعد السؤال» / "Ask again"; «اختر نموذجًا آخر» |
| UI-4 | A save failed | Full disk: «لم تُحفظ آخر الرسائل: المساحة ممتلئة.» / "Latest messages not saved: storage is full." Any other cause: «لم تُحفظ آخر الرسائل. ما زالت ظاهرة هنا فقط.» / "Latest messages not saved. They exist only on this screen." | «أعد الحفظ», «صدّر نسخة». While retrying: «جارٍ الحفظ…» / "Saving…", disabled. On success say «حُفظت المحادثة.» / "Chat saved." and remove |
| UI-5 | Free space under 200 MB, checked on opening a chat and after a save; clears above 300 MB | «المساحة المتبقية قليلة (%1$s). قد لا تُحفظ الرسائل الجديدة.» / "Little space left (%1$s). New messages may not be saved." Muted ink, never blocks sending, hidden while UI-4 shows | «إدارة المساحة» / "Manage storage"; «لاحقًا» / "Later" (this session) |
| UI-6 | Chats were recovered from `.json.tmp` | One line in history, as plurals: «استعدنا محادثتين لم يكتمل حفظهما.» / "We recovered 2 chats that had not finished saving." A temp file with no saved chat may be one the user deleted, so ask: «استعادة» / "Restore" or «حذف» / "Delete". If two versions differ, keep the newer and store the older as a named copy with its attachments copied too. Unreadable: «تعذّرت قراءة محادثة واحدة. أبقينا ملفها.» / "One chat could not be read. We kept its file." | Restore, Delete, Dismiss |
| UI-7 | The isolated model process stopped (2.9) | With text: «توقّف النموذج أثناء الإجابة. ما كُتب محفوظ.» / "The model stopped while answering. What it wrote is saved." Without: «توقّف النموذج قبل أن يبدأ الإجابة.» / "The model stopped before it began answering." Switch under Diagnostics: «تشغيل النموذج منفصلًا عن التطبيق» / "Run the model separately from the app", helper "Protects the app if the model stops; uses more memory." | Continue, Ask again. The switch says it takes effect the next time the app opens |
| UI-8 | Lab task rows | «جاهز» / "Ready", «يُحمَّل…» / "Loading…", «تعذّر التحميل» / "Couldn't load", «يحتاج نموذجًا» / "Needs a model", «يحتاج محركًا» / "Needs an engine". One announcement per change | each row opens its page, which gives the reason |
| UI-9 | 20 Lab drafts stored | «نحتفظ بآخر 20 عملًا. العمل التالي يحذف الأقدم.» / "We keep the last 20 items. The next one removes the oldest." A running draft is never removed | none |

Rename and import failures show in their own dialog or row, not in the status slot. Action rows use
`FlowRow` with 48dp targets and wrapped labels.

Decisions for the V-items: «أكمل الإجابة» / "Continue answer" against «ابدأ من جديد» / "Start over" (V-09);
speed once, in the stats line (V-10); language opens a page (V-11); «التحقق التلقائي متوقف» / "Automatic
checks off" (V-13); field label «النص» with the instruction as supporting text (P2-03); content direction
instead of forced RTL (P2-02).

Baselines: each notice in Arabic and English, light and dark, at font scale 1.3 and 2.0, on 720x1280, plus
one with UI-2 and UI-4 together and low space true. TalkBack speech stays unverified without a listener.

## Gates

| gate | command | expected | run when |
|---|---|---|---|
| JVM tests | `./gradlew :app:testLibreDebugUnitTest testDebugUnitTest --console=plain` | exit 0 | every step |
| lint | `./gradlew :app:lintLibreDebug --console=plain` | 0 errors | every step |
| release check | `pwsh -File scripts/release-check.ps1` | all gates PASS, none skipped | before release |
| UI baselines | `pwsh -File scripts/ui-regression.ps1` | no unexplained difference | step 5 |

## Risks

| risk | impact | mitigation |
|---|---|---|
| Moving inference to another process breaks vision, continuation or speed | chat regresses for everyone | step 4a designs the protocol first and one contract suite runs on both engines; in-process stays selectable for one release |
| Changing the writer damages existing chats | data loss, the thing we are fixing | tests on copies of 2.7.0 data, no format change |
| A chat over 200 turns is opened in 2.7.0 after a downgrade | 2.7.0 drops the oldest turns at its next save | say so in the release notes; a backup keeps them |
| Blaming a healthy model for a closed app | the user is told to change a model that works | finding 5 rules; Android 9 and 10 need two closures in a row |
| Android kills the engine process under memory pressure | answers stop midway | show the reason, keep the partial answer, offer Continue |
| No phone or testers are available | AC-7 and AC-8 stay open | mark BLOCKED, do not claim them |

## Rollback

Each step is its own commit and reverts alone. No stored format changes, so 2.7.0 reads data written by
2.8, except that it keeps only the newest 200 turns of a chat it saves. The engine switch stays until one
release has shipped with it.

---

# Review record (/autoplan)

Mode: SELECTIVE EXPANSION. Codex is not installed on this machine, so every "outside voice" is one
independent Claude reviewer, tagged `[subagent-only]`. Nothing here was run; findings are code-reading.

## Phase 1: CEO review

### 0A. Premise challenge

| # | premise | evaluation |
|---|---|---|
| P1 | Reliability comes before new features in 2.8 | Reasonable. F-1 and F-2 break a promise the app makes in words. |
| P2 | A native crash is likely enough to justify process isolation | **Assumed.** No recorded crash rate exists. The project's own launch rule demands it, but it was written before anyone measured. Step 3 (crash marker) is cheap and covers the worst case, a crash on every launch attempt. |
| P3 | A chat can really be lost by the delete-then-rename gap | True by code reading; the window is short, so it is rare. The hidden save failure (F-1) needs only a full disk, which is common on phones holding several gigabytes of models. F-1 is the more likely harm. |
| P4 | Emulator evidence is not enough | True, and stated by the project itself (T-003). |
| P5 | The owner can get one phone and five Arabic speakers | **Unknown.** Only the owner can answer. |
| P6 | GitHub-only distribution stays | Decision 0002 for Play. It caps how many users the app can learn from. |

Doing nothing: the app keeps telling people a chat is saved when it is not, and nobody finds out because
there is no telemetry and there are no recorded users.

### 0B. Existing code leverage

| sub-problem | already exists | use |
|---|---|---|
| Atomic replace | `QueueFileStore.kt:52` (`Files.move` with `ATOMIC_MOVE`), `MediaStore.kt:234`, `FileRagStore.kt:303` | lift the `QueueFileStore` form into one helper |
| Crash-loop marker | `EmbeddingModelStore.kt:66-119` | same pattern for chat models |
| Native crash facts | `ApplicationExitInfo` read in `AndroidDiagnosticsFacts.kt:73`; `process_exit` event | feed the recovery card, no new collection |
| Isolated engine | `RemoteInferenceEngine`, `IsolatedEngineService`, `EngineWire`, device test | extend, do not rewrite |
| Second process skips app start-up | `SirrakApplication.kt:17` | already handled |
| Save banner and Retry | `ChatScreen.kt:873`, `ChatStore.retrySave` | works once the store tells the truth |

### 0C. Dream state

```
CURRENT (2.7.0)                 THIS PLAN (2.8)                     12-MONTH IDEAL
save errors hidden       --->   save errors shown, retry works --->  chats survive any kill, tested in CI
native crash kills app   --->   bad model named, app stays     --->  every native engine out of process
emulator evidence only   --->   one phone, five people         --->  a small standing tester group
"good Arabic" by 24 cases --->  unchanged                      --->  published human-rated Arabic score
docs describe old design --->   docs match code                --->  claims checked on every change
```

### 0C-bis. Alternatives

| approach | summary | effort | risk | pros | cons |
|---|---|---|---|---|---|
| A. Minimal | Steps 1-3 only: writer, honest save, crash marker | S (human ~3 days / CC ~2 h) | Low | fixes both broken promises; small diff; easy revert | one crash still closes the app once |
| B. Full isolation first | Finish the second process, then everything else | XL (human ~4 weeks / CC ~2 days) | High | meets the launch rule outright | data fixes wait behind the riskiest change |
| **C. Staged (chosen)** | A ships alone as 2.7.1; isolation follows in 2.8 behind a build switch | L (human ~4 weeks / CC ~2 days) | Med | users get the data fix first; isolation is measured before it becomes default | two releases to verify |

Chosen by completeness: C covers everything in B and removes the wait.

### 0D. Scope analysis

The plan touches far more than eight files, which is a smell. It is a set of independent steps, so the
answer is separate releases, not fewer fixes. Minimum for the core goal: steps 1, 2 and 3.

| # | expansion | effort | decision | why |
|---|---|---|---|---|
| X1 | Repair on first launch: chats stranded as `.json.tmp` by older versions come back | S | ACCEPTED | same files as step 1; gives back data already lost |
| X2 | Tell the person after a restart: "The last model closed the app. Try it again or pick another" | S | ACCEPTED | completes step 3 using exit facts Android already keeps |
| X3 | Low-space warning before a chat save fails, not only before a download | S | ACCEPTED | same cause as F-1 |
| X4 | Move OCR, dictation and document search engines out of process too | XL | DEFERRED | outside the blast radius; chat first |
| X5 | A weekly reminder to export a backup | M | DEFERRED | new behaviour; needs a design decision |
| X6 | Human-rated Arabic score, the planned 300 prompts | L, people needed | DEFERRED | valuable, but needs raters; see premise P5 |

### 0F. Mode confirmation

SELECTIVE EXPANSION is confirmed. The owner asked to finish the app over several versions, so nothing is cut,
and each addition (X1 to X5) was decided one by one.

### 0E. Decisions to settle before coding

```
HOUR 1   Helper lives in :core:runtime, plain JVM, no Android imports. Uses Files.move ATOMIC_MOVE.
HOUR 2-3 If a target and its .tmp both exist: keep the target unless it does not parse.
HOUR 4-5 Six places cast InferenceEngine to LlamaCppEngine; isolation needs an interface for them first.
HOUR 6+  Retry, "gone" and "failed" must be three different results, or the 1.9 false banner returns.
```

### Section 1. Architecture

```
 :feature:chat ChatStore ---> ConversationLibrary (core:runtime contract)
        |                              |
        |                     FileConversationLibrary (app) --.
        |                     FileConversationStore           |
        |                     FileModelSettingsStore          +--> [NEW] AtomicFiles (:app)        
        |                     FileAttachmentStore             |
        |                     FingerprintModelIdentity     --'
        v
 InferenceEngine (contract) --+--> LlamaCppEngine          [app process, today]
        ^                     '--> RemoteInferenceEngine --binder--> IsolatedEngineService (:engine)
        |                                                              '--> LlamaCppEngine --> JNI
 [NEW] EngineTools (templates, prompt preview)
 used by AppModelControlService, AppRetryModelHost, ModelControlPanels, ModelDetailPage, Panels
```

Three issues. First, the production engine is reached by casting to its concrete class in six places
(`AppModelControlService.kt:249,256`, `AppRetryModelHost.kt:30`, `ModelControlPanels.kt:69`,
`ModelDetailPage.kt:54`, `Panels.kt:300`); `AppRetryModelHost` uses a hard cast, so swapping the engine
would crash retry. Second, the remote engine does not override image input, model facts, loaded context
size or capabilities, and the wire sends only built-in templates, so custom ones are dropped. Third,
Android limits one binder message to about 1 MB; a long history plus document text sent as one bundle can
exceed it. Fix: an interface first, then the parity list, then file-descriptor transfer for images and
large prompts. Rollback is a build switch plus git revert, since no format changes.

### Section 2. Error and rescue registry

| codepath | what can go wrong | rescued today | user sees today | required |
|---|---|---|---|---|
| Conversation save | disk full, folder unwritable (`IOException`) | caught, logged only | nothing. **CRITICAL GAP** | typed `Failed`, banner, Retry |
| Conversation save | killed between delete and rename | no | the chat is gone. **CRITICAL GAP** | atomic move, `.tmp` repair |
| Import, branch, rename (`ChatStore.kt:1214,1420,1482`) | same write errors | returns true | "done" when it is not. **GAP** | use the typed result |
| Model settings save | same | caught, logged | settings quietly revert | snackbar with the reason |
| Attachment details write (`FileAttachmentStore.kt:289`) | same | rethrown to the caller; delete-then-rename gap remains | a kill in the gap loses the attachment's details | atomic move |
| Chat model load | native abort | no | app closes. **CRITICAL GAP** | crash marker, recovery card |
| Generation | native abort | no | app closes, partial answer may be lost. **GAP** | isolation; keep the partial |
| Remote engine | process killed for memory | `onRemoteLost` | not in production | named reason, Continue |

`runCatching` around file writes is the root smell: it also catches errors nobody planned for. New code
catches `IOException` and `SecurityException` by name.

### Section 3. Security

The plan adds no network request, permission or exported component. `IsolatedEngineService` must stay
unexported, and it is checked in step 4. A hostile GGUF file is the main threat: likelihood low, impact
high today, because parsing runs in the process that holds every chat. A second process under the same
app id contains a crash but **not** a takeover, since both share the same files. Real containment needs
`android:isolatedProcess="true"`, which removes file access and needs a file descriptor for the model.
Decision: describe this plan as crash containment, never as a sandbox. Shared text (`EXTRA_TEXT`) has no
length cap that I found in `MainActivity.ingest`; `SharedIntake.kt:26` is added to step 5 for a check.

### Section 4. Data flow and interaction edge cases

```
turns --> snapshot --> encode --> write .tmp --> sync --> atomic move --> index update --> saved
  |          |           |           |            |            |              |
 empty:    replaced     throws:    disk full:   slow disk:  unsupported:   fails: index is
 no save   draft: Gone  Failed     Failed       off main    plain replace  rebuilt from files
                                                thread
```

| interaction | edge case | handled in plan | how |
|---|---|---|---|
| Save | newer save finishes before an older one | yes, today | version check, `ChatStore.kt:1675` |
| Save | Retry pressed while a save is running | add | same lock; show "saving" |
| Launch | both target and `.tmp` present | add | keep the target if it parses |
| Launch | 1,000 chats, many `.tmp` | add | repair runs once, off the main thread |
| Model load | crash on every try | step 3 | marker blocks auto-retry |
| Model load | user removes the crashing model | add | clear its marker |
| Answer | engine process dies midway | step 4 | keep the partial, offer Continue |

### Section 5. Code quality

There are 23 rename call sites in 14 files and at least four different policies for a failed
rename. This is the clearest DRY problem in the app, and it is what caused F-2: `QueueFileStore` got the
right form, and the chat store never did. Helper names and comments that call these writes atomic are
corrected with the fix. The helper must stay small: write, move, repair.
It must not grow into a storage framework.

### Section 6. Tests

| new thing | type | exists? | test to write |
|---|---|---|---|
| AtomicFiles, kill at each step | JVM | no | inject a failing file step; assert old or new content |
| Real library save failure to banner | JVM | **no**, the fake throws where the real store does not | real `FileConversationLibrary` with a file where its folder should be |
| `.tmp` repair | JVM | no | target missing, target broken, both valid |
| Crash marker | JVM | embedding model only | mark, restart, blocked, cleared by choice |
| Remote engine parity | device | crash and stream only | one contract suite run on both engines |
| Wire format | JVM or device | no | options round trip, custom template, long history |

The 2am test: fill the disk, send a message, see the banner, free space, press Retry, kill the app, reopen,
and read the message. The hostile test: a truncated GGUF with a valid header.

### Section 7. Performance

Syncing on every save adds a disk flush, roughly 5 to 50 ms on phone storage (estimate, not measured).
Saves already run off the main thread, so the screen is unaffected. Sending each token across processes
adds a small cost that is invisible at phone speeds, but model load must not copy the file. Two processes
raise base memory by an unmeasured amount; step 4 records it before the switch becomes default.

### Section 8. Observability

There is no telemetry by design, so the diagnostics report is the only view into failures. It has three
events today, and none covers a failed save. Add `save_failed` (store name and error class only) and
`engine_exit` (reason only), both inside the existing field whitelist. With those, a report sent three
weeks later can explain a lost chat; without them it cannot.

### Section 9. Rollout

Order: 2.7.1 (steps 1, 2, 3 and X1 to X3), then 2.8 with isolation off by default, then on after AC-3 and
AC-7 pass. Installing 2.7.0 over 2.7.1 is blocked by Android's version rule, so rollback means a new
release with the change reverted. After release: install over 2.7.0 with real chats, confirm the count
matches, and run the disk-full walk.

### Section 10. Trajectory

Reversibility 4 of 5: no format changes, and isolation has a switch. Debt added: two engine paths to
test for one release, so step 4 needs a removal date (2.9). Debt removed: duplicate writers, stale
architecture document. What follows: once chat runs out of process, OCR and dictation can reuse the wire.

### Section 11. Design intent

The plan names four new things people will see: the save banner, the crash recovery card, the low-space
warning and Lab's named failures. It does not yet say what each looks like or says. Phase 2 settles this.

```
launch --> last exit was a model crash? --yes--> recovery card --> [try again] [choose another]
   |no                                                                  |             |
   v                                                                    v             v
 chat --> send --> save fails --> banner [retry] [export]            load model    model list
```

### Failure modes registry

| codepath | failure | rescued | test | user sees | logged |
|---|---|---|---|---|---|
| chat save | disk full | N | N (fake only) | silent | logcat only. **CRITICAL GAP** |
| chat save | kill mid-write | N | N | silent | N. **CRITICAL GAP** |
| chat model load | native abort | N | N | app closes | exit reason only. **CRITICAL GAP** |
| settings save | disk full | N | N | silent | logcat only. **CRITICAL GAP** |
| Lab draft 21 | oldest evicted | n/a | UNKNOWN | silent | N |
| remote engine | process killed | Y | Y (device) | not in production | N |

### NOT in scope

- X4, X5 and X6 above, each deferred with its reason.
- Play and F-Droid: decision 0002 and the sherpa-onnx source build.
- A real sandbox (`isolatedProcess`): needs descriptor-only model loading; revisit after step 4.
- Room or Hilt: the files and container work; the fault is one helper.

### Dream state delta

After this plan the app is honest about saving and survives a bad model. Still missing against the
12-month ideal: a published Arabic quality score, a standing tester group, and isolation for the other
native engines.

### Outside voices

CODEX SAYS (CEO): not run, `[codex-unavailable]`.

CLAUDE SUBAGENT (CEO, strategic independence) `[subagent-only]`. It read the plan before the review record
was added, and confirmed F-1, F-2 and F-3 in code. Eight findings:

| # | severity | finding | checked | response |
|---|---|---|---|---|
| S1 | critical | No demonstrated users; user sessions come at step 10 of 11 | GitHub on 2026-12-22: 0 stars, 1 fork, 0 issues, 124 APK downloads over 30 releases, 20 for 2.7.0 | sessions and a phone baseline move beside steps 1-3, if the owner can arrange them |
| S2 | critical | Nobody has tested whether Arabic answers are useful; AC-8 passes on a useless answer | CI's Arabic check covers retrieval | add AC-10; X6 returns in a smaller form |
| S3 | high | "Ask your private Arabic PDF" may be a stronger focus than general chat | judgement | owner's choice; test it in the sessions |
| S4 | high | A phone exists in the records, and no model was ever loaded on it | `docs/31:92`, `docs/34:104` | ask the owner; measure before isolation |
| S5 | high | Isolation is a project, not a step | six concrete casts, parity gaps in section 1 | own release (2.9), with a switch that works at run time |
| S6 | high | GitHub-only distribution filters out the main user | decision 0002 | owner's choice, with costs |
| S7 | medium | No alternatives | the first draft had none | 0C-bis added; SQLite rejected below |
| S8 | medium | Polish has no cut line | F-5, F-6, F-11 | keep accessibility blockers; V-items wait for evidence |

SQLite or Room instead of files: rejected for now. It would remove F-2, but it needs a migration of every
stored chat, which is itself a way to lose them, while the helper fixes the same fault in one class.

```
CEO DUAL VOICES: CONSENSUS TABLE           Claude   Codex  Consensus
  1. Premises valid?                       partly   N/A    N/A
  2. Right problem to solve?               partly   N/A    N/A
  3. Scope calibration correct?            no       N/A    N/A
  4. Alternatives sufficiently explored?   no       N/A    N/A
  5. Competitive/market risks covered?     no       N/A    N/A
  6. 6-month trajectory sound?             no       N/A    N/A
```

### Changes made to the plan by this phase

- **Order:** 2.7.1 = steps 1-3 and X1-X3, with the phone baseline and sessions beside it. 2.8 = answer quality
  and accessibility. 2.9 = isolation. Steps that need people or a phone depend on the owner (premise P5).
- **Step 2 widened:** create, rename, index and import writes report failure too, not only `save`. A failed
  save must not update the in-memory list as though it had worked (`FileConversationLibrary.kt:123-139`).
- **Step 1 list:** add `FileLabDraftStore.kt:25-36`, which hides failures. Remove `FileAttachmentStore.kt:227`,
  which writes to a new id.
- **AC-3 narrowed:** it covers chat models only. Dictation, OCR and document search still run in the app process.
- **AC-10 added:** 30 to 50 real Arabic tasks, rated blind by native speakers, with the pass mark written down first.

### Premise gate (owner, 2026-12-22)

- **Direction:** "save what you found then update the plan to proceed with the recommended one as i want
  finish the app with no issue even if its another several version". The recommended direction was: fix
  saves, then evidence, with isolation in 2.9.
- **Testing this cycle:** "Neither for now". P5 is answered: no phone, no testers.
- **Effect on the review:** S1 and S4 cannot be acted on now and stay open. Row 12 (V-items wait) is
  reversed. X4 moves from deferred to 2.10. X5 stays deferred because it is a new feature.
- **Not asked separately:** P6 (GitHub-only) stays as decision 0002 has it. S3 (focus on documents) was
  offered and not chosen.

### What already exists

See 0B: every sub-problem in steps 1 to 4 has a working form in the repo to extend. Nothing is rebuilt.

### CEO completion summary

| item | result |
|---|---|
| Mode | SELECTIVE EXPANSION |
| Step 0 | approach C, now four releases |
| Architecture | 3 issues |
| Errors | 8 paths mapped, 3 critical gaps |
| Security | 2 issues, 1 with high impact |
| Data and interaction | 7 edge cases, 4 added |
| Quality / Tests | 2 issues / 6 gaps |
| Performance / Observability / Rollout | 2 costs to measure / 2 events missing / 1 rollback limit |
| Trajectory | reversibility 4/5 |
| Design | 4 surfaces undefined, passed to Phase 2 |
| Failure modes | 6 listed, 4 critical gaps |
| Expansions | 6 proposed, 4 accepted (X4 in 2.10), X6 split into AC-10 and AC-11, X5 deferred |
| Outside voice | subagent only |
| Unresolved | none waiting on a decision; AC-7, AC-8 and AC-10 open |

### Implementation tasks (CEO)

- [ ] **C1 (P1, human: ~1 day / CC: ~30 min)** core/runtime: one atomic file writer, used by all five stores. From F-2.
- [ ] **C2 (P1, human: ~2 days / CC: ~1 h)** chat storage: report failed saves and show the banner. From F-1.
- [ ] **C3 (P1, human: ~1 day / CC: ~30 min)** chat storage: recover chats left as `.json.tmp`. From X1.
- [ ] **C4 (P1, human: ~2 days / CC: ~1 h)** models: crash marker and recovery card. From F-4, X2.
- [ ] **C5 (P2, human: ~half a day / CC: ~20 min)** diagnostics: `save_failed` and `engine_exit`. From section 8.
- [ ] **C6 (P2, human: ~2 days / CC: ~1 h)** engine: remove the six concrete casts. From section 1.

## Phase 2: Design review

Codex unavailable, one independent reviewer (single voice). It read only Part 1. One of its searches also
printed four scope rows (X1 to X4) from this record; it reported that itself. No mockups: the gstack
designer is not installed. Everything here comes from reading code and the design system, not from screens.

### Step 0. Scope

Design completeness was **3/10**. The plan named files and faults but said only "banner", "recovery card"
and "warning". A 10 gives position, priority, wording, exits and announcements for each. `DESIGN.md`
exists and governs. Reused: `SaveFailureBanner` (`ChatScreen.kt:1282`), `AnnounceOnce`, `statusLiveRegion`,
the pill tones, the engine-failure rows, and the Library storage section.

### Outside voice: 12 findings

| # | severity | finding | result |
|---|---|---|---|
| D-1 | critical | `adopt()` replaces the transcript and sets `saveFailure = false` (`ChatStore.kt:1374-1390`), so New chat, history and shared text discard an unsaved chat. I confirmed this in code | UI-1 |
| D-2 | critical | The empty chat shows "Get a model" whenever the engine is `Unloaded` (`ChatScreen.kt:435`), so a held model looks deleted. I confirmed this in code | UI-2 |
| D-3 | high | Recovery card unspecified, and a card breaks `DESIGN.md` | UI-2 |
| D-4 | high | No priority rule when several problems are true | status slot |
| D-5 | high | A crash while answering was left until 2.9, yet the model reloads at start (`LlamaCppPlugin.kt:91-98`) and retry repeats the crash | step 3 widened, UI-3 |
| D-6 | high | The save banner always blames space, duplicates "Retry", and is a live region on a new node | UI-4 |
| D-7 | high | Low-space warning had no threshold or exit | UI-5 |
| D-8 | medium | Recovered chats return silently | UI-6 |
| D-9 | medium | Isolated-engine text is jargon (`strings.xml:109`) and the switch had no place | UI-7 |
| D-10 | medium | Lab rows merge loading, failed and missing | UI-8 |
| D-11 | medium | Draft removal at 20 needs a decision | UI-9 |
| D-12 | medium | Three buttons in a plain `Row` (`ChatScreen.kt:727`) and undecided V-items | V-item decisions |

All 12 accepted. One change: UI-3 says the question is saved only when it is on disk, because the same
session may also have failed to save.

### Litmus scorecard

| check | Claude | Codex | consensus |
|---|---|---|---|
| 1. Brand unmistakable in first screen | yes | N/A | N/A |
| 2. One strong visual anchor | no: button and persona chips sit above the promise | N/A | N/A |
| 3. Understandable by scanning headlines | no: failures had no headings | N/A | N/A |
| 4. One job per section | no: up to seven strips above the composer | N/A | N/A |
| 5. Cards necessary | no: ruled notices used | N/A | N/A |
| 6. Motion improves hierarchy | yes, but reduced motion is missing | N/A | N/A |
| 7. Premium without shadows | yes | N/A | N/A |

### Pass 1. Information architecture: 3 to 8

The order is now fixed: what happened, the conversation, whether it is safe, then typing. If only three
things fit, they are the transcript, the save state and the text field. The first-run screen still has a
button and persona chips above the promise. That is a taste matter and changes a screen the owner approved,
so it goes to the final gate.

### Pass 2. Interaction states: 2 to 9

| feature | loading | empty | error | success | partial |
|---|---|---|---|---|---|
| Save | "Saving…" | no notice | UI-4 | "Chat saved." then gone | UI-6 two versions |
| Leave unsaved chat | retry first | not shown | UI-1 | leaves | export then leave |
| Model after a crash | chip "Loading" | "Get a model" only when none is selected | UI-2 | notice clears | repeated crash adds a sentence |
| Answer after a crash | existing | existing | UI-3, UI-7 | existing | text kept, Continue |
| Low space | not applicable | not applicable | UI-5 | clears above 300 MB | hidden under UI-4 |
| Lab rows | "Loading…" | "Needs a model" | "Couldn't load" | "Ready" | draft kept as interrupted |

### Pass 3. Journey: 2 to 8

| step | user does | user feels | support |
|---|---|---|---|
| 1 | Loads a model and the app closes | alarmed | none possible at that moment |
| 2 | Reopens | "did I lose everything?" | UI-2 answers that before offering a choice |
| 3 | Tries again and it closes again | distrust | says it happened again; another model is the first button |
| 4 | Chats with a full disk | unaware | UI-5 before loss, UI-4 at loss |
| 5 | Opens another chat | would have lost it | UI-1 |

In five seconds the notice says chats are safe. In five minutes there is a working model. Over years, trust
rests on the app never saying "saved" when it was not. The score stays at 8 because no person has tried it.

### Pass 4. Generic patterns: 5 to 9

This is an app UI, so those rules apply. The plan had no gradients, icon grids or slogans, but "card" and
"banner" were generic. They are now named notices with exact words. None of the seven hard rejections apply.

### Pass 5. Design system: 6 to 9

No new component family is added. The status slot is a new pattern and must be written into `DESIGN.md` in
the release that ships it. Red is kept for loss, blue for actions, and muted ink for low space. Forced RTL
in two Lab files breaks the system's own direction rule and is scheduled in step 5.

### Pass 6. Responsive and accessibility: 4 to 8

Large text, small screens, 48dp targets, single announcements and direction are now specified. Reduced
motion was listed as deferred in `DESIGN.md` and absent from this plan; it joins step 5. Tablet and foldable
layout stays out. The score stays at 8 because nobody will listen to TalkBack this cycle.

### Pass 7. Decisions

| decision | if left open | set to |
|---|---|---|
| Which notice wins | three stacked strips on a small phone | save failed, then low space |
| Does a held model reload | a crash loop | no, until the user asks |
| Low-space numbers | never shown, or always | 200 and 300 MB, starting values |
| Draft limit | silent deletion | keep 20, say so |
| Language door | a third style | opens a page |

### NOT in scope (design)

- Tablet and foldable layout: no finding depends on it, and `DESIGN.md` already defers it.
- A new first-run layout: owner's choice at the final gate.
- Mockups: no tool available. Emulator screenshots will show the result during the build.

### What already exists (design)

Export, retry, failure rows with remedies, storage management, pills, bidi isolation, plurals and the
screenshot comparison all exist and are extended.

### Design completion summary

| item | result |
|---|---|
| Audit | `DESIGN.md` present, UI scope yes |
| Scores | IA 3 to 8, states 2 to 9, journey 2 to 8, generic 5 to 9, system 6 to 9, accessibility 4 to 8 |
| Decisions | 12 findings resolved, 1 taste choice to the gate |
| Mockups | none, tool not installed |
| Overall | 3/10 to 8/10 |

### Implementation tasks (Design)

- [ ] **D1 (P1, human: ~1d / CC: ~25min)** — chat — Ask before leaving an unsaved chat (UI-1)
  - Surfaced by: D-1. Files: `ChatStore.kt`, `ChatScreen.kt`. Verify: store test with a failing library across New chat, history and shared text
- [ ] **D2 (P1, human: ~1d / CC: ~25min)** — chat, engine — "On hold" state and recovery notices (UI-2, UI-3)
  - Surfaced by: D-2, D-3, D-5. Files: `LlamaCppPlugin.kt`, `ChatScreen.kt`. Verify: restart with the marker set on the emulator
- [ ] **D3 (P1, human: ~1d / CC: ~20min)** — chat — One status slot for save failure and low space (UI-4, UI-5)
  - Surfaced by: D-4, D-6, D-7. Files: `ChatScreen.kt`, `strings.xml` in both languages. Verify: screenshot set above
- [ ] **D4 (P2, human: ~4h / CC: ~15min)** — history — Report recovered and unreadable chats (UI-6)
  - Surfaced by: D-8. Files: `FileConversationLibrary.kt`. Verify: JVM test with two differing versions
- [ ] **D5 (P2, human: ~1d / CC: ~25min)** — lab — Row states and draft notice (UI-8, UI-9)
  - Surfaced by: D-10, D-11. Files: `LabPlugin.kt`, `LabScreen.kt`. Verify: state-mapping test
- [ ] **D6 (P2, human: ~1d / CC: ~25min)** — chat, lab, design — V-items, `FlowRow` actions, reduced motion
  - Surfaced by: D-12, litmus 6. Files: `ChatScreen.kt`, `LabTextScreen.kt`, `LabResultField.kt`. Verify: screenshots at 2.0
- [ ] **D7 (P2, human: ~4h / CC: ~15min)** — engine — Plain wording and the separation switch (UI-7)
  - Surfaced by: D-9. Files: `strings.xml` in both languages. Verify: device test of the switch

## Phase 3: Engineering review

One outside voice (Claude subagent), Codex not installed, so no finding is confirmed by two models. I opened
the code behind every finding below before accepting it. Nothing was run.

### Step 0. Scope challenge

The complexity check triggers: 2.7.1 alone touches more than eight files and adds three classes. Scope is
not reduced, by rule and by the owner's instruction. What the code says about each part:

| part | already there | consequence |
|---|---|---|
| Safe file writing | `QueueFileStore.kt:40-70` replaces atomically and cleans up | grow this one, do not write a second |
| Save failure banner | `ChatStore.kt:1668,1683`, banner and retry | keep the banner, replace the bookkeeping under it |
| Crash marker | `EmbeddingModelStore.kt:66-119` | copy the idea only: it is not synced and blames every closure |
| Isolated process | `RemoteInferenceEngine`, `IsolatedEngineService` | a spike. It lacks images, statistics and request ids |
| Exit reasons | `AndroidDiagnosticsFacts.kt:71-83` | works from Android 11 only and does not read the process name |

"Six concrete casts" was imprecise: there are six dependencies on `LlamaCppEngine`, three of them casts.

### CLAUDE SUBAGENT (eng, independent review)

14 findings: 2 critical, 7 high, 5 medium. CODEX SAYS: `[codex-unavailable]`.

```
ENG DUAL VOICES: CONSENSUS TABLE            [subagent-only]
  Dimension                        Claude        Codex  Consensus
  1. Architecture sound?           no            N/A    not confirmed
  2. Test coverage sufficient?     no            N/A    not confirmed
  3. Performance risks addressed?  no            N/A    not confirmed
  4. Security threats covered?     no            N/A    not confirmed
  5. Error paths handled?          no            N/A    not confirmed
  6. Deployment risk manageable?   yes, if fixed N/A    not confirmed
```

These verdicts are about the plan before this phase. Part 1 now carries the fixes.

### Section 1. Architecture

```
 ChatScreen --> ChatStore --> [NEW] ConversationSaver --> FileConversationLibrary --+
                    |            one queue + result per chat                        |
                    |                                         ModelSettings, Drafts, |
                    |                                         Attachments, RAG,      +--> [NEW] AtomicFiles (:app)
                    |                                         Media, Fingerprint  ---+        injected FileOps
                    v
             InferenceEngine + [NEW] ModelHost interface        (core:runtime)
                    |
             [NEW] EngineCrashGuard --> marker file (AtomicFiles)
                    |                \-> system exit reasons (Android 11+)
          chosen once, when the app starts
             /                      \
     LlamaCppEngine          RemoteInferenceEngine ==binder==> IsolatedEngineService (:engine)
     (app process)            request ids, file descriptors         \--> LlamaCppEngine
```

Coupling goes down: the UI stops naming `LlamaCppEngine`. The new single points of failure are the writer
and the guard, so both get tests for every failing step.

1. [CRITICAL] (confidence: 9/10) `ChatStore.kt:1677`: save bookkeeping is shared by all chats.
   `if (version <= writtenSave) return@synchronized` drops chat A's queued save when chat B's newer one ran
   first, and `ChatStore.kt:1683` keeps one `saveFailure` flag. Leave A quickly, reply in B, and A's last
   message can be lost without a word. **Fix:** `ConversationSaver`, keyed by chat, latest snapshot wins
   within a chat only.
2. [CRITICAL for 2.9] (confidence: 9/10) `RemoteInferenceEngine.kt:234`: `runCatching { target.send(message) }`
   hides a message that is too large, and up to 200 turns go in one message (`EngineWire.kt:83-92`). The user
   would wait 300 seconds for nothing. One `tokenSink` (`:151`) has no request id, so a late word from a
   stopped answer can enter the next one. **Fix:** step 4a.
3. [HIGH] (confidence: 9/10) `IsolatedEngineService.kt:122`: `is EngineChunk.Completed -> send(reply, EngineWire.MSG_DONE)`
   drops the statistics that `ChatStore.kt:1996` needs to offer Continue. Images are dropped, model facts are
   missing, and any error marks the whole engine failed (`RemoteInferenceEngine.kt:207`). Parity is a protocol
   design, not a list of casts. **Fix:** step 4a and one contract suite for both engines.
4. [HIGH] (confidence: 9/10) `LlamaCppPlugin.kt:68`: `scope.provide(InferenceEngine::class.java, engine)` hands
   one object to everyone, so a live switch would need a proxy that owns state and orders unload and load.
   **Fix:** choose the engine when the app starts. A live switch is the other option, listed at the gate.
5. [HIGH] (confidence: 9/10) The planned "was answering" marker blames healthy models whenever the app is
   swiped away, stopped, or killed for memory. Exit reasons exist only from Android 11
   (`AndroidDiagnosticsFacts.kt:71`). **Fix:** the marker stores phase, model key, process id, app version and
   start time, never text or file names.

   | what the system says | action |
   |---|---|
   | native crash or abort, same process id | hold the model, UI-2 or UI-3 |
   | killed for memory while loading | do not reload by itself, say it may be too large |
   | closed by the user, updated, rebooted, not responding, Kotlin crash | clear the marker, no blame |
   | Android 9 or 10, nothing to read | "closed unexpectedly"; hold after two in a row |

6. [HIGH] (confidence: 8/10) Loads start in several places: `LlamaCppPlugin.kt` (selection, reload at the
   trained window, chip) and `AppRetryModelHost.kt:81,86`. A marker in one of them misses the rest.
   **Fix:** the guard wraps the native call itself, is synced before it, and is cleared after the native call
   returns, not when the coroutine is cancelled. In 2.9 the loss of the engine process also triggers it.
7. [MEDIUM] (confidence: 8/10) `RemoteInferenceEngine.kt:93`: `if (remote != null) return` treats a process
   that Android restarted as ready although no model is loaded. **Fix:** a "connected, no model" state.

Security: the service is not exported and runs under the same user id, so there is no new way in from other
apps and also no sandbox. Received data is still checked for size. Realistic failure for the writer: disk
fills during the temp write. The old file stays, the banner shows.

### Section 2. Code quality

8. [HIGH] (confidence: 9/10) `FileConversationLibrary.kt:156`: delete removes only `transcriptFile(id)`. With
   recovery added, a chat the user deleted could come back from its temp file. For a private app that is worse
   than losing it. **Fix:** delete both, check the result, ask before restoring orphans, skip empty drafts.
9. [MEDIUM] (confidence: 9/10) The writer was planned for `core:runtime`; every store that needs it is in
   `:app`. **Fix:** keep it in `:app`. There were 23 rename sites in 14 files; this removes the ones that
   hold user data. Model downloads and OCR data keep their own checked installs, and that exemption is recorded.
10. [MEDIUM] (confidence: 8/10) F-2 missed `FileRagStore.kt:302-306`, `RagSingleCopyMigration.kt:217-220` and
    `MediaStore.kt:233`, which asks for a replace but not an atomic one. AC-2 says "every JSON store", so all
    three join step 1.
11. [MEDIUM] (confidence: 8/10) `FileAttachmentStore.kt:320` requires a file to sit in its own chat's folder,
    so an "older version as a copy" would lose its pictures. **Fix:** copy the files under the new id.

### Section 3. Tests

Framework: JUnit on the JVM, instrumented tests on an emulator. Existing depth read from the test files:
the save-failure test uses a fake that throws, and both isolation tests skip when no model file is present
(`EngineIsolationDeviceTest.kt:50,76`).

```
CODE PATHS                                             USER FLOWS
[+] AtomicFiles                                        [+] Leaving an unsaved chat
  |-- [** ] normal write (library, queue tests)          |-- [GAP] [->E2E] New chat
  |-- [GAP] temp write fails / disk full                 |-- [GAP] [->E2E] open from history
  |-- [GAP] killed after temp, before replace            `-- [GAP] [->E2E] shared text arrives
  |-- [GAP] killed during replace                      [+] Saving
  `-- [GAP] atomic move refused, plain replace           |-- [** ] banner and retry (throwing fake)
[+] ConversationSaver                                    |-- [GAP] same with the real store
  |-- [GAP] A and B queued: neither dropped              `-- [GAP] low space shows <200, clears >300 MB
  |-- [GAP] A fails late while B is open               [+] After a crash
  |-- [GAP] gone is not failed                           |-- [GAP] [->E2E] held model, try again, choose other
  |-- [GAP] index, create, rename, import fail           `-- [GAP] [->E2E] question kept, ask again
  `-- [GAP] CRITICAL more than 200 turns kept          [+] Recovered chats
[+] Recovery                                             `-- [GAP] restore, delete, dismiss
  |-- [GAP] orphan temp asks, deleted chat stays gone  [+] Isolated engine
  |-- [GAP] two versions, attachments copied             |-- [** ] load and answer (skips without a model)
  `-- [GAP] unreadable file kept                         |-- [** ] process dies, engine recovers (skips)
[+] EngineCrashGuard                                     |-- [GAP] [->E2E] crash while loading
  |-- [GAP] each row of the exit table                   |-- [GAP] [->E2E] crash after N words
  |-- [GAP] every load entrance is guarded               `-- [GAP] [->E2E] picture question
  `-- [GAP] cancelled while native call runs           [+] Answers
[+] Engine contract, both engines                        `-- [GAP] [->EVAL] Arabic task set (AC-11)
  |-- [GAP] late word from a stopped request
  |-- [GAP] history over 1 MB
  |-- [GAP] statistics, facts, one bad prompt
  `-- [GAP] reconnect with no model

COVERAGE: 4 of 35 paths tested (11%), all at ** ; code 1 of 20, flows 3 of 15 ; GAPS: 31 (8 E2E, 1 eval)
```

Every gap gets a test, none is deferred. The files:

| test file | kind | asserts |
|---|---|---|
| `app/src/test/.../AtomicFilesTest.kt` | JVM | for each failing step: old or new content readable, no partial target, failure returned |
| `app/src/test/.../StoreFaultStepTest.kt` | JVM, one case per store | the same through each real store |
| `feature/chat/src/test/.../ConversationSaverTest.kt` | JVM | A and B orders, late failure, gone, latest snapshot wins |
| `app/src/test/.../ChatSaveRealStoreTest.kt` | JVM | AC-1 with the real library |
| `app/src/test/.../ConversationRecoveryTest.kt` | JVM | orphan, differing, unreadable, deleted stays deleted |
| `core/runtime/src/test/.../CrashHoldRulesTest.kt` | JVM | every row of the exit table, two in a row, version change |
| `engine/llamacpp/src/androidTest/.../EngineContractTest.kt` | device, both engines | images, statistics, facts, stop, size, bad prompt |
| `EngineIsolationDeviceTest.kt` | device | crash while loading, crash after N words, through the production plugin |
| `app/src/androidTest/.../UnsavedChatDeviceTest.kt`, `HeldModelDeviceTest.kt` | device | the flows above |

12. [HIGH] (confidence: 9/10) `EngineIsolationDeviceTest.kt:50`: `assumeTrue("Push " + file + ..., false)`
    turns a missing model into a skip, and a skip reads as a pass in the release check. "Unwritable folder"
    also behaves differently on Windows. **Fix:** a skipped release test fails the gate; failures come from
    injected file operations.
13. [CRITICAL regression rule] (confidence: 9/10) `FileConversationLibrary.kt:132`: `.takeLast(ConversationStore.MAX_TURNS)`
    deletes the oldest turns of a long chat at each save, silently. `FileConversationLibraryTest.kt:363-370` and
    `FileConversationStoreTest.kt:55-61` assert that loss as correct, and `ChatStore.kt:1208,1650` cap it too.
    **Fix:** keep every turn on disk, cap only what the engine receives, change those tests on purpose.

### Section 4. Performance

14. [HIGH] (confidence: 8/10) `ChatStore.kt:1239-1247`: New chat deletes, creates, sets the active id and
    adopts, each writing on the calling thread. `FileConversationLibrary.kt:81-83` loads everything in its
    constructor, which runs while the app starts. Each index write also checks every chat file
    (`transcriptSignatureLocked`). Adding a disk sync to these would freeze the screen on slow storage.
    **Fix:** one IO writer; sync chats and markers only; recovery after the first screen; the budget is
    AC-13. Measured numbers on a real phone stay unknown (AC-7).

Memory: a second process adds its own overhead and no figure exists. Record it on the emulator in 2.9 and do
not quote it as a phone number. No database, so no query findings.

### Failure modes

| path | realistic failure | test | handled | user sees | critical gap |
|---|---|---|---|---|---|
| Save, two chats | A dropped behind B | planned | step 2 | nothing today | yes today, closed by 1 |
| Save, disk full | write fails | planned | steps 1, 2 | nothing today | yes today, closed by 1 |
| Long chat | turn 201 pushes out turn 1 | planned | step 2 | nothing today | yes today, closed by 13 |
| Recovery | a deleted chat returns | planned | step 1 | Restore or Delete | no |
| Guard | swipe-away blamed | planned | step 3 | no notice | no |
| Isolated engine | message too large | planned | step 4a | named reason at once | yes in the spike, closed by 2 |
| Isolated engine | restarted, no model | planned | step 4a | model loads again | no |
| Start | recovery slow with 1,000 chats | planned | step 1 | history fills in later | no |

Three critical gaps are in the shipped app and one is in unshipped code. All have a step and a test. None is
fixed yet.

### NOT in scope (engineering)

- A database: the file format works, and moving data is the risk this plan is trying to lower.
- A live engine switch: needs a state-owning proxy for a setting few people will touch. At the gate.
- A true sandbox (`isolatedProcess`): the model file would have to be passed by descriptor. Worth it later.
- Native unit tests for `llama_jni.cpp`: the contract suite covers it from outside.
- Syncing search indexes and caches: they can be rebuilt.

### What already exists (engineering)

`QueueFileStore` (writer), the save banner, `EmbeddingModelStore` (marker idea), the isolated process and its
two device tests, the exit reasons in Diagnostics, `EngineFailureCopy` wording, and chat export.

### Work order

| lane | steps | modules | depends on |
|---|---|---|---|
| A | 1, then 2 | `app/`, `feature/chat` | none |
| B | 3 | `app/`, `core/runtime`, `engine/llamacpp` | 1 |
| C | 12, 7 | `scripts/`, `.github/` | none |
| D | 5, 6 | `feature/lab`, `feature/privacy`, `engine/whisper` | 2.7.1 |
| E | 4a, 4b, 11, 13 | `engine/`, `core/runtime`, `feature/chat` | A, B, D |

C can run beside A. A and B both edit `ChatScreen.kt` and the strings, so they run one after the other.
Only one lane at a time may run Gradle or the emulator.

### Engineering completion summary

| item | result |
|---|---|
| Step 0 | scope accepted as it is |
| Architecture | 7 issues |
| Code quality | 4 issues |
| Tests | diagram produced, 31 gaps, 2 issues |
| Performance | 1 issue |
| NOT in scope, what exists | written |
| TODOs | none new; no `TODOS.md` here, tasks live in `context/docs/04-tasks.md` |
| Failure modes | 4 critical gaps, all assigned |
| Outside voice | Claude subagent; Codex unavailable |
| Lanes | 5, C parallel with A, the rest in order |
| Lake score | 13 of 14 took the complete option (the live switch did not) |

### Implementation tasks (Engineering)

- [ ] **E1 (P1, human: ~2d / CC: ~45min)** — app storage — Shared atomic writer with injected file operations; move all stores
  - Surfaced by: Sections 2 and 3, findings 9, 10. Files: `QueueFileStore.kt`, `FileConversationLibrary.kt`, `FileRagStore.kt`. Verify: `AtomicFilesTest`, `StoreFaultStepTest`
- [ ] **E2 (P1, human: ~2d / CC: ~45min)** — chat — ConversationSaver: queue and result per chat, off the main thread
  - Surfaced by: findings 1, 14. Files: `ChatStore.kt`. Verify: `ConversationSaverTest`, `ChatSaveRealStoreTest`
- [ ] **E3 (P1, human: ~4h / CC: ~20min)** — chat, app — Keep every turn on disk; cap only engine history
  - Surfaced by: finding 13. Files: `FileConversationLibrary.kt`, `ChatStore.kt`. Verify: a 220-turn chat reopens with 220 turns
- [ ] **E4 (P1, human: ~1d / CC: ~25min)** — app storage — Recovery that asks, and delete that also removes the temp file
  - Surfaced by: findings 8, 11. Files: `FileConversationLibrary.kt`, `FileAttachmentStore.kt`. Verify: `ConversationRecoveryTest`
- [ ] **E5 (P1, human: ~2d / CC: ~40min)** — engine — EngineCrashGuard with the exit-reason rules
  - Surfaced by: findings 5, 6. Files: `LlamaCppPlugin.kt`, `AppRetryModelHost.kt`. Verify: `CrashHoldRulesTest`, `HeldModelDeviceTest`
- [ ] **E6 (P1, human: ~4h / CC: ~15min)** — scripts — A skipped device test fails the release gate
  - Surfaced by: finding 12. Files: `release-check.ps1`, `EngineIsolationDeviceTest.kt`. Verify: run once without the model file: the gate fails
- [ ] **E7 (P2, human: ~4d / CC: ~90min)** — engine — Isolated engine protocol and one contract suite
  - Surfaced by: findings 2, 3, 7. Files: `RemoteInferenceEngine.kt`, `EngineWire.kt`, `IsolatedEngineService.kt`. Verify: `EngineContractTest` on both engines
- [ ] **E8 (P2, human: ~1d / CC: ~25min)** — engine — Choose the engine at app start; UI stops naming LlamaCppEngine
  - Surfaced by: finding 4. Files: `LlamaCppPlugin.kt`, `Contracts.kt`. Verify: crash tests through the production plugin

## Phase 3.5: Developer experience review

Mode: DX POLISH. Product type: an open-source Android app that people build, extend and give models to. One
outside voice, Codex not installed. No build was run, so **every time below is an estimate**. I checked the
main claims in the files. No comparison with other projects was researched, so no rank is given.

### Who this is for

| | |
|---|---|
| Persona | an Android developer, often on Linux or macOS, who wants to fix a screen or test a model on their phone |
| Tolerance | about 30 minutes before giving up |
| Second reader | an AI coding agent working in the repository |

**First hour, as that developer.** "I open the README. The commands are PowerShell and I am on Linux, so I
translate them. It says the SDK variable is optional, then Gradle cannot find my SDK. I install an NDK the
hard way because no line gives me the package names. The build works. I put the APK on my phone, and chat has no
engine: the debug build is for the emulator, and the flag for phones is only in a Gradle comment. I copy
`feature/voice` for my feature and look for its plugin class. It lives in another module."

### CLAUDE SUBAGENT (DX, independent review)

12 findings: 5 high, 7 medium. CODEX SAYS: `[codex-unavailable]`.

```
DX DUAL VOICES: CONSENSUS TABLE             [subagent-only]
  Dimension                        Claude        Codex  Consensus
  1. Getting started < 5 min?      no            N/A    not confirmed
  2. Naming guessable?             yes           N/A    not confirmed
  3. Errors actionable?            no            N/A    not confirmed
  4. Docs findable and complete?   no            N/A    not confirmed
  5. Upgrade path safe?            no            N/A    not confirmed
  6. Dev environment smooth?       no            N/A    not confirmed
```

### Findings by pass

**1. Getting started, 3/10 to 7/10.** First run takes about 40 to 85 minutes on a new machine, 11 to 25 with
the tools installed. Downloads and the native compile set the floor, so five minutes is not a real target here.

1. [HIGH] (confidence: 9/10) `engine/llamacpp/build.gradle.kts:30`: `abiFilters.add("x86_64")`. The documented
   debug APK has no engine for a phone. `-PsirrakArm64Debug=true` is in no contributor document. Step 0.
2. [HIGH] (confidence: 8/10) `CONTRIBUTING.md:40`: "Those variables are only needed when your JDK or SDK is
   outside the default location." Command-line builds need `ANDROID_HOME` or `sdk.dir`. All examples are
   PowerShell. Step 0.
3. [HIGH] (confidence: 9/10) `AGENTS.md`, `SOUL.md`, `context/` and the scoped rules are untracked, so no
   clone and no CI run has them. Publishing them is the owner's choice, and local paths must be checked first.

**2. Commands and extension points, 6/10 to 8/10.** Task names are explained, slot errors name the culprit and
scripts have help text.

4. [MEDIUM] (confidence: 9/10) `CONTRIBUTING.md:109`: "modelled on `feature/voice/`", whose plugin is in
   `app/`. `feature/lab` is the right model. `README.md` says feature order changes "with no rebuild", but the
   file is inside the APK. A new engine also needs a line in `AppComposition.kt:609`. Steps 0 and 14.
5. [MEDIUM] (confidence: 8/10) No "add a model" guide. Step 14.

**3. Error messages, 4/10 to 7/10.** The best one in the repository says what is missing, what to do and where
to read more (`NanoOcrDeviceTest.kt:49`). The rest should follow it.

| failure | today | after |
|---|---|---|
| no SDK or NDK | plain Gradle output | `doctor.ps1` names the package and the command |
| device test without a model | "Push … to /sdcard/Download/ first", then skipped | which model, where from, and the gate fails |
| no emulator | `device … is not online` | how to start one, link to the guide |
| Gradle gate failed | "the Gradle gates did not complete" | which task, and the report path |

**4. Documents, 4/10 to 8/10.**

6. [MEDIUM] (confidence: 9/10) `docs/05-architecture.md:288-291` says JDK 17, minSdk 29, submodules and
   arm64 only. The build uses JDK 21, minSdk 28, vendored source and two ABIs. Step 14.
7. [MEDIUM] (confidence: 9/10) `docs/README.md:12` offers `docs/07` as the emulator guide. It is a dated
   report about one computer and includes a command that deletes an emulator there (`:169`). Step 14.

**5. Upgrades and release trust, 5/10 to 8/10.** Changelog and version policy are good.

8. [HIGH] (confidence: 9/10) `release-check.ps1:193`: `Add-Result 'ui-regression' $true 'skipped (-SkipEmulator)'`.
   A skipped gate is a pass. At `:139`, `$artifactOk = $signatureOk -and $certOk` erases the hash mismatch found
   just above it, although `scripts/README.md:95` says "drift fails the gate". `store-spec.json:81` accepts 950
   tests when 1,451 are claimed. This plan leans on that check in every release, so it is step 0.

**6. Working environment, 4/10 to 7/10.**

9. [MEDIUM] (confidence: 8/10) CI never builds the APK or the C++ code, so a broken native change can be green.
   Step 14, before the isolated engine.
10. [HIGH] (confidence: 9/10) `release-check.ps1:64,134,142,196` names `.bat` and `.exe` files, yet the pull
    request template asks everyone for it. Say so in step 0, fix in step 16.
11. [MEDIUM] (confidence: 8/10) No way to skip the native build. Step 15.
12. [MEDIUM] (confidence: 9/10) No setup check. Step 14.

**7. Community, 6/10, unchanged.** Issue forms, a pull request template and concrete first tasks exist. Nothing
is added, because nobody has yet asked.

**8. Measuring it, 2/10 to 5/10.** AC-14 gives a repeatable check. Real contributor times stay unknown without
contributors.

### Journey map

| stage | today | after | step |
|---|---|---|---|
| Discover | clear README, two languages | same | none |
| Install | package names missing | one copyable line | 0 |
| First build | PowerShell only | both shells | 0 |
| See it work | no engine on a phone | flag documented | 0 |
| Real change | wrong model module | right one, full example | 0, 14 |
| Debug | generic messages | cause and fix | 14 |
| Test on a device | scattered commands | one guide | 14 |
| Submit | gates for Windows only | stated, then fixed | 0, 16 |
| Upgrade | hash change can pass | fails | 0 |

### DX scorecard

| dimension | before | after the plan |
|---|---|---|
| Getting started | 3 | 7 |
| Commands and extension points | 6 | 8 |
| Error messages | 4 | 7 |
| Documents | 4 | 8 |
| Upgrades | 5 | 8 |
| Environment | 4 | 7 |
| Community | 6 | 6 |
| Measurement | 2 | 5 |
| **Overall** | **4** | **7** |
| Time to a running app, tools installed | about 11 to 25 min | about 10 to 20 min |
| Time to a running app, new machine | about 40 to 85 min | about 35 to 60 min |

First moment that convinces: the app answers in Arabic on the developer's own phone. Today the documented
debug build cannot reach it.

### NOT in scope (developer experience)

- Prebuilt native libraries: they would save the compile but add a binary to trust.
- A documentation site or a chat channel: no contributors to serve yet.
- A dev container: it helps the build, not the emulator.

### What already exists (developer experience)

Help headers and `-Json` in the scripts, clear composition errors, a build that works without the keystore,
pinned CI actions, `feature/lab` as a clean example, and the OCR test's message.

### Checklist

- [ ] New clone to APK with documented steps only, Windows and Linux
- [ ] Phone APK command in README and CONTRIBUTING
- [ ] Skipped gate and changed hash both fail
- [ ] One full plugin and one full model entry to copy
- [ ] Error messages follow the OCR pattern
- [ ] CI builds the APK

### Implementation tasks (Developer experience)

- [ ] **DX1 (P1, human: ~4h / CC: ~15min)** — scripts — Release check: SKIPPED is not a pass, hash changes fail, raise the test floor
  - Surfaced by: finding 8. Files: `scripts/release-check.ps1`, `store/store-spec.json`, `scripts/README.md`. Verify: run with `-SkipEmulator` and with a wrong recorded hash: both fail
- [ ] **DX2 (P1, human: ~3h / CC: ~15min)** — docs — Correct the setup text and the feature recipe
  - Surfaced by: findings 1, 2, 4, 10. Files: `README.md`, `README.ar.md`, `CONTRIBUTING.md`, `.github/PULL_REQUEST_TEMPLATE.md`. Verify: each command run once in a fresh folder
- [ ] **DX3 (P2, human: ~1d / CC: ~30min)** — scripts — `doctor.ps1` and clearer failure messages
  - Surfaced by: finding 12, pass 3. Files: `scripts/doctor.ps1`, `scripts/release-check.ps1`. Verify: hide the NDK path: it names the package
- [ ] **DX4 (P2, human: ~2d / CC: ~40min)** — docs — Device-test guide, model guide, example plugin, current-state architecture page
  - Surfaced by: findings 4 to 7. Files: `docs/05-architecture.md`, `docs/07-test-environment-emulator.md`, `docs/README.md`, `CONTRIBUTING.md`. Verify: AC-14 walk
- [ ] **DX5 (P2, human: ~3h / CC: ~15min)** — CI — Non-required job that builds the debug APK
  - Surfaced by: finding 9. Files: `.github/workflows/ci.yml`. Verify: a broken JNI change turns it red
- [ ] **DX6 (P3, human: ~1d / CC: ~25min)** — build — Switch to leave out the native engine
  - Surfaced by: finding 11. Files: `app/build.gradle.kts`, `engine/llamacpp/build.gradle.kts`. Verify: release tasks refuse it
- [ ] **DX7 (P3, human: ~2d / CC: ~40min)** — scripts — Gates on Linux and macOS
  - Surfaced by: finding 10. Files: `scripts/release-check.ps1`, `scripts/ui-regression.ps1`. Verify: same result as on Windows

## Cross-phase themes

Points that more than one review raised on its own:

1. **The app says "fine" when it is not.** CEO (lost chats), Design (silent states), Engineering (shared save
   flag, failed saves counted as saved) and DX (skipped gates counted as passes). This is the strongest signal,
   and it is why 2.7.1 comes first.
2. **Proof is thinner than it looks.** CEO (emulator only), Engineering (tests that skip, tests that approve
   data loss) and DX (test floor of 950, no native build in CI).
3. **Documents describe an older app.** CEO (F-10) and DX (JDK, API level, submodules, ABIs).
4. **The isolated engine is a bigger job than the spike suggests.** CEO and Engineering. It now has a design
   step and stays off until it matches the current engine.

<!-- AUTONOMOUS DECISION LOG -->
## Decision Audit Trail

| # | Phase | Decision | Classification | Principle | Rationale | Rejected |
|---|---|---|---|---|---|---|
| 1 | CEO | Selective expansion | Mechanical | rule | set by /autoplan, confirmed at 0F | other modes |
| 2 | CEO | Approach C, staged | Taste | P1 | full cover, data fixes first | A minimal, B isolation first |
| 3 | CEO | Accept X1 | Mechanical | P2 | same files as step 1 | defer |
| 4 | CEO | Accept X2 | Mechanical | P2 | completes step 3 | defer |
| 5 | CEO | Accept X3 | Mechanical | P2 | same cause as F-1 | defer |
| 6 | CEO | Defer X4 | Mechanical | P3 | outside the blast radius | do now |
| 7 | CEO | Defer X5 | Mechanical | P3 | new behaviour, no design | do now |
| 8 | CEO | Shrink X6 to AC-10 | Taste | P1 | tests the main unproven promise | defer all 300 |
| 9 | CEO | Isolation gets its own release | Taste | P3 | six casts and parity gaps | keep in 2.8 |
| 10 | CEO | Keep files, no database | Mechanical | P5 | one class against a risky migration | Room |
| 11 | CEO | Widen step 2 to every chat write | Mechanical | P1 | same swallowed errors | save only |
| 12 | CEO | V-items wait for evidence | Taste | P3 | mostly invisible to users | fix all now |
| 13 | CEO | V-items and every F-6 finding go into 2.8 (reverses 12) | Owner decision | owner | "finish the app with no issue" | wait for evidence |
| 14 | CEO | X4 scheduled for 2.10 (reverses 6) | Taste | P1 | follows from the owner's goal; my reading, not their words | leave deferred |
| 15 | CEO | Machine-checked Arabic tasks (AC-11) beside the human rating (AC-10) | Mechanical | P1 | useful without people, and labelled as less | wait for raters |
| 16 | CEO | Phone and people steps open, block no release | Owner decision | owner | "Neither for now" | block releases |
| 17 | Design | Ask before leaving an unsaved chat | Mechanical | P1 | loss confirmed in code | clear silently |
| 18 | Design | Held model gets its own state | Mechanical | P5 | "Get a model" would mislead | reuse Unloaded |
| 19 | Design | Crash marker covers answering in 2.7.1 | Mechanical | P1 | same marker, stops a crash loop | wait for 2.9 |
| 20 | Design | One status slot, save failure first | Mechanical | P5 | small screens | stack strips |
| 21 | Design | 200 and 300 MB limits | Taste | P3 | starting values, not measured | no number |
| 22 | Design | Keep 20 Lab drafts and say so | Taste | P5 | smallest honest change | unlimited drafts |
| 23 | Design | V-item choices as listed | Taste | P5 | consistent with existing screens | leave open |
| 24 | Design | Reduced motion joins 2.8 | Mechanical | P1 | known gap, small | keep deferred |
| 25 | Design | First-run order goes to the gate | Taste | owner | approved screen | change it now |
| 26 | Eng | Scope not reduced | Mechanical | P2 | owner wants everything closed | cut to eight files |
| 27 | Eng | Save state per chat in a new class | Mechanical | P5 | one flag cannot describe two chats | patch the counter |
| 28 | Eng | Writer stays in `:app`, grown from `QueueFileStore` | Mechanical | P4 | all users are there | `core:runtime` |
| 29 | Eng | RAG, journal and media stores join step 1 | Mechanical | P1 | AC-2 says every store | exempt them |
| 30 | Eng | Keep every turn on disk | Taste | P1 | silent loss of old messages | warn at 200 turns |
| 31 | Eng | Ask before restoring orphaned chats | Mechanical | P5 | a deleted chat must stay deleted | restore silently |
| 32 | Eng | Hold a model only on evidence | Mechanical | P5 | swipe-away is not a crash | plain marker |
| 33 | Eng | Android 9 and 10: hold after two closures | Taste | P3 | no system record there | hold after one, or never |
| 34 | Eng | Engine chosen at app start | Taste | P5 | no proxy, less to break | live switch |
| 35 | Eng | Isolation on by default only if the contract suite passes | Mechanical | P1 | no silent loss of pictures or Continue | on regardless |
| 36 | Eng | Protocol step before isolation code | Mechanical | P5 | parity is a protocol question | fix casts only |
| 37 | Eng | Skipped device test fails the gate | Mechanical | P1 | a skip proves nothing | keep skips |
| 38 | Eng | Do not call isolation a sandbox | Mechanical | P5 | same user id | market it |
| 39 | Eng | All 31 test gaps get tests | Mechanical | P1 | each is a real failure | defer some |
| 40 | DX | Fix the release check first, as step 0 | Mechanical | P1 | every later gate depends on it | leave for 2.8 |
| 41 | DX | Add AC-14 for a clean clone | Mechanical | P1 | no contributor criterion existed | docs only |
| 42 | DX | Setup and recipe corrections in 2.7.1 | Mechanical | P6 | small and wrong today | wait for 2.8 |
| 43 | DX | Guides, doctor script and APK build in 2.8 | Mechanical | P2 | before the isolated engine | after 2.9 |
| 44 | DX | Native-free build switch in 2.9 | Taste | P3 | helps UI contributors, adds a variant | not at all |
| 45 | DX | Linux and macOS gates in 2.10 | Taste | P3 | only the maintainer releases today | 2.8, or never |
| 46 | DX | Context check in CI waits for the owner's choice to publish those files | Mechanical | P5 | CI does not have them | publish without asking |
| 47 | DX | No comparison with other projects | Mechanical | P3 | nothing researched, so nothing claimed | guess a rank |
