# Sirrak — UI/UX review council: method and ruling for 1.5.0

**Status:** approved by the founder on 2 Dec 2026 ("approve as recommended") · method record; no code
changed · **Date:** 2 Dec 2026 · **Build under review:** signed 1.4.0 (`versionCode 20`) installed on
`emulator-5556` · **Repository:** `main` at `649cf21`

The founder asked for a review of every page of the app from a real user's first-look perspective — not
a code review and not a feature wish-list — and named three concrete concerns to test: an advanced model
search in the Library (properties/criteria), a visible and intuitive upload/import entry, and less
overload through a simple/advanced split and aggregation per section. He asked for the method to be
argued through the Qiyas council and the review room before any reviewer is spawned.

This document is that argument and its ruling. It fixes the method; it is not the findings. [docs/54](54-ui-ux-review-1.5.0-plan.md) turns the ruling into milestones and the evidence contract.

## 0. Frame and ground

**Goal.** A defensible, prioritized answer to one question per page: what makes a first-time Arabic
user's task slower, confusing, or invisible — and what should change, exactly, in 1.5.0.

**Hard constraints (given, not debated).**
- The review judges the app, not the website, the store listing or the engine internals.
- Evidence is emulator-only. Any claim that needs a real phone (touch, brightness, thumb reach,
  TalkBack at speed) is tagged `needs-phone` and never asserted as fact (FD-16 stands).
- Frozen 1.4.0 copy is not silently changed: `library_download_busy`, the queue pill, fit/estimate
  strings, the delete-failure string, the five media pairs and the neutral answer-loss copy stay
  unless a finding proves a user-visible cost.
- No new endpoints, permissions, network calls or privacy claims. No OCR/index claims.
- The review may propose new UI components; it may not implement them. Implementation is a second,
  separate approval.
- Refinement inside Girih & Ink is the default. A replacement visual world is out of scope unless
  the founder asks for it.
- Reviewers are read-only. Only the Lead writes evidence, docs and git.

**What was verified before the council met (2 Dec 2026).**
- The app is 154 `@Composable` functions across `feature/*` and `core/design`; the UI is
  state-driven (routing via `PageIds`, no NavHost), so "pages" are clusters of state-driven surfaces.
- The Library models segment has no search or filter: it is one lazy list of engine card, installed
  models and curated catalogue (`LibraryScreen.kt:758-880`). The import action is a plain row inside
  the engine card (`LibraryScreen.kt:793`, `«استيراد ملف GGUF»`); the Hugging Face door is a row
  after the whole catalogue (`LibraryScreen.kt:858-874`). The segment labels are
  `«النماذج» / «التنزيلات» / «الوسائط»` (`LibraryScreen.kt:422-424`); the media segment holds the
  media shelf and the documents shelf (`LibraryScreen.kt:950-968`).
- Search already exists in conversation history (M6, `PRODUCT.md`), and "advanced" already exists
  twice in different shapes: per-model `«الإعدادات المتقدمة»` (strings.xml:75-76) and an app-level
  `«متقدم»` page for semantic search and embedding import (`RagPlugin.kt:62-82`). The inconsistency
  is therefore a design-system question, not a missing-widget question.
- `DESIGN.md` exists (461 lines: Girih & Ink tokens, five packs) and `PRODUCT.md` exists (Abu Zaid
  primary: student, mid-range phone, bus, metered data; Sara secondary; Omar power user). docs/31
  already ruled the UX principles ("least work by default, full control on demand"; jargon glossed
  once, in place; advanced demoted, never removed; HF search a secondary door); docs/33 fixed the
  audit method (device evidence, P0-P3 backlog, re-audit acceptance). This review judges execution
  against those rulings, it does not relitigate them.
- The signed 1.4.0 APK is installed and the release assets are present; the repository is clean at
  `649cf21`. A review can start without a rebuild.

## 1. Seated roles

Core roles, each with its Qiyas duty:

| Role | Mandate | Signature question |
|---|---|---|
| The Expert (fictional composite: a mobile product designer who shipped Arabic-first utilities and watched one die of feature accretion) | Takhrij al-Manat: extract why past decisions worked; forecast second-order cost | Why did it work, and what does it cost in a year? |
| The Engineer (Compose and design-system owner) | Al-Far': own the plan and the build constraints | What is the precedent, and what is the cause? |
| The Devil's Advocate | Al-Qawadih: attack the cause, not the taste | Where does the cause break? |
| The Dumb Customer (Abu Zaid proxy, five minutes of patience) | Tahqiq al-Manat: does the cause exist for the real user? | What is in it for me, and why would I bother? |
| The Maestro | Silent judge; rules only after the argument is exhausted | — |

