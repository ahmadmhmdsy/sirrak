# 43 — Tier C solutions: Qiyas Council ruling (Mode C)

**Date:** 28 Nov 2026 · **Mode:** C (Qiyas + closed council) · **Chair:** the Maestro, silent until §5 · **Language:** English

**Scope:** Tier C of [docs/40](40-issue-backlog-by-tier.md) — the ~120 grouped P2/P3 findings in six batches: **startup/main-thread**, **motion**, **download honesty**, **interaction/IA**, **copy drift**, **a11y/typography**, **claims/docs**.

**Carried constraints.** FD-5 (Arabic-first, every locale native, no hardcoding, reusable locale-driven mechanisms); FD-6 (per-tier ruling, then one combined plan); FD-4 (no implementation before every tier is approved); FD-7/FD-8 (Tier B approved, lands in 1.2.0 behind 1.1.2). Tier C is the largest tier; the council's first job was to find what is already fixed rather than price a 120-item bill.

## 1. Recheck before the room (28 Nov, code-read at HEAD)

**Headline: roughly a third of the Tier C list is already fixed or stale.** Every "fixed" below is verified in the shipped tree, not inferred from the audit. The rest is grouped by cause into seven units.

### 1.1 Startup and main-thread cost (~14)

| Finding | Recheck | Status |
|---|---|---|
| Index rebuilt and rewritten every launch | FileConversationLibrary.ensureLoadedLocked (lines 161-190) reads the index but then rebuilds every entry by decoding every transcript file; the persisted index only supplies the active id (165-172). On a cold start with 100 conversations that is 100 JSON parses before the first frame | **Real** |
| 1.1 GB model loaded before the first frame | LlamaCppPlugin installs a collector on store.selected (lines 79-98) that calls engine.load as soon as a selection exists, so the last-used model warms at every process start. Loading is async and the chip shows "loading", but the CPU/RAM cost lands during startup | **Real** |
| Whole graph built synchronously (~1.6-3.1 s) | SirrakApplication.onCreate calls AppComposition.build on the main thread (lines 12-18), before any UI | **Real** |
| One token recomposes the screen and re-parses Markdown | MarkdownText remembers the parsed blocks by the whole string (Markdown.kt:515). During streaming the string changes on every token, so the full document is re-parsed per token, not incrementally or throttled | **Real (scope smaller than "recomposes the screen")** |
| Download queue JSON rewritten 4-8×/s | DownloadQueue.updateProgress (lines 328-336) persists the full queue on every call, and the bridge forwards each progress tick; the audit measured 4-8 writes/s | **Real** |
| Library is a plain Column | LibraryScreen scrolls the whole page with one verticalScroll (line 304); every segment and row composes at once, so the Media/Documents sections pay even when off-screen | **Real** |
| History search re-reads every transcript per keystroke | ChatHistory line 85 calls store.searchConversations(query) directly in composition; there is no debounce, no off-main dispatch, no cached index | **Real** |
| Media index + orphan pruning on main | Not re-measured this pass; the media index is provided by the app (LibraryPlugin:62) and needs a trace on the phone before it is priced | **Open — verify on D1** |
| 1.43 GB peak, no messaging during load | Measurement from the audit on an x86_64 emulator with 4 GB; not representative of the target phone (N5) | **Defer to D1 measurement** |

### 1.2 Motion (~5)

The audit's own verdict was "restraint is a strength; do not add animation". Recheck: the app still has only the deliberate effects (the inking mark's infinite transition, Chat.kt:402, and the streaming state swaps); most motion tokens remain unused. Compose animations obey the system animator duration scale, so reduce-motion is respected without code. **Status: no product work; close the batch and record the decision** (do not add motion).

### 1.3 Download/state honesty (~10)

