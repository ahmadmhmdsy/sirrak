# 40 — Issue backlog by tier (after 1.1.1 / G3)

**Date:** 28 Nov 2026 · **Status:** durable record of the tiered backlog agreed after the G3 clean-install acceptance pass · **Owner:** Lead (with the founder deciding priority per tier)

This is the single place where the open issues from the 1.1.x UX work are kept, grouped by how much they hurt a real user and by where they can safely land. It does **not** reopen the signed 1.1.1 candidate: every item here is scheduled for **1.1.2** (UX-only fixes) or **1.2.0** (the 28M hourglass feature, [docs/37](37-arabic-char-chat-28m.md)), unless marked otherwise. Nothing in the 1.1.1 release APK changed after G3.

**Tier key**

| Tier | Meaning | Release target |
|---|---|---|
| **A** | A defect a user can see in the shipped 1.1.1 build; the product promise is slightly broken. | 1.1.2 |
| **B** | A known gap we consciously deferred (schema frozen, fault path not testable, or needing a real device). | 1.1.2 where test-only, otherwise 1.2.0 |
| **C** | Structural / performance / IA / copy / a11y long tail from the audit; each needs a design pass. | 1.2.0+ |
| **D** | Model and milestone work (28M ship, phone validation, model guidance). | 1.2.0 |
| **E** | Verification gaps — things not yet proven on the right device/condition. | closes with the matching A/B/C/D item |
| **N** | Not an app bug — emulator/tooling artefacts. Kept so they are not re-filed as defects. | — |

**Sources consolidated here:** [docs/36](36-ux-audit-1.1.0-fix-record.md) §7c (G3 findings), [docs/33](33-ux-audit-1.1.0.md) §2.3 (P2/P3 long tail) and §3.2 (deferrals), [docs/35](35-ux-audit-1.1.0-fix-plan.md) §5–§6 (accepted deferrals), [docs/37](37-arabic-char-chat-28m.md) §5.5–§5.6 and §8, [docs/38](38-backup-integration.md), [docs/39](39-nawa-step-zero-research-archive.md).

## 1. Tier A — visible defects in 1.1.1 (rechecked on 28 Nov 2026)

Tier A was re-examined on `emulator-5556` with the debug build of the same version (15 / 1.1.1) and against the G3 release-build evidence. **Two of the five reported items did not survive the recheck** — they were artefacts of how the evidence was captured, not layout bugs. That correction is part of the record; details under each row.

| ID | Issue | Recheck verdict | Where it lives | Target |
|---|---|---|---|---|
| **A1** | Response-language mismatch notice renders under **every** finished answer instead of only the one it acts on | **CONFIRMED** (dump shows 2 banners for 2 answers; code sits inside the per-item loop) | `feature/chat/src/main/java/app/sirrak/feature/chat/ChatScreen.kt:455`; store getter `ChatStore.kt:739` | 1.1.2 |
| **A2** | Onboarding step-3 bottom CTA clipped by the 3-button navigation bar on first paint | **WITHDRAWN — not reproduced** (fresh install, both old and new evidence show the CTA fully above the nav bar) | `feature/models/.../OnboardingScreen.kt` footer | none (optional polish) |
| **A3** | Download-fit wording mixes the **download size** with the **RAM footprint**, and the verdict flips with live free RAM | **CONFIRMED (read-only)** — card says 491 MB; TIGHT dialog says «نحو 792 ميغابايت»; WONT\_RUN line gives no numbers; the same Qwen2.5 0.5B entry read RUNS today, TIGHT in G3, WONT\_RUN in an earlier run | `core/models/.../ModelFit.kt` (totalBytes, `DEFAULT_OVERHEAD_BYTES = 300 MB`, `DEFAULT_TIGHT_FRACTION = 0.9`, live `usableRamMb`); `app/.../LibraryScreen.kt:406-431` (TIGHT dialog), `774-781`/`1011-1018` (WONT\_RUN reason); `app/src/main/res/values/strings.xml:307` (`library_fit_ram_reason`) and `316-318` (TIGHT body) | 1.1.2 (copy) / 1.2.0 (behaviour) |
| **A4** | Reopened conversation header still reads «محادثة جديدة» — no auto-title | **WITHDRAWN — not a bug.** That string in the dumps is the new-chat icon's accessibility label (`content-desc`, bounds `[54,166][180,292]`). The chat top bar has **no** title by design (wordmark + model chip); history rows already show the derived title: `summary.title ?: summary.derivedTitle ?: fallbackTitle` (`ChatHistory.kt:297`), with `derivedTitle` taken from the first user question (`FileConversationLibrary.kt:346`) | — | none |
| **A5** | English UI keeps the Arabic hero questions (with English glosses) | **CONFIRMED as designed but unlabelled** — English UI shows «Try asking» + four Arabic prompts with English glosses; only the gloss is localized (`AssetContentRepository.suggestions()` keeps `prompt` Arabic; `app/src/main/assets/content/demo_chat.json` carries `glossAr`/`glossEn`) | `asset content/demo_chat.json`, `AssetContentRepository.kt:76-82` | 1.1.2 (copy/label) |

