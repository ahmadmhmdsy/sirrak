# Plan audit — 1.5.0 must-set (M2–M10) as corrected
Auditor: read-only. Target: `aggregate/dedupe.md` §4.1 rows M1–M10, §5, §7; `pilot/README.md` last section. Rulings read: docs/31:140–209, docs/50 §4, docs/53 §0/§4.5. Date: 2026-12-04. Build under review: signed 1.4.0 (vC 20), 2e0f488; HEAD a64a1bd + docs/54 uncommitted.
Method: plan claims tested against the cited code and against the corrected evidence state; no app finding is raised and no redesign proposed. Code read only where a claim is load-bearing: `ChatStore.kt`, `ChatBudget.kt`, `LlamaCppEngine.kt`, `Panels.kt`, `LibraryScreen.kt`, `MediaLibrarySection.kt`, `MediaLibrary.kt`, `HfBrowserEnrichment.kt`, `app.json`, the Arabic string tables.

**Counts: 9 findings — P0 0 · P1 3 · P2 5 · P3 1. Fix cost: S 8 · M 1 · L 0.**

---

## 1. P1 — The corrected scope names nine items (M2–M10); §4.1 defines eight (M2–M9)

**Mechanism.** §7 states "The implementation must-set is M2–M10 (9 items); M1 is closed". §4.1's table ends at M9. The only candidate for a tenth row is the promotion candidate U-28, which §4.1 explicitly keeps out ("not Must under this rubric", row also in Should as S14) and which §7 leaves to the room ("the room decides"). A count of nine is therefore satisfiable only by promoting an item that has no row, no effort, no dependency and no acceptance — and §7 does not say it was promoted.
**Evidence.** dedupe.md:200–210 (rows M1–M9), :212 (U-28 "not Must under this rubric"), :231 (S14 = U-28 in Should), :327 ("M2–M10 (9 items)").
**Consequence.** docs/55 cannot be written from the plan without either inventing M10 or contradicting §7. If the room rules "U-28 stays Should", the corrected record's own count is false; if it rules "promote", an item enters Must with no rationale column and no acceptance, while S14 still schedules it. The cut is ambiguous at the exact point the founder will read.
**Falsification.** `grep -nE '^\| M[0-9]+ \|' build/ux-audit/review-1.5/aggregate/dedupe.md` → M1…M9 only; `grep -n 'M10' dedupe.md` → line 327 only, never a row. If an M10 row exists elsewhere in the review tree, the finding is void.
**Fix cost.** S.

## 2. P1 — M9 is a Must item whose evidence is manifest-invalid and whose sign-off is deferred to a phone run the cycle does not schedule

**Mechanism.** U-02's only rendered evidence is 49/49b/49c, all marked valid=no; 49 shows a 3-button nav bar and 49d gesture nav, so C5 concedes the mechanism may be an emulator nav-mode switch. U-02 is needs-phone=yes and M9 itself says "P1 if reproduced" and "Needs Q6 / a phone run for sign-off". The 1.5.0 evidence contract is emulator-only, needs-phone claims are tagged and "never asserted as fact" (docs/53:22–23), and the phone run is parked "with A5" with no date (docs/53:258). Q6 asks whether a new capture pass is required at all; if Q6 is answered "document the gap and accept", M9 has no admissible before/after evidence in either direction.
**Evidence.** dedupe.md:210 (M9), :281 (C5); docs/53:22–23, :258, :312 (Q6); pilot/README.md:29–32 (valid=no list) and :63 (corrections).
**Consequence.** The one P1 in Must that cannot be accepted or falsified this cycle: it either ships with a P1 claim the review forbids asserting, or becomes the release blocker after the cut is approved. A needs-phone P1 cannot be an implementation item under this rubric.
**Falsification.** Dump 49 vs 49d: if both report the same nav mode and the same `navigationBars` insets, the pack cannot separate product bug from emulator mode and the item is unverifiable as scoped. Alternatively, an emulator inset test (composer bottom bound vs `WindowInsets.navigationBars` union, in both nav modes) settles it without hardware — if such a test can be written against the current dump format, M9 is verifiable and the finding falls to a re-scope.
**Fix cost.** S.

