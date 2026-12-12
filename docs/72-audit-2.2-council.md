# Sirrak 2.2.0 — Qiyas Council Ruling

**Document:** `docs/72-audit-2.2-council.md`
**Council:** Qiyas Council, merged mode (مجلس القياس — الوضع المدموج: qiyas + closed council)
**Date:** 2026-12-11
**Audited artifact:** Sirrak 2.2.0 — `versionName` 2.2.0, `versionCode` 29, release commit `3de118e`, tag `v2.2.0`.
**Evidence basis:** the eight reports in `docs/audit-2.2/` — `fresh-install.md`, `journey.md`, `interaction.md`, `a11y-i18n.md`, `perf-motion.md`, `copy-claims-product.md`, `screens.md`, `state-integrity.md`. Seven seats are code/evidence-only. Device evidence here is **borrowed** from `fresh-install.md` (emulator `emulator-5558`, AVD `sirrak36`, 720×1280 @320 dpi, API 36, APK 163,209,418 B) and was not re-observed by this council. No physical phone exists for this release (`docs/60`); every device sentence in this ruling inherits that limit.
**Working-tree caveat:** the tree contains an uncommitted 2.2.1 trust patch (`versionCode` 30, changelog entry dated today). It is **unbuilt, un-run, and may still change**. Closures marked `*` are tree observations, not verified release facts. The patch is not the 2.2.0 artifact this council judged.

**Post-ruling amendment (2026-12-11, after publication).** The 2.2.1 tree caveat above is resolved: that patch was built, gated (1,304 JVM tests, 12/12 release gates) and published as `v2.2.1`; the release record is [docs/73](73-2.2.1-release-record.md). The closures marked `*` in §6 are now release facts unless that record says otherwise, and two residual items remain partial exactly as this ruling predicts (J-P0-1 owner hand-over, J-P0-2 lifetime). The ranked 2.2.2 program is unchanged.

**Second post-ruling amendment (2026-12-11, after 2.2.2 publication).** Ranked 2.2.2 program items 1, 2 and 4 are shipped in 2.2.2 (state-integrity P0-2, fresh-install C2/screens C-02, fresh-install C3/screens C-03), gated 12/12 and published as `v2.2.2`; the release record is [docs/74](74-2.2.2-release-record.md). Item 3 (J-P0-1, adopting the first-run transfer into `DownloadBridge`) and the residual of J-P0-2 remain open, as do SI-P1-3 and SI-P1-4; the §6 ranks still stand for the next release.

**Third post-ruling amendment (2026-12-11, after 2.2.3 publication).** Ranked program items 3 (`J-P0-1`, the first-run transfer adopted into `DownloadBridge` through the new `DownloadQueueService` seam) and 7 (`SI-P1-3`, an install failure named as an install failure, with zero bytes and a Download-again action) are shipped in 2.2.3, gated 12/12 and published as `v2.2.3`; the release record is [docs/75](75-2.2.3-release-record.md). The J-P0-2 residual and SI-P1-4 remain open, as does the rest of the §6 program; the ranks stand.
**Fifth post-ruling amendment (2026-12-11, after 2.2.5 publication).** Ranked program item 5 (the `J-P0-2` residual) is shipped in 2.2.5: a Lab job is app-scoped, a serialized draft (kind, status, source, text, known failure id) survives back, rotation and process death, the Lab list shows the last jobs with their real status and opens a draft's full text for copy/share, a stale RUNNING record is shown interrupted, and the audio leave guard says the run continues. Gated 12/12 and published as `v2.2.5`; the release record is [docs/77](77-2.2.5-release-record.md). All five ranked items of the §6 "work that outlives the tap" group are now closed or shipped; the remaining §6 items (J-P1-8/IX-F-09 residual, a11y P1-02, IX-F-07/SC-N-04/SC-N-08, IX-F-12/SC-N-03, IX-F-08/IX-F-10, A11Y-P1-04/06/PM-P1-2, PM-P1-1/A11Y-P1-03/CC-P1-2/3/5) stand in their ranks.

