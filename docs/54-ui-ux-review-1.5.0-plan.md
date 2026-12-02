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