Every item is now owned by Tier B (FD-7): engine load failure with a reason, verifying-row cancel, unknown-size states, process-death label, raw rejection codes (fixed in 1.1.0), blocked-fit remedy, installed signal (fixed in 1.1.0). **Status: absorbed — no duplicate work in Tier C.** The only residual is speed/ETA display (bytesPerSecond is not read anywhere in the app), which the plan records as a 1.3.0 polish item unless D1 shows the download wait hurts without it.

### 1.4 Interaction / IA (~20)

| Finding | Recheck | Status |
|---|---|---|
| Answer actions are unlabelled glyphs | Copy and regenerate carry contentDescription on the button node (Chat.kt:284-316); share has contentDescription (ChatScreen.kt:434-441); copy confirmation is a live region (A11Y-09) | **Fixed in 1.1.0** |
| No edit/resend on the question | Zero matches for edit/resend affordances in the chat feature; a wrong question can only be retyped as a new turn | **Real** |
| Draft leaks across conversations | The composer text is one rememberSaveable per chat screen (ChatScreen.kt:108), not keyed to the conversation; switching conversations keeps the typed text | **Real** |
| Attach sheet ships dead rows | The sheet lists every kind in enum order (AttachmentUi.kt:78-88); AUDIO_TRANSCRIPT has no backend in this composition and the comment admits "three unavailable rows" sit below the one available action | **Real (visibility/UX, not a crash)** |
| Dictation has no level meter and denial is a dead end | Dictation exists (speech module, PcmAudioRecorder with RECORD_AUDIO); no level/amplitude signal reaches the UI, and permission denial has no route to settings in the composer strip | **Real (1.3.0 polish)** |
| Export is four taps deep and not restorable | Export lives in the history row menu, then a two-choice sheet (ChatHistory.kt:294, 235, 370); there is no import path anywhere, so an exported file cannot come back | **Partly real: entry point real; "not restorable" = missing import** |
| Library rows carry no date | ConversationSummary already carries updatedAt (Conversations.kt:44-53), but the row shows only the message count (ChatHistory.kt:340-344) | **Real (cheap)** |
| "+" persists empty conversations | newConversation calls library.create() immediately (ChatStore.kt:862-868), so every tap of new chat leaves an empty transcript in the library | **Real** |
| Settings door summaries leak internal vocabulary | Copy-level; folded into the copy pass (unit C5) | **Moved to C5** |
| The model chip is a two-step doorway | Chip opens a sheet whose Library button is the second step (Panels.kt:80-96); when no model is selected the user's goal is always Library | **Real (cheap)** |
| Media segment says "قيد التنفيذ" | The string is gone; the shipped empty media text is "الوسائط غير متاحة الآن" | **Fixed/stale** |
| Dictation, audio attach and voice comments | The engine and recorder exist; the UI gaps above are the real residue | — |

### 1.5 Copy drift (~18)

| Finding | Recheck | Status |
|---|---|---|
| Project's plurals rule bypassed | 11 pluralStringResource call sites and 12 plurals defined; no bypass found at HEAD this pass. Rather than hunt prose, the plan adds a copy lint test so a future bypass cannot land | **Not reproduced; enforce by test** |
| Digits/percent style switches | Confirmed: PrivacyFormat.formatTimestamp uses DateFormat with the default locale (lines 49-50), so Arabic-Indic digits appear inside a UI that otherwise uses Latin digits and ASCII percent | **Real** |
| Two names for the same fit verdict | Not reproduced; A3's copy defines the Library card verdict and its numbers, and the dialog title is deliberately a sentence, not a second label | **Stale/A3-superseded** |
| "Switch engines" with no engine switch | No such user-facing string at HEAD | **Fixed/stale** |
| Stale new-chat strings | No conversation_new/new_chat strings at HEAD | **Fixed/stale** |
| About shows the raw flavour id | Confirmed: AboutPlugin prints BuildConfig.STORE (line 78), which is the literal "libre"/"play" (app/build.gradle.kts:70, 74) | **Real (cheap)** |
| Probe HTTP internals exposed to users | No probe strings; endpoint purposes are now purposeKey-mapped with a localized fallback (PrivacyFormat.kt:17-30) | **Fixed/stale** |
| The English pass reads as translated Arabic | Subjective, but the shipped EN strings are literal translations in places (empty-state, onboarding promise). Needs a native English copy pass, not code | **Real (content work)** |
| Suggestion set mixes one English subtitle into four Arabic cards | Deliberate Arabic-first deck; A5's approved label decision now frames it, so it reads as labelled content, not an unfinished translation | **Closed by FD-3** |
| Media retention text contradicts itself | The older retention strings are not at HEAD; the media card is now a short honest line | **Fixed/stale** |