### 1.1 A1 — duplicate mismatch notice

`ChatScreen.kt:455` evaluates `store.answerLanguageMismatch()` **inside** `items(store.items)`, so the flag — which is computed from the *last* assistant turn in `ChatStore.kt:739` and whose action `regenerateInArabic()` also targets the *last* turn (`ChatStore.kt:756`) — is painted under every finished answer. G3 evidence `build/ux-audit/fix-verify/runs/g3-final/dumps/p16-pre.xml` (also `p15c-relaunched.xml`): two copies of «يبدو أن الرد جاء بلغة مختلفة عن سؤالك.» at `[565,628]` and `[565,1424]`, each with «أعد التوليد بالعربية». One answer mismatched; two notices appeared. This is why **P0-8c is PARTIAL** in [docs/36](36-ux-audit-1.1.0-fix-record.md) §7c.

Fix direction (council ruling in [docs/41](41-tier-a-solutions-council.md)): gate the block on the newest item (or hoist it once below the list), keep the action next to the answer it regenerates, and add a regression test for “two answers, newest mismatched → exactly one notice”.

### 1.2 A2 — withdrawn: onboarding CTA was never clipped

Fresh-install recheck on 28 Nov (new evidence `runs/g3-final/shots/p35-onb3.png`, 1080×2400, 3-button nav, API 36): after `pm clear app.sirrak` the step-3 page shows the whole column — step counter, device card (2.47 GB RAM / 5.30 GB free), recommended LFM2.5 350M card, full-width «تنزيل النموذج الموصى به» button and the «رجوع» / «لاحقًا — سأحتاج نموذجًا أولًا» row — with the CTA well above the navigation bar. The same is true of the original G3 capture `runs/g3-final/shots/onb-page3.png` (CTA text bounds `[368,1788][713,1843]`, secondary row `[95,1914][479,1969]`, nav bar starts at 2274).

**Why the false finding happened:** the `uiautomator dump` taken immediately after the page transition captured a pre-layout tree — it contained only the step counter, title and device card, so the CTA looked absent/offscreen. The screenshot taken a moment later shows the full page. This is a tooling limitation (see N2), not an app defect. The page is scrollable by design; leaving the footer where it is requires no change. A sticky footer remains an optional polish should a smaller screen or a larger font ever push the CTA below the fold — not part of 1.1.2.

### 1.3 A3 — two sizes, one number, and a verdict that moves

The model row for Qwen2.5 0.5B shows «0.5B · Q4_K_M · **491 MB**» (the download size) and a fit chip. Tapping download when the device is judged tight opens «يعمل بصعوبة على هذا الجهاز» / «يحتاج النموذج **مع السياق الافتراضي نحو 792 ميغابايت**؛ قد يوقفه النظام أثناء المحادثة. هل تريد التنزيل؟» (G3 dump `p19e-after-0.xml`). The 792 MB is `ModelFootprint.totalBytes` — file + KV cache + a **300 MB** fixed overhead (`ModelFit.DEFAULT_OVERHEAD_BYTES`) — while 491 MB is the file alone. Both are true, but nothing on screen labels which is which.

The chip itself is **live**: `usableRamMb = availableRamMb − 2 × memoryThresholdMb` is sampled from the device each time the fit is computed, and the tight band is `0.9 × usable`. On the same emulator the same entry read **RUNS («يعمل»)** on 28 Nov, **TIGHT** in G3, and **WONT\_RUN** in an earlier run. The row's WONT\_RUN subtitle («الذاكرة المتاحة أقل من حاجة النموذج.») names neither number, so a user comparing 491 MB with a refusal cannot tell whether it is about storage or RAM.

