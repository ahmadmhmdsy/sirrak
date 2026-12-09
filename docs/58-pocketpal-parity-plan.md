# 58 — PocketPal parity-and-beat plan: gaps, solutions, parts and gates

**Status:** binding execution plan after council round 2 (2026-12-05) and **amended by council round 3 the
same day** (§14; founder's four new directions and the seven additions) — the six measured wins, the five parity
targets and the deliberate non-copy list remain the agreed plan; production/Play rollout remains founder-gated
until he confirms the feature set is complete (docs/59 §1–§2, §8).
Supersedes docs/57 §10 where the two differ on dates, work-package sizing, the TTS gate and the Play window;
docs/57 remains the evidence base.
**Scope:** 1.5.0 tail, 1.6, 1.7, 1.8 and the continuous gates. **No code starts until Part 0 closes and the
1.5.0 gate passes.** **Legal:** facts and ideas only; no PocketPal code, wording or assets; no public
comparison without the clearance review (docs/57 §11).
**Evidence:** docs/57 and its evidence root; council round 2 memos in *build/research/pocketpal/council2/*
(strategy, engineering, adversary); the tree itself (1.5.0 frozen, 15 modules, 990 JVM tests).

---

## 0. The answer in one page

The founder's instruction — *be on par with or beat PocketPal, close every gap, step by step* — is accepted
with one honest correction. **Feature-count parity is unwinnable and undesirable:** PocketPal ships 39 releases
in 2026, 16 locales, a marketplace and a 305 MB APK, and its reward is 1M+ installs at 3.0★. Matching its
inventory would import its failure modes and its maintenance bill.

What is winnable, and what this plan does:

1. **Parity on the jobs a stranger feels first:** first-run completion, model choice that is not blind, voice
   output, evidence that the numbers are real, and a Play listing that reaches the persona.
2. **A measured win on six aspects PocketPal cannot produce on the same phone offline:** cited Arabic document
   answers, real per-app RTL, download integrity, one true claim set, licence visibility, non-destructive chat
   operations.
3. **Deliberate non-parity, stated with the competitor's own failure as evidence:** no marketplace/accounts, no
   hands-free voice, no leaderboard upload, no 16 locales, no NPU chase. The model-chosen tool loop is **gated by
   measurement** (1.9, not refused); GPU is a **2.0 conditional experiment** (council round 3, §14); assistant
   role and image generation are **2.0 platform questions**, not 1.x features.
4. **Zero overclaims.** "Beat" is defined as six re-runnable measured advantages plus no sentence ahead of its
   evidence. It is never defined by installs, stars, rating or cadence — none of which a plan can schedule.

**The ledger, stated honestly:** of the fourteen gaps in docs/57, this plan funds **seven** (G1–G7; G2 is
gated on TTS-A and G5 is the Play preflight), makes **one** conditional (G8 local API, 1.9), and **refuses or
defers six** (G9–G14) with reasons. "Remove all gaps" is not achievable in this generation; closing the seven it
funds, naming the six it does not, and proving every claim is.

**The calendar's critical path is not a feature — it is a phone.** AC-12 (2026-12-22) and AC-17 (2026-12-30
kill-date) are 1.5.0 gates, and every proof in this plan (measured model card, benchmark, first-contact log,
TTS-A2) is a phone artefact. A device must be in hand by **2026-12-15**.

**The plan in four parts:**

| Part | Window | What ships | Gate |
|---|---|---|---|
| **Part 0 — inputs** | 2026-12-06 → 12-19 | Device, named outsiders, licence posture, doc-truth pass, WAVs, budgets, scope approval | G0 |
| **Part 1 — 1.6 "the evidence release"** | code 12-24 → plan **2027-01-28** | W1–W7 (14 founder-days): one claim set, measured model cards, non-destructive retry, fence, honest eval, first-contact fixes, reliability loop | S0-8, S0-5, S0-1, S0-6a |
| **Part 2 — 1.7 "read-aloud or the fallback"** | A1 01-15, A2 01-29, ship **2027-03-15** | Voice pass (21–24.5 d) or fallback (9–11 d); Play closed test of the frozen 1.6 AAB 01-26→02-09 | TTS-A1/A2, TTS-B, S0-3/4, D7 |
| **Part 3 — 1.8 "fix the moat before widening it"** | late May 2027 | RAG debt, personas-as-records, tool **platform** (explicit buttons), licence-class gate, T5 on ≥2 models; the share target + QS tile, the A-3 fix and A-4 diagnostics were **re-slotted into 1.9** (§17) | APK ≤ +20 MB, no new permission |
| **Part 4 — 1.9 "the measured release"** | target Q4 2027 (09-15), conditional | The 1.8 deferrals (share target + QS tile, A-3 fix, A-4 diagnostics), Model-chosen loop **only if T5 passes** (it did not: §17), A-2, A-7, ACTION_ASSIST entry, local API if requested | T5 re-run; no new permission |
| **Part 5 — 2.0 "the platform release"** | 2028 H1 (**shipped 2026-12-09 under the emulator-only decision**) | GPU A/B on two devices, assistant role, image-generation spike, bounded background continuation — one major surface per release. Shipped: **bounded continuation only**; the other three are refused/deferred in docs/64 with their revisit conditions | Two-device evidence, clean model and Play pre-review could not exist under the emulator-only, GitHub-only decision, so the refusal is recorded rather than faked (docs/64) |

**What I need from the founder before any code** (detail in §8): a device; named strangers/listeners/rater;
the espeak-ng GPL posture; support and APK budgets; December availability; the never-gate list in writing; Play
account facts; approval of this scope and its dates. Two of these block everything: **the phone** and **the
people**.

---

## 1. Council round 2 — how the plan was corrected

### 1.1 Seats and question

The same three seats (Strategist, Engineer, Adversary) plus the Maestro were asked one question: *turn the
docs/57 verdict into an executable plan that makes Sirrak at least on par with PocketPal and measurably better
where it counts, without pretending the gaps can all be closed.* They read docs/57, the round-1 memos, all
findings and the tree. Their memos are the record; this section is the ruling.

### 1.2 The six deviations, and the Maestro's ruling on each

| # | Deviation from the round-1 plan | Why (evidence) | Ruling |
|---|---|---|---|
| **D1** | 1.6 is **14 founder-days (W1–W7)**, not 18; the benchmark is a range on the model card, not a new module; the rest is conditional | docs/57's own rows sum to 18.5 product days + 3 gate, not "≈15"; at 30 h/week that is 4.7 weeks; the tree already has a page mechanism (*PageContribution*, *PageIds*) and *LlamaNative* counters | **Accepted.** 1.6 commits W1–W7; C1–C4 are conditional; plan date 2027-01-28 |
| **D2** | The "24-case Arabic eval" is a **retrieval/text test, intentionally model-free**; it cannot become a model-quality page | *ArabicEvalTest.kt:18-20* says so explicitly; the 24 cases cover normalisation, sentence split, BM25 retrieval and negative controls | **Accepted.** Relabel it, publish it as a retrieval eval (W5), and run the model-output protocol separately (C4/1.7). docs/57 corrected |
| **D3** | TTS-A cannot be one 01-15 gate with no phone: split **A1 desk (01-15)** and **A2 build/phone (01-29)**; the 1.7 date is set on the A2 verdict | The spike's WAVs are absent (only an empty CSV template), the diacritizer is unbuilt, and RTF/memory need the phone | **Accepted.** 1.7 target 2027-03-15, set on 01-29 |
| **D4** | AC-17 is a **1.5.0 gate**, not a 1.6 work package; counting it twice inflated 1.6 | docs/56 §7 puts it on the 1.5.0 publication, due 12-30 | **Accepted.** AC-17 lives in Part 0/1.5.0; W6/W7 implement fixes and collect the evidence |
| **D5** | Play must closed-test the **frozen 1.6 AAB** in the 01-26→02-09 gap, not the 1.7 dev build | The listing's data-safety answers must match the shipped build; 14 days is calendar time and must not collide with the voice build | **Accepted.** Play window fixed; no production rollout before 1.7 |
| **D6** | "Remove all gaps" is refused: G8–G14 cost ≈83–101 founder-days plus a backend, accounts and moderation | Six gaps require a different business, not a different sprint | **Accepted.** Fund seven, refuse/condition the rest, state it in the release record |

### 1.3 Engineering corrections adopted

1. **E5 fence is 1 day, not 1.5:** *RagPromptPolicy.defaultInstructions* already tells the model to treat source
   text as untrusted; the missing pieces are nonce delimiters and injection tests.
2. **E6 splits:** E6a deterministic items in CI (model-free, 1 day) and E6b a device generative protocol
   (1.5 days, conditional). A page that mixes them must label each part.
3. **E3 needs no new module:** a benchmark page in *:feature:models* (library.benchmark) reuses *PageContribution*
   and *PageIds*; a separate module would add a day and wiring for no evidence.
4. **The TTS engine is already in the APK:** sherpa-onnx 2.0.1 classes and arm64 JNI ship via *:engine:whisper*;
   engine wiring is ~1.5 days. The new artefact is *piper-phonemize 1.5.9* (own .so + espeak-ng GPL).
5. **The voice must come from huggingface.co**, the already-declared host; a GitHub-release voice would be a
   fourth endpoint and would change every claim surface. The voice download is declared as a user-started
   download in the same registry (W1) before its button exists.
6. **Retry is a new collaborator, not more ChatStore:** *ChatStore.kt* is 1,894 lines; a *RetryCoordinator* in
   *:feature:chat* keeps the god object from growing.

### 1.4 Where the seats disagreed, and the ruling

| Disagreement | Strategist | Adversary / Engineer | Maestro |
|---|---|---|---|
| 1.6 size and date | E1–E9, 18 d, 01-28 | 14 d core + conditional; 01-28 plan, 01-21 stretch only at 35 h/week | **14 d core + conditional; 01-28** |
| Benchmark surface | A benchmark screen (4 d) | Range on the model card first; screen only if spare days | **Range on card is the evidence; screen conditional (C3)** |
| TTS gate | One 01-15 decision | A1 01-15, A2 01-29 | **Split; 1.7 date set 01-29** |
| Play timing | Start in January in parallel | Test the frozen 1.6 build in the gap; no production before 1.7 | **Frozen 1.6 AAB, 01-26→02-09** |
| "Beat" framing | Per-job scorecard, no comparison | Six measured advantages + zero overclaims; no public comparison | **Adversary's definition; no comparison, ever in copy** |
| 1.7 pass branch at 25 h/week | Do not promise it | It does not fit; fallback is the low-capacity plan | **Fallback is a first-class branch, not a failure** |

### 1.5 Qiyas card for "beat"

- *Al-far':* make Sirrak the better product for the Arabic-first, privacy-first, document-using phone user.
- *Al-asl:* PocketPal's rise (1M+ installs) and its wound (3.0★); Sirrak's own 1.5.0 first-contact work.
- *Al-'illa:* installs followed *access* (a Play listing) and *breadth*; the rating followed *unreliability* and
  *claims ahead of evidence*. The transferable cause is not the inventory; it is **distribution plus a
  checkable method**. Their eval page and leaderboard eligibility rules are why 10,000 people still star a
  3.0★ app.
- *Tanqih:* 39 releases, 16 locales, four TTS engines, the marketplace, the leaderboard backend and the NPU
  numbers are incidental; none of them produced trust.
- *Conditions:* Sirrak must (a) reach the persona through Play, (b) publish a method a stranger can re-run,
  (c) keep every sentence behind evidence, (d) win the Arabic/RTL/document job on the same phone offline.
- *Verdict:* the plan is a distribution-and-evidence plan with a voice gate, not a feature-parity plan.

---

## 2. Win conditions and the 16-aspect scorecard

### 2.1 Definitions (binding)

- **On par** = for one user job (J1–J5, J9 in docs/04 §2.4), an unassisted stranger on an A54-class phone
  (6 GB, metered data) reaches the same outcome offline, with no account, and the failure rate is measured,
  not asserted. Parity is claimed per job, never as a surface count.
- **Sirrak win** = for one job, the outcome cannot be produced by PocketPal today on the same phone offline,
  and a third party can re-run the proof from the repo: phone capture + published method + a number that
  reproduces.
- **Deliberate non-parity** = a refusal, with the competitor's failure as the evidence.
- **Measured publicly:** first-contact completion (n=5 strangers), grounded-answer item results, TTS
  intelligibility (5 blind listeners), benchmark spread, claim mismatches (target 0), crash-free sessions,
  the RTL screenshot matrix.
- **Never measured against them:** installs, stars, cadence, locale count, voice count, model count, tok/s on
  their hardware, store rank.

### 2.2 Scorecard (target state after 1.7, late March 2027)

| # | Aspect | Class | The win, or why we refuse | Proof artefact |
|---|---|---|---|---|
| 1 | First run | Parity, must exceed | Install → model → one complete Arabic answer → one saved PDF in ≤10 min, unassisted | AC-17 log + 5-stranger log + phone captures |
| 2 | Chat core | **Win (held)** | Retry on another model keeps both attempts and both model names; edit/undo already ship | JVM test on message ids/text; export marks both; 6 GB phone switch |
| 3 | Models | **Win on integrity, parity on breadth** | Licence *with source*, quant, RAM fit, measured tok/s range on this phone | Card-schema test over every catalogue and HF row; SHA-256 on every install path |
| 4 | Documents / RAG | **Win, uncontested** | A cited Arabic answer from the user's own PDF, five formats, per-document scope | 40-item device eval, per-item JSON, citation-correctness column |
| 5 | Vision | Parity | Same job; no OCR claim until OCR is real | Existing capability gate; claim absent from copy |
| 6 | Dictation | Parity, leaner | AR/EN/auto, level meter, denial route | 20-sentence phone WER printed as a range, dialect stated |
| 7 | Read-aloud | **Gated: parity, win only if measured** | A cited Arabic answer read aloud offline with an honest voice state — not 40 voices | TTS-A1/A2 record; registry row before the button; airplane-mode test |
| 8 | Hands-free | **Deliberate non-parity** | They gate it behind Plus — a revealed support-cost judgement; our Iraqi WER is 46.8% | Revisit only at ≤25% Iraqi WER + phone battery bound |
| 9 | Personas | **Non-parity on the market; records at 1.8** | Portable JSON record, no avatars, no accounts, no UGC | Precedence matrix 100%; 10 mixed-script names at 130% |
| 10 | Tools | **Non-parity on the loop; buttons at 1.8** | Deterministic recompute, no network, no model-chosen call before T5 ≥70% | Recompute test per tool; 0 allowlist violations |
| 11 | Evidence | **Win = method; non-parity = leaderboard** | Local benchmark range + published retrieval eval + device protocol with κ and limits | Spread ≤15%; config hash; per-item results; no device ranking |
| 12 | Privacy / claims | **Win (held), extended** | One registry renders audit page, site, About and the Play answers | S0-8: 0 mismatches; every surface generated |
| 13 | Arabic / RTL | **Win (held, unproven on phone)** | Whole app mirrors on an en-US phone; 16 locales are not a substitute for direction | S0-2 phone screenshot matrix; no reversal in mixed strings |
| 14 | Distribution | **Parity target (Play); non-parity on monetisation** | A listing that reaches the persona; free core; no gate on chat/documents/voice | 12+ testers × 14 days; crash-free ≥99.5%; ANR <0.5% |
| 15 | Engineering | **Win on structure; adopt two checks** | Modules and state contracts plus artefact gates | Gate list green; native payload allowlist; dead-code check |
| 16 | Licences / assets | **Win, extended** | Licence source per card; a voice row in the registry before its download exists | Drift tests green; 0 unregistered APK assets |

**Counts after 1.7:** 6 wins (2, 3, 4, 12, 13, 16), 5 parity (1, 5, 6, 11, 15), 3 deliberate non-parity
(8, 10, 14 today), 1 gated (7), 1 deferred (9). The two axes a stranger feels first — voice and distribution —
are the two still behind; that is the honest shape of "beat".

### 2.3 The proof set (self-contained, never comparative)

A stranger can check all five without knowing PocketPal exists: the AC-17/first-contact log, one model card
with a phone-measured range, the eval page with n/κ/limits, the claim page that matches the app, and the
TTS-A record. The public line is **"your files, your phone, your Arabic — and we publish the numbers"**.
No comparison table, no "beats PocketPal" copy, no "best Arabic" claim.

---

## 3. Gap ledger — seven funded, one conditional, six refused

Status key: **FUNDED** = in 1.6/1.7/1.8 with a gate; **COND** = named condition; **REFUSED/DEFERRED** = not
this generation, with the reason. Effort is founder-days at 5–6 productive hours.

| # | Gap | Solution (what "closed" means) | Release | Effort | Proof | Status |
|---|---|---|---|---|---|---|
| G1 | First-contact completion | W6 notification rationale + denied path; pre-download size/time/first-token line; fit-first audit; W7 30-min reliability loop; AC-17 stranger evidence | Part 0 + 1.6 | 3.5 | AC-17 log + 5 strangers; captures | **FUNDED** |
| G2 | Arabic read-aloud | TTS-A1 desk (licence/route/gold set) by 01-15; TTS-A2 prototype (DER, listeners, RTF) by 01-29; then voice pack, engine, playback, UI, diacritizer | 1.7 (gated) | 21–24.5 + 3 gate | TTS-A record; dead-button test; licence row | **FUNDED, GATED** |
| G3 | Evidence surfaces | W2 licence/quant/RAM/context + measured tok/s range on every card; W5 published retrieval eval; C4/E6b model-output protocol; M6 page | 1.6 + 1.7 | 4.5–9 | Card schema test; eval page with n/κ/limits | **FUNDED** |
| G4 | Non-destructive retry with another model | W3 RetryCoordinator: keep the old answer and model, fit-filtered picker, restore on failure, export both | 1.6 | 2.5 | JVM test on ids/text/model; phone switch | **FUNDED** |
| G5 | Play distribution | Part 0 Play facts; W1-generated data-safety answers; listing assets; 12+ testers; closed test on frozen 1.6 AAB 01-26→02-09 | 1.6 + 1.7 | 2 + calendar | D7 thresholds; 0 mismatches | **FUNDED** |
| G6 | Personas as portable records | JSON record (prompt, greeting, suggested prompts, recommended model); five curated Arabic personas; no avatars/accounts | 1.8 (or 1.7 fallback) | 3 | Precedence matrix 100%; mixed-script render test | **FUNDED** |
| G7 | Deterministic local tools | Calculator, date/time (Hijri↔Gregorian), units behind explicit buttons; deterministic recompute; no network | 1.8 (or 1.7 fallback) | 3.5 | Recompute test per tool; 0 allowlist violations | **FUNDED** |
| G8 | Local OpenAI-compatible server | Loopback-only, per-install key, caps, read deadline, published threat model, opt-in developer feature | 1.9 | 8–10 | Threat model + security review | **COND** |
| G9 | Hands-free voice | VAD→ASR→LLM→TTS with barge-in, battery budget, Iraqi ASR ≤25% | 1.9 or never | 12–16 | Phone battery test; WER | **DEFERRED** |
| G10 | GPU/NPU | **GPU** measured A/B, capability-checked, after a CPU baseline on the phone, two devices; **NPU refused** (round 3) | GPU 2.0; NPU never | 8–12 GPU | Two-device measurement; real backend reported | **PARTIALLY FUNDED (GPU)** |
| G11 | MCP client | Local-only transport, allowlisted tools, no remote server | 1.9+ | 9–12 | Security review; no network transport | **DEFERRED** |
| G12 | 16 locales | Verified locale QA, font coverage, RTL matrix, 100% strings | 2.0 at the earliest | 3/locale forever | A named maintainer per locale | **REFUSED now** |
| G13 | Marketplace/accounts | — | never | 25+ | — | **REFUSED** |
| G14 | Leaderboard upload | — | — | 8–10 + backend | — | **REFUSED** |

**Why the six refusals are not a failure.** Each is either a different business (marketplace, leaderboard
backend), a support surface that would consume the release capacity (hands-free, MCP, local API), or a
maintenance tax that dilutes the one locale that is the brand (16 languages). Their absence does not stop
Sirrak from beating PocketPal on the jobs that matter; their presence would stop the releases that do.

---

## 4. The plan, part by part

### Part 0 — founder inputs (no code; 2 founder-days + calendar; due 2026-12-19)

**Goal:** remove the unknowns code cannot fix. Gate **G0**: every item has a name, a date or a written answer.
If G0 fails, 1.6 runs the 8.5-day minimum credible plan (§6.3) and E3/E6b/TTS-A are marked unfunded, not
silently late.

| WP | Input | Owner | d | Acceptance |
|---|---|---|---|---|
| P0.1 | **Device in hand**: A54-class, ≥6 GB, arm64, battery temperature readable | founder | — | Serial in *adb devices*; a model runs; *dumpsys battery* works; due **2026-12-15** |
| P0.2 | **Names**: stranger A for AC-17; five naive testers (need 3 passes); five blind listeners (3 Iraqi); one second eval rater; consent recorded | founder | 0.5 | Names + dates in *build/research/council2/inputs.md*; due **12-19** |
| P0.3 | **Doc-truth pass**: docs/04 SET-3 GPU/NPU "P0", SET-6 leaderboard "P1", TTS-in-v1.1 rows; docs/06 1.1/1.2 labels; docs/17 verdicts; PRODUCT.md v1.1 list | founder + Lead | 0.5 | One commit; *check-copy* green; no doc claims a capability 1.5.0 lacks |
| P0.4 | **Licence posture — decided 2026-12-05:** no GPL, no NC/ND, no OpenRAIL voice; own Apache-2.0 Arabic G2P + CC0/CC-BY voice on the Apache-2.0 sherpa runtime; voice host = huggingface.co; licence matrix before any TTS code | founder + licence memo | 0.5 | docs/05 and docs/59 §4 record the decision and the permissive-only route; TTS-A1 proves licence-clean before code; due **2027-01-08** |
| P0.5 | **Re-synthesize the 20 rating WAVs** (the repo holds only the empty CSV) and put them in the listeners' hands | founder | 0.5 | 20 WAVs + sheet; five listeners scheduled |
| P0.6 | **Budgets and rules**: support ≤5 h/week until Play is stable; APK ceiling +25 MB for voice; December availability; never-gate list in writing; scope/date approval | founder | 0.5 | Written in the 1.6 scoping commit |
| P0.7 | **Play facts**: account (personal/org), merchant and jurisdiction, AI-content reporting requirement | founder | 0.5 | Written answer; no listing work before it |

### Part 1 — 1.6 "the evidence release" (14 founder-days; code from 2026-12-24; plan date **2027-01-28**)

**Goal:** every public sentence checkable, every model card answers the buying question. No new engine,
permission, endpoint, download or licence. **Gate:** S0-8 (claims), S0-5 (variance), S0-1 (stranger, from
1.5.0), S0-6a (eval page).

| WP | Work package | Closes | d | Acceptance test |
|---|---|---|---|---|
| **W1** | **One claim set.** The endpoint registry (app.json + policy version) is the only source; a generator emits the site enumeration, the store answer sheet and the audit rows; *ClaimDivergenceTest* + regeneration diff in *release-check.ps1*. Play's console form cannot be generated, so it is transcribed, dated and hash-pinned in *store/play/console-answers.md* and the doc says so | G5 preflight, E1 | 2.5 | A fake fourth endpoint fails three tests at once; preflight 0 mismatches |
| **W2** | **Model cards with a measured range.** Licence + source URL, quant, RAM fit, context, tok/s range from three stored runs, Arabic note only when measured; "Measure on this phone" action; unknown/stale/measured states. No new module: page in *:feature:models* | G3, E2 | 3.5 | Schema test over every catalogue and HF row; unknown licence cannot auto-download; spread >15% shows a range only |
| **W3** | **Non-destructive retry with another model.** New *RetryCoordinator* in *:feature:chat* (not more ChatStore); persist previous attempt + model; fit-filtered picker; restore on failure; export both attempts; 1.5.0 exports still import | G4, E4 | 2.5 | Old id/text/model survive success, failure, restart; refused model cannot be chosen; phone switch on 6 GB |
| **W4** | **Untrusted-text fence.** Nonce-delimited source block in *RagPrompt.compose*, existing instruction kept; six Arabic/English injection cases; golden prompt | E5 | 1 | Fence in the golden prompt; no citation fabricated from injected text; 24 legacy cases unchanged |
| **W5** | **Eval honesty.** Relabel the 24-case suite as a deterministic retrieval/text eval (it is model-free: *ArabicEvalTest.kt:18-20*); extend to ≥40 cases; publish items, n, config hash, pass criteria and "what this does not measure" on the site. Model-quality protocol is separate (C4/1.7) | G3, E6a | 1 | Page fails the build if n≠40; a test proves the suite never constructs an engine; page labels it retrieval |
| **W6** | **First-contact fixes.** Notification rationale + a denied path that still shows progress; pre-download line (size, time on this connection labelled estimate, expected first token); fit-first ordering audit; collect AC-17 evidence from the stranger | G1, E7 | 2 | AC-17 as written; three phone captures; the same step is not failed twice |
| **W7** | **Reliability loop.** 30-minute scripted session: memory-pressure signal, background return, cold relaunch, stop mid-stream, model switch; no phantom row, no lost answer, stop is a state | G1, E8 | 1.5 | Loop passes on the phone; logcat + captures committed |

**Conditional (only if ≥4 spare founder-days before 2027-01-08; each droppable alone, in this order):**

| WP | Work | d | Acceptance |
|---|---|---|---|
| **C1** | TTS-A1 desk gate: licence matrix, three diacritizer routes, 100-word gold set, size budget; no shipped code | 2 | Route table + gold set committed; decision recorded by **01-15** |
| **C2** | TTS-A2 prototype: chosen diacritizer built, DER measured, 20 sentences × 5 blind listeners, RTF with the LLM resident, first audio | 4–6 | DER ≤5%; mean ≥4.0, no sentence <3; RTF ≤0.35; first audio ≤800 ms; voice ≤30 MB; decision **01-29** |
| **C3** | Benchmark screen (3 runs, spread, cold run, temperature) if C2 has not started | 1.5 | Spread ≤15% or range only; emulator never published |
| **C4** | Model-output eval: 40 frozen prompts, 2 raters on 20%, κ, per-item results | 4.5 | κ ≥0.6; no ranking, no aggregate in store copy |

**Drop order if 1.6 runs late:** C4 → C3 → C2 → C1 → W5 page becomes method-only with n=24. **Never drop
W1, W3, W6 or W7** — they are the ways the app can lie, lose data or fail a stranger.

### Part 2 — 1.7 "read-aloud or the fallback" (opens on the A2 verdict, **2027-01-29**; ship **2027-03-15**)

**Pass branch (21–24.5 d + 3 gate days):**

| WP | Work | d | Acceptance |
|---|---|---|---|
| Voice pack | Catalogue entry kind=voice on the existing download path: SHA-256, resume, queue, audit, registry row before the button, delete, licence text; voice hosted on huggingface.co (already declared) | 3 | Download appears in the audit log and is hash-verified; deleting reclaims bytes |
| Engine | *:engine:tts* on the already-shipped sherpa-onnx AAR + *piper-phonemize*; guard refuses unvocalized input | 1.5 | Unit test refuses a harakat-free string; warm load under 1 s |
| Playback | Foreground-only, activity-scoped, clause-first queue with one-deep prefetch, audio focus, stop within 200 ms, speed 0.8–1.2; **no media service, no notification** | 4 | First audio ≤800 ms; leaving the app stops audio; no leak across 20 plays |
| UI | Per-answer play/stop, voice state (none/installing/ready/failed), visible "synthetic speech" line, licence text | 3 | Airplane-mode dead-button test; state-machine test |
| Diacritizer | Route chosen on measured DER: rules+lexicon, small seq2seq on a named runtime, or the llama slot; never ship unvocalized Arabic | 5–8 | DER ≤5% excluding case endings; «كم»/«سهلة» 18/20 |
| Close-out | Tests, copy, claims, eval page (M6) with method and limits | 4.5 | Claim table green; page builds from stored JSON |

**Fail branch (9–11 d):** eval page (1.5) + five curated persona records (3) + three deterministic tools (3.5)
+ benchmark variance polish (1) + moat-repair seed (2). Voice leaves the headline and 1.8 absorbs it.

**Play, both branches:** production/rollout is **founder-gated until he confirms the feature set is complete**
(2026-12-05); dates in this plan do not authorise a production push. A closed test of the **frozen 1.6 AAB**
(2027-01-26 → 02-09) is optional preparation if the listing work is worth doing, 12+ testers including
Arabic-only users, support ≤5 h/week. Gate D7: ≥20 stranger installs, crash-free ≥99.5%, ANR <0.5%, tester
rating ≥4.0, support <5/day. If D7 fails, stay on GitHub.

**Gates:** TTS-A1 (01-15; **licence-clean matrix first**), TTS-A2 (01-29), TTS-B (fresh install in airplane
mode shows download-or-not-installed, never a spinner or dead button), S0-3/S0-4 (voice, **no GPL/NC/ND**),
S0-6 (eval), D7 (Play, optional until the founder releases production).

### Part 3 — 1.8 "fix the moat before widening it" (late May 2027; ≈16.5 d)

| WP | Work | d | Acceptance |
|---|---|---|---|
| RAG debt | One stored copy (migration with rollback), conversation-bound media lifecycle, OCR decided or explicitly "scanned PDF unsupported" | 6 | Storage-delta test on a populated store; media deletes with its conversation; migration rollback rehearsed |
| Personas | Portable JSON records, five curated Arabic personas, no avatars/accounts | 3 | Precedence matrix 100%; 10 mixed-script names at 130% |
| Tools | Calculator, date/time (Hijri↔Gregorian), units behind explicit buttons, deterministic recompute, no network | 3.5 | Recompute test per tool; 0 allowlist violations |
| Checks | Native-payload allowlist + dead-code check in *release-check.ps1* | 1 | Both fail the build when violated |
| T5 | Format/decision measurement on the shipped model, Arabic, phone | 1 | ≥90% format, ≥70% decision, 0 allowlist violations — decides 1.9 tool loop |
| Wrap | Release write-up, eval refresh, docs/06 label retirement | 2 | Site/store rebuilt from data |

**Gate:** APK delta ≤20 MB, no new permission, storage test green. **Out:** hands-free, local API, MCP, NPU,
locales, marketplace, leaderboard upload, cloud.

### Part 4 — continuous (every release)

- S0-8 divergence test inside *release-check.ps1*; eval CI no-regression >2%; NOTICE/SBOM/licence drift (exists,
  keep); native-payload allowlist; RTL screenshot matrix on the phone.
- Monthly reliability loop on the phone; dogfood log; crash-free/ANR from the Play console once live.
- Claim table updated in the same commit as any copy, endpoint or asset change; a docs/56-style record per release.
- Quarterly re-verification of every competitor fact before any public use (git-ignored); no public comparison
  without clearance review.
- **A regression fails this release, not the next one.**

---

## 5. The six work packages that decide the releases

### P1 — Claim single-sourcing (W1, 1.6, 2.5 d; gate S0-8)

- **Steps:** enumerate every surface (About, audit page, store/play/data-safety.md, store/store-spec.json AR+EN,
  website/content/{en,ar}.json, policies.json, README, docs/56 claim table); emit one claims.json from the
  endpoint registry + policy version + flavour; render About/site/store from it; snapshot the hand-entered
  console answers with date + hash.
- **Test:** inject a fixture endpoint → generation and both validators fail; remove → green; an endpoint with no
  "when used" string fails.
- **Failure → rollback:** generated Arabic reads like template text, or the generator drifts → land the
  divergence test first against hand-written copy, generate in a second commit; the test still guards the manual
  pages.

### P2 — Model card with a measured range (W2, 1.6, 3.5 d; S0-5)

- **Steps:** add licence id + source + link, quant, RAM fit, context, tok/s range (3 runs, median + spread),
  Arabic note only when measured; a "Measure on this phone" action runs pp512/tg128 three times through the
  isolated engine and stores JSON keyed by model SHA-256; otherwise "not measured".
- **Test:** render tests for unknown/measured/stale; instrumentation for the three-run flow; spread >15% hides
  the single number; emulator results are shape-only and never shown as a phone figure.
- **Failure → rollback:** thermal drift makes the median a lie, or the honest number is bad (2 tok/s) and costs
  a sale → show the range and the spread; hide the action, keep "unmeasured".

### P3 — Non-destructive retry (W3, 1.6, 2.5 d)

- **Steps:** new *RetryCoordinator*; reuse the regenerate replacement path; persist the prior attempt as an
  optional *previousAttempt* on the message; filter by fit verdict; restore on failure with a typed reason; show
  the answering model and a "previous attempt" affordance.
- **Test:** a failed retry keeps the old answer; success shows both; export/import round-trips both; a refused
  model cannot be chosen; a 1.5.0 export imports.
- **Failure → rollback:** two models cannot be resident (the "keep" is data, not memory); reload fails after
  unload; export compatibility breaks → flag off → regenerate; the extra field is ignored by older builds, so a
  post-ship rollback is safe.

### P4 — Eval split (W5 + C4/E6b, 1.6/1.7)

- **Steps:** state what the 24-case suite is (normalisation, tokenisation, sentence splitting, BM25 retrieval,
  negative controls; intentionally model-free); extend to ≥40 cases; publish items, n, config hash, pass criteria
  and "what this does not measure"; keep the model-output eval separate with two raters.
- **Test:** build fails if n≠40 or a case is unclassified; a test asserts the suite never constructs an engine;
  page hash matches the frozen items; every published number traces to a stored JSON.
- **Failure → rollback:** κ <0.6 after two item rewrites → method page with the automated subset, labelled
  "tested, item-level, not ranked"; never call it a model-quality score.

### P5 — TTS playback path (1.7 pass branch, 8.5 d)

- **Steps:** extend the catalogue with kind=voice → reuse *ModelDownloader* (hash, .part, queue, audit, HF host)
  → *:engine:tts* on the shipped AAR + *piper-phonemize* → clause-first synthesis queue on a dedicated
  dispatcher → activity-scoped player with audio focus; render sentence k+1 while k plays; buffers bounded to
  two clips.
- **Test:** first audio ≤800 ms; RTF ≤0.35 with the LLM resident; peak RSS under the 6 GB headroom; stop within
  200 ms; no leak across 20 plays.
- **Failure → rollback:** OOM kills the isolated engine service → foreground-only already removes the service;
  if still OOM, ship voice behind a build flag and no read-aloud UI. **Never** add a media service to fix it.

### P6 — Diacritizer (1.7 gate, 5–8 d)

- **Steps:** measure three routes on one 100-word gold set: (a) rules+lexicon (~0.5 MB, no runtime, DER likely
  >10%); (b) tiny seq2seq on a named new runtime — note *libonnxruntime.so* already ships inside the sherpa AAR,
  so adding *onnxruntime-android* duplicates that .so and needs *pickFirst* or a JNI binding; (c) a small GGUF
  through the existing llama.cpp, which competes for the single model slot and adds a load per answer. Choose on
  DER, not convenience.
- **Test:** DER ≤5% excluding case endings; «كم»/«سهلة» pass 18/20; per-route size and runtime recorded.
- **Failure → rollback:** no route reaches ≤5% inside +25 MB → no neural voice in 1.7, fallback branch,
  diacritizer becomes research. Refuse to ship unvocalized Arabic (55.5% vs 27.4% WER).

---

## 6. Capacity, dates and the minimum credible plan

### 6.1 Arithmetic, stated plainly

| Block | Founder-days | Calendar at 30 h/week |
|---|---|---|
| 1.5.0 tail: AC-12, AC-17, publication, support | ≈5 | 12-05 → 12-23 |
| Part 0 | 2 + calendar | 12-06 → 12-19 |
| 1.6 core W1–W7 | 14 | 12-24 → 01-28 (5 weeks; 2.8 d/week) |
| 1.6 gate days (TTS-A desk, release) | 3 | inside the window |
| 1.7 pass | 21–24.5 + 3 | 01-29 → 03-15 (6.5 weeks; 3.4–4.2 d/week) |
| 1.8 | 16.5 | March → late May |

At 25 h/week (4–5 founder-days/week) the three releases do **not** fit one quarter: 1.6 needs 4.7 weeks of
work in a 4.3-week window, and 1.7's pass branch needs 5.5 weeks in 6.5 with Play support eating the same
hours. **The fallback is the low-capacity plan, not an accident.** 2027-01-21 is a stretch that requires
35 h/week and a worked December; **2027-01-28 is the plan.**

### 6.2 Drop order (pre-agreed, in order)

C4 → C3 → C2 → C1 → W5 page becomes method-only → 1.6 ships W1+W2+W3+W4+W6+W7 (13 d). Never drop W1/W3/W6/W7.
For 1.7: pass branch fails its gate → fallback; if fallback also cannot fit, ship eval page only and move
personas/tools to 1.8.

### 6.3 Minimum credible plan (MCP-min, 8.5 days)

W1 + W3 + W6 + W7 = one claim set, non-destructive retry, first-contact fixes, reliability loop. It removes the
ways Sirrak can lie, lose data or fail a stranger, and claims no speed and no voice. **Trigger:** fewer than 6 of 7 core WPs
done by 2027-01-04, or no phone and therefore no measured numbers. Ship MCP-min on 01-28 and move W2/W5/C1–C4
to 1.6.1 (February).

---

## 7. Risks and tripwires

| # | Risk | Why it bites | Mitigation | Tripwire |
|---|---|---|---|---|
| R1 | **No phone** | Blocks AC-12 (12-22), AC-17 (12-30), measured cards, benchmark, TTS-A2, dogfood, Play | Buy or borrow by 12-15; if none by 01-05, ship 1.6 with zero published speed numbers and say so | No physical serial in adb on 12-15 |
| R2 | **Founder hours / context switching** | 1.6 + 1.7 + 1.8 + 1.5 tail in one quarter; Play support eats the same hours | Fixed scope, pre-agreed drop order, one release in flight, no unplanned hotfix | Under 20 h/week for two consecutive weeks |
| R3 | **Permissive voice quality** | The GPL espeak-ng route is refused (decided 2026-12-05), so the permissive G2P + CC0/CC-BY voice must clear intelligibility on its own; a weak voice costs the 1.7 headline | TTS-A1 licence matrix first, then DER/listening; if no route passes, 1.7 is the fallback and no voice claim is made | No licence-clean route by 2027-01-29 |
| R4 | **Diacritizer quality/runtime** | The voice claim rests on it; a new runtime duplicates libonnxruntime.so or contends for the model slot | DER decides; TTS-A names the runtime; common-word gate 18/20 | No route ≤5% inside +25 MB |
| R5 | **Eval credibility** | 40 items and two raters are founder writing time; a weak eval is worse than none | Method-only fallback with the automated subset; no aggregate, no cross-app ranking | κ <0.6 after two rewrites |
| R6 | **Scope creep from the gap list** | Fourteen gaps are fourteen temptations | The drop list is part of the release definition; a new item must name what it displaces | A 1.6 item outside W1–W7/C1–C4 |
| R7 | **Play opened early** | A 3.0★ first hundred is worse than no listing | D7 thresholds, Arabic-only testers, no submission if S0-7 fails | Crash-free <99.5% or tester rating <4.0 |
| R8 | **Claim drift** | A new host or a hand-edited sentence breaks the one true claim set | S0-8 in the release gate; voice from HF only; generation, never hand-edit | A surface edited by hand rather than generated |
| R9 | **1.5.0 gate fails** | Its failure kills the sequence: the first 1.6 code day is after that gate | Kill-date rule stands; 1.6 is rewritten from the failure, not defended | AC-17 fails twice with different strangers |
| R10 | **God-object growth** | ChatStore is already 1,894 lines; a seventh settings door or a 2,000-line store is the competitor's disease | New collaborators/modules; no panel over 150 lines in ChatStore; review rule | Any WP adding >150 lines to ChatStore |

---

## 8. Founder decisions and inputs

### 8.1 Must have before code (G0, due 2026-12-19)

**Status 2026-12-05:** approved — scope and dates (#8), licence posture (#3: no GPL, permissive-only route),
claim discipline (#10), doc-truth pass (#9) and the never-gate list (#6). **Still open:** device (#1), named
people (#2), budgets (#4), December availability (#5), Play facts (#7).

| # | Input | Recommendation | Why |
|---|---|---|---|
| 1 | **Device in hand** | Buy or borrow a used A54-class (≥6 GB, arm64) by 2026-12-15 | Two 1.5.0 gates and every measurement claim depend on it; the emulator is shape-only |
| 2 | **Named people** | Stranger A + five naive testers, five blind listeners (3 Iraqi), one second rater, with consent, by 12-19 | A solo founder cannot be judge and subject; each win in §2 is someone else's observation |
| 3 | **Licence posture — decided 2026-12-05 (round 3):** no GPL/LGPL/AGPL, no NC/ND/SA, no OpenRAIL, no vendor field-of-use in anything Sirrak ships; four questions per asset (redistribute / modify / commercial / credit) + corpus provenance + voice inventory match; user-imported weights are pass-through | A licence surprise in March costs a release; a rule that cannot be tested (and would outlaw the OFL fonts already shipped) is worse than none (docs/59 §8) |
| 4 | **Support and size budgets** | ≤5 h/week until Play is stable; APK +25 MB ceiling for voice | These two numbers decide whether TTS, Play and 1.7 exist |
| 5 | **December availability** | State the working weeks and the holiday break | 1.6 is 4.7 weeks of work in a 4.3-week window; a hidden break makes 01-28 a false promise |
| 6 | **Never-gate list in writing** | Chat, downloads, documents/RAG, dictation, read-aloud, audit, export/delete, security updates | A written rule survives a bad quarter |
| 7 | **Play facts** | Account (personal/org), merchant, jurisdiction, AI-content reporting requirement | They decide whether a paid tier can ever exist and whether the listing can be submitted |
| 8 | **Scope and dates approval** | 1.6 = W1–W7, plan 2027-01-28; TTS-A1 01-15, A2 01-29; 1.7 2027-03-15; 1.8 late May | This document is the contract; amendments go through the same council |
| 9 | **Doc-truth pass approval** | Correct docs/04 SET-3/SET-6 and TTS-v1.1 rows, docs/06 labels, docs/17 verdicts, PRODUCT.md v1.1 list | A P0 requirement that contradicts the plan is a claim defect in a shipped document |
| 10 | **Claim discipline** | No public PocketPal comparison, no "beats PocketPal" copy, no "best Arabic" | The clearance memo requires legal review; their facts drift weekly; we lose every breadth row |

### 8.2 Can be decided later (with the date it becomes urgent)

- **Platform-voice read-aloud in 1.6.1 if 1.6 lands early** (2027-01-21): recommend **no** — it is parity, dead in
  airplane mode, and Android's system TTS may route to a network voice; it can never be the silent default.
- **Whether the eval page names models** (before C4 freezes, February): recommend names from the shipped
  catalogue only, never a ranking of other apps.
- **G8 local API at 1.9 or never** (2027-05): recommend 1.9, conditional on a named user request, loopback +
  per-install key + published threat model; it serves Omar, not Abu Zaid.
- **Whether docs/58 is published with the repo** (before the 1.5.0 push): recommend keeping docs/57 and docs/58
  internal until the clearance review; they are committed locally now and can be moved to a private record
  before pushing main.
- **1.8 date and the OCR decision** (2027-03): recommend late May; OCR only as an explicit "scanned PDF
  unsupported" state unless a licence-clean route exists.
- **Whether to print the founder's own dialect WER beside MSA** (at C4): recommend yes — the honesty is the
  differentiator.

---

## 9. Falsifiers — what would prove this plan wrong

| Observation | What it falsifies | What we do instead |
|---|---|---|
| Five strangers miss ten minutes twice, failing at the same step | That first contact is fixable in days and that 1.6 can be an evidence release | 1.6 becomes a first-contact release; voice leaves 2027; Play leaves the plan rather than slipping |
| No phone by 2027-01-15 | That any measurement here is testable | 1.6 ships with no speed and no AC-17 claim; TTS-A undecidable → 1.7 fallback, stated in the release notes |
| TTS-A passes licence but fails intelligibility on two diacritizer routes | That Arabic read-aloud is a 2027 differentiator | Drop J6 from positioning; compete on documents, privacy and evidence; voice becomes a research track |
| Benchmark spread >15% on the phone in three sessions | That a single tok/s number can be published | Cards show a range with the spread printed; the screen survives as a tool, not evidence |
| κ <0.6 after two item rewrites | That an Arabic quality measurement at n=40 is publishable | Method page with the automated subset, labelled item-level and not ranked |
| Play crash-free <99.5% or support >5/day | That distribution is the next lever | Stay on GitHub; the next two releases are reliability only |
| PocketPal ships a measured Arabic read-aloud before 1.7 | That J6 is open space | Re-justify 1.7 on documents and evidence; do not chase the model count |
| Founder hours <20/week for three consecutive weeks | That 1.7's pass branch is funded | Run the fallback, move voice to 1.8, re-date 1.7 rather than compress a gate |

If two or more of the first three fire in the same quarter, the plan is not wrong in its parts — it is wrong
about capacity, and it should be rewritten from the observation rather than defended.

---

## 10. Corrections this plan makes to docs/57 and other documents

| Document | Correction | When |
|---|---|---|
| docs/57 header | Point to docs/58 as the binding execution plan; docs/57 remains the evidence base | With this commit |
| docs/57 D9/§3.11 | The "24-case Arabic eval" is a **deterministic retrieval/text eval, model-free** — not a model-quality measurement; relabel it | With this commit |
| docs/57 §10.2 | Its own rows sum to 18.5 + 3 gate, not "≈15+3"; E5 is 1 d; E6 splits; E3 needs no new module; the date is 2027-01-28 | With this commit |
| docs/57 §10.3 | TTS-A splits into A1 (01-15 desk) and A2 (01-29 phone); 1.7 target 2027-03-15, set on the A2 verdict | With this commit |
| docs/57 §10.4 | Play closed-tests the **frozen 1.6 AAB** (01-26→02-09), not the 1.7 dev build | With this commit |
| docs/57 §10.7 | Add the phone-now item, the names, the GPL posture, the budgets and the December availability; keep the rest | With this commit |
| docs/04-product-spec.md | SET-3 GPU/NPU is still "P0"; SET-6 leaderboard upload is still "P1"; TTS rows still imply v1.1 — retire or reclassify | Done 2026-12-05; round-3 rows revised |
| docs/06-roadmap.md | 1.1/1.2 phase labels collide with shipped versions; map to 1.6/1.7/1.8/1.9 as in this plan | Done 2026-12-05; adds P6 2.0 and round-3 T4/T5/T6 |
| docs/17-customization-council.md | Prior TTS/persona/tool verdicts superseded by docs/57 §9–10 and this plan | Done 2026-12-05; round-3 supersede note |
| PRODUCT.md | v1.1 list and "Arabic voice" phrasing already corrected for 1.5.0; align the forward plan to 1.7 | Done 2026-12-05; forward plan now through 2.0 |
| website/content docs note | "48 documents" becomes 49 if docs/57 is published; 50 if docs/58 is too | Before the 1.5.0 site rebuild, if published |
| docs/05 | Already corrected 2026-12-04: piper-phonemize/espeak-ng is GPL-3.0-or-later; licence decision before code | Done; NPU refusal aligned 2026-12-05 |

---

## 11. What happens after approval — the first ten working days

No code before G0 and the 1.5.0 gate. Once approved, the order is:

1. **Day 1:** P0.3 doc-truth pass (docs/04, docs/06, docs/17, PRODUCT.md) in one commit; verify the device and
   record RAM/thermal facts; outline the licence memo; inventory every claim surface for W1.
2. **Day 2:** W1 schema + generator skeleton; W2 card schema (licence source, quant, RAM, context, range
   states); W6 copy audit (notification rationale, pre-download line).
3. **Day 3:** W1 generator + divergence test; W3 RetryCoordinator skeleton; W4 fence tests.
4. **Day 4:** W1 surfaces + release-check hook; W2 card data; W5 eval relabel and method page skeleton.
5. **Day 5:** W1 Play answer sheet + console snapshot; W2 measure action; W5 extend cases.
6. **Day 6:** W3 tests (success, failure, restart, export/import); W6 fixes.
7. **Day 7:** W3 phone switch; W6 captures; W4 injection cases.
8. **Day 8:** W7 loop script; W2 render states; W5 page data.
9. **Day 9:** W7 phone run; W2 spread check; W1 preflight.
10. **Day 10:** S0-8/S0-5 gates, status report, next-week plan. TTS-A1 desk work runs in parallel, due 01-15.

**Reporting:** one weekly status with the gate table (WP, days used, acceptance, gate pass/fail), one release
record per release, and an immediate escalation if any tripwire in §7 fires. No 1.6 item outside W1–W7/C1–C4;
no hand-edited claim surface; no public comparison.

---

## 12. Evidence index

| Artefact | Path | Role |
|---|---|---|
| Evidence base | docs/57-pocketpal-gap-analysis.md | 16-aspect comparison, G1–G14, council round 1 |
| Council round 2 | build/research/pocketpal/council2/{strategy,engineering,adversary}.md | The three memos that produced §4–§7 |
| Council round 3 | build/research/pocketpal/council3/{strategy,engineering,adversary}.md | The three memos this §14 adjudicates |
| Findings A/B/C | build/research/pocketpal/findings-{repo,ux,ecosystem}.md | Source, emulator and public-artefact evidence |
| Sirrak baseline | build/research/pocketpal/sirrak-baseline.md | 1.5.0 capability inventory |
| Clearance memo | build/research/pocketpal/clearance-memo.md | Facts-and-ideas rule, no decompilation |
| 1.5.0 gates | docs/56 §7–§8 | AC-17/AC-12, claim table |
| 1.6 scoping | this document, §4 | W1–W7, C1–C4, acceptance and drop order |

**What this document is not:** not a promise that every PocketPal feature will exist in Sirrak, not a public
comparison, not a store-copy source, and not a substitute for the 1.5.0 gate. It is the contract for the next
three releases, and the founder's approval is its first gate.

---

## 13. Amendment — founder approval and decisions (2026-12-05)

The founder approved the plan and said "apply it all" with two standing conditions: **nothing that limits or
restricts him** (licence posture, docs/59 §4) and **no production until the feature set is finished and
confirmed**. Recorded here so the plan cannot drift:

| # | Decision | Effect on the plan |
|---|---|---|
| A1 | **Approved:** six measured wins, five parity targets, the gap ledger (7 funded / 1 conditional / 6 refused) | Parts 1–3 proceed as written; docs/59 §3 records the full non-copy rationale |
| A2 | **Approved:** proceed with every recommendation that needs no founder action | Doc-truth and the licence decision were completed 2026-12-05 (P0.3/P0.4); claim inventory, eval relabel and TTS-A1 desk are next |
| A3 | **Production is founder-gated:** no Play production rollout or "finished" announcement until he confirms the feature set | D5's dates are planning, not authorisation; closed testing is optional preparation |
| A4 | **Licence: no GPL, no NC/ND, no OpenRAIL for voice.** Own Apache-2.0 Arabic G2P + CC0/CC-BY voice on the Apache-2.0 sherpa runtime; piper-phonemize/espeak-ng refused | P0.4 decided; Task 6 (diacritizer) re-scoped; no TTS code before the licence matrix. docs/59 §4 |
| A5 | **Additions accepted for evaluation, not committed to 1.6:** provenance line on answers, model A/B on one prompt, local conversation search, diagnostics export, thermal guard | docs/59 §5 candidate backlog; any adoption names what it displaces (R6) |
| A6 | **Open inputs unchanged:** device by 2026-12-15, named people by 12-19, budgets, December availability, Play account facts | G0 remains the gate; without them the plan still dates but cannot prove its wins |
---

---

## 15. Amendment — 1.6.0 fit-first audit and emulator-only evidence (2026-12-06)

This section is the W6 "fit-first ordering audit" note and the AC-17 amendment the plan's §13/§14 left to
implementation. It changes no scope: 1.6 still ships W1–W7, and everything below is evidence, not a new
promise.

### 15.1 Fit-first audit

- **One fit verdict, one source.** The catalogue's fit badge, the model detail card and the retry picker all
  read the same `FitVerdict` from `CatalogueFit`/`ModelCard`; `CatalogueOrderTest` and
  `ModelCardSchemaTest` fail the build if a row is rendered from a different source.
- **Ordering.** `CatalogueFit.sortKey` orders RUNS before TIGHT before UNKNOWN; the catalogue never hides a
  model that does not fit, it labels it and puts it after the ones that do. A refused licence is the only
  ordering that removes a row from the install path, and that is the W1 licence gate, not a speed claim.
- **Honesty at the point of download.** The pre-download line states the file size, the fit verdict in words
  and that the time estimate is for this connection, with the first-token expectation; it is not a promise of
  speed. The layout is covered by the W6 captures on the 1.6.0 build.
- **What fit means and does not mean.** Fit is a RAM/context estimate from the device probe and the file
  size; it does not predict tokens per second, thermal throttling, or phone behaviour. No number in this
  audit is a phone measurement (see docs/60).
- **No model ranked by an unmeasured speed.** The catalogue order is util/name within a fit class, never a
  tok/s rank. The only speeds shown anywhere are the W2 measured ranges on a model's own card, labelled as
  measured on this device.

### 15.2 Evidence rows (1.6.0)

Each row is reproducible from the named artefact; the release record in docs/56 §14 carries the gate results.

| WP | Evidence | Where |
|---|---|---|
| W1 | One generated claim set; licence-class gate refuses a blocked download before bytes | docs/56 §14; `scripts/check-claims.ps1`; `HfBrowseLogicTest` |
| W2 | Measured model card, 3-run spread, cold run, evidence lines | docs/56 §14; `ModelTimingStoreTest`; w2 captures |
| W3 | RetryCoordinator JVM tests; picker excludes the loaded model; both attempts and model names; restore on failure; provenance is the loaded model's label (never the backend name) and `modelName`+`previousAttempt` round-trip through the transcript file | `RetryCoordinatorTest`, `FileConversationLibraryTest`; w3 captures 01–06 (picker, switching, both attempts, previous attempt expanded, cold-reopen) |
| W4 | Nonce-fenced document context and injection tests | docs/56 §14; RagPrompt tests |
| W5 | 42-case retrieval eval page with SHA-256 and method/limits | website eval page; docs/56 §14 |
| W6 | First-contact fixes; notification rationale while the permission is refused, and a denied permission that still shows in-app progress (chip percent/size/speed + "الإشعارات مغلقة؛ التقدّم يبقى ظاهرًا هنا."); pre-download line; this audit; AC-17 in docs/60 | docs/60; w6 captures 01–04 |
| W7 | 30-minute scripted loop: cold relaunch, stop mid-stream, background return, ordinary answers, model switch through the W3 retry picker (the switch is real and the engine returns to the original model). The loop found a real native crash in the pre-fix build (concurrent llama.cpp use of one context after a stop) and is the regression check for its fix in `LlamaCppEngine` (docs/56 §14.6). | `scripts/reliability-loop.ps1`; `build/ux-audit/review-1.6/w7/` (logcat, meminfo, cycles.md, summary.md, one screenshot per step) |

### 15.3 Emulator-only amendment

Founder decision 2026-12-05: no physical phone; the emulator is the only device under test. AC-17's
"stranger evidence" is met by the recorded first-contact and W7 sessions, with the written limits in
**docs/60-emulator-only-evidence.md**. No phone claim is made in this release; Play production stays behind
the feature-completeness confirmation recorded in §12/§14.

Two AVDs appear in the 1.6 evidence: `review36b` (`emulator-5556`, W2 measurement cards) and the isolated
`sirrak36` (`emulator-5558`, W3 and W7, 720 x 1280 at 320 dpi on the host GPU). docs/60 records why the
density had to be corrected from the AVD's 420 dpi default, and that the first W3 captures at that wrong
density were a device-configuration symptom, not an app defect.

---

## 16. Amendment — 1.7.0 system-voice read-aloud (2026-12-07)

Part 2 said: if no voice route passes TTS-A, 1.7 ships the fallback and "voice leaves the headline". TTS-A2
cannot run under the emulator-only decision, so the shipped-voice route did not pass. 1.7.0 ships the
fallback branch with one recorded deviation: a **system-voice read-aloud** that uses only an installed,
offline Arabic engine, is explicit, ships no voice bytes, and makes no quality claim (record:
docs/61-1.7.0-release-record.md; licence amendment: docs/59 §10). The release notes label it experimental and
pending founder ratification; 1.8 removes the surface if declined.

The rest of Part 2's fail-branch content (eval page extension, persona records, deterministic tools, benchmark
variance, moat-repair seed) is **not** in 1.7.0 and remains scheduled into 1.8 as the plan ordered; 1.7.0
deliberately keeps one release in flight.
---

## 17. Amendment — 1.8.0 moat repair, personas and tools (2026-12-07)

Part 3's six core work packages shipped in 1.8.0 (record: docs/62-1.8.0-release-record.md):

- **RAG debt:** one stored copy per imported document (migration with journal and SHA-256 check before
  deleting a duplicate, new imports never duplicate), conversation-bound media lifecycle, and the OCR
  decision recorded as **scanned PDFs are unsupported** (no Arabic-capable on-device OCR engine; the
  extraction path says so instead of failing silently).
- **Personas:** five curated Arabic seats as localised JSON content records (prompt, greeting, three
  suggested questions, recommended model), seat precedence matrix, persisted `personaId`, no accounts,
  avatars or marketplace; the portable record is the content schema (no user import/export UI).
- **Tools:** calculator, Hijri/Gregorian date and unit conversion behind explicit buttons, deterministic
  recompute, curated allowlist, no network, three-state permission flag with the loop off.
- **Checks:** native-payload allowlist and dead-code checks are release gates (docs/06 Part 4).
- **Wrap:** version bump, SBOM/NOTICE, eval refresh, site/store rebuild, release record.

**T5 does not pass.** Measured on the emulator with the shipped engine: Qwen2.5-1.5B-Instruct format
26/26 but decision 27/40 (67.5%); Qwen2.5-0.5B-Instruct format 16/26 (61.5%) and decision 23/40 (57.5%).
The gate needs >=90% format and >=70% decision on two models (docs/06 §14.3, T5 row; method, raw
answers and limits: docs/t5-1.8/README.md). The plan's below-gate branch therefore applies: **1.9 ships without the
model-chosen tool loop**, tools stay behind explicit buttons, and these fixtures remain as the evidence.

**Deferred, in the docs/59 §8.4 drop order:** A-4 diagnostics export, the share target and QS tile, then
the A-3 local-search defect fix. T5 plus the core packages consumed the window; the tool platform and T5
were never cut. They are not dropped: they are re-slotted into 1.9, and no public copy claims them for
1.8.0. The 1.7.0 read-aloud deviation (docs/61 §6) still awaits the founder's keep-or-remove
ratification; 1.8.0 keeps the surface with the same limits and no new claim.

**1.9 outcome (2026-12-09):** shipped as **1.9.0** (record: docs/63). The share target and
quick-settings tile, the A-3 local-search fix, the A-4 diagnostics export, the A-2 two-model
comparison with measured stats, the A-7 full local backup/restore and the ACTION_ASSIST entry are all
implemented and device-verified on the emulator (docs/60). 1.9 ships **without** the model-chosen
tool loop, as the T5 below-gate branch above requires. The local API stayed a conditional request
that the founder did not make, so it is not in 1.9.0.



## 18. Amendment — 2.0.0 platform release under the emulator-only decision (2026-12-09)

Part 5 was written for a two-device, Play-distributed release. The founder decision of 2026-12-05
(docs/56 §12) leaves one emulator and GitHub releases, so 2.0.0 ships the one item that is testable
and provable under that decision, and records the rest honestly (docs/64 is the design and refusal
record; docs/65 the release record):

- **Shipped — bounded continuation:** an answer the user already sent may finish while the app is in
  the background. One low-importance notification with Stop, starts only on the transition out of a
  visible activity and only while a turn streams, hard-stops after five minutes, never starts
  inference, never writes a new turn; the partial state is the same stopped-answer state the on-screen
  Stop produces. Emulator evidence: docs/60 §2.0; tests: 3 new JVM tests.
- **Deferred — ROLE_ASSISTANT session surface:** the approved device matrix and Play pre-review cannot
  exist here. Revisit when a named device set and either Play review or a written founder acceptance
  exist. The 1.9 ACTION_ASSIST entry remains the assistant surface.
- **Refused for 2.0 — GPU A/B:** the admission condition ("a second measured device exists and the
  phone's SoC is named") is unmet; an emulator's desktop GPU is not a phone GPU. CPU-only stays.
- **Closed negative — image generation:** no model that fits the 6 GB target is licence-clean for
  shipping; no engine, model, catalogue row or UI for it ships, and no public copy claims it.

The 2.0 exit gate is emulator-only evidence: every shipped claim points at a committed gate result or
an emulator capture, and every refused item names the condition that would reopen it. Play rollout
remains founder-gated (docs/58 §12); this release changes nothing about that.