### 1.6 A11y / typography (~12)

| Finding | Recheck | Status |
|---|---|---|
| Contrast gate covers only 20 painted pairs; hairline/outline 1.03-2.95:1 | The gate now registers 34 pairs and P1-21 darker tokens; outline is gated at the UI tier on background and the tonal ladder, hairline at the decorative liveness floor by design (ThemePacks.kt:126-164, comment 154-163) | **Fixed in 1.1.0/1.1.1** |
| Segmented-tab boundaries 1.33:1 | P1-21 raised outline and added the tonal-ground pairs; the segmented row uses that outline (Settings.kt:142-148) | **Fixed** |
| No headings | Partially fixed in 1.1.0 (A11Y-11): headingSemantics() exists (Accessibility.kt:44) and ScreenTitle, SettingsSection, dialog titles and markdown headings use it. Remaining: Library segment headers and History section titles are still plain text | **Partial (section-level gap only)** |
| Disabled send gives no reason | ChatComposer takes sendDisabledDescription and defaults to a spoken reason (Chat.kt:96-104, A11Y-12) | **Fixed** |
| Citation chips ~32 dp | Confirmed: the chip is a clickable Row with 6 dp vertical padding and label-medium text; no minimumInteractiveComponentSize (RagUi.kt:376-385) | **Real (cheap)** |
| Copy confirmation is a silent icon swap | Fixed: live region on the copied state (Chat.kt:289-292, A11Y-09) | **Fixed** |
| Model chip clips its own state to a dot | Fixed: the status text is unweighted and measured first (Chat.kt:492-507, P1-22) | **Fixed** |
| Privacy timestamps use locale digits | Confirmed (same line as the copy item above) | **Real** |
| No localeConfig | Fixed: manifest line 31 points at xml/locales_config | **Fixed** |

### 1.7 Claims and docs (~8)

