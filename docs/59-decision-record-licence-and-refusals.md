# 59 — Decision record: what we beat, what we refuse to copy, and the licence posture

**Status:** approved record of the founder's 2026-12-05 decisions. Companion to *docs/57* (evidence base) and
*docs/58* (binding plan); where this document explains a refusal or a licence rule, it is the authority.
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
- **What we do instead:** CPU-only, measured tok/s range on the phone; GPU/NPU is a deferred 1.8+ question
  after the CPU baseline exists.
- **Revisit:** when the phone data shows a job the CPU cannot do, or a partner provides a device matrix.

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

- **Status:** refused for 1.x. Platform assistant integration (RoleManager, always-available overlay),
  background actions, screen reading and image generation each import platform-policy, permission and
  reliability costs that fight the focused Arabic-document job. Revisit only with a dedicated milestone.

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

### 4.4 The licence-clean route (chosen)

| Part | Candidate | Licence rule | Status |
|---|---|---|---|
| Runtime | **sherpa-onnx 2.0.1** (already in the APK via :engine:whisper) | Apache-2.0 | **Accepted** |
| G2P / phonemizer | **Our own Arabic rules + exception lexicon** in :engine:tts | Apache-2.0 (ours) | **Chosen; TTS-A1 builds it** |
| Diacritizer | (a) our rules+lexicon; (b) small seq2seq on a permissive runtime; (c) the existing llama slot | runtime: Apache/MIT; model: CC0/CC-BY or ours | **Measured in TTS-A1; no GPL route** |
| Voice model | character/token-based VITS on sherpa, licence CC0 or CC-BY (attribution) | CC0/CC-BY only; no NC/ND/SA/OpenRAIL/research-only/EULA field-of-use | **TTS-A1 shortlist, then listening gate** |
| English voice (optional) | Kokoro-82M if its licence and size are clean | Apache-2.0/MIT/CC0/CC-BY | **Candidate only; not required for 1.7** |
| System fallback | Android TextToSpeech | platform | **Never the silent default** — may route to a network voice and is not offline |

**What "licence-clean" means, concretely:** code under Apache-2.0/MIT/BSD; models under CC0 or CC-BY (or our
own); no NonCommercial (it would restrict a free app's future), no NoDerivatives (we must convert/quantize),
no ShareAlike on the voice (it can complicate redistribution), no OpenRAIL use restrictions, no
research-only/field-of-use EULA. Every row in the model registry carries licence + source URL before the
download button exists; the voice pack is no exception.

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
already funds the diacritizer work (5–8 days) and the TTS-A1/A2 gates. **If no CC0/CC-BY voice passes
intelligibility (DER ≤5%, 5 blind listeners mean ≥4.0, no sentence <3, RTF ≤0.35 with the LLM resident, first
audio ≤800 ms, voice ≤30 MB), 1.7 ships the fallback and the app makes no read-aloud claim.** No fallback to
GPL, ever, without a new founder decision and a new council.

### 4.7 Existing model licences are not "new restrictions"

The app ships no model weights; the user imports GGUF/Whisper/embedding files under their own licences (Llama
3.1 Community Licence, Gemma Terms, Qwen Apache-2.0, etc.). The app already discloses that the model licence
is the user's choice and shows it before download. That is existing, user-visible pass-through — not a new
restriction added by this plan. The voice is different: it would be a Sirrak-selected asset, so its licence
must be clean.

### 4.8 What changes in the documents

- *docs/05* §3.4 now records the decision: piper-phonemize/espeak-ng refused; own Apache-2.0 G2P + CC0/CC-BY
  voice; no unvocalized Arabic; fallback if the gate fails.
- *docs/04* TTS rows (TTS-1/TTS-2/VM-1, J6/J7, P2 open question) now say licence-clean and gated.
- *docs/58* P0.4, R3, the TTS gates and §13 record the decision and the approval.
- *Part 0 P0.5* (the 20 rating WAVs) must be re-synthesized with the **candidate clean voice**, not the GPL
  Piper model; if the clean route is not chosen by then, the listeners rate the candidate shortlist instead
  and the rating sheet says which voice produced it.

---

## 5. What else we can add — candidate backlog (not committed)

These came out of the research and fit the moat, but none is in 1.6's W1–W7. Adopting any of them requires
naming what it displaces (R6); they are proposed for 1.7/1.8 scoping, not smuggled into 1.6.

| # | Idea | What it adds | Why it fits the win | Effort | Best slot | Conflict check |
|---|---|---|---|---|---|---|
| A-1 | **Answer provenance line** | Each answer/export can show model, quant, licence, config hash | Extends W-3/W-4: the number and the model behind it, on the artefact itself | 0.5–1 d | 1.6 W2 extension if capacity, else 1.7 | None; no network, no new asset |
| A-2 | **Model A/B on one prompt** | Run the same prompt through two installed models sequentially, show both with their measured stats | Beats a remote leaderboard with a *local* comparison the user can trust; no upload | ~3 d | 1.8 | Must be sequential (single slot); no second resident engine |
| A-3 | **Local conversation search index** | Full-text search across chats and answers, on-device | PocketPal has no index; "your files" story extends to "your history" | ~2 d | 1.8 (after RAG storage debt) | Storage growth must be bounded; no cloud |
| A-4 | **Diagnostics export** | One-tap local crash/ANR/thermal report file the user can share | Cuts support time under the 5 h/week ceiling; no telemetry | ~1 d | 1.6 W7 or 1.7 | Must be user-initiated and local-only |
| A-5 | **Thermal/battery guard** | Warn and pace long generations instead of silent slowdown | Reliability is the competitor's wound; measured, not promised | ~1 d | 1.6 W7 | No new permission |
| A-6 | **Citation-first reading** | Jump from answer to the cited excerpt/page and back | Makes the document win visible, not just claimed | ~1 d if not already | 1.7 | None |
| A-7 | **Full local backup/restore** | Chats, documents, settings in one file, user-controlled | Reinforces "user owns the data"; export exists, restore is the missing half | ~2 d | 1.8 | File format versioning; no cloud |

**Recommendation:** adopt A-1, A-4 and A-5 if they fit the current work packages at zero scope cost (A-1 in
W2, A-4/A-5 in W7); propose A-2 and A-7 at 1.8 scoping; keep A-3 and A-6 as candidates behind the RAG debt.
Nothing here changes the six wins; they make the wins easier to see and support.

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
5. **No new scope in 1.6.** The candidate backlog stays out; W1–W7 and C1–C4 are the only 1.6 work.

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

Decisions that can wait: whether the eval page names models (February), 1.8 date and OCR decision (March),
whether docs/57–59 are published before the clearance review (before the main push), and whether to print the
founder's own dialect WER beside MSA (recommend yes, at C4).

---

## 8. Links

- *docs/57-pocketpal-gap-analysis.md* — evidence base and gap ledger.
- *docs/58-pocketpal-parity-plan.md* — binding plan, work packages, dates, gates.
- *docs/05-architecture.md* §3.4 — the licence decision and the clean TTS path.
- *docs/04-product-spec.md* — amended release labels (TTS/voice, tools, benchmark, SET-3/SET-6).
- *build/research/pocketpal/council2/* — round-2 memos this record adjudicates (git-ignored).

