# docs/55 — 1.5.0 UI/UX change brief

**Status: APPROVED 2026-12-04 (A1–A5) — implementation started with Phase 1.** This brief is the output of the review approved on 2 December 2026 (docs/53), executed through the plan in docs/54, and closed by the review-room ruling in §4. The founder's second explicit "go" is required before any code, asset or string changes.

- Date: 2026-12-04 (Asia/Baghdad); founder approved A1–A5 on the same day and authorised implementation
- Target reviewed: signed 1.4.0, versionCode 20, commit 2e0f488; review artefacts committed under docs/review-1.5
- Review cycle: 1.5.0; nine reviewers; 66 counted findings; 50 unique causes; review-room session SR-1.5.0-01
- Evidence root: [docs/review-1.5](review-1.5/README.md) (reports, dedupe, plan audit, room); the screenshots, dumps, recordings and 97-row manifest stay in the local working pack build/ux-audit/review-1.5 (git-ignored)
- Prior documents: [docs/53](53-ui-ux-review-council.md) (method and rulings), [docs/54](54-ui-ux-review-1.5.0-plan.md) (milestones and progress log)

**Amendment 2026-12-05 (founder, binding): the physical phone is out of every remaining gate.** The founder
decided that no phone will be provided: the emulator is the only device for evidence, the app is finished through
2.0, and the founder may test the published APK on his own phone afterwards. Therefore AC-12's phone capture will
not arrive and the U-02 claim is **removed from 1.5.0 release copy** (the emulator check remains evidence, not a
claim); AC-17 becomes an **emulator first-contact from the published GitHub APK**; and the 2026-12-23 release date /
2026-12-30 kill-date are replaced by publication on gate-green emulator evidence (docs/56 §7, §12). Everything
else in this brief stands.

---

## 0. What the founder is asked to approve

One reply is enough; each item is separate, so a partial yes is possible.

| # | Approval | Default recommendation |
|---|---|---|
| A1 | The 1.5.0 must-set in §5.1, including the promotion of U-28 as M10 (remove the false "unmetered" claim) | approve |
| A2 | The exact copy table in §6, including three changed strings that carry false claims (error_prompt_too_long, hf_probe_note, about_channel_libre) | approve |
| A3 | The phone gate: M9 (composer inset) is claimed fixed only with a physical-phone capture; otherwise it leaves the 1.5.0 claims and reopens in 1.5.1 | approve — **waived 2026-12-05: no phone; claim removed** |
| A4 | The release gate and kill-date: 2026-12-23 release only if the 2026-12-22 first-contact test passes; 2026-12-30 is the kill-date | approve — **amended 2026-12-05: emulator gate, publish when green** |
| A5 | Implementation start after A1–A4 ("go") | wait for this brief |

Until A5, the repository stays at 1.4.0 plus documentation. No UI, string, endpoint or permission change has been made in this cycle.

---

## 1. Method and evidence manifest