Fix directions (council in docs/41): label the two numbers in copy (download vs runtime memory) everywhere the fit verdict is explained; optionally put a compact «التنزيل … · التشغيل …» line on the card; and either snapshot the verdict per screen/session or keep it live but say so («الحالة محسوبة الآن»). The 300 MB overhead is itself a deliberate conservative estimate and should be labelled as such if it is ever shown as a number.

### 1.4 A4 — withdrawn: the header was misread

The string «محادثة جديدة» appears in the G3 history-leg dump only as `content-desc` of the top-bar new-chat `IconButton` (bounds `[54,166][180,292]`, class `android.view.View`) — an accessibility label, not visible text. The chat top bar intentionally shows the wordmark «سِرِّك» and the engine chip, not a conversation title. The conversation library is where titles live, and their fallback chain is already correct: explicit title → derived title from the first question → «المحادثة» fallback (`ChatHistory.kt:297`, `Conversations.kt:106` `ConversationTitles.derive/display`, used by export too). No auto-title work is needed.

### 1.5 A5 — Arabic prompts in the English UI

English UI, empty chat (`runs/g3-final/shots/p34-relaunch-en.png`): «Try asking» followed by four Arabic questions («ما الفرق بين القياس والاستنباط في أصول الفقه؟», «رتّب لي خطة قراءة أسبوعية لكتاب «الموافقات»» …), each with an English gloss («Two ways of deriving a ruling, in one answer»). This is the Arabic-first sample deck, and only the gloss is localized on purpose. It reads as an unfinished translation to an English-speaking user, although it is consistent with the product promise.

Options (council in docs/41): keep the Arabic prompts and label them («أسئلة عربية جاهزة · Arabic starter questions»), add English prompt variants for the English UI, or leave as-is with a one-line note. The first is the smallest honest change; the second weakens the Arabic-first demo and risks answers being generated in English.

## 2. Tier B — known gaps, consciously deferred

| ID | Item | Why it is not in 1.1.1 | What closes it | Target |
|---|---|---|---|---|
| **B1** | P0-5 save-failure path (conversation dir unwritable) is exercised only by the harness flag `-TrySaveFailure`; no injected-failure test in the suite | The warning/retry/export UI exists, but a device fault-injection was not part of the frozen round | Emulator fault test that makes the conversations dir unwritable, then screenshots of the non-blocking warning, retry and export; add a suite test if a seam exists | 1.1.2 (test-only) |
| **B2** | P1-10 citation numbers and P1-11 truncation flag fall back to text-derived values after reopening a conversation | The app-layer serializer format is frozen for 1.1.1 ([docs/36](36-ux-audit-1.1.0-fix-record.md) §6) | Conversation schema v2 with migration; persist citation anchors and the truncated flag; tests for old and new files | 1.2.0 |
| **B3** | P1-09 stopped-answer marker is not persisted — a stopped partial is stored as a normal turn and reopens without «توقّفت الإجابة هنا…» | Needs a schema field; same freeze as B2 | Fold into the B2 schema change (one migration, one test set) | 1.2.0 |
| **B4** | P1-04 remainder: onboarding download does not auto-resume after connectivity returns (it uses `ModelDownloader`, not the queue; declining already shows an honest Wi-Fi note + one-tap retry) | Risk of Android 12+ foreground-service/consent edge cases for a P1 gain over a visible retry ([docs/36](36-ux-audit-1.1.0-fix-record.md) §6) | Decide observer vs. leave-it; if pursued, reuse the queue's consent rules and test both “started on mobile, Wi-Fi returns” and “started denied, Wi-Fi returns” | 1.2.0 |
| **B5** | Download/state honesty long tail: the P2 batch from [docs/33](33-ux-audit-1.1.0.md) §2.3 (stale ACTIVE rows after process death, percent-vs-bytes inconsistencies, retry copy, estimated-vs-actual sizes) | Each item is small but the batch needs its own design/review pass; the round was closed on P0/P1 | Grouped pass with one device script; fix in one PR-sized change; see also the download honesty list in docs/33 | 1.2.0 |
| **B6** | TIGHT-fit dialog became untouchable once (all taps no-op; only force-stop cleared it); two transient blank cream windows after IME interaction | Not reproducible on the same build; observed on the broken LatinIME image, so it may be environment — but it cannot be dismissed without a real device | Reproduce on an arm64 phone with a normal keyboard; if it reproduces, audit the Compose dialog window/IME flags and add a UI test | 1.2.0 (blocked on hardware) |

