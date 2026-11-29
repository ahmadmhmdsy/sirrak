# 44 — Tier D (model and ship) and Tier E (verification gaps): Qiyas Council ruling (Mode C)

**Date:** 28 Nov 2026 · **Mode:** C (Qiyas + closed council) · **Chair:** the Maestro, silent until §5 · **Language:** English

**Scope:** Tier D of [docs/40](40-issue-backlog-by-tier.md) — **D1** the 28M hourglass model on a real phone, **D2** the 1.2.0 (and 1.1.2) release mechanics, **D3** model guidance — and Tier E, the eight named verification gaps.

**Carried constraints.** FD-7/FD-8 (Tier B approved, 1.1.2 then 1.2.0), FD-10..FD-13 (Tier C approved), FD-4/FD-14 (no implementation before the combined plan; every tier gets a ruling first). These two tiers are mostly **verification and release work**, not design; the council's job was to price them honestly and decide what may ship before hardware exists.

## 1. Recheck before the room (28 Nov)

### 1.1 D1 — 28M on a real phone

| Fact | Recheck | Status |
|---|---|---|
| Runtime, fit gate and record committed | docs/37 status: committed as 5ff987d, checked on debug builds on the x86_64 emulator, including an independent re-run on the 1.1.1 tree | **Done on emulator** |
| Minified signed release build | docs/37 §8.2: verified 2026-11-26 on a signed R8 build on emulator-5556 (guard parse, import, generation, streaming, stop) | **Done on emulator** |
| Physical arm64 phone (chat, speed, memory, thermals) | Open | **Blocked on hardware** |
| play flavour on a device | Built, never installed (§8.3) | **Open** |
| Two models resident under memory pressure | Untested (§8.4) | **Open** |
| TalkBack reading streamed characters | Untested (§8.4) | **Open (needs phone)** |
| Arabic typed with a hardware keyboard | Never tried; adb cannot inject non-ASCII (§8.4) | **Open (needs phone)** |
| New UI copy for the model | The patch adds no strings (§8.5) | **No work — but the catalogue entry will need copy if curated** |
| Guard coverage outside the tuned probe set | One knowledge question slipped through (§3.1) | **Known limit, documented** |
| Curated catalogue entry | No hourglass entry in the app's catalogue assets (grep: zero) | **Not started (deliberately)** |

### 1.2 D2 — release mechanics

| Fact | Recheck | Status |
|---|---|---|
| Current tree | versionCode 15 / 1.1.1, frozen accepted build; 1.1.2 will be 16 (Tier A), 1.2.0 will be 17 | **Planned** |
| CHANGELOG | head is 1.1.1 (27 Nov); no 1.1.2 or 1.2.0 entry yet | **Pending** |
| Signing | Release signed from root keystore.properties; 1.1.1 signed minified APK exists with mapping | **Working** |
| Store text | Listing exists for ar/en; what's-new still says 1.1.0 while the accepted build is 1.1.1 | **Stale (C7 handles it)** |
| Store assets | store/graphics holds the rendered listing art; screenshots must be refreshed with the 1.2.0 UI (C7-O1) | **Pending release** |
| Evidence model | G3 clean-install journey was the 1.1.1 acceptance; 1.2.0 needs its own (28M changes the model path) | **To schedule** |

### 1.3 D3 — model guidance

| Fact | Recheck | Status |
|---|---|---|
| LFM2.5 350M Arabic quality | Poor; its catalogue entry carries a LIMITED label | **Done** |
| Qwen2.5 1.5B | Remains the real-use recommendation | **Done** |
| Per-device recommendation (RAM band: 4 GB devices get the small model with the trade-off named) | No recommendation logic in the app (grep: no "recommend" strings); the current surface is fit verdict + curated catalogue | **Not started — a 1.3.0 candidate with D1 data** |
| 28M presence in guidance | None; it is a manual import with an honest HF card | **As designed** |

### 1.4 Tier E — the eight gaps