**Sixth post-ruling amendment (2026-12-11, after 2.2.6 publication).** Ranked program item 6 (the `SI-P0-1` residual) is shipped in 2.2.6: the offline-only switch now owns every transfer — it cancels an in-flight speech-model or embedding install through that owner, and the durable download queue consults the same policy before a start, parks a queued row with a sentence instead of starting a transfer that can only fail, and releases the parked queue when the mode is left — and a queue row's byte count is reconciled with the staging file that really exists after a restart, so a deleted part file shows 0 B. Gated 12/12 and published as `v2.2.6`; the release record is [docs/78](78-2.2.6-release-record.md). The remaining §6 items (A11Y-P1-02, IX-F-07/SC-N-04/SC-N-08, IX-F-12/SC-N-03, IX-F-08/IX-F-10, A11Y-P1-04/06/PM-P1-2, PM-P1-1/A11Y-P1-03/CC-P1-2/3/5) stand in their ranks.
**Fourth post-ruling amendment (2026-12-11, after 2.2.4 publication).** Ranked program item 8 (`SI-P1-4`, a restore that says nothing changed after a partial write) is shipped in 2.2.4: the move is journaled so a failed restore puts the previous data back, a non-regular target is refused before it is touched, and the archive plus 32 MiB is preflighted before extraction. Gated 12/12 and published as `v2.2.4`; the release record is [docs/76](76-2.2.4-release-record.md). The J-P0-2 residual (app-scoped Lab run and persisted draft) is now the highest-ranked open item; the rest of the `6 program stands.
**Seventh post-ruling amendment (2026-12-11, after 2.2.7 publication).** Ranked program items 9 and 10 are shipped in 2.2.7. The Lab OCR page is no longer silent outside its audio task (`A11Y-P1-02`): working, result, failure, empty extraction and copy confirmation all go through the shared `AnnounceOnce` primitive, and the visible status, failure, preview-failure and copy lines carry polite live-region semantics. A running extraction can be stopped from its own page (`IX-F-07`, `A11Y-P2-07`) through the same app-scoped run owner; «صورة أخرى» stays disabled while a run is in flight. A preview that cannot be decoded now says so (`SC-N-04`), and Lab audio re-reads speech-model availability on resume (`SC-N-08`). Gated 12/12 (1,333 JVM tests, lint 0 errors/61 warnings, UI 5/5 distances 0) and published as `v2.2.7`; the release record is [docs/79](79-2.2.7-release-record.md). The remaining §6 items — `IX-F-12`/`SC-N-03`, `IX-F-08`/`IX-F-10`, `A11Y-P1-04`/`A11Y-P1-06`/`PM-P1-2`, and `PM-P1-1`/`A11Y-P1-03`/`CC-P1-2`/`CC-P1-3`/`CC-P1-5` — stand in their ranks. No TalkBack listen was possible on this emulator image; that evidence debt is recorded in docs/79 §3 and §5.
**Eighth post-ruling amendment (2026-12-11, after 2.2.8 publication).** Ranked program items 11 and 12 are shipped in 2.2.8. Settings › Voice now treats file import, source install, model selection, delete and engine retry as one busy state (`busyAny`): every write row is disabled while it runs and carries Compose's disabled semantics, so a tap that cannot act is no longer taken and ignored (`IX-F-12`, `SC-C-16`). A failed engine load names its reason and offers an in-place retry from the card, and the chat dictation strip routes `ENGINE_LOAD_FAILED` to Settings › Voice instead of the app's notification settings while `NO_PERMISSION` keeps the app-settings door (`SC-N-03`). Cancelling the model picker is now silent, because an empty picker result is not an error (`IX-F-08`), and the download-result pending intents carry a landing key that opens Library › «التنزيلات» on cold and warm starts (`IX-F-10`). Gated 12/12 (1,338 JVM tests, lint 0 errors/61 warnings, UI 5/5 distances 0) and published as `v2.2.8`; the release record is [docs/80](80-2.2.8-release-record.md). The remaining §6 items — `A11Y-P1-04`/`A11Y-P1-06`/`PM-P1-2`, and `PM-P1-1`/`A11Y-P1-03`/`CC-P1-2`/`CC-P1-3`/`CC-P1-5` — stand in their ranks. No TalkBack listen was possible on this emulator image; that evidence debt is recorded in docs/80 §3 and §5.
**Ninth post-ruling amendment (2026-12-12, after 2.2.9 publication).** Ranked program item 13 is shipped in 2.2.9: the shared `PageScaffold` insets its body above the soft keyboard (`A11Y-P1-04`), the Lab result field sets `TextDirection.Content` so it keeps its own direction on an English UI (`A11Y-P1-06`, device-proven by an ink centroid of 0.467 in an English context versus 0.528 in an Arabic one), image preparation runs on `Dispatchers.Default` so a photo decode no longer blocks chat (`PM-P1-2`), and the Lab audio card prints its real limits instead of raw `%1``$d` placeholders (`A11Y-P2-01`). Of item 14, cold start is measured on the release build (`PM-P1-1`: 2330, 1796, 1712, 1665, 1664 ms), the store screenshots were re-captured from the final APK with per-frame provenance (`CC-P1-2`), the data-safety text now places a pasted direct-link download under the `model_download` row (`CC-P1-5`), and the version-bearing claims were re-validated (`CC-P1-3`). `A11Y-P1-03` is narrowed, not closed: `scripts/ui-regression.ps1` gained `-FontScale` and committed 1.3× and 2.0× baselines (with accessibility-text taps replacing screen fractions, which also corrected the design-scale `library-media` capture), and the 200 % artifact — «الإعدادات» ellipsized in the bottom bar — is now reproducible in the baseline but not fixed; it is carried to 2.3.0. Gated 12/12 (1,339 JVM tests, lint 0 errors/61 warnings, UI 5/5 at 1.0, 1.3 and 2.0) and published as `v2.2.9`; the release record is [docs/81](81-2.2.9-release-record.md). No TalkBack listen was possible on this emulator image, and the image has no soft keyboard, so the keyboard-inset and 200 % work carries a device-walk debt recorded in docs/81 §3 and §5.


**Purpose.** One ruling a founder can act on: what actually broke, why it broke, which analogies from the app's own history transfer, what the council refused to accept, what the eight seats had to give up, and the ordered 2.2.2 program — with a user's-eye view of the whole journey and an honest statement of what this evidence cannot prove.

**What this is not.** Not a ninth audit. Not a usability study. Not a release record. It adds no new device capture, invents no clock timing, and does not relabel another seat's grades. Where seats disagreed on severity, the disagreement is shown rather than averaged.

## How to read citations

| Prefix | Report | Prefix | Report |
|---|---|---|---|
| `FI` | `docs/audit-2.2/fresh-install.md` | `CC` | `docs/audit-2.2/copy-claims-product.md` |
| `J` | `docs/audit-2.2/journey.md` | `SC` | `docs/audit-2.2/screens.md` (`N-` new, `C-` convergent) |
| `IX` | `docs/audit-2.2/interaction.md` | `SI` | `docs/audit-2.2/state-integrity.md` |
| `A11Y` | `docs/audit-2.2/a11y-i18n.md` | `PM` | `docs/audit-2.2/perf-motion.md` |

The prefix names the **owning report**; the number is that report's own finding ID. `*` marks a closure observed in the uncommitted 2.2.1 tree. `J-P0-2` and `SI-P0-2` are different findings that happen to share a number; the prefix is always part of the name.

---

## 0. Method

Step 0 fixed the frame and the ground. The Expert stated seven invariants (§2.3). The Engineer was asked for a mechanism, not a verdict; the Devil's Advocate for the strongest surviving objection; the Naive User for the reaction of a person who has not read the code; each dynamic seat for the dimension no core seat owns. Cross-examination ran two rounds (§5.1). Qiyas was applied to the open gaps with the largest residual harm; each card had to name a real precedent from this repository, the shared cause, the condition that actually discriminates, and the conditions under which the analogy holds. Anything that survived as an objection is in §4 with its answer or its concession. The Maestro ruled last and alone (§6).

The council's own evidence rule, applied to itself: **a device claim needs a device run; a state-machine claim needs a code-path proof plus a fault-injection plan.** Seven of eight seats satisfy the second and cannot satisfy the first. That is stated again in §8 rather than hidden in a footnote.

---

## 1. Seat role cards

### 1.1 The eight audit seats (as filed)

| Seat | Mandate | Lens loaded | Evidence class | Filed |
|---|---|---|---|---|
| Fresh install | Walk the first-run path on a clean device without reading code first | Emulator evidence rules (`docs/60`), time-to-first-value | Device (the only one) | 4 (P0 1, P1 2, P2 1) |
| Journey | Follow one persona across ten phases and name the moment trust breaks | Chronological persona lens; "what did he just conclude?" | Code + evidence | 23 (P0 2, P1 8, P2 13) |
| Interaction | Trace every control to its handler and its state change | control → handler → state → surface | Code + evidence | 14 (P0 1, P1 5, P2 8) |
| Accessibility and i18n | Test semantics, hearing, scaling, direction, contrast | WCAG 2.2 AA, Compose semantics, recomputed contrast | Code + static evidence | 16 + 5 accepted (P0 1, P1 6, P2 9) |
| Performance and motion | Decide what is measured, what is merely felt, and what is absent | Measurement-or-silence; frame budget; main-thread audit | Code + prior measurements | 12 (P1 4, P2 5, P3 3) |
| Copy, claims, product | Check every user-facing claim against its source | claim → source → artifact; gate coverage | Code + files | 12 (P0 2, P1 5, P2 5) |
| Screens | Walk 45 surfaces and 450 state cells; find what no other seat framed | State-matrix lens; convergence detection | Code + evidence | 25 rows (P0 1, P1 5, P2 10, P3 9) |
| State integrity | Compare what the app displays with what it actually persisted | Persisted truth vs displayed claim; fault paths | Code + tests | 7 (P0 2, P1 2, P2 3) |

No audit seat loaded a skill: each ran the lens named above. This scribe loaded the `qiyas-council` skill; the council seats apply its tools, named in their fourth column.

### 1.2 The council

| Seat | Mandate | Signature question | Qiyas tool | Red line |
|---|---|---|---|---|
| Expert (الخبير) | State the invariants a fix must not violate | "What must stay true for any repair to be honest?" | `'illa` extraction | Will not accept a fix that satisfies the symptom by moving the lie |
| Engineer (المهندس) | Name the mechanism, the file, the order of operations | "What actually happens, line by line?" | `tanqih al-manat` | Will not accept a mechanism that cannot be tested |
| Devil's Advocate (المعترض) | Build the strongest objection before agreeing | "What is the best case that this is fine?" | `naqd`, `farq mu'aththir` | Will not accept "the gate passed" as evidence |
| Naive User (المستخدم الساذج) | React as a person who has not read the code | "What did I just conclude from that screen?" | `fasad i'tibar` | Will not accept a fix the user cannot see |
| Maestro (المايسترو) | Rank by harm, rule, and stop the argument | "What do we do first, and what do we refuse?" | `tahqiq manat` | Will not accept a plan longer than the evidence supports |
| Reliability and State | Own persistence, interruption, and displayed truth | "After a kill, what does the app still claim?" | `'adam ta'thir` | Rejects any status word not derived from the artifact |
| Accessibility | Own semantics, announcement, scaling, direction | "Who cannot complete this at all?" | `farq mu'aththir` | Rejects a fix that adds a second silent surface |
| Arabic Copy and Claims | Own wording, brand, counts, and every public sentence | "What does this sentence promise, and who checks it?" | `fasad i'tibar` | Rejects a count that is hand-copied |
| Privacy and Trust | Own the four network purposes, offline mode, and consent | "Does the switch do what its sentence says?" | `'illa` | Rejects a switch that acts on a layer that owns nothing |
| Performance | Own startup, main thread, and the difference between "slow" and "unmeasured" | "Is this measured, or is it a feeling?" | `tahqiq manat` | Rejects an architecture change justified by a feeling |

**Seating note.** The skill advises 0–3 dynamic seats. This audit's evidence spans five dimensions no core seat owns, so five are seated; the noise cost is paid by limiting each to one objection and one concession (§4, §5.2). The Maestro rules on all five.

---

## 2. Ground

### 2.1 Counts as filed

| Report | Rows | P0 | P1 | P2 | P3 | Device evidence |
|---|---|---|---|---|---|---|
| `fresh-install.md` | 4 | 1 | 2 | 1 | 0 | yes |
| `journey.md` | 23 | 2 | 8 | 13 | 0 | no (borrowed) |
| `interaction.md` | 14 | 1 | 5 | 8 | 0 | partial |
| `a11y-i18n.md` | 16 (+5 accepted) | 1 | 6 | 9 | 0 | no |
| `perf-motion.md` | 12 | 0 | 4 | 5 | 3 | no |
| `copy-claims-product.md` | 12 | 2 | 5 | 5 | 0 | no |
| `screens.md` | 25 | 1 | 5 | 10 | 9 | partial |
| `state-integrity.md` | 7 | 2 | 2 | 3 | 0 | no |
| **Total filed** | **113** | **10** | **37** | **54** | **12** | |

One internal slip worth recording: `interaction.md` files **F-11** under its P2 heading while both its body and its own tally grade it P1. This ruling uses P1, because the row states a false future about an automatic start — a truth claim, not polish.

### 2.2 Merge arithmetic

- 113 filed rows collapse to **86 distinct findings** (27 duplicate rows removed).
- Of those: **7 P0**, **30 P1**, **49 P2/P3**. The P0 and P1 tables below are complete; the P2 table is grouped into 20 clusters and names the reports holding the rest.
- Duplicates are not errors. They are the strongest signal in the audit: when four seats file the same dead button without coordinating, it is not a style question.

### 2.3 The Expert's seven invariants

1. A status word is a promise about an **artifact**, not about the code path that produced it.
2. Long work must have an owner that outlives the screen that started it — or the screen must obtain consent before destroying it.
3. A control must execute at the **owner of the state** it claims to change.
4. A remedy is honest only if its destination owns the remedy **and** the route resolves.
5. A derived claim — a count, a badge, "ready" — must be generated from its source or checked against it.
6. A failure message must name the **stage** that failed, because the remedy is chosen from the stage.
7. Evidence standard: device claim → device run; state-machine claim → code-path proof plus a fault-injection plan.

Every qiyas card in §3 is an application of one of these. Every objection in §4 is an attempt to escape one.

### 2.4 Convergence