**Tier B recheck (28 Nov) and council:** [docs/42](42-tier-b-solutions-council.md). State found on recheck:

- **B1** — the banner/retry/export path is real but there is no test seam left: the -TrySaveFailure harness flag no longer exists in code. Feasible without product change: a fake-library unit test plus a fault-injected device leg on a debug build.
- **B2/B3** — one lossy mapping, two symptoms. The transcript format already versions itself and ignores unknown keys (`ignoreUnknownKeys`), so **additive optional fields need no migration**; the backlog's "schema v2 with migration" overstated the work. Fix both in one change (stopped/truncated flags, citation numbers, retrieved label).
- **B4** — confirmed: onboarding uses ModelDownloader directly and is the only download path without network auto-resume. Small fix = lifecycle-gated retry in the downloader; structural fix = unify onboarding onto the queue (deferred to an architecture batch).
- **B5** — two audit items are **already fixed in 1.1.0**: rejection codes are localized (`downloadReasonLabel`), and a completed download no longer vanishes (ModelAdoptionCoordinator + adoption banner). Five real items remain: verifying row has no cancel; unknown size prints 0 %; process-death repair shows as a plain pause; engine load failure hides its reason code; blocked fit verdict is a dead end. All small, one device script.
- **B6** — unproven; the ghost was seen on the image with the known-broken IME. Reproduce on the arm64 phone first; cheap back-press/test hardening now; no modal redesign before reproduction.

## 3. Tier C — structural, performance, IA, copy, accessibility

All items below are counted and described in [docs/33](33-ux-audit-1.1.0.md) §2.3; they were deferred as a group by [docs/35](35-ux-audit-1.1.0-fix-plan.md) §5 and [docs/36](36-ux-audit-1.1.0-fix-record.md) §6. They are real but need their own design passes, so they are not candidate material for 1.1.2.

**Status (28 Nov):** rechecked at HEAD and ruled in [docs/43](43-tier-c-solutions-council.md). Roughly a third of the list is already fixed or stale — the ruling tables in §1 of that document name each one. The surviving work is grouped into units C1-O1 (startup quick wins), C3-O1 (cheap interaction/IA), C5-O1 (copy system), C6-O1 (verified a11y round) and C7-O1 (claims/docs) for 1.2.0, with C1-O2 and C3-O2 deferred to a D1-phone-measured 1.3.0; C2 (motion) is closed and C4 (download honesty) is absorbed by Tier B.

| Batch | Count (audit) | Examples | Target |
|---|---|---|---|
| Startup & cold-open | ~14 | first-frame time, skeleton vs blank, restore ordering | 1.2.0+ |
| Motion system | ~5 | transitions, streaming rhythm, reduced-motion respect | 1.2.0+ |
| Interaction / IA | ~20 | composer gestures, history affordances, model-selection paths, settings hierarchy | 1.2.0+ |
| Copy drift | ~18 | terminology consistency («المساعد»، «بيانات الجوال»), English plurals, mixed AR/EN labels not already fixed in 1.1.1 | 1.1.2 slice possible |
| A11y / typography | ~12 | font-scale reflow, TalkBack labels for streamed text, focus order, contrast | 1.2.0+ |
| Claims / docs | ~8 | PRIVACY.md and store copy vs actual behaviour, screenshot freshness | 1.1.2 slice possible |

## 4. Tier D — model and milestone work

| ID | Item | Status | Target |
|---|---|---|---|
| **D1** | 28M hourglass model on a real phone: arm64 smoke, minified release build, `play` flavour on device, optional curated-catalogue entry after the real-phone fit check | Emulator re-check done ([docs/37](37-arabic-char-chat-28m.md) §3.1); phone-side items open (§5.5–§5.6, §8) | 1.2.0 |
| **D2** | 1.2.0 ship: versionCode 16 / versionName «1.2.0», CHANGELOG, signed minified APK, clean-install journey for the new feature | Waiting on D1 | 1.2.0 |
| **D3** | Model guidance: LFM2.5 350M Arabic quality is poor (its LIMITED label says so); Qwen2.5 1.5B remains the real-use recommendation; the recommendation card should keep saying that honestly (and by RAM: 4 GB devices get the small model, with the trade-off named) | Copy exists; the per-device recommendation logic is worth a review with D1 | 1.2.0 |