| Gap | Why it is open | Closure vehicle |
|---|---|---|
| Keyboard-open composer layout | LatinIME is broken on the review image; only at-rest layout was checkable | D1 phone (Gboard/Samsung) |
| B6 window/IME ghost | Not reproducible; observed on the broken-IME image | D1 phone repro attempt (Tier B verdict: no redesign before reproduction) |
| P1-18 RTL sign-off | Needs human eyes on sentence-level bidi cases | D1 phone / founder eyes |
| TalkBack with streaming answers | Announcements during token stream were never listened to | D1 phone listening pass (Tier C C6-O2) |
| Hardware-keyboard Arabic input | adb drops non-ASCII; ADBKeyboard was the only injection route | D1 phone with a physical keyboard |
| arm64 phone / play flavour | Emulator is x86_64 SwiftShader; play APK built but not installed | D1 phone |
| I18N-06…09 (privacy timestamps, number/date formats) and the remaining A11Y ids | Fixes were code-level; device verification pending | Closed by C5-O1/C6-O1 in 1.2.0, then verified in the 1.2.0 acceptance |
| P1-10/P1-11/P0-5 | Their gaps are the Tier B items (B2/B3/B1) | Close with Tier B tests and the 1.2.0 evidence run |

## 2. Seated roles

Core: Expert, Engineer, Devil's Advocate, Naive User, Maestro. Dynamic:

- **The Hardware Validator** — "What can only a phone prove, and what can the emulator prove honestly?"
- **The Model Curator** — "What does putting a 28M toy next to Qwen promise the user?"
- **The Release Manager** — "Two releases, two evidence sets; what blocks what?"

## 3. Qiyas cards and options

### D1 — the phone

| Option | Al-asl | Al-'illa | Limits | Cost |
|---|---|---|---|---|
| **D1-O1** Prepare a D1 execution kit now; execute on first phone access, before the 1.2.0 release claim | The 1.1.1 release already shipped on emulator evidence; the phone is not a new precedent boundary for a UX patch. It *is* the boundary for claims about a custom 28M runtime, speed, thermals and the play flavour | The kit converts an unavailable device into a short, unambiguous run: install both signed flavours, import the 28M file, chat/stop/second model, capture throughput/RAM/thermals, TalkBack streamed read, hardware Arabic typing, B6 repro, RTL shots, C1 startup trace | Needs the founder's phone or a borrowed arm64 device; the run is 1-2 hours, not a program | S (prepare) + M (execute) |
| **D1-O2** Emulator-only release, document the phone gap | Emulator evidence is strong for UI/logic; the 28M runtime's speed and memory are the unknowns left | Keeps the schedule independent of hardware | 28M speed/thermals and play-flavour behaviour remain unproven; cannot be called arm64-verified | — |
| **D1-O3** Block the whole release on the phone | — | — | 1.1.2 is already approved and does not touch the 28M runtime; blocking it on phone availability is a category error | — |

**Recommendation: D1-O1.** The kit is written into the combined plan; the 1.2.0 release notes may say "emulator-verified" until the run happens, and no arm64 claim is made before it.

### D2 — the two releases

| Option | Al-asl | Al-'illa | Limits | Cost |
|---|---|---|---|---|
| **D2-O1** Ship 1.1.2 first (versionCode 16, Tier A evidence), then 1.2.0 (versionCode 17, full clean-install journey incl. the 28M import path, Tier B/C evidence, CHANGELOG, signed minified APK, tag, listing refresh) | Each release has its own evidence set, as 1.1.1 did; 1.1.2 is a UX patch, 1.2.0 is a feature release | Splitting keeps the frozen-build discipline and gives the founder a small, safe first step; the 28M feature gets its own acceptance rather than riding a patch | Two full evidence runs and two store updates | M + M |
| **D2-O2** One combined release (1.1.2 + 1.2.0) | Fewer artefacts | Loses the small safe step, mixes a UX patch with a new runtime, and delays the approved Tier A fixes | — | — |
| **D2-O3** Cut 1.1.2 by reusing 1.1.1 evidence | — | 1.1.2 changes UI and version code; the 1.1.1 G3 acceptance does not cover it | — | — |

**Recommendation: D2-O1**, with the full G3-style clean-install journey for 1.2.0 (not a targeted pass) because the model path changes.

### D3 — model guidance