| Defect | Seats | Canonical |
|---|---|---|
| Lab audio missing-model button dead and sent to the wrong room | `FI-C1`, `IX-F-01`, `A11Y-P0-01`, `SC-C-01` | `IX-F-01` |
| Lab audio card says «جاهز» with no speech model | `FI-C4`, `IX-F-06`, `A11Y-P1-01`, `SC-C-04` | `FI-C4` |
| Onboarding step-3 CTA below the first viewport | `FI-C2`, `SC-C-02` | `FI-C2` |
| Library › Models first viewport has no catalogue | `FI-C3`, `SC-C-03` | `FI-C3` |
| Onboarding transfer outside the persisted queue | `J-P0-1`, `SC-C-12` | `J-P0-1` |
| Offline-only leaves a phantom ACTIVE row | `SI-P0-1`, `J-P1-2` | `SI-P0-1` |
| Lab audio run dies with the page | `J-P0-2`, `SI-P2-6`, `SC-C-13` | `J-P0-2` |
| «إلغاء» reads as dead until decoding returns | `IX-F-02`, `PM-P1-4` | `IX-F-02` |
| OCR cannot be cancelled and discards a run | `IX-F-07`, `J-P2-2`, `A11Y-P2-07` | `IX-F-07` |
| Three-versus-four network purposes | `CC-P0-1`, `SC-N-02`, `CC-P1-4` | `CC-P0-1` |
| Result notification lands away from the Library | `IX-F-10`, `SC-C-06` | `IX-F-10` |
| Library downloads row does nothing | `IX-F-03`, `SC-C-14` | `IX-F-03` |
| QUEUED row promises an automatic start that will not happen | `IX-F-11`, `SI-P2-5`, `SC-C-15` | `IX-F-11` |
| Voice busy rows ignore taps silently | `IX-F-12`, `SC-C-16` | `IX-F-12` |
| Dictation picker cancel shown as an import error | `IX-F-08`, `SC-C-11` | `IX-F-08` |
| Old screenshots called the shipping build | `CC-P1-2`, `J-P2-13` | `CC-P1-2` |

### 2.5 Merged register — P0 (7 rows, residual risk order)

| # | ID | Also filed as | Gap | Status |
|---|---|---|---|---|
| 1 | `SI-P0-2` | — | Media transcripts created before 2.2 hold only the first **29.5 s** but are still `READY`; no coverage or pipeline-version field exists, the assistant indexes the fragment as the full document, and a `READY` record offers no retry. | **open** |
| 2 | `J-P0-1` | `SC-C-12` | The first-run download bypasses the persisted queue: no row, no pause, no durable resume, no Library presence, no result notification; skipping it once left a phantom transfer and a dead shade action. | partial*: skip asks first and cancels; shade action cancels a rowless transfer. Owner still absent. |
| 3 | `SI-P0-1` | `J-P1-2` | Offline-only cancelled the model downloader directly instead of through the queue owner, leaving an ACTIVE row that no service serves and blocking later starts; speech and embedding installers keep fetching. | partial*: queue owns the cancel; installers and pump are untouched. |
| 4 | `J-P0-2` | `SI-P2-6`, `SC-C-13` | A Lab audio run is composition-scoped: system back silently kills up to ten minutes of decoding and transcription and keeps no text. | partial*: leaving now asks; confirming still cancels and keeps nothing. |
| 5 | `IX-F-01` | `FI-C1`, `A11Y-P0-01`, `SC-C-01` | Missing-speech-model button pushed a page id no plugin contributes; shell closed the stack and the tap returned to the Lab list, beside a sentence naming the Library — which has no speech model. | closed*: routes to Settings › Voice; dead ids removed. |
| 6 | `CC-P0-1` | `SC-N-02`, `CC-P1-4` | About said three user-started network requests; the shipped registry has four. Privacy and onboarding each listed three. | closed*: four on all three surfaces. |
| 7 | `CC-P0-2` | — | Root `PRIVACY.md` was v2 / 1.1.0 while the hosted policy was v4 / 2.2.0. | closed*: root now v4 / 2.2.0. |

### 2.6 Merged register — P1 (30 rows)

| # | ID | Also filed as | Gap | Status |
|---|---|---|---|---|
| 1 | `FI-C2` | `SC-C-02` | Onboarding step 3: the only action sits below the first viewport at 720×1280; a user who does not scroll sees a page that reads as information. | open |
| 2 | `FI-C3` | `SC-C-03` | After «احصل على نموذج», Library › Models shows engine card, import, empty lines, notification note — and no catalogue card in the first viewport. | open |
| 3 | `J-P1-1` | — | Onboarding adopts the model through the raw downloader, not `ModelAdoptionCoordinator`: adoption can run twice, and an import failure is swallowed and overwritten by a download-failure banner. | open |
| 4 | `J-P1-8` | related: `SI-P2-6`, `IX-F-09` | Lab results are page state only; a run that finishes after navigation, a rotation, or process death leaves no result anywhere. | partial*: audio leave-guard; no persistence. |
| 5 | `J-P1-3` | — | Media transcription and document embedding still launch in the page scope; leaving the screen abandons up to ten minutes of work. | open |
| 6 | `J-P1-4` | — | Media audio has no progress, no elapsed, no cancel; the sentence is static. | open |
| 7 | `J-P1-5` | `J-P2-10` | The document chip records the file name only; after an import the composer can still say no source is attached. | open |
| 8 | `J-P1-6` | `J-P2-4` | Dictation with no speech model shows a strip with «إغلاق» only — no door to the place that installs one. | open |
| 9 | `J-P1-7` | `SC-C-07` | Backup creation is page-scoped: leaving silently abandons it; there is no cancel and no progress. | open |
| 10 | `SI-P1-3` | — | An import failure is shown as a **download** failure: generic reason, and retry restarts at zero while the row still holds ~100%. | open |
| 11 | `SI-P1-4` | — | A failed restore says «لم يتغيّر شيء» although the write phase can partially overwrite; there is no preflight and no rollback. | open |
| 12 | `FI-C4` | `IX-F-06`, `A11Y-P1-01`, `SC-C-04` | Lab audio card says «جاهز» when no speech model is installed. | closed* |
| 13 | `IX-F-02` | `PM-P1-4` | «إلغاء» does not change until the blocking platform decode returns; cancellation is not honoured at the next suspension boundary. | closed*: cancelling state plus `ensureActive`. |
| 14 | `IX-F-03` | `SC-C-14` | Library › Downloads › «على الجهاز» row had `onOpen = {}`. | closed* |
| 15 | `IX-F-04` | — | Cancel wipes the resume point with no confirmation and no statement of what is kept. | closed* |
| 16 | `IX-F-05` | `SC-C-10` | HF «عرض التنزيلات» is compiled out because `downloadsPageAvailable` is false. | closed*: segment request. |
| 17 | `IX-F-11` | `SI-P2-5`, `SC-C-15` | A QUEUED row says it starts by itself even when no download runs (metered gate). | closed* |
| 18 | `A11Y-P1-02` | — | `feature/lab` had zero live regions; Lab state changes were silent to TalkBack. | partial*: audio announcements only; OCR and copy confirmation still silent. |
| 19 | `A11Y-P1-05` | — | «يعمل دون الحاجة إلى اتصال» stated unconditionally on the Lab cards. | closed*: «يحتاج نموذجًا مرة واحدة، ثم يعمل دون اتصال». |
| 20 | `A11Y-P1-04` | — | At 200% the OCR result editor sits under the IME; the page does not consume the inset. | open |
| 21 | `A11Y-P1-06` | — | `LabResultField` forces `TextDirection.Rtl`, so an English page is laid out as Arabic. | open |
| 22 | `A11Y-P1-03` | — | The 200% claim has no artifact: the capture script has no font-scale input, the baseline is default-scale five screens, and `DESIGN.md:171` sets the bar at 1.3. | open (evidence debt) |
| 23 | `PM-P1-2` | — | Sending an image decodes it on `Dispatchers.Main.immediate`; the code comment claiming otherwise is false. | open |
| 24 | `PM-P1-1` | — | The whole composition is built on the main thread with no 2.2.0 startup measurement (1.1.0 was 6.119–7.458 s). | open |
| 25 | `PM-P1-3` | — | Model load is mislabelled «جارٍ فك ترميز الصوت…»; no elapsed or ETA on a task that ran 231.9 s. | open |
| 26 | `CC-P1-2` | `J-P2-13` | Screenshots from 1.3.0/1.4.0 are presented as the shipping build and show no Lab frame. | open: no new captures in the tree. |
| 27 | `CC-P1-1` | — | README / PRODUCT / store-README stated 1.1.0 / 1.4.0. | closed* |
| 28 | `CC-P1-3` | — | "Nothing is bundled" on six surfaces despite the shipped `ara.traineddata` (1,432,056 B). | closed* (verify all six) |
| 29 | `CC-P1-5` | — | Play data-safety sheet was dated 2.1.0 and said no model is downloaded. | closed* |
| 30 | `SC-N-01` | — | «سرّاق» ("thief") in four voice consent/read-aloud strings. | closed* |

### 2.7 Merged register — P2 (20 clusters, cut rule)

Cut rule: a P2 cluster appears here when a 2.2.2 fix touches the same surface or when one line of copy would remove it. The remaining P2/P3 findings stay in the seat reports; none blocks a release.