The method is docs/53 as approved: a Library pilot (R2 + R7) behind Gate 1, a seven-reviewer fan-out, Lead dedupe by cause, an adversarial review room, and this brief. Gate 1 passed with two disclosed deviations (no screen recording, so R7's taps are estimates; R7 had code access although seated blind). The full pass ran on 4 December; every report follows the same schema: screenshot + dump, file:line, exact string, severity, effort, confidence, falsification test, structural and needs-phone flags.

Corrections applied before this brief (recorded in the aggregate and the pilot README, not hidden):

- **R4's original shot mapping was wrong.** Shots 34/36/37/38/44 are Library first-run and Settings, not Hugging Face. R4 was re-scoped to the true HF states (09, 21, 21b) and, after re-reading the manifest, to shot 23 — a valid HF repo-detail capture — which added R4-07 (U-50). R4-04/R4-05 remain code/string observations and are not counted.
- **R9-04 was a capture defect, not a product bug.** The three "dark" captures (66–68) are light; a second attempt on 4 December produced genuine Lapis Night renders 72–76 (ground #0F1416, pixel-verified; dumps for 73–76). The night switch works when its chip is tapped accurately. No dark-mode bug is claimed; dark contrast is now judged under AC-14.
- **R3 corrected the Lead's inference.** "513 kB unchanged" does not prove the document import failed: the formatter rounds 58 B away (MediaText.kt:15-21), and the code closes the sheet before importing and discards the result (MediaLibrarySection.kt:162-171). The likely reading is silent success, not failure; whether the file persists still needs a shelf/relaunch check.
- **rec-import.mp4 never reaches the retention sheet**; it ends in the picker. The sheet journey rests on shot 57 and the 58 series.
- **Manifest corrected:** 97 rows, 75 valid; 66–68 valid=no; 63/64a/65a now read 130%; 23 relabelled HF repo detail; 72–76 are the verified night captures.

Evidence sources:

| Source | What it is | Where |
|---|---|---|
| Nine reviewer reports | R1 chat, R2 library/downloads, R3 media/documents, R4 HF acquisition, R5 settings/model config, R6 onboarding/shell, R7 first contact, R8 a11y/RTL, R9 visual craft | docs/review-1.5/reports/ |
| Pilot pack (local) | 97-row manifest (75 valid), screenshots, dumps, 2 recordings, startup metrics, Gate 1 acceptance | build/ux-audit/review-1.5/pilot/ |
| Aggregate and dedupe | 66 findings → 50 unique causes; themes, proposed scope, 15 conflict/evidence notes | docs/review-1.5/aggregate/dedupe.md |
| Plan audit | 9 plan-level defects (3 P1) with pointers, independent read-only pass | docs/review-1.5/aggregate/plan-audit.md |
| Review room | session.json, self-contained transcript, ruling; protocol check exits 0 | docs/review-1.5/room/ |
| Release baseline | signed 1.4.0 APK/AAB, SHA-256, release-check report | build/release-assets/, GitHub release v1.4.0 |

Measured baseline, reused from the 1.4.0 release record: 964 JVM tests green, lint 0 errors / 32 warnings, copy check PASS, store validation 79 checks, site validation 225 checks, release-check.ps1 PASS, validate-repo.ps1 36 passed / 0 failed.

---

## 2. Page scorecards

Scores judge the first-look experience on the emulator evidence, not code quality. 1 = blocks the task; 3 = usable with friction; 5 = holds without explanation.

| Page / section | Score | What holds | What breaks | Worst cause |
|---|---|---|---|---|
| Chat and workspace (R1) | 2 | Message layout, RTL, streaming structure, empty-state restraint | A one-word prompt is refused with three different limits on screen and a retry that repeats it | U-01 (P0) |
| Library, catalogue and downloads (R2) | 2 | Segment model, storage line, clear install states in the list | First catalogue card is one the device cannot run; recommended model is third and unlabelled; installed rows can do nothing | U-08, U-10/11/12 |
| Media and documents (R3) | 2 | Clear empty state, media doors are identifiable | Document save has no receipt; the picker accepts any file and a .zip becomes an unindexable document | U-18, U-19 |
| Hugging Face acquisition (R4) | 2 | The two approved fit hints and the secondary-door position | The hint is computed from the smallest .gguf and says «قد يناسب» on 27B; the repo page's only response to a pick is a tint | U-26, U-50 |
| Settings and model configuration (R5) | 3 | Sections are coherent and the copy is disciplined | About says F-Droid for a GitHub APK; «متقدم» hides the prerequisite for document Q&A; Voice is a dead end | U-31, U-34, U-33 |
| Onboarding and shell (R6) | 3 | Three-step arc is clear and the privacy promise is explicit | Step 3 promises a button that never renders; the model step offers one model and no import | U-03, U-37 |
| First contact (R7) | 2 | The app states its offline promise early | The stop point after install has no labelled model door; the chip is a status pill | U-03, U-08, U-40 |
| Accessibility and RTL (R8) | 4 | 48 dp targets across all 420 dpi dumps, Arabic content descriptions, RTL mirroring, state descriptions | Latin values reverse in three Arabic strings; the model chip loses its name at 130% | U-42, U-05 |
| Visual craft (R9) | 3 | Girih & Ink identity is coherent; hairlines, type and spacing are disciplined | Selection uses two idioms in shared components; the mark loses its 20 dp margin in one place | U-46, U-47, U-48 |

---

## 3. Findings ledger

The full 50-row ledger is Appendix A. It is the dedupe table, corrected and ordered P0–P3. Every row carries its source report IDs, effort, consequence and primary evidence; the reports carry the screenshots, dumps and falsification tests.

### 3.1 P0 — one cause

**U-01. A one-word prompt is refused as too long while three context numbers disagree, and retry re-sends it.** A «Hello» turn fails; the meter reads «157 / 1536 رمز تقديري», the error copy says 2048, and the model passport says 512. The only recovery «إعادة المحاولة» re-sends the identical prompt. Evidence: shots 50/50c/50d/54 + dumps; ChatStore.kt:606,642-655, LlamaCppEngine.kt:417-428, strings.xml:119, ChatBudget.kt:42-61. The plan audit corrected the mechanism: 2048, 1536 and 512 are one arithmetic identity (context, prompt budget after the 512 answer reserve, reserve), so "make one budget authoritative" is the wrong fix; with the shipped config the pre-flight passes «Hello» and the refusal is emitted lower, with a hardcoded 2048. Acceptance is therefore a «Hello» send that completes plus a message that prints the enforced limit (AC-1/AC-2). Effort M. Structural yes.

### 3.2 P1 — eight causes

| UID | Cause | Consequence in one line | Effort | Evidence |
|---|---|---|---|---|
| U-02 | Composer, mic, attach and send are painted under the system navigation bar while typing | The primary action sits inside the nav strip; only BACK restores the layout. Phone evidence only; all frames manifest-invalid | S | 49/49b/49c/49d (+xml); ChatScreen.kt:272,238, Shell.kt:72,79 |
| U-03 | The no-model state offers only actions that cannot succeed; the one working door is an unlabelled chip | Onboarding promises «احصل على نموذج» and the label exists only as dead code; retry re-enters Unloaded | S | 12, 32, 33, 50 (+xml); Panels.kt:89-95,246-257, OnboardingScreen.kt:471 |
| U-08 | The catalogue opens on a model the device cannot run | First card is a 1.12 GB model marked «لن يعمل»; the recommended 229 MB model is third, below the fold, unlabelled | M | 34, 01, 03, 16, 43 (+xml); LibraryScreen.kt:826-857, catalogue order |
| U-09 | The only bring-your-own-model door has the geometry of a status row, and its picker shows every file type | A wrong pick can leave Sirrak; the .gguf is labelled "BIN file" | M | 34, 01, 04 (+xml); LibraryScreen.kt:782-799,511, Settings.kt:60-114 |
| U-18 | A saved document has no receipt | Success and "nothing happened" are byte-identical; sheet closes before the import | S | 55, 57, 58 (+xml); MediaLibrarySection.kt:162-171,232-234 |
| U-19 | Document import accepts any file type and reports the door's claim as the file's type | A .zip is stored as a document that can never be indexed | M | 55, 56, 71 (+xml); MediaLibrarySection.kt:183-223,191, DocumentPicker.kt:24-52 |
| U-26 | The HF fit hint is computed from the smallest .gguf, not a runnable model file | «قد يناسب» on 27B repositories on a ~795 MB budget; an unknown estimate silently drops the chip | S | 21b, 23 (+xml); HfBrowserEnrichment.kt:166-178,304-318 |
| U-49 | The dark captures are light (evidence defect) | No dark-contrast claim was supportable (R9-04). **Closed 2026-12-04** by the 72–76 recapture; no app work | S | 66–68 probes; 72–76 pixel-verified |

U-50 (R4-07, P2) is new after the aggregate: selecting a file on the HF repo page only tints the row; the next step is below the fold. It is in Appendix A and in the "later" scope, not the must-set.

### 3.3 P2 and P3

Twenty-eight P2 and eleven P3 causes carry counted severities after the merge (plus two observation-only causes, U-28 and U-29); they are listed in Appendix A with effort and consequence, and sequenced in §5.2/§5.3. None is a false statement about the product or an unrecoverable first-run state, except U-28, which the room promotes to the must-set as M10 because it is a false network-consent claim. One raw observation stays excluded from the ledger by the aggregate: R6's two-adopter race for a downloaded file (OnboardingScreen.kt:254-270 versus ModelAdoptionCoordinator.kt). R6 marked it uncounted and unverified; it is a test candidate for the implementation cycle, not a finding, and no copy or fix is proposed for it here.

---

## 4. The review-room ruling

Full artefact: [docs/review-1.5/room](review-1.5/room/) — session.json, review-room-transcript.html and ruling.md. check_session.py exits 0 (37 blocks, mode full).

**Decision.** Ship 1.5.0 as a truth-and-first-run release on **2026-12-23**: diagnose and fix the prompt-refusal contradiction where it is emitted, make one labelled acquisition path that ends in a receipt, remove the false consent and channel claims, and gate the release on a measured first-contact pass. No polish, no search.

### 4.1 Fatal flaws and what each became

| Flaw (role) | Mechanism and evidence | Became |
|---|---|---|
| DA-1: the plan opens on a task already done | M1 was "re-capture dark" but 72–76 exist; the plan was written against a stale pack | Fix: M1 closed; a precondition requires the corrected evidence state before sizing |
| AZ-1: the path ends before the receipt | No completed record/installed state in Must; S2 was parked in Should | Fix: a minimal completed record + readiness statement is in Phase 2/AC-8 |
| DA-2: the phone-only P1 is signed off with emulator evidence | U-02 evidence frames are valid=no; nav mode may be the cause; needs-phone=yes | Precondition + gate: physical capture by 2026-12-22 or U-02 leaves the claims (AC-12) |
| DA-3: no kill-date and no rollback | The plan had a release date only | Fix: 2026-12-30 kill-date and the 1.4.0 artifact kept as the rollback target |
| AZ-3: install provenance is false at first contact | About prints F-Droid for the GitHub APK (U-31) | Fix: the channel string is in Phase 2 (AC-10), not deferred |
| Audit P1: M2 misdiagnosed | 2048/1536/512 are one identity; pre-flight passes «Hello»; engine emits with hardcoded 2048 | Fix: Phase 1 re-specified; AC-2 is a «Hello» send that completes |
| Audit P1: the ninth must item has no row | §4.1 ended at M9; §7 counted M2–M10 | Fix: U-28 promoted explicitly as M10 with AC-9, or the cut is eight items |
| Audit: M6 chained to M5 for no reason | Media retention dialog and GGUF row share no composable/state | Fix: M6 moves to Phase 3 with the receipt |
| Audit: M8 would add a third hint state | docs/50 §4.2 approves two hints; silence is the unknown state | Fix: no third label; the row stays silent |
| Audit: M4 has no fixed capacity fixture | Live probe drifts 795–883 MB, so order can flip | Fix: fit tests use a fixed 795 MB fixture (AC-5) |
| Audit: dark-contrast residual unowned | M1's remaining judgement had no row, owner or threshold | Fix: AC-14 owns it; failures become named fix rows before release |

### 4.2 Phases, acceptance and kill-date

| Phase | When | Outcome | Acceptance |
|---|---|---|---|
| 1. Diagnose the refusal and freeze copy | 2026-12-04 → 2026-12-06 | Emitter identified; typed message; exact copy table signed | AC-1…AC-3 |
| 2. One acquisition path that ends in a receipt | 2026-12-07 → 2026-12-13 | No-model CTA, fit-first catalogue, model import with guidance, HF hint, consent and channel truth, completed record | AC-4…AC-10 |
| 3. Receipts, type validation, insets, RTL, dark | 2026-12-14 → 2026-12-18 | Document types + receipt, composer inset (phone evidence), bidi isolation, night contrast | AC-11…AC-14 |
| 4. Verify and first contact | 2026-12-19 → 2026-12-22 | Full gate; emulator journey; founder + unassisted stranger on a phone | AC-15…AC-17 |
| 5. Release | 2026-12-23 | Signed 1.5.0 APK, GitHub release, site, evidence record | AC-18, AC-19 |

### 4.3 Acceptance criteria

An AC is met only with evidence in the repository (test name, capture ID, or command output). A claim in release notes that has no AC evidence does not ship.

| AC | Pass condition (evidence) |
|---|---|
| AC-1 | With the shipped config, a «Hello» turn in Chat reaches a completed assistant answer; no refusal, no retry loop. Evidence: emulator capture + dump, plus a test that sends the shortest possible prompt through the real budget path. |
| AC-2 | The refusal prints the enforced prompt budget and total context (two numbers), offers a recovery that does not re-send the identical prompt, and no user-visible string contains a hardcoded 2048. Evidence: test asserting the rendered numbers equal ChatBudget values; capture of the refusal; check-copy.ps1 PASS. |
| AC-3 | The copy table C1–C17 is signed; of the pre-1.5 strings, only the three signed changes (C5, C16, C17) differ, and the new strings are exactly C2–C4, C6, C8, C10–C15; check-copy.ps1 PASS. Evidence: signed §6, copy-check output. |
| AC-4 | From a fresh install with no model, Chat shows one labelled action that reaches Library, and retry is unavailable until a model is Ready. The onboarding sentence's promised CTA renders. Evidence: fresh-install journey capture + dump; test for the retry state. |
| AC-5 | Library Models opens with the recommended model that fits this device as the first card, with C6; no «لن يعمل» card is reachable above a runnable one on a device the recommended model fits. Evidence: fixed 795 MB capacity fixture test (ordering), fresh-install capture. |
| AC-6 | Model import has one labelled entry; the pre-pick sheet names .gguf and device terms; the picker filters GGUF and rejects ZIP/images before import; a valid file starts import and an invalid one shows C9. Evidence: capture of sheet + rejection; picker MIME test. |
| AC-7 | The HF fit hint is computed from a runnable model file; the two approved hints remain; when the estimate is unknown the row is silent (no third label). Evidence: fixture test with a repo whose smallest .gguf differs from its runnable file; capture of the known and unknown cases. |
| AC-8 | A completed download leaves a visible record with C14/C15; the shell reflects readiness; a relaunch still shows the completed state. Evidence: download journey capture + dump before/after relaunch. |
| AC-9 | hf_probe_note contains neither «غير محدود» nor "unmetered"; the probe still runs only on user action and its copy matches C16. Evidence: string grep, check-copy.ps1 PASS, capture. |
| AC-10 | About reads C17 for the GitHub APK; the shipped libre APK contains no «F-Droid» channel claim; the play flavour still reads Google Play. Evidence: capture of About, flavour-specific string test. |
| AC-11 | Document import names the accepted formats before the picker; a mismatched file is rejected with C11 before the retention sheet; a valid import shows C12 and the row appears; failure shows C13. Evidence: three captures (types, rejection, receipt); persistence check after relaunch. |
| AC-12 | **Superseded 2026-12-05 (founder): not claimed.** The composer, mic, attach and send are fully above the system navigation bar while the keyboard is open, verified on the emulator; the physical-phone capture that this AC required is not possible and the U-02 claim is removed from 1.5.0 copy. It reopens in a later release only if the founder's own phone test finds a defect. Original evidence path is no longer required. |
| AC-13 | Interpolated Latin values in Arabic strings are bidi-isolated; the three U-42 strings and C5/C12 show no reversal in an RTL capture. Evidence: capture + dump, bidi test. |
| AC-14 | Night-theme body text meets 4.5:1 and large text/UI meets 3:1, measured from 72–76 plus post-fix night captures; failures are fixed or named as deferred rows with a trigger. Evidence: pixel/contrast probes recorded next to the captures. |
| AC-15 | Full gate green: all JVM tests (baseline 964 plus new), lint 0 errors / no new warnings beyond the 32, copy check PASS, store validation 79, site validation 225, release-check.ps1 PASS, validate-repo.ps1 36/0. Evidence: saved command outputs in the release record. |
| AC-16 | On emulator-5556 from a fresh install: no model → Library → recommended download → Ready → «Hello» answers → import a PDF → receipt → relaunch shows the document. Evidence: capture series + dumps + manifest rows. |
| AC-17 | **Revised 2026-12-05 (founder): emulator first contact.** From the published GitHub APK on emulator-5556 with a clean app state, a run without Lead guidance reaches one complete answer and one saved document within ten minutes; the run is captured and transcribed into the release record. The founder's own phone test after publication is feedback, not a gate. Evidence: docs/56 §7 and build/ux-audit/review-1.5/emulator/. |
| AC-18 | Signed 1.5.0 APK (versionCode 21, libre) is attached to the GitHub release with SHA-256 and release notes that state only the truth-and-first-run scope. Evidence: release URL, checksums, release-check.ps1 -Serial emulator-5556 PASS. |
| AC-19 | Site and docs are updated (docs/56 release record, download link, CHANGELOG); no claim rests on untested needs-phone evidence or on the host-GPU performance readings. Evidence: site check, docs links, claim table. |

**Kill-date: superseded 2026-12-05.** It depended on a phone stranger who will not exist. The release now publishes only when the emulator gate (AC-15/AC-16/AC-17-revised/AC-18/AC-19) is green. If the founder's own phone test after publication finds a first-contact blocker, 1.5.1 narrows to that path and adds no surface, polish or search feature.

**What waits** (full table in the ruling): P2 polish S1–S12 (1.5.x), HF filtering/criteria (1.5.1, only if the founder reopens docs/31 Q3), full download badges (1.5.x), R4-07 sticky action (1.5.x), streaming stats (when the engine exposes real counts), U-02 if the phone capture fails (1.5.1 blocker), Media redesign (first populated state), 200% text (accessibility pass), plurals (copy pass), third HF hint state (signed copy table).

---

## 5. The 1.5.0 cut

### 5.1 Must — nine items (M2–M10) plus the closed M1

| # | Work | UIDs | Why now | Effort | AC |
|---|---|---|---|---|---|
| M1 | ~~Re-capture dark~~ **closed 2026-12-04**; judge night contrast | U-49 | Evidence defect, not app work; 72–76 exist | done | AC-14 |
| M2 | Fix the prompt refusal at its emitter; typed limit; label context, prompt budget and reserve | U-01 | P0, the only happy-path false statement | M | AC-1, AC-2 |
| M3 | Make the no-model state legal: one labelled acquisition action, retry gated on Ready | U-03 | P1 first-run dead end; onboarding promise must become true | S | AC-4 |
| M4 | Open the catalogue on a model that runs; recommended first, fit chip, fixed-capacity test | U-08 (+U-13) | P1 first decision is currently "tap the model that cannot run" | M | AC-5 |
| M5 | One model-import entry with a typed picker and a device-terms pre-pick sheet | U-09 | P1 bring-your-own-file door reads as status | M | AC-6 |
| M6 | Name accepted document formats and reject mismatches before the sheet | U-19 | P1 a .zip becomes an unindexable document | M | AC-11 |
| M7 | A receipt for a saved document, built from the list state | U-18 | P1 success is indistinguishable from nothing | S | AC-11 |
| M8 | HF fit hint from a runnable model file; keep the two approved hints; unknown stays silent | U-26 | P1 false "may fit" on 27B repos | S | AC-7 |
| M9 | Composer above the system nav bar, with phone evidence or no claim | U-02 | P1 on a phone; unverified on emulator | S | AC-12 |
| M10 | Remove the false "unmetered" probe claim (promoted from the Should list by the room) | U-28 | False network-consent claim in a user-started-traffic product | S | AC-9 |

Plus one state fix that the room pulled into the path (not a new surface): the completed-download record and readiness statement, AC-8.

### 5.2 Should — high-value P2, after the must-set

S1 row affordance (U-16) · S2 full download badge cluster (U-10/11/12) · S3 one fit axis (U-17) · S4 one RAM unit family (U-14, frozen copy signature) · S5 retention verbs/cancel/«مؤقت» (U-20/21/22) · S6 model name legible at 130% (U-05) · S7 bidi isolation at the format layer (U-42; pulled into Phase 3 because it blocks the RTL claim) · S8 disabled-reason contrast (U-45) · S9 passport hierarchy (U-06) · S10 onboarding identity line (U-40) · S11 channel truth (U-31; pulled into Phase 2) · S12 one selection idiom (U-46/47).

### 5.3 Later — with a trigger, not a promise

Streaming stats (U-04, engine exposes real counts) · history failure marker (U-07, next history pass) · model renaming (U-15, second imported model) · audio door state (U-23, Whisper design) · storage line inventory (U-24, Media pass) · Media hierarchy (U-25, first populated state) · HF row size/quant (U-27, after M8) · 429 countdown (U-29, rate-limit state reproduced) · HF empty state (U-30, copy pass) · text-size semantics (U-32, accessibility pass) · Voice empty state (U-33, if Voice is in scope at all) · semantic-search door (U-34, if document Q&A is in scope) · model page engine-speak (U-35, model-config pass) · onboarding secondary door (U-37, onboarding redesign) · language switch (U-38, after English capture) · onboarding re-run (U-39, settings pass) · onboarding footer (U-41, redesign) · 130% segmented outline (U-43, re-capture) · Arabic plurals (U-44, signed copy pass) · Girih mark discipline (U-48, visual pass) · R4-07 repo-page sticky action (U-50, 1.5.x Library pass).

### 5.4 Do-not-touch in this cycle

- Frozen 1.4.0 copy named in docs/53 §0: library_download_busy, the queue pill, fit/estimate strings, the delete-failure string, the five media pairs, the neutral answer-loss copy. These stay. The only pre-1.5 strings that change are the three signed false-claim strings in §6: C5 (on the per-string signature list), C16 and C17 (submitted for signature for the same reason).
- docs/31 rulings: models order and HF secondary-door position (160-162), Downloads queue contents (161), the three Media doors (162), HF filters/browsing dropped (Q3), Voice door (175), Advanced contents (176). U-34 restores, it does not reinvent.
- docs/50 §4.1–4.2 enrichment scope and the 8-call prefetch cap; the approved fit-hint wording stays — M8 changes the input, not the copy.
- PRODUCT.md:59: the no-model chip stays; M3 adds a labelled action beside it.
- DESIGN.md: no new accent family for selection, no coloured side rules, hairlines not shadows; Girih & Ink refinement only.
- The three-step onboarding arc: composed, not expanded.

---

## 6. Copy proposals

Rules: Arabic first, English second; Latin digits, Arabic units; interpolated Latin values are isolated with the existing bidiIsolated helper; Arabic uses the UI's current register (direct, no marketing). "Status" is EXISTING (render/reuse), NEW, CHANGE (needs founder signature), REMOVE, or DEFERRED.

| # | Key / surface | Status | Arabic (exact) | English (exact) | Why |
|---|---|---|---|---|---|
| C1 | engine_download_cta — no-model chip and sheet | EXISTING | «احصل على نموذج» | "Get a model" | The string exists; render it so the onboarding sentence becomes true |
| C2 | chat_budget_total — meter label | NEW | «إجمالي السياق: %1$d رمز» | "Total context: %1$d tokens" | Labels the identity the three numbers belong to |
| C3 | chat_budget_prompt — meter label | NEW | «المتاح للسؤال: %1$d رمز» | "Available for the prompt: %1$d tokens" | The 1536 number gets a name |
| C4 | chat_budget_reserve — passport label | NEW | «المحجوز للإجابة: %1$d رمز» | "Reserved for the answer: %1$d tokens" | The 512 number gets a name |
| C5 | error_prompt_too_long | CHANGE | «لا يتّسع السؤال في نافذة السياق المتاحة (%1$d من أصل %2$d رمز). ابدأ محادثة جديدة أو قصّر السؤال.» | "The prompt does not fit the available context (%1$d of %2$d tokens). Start a new chat or shorten the prompt." | Removes the false 2048; prints the enforced numbers |
| C6 | models_recommended_chip | NEW | «مناسب لجهازك» | "Fits your device" | Names why the first card is first |
| C7 | models_recommended_title | EXISTING | «النموذج الموصى به» | "Recommended model" | Reuse as the badge; no second truth |
| C8 | model import pre-pick sheet body | NEW | «اختر ملف GGUF من تطبيق الملفات. ملفات ZIP والصور لا تُقبل. الملف الأكبر من ذاكرة جهازك قد لا يعمل.» | "Choose a GGUF file from Files. ZIP archives and images are not accepted. A file larger than your phone's memory may not run." | Names the requirement in device terms |
| C9 | library_import_failed | EXISTING | «تعذّر استيراد الملف: ليس ملف GGUF صالحًا.» | "Import failed: this is not a valid GGUF file." | Model rejection; reuse |
| C10 | document import types body | NEW | «الأنواع المدعومة: PDF وDOCX وEPUB وMarkdown والصور PNG وJPG. ملفات ZIP غير مدعومة.» | "Supported types: PDF, DOCX, EPUB, Markdown and PNG/JPG images. ZIP archives are not supported." | Names formats before the picker; stops the .zip case |
| C11 | document type rejection | NEW | «هذا النوع غير مدعوم هنا. اختر مستندًا أو صورة بالصيغ المدعومة.» | "This file type is not supported here. Choose a supported document or image." | Explains the refusal |
| C12 | document receipt | NEW | «أُضيف المستند «%1$s» · %2$s» | "Added “%1$s” · %2$s" | Receipt for the save; name and size isolated |
| C13 | document failure note | NEW | «تعذّر إضافة المستند. تحقّق من المساحة وحاول مرة أخرى.» | "The document could not be added. Check free space and try again." | Failure is distinguishable from nothing |
| C14 | model ready badge | NEW | «جاهز» | "Ready" | Completed download becomes visible |
| C15 | completed download note | NEW | «تم التنزيل — جاهز للاستخدام» | "Downloaded — ready to use" | The receipt after download |
| C16 | hf_probe_note | CHANGE | «الفحص يقرأ أول 12 ميغابايت من الملف عبر اتصالك، ويكشف المعمارية والسياق. يمكنك تخطّيه والتنزيل دون تحقّق.» | "The check reads the first 12 MB of the file over your connection and detects architecture and context. You can skip it and download without a check." | Removes the false "unmetered" claim (M10) |
| C17 | about_channel_libre | CHANGE | «GitHub (APK)» | "GitHub (APK)" | This artifact ships as a GitHub APK; F-Droid is planned, not published |
| C18 | third HF search hint | DEFERRED | «غير متحقَّق» | "Not verified" | docs/50 approves two hints; silence is the unknown state. A third needs this copy table signed |

**Frozen-string changes requested:** C5, C16 and C17 each carry a false claim a finding proves; C5 is the P0 message, C16 is M10, C17 is U-31. No other frozen string changes. Changes to the fit/estimate strings, library_download_busy, the queue pill, the delete-failure string, the five media pairs or the neutral answer-loss copy are **not** requested.

**Strings removed:** the phrase «عبر اتصال غير محدود» / "over an unmetered connection" from hf_probe_note (C16 replaces the sentence). No endpoint, permission or privacy statement changes.

---

## 7. What needs a real phone, and what this review could not verify

**Needs-phone causes (7 UIDs):** U-02 (composer under the nav bar) is the one in the must-set; the first-contact timing/tap claims from R7 (including U-40) and R8's TalkBack-at-speed limits are the others. They are tagged, never asserted as fact. The 1.5.0 gate includes one physical-phone capture for U-02 (AC-12) and one unassisted stranger (AC-17); if either is unavailable, the claim is removed and the item reopens in 1.5.1.

**Not verified in this cycle:**

- No successful Qwen answer before the P0 fix: the answer path could not be exercised end-to-end; the evidence stops at the refusal and the retry.
- Document persistence: "513 kB unchanged" is a rounding artefact; the shelf/relaunch check is still missing.
- 200% text: the app caps at 130%, so the 200% behaviour is code-inferred.
- Landscape, tablet, notifications, English Settings mid-flow, Whisper import: not captured.
- HF repo page, probe consent, metered dialog and 429 state: only shot 23 (repo page) is rendered; the rest are code/string observations (U-28/U-29).
- Live TalkBack at speed and real touch ergonomics: emulator-only; needs-phone.
- Dark contrast: now capturable from 72–76 and judged under AC-14; this brief does not claim it passed before that judgement.
- Performance numbers (cold start 2022–2306 ms, Library scroll jank 22/29 frames) are host-GPU emulator readings, not phone-representative; no phone performance claim is made.

---

## 8. Scope fence

This brief does **not** propose: new endpoints, permissions, network calls or privacy claims; OCR or index claims; HF filtering, browsing or a criteria/search layer (docs/31 Q3 stays closed); a Library index; a visual redesign or new token family; new modules or architecture; any P2 polish before the must-set; any frozen-copy change beyond C5/C16/C17; any phone, Play or battery claim from emulator evidence. Implementation is a second approval; this document changes no code.

---

## 9. Approval and execution

To start implementation, reply **"go"** (or "go with changes: …"). On approval the Lead executes Phase 1 first, commits each phase separately, and reports at the phase gates. The kill-date and first-contact gate are part of the approval; they are not renegotiable after the cut without a new decision.

Baseline check before the first line of code (indented commands):

    cd E:\android_apps\sirrak
    git status --porcelain
    .\scripts\release-check.ps1 -SkipBuild -SkipEmulator
    .\scripts\check-copy.ps1
    .\gradlew.bat test

The review-room artefact and this brief are the record. No implementation claim in this document is evidence; the ACs in §4.2 are what implementation must produce.

---

## Appendix A — the full 50-cause ledger

Ordered P0 → P3, then by UID. Evidence strings are the primary pointers; the reports carry the full set.

Format: **UID** — severity, effort, sources; structural / needs-phone flags. Cause. Consequence. Primary evidence.

### P0

- **U-01** · P0 (R1-01 P0, R1-03 P1) · effort M · source R1-01, R1-03 · structural. A one-word prompt is refused as too long while three context numbers appear on one screen. A "Hello" turn fails while the meter reads «157 / 1536 رمز تقديري», the copy says 2048 and the passport says «512»; the only offered recovery «إعادة المحاولة» re-sends the identical prompt. R1 itself calls the two findings one defect seen twice. Evidence: 50, 50c, 50d, 54 (+xml); ChatStore.kt:606,642-655; LlamaCppEngine.kt:417-428; strings.xml:119; ChatBudget.kt:42-61.

### P1

- **U-02** · P1 (R1-02 P1 / R8-04 P2, "would be P1 if reproduced") · effort S · source R1-02, R8-04 · structural · needs-phone. Composer, mic, attach and send are painted under the system navigation bar while typing. Measured bounds put the field at y 2227–2353 and send at [58,2232][184,2358] inside the 3-button nav strip; ENTER changes nothing for ≥30 s and only BACK restores the layout (49d). Both reviewers rely on frames the manifest marks valid=no; R8 rates confidence medium-low. Evidence: 49/49b/49c/49d (+xml); ChatScreen.kt:272,238; Common.kt:67; Shell.kt:72,79; MainActivity.kt:17.
- **U-03** · P1 (R6-01, R7-01 P1; R1-04, R6-04 P2) · effort S · source R1-04, R6-01, R6-04, R7-01 · structural · needs-phone. The no-model state offers only actions that cannot succeed, and the one working door is an unlabelled chip. «إعادة المحاولة» re-enters EngineStatus.Unloaded; onboarding promises «احصل على نموذج» in chat and the label exists only as dead code in a bypassed sheet; the chip «لا يوجد نموذج · غير محمّل» is a status pill with no verb. Fixed by one change set (gate retry on Ready; render the CTA; give the chip an action role). Evidence: 12, 33, 32, 50 (+xml); Panels.kt:89-95,246-257; ChatStore.kt:592-598,1736-1742; OnboardingScreen.kt:471; ChatScreen.kt:668-687.
- **U-08** · P1 (R2-01, R7-02 P1; R2-07 P2) · effort M · source R2-01, R2-07, R7-02 · structural · needs-phone. Library Models offers no criteria and opens on a model the device cannot run. First card is the 1.12 GB Qwen2.5 1.5B with «لن يعمل»; the 229 MB LFM2.5 is third, below the fold and never labelled recommended; no search, filter or sort exists. The recovery dialog (U-13) is the only route from the blocked card. Evidence: 34, 01, 03, 16, 43 (+xml); LibraryScreen.kt:826-857,683-689; models_catalogue.json order; R7-02 dump 16.
- **U-09** · P1 · effort M · source R2-02, R7-03 · structural · needs-phone. GGUF import is a status-shaped row inside «المحرّك», and its picker accepts every file type. The only bring-your-own-model door has the geometry of a read-only status row; the picker lists JPG, JSON, MP4, ZIP and labels the .gguf "BIN file"; a wrong pick can leave Sirrak. Evidence: 34, 01, 04 (+xml); LibraryScreen.kt:782-799,511; Settings.kt:60-114.
- **U-18** · P1 · effort S · source R3-01 · structural. A saved document produces no acknowledgement anywhere on screen. The sheet closes before the import starts and the result is discarded; the page is byte-identical to the before-state, so success and "nothing happened" look the same. Whether the file was stored is still unconfirmed (C4). Evidence: 55, 57, 58 (+xml); MediaLibrarySection.kt:162-171,232-234; MediaLibrary.kt:286-291; MediaText.kt:15-21.
- **U-19** · P1 (R3-02 P1, R7-04 P2) · effort M · source R3-02, R7-04 · structural. Import doors never name their formats, the kind comes from the door, and no picked type is validated. The picker shows every file in Downloads; a .zip picked under «استيراد مستند» is stored as a document that can never be indexed, and the sheet reports the door's claim as the file's type. Evidence: 55, 56, 71 (+xml); MediaLibrarySection.kt:183-223,191; DocumentPicker.kt:24-52; MediaLibrary.kt:244-295.
- **U-26** · P1 (R2-03 no / R4-01 yes on structural) · effort S · source R2-03, R4-01 · structural. The HF fit hint is computed from the smallest .gguf, not from a runnable model. «قد يناسب — افتح المستودع للتحقق» on 27B repositories on a ~795 MB usable budget, while a sibling 27B says «لا يناسب جهازك تقديرًا»; a failed estimate silently drops the chip. The approved wording is not the defect (docs/50 §4.2); the input is. Evidence: 21b, 23 (+xml); HfBrowserEnrichment.kt:166-178,304-318; HfBrowseLogic.kt:56-57,108-112.
- **U-49** · P1 (evidence-blocking) · effort S · source R9-04 · not structural. The three "dark theme" captures are light; dark mode is unreviewed. Grounds probe #EFF2F6 / #F6F8FB where the contract specifies #0F1416; every dark-contrast claim in this cycle is unsupported until re-captured. Not app work — see C1. Evidence: 66, 67, 68 pixel probes; DESIGN.md:109; manifest now marks these valid=no. **Closed 2026-12-04 as an evidence defect; no app work.**

### P2

- **U-04** · P2 · effort M · source R1-07 · structural. Streaming stats contradict themselves: one label, two speed definitions, an ETA that grows. The same turn reports «≈ 2.7 رمز/ث» then «≈ 10 رمز/ث»; «بقي ≈ 30 ث» at 5 s becomes «بقي ≈ 40 ث» at 12 s. The final figure is decode-only, the streaming figure includes prefill, both carry the same label. Evidence: 51, 70, 51b (+xml); ChatMeter.kt:53-58; ChatBudget.kt:69-75; strings.xml:147.
- **U-05** · P2 · effort S · source R1-05, R8-02, R9-05 · not structural. The model chip ellipsises to "ara…" at 130% while the status keeps full width. At the app's largest text size the only identifier of the loaded model collapses to four letters to protect «· جاهز على الجهاز», which is repeated in Library and the passport. Three reviewers measured the same component. Evidence: 65a, 51b, 53/54 (65a label 37x23 dp); Chat.kt:489-508; ChatScreen.kt:279-286.
- **U-06** · P2 · effort S · source R1-06 · not structural. The model passport's filled button unloads the model; opening the Library is a text link. A user who opens a read-only facts sheet to check the context size and presses the obvious lapis button loses the loaded model. R9 independently calls this a real hierarchy inversion and withheld it only under its 8-finding cap. Evidence: 54 (+xml); Panels.kt:183-188.
- **U-10** · P2 · effort S · source R2-04 · not structural. A completed download leaves no record in the Downloads segment. After the banner is dismissed the queue says «لا تنزيلات جارية.» although the model is installed and verified; «تم التنزيل والتحقّق.» exists as a string but is never shown. Evidence: 26, 18b, 05 (+xml); LibraryScreen.kt:896-898,456-498; strings.xml:291,294.
- **U-11** · P2 (R2-05 no / R6-03 yes on structural) · effort S · source R2-05, R6-03 · structural · needs-phone. A running download is visible only inside Library; the shell has no badge. A 491 MB transfer is invisible from Chat; after a skip-mid-download the chat chip says no model while a model is downloading. R2 needs a phone only to check the notification channel. Evidence: 18b, 19 (+xml); LibraryScreen.kt:406-418; Shell.kt:86-108; docs/31:161,338.
- **U-12** · P2 · effort S · source R2-06 · not structural. Downloads re-renders installed models as clickable rows that do nothing. The dump marks both rows clickable but the callback is empty; the empty copy points "below" to a catalogue that lives on another segment. Evidence: 26, 05 (+xml); LibraryScreen.kt:925-946,1084-1107; Settings.kt:60-114.
- **U-14** · P2 · effort S · source R2-08 · not structural. RAM figures change units between surfaces; the "available now" figure has no unit. «يحتاج نحو 1,421 ميغابايت من الذاكرة، والمتاح الآن نحو 838؛» then «795 م.ب», then «792 ميغابايت», then "MB" and «ميغابايت» in one sentence. Frozen copy; needs founder sign-off before the string changes. Evidence: 01, 16, 17, 43 (+xml); strings.xml:320,330,336; values-en:298.
- **U-16** · P2 · effort S · source R4-03, R5-01, R5-04 · structural. The shared row primitive gives no sign that a row opens something. Settings doors, the Hugging Face door and the network-log rows all read as read-only status cards; the 41-request privacy log looks like a statistic. One chevron or trailing action on the shared component fixes all three; R5-04 is explicitly the same root cause as R5-01. Evidence: 59, 35, 13, 03 (+xml); Settings.kt:61-114; SettingsScreen.kt:62-73; PrivacySection.kt:56-88; LibraryScreen.kt:858-877.
- **U-17** · P2 · effort S · source R7-06 · not structural. The fit pill and the explanation under it contradict each other on the same card. «يعمل بصعوبة» sits directly above «لم يتحقّق التطبيق من بيانات هذا الملف بعد، فلا يمكن الحكم.»; the same sentence appears under two different verdicts across three cards. Evidence: 02 (+xml); LibraryScreen.kt:1169-1177,1529-1542; strings.xml:317,321,325.
- **U-20** · P2 · effort S · source R3-03 · structural. Retention sheet: two same-weight links, inverted confirm/dismiss roles, no cancel. The blue 60-character "dismiss" label performs the import; the real dismiss is an outside tap; at 130% the pair stop looking like a pair. Two clickable nodes in the whole dialog, no «إلغاء». Evidence: 57 (+xml); MediaLibrarySection.kt:365,388-397.
- **U-21** · P2 · effort S · source R3-04 · not structural. «مؤقت» is a dead end in this release and the sheet does not say so. Temporary items are never indexed and nothing links media to chat, so choosing it costs a copy and leaves nothing to show; the sentence that says so is on the shelf behind the modal. Evidence: 55, 57 (+xml); MediaPolicy.kt:73-83; PRODUCT.md:59.
- **U-22** · P2 · effort S · source R3-05 · structural. The default-retention control cannot change any import, while the sheet quotes it as if it governs. Setting the default to «مؤقت» changes nothing; every production call site passes an explicit retention, so the sheet's «الافتراضي المحفوظ: احفظ · مسموح» is decorative. Evidence: 55, 57 (+xml); MediaLibrarySection.kt:251,389,394; MediaPolicy.kt:86-90.
- **U-23** · P2 · effort S · source R3-06 · structural. The audio door stays tappable while labelled unavailable, opens a picker, then answers with nothing. Row is clickable at [53,1039][1027,1219] with value «غير متاح: لا يوجد نموذج تفريغ Whisper مُنزَّل.», and the reason is then suppressed. R3 infers the silent outcome from bounds and code; the tap itself is not captured. Evidence: 55 (+xml); MediaLibrarySection.kt:209-223,143-146,232.
- **U-25** · P2 (R9-07 P2, R3-08 P3) · effort M · source R3-08, R9-07 · structural. The Media shelf is a prose wall and its import rows carry no affordance. Whisper prerequisite stated twice within 60 dp; four equal-weight paragraphs under three rows; enabled and disabled rows are told apart by absence. Evidence: 55 (+xml); MediaLibrarySection.kt:184-238; strings 211-213,227-228.
- **U-27** · P2 · effort S · source R4-02 · structural. HF result rows omit exact size and quant. The two numbers that decide a 0.5–2 GB download are behind every repo page; download/like counts are the only visible comparison axis. Recorded tension: docs/50 §4.1 may have deliberately narrowed the row. Evidence: 21b, 02 (+xml); HfBrowseScreens.kt:224-284,870-874; HfClient.kt:200-215.
- **U-28** · P2 · effort S · source R4-04 · not structural. Probe copy promises an "unmetered connection" the app does not guarantee. The note says the probe runs over an unmetered connection; the very next string asks «فحص عبر بيانات الجوال؟». False network-consent copy in a metered-data product. Evidence: hf_strings.xml:56-58 (+en); HfBrowseScreens.kt:550-563,905-945; HfServices.kt:100-102. (Observation-only in the aggregate; U-28 is promoted to M10 by the room.)
- **U-31** · P2 · effort S · source R5-02 · not structural. About claims "F-Droid" for a build distributed as a GitHub APK. Every non-play flavor prints F-Droid; the one screen that answers "where did this come from?" gives a false answer, which is also the update-path disambiguator. Distribution itself is not provable from the pack (Q4). Evidence: 61 (+xml); AboutPlugin.kt:77-84; build.gradle.kts:66-70; strings.xml:229-231.
- **U-32** · P2 · effort S · source R5-03 · not structural. Text size reports a multiplier instead of the size you get, and the 200% clamp is invisible. On a phone already at 200%, «افتراضي 100%» renders at 200% and «الأكبر 130%» changes nothing, so the control appears broken for the users who need it. The 200% state itself is derived, not captured. Evidence: 62, 63, 44 (+xml); FontScale.kt:55-71,112-123; SettingsScreen.kt:119-130.
- **U-33** · P2 · effort M · source R5-05 · structural. Voice is a first-run dead end: the prerequisite is jargon, controls stay live, the composer mic is unconditional. Door reads «نقرة · لا يوجد نموذج» (a mode joined to a missing dependency); import asks for encoder/decoder/tokens found in a file manager; the mic renders in the very first chat. Evidence: 60, 59, 33 (+xml); VoicePlugin.kt:69-106; docs/31:175.
- **U-34** · P2 (R5-06, R7-05 P2; R7-09 P3) · effort M · source R5-06, R7-05, R7-09 · structural. The semantic-search/embedding prerequisite is hidden under a mislabelled «متقدم» door. Document Q&A needs a .litertlm import from «متقدم»; nothing on the Media path says so, and the door summary «البحث الدلالي غير مهيأ» reads as an error. R5-06 calls it a junk drawer that no longer holds the ruling's engine controls; R7-09 says the page is coherent and only the label is wrong (C11). Evidence: 35, 38, 27, 33 (+xml); RagPlugin.kt:59-88; strings.xml:41-42,165; ChatStore.kt:227.
- **U-36** · P2 · effort S · source R6-02 · structural. System BACK finishes onboarding from steps 2–3, contradicting «رجوع». Two back controls disagree; the platform one drops the user to the launcher and the next launch restarts at «1 من 3». Code-inferred, not captured. Evidence: 31, 32 (+xml); SirrakApp.kt:47; OnboardingScreen.kt:328-331,359-362.
- **U-40** · P2 · effort S · source R7-07 · not structural · needs-phone. Step 1 never says what the app is; it opens with a privacy essay in implementation jargon. No app name or purpose before six lines naming Hugging Face and header probing; the visible «تخطّي الآن» is the easy exit into the no-model chat. Evidence: 30 (+xml); OnboardingScreen.kt:431-440; feature/models strings:97-101.
- **U-41** · P2 · effort M · source R9-06 · structural. Onboarding composition: the primary action moves 586 px between steps and step 1 ends in a 37% void. "Where is Next" must be re-found on every step; the first screen reads as an unfinished form. Evidence: 30, 31, 32 (+xml); OnboardingScreen.kt:272-276,326,356.
- **U-42** · P2 · effort S · source R8-01 · structural. Trailing Latin values reverse inside Arabic sentences. «kB 513», «MB 36», «%100»: the unit leads the number on three surfaces, including the selected-model line at 130%. The isolation helper already exists and is used elsewhere. Evidence: 55, 64a, 67, 68 (+xml); MediaLibrarySection.kt:236; LibraryScreen.kt:1099; Accessibility.kt:53; FontScale.kt:154-157.
- **U-45** · P2 · effort S · source R8-03 · structural. Disabled attachment reasons render at 4.0–4.2:1. The only text that explains why two rows are disabled is the faintest on the sheet, at ~14 sp, and it carries the recovery step. Evidence: 53 (+xml); AttachmentUi.kt:296-301,325; DESIGN.md:119-120.
- **U-46** · P2 · effort S · source R9-01 · not structural. "Selected" is painted in two accent families. The segmented cell uses the lapis container; the selected size and pack rows 900 px below use the turquoise container, which the contract reserves for source emphasis. Evidence: 63, 62, 01 (+xml, pixel probes); Settings.kt:149; FontScale.kt:137; ThemePackPicker.kt:48.
- **U-47** · P2 · effort S · source R9-02 · not structural. The active conversation is marked by a floating coloured side rule. The state is marked twice (fill plus 3x34 dp rail) and the rail reads as a scrollbar; DESIGN forbids coloured side rules. Evidence: 52 (+xml); ChatHistory.kt:421,430-436.
- **U-48** · P2 · effort S · source R9-03 · structural. The empty chat repeats the girih mark five times and tints the hero with the action colour. Lapis stops meaning "you can act"; suggestion rows sit 10 px off the page's 20 dp margin. Evidence: 33, 12 (+xml); Common.kt:101,105; Girih.kt:40; Chat.kt:437.
- **U-50** · P2 · effort S · source R4-07 · structural. On the HF repo page, selecting a file only tints the row; the only next step is below the fold. The user taps one of three 10–12 GB files marked «لن يعمل», sees only a blue tint, and the download section sits below the probe/metadata/verdict stack; no `selected=true` state is exposed. Evidence: 23 (+xml); HfBrowseScreens.kt:493-541,845-901,745-765.

### P3

- **U-07** · P3 · effort S · source R1-08 · not structural. History rows give no sign that a conversation's last turn failed. Failed and answered conversations look identical in the drawer; the preview falls back to the user's own text and the count under-reports. Evidence: 52 (+xml); ChatHistory.kt:451-457; ChatStore.kt:1207-1214.
- **U-13** · P3 · effort S · source R2-10 (R7-02 second half) · not structural. The smaller-models dialog's rows look like text; its only labelled control is «لا». A tap on an unlabelled row starts a download; the dismiss label answers a question the dialog never asked. R7 treats this as part of its P1 recovery path; it is merged here at P3. Evidence: 16 (+xml); LibraryScreen.kt:672-751,720-734,745-749; strings.xml:328-338.
- **U-15** · P3 · effort M · source R2-09 · not structural. Imported models are named from the file name and cannot be renamed. «arabic char chat 28m q8 0 guard» is the app-bar title of the model page; two similar imports are indistinguishable. Evidence: 14b, 15b, 26 (+xml); Models.kt:212-218; ModelDetailPage.kt:78.
- **U-24** · P3 · effort S · source R3-07 · not structural. The storage line is ambiguous, unattributed, and cannot display a small import. «المساحة المستخدمة: 513 kB» with no visible item; %.0f kB means a 58 B import can never move the number — the measurement artefact behind C4. Evidence: 55, 58 (+xml); MediaLibrarySection.kt:235-237; MediaText.kt:15-21; MediaStore.kt:149-151.
- **U-29** · P3 · effort S · source R4-05 · structural. A 429 discards the known Retry-After and says "wait a little". The app knows the wait and invites an immediate retry that produces another 429. Evidence: HfClient.kt:155-159; HfBrowseSession.kt:163; HfBrowseScreens.kt:977-995; hf_strings.xml:28. (Observation-only in the aggregate; U-28 is promoted to M10 by the room.)
- **U-30** · P3 · effort S · source R4-06 · not structural. The empty state repeats the field label and hides the query example until focus. The same sentence twice; the only syntax example appears only while the field is focused. Evidence: .
- **U-35** · P3 · effort S · source R5-07 · not structural. The model page speaks engine: «الكود», bare context integers, a silent reload. Defaults "from the code"; a tap on a bare 512 reloads the engine with no busy state; the trained cap is shown, the memory consequence required by docs/31:164 is not. Evidence: 15 (+xml); ModelControlPanels.kt:107-110; ModelDetailPage.kt:142-181; strings.xml:123.
- **U-37** · P3 · effort S · source R6-05 · structural. The model step is a one-option door. «اختر نموذجك» offers one download and no import, catalogue or Library route, while the same screen names a better model. R6 marks this outside the contract only in the narrow sense (1.3). Evidence: 32 (+xml); OnboardingScreen.kt:346-352,481-507.
- **U-38** · P3 · effort S · source R6-06 · not structural. The language chosen mid-flow is applied only after finish, with no sign. Tapping English leaves the rest of setup in Arabic; the Settings control does the opposite and recreates immediately. English selection itself is not captured. Evidence: 31 (+xml); OnboardingScreen.kt:289-296,161-164; SettingsScreen.kt:161-166.
- **U-39** · P3 · effort S · source R6-07 · structural. Onboarding can never be re-run; skipped is written but never read. No reset route although the ruling places one in Advanced; nothing in chat, Library or Settings distinguishes configured from skipped. Evidence: 35, 38 (+xml); SharedPrefsModelManagerStores.kt:55-58; Onboarding.kt:17-24; docs/31:176.
- **U-43** · P3 · effort S · source R7-08 · not structural · needs-phone. At 130% one segmented option loses its outline. «نهاري» floats unbounded beside a boxed «ليلي» and a selected pill; still tappable. R9 measured the *doubled-seam* hypothesis and withdrew it — a different claim, not corroboration (C6). Evidence: 44, 45 vs 36, 34 (+xml); Settings.kt:125-171; LibraryScreen.kt:419-444.
- **U-44** · P3 · effort S · source R8-05 · not structural. The Arabic count noun is invariable («2 رسالة»). Ungrammatical for 2 and for 3–10 in the product's primary language; five of seven visible history rows. Frozen copy. Evidence: 52 (+xml); strings.xml:35; ChatHistory.kt:465.
