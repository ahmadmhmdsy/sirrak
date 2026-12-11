# 59 — Decision record: what we beat, what we refuse to copy, and the licence posture

**Status:** approved record of the founder's 2026-12-05 decisions, **amended by council round 3 the same day
(§8)**. Companion to *docs/57* (evidence base) and *docs/58* (binding plan); where this document explains a
refusal or a licence rule, it is the authority.
**No code, string, endpoint or asset change follows from this document alone.** **Not public:** internal until
the clearance review permits a public comparison (docs/57 §11).

---

## 1. What was approved

On 2026-12-05 the founder approved the plan with two standing conditions:

1. **Apply it all** — the six measured wins, the five parity targets, the gap ledger (seven gaps funded, one
   conditional, six refused), and every recommendation that needs no further founder action.
2. **"I do not need or want to include or add anything that may limit me or restrict me"** — no licence,
   dependency or asset that restricts the app or its future; and **no production until the feature set is
   finished and confirmed** by him.

The conditions are compatible with the plan, but they change two things: the voice path must be
**licence-clean by construction** (not "GPL with paperwork"), and the Play dates are **planning, not
authorisation**.

### 1.1 The six measured wins (approved)

Each is a job-level win that PocketPal cannot produce on the same phone offline, and each has a proof a
stranger can re-run:

| # | Win | What the user gets | Proof |
|---|---|---|---|
| W-1 | **Cited answer from the user's own file** | Ask in Arabic about a PDF, get an answer with page-level citations, offline | 40-item device eval, per-item JSON, citation-correctness column |
| W-2 | **Real per-app Arabic + RTL** | The whole app mirrors on an English phone; no reversed mixed strings | Phone screenshot matrix, S0-2 |
| W-3 | **Model integrity** | Licence (with source), quant, RAM fit, context and a measured tok/s range on *this* phone | Card-schema test over every catalogue/HF row; SHA-256 on every install |
| W-4 | **One true claim set** | The audit page, site, About and the Play answer sheet say the same thing because they are generated from one registry | ClaimDivergenceTest; 0 mismatches |
| W-5 | **Licence visibility** | Every model and voice shows its licence before download; a voice row exists before its button does | Registry drift test; 0 unregistered APK assets |
| W-6 | **Non-destructive retry** | Retry on another model keeps both attempts and names both models; export marks both | JVM test on ids/text/model; phone switch on 6 GB |

### 1.2 The five parity targets (approved)

First run (install → model → one complete Arabic answer → one saved PDF in ≤10 minutes, unassisted); vision;
dictation; evidence method (benchmark + published method with limits); engineering structure (artifact gates,
native-payload allowlist). Parity is claimed per job and measured, not asserted by surface count.

### 1.3 What "apply it all" does not mean

It does not mean copying PocketPal's inventory. It means executing every part of *docs/58*: the seven funded
gaps, the conditional local API, the refusals, and the continuous gates. The refusals are part of the approved
work, not a gap in it.

---

## 2. Why the wins are winnable and the inventory race is not

PocketPal's 1M+ installs followed **access** (a Play listing) and **breadth**; its 3.0★ followed
**unreliability** and **claims ahead of evidence**. The transferable cause is distribution plus a checkable
method — not 39 releases, 16 locales, four TTS engines or a marketplace. Sirrak cannot win a surface-count
race against a team shipping three releases a month; it can win six jobs where the competitor is structurally
absent (no document RAG, no per-app RTL, no integrity metadata, a contradicted privacy claim, no licence
surface, no non-destructive retry).

The plan therefore optimises two things the competitor's own wounds prove matter: **the first ten minutes**
and **the published number**. That is why 1.6 is an evidence release and why the voice is gated rather than
promised.

---

## 3. Deliberate non-parity — what we will not copy, and why

Each refusal is a decision with a reason and a revisit condition, not a backlog line. "Conflict" below means
a direct conflict with a Sirrak goal or principle (docs/04 §1.1), not a matter of taste.

### 3.1 Hands-free always-listening voice

- **What PocketPal does:** a continuous VAD → ASR → LLM → TTS loop with barge-in, sold as one of exactly two
  Plus features. The gate is the evidence: someone judged the support cost not worth giving away.
- **Why we refuse (1.x):** our own measured Iraqi-Arabic WER is **46.8%** (MSA 27.4%); a hands-free loop on
  those numbers produces confident wrong actions, and the failure mode is a support ticket per user per week.
  It also needs a microphone foreground service and battery budget, both of which fight the offline-first
  reliability promise and the ≤5 h/week support ceiling.
- **Conflicts with:** reliability principle 5 (fail soft), the support budget, the privacy claim (always-on
  mic is a trust question), and the 1.6 focus on first-contact.
- **What we do instead:** push-to-talk dictation (shipped), read-aloud of cited answers in 1.7 (gated), and no
  always-listening claim.
- **Revisit when:** Iraqi WER ≤25% on a phone test set *and* a measured battery bound for a 30-minute session.

### 3.2 Model-chosen tools / autonomous agent loop

