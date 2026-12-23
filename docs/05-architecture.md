# 05 — Technical architecture

**App:** Sirrak (سِرِّك) · **Platform:** Android 9+ (API 28), compile/target API 36 · **ABIs:** x86_64 (emulator) and arm64-v8a (phone)
**Language:** Kotlin 2.x + Jetpack Compose · **Build:** Gradle wrapper 8.10.2, JDK 21 (bytecode targets 17) · **Licence:** Apache-2.0 plus the third-party registry

**Status:** describes the code in this repository at 2.10.x (versionName 2.10.0, versionCode 44). It replaces the
early v1.0 design that named Nawa, API 29, Room, DataStore, Hilt and git submodules; none of those are in
the build. Where this page and a build file disagree, the build file wins — update this page with the commit.

---

## 1. What the app is

An Arabic-first, offline-first Android assistant whose chat, speech and OCR models run on the device. A
feature is a Gradle module plus a plugin; the host wires features together through a small set of typed
seams and never imports one feature from another. There is no account, no cloud service, no telemetry and no
advertising SDK. Network access exists only for endpoints the reader starts (model downloads, Hugging Face
search/probe, optional update check), is declared in `app/src/main/assets/config/app.json`, can be stopped by
the offline-only switch, and is recorded in the on-device network log.

## 2. Modules

`settings.gradle.kts` composes 19 Gradle modules. `:app` is the only Android application; everything else
is a library.

| Module | Role |
| --- | --- |
| `:app` | composition root: `SirrakApplication`, `MainActivity`, `AppComposition` host services and plugin manifest, engine selection, service/activity glue, download service, assets (`config/`, `content/`, `catalog/`, `licenses/`, `tessdata/`) |
| `:core:runtime` | hand-rolled container and seams: `AppContext`, `Plugin`/`PluginScope`, typed `Slots`, destinations/pages/settings doors, `AppConfig`, contracts (`InferenceEngine`, `ModelHost`, `SettingsService`), licence registry and SBOM builder; depends on no project module |
| `:core:design` | theme packs and the WCAG contrast gate, tokens, typography, shell, chat/settings components, slot hosts; depends only on `:core:runtime` |
| `:core:rag` | pure-JVM retrieval: extractors, chunking, BM25/index, citation shaping, Arabic eval corpus |
| `:core:models` | pure-JVM model management: catalogue validation, GGUF metadata/probe, fit and recommendation, resumable download and queue, consent, onboarding |
| `:core:speech` | pure-JVM speech seam and policy (transcription contracts, model store/installer seams) |
| `:core:privacy` | pure-JVM privacy policy: network audit and endpoint registry, offline-only store, AI-output report queue |
| `:core:tools` | deterministic tool contracts and registry (calculator, date conversion, units) |
| `:core:lab` | Lab task ids/registry, OCR seam, draft records and text-task runner |
| `:feature:chat` | chat destination, conversation history, composer, answer actions, export and save notices |
| `:feature:settings` | Settings root and the shared settings door/page machinery |
| `:feature:models` | Library's model shelves, model cards/detail, Hugging Face search/probe and downloads, onboarding, Settings model manager |
| `:feature:privacy` | the privacy Settings door/page (offline switch, network log, report queue) and the per-answer report action |
| `:feature:voice` | dictation mic/status strip, read-aloud per-answer action, Settings voice card |
| `:feature:lab` | fourth destination (Lab), OCR/audio/text task screens, app-scoped run ownership and drafts |
| `:engine:llamacpp` | JNI + vendored llama.cpp (`third_party/llama.cpp`), GGUF chat engine, hourglass-char decoder, isolated-engine host protocol under `.../isolated/` |
| `:engine:whisper` | sherpa-onnx Whisper adapter over the pinned local AAR in `engine/whisper/libs` |
| `:engine:embeddings` | on-device embedding runtime over LiteRT and the embedding model store |
| `:engine:ocr` | OCR engines behind the `:core:lab` seam: built-in Tesseract data and the optional Arabic OCR Nano package |

Dependency direction: features depend on runtime/design and pure-JVM cores, never on another feature; pure-JVM
cores depend on `:core:runtime` only where they use its contracts; `:app` depends on every module it
composes. `docs/90-isolated-engine-protocol.md` owns the isolated-engine contract; that protocol ships off by
default and the composed host still selects the in-process `LlamaCppEngine` or `DemoInferenceEngine` through
`resolveEnginePlugin` (`AppComposition.kt`). `engine/llamacpp/AGENTS.md` and `app/AGENTS.md` carry the
file:line entry points for the two modules most edits touch.

## 3. Composition model

The model is Cordis-shaped and statically applied — there is no classpath scanning and no DI framework.

1. **`AppComposition.build(application)`** loads `config/app.json` (`AppConfigLoader`), creates one
   `AppContext`, constructs and provides the host services, then installs the plugin manifest.
