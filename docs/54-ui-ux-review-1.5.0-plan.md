# Sirrak — 1.5.0 UI/UX review plan and milestones

**Status:** active · M0 complete 2 Dec 2026 · the founder approved "proceed" with
[docs/53](53-ui-ux-review-council.md) as the method · **Date:** 2 Dec 2026 · **Build:** signed 1.4.0
(`versionCode 20`) on `emulator-5556`; repository `main` at `649cf21`

This is the working plan for the review ruled in [docs/53](53-ui-ux-review-council.md). It is a living
record: every milestone appends a row to the progress log, including failures. The deliverable of the
whole plan is a prioritized, implementable 1.5.0 change brief (docs/55), not a pile of opinions.

## 0. Definition of done

1. Every page group in the roster has a scorecard and evidence-backed findings.
2. The pilot passed its acceptance test before the fan-out; if it did not, the failure is recorded and
   the method was corrected before continuing.
3. A review-room session ruled on the findings: every fatal flaw is a fix, a precondition, or a
   deferred item with a reopening trigger.
4. docs/55 contains the change brief: P0/P1/P2 findings, effort estimates, the 1.5.0 must/should/later
   cut, exact Arabic and English copy proposals, and the needs-phone list.
5. No app code was edited in this plan. Implementation is a separate approval.

## 1. Milestones

| # | Milestone | Owner | Output | Gate |
|---|---|---|---|---|
| M0 | Save the council record and this plan | Lead | docs/53, docs/54, docs index rows, commit | committed and pushed to `main` |
| M1 | Evidence pack for the Library pilot | Lead | screenshots, dumps, recording, manifest in `build/ux-audit/review-1.5/` | manifest covers the pilot matrix; uncapturable states listed with a reason |
| M2 | Library pilot: R2 plus R7 | Lead spawns two fresh subagents | R2 report, R7 first-contact report | at least six actionable findings, at least two structural, each with screenshot + file:line + exact string; R7 taps/time reproduce |
| M3 | Full fan-out: R1, R3, R4, R5, R6, R8, R9 | Lead spawns seven fresh subagents | seven reports, same schema | every report has evidence pointers; caps respected; no report without a scorecard |
| M4 | Synthesis and review room | Lead | deduped finding ledger; `session.json`; self-contained HTML transcript | every fatal flaw ruled; no compliments; no conclusion before the Maestro |
| M5 | Change brief and 1.5.0 cut | Lead | docs/55; docs/40 backlog rows; 1.5.0 scope proposal | founder gate: approve the brief before any implementation |
| M6 | Implementation of the approved slice | Lead plus build track | code, tests, journey evidence | waits for M5 approval; not part of this plan |

## 2. Evidence pack matrix (M1, M2 and M3)

Build: installed signed 1.4.0 on `emulator-5556` (1080x2400, 420 dpi, API 36). Two profiles:

- fresh: `adb shell pm clear app.sirrak`, used for first-contact and onboarding evidence;
- lived-in: the existing profile, used for installed/full states where the profile already has data.

For each cluster the Lead captures, at minimum:

| Dimension | Values |
|---|---|
| Locale | Arabic RTL (primary), English LTR (same page) |
| Theme | Girih & Ink light (primary), Lapis Night (key pages) |
| Font scale | 100 %, 130 %; 200 % only for the accessibility reviewer |
| Width | 1080x2400 native; one 720x1280 pass for reach and truncation |
| States | empty, loading, full, error, scrolled where reachable; dialogs and sheets open |
| Interaction truth | uiautomator dump per state; screenrecord for three journeys; cold start `am start -W`; `gfxinfo` scroll sample |

Unreachable states (for example a real download error, or an HF rate limited response) are recorded as
"not captured — reason" in the manifest. They are never faked for a reviewer.

## 3. Reviewer protocol and schema (same for all nine)