| # | Cluster | Reports and IDs | Why it waits |
|---|---|---|---|
| 1 | Chat CTA for an installed-but-unloaded model | `J-P2-1`, `SC-C-05` | One branch in the empty state; trust paper-cut |
| 2 | OCR during-working controls | `IX-F-07`, `J-P2-2`, `A11Y-P2-07` | Folds into the Lab bundle (§6.2 row 10) |
| 3 | OCR empty result and no retry | `J-P2-3`, `SC-C-09` | Same screen as row 2 |
| 4 | OCR preview fails silently | `SC-N-04` | Same screen as row 2 |
| 5 | Missing-model routes outside Lab | `J-P2-4` | Media and dictation doors; one shared opener |
| 6 | Speech engine-load dead end | `SC-N-03` | Needs a reason surface, not a route |
| 7 | Lab availability read once per composition | `SC-N-08` | P3; install-while-open is rare |
| 8 | Lab edited result discarded without confirm | `IX-F-09` | Fold into row 5 of §6.2 |
| 9 | Config change empties the Lab page | `IX-F-13` | Compose state restoration |
| 10 | Lab cancel copy implies a saved file | `SI-P2-7`, `A11Y-P2-06` | Copy line |
| 11 | Result notification does not land on the Library | `IX-F-10`, `SC-C-06` | §6.2 row 12 |
| 12 | Voice busy rows silently ignore taps | `IX-F-12`, `SC-C-16` | §6.2 row 11 |
| 13 | Dictation picker cancel shown as error | `IX-F-08`, `SC-C-11` | §6.2 row 12 |
| 14 | Dictation HOLD/focus and text focus | `J-P2-11`, `J-P2-12` | Design question |
| 15 | No Settings doors for notifications or storage | `J-P2-5` | Settings IA |
| 16 | Onboarding policy link, notification promise, model choice, enabled skip | `J-P2-6`, `J-P2-7`, `J-P2-8`, `SC-N-05` | Design bundle |
| 17 | Restore finish checklist and update/what's-new | `J-P2-9`, `J-P2-13` | Post-restore surface |
| 18 | Motion and perf residuals | `PM-P2-1..5`, `PM-P3-1..3`, `A11Y-P2-02..05`, `A11Y-P2-08`, `A11Y-P2-09` | PM M-1..M-7 first |
| 19 | Public copy residuals | `CC-P2-2..5` | Fold into the evidence row |
| 20 | Share, HF debounce, measurement-row guards | `SC-N-06`, `SC-N-07`, `SC-N-09`, `IX-F-14` | One-liners, no owner needed |

---

## 3. Qiyas cards

### Q1 — A status that outlives its pipeline (`SI-P0-2`, rank 1)

**Al-Far' (new case).** A transcript created before 2.2 was produced by a decoder that stored only the first 29.5 s; the record says `READY`. The screen, the assistant's index, and any answer built from that file treat the fragment as the document.

**Al-Asl (precedent).** The app already has two accepted answers to "the artifact is not what the record says". (a) Process-death repair: `DownloadBridge` re-reads the row and the bytes on disk and writes `PAUSED` with a sentence naming the kill, instead of trusting the last status (`state-integrity.md` §4.1). (b) Verification-failure reset: when the hash fails, the downloader resets the byte count to zero rather than showing 100% over a bad file (`state-integrity.md` §4.2). The founder's silent-download complaint against 1.1.0 is the same class: a transfer that reported success over an artifact it had not verified (`journey.md`, phase 1; `docs/33`).

**Al-'Illa (shared cause).** In all three, the displayed word was derived from the *record of the pipeline*, not from the *artifact the pipeline left*. The 'illa is: **a status may only be inherited from a pipeline while that pipeline's guarantee still holds; when the guarantee changes, the status must be re-derived from the artifact, or its uncertainty must be displayed.**

**Tanqih al-Manat (what actually discriminates).** The precedent's mechanism is not "add a migration" and not "add a version column". It is: *the app can still inspect the artifact, so it must*. Here it can: the only producer of a pre-2.2 audio transcript is the 29.5 s decoder, the record still identifies its source, and the transcription path can run again — the missing pieces are a coverage marker and a control, not a capability. What discriminates is whether the stored artifact's coverage is knowable at read time. It is — by the absence of a field written only by the new decoder.

**Conditions (when the analogy holds).** (1) The old artifact must be re-runnable — the engine path exists; only the row action must be added. (2) Old records must be distinguishable without migration — they are, because an optional field with a default decodes to `UNKNOWN` under `ignoreUnknownKeys = true` (`MediaStore.kt`, `state-integrity.md` §3 P0-2 fix). (3) The user must see the difference before the text is consumed — shelf badge and a re-transcribe action. (4) The stale retrieval document must be removed, or the assistant keeps quoting the fragment.

**Verdict.** The analogy holds; the fix is **not** a migration project. It is one optional field, one badge, one existing action, one deletion. The objection that it must wait for schema work (§4, O3) fails on the precedent itself.

---

### Q2 — Work that outlives the tap (`J-P0-1` residual, `J-P0-2` residual, `J-P1-3`, `J-P1-4`, `J-P1-7`)

**Al-Far'.** Five long tasks — first-run download, media transcription, document embedding, Lab audio, backup — are launched in a page's scope or in a raw downloader with no durable owner. The screen is the owner; when it dies, the work either dies silently or keeps running invisibly.

**Al-Asl.** The persisted download queue is the app's proven answer: one object owns the transfer, survives process death, repairs itself, and every surface reads it (`journey.md` phase 2; `state-integrity.md` §4.1, §4.4). Its process-death repair is one of the five B5 download/state-honesty items (`docs/40`, re-verified fixed in `state-integrity.md` §4). `AppSpeechModelInstaller` already survives page leaves by design (`state-integrity.md` §3 P2-6 note). The backup flow already tells the user to close the app and gives a typed failure rather than a silent stop.

**Al-'Illa.** **A task whose duration can exceed a screen's lifetime must be owned by something whose lifetime exceeds the screen's, or the screen must obtain explicit consent before destroying it.** The failure is not "Compose scopes are short"; it is "the app treats a screen as the owner of work it did not size".

**Tanqih.** The discriminator is *who can answer "what happened to my job?" after the screen is gone*. For the queue, the row answers. For Lab audio, nothing answers — the patch's own comment says the page "does not keep a background job that could finish into a dead composition", which is a decision to keep the loss, not to make it survivable. Consent (the 2.2.1 dialog) converts a silent loss into an accepted one; it does not create an owner. Both are needed: consent now, owner in 2.2.2.

**Conditions.** (1) The task must be resumable from a persisted descriptor — audio needs URI plus options, not PCM. (2) The result store must accept a completion after the screen is gone. (3) The UI must be able to show a job it did not start. (4) The queue already satisfies 1–3 for downloads, which is why "adopt the first-run transfer" is smaller than it looks.

**Verdict.** The council overrules the implicit design choice that page-scope is acceptable for tasks sized in minutes. The smallest honest step for 2.2.2 is one owner (queue) plus one persisted Lab draft; a general job system is not required.

---

### Q3 — A control that acts on the wrong layer (`SI-P0-1` residual, `IX-F-02`)

**Al-Far'.** The offline-only switch promised to stop network work; it called `ModelDownloader.cancel()` directly, leaving the queue's ACTIVE row and leaving the speech and embedding installers fetching. «إلغاء» promised to stop a transcription; it set a flag that the blocking decode could not observe.

**Al-Asl.** The same switch's *first* sentence — no new network requests — works, because it is enforced at the seam where requests are admitted. The queue's pause works, because it acts on the object that owns the bytes. Chat's stop works because the streaming loop checks cancellation at each chunk.

**Al-'Illa.** **A control must execute at the owner of the state it claims to change, and its effect must be observable before the state arrives.** A control that acts on a subordinate or a copy produces a UI that is honest for a moment and false afterwards.

**Tanqih.** The discriminating question is not "did the switch call something?" but "did the object that other surfaces read change?" For the model download, yes after 2.2.1. For the installers, no — they hold their own transfer. For cancel, the owner is the coroutine; the flag was read only after the decode returned.

**Conditions.** (1) Every service that can fetch must be reachable from the switch, or the switch's sentence must narrow. (2) Cancellation must be checked at a real suspension boundary, and the button must show a state before that boundary. (3) The pump must consult the same policy before starting the next row, or a queued row starts after the switch.

**Verdict.** 2.2.1 closes the model half and the visible cancel half. The residual is a completeness problem, not a new principle: **the switch must enumerate its subjects.** If it cannot, its copy must say what it actually stops.

---

### Q4 — A remedy whose destination cannot remedy (`IX-F-01`)

**Al-Far'.** The missing-speech-model button pushed `PageIds.MODELS`, which no plugin contributes; the shell closed the stack, and the reader landed back on the Lab list. The adjacent sentence named the Library — a room that cannot provide a speech model at all.

**Al-Asl.** 1.1.0's audit already recorded the same shape: a failure screen "sends the user to the room where the fix is not" (`docs/33`, cited in `interaction.md` §1). The working counter-example in the same codebase is the chat empty state, which opens the Library *and* the Library actually lists models.

