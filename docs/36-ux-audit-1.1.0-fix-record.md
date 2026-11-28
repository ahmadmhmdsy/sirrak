# 36 — Fix record: the 1.1.0 UX audit fixes (round 2 → 1.1.1)

**Date:** 25 Nov 2026 · **Plan:** [35-ux-audit-1.1.0-fix-plan.md](35-ux-audit-1.1.0-fix-plan.md) · **Audit:** [33-ux-audit-1.1.0.md](33-ux-audit-1.1.0.md)
**Baseline:** `main` @ `480b159`; HEAD moved to `5ff987d` while this round ran (the founder committed the arabic-char-chat-28m runtime, its fit-gate entry and `docs/37` during the G2 window). The pre-fix working tree snapshot is in `build/ux-audit/fix-verify/baseline-*`.
**Status of this record:** Waves 1–3 delivered; code gates green; the G2 device pass is closed with the holes named in §7b; the 28M hourglass model was re-verified on the final APK (`docs/37` §3.1); **G3 is closed on the signed 1.1.1 release (versionCode 15)** — one PARTIAL leg (P0-8c duplicate banner) and the honest limits in §7c. No commits were made by the agents.

## 1. Gate log

| Gate | When | Result | Evidence |
|---|---|---|---|
| **G0** — baseline build | 21:03 | **PASS** — `:app:assembleLibreDebug` BUILD SUCCESSFUL in 28 s | `build/ux-audit/fix-verify/g0-build.log` |
| **G1** — Wave 1 (code) | 21:13 | **PASS** — `:app:compileLibreDebugKotlin` green; `:app:assembleLibreDebug` green (APK 213,373,481 B, 21:13:46); `test` (all modules, debug+release, libre+play) BUILD SUCCESSFUL, 585 tasks | `app/build/outputs/apk/libre/debug/app-libre-debug.apk`, `app/build/reports/tests/` |
| **G1-device** | 21:17–21:5x | **PASS with two pending items** — see §2/§7. Verified on `emulator-5556` clean install: P0-1, P0-2c, P0-4, P0-7, P0-8a; partial P0-2b/P0-5. P0-8b/c and model-dependent checks re-run at G2. | `build/ux-audit/fix-verify/runs/g1-fresh2/`, `runs/g1-p02p07/`, `runs/g1-p07b/` |
| **G2** — Waves 2–3 (code) | 21:38, final APK 21:53 | **PASS** — `:app:assembleLibreDebug test` BUILD SUCCESSFUL in 1 m 33 s, 677 tasks; APK 213,373,553 B @ 21:38:09, then the P1-23 HF-permission delta rebuilt the final APK at 21:53:02 (`:app:assembleLibreDebug :app:testLibreDebugUnitTest` BUILD SUCCESSFUL); contents spot-verified (new strings, `res/xml/locales_config.xml`, `demo_chat.json` Arabic gloss, dex classes `AnswerText`/`RestoreProblemCard`/`ActiveDownloadChip`/`ResponseLanguagePrompt`/`bidiIsolated`) | `build/ux-audit/fix-verify/g2-build.log` |
| **G2-device** | 21:40–23:05 | **PASS on the exercised set / see §7b** — verified on the 21:38 APK: P0-1, P0-2a/b/c, P0-4, P0-6a/b, P0-7, P0-8a, P1-01, P1-05, P1-09, P1-17; P1-18 partial. Not device-proven (named): P1-07 (share tap lost the screen), P0-8b (needs onboarding reset), P1-14/P1-16 (unit tests only), P1-23a/b on the final 21:53 APK; P0-3 is proven by unit test instead (adb cannot paste >~1.5 KB). | `build/ux-audit/fix-verify/runs/g2-fresh/`, `g2-p07b/`, `g2-model5/`, `g2-model4/` |
| **Model re-check** — arabic-char-chat-28m (hourglass runtime, committed `5ff987d`) | 23:56–00:03 | **PASS with a documented model limit** — on the final 21:53 APK: instrumentation `HourglassDeviceTest` 2/2 (`OK`, 10.5 s; guard `fact` deflection, 83.1/85.9 ms/char, stop → `EngineStats.stopped=true`); UI Library → model page (context 512 applied) → chat → stop copy. A guard false negative on a knowledge question is recorded as a model limit (`docs/37` §3.1/§7). One new androidTest file, skipped when the model is absent. | `build/ux-audit/fix-verify/hg-instrumentation.log`, `hg-*.png/xml`; `docs/37` §3.1 |
| **G3** — final journey | 27–28 Nov | **PASS with one PARTIAL leg** — clean install of the signed 1.1.1 release (versionCode 15, 146,214,081 B, apksigner-verified) on `emulator-5556`: onboarding → model download/smoke → first answer → stop → regenerate → history → settings language → privacy all PASS; named rechecks P1-07, P0-8b, P1-14, P1-16, P1-23a/b and P0-3 PASS on device; P0-8c PARTIAL (mismatch banner duplicates under older answers, §7c-1). Composer/nav-bar rest state PASS; the keyboard-open state is unverifiable on this image (broken LatinIME, §7c-2). | `build/ux-audit/fix-verify/runs/g3-final/` (`shots/` 104 files, `dumps/` 694 files, boot logs), scripts `g3-p19…g3-p34-*.ps1` |