- **What PocketPal does:** "Talents" with a model-chosen call loop, caps, and web search/URL reading.
- **Why we refuse (1.x):** measured BFCL evidence is 65.7% overall / 55.6% multi-turn on small models — usable
  with constraints, not reliable unconstrained. A model that decides to call a tool is unpredictable by
  design, and every network tool contradicts the audit page; every false call is a trust defect.
- **Conflicts with:** the offline claim, the audit page (no unlisted network), predictability, and the support
  budget.
- **What we do instead:** explicit buttons for deterministic tools (calculator, date/time Hijri↔Gregorian,
  units) in 1.8, each recomputing locally; a T5 measurement (≥90% format, ≥70% decision) decides whether the
  loop ever exists.
- **Revisit when:** T5 passes on the shipped model; until then tools stay buttons.

### 3.3 Persona marketplace, accounts and UGC

- **What PocketPal does:** a paid "Pals" marketplace with accounts and user-generated content.
- **Why we refuse:** it is a different business — moderation, payments, identity, abuse handling, tax and
  jurisdiction — and it would put a network identity inside an app whose promise is no accounts. It also
  imports a content-liability surface no solo founder can carry at ≤5 h/week.
- **Conflicts with:** no accounts/cloud (principle 4), the privacy claim, the licence posture, and the support
  ceiling.
- **What we do instead:** portable JSON persona records (prompt, greeting, suggested prompts, recommended
  model) and five curated Arabic personas in 1.8; no avatars, no UGC, no accounts.
- **Revisit:** never in 1.x; not without a team and a legal entity.

### 3.4 Leaderboard upload

- **What PocketPal does:** an in-app benchmark with opt-in upload to a Glicko-2 leaderboard (backend, device
  metadata, eligibility rules).
- **Why we refuse:** uploading device/model metadata contradicts the network audit and needs a backend,
  moderation and privacy disclosure; the value to a single user is a rank, not a better decision. The useful
  half — a local benchmark with a range — is kept.
- **Conflicts with:** the claim set, the offline-first principle, and the maintenance budget.
- **What we do instead:** local pp512/tg128 measurement, three runs, spread, range on the model card; no
  upload, no device id, no ranking.
- **Revisit:** never; a local comparison is strictly more honest for the user.

### 3.5 Sixteen locales

- **What PocketPal does:** 16 locales with translated strings, but no per-app RTL forcing — Arabic on an
  English phone still renders left-to-right.
- **Why we refuse:** each locale is ~3 days of translation/QA forever plus font/layout work, and the result
  can still be wrong for Arabic. Sirrak's claim is Arabic-first, not "many languages"; a half-tested locale is
  a claim defect.
- **Conflicts with:** the Arabic-first focus, the support budget, and the "no claim ahead of evidence" rule.
- **What we do instead:** Arabic and English at 100%, real RTL, an RTL screenshot matrix on the phone.
- **Revisit:** 2.0 at the earliest, and only with a named maintainer per locale.

### 3.6 GPU/NPU packs

- **What PocketPal does:** NPU/GPU acceleration claims and per-device packs.
- **Why we refuse (1.x):** a per-SoC matrix, driver quirks and battery regressions for a hardware-dependent
  number that does not change the Arabic-document job; the effort is 18–25 days and the proof is two devices.
  Our CPU baseline is the honest floor.
- **Conflicts with:** the measurement proof requirement, the support budget, and the "no NPU claims without
  per-device evidence" principle (already written in docs/04).
- **What we do instead (round 3):** CPU-only in 1.x, measured tok/s range on the phone; **GPU is a 2.0
  conditional experiment** (8-12 d measured A/B, two devices, real backend reported, CPU fallback); **NPU is
  refused** while QNN/NeuroPilot/Ethos delegate binaries are redistribution- or benchmark-restricted and the
  libre build may not carry a vendor blob. The two decisions are not the same decision.
- **Revisit:** GPU when a second measured device exists and the phone's SoC is named; NPU only if a fully
  redistributable, device-agnostic delegate appears (then it is a 2.1 question with a licence audit first).

### 3.7 Remote rules, web search and cloud dependencies

- **What PocketPal does:** fetches a device-rules JSON from a CDN at every launch; web search and URL reading
  are network tools.
- **Why we refuse:** a launch-time remote fetch contradicts "zero telemetry" and is exactly the defect the
  claim audit exists to prevent; web search breaks airplane-mode honesty and the audit page.
- **Conflicts with:** principle 4 and the whole claim strategy.
- **What we do instead:** no remote rules, no web search, no cloud; network only for a user-started model or
  voice download; every endpoint declared and audited.
- **Revisit:** never as a silent call; a user-initiated search would still be a new declared endpoint and a new
  claim decision.

### 3.8 A paid gate on the core (Plus-style)

- **What PocketPal does:** exactly two features (hands-free voice, local API server) behind Plus.
- **Why we refuse:** the brand promise is "free core, no gate on chat/documents/voice/dictation"; a gate on the
  emotional feature is how a competitor loses its rating.