**Al-'Illa.** **A remedy control is honest only if two things hold: the destination owns the remedy, and the route resolves to a page someone contributes.** Copy alone cannot fix either; a route alone cannot fix a wrong room.

**Tanqih.** The 2.2.0 code failed both at once, which is why the gate did not catch it: the test stubbed `onOpenModels` and asserted the lambda was called, so the seam was green while the host route was dead (`interaction.md` F-01 test note). The discriminating condition is whether any test traverses *from the control to the contributed page*.

**Conditions.** (1) The page id must be contributed by a plugin — now enforced by deleting the dead ids. (2) The destination must contain the installing control — Settings › Voice does; Library does not. (3) A test must assert the destination, not the callback.

**Verdict.** Closed in the tree, but **unproven until a device run presses it** (D1). The deeper lesson survives into 2.2.2: the same dead-route shape existed wherever a surface opened Library segments by page id; the new segment request is the right repair.

---

### Q5 — A derived claim that is hand-copied (`CC-P0-1`, `CC-P1-3`, `CC-P1-4`, `SC-N-01`)

**Al-Far'.** About said three requests; the registry has four. Privacy and onboarding repeated three. README repeated three. Six surfaces said nothing is bundled while `ara.traineddata` ships. The brand was misspelled in four strings.

**Al-Asl.** The endpoint registry in `app.json:47-80` is the single source; `scripts/claims.ps1` already generates the claims artefacts and `ClaimDivergenceTest` gates divergence. The contrast gate recomputes values rather than trusting a table.

**Al-'Illa.** **A derived value — a count, a "nothing bundled", a brand spelling — must be generated from its source or checked against it; a hand-copied claim drifts at the first change.** Three of the four defects are the same 'illa; the brand typo is its cheapest form (a fact copied by hand and never checked).

**Tanqih.** The precedent's mechanism is not "write the right number". It is *one source plus a check on every surface a user reads*. The 2.2.0 gate scanned the generated claims but not About's prose, not Privacy's summary, not onboarding, not README. The discriminating condition is gate coverage, not diligence.

**Conditions.** (1) The count must exist in one machine-readable place — it does. (2) The gate must scan all user-facing copies, including Markdown and store text. (3) The brand spelling must be in the same check, or it drifts again. (4) The check must fail the build, not warn.

**Verdict.** Closed in the tree for 2.2.0's instances; **the class is open** because the gate still does not scan prose. This is why the patch's own changelog can say "five dead page ids" and name three — the 'illa applies to the fix's own text.

---

### Q6 — A failure that names the wrong stage (`SI-P1-3`, `SI-P1-4`, `J-P1-1`)

**Al-Far'.** An import failure is displayed as a download failure, with a generic reason and a retry that starts at zero while the row shows ~100%. A failed restore says nothing changed although files may have been overwritten. An onboarding import failure is swallowed and replaced by a download-failure banner.

**Al-Asl.** The queue's own failure copy is the counter-example: it distinguishes "no space", "hash failed", "source refused" and names the next action. The backup flow's typed failures do the same before the write.

**Al-'Illa.** **A failure message must name the stage that failed, because the remedy is chosen from the stage.** A wrong stage sends the user to the wrong remedy — retry a download that is actually a failed import, or trust a restore that partially wrote.

**Tanqih.** The discriminator is whether the retry path and the copy are derived from the same stage enum. In `ModelAdoptionCoordinator` they are not: the failure is recorded in the download vocabulary, so both the label map and the retry assume bytes.

**Conditions.** (1) The failure must carry its stage, not just a message. (2) The label map must have an entry per stage. (3) Retry must reset the counter to the stage's start, not to zero bytes. (4) The restore path needs a preflight before it can honestly say "nothing changed".

**Verdict.** Not a copy fix. Two small enums and two small resets; the restore half additionally needs a preflight or a hedge. This is the cheapest trust repair in the P1 set and should not wait for a redesign.

---

## 4. Objection catalog

Each objection is stated in its strongest form and answered with evidence or conceded. The tool named is the qiyas objection type.

**O1 — "It is only cosmetic."** (`fasad i'tibar`)
Cosmetic is a claim about consequences, and the consequences are measured. `FI-C1` blocks the only path to speech on a fresh install and was reproduced twice on the device. `SI-P0-2` puts the word `READY` over a fragment and feeds that fragment to the assistant's answers. `CC-P0-1` makes a privacy count false on the screen where the user is deciding to trust the app. **Answered; no concession.**

**O2 — "The seats are code-only, so their severity is speculation."** (`naqd`)
Partly conceded: seven seats cannot observe a phone, and §8 lists what that costs. But the P0 claims are not perceptual. `SI-P0-2` is a decoded record plus a missing field; `SI-P0-1` is a call path; `IX-F-01` is a route resolved against a registry. The one claim that genuinely needed a device — the dead CTA — has one. **Partially conceded; ranking unchanged.**

**O3 — "P0-2 needs a data migration, so it waits for 2.3."** (`farq mu'aththir`)
The premise is false. `MediaStore` decodes with `ignoreUnknownKeys = true`; an optional `transcriptCoverage` field defaulting to `UNKNOWN` reads every old record without rewriting one. The fix is additive: field, badge, re-transcribe, delete the stale retrieval document. What *would* need migration is backfilling coverage, and the ruling explicitly does not do that. **Answered; the objection also inverts priority — this is the cheapest P0 in the set.**

**O4 — "The release gate passed 12/12 and 1,301 tests are green, so the app is fine."** (`tahqiq manat`)
The gate proves the declared paths. `aMissingSpeechModelSendsTheUserToTheLibrary` stubbed `onOpenModels` and asserted the stub — it could not see the dead page id. No test presses back on a running transcription, flips offline during a multi-file install, or reads a pre-2.2 media record. **Answered: the gate's coverage is the finding, not the defence.**

**O5 — "Users will not notice."** (`fasad i'tibar`)
The failures sit on the first-run path: the decisive onboarding button below the fold, the catalogue absent from the first viewport, the missing-model button that returns you where you started. "Not noticed" is the mechanism of the worst ones: a wrong answer built on 29.5 s of audio is noticed only as a bad answer, never as a state bug. **Answered; and silence is not mitigation.**

**O6 — "Fixing the copy is enough."** (`'adam ta'thir`)
Sometimes it is: `A11Y-P1-05`, the cancel copy, and the brand spelling are copy defects. But `IX-F-01`'s copy fix without the route would have made the sentence true about a button that still closed the stack; `SC-N-02` shows that fixing About alone would have created a new contradiction with Privacy and onboarding. **Partly conceded; each row is graded by whether the lie is in the sentence or in the state.**

**O7 — "2.2.2 can wait for 2.3; translation is the growth feature."** (`farq mu'aththir`)
2.3 inherits every surface in this ruling: model download, long-job ownership, direction handling, RTL result fields, and a copy set that has just been proven to drift by hand. The E3 gate is a three-to-four-day measurement that must run before any 2.3 commitment anyway. Shipping a new locale on top of an unverified patch multiplies the same defects by two directions. **Answered: 2.3 is neither killed nor scheduled; it is gated.**

**O8 — "The in-flight 2.2.1 already fixes all this, so the ruling is stale."** (`naqd`)
The patch is unbuilt and un-run, and it does not touch `MediaStore`, `ModelAdoptionCoordinator`, `BackupArchive`, the OCR screen, or the onboarding layout. Its own changelog lists the remaining findings and points at this document. Its closures of the route, the guard and the offline sequence depend on a device pass. Counting them as closed before that pass is exactly the 2.2.0 failure mode. **Answered.**

**O9 — "P0-2 first is alarmist; it only affects people who used media before 2.2."** (`farq mu'aththir`)
Prevalence is unknown and unknowable from the repo — conceded. But conditionality is not falsity: the record cannot distinguish full from partial for *any* record produced before the field exists, and the same failure will recur at the next pipeline change if the pattern is not fixed. The fix is the cheapest item in the program. Ranking first costs the least and removes a permanent false claim. **Prevalence conceded; rank defended.**

**O10 — "Accessibility is a separate track; reliability first."** (`fasad i'tibar`)
The Lab bundle is the counter-example: the same screen needs cancel, a preview failure reason, a persisted result, and an announcement. Shipping three of four creates a second silent surface. But the council accepts that announcements need a TalkBack listen, so they are sequenced *inside* the Lab fix, not as a parallel program. **Partly conceded; sequencing tightened.**

**O11 — "The 200% claim is a documentation issue."** (`tahqiq manat`)
Half conceded: no capture proves a break, and the code hazards are a 4-line prerequisite and RTL content. But the project's own bar is 1.3 (`DESIGN.md:171`), the store claims 200%, and `ui-regression.ps1` has no font-scale input. Either capture or correct the claim; both are honest, silence is not. **Conceded as P1 evidence debt, not as a layout emergency.**

**O12 — "Wait for a phone; then decide."** (`'adam ta'thir`)
No phone exists (`docs/60`), and waiting blocks the only open P0 indefinitely. The project already ships on emulator evidence with the limit stated (`docs/71` §7). The right response is to state the limit and keep the code-path proofs, not to suspend the ruling. **Answered.**

---

## 5. Cross-examination and forced evolution

### 5.1 Round log