## 3. P1 — M2's premise is arithmetically wrong: 2048 / 1536 / 512 are one identity, not three budgets, and the store's pre-flight cannot emit the refusal under shipped config

**Mechanism.** `app.json` ships `contextTokens: 2048`, `maxTokens: 512`. `ChatBudget.compute` clamps the reserve to the context and returns `promptBudget = context − reserve = 1536` (ChatBudget.kt:55–60); the meter prints `promptBudget` (ChatMeter.kt:43, seen as "/1536"), the refusal copy hardcodes the context ("نحو 2048"), and the passport's 512 is the reserve/trained bound. Three *consistent* quantities, all unlabelled. M2's goal — "one authoritative token budget" — is therefore unsatisfiable without deleting the answer reserve, and the number it adopts from the loaded engine (2048) is exactly the literal that makes the error false today. Separately, with 2048/512 the pre-flight `promptFits` allows ~1536 tokens, so a one-word prompt passes it (estimated ≈ system prompt + overhead); the refusal must come from the engine path `chunkForStatus` → `PROMPT_TOO_LONG` (LlamaCppEngine.kt:417–428), which renders the same hardcoded string (ChatScreen.kt:1186–1187). C12 leaves this open and Q1 is treated as the gate, but shipped config already excludes one of Q1's branches.
**Evidence.** app/src/main/assets/config/app.json:26–27; core/runtime/…/ChatBudget.kt:42,55–60; feature/chat/…/ChatStore.kt:88,592–598,642–655,1760; feature/chat/src/main/res/values/strings.xml:119; engine/llamacpp/…/LlamaCppEngine.kt:417–428; dedupe.md:203 (M2), :295 (C12), :307 (Q1).
**Consequence.** M2 can land, display one number, and leave the P0 reproducing through the engine with the same false 2048 — a P0 closed on an acceptance that no command checks. As scoped, the row also fixes a copying problem with a plumbing metaphor: the refusal needs the *enforced* limit in its text (typed reason carrying the number), not a single global budget. A one-word send on the 512-bound model is the only acceptance that settles it.
**Falsification.** JVM test: `ChatStore.promptFits("Hello")` with contextTokens=2048, maxTokens=512 → must return true (promptBudget 1536). If it returns false, the pre-flight is the emitter and this finding is void. Then run the shipped build with a fresh conversation and a 512-bound model: if the refusal reproduces, the string's "2048" is false regardless of emitter. `grep -n '2048' feature/chat/src/main/res/values/strings.xml` shows the literal is not interpolated.
**Fix cost.** M.

## 4. P2 — M6 does not reuse "M5's sheet"; the two Must items touch disjoint surfaces, so M6 inherits M5's open MIME decision for nothing

**Mechanism.** U-19's defect lives on the Media shelf: three import rows, three SAF pickers, and a local `AlertDialog` retention sheet fed by `pending` (MediaLibrarySection.kt:152–171, 183–223, 363–398). U-09's defect lives in the models segment: the «استيراد ملف GGUF» row inside the engine card (LibraryScreen.kt:782–799, row at 793) with its own picker callback. No composable, state or dialog is shared; the media sheet's strings and retention argument are media-specific. M5's "decision on .gguf MIME support per API" has no bearing on PDF/MD/DOCX/EPUB or images.
**Evidence.** dedupe.md:206–207; app/src/main/java/app/sirrak/MediaLibrarySection.kt:152–171, 183–223, 363–398; app/src/main/java/app/sirrak/LibraryScreen.kt:782–799.
**Consequence.** M6 — independent, P1, S/M — is sequenced behind an unresolved decision that cannot affect it, and the schedule budgets "one sheet" for two unrelated flows. If the MIME decision stalls, the document-import P1 stalls with it.
**Falsification.** Trace the call graph from the GGUF row and from the document row: if neither composable, state holder nor dialog is reachable from the other, the dependency is false. `grep -rn "media_sheet_\|library_import_gguf"` returns disjoint string families and disjoint call sites.
**Fix cost.** S.