| Option | Al-asl | Al-'illa | Limits | Cost |
|---|---|---|---|---|
| **D3-O1** Keep the static guidance: Qwen2.5 1.5B recommended, LFM2.5 350M honestly LIMITED, 28M a manual import with its toy-scale card; no new recommendation logic | The catalogue already carries honest labels; the audit's own advice was "make the Arabic promise testable", which the smoke test and labels do | Adding RAM-band logic before phone data would guess thresholds | No per-device tailoring yet | S |
| **D3-O2** Device-aware recommendation card (RAM band → suggested model + named trade-off) | Matches the audit's "by RAM: 4 GB devices get the small model" note | Needs D1 measurements to set honest thresholds; a wrong band is worse than no band | Belongs with the D1 data, therefore 1.3.0 | M |
| **D3-O3** Add the 28M to the curated catalogue now | A curated entry is a promise of suitability | A 28M toy next to Qwen 1.5B will be tried as a general assistant and disappoint; its card is honest only outside the app | Only after D1 fit check and with a plainly labelled "toy / not a general assistant" entry; optional | M |

**Recommendation: D3-O1 now; D3-O2 in 1.3.0 with D1 data; D3-O3 only after a phone fit check and only with explicit labelling (founder decision).**

### Tier E — the gaps

| Option | Al-asl | Al-'illa | Limits | Cost |
|---|---|---|---|---|
| **E-O1** Bundle every gap into the D1 phone run and the 1.2.0 acceptance matrix; tighten what code can close (I18N/A11Y via C5/C6, P1-10/11/P0-5 via Tier B) before the run | One trip to the device answers six of the eight gaps; the other two close in code first | A verification matrix keeps evidence traceable per gap, instead of a vague "we tested on a phone" | Depends on the same phone as D1 | S (matrix) |
| **E-O2** Separate verification program after release | — | Splits the evidence from the release that needs it | Slower, more expensive | M |
| **E-O3** Accept as documented limits | Honest for anything a phone cannot reach | The phone *can* reach these; documenting them as limits without trying is what the audit criticised | — | — |

**Recommendation: E-O1.**

## 4. Objections fired

- **Invalid analogy, Release Manager:** "1.1.1 shipped without a phone" is not a precedent for 28M. The 1.1.1 release made no claim about a new native runtime, arm64 speed or thermals. D1 is a claim gate for those, not a policy gate for UI fixes.
- **Non-causation, Hardware Validator vs D1-O3:** phone unavailability is not a reason to delay a patch that does not touch the 28M path. Blocking everything does not make the phone arrive faster.
- **Material difference, Model Curator vs D3-O3:** an HF card can say "toy"; a curated in-app entry implies recommendation. The same artefact changes meaning by where it appears.
- **Second-order effect, Devil's Advocate vs D2-O1:** two releases mean two signed artefacts and two sets of evidence; if the 1.2.0 clean-install run fails, the fallback is to ship 1.1.2 alone and hold 1.2.0 — the plan must state this explicitly so a failed release does not become a re-plan.
- **Reality check, Naive User:** "If the app says it runs on my phone, I expect it to. If it says emulator-only, I want to know that before I recommend it."
- **Verification honesty, Accessibility Steward:** a TalkBack streaming pass cannot be proven by semantics tests alone; it needs a listener, and the matrix must name it as a human step.

## 5. Maestro's verdict

### 5.1 Verdict table

| Option | Verdict | Train |
|---|---|---|
| **D1-O1** D1 execution kit now, run on first phone access; no arm64 claim before it | **SURVIVED** | kit now; run before/at 1.2.0 release |
| D1-O2 emulator-only with documented gap | **FALLBACK** — only if no phone exists at release time, and then 28M stays out of the catalogue | 1.2.0 |
| D1-O3 block on phone | **DROPPED** | — |
| **D2-O1** 1.1.2 (16) then 1.2.0 (17), each with its own evidence; full clean-install journey for 1.2.0; CHANGELOG, signed minified APK, tag, listing refresh | **SURVIVED** | 1.1.2 then 1.2.0 |
| D2-O2 single combined release | **DROPPED** | — |
| **D3-O1** static honest guidance now | **SURVIVED** | 1.2.0 |
| D3-O2 device-aware recommendation | **DEFERRED with D1 data — not shipped in 1.3.0 (FD-16: still no phone numbers)** | 1.3.0 → later |
| D3-O3 curated 28M entry | **CONDITIONAL** — only after a phone fit check, labelled as a toy, founder decision | 1.2.0 or later |
| **E-O1** bundle gaps into D1 phone run + 1.2.0 acceptance matrix | **SURVIVED** | 1.2.0 |
| E-O3 documented limits | **FALLBACK** for the B6 ghost only if the phone cannot reproduce it | — |

