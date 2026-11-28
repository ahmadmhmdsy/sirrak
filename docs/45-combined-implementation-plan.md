# 45 — Combined implementation plan (all tiers, approved scope)

**Created:** 28 Nov 2026 · **Approved by:** the founder (28 Nov 22:27 +03:00: "approve, create/update the plan/milestone") · **Owner:** the Lead · **Language:** English

**Governance.** All tier decisions are recorded and in force: FD-1..FD-6 (docs/41), FD-7..FD-9 (docs/42), FD-10..FD-14 (docs/43), FD-15..FD-19 (docs/44). This plan is the single plan required by FD-4/FD-6/FD-14: the work is done in full, in the order below, with one approval of this document (given) and no further per-item approvals. **1.1.1 stays frozen.** The emulator (emulator-5556) is the verification device (FD-16). No arm64/phone claim is made; phone-only rows stay open in the matrix.

## 1. Milestones

| Milestone | Contents | Version | Entry criteria | Exit criteria (evidence) |
|---|---|---|---|---|
| **M0 — Plan** | This document + milestone tracker | — | All tiers approved | Founder approves this plan (done 22:27) |
| **M1 — 1.1.2 (Tier A)** | A1 newest-only mismatch gate + statusLiveRegion + store test; A3 (a) both-number copy, (b) freshness caption, (c) card footprint line; A5 label-only caption; B1 verification add-on (unit test + fault-injected device leg, no product change) | versionCode 16, versionName 1.1.2 | M0 | Signed minified APK built and installed on emulator-5556; targeted Tier A evidence green (mismatch repro; TIGHT dialog + WONT_RUN row + card line AR/EN at font scale 1.0 and 1.3; both empty states); B1 banner/retry/export leg green; CHANGELOG 1.1.2; tag; docs/36 §9.1 closed |
| **M2 — 1.2.0 (Tier B + C slice + D + 28M)** | B2/B3 transcript persistence; B4 downloader auto-resume; B5 five honesty fixes; B6-O3 hardening test; C1-O1 startup quick wins; C3-O1 cheap IA; C5-O1 copy system + native EN pass; C6-O1 a11y round; C7 claims/docs + listing refresh; 28M manual import (FD-18); D2 release mechanics | versionCode 17, versionName 1.2.0 | M1 shipped | All units below implemented and tested (unit + emulator legs); full clean-install journey green (install → onboarding → curated download → 28M import → chat/stop → reopen → library/export); Tier B + C evidence matrix green; claims/docs corrected; signed minified APK 17; CHANGELOG + tag; listing refresh and data-safety answers matched; **fallback:** if the journey fails, ship 1.1.2 only and hold 1.2.0 (no re-plan) |
| **M3a — 1.3.0 (no-phone items)** | C3-O2 import/restore of exported transcripts first, then edit-and-resend; dictation meter/permission-denial route; download speed/ETA (if D1 still wants it); D3-O2 device-aware recommendation | versionCode 18 | M2 shipped | Units implemented and tested on emulator; evidence rows green |
| **M3b — 1.3.0 (phone-gated)** | C1-O2 measured startup program: phone startup trace, async graph, lazy/deferred model load, media index off-main, benchmark harness | merges into M3a release or a later 1.3.1 | M2 shipped **and** an arm64 phone run exists (FD-13/FD-16) | Startup trace before/after on the phone; no regression on the emulator matrix; C1 kill criteria clear |

**Rule:** M3b never blocks M3a; if no phone appears, M3a ships and M3b stays scheduled.

## 2. Work breakdown (ordered, with dependencies)

### M1 — 1.1.2 (small, safe, first)