## 5. P2 — Three Must rows depend on copy that does not exist, and the plan mis-cites the ruling: the "frozen copy" rule is docs/53 §0, while §4.5 — the section it cites — requires the exact copy table

**Mechanism.** §4.4 freezes copy "(docs/53 §4.5)" and Q3 repeats the pointer. §4.5 is "Gates and acceptance"; its deliverables require "the exact copy table" in docs/55, and the freeze sentence is in §0's hard constraints. Meanwhile M6's entire fix is format names and rejection copy, M3 needs the labelled CTA string, M5 needs format naming, M8 needs a fallback label — none is written, and §4.1 has no copy column.
**Evidence.** docs/53:24–26 (freeze, §0), :240–251 (§4.5; copy table at :249–250); dedupe.md:260 and :309 (wrong pointer), :204, :207, :209 (copy-dependent rows).
**Consequence.** The brief can satisfy every M row and still fail the ruling's own deliverable, or implementers invent Arabic/English strings that the copy lint and founder review then reject. Correcting the pointer also restores the freeze list's authority: as cited, §4.5 contains no freeze, so §4.4's do-not-touch list currently rests on a section that does not say it.
**Falsification.** Open docs/53 §4.5: its bullets are Gate 1, Gate 2, Deliverables (including the exact copy table), change brief — no freeze sentence. `grep -n 'Frozen 1.4.0 copy' docs/53-…` returns line 24, under §0.
**Fix cost.** S.

## 6. P2 — M8 adds a third visible search-row fit state, contradicting docs/50 §4.2's two-outcome hint and §4.4's "changes the input, not the copy"

**Mechanism.** docs/50 §4.2 approves exactly two hints: «لا يناسب جهازك تقديرًا» or «قد يناسب — افتح المستودع للتحقق». The search row today renders no hint when the estimate is unknown — `HfFitHint.UNKNOWN` on missing/zero capacity (HfBrowserEnrichment.kt:171–177) and a silent `UNAVAILABLE` on failure (HfBrowserEnrichment.kt:320–321). M8 would render «غير متحقَّق» there, borrowing the repo-page verdict label `hf_fit_status_unknown` (hf_strings.xml:86) — a third state with different semantics (device verdict vs unverified estimate). §4.4 itself says U-26 changes the input, not the copy.
**Evidence.** docs/50-1.4.0-scope-and-queue-decision.md:76–80; dedupe.md:209, :260; feature/models/…/HfBrowserEnrichment.kt:171–177, 320–321; feature/models/…/HfBrowseScreens.kt:303–304 (only LIKELY_FIT/NO_FIT render a hint), :665; feature/models/src/main/res/values/hf_strings.xml:86, 147–148.
**Consequence.** M8 cannot be accepted without a founder copy decision it does not request, and its "fall back to غير متحقَّق" is unimplementable as a pure input fix. Either the fallback is dropped (silence is the docs/50-compliant behaviour) or the label goes through Q3's copy table — which, per finding 5, the plan does not carry.
**Falsification.** Grep the search-row hint consumption: only `hf_search_hint_wont_fit`/`hf_search_hint_likely_fit` are rendered as hints; `hf_fit_status_unknown` is consumed only by the repo-page verdict chip. No third search-hint string exists in either locale.
**Fix cost.** S.

## 7. P2 — M1's residual (judge dark contrast from 72–76) has no owner, no threshold and no row, so the Must set can ship with dark unjudged

**Mechanism.** M1 is marked done as a capture, and its remaining task — "judge dark contrast from 72–76 and record it in the brief" — exists only inside the row's note. No M row, no acceptance and no pair list carry it. If the night pack shows a failure on a surface a Must row is about to add or re-copy (M4's chip, M6's format note, M7's receipt), there is no row to absorb the fix. U-45 (disabled reasons at 4.0–4.2:1) shows the class already exists in the light pack; the night pack is exactly where such a pair can fall further.
**Evidence.** dedupe.md:202 (M1 residual), :273 (C1), :327; docs/53:153–156 (accepted contrast evidence: "static contrast against the tokens").
**Consequence.** The release record can truthfully say "dark captured" while the contrast dimension is unjudged — the inverse of the error C1 corrected — or a late failure forces a scope change after the cut is approved. This is a gating check with no gate.
**Falsification.** Confirm no M2–M9 row names 72–76 or a ratio threshold. Then compute the night-token ratios for the pairs those rows add (chip label on container, note text on surface, receipt text on surface) against DESIGN.md:119–120; if every pair ≥ 4.5:1, the residual is bookkeeping only and the finding is P3.
**Fix cost.** S.