Each reviewer receives a self-contained brief with: the page cluster and its states, the evidence
paths, the design contract paths (DESIGN.md, PRODUCT.md, docs/30 terminology, docs/31 rulings,
docs/33 method), the finding schema, and a strict read-only boundary. Reviewers do not run git, do not
edit files, do not install anything, and do not touch the emulator.

Output required from each reviewer:

1. A per-page scorecard (0-4 per rubric row, with a one-line reason and an evidence pointer).
2. At most ten findings in this schema: id, page, state, locale, screenshots, code reference, string
   reference, severity P0-P3, category, user consequence, proposed change (keep/change/add/remove),
   simple-vs-advanced split, effort S/M/L, confidence, falsification test, needs-phone flag.
3. A short "what I could not judge from this evidence" section.
4. One paragraph answering the founder's question for that cluster in plain language.

No compliments. A finding without a pointer is dropped by the Lead, not argued with.

## 4. Pilot acceptance (M2, Gate 1)

The pilot is the whole method in miniature: Library plus a naive first contact.

- Reviewer R2 gets the Library evidence and code; reviewer R7 gets the same evidence without code or
  other notes, and the three tasks: get a working Arabic model, find how to import something, find one
  setting.
- Pass criteria: at least six actionable findings total; at least two structural (search, import,
  aggregation); every finding has a screenshot plus a file:line plus an exact string; R7's task times
  and tap counts are reproducible from the dumps/recording; no finding depends on a phone-only claim
  without the needs-phone tag.
- On failure: the Lead records why, fixes the evidence pack or rubric, and reruns the pilot. No
  full fan-out on a failed rubric.

## 5. Full fan-out and review room (M3, M4)

- Seven remaining reviewers run in parallel after Gate 1. Same schema, disjoint scopes, caps.
- The Lead compounds: deduplicates by page plus cause, merges severity with the higher of the two on
  conflict, keeps disagreements visible, and prepares the evidence ledger.
- Review-room session per the skill: target is the 1.4.0 build plus the evidence ledger; roles are the
  Expert, Engineer, Devil's Advocate, Dumb Customer and Maestro; the transcript is built from
  `session.json` with the skill's scripts and validated with `check_session.py`. The Maestro's
  ruling is the change brief's spine.
- The room is not a vote. A finding survives only if its cause survives the objection; a finding
  rejected by the room is kept in the appendix with the rejection reason.

## 6. Change brief (M5, docs/55)

Required sections:

1. Method and evidence manifest (link to this plan and docs/53).
2. Per-page scorecards, one page per section.
3. Findings, deduplicated, ordered P0-P3, each with evidence, effort, and the user consequence.
4. The review-room ruling and the fatal-flaw table.
5. The 1.5.0 cut: must / should / later, with a one-line rationale each.
6. Exact copy proposals: Arabic first, English second, for every new string; a list of frozen 1.4.0
   strings that a finding proves must change, with why.
7. What needs a real phone; what the review could not verify.
8. What is explicitly not proposed (scope fence).

The brief feeds the 1.5.0 scope sheet after the founder's second approval; implementation, tests and
release evidence are a separate record.

## 7. Timeboxes, stop rules and risks

- M1: 90 minutes. M2: 60 minutes. M3: 90 minutes (parallel). M4: 60 minutes. M5: 45 minutes. Total
  about five hours of wall time, excluding founder review pauses.
- Stop rules: if the emulator becomes unavailable, the evidence pack stops and the plan pauses; do not
  substitute stock screenshots. If the pilot fails twice, the method returns to the council; do not
  fan out. If two reviewers produce contradictory severities for the same cause, the review room
  decides; do not average.
- Risks: unreachable states reduce evidence (recorded, not faked); emulator-only evidence cannot
  certify phone readability (needs-phone list); reviewers may drift from findings into redesign (the
  contract rule and the room's scope fence); evidence volume can slow context loading (reviewers get
  a manifest slice, not every file).
- Serialisation: one emulator, one evidence runner. Reviewers never touch the device. Gradle is not
  needed; a rebuild only if the installed build is lost.