| # | Unit | Files / scopes | Tests / evidence |
|---|---|---|---|
| 1.1 | **A1** mismatch notice only on the newest assistant turn, plus statusLiveRegion | feature/chat/.../ChatScreen.kt (455-467 region), ChatStore mismatch helper reuse | ChatStore unit test (old turns cannot show the notice); device repro with two prompts (one mismatch, one not) |
| 1.2 | **A3(a)** TIGHT dialog body shows both the download size and the run-time RAM; WONT_RUN body shows needed vs available | app/LibraryScreen.kt (TIGHT dialog 406-431, WONT_RUN card), app res strings AR/EN | Emulator: TIGHT dialog + WONT_RUN row screenshots AR/EN, font scale 1.0 and 1.3 |
| 1.3 | **A3(b)** freshness caption under the fit numbers; **A3(c)** card footprint line «التنزيل %1$s · التشغيل نحو %2$d م.ب» (omit when size unknown) | app/LibraryScreen.kt card + strings | Emulator: catalogue card screenshots both locales |
| 1.4 | **A5** caption under «جرّب أن تسأل» / "Try asking"; EmptyConversation gains nullable suggestionsHint; deck stays asset-driven | core/design/Common.kt, feature/chat/ChatScreen.kt, feature/chat + app strings AR/EN | Emulator: both empty states; unit: suggestion deck unchanged |
| 1.5 | **B1 verification add-on** | app test: fake ConversationLibrary failing save; device: chmod fault leg | Unit: saveFailure set, retry clears, export works; device screenshots |
| 1.6 | **Release 1.1.2** | app/build.gradle.kts (16/1.1.2), CHANGELOG.md, docs/36 §9.1 | Signed minified APK + mapping; badging check; tag |

### M2 — 1.2.0 (dependency order; do not reorder items 2.1-2.2)

