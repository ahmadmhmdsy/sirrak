# Review 1.5.0 — source artefacts

The committed record of the 1.5.0 UI/UX review: nine reviewer reports, the Lead's dedupe, an independent plan audit, and the five-role review room. The synthesis is [docs/55](../55-ui-ux-review-change-brief.md); the method and approved rulings are [docs/53](../53-ui-ux-review-council.md); the milestones are [docs/54](../54-ui-ux-review-1.5.0-plan.md).

Review complete 4 December 2026. **Awaiting the founder's second approval; no implementation has started.**

## What is here

| Path | What it records |
|---|---|
| [reports/](reports/) | The nine reports in full. R1 chat and workspace, R2 Library/downloads, R3 Media/documents, R4 Hugging Face, R5 Settings/model configuration, R6 onboarding/shell, R7 first contact, R8 accessibility/RTL, R9 visual craft. Every finding carries screenshots/dump IDs, file:line, exact strings, severity, effort, confidence, a falsification test and structural/needs-phone flags. |
| [aggregate/dedupe.md](aggregate/dedupe.md) | The Lead's merge: 66 counted findings into 50 unique causes, severity after merge, themes, the per-UID table, findings-to-UID index, conflict/evidence notes and the post-aggregation corrections. |
| [aggregate/plan-audit.md](aggregate/plan-audit.md) | An independent read-only audit of the review plan and brief plan: 9 plan-level defects (3 P1), each with a pointer and a required correction. |
| [room/session.json](room/session.json) | The review-room session in full mode: 37 blocks, five roles (Expert, Engineer, Devil's Advocate, Dumb Customer, Maestro), two rounds, the Maestro's ruling. |
| [room/ruling.md](room/ruling.md) | The ruling as written: the decision, the six fatal flaws and what each became, the must/should/later cut, phases, acceptance themes and the kill-date. |
| [room/review-room-transcript.html](room/review-room-transcript.html) | Self-contained transcript generated from session.json, for reading without the skill. |
| [room/ledger-rows.json](room/ledger-rows.json) | The 50 ledger rows as data; the source of the appendix table in docs/55. |

The protocol check for the room is the review-room skill's checker: session.json passes with "ok: session satisfies the review-room protocol (37 blocks, mode full)".

## How to read it

1. Start with [docs/55 §0 and §4](../55-ui-ux-review-change-brief.md) for the decision and what the founder is asked to approve.
2. Read [dedupe.md](aggregate/dedupe.md) for the 50 causes and the evidence behind each severity.
3. Use the reports for detail, screenshots/dump IDs and the falsification tests; use [ruling.md](room/ruling.md) for the room's reasoning.
4. Read [plan-audit.md](aggregate/plan-audit.md) for the plan-level defects the brief had to repair; docs/55 §4.1 lists what each became.

## Corrections recorded before the brief

These are kept here, not hidden:

- **R4's original shot mapping was wrong.** Shots 34/36/37/38/44 are Library first-run and Settings, not Hugging Face. R4 was re-scoped to the real HF states (09, 21, 21b) and, after re-reading the manifest, to shot 23, a valid HF repo-detail capture. That added R4-07 (U-50). R4-04/R4-05 remain code/string observations (U-28/U-29) and are not counted as observed findings.
- **R9-04 was a capture defect, not a product bug.** The three "dark theme" captures 66–68 are light. A second pass produced true Lapis Night renders 72–76 (ground #0F1416, pixel-verified; dumps for 73–76), and the night switch works when its chip is tapped accurately. No dark-mode product bug is confirmed; dark contrast is judged under AC-14.
- **R3 corrected the Lead's inference on document import.** "513 kB unchanged" is a whole-kilobyte rounding artefact, not proof of failure. The code closes the sheet before importing and discards the result, so the likely reading is silent success; persistence still needs a shelf/relaunch check.
- **rec-import.mp4 never reaches the retention sheet**; it ends in the picker. That journey rests on shot 57 and the 58 series.
- **Manifest corrected:** 97 rows, 75 valid; 66–68 valid=no; 63/64a/65a labelled 130%; 23 relabelled HF repo detail.

## Evidence not committed

Screenshots, dumps, recordings, the 97-row manifest and the gate-1 acceptance note are a local working pack at build/ux-audit/review-1.5/ (git-ignored: they are large binaries and host-specific). The committed reports cite their shot/dump IDs and the decisive file:line and exact strings, so the reasoning is checkable against the 1.4.0 source even without the captures. The signed 1.4.0 build under review was versionCode 20, commit 2e0f488; the release record is [docs/52](../52-1.4.0-release-record.md).

## Status

Review complete: 66 counted findings (+2 observations) merged into 50 causes; 27 structural; 7 needs-phone; 14 outside-contract causes. The brief proposes a nine-item 1.5.0 must-set (M2–M10, with M1 closed), a 2026-12-23 release gate and a 2026-12-30 kill-date. No code, string or asset has changed in this cycle.
