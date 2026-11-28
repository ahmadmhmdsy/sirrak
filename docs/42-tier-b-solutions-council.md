# 42 — Tier B solutions: Qiyas Council ruling (Mode C)

**Date:** 28 Nov 2026 · **Mode:** C (Qiyas + closed council) · **Chair:** the Maestro, silent until §6 · **Language:** English (UI copy stays verbatim in the locale it ships in)

**Scope:** Tier B of [docs/40](40-issue-backlog-by-tier.md) — **B1** P0-5 save-failure testing, **B2** P1-10 citation numbers after reload, **B3** P1-09 stopped marker after reload, **B4** P1-04 onboarding auto-resume, **B5** download/state honesty long tail, **B6** TIGHT-dialog ghost.

**Constraints carried in**

1. Founder policy **FD-5**: Arabic-first; every other locale first-class with its own native content; **no hardcoding**; locale-driven mechanisms that other sections can reuse.
2. Founder process **FD-6**: per-tier option sets with a council ruling, then one combined implementation plan; **no implementation before every tier is approved (FD-4)**.
3. 1.1.2 (Tier A) is approved and sits *ahead* of this tier; B2/B3 change the transcript format and cannot ride in a UX patch, so this tier lands in the next train (1.2.0) unless the founder explicitly merges the trains.
4. Every new string ships in both locales from resources; no user-visible English in Arabic UI or Arabic in English UI beyond the labelled content case decided in A5.

## 1. Recheck before the room (what is actually still true)

The audit list is a year of small findings; two of the six are already smaller than the backlog says, and two sub-items of B5 are already fixed in 1.1.0. The council worked from the rechecked state, not the old text.

| Item | Recheck | Verdict |
|---|---|---|
| **B1** | The save path is real: [ChatStore.kt:1107-1133] writes through the library, stores the failed result in the SaveFailure state ([ChatStore.kt:262]), and [ChatScreen.kt:906-929] renders the banner with retry ([ChatStore.kt:1136]) and export ([ChatStore.kt:1142]). The harness flag -TrySaveFailure no longer exists in code (docs only), so nothing can force the failure today. The suite has fake ConversationLibrary seams ([ChatStoreConversationsTest.kt:54]) but **no save-failure test** (grep: zero hits in feature/chat/src/test). | **Open — test seam exists, forcing mechanism missing** |
| **B2** | Live answers keep exact numbers: Item.Assistant.citationNumbers ([ChatStore.kt:159]) feeds the chips ([ChatScreen.kt:372-390]). The durable ChatTurn has **no** number field ([Contracts.kt:49-54]); turnOf ([ChatStore.kt:1045-1055]) drops numbers, retrieved-label and flags; restore ([ChatStore.kt:326-341]) has no way to give them back. Reloaded turns fall back to citedNumbersIn, which is explicitly the last resort ([AnswerText.kt:79-96]). | **Confirmed — persistence gap, not a rendering bug** |
| **B3** | Same shape: stopped/truncated live on the UI item ([ChatStore.kt:146-161]), are dropped by turnOf, and ChatTurn has no field for them. The existing comment already admits the compromise ([ChatStore.kt:1096-1099]). | **Confirmed — same one change as B2** |
| **B2/B3 format** | The backlog said "schema v2 with migration". The recheck says **no migration is needed**: the transcript DTO already carries schemaVersion ([FileConversationLibrary.kt:496-530]), the JSON decoder is ignoreUnknownKeys ([FileConversationLibrary.kt:61-64]), and kotlinx defaults let old files decode with the new fields absent while new files stay readable by the old build. Additive optional keys are forward and backward compatible — the "v2" is a version stamp, not a migration project. | **Backlog overstated the risk** |
| **B4** | Onboarding calls ModelDownloader directly ([OnboardingScreen.kt:97, 143]) and cannot reach the app-module queue (the file says so at [OnboardingScreen.kt:84-86]); retry exists only as a tap ([OnboardingScreen.kt:155-163]). The queue path's auto-resume fix (registerDefaultNetworkCallback) never reached this screen. | **Confirmed — two download paths, only one resumes** |
| **B5** | Of the audit's download-honesty list: **raw English rejection codes — fixed** (downloadReasonLabel maps every known code and falls back to a localized generic, [LibraryScreen.kt:1020-1037]); **completed download vanishes — fixed** (ModelAdoptionCoordinator emits Installed/Failed and the Library shows the adoption banner, [ModelAdoptionCoordinator.kt:29-72], [LibraryScreen.kt:308-309, 949-956]). Remaining: **verifying row has no cancel** ([LibraryScreen.kt:891] — ProgressLine only); **unknown size reads 0 % forever** (fraction is 0 when totalBytes <= 0, [Downloads.kt:36-48]; the row still prints "0 % · 0 B من 0 B"); **process death now becomes PAUSED with bytes intact but is indistinguishable from a user pause** ([DownloadBridge.kt:140-161]); **engine load failure shows a generic line while the reason code exists** (EngineStatus.Failed(reason), [Models.kt:36-41]; the UI prints engine_status_failed only, [Panels.kt:73, 104]); **blocked fit verdict is a dead end** (button disabled, no remedy, [LibraryScreen.kt:783-788]). | **2 items already fixed; 5 real, all small** |
| **B6** | The TIGHT dialog is a plain AlertDialog over tightEntry with onDismissRequest ([LibraryScreen.kt:406-431]); the ghost (taps no-op, only force-stop clears) was seen once on the broken-IME image and never reproduced. The two blank cream windows are consistent with SwiftShader frames, not an app crash. | **Unproven — needs the arm64 phone (D1) before any code** |