2. **Services** live in `AppContext`, keyed by their `Class<*>`. A service is provided once; a second
   provider fails with the previous owner's name. `PluginScope.provide` records the plugin id as owner.
3. **Plugins** implement `Plugin` (`id`, `requires: List<Class<*>>`, `install(PluginScope)`).
   `AppContext.install` installs a plugin only when every class in `requires` is already provided, so
   install order is resolved from dependencies rather than declared by hand. Missing providers, duplicate
   ids and cycles fail loudly at startup. Each plugin's effects are registered with `scope.effect`;
   `AppContext.close()` runs them last-in-first-out and clears every registry.
4. **The manifest** is the Kotlin list in `AppComposition.kt` (Library, engine, Rag, About, Chat, Settings,
   Update, Asr, ReadAloud, Tools, Voice, ModelManager, Lab, Privacy, Hf, Diagnostics, Backup). The file
   `config/app.json` may reorder or disable ids through `features.order` and `features.enabled`, but it
   cannot add a plugin that is not in the manifest; stale ids are logged and ignored. Because the asset lives
   inside the APK, changing order/enablement needs a rebuild, not a code change.
5. **Engine selection** is the one host-level choice. `resolveEnginePlugin` reads `engine.provider`:
   `llamacpp` → `LlamaCppPlugin`, `demo` → `DemoEnginePlugin`; an unknown id fails loudly in debug and
   falls back to the demo engine in release. Features request `InferenceEngine` (and chat/model-control
   code `ModelHost`) from the container and never name an engine class. A new engine is a module, a plugin,
   a branch in `resolveEnginePlugin` and a config value.
6. **No hardcoded values.** Feature order/enablement, engine defaults and privacy endpoints live in
   `app.json`; theme packs in `ThemePacks.kt`; catalogues/demo content in assets; limits and release facts
   in `store/store-spec.json` and `store/repo-spec.json`. `AppConfigLoader` rejects unknown keys: debug
   throws on an invalid asset, release logs and uses defaults.

### Extension points

| Seam | What a plugin contributes | Rendered by |
| --- | --- | --- |
| `Destination` (`scope.destination`) | a bottom-navigation tab: id, label resource, `NavIcon`, order, content | `:app` shell |
| `PageContribution` (`scope.page`) | a full-screen page id + label + content pushed via `AppNavigator.push` | `:app` shell |
| `SettingsDoor` (`scope.door`) | a row on the Settings root with a live summary and an `onClick` or inline expansion | `:feature:settings` root |
| Typed slots (`scope.slotList` / `slotSingle`) | content for a declared slot: `ChatTopBarTrailing`, `ChatComposerTrailing`, `ChatComposerAbove`, `ChatAnswerActions`, `SettingsSections` | the slot's owner module (`:feature:chat` or `:feature:settings`) |

Declaring a slot is claiming it: the owner lists it in `Slots.declarations`. Registering into an undeclared
slot, the wrong kind, or a second single provider throws. A slot's content is a composable; cross-feature
state is read from services, never by importing the other feature. Destination and page ids are stable,
non-localised strings; shared ids live in `DestinationIds` and `PageIds` (`app`, `library`, `lab`,
`settings`; settings pages, Lab pages, Library detail/search pages). A feature that needs a new shared id
adds it there rather than hardcoding a string in two modules.

`feature/lab` is the smallest complete example (destination + pages + drafts behind services);
`feature/privacy` shows a Settings door, a page and a list slot; `feature/settings` shows the settings
scaffold. `docs/93-example-plugin.md` is a copyable walkthrough.

## 4. Data, persistence and assets

- **No database and no DI framework.** There is no Room, DataStore, Hilt or SQLite dependency. Small JSON
  documents are written through `AtomicFiles` (write a temp file, fsync, atomic move, with a `FileOps`
  seam for tests); one-off preferences and the app settings use a small shared-preferences service
  (`SharedPrefsSettingsService`). A half-written file cannot become the live copy.
- **Host-owned stores.** Conversation files (`FileConversationStore`), model settings, RAG index/documents,
  media shelf, Lab drafts, download queue and privacy stores are constructed by the host and provided as
  services; feature plugins read them through contracts. `ChatStore`/`ConversationSaver` save per
  conversation with an explicit `SaveResult` (Saved/Gone/Failed) and do background IO; UI shows failure
  banners rather than claiming success. `ChatStore` delegates document scope, the save/leave handshake and
  the streaming clock to `ChatDocuments`, `ChatPersistence` and `ChatTurnClock` in the same package.
- **Assets** are read once at composition: `config/app.json`, `config/licences.json`,
  `catalog/models_catalogue.json`, `content/*` (prompts, presets, demo content), OCR data and fonts.