Two dynamic roles, both earning their seat on a dimension that can kill the review:

Role: Accessibility & RTL Auditor
Mandate: TalkBack labels and order, 48 dp targets, focus, font scale, contrast, Arabic bidi and truncation.
Signature question: "Does this survive 130 % text, one thumb, and Arabic mixed with English?"
Qiyas tool: Tahqiq al-Manat against the dump and the token file.
Red line: a claim not backed by a dump, a code reference or a measured contrast pair; "it looks fine" is rejected.

Role: Release Owner
Mandate: scope, timebox, and the 1.5.0 train.
Signature question: "What ships from this review, and what does it cost to maintain?"
Qiyas tool: Al-Far' against the release calendar.
Red line: an unbounded redesign, or a recommendation with no effort estimate.

## 2. The four ways to run the review, on trial

### Card A — one agent per page

- Al-Far': ten or eleven independent reviewers, one per page, screenshots plus code references.
- Al-Asl: docs/31's six branch audits; the review room's independent-audit hand-off.
- Al-'Illa: independent eyes catch local defects without a shared blind spot.
- Strip the incidental: docs/31's branches were read by one council with shared grounding, not by
  isolated blind agents; the audit hand-off in the room uses one independent auditor, not N. The
  cause (independence) is real; the form (page partition) is incidental.
- Conditions where it would be sound: pages are genuinely independent tasks. They are not.

### Card B — one agent per UX dimension

- Al-Far': visual, copy, navigation, accessibility, states — one owner each.
- Al-Asl: impeccable separates critique (heuristic UX) from audit (technical quality); docs/31 ran
  global invariants before its branch audits.
- Al-'Illa: a cross-cutting lens needs one owner or it becomes everybody's second job.
- Weakness: no page ownership; each lens grazes every page, so depth collapses and interaction
  context is lost. Survives only as a complement.

### Card C — one agent per journey

- Al-Far': first run, acquire a model, chat, documents, settings — one reviewer per journey.
- Al-Asl: docs/33 section 1 audited "the journey the user actually walks"; PRODUCT.md defines Abu
  Zaid's bus and metered-data context; task-based usability review is standard practice.
- Al-'Illa: users experience tasks, not screens; the founder's complaints are task failures.
- Weakness: journeys overlap pages heavily, and privacy/settings sheets belong to no journey.
  Survives as a lens, not as the structure.

### Card D — hybrid (the ruling)

- Al-Far': six page-cluster reviewers + three cross-cutting reviewers (naive first contact,
  accessibility/RTL, visual craft/consistency), one Lead-captured evidence pack, then a review-room
  adjudication and a prioritized change brief.
- Al-Asl: the docs/31 to docs/32 to docs/33 to docs/36 chain (council, build, audit, fix record),
  plus the review room's evidence ledger and no-compliments rules.
- Al-'Illa: UI defects are local in execution but recursive in pattern — the same buried action,
  density and naming problem repeats across pages — so local readers, lens owners and an adversarial
  filter are each necessary and none is sufficient.
- Noise stripped: disjoint scopes, one shared protocol, a cap of ten findings per reviewer, Lead
  dedupe, and the review room's evidence requirement.

## 3. Deliberation (tight transcript)

**Engineer v1.** "One reviewer per page, ten minutes per page, screenshots plus code references,
ninety minutes total. The founder asked per page; page ownership guarantees coverage."

**Expert.** "The boundary is wrong. The founder's two examples — search and upload — are not page
defects, they are acquisition-surface defects. A Library page reviewer sees no search and files a
local gap. A Hugging Face reviewer owns the search UI and never sees Library. Onboarding also acquires
models and Downloads completes acquisition. Ten agents produce ten local opinions about one system
failure. Card A's independence is worth paying for only where it stops a blind spot, not where it
partitions a journey."

**Dumb Customer.** "I install. Three tabs. I need a model. I open «المكتبة». No search box. The import
row is inside a card called «المحرّك», between the current model and its disk size; I do not know that
is my door. The HF row is after a list I do not understand. That is my first five minutes,
reproducible from the screens. Give me one visible entry and one place to search."

**Devil's Advocate.** "Rejects v1. Ten reviewers, ten severities, no shared rubric. A screenshot-only
agent claims interactions it never tested; a code-reading agent says 'by design' because the code did
what it intended. Mechanism: no evidence contract exists yet — no screenshot manifest, no string
table, no test for the claim 'the button is hard to find'. Evidence: no such contract in the repo;
docs/33's audit was one coherent sitting with device evidence. Consequence: a review that costs a day
and changes no decision. Falsification: run the Library page alone; if it yields fewer than six
findings each backed by a screenshot, a file:line and an exact string, the method is noise."

