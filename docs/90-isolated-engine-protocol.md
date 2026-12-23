# Isolated engine protocol (2.9 chat engine; 2.10 auxiliary engines)

Status: the chat engine is implemented in `engine/llamacpp` and wired at app start in 2.9; the
auxiliary engines (dictation, OCR, document-search embeddings) are implemented in
`app/src/main/java/app/sirrak/isolation/` in 2.10 step 13 (§12). Both ship **off by default** under
the same switch (see §8). Evidence class: device tests on `emulator-5558` (2026-12-23) — contract
suite PASS on both engines, isolated-engine device suite 5/5 including crash during load and crash
after tokens by a real `SIGKILL`, auxiliary-engine isolation suite 4/4, held-model suite 4/4 —
plus JVM tests. AC-3 and AC-12 pass on the emulator; AC-7 (phone) stays open, which is why the
default stays off (docs/89 §9).

This is the contract between the UI process and the engine process when the llama.cpp engine is
composed as `RemoteInferenceEngine` in the app process and `IsolatedEngineService` in
`<applicationId>:engine`. The in-process `LlamaCppEngine` implements the same `ModelHost` seam, and
one device contract suite (`app/src/androidTest/.../EngineContractTest.kt`) drives both engines
with the same cases. `IsolatedAuxEngineService` shares the same `:engine` process for the
auxiliary engines and uses its own message space (§12). A separate process contains a native abort;
it is **not** a security sandbox and no copy may call it one.

## 1. Seam

`core/runtime` declares `ModelHost` (in `EngineHost.kt`), extending `InferenceEngine`:

| member | purpose |
|---|---|
| `suspend load(model, contextTokens)` | load `model` at the requested window (replaces the resident model) |
| `unload()` | free the resident model; status becomes `Unloaded` |
| `close()` | release everything the host owns (composition shutdown) |
| `applyHold(hold)` | in-process crash hold; no-op for the isolated engine |
| `builtinTemplates(): List<String>` | chat templates llama.cpp can apply |
| `suspend previewPrompt(systemPrompt, prompt, history, choice): String?` | render the prompt without generating; null when unavailable |
| `InferenceEngine` members | `id`, `displayName`, `status`, `modelFacts`, `loadedContextTokens`, `capabilities`, `stream`, `streamWithImages`, `stop` |

Both `LlamaCppEngine` and `RemoteInferenceEngine` implement `ModelHost`. The app provides the one
engine under `InferenceEngine` (for chat, lab, library and the chip) and under `ModelHost` (for
the model-control service and the retry host). App code and features never name
`LlamaCppEngine` or `RemoteInferenceEngine`.

## 2. Transport

`android.os.Messenger` over Binder between the app process and `IsolatedEngineService`
(`android:process=":engine"`, not exported, same app uid). Message `what` ids, Bundle keys and
codecs live in `EngineWire.kt` only; the client and service cannot drift.

### Request ids

- The client mints a strictly increasing `Long` per request (`AtomicLong`) and sends it as
  `EngineWire.KEY_REQUEST_ID` on every request.
- Every response echoes the request id. The client accepts a response only when it matches the
  request it is currently waiting for; tokens, completions and failures from a stopped or
  superseded answer are dropped. A late word from an old answer cannot enter the next one.
- One load/unload at a time, one active generation at a time. A new generation request cancels the
  previous one in the service (the service stops the native call and clears the old id before it
  starts the new one); `STOP` names the request it stops and is ignored when that id is not the
  active generation.
- `STOP` is safe to send after the generation already ended; the service only stops when the id
  matches the active generation.

### Large data by file descriptor

Nothing large ever travels inside a Binder Bundle. The Binder transaction limit is about 1 MB and
up to 200 turns plus an image exceed it.

- A generation request's prompt, history, options and images are encoded as one versioned binary
  payload (`EnginePayload`, pure Kotlin, JVM-tested) into an app-private cache file
  (`cacheDir/engine-wire/gen-<id>.bin`), opened read-only and sent as a `ParcelFileDescriptor`
  in `KEY_PAYLOAD`. Only the request id and the descriptor are inline. The sender closes its
  descriptor and deletes the path after `Messenger.send`; the receiver holds its own duplicated
  descriptor and reads it in a background coroutine, then closes it. The service checks the
  received payload against the limits in §3 before touching native code.
