# The Maestro's ruling — Sirrak 1.5.0

Session SR-1.5.0-01 / target: signed 1.4.0 at `2e0f488` / 2026-12-04

## 0 / the decision — Ship 1.5.0 as a truth-and-first-run release on 2026-12-23; no polish, no search.

The plan's risk was never that it fixed too little. It was that it fixed a severity list in ledger order and called the result a journey. The release must make one path true: install, acquire a model that runs, get a receipt, ask, save.

Phase 1 proves where the «Hello» refusal is emitted before anyone changes a number: the audit shows the three figures are one identity, so a single-constant refactor can look done while the P0 still reproduces.

Scope: the P0 budget contradiction, one labelled acquisition path ordered by fit, a typed picker with guidance, a document receipt, the HF fit hint, the composer inset with a phone capture or no claim, the false «unmetered» string, and the About channel. Everything else waits with a trigger.

> A green suite is a claim about the repository. A stranger's first ten minutes are a claim about the product.

## 1 / preconditions

| check | command / evidence | state |
|---|---|---|
| clean tree | `git status --porcelain`; only docs/54 and docs/55 in flight | in flight |
| baseline gate | `scripts/release-check.ps1` at 1.4.0 — PASS, 964 tests, lint 0 errors | verified |
| refusing layer | logcat from one «Hello» turn: `prompt=… max=… n_ctx=…` | open |
| dark evidence | shots 72-76, ground #0F1416, dumps 73-76; contrast judged under AC-14 | captured |
| R4 patch | 5 counted findings + U-50; R4-04/05 observation-only | verified |
| copy table | docs/53 §0 freeze list + the exact copy table docs/53 §4.5 requires; one founder signature per string | owner action |
| capacity fixture | a fixed 795 MB budget seam for fit tests; live readings recorded, never used as the fixture | open |
| phone available | founder's Android phone with 3-button navigation, USB debugging | owner action |
| phone claims | none asserted until a physical capture exists | policy |

## Phase 1 — Diagnose the budget contradiction and freeze the copy (2026-12-04 → 2026-12-06)

- **Capture the refusal** — Run one «Hello» turn on the emulator with `logcat -s Sirrak:V` and record the line that contains `prompt=`, `max=` and `n_ctx=`. Confirm whether the emitter is the pre-flight or `LlamaCppEngine.chunkForStatus`; the shipped 2048/512 config already makes the pre-flight pass.
- **Fix the message and the emitter** — Make the refusal carry the enforced limit, not the literal 2048; label the reserve and the prompt budget where the meter shows them. Do not delete the answer reserve to force a single number.
- **Freeze the copy and the table** — Write the exact Arabic/English copy table docs/53 §4.5 requires — units, «لا», «مؤقت», plurals, the onboarding promise — and cite the freeze in docs/53 §0, not §4.5. Get one founder signature per string.

Acceptance:

- AC-1: one logcat line from a «Hello» turn names prompt, max and n_ctx; the emitter is identified in the record.
- AC-2: a «Hello» turn completes; if a too-long message is ever shown, it prints the enforced limit (not 2048) and the recovery does not re-send the same prompt.
- AC-3: the copy table is committed with the founder's decision per string and the docs/53 §0 freeze cited correctly.

## Phase 2 — Make one acquisition path that ends in a receipt (2026-12-07 → 2026-12-13)

- **No-model state** — Gate «إعادة المحاولة» on Ready; render one labelled action at the chip (the onboarding promise «احصل على نموذج» must point at a real control).
- **Catalogue order** — Order by device fit against a fixed capacity fixture, put the recommended model first with a «مناسب لجهازك» chip, and label the first card with what it is. No criteria sheet.
- **Model import** — One model-import entry, a picker filtered to accepted model types, and a pre-pick sheet that names the requirement in device terms and says what to download.
- **Fit hint** — Compute the HF hint from the runnable model file; classify projector and shard files; keep the two approved hints; when the estimate is unknown, leave the row silent — no third state.
- **Consent copy** — Remove the «عبر اتصال غير محدود» / 'unmetered' claim; the probe still asks for metered consent on the same sheet.
- **Download receipt** — Show a completed record and a readiness statement after a download, driven by the model list and engine status.
- **Channel truth** — About names the channel this artifact actually ships through (GitHub APK); a Play or F-Droid build gets its own string later.