**Release Owner.** "Nine agents plus a review room is a project. I want a stop rule and one
deliverable, or this becomes the third UX rework before 1.5.0."

**Accessibility & RTL Auditor.** "Emulator screenshots cannot certify phone readability, and one dark
pack is not five. I will accept: static contrast against the tokens, font-scale 130/200 % captures,
dump- and code-based labels and order. I will reject: 'TalkBack is fine', 'readable in sunlight', any
claim from a single 1080x2400 frame. Those become phone tests."

**Engineer v2.** "I concede Card A: page isolation fragments a journey. I change to six clusters plus
three lenses. I concede the evidence pack: one runner captures, reviewers only read; a code-first
reviewer stops being able to defend. I refuse dimension-only: it loses ownership exactly as the Expert
said. And I refuse skipping the pilot."

**Devil's Advocate, second attack.** "v2 still has a hole: the visual reviewer will drift into
redesign, and every finding stays an opinion until it is tied to the design contract. DESIGN.md and
PRODUCT.md exist — make every finding cite a token, a doc section, or explicitly say 'outside the
contract'. And a review that produces no release cut is a museum."

**Expert, second pass.** "Then the ruling must include the cut: P0/P1/P2, effort S/M/L, 1.5.0
must/should/later, and exact Arabic/English copy proposals. A review that cannot fit a release is
scholarship, not product work."

**Maestro.** (Silent until the argument was exhausted.)

## 4. The Maestro's ruling

> Run a two-gate, evidence-first UI/UX review: pilot on Library, then nine reviewers across six page
> clusters and three cross-cutting lenses, then a review-room session whose ruling becomes a
> prioritized, implementable 1.5.0 change brief. No UI edit happens until the founder approves that
> brief.

### 4.1 Roster — every page has one owner

| # | Reviewer | Scope (all reachable states: empty / loading / full / error / scrolled) | Must answer |
|---|---|---|---|
| R1 | Chat workspace | Chat empty, streaming and answered; composer (attach, dictation); citations; model chip and doorway; token meter; answer actions; edit/resend; save-failure banners; conversation history list/search/rename/delete | Can I start, steer, attach and finish a chat without hunting? Is the Arabic/English answer surface readable? |
| R2 | Library and downloads | Models segment (engine card, import GGUF, installed and catalogue cards, fit verdicts, smaller-model dialog); downloads queue (active, paused, error, retry, adoption); model detail sheet | Where do I get a model? Where do I import mine? Do I know it fits before downloading? Can I find one by criteria? |
| R3 | Media and documents | Media shelf, viewer, transcript; document import/indexing/retry/delete; scope; citations; embedding (`.litertlm`) import in Advanced | Can I bring my files in and see where they are? Do I understand indexing and citations? |
| R4 | Hugging Face acquisition | Search empty/loading/results/error; repo page; probe; metered dialog; token card; file rows; download start | What am I searching? Do I understand repo/file choice, safety and fit before download? |
| R5 | Settings and model configuration | Settings root; appearance and five packs; language; privacy and network audit and AI reports; voice; «متقدم» and semantic search; about and licences; model manager/engine; per-model advanced controls | Can I find the one setting I need? Is "advanced" consistently hidden and named? Is the page too dense? |
| R6 | Onboarding and shell | Privacy, language, model and smoke-test steps; first session; nav bar; app-level empty, permission and error states; back behaviour | Five-minute first run: what do I get, what is expected of me, how do I get unstuck? |
| R7 | Naive first contact | Screenshots and navigation dumps only; no code, no other reviewers' notes; three timed tasks with tap counts: get a working Arabic model, find how to import something, find one setting | Where do I hunt? What do I misread from the first screen? |
| R8 | Accessibility and RTL | All clusters: labels and order via dump plus Compose semantics; 48 dp; focus; font 130/200 %; contrast from DESIGN.md tokens across packs; 720x1280 width; bidi and mixed text; truncation | Does this survive one thumb, large text and Arabic RTL? What needs a real phone? |
| R9 | Visual craft and consistency | All clusters against DESIGN.md and impeccable's critique/native audit rubric in Operate mode | Hierarchy, spacing, type scale, colour semantics, state consistency, density, drift from tokens; refine or replace per page? |

### 4.2 Evidence pack — one runner, before any reviewer starts

The Lead is the only evidence runner. This removes emulator contention and stops reviewers from
inventing states.

- Build: signed 1.4.0 (`versionCode 20`) already installed on `emulator-5556`; a fresh `pm clear`
  baseline and a seeded "lived-in" profile for full states where seeding is possible.