| Round | Seat | Attack (tool) | Target | Outcome |
|---|---|---|---|---|
| 1 | Devil's Advocate | `naqd`: seven seats never touched a phone; severity is inferred | whole register | Partly conceded; device-dependent claims separated from code-path claims |
| 1 | Naive User | `fasad i'tibar`: "I would have deleted the app at the dead button" | `IX-F-01` | Accepted as evidence of path-blocking, not as a severity grade |
| 1 | Engineer | `tanqih`: "P0-2 is a schema change" | `SI-P0-2` | Defeated by `ignoreUnknownKeys` and the optional default; card rewritten |
| 1 | Accessibility | `farq mu'aththir`: a fix that adds confirm dialogs without live regions ships a silent dialog | Lab bundle | Accepted; announcements folded into the Lab row |
| 1 | Reliability | `'adam ta'thir`: consent is not ownership | `J-P0-2` patch design | Accepted; patch reclassified as partial, not closed |
| 2 | Expert | `'illa`: if the queue is the owner, why not route every long task through it now? | `J-P0-1` | Conceded for 2.2.2 scope: one owner for downloads, one draft for Lab; no general job system |
| 2 | Privacy | `'illa`: the switch must enumerate its subjects | `SI-P0-1` | Accepted; residual promoted from P2 to program row |
| 2 | Performance | `tahqiq`: architecture change without a 2.2.0 number is speculation | `PM-P1-1` | Accepted; measurement moved ahead of the change, not dropped |
| 2 | Maestro | `naqd`: a 57-row program is not a plan | program | 14 rows, hard stop, deferred list explicit |

### 5.2 What each seat gave up

| Seat | Gave up | Because |
|---|---|---|
| Expert | Ranking by installed-base prevalence; the claim that P0-2 is a migration | Prevalence is unknowable here; the additive field removes the schema objection |
| Engineer | A host-owned runner for every long task in 2.2.2; bundling lifecycle and announcements in one Lab change | Too large for the evidence; the queue already provides the owner pattern |
| Devil's Advocate | "Code-only seats cannot rank a P0" | Deterministic state-machine proofs are sufficient for `SI-P0-2`; kept the device demand for `IX-F-01` |
| Naive User | "Remove the Lab until it is trustworthy" | OCR is genuinely good and offline; the audio task stays but must stop lying |
| Maestro | The complete 86-finding program | A plan longer than the evidence is not a plan |
| Reliability and State | Rewriting the download layer into one queue this cycle | Enqueue-at-start plus adoption is the honest smaller step |
| Accessibility | All Lab announcements in one pass | Audio announcements are already in the patch; OCR and copy need a listen |
| Arabic Copy and Claims | Holding 2.2.1 for the count fix | It landed; the demand moves to gate coverage of prose |
| Privacy and Trust | "Offline mode is a copy fix" | It is a completeness problem across installers and the pump |
| Performance | Measuring everything before touching anything | Five cold starts gate the architecture; the image-decode move is safe without a trace |

---

## 6. Maestro verdict

### 6.1 Ranking rule

1. **Truth decay** that the user cannot detect or repair from the UI.
2. **Path blocking** on the first-run funnel.
3. **Loss of long work** the user cannot get back.
4. **Misleading state** that survives a restart or an update.
5. **Evidence debt** that lets a false claim ship.
6. **Polish**, only after 1–5.

Ties break toward the smaller honest fix. This rule is stated before the table so the order can be argued with, not just obeyed.

### 6.2 (a) The 2.2.2 program

| # | IDs | Harm | Smallest honest fix | Effort | Evidence needed |
|---|---|---|---|---|---|
| 1 | `SI-P0-2` | Permanent `READY` over 29.5 s of audio; assistant answers from the fragment; no retry from the UI | Optional `transcriptCoverage: FULL\|UNKNOWN` defaulted (no migration); badge on the media row; «إعادة التحويل» reusing the existing path; delete the stale retrieval document | S–M | Decode-an-old-record unit test; upgrade fixture on device; shelf + citation check |
| 2 | `FI-C2` / `SC-C-02` | The decisive first-run action is below the viewport; the page reads as information | Pin the action (with skip and back) in the bottom bar, or compact the device/recommendation block so it fits 720×1280 | S | Capture at 100% and 200%; no-scroll first-viewport assertion |
| 3 | `J-P0-1` residual | The only unowned transfer: no pause, no durable resume, no Library row, no result notification after process death | Enqueue through `DownloadBridge` at start (or adopt on first byte); keep inline progress as a view of the row; delete the screen-local adoption | M | Queue JVM test; device: skip, process death, shade cancel, Library row |
| 4 | `FI-C3` / `SC-C-03` | "Get a model" leads to a screen with no model visible | Move the first catalogue card above the engine/empty/notification block, or collapse the empty block | S | Capture; first-viewport assertion |
| 5 | `J-P0-2` residual, `J-P1-8`, `IX-F-09` | Back, rotation, or process death loses an edited transcript; the 2.2.1 dialog only makes the loss consented | App-scoped run plus a persisted draft (URI + text + status) shown on the Lab list; keep the leave guard; confirm on discard | L | Rotation, back, process-death device run; runner test |
| 6 | `SI-P0-1` residual | The privacy switch keeps fetching through installers and does not gate the pump | Cancel speech/embedding installs when offline-only turns on; pump and start consult the same policy; reset bytes when the part file is gone | M | Fault-injected multi-file install; monitor + queue-state assertions |
| 7 | `SI-P1-3` | Import failure is reported as a download failure; retry restarts at 0 over a ~100% row | `import_failed` reason in the map; `markFailed(bytes = 0)`; distinct notification text | S | Forced import failure; row + notification check |
| 8 | `SI-P1-4` | «لم يتغيّر شيء» can be false after a partial write | Direction-specific copy; free-space and archive preflight; write to temp and rename | M | Low-space restore; file inspection |
| 9 | `A11Y-P1-02` | The Lab is silent to TalkBack outside audio | `AnnounceOnce` plus `liveRegion` on OCR start/result/failure and the copy confirmation | S | TalkBack listen D3/D4 |
| 10 | `IX-F-07`, `SC-N-04`, `SC-N-08`, `A11Y-P2-07` | OCR cannot be cancelled; «صورة أخرى» is visible during work and discards the run; a decode failure shows nothing; availability is read once | Job handle plus cancel; disable «أخرى» while working; preview-failed line; collect availability as a flow or on resume | S–M | Device race; screenshot; install-while-open |
| 11 | `IX-F-12`, `SC-N-03` | Busy voice rows ignore taps; a failed engine load is a dead end | Disable rows and state the reason; add a reason line and retry to the load failure | S | Device busy window; forced load failure |
| 12 | `IX-F-08`, `IX-F-10` | Cancelling the picker is shown as an error; "finished" lands on the app, not the Library | Empty picker result is not a failure; notification intent selects the Library destination | S | Device: picker cancel; cold and warm notification tap |
| 13 | `A11Y-P1-04`, `A11Y-P1-06`, `PM-P1-2` | The editor sits under the keyboard; an English page is forced RTL; sending an image decodes on the main thread | `imePadding` at the page scaffold; `TextDirection.Content`; decode under `Dispatchers.Default` | S | Keyboard capture; English fixture; `gfxinfo` |
| 14 | `PM-P1-1`, `A11Y-P1-03`, `CC-P1-2`, `CC-P1-3`, `CC-P1-5` | First frame is unmeasured; the 200% claim has no artifact; screenshots and the Play sheet describe an older build | Five cold starts before any startup change; capture or correct 200%; recapture the store set from the shipping build; regenerate the site frames; correct the English-OCR line | M | `am start -W` ×5; capture provenance; gate |

**Exit criteria for 2.2.2.** Rows 1–9 closed with the evidence named in the table; rows 10–13 closed or explicitly deferred with a reason; row 14 produces artifacts, not assertions. No new feature surface ships in the same release.

**Not in 2.2.2.** `J-P1-1` (onboarding adoption) folds into row 3's owner work only if the queue change forces it; otherwise it is 2.2.3. Motion residuals (`PM-P2`/`P3`) wait for M-1..M-7. `J-P1-5` scope chip, `J-P1-6` dictation door, `J-P1-7` backup scope, `J-P2-5` Settings doors, and `A11Y-P1-03` beyond the claim correction are deferred with their IDs intact.

### 6.3 (b) What the in-flight 2.2.1 patch closes