## 2. Seated roles

### Core roles (same as the Tier-A council)

| Role | Duty | Signature question |
|---|---|---|
| **The Expert** | Takhrij al-manat (isolate the real cause) | What breaks in 6–24 months? |
| **The Engineer** | Al-far' (the branch) | What is the precedent, and what is its cause? |
| **The Devil's Advocate** | Al-qawadih (objections) | Where does the cause break? |
| **The Naive User** | Tahqiq al-manat (reality check) | What do I see, and why would I care? |
| **The Maestro** | silent judge | — |

### Dynamic roles

**Role: The Persistence Guardian** (data format, migration, rollback)
- Mandate: transcripts, backups, downgrade safety.
- Signature question: "What happens to an existing file, and what happens if the user rolls back?"
- Qiyas tool: al-farq al-mu'aththir on format changes.
- Red line: a format change that needs a migration the plan did not budget for.

**Role: The Localization Architect** (FD-5 enforcement)
- Mandate: no hardcoded user text, no per-locale code branches, one reusable mechanism for every section.
- Signature question: "If we add a third language tomorrow, what do we edit — content or code?"
- Red line: a new string or branch that only works for Arabic and English.

**Role: The Release Manager** (cost, proof, train boundaries)
- Mandate: signed builds, version codes, evidence legs, what can ship together.
- Signature question: "Which train, and what does it cost to prove?"
- Red line: a schema change hidden inside a UX patch.

## 3. Qiyas cards (option → precedent → cause → limits)

### B1 — proving the save-failure path

| Option | Al-asl | Al-'illa | Limits | Cost |
|---|---|---|---|---|
| **B1-O1** Unit test with a failing fake library | The suite already drives ChatStore through fake ConversationLibrary seams; a save that returns false is the same seam, not a special case | The banner's cause is "library.save returned false", which is representable without a device; retry/export are store methods, so the whole contract is testable in JVM | Does not prove the real file system refuses the write | S — test only |
| **B1-O2** Device fault injection (make the conversations dir unwritable, then screenshot banner/retry/export) | Fault injection is how the audit proved other storage paths; the app-private dir can be chmod'ed on emulator (root or debug run-as) | The user-visible promise ("never lose a conversation silently") is a device promise; only a device can prove the banner appears with a real failed write | Needs a debug build or a rooted emulator; cannot be done on the signed release | M — scripted leg |
| **B1-O3** Re-add a debug harness flag | Old harness had one | — | Test-only code in production; FD-5's "no special branches" argues against it | dropped |

### B2 + B3 — transcript metadata across reload (one change, two items)