Two token-sync failures surfaced by the G1 test suite were fixed as part of the gate, not silenced: `StoreGraphicsBrandTest` (store brand palette mirrors the changed GirihInk tokens → `store/graphics/brand.json` updated and the graphics regenerated) and `WebsiteContentTest` (`website/dist` rebuilt). Both are artefacts the repo pins to the shipped tokens; the test did its job.

## 2. Wave 1 — the eight P0s

| ID | Defect | Owner | Status | What changed / evidence |
|---|---|---|---|---|
| P0-1 | Demo-engine promise false | D | **fixed · device-verified** | Demo copy («التجربة بدون نموذج»/demo note) removed everywhere; step 3 states the real prerequisite, primary action «احصل على نموذج» opens the Library, later path «لاحقًا — سأحتاج نموذجًا أولًا» is explicit. Device: `g1-fresh2/dumps/onboarding-final.xml`, 14 product `strings.xml` scanned clean. |
| P0-2 | Wrong route + state conflation | A | **fixed · device-verified (2c, 2b)** | Typed `NO_MODEL`/`LOAD_FAILED`/loading states; the no-model chip reads «لا يوجد نموذج · غير محمّل» (not "loading"); failure card carries one CTA «فتح المكتبة» that opens Library → النماذج with visible «تنزيل» buttons on the curated cards. Device: `g1-fresh2/dumps/chat-nomodel.xml`; Library dump `runs/g1-p07/lead-tap-2.xml`. |
| P0-3 | Blank-answer dead end | B + A | **fixed (code + tests); proven by unit test** | Native prompt-build failure returns a typed status; engine emits exactly one terminal chunk (`Failed(PROMPT_TOO_LONG / PROMPT_FORMAT_FAILED / GENERATION_FAILED / VISION_*)`, `Failed(NO_OUTPUT)` for ok-but-empty, else `Completed(sources, stats)`); store pre-flights question+attachments against the prompt budget and renders a typed error with «تعديل السؤال». Proof: `ChatStoreBudgetTest` “an oversized question fails the turn with a typed reason instead of a blank answer” (8,000-char prompt → exactly one failed turn with `PROMPT_TOO_LONG`, engine never invoked). Limit: pre-flight is a chars/4 estimate, not a tokenizer call. |
| P0-4 | Metered first-run download impossible | C + D | **fixed · device-verified** | Honest consent at the point of transfer; decline closes with the Wi-Fi note and no retry loop; queue-side auto-resume for `not_unmetered`. Device: `g1-fresh2/dumps/p0-4-*.xml`, `shots/P0-4-declined.png`. |
| P0-5 | Save failures swallowed | A | **fixed (code; no device forcing yet)** | Inline banner «لم تُحفظ المحادثة…» + retry + export (Markdown to Downloads, share fallback); transcript stays on screen. No dedicated unit test; forced via harness `-TrySaveFailure` only. |
| P0-6 | Silent wait + lying meter | A + B | **fixed (code + tests)** | Per-stage words, elapsed, live generation-only tok/s, rough ETA, previous-prefill hint; settled speed/tokens from `EngineStats` (native STATS). Limits: ETA rough, PREPARING collapses template/tokenize/prefill. |
| P0-7 | HF download route broken | C | **fixed · device-proven** | Root cause: staging path built from `entry.id`; HF synthetic ids embed `owner/repo` slashes → `FileNotFoundException` retried 3× → row `FAILED errorCode=network`, 0 B while the curated row was INSTALLED. Fix: sanitised staging stem, typed `DownloadHttpException`, manual redirect logging (URL/Range/UA/hop/status), real codes. Device proof: HF repo file (329 MB) queued, `.part` 89,693,426 → 113,155,314 B in 8 s; logcat `GET … resolve/main/… → 302 hop=0 → CDN → HTTP 200 length=328597408`; no FileNotFoundException. Evidence: `runs/g1-p07b/`. |
| P0-8 | Arabic promise fails at both obtainable models | D + A | **fixed (with honest limits); smoke test pending device** | Catalogue order 1.5B → 0.5B for ≥6 GB; sub-1B models labelled LIMITED (`core/models/ModelQuality`) with the library label «نموذج صغير — جودة العربية محدودة»; onboard smoke test after install; Arabic-first rule in `app.json`; chat-side mismatch notice + regenerate-in-Arabic. Device: label and «النموذج الموصى به» verified in `g1-fresh2`. Limits: mismatch detection is a conservative script heuristic; the nudge is not enforcement; smoke test requires an installed model. |

## 3. Wave 1 — P1s pulled forward into the first build