| Closure | IDs | What changed in the tree | Verification still owed |
|---|---|---|---|
| Lab audio dead end | `IX-F-01`, `FI-C1`, `A11Y-P0-01`, `SC-C-01` | Routes to Settings › Voice; both sentences reworded; three dead page ids deleted; test renamed to the destination | D1 on device: tap, install a speech model, return, start |
| Lab audio back, cancel, announcements | `J-P0-2` (silent half), `IX-F-02`, `A11Y-P1-02` (audio) | Leave dialog on both back paths; cancelling state; `ensureActive` after decode; per-state `AnnounceOnce` | TalkBack D4; cancel latency M-5; confirm the dialog does not fire when idle |
| False ready pill | `FI-C4`, `IX-F-06`, `A11Y-P1-01`, `SC-C-04` | `lab_needs_model` plus `audioReady` | Fresh install shows «يحتاج نموذجًا»; installing while the page is open still needs N-08 |
| Arabic-Indic digits | `A11Y-P2-01`, `CC-P2-1` | Formatted limits | Card shows 10/100 in Arabic locale |
| Onboarding skip phantom | `J-P0-1` (visible half) | Confirm dialog; confirmed skip cancels the transfer | Skip mid-transfer: bytes stop, the progress notification clears, no Library row |
| Notification cancel fallback | `J-P0-1` | `DownloadService` cancels a rowless first-run transfer | Shade cancel during onboarding download; logcat + storage |
| Offline-only phantom | `SI-P0-1` (model half), `J-P1-2` | `bridge.cancel(active.id)` | Flip mid-download: row leaves ACTIVE; chip clears |
| Library downloads dead row | `IX-F-03`, `SC-C-14` | `onOpenModel` | Tap row → same detail page as النماذج |
| Cancel confirmation | `IX-F-04` | `pendingCancel` dialog; bytes-kept sentence | Cancel and pause both show the right sentence |
| Queued copy | `IX-F-11`, `SI-P2-5`, `SC-C-15` | `library_download_queued_idle` | Metered-declined row says it is waiting for a start |
| HF downloads door | `IX-F-05`, `SC-C-10` | One-shot segment request; notice names the segment | Tap opens Downloads segment, not a dead button |
| Four network purposes | `CC-P0-1`, `SC-N-02`, `CC-P1-4` | About, Privacy, onboarding all say four | Claims gate scans all three; no "three" remains |
| Brand spelling | `SC-N-01` | Four voice strings plus the onboarding kasra | Copy check for the brand term |
| Beyond the brief: audio summary, root policy, repo truth pass | `A11Y-P1-05`, `CC-P0-2`, `CC-P1-1`, `CC-P1-3`, `CC-P1-5` | Qualified offline sentence; `PRIVACY.md` v4; README/PRODUCT/store/website/dist | Review the prose diff; check no claim outran its source |

**Not closed by this patch, despite any optimism:** `SI-P0-2`, `FI-C2`, `FI-C3`, `J-P1-1`, `J-P1-3`–`J-P1-8`, `SI-P1-3`, `SI-P1-4`, `PM-P1-1`–`P1-3`, `A11Y-P1-04`, `A11Y-P1-06`, OCR silence, OCR cancel/preview, notification tap, dictation picker, voice busy rows, Lab availability, speech-load dead end, and the `J-P0-1` owner. Two claims in the patch's own changelog are not visible in the diff as closures this council can verify: the exact cancel latency and "the Lab speaks to TalkBack" beyond audio. Treat both as claims to test.

A small but instructive defect in the patch text: its changelog says "five dead page ids" and names three (`Pages.kt` removes `MODELS`, `DOWNLOADS`, `MEDIA`). The count is hand-written; that is Q5's 'illa surviving inside the fix. Correct before the release record.

### 6.4 (c) Next feature: 2.3 translation

**Decision: 2.3 stays behind the E3 measured gate, and no new feature surface ships until the 2.2.2 reliability list is closed.** The copy seat's Mission C already fixed the gate: 60 sentences across MSA, Iraqi and English, four systems, chrF and COMET plus a blind 1–5 usability rating, "within about 3 COMET of the chat baseline and at least 80% usable" (`copy-claims-product.md` Mission C). Translation is not killed; it is conditional.