- **Model catalogue and licence registry.** `models_catalogue.json` is validated by `:core:models`
  (`CatalogueJson`); every row declares its licence id and URL and is checked against a
  `kind:"model"`, `bundled:false` row in `config/licences.json`. User-downloaded models are never
  bundled in the APK. The licence registry feeds Settings → About, the committed `NOTICE` and
  `sbom.cdx.json`.
- **Migration and recovery.** `RagSingleCopyMigration` links historical duplicate document copies at
  start-up; recovery and crash-hold paths are deliberately local (`EngineCrashGuard`, `CrashHoldRules`,
  diagnostics log) and reported in Settings → Diagnostics, never uploaded.

## 5. Inference, speech and OCR

- **Chat:** `LlamaCppEngine` implements the `ModelHost`/`InferenceEngine` seam over one JNI class
  (`LlamaNative`), with the vendored llama.cpp tree compiled by CMake 3.22.1 and NDK 27.2.12479018.
  `hourglass-char` models use a pure-Kotlin decoder in `engine/llamacpp` instead of JNI. Only the
  `engine:llamacpp` debug ABI default is x86_64; adding `-PsirrakArm64Debug=true` also builds arm64-v8a
  for a phone; release builds both ABIs.
- **Speech:** `:engine:whisper` wraps the pinned sherpa-onnx AAR behind the `:core:speech` seam for
  dictation and Lab audio transcription; read-aloud uses the Android system voice. No voice or speech
  model is bundled in the APK; the reader installs them on request.
- **OCR / Lab:** `:engine:ocr` binds the built-in Tesseract engine (data bundled for first-run page
  reading) and the optional Arabic OCR Nano package behind the `:core:lab` seam; the Lab feature names no
  engine type. Text Lab tasks run on the chat model already imported.
- **Isolation:** the `<applicationId>:engine` Messenger protocol
  (`RemoteInferenceEngine`, `EngineWire`, `IsolatedEngineService`) is implemented in
  `engine/llamacpp/.../isolated/`; [docs/90-isolated-engine-protocol.md](90-isolated-engine-protocol.md) is
  its contract (shipped off by default; the switch and what is still unverified there are authoritative).
  Features never name either the in-process or the isolated engine: the host selects one under the
  `InferenceEngine`/`ModelHost` seams through `engine.provider` and `resolveEnginePlugin`.

## 6. Build, flavours and gates

- **Toolchain:** JDK 21, Android SDK platform 36, build-tools 36.0.0, NDK 27.2.12479018, CMake 3.22.1;
  Gradle wrapper 8.10.2. `minSdk` 28, `compileSdk`/`targetSdk` 36; bytecode target 17.
- **Flavours:** `libre` (F-Droid/self-hosted default) and `play`; the split keeps Play-only
  dependencies out of the libre build. Release signing reads `keystore.properties` when present; without it
  a release builds unsigned, which keeps clean clones and CI honest.
- **Build commands:** see `README.md` and `CONTRIBUTING.md`. `./gradlew :app:assembleLibreDebug`
  produces the emulator APK; `-PsirrakArm64Debug=true` adds the phone ABI. `scripts/doctor.ps1` checks the
  machine and names a missing SDK package.
- **Tests:** the JVM suite (1,723 tests in `:app` plus the plain library modules) needs no device; the
  deterministic Arabic eval is a JVM test in `:core:rag`; instrumentation/device tests live under
  `app/src/androidTest` and need a booted emulator or device with staged models — see
  `docs/91-emulator-and-device-testing.md`.
- **Gates:** `scripts/check-copy.ps1` (copy lint), `scripts/claims.ps1 -Check`, `scripts/validate-store.ps1`
  (store assets), `scripts/build-site.ps1` + `scripts/validate-site.ps1`, `scripts/ui-regression.ps1`
  (screenshot dHash; `-SelfCheck` re-hashes the committed baselines without an emulator), and
  `scripts/release-check.ps1` (the full local release gate). `.github/workflows/ci.yml` runs four
  required jobs (JVM tests, Arabic eval, lint, public site) and non-required advisory jobs (copy/claims/
  store/repo validation, debug APK build with the native toolchain, an ubuntu portability job and an
  opt-in macOS leg gated by the repository variable `SIRRAK_MACOS_CI`).
- **Not in CI:** the full `release-check.ps1` (needs signing material, release artifacts pinned in
  `store/store-spec.json`, and a booted emulator), screenshot capture and device tests. Hosted runners lack
  hardware acceleration for the emulator, so those gates run locally or on a self-hosted KVM runner.

## 7. Reading order

`README.md` → `CONTRIBUTING.md` → this page → `scripts/README.md` → `docs/91-emulator-and-device-testing.md` →
`docs/90-isolated-engine-protocol.md` → `docs/92-adding-a-model.md` → `docs/93-example-plugin.md`.
Product promises and scope are in `PRODUCT.md` and `docs/04-product-spec.md`; design rules in
`DESIGN.md`; per-release evidence in `docs/README.md`.