| ID | Defect | Owner | Status | Evidence |
|---|---|---|---|---|
| P1-01 | HF repo header breaks | C | **fixed** (F completed back-glyph/title pinning in Wave 2) | Title is the repo name, full id stays in the card; `PageScaffold` back glyph top-pinned, title capped at 2 lines. |
| P1-02 | Gated token lost on queue path | C | **fixed** | Token memory-only on the queued row → port → transport; Authorization only to the host it was typed for. |
| P1-03 | "Enter a token" with no field | C | **fixed** | Gated/401/403 probe renders the token card; saving re-runs the probe. |
| P1-04 | "Waiting for Wi-Fi" never resumes | C | **fixed (queue path)** | `registerDefaultNetworkCallback` → `bridge.onNetworkAvailable()` requeues `not_unmetered` failures. Onboarding downloads via `ModelDownloader` directly and has no queue row; its honest one-tap retry stays (deliberate deferral, §6). |
| P1-05 | Auto-scroll yank | A | **fixed** | Follow only at bottom; «أحدث الردود / Latest answers» pill resumes following. |
| P1-09 | Stopped answer looks finished | A | **fixed (marker not persisted)** | «توقّفت الإجابة هنا، فهي غير مكتملة.» + Continue/Retry; copy/regenerate hidden; partial persists as a normal turn so the marker is gone after reopen (no schema change allowed). |
| P1-17 | Response-language setting | B + E | **fixed end-to-end** | `ResponseLanguage` in `Contracts.kt` (AUTO = today's bytes), storage + «لغة الرد» UI (Wave 1), prompt consumption in `ModelControl.kt` (new `ResponseLanguagePrompt`, one last line appended, idempotent; `resolveSystemPrompt(..., responseLanguage)`) wired through `AppModelControlService.resolvedPrompt`; `ModelControlTest` 20/20. Device check queued. |
| P1-18 | Public privacy claims | E | **fixed** | About/privacy strings name the three user-started requests + on-device network log; store listing AR+EN, Play data-safety, PRIVACY.md, both READMEs, website content, store/README corrected (incl. the old demo-engine install line). |
| P1-19 | No live region | F + A | **fixed** | `core/design/Accessibility.kt`: `statusLiveRegion()` on status pills; stream announced at transitions + every 20 s, never per token; voice failure strips announce once; call sites covered (A verified chat, D onboarding). |
| P1-20 | Composer/search unnamed | F + A | **fixed** | `ChatComposer(fieldDescription)` always sets a description; history search field named. |
| P1-21 | Contrast 4.39:1 | F | **fixed** | Default-pack `onSurfaceVariant` 4.39→5.04 on `surfaceContainerHigh`, outline 2.82→3.65; contrast gate extended; all 5 packs × light/dark pass; store brand token synced. |
| P1-22 | Uncapped font scale | F + A | **fixed** | `MAX_EFFECTIVE_SCALE = 2.0`; all remaining shared single-line rows truncate instead of clip; history title/preview wrap to two lines at 200 %. |

## 4. Wave 2 — the remaining P1s and the a11y batch

All in the same G2 build. Tests: `feature:chat` 85/85 (new `AnswerTextTest` 7, `ChatStoreRecoveryTest` 5), `core:models` 22/22 queue tests, `app` `DownloadBridgeTest` 26/26, `core:runtime` `ModelControlTest` 20/20, `core:design` `BidiIsolationTest`.

| ID | Defect | Owner | Status | What changed |
|---|---|---|---|---|
| P1-06 | Copy sends raw Markdown | A | **fixed** | Copy uses `renderedAnswerText()` (rendered through the renderer's own parser). |
| P1-07 | No selection/share | A | **fixed (code + tests); device tap opened the share chooser but the harness lost the screen** | Settled answers in `SelectionContainer`; 48 dp share action routed through `ConversationFiles.share` with the rendered body (`text/plain`). |
| P1-08 | Regenerate destroys the answer | A | **fixed** | Snapshot of the replaced answer + «استعادة الجواب السابق» while undo is possible; cleared on success/send. |
| P1-10 | Citations not traceable | A | **fixed live, partial on reload** | `[n]` markers in first-mention order, own label for retrieved-not-cited sources, page label hidden for page-less formats. Numbers are not persisted by the app-layer serializer, so reloaded turns fall back to text-derived numbering. |
| P1-11 | Truncation invisible | A | **fixed live, partial on reload** | `truncated` derived from `EngineStats` at the token ceiling → notice + continue; attachment-prefix truncation noticed before send and on sent chips. Flag not persisted. |
| P1-12 | Interrupted turn lost | A | **fixed** | Restored transcript ending on a question shows an interrupted banner + retry of the saved question; clears on retry/send. |
| P1-13 | Unreadable conversation silent | A | **fixed** | Inline busy/unreadable banner with the existing delete-dialog escape + dismiss. |
| P1-14 | Consent decided from a stale snapshot | C | **fixed** | `DownloadBridge.startWithOutcome()` returns `Started(onMeteredNetwork)/MeteredNeedsConsent/Busy/NotQueued/Failed`; Library branches on the real outcome (consent dialog, busy note, started-on-Wi-Fi/mobile note). |
| P1-16 | One corrupt queue row kills the list | C | **fixed** | Tolerant per-row decode keeps readable rows, reports `corrupt_rows:N`; Library shows a restore-problem card with a clear action; on-disk schema unchanged. |
| P1-23 | No notification permission / no visible progress | C + Lead | **fixed** | `rememberLauncherForActivityResult` asks POST_NOTIFICATIONS at the first transfer, non-fatal on denial; in-app `ActiveDownloadChip` (percent, VERIFYING, unknown-size) on every Library segment, tap jumps to Downloads (curated Library tap and, after a device probe found the gap, the Hugging Face start in `HfPlugin`). |
| P1-01 (rem.) | Back glyph not pinned | F | **fixed** | `PageScaffold` header row top-aligned; back stays at the reading edge while the title wraps; title 2 lines + ellipsis. |
| P1-22 (rem.) | Narrow rows clip at 200 % | F + A | **fixed** | Every shared single-line row truncates; markdown gutters `widthIn(min)`; history title/preview 2 lines. |
| A11Y-02 | Icon buttons unnamed | F | **fixed** | Name on the clickable node (back/mic/send/stop/copy/regenerate); icons decorative. |
| A11Y-05 | Voice status not announced | F | **fixed** | Transcribing/failure strips announce once (`AnnounceOnce`) and are polite live regions; recording label live; per-second timer deliberately not. |
| A11Y-08 | Segmented inactive border 1.33:1 | F | **fixed** | `outlineVariant → outline` (3.65:1), gate-covered. |
| A11Y-09 | Copy confirmation silent | F + A | **fixed (component + call site)** | Copied confirmation is a polite live region with persistent text at the call site. |
| A11Y-11 | No headings | F | **fixed** | `ScreenTitle`, `SettingsSection`, dialog title. |
| A11Y-12 | Disabled send gives no reason | F | **fixed** | `stateDescription` + `composer_send_disabled` string. |
| A11Y-15 | Source chip fragmented | F | **fixed (component)** | `SourceChip` merged into one TalkBack stop; 24 dp target maintained. |
| RTL-01/02 | Composer and ordered markers | F | **fixed** | Composer fallback `TextDirection.Content`; ordered markers pinned LTR ("1." not ".1") plus flexible gutter. |
| I18N-03/04 | Arabic spacing / bidi isolation | F | **fixed** | `+0.3 sp` removed from 11 sp Arabic metadata; idempotent `bidiIsolated()` (FSI/PDI) with 5 unit tests, applied to model-status and source chips. |
| I18N-05 | No OS per-app language entry | Lead (from F's plan) | **fixed** | `android:localeConfig="@xml/locales_config"` + `app/src/main/res/xml/locales_config.xml` (ar, en); API 33+ only, no behaviour change below. |

## 5. Wave 3 — mechanical copy/P2 batch

Owner E (copy-claims-auditor), string resources only, 32 values in 5 files; **no source edits**:

- `app.json` leaked as «app.json» → «إعدادات التطبيق» / "App settings";
- one unloading verb («إلغاء تحميل النموذج» / "Unload model");
- «ونافذة السياق» instead of «وطلب السياق»;
- stale media promise «الصور والصوت قيد التنفيذ…» → «الوسائط غير متاحة الآن.» / "Media is unavailable right now.";
- metered unified to «بيانات الجوال» / "mobile data" (Wi-Fi kept Latin per docs/30) across 5 strings;
- media retention truth «يُحذف عند إغلاق التطبيق» (matches PRIVACY.md);
- media AR terminology «الوكيل» → «المساعد» in 7 strings;
- settings EN grammar fix.
- Also in Wave 3 (Lead): `app/src/main/assets/content/demo_chat.json` empty-state suggestion gloss was English in Arabic UI → now «ابن خلدون — العصبية في ثلاث نقاط» (glossEn kept).

Deliberately skipped: fit-verdict duplicate labels (joint app-res + feature/models edit), switch-engines/new-chat/probe jargon in feature/chat & feature/models, AR six-form plurals in feature/privacy (needs a Kotlin caller change), `privacy_not_published` (fallback never renders).

## 6. Deferred with a reason (accepted by the Lead)

| Item | Reason |
|---|---|
| Onboarding metered auto-resume (P1-04 edge) | Onboarding downloads via `ModelDownloader`, not the queue; declining already shows an honest Wi-Fi note + one-tap retry that starts immediately on Wi-Fi. An auto-resume observer risks Android 12+ FGS-from-background and consent/pause semantics for a P1 gain over a visible retry. D offered it later if asked. |
| P1-10 numbers / P1-11 flag persistence across reopen | The app-layer serializer format is frozen for this round; chips fall back to text-derived numbering and the truncation notice is live-only. |
| P0-3 hardcoded «نحو 2048» in the error copy | The pre-flight is a chars/4 estimate; the copy is a hint, not a guarantee. |
| P1-09 stopped marker after reopen | Persisting it needs a schema change; the partial is stored as a normal turn. |
| P0-8 mismatch detection | Conservative script heuristic (Arabic question, ≥20 Latin letters, <25 % Arabic, no attachments); it nudges, it does not enforce. |
| P0-5 device forcing | Harness flag only (`-TrySaveFailure`); no injected-failure test in the suite. |
| Structural items from the audit (§D: startup re-architecture, index cache/lazy model load, motion system, full a11y programme, model-quality matrix, per-message edit/delete/share targets/TTS, media/document indexing UX) | Out of scope for 1.1.1 per plan §5; each needs its own design pass. |

## 7. Verification performed

- **Build/test:** `:app:assembleLibreDebug test --offline` → BUILD SUCCESSFUL (G2); module suites green as listed in §4; string parity symmetric in every touched module (app 386/386, feature/models 128 + 1 plurals per locale, feature/chat 143/143, feature/settings 20/20, core/design 20/20).
- **Device (G1):** clean install of the 21:13 APK on `emulator-5556`; see §1–§2 evidence paths.
- **Static checks:** no shipped string promises a demo engine; no forbidden copy; parity across 7 modules.
- **Known verification gaps (named, not hidden):** G3 (§7c) closed the device holes listed in §7b (P1-07, P0-8b/c, P1-14, P1-16, P1-23a/b, P0-3); P0-8c stays PARTIAL for the duplicate-banner defect (§7c-1). Still open: P1-10/11 reload fallbacks; P0-5 forced-failure path; I18N-06/07/08/09 (privacy timestamps, number/date formats) and a11y A11Y-03/04/10/13/14/16/17/18 as audit/P2 items.

### 7b. G2 device acceptance — what was proven on emulator-5556

Run on the 21:38 APK (final Wave-2 build) with qwen2.5-0.5b-instruct-q4_k_m.gguf (491,400,032 B) installed unless noted.

| Check | Verdict | Evidence |
|---|---|---|
| P0-1 onboarding step-3 honesty | **PASS** | runs/g2-fresh/shots/P0-1-onboarding3.png |
| P0-2a/b/c empty-state CTAs (suggestions, models, RAG) | **PASS** | runs/g2-fresh/ |
| P0-4a metered-transfer consent before bytes move | **PASS** | runs/g2-fresh/ |
| P0-6a PREPARING copy («أقرأ سؤالك… … التجهيز عادة نحو 12 ث») | **PASS** | runs/g2-model*/ |
| P0-6b live token/s stats (ui=3 / engine=3.01) | **PASS** | runs/g2-model*/ |
| P0-7 HF download (302→200, length=491400032, .part bytes rising) | **PASS** | runs/g2-p07b/ |
| P0-8a model integrity check after download | **PASS** | runs/g2-fresh/ |
| P1-01 HF repo header: 2-line title, pinned back control | **PASS** | runs/g2-p07b/shots/P0-7-hf-files.png |
| P1-05 list not yanked while streaming | **PASS** | runs/g2-model*/ |
| P1-09 partial answer marked stopped, «متابعة» offered | **PASS** | runs/g2-model5/shots/P1-09-stopped.png, dumps/stopped-transcript.xml («توقّفت الإجابة هنا، فهي غير مكتملة.» + «متابعة») |
| P1-17 «لغة الرد» door in Settings → اللغة | **PASS** | runs/g2-model4/shots/P1-17-settings.png (value «تلقائي — لغة رسالتك») |
| P1-18 sentence-level RTL heuristics | **PARTIAL** | needs human sign-off; see §6 |
| P0-3 oversized prompt → typed error + «تعديل السؤال» | **PASS (unit test; no device shot)** | `ChatStoreBudgetTest` (7/7 green, 23:14): an 8,000-char prompt produces one typed `PROMPT_TOO_LONG` failure and the engine is never called; on the emulator, adb `input text` (even 8 chunked commits = 6,400 chars typed) left only ~0.9–1.5 KB in the field, so the pre-flight could not be reached from adb; a human paste remains the G3 check |
| P1-07 share/export of a settled answer | **NOT DEVICE-PROVEN** | the share tap did open the chooser, but the emulator then fell to the launcher and the run lost the screen (runs/g2-model5/); code + tests cover; recheck on G3 |
| P0-8b/c post-install smoke test / mismatch notice | **NOT DEVICE-PROVEN** | needs an onboarding reset; planned for G3 |
| P1-14 metered consent at transfer start | **NOT DEVICE-PROVEN** | unit tests only; needs mobile-data toggling |
| P1-16 restore card for a corrupt download queue | **NOT DEVICE-PROVEN** | unit tests only |
| P1-23a/b HF POST_NOTIFICATIONS prompt + active-download chip | **PENDING final APK** | the delta landed after the 21:38 APK; static + dex verification only (classes15.dex) |
| 28M `arabic-char-chat-28m-q8_0-guard.gguf` (hourglass runtime): Library → model page → chat → stop | **PASS (model limits documented)** | `docs/37` §3.1; `build/ux-audit/fix-verify/hg-instrumentation.log`, `hg-model-page.png`, `hg-streaming.xml`, `hg-stop-ui2.png` |

**Emulator state note (honest):** after the share/IME run, emulator-5556 was left with mInputShown=true / mIsInputViewShown=false (a stuck invisible IME) and the chat composer drawn partly behind the 3-button navigation bar while the Shell tab bar fell off-screen. That is an emulator IME/layout state, not a change traced to this wave; however the composer/nav-bar edge is a real keyboard-adjacent surface, so it is carried into G3 to check on a normal keyboard rather than dismissed.

**G3 resolution of that note:** the composer/nav-bar edge was re-checked at rest and with ADBKeyboard in G3 (§7c, composer row) — both clean; the stuck invisible IME reproduces on this image (`mInputShown=true`, `mIsInputViewShown=false`, LatinIME `NO_SURFACE`) and is attributed to the broken emulator keyboard, not to an app layout regression.

### 7c. G3 clean-install acceptance journey — signed 1.1.1 release (versionCode 15)

Clean install of `app-libre-release.apk` (146,214,081 B, SHA-256 `E0D608524E2086F733F0EBADCA392C450B2A33818DF4C92EA069EE191EE044CF`, apksigner-verified, R8-minified) on `emulator-5556` (API 36, 1080x2400 @420 dpi, 3-button navigation); the model used was `LFM2.5-350M-Instruct-Q4_K_M.gguf` (229 MB) from the in-app catalogue, Wi-Fi on. Evidence root `build/ux-audit/fix-verify/runs/g3-final/`; scripts `g3-p19…g3-p34-*.ps1`. P1-16 needs a debuggable build, so that one leg ran on the `libreDebug` APK of the same version (15 / 1.1.1) and the same source tree, after the release legs were finished.

| Journey leg / recheck | Verdict | What was observed (evidence) |
|---|---|---|
| Onboarding (3 pages: privacy → interface language → model) | **PASS** | «خصوصيتك أولًا» (no account/cloud/telemetry claims), «لغة الواجهة», «اختر نموذجك» with the real prerequisite; later path «لاحقًا — سأحتاج نموذجًا أولًا» explicit. The earlier «CTA clipped by the nav bar» finding was **withdrawn on the 28 Nov recheck** — the CTA is fully visible on first paint; the original dump had been captured before layout (see §7c-1 and [docs/40](40-issue-backlog-by-tier.md) §1.2). `p7-*` shots/dumps; `p35-onb3.png` |
| Model download + post-install smoke test (P0-8a/b) | **PASS** | Catalogue → «تنزيل» → progress → installed; the smoke test ran and STATS read `prompt_tokens=137 prefill_ms=4901 ttft_ms=4902 generated=30 tok_s=6.11 peak_rss_mb=442.6`. `p8-*`, `p0-8b-*` |
| First answer | **PASS** | Streaming text settles; copy / regenerate / share / report actions present; meter «197 / 1536 رمز تقديري» and «≈ 6.2 رمز/ث». `p10-*` |
| Stop mid-stream (P1-08/09) | **PASS** | Partial answer kept, marker «توقّفت الإجابة هنا، فهي غير مكتملة.», actions «متابعة» / «إعادة المحاولة» / «استعادة الإجابة السابقة». `p11-*` |
| Regenerate | **PASS** | PREPARING «أقرأ سؤالك… 3 ث / التجهيز عادة نحو 5 ث» → new answer settles; the previous answer is restorable. `p12-*` |
| Chat history | **PASS** | Drawer lists both conversations with previews and «4 رسالة»; reopening loads transcript and meter; the top bar deliberately shows the wordmark, not a conversation title, and the «محادثة جديدة» text in that dump is the new-chat icon's accessibility label (corrected 28 Nov — [docs/40](40-issue-backlog-by-tier.md) §1.4). `p13-*` |
| Settings language (P1-17) | **PASS** | «اللغة» shows العربية; choosing English reloads the whole UI into English (Settings / Sections / Appearance / Language / Answer language) and persists across `am force-stop` + relaunch (English chat home); choosing العربية restores the Arabic UI. `p34-settings-en.png`, `p34-relaunch-en.png`, `p34-back-ar.png` + dumps |
| Privacy screen (P1-18) | **PASS** | «وضع عدم الاتصال فقط», «سجل الشبكة 1 طلب», «بلاغات 0», سياسة الخصوصية / الإفصاح الأمني, honest network note. `p18-*` |
| P1-07 share of a settled answer | **PASS** | Share sheet with a "Sharing text" preview and Copy text / Sihga / Bluetooth / Messaging targets. `p19-*` |
| P0-8c response-language mismatch notice | **PARTIAL** | An English-request question answered in English produced «يبدو أن الرد جاء بلغة مختلفة عن سؤالك.» + «أعد التوليد بالعربية»; tapping the newest banner regenerated in Arabic and cleared that banner — but the banner renders under **every** finished answer because the check sits inside the per-item loop (`feature/chat/src/main/java/app/sirrak/feature/chat/ChatScreen.kt:455`). Defect §7c-1. `p19e-*` |
| P1-14 metered consent at transfer start | **PASS** | Mobile data on: Qwen2.5 0.5B «تنزيل» → fit dialog «يعمل بصعوبة على هذا الجهاز» → «نزّل مع العلم» → metered «تنزيل على بيانات الجوال؟ / حجم الملف 491 MB…» → «انتظر Wi-Fi» → row QUEUED «في الانتظار…», no bytes moved. Allow branch on SmolVLM 500M: «نزّل على أي حال» → chip «قيد التنزيل: SmolVLM 500M Instruct · 2%», row «2% · 9 MB من 437 MB», notification «SmolVLM 500M Instruct · 4%»; then pause → cancel → remove; Wi-Fi restored. `p19e-*`, `p19l-*` |
| P1-23a notification permission + channel | **PASS (permission + channel; the runtime dialog itself was not captured)** | `POST_NOTIFICATIONS` = ALLOW and channel `model_downloads` present (importance 2) on the clean install; first download posted a notification through it (see P1-23b row). dumpsys notification dumps |
| P1-23b active-download chip + notification | **PASS** | Chip «قيد التنزيل: Qwen2.5 0.5B Instruct · 16%», row 81/491 MB, notification «Qwen2.5 0.5B Instruct · 56%»; an interrupted ACTIVE row came back as «متوقف مؤقتًا 85% · 418 MB من 491 MB» with «متابعة»/«إلغاء»; cancel → «أُلغي» + «إعادة المحاولة»/«إزالة»; row removed. `p19l-*`, `p21-*` |
| P0-3 oversized prompt → typed error | **PASS (on device: 8 000-char paste via ADBKeyboard)** | Typed failure «السؤال أو المرفق أطول من نافذة سياق هذا النموذج (نحو 2048 رمزًا)…» + «تعديل السؤال» / «إعادة المحاولة»; meter «2166 / 1536» and notice «المحادثة أطول من نافذة السياق؛ أقدم الرسائل لا تُرسل.»; the poisoned conversation then required a new chat. `p22-*` |
| P1-16 corrupt download queue restore (debug build) | **PASS** | Wrote `files/download_queue.json` = 2 valid FAILED rows + 1 row with `"sizeBytes":"oops"`; relaunch → card «تعذّر استعادة بعض سجلات التنزيل من القائمة. الملفات المحفوظة على الجهاز لم تتأثر.» + «مسح القائمة»; the two readable rows restored with mapped reasons («تعذّر التنزيل: الملف غير موجود على الخادم…», «تعذّر التنزيل: الملف تالف (بصمة SHA-256 مختلفة).») and the unreadable row skipped; «مسح القائمة» → card and rows gone, file rewritten to `{"schemaVersion":1,"tasks":[]}`, empty state «لا تنزيلات جارية.»; relaunch → no card. `p32-empty.png`, `p32-corrupt.png`, `p33-cleared.png`, `p33-relaunch.png` + dumps |
| Composer / 3-button nav-bar edge (carried from §7b) | **PASS at rest; keyboard-open state unresolvable** | Rest: composer hint 1916–1985, «إرسال» 1893–2019, tab labels 2187–2235, nav bar 2274+ — composer and shell bar fully visible. With ADBKeyboard shown the layout is unchanged. The LatinIME-open state cannot be judged on this image: `Requested w=1080 h=2272`, `mViewVisibility=0x8`, `mDrawState=NO_SURFACE` although `mInputShown=true` — the keyboard never paints and the app bottom is clipped by the emulator IME, not by the app (§7c-2). `p20-chat.png`, `p23-start.png`, `p27-adbkb.png` |

**7c-1 Findings (verdict-relevant).**
1. **Mismatch banner duplicates under older answers** — `ChatScreen.kt:455` evaluates the global `store.answerLanguageMismatch()` inside the per-item loop, so once the newest answer mismatched, every finished answer above it shows the banner too. Real minor defect; not fixed here because a fix would invalidate the signed candidate — recommend 1.1.2 or 1.2.0. This is why P0-8c is PARTIAL.
2. ~~Onboarding step-3 CTA clipped by the nav bar on first paint~~ — **withdrawn on the 28 Nov recheck.** A fresh install shows the full step-3 column with the CTA far above the nav bar (CTA bounds `[368,1788][713,1843]` vs nav bar from 2274); the original `uiautomator` dump had been read before layout. See [docs/40](40-issue-backlog-by-tier.md) §1.2.
3. ~~Reopened conversation header shows «محادثة جديدة»~~ — **withdrawn on the 28 Nov recheck; not a defect.** The string is the new-chat `IconButton`'s `content-desc`, not visible text; the chat top bar has no title by design, and history rows already show the title derived from the first question (`ChatHistory.kt:297`). See [docs/40](40-issue-backlog-by-tier.md) §1.4.
4. **Download-fit verdict varies with live free RAM** — the same Qwen2.5 0.5B entry showed TIGHT then WONT_RUN across runs; by design (a live probe) but confusing; worth a note in the plan docs.
5. **English UI keeps the Arabic hero questions** (with English glosses) — acceptable for an Arabic-first assistant; recorded so it is not read as a localization bug.

**7c-2 Honest limits of this pass.** Automation drove the emulator with `adb input` + ADBKeyboard, not human hands; the x86_64 SwiftShader emulator (≈5 s GPU frames, 90–97 % janky) is not a speed reference for phones; LFM2.5 350M Arabic quality is poor, as its LIMITED label says (Qwen2.5 1.5B remains the real-use recommendation); the mismatch heuristic is a conservative script check (<25 % Arabic, >=20 Latin, no attachments); the P0-3 pre-flight is a chars/4 estimate with a «نحو 2048» hint, not a tokenizer call; citation numbering is live-only; the stopped marker is not persisted. One TIGHT-fit dialog became untouchable once (all taps no-op, only force-stop cleared it) — not reproduced, needs a real device. Transient blank cream screens after IME interaction (twice) were SwiftShader frames with the app alive and no ANR. The LatinIME keyboard is broken on this emulator image (composer row above). **Two later corrections (28 Nov):** the onboarding-CTA and «محادثة جديدة» findings from this pass were artefacts of a pre-layout `uiautomator` dump, not app defects — recheck evidence and the durable tiered backlog are in [docs/40](40-issue-backlog-by-tier.md) §1.2/§1.4 and §6 (N2).

## 8. Diff accounting

Against HEAD `5ff987d`: **81 tracked files modified** (+3,574 / −549 lines) and **12 new files** (`docs/35`, `docs/36`, `locales_config.xml`, `core/design/Accessibility.kt`, `core/design/BidiIsolationTest.kt`, `core/models/ModelQuality.kt` + its test, `core/models/DownloadReasonsTest.kt`, `feature/chat/AnswerText.kt` + 2 tests, `app/src/androidTest/.../HourglassDeviceTest.kt`). Of the 80, two changed after the G2 count: `HfPlugin.kt` (P1-23 HF permission) and `ChatStoreBudgetTest.kt` (P0-3 device-substitute test); `LlamaCppEngine.kt` now also carries the `EngineStats.stopped` wiring from P1-09. The hourglass runtime and the `ModelFit` entry are committed in `5ff987d` and are **not** part of this diff; `docs/37` is committed too and now carries the independent re-run in its §3.1, which is why it is one of the 81. Generated artefacts regenerated and in the diff: `store/graphics/*`, `website/dist/*`. `ChatStoreBudgetTest` has 7 cases, green. No new dependencies, no SDK bumps, no commits by the agents. Taken later and outside this UX scope: the backup integration added `docs/38`, `docs/39` and `docs/research/nawa-step-zero/` (50 files, 4,037,695 B) — see [docs/38](38-backup-integration.md).

## 9. Next (documented, not done)

1. ~~**G3** — clean-install final journey~~ **CLOSED (28 Nov 2026)** — the signed 1.1.1 release (versionCode 15) passed onboarding → model download/smoke → first answer → stop → regenerate → history → settings language → privacy on `emulator-5556`, and the named rechecks (P1-07, P0-8b/c, P1-14, P1-16, P1-23a/b, P0-3) were run on device; full table in §7c. Remaining from that pass: the duplicate-banner fix (§7c-1 item 1, targeted 1.1.2/1.2.0). The 28 Nov Tier-A recheck kept A1/A3/A5 and withdrew A2/A4; the durable backlog is [docs/40](40-issue-backlog-by-tier.md), with the solution council in [docs/41](41-tier-a-solutions-council.md).
2. **Release decision** — the archived release signing material was restored and proven with a signed, minified 1.1.0 release build installed on emulator-5556, which also closes the R8 gap in `docs/37` §8 ([docs/38](38-backup-integration.md) §4). **Version decided by the founder on 2026-11-26:** 1.1.1 for this UX-fix round (next `versionCode` 15), 1.2.0 when the 28M hourglass feature ships (`docs/37` §5.5). Done for this round: the version bump (`versionCode 15` / `versionName "1.1.1"`), the `CHANGELOG.md` `[1.1.1]` entry, and the signed minified release APK (`app/build/outputs/apk/libre/release/app-libre-release.apk`, 146,214,081 B, SHA-256 `E0D608524E2086F733F0EBADCA392C450B2A33818DF4C92EA069EE191EE044CF`, `mapping.txt` 54,383,712 B) that G3 accepted. Still the founder's: whether the new `HourglassDeviceTest.kt` stays in the release diff (it skips without the model), and the commit/release act itself. No commits by the agents.
3. **28M model follow-ups** — emulator re-check is done (`docs/37` §3.1); still open: arm64 phone smoke, minified release build, play flavour on a device, and the optional curated-catalogue entry (`docs/37` §5.6, needs the real-phone fit check first).
4. **Remaining audit items** — §6 deferred table and the untouched P2/P3 list (audit §2.4); each needs its own pass.

### 9.1 Tier A follow-up (1.1.2) — CLOSED (28 Nov 2026)

Approved Tier A items shipped in **1.1.2 (versionCode 16)**: A1 gates the mismatch notice to the newest answer and announces it as a live region; A3(a) the TIGHT dialog names download size and run-time memory, and the won't-run reason names needed vs available memory with the smaller-model suggestion; A3(b) freshness caption; A3(c) catalogue-card footprint line; A5 Arabic deck caption (AR/EN). The B1 verification add-on is test-only.

Evidence: `:feature:chat:testDebugUnitTest` green (new A1 mismatch test; new `ChatStoreSaveFailureTest` proving banner + retry + export against a write-refusing fake library); `:app:assembleLibreDebug :app:assembleLibreRelease` BUILD SUCCESSFUL; signed release **16 / 1.1.2** installed on emulator-5556 (badging verified, label سِرِّك), 146,215,949 B, SHA-256 `B45E210C6F73097CE831A9F5222EC484996B348CA1B15AC925169067A5738D23`. Device captures in `build/ux-audit/fix-verify/runs/m1-112/`: A5 caption AR «أسئلة عربية جاهزة؛ الإجابة تتبع لغة سؤالك.» and EN "Arabic starter questions — the answer follows your question's language."; A3 card "Download 1.12 GB · needs about 1421 MB", "Won't run … about 889 MB available now. Try a smaller model.", freshness line.

Honest gaps: the TIGHT dialog was not reachable at this emulator capacity (the visible verdicts were won't-run/unknown), so its new string is reviewed but not device-captured; the B1 chmod write-fault leg is covered by the fake-library test only on this image; the EN pass needed the in-app language picker because `cmd locale` did not apply to this build. P0-8c's duplicate-banner leg is closed by A1.