## 8. P2 — M4's acceptance ("opens on a model that runs") has no fixed-capacity fixture, while the pack records the usable RAM drifting 795–883 MB

**Mechanism.** The catalogue is rendered in asset order — `itemsIndexed(visible, …)` with no sort (LibraryScreen.kt:826–856) — and each card's verdict is computed from `capacity`, a live probe remembered on `queueKey` (LibraryScreen.kt:225, 683–689, 844). C15 records 883/838/795/854 MB across captures and forbids treating any one as "the" budget. An order keyed on "runs" therefore flips for entries near the threshold between launches, so "opens on a model that runs" is not a state a tester or a command can reproduce without pinning capacity.
**Evidence.** dedupe.md:205 (M4), :83 (U-08), :301 (C15); app/src/main/java/app/sirrak/LibraryScreen.kt:225, 683–689, 826–856.
**Consequence.** M4 can be implemented and still fail its own acceptance on the QA run, or pass one run and fail the next; the same defect that makes the ordering valuable (device-dependence) makes it unverifiable. The row needs a predicate plus a fixture, not just "ordering".
**Falsification.** Build the ordered list twice against fixed capacities of 795 and 883 MB; if the first visible entry differs, the acceptance is device-state dependent. Conversely, a unit test over `verdictFor` with a fixed `DeviceCapacity` that asserts "first visible entry is RUNS/TIGHT" would make the row verifiable and retire the finding.
**Fix cost.** S.

## 9. P3 — M3 is sequenced behind M2 on a guard they do not share, and its Q3 dependency contradicts §4.4's "made true, not rewritten"

**Mechanism.** M3's content is the no-model state: the chip already branches on `status is Unloaded && selected == null` and calls `navigator.select("library")`, bypassing the sheet whose no-model branch already renders the CTA (Panels.kt:89–95, 246–257), while the retry gate reads `engine.status` in `dispatch` (ChatStore.kt:592–598). M2 is the prompt-budget path (`promptFits`, ChatBudget). Different functions, different modules, no shared guard. The "Depends on Q3 for the onboarding sentence" is likewise unnecessary: §4.4 rules that the step-3 promise "must be made true, not silently rewritten", which is M3's definition, not a copy change.
**Evidence.** dedupe.md:203–204, :260; app/src/main/java/app/sirrak/Panels.kt:83–95, 246–257; feature/chat/…/ChatStore.kt:592–598.
**Consequence.** The shortest, highest-yield first-run fix (S) waits behind the P0 whose size is explicitly undecided pending Q1 — the longest-lead item gates the shortest — and an S item is made contingent on a founder copy ruling it does not need.
**Falsification.** `grep -n "promptFits\|engine.status" ChatStore.kt Panels.kt`: the two changes share no function and no symbol; M3's diff is Panels.kt plus the retry call site. If a shared guard is introduced by M2's implementation, the ordering becomes real and the finding falls.
**Fix cost.** S.

---

## What this audit did not find
No Must row violates docs/31:160–162 (Library order, downloads queue, three Media doors) or docs/50 §4.1–4.2 scope: M4 orders within the catalogue rather than adding filters or a criteria layer; M8 keeps the approved hint wording and the 8-call prefetch; M5/M6 add no endpoint and no permission. M7 is sound: `MediaLibrary.importDocument` returns a typed result that the sheet currently discards (MediaLibrarySection.kt:162–171; media/MediaLibrary.kt:281–292), so a result-driven receipt is buildable without first settling C4, and its acceptance is a dump. No missing enabling work was found for M4–M8 beyond the copy noted in finding 5.