| # | Unit | Files / scopes | Tests / evidence | Depends on |
|---|---|---|---|---|
| 2.1 | **B2/B3 transcript persistence** + **C1-O1 index cache** (one step — same file): ChatTurn/TurnDto gain defaulted stopped, truncated, citationsRetrieved, citationNumbers; schemaVersion 2; turnOf/restore map them; history() still excludes stopped; index cached with mtime/count validation, rebuild on mismatch | core/runtime/Contracts.kt; app/FileConversationLibrary.kt; feature/chat/ChatStore.kt; app res (none) | Round-trip tests (old file → defaults; new file → flags/numbers); reopen device legs (stopped marker + continue; truncated notice; 2,1,3 numbers preserved); index-cache tests (hit, mismatch rebuild, corrupt file skipped) | M1 |
| 2.2 | **B4** lifecycle-gated auto-resume + **B5** five honesty fixes + **B6-O3** hardening test: verifying-row cancel; unknown-size state (no fake 0 %); interrupted-by-close label; engine reason mapping table + remedy; blocked-fit remedy action; back-press/cancel UI test | core/models/Downloads.kt; feature/models/OnboardingScreen.kt; app/LibraryScreen.kt; app/Panels.kt; new engine-reason mapping; app + feature res strings AR/EN; design test | Wi-Fi-return leg (foreground only); five-state device script (verifying, unknown size, process-death row, engine failure, blocked card) AR/EN; engine mapping unit test | 2.1 (strings/state overlap) |
| 2.3 | **C1-O1 remainder:** history search debounce/off-main; Lazy Library sections; markdown re-parse throttle during streaming; queue persistence coalescing; model warm after first frame | feature/chat/ChatHistory.kt; app/LibraryScreen.kt; core/design/Markdown.kt; app/downloads/DownloadBridge.kt + core/models/DownloadQueue.kt; app/LlamaCppPlugin.kt; tests | Search result equality; markdown final-text equality; queue phase-change always persisted, tick loss bounded; cold-start trace on emulator with 30+ conversations | 2.1 |
| 2.4 | **C3-O1 cheap IA:** draft per conversation; lazy "+" (create on first send, prune empties); library row date from updatedAt; chip direct-to-Library when no model; attach sheet hides/labels unavailable kinds; export from conversation menu | feature/chat/ChatStore.kt + ChatScreen.kt + ChatHistory.kt; app/Panels.kt; feature/chat/AttachmentUi.kt; res strings AR/EN | Unit: draft move/drop, lazy create, row date format; device: drafts, "+", dates, chip, attach sheet, export | 2.1 (store touch) |
| 2.5 | **C5-O1 copy system:** number/percent/byte/timestamp helper (Latin digits, locale-aware separators); copy lint (unused strings, absolute-claim ban); channel label mapping (libre/play → localized names); remove unused action_mic strings if confirmed; native EN rewrite | new core/design format helper; feature/privacy/PrivacyFormat.kt; app/AboutPlugin.kt; app/feature res strings AR/EN; app test (lint) | Lint test green; AR/EN screenshots of About channel + privacy ledger timestamps; native-reader review of EN resources | 2.2 (strings settle), parallel with 2.3 |
| 2.6 | **C6-O1 a11y:** headingSemantics on remaining Library/History section headers; citation chips 48 dp touch target (32 dp visual); digits via C5 | app/LibraryScreen.kt; feature/chat/ChatHistory.kt; feature/chat/RagUi.kt | Accessibility-tree dump: headings present; chip node ≥48 dp; contrast gate already green | 2.5 (number helper) |
| 2.7 | **C7 claims/docs:** metadata absolute replaced by the three user-initiated endpoints and what each sends; documents note; PRODUCT.md alignment; README/PRIVACY alignment | metadata/app.sirrak.yml; store/listing/**; PRODUCT.md; README.md; PRIVACY.md | Docs review vs network log; no absolute claim left | — |
| 2.8 | **28M manual import (FD-18):** no catalogue entry; ensure the hourglass runtime and fit-gate entry are in the 1.2.0 build; honest model card remains on HF; import path evidence | (existing tree, verify only) | Emulator: signed release build, import 28M, chat/stop/guard | 2.2 |
| 2.9 | **Release 1.2.0:** bump 17/1.2.0; CHANGELOG; signed minified APK; full clean-install journey; Tier B/C evidence sets; listing refresh (screenshots, what's-new), data-safety answers; tag; fallback rule stated | app/build.gradle.kts; CHANGELOG.md; store/listing/**; store/graphics/** | G3-style journey green; all matrix rows owned | 2.1-2.8 |

### M3a — 1.3.0 (no-phone items)

| # | Unit | Files / scopes | Tests / evidence |
|---|---|---|---|
| 3.1 | **Import/restore of exported transcripts** (ranked first, FD-12): file picker, validation, conflict policy, import into the library | core/runtime Conversations export format; app library import; app UI + strings | Round-trip import/export tests; device import leg |
| 3.2 | **Edit-and-resend:** edit a question, truncate from that turn, regenerate | feature/chat ChatStore + ChatScreen | Unit truncation tests; device leg |
| 3.3 | **Dictation:** level meter and permission-denial route to settings | speech module UI + manifest intent | Emulator leg where possible; phone row open |
| 3.4 | **Download speed/ETA** if still wanted after 1.2.0 | app/LibraryScreen.kt + downloader stats | Device leg |
| 3.5 | **D3-O2 device-aware recommendation** once D1 numbers exist | catalogue/guidance data + copy | Emulator; phone row open |

### M3b — 1.3.0 phone-gated (C1-O2)

Startup trace on the arm64 phone (graph build, model warm, media index), then: async graph, lazy/deferred model load, media index off-main, benchmark harness. Entry requires a phone run; exit requires before/after trace and no emulator-matrix regression.

## 3. Evidence matrix (rows × releases)

| Row | Vehicle | 1.1.2 | 1.2.0 | 1.3.0 |
|---|---|---|---|---|
| A1 mismatch gate | emulator device + unit test | required | — | — |
| A3 surfaces (dialog/card/caption) | emulator screenshots AR/EN, scales 1.0/1.3 | required | — | — |
| A5 empty states | emulator screenshots AR/EN | required | — | — |
| B1 save-failure banner/retry/export | unit + fault-injected device (debug) | required (verification add-on) | — | — |
| B2/B3 reopen (stopped, truncated, numbers, retrieved label) | unit round-trip + emulator reopen | — | required | — |
| B4 Wi-Fi return | emulator leg | — | required | — |
| B5 five states | emulator script AR/EN | — | required | — |
| B6 dialog dismissal/back | UI test + emulator | — | required (test); phone repro row open | — |
| C1 startup quick wins | cold-start trace with 30+ conversations (emulator) | — | required | — |
| C3 cheap IA | emulator legs | — | required | — |
| C5 copy/lint/numbers/channel | unit lint + screenshots AR/EN | — | required | — |
| C6 a11y round | accessibility-tree dumps | — | required | — |
| C7 claims/docs | review vs network log | repo now | listing refresh at release | — |
| 28M import path | signed release on emulator | — | required | — |
| Release journey | clean-install G3-style | targeted (Tier A) | full | full |
| Phone-only rows: keyboard-open layout, B6 ghost, TalkBack streaming, hardware Arabic keyboard, arm64/play, startup trace | arm64 phone | — | open (FD-16) | C1-O2 gate |
| I18N-06…09, remaining A11Y ids | closed in code 1.2.0, verified in matrix | — | required | — |
| P1-10/P1-11/P0-5 gaps | close with B1/B2/B3 tests + matrix | — | required | — |

## 4. Release checklists

**1.1.2:** versionCode 16 / versionName "1.1.2" · CHANGELOG entry · signed minified APK + mapping · badging check · install on emulator-5556 · Tier A targeted evidence green · docs/36 §9.1 closed · tag · 1.1.1 artefacts untouched.

**1.2.0:** versionCode 17 / "1.2.0" · CHANGELOG entry covering Tier B, Tier C slice, 28M and claims · signed minified APK + mapping · badging check · copy lint green (`pwsh -File scripts/check-copy.ps1`, see scripts/README.md) · **full clean-install journey** on emulator-5556 (install → onboarding → curated download → 28M import → chat/stop → reopen → library/export) · Tier B/C evidence sets green · listing refresh + what's-new + data-safety answers · phones rows explicitly marked open · tag · **fallback:** if the journey fails, ship 1.1.2 only and hold 1.2.0.

**1.3.0:** versionCode 18 / "1.3.0" · CHANGELOG · signed APK · emulator evidence for M3a; phone evidence for M3b when available · tag.

## 5. Sequencing rules and risks

1. **Transcript format and index cache are one step** (2.1): the same file changes twice otherwise, and a failed format test must not leave a half-updated library.
2. **Strings land with their surfaces** (FD-5): B5, C3, C5, C6 strings and their AR/EN pairs go in the same commits as the code; the native EN pass lands before the copy lint is frozen.
3. **Store/chat/IA units touch ChatStore** (2.1, 2.4): do them in order; the draft-per-conversation work must not fight the restore path changed in 2.1.
4. **Emulator honesty:** every release note says emulator-verified; no arm64 claim; D1 kit stays ready and the phone rows live in docs/44 §5 and this matrix.
5. **Rollback:** any 1.2.0 unit that fails its kill criteria is reverted surgically (not the whole release) unless the clean-install journey fails — then the fallback rule applies.
6. **No commits by agents until each unit's tests are green**; the release commits are made only in M1/M2/M3 release steps with the founder's release approval already covered by this plan.

## 6. Status tracker

| Milestone | State | Started | Closed | Evidence root |
|---|---|---|---|---|
| M0 plan | **APPROVED/PUBLISHED (28 Nov)** | 28 Nov | 28 Nov | this file |
| M1 1.1.2 | **SHIPPED TO EMULATOR (named device gaps)** | 28 Nov | 28 Nov | `build/ux-audit/fix-verify/runs/m1-112/`; signed 16 release (SHA-256 B45E21…8D23) |
| M2 1.2.0 | **DONE — shipped to emulator on the signed artifact; FD-16; tag v1.2.0** | 28 Nov | 29 Nov | [docs/46](46-1.2.0-release-record.md): SHA-256 `06F22124…D21265A`, G3 all legs PASS, fallback not triggered |
| M3a 1.3.0 | pending M2 | — | — | new 1.3.0 run |
| M3b 1.3.0 phone | pending phone | — | — | phone run |

**First action after this plan:** start M1 (1.1.2) — A1 gate + test, A3 copy/surfaces, A5 caption, B1 verification, then the signed build and targeted evidence. Nothing in M2 starts before M1 is shipped.

### 6.1 Progress log

- **29 Nov 2026 — 2.9/2.8 release green (M2).** Version bumped to 17/"1.2.0"; CHANGELOG entry (Tier B, Tier C slice, 28M, claims, locale fix); NOTICE/SBOM/website policy regenerated (drift tests caught the version/date first, as designed); store what's new rewritten for both locales within Play limits (EN 498/500) and `validate-store.ps1` green; listing screenshots refreshed from the signed release. Signed minified libre APK: 146,253,005 B, SHA-256 `06F22124CDBCE4BB3E068D08BF0A170FC91C2C8273F4C26EFA38D4B57D21265A`, mapping 55,099,967 B, badging `minSdk 28 / target 36 / arm64-v8a+x86_64`. G3 clean-install journey on emulator-5556 against this exact hash: 7/7 legs PASS — first-run onboarding, LFM2.5 350M curated download (229,312,224 B, HTTP 302→200 exact length, real progress to READY), 28M manual import with `hourglass loaded: guard=true`, chat + mid-stream stop marker, force-stop/relaunch persistence with Latin-digit history, Library segments and Markdown export, zero FATAL/ANR. Device test B6-O3 executed 4/4. Full record: [docs/46](46-1.2.0-release-record.md). Tag `v1.2.0`; fallback (ship 1.1.2 only) not triggered.
- **29 Nov 2026 — B6-O3 executed, and the acceptance run found a real copy-locale leak (M2).** The Compose device test was hosted in the test APK and failed with "resolved to different process"; moving `ui-test-manifest` to `debugImplementation` (commit `5979a58`) puts the host activity in the app manifest and the test then passed 4/4 on emulator-5556 — the last named B6-O3 gap is closed. The first G3 run also exposed the English «Another download is running» sentence inside the Arabic UI: `LibraryScreen` took snackbar strings from the plugin graph's application context (device locale) instead of the composition-local activity context. Fixed in commit `1acfe26`; the release APK was rebuilt and the whole G3 journey re-run on the new hash, with the Arabic busy snackbar captured as sub-leg 2b. Recorded, not fixed: export duplicate filenames, queued-second-download copy, stopped turn exported as a user turn (B3 boundary), static onboarding recommendation (D3-O1), imported-name normalisation.
- **28 Nov 2026 — 2.3b/2.4/2.5/2.6 green (M2).** 2.3b: Library rows in stable-key lazy lists, section titles expose heading semantics, and download-queue progress writes coalesce to one per 500 ms window while phase changes stay immediate (commit `3c8af78`). 2.4/2.5/2.6: per-conversation drafts and hidden empty chats with opt-in startup prune, export in the conversation menu, date from `updatedAt`; attachment sheet lists only available kinds and is a dialog; native English COPY pass (158/158 chat parity) and `scripts/check-copy.ps1` (unused, absolute claim, AR/EN parity) wired into the release checklist; one shared `SirrakFormat` formatter now guarantees Latin digits for counts, percentages, byte sizes and ledger/history dates, adopted in privacy, library, chat and embedding rows (commit `73eb592`, formatter `314f678`). Unit suites: chat 108, app 266, models 11, design 61, core/models 152 — 0 failures; copy lint PASS.
- **28 Nov 2026 — 2.7 claims/docs green (M2).** The absolute network claim is gone from the F-Droid description and the repository docs. Both language descriptions now name the three user-started requests and what each sends (model download for the chosen repository/file; model-index search for the typed words and opened repository; GGUF header probe capped at 12 MB), the one token rule (an authorization header only for the gated file the user typed a token for), the on-device network log, and the documents note (parsed/chunked/indexed locally, only retrieved text reaches the model, nothing uploaded). PRODUCT.md purpose/positioning/persona and both READMEs aligned; PRIVACY.md gained the explicit no-upload bullet. Endpoints were read out of HfClient/HttpDownloadTransport/HfServices before writing; repo-wide grep shows no old absolute phrase. Commit `75e1d6a`. Residuals recorded for later: `feature:chat` `documents_note` is document-scoped and true (app-string pass later), website tagline is part of the 2.9 listing refresh.
- **28 Nov 2026 — 2.2 Tier B state integrity green (M2).** B4: pure `DownloadAutoResume` gate (NOT_UNMETERED + foreground + unmetered + once) plus a lifecycle-gated onboarding leg that registers its connectivity callback only while RESUMED, re-checks the lifecycle inside the callback, posts to the main thread, re-arms on a manual start, never re-asks consent and never starts a background/FGS transfer; the shipped process-lifetime queue callback was deliberately left untouched (no new background start). B5: Cancel on VERIFYING rows; indeterminate bar + «الحجم غير معروف بعد»/“Size not known yet” with real bytes when the total is unknown (library and onboarding, and the FGS notification text now says the same instead of printing 0 %); persisted `DownloadTask.interrupted` set only by the startup repair/duplicate repair, cleared by every move, with the «توقّف بسبب إغلاق التطبيق؛ …» row note; one data-driven `EngineReasons` → sentence + remedy + action table shared by the chat failure surface, engine chip sheet, engine settings note and model page, with a full-coverage unit test over all 13 constants and an honest unknown fallback; WONT_RUN cards open a real «جرّب نموذجًا أصغر»/“Try a smaller model” dialog with the A3 numbers per lighter entry and the HF route. B6-O3: `TightFitConfirmDialog` extracted and covered by a Compose device test (cancel / confirm-once / system back / outside tap); the test-only compose ui-test 1.7.6 dependencies were added to app/build.gradle.kts, `:app:compileLibreDebugAndroidTestKotlin` is green, and the device execution is a named gap until a debug-signed build is installed (release-signed install on emulator-5556 blocks instrumentation). Unit evidence: `:core:models` 152, `:feature:chat` 96, `:feature:models` 11, `:app` 261 tests, 0 failures; compile :app + androidTest green. Commit `6df85dc`. Named gaps: B6-O3 not executed on device (signature mismatch, exact command in the task report); the download service's notification text was fixed as part of this unit after review; queue-side callback stays process-lifetime by design.
- **28 Nov 2026 — 2.3 quick wins green (M2).** Conversation search is debounced (250 ms) and runs off the main thread; the streaming markdown parser re-parses at most every 24 characters while the final render is exact; the model now warms only after the first frame (bounded fallback for hosts that never draw); citation chips keep their compact visual but expose the 48 dp touch target with a button role. Commit `42c9edf`. Remaining 2.3 (Lazy Library sections, queue-snapshot write coalescing) and 2.4/2.5/2.6 are assigned and in flight.
- **28 Nov 2026 — 2.1 green (M2).** ChatTurn/TurnDto carry defaulted `stopped`, `truncated`, `citationsRetrieved` and `citationNumbers`; transcript schemaVersion 2 with no migration (older files decode to defaults); `turnOf`/`restore` map them; `history()` still excludes stopped answers. The library index now caches summaries behind a transcript-count + newest-mtime signature and rebuilds from the files on any mismatch. Unit evidence: `:feature:chat` 91 tests and `:app` 261 tests green (round-trip flags, old-file defaults, index rebuild-on-change, stopped/truncated persistence, reopen restore). Commits `de54772` (2.1) and `ff79d3a` (regenerated NOTICE/SBOM/site metadata for the 1.1.2 version bump; the licence and website drift tests caught it). Device legs for the reopen markers are scheduled with the 1.2.0 release run (2.9).