- **What we do instead:** free core; paid extras, if ever, only non-core (e.g. local API convenience) and
  founder-decided; the never-gate list is written (docs/58 §8.1 #6).
- **Revisit:** only after Play is stable and only with an explicit founder decision.

### 3.9 Local API and MCP

- **Status:** deferred, conditional — not refused forever.
- **Why:** a loopback server is a real attack surface (per-install key, caps, read deadline, threat model) and
  MCP adds an allowlisted tool runtime; both are support and security work that does not serve the first-run
  job. They are 1.9 candidates behind a named user request and a published threat model.
- **What we do instead:** none in 1.6–1.8; the plan keeps the door open without paying for it now.

### 3.10 Assistant role, background actions, image generation

- **Status after round 3 — decomposed, not one refusal.** **1.9:** share target + QS tile (2 d; no runtime
  permission, no new endpoint; re-slotted from 1.8, now implemented) and an ACTION_ASSIST entry invoked only
  when the user has chosen Sirrak (implemented 2026-12-08: one activity filter, no role request in code, no
  overlay, no VoiceInteractionService and no screen reading — the handler ignores the intent's assist extras;
  the user's selection in Settings is the grant, and Android shows its own consent screen there). **2.0:** ROLE_ASSISTANT with a
  session surface, an explicit no-screen-reading contract, a device matrix and a Play pre-review (4-8 d).
  **Background actions:** autonomous/background inference is refused (no honest FGS type; Android 15 caps
  dataSync/mediaProcessing; a resident model is the first LMK target on 6 GB). The only allowed shape is a 2.0
  bounded continuation (finish the already-streaming answer for at most five minutes, visible notification,
  hard stop). **Image generation:** no 1.x; the engine is clean (stable-diffusion.cpp MIT, MNN Apache-2.0) but
  every model that fits 6 GB is OpenRAIL or non-commercial, so the only lawful shape is a 2.0 three-day spike
  with a user-imported model, no curated model, licence shown before first run — and it may still fail.
- **Outcome in 2.0.0 (2026-12-09):** only the bounded continuation shipped, exactly in the allowed shape
  (one visible notification with Stop, hard five-minute bound, never starts work, only finishes a turn the
  user already sent; docs/64 §3). The `ROLE_ASSISTANT` session surface is deferred because its device matrix
  and Play pre-review cannot exist under the emulator-only, GitHub-only decision. The image-generation
  spike closed negative at the model-licence step before engine integration: no candidate model that fits
  the target is licence-clean for shipping. No public copy claims the deferred or refused items.

### 3.11 What we do copy — ideas, never code or assets

The benchmark method, the "publish the method with its limits" page, Hugging Face browsing with licence
consent, resumable hash-verified downloads, a store presence that reaches the persona, and their reliability
lesson. All are implemented from the public description in our own code and wording; no PocketPal source,
strings, UI text, images, catalogue data or voices are used (docs/57 §11 clearance).

---

## 4. Licence posture in detail — why the GPL voice route is refused

### 4.1 The decision in one paragraph

The founder does not want anything that limits or restricts the app. The tempting read-aloud route —
**piper-phonemize**, which compiles in **espeak-ng** — is **GPL-3.0-or-later**. Distributing it inside Sirrak
would not be a paperwork problem; it would change the licence of the combined app and forbid additional
restrictions. **It is refused.** The read-aloud path is rebuilt from licence-clean parts: the **Apache-2.0
sherpa-onnx** runtime already in the APK, **our own Apache-2.0 Arabic grapheme-to-phoneme rules plus an
exception lexicon**, and a voice model under **CC0 or CC-BY** (attribution only). If that combination cannot
pass the TTS-A gates, 1.7 ships the fallback (no read-aloud claim) rather than a restrictive dependency.

**Round 3 (2026-12-05) extends this from the voice to the whole artefact:** the founder may use and distribute
the app **commercially**, so every shipped byte, its training corpus and its proxy must answer four questions —
may we redistribute it, may we modify/quantise it, may we use it commercially, what must we credit or pass
through — instead of the slogan "no restrictions" (which would outlaw Play's own terms and the OFL fonts the
app already ships). User-imported weights stay pass-through and are never redistributed, including in a backup
archive. The enforceable form is docs/58 §14.3 A and §8.1 below.

### 4.2 What a GPL-3.0 library would actually do

| Question | Answer for GPL-3.0-or-later |
|---|---|
| Does it restrict the app's licence? | Yes. A work that combines with GPL code and is distributed must be licensed under GPLv3 (or a compatible licence) as a whole. Sirrak is Apache-2.0 today; it could be *relicensed* as GPLv3 with the GPL part, but it could not stay Apache-2.0-only. |
| Can Apache-2.0 code be combined? | One-way: Apache-2.0 is compatible *into* GPLv3, not the reverse. The combined distribution is GPLv3, and recipients receive GPLv3 rights over the whole. |
| What must be provided? | The complete corresponding source of the whole work, licence notices, and a written offer (or equivalent) for source; installation information (anti-tivoization) so the user can run a modified version; no additional restrictions, no field-of-use limits, no "no commercial use" clause, no extra EULA terms that narrow GPL rights. |
| Does it stop Play/F-Droid distribution? | No. GPL apps are allowed on both; F-Droid actively prefers them. |
| Does it stop selling the app? | No, but every recipient gets the source and the freedom to redistribute; a future proprietary component, a paid closed module, or a restrictive store EULA becomes impossible without a copyright-holder exception. |
| What else comes with it? | A patent grant (a benefit), and the obligation to track the GPL library's own notices and source archives; a licence audit every release. |
| Does the "source offer" cost money? | No, but it is a permanent obligation for as long as the binary is distributed, and it must be honoured for third parties, not just users. |

**Why this conflicts with the founder's condition:** it is exactly "something that limits me". It would bind
the whole app's licence, block any future closed or differently licensed part, and force a legal/source
process on every release — for one feature. The brand already says Apache-2.0 and F-Droid-eligible; a GPLv3
combined app changes that statement, not just the voice.

### 4.3 The trap inside the tempting route

Even setting the licence aside, the GPL phonemizer path has a second cost: espeak-ng phonemizes **unvocalized**
Arabic wrongly ("سهلة" → shlt, "كم" → kilometer), so the app would need a diacritizer as well. The GPL route
therefore imports both a copyleft library *and* a quality dependency, while the permissive route needs the
diacritizer anyway. The licence choice is not buying quality; it is buying risk.

**Round 3 adds a second trap the first pass missed: the corpus.** A voice card can say CC-BY while the corpus it
was trained on is research-only, LDC or NC; a model trained on restricted data is a restricted model whatever its
weights say. Arabic TTS corpora are frequently in that state. The TTS-A1 record therefore carries a **corpus
column**, and the rule is: no named, commercially usable corpus, no voice row.

### 4.4 The licence-clean route (chosen)

| Part | Candidate | Licence rule | Status |
|---|---|---|---|
| Runtime | **sherpa-onnx 2.0.1** (already in the APK via :engine:whisper) | Apache-2.0 | **Accepted** |
| G2P / phonemizer | **Our own Arabic rules + exception lexicon** in :engine:tts | Apache-2.0 (ours) | **Chosen; TTS-A1 builds it** |
| Diacritizer | (a) our rules+lexicon; (b) small seq2seq on a permissive runtime; (c) the existing llama slot | runtime: Apache/MIT; model: CC0/CC-BY or ours | **Measured in TTS-A1; no GPL route** |
| Voice model | character/token-based VITS on sherpa, licence CC0 or CC-BY (attribution) | CC0/CC-BY only; no NC/ND/SA/OpenRAIL/research-only/EULA field-of-use; **corpus must be named and commercially usable** | **TTS-A1 shortlist, then listening gate. First candidate: ar_JO-clartts-medium (dataset card: Attribution 4.0 International; Piper voices repo MIT; ~63 MB); kareem excluded until its corpus licence is named** |
| Voice inventory | our G2P's phoneme set vs the voice's token inventory | must match exactly or the voice must be character-based | **New TTS-A1 gate: sherpa-onnx 2.0.1 contains no phonemizer (verified: no espeak symbols/data, no piper_phonemize), so inventory match is a hard pre-check, not a DER question** |
| English voice (optional) | Kokoro-82M if its licence and size are clean | Apache-2.0/MIT/CC0/CC-BY | **Candidate only; not required for 1.7** |
| System fallback | Android TextToSpeech | platform | **Never the silent default** — may route to a network voice and is not offline |

**What "licence-clean" means, concretely (round 3):** four questions per asset, not a prohibition list —
(1) may we redistribute it (a hosted voice makes us a distributor); (2) may we modify, quantise or convert it;
(3) may we ship it in a paid or closed context later; (4) what must we credit or pass through. The answer must be
yes, yes, yes, attribution-only. Code is Apache-2.0/MIT/BSD; models are CC0/CC-BY (or ours); no NonCommercial, no
NoDerivatives, no ShareAlike on the voice, no OpenRAIL use restrictions, no research-only or field-of-use EULA, no
vendor blob in the libre build. Trained assets add a fifth field: the **corpus provenance**. Every row in the model
registry carries licence + source URL before the download button exists; the voice pack is no exception.

### 4.5 What we still owe even on the clean route

- **Attribution:** Apache-2.0/MIT/BSD NOTICE entries and CC-BY voice credit on About and the model/voice card.
- **No relicensing:** our code stays Apache-2.0; the voice model keeps its own licence and is passed through
  to the user, not absorbed.
- **No new endpoint:** the voice downloads from the already-declared huggingface.co host under the same
  user-started download path; if a voice could only come from a new host, it does not ship without a new
  claim decision.
- **Audit:** the licence registry drift test covers the voice row before its first download.

### 4.6 What it costs, and the fallback

The clean route costs roughly **2–3 extra founder-days** for our own Arabic G2P plus the voice search, and it
may produce a less polished voice than a GPL Piper model. That is the price of no restriction, and the plan
already funds the diacritizer work (5–8 days) and the TTS-A1/A2 gates. **If no CC0/CC-BY voice passes the four
gates — corpus, inventory, redistribution, then intelligibility (DER ≤5%, 5 blind listeners mean ≥4.0, no
sentence <3, RTF ≤0.35 with the LLM resident, first audio ≤800 ms, voice target ≤30 MB, with 30–70 MB a TTS-A1
decision for the clartts candidate) — 1.7 ships the fallback and the app makes no read-aloud claim.** TTS-A1 is a
required 1.6 obligation due 2027-01-15, not a droppable conditional. No fallback to GPL, ever, without a new
founder decision and a new council.

### 4.7 Existing model licences are not "new restrictions"

The app ships no chat, speech or vision model weights; it bundles one data asset, the 1.4 MB Arabic OCR
data file (`assets/tessdata/ara.traineddata`), so the Lab's page reading works offline from first launch.
The user imports GGUF/Whisper/embedding files under their own licences (Llama 3.1 Community Licence, Gemma
Terms, Qwen Apache-2.0, etc.). The app already discloses that the model licence
is the user's choice and shows it before download. That is existing, user-visible pass-through — not a new
restriction added by this plan. The voice is different: it would be a Sirrak-selected asset, so its licence
must be clean. **Round 3 adds one hard rule to backups:** a full backup (A-7) holds conversations, settings and
document references, but **never model weights, voice packs or the embedding bundle** — otherwise the backup
feature makes Sirrak a redistributor of Llama/Gemma/voice files and breaks the licences it passes through.
A-7 implements the rule literally: the archive whitelist is four app-private history areas plus
`model_settings.json`, and the model, speech and diagnostics directories are never walked.

### 4.8 What changes in the documents

- *docs/05* §3.4 now records the decision: piper-phonemize/espeak-ng refused; own Apache-2.0 G2P + CC0/CC-BY
  voice; no unvocalized Arabic; fallback if the gate fails; **round 3 adds the no-phonemizer/inventory-match fact
  and the clartts candidate.**
- *Round 3 (§8 and docs/58 §14):* licence class + catalogue-id validation + coverage/dependency tests; LFM drift
  fix; additions re-slotted; GPU 2.0 / NPU refused; assistant decomposed; image generation 2.0 spike only.
- *docs/04* TTS rows (TTS-1/TTS-2/VM-1, J6/J7, P2 open question) now say licence-clean and gated.
- *docs/58* P0.4, R3, the TTS gates and §13 record the decision and the approval.
- *Part 0 P0.5* (the 20 rating WAVs) must be re-synthesized with the **candidate clean voice**, not the GPL
  Piper model; if the clean route is not chosen by then, the listeners rate the candidate shortlist instead
  and the rating sheet says which voice produced it.

---

## 5. Additions adopted after council round 3 (all seven approved)

The founder approved all seven; the Maestro's re-slot is in docs/58 §14.3 E. None adds a day to 1.6: two are
absorbed inside existing acceptance, one already ships, and the rest are ordered into 1.7–1.9.

| # | Idea | What it adds | Why it fits the win | Effort | Slot | Conflict check |
|---|---|---|---|---|---|---|
| A-1 | **Answer provenance line** | Each answer/export can show model, quant, licence, config hash | Extends W-3/W-4: the number and the model behind it, on the artefact itself | 0.5 d | **1.6 W2/W3 acceptance** | Shares W3's new answering-model field; no network |
| A-2 | **Model A/B on one prompt** | Run the same prompt through two installed models sequentially, show both with measured stats | A local comparison the user can trust; no upload | 2 d | **1.9** (done) | A view over W3's previousAttempt; sequential only |
| A-3 | **Local conversation search** | Search across chats and answers, on-device | "Your files" story extends to "your history" | **ships**; 1 d defect fix | **1.9** (re-slotted; done) | Already in ChatStore.searchConversations; fix one file read per query, off-main, debounce, snippets |
| A-4 | **Diagnostics export** | One-tap local crash/ANR/thermal report the user can share | Cuts support time under the 5 h/week ceiling; no telemetry | 1.5 d | **1.9** (re-slotted; done) | Bounded ring, whitelist, canary; no prompts/paths/tokens |
| A-5 | **Thermal/battery guard** | Record thermal/battery state; pace long generations instead of a silent slowdown | A number without thermal state is not a measurement | 0.25 d + 1 d | **1.6 W2 (recording); 1.8 (pacing)** | No new permission |
| A-6 | **Citation-first reading** | Jump from answer to the cited excerpt/page and back | Makes the document win visible, not just claimed | 0.5–1 d | **1.7 close-out** | Tap-through exists; the work is the return path |
| A-7 | **Full local backup/restore** | Chats, documents, settings in one file, user-controlled | Reinforces "user owns the data"; export exists, restore is the missing half | 3 d | **1.9** (done) | Never weights/voice packs; versioned format; after RAG single-copy debt |

**Adopted in full.** A-1 and A-5-recording are absorbed into 1.6 without a new day; A-3's feature already ships and
only its defect is funded; A-6 is a 1.7 swap; A-2, A-4 and A-7 are ordered into 1.9 (A-3 and A-4 re-slotted
from 1.8 after the T5 window; A-3, A-4 and A-2 done). The price is C3 (the
benchmark screen) and one release of delay for A-2 — stated, not hidden.

---

## 6. Plan adjustments recorded from the approval

1. **Production is founder-gated.** No Play production rollout, no "finished" announcement, until the founder
   confirms the feature set is complete. Closed testing is optional preparation; the 2027-01-26 window is not
   an authorisation.
2. **The licence decision is made, not deferred.** P0.4 moves from "choose GPL or not" to "build the clean
   route"; TTS-A1 starts with the licence matrix, so a licence failure is found in December, not March.
3. **Code timing is unchanged by the approval.** 1.5.0 is frozen; Part 0 and the doc/claim work run now; 1.6
   code starts after the 1.5.0 gate (from 2026-12-24) unless the founder explicitly authorises an earlier
   branch. Working on main before the release would contaminate the frozen artefact.
4. **The rating WAVs change source** (P0.5): re-synthesize with the clean candidate voice, or rate the clean
   shortlist and label it.
5. **No new scope in 1.6.** The candidate backlog stays out; W1–W7, C1 and the absorbed A-1/A-5-recording are
   the only 1.6 work.
6. **Council round 3 (2026-12-05) froze 1.6 and 1.7 and gave the four directions their own releases:** tool
   platform 1.8, loop 1.9 (gated by T5 on two models), GPU 2.0 (two devices; NPU refused), assistant role 2.0,
   image generation 2.0 spike only. The reasoning is docs/58 §14 and §8 below.
7. **The licence rule is now a class rule with tests, not a voice-only decision:** four questions per asset, a
   corpus field for trained assets, catalogue licence ids validated against the registry, an asset-coverage test
   and a dependency report. Cost about 1.5 d, mostly inside existing 1.6 work.
8. **The voice route changed shape:** sherpa-onnx 2.0.1 has no phonemizer, so the gate is inventory match plus
   corpus provenance plus redistribution before DER. The first candidate is ar_JO-clartts-medium (CC-BY 4.0
   dataset, Piper repo MIT); kareem is excluded until its corpus licence is named. TTS-A1 is required, due 01-15.
9. **GPU and NPU are different decisions:** GPU is affordable at 2.0 (8–12 d, measured A/B, second device, no
   downloaded .so); NPU is refused because vendor binaries contradict the licence rule. Assistant role,
   background compute and image generation are decomposed, not refused wholesale: share target + QS tile (1.8),
   ACTION_ASSIST (1.9, done), role (2.0), bounded continuation (2.0 optional), image spike (2.0 only,
   user-imported).
10. **Capacity is the binding constraint, not ideas.** 1.8 is 25.5 days and holds only at 25 h/week or more; the
    drop order is A-4, then share target, then A-3 fix; the tool platform and T5 are never cut. If hours fall
    below 20/week for two weeks, 1.9 is re-dated, not compressed.

---

## 7. What is still needed from the founder

Open inputs (docs/58 §8.1; two block everything):

| # | Input | Due | Why it blocks |
|---|---|---|---|
| 1 | **A phone in hand** (A54-class, ≥6 GB, arm64) | 2026-12-15 | AC-12/AC-17 and every measured proof (cards, benchmark, TTS-A2, first contact) |
| 2 | **Named people**: stranger A, five naive testers, five blind listeners (3 Iraqi), one second rater, consent | 2026-12-19 | The wins are someone else's observation; a solo founder cannot be judge and subject |
| 3 | **Budgets**: support ≤5 h/week; APK +25 MB for voice | 2026-12-19 | Decide whether Play, TTS and 1.7 exist |
| 4 | **December availability** (working weeks + holiday break) | 2026-12-19 | The 01-28 date assumes a worked December |
| 5 | **Play facts**: account type, merchant/jurisdiction, AI-content reporting | 2026-12-19 | Decide whether a listing can be submitted at all |
| 6 | **Second phone or a Snapdragon/Adreno device** (borrow or buy) | 2027-09 for GPU 2.0 | A GPU claim without two devices is forbidden; the reference A54 is Mali, which the 2026 Android GPU path does not cover |

Decisions that can wait: whether the eval page names models (February), 1.8 date and OCR decision (March),
whether docs/57–59 are published before the clearance review (before the main push), and whether to print the
founder's own dialect WER beside MSA (recommend yes, at C4).

**Round-3 questions with recommendations (docs/58 §14.7):** freeze 1.6/1.7 and take the four directions as
1.8/1.9/2.0 (yes); licence rule binds what Sirrak bundles/selects, user imports are pass-through (yes); GPU yes,
NPU no, second device needed (yes); tool platform 1.8 and loop only after T5 on two models (yes); assistant
substitute now, role/image/background at 2.0 (yes); additions re-slot with C3 dropped and A-2 delayed (yes).

---

## 8. Council round 3 addendum — the commercial rule, the four directions, and what changed

**When:** 2026-12-05, after the founder approved all seven additions and asked for four new directions. **Seats:**
Strategist, Engineer, Adversary (memos in *build/research/pocketpal/council3/*, git-ignored). **Status:** binding
alongside docs/58 §14; where this document and docs/58 differ, docs/58 §14 is the execution ruling and this is the
reasoning record.

### 8.1 What the founder asked

- **A.** No GPL, and nothing that restricts him: he may use the app **commercially** and distribute it. If a needed
  component is not publicly licensed for that, research another source or build it ourselves.
- **B.** The model-choosing tool and **agent-loop infrastructure** should exist for a future better per-device
  model; build the infrastructure, not just today's buttons.
- **C.** GPU/NPU acceleration is a plus for the next version.
- **D.** Assistant role, background actions and image generation are wanted; discuss with the council.
- **E.** All seven candidate additions from §5 are approved.

### 8.2 The licence rule as code

**The rule is four questions, not a prohibition list.** Every shipped or Sirrak-selected asset must answer:
(1) may we redistribute it (hosting a voice makes us a distributor); (2) may we modify, quantise or convert it;
(3) may we use it commercially, including a future paid/closed context; (4) what must we credit or pass through.
The answer must be yes / yes / yes / attribution-only. Trained assets add a fifth: **corpus provenance**.
User-imported weights are pass-through: disclosed, never redistributed, never inside a backup.

**Mechanism (about 1.5 founder-days):** a licence class in *licences.json*; catalogue licence **ids** validated
against the registry; a *BundledAssetCoverageTest*; a dependency report in *release-check.ps1* that fails on
GPL/AGPL/LGPL/SSPL, CC-BY-NC/ND, OpenRAIL or research-only in the release configuration; and the existing
NOTICE/SBOM generation. Two live defects are fixed by it: *models_catalogue.json:74* carries "LFM Open License
v1.0" with no registry row, and the sherpa AAR arrives through flatDir with no POM, so one assertion (every file
under engine/whisper/libs has a bundled row with a licence URL or text) closes the class.

**Why the first phrasing failed:** "no restrictions" would outlaw Play's own terms and the two OFL fonts the app
already ships; "no GPL" alone would pass an NC voice. The four questions are enforceable and do not ban the
product's own dependencies.

### 8.3 The voice chain now has four gates

1. **Corpus provenance** — the training corpus must be named and commercially usable, not just the voice card.
   Arabic TTS corpora are frequently research-only, LDC or NC; a model trained on restricted data is restricted
   whatever its weights say.
2. **Inventory compatibility** — sherpa-onnx 2.0.1 **contains no phonemizer** (verified in the shipped AAR: no
   espeak symbols or data, no piper_phonemize). The voice must be character-based, or our G2P's phoneme set must
   match the voice's token inventory exactly. This is a hard pre-check, not a DER question.
3. **Redistribution** — CC-BY yes, CC-BY-ND no, research-only no, "free for personal use" no.
4. **DER, listening, RTF, memory** — the gate TTS-A already had.

**First clean candidate:** ar_JO-clartts-medium (Piper voice; dataset card states Attribution 4.0 International;
Piper voices repo MIT; about 63 MB). The kareem voice is **excluded** until its dataset licence is named. TTS-A1
is a required 1.6 obligation due 2027-01-15; the voice target is 30 MB but 30–70 MB is a TTS-A1 decision for this
candidate. **The fallback is still the base case:** no passing voice by 01-29 means 1.7 ships without read-aloud.

### 8.4 The four directions, decided

- **B — tool infrastructure.** Fund a **tool platform** in 1.8 (7 d): :core:tools, ToolSpec with typed arguments
  and network=false, per-conversation allowlist, serial executor, three deterministic tools, tool cards, a
  capability probe and a three-state local flag (OFF/BUTTONS/LOOP; unknown resolves to BUTTONS; no remote flag).
  The **model-chosen loop** arrives in 1.9 (7 d) with a hand-written grammar in the existing sampler chain and a
  controller capped at three calls per turn. **Entry gate T5:** two shipped models, 40 Arabic prompts each, format
  at least 90%, decision at least 70%, 0 allowlist violations. Fail means cancel the loop, not ship it dark.
  The recommender already exists; W2's measured range becomes a preference, and the card says "estimated" when
  it falls back.
- **C — GPU yes at 2.0, NPU no.** The reference A54 is Exynos 1380 / Mali-G68; the 2026 llama.cpp Android GPU path
  is Adreno/OpenCL (and experimental Vulkan), the build has no GPU backend today, and a claim from one device is
  forbidden. GPU is 8–12 d at 2.0: CPU baseline vs GPU, prefill and decode as separate ranges, thermal/battery
  recorded, CPU fallback on failure, the real backend shown, two devices. **NPU is refused** while QNN/NeuroPilot/
  Ethos binaries are redistribution- or benchmark-restricted and the libre build may carry no vendor blob. If the
  founder's phone is Snapdragon/Adreno, the GPU spike may move to the 1.9 tail and compete with A-2.
- **D — assistant role, background, image generation.** Share target (0.5–1 d) and QS tile (1–1.5 d) in 1.8;
  ACTION_ASSIST entry in 1.9 (about 1 d, done: the user chooses Sirrak in Settings, the activity filter opens
  a new chat, no overlay, no VoiceInteractionService, assist extras ignored); ROLE_ASSISTANT at 2.0 (4–8 d,
  device matrix, no-screen-reading contract, Play pre-review). **Autonomous background inference is refused:**
  no honest foreground-service type, Android 15 caps dataSync/mediaProcessing, and a resident model is the LMK's
  first target on 6 GB; the only allowed shape is a 2.0 bounded continuation (finish a streaming answer for at
  most five minutes, visible notification, hard stop). **Image generation:** no 1.x; the engine is clean
  (stable-diffusion.cpp MIT, MNN Apache-2.0) but every model that fits 6 GB is OpenRAIL/non-commercial, so the
  only lawful shape is a 2.0 three-day spike with a user-imported model, no curated model, licence shown before
  first run — and it may fail; a failure is the deliverable.
- **E — additions.** A-1 and A-5-recording are absorbed into 1.6; A-3 already ships (fund the defect fix only);
  A-6 is a 1.7 swap; A-2/A-4/A-7 are ordered into 1.8–1.9. No addition enters 1.6 as a new work package.

### 8.5 Dates and capacity

1.6 stays 14 core days and 2027-01-28; 1.7 stays 2027-03-15; **1.8 becomes 25.5 days** and holds late May only
at 25 h/week or more (drop order A-4, share target, A-3 fix; tool platform and T5 never cut); **1.9 targets
2027-09-15** (12–13 d without the local API, 20–23 with it); **2.0 is 2028 H1**, one major surface per release,
with 2.1 absorbing the rest. The seats' arithmetic: the four directions plus E are 30–45 build-days at face value
and 73–107 with the evidence rules, against 37–41 planned for 1.7 + 1.8. The plan can hold them across 2027–2028;
it cannot hold them in January. That is the ruling, not a refusal.

### 8.6 Commercial posture and refused items

- **A paid APK is out.** An offline app cannot verify a purchase, and F-Droid parity dies by construction. The
  coherent shape is **free core everywhere + an optional Play supporter purchase**, with libre absent rather than
  locked, no billing dependency in libre, and a trademark search for "Sirrak" before any Play listing.
- **Refused now:** NPU packs; vendor accelerator binaries in libre; downloaded .so packs; autonomous/background
  inference and screen reading; image generation in 1.x; ROLE_ASSISTANT/overlay in 1.x–1.9; a paid APK; any remote
  feature flag; hands-free; MCP; 16 locales; marketplace/accounts; leaderboard upload.
- **Deferred with gate:** model-chosen loop (1.9, T5), A-2/A-7 (1.9), assistant role (2.0), bounded continuation
  (2.0), image spike (2.0), GPU (2.0, two devices), NPU (2.1 at most, redistributable delegate required).

### 8.7 What would reverse this ruling

A redistributable, inventory-matched Arabic voice passes all four gates by 01-29 (fund the pass branch and drop the
fallback-first framing); a second device shows a 2× Vulkan/OpenCL win with no thermal regression (move GPU to the
1.9 tail); T5 returns at least 90/70 on two models (build the loop in 1.9 against the fixtures); an Apache/MIT
image model at most 1.5 GB appears (2.0 candidate with a safety filter and Play pre-review); the founder sustains
35 h/week for six weeks and 1.6 lands by 01-21 (A-2/A-7 can move into 1.8 slack; B/C/D stay out of 2027).

---

## 9. Links

- *docs/57-pocketpal-gap-analysis.md* — evidence base and gap ledger.
- *docs/58-pocketpal-parity-plan.md* — binding plan, work packages, dates and gates; §14 is the round-3 ruling.
- *docs/05-architecture.md* §3.4 — the licence decision and the clean TTS path.
- *docs/04-product-spec.md* — amended release labels (TTS/voice, tools, benchmark, SET-3/SET-6).
- *build/research/pocketpal/council2/* and *council3/* — round-2/3 memos (git-ignored).

---

## 10. Amendment — 2026-12-07: the system-voice route adopted for 1.7

The decision above refuses the GPL voice route and keeps the shipped-voice route gated on TTS-A1 (desk) and
TTS-A2 (phone measurement). Under the founder's emulator-only decision (docs/56 §12) TTS-A2 cannot run, so
the shipped-voice route cannot pass its gate in 1.7.

1.7 therefore ships a **system-voice fallback**: the answer is read by the text-to-speech engine the user
already has installed, with the docs/59 §4.4 guards enforced in code and tests — the engine is never a silent
default, a voice that requires a network connection is refused and named, no voice data is redistributed, and
the action is user-started. The four licence questions are satisfied trivially because no bytes are shipped;
the user's own installed engine is not part of Sirrak's redistribution.

This does **not** reopen the GPL route: the eSpeak NG build used on the emulator to exercise the ready path is
test furniture, never bundled or referenced as the product's voice (docs/61 §5.3).

The route is experimental and revocable, makes no voice-quality claim, and is marked pending founder
ratification in docs/61 §6. If declined, 1.8 removes the read-aloud surface; the manifest package-visibility
fix and the disclosure stay.