| Finding | Recheck | Status |
|---|---|---|
| About/listing/metadata say nothing is sent to any server although three network features exist | Narrowed: store listing full_description no longer carries the absolute; metadata/app.sirrak.yml:36 still says "nothing is sent to a server"; strings-en documents_note still says it for documents (true for the document itself, but reads absolute) | **Real (docs/metadata)** |
| Listing sells the pre-1.1.0 interface | The text describes 1.1.0/1.1.1 behaviour; the screenshots and the "what's new" are the stale part (what's_new still says 1.1.0 while the accepted build is 1.1.1) | **Real (assets + notes)** |
| PRODUCT lists scope 1.1.0 does not ship | Needs a line-by-line check of PRODUCT.md against the shipped tree; treat as a docs task in the plan, not a code project | **Open — docs pass** |
| README/PRIVACY absolutes | README's strongest claim is the network log never leaving the phone (true); PRIVACY has no absolute match. The plan still aligns the words with the three declared endpoints | **Partly real** |

## 2. Seated roles

Core: Expert, Engineer, Devil's Advocate, Naive User, Maestro (same mandates as docs/41/42).

Dynamic roles for this tier:

- **The Performance Realist** — "Emulator numbers are not the target; what is provable in code, and what needs the phone?"
- **The Accessibility Steward** — "TalkBack is a user, not a checkbox; fix only what can be verified without listening."
- **The Copy Editor** — "Every locale must sound native, not translated; one term per concept."
- **The Release Manager** — "Which train, and what can ship with the 28M work and Tier B?"

## 3. Qiyas cards and options

### Unit C1 — startup and main-thread (two waves)

| Option | Al-asl | Al-'illa | Limits | Cost |
|---|---|---|---|---|
| **C1-O1** Quick wins now: trust the index as a cache (validate by transcript count + newest mtime, rebuild only on mismatch); move history search to debounce + off-main with a cached index; convert Library/history to Lazy sections; throttle markdown re-parse during streaming (e.g. parse at most every 150 ms and once at end); coalesce queue persistence to phase changes plus at most 2 Hz | Each item is a local fix to a loop that is provably on the hot path; none changes the product's shape | The audit's own §3.2 deferred startup re-architecture because the clean first frame (2.8 s) is acceptable; the quick wins cut the steady-state cost without that risk | Does not fix graph-build time or the eager model load; the phone numbers will still be needed | M |
| **C1-O2** Full re-architecture now: async graph, deferred/lazy model load, startup traces, media index off-main | On a 5+ year old phone, startup is the first impression | The largest measured cost is the eager 1.1 GB model load, not the graph; changing both at once on emulator numbers risks the one experience the audit calls the product's reputation | Highest-risk change; needs a real ARM phone and a benchmark harness | L |
| **C1-O3** Do nothing | — | — | Three of the costs are provable in code and cheap to fix; doing nothing keeps a known stutter | — |

**Recommendation: C1-O1 in 1.2.0; C1-O2 becomes a measured program in 1.3.0, gated on the D1 phone startup trace.** The eager model load gets a cheap honesty fix first: keep the chip's loading state and warm the model after first frame (so the first frame is clean), then decide on lazy-load-on-send from the phone trace.

### Unit C2 — motion

**No change.** The batch's own conclusion was that restraint is a strength. Compose obeys the system animator duration scale, so the OS reduce-motion setting is honoured. Record the decision; add nothing.

### Unit C3 — interaction / IA

| Option | Al-asl | Al-'illa | Limits | Cost |
|---|---|---|---|---|
| **C3-O1** Cheap IA bundle in 1.2.0: draft per conversation (store-level, cleared/moved with the conversation); lazy "+" (create on first send, prune stray empties); date in library rows from updatedAt; chip goes straight to Library when no model; attach sheet hides or labels unavailable kinds; export entry placed in the conversation menu | Each fix removes a hesitation a real user hits in the first week | All are local, testable, and reuse existing state (updatedAt already loaded) | Edit/resend and import are structural, not cheap | S-M |
| **C3-O2** Deep IA in 1.3.0: edit-and-resend (truncate from the edited turn, regenerate), transcript import/restore, settings summary vocabulary | Precedents from mature chat apps; the data model already supports truncation | These need their own tests and device legs and would crowd the 1.2.0 release | Import needs a file picker, validation and a conflict policy | M-L |
| **C3-O3** Do nothing | — | — | The draft leak and the empty-"+" noise are trust-eroders, not polish | — |

**Recommendation: C3-O1 in 1.2.0; C3-O2 in 1.3.0.** Dictation meter/denial and download speed/ETA stay 1.3.0 polish.

### Unit C5 — copy system

| Option | Al-asl | Al-'illa | Limits | Cost |
|---|---|---|---|---|
| **C5-O1** One copy system: a single number/percent/timestamp helper (Latin digits, consistent style, locale-aware separators); a copy lint test (string parity already exists, extend it to forbid absolute network claims and unused strings); fix the raw channel label by mapping BuildConfig.STORE to a localized human name; remove the stale action_mic strings if dictation ships without them; native English rewrite of the EN pass | The app already has string parity and a terminology law; this is the same mechanism extended | Drift recurs exactly where there is no lint; the founder's FD-5 requires per-locale native content, which only a native pass can give | The EN rewrite is content work, not code; it needs the founder's approval for someone (or a model) to write native copy | M |
| **C5-O2** Per-item copy edits only | Every audit item is a string | Fixes today's 18, not tomorrow's 18 | — | S but recurring |
| **C5-O3** Leave copy to 1.3.0 | — | — | The two most visible lies (raw channel id, locale digits) are cheap in this train | — |

**Recommendation: C5-O1 in 1.2.0**, with the English pass treated as content work owned in the same wave.

### Unit C6 — accessibility round

| Option | Al-asl | Al-'illa | Limits | Cost |
|---|---|---|---|---|
| **C6-O1** Cheap verified round in 1.2.0: semantics headings on the main long pages (settings groups, library segments, history), 48 dp touch target on citation chips (keep the 32 dp visual), and the shared digit helper from C5 covers privacy timestamps | WCAG 2.2 AA needs headings and target size; the gate already caught the colour pairs | All three are code-verifiable without a TalkBack listening pass | TalkBack quality still needs a person with the phone | S |
| **C6-O2** Full accessibility program now | Real WCAG gaps exist | The audit could not do a TalkBack pass on hardware; a program without that evidence is guesswork | Requires D1 phone and a listening pass | M |
| **C6-O3** Do nothing | — | — | Headings and target size are cheap and measurable | — |

**Recommendation: C6-O1 in 1.2.0; C6-O2 as a D1-phone listening pass in 1.2.0 verification or early 1.3.0.** Contrast, send-disabled reason, copy live region, chip clipping and localeConfig are already fixed — they leave the list.

### Unit C7 — claims and docs

| Option | Al-asl | Al-'illa | Limits | Cost |
|---|---|---|---|---|
| **C7-O1** Claims pass now + listing refresh at 1.2.0: correct metadata/app.sirrak.yml and the documents note to name the three user-initiated endpoints and what each sends; align PRODUCT.md with the shipped tree; update what's-new to 1.1.2/1.2.0 at release; refresh store screenshots from the 1.2.0 device run | Claims are the highest-trust surface and the cheapest to fix | Repo docs can change today; screenshots must show the shipping UI, so they belong to the 1.2.0 release evidence | Store screenshots need the real device/emulator captures from the release run | S (docs) + M (release) |
| **C7-O2** Wait for 1.2.0 for everything | One marketing pass | The false absolute sits in metadata today and is read by F-Droid clients | — | — |
| **C7-O3** Only About | — | — | The metadata absolute is the one users read in stores | — |

**Recommendation: C7-O1.** Repo docs now; listing assets at the 1.2.0 release.

## 4. Objections fired

- **Invalid premise, Performance Realist vs C1-O2:** "startup is 6.1-7.5 s" came from an emulator with an eager 1.1 GB load and a software CPU kernel; the clean first frame was 2.8 s. Re-architecting on those numbers would optimise the wrong constant. Fix the provable loops, then measure the phone.
- **Material difference, Accessibility Steward vs C6-O2:** a contrast ratio can be asserted in a unit test; a heading's value to a TalkBack user cannot. Do the testable part now and schedule the listening pass with the phone, and do not claim WCAG conformance from code alone.
- **Non-causation, Copy Editor vs C5-O2:** editing 18 strings does not create a copy system. The drift returns at the next feature unless the lint and the single number helper land with the edits.
- **Second-order effect, Release Manager:** C1-O1 touches the conversation library (index cache), the download queue (persistence coalescing) and the chat screen (markdown throttle) — the same files as Tier B. The combined plan must sequence them so the library format change (B2/B3) and the index cache ship in one tested step, not two overlapping ones.
- **Reality check, Naive User:** "The draft I typed in one conversation appearing in another made me think the app was confused." The cost of fixing it is invisible; the confusion is not.
- **Reality check, Naive User vs C3-O2:** "I can live without editing a question; I cannot live with my exported chat never coming back." Import/restore ranks above edit/resend if only one deep IA item fits.
- **Policy check, Copy Editor:** every new user-visible string in this tier ships in both locales, and the channel mapping and number helper must be locale-driven tables, not per-language branches (FD-5).

## 5. Transcript (condensed)

**Round 1.** Engineer proposes C1-O2, C3-O2, C6-O2 and a copy pass. Performance Realist attacks C1-O2 (emulator numbers), Release Manager attacks the train (1.2.0 already carries 28M + Tier B). Copy Editor attacks "18 edits" as non-systemic.

**Round 2.** Engineer splits C1 into quick wins and a measured program; C3 into cheap bundle and deep IA; C6 into verified round and listening pass. The recheck results are put on the table: answer actions, contrast, disabled send, chip clipping, localeConfig, media stale string, engine-switch/probe/new-chat strings and the listing absolute are already fixed; the download honesty batch is absorbed by Tier B.

**Round 3.** Devil's Advocate: if the draft becomes per-conversation, what happens when the user deletes the conversation mid-draft? Engineer: the draft is dropped with its conversation, exactly like the transcript; no new persistence format needed. Accessibility Steward: headings must not become fake focus stops — use semantics heading only on real section titles. Performance Realist: the index cache must not resurrect a conversation whose file was corrupted; the rebuild-on-mismatch rule covers it and keeps the files authoritative.

**Round 4 — stop condition.** No new objection. Founder-level choices: which units ride 1.2.0; whether the English copy pass is commissioned; whether listing assets move now or with the release; whether the startup re-architecture is deferred to a measured 1.3.0 program.

## 6. Maestro's verdict

### 6.1 Verdict table

| Unit | Verdict | Train |
|---|---|---|
| **C1-O1** startup quick wins (index cache, search off-main, Lazy sections, markdown throttle, queue coalescing) + warm-after-first-frame | **SURVIVED** | 1.2.0 |
| C1-O2 full startup re-architecture | **DEFERRED** — measured program with D1 phone trace | 1.3.0 |
| **C2** motion | **CLOSED — no work** (restraint is the design; OS reduce-motion honoured) | — |
| **C4** download honesty | **ABSORBED by FD-7 (Tier B)** — no duplicate work | 1.2.0 (via Tier B) |
| **C3-O1** cheap IA bundle (draft per conversation, lazy "+", row dates, chip doorway, attach-sheet honesty, export entry) | **SURVIVED** | 1.2.0 |
| C3-O2 deep IA (edit/resend, import/restore, settings vocabulary) — import ranked above edit if only one | **DONE in 1.3.0 (import + edit/resend)**; settings vocabulary not taken | 1.3.0 |
| **C5-O1** copy system (number helper, copy lint, channel label, unused strings, native EN pass) | **SURVIVED** | 1.2.0 |
| **C6-O1** a11y verified round (headings, citation target, digits via C5) | **SURVIVED** | 1.2.0 |
| C6-O2 TalkBack listening pass | **DEFERRED to hardware** | 1.2.0 verification / early 1.3.0 |
| **C7-O1** claims pass now, listing refresh at 1.2.0 | **SURVIVED** | repo now; assets at release |

### 6.2 What each unit changes (implementation level)

**C1-O1.**
1. FileConversationLibrary: persist a cached index (id, title, preview, count, updatedAt, file mtime/size). On load, use it when every listed file exists with the same mtime; otherwise rebuild (files stay authoritative). Removes N transcript parses from cold start.
2. ChatHistory search: debounce ~250 ms, run search off the main dispatcher against the in-memory index/preview, keep the result list stable while typing.
3. Library/history lists: Lazy sections so off-screen documents and media rows do not compose.
4. Markdown: during streaming, parse at a bounded rate (or render an incremental tail) and do one full parse on completion; the final text is identical.
5. Download queue: persist phase transitions always; progress ticks coalesced to at most 2 Hz; a process death still leaves a PAUSED row within 0.5 s of the last tick (the existing repair semantics are unchanged).
6. Startup warm-up: restore the selected model after first frame, not during graph build; the chip keeps its current loading state.

**C3-O1.**
1. Draft per conversation: hold drafts keyed by conversation id in ChatStore (memory + saved-state), restore on open, drop with deletion; new chat starts empty.
2. Lazy "+": newConversation creates the transcript on first send; the active id is set immediately so editing/attachments still work; pruning covers the stray empties created before the fix.
3. Row date: render updatedAt with the shared formatter (relative under a week, then short date).
4. Chip doorway: Unloaded/no-selection opens Library directly; Failed opens the sheet with retry; Ready opens the passport.
5. Attach sheet: show only kinds this build can import, with one line naming what is unavailable and why (no dead rows).
6. Export entry: add Export to the conversation screen menu, keeping the existing history-row menu.

**C5-O1.**
1. Numbers: one composable/helper for integers, percents, byte sizes and timestamps using Latin digits and locale-aware separators; replace PrivacyFormat.formatTimestamp and ad-hoc percentage formatting.
2. Copy lint: extend the parity test to fail on unused strings (excluding documented exceptions) and on absolute network claims in user-visible resources.
3. Channel: map BuildConfig.STORE to localized display names (free/play), never the raw id; fall back to the raw value only for an unknown channel.
4. Remove or wire the unused action_mic strings once dictation's surface is confirmed.
5. Native English pass: a full read of EN resources by a native copywriter (content work; the founder approves commissioning it), covering the empty state, onboarding promise, settings summaries and error copy.

**C6-O1.**
1. headingSemantics() on the remaining section titles: Library segment headers and History sections (screen titles, settings groups, dialog titles and markdown headings already carry it).
2. Citation chips: minimumInteractiveComponentSize (48 dp) while the visible pill stays 32 dp; keep the single clickable node.
3. Privacy timestamps and any remaining locale digits come from the C5 helper.

**C7-O1.**
1. metadata/app.sirrak.yml: replace the absolute with the three user-initiated endpoints and what each sends.
2. documents_note: state that the document itself is not sent, without the global absolute.
3. PRODUCT.md: line-by-line alignment with the shipped tree.
4. At 1.2.0: what's-new for 1.2.0 (and the 1.1.2 entry if it ships separately), screenshots from the release device run, data-safety answers matched to the network log.

### 6.3 Tests and evidence

- Unit: index-cache use/rebuild on mismatch; search result equality vs the old path; markdown final text equality; queue persistence after coalescing (phase change always persisted, tick loss bounded); draft move/drop; lazy "+" (first send creates one transcript); row date formatting; number helper across locales.
- Device (emulator-5556, AR and EN): cold start before/after with 30+ conversations (compare first-frame and time-to-library); Library scroll; stream during scroll; queue during download (log write count); reopen drafts; new-chat-plus-then-leave leaves no empty row; row dates; chip one-tap to Library; attach sheet without dead rows; export from conversation menu; citation chip accessibility tree; headings in the tree.
- D1 phone (later): startup trace (graph, model warm, media index), TalkBack pass, real download speed/ETA judgment.
- Copy: parity + lint tests green; the English pass reviewed by a native reader.

### 6.4 Step Zero (cheapest falsification of Tier C)

Create 30 conversations on emulator-5556, cold-start with a stopwatch and a method trace, then repeat after C1-O1. **Kill criteria:** first frame or time-to-library regresses; a conversation missing after the index-cache change; a draft surviving into the wrong conversation; an empty transcript created by "+" after first-send change; queue death repair slower than one tick window; markdown final text differs by one character from the current parse; any new string missing in one locale.

### 6.5 Train allocation

| Train | Tier C slice | Notes |
|---|---|---|
| **1.1.2** | none (Tier A only; C7 docs may change in the repo but no app string ships here) | frozen scope preserved |
| **1.2.0** | C1-O1, C3-O1, C5-O1, C6-O1, C7 docs + listing refresh at release; C6-O2 listening pass if the phone is available | sit behind FD-7 Tier B and the 28M work; sequence B2/B3 and C1-O1 library changes together |
| **1.3.0** | C1-O2 measured startup program, C3-O2 deep IA (import/restore above edit/resend), dictation meter/denial, download speed/ETA | **as shipped 29 Nov:** C3-O2 import/restore + edit/resend, dictation meter/denial and download speed/ETA are in 1.3.0; C1-O2 stays deferred (no arm64 phone, FD-16) — [docs/47](47-1.3.0-release-record.md) |

**Cost order (relative):** C1-O1 M, C3-O1 S-M, C5-O1 M (mostly content), C6-O1 S, C7-O1 S + release M. 1.2.0 grows by roughly the size of Tier B.

### 6.6 Founder decisions requested

1. **Approve Tier C units as ruled** — C1-O1, C3-O1, C5-O1, C6-O1, C7-O1 in 1.2.0; C1-O2 and C3-O2 in 1.3.0; C2 closed; C4 absorbed by Tier B. Yes/no.
2. **English copy pass:** commission the native English rewrite in the 1.2.0 wave (recommended), or keep the current EN pass and do copy edits only?
3. **Deep IA ranking (1.3.0):** import/restore before edit/resend (recommended, it protects exported work), or the reverse?
4. **Startup:** accept the measured 1.3.0 program gated on the D1 phone trace (recommended), or bring C1-O2 forward into 1.2.0?

### 6.7 What fell (not to be re-proposed blind)

Formal startup re-architecture on emulator numbers; a motion system; adding accessibility conformance claims without a TalkBack pass; per-item copy edits without a lint; adding download honesty work that Tier B already owns.

### 6.8 First action

~~Await decisions 1-4, then run Tier D and Tier E through the same protocol.~~ **Answered 28 Nov 22:17 (+03:00) — see §7.**

## 7. Decision log (founder, authoritative)

| ID | Decision | Status |
|---|---|---|
| **FD-10** | **Tier C ruling approved as recommended:** C1-O1 (startup quick wins), C3-O1 (cheap IA), C5-O1 (copy system incl. native English pass), C6-O1 (verified a11y round), C7-O1 (claims/docs now, listing refresh at release) → **1.2.0**. C1-O2 (measured startup program) and C3-O2 (deep IA) → **1.3.0**. C2 (motion) closed; C4 absorbed by Tier B. | **APPROVED (22:17 +03:00)** |
| **FD-11** | **Native English rewrite commissioned** in the 1.2.0 wave (content work, not code); every locale keeps its own native copy (FD-5). | **APPROVED** |
| **FD-12** | **Deep-IA ranking:** import/restore of exported transcripts comes **before** edit-and-resend in 1.3.0. | **APPROVED** |
| **FD-13** | **Startup:** the full re-architecture (C1-O2) is a measured **1.3.0** program gated on the D1 phone startup trace; 1.2.0 ships only the C1-O1 quick wins and the after-first-frame model warm-up. | **APPROVED** |
| **FD-14** | Implementation still waits for the complete tier review (D, E) and the single combined plan (FD-4/FD-6). | **IN FORCE** |

**Consequences carried into the combined plan**

- 1.2.0 scope is now: 1.1.2 release first (Tier A), then the approved Tier B set, the approved Tier C 1.2.0 slice, the Tier D work (D1/D2/D3), the 28M feature, and the C7 listing refresh at release.
- 1.3.0 scope is now: the D1-measured startup program, import/restore then edit/resend, dictation meter/denial, download speed/ETA, TalkBack pass remainder.
- The English rewrite, the copy lint and the number helper must land in the same wave as the strings they replace; the founder's FD-5 forbids partial per-locale landing.
- The C1-O1 library-index change and the B2/B3 transcript-format change touch the same file; the plan sequences them as one tested step (already recorded in §4 second-order effect).