**What would reopen the feature track:**
1. 2.2.1 is built and device-verified on D1 plus the skip and offline sequences, so the trust patch is a fact rather than a diff.
2. 2.2.2 rows 1–9 are closed with the evidence in §6.2, and rows 10–13 are closed or explicitly deferred.
3. The E3 run is pre-registered and complete, with the threshold published before the scores.
4. The design covers mixed-direction output (`A11Y-P1-06`), long-job ownership (`J-P1-3`/`J-P1-4`), and the download path a translation model would need — otherwise 2.3 recreates `J-P0-1` in a second locale.
5. The chat-to-Lab OCR shortcut (copy seat's rank 2) is either taken as a small 2.2.x win or explicitly dropped; it may not displace the gate.

If those five hold, 2.3 opens. If any fails, the answer is "not yet", not "smaller 2.3".

### 6.5 (d) Step Zero — what would overturn this verdict

The verdict is falsifiable, and cheaply. The Maestro names the observations in advance:

| Observation | If observed | Consequence |
|---|---|---|
| A device run of the 2.2.1 build opens Settings › Voice from D1, installs a speech model, returns and starts; skip mid-download cancels with confirmation; shade cancel stops bytes | all pass | §6.3's first three closures become verified; §6.2 rows 3 and 6 shrink but do not vanish (owner and installer completeness remain) |
| A pre-2.2 media record on a device upgraded to 2.2.0 already shows a coverage warning or refuses to read the old transcript | observed | `SI-P0-2` drops from rank 1 to a unit-test hardening, and row 1 is re-ranked below `FI-C2` |
| A fault-injected import failure in 2.2.0 already shows a specific install reason | observed | `SI-P1-3` drops out of the program |
| Five cold starts with `am start -W` show TotalTime ≤ ~2 s and no still-icon over ~1 s | observed | `PM-P1-1` becomes a budget note, not a program row |
| A TalkBack listen shows OCR announces start and result in 2.2.0 | observed | `A11Y-P1-02` narrows to copy confirmation only |
| A repo-wide search finds a migration or read-time guard that marks old transcripts | observed | The Q1 card's factual premise is wrong and the ruling is withdrawn on that point |

The first row is the one to run today. The second is the one that decides rank 1. The others adjust the tail, not the verdict. **Nothing in this list can be settled by argument; each is one command or one tap.**

---

## 7. THE USER LENS

The founder's requirement: stop reading like an auditor and walk the app as the man who installed it. One persona, offline-first, Arabic UI, system locale en-US, 720×1280, on the only device that exists. Every row below is anchored to a finding or to an observation the seats verified as good; none is invented.

### 7.1 The journey at a glance

| Phase | What he sees | Best reading | Worst reading | Verdict | Gap | Smallest fix |
|---|---|---|---|---|---|---|
| 1. Install, first launch | Splash icon, then «خصوصيتك أولًا» with three notes, «التالي», «تخطّي الآن»; no policy link, no one-line purpose | "Private assistant. I can skip." | "A privacy lecture; what does it do?" | weak | `PM-P1-1`, `J-P2-6` | One purpose line plus a policy link; measure cold start |
| 2. Onboarding download | Step 3 prose, device facts, recommendation; the action only after a scroll; progress, then only skip; shade notification | "It tells me the price of offline." | "There is no button — this page is information." | bad | `FI-C2`, `J-P0-1`, `J-P1-1` | CTA in the first viewport; one owner for the transfer |
| 3. Library download | Empty Downloads; cards with size, fit, licence; metered dialog; PAUSED after a kill with a sentence | "A real download manager." | "Cancel threw away my progress." | good with defects | `IX-F-04`, `IX-F-11`, `SI-P1-3` | Label the stage; keep bytes on pause |
| 4. First chat | Promise, starters, «احصل على نموذج»; staged status with elapsed, speed, ETA; stop keeps partial; save banner | "It works and it does not fake finishing." | "It asks for a model I already downloaded." | good | `J-P2-1`, `PM-P1-2` | Branch on installed-but-unloaded |
| 5. Dictation | Mic, rationale, system dialog, timer and level, transcribe strip, appended text | "It appended, it did not wipe my sentence." | "Which settings? There is no model and no door." | mixed | `J-P1-6`, `IX-F-08`, `J-P2-11` | A door in the strip; picker cancel is not an error |
| 6. Document and media import | «اسأل عن مستند», picker with reasons, citation chips, keep/temporary sheet; media audio with a static sentence | "I can give it my files and check its claims." | "I imported it and it says no sources." | mixed | `J-P1-5`, `J-P1-3`, `J-P1-4` | Record the attachment, not the name; progress and cancel |
| 7. Library browsing | Models: engine, import, empty lines, note, then cards; Downloads; Media shelf | "Ah, here they are." | "There is nothing to download." | bad first screen | `FI-C3`, `IX-F-03` | First card up; make the installed row open |
| 8. Lab OCR | Two cards; pick or camera; working spinner; «صورة أخرى» still visible; editable result; empty result in error colour | "A real offline reader." | "I cancelled — did I?" | mixed | `IX-F-07`, `SC-N-04`, `J-P2-3` | Cancel; disable "another" while working; say why the preview is blank |
| 9. Lab audio | «جاهز» in 2.2.0; missing-model page with a dead button; part i of n; cancel; done; back loses all | "In control of a long task for the first time." | "The button is broken and I lost ten minutes." | worst in 2.2.0 | `IX-F-01`, `J-P0-2`, `SC-N-08` | Route, guard, persist |
| 10. Settings / Voice | Doors with live values; add model, variants, installs; busy rows look enabled; failed load with no reason | "Settings tells me the state." | "Taps work only sometimes." | mixed | `IX-F-12`, `SC-N-03` | Disable and explain; retry the load |
| 11. Privacy | Offline switch and description; network audit with four purposes and a log; local AI report; policy links | "This page proves the promise." | "I turned it off and it still downloads." | strong page, two lies | `SI-P0-1`, `CC-P0-1` | Enumerate the switch's subjects; keep the count generated |
| 12. Update and return | No update check or what's new; queue repaired to PAUSED; interrupted turn; Lab result gone; backup with close-app step, no post-restore checklist | "It remembered and it told me the truth." | "It forgot my transcript and never said what changed." | mixed | `SI-P0-2`, `J-P1-7`, `J-P2-9` | Coverage badge; a finish checklist |

### 7.2 Phase notes

**Phase 1 — install and first launch.** The splash is a centred icon on `#F7F3EA`; in night mode a pale frame appears before the dark surface (`PM-P2-3`). Onboarding step 1 is a body and three short notes, with two actions. Nothing says what the app does in one sentence, and no policy link is reachable from the screen that asks for trust (`J-P2-6`). The Naive User's note: *"I have installed a vault, not an assistant."* Step 2 is the clearest screen in onboarding — it explains the trade honestly — which is why the step-3 failure in the next phase is so costly: the app has already earned attention.

**Phase 2 — onboarding model download.** The content is good: device facts, a recommendation, the price of offline in bytes and time. Then the only action is below the first viewport (`FI-C2`), and the page has no scroll affordance; a user who treats it as a summary has no way forward. Once started, progress is visible, but the transfer belongs to the screen: skipping leaves it running (2.2.0), the shade «إلغاء» does nothing, and process death leaves no row and no notice (`J-P0-1`). The 2.2.1 tree fixes the visible half; the owner is still missing. The Naive User's note: *"I scrolled by accident and found the button."*

**Phase 3 — Library download.** This is the app's best trust surface. Cards state size, fit and licence; the metered dialog is explicit; a process kill is repaired to `PAUSED` with a sentence naming the kill, not a silent restart (`state-integrity.md` §4.1); hash failure resets bytes instead of showing 100% over a bad file. Two paper-cuts remain: cancel wipes the resume point without asking (`IX-F-04`), and a queued row can promise an automatic start that will not happen (`IX-F-11`). The first is now a dialog; the second now has an idle sentence. The deeper P1 sits one layer down: an import failure is reported in download vocabulary, with a retry that restarts at zero (`SI-P1-3`).

**Phase 4 — first chat.** The strongest surface in the product. Staged status names the stage and the clock; stop leaves the partial answer with continue and retry; a too-long prompt names the budget and the remedy; a save failure offers retry and export. The one wrong moment is the empty state telling a user to get a model that is installed but not loaded (`J-P2-1`). The one main-thread risk is a photo send (`PM-P1-2`). The Naive User's note: *"It behaves like something that knows it is slow."*

**Phase 5 — dictation.** The append behaviour is the right call and the timer plus level makes the wait legible. With no speech model, the strip offers only «إغلاق» (`J-P1-6`), so the user must guess that Settings › Voice is the door. The picker's cancel is rendered as «لم يتم اختيار ملفات.» (`IX-F-08`), which reads as a failure for an intentional action. HOLD mode can record without a hold (`J-P2-11`) and the text does not take focus (`J-P2-12`). The Naive User's note: *"Half of this screen works; the other half asks me to know the app."*

**Phase 6 — document and media import.** The document path explains embeddings, shows refusal reasons, and citation chips open the excerpt — a genuine win. Two failures: the composer chip records only the file name, so after an import the screen can still say no source is attached (`J-P1-5`); and audio transcription launches in the page scope with no progress and no cancel (`J-P1-3`, `J-P1-4`). The audio sheet explains keep versus temporary well, then shows a static sentence on a task that can run for minutes. The Naive User's note: *"Did it start? Should I wait?"*

**Phase 7 — Library browsing.** The Models segment opens with the engine card, the import row, two empty lines and a notification note; the catalogue is below all of it (`FI-C3`). A user who arrived from «احصل على نموذج» sees no model to get. Below that fold the cards are informative and the Downloads segment is honest. The installed downloads row used to do nothing (`IX-F-03`, closed in the tree); the notification tap still lands on the app rather than the Library (`IX-F-10`). The Naive User's note: *"I came here to download something and the page is about not downloading."*

**Phase 8 — Lab OCR.** Picking an image, running it, and editing the result is the product's most convincing offline demo; the result is editable, copyable and shareable, and the 2.9–3.2 s measured run is acceptable. But «صورة أخرى» is visible while the job runs and throws the run away (`IX-F-07`), there is no cancel, a decode failure leaves a blank preview with no words (`SC-N-04`), an empty extraction is shown in error colour with no retry (`J-P2-3`), and the page's phases are silent to TalkBack (`A11Y-P1-02`). The Naive User's note: *"I pressed the wrong button and it started over."*

**Phase 9 — Lab audio.** In 2.2.0 this is the worst surface: the card says «جاهز» with no model, and the button on the missing-model page pushed a page id no plugin contributes, so the tap returned the reader to the Lab list — beside a sentence naming the Library, which has no speech model (`IX-F-01`). Running a real file works and reports chunk progress («الجزء 3 من 28»), but back kills the run silently (`J-P0-2`), cancel looks dead until the decode returns (`IX-F-02`), and availability is read once per composition, so installing a model while the page is open does not change the card (`SC-N-08`). The 2.2.1 tree fixes the route, the guard, the cancel state and the announcements; it still keeps no result after the page dies. The Naive User's note: *"The scariest screen in the app, because it is the one that costs the most time."*

**Phase 10 — Settings and Voice.** Doors show live values, which is rare and good. Two silent failures remain: busy voice rows look enabled and ignore taps (`IX-F-12`), and a failed engine load offers no reason and no retry (`SC-N-03`). There is no notifications door and no storage door (`J-P2-5`), so a user who wants to stop the shade or reclaim a model's space has to know Android settings. The Naive User's note: *"Everything here looks pressable, and half of it is."*

**Phase 11 — Privacy.** The best *evidence* surface in the app: the switch, its description, the four-purpose audit, the declared-endpoint table and the on-device request log. It is undermined by two state defects, not by design: the offline switch left a phantom ACTIVE download and did not stop installers (`SI-P0-1`), and the three-versus-four count contradicted itself across About, Privacy and onboarding (`CC-P0-1`). The 2.2.1 tree closes the model cancel and the count; the installers and the pump remain. The Naive User's note: *"This is the page that made me trust it, and the page that made me doubt it."*

**Phase 12 — update and return.** There is no update check and no what's-new surface (`J-P2-13`); the store still shows the three-tab build and no Lab frame (`CC-P1-2`). Return behaviour is a mix: downloads are repaired and named, chat turns are marked interrupted, backups explain the close-app step — but a Lab result dies with the page (`J-P1-8`), a restore leaves no checklist (`J-P2-9`), and a pre-2.2 transcript comes back as if it were whole (`SI-P0-2`). The Naive User's note: *"It remembers the download and forgets the work."*

---

## 8. Honest limits

- **Seven of eight seats read code, tests, strings and docs; only `fresh-install.md` touched a device.** All device sentences in this ruling are borrowed from it.
- **No physical phone exists for 2.2.0** (`docs/60`). No thermal, battery, voice-quality, real-mic or real-SD claim is made or implied.
- **No TalkBack listening.** The a11y seat read semantics, grepped live regions and recomputed contrast; it did not hear a screen. The 2.2.1 announcements are code-reviewed, not listened to.
- **No 200% capture, no IME capture, no frame trace, no fault injection.** `IX-F-02`'s 16 s refusal, the OCR cancel race, the restore partial-write path and the install-while-open claim are code-path inferences, not observations.
- **No startup measurement for 2.2.0.** The 1.1.0 numbers (6.119–7.458 s) are historical, not current.
- **Installed-base prevalence of pre-2.2 media transcripts is unknowable from the repo.** `SI-P0-2`'s prevalence is unknown; its mechanism is not.
- **The 2.2.1 tree is unbuilt and moving.** Every `*` is an observation that can change before release; none is a release fact.
- **What remains unproven:** the D1 route on a device; cancel latency after the decode boundary; whether the leave dialog fires when idle; OCR announcements after the fix; 200% reflow; the import-failure string path; restore partial-write recovery; tab-state preservation; the night flash duration; the memory envelope on a low-RAM device (the 745 MB audio upper bound is not a low-RAM measurement); and the E3 translation threshold.

---

## 9. Closing

The 2.2.0 app is not broken; it is an app that tells the truth in most places and lies in a few, and the lies are concentrated where the user has the least ability to check: a first-run transfer no queue owns, a page that says «جاهز» over a missing model, a button that returns you where you started, a transcript that says `READY` over 29.5 s of audio, and a failure that names the wrong stage. The 2.2.1 patch removes the loudest of these and converts one silent loss into a consented one; it is unbuilt and unverified, and it does not touch the quietest lie of all. The council therefore ranks the transcript-coverage repair first — not because it is the most visible, but because it is the only defect that turns into a wrong answer with no screen able to reveal it, and because it costs one field, one badge, one existing action and one deletion. Everything else can be argued about in order; this one cannot be argued into second place without evidence that the code does not contain.

**First action, today:** build the 2.2.1 tree, install it on `emulator-5558`, and run three sequences before writing another line of feature or fix code — D1 (missing speech model → Settings › Voice → install → return → start), skip-during-download (bytes stop, the progress notification clears, no Library row), and offline-during-install (the switch stops the remaining fetches and the row leaves ACTIVE). Record what passes; whatever fails becomes row 3 or row 6 of §6.2 with evidence attached. Then open the 2.2.2 branch with `SI-P0-2` as its first commit.