| Option | Al-asl | Al-'illa | Limits | Cost |
|---|---|---|---|---|
| **B2-O1** Additive optional fields in ChatTurn + TurnDto (stopped, truncated, citationsRetrieved, citationNumbers) | The format already versions itself and ignores unknown keys; JSON schemas grow by optional fields all the time | The cause of both bugs is one lossy mapping (turnOf/restore) plus one absent field, not two separate format problems; fixing the mapping fixes both | New files read by the old build ignore the keys (fine); no migration needed; the version stamp goes to 2 for honesty | M — one seam, tests |
| **B2-O2** Formal schema v2 with a migration pass that rewrites every transcript | Migrations are the safe way when old files cannot be read by new code | The premise is false here: the decoder tolerates missing fields, so no rewrite is needed; a migration adds a failure mode (half-rewritten files) for no benefit | — | dropped (invalid premise) |
| **B2-O3** Keep text-derived fallback only (status quo) | The fallback is deliberate and documented | It cannot recover what was never saved: a live-answer numbering such as 2,1,3 becomes empty on reload; a stopped partial reopens as a finished answer | — | dropped (that is the bug) |
| **B3-O1** Persist stopped as a flag and restore the marker + continue | Same field change as B2 | The UI already renders the marker from Item.Assistant.stopped; only persistence is missing | Deciding whether history() should include stopped turns for the engine: no, keep the engine view clean (turnOf default excludes) | S (bundled with B2) |

### B4 — onboarding download after connectivity returns

| Option | Al-asl | Al-'illa | Limits | Cost |
|---|---|---|---|---|
| **B4-O1** Leave the honest retry (declared deferral) | Visible retry is a legitimate pattern | A user who returns to Wi-Fi must still tap; the queue path already auto-resumes, so the two download routes disagree — the inconsistency is the real cost | — | none |
| **B4-O2** Resolve the inconsistency at the downloader: when a NOT_UNMETERED failure is parked and the app is in the foreground on Wi-Fi, retry once automatically | Network-callback retry already exists in the queue; moving the same cause to the shared downloader makes both routes behave alike | The cause is "the shared transfer engine never watches the network", not "onboarding has a retry button"; fixing it in ModelDownloader serves onboarding and any future surface | Android 12+ background foreground-service rules: only auto-resume while the onboarding screen is in the foreground (lifecycle-gated), never from a background callback; consent is unchanged (the original allowMetered answer is kept) | M |
| **B4-O3** Unify onboarding onto the queue (extract a queue port into core, drop the second download path) | "One download path" is the structural precedent every store app follows | Duplicated metered/consent/retry logic is a drift source; a single path inherits every future fix | Larger than the rest of Tier B combined: new core interface, app wiring, onboarding rewrite, fresh-install evidence; risks touching a frozen first-run surface | L — good target, wrong train |

### B5 — the five real honesty items

| Sub-item | Proposed fix | Precedent / cause | Cost |
|---|---|---|---|
| Verifying row has no cancel | Add the existing cancel action to the VERIFYING branch ([LibraryScreen.kt:891]), with the same confirmation-less behaviour as other phases | The row already offers cancel in ACTIVE/QUEUED; a phase with no exit is the odd one out | S |
| Unknown size reads 0 % | When totalBytes <= 0 show an indeterminate indicator and «الحجم غير معروف بعد» / "Size not known yet" instead of "0 % · 0 B من 0 B" | Fixed percentages need a denominator; without one, show a state, not a number | S |
| Process death looks like a pause | Mark repaired rows as interrupted so the paused row says «توقّف بسبب إغلاق التطبيق؛ يمكنك المتابعة من حيث توقّف.» / "Stopped when the app closed; you can continue where it left off." | The repair already exists ([DownloadBridge.kt:140-161]); only the language is missing | S |
| Engine load failure has no reason | Map EngineReasons to localized reasons and one remedy line (open Library / choose lighter model), same pattern as downloadReasonLabel | The engine already carries the code ([Models.kt:36-41]); the UI just does not read it | S–M |
| Blocked fit verdict is a dead end | On a WONT_RUN card add the remedy the numbers point to: «جرّب نموذجًا أصغر» opening the lighter entries / HF browse; A3's numbers line gives it the "why" | The card explains the refusal with A3 and offers no next step; a dead end is the defect, not the refusal | S (after A3) |

### B6 — the TIGHT-dialog ghost