### 5.2 What each unit changes

**D1 kit (build now, run on hardware).**
1. A signed R8 build of both flavours (libre + play) on the phone; import the 28M GGUF through the picker; verify guard deflection, chat, streaming, stop and a second model resident under memory pressure.
2. Capture: cold start, first token, tokens/s, peak RSS, thermals over a 5-minute chat; two-model memory pressure behaviour.
3. TalkBack: read a streamed answer aloud (the listener notes announcements); navigation by headings.
4. Hardware keyboard: type Arabic into the composer, send and read the answer; check keyboard-open layout (Tier E #1).
5. B6 ghost attempt with a normal keyboard; RTL sign-off screenshots at the correct font scale (Tier E #3).
6. C1 startup trace on the phone (feeds FD-13); download speed/ETA sanity (Tier C open item); play-flavour install and first-run.
7. Record each gap's evidence in the run directory and mark the matrix row.

**D2 releases.**
- **1.1.2:** bump to versionCode 16 / versionName "1.1.2"; CHANGELOG entry; signed minified APK; targeted Tier A evidence (mismatch repro; A3/A5 surfaces in AR/EN at font scale 1.0/1.3); tag; no phone gate (patch contains no 28M claim).
- **1.2.0:** bump to 17 / "1.2.0"; CHANGELOG; signed minified APK; **full clean-install acceptance journey** (install → onboarding → curated download or manual import → 28M path → chat/stop → reopen → library → export), Tier B and C evidence sets, listing refresh, data-safety answers, tag. Fallback stated: if the journey fails, ship 1.1.2 only and hold 1.2.0.

**D3 guidance.**
- Keep Qwen2.5 1.5B as the recommended card; LFM2.5 350M stays LIMITED; 28M stays a manual import with its honest card; no new recommendation logic in 1.2.0.
- If the founder wants the 28M entry in the app catalogue: it is added only after the phone fit check, with a plainly labelled "لعبة لغوية تجريبية — ليست مساعدًا عامًا" entry and no recommendation badge.

**E acceptance matrix.**
Rows: keyboard-open layout, B6 ghost, RTL sign-off, TalkBack streaming, hardware Arabic keyboard, arm64/play, I18N/A11Y set, Tier B gaps. Each row names the vehicle (phone run / 1.2.0 evidence / unit tests) and its evidence file. The matrix is the release checklist for 1.2.0.

### 5.3 Step Zero of these tiers

The D1 kit cannot run without hardware; the cheapest falsification now is the **1.2.0 dry run on the emulator** with the emulator evidence only: signed R8 build installed on emulator-5556, 28M imported, clean-install journey scripted, Tier B/C scripts green. **Kill criteria:** any Tier A/B/C regression in the dry run; any claim in the release notes that the emulator run did not verify; a D1 matrix row with no evidence owner.

### 5.4 Founder decisions requested

1. **Approve the D/E ruling** — D1 kit + phone-gated claims, D2 two releases, D3 static guidance, E acceptance matrix. Yes/no.
2. **Phone availability:** is an arm64 phone available for D1 now, soon, or not at all? If not, confirm the release policy: 1.2.0 may ship emulator-verified with the arm64 gap documented, and the 28M stays out of the catalogue until a phone check.
3. **28M curation:** manual import only in 1.2.0 (recommended), or add a labelled crawl entry after the phone fit check?
4. **Release order:** 1.1.2 now, then 1.2.0 (recommended), or one combined release?

### 5.5 What fell (not to be re-proposed blind)

Blocking UI releases on phone availability; reusing 1.1.1 evidence for 1.1.2; adding a 28M catalogue entry without a phone fit check or without an honest label; device-aware recommendation logic before D1 numbers.

### 5.6 First action

~~Await decisions 1-4.~~ **Answered 28 Nov 22:5x (+03:00) — see §6.**

## 6. Decision log (founder, authoritative)

| ID | Decision | Status |
|---|---|---|
| **FD-15** | **D/E ruling approved as recommended:** D1 execution kit, D2 two releases (1.1.2 = 16, 1.2.0 = 17, each with its own evidence), D3 static honest guidance, Tier E acceptance matrix. | **APPROVED** |
| **FD-16** | **Verification device: emulator** (emulator-5556). No arm64 phone is available. All releases are **emulator-verified**; the arm64 gap is documented in the release notes and the Tier E matrix, no arm64 or phone-performance claim is made, and the D1 kit stays prepared for the first phone access. The 1.1.2 and 1.2.0 releases do **not** wait for hardware. | **APPROVED — in force** |
| **FD-17** | **Release order:** 1.1.2 first (versionCode 16, Tier A evidence only), then 1.2.0 (versionCode 17, full clean-install journey). Fallback stands: if the 1.2.0 journey fails, ship 1.1.2 and hold 1.2.0. | **APPROVED** |
| **FD-18** | **28M curation: manual import only in 1.2.0** (the recommended option, recorded after the founder asked for the detailed explanation; §6.1 below is that explanation). The labelled catalogue entry remains deferred until a real-phone fit check exists; it is a content/config change, so deferring costs nothing in code. A 28M catalogue entry without a phone check stays forbidden by FD-15's D3 rule. | **APPROVED (reversible by the founder at any time before the plan is frozen)** |
| **FD-19** | Every tier (A-E) is now ruled. The next deliverable is the **single combined implementation plan** (FD-4/FD-6/FD-14). Implementation remains on hold until that plan is approved. | **IN FORCE** |

### 6.1 What "28M curation" means, in detail (the explanation requested)

The question contrasted two ways a user can reach the 28M hourglass model in 1.2.0.

**(a) Manual import only (approved).** The catalogue in the Library — the curated list with covers, sizes, a fit verdict and a one-tap download — does **not** list the 28M model. A user can only get it by downloading the GGUF from Hugging Face and importing it through the file picker, exactly as the patch works today. The app never advertises it; the model's honest card lives on Hugging Face. Effect: the model is reachable for someone who already knows it, invisible to everyone else.

**(b) Labelled catalogue entry after the phone fit check.** The 28M model would appear in the in-app catalogue next to Qwen2.5 0.5B/1.5B, with a cover, name, size, description, fit verdict and one-tap download, and would be labelled plainly as «لعبة لغوية تجريبية — ليست مساعدًا عامًا» ("an experimental language toy — not a general assistant"). The six things (b) requires: catalogue metadata in both locales; a download URL and checksum for the HF file; the fit gate to accept the architecture (already done — hourglass-char is in DEFAULT_ARCHITECTURES); an in-app card and listing copy; a clean-install evidence leg that downloads and chats with it; and the precondition agreed in D3 — a **real-phone fit check** (signed release build on arm64, import, chat, guard, first-token latency, tokens/s, memory, thermals).

**Why catalogue placement is not a neutral listing.** In this app the catalogue is the recommendation surface: what is there carries an implicit "we suggest this for you". The 28M model is a character-level MSA small-talk toy: no facts, no advice, no tools, and a guard that deflects off-domain messages. Next to Qwen 1.5B it invites users to expect a general assistant and disappoints them; the audit's own advice was to keep the Arabic promise testable and honest. Manual import keeps the model, its demo and its honest card public without turning it into a product recommendation.

**Why emulator-only settles it for this release.** Option (b)'s precondition is the phone fit check. FD-16 says no phone is available and releases go emulator-verified. Without the phone check, a catalogue entry would claim suitability we have not verified on the hardware users actually hold — so the labelled entry cannot be honestly added now even if it were wanted. Deferring it costs nothing in code: curated entries are content/config data, not source changes, and can be added later in one small change once a phone run exists.

**What would change the answer later.** A founder-provided arm64 phone (D1 run) reproducing acceptable chat/guard/speed/memory, or an explicit founder decision to accept an emulator-verified experimental entry with the toy label and a clearly stated "not verified on phones" note. The recommended path is: manual import only in 1.2.0; revisit after the first phone run; add the labelled entry then if it still looks worth it.