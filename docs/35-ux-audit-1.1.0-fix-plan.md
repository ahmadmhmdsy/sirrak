# 35 — Fix plan for the 1.1.0 UX audit (round 2 → 1.1.1)

**Date:** 25 Nov 2026 · **Input:** [33-ux-audit-1.1.0.md](33-ux-audit-1.1.0.md) and [audit-1.1.0/08-council-verdict.md](audit-1.1.0/08-council-verdict.md)
**Baseline:** `main` at `480b159` + the pre-existing owner-rename working tree; build `:app:assembleLibreDebug` green before any change (gate G0).
**Output:** a fixed tree (no commits unless asked), a green build + tests, device-verified acceptance on `emulator-5556`, and a build record in `docs/36-ux-audit-1.1.0-fix-record.md`.

---

## 1. What "fix them all" means here

The council produced **31 distinct defects** (8 P0, 23 P1) plus ~120 P2/P3. This plan fixes them in three waves. Every P0 and P1 is in scope. P2/P3 are in scope where the fix is mechanical and low-risk (copy, semantics, one-line logic); the rest are explicitly deferred with the reason recorded, because they are structural (startup re-architecture, library performance) or feature scope (edit/delete messages, share targets, TTS), and the audit itself says not to ship those changes blind.

**Not in scope, and why:** startup graph re-architecture (needs profiling on a real ARM phone first — audit §D); the downloadable-model quality matrix (product decision); a full accessibility program (only the two cheap wins + the four P1s now); motion system (deliberate restraint); media/document indexing UX (depends on a model the user can actually obtain).

**Hard rules for every stream**
1. **No regressions in the fixed surface**: Arabic RTL first, English parity (651/651 strings), the terminology law in `docs/30`.
2. **One owner per file.** Streams listed below own their globs; touching a file outside your glob requires a message to its owner (or the Lead).
3. **Everything compiles.** No stream may leave the tree unbuildable; the Lead builds at each wave gate.
4. **No new dependencies**, no SDK bumps, no format changes to on-disk JSON (conversations, queue, settings keys) unless additive and backward-compatible.
5. **Every finding fix carries its evidence forward**: a test where the logic is testable, else a device repro line in the fix record.
6. **No commits.** The Lead reviews the whole diff at the end.

---

## 2. Streams and ownership (Wave 1 assigned now)

| Stream | Owner (teammate) | Files it owns | Wave-1 findings |
|---|---|---|---|
| **A — chat core & result surface** | interaction-auditor | `feature/chat/**`, `core/runtime/**/ChatStore.kt`, `ChatBudget.kt`, `Attachments.kt`, `Conversations.kt` | P0-2, P0-3 (UI/store side), P0-5, P0-6, P1-05, P1-09 |
| **B — engine errors & progress** | perf-motion-auditor | `engine/llamacpp/**` (incl. `llama_jni.cpp`), `core/runtime/**/LlamaCppEngine.kt`, `EngineEvents`/status types, `app/**/LlamaCppPlugin.kt` | P0-3 (typed failure from the native prompt build), P0-6 (engine stats surfaced) |
| **C — acquisition: HF & download queue** | state-integrity-auditor | `app/**/HfPlugin.kt`, `app/**/AppComposition.kt`, `core/runtime/**/Downloads.kt`, `DownloadBridge.kt`, `DownloadQueue.kt`, `AndroidDownloadSupport.kt`, `DownloadNotificationPermission.kt`, `feature/models/**/Hf*.kt`, `LibraryDownloads*` rows | P0-7 (HF route broken), P0-4 (queue-side consent API + reason codes), P1-01 (HF header), P1-02, P1-03, P1-04 |
| **D — onboarding, model choice, config** | fresh-install-runner | `feature/models/**/OnboardingScreen.kt`, `ModelManagerSection.kt`, catalogue/recommender sources, `feature/models/src/main/res/**`, `app/src/main/assets/config/app.json`, `app/**/Panels.kt` | P0-1, P0-8 (recommendation + labels + Arabic smoke test), P0-4 (onboarding consent wiring) |
| **E — trust copy, settings, public claims** | copy-claims-auditor | `app/src/main/res/**`, `feature/settings/**`, `app/**/SharedPrefsSettingsService.kt`, `docs/PRIVACY.md`, `README.md`, `store/listing/**`, `store/play/**`, `website/content/*.json` | P1-18 (privacy claims), P1-17 (response-language setting + copy) |
| **F — design system & accessibility** | a11y-i18n-auditor | `core/design/**` | P1-19 (live region), P1-20 (composer/search names), P1-21 (contrast token + gate), P1-22 (font-scale cap) |
| **G — verification** | journey-runner | `build/ux-audit/fix-verify/**` only (no source) | Acceptance harness for every P0/P1; runs the device pass |
| **Lead** | — | `app/**/SirrakApp.kt`, `MainActivity.kt`, integration edits, build gates, final review | G0–G3 gates, cross-stream edits |

**Lead is the only writer of `SirrakApp.kt`/`MainActivity.kt`; C owns `AppComposition.kt` — anything B or D needs there goes through C.**

---

## 3. Wave 1 — the eight P0s (gate: G1 = build + unit tests + device check)