| Option | Al-asl | Al-'illa | Limits | Cost |
|---|---|---|---|---|
| **B6-O1** Reproduce on the arm64 phone first (window dumps, IME on/off), then fix the root cause | Debugging a window-input bug on a software renderer with a broken IME is not evidence | The observation happened on an image whose IME is already known-broken (N1) and whose frames are 3–5 s; the cause is unproven | Blocked on D1 hardware; may never reproduce | S (when phone available) |
| **B6-O2** Defensive: inline confirm inside the model card instead of a modal for TIGHT (and metered) | Inline confirmation is the pattern that cannot trap input: no separate window, no IME interaction | A modal is a separate window with its own input path; removing it removes the failure class, not just the instance | A UI change to the Library card; needs its own screenshots; not a fix for a bug that was never reproduced | M–L |
| **B6-O3** Cheap hardening now: back-press dismissal and a UI test that the dialog closes via back/outside/confirm | Every dialog should be dismissible without touching a broken window | Back is a different input path from taps, so it can rescue a user when taps no-op | Does not fix taps; adds a test that cannot cover the real failure | S |

## 4. Objections fired (named)

- **Invalid premise (fasad al-i'tibar), Persistence Guardian vs B2-O2:** "schema v2 with migration" assumes the decoder rejects missing fields. It does not: ignoreUnknownKeys plus defaults means the additive path has no migration at all. A migration project here would be self-inflicted risk.
- **Material difference (al-farq al-mu'aththir), Devil's Advocate vs B4-O2:** a network callback that retries a download is not the same as the queue's callback: the queue is a durable state machine, while the onboarding transfer is a transient UI observation. Auto-resume must be lifecycle-gated, or Android 12+ will refuse the background FGS start and turn one bug into two.
- **Non-causation, Localization Architect vs B5 copy:** adding an Arabic sentence that says "size not known yet" fixes nothing if the same screen still computes a fake percentage underneath. The fix must change the branch (state instead of number), not only the text.
- **Reality check, Naive User vs B2:** "When I reopen a chat and the chips lose their numbers, I think the app forgot my document. If the numbers are still there, I trust it." The price of the fix is invisible to him; the absence of it is not.
- **Second-order effect, Release Manager vs all of Tier B:** B2/B3 touch the format that backups copy and that a rollback reads. Additive or not, they cannot ride in the 1.1.2 UX patch; if the trains are merged, the merged build needs the full targeted evidence, not the UX-patch evidence.
- **Reality check, Naive User vs B6:** "It happened once in an audit on an emulator with a broken keyboard. Do not redesign my Library for it." The advocate for O2 must show reproduction first.
- **Policy check, Localization Architect vs everything above:** every new string on this list ships in both locales from resources, and the two reason-mapping tables (download, engine) must be data-driven tables fed by reason codes, not if-chains per language.

## 5. Transcript (condensed)

**Round 1 — first drafts.** Engineer: B1-O2 device injection; B2-O2 formal schema v2; B4-O3 queue unification; B5 "fix the copy"; B6-O2 inline confirm. Devil's Advocate attacks B2-O2 (premise), B4-O3 (scope), B6-O2 (no repro). Persistence Guardian confirms additive fields but asks about rollback. Naive User asks why the chips lose numbers and why a verifying row cannot be cancelled.

**Round 2 — revised.** Engineer replaces B2-O2 with B2-O1 (additive fields, version stamp 2, no migration), folds B3 in, keeps B4-O2 as the minimal consistency fix and parks B4-O3, narrows B5 to the five real items after the recheck shows two audit items already fixed. Localization Architect rewrites B5 as three state fixes plus two mapping tables, all resource-backed.

**Round 3 — pushback.** Devil's Advocate: if the stopped flag is persisted, does a stopped partial suddenly count as a finished answer for the engine? Engineer: no — history() keeps excluding stopped; only the transcript keeps the flag, and continue uses it exactly as it does live. Release Manager: B1 is test-only and can be proven on a debug build, but must be listed as verification, not as an APK change. B6-O2 is withdrawn to "only after reproduction".

**Round 4 — stop condition.** No new objection. Open founder-level choices: whether to ship 1.1.2 first or merge trains; whether B4 gets the small auto-resume or stays a declared deferral; whether B6 waits for the phone.

## 6. Maestro's verdict

### 6.1 Verdict table

| Option | Verdict | Why |
|---|---|---|
| **B1-O1 + B1-O2** (unit seam + device fault injection) | **SURVIVED** — verification work, no production change | Proves the promise end to end for the price of a test and one scripted leg; O3 dropped |
| **B2-O1 + B3-O1** additive fields with version stamp 2, no migration | **SURVIVED** | One lossy mapping is the cause of both bugs; the decoder makes the change cheap and rollback-safe |
| B2-O2 formal migration | **DROPPED** | Invalid premise; adds risk without benefit |
| B2-O3 status-quo fallback | **DROPPED** | It is the bug |
| **B4-O2** lifecycle-gated auto-resume in the downloader | **SURVIVED (conditional)** | Fixes the cause where both routes meet; must be foreground-gated and preserve the metered answer |
| B4-O1 leave as-is | **DOWNGRADED to fallback** | Acceptable if the founder does not want the edge case closed in this train |
| B4-O3 queue unification | **DEFERRED (architecture batch)** | Right target, wrong train; recorded for the post-1.2.0 structure work |
| **B5 five items** (verifying cancel, unknown-size state, interrupted label, engine-reason mapping, blocked-verdict remedy) | **SURVIVED as one batch** | All small, same surfaces, one device script; the two stale audit items are recorded as already fixed |
| B6-O2 inline confirm | **WITHDRAWN** | No reproduction; would redesign a screen on an unproven bug |
| **B6-O1 + B6-O3** reproduce-first + back-press/test hardening | **SURVIVED (conditional on D1)** | O3 ships now because it is cheap and safe; O1 runs when the phone is available; O2 returns only if O1 reproduces |

### 6.2 The solution to schedule (Tier B)

**B1 — prove the save path (no product code).**
- Suite test: a fake ConversationLibrary whose save returns false on demand; assert saveFailure becomes true, the banner's contract is satisfiable, retrySave() retries and clears when a later save succeeds, and exportSnapshot() returns the transcript even after failures.
- Device leg: debug build (or rooted emulator), chmod the conversations directory to read-only, send a turn, capture the banner, restore permissions, tap retry, capture the cleared state, tap export and confirm the file. Screenshots in the evidence run; no release APK change.

**B2 + B3 — persist what the UI already knows (one format change).**
- ChatTurn gains defaulted fields: stopped, truncated, citationsRetrieved, citationNumbers. TurnDto gains the same optional keys; write them, read them with defaults; SCHEMA_VERSION 2.
- turnOf maps them (stopped turns still pass includeStopped only for the durable copy); restore maps them back into Item.Assistant; history() keeps excluding stopped/failed from the engine view.
- Tests: FileConversationLibrary round-trip (old file without keys → defaults and the existing derived fallback; new file → flags and numbers survive); ChatStore reopen test (stopped marker + continue; truncated notice; chip numbers 2,1,3 stay 2,1,3; retrieved label stays).
- Evidence: device reopen of a stopped answer and of a grounded answer, before/after screenshots.

**B4 — the downloadable-only inconsistency (conditional).**
- In ModelDownloader (shared engine): on failure with NOT_UNMETERED, if a network callback reports Wi-Fi while the onboarding screen is in the foreground, retry once with the same consent answer. No change to the consent question, no background FGS start, the manual retry stays.
- Evidence: fresh install on mobile data → decline → turn Wi-Fi on with the screen open → transfer resumes; and the same with the screen closed → no automatic start, the note stays.

**B5 — five honesty fixes, one batch.**
1. Verifying branch: add the cancel action (reuse library_download_cancel).
2. Unknown size: when total ≤ 0, indeterminate indicator + «الحجم غير معروف بعد» / "Size not known yet"; never print a percentage that has no denominator.
3. Interrupted rows: persist an interrupted flag on repair, show «توقّف بسبب إغلاق التطبيق؛ يمكنك المتابعة من حيث توقّف.» / "Stopped when the app closed; you can continue where it left off." until resumed.
4. Engine failure reasons: a mapping table EngineReasons → localized sentence + remedy (open Library / choose lighter model) on the chat failure surface, the chip and the model page; same data-driven shape as the download table.
5. WONT_RUN cards: add «جرّب نموذجًا أصغر» as a real action (lighter catalogue entries / HF browse) using A3's numbers as the explanation.
- Evidence: one device script over the five states (verifying, unknown-size row, killed-process row, failed engine load, blocked card) in AR and EN.

**B6 — reproduce first, harden cheaply.**
- Now: back-press dismissal already works through onDismissRequest — add the UI test that proves it (dialog closes via back, outside and confirm) and keep the modal.
- On D1 hardware: repeat the ghost case with a normal keyboard; if it reproduces, capture window state and only then consider the inline-confirm redesign. No redesign before reproduction.

### 6.3 Step Zero (cheapest falsification of this tier)

One debug build + one scripted emulator run touches B1, B2/B3, B4 and B5: save-failure chmod leg; reopen leg with a stopped and a grounded answer; onboarding Wi-Fi leg; five download/engine states. **Kill criteria:** any transcript that a v1 build can no longer read; a stopped partial entering the engine history; a percentage still printed with no denominator; an auto-resume that starts from the background; any new string missing in one locale. B6's Step Zero is the phone, not the emulator.

### 6.4 Continue / kill metrics

- **Continue:** save-failure banner appears on the fault-injected build and retry clears it after the fix; reopened stopped marker and chip numbers match the live state exactly; onboarding resumes only in the foreground; the five B5 states each show an honest, actionable state in both locales; every touched string exists in both resource files; no schema regressions in the round-trip tests.
- **Kill/rollback:** a format change that needs a migration; an auto-resume that fires in the background or bypasses consent; any B5 fix that changes the meaning of a percentage instead of removing it.

### 6.5 Train allocation and cost (Release Manager)

| Train | Contents | Evidence cost |
|---|---|---|
| **1.1.2** (approved Tier A) | A1, A3(a+b+c), A5 | mismatch leg; Library cards + dialog; both empty states |
| **1.1.2 verification add-on** | B1 (test-only, debug build) | one scripted fault leg; no APK change |
| **1.2.0** | B2+B3, B4 (if approved), B5, B6-O3, plus D1/D2/D3 and the 28M work | round-trip tests; reopen leg; onboarding Wi-Fi leg; five-state script; rollback-to-v1 read test |
| **after 1.2.0** | B4-O3 queue unification, B6-O2 if reproduced | structural work, own plan |

**Founder decisions requested (before the combined plan):**

1. Tier B set as recommended — B1 (verification), B2+B3 (additive persistence), B5 (five fixes), B6-O3 now — yes/no.
2. B4: small lifecycle-gated auto-resume (recommended) or keep the declared deferral (B4-O1)?
3. B6: accept reproduce-first on the phone (recommended), or do you want the inline-confirm redesign without waiting for reproduction?
4. Trains: keep 1.1.2 as approved and land Tier B in 1.2.0 (recommended), or merge everything into one release?

### 6.6 What fell (recorded so it is not re-proposed blindly)

Formal schema-v2 migration; text-derived fallback as a fix; queue unification in this train; inline confirmation without reproduction; re-adding a debug failure flag to production code.

### 6.7 First action

~~Await the founder's answers to §6.2's four decisions; on approval, continue to Tier C with the same protocol, then D/E, then produce the single combined implementation plan.~~ **Answered 28 Nov 22:05 (+03:00) — see §7.**

## 7. Decision log (founder, authoritative)

| ID | Decision | Status |
|---|---|---|
| **FD-7** | **Tier B approved as recommended:** B1 (unit test + fault-injected device leg, no product change), B2+B3 (additive transcript fields, version stamp 2, no migration, one change), B5 (the five honesty fixes), B6 (back-press/UI-test hardening now; reproduce-first on the phone; no modal redesign). By approving "the recommended set" the founder also takes the recommended B4 option — the small lifecycle-gated auto-resume in ModelDownloader — not the declared deferral. | **APPROVED (28 Nov 22:05 +03:00)** |
| **FD-8** | **Trains:** keep 1.1.2 as approved (Tier A UX patch) and land **Tier B in 1.2.0**; B1's proof may be attached to the 1.1.2 verification pass without changing that APK. | **APPROVED** |
| **FD-9** | Implementation still waits for the complete tier review (C, D, E) and the single combined plan (FD-4/FD-6). | **IN FORCE** |

**If "recommended set" was meant to exclude B4's auto-resume or B6's reproduce-first, say so before implementation; both are reversible decisions at this stage and nothing has been coded.**

**Consequences to carry into the combined plan**

- 1.2.0 gains: the transcript-format extension (B2/B3), the downloader auto-resume (B4), the five B5 fixes, B6-O3 tab-order/back-press UI test; B1 is verification only.
- The 1.2.0 evidence matrix grows by the B1 fault leg, the reopen legs (stopped/truncated/grounded), the onboarding Wi-Fi leg and the five-state download/engine script — all in both locales.
- The five B5 fixes and the B4 note are new user-visible strings and therefore must follow FD-5 (resources, both locales, data-driven reason tables).
- Nothing in this approval changes 1.1.1 or the approved 1.1.2 scope.