Acceptance:

- AC-4: fresh install, no model: the chip has an action, «إعادة المحاولة» is disabled unless the engine is Ready, and a dump proves both.
- AC-5: with the fixed 795 MB fixture, the first catalogue card is runnable and labelled; the 27B-first ordering is gone and the test does not read live memory.
- AC-6: the model picker lists only accepted model types; the pre-pick sheet names the requirement in device terms.
- AC-7: a 27B fixture returns a negative hint, never «قد يناسب»; an unknown estimate renders no hint (docs/50's two approved hints only).
- AC-8: after a completed download, the Library row and the chat chip both say the model is installed/ready without a manual refresh.
- AC-9: `grep -i unmetered app/src/main/res/values*/strings.xml` returns nothing; the APK strings dump contains no such phrase.
- AC-10: About on the GitHub APK names GitHub and contains no F-Droid claim.

## Phase 3 — Receipts, type validation and the RTL claim (2026-12-14 → 2026-12-18)

- **Document import types** — Name the accepted document formats before the sheet; a .zip or mismatched file is refused with a visible reason. The media and model pickers remain separate flows.
- **Document receipt** — Replace the pre-import close with a result-driven confirmation built from the document list: name, size and «أُضيف» or a failure reason. Do not assert storage before the list shows it.
- **Composer inset** — Apply the navigation-bar inset to the chat scaffold and verify with the keyboard open; capture the same state on a physical phone with 3-button nav.
- **Bidi at the format layer** — Use the existing `bidiIsolated` helper where Latin values are interpolated: `MediaLibrarySection.kt:236`, `LibraryScreen.kt:1099`, `SettingsPlugin.kt:56-60`.
- **Dark contrast judgement** — Judge the Must surfaces against the 72-76 night captures at the 4.5:1 body threshold; record every pair and open a fix row for any failure before release.

Acceptance:

- AC-11: a .zip or mismatched document is refused with a visible reason; a saved document shows a receipt with name, size and «أُضيف», peeling back to the visible list row.
- AC-12: a physical-phone capture with the keyboard open shows the composer above the nav bar; if the capture is missing, U-02 is not claimed fixed in the release notes.
- AC-13: the three cited call sites render «513 kB» / «36 MB» / «100%» with the number on the Arabic side of the unit; screenshot at 100% and 130%.
- AC-14: every new or re-copied Must surface meets 4.5:1 in the night pack, or its failure is a named fix row before release.

## Phase 4 — Verify and run the first-contact test (2026-12-19 → 2026-12-22)

- **Gate** — Run the full gate: build, 964+ tests, lint 0 errors, copy check, release check, emulator UI regression.
- **Emulator journey** — Fresh data: no model → catalogue → download → answer → save document. Capture each step with dumps.
- **Phone journey** — Founder installs the GitHub APK on his phone; one person who has not seen the app repeats the journey with no help.

Acceptance:

- AC-15: `scripts/release-check.ps1` passes with all tests green and lint 0 errors on the 1.5.0 build.
- AC-16: the emulator journey reaches one complete answer and one saved document from fresh data, with screenshots and dumps for each state.
- AC-17: the phone stranger reaches the same two outcomes within ten minutes without ADB, and their capture is named in the evidence pack.

## Phase 5 — Release 1.5.0 (2026-12-23)

- **Artifact** — Bump to 1.5.0 (versionCode 21), build the signed libre APK, write SHA-256 sums.
- **Publish** — Tag `v1.5.0`, publish the GitHub release APK, update the site and store listing only where the release changes copy.
- **Record** — Append the release evidence and the first-contact result to the review record; no phone claim without its capture.

Acceptance:

- AC-18: the GitHub release `v1.5.0` hosts an APK whose SHA-256 matches `SHA256SUMS` and installs over 1.4.0.
- AC-19: the release notes list only outcomes with evidence rows AC-1…AC-17; anything unproven is listed as not claimed.

## 3 / what waits, and why

| item | when | the evidence that reopens it |
|---|---|---|
| P2 polish S1-S12 (row affordance, badges, hierarchy, selection idiom) | 1.5.x | the first post-release polish gate, after the first-contact result |
| HF filtering, browsing or a criteria layer | 1.5.1 | the founder reopens docs/31 Q3 with a measured user request; not this release |
| Third search-hint state «غير متحقَّق» | copy pass | a signed copy table that adds a third label; docs/50 defines two, so silence stays until then |
| Full download badge cluster (in-progress, paused, failed states) | 1.5.x | a user report that shows a download with no visible state |
| R4-07 repo-page sticky action | 1.5.x | the first repo-page dead-end report, or the next Library pass |
| Streaming stats one rate and converging ETA | 1.5.x | the engine exposes real token counts and prefill timing |
| U-02 composer inset, if the phone capture fails | 1.5.1 | a physical capture that shows the composer under the nav bar |
| Media shelf redesign and composed rows | 1.5.x | the first populated Media state, or U-19 follow-up |
| 200% text size and effective size display | accessibility pass | a system at 200% on the founder's phone |
| Arabic plurals and unit family | copy pass | a signed copy list, same gate as AC-3 |
| Dark contrast certification | this brief | judge 72-76 under AC-14; no recapture |

After release is never a sentence. It is a version and a trigger.

## 4 / task rows

| id | title | owner | scope | gate |
|---|---|---|---|---|
| T-01 | Diagnose and fix the refusal | Lead + chat/engine | logcat, emitter, typed limit, copy table | AC-1…AC-3 |
| T-02 | Acquisition path | Engineer | chat, library, models, HF, strings | AC-4…AC-10 |
| T-03 | Receipts, types, insets, RTL, dark | Engineer | media, chat scaffold, format helpers, night pairs | AC-11…AC-14 |
| T-04 | Copy sign-off | Founder | the exact table | AC-3 |
| T-05 | Verify and first contact | Lead | release-check, emulator, phone | AC-15…AC-17 |
| T-06 | Release | Lead | tag, GitHub release, site | AC-18, AC-19 |

## 5 / the run of commands

```
cd E:\android_apps\sirrak
git status --porcelain
.\gradlew.bat :app:assembleLibreRelease :app:lintLibreRelease
.\scripts\check-copy.ps1
.\scripts\validate-repo.ps1
.\scripts\release-check.ps1 -SkipBuild -Serial emulator-5556
adb -s emulator-5556 install -r app\build\outputs\apk\libre\release\app-libre-release.apk
adb -s emulator-5556 shell pm clear app.sirrak
adb -s emulator-5556 shell am start -n app.sirrak/.MainActivity
python "C:\Users\AhmadMhmoud\.agents\skills\review-room\scripts\check_session.py" build\ux-audit\review-1.5\room\session.json --html build\ux-audit\review-1.5\room\review-room-transcript.html
```

## 6 / the scope fence

- No new endpoint, permission, privacy claim, OCR claim or index claim; the offline promise and the user-started traffic rule stand.
- No HF filters, repo browsing, criteria search or a Library index; docs/31 Q3 stays closed.
- No P2 polish and no visual redesign; the Girih & Ink tokens are not extended.
- No frozen 1.4.0 string changes without the founder's signature per string; making the onboarding promise true means rendering the control, not rewriting the sentence.
- No phone, Play or battery claim from emulator evidence; a phone claim needs its capture.
- No architecture rewrite and no new module; the release is a set of state, copy and layout fixes in existing files.

## 7 / the kill-criterion — 2026-12-30 - the date the thesis is tested.

On 2026-12-30, if the unassisted stranger has not reached one complete answer and one saved document from a fresh GitHub APK within ten minutes, the correct conclusion is that 1.5.x is an acquisition release that failed its first contact.

The next release then narrows to the path that failed — model acquisition and its receipt — and adds no surface, polish or search feature until a stranger completes the path.