| # | Fix | Owner | Acceptance (must be demonstrable) |
|---|---|---|---|
| **P0-1** | Remove the demo-engine claim and «التجربة بدون نموذج», or make it true. Onboarding states the real prerequisite and offers the Library path. | D | No string promises a demo engine; onboarding step 3 has one honest primary action (get a model) + a truthful "later" path; `grep` for «محرك العرض» in shipped strings returns nothing user-facing. |
| **P0-2** | One model route. The no-model/loading/failed turn states read differently and the CTA opens a screen that can actually fix it. | A (+D for the Library deep link) | Fresh install, no model, send → CTA opens Library → Models (download CTA visible); loading shows "loading", failed shows the reason; retry disabled while loading. |
| **P0-3** | Native prompt-build failure becomes a typed, visible error; attachments count against the budget; an empty non-failed answer is impossible. | B (engine) + A (store/UI) | Paste 8 000 characters → a real answer or an error naming the limit with a remedy; a forced build_prompt failure produces a failed turn with retry; no path leaves a blank assistant turn with no action. |
| **P0-4** | First-run download works on mobile data: onboarding goes through the queue's consent path, and failures show the real reason. | C (queue API) + D (onboarding) | On mobile-data-only, onboarding asks before a metered transfer (or truthfully says Wi-Fi is required and offers skip); a denied/failed transfer shows the specific reason, not "connection dropped"; retry does not loop silently. |
| **P0-5** | Conversation-save failures are surfaced with retry/export. | A | With the conversations dir unwritable, a visible non-blocking warning appears, retry works, export is offered; the turn is never silently lost on relaunch. |
| **P0-6** | The wait is legible: stage, elapsed/ETA, generation-only speed, meter during the stream. | A (+B for engine stats if needed) | During the first token the UI says what is happening and roughly how long; after the stream the displayed speed is within 20 % of the engine's STATS; no 12 dp-only wait state. |
| **P0-7** | The HF download route works: diagnose (HTTP status logged), fix the fetch path, show real errors. | C | Clean install: HF repo download reaches INSTALLED with the exact byte count 5/5; failure rows name the HTTP status/reason. |
| **P0-8** | The Arabic promise is testable and expectation-setting: ≥1.5B recommended for Arabic (0.5B labelled limited), an Arabic smoke test in onboarding, Arabic-first prompt rule, script-mismatch notice. | D (+A for the mismatch notice) | Onboarding lets the user test their model with one Arabic prompt; the recommended entry is not the weak one or is labelled; an English answer to an Arabic question is detected and offered a regenerate-in-Arabic action. |

**Wave-1 cheap high-frequency P1s pulled in (same files, same owners):** P1-05 auto-scroll (A), P1-09 stopped-answer marker (A), P1-01 HF header (C), P1-02/P1-03 token carry + token field (C), P1-04 connectivity resume (C), P1-19/20/21/22 (F). P1-18 privacy claims (E).

---

## 4. Wave 2 — the rest of the P1s (gate G2)

| Owner | Findings |
|---|---|
| A | P1-06 copy rendered text · P1-07 selection + share · P1-08 non-destructive regenerate · P1-10 citations traceable · P1-11 truncation visible · P1-12 interrupted-answer recovery · P1-13 unreadable-conversation tap |
| C | P1-14 consent decided at start · P1-15 retry resets progress · P1-16 corrupt queue row · P1-23 notification request + in-app download indicator · P1-04 remainder |
| E | P1-17 response-language setting end-to-end · P1-18 remainder (website/PRODUCT/README consistency) |
| D | model labels/quality expectations remainder; onboarding polish (step-3 Back, English suggestion subtitle) |
| F | a11y P2 batch: headings, roles, chip clipping, locale digits, bidi isolation, `localeConfig` |

## 5. Wave 3 — mechanical P2/P3 batch (gate G3)

Copy drift (plurals, digits, two names for one fit verdict, "switch engines", stale new-chat strings, probe internals), no-date-in-history (timestamps/day separators), download row speed/ETA text, disabled-send reason, empty-state card subtitles, About flavour id, English-pass wording. **Deferred and recorded:** startup re-architecture, index cache, lazy model load, main-thread search/index writes, motion/reduced-motion, full a11y program, model-quality matrix, per-message edit/delete/share targets/TTS, media & document indexing UX.

---

## 6. Gates and verification

| Gate | What must be true |
|---|---|
| **G0** | Baseline `:app:assembleLibreDebug` green before edits (running now). |
| **G1** | Build green; `./gradlew test` green; Wave-1 acceptance list demonstrated on `emulator-5556` with screenshots + logcat; no new lint errors; AR/EN string parity preserved. |
| **G2** | Build + tests green; P1 acceptance list demonstrated; the re-audit script from 08 §3.5 re-run where possible. |
| **G3** | Build + tests green; a final clean-install journey pass; `git diff --stat` reviewed by the Lead; fix record written. |

**Device policy:** `emulator-5556` only (5554 is the founder's). QA owns the device during verification windows; other streams do not use adb. Every gate is recorded in `docs/35-ux-audit-1.1.0-fix-record.md` with evidence paths.

**Definition of done for a finding:** the code change is in, the behaviour is demonstrable (test or device line), and the finding is marked `fixed`/`deferred(reason)` in the fix record against its audit ID.

---

## 7. Risks

| Risk | Mitigation |
|---|---|
| Cross-stream file conflicts | Explicit glob ownership + Lead-only shared files (above). |
| Engine/JNI changes destabilise streaming | B changes only the failure path; A's UI consumes events tolerantly; full device stream test at G1. |
| Persistence format changes | Additive only; old files must still load (tests already cover decode paths). |
| Only ~2.4 GB free on the build drive | Clean stale APKs/build dirs before G1; keep one APK at a time. |
| The HF root cause is unknown | C's first step is instrumentation + a device repro, not a guess. |
| Emulator CPU ≠ phone | All performance claims stay "this device class" until measured on ARM. |
| Scope creep into deferred items | §5 list is the boundary; anything else needs a recorded decision. |