- Images (M9 vision input) are fields of the same payload (length-prefixed bytes and MIME type),
  so a 10 MB image never hits the Binder limit. Only the first image is used, matching the
  in-process engine.
- Load, unload, state, templates and preview requests carry bounded scalars only (paths, model
  names, template names, prompt preview). Their replies are bounded: model facts, template list,
  preview text.
- Token deltas, completion stats and error reasons are small and travel inline in Bundles.

## 3. Payload (version 1)

Big-endian `DataOutputStream` format, `EnginePayload.encode/decode`. Every "string" is an
`int` UTF-8 byte count followed by those bytes:

```
magic "SRKENG" (6 ASCII bytes), int version (= 1)
prompt: string
history: int count, then [byte role (0 user, 1 assistant), string text]
options:
  systemPrompt: boolean present, then string when present
  template: boolean builtin, then string name when builtin (false = model default)
  params, in this exact order:
    float temperature, float topP, int topK, int maxTokens, float repeatPenalty,
    int repeatLastN, float presencePenalty, float frequencyPenalty, float minP,
    float typicalP, int seed, int stopCount, string stop[stopCount],
    string samplingMode, float mirostatTau, float mirostatEta, float xtcProbability,
    float xtcThreshold, float dryMultiplier, float topNSigma
images: int count, then [string mimeType, int byteCount, bytes]
```

The encoder writes `GenerationParams.clamped()` so an out-of-range value never reaches the wire;
a `TemplateChoice.Builtin` name must be non-blank. `EnginePayloadTest` (JVM) round-trips a rich
payload byte-identically, checks every truncated prefix throws `EnginePayloadException`, and pins
the malformed-header cases.

Read limits (a malformed or oversized payload is rejected, never passed to native code):
payload at most 32 MiB, one string at most 8 MiB, history at most 512 turns, images at most 4,
one image at most 24 MiB, MIME type at most 128 chars, stop sequences at most 4; non-finite
floats and trailing bytes are rejected; a declared length beyond the remaining bytes is rejected
before allocation. The decoder never defaults a missing field: a short payload fails.

## 4. Messages

Client → service:

| id | message | fields | reply |
|---|---|---|---|
| 1 | `HELLO` | requestId | `STATE` |
| 2 | `LOAD` | requestId, model id/displayName/path/size/quantization/projectorPath, contextTokens | `LOADED` or `LOAD_FAILED` |
| 3 | `GENERATE` | requestId, payload descriptor | `TOKEN`* then `COMPLETED` or `GENERATION_FAILED` |
| 4 | `STOP` | requestId | none (the native stop returns through the generation's own terminal reply) |
| 5 | `UNLOAD` | requestId | `UNLOADED` |
| 6 | `SIMULATE_CRASH` (debug only) | — | process dies like a native abort |
| 7 | `TEMPLATES` | requestId | `TEMPLATES_RESULT` |
| 8 | `PREVIEW` | requestId, systemPrompt, prompt, history, template name | `PREVIEW_RESULT` |

Service → client:

| id | message | fields |
|---|---|---|
| 101 | `STATE` | requestId, pid, process name, modelLoaded, modelKey, modelName, facts, loadedContextTokens, capabilities, builtinTemplates |
| 102 | `LOADED` | requestId, pid, process name, modelKey, modelName, facts, loadedContextTokens, capabilities |
| 103 | `LOAD_FAILED` | requestId, reason |
| 104 | `TOKEN` | requestId, delta |
| 105 | `COMPLETED` | requestId, hasStats, stats fields (promptTokens, turnsDropped, prefillMs, ttftMs, generatedTokens, generationMs, tokensPerSecond, stopped, stopSequenceMatched, imageTokens) |
| 106 | `GENERATION_FAILED` | requestId, reason |
| 107 | `UNLOADED` | requestId |
| 108 | `TEMPLATES_RESULT` | requestId, templates |
| 109 | `PREVIEW_RESULT` | requestId, hasText, text |

`STATE` is the answer to `HELLO`: the service reports whether it currently has a model loaded, its
facts, its window, its capabilities and llama.cpp's built-in templates. The client sends `HELLO`
on every bind, so a process that Android restarted (or a service that never had a model) is seen
as **connected, no model** (`connected == true`, `modelLoaded == false`, status `Unloaded`), never
as ready. A successful `LOAD` alone moves the engine to `Ready`, and `stream` before a load fails
with `EngineReasons.NO_MODEL`, exactly like the in-process engine.

## 5. Parity rules the contract suite pins

1. Fresh engine: status `Unloaded`, no facts, no loaded context, `stream` terminates with
   `EngineChunk.Failed(NO_MODEL)`.
2. `load(model, window)`: status `Ready` with the model's display name; `modelFacts` populated
   from the GGUF; `loadedContextTokens == window`; `capabilities.text == true` and
   `capabilities.images` reflects the loaded projector (text-only model: false).
3. Text generation streams `Delta` pieces and ends with exactly one
   `Completed(sources = emptyList(), stats)`; stats are the native measurements (prompt tokens,
   generated tokens, prefill/ttft/generation times, tokens per second, stopped/stop-matched,
   image tokens). `Completed.stats` is null only when the engine measured nothing.
4. A prompt error is a terminal `EngineChunk.Failed(reason)` (`PROMPT_TOO_LONG`,
   `PROMPT_FORMAT_FAILED`, `NO_OUTPUT`, `VISION_UNAVAILABLE`, `VISION_IMAGE_FAILED`, ...). It does
   **not** unload the model: status stays `Ready`, facts and window stay, and the next valid
   request still generates. The isolated service sends `GENERATION_FAILED` and never touches its
   loaded state; only `LOAD_FAILED` and process death fail the engine.
5. An image request on a model whose `capabilities.images` is false fails with
   `VISION_UNAVAILABLE` without unloading.
6. `builtinTemplates()` lists the templates llama.cpp reports; `previewPrompt(ModelDefault, ...)`
   returns a non-blank rendering of the system prompt and question while ready, and null when no
   model is loaded or the template cannot be applied. Both cross the wire.
7. `unload()` returns to `Unloaded` (status, no facts, no window, text-only capabilities) and a
   following `stream` fails `NO_MODEL`.
8. Process death (a native abort, simulated in debug) surfaces as
   `EngineStatus.Failed(PROCESS_LOST)` and `Failed(PROCESS_LOST)` on the active generation; the UI
   process survives. A later `load` reconnects into a fresh process and succeeds. Process death is
   not a prompt error: no model state is assumed.
9. Hold state (`EngineHold`, `applyHold`) is the in-process crash guard path; the isolated engine
   has no hold. While isolation ships off (see §8), crash hold semantics are unchanged.

## 6. Service state machine

```
idle (no model) --LOAD--> loading --ok--> ready(model, facts, window, capabilities)
                               --fail--> idle (last load reason kept for the reply only)
ready --GENERATE--> ready (streaming; prompt errors never change state)
ready --UNLOAD--> idle
any --process death--> gone (client: Failed(PROCESS_LOST), fresh process on next bind/load)
```

- Only one generation job runs; a new `GENERATE` stops and supersedes it. Load/unload are
  serialised against each other; a generation is stopped before an unload frees the model.
- `SIMULATE_CRASH` is honoured only in a debuggable build and kills the engine process; the client
  observes binder death.

## 7. Client state machine

```
Unloaded --connect (no model in service)--> Unloaded + connectedNoModel
Unloaded/Unloaded+connected --load--> Loading --LOADED--> Ready
Loading --LOAD_FAILED/timeout--> Failed(LOAD_FAILED)
Ready --UNLOAD--> Unloaded
any --binder death--> Failed(PROCESS_LOST) (active load false, active generation PROCESS_LOST)
Failed(PROCESS_LOST) --load--> connect (HELLO) --> Loading --> Ready | Failed
```

`connectedNoModel` is exposed on `RemoteInferenceEngine` (`isConnected && !modelLoaded`) and is
the fix for the spike's finding 7: the old check `if (remote != null) return` treated any bound
process as ready. `stream` requires `modelLoaded`, not merely `remote != null`.

## 8. Selecting the engine at app start (step 4b)

- The app picks one engine plugin at composition time (`AppComposition.resolveEnginePlugin`).
  `engine.provider = "llamacpp"` is the allowlisted provider for llama.cpp.
- The Diagnostics switch «تشغيل النموذج منفصلًا عن التطبيق» / "Run the model separately from the app"
  (default **off**) is persisted and read once at app start. When it is on and the provider is
  allowlisted, the plugin builds the isolated engine (`RemoteInferenceEngine`); otherwise it
  builds the in-process `LlamaCppEngine`. The switch says it takes effect the next time the app
  opens; there is no live switch.
- **Default decision (2.9): off, with the contract suite passed on device.** On 2026-12-23 on
  `sirrak36` (Android 16 / API 36, `emulator-5558`, Qwen 0.5B) `EngineContractTest` passed its
  cases against both the in-process and the isolated engine (one test, 45.063 s in the combined
  run; the earlier isolated run took 185 s). `EngineIsolationDeviceTest` passed 5/5 on the same
  emulator (73.887 s), including a real `SIGKILL` of the engine process during a load and after
  two streamed tokens: each time the host reported `PROCESS_LOST`, stayed alive and recovered in
  a fresh engine process; `HeldModelDeviceTest` passed 4/4. docs/89 step 4b's "otherwise" branch
  (contract suite not passing on both engines, so it ships off and AC-3 stays open) therefore does
  not apply, and the crash device tests AC-3 asks for now exist and pass.
  The default still ships **off**: docs/89 §9 turns isolation on "after AC-3 and AC-7 pass", and
  AC-7 (first-token time, tokens per second and peak memory on a physical phone) is open; the
  plan also says isolation's extra memory is measured on a phone before it becomes the default.
  With the switch off the chat engine is the in-process one: a native crash there still closes
  the app, and the hold notice (`HeldModelDeviceTest`, `EngineCrashGuardTest`) is what the next
  start shows. `EngineIsolationPreference.DEFAULT_ENABLED = false` is the one line to flip once
  the owner decides to make isolation the default (after AC-7).
- The in-process engine stays selectable either way, as docs/89 requires.
- **UI-7 process-lost notice (implemented):** when the isolated engine reports
  `PROCESS_LOST` for a turn, chat shows `ModelProcessNotice` above the transcript instead of the
  generic inline failure copy. With answer text the notice says «توقّف النموذج أثناء الإجابة. ما
  كُتب محفوظ.» / "The model stopped while answering. What it wrote is saved."; the partial is saved
  as a stopped assistant turn (reopening shows it, never a finished answer). Without text it says
  «توقّف النموذج قبل أن يبدأ الإجابة.» / "The model stopped before it began answering." Both show
  «متابعة» / "Continue" and «أعد السؤال» / "Ask again"; either reloads the selected model first
  (Continue resumes the saved partial, Ask again re-asks the question), and a failed reload keeps
  the notice. A process loss while idle is reported the same way on the next send. The Diagnostics
  page carries the saved switch with helper "Protects the app if the model stops; uses more
  memory." and the next-app-open note.

## 9. Verifying

JVM (no device, no native code); run and green for 2.9:
```powershell
.\gradlew :engine:llamacpp:testDebugUnitTest --tests "app.sirrak.engine.llamacpp.EnginePayloadTest"
.\gradlew :feature:chat:testDebugUnitTest   # 216 tests incl. ChatStoreProcessLostTest (5)
pwsh -File scripts/check-copy.ps1
```
`EnginePayloadTest` has 7 tests (protocol id separation, rich round-trip, defaults, encode bounds,
malformed headers, all truncated prefixes); the full chat module includes the UI-7 store tests.

Device contract suite (same cases against the in-process and the isolated engine; needs a model):
1. Push `qwen2.5-0.5b-instruct-q4_k_m.gguf` to `/sdcard/Download/` on a running emulator or phone
   (the suite stages it into the app's external files `models/` directory like the other device
   tests; when the file is missing the suite is visibly SKIPPED/BLOCKED, never a pass).
2. Run only the contract suite:
```powershell
.\gradlew :app:connectedLibreDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=app.sirrak.EngineContractTest
.\gradlew :app:connectedLibreDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=app.sirrak.EngineIsolationDeviceTest
```
   The race/process checks live in `EngineIsolationDeviceTest` (same module). Both suites compile
   in `:app:compileLibreDebugAndroidTestKotlin`. Without a device run the suite is BLOCKED/SKIPPED,
   never a pass.
   `EngineIsolationDeviceTest` (5 cases) covers: the engine runs in `:engine` and streams tokens;
   a dead engine process leaves the UI process alive and the next connect uses a fresh process;
   crash **during load** (real `SIGKILL` of the engine pid while status is `Loading`) reports
   `PROCESS_LOST` and the retry loads and answers in a fresh process; crash **after N tokens**
   (`SIGKILL` after two streamed deltas) ends the stream with `Failed(PROCESS_LOST)` and the
   retry answers; and a fresh bound process is "connected, no model" (unloads a warm resident
   model first, since `close()` only unbinds — §7 adoption).
   Device results (2026-12-23, `sirrak36` API 36, `emulator-5558`, Qwen 0.5B):
   `EngineContractTest` PASS (1 test, 45.063 s; combined run with `UnsavedChatDeviceTest` and
   `LongChatStrictModeDeviceTest`); `EngineIsolationDeviceTest` PASS 5/5 (73.887 s);
   `HeldModelDeviceTest` PASS 4/4. Run via
   `:app:connectedLibreDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=..."`;
   the XML and Gradle logs are kept under `build/device-evidence/` (not committed). One earlier
   attempt on 2026-12-23 saw the emulator's MediaProvider FUSE daemon crash and unmount external
   storage during model staging (`llama_model_load_from_file failed`), and one instrumentation
   startup was killed as a background ANR while the host was loaded; both were emulator
   environment failures, not product failures, and both suites passed when rerun on a quiet host.
3. Contract suite cases: fresh engine (Unloaded, NO_MODEL, no facts); load + facts + loaded window
   + capabilities; preview (system prompt, question and history rendered) and builtin templates;
   generation streaming to exactly one Completed with native stats; prompt error
   (`PROMPT_TOO_LONG`) keeps the model Ready with facts/window intact and answers the next turn;
   vision request on a text-only model returns `VISION_UNAVAILABLE` and keeps the model;
   unload clears facts/window and returns `Unloaded`; reload returns to Ready.

## 10. Build without the native engine (step 15)

`-PsirrakNativeEngine=false` builds the debug app for UI work without the NDK and without any
`libsirrak_llm.so` in the APK:
```powershell
.\gradlew :app:assembleLibreDebug -PsirrakNativeEngine=false
```
The UI, chat, settings and demo engine build; the engine module's Kotlin code compiles but its
CMake build and shared libraries are skipped, and `AppComposition` falls back to the demo engine
for the `llamacpp` provider with a log line. Default builds are unchanged (native engine built and
included). Release/assemble-release/bundle-release/build/publish tasks are refused with a clear
message when the switch is on, in both `:app` and `:engine:llamacpp`; the switch is for UI
contributors' debug APKs only, never a release artifact.

Verified for 2.9:
- Default `.gradlew :app:assembleLibreDebug :app:assembleLibreDebugAndroidTest` → BUILD SUCCESSFUL;
  `app-libre-debug.apk` contains `lib/x86_64/libsirrak_llm.so`, `BuildConfig.NATIVE_ENGINE_ENABLED
  = true`.
- `.gradlew :app:assembleLibreDebug -PsirrakNativeEngine=false` → BUILD SUCCESSFUL; the APK has
  no `libsirrak_llm.so`, `BuildConfig.NATIVE_ENGINE_ENABLED = false`; the task graph has no
  `:engine:llamacpp` CMake tasks (the default graph has `configureCMakeDebug[x86_64]` and
  `buildCMakeDebug[x86_64]`). `.gradlew :engine:llamacpp:assembleDebug -PsirrakNativeEngine=false`
  produces an AAR with no `jni/`/`.so`.
- `.gradlew :app:assembleLibreRelease -PsirrakNativeEngine=false` → BUILD FAILED with the refusal
  message: "sirrakNativeEngine=false leaves the native llama.cpp engine out of the app; release
  tasks are refused (:app:assembleLibreRelease). Use it only for a debug build such as
  :app:assembleLibreDebug, or drop -PsirrakNativeEngine=false."

## 11. What is not in this step

- No security sandbox: same uid, app-private service, same trust boundary; the separate process
  only contains native crashes.
- No live switch (finding 4: a proxy that owns load/unload ordering is not built; the plan chose
  app-start selection).
- Crash-hold markers/exit-reason evaluation are the in-process path (2.7.1, step 3); the isolated
  engine reports process loss as `PROCESS_LOST` and UI-7; wiring the guard's hold into the
  isolated path is not part of 2.9 and AC-3 remains open.
- Device evidence is in (2026-12-23, emulator): contract PASS on both engines, isolation suite
  5/5 (including crash during load and crash after tokens by real `SIGKILL`), held-model device
  tests 4/4. AC-3's crash device tests pass on the emulator. The default stays **off** until the
  owner turns it on after AC-7 (phone measurement), per docs/89 §9; the in-process crash-hold
  path and its next-start notice are covered by `HeldModelDeviceTest` and `EngineCrashGuardTest`.

## 12. Auxiliary engines: dictation, OCR and document search (2.10 step 13, X4, AC-12)

Status: implemented in `app/src/main/java/app/sirrak/isolation/` (commit `1e97aec`); off by default under
the same `EngineIsolationPreference` switch as §8. `docs/89` step 13 and AC-12 carry the device evidence.

- **Seam.** `RemoteTranscriptionEngine` implements `TranscriptionEngine`; `RemoteLabOcrService`
  implements `LabOcrService` (installed complete Arabic Nano first, built-in Tesseract fallback,
  the same preference as `LabOcrEngines`); `RemoteEmbeddingProviderFactory` and
  `RemoteEmbeddingProvider` implement `EmbeddingProviderFactory` and `EmbeddingProvider`.
  `AppComposition` and `AsrPlugin` choose the remote wrapper only when
  `EngineIsolationPreference(application).enabled`; with the switch off the in-process engines run
  unchanged.
- **Service.** `IsolatedAuxEngineService` is declared in the app manifest with
  `android:process=":engine"`, the same app-private process as the chat engine, so the two services
  share one process: an abort there also drops an active chat generation and the model memory is
  shared. It hosts `SherpaWhisperEngine`, `TesseractOcrEngine`, `NanoOcrEngine` and
  `LiteRtEmbeddingProvider`; nothing is loaded until a request names it.
- **Transport.** A second `Messenger` message space (`AuxEngineProtocol`: requests 1–8, replies
  101–112, every reply echoes `requestId`). Payloads too large for a `Bundle` (audio, page images,
  embedding batches, vectors) are staged as files under `cacheDir/aux-engine-wire`; the service
  accepts only canonical paths directly inside that directory (`AuxEngineWire.staged`), bounds
  batch and vector sizes, and prunes staging files older than an hour when a client connects. Timeouts:
  connect 10 s, Whisper load / OCR / embedding open 120 s, transcription / embedding batch 300 s.
- **Process loss.** Binder death (`linkToDeath`, `onServiceDisconnected`, `onBindingDied`)
  completes every pending request as process lost. The wrappers map it to the engine's own named
  reason: `SpeechReasons.PROCESS_LOST` (`speech-process-lost`, shown with a retry),
  `LabOcrFailure.PROCESS_LOST` (`process_lost`, existing OCR retry) and
  `EmbeddingProcessLostException` → `EmbeddingStatus.Failed("embedding_process_lost")`, which
  does not set the crash-loop marker and adds a retry row to the embedding settings section. The
  next request binds a fresh `:engine` process; `RemoteEmbeddingProvider.close()` does not bind a
  new process after a loss.
- **Debug hook.** Device tests arm `debugCrashOnce`: the first request carries `debugCrash`, and
  `IsolatedAuxEngineService.maybeCrash` kills its own process — only when `BuildConfig.DEBUG`;
  release builds ignore the key.
- **Evidence (2026-12-23, `emulator-5558`, debug build).** `AuxEngineIsolationDeviceTest` 4/4
  PASS: a Whisper load, an OCR extraction and an embedding open each die in `:engine` while in
  flight; the instrumentation (app) process stays alive, the production wrapper/controller/store
  reports the named process-lost reason, the engine PID differs from the app PID and ends in
  `:engine`, and the retry reaches a fresh engine PID. The OCR retry really extracts the bundled
  Arabic sample (20 lines); the Whisper and embedding retries answer with their normal load failure
  because no real model files are staged on the emulator (missing paths, dummy `.litertlm`).
  `AuxEngineWireTest` (JVM) pins the message-id space and the staging codec.
- **Not proven / limits.** No real Whisper or embedding model exists on the emulator, so a
  successful transcription or embedding after reconnect is unproven; the app UI with the switch ON is
  not driven end-to-end on a device (selection is covered by `AppCompositionTest` and compile; the
  device tests construct the same wrappers, controller and store the composition selects); and the
  death is induced by the debug hook, not by an actual native abort in sherpa-onnx, Tesseract or
  LiteRT — any native abort is a process death, which is the event the test reproduces.