## 5. Tier E — verification gaps (owner: whoever closes the matching item)

- **Keyboard-open composer layout** — only checkable at rest on this image (LatinIME is broken); needs a real phone with Gboard/Samsung keyboard.
- **B6 window/IME ghost** — needs a real phone.
- **P1-18 RTL sign-off** — needs human eyes on sentence-level bidi cases ([docs/36](36-ux-audit-1.1.0-fix-record.md) §6).
- **TalkBack with streaming answers** — announcements during token stream were not exercised.
- **Hardware-keyboard Arabic input** — ADBKeyboard was used for injection; a physical keyboard was never tried.
- **arm64 phone / `play` flavour** — [docs/37](37-arabic-char-chat-28m.md) §8; the emulator is x86_64 SwiftShader.
- **I18N-06…09** (privacy timestamps, number/date formats) and **A11Y-03/04/10/13/14/16/17/18** — audit items listed in [docs/33](33-ux-audit-1.1.0.md) §2.4 and [docs/36](36-ux-audit-1.1.0-fix-record.md) §7.
- **P1-10/P1-11/P0-5** — covered by B2/B3/B1; their gaps close with those items.

## 6. Tier N — not app bugs (kept so they are not re-filed)

| # | Observation | Why it is not an app defect |
|---|---|---|
| N1 | LatinIME on the `review36b` image never paints: `Requested w=1080 h=2272`, `mViewVisibility=0x8`, `mDrawState=NO_SURFACE`, `mInputShown=true`; the app bottom looks clipped while the IME is “open” | Broken emulator IME surface; layout at rest and with ADBKeyboard is correct ([docs/36](36-ux-audit-1.1.0-fix-record.md) §7c composer row) |
| N2 | `uiautomator dump` immediately after a screen transition can return a **pre-layout** tree (missing nodes that are visibly on screen) | Dump timing, not layout: this is exactly what produced the withdrawn A2. Wait ~1–2 s or dump twice before judging a screenshot's contents |
| N3 | 3–5 s frame times, 90–97 % jank, occasional blank cream frames | SwiftShader on the x86_64 emulator; app stayed alive, no ANR |
| N4 | Host job runner once died with exit code `3221225786`, taking the emulator with it | Harness/environment crash during a long PowerShell run; recovered by relaunching the emulator with `-port 5556` |
| N5 | 4 GB emulator RAM changes fit verdicts (RUNS ↔ TIGHT ↔ WONT\_RUN) | Live-RAM semantics (see A3); the *phone* check in D1 is the reference |

## 7. Shipping view and open decisions