- Captures: Arabic RTL light (Girih & Ink) as primary; English LTR on the same page; Lapis Night for
  every key page; font 100 % and 130 % (200 % for R8); one 720x1280 width pass. Every page in its
  empty, loading, full, error and scrolled states where reachable, plus dialogs and sheets open.
- Interaction truth: `uiautomator dump` for every captured state (labels, bounds, clickability), a
  short `screenrecord` of three scripted journeys, cold-start timing (`am start -W`) and a
  `gfxinfo` scroll-jank sample.
- Manifest `manifest.csv`: page, state, locale, theme, scale, file, code reference, strings. A state
  that cannot be produced is listed as "not captured — reason"; it is never simulated.
- Evidence lives in `build/ux-audit/review-1.5/` (git-ignored). Reviewers are read-only.

### 4.3 Reviewer protocol

1. Five-second test: what page is this, what can I do, what is the primary action, what confuses me —
   written before opening code.
2. Task walkthrough on the evidence: complete the assigned task, count taps and hunts, note states.
3. Only then read code at file:line to confirm the mechanism and find invisible defects (touch
   targets, labels, colours, hardcoded strings, width).
4. Every finding follows the schema below; no compliments, no finding without an evidence pointer.

Finding schema: id, page, state, locale, screenshots, code reference, string reference, severity
P0-P3, category, user consequence, proposed change (keep/change/add/remove), simple-vs-advanced split,
effort S/M/L, confidence, falsification test, needs-phone flag. Cap: ten findings per reviewer. Every
finding cites DESIGN.md or PRODUCT.md, or is marked "outside the contract".

### 4.4 The founder's three asks become hypotheses, not assumptions

- Advanced Library search: likely criteria are fit/RAM verdict, size, task (chat, RAG, vision),
  licence, language, quant/architecture, installed vs available. Fast chips (for example «يناسب
  جهازي», «جاهز للتنزيل») plus an advanced search sheet, not a permanently crowded bar; an empty
  result state that suggests a next action. R2, R7 and R8 must prove it reduces first-look confusion
  and taps.
- Visible upload/import: one first-class import entry in the models segment, plus an import decision
  sheet naming the formats (GGUF, PDF/MD/DOCX/EPUB, image/audio, `.litertlm` embedding). It must not
  become a fourth segment or a menu maze.
- Simple vs advanced: per page, what stays on the card, what moves behind «التفاصيل» or
  «الإعدادات المتقدمة», and which jargon gets a one-line gloss. The test is that the primary action
  becomes more obvious, not merely that the screen gets emptier.

### 4.5 Gates and acceptance

- Gate 1 (pilot, Library only, sixty minutes): R2 plus R7 plus the evidence pack. Pass: at least six
  actionable findings, at least two structural (search/import/aggregation), each with a screenshot, a
  file:line and an exact string; R7's taps and time reproduce. Fail: rewrite the rubric or the
  evidence before any fan-out. The founder sees the pilot result before the rest is spent.
- Gate 2 (full pass, three hours): the remaining reviewers run; the Lead dedupes; a review-room
  session (session.json plus HTML) has the Expert, Engineer, Devil's Advocate, Dumb Customer and
  Maestro; every fatal flaw becomes a fix, a precondition, or a deferred item with a trigger.
- Deliverables: docs/55 (findings, scorecards, review-room ruling and change brief with the 1.5.0
  cut and the exact copy table), a review-room artefact folder, and the evidence pack. No code.
- The change brief feeds the 1.5.0 scope sheet; implementation starts only after a second "go".

### 4.6 What waits

| Item | When | Reopening evidence |
|---|---|---|
| Any UI implementation | After gate 2 and the founder's second approval | approved change brief with AC ids |
| Real-phone evidence (touch, brightness, TalkBack speed, thermals) | With A5, when the founder takes the build to his phone | needs-phone findings list from the review |
| Play closed testing and F-Droid MR | Still "later" | unchanged founder decision |
| Identity-level redesign | Only if the founder asks | a new brief, not a review finding |

## 5. The founder's decisions (2 Dec 2026)

The founder approved the recommendations: this method, the nine-reviewer roster, the two gates,
refinement inside Girih & Ink, Abu Zaid as the primary first-look user with Omar only for advanced
paths, the emulator evidence matrix with phone claims tagged, the two-gate output, and permission to
draft new Arabic/English copy for approval. He asked for the report and milestones to be saved, then
for work to proceed. Deliverable extras (mockups) wait until the brief; the brief plus copy table is
the first output.

## 6. What this record does not claim

- It does not claim any finding yet; it claims a method that can produce them with evidence.
- It does not claim phone-level usability; the emulator is not the founder's phone (FD-16).
- It does not replace docs/31 or docs/33; it inherits their rulings and audits execution.
- It does not authorise implementation. That is a separate approval after the change brief.