## 8. Progress log

| When | Milestone | Result | Evidence |
|---|---|---|---|
| 2 Dec 2026 | M0 | docs/53 and docs/54 written; index updated; commit and push | git log |
| 2 Dec 2026 | M1 | done: 48 valid screenshots + matching dumps, 57-row manifest, fresh and lived-in profiles, emulator snapshot `review15-lived`; invalid captures marked, missing states recorded, evidence README written | `build/ux-audit/review-1.5/pilot/manifest.csv`, `pilot/README.md` |
| 2 Dec 2026 | M2 | done — **Gate 1 PASS**: R2 10 findings (3 P1, 5 P2, 2 P3; 2 structural) and R7 9 findings (3 P1, 4 P2, 2 P3; 4 structural) = 19 findings, 6 structural; every finding references existing shots/dumps and resolving code lines; two deviations recorded (no screen recording, so taps are estimates and no times claimed; R7 had code access for `code_ref` although seated blind) | `build/ux-audit/review-1.5/pilot/gate1-acceptance.md`; `build/ux-audit/review-1.5/reports/R2-library-downloads.md`, `R7-first-contact.md` |
| 2 Dec 2026 | M3 | started after founder accepted Gate 1 deviations: session-2 capture added 34 rows (25 valid screenshots + 2 recordings; manifest 91 rows, 73 valid) and the seven remaining scopes dispatched — R1 journey-runner, R3 interaction-auditor, R4 copy-claims-auditor, R5 perf-motion-auditor, R6 state-integrity-auditor, R8 a11y-i18n-auditor; R9 assigned to an independent subagent because the 8-seat team limit left no durable seat (screen-auditor and fresh-install-runner served R2/R7). Reports due within 30–35 min; no upload/UI edit in this milestone | `build/ux-audit/review-1.5/pilot/README.md`; team messages |
| 4 Dec 2026 | M3 | **done** after the founder's «a»: all seven remaining reviewers delivered (R1 8, R3 8, R4 6→5 counted, R5 7, R6 7, R8 5, R9 7 findings; R2/R7 reused from Gate 1) = 67 raw findings across nine reports, every one with evidence pointers; aggregate and dedupe written: 50 unique causes — P0 1 · P1 8 · P2 28 · P3 12 (the last two include the two observation-only causes), 27 structural, 7 needs-phone, 14 outside-contract UIDs; product/dialogue defects disclosed, not hidden. Corrections: R4's original HF shot mapping was wrong and was re-scoped with the valid shot 23; R9's "dark" captures were light, then true night renders 72–76 were captured and R9-04 closed as an evidence defect (night switch works; no product bug); manifest now 97 rows / 75 valid with the corrected 130% text-size labels and README corrections. Reviewer prompts ran as subagents because no durable seats remained (8-seat cap); R4 was completed by the copy-claims teammate that had resumed | `build/ux-audit/review-1.5/reports/` (nine reports); `build/ux-audit/review-1.5/aggregate/dedupe.md`; `pilot/manifest.csv`; `pilot/README.md` |
| 4 Dec 2026 | M4 | **done** — review room built from the dedupe ledger, not from the reports a second time: session.json has 37 blocks in full mode (five roles, two rounds, Maestro ruling), the HTML transcript is generated from it and self-contained, and the protocol checker exits 0; ruling.md records the decision (truth-and-first-run 1.5.0), the six fatal-flaw rulings, the phases, the kill-date and the deferred triggers; ledger-rows.json parses all 50 UIDs for the brief appendix. The room corrected three Lead assumptions: M2 is one identity with a lower emitter, M10 was missing from the must-set (U-28 promoted), and M6 is not coupled to M5 | `docs/review-1.5/room/session.json`, `docs/review-1.5/room/review-room-transcript.html`, `docs/review-1.5/room/ruling.md`, `docs/review-1.5/room/ledger-rows.json`; `check_session.py` exit 0 |
| 4 Dec 2026 | M5 | **done, waiting for the founder's second approval** — docs/55 written with the eight required sections, 19 acceptance criteria and the full 50-cause appendix; must-set M2–M10 with M1 closed, U-28 promoted to M10, M6 moved to Phase 3 and the copy table frozen to C1–C18; release date 2026-12-23, kill-date 2026-12-30; docs/README index and this log updated. No code, string, asset or Gradle change in the cycle | `docs/55-ui-ux-review-change-brief.md`; `docs/README.md`; this row |
| 4 Dec 2026 | M5 gate | **APPROVED** — the founder approved A1–A5 in full («approve A1–A5, proceed»): the must-set (M2–M10, U-28 promoted), the exact copy table C1–C18, the physical-phone gate for M9, the release/kill-date gate, and implementation start. Phase 1 begins under docs/55 §4.2; the review plan ends here and implementation evidence is a separate record (docs/56 at release) | `docs/55-ui-ux-review-change-brief.md` §0; this row |
| 4 Dec 2026 | Phase 1 (M2, M3 code) | **done, committed `5af8788`** — one truthful prompt budget: the refusal prints the enforced prompt budget and total context and offers trim/new-chat; the model passport renders C4 reserve; the engine exposes the context it actually loaded; retry is refused while no model is ready. New/updated JVM suites green (`ChatStoreBudgetTest`, chat model tests); no string outside the frozen set changed | `feature/chat/.../ChatStore.kt`, `ChatScreen.kt`, `ChatMeter.kt`, `app/.../Panels.kt`, `LlamaCppPlugin.kt`; `build/ux-audit/fix-verify/shots/ac1-launch.png`, `ac1-hello-complete.png`, `ac2-refusal.png`, `ac2-recovered.png`, `passport-c4.png` |
| 4 Dec 2026 | Phase 2 (M3–M5, M8, M10; AC-4…AC-10) | **done as a phase gate** — no-model Chat shows one labelled action to Library and the engine chip stays (AC-4); the catalogue orders a recommended, non-blocked first card with C6 and keeps «لن يعمل» below runnable cards, proven on the fixed 795 MB fixture (AC-5); the import button opens the C8 pre-pick sheet and the picker filters GGUF with an extension check and C9 on failure (AC-6); the HF hint judges the smallest **runnable** file and unknown stays silent (AC-7); a completed download leaves C14/C15 on the installed row, survives relaunch and the shell reads Ready (AC-8); the probe note is C16 with no «غير محدود»/unmetered claim (AC-9); About says «GitHub (APK)» on the shipped libre artefact (AC-10). Live capture of the U-26 case found a false «قد يناسب» on a 27B repo whose smallest file was an `imatrix` GGUF — the runnable filter now excludes importance matrices too, and the same repo now says «لا يناسب جهازك تقديرًا» (row silent where no file can be judged). Gate: app **329 tests / 0 failures**, chat **150 / 0**, models **36 / 0**; lint **0 errors, 54 warnings** — the 10 code warnings are unchanged; the other 44 are «newer version available» notices from upstream releases published after the 1.4.0 baseline (22 of them existed at baseline), not code findings; copy-lint **PASS** (7 modules, 1998 resources, 993 references). Signed libre release APK rebuilt and installed in place on emulator-5556 | `build/ux-audit/fix-verify/phase2/`: `ac4-chat2.png/xml`, `ac5-library.png/xml`, `ac6-sheet.png/xml`, `ac6-picker-filtered.png/xml` (ZIP/JPG rows disabled by the picker: `enabled="false"`; `badfile.gguf` enabled), `ac6-c9.png/xml` (a non-GGUF selected as .gguf shows C9), `ac7-hf-results2.png` (pre-fix false hint) and `ac7-fixed.png/xml`, `ac8-installed.png/xml` + `ac8-relaunch-library.png/xml`, `ac9-probe4.png/xml`, `ac10-about.png/xml`; `CatalogueOrderTest`, `CompletedDownloadsTest`, `ModelImportTest`, `HfBrowseLogicT... (line truncated to 2000 chars)
| 4 Dec 2026 | Phase 3 (M6, M7, M9; AC-11–AC-14) | **done as a phase gate** — the media shelf names the accepted formats with C10 before any picker and refuses a mismatch with C11 before the retention sheet: the document picker filters ZIP/GGUF/JPG rows (`enabled="false"` in the dump) and a `.gif` chosen from the image picker is refused by the gate itself, so no dead record is ever stored (M6/U-19); a valid document shows the C12 receipt built from the saved record, the row survives relaunch and a failed add shows C13 (M7/U-18); the composer no longer paints under the 3-button navigation strip — the bottom bar now hides only on a positive `WindowInsets.ime` height instead of the `isImeVisible` flag, proven with the IME requested (composer `[331,2101][875,2227]`, nav frame starts at y2274) and with the real keyboard open (IME top y1499, composer fully above it) (M9/U-02, emulator half only); the U-42 Latin values are bidi-isolated on all three surfaces (selected-model line at 100% and 130%, media storage line, C12 name+size) and the C5 refusal renders its `(1536 من أصل 2048 رمز)` in order (AC-13); night contrast re-measured on the shipped pixels of the post-fix captures and of review captures 73–76 — every probed text ≥7.58:1 against its real rendered ground, token table 28 pairs × 5 packs PASS (AC-14). **AC-12 is not claimed:** M9 needs the physical-phone capture in `build/ux-audit/review-1.5/phone/` (IME closed and open); if it is missing by 2026-12-22 the U-02 claim leaves the release copy. Gate: app **335 tests / 0 failures** (37 suites), `core:design` **61 / 0**, signed libre release build green | `build/ux-audit/fix-verify/phase3/`: `ac11-types.png/xml`, `ac11-picker-filtered.png/xml`, `ac11-reject.png/xml`, `ac11-receipt.png/xml`, `ac11-row.png/xml`, `ac11-relaunch.png/xml`; `chat-ime.png/xml` (pre-fix) and `m9-after-ime-requested.png/xml`, `m9-after-keyboard.png/xml`; `ac13-c5b.png/xml`, `ac13-selected.png/xml`, `ac13-selected-130.png/xml`, `ac13-percent.png/... (line truncated to 2000 chars)
| 4 Dec 2026 | Phase 4 (AC-15, AC-16; AC-17 pending) | **gate run on the phase-4 tree** - full release gate green on the 1.5.0 candidate tree: JVM **990 tests / 0 failures / 0 errors** across 108 result files in 12 modules (baseline 964; +26 from Phases 1-3), lint **0 errors / 54 warnings** with the 10 code warnings unchanged (the other 44 are Gradle "newer version available" notices: GradleDependency 38, AndroidGradlePluginVersion 6; 22 existed at baseline), check-copy PASS (7 modules, 2006 resources, 997 references), validate-store PASS 79, build-site 30 files with LF output, validate-site PASS 225/0, validate-repo PASS 36/0; signed libre release build 6m52s produced APK 146,370,593 B sha256 65278A44...8AE2 and play AAB 65,544,549 B sha256 99C23EE5...18AD. AC-16 executed from a fresh install on emulator-5556: no model -> Library -> recommended LFM2.5 350M (229 MB, 2.2 MB/s, ~2 min, first run raises the Android notification-permission dialog) -> Ready -> real IME -> «Hello» answers «Hello.» (meter 147/1536 tokens, 5.4 tok/s) -> PDF import with C10/picker/retention sheet/C12 receipt -> force-stop and relaunch still shows the document row (awaiting the embedding model, 351 kB). The ui-regression gate needed a 1.5.0 refresh: with no model the engine chip now opens Library -> Models (C3-O1.4), so the old 0.64/0.166 chip tap plus Back from a root tab could leave the app; the script now taps only the bottom bar and the media segment, reads a wm size override so it can run at the reference 720x1280 on the larger AVD, and the baseline was re-captured from the clean no-model no-media state (all four screens match at distance 0). **Not claimed here:** release-check.ps1 (moves to the Phase 5 release commit because store/store-spec.json still carries the 1.4.0 artifact digests and its emulator leg needs the reference device state), AC-17 phone first contact (needs the founder and one unassisted stranger by 2026-12-22) and AC-12 phone capture (drops the U-02 claim if missing by... (line truncated to 2000 chars)
| 4 Dec 2026 | Phase 5 candidate (AC-15, AC-16, AC-18 preparation; AC-17/AC-12 pending) | **candidate built and gate-green, not published** — version bumped to 21 / 1.5.0; `NOTICE` and `sbom.cdx.json` regenerated for 1.5.0; the store What’s-new pair rewritten for 1.5.0 with only AC-backed claims (the unverified “not-verified tag” phrasing was removed before commit); site data/`dist` moved to 1.5.0 with the policy date 23 Dec 2026 (48 documents); the ui baseline refreshed after the version row changed and all four screens match at distance 0 on the 720×1280 reference frame; signed libre APK 146,370,593 B sha256 `D3107FE4…6010`, play AAB 65,544,556 B sha256 `A1F70096…DE8B`, certificate unchanged; `release-check.ps1 -SkipBuild -Serial emulator-5556` **PASS** (990 tests / 0 failures / 0 errors, lint 0/54, artifact digests and signatures, store 79, site 225, ui 4/4); `validate-repo.ps1` 32/36 with only the four live-release asset checks failing until publication; docs/56 written. **Still open:** the GitHub release itself (planned 23 Dec 2026, kill-date 30 Dec), AC-17 first contact and AC-12 phone capture | `build/ux-audit/fix-verify/phase5/` (`phase5-gradle.log`, `release-check.log`, `onb*.xml`); [docs/56](56-1.5.0-release-record.md); `store/`, `website/`, `scripts/ui-baseline/` |
| 5 Dec 2026 | Release + hotfix | **1.5.0 published** on the emulator-only decision (tag `v1.5.0`, GitHub release with APK/AAB/SHA256SUMS; `validate-repo` 36/36 after publication) and its first contact found two follow-the-conversation defects: a send made after scrolling up was saved but stayed below the fold, and closing the keyboard could leave the newest answer off-screen. Both were reproduced on emulator-5556, fixed in `ChatScreen` (send re-arms following; the follow effect keys on IME visibility), and shipped as **1.5.1** (versionCode 22) with regenerated NOTICE/SBOM, store What's-new, site version 1.5.1, policy applies-to text and this record ([docs/56](56-1.5.0-release-record.md) §13). The 1.5.1 gate is PASS on the clean state: 990 tests, lint 0/54, artifact pins, store 79, site 225/0, ui 4/4; the fix was verified on the emulator before and after. | `build/ux-audit/review-1.5/emulator/` (`fc16-scrolled-send.png`, `trial-send2-visible.png`, `imefix-a/b/c.png`); `build/release-check.json`; [docs/56](56-1.5.0-release-record.md) §13 |
| 6 Dec 2026 | First contact (published 1.5.1) | **AC-17 revised passed on the emulator** from the downloaded `v1.5.1` asset: clean install, first launch 00:36:08, one answer complete **7:09**, one document saved with an explicit retention choice and a receipt **9:21**, and model, conversation and documents survived a process restart and a cold boot; both 1.5.1 follow-the-conversation fixes were re-verified on the same published APK. Documents stayed `بانتظار نموذج التضمين` because no embedding model was downloaded — the honest state, not a failure. Record: [docs/56](56-1.5.0-release-record.md) §7.1. | `build/ux-audit/review-1.5/emulator/first-contact.md` + `first-contact/` captures |