- **1.1.1 is done and frozen:** signed minified APK, G3 accepted with one PARTIAL (P0-8c, because of A1). Nothing in this backlog changes that build.
- **1.1.2 scope — APPROVED by the founder (28 Nov, 21:24 +03:00):** A1 (gate on newest + statusLiveRegion + store test), A3 **(a)+(b)+(c)** — both-number copy, freshness caption, **and the card footprint line** (promoted from the council's 1.2.0 deferral), A5 label (caption under «جرّب أن تسأل» / "Try asking"). Version bump to versionCode 16 / versionName 1.1.2, signed minified APK, targeted evidence pass (mismatch repro; catalogue cards + TIGHT dialog + WONT\_RUN row in AR/EN at font scale 1.0/1.3; both empty states) — not the whole G3. Decision record: [docs/41](41-tier-a-solutions-council.md) §7.
- **A5 — decided (28 Nov, 21:37 +03:00):** label-only; the Arabic starter deck stays native Arabic content in both UI languages with a per-locale caption; English prompt variants rejected. The decision sits next to the founder's product-language policy (Arabic-first, every other locale first-class with its own native content, no hardcoding, locale-driven mechanism reused across sections) — [docs/41](41-tier-a-solutions-council.md) §7 FD-3/FD-5.
- **Tier B — APPROVED (28 Nov, 22:05 +03:00):** recommended set accepted, trains kept (1.1.2 for Tier A; Tier B in 1.2.0; B1 proof may ride the 1.1.2 verification without an APK change). Decisions recorded in [docs/42](42-tier-b-solutions-council.md) §7 FD-7/FD-8.
- **Tier C — APPROVED (28 Nov, 22:17 +03:00):** ruling accepted (C1-O1, C3-O1, C5-O1, C6-O1, C7-O1 in 1.2.0; C1-O2 and C3-O2 in 1.3.0; C2 closed; C4 absorbed). Native English rewrite commissioned (FD-11); import/restore ranked above edit/resend (FD-12); startup re-architecture deferred to a D1-measured 1.3.0 program (FD-13). Decisions in [docs/43](43-tier-c-solutions-council.md) §7.
- **Tier C recheck note (28 Nov):** roughly a third of the ~120 findings already fixed or stale (answer actions, contrast gate, disabled-send reason, chip clipping, localeConfig, media stale string, engine-switch/probe/new-chat strings, download honesty absorbed by Tier B). Ruling in [docs/43](43-tier-c-solutions-council.md): C1-O1 startup quick wins, C3-O1 cheap IA, C5-O1 copy system (incl. native English pass), C6-O1 a11y verified round, C7-O1 claims pass now + listing refresh at release — all in 1.2.0; C1-O2 measured startup program and C3-O2 deep IA (import/restore above edit/resend) in 1.3.0; C2 motion closed; C4 absorbed by FD-7.
- **Tier D/E — APPROVED (28 Nov):** [docs/44](44-tier-d-e-solutions-council.md) §6 FD-15..FD-19. D1 kit prepared and kept ready for the first phone access; **emulator is the verification device (FD-16)** — all releases are emulator-verified, the arm64 gap is documented, no phone-performance claim is made, and releases do not wait for hardware. Two releases: **1.1.2 (16)** first, then **1.2.0 (17)** with a full clean-install journey (FD-17). D3 static honest guidance; **28M is manual import only in 1.2.0 (FD-18)**; a labelled catalogue entry stays deferred until a real-phone fit check exists (a content/config change, no code cost). Tier E gaps are bundled into the emulator acceptance matrix, with the phone-only rows explicitly open.
- **Phase now:** every tier (A-E) is ruled and approved — Tier B ([docs/42](42-tier-b-solutions-council.md) §7 FD-7/FD-8), Tier C ([docs/43](43-tier-c-solutions-council.md) §7 FD-10..FD-13), Tier D/E ([docs/44](44-tier-d-e-solutions-council.md) §6 FD-15..FD-19). **Combined implementation plan published and approved:** [docs/45](45-combined-implementation-plan.md) — milestones M1 (1.1.2) → M2 (1.2.0) → M3a/M3b (1.3.0). **Implementation starts with M1 (1.1.2)**; M2 does not start before M1 ships. Emulator-verified policy in force (FD-16).
- **Implementation hold:** no code, no version bump, no build until the founder closes the discussion; 1.1.1 signed candidate stays frozen.
- **1.2.0 scope (proposed, pending Tier C decisions):** the approved Tier B set (B1 verification, B2+B3 additive persistence, B4 lifecycle-gated auto-resume, B5 five fixes, B6-O3 hardening) after 1.1.2; the Tier C 1.2.0 slice (C1-O1 startup quick wins, C3-O1 cheap IA, C5-O1 copy system, C6-O1 a11y round, C7 claims/docs + listing refresh at release); D2/D3 release work; 28M feature. A1-O3, A3-O5 and A3-O3b only if the phone test justifies them. **1.3.0:** D1-driven startup re-architecture (C1-O2), deep IA (C3-O2: import/restore before edit/resend), dictation meter/denial, download speed/ETA.
- **No commits by agents.** Working tree state and HEAD are unchanged by this record; the release APK on disk is untouched.

**Evidence for the 28 Nov recheck:** `build/ux-audit/fix-verify/runs/g3-final/shots/p35-onb3.png`, `p35-onb3scrolled.png`, `p35c-models.png`, `p35c-fit.png`; dumps `p35-onb3.xml`, `p35c-models.xml`, `p35c-fit.xml`; original G3 artefacts `onb-page3.png`, `p16-pre.xml`, `p19e-after-0.xml`, `p34-relaunch-en.png`; scripts `g3-p35-tierA.ps1`, `g3-p35b-library.ps1`, `g3-p35c-library.ps1`.
