# 57 — PocketPal AI 1.25.1: competitive, capability and gap analysis

**Status:** internal research input for the 1.6/1.7 scoping decision. Nothing in this document is release
copy, store copy or marketing. The clearance memo (*clearance-memo.md*, 2026-12-04) permits facts and ideas
only and requires legal review before any public PocketPal comparison; this file is committed for the
record but is not to be excerpted publicly (site, store, social, README) until that review is done.

**Superseded for execution details (2026-12-05):** *docs/58-pocketpal-parity-plan.md* is the binding plan.
Where the two differ — the 1.6 date and sizing (14 core days, plan 2027-01-28), the eval label (deterministic
retrieval, model-free), the TTS gate split (A1 2027-01-15 / A2 2027-01-29), Play on the frozen 1.6 AAB
(01-26→02-09) and AC-17 placement in the 1.5.0 gate — docs/58 rules. This document remains the evidence base.

**Amended after council round 3 (2026-12-05):** the round-3 rulings revise several forward-looking verdicts in
this document: the **tool platform with explicit buttons is approved for 1.8** and the model-chosen loop is a
**1.9 candidate gated by T5 on two models** (not refused); **GPU is a 2.0 conditional experiment on two measured
devices, NPU is refused**; the assistant role is **split** (share target + QS tile 1.8, ACTION_ASSIST 1.9,
ROLE_ASSISTANT 2.0), autonomous background actions are refused, and image generation is a 2.0 spike with a
user-imported model only; additions A-1/A-5 recording stay in 1.6, A-2/A-7 move to 1.9, A-3 is a 1.8 defect fix,
A-4 and A-6 stay in 1.8/1.7. The rulings and the creator's amendment are in *docs/58 §14* and *docs/59 §8*;
where this document differs, those documents rule. The evidence base below is unchanged.

**Date:** 2026-12-04 · **Reviewer:** Lead (Maestro), with three parallel research tasks and a Qiyas council
(strategist, engineer, adversary). **Evidence root:** *build/research/pocketpal/* (git-ignored): source clone
of tag *v1.25.1* (commit *f83a9095*), the universal GitHub release APK *app-prod-release.apk*
(304,898,776 B, SHA-256 *26531530…BD3E*, signer *CN=Asghar Ghorbani, C=DE*), 56 emulator screenshots + 54 hierarchy dumps on
*emulator-5554* (API 36, x86_64, 1080×2400 @420dpi, 2 GB RAM), and 14 public-page snapshots dated 2026-12-04.

**Method:** public source review (complete repository, MIT) + black-box emulator walkthrough of the shipped
GitHub APK + public artefact audit (README, site, Play/App Store listings, privacy policy, Terms, releases,
evals page, GitHub API). No decompilation, no APK class inspection, no Plus bypass, no gated-model bypass.
The *reverse-engineer-anything* skill was deliberately not applied: the target ships complete source, so
shallow cloning is the lawful and more reliable route.

---

## 0. Executive summary

1. **What PocketPal is.** PocketPal AI is an MIT-licensed, React Native Android/iOS app that runs GGUF
   language models entirely on the phone. It is not a hobby project: 10,030 GitHub stars, 1,240 forks,
   1M+ Play installs at **3.0★ from 4.21K reviews**, 39 stable releases in 2026, and a 305 MB universal APK.
2. **Its real moat is breadth plus measurement.** Chat, Hugging Face browsing/download, vision, Whisper
   dictation, four TTS engines, hands-free voice, 16 locales, AI personas ("Pals") with a paid marketplace,
   model-chosen tools ("Talents"), a local OpenAI-compatible server, an in-app benchmark with a Glicko-2
   leaderboard, and a published eval study with confidence intervals and a limitations section.
3. **Its wounds are our opening.** The 3.0★ rating is a reliability bill for exactly that breadth. Its store
   copy says "Zero data transmission. Zero telemetry." while its own Play data-safety form declares email and
   purchase history and its app fetches a device-rules JSON from a CDN at every launch. Its pickable voice
   catalogue is English-labelled, so Arabic read-aloud falls back to the phone's own voice. Its in-app
   language switch swaps strings but never forces layout direction, so Arabic selected on an English phone
   renders left-to-right. It has **no document Q&A, no embeddings, no PDF import** (verified by source grep),
   and its code has god objects (a 4,250-line model store) and no branching in chat.
4. **Sirrak already holds the two spaces PocketPal cannot occupy today:** cited document RAG in Arabic and
   real per-app RTL/typography. Both must be defended with evidence, not adjectives.
5. **The genuine gaps, in order:** (G1) first-contact reliability for a stranger, (G2) Arabic read-aloud,
   (G3) evidence surfaces — measured model cards, a local benchmark, a published Arabic eval — (G4)
   non-destructive retry with another model, (G5) Play distribution, (G6) personas and tools much later.
6. **What not to copy, whatever the temptation:** the marketplace/accounts, absolute privacy claims, 16-language
   breadth, the launch-time remote rules fetch, the NPU chase, and a >3-releases-a-month cadence.
7. **Council outcome.** 1.6 is an *evidence* release: one claim set generated from the endpoint registry,
   model cards with measured tok/s and licence, a local benchmark, retry with another model, the untrusted-text
   fence, eval items in CI, and the three first-contact fixes. 1.7 is *read-aloud, or the fallback*, opening
   with the TTS-A gate. Play closed testing is prepared in 1.6 and opened only after the Play gate. Marketplace,
   leaderboard upload and remote rules are never; 16 languages, NPU and MCP are rejected for 1.x/early 2.x.
8. **Two defects in our own materials — corrected in the same commit as this document.** *docs/04-product-spec.md*
   and *PRODUCT.md* said the app "speaks Arabic" / had an "Arabic voice"; at 1.5.0 the app listens (Whisper
   dictation) and does not speak — TTS is not built (*docs/24:423* says so explicitly). They now say it hears
   Arabic dictation and that read-aloud is planned for 1.7. *docs/05-architecture.md:143* said "Both AARs are
   Apache-2.0"; piper-phonemize links espeak-ng (GPL-3.0-or-later), so the sentence now records that the
   phonemizer path is not all-permissive and that a licence decision precedes TTS code. These were documentation
   corrections only; no code, string, endpoint or release artefact changed.
9. **Legal position.** Source and black-box only. MIT would allow code reuse with notice, but our policy is
   stricter: facts and ideas only, no PocketPal code, wording, UI text, images, catalogue data, voices or
   marketplace content in Sirrak. The repository clone and captures stay git-ignored.
10. **The one question for the founder:** approve the plan in *docs/58* (§8 lists the ten inputs due
    2026-12-19: device, named people, licence posture, budgets, December availability, Play facts, scope and
    dates). TTS-A splits into A1 2027-01-15 and A2 2027-01-29; Play closed-tests the frozen 1.6 AAB
    2027-01-26→02-09. §10 lists every decision with a recommendation.

---

## 1. Scope, corpus and limits

### 1.1 What was asked

Install PocketPal on the emulator, review and analyse it (source, running app, public artefacts), use
reverse-engineering and halal/legal-clearance skills, run multi-agent/parallel reviews, document findings per
aspect, compare what PocketPal has that Sirrak lacks, list gaps and improvements, and take it to the council
before any implementation. This document answers that brief; *docs/58* (if opened) would carry implementation.

### 1.2 Corpus and what each part supports

| Evidence | Location | What it proves |
|---|---|---|
| Source clone, tag v1.25.1 | *build/research/pocketpal/repo/* | Architecture, feature inventory, network calls, permissions, tests/CI, licences, RTL behaviour, absence of RAG |
| Universal GitHub APK | *build/research/pocketpal/app-prod-release.apk* + *apk-provenance.txt* | What actually ships (size, signature, versionCode, bundled assets), black-box behaviour |
| Emulator walkthrough, 56 screenshots + 54 dumps | *build/research/pocketpal/ux/* (+ *index.csv*) | First run, onboarding, model warnings/download, chat, regenerate, Pals, benchmark, settings, dark mode, Arabic-on-English-phone RTL, local API, app info |
| Public-page snapshots, 14 files | *build/research/pocketpal/snapshots/* + *INDEX.md* | Claims, listings, data-safety answers, releases, eval/leaderboard pages, privacy policy, Terms |
| Findings A (repo) | *findings-repo.md* (44.7 KB) | TASK A complete |
| Findings B (UX) | *findings-ux.md* (27,808 B) | Black-box walkthrough complete |
| Findings C (ecosystem) | *findings-ecosystem.md* (42.9 KB) | TASK C complete |
| Clearance memo | *clearance-memo.md* | Legal/sharīʿah classification of every artefact |
| Council | *council/strategy.md*, *council/engineering.md*, *council/adversary.md* | Three seats + Maestro |
| Sirrak baseline | *sirrak-baseline.md* | 1.5.0 capability inventory used for the comparison |

### 1.3 Process

Three research tasks ran in parallel on disjoint evidence (A: source; B: emulator; C: public web/API), each
writing its own findings file. They were forbidden to touch *emulator-5556* (the Sirrak 1.5.0 baseline) and to
reuse PocketPal expression. The council then read the findings and the Sirrak baseline and wrote independent
memos (strategy, engineering, adversary), each with Q1–Q4 positions, per-move rulings, and Step Zero tests.
This document is the Maestro synthesis: it adjudicates the disagreements, records the rulings, and turns them
into a scope that can be approved or rejected today.

### 1.4 Limits — read before quoting any number

- **Emulator only.** The walkthrough ran on an x86_64 API 36 ATD image with 2 GB RAM. Speed, memory, thermals
  and battery are shape-only and are not comparable to a phone. No PocketPal performance claim in this document
  is a phone measurement.
- **One locale device.** The RTL experiment set the app language to Arabic on an en-US system; that is the
  specific claim tested (per-app Arabic), not Arabic on an Arabic phone.
- **No accounts.** PalsHub sign-in, purchases and premium pal download were not exercised; marketplace claims
  come from public pages and source only. PalsHub's Terms and pricing pages are client-rendered and returned
  empty; they are flagged and not cited (*snapshots/INDEX.md*).
- **No decompilation.** The APK was installed and driven; its code was not decompiled. Everything about
  behaviour inside the app comes from running it or from the MIT source, which is stronger evidence and lawful.
- **Version-pinned.** All facts are v1.25.1 (versionCode 163, 2026-11-30 build) and 2026-12-04 public pages.
  PocketPal ships roughly weekly; re-verify before any public use.
- **No public comparison.** Any public mention of PocketPal needs the legal review the clearance memo requires.

### 1.5 Reproducing the evidence

The APK hash and provenance are in *apk-provenance.txt*; the 14 public snapshots are indexed with fetch time and
URL in *snapshots/INDEX.md*; the walkthrough driver scripts and raw uiautomator dumps are in *ux/* (_last.xml is
the final frame; cap.ps1/tap.ps1/ui.ps1 are the harness). The clone is shallow at tag v1.25.1. Nothing in
*build/research/pocketpal/* is committed; this document is the only committed artefact of the review.

---

## 2. What PocketPal is

### 2.1 Product and numbers (2026-12-04)

| Fact | Value | Source |
|---|---|---|
| App | PocketPal AI, package *com.pocketpalai*, v1.25.1 (versionCode 163) | APK provenance |
| Licence | MIT, © 2024 Asghar Ghorbani | LICENSE snapshot |
| Stack | React Native 0.87.1 / React 19.2.3 / TypeScript 5.9.3, New Architecture; MobX (16 stores); WatermelonDB schema v8; react-native-paper; React Navigation 7 | findings-repo §1 |
| Inference | llama.rn 0.13.0-rc.11 (llama.cpp b12292); whisper.rn 0.7.4; onnxruntime-react-native 1.23.2; Phonon TTS | findings-repo §2 |
| Size | 304,898,776 B universal APK (~291 MiB); 305 MB listing | apk-provenance; findings-repo §5.4 |
| Distribution | GitHub Releases (39 stable releases in 2026) + Play (1M+ installs) + App Store | findings-ecosystem §7 |
| Rating | Play 3.0★, 4.21K reviews | play-store snapshot |
| Community | 10,030 stars, 1,240 forks; 219,879 APK downloads across releases; site claims "almost 4M downloads" (unverifiable) | findings-ecosystem §7.3 |
| Cadence | 39 releases in 2026, 3.7/month, median gap 5 days; 1.25.1 two days after 1.25.0 | findings-ecosystem §7.1-7.2 |
| Money | Plus = exactly two features (hands-free voice, local API server), pay-what-you-want one-time, four SKUs (App Store shows $3.99); GitHub APK has the gate compiled out | findings-ecosystem §2 |

### 2.2 Architecture in one paragraph

A React Native app with a thick TypeScript domain layer: MobX stores hold app state, WatermelonDB persists chats
and messages, llama.rn/whisper.rn/onnxruntime bridge to native inference, and a device-rule JSON fetched from
jsDelivr at launch tunes context size and presets per device tier. There are 1,321 TS/TSX files in *src/*
(~212k lines including tests), 431 Jest files with 60% coverage gates, 73 WebdriverIO e2e files with committed
performance/memory baselines, a Reassure render-count gate, a native-payload allowlist and a dead-code check in
CI. The engineering practice is above average; the architecture is a monolith with god objects (*ModelStore* is
4,250 lines; *SettingsScreen* is 75 KB of TSX; *ChatView* is 52 KB) and god screens that a solo maintainer would
not be able to hold.

### 2.3 Feature inventory (shipped in v1.25.1)

| Area | What ships | Evidence |
|---|---|---|
| Chat | Streaming, stop, copy, regenerate (destructive: deletes the message and everything after), message actions, per-chat generation settings, system prompt, model switch | findings-repo §3; captures pp-39–50 |
| Models | Curated catalogue with device tiers, HF search/download (gated via token), local GGUF import, download queue, per-model params, context lifecycle, speculative decoding | findings-repo §2.7; captures pp-12–38 |
| Vision | mmproj pairing for multimodal GGUFs; image Q&A | findings-repo §2.5 |
| Documents | **None.** No document picker, no PDF/DOCX/EPUB parsing, no embeddings, no citations. Grep: zero document-picker or application/pdf hits in *src* | findings-repo §3; findings-ecosystem §3.5 |
| Voice in | Whisper base/small/large-v3-turbo with VAD, dictation into the composer | findings-repo §2; captures |
| Voice out | Four neural TTS engines (Kokoro, Kitten, Supertonic, Phonon) plus system voice; curated voices English-labelled (Kokoro en/en-GB/zh, Kitten en, Supertonic polyglot but UI English); per-voice SHA-256 pinning; streamed playback; licence notices | findings-ecosystem §8.3; findings-repo §3 |
| Hands-free | VAD→Whisper→chat→TTS cascade with barge-in — Plus feature, build-time gate | findings-ecosystem §2.2 |
| Pals | Assistant and Roleplay personas with avatar, tagline, prompt, greeting, recommended model; PalsHub marketplace with 50+ pals, 20+ creators, premium IAP and Supabase accounts | findings-ecosystem §5.1; captures pp-51–53 |
| Talents / tools | Render HTML, calculate, date/time, web search (6 providers), read URL (r.jina.ai); AgentRunner with max 5 turns, max 4 concurrent calls, name allowlist, nonce-fenced untrusted content, URL allowlist | findings-repo §3 |
| Servers | Remote OpenAI-compatible server with detection and QR pairing; local OpenAI-compatible server (Plus; 127.0.0.1 default, optional key, caps, no CORS) | findings-repo §3; captures pp-65–66 |
| Benchmark | pp=512/tg=128 benchmark; Glicko-2 leaderboard (13k+ runs, 419 devices, ≥3 models/≥5 matches, score=rating−2×RD, 6-hour recompute, opt-in App Check submission); public ferret-bench evals with Wilson CIs and limitations | findings-ecosystem §4; capture pp-54 |
| Customisation | Theme tokens with contrast tests, dark mode, generation settings, model presets, language picker (16 locales, 23 files) | findings-repo §1.5-1.6; captures pp-29–34, 56–62 |
| Export | JSON and Markdown conversation export | findings-repo §3 |
| Privacy surfaces | No analytics/crash SDK; privacy policy and Terms; in-app network descriptions; local API server; no network audit page | findings-repo §4; findings-ecosystem §5 |

### 2.4 Free versus paid — and why it matters

The entire paid catalogue is two features (*src/services/plus/catalog.ts:21-24*): hands-free voice and the local
API server. Chat, model downloads, documents (absent), TTS voices, dictation, the benchmark and localisation are
free in every build. The gate is a build-time flag (*babel.config.js:9-11*): the GitHub APK is compiled with
*PLUS_STORE_GATE=false* (everything unlocked), the Play AAB with the gate on. There is no server check, no account
and no way to revoke a sideloaded unlock. That is an honest commercial shape and the one part of their
monetisation Sirrak should study; it is also why the marketplace, not the app purchase, is where their account
requirement and data collection enter the picture.

### 2.5 Public-claim audit (C1–C11)

Eleven claims were inventoried (*findings-ecosystem §1.2*). The ones that matter:

| Claim | Where | Verdict |
|---|---|---|
| "No account, no cloud, no internet required" | README | True for core chat; PalsHub sign-in and web search are optional and separated |
| Chats/documents leave only through features you enable | README | Mostly true and unusually precise; "documents" is aspirational because there is no document import |
| "Zero data transmission. Zero telemetry." | Play listing | **Not literally true**: launch-time device-rules fetch; opt-in Firebase benchmark/feedback; the data-safety form itself declares email and purchase history |
| Offline after one model download | README/Play | True for chat; TTS/voice need their own downloads; NPU path is device-dependent |
| "NNAPI on Android" | Play listing | **Stale**: code ships OpenCL/Adreno + Qualcomm Hexagon NPU; NNAPI is not in the manifest |
| "16 languages" | README | True for the shipped registry (16 of 24 files) |
| "40 neural voices, 3 engines + System" | Site/README | Consistent with code; Arabic is not among the curated voices |
| "Almost 4M downloads" | Site hero | Unverifiable; Play's audited figure is 1M+; GitHub APK downloads total 219,879 |
| 2,725 tok/s NPU, 6.5× CPU | Site hero | One device, one model, labelled "experimental"; not a general promise |
| "No content policies imposed by us" | Play listing | In tension with the Terms' acceptable-use list and upstream model licences |
| Free and open source, MIT | README/LICENSE | True |

**The asymmetry is the lesson:** their repository documentation is careful, enumerated and trustworthy; their
store copy is compressed into absolutes their own forms contradict. Sirrak's single-source claim discipline
(docs/56 §8) exists to prevent exactly this.

### 2.6 What their numbers actually say

1M+ installs at 3.0★ is not a success story about features; it is a warning about reliability at scale. The
reviews blame the app for model unloads, stalls and crashes — the behaviours breadth creates and a solo
maintainer cannot support. Their GitHub APK reached 219,879 downloads, an order of magnitude less than the store
listing, which says distribution beats generosity: an app only on GitHub cannot reach Sirrak's own primary
persona (a Baghdad student on metered data who does not sideload). Their strongest trust artefacts — the eval
page and the leaderboard's eligibility rules — are what a 3.0★ app still has 10,000 stars for. Measurement is
their real moat, and it is transferable; the features are not.

---

## 3. Head-to-head across sixteen aspects

Verdict key: **PP ahead** = PocketPal does more or better today; **SRK ahead** = Sirrak does more or better;
**parity** = both have it, different quality; **different** = neither is comparable.

| # | Aspect | PocketPal | Sirrak 1.5.0 | Verdict |
|---|---|---|---|---|
| 1 | First run and onboarding | 4-slide intro, purpose grid before a model exists, recommended model, permission prompt on top of download list | First-run path rebuilt in 1.5.0; fit-first model choice; stranger test still open (AC-17) | PP ahead on polish, unknown on completion |
| 2 | Chat core | Streaming, stop, copy, regenerate (destructive), per-chat settings, no branching, no edit-and-resend | Streaming, stop, copy, regenerate + regenerate-in-Arabic + undo, edit-and-resend, library search/export/import | **SRK ahead** |
| 3 | Model management | Curated catalogue + HF search/download + local import + queue + per-model params; no hash verification of GGUF beyond size/magic | Curated fit-first catalogue, HF search + 12 MB header probe, SAF import, persisted resume queue, SHA-256, gated-consent, licence in detail sheet | **SRK ahead on integrity**, PP ahead on breadth |
| 4 | Documents / RAG | None | PDF/DOCX/EPUB/MD/TXT, embeddings + Arabic BM25 RRF, citation chips and excerpts, per-document scope | **SRK ahead — unique** |
| 5 | Vision | mmproj image Q&A | mmproj image Q&A; view-only images otherwise; no OCR | parity |
| 6 | Dictation | Whisper tiers + VAD | Whisper int8 + VAD; AR/EN/auto; level meter; denial route | parity, Sirrak leaner |
| 7 | Read-aloud (TTS) | Four engines, 40 voices, streamed playback, licence notices — Arabic only via system voice | **None** (planned) | **PP ahead — the gap** |
| 8 | Hands-free voice | Full cascade with barge-in (Plus) | None | **PP ahead** (deliberately deferred) |
| 9 | Personas | Pals (12 fields) + PalsHub marketplace (accounts, premium) | Seven bilingual presets + per-conversation prompt | **PP ahead**, marketplace is a trap |
| 10 | Tools / agent | Talents + AgentRunner caps; web search and URL reading (network) | None | **PP ahead**; tools deferred, web search rejected |
| 11 | Benchmark / evals | In-app benchmark + Glicko-2 leaderboard + public eval study | Token meter (estimated), 24-case deterministic retrieval eval in CI (model-free), no published page | **PP ahead — the transferable gap** |
| 12 | Privacy / claims | No analytics SDK, but CDN call at launch and a contradicted store claim | Network audit page, offline switch, three declared endpoints, single claim discipline | **SRK ahead** |
| 13 | Languages / RTL | 16 locales, Arabic 100% strings, but per-app Arabic renders LTR | AR/EN only, real per-app RTL, Arabic typography and glossary | **SRK ahead on the claim**, PP ahead on count |
| 14 | Distribution / monetisation | GitHub + Play (1M+) + App Store; honest two-feature Plus | GitHub only; Play AAB built, no listing; free | **PP ahead** |
| 15 | Engineering quality | 431 Jest + 73 e2e + CI gates; god objects, noImplicitAny off, 305 MB APK | 990 JVM tests, lint/screenshot/store/site gates, 15 modules, 146 MB APK | **SRK ahead on structure**, PP ahead on e2e breadth |
| 16 | Licensing of assets | MIT app; Kokoro Apache-2.0, Supertonic OpenRAIL-M, per-voice SHA; no per-model licence in picker | Apache-2.0 app; 23-entry licence registry, NOTICE/SBOM drift test; licence shown per model and gated consent | **SRK ahead** |

### 3.1 First run and onboarding

PocketPal's intro is four polished slides, then a purpose grid ("what will you use it for?"), then a model picker
with three named choices and sizes; the notification permission prompt appears on top of the download list
(capture pp-27) — the same prompt docs/56:148 records on Sirrak's first download. The purpose grid asks what the
user wants before any model exists; a 1B model then cannot meet the promise, and the 3.0★ rating is the bill.
Sirrak's 1.5.0 rebuilt the order (fit-first, honest size/speed), but AC-17 and AC-12 are still open: until a
stranger reaches one answer and one saved document in ten minutes, onboarding is a hypothesis, not a feature.
**Gap G1: proof, not polish.** Copy their slide discipline and the "recommended + alternatives" pattern; do not
copy the purpose grid before a model.

### 3.2 Chat core

Their chat is complete and conventional: stream, stop, copy, regenerate. Regenerate is destructive — it deletes
the user message and everything after it because the app has no branching (findings-repo §3; absence confirmed
by grep). Sirrak already has regenerate, regenerate-in-Arabic, undo-replaced-answer and edit-and-resend; the only
missing parity item is *retry with a different model without losing the current answer*. Their message-action
sheet is clean (capture pp-41) and their per-chat generation settings panel is a good pattern for per-model
parameters. **Gap G4: retry with another model, non-destructive** (2.5 engineer-days, M8).

### 3.3 Model management

Their catalogue is the broadest in the category: four device tiers, per-model params, HF browser with gated-repo
token support, local import, a queue and a benchmark entry. Their integrity is weaker than ours: GGUF is verified
only by size tolerance and magic bytes (no hash), iOS downloads cannot resume, and the picker shows size/RAM/quant
but no licence (findings-ecosystem §8.4). Sirrak's catalogue is fit-first, hashes files, resumes downloads,
persists the queue, shows the licence in the model detail sheet and in HF cards, and requires consent for gated
repos. The delta is not integrity — it is *evidence*: their cards are backed by a measured device-tier contract
and a benchmark; ours show fit verdicts but not measured tok/s on this phone. **Gap G3: model cards with measured
numbers** (M5+M7).

### 3.4 Documents and RAG

PocketPal has none. There is no document picker, no PDF parsing, no embedding-model type, no vector store and no
citation surface; the README's privacy note mentions "documents" aspirationally (findings-ecosystem §3.5;
findings-repo §3). Sirrak has the full path: five formats, local parse/chunk/index, EmbeddingGemma embeddings plus
Arabic BM25 fused with RRF, citation chips with excerpts, per-document and cross-library scope, retention and
per-item agent access. This is the moat and it is unclaimed by the competitor. Its known holes are ours to fix:
indexed documents are stored twice, OCR is research-only, the conversation-bound media lifecycle is incomplete
(sirrak-baseline:35). **Do not trade this for breadth.** The 1.6 work should make the RAG claim measurable and
visible (eval, citation UX), not add a competing feature.

### 3.5 Images and vision

Both pair a multimodal GGUF with an mmproj and answer questions about an attached image; both show images
full-screen. Neither does OCR, image indexing or multi-image reasoning. Parity. Their advantage is that vision is
part of the model catalogue (the VL entry is picked like any model); Sirrak's is capability-gated and keeps the
viewer EXIF-correct. No action beyond keeping the mmproj pairing simple.

### 3.6 Voice input

Both use Whisper with VAD; both record, transcribe and insert into the composer; both handle silence and permission
denial. Sirrak adds language selection (AR/EN/auto), a live input-level meter and a denial route to app settings;
PocketPal adds model tiers (base/small/large-v3-turbo) and hands-free mode. On dictation quality the evidence is
the same underlying model family. No action; hands-free is deferred (M2) because Iraqi ASR is 46.8% WER on the
synthetic set (docs/06 §2) and a false trigger in a lecture hall is a privacy embarrassment in the one product
that sells privacy.

### 3.7 Read-aloud — the real functional gap

PocketPal's TTS is real: four neural engines, curated voices, per-voice SHA-256 pinning, streamed playback,
licence notices and a system-voice fallback. But the *pickable catalogue is English-labelled* (ten Supertonic
voices, thirty Kokoro across en/en-GB/zh, English Kitten; findings-ecosystem §8.3): Arabic read-aloud falls back
to the phone's own voice, and no Arabic intelligibility result is published. So the competitor has the feature and
not the Arabic claim. Sirrak has neither the engine nor the audio path (no AudioTrack/MediaPlayer/TextToSpeech in
the tree — engineer grep), and the spike shows why the Arabic claim is hard: 27.4% WER with hand-diacritized
input, 55.5% without, common words misphonemized («سهلة» read "shlt", «كم» read "kilometer"; docs/06:65-70), and
no diacritizer chosen. The opportunity is not "a voice"; it is *read a cited answer aloud in Arabic and be
understood*, which requires a licence decision, a diacritizer and a phone test before a line of playback code.
**Gap G2; gate TTS-A; scope 1.7.**

### 3.8 Hands-free voice

Their cascade (VAD→Whisper→chat→TTS, barge-in) is the best demonstration in the category, and it is one of the
two things they charge for — a revealed judgement that it is support-expensive. Sirrak defers it to 1.9 or never:
it needs a microphone foreground-service type, audio focus, Bluetooth routing, barge-in, per-device VAD tuning,
battery/thermal budgets, and a recogniser that is weakest on the founder's own dialect (46.8% Iraqi WER).

### 3.9 Personas and the marketplace

PocketPal's Pals are a full record: name, avatar, tagline, system prompt, greeting, suggested prompts,
recommended model, parameter schema; PalsHub adds a two-sided marketplace with 50+ pals, 20+ creators, premium
IAP and Supabase accounts. Sirrak has seven bilingual presets and per-conversation prompts — functionally the
same for a user who wants "a writing tutor", without the account requirement. The transferable idea is the
*portable persona record* (JSON import/export, no server, no avatars), not the marketplace. **M3: 1.8, curated
only, 3 engineer-days.**

### 3.10 Tools and the agent loop

Their Talents are deterministic, visible and bounded: render HTML, calculate, date/time, web search, read URL; the
AgentRunner caps turns at 5, concurrent calls at 4, enforces a tool-name allowlist, nonce-fences untrusted
content and allowlists URLs (findings-repo §3). Two of the tools break offline claims (web search, URL reading)
and are opt-in. Sirrak has no tool runtime, no grammar plumbing and a parked spike. The right move is explicit
deterministic buttons (calculator, date/time, units) first — 3.5 engineer-days — and model-selected tools only if
T5 passes ≥70% on the shipped model in Arabic on the phone; never vendor llama.cpp's common/ for schema→GBNF
(weeks for a month-long trap). Web search stays out: it is the only tool that sends the user's words to a third
party and docs/17:1255 already excludes it.

### 3.11 Benchmark and published evidence — the transferable moat

PocketPal publishes: an in-app benchmark with a fixed config (pp=512, tg=128), a Glicko-2 leaderboard with stated
eligibility (13k+ runs, 419 devices, ≥3 models/≥5 matches, score=rating−2×RD, recomputed every 6h, opt-in
submission), and a ferret-bench eval page with a frozen config hash, Wilson confidence intervals, verified judge,
public transcripts and a "what this doesn't tell you" section. This is the strongest trust artefact in the
category and the reason 10,000 people trust a 3.0★ app. Sirrak has a 24-case deterministic retrieval eval in CI (model-free: it measures normalisation and retrieval, not model output) and a token meter
that is *an estimate labelled approximate* (ChatBudget.kt:69-75). The gap is not a leaderboard — no backend, no
device id, no upload — it is a **local benchmark with a range** (M5) and **a published eval with a method,
limits and per-item results** (M6). Cheap, compounding, and the only marketing a privacy app may do. **Gap G3.**

### 3.12 Privacy and claims — Sirrak is structurally ahead

PocketPal has no analytics SDK (only Firebase app + App Check), but it fetches an unauthenticated device-rules
JSON from jsDelivr at every launch, posts benchmark/feedback to Firebase Functions, carries a persistent
app-generated deviceId in benchmark payloads while its policy promises no unique identifier, allows cleartext
HTTP globally, and its store listing claims "Zero data transmission. Zero telemetry." while the Play data-safety
form declares email and purchase history (findings-ecosystem §5.1-5.6; findings-repo §4). Sirrak's audit page
lists three user-started requests, the offline switch is real, and 1.5.0's claim table (docs/56 §8) binds copy to
evidence. The lesson is not a stronger adjective — it is **one claim set generated from the endpoint registry**, so
store, site, About and the audit page cannot diverge (M9). **Gap G5? No — an action:** M9 is the spine of 1.6.

### 3.13 Languages, RTL and Arabic

PocketPal ships 16 locales (23 files) and Arabic is 100% of 1,532 keys, listed first after English — a serious
localisation effort. But the app never calls I18nManager.forceRTL/allowRTL; UIStore.setLanguage only swaps
strings (src/stores/UIStore.ts:153-157), and supportsRtl follows the system locale. So on an English phone,
choosing Arabic leaves the app left-to-right: our emulator capture pp-59/60/61 shows mirrored-looking Arabic text
inside an LTR layout (drawer on the left, arrows pointing left). Sirrak is RTL-native by design, with Arabic
typography, glossary and per-app direction. The competitor's 16 languages are also a maintenance liability:
Turkish and German are finished but unreachable, Swedish and Estonian are stubs, and Apple's metadata still says
English only. **Do not trade RTL quality for locale count.** Turn this into a test (S0-2) and a claim with a
screenshot set.

### 3.14 Distribution and monetisation

They are on Play with 1M+ installs and on the App Store, plus GitHub. Sirrak is on GitHub only; the Play AAB is
built and verified but no listing exists, and the 12-tester/14-day closed-testing rule is calendar time. Their
monetisation is honest in shape (two power features, pay-what-you-want, GitHub build ungated) but not evidence of
a business: 2% conversion of an unknown base is not a plan, and the marketplace is where accounts and data
collection enter. **Play is a distribution decision, not a feature** (M10): prepare the listing and data-safety
answers in 1.6 (M9 generates them), open closed testing only after AC-17 and 30 days of phone dogfood, and keep
the free core and the GitHub build ungated forever.

### 3.15 Engineering quality

Their practice is strong: 431 Jest files with 60% gates, 73 WebdriverIO e2e files with committed benchmark and
memory baselines, Reassure render-count gate, native payload allowlist, dead-code check, Plus-gate check, iOS
App-Intents checks. Their structure is weak: ModelStore 4,250 lines owning downloads, catalogue, context
lifecycle, presets, device tiers and benchmarking; SettingsScreen 75 KB; ChatView 52 KB; TypeScript
noImplicitAny off; console logging in production; iOS App Intents spin a second inference context outside the
mutex. Sirrak's 15 modules, typed UI slots, plugin runtime, ModelControl.kt (710 lines, 31 tests), 990 tests and
artifact gates are structurally better and cheaper to hold. The two practices worth adopting are the
native-payload allowlist and a dead-code check — both artifact checks, both small.

### 3.16 Licensing of models, voices and assets

Their app is MIT. Their bundled voices carry real obligations: Kokoro Apache-2.0, Kitten Apache-2.0, Supertonic
weights BigScience OpenRAIL-M, Phonon notices 114.6 KB with a drift test; per-voice SHA-256 pinning is genuinely
good practice. But their model picker shows no licence at all (findings-ecosystem §8.4) — the user downloads
weights without seeing terms. Sirrak's 23-entry registry feeds About, NOTICE and SBOM with drift tests, and the
licence is shown in the model detail sheet and on HF cards; gated models require consent. **Sirrak is ahead**;
the only addition is the *source* of the licence ("declared by the publisher", with link) and the measured
numbers, which M7 covers.

---

## 4. The real gap list — what PocketPal has that Sirrak lacks

Ranked by user value × defensibility, with engineer sizing (one founder-day ≈ 5–6 productive hours) and the
council's ruling. These are the only gaps the council found worth acting on; the rest of their inventory is either
already solved in Sirrak, deliberately out of scope, or a trap (section 6).

| # | Gap | What "done" looks like | Effort | Ruling |
|---|---|---|---|---|
| G1 | **First-contact completion** | A stranger installs, gets a model, asks one question and saves one document in 10 minutes, unassisted, on a phone | 0 code + 2 test days (AC-17) | Do first; blocks Play |
| G2 | **Arabic read-aloud** | Tap a cited answer, hear it in Arabic, understand it; airplane-mode-honest voice state; licence recorded | 21–24.5 + 3 gate days | 1.7, gated on TTS-A1 2027-01-15 and TTS-A2 2027-01-29; target 2027-03-15 |
| G3 | **Evidence surfaces** | Model cards with measured tok/s (range), quant, RAM fit, licence source, Arabic note; a local benchmark; a published 40-item Arabic eval with method, limits and per-item results | 2 + 4 + 2.5 + 3 days | 1.6 (benchmark, cards), eval page 1.6/1.6.1 |
| G4 | **Non-destructive retry with another model** | Keep the current answer and its model; retry on a chosen fitting model; on failure restore the original and explain | 2.5 days | 1.6 (M8) |
| G5 | **Play distribution** | Listing, data-safety answers generated from M9, 12+ testers × 14 days, crash-free ≥99.5% | 2 days + calendar | Prepare 1.6; open after gate |
| G6 | **Personas as portable records** | Five curated Arabic personas as JSON records (prompt, greeting, suggested prompts, recommended model), no avatars, no marketplace | 3 days | 1.8 (M3) |
| G7 | **Deterministic local tools** | Calculator, date/time (Hijri↔Gregorian), unit conversion behind explicit buttons, recomputed deterministically, no network | 3.5 days | 1.8 (M4 buttons); model-selected only after T5 |
| G8 | **Local OpenAI-compatible server** | Loopback-only, per-install key, caps, read deadline, published threat model, opt-in developer feature | 8–10 days | 1.8/1.9 (M11) |
| G9 | **Hands-free voice** | VAD→ASR→LLM→TTS with barge-in, phone battery budget, Iraqi ASR ≤25% | 12–16 days | 1.9 or never (M2) |
| G10 | **GPU/NPU acceleration** | **Round 3: GPU-only, 2.0 conditional (8-12 d, two devices); NPU refused.** Historical text follows. Optional per-SoC packs, capability-checked, measured on two devices | 18–25 days | Reject 1.6/1.7 (M13); revisit at 1.8+ |
| G11 | **MCP client** | Local-only transport, allowlisted tools, no remote server | 9–12 days | 1.9+ after tools (M12) |
| G12 | **16 locales** | Verified locale QA, font coverage, RTL/LTR matrix, 100% strings | 3 days per locale forever | Reject (M14) |
| G13 | **Marketplace / accounts** | — | 25+ days | Never (M15) |
| G14 | **Leaderboard upload** | — | 8–10 + backend | Reject; manual no-identifier report only (M17) |

What is *not* on this list because Sirrak already has it: SHA-256 download integrity, resumable downloads,
persisted queue, per-model parameters, model import, export, dark mode, token meter, gated-model consent,
licence registry, screenshot/store/site gates. The council explicitly warns against rebuilding any of them
(engineering §F: 7 of their 15 reusable ideas are already solved here).

---

## 5. Defence list — what Sirrak already does better

This is the part of the comparison that must not be lost in the gap list. Each item is a claim Sirrak can
make today, with the evidence that supports it, and the rule that keeps it true.

| # | Sirrak advantage | Evidence | Rule to keep it |
|---|---|---|---|
| D1 | **Cited document RAG in Arabic** — five formats, local index, embeddings + Arabic BM25 (RRF), citation chips with excerpts, per-document scope | sirrak-baseline §Documents; no counterpart in PocketPal (source grep: no document picker, no application/pdf) | Never trade this for breadth; make it measurable (M6) |
| D2 | **Real per-app RTL** — direction, typography (Amiri + IBM Plex Sans Arabic), glossary, mirrored layout independent of system locale | baseline §Languages; PocketPal's UIStore only swaps strings and never calls I18nManager.forceRTL; emulator capture pp-60/61 | Turn it into a screenshot test (S0-2) and a precise claim |
| D3 | **Download integrity** — SHA-256 per model, resumable .part, persisted one-at-a-time queue, foreground service, metered-data rules | baseline §Models; PocketPal verifies GGUF only by size/magic, iOS download cannot resume | Keep the hash mandatory; never add a download path that skips it |
| D4 | **Licence visibility and consent** — 23-entry registry feeding About/NOTICE/SBOM, licence in model sheet and HF cards, gated-repo consent | baseline §Privacy; ModelDetailSheet.kt:67; HfBrowseScreens.kt:1060; PocketPal shows no licence in its picker (B §9; eco §8.4) | Add the licence *source* ("declared by publisher") and keep the drift test |
| D5 | **One true claim set today** — network audit page, offline-only switch, three user-started endpoints, no analytics SDK | baseline §Privacy; PRODUCT.md:23; PocketPal's Play "zero telemetry" contradicts its data-safety form and launch-time CDN call | M9: generate every surface from the registry; never prefix "zero" without the enumerated list |
| D6 | **Non-destructive chat operations** — regenerate + undo, regenerate-in-Arabic, edit-and-resend, export with stopped-answer marker | ChatStore.kt:325-326,769,840; PocketPal regenerate deletes the message and all later turns, and its message sheet has no copy/edit/delete (B §4) | M8: retry with another model must keep the original answer |
| D7 | **Structural engineering** — 15 modules, typed UI slots, plugin runtime, ModelControl.kt (710 lines/31 tests), 990 JVM tests, lint/screenshot/store/site gates | baseline §Engineering; PocketPal: ModelStore 4,250 lines, SettingsScreen 75 KB, ChatView 52 KB, noImplicitAny off, console logging in production | Never let a new feature become a seventh settings door or a god store |
| D8 | **Lean artefact** — 146 MB arm64 APK vs 305 MB universal; no bundled model; arm64-only release + x86_64 debug | baseline §Product; docs/56 §4; APK provenance | Any voice/diacritizer pack needs a size budget (+25 MB ceiling in TTS-A) |
| D9 | **Arabic eval in CI** — 24 cases run every release | baseline §Engineering; docs/06 §10 | Publish the method with limits (M6); do not claim "best Arabic" |
| D10 | **Settings as six doors with live summaries** — appearance, language, privacy, voice, advanced, about | baseline §Settings; PocketPal: one seven-screen scroll mixing weight repacking with dark mode, no search, no privacy link (B §6) | Keep doors; a TTS/persona panel must not become door seven |
| D11 | **Reliability semantics** — typed failures, fit verdicts, stop markers, missing-answer semantics in exports | baseline §Chat; PocketPal leaves an empty assistant row with "0 ms/token, 0.00 tokens/sec" after Stop (B §4) | Stop must be a state, not a deletion; export must say what happened |
| D12 | **No account, no marketplace, no cloud** | baseline §Product; PocketPal PalsHub requires sign-in and its store declaration carries email + purchase history (eco §5.1) | Never add an account or marketplace; importable persona files only |

**The strategic reading:** D1, D2, D4, D5 and D6 are not parity items; they are the product's identity. The
competitor cannot truthfully copy D1 or D2 on its current architecture, and D4/D5 are cheap for us because the
registry and audit page already exist. The gaps in section 4 are mostly *evidence and voice*, not features —
which is why the release plan spends 1.6 on evidence rather than on breadth.

---

## 6. What not to copy — traps, with the failure that proves each

| # | Trap | Evidence | Why it fails | Sirrak rule |
|---|---|---|---|---|
| T1 | Marketplace with accounts | PalsHub: sign-in, 50+ pals, premium IAP; Play data-safety declares email + purchase history | Needs moderation, payments, tax, IP complaints and a second privacy policy — four jobs a solo founder cannot hold; it cancels the no-account promise | Never build; portable persona records only (M3) |
| T2 | Absolute privacy adjectives | "Zero data transmission. Zero telemetry." on Play beside a data-safety form that declares email and purchase history | One launch-time request makes the absolute false; the absolute is what gets screenshotted | Enumerate; never "zero" without the list; M9 single source |
| T3 | Launch-time remote rules fetch | Unauthenticated jsDelivr JSON changes context size and presets at every launch | Unrequested network input into the engine; makes offline behaviour non-reproducible and every privacy sentence conditional | Never in 1.x; ship rules in the APK |
| T4 | Locale breadth before depth | 16 shipped of 24 files, Turkish/German finished but unreachable, Swedish/Estonian stubs; Apple metadata says English only | Each locale is a testing, font, RTL and support surface; breadth dilutes the one locale that is the brand | AR/EN excellence; one locale at a time only with a named maintainer and font/RTL gates |
| T5 | Destructive edit/regenerate | No branching; regenerate deletes the message and everything after it | Data loss is the fastest route to a 3.0★; users blame the app, not the model | Keep older attempts; retry must not delete; export must be lossless |
| T6 | God objects and god screens | ModelStore 4,250 lines; SettingsScreen 75 KB; ChatView 52 KB; noImplicitAny off | A solo maintainer cannot hold the state graph; every change risks a regression in an untested branch | Keep catalogue/download/engine in their modules; settings doors; typed contracts |
| T7 | NPU/GPU chase and universal APK | NPU numbers labelled experimental on one SoC; 291 MiB universal APK | Native per-device work with a crash surface; size is an install-time abandonment cost on metered data | CPU baseline first; optional per-SoC packs only after a measured CPU floor; keep ABI split |
| T8 | Remote tool loop (web search, URL reading) | 6 providers + r.jina.ai; caps and nonce fences show they know the risk | Sends user words to third parties; injection surface; a security programme more than a feature | No network tools in 1.x; deterministic local tools behind explicit buttons only |
| T9 | Leaderboard upload with device id | Persistent app-generated deviceId in benchmark payloads while policy promises no unique identifier | Falsifies "no telemetry" even when opt-in; needs backend and attestation | No upload; local only; if ever, aggregate-only, disclosed, deletable, no id |
| T10 | Store-metadata drift | Play says NNAPI (code ships OpenCL/Hexagon); site says "almost 4M downloads" vs Play 1M+; Apple says English only | The store listing becomes a claim set nobody tests against the app | M9 generation + divergence test; one source for store/site/About |
| T11 | Ambiguity about what is paid | Plus = only hands-free + local API (verified), but a casual reader may think the whole app is paid; sideloaded premium-pals CTA dead-ends | Ambiguous gating creates resentment and support load | Never gate chat, documents, dictation, read-aloud, downloads or privacy surfaces; label any paid capability plainly and keep the GitHub build ungated |

---

## 7. Practices worth copying — the 'illa, not the surface

Each practice is stated as cause → transfer → condition. The council's test was: would this still be right if
PocketPal did not exist?

| # | Practice | Why it works (al-'illa) | How Sirrak applies it | Cost |
|---|---|---|---|---|
| P1 | **Publish the method, including its limits** | Their eval page names the frozen config hash, item count, judge, Wilson interval and then lists what the study cannot tell you; that willingness is why a 3.0★ app still has 10,000 stars | 40-item Arabic eval page: frozen config, two raters on 20%, per-item results, dialect WER printed next to MSA, "what this doesn't tell you" | 3–4 founder-days |
| P2 | **Device-capability contract, not a model list** | Four device tiers, per-model sha256, RAM floor, observed tok/s thresholds and the selection rule written in the file itself | Model cards: quant, RAM fit, measured tok/s range on this phone, licence source, Arabic note; benchmark uses pp512/tg128 and native counters | 2 + 4 days |
| P3 | **Verify claims at build time** | Their CI checks the release bundle for test markers, the native payload allowlist and the Plus gate; their notices test fails on drift | M9: endpoint registry → audit page, site, About, Play data-safety answers, with a test failing when a declared endpoint has no page entry | 2.5 days |
| P4 | **Onboarding with a spine: promise → limits → privacy** | Their step 3 ("pocket companion, not all-knowing oracle") lowers expectations before the first answer, which is exactly where their rating is lost | Keep Sirrak's first-run order but add one honest limits line before model choice; never a purpose grid before a model exists | ~0.5 day copy/test |
| P5 | **Contextual pre-download warnings and spec-aware helper text** | Numbered warnings about storage, memory-vs-size and multimodal spec appear before the download, not after the crash | Sirrak already has fit verdicts; add free-space vs 2× model size and time-on-this-connection estimate to the pre-download line | 0.5–1 day |
| P6 | **Per-message performance transparency** | ms/token, tok/s and TTFT under every answer; users can see the phone's own numbers | Keep the token meter; in 1.6 replace the char-based estimate in ChatBudget.kt:69-75 with native counters and show TTFT, labelled "measured on this phone" | part of M5 |
| P7 | **Explicit trust gates before a network feature** | Web-search gate names the provider, names r.jina.ai and requires "I understand"; the local-server panel warns about keyless exposure | Any future network feature (none in 1.x) inherits the gate; the audit page is the same idea, one level up | 0 |
| P8 | **UX patterns from the walkthrough** | The captured friction list is a free heuristic review | Adopt: stop-as-state, complete message-action sheet, named loading stages, honest empty chat with starters, settings search/index, storage manager, one primary action per row, RTL mirroring matrix, selected-state contrast token, and a no-dead-end premium state | 1.6–1.8, piecemeal |
| P9 | **Version sentinels for installed assets** | Per-voice SHA-256 pinning means the app knows exactly which asset is installed | Voice and diacritizer packs get the same sentinel pattern (0.5 day, folds into M1) | 0.5 day |
| P10 | **Ship the fix, do not sit on it** | 1.25.1 landed two days after 1.25.0 | Take the habit, not the cadence: Sirrak ships when the gate passes, not on a 5-day clock | 0 |

**What does not transfer even though it looks like a practice:** the leaderboard (needs backend and device id),
the marketplace (needs accounts), the remote rules file (needs a network call at boot), and the 3.7 releases per
month (needs a team and still produced a 3.0★ product).

---

## 8. UX review of the running app — findings from the emulator walkthrough

Full detail, screen inventory and captures: *build/research/pocketpal/findings-ux.md* and *ux/index.csv*.
Device: emulator-5554, API 36, x86_64, 1080×2400 @420dpi, 2 GB RAM. Limits: shape-only (no accelerators, low
RAM), no accounts, no TTS/voice/image/benchmark run, single-locale system.

### 8.1 Navigation and information architecture

Single-activity app with a left drawer and per-screen app bar; no bottom tabs. Drawer = Chat, Pals
("experimental"), Models, Benchmark, Settings, App Info, then date-grouped recents. Secondary surfaces are
bottom sheets, not routes; the app bar title is the chat's first user message and the subtitle is the loaded
model. Two structural defects were observed: BACK over an open sheet pops the route underneath and leaves the
sheet floating over the wrong screen; and the drawer is the only history surface, so chat management is hidden
one gesture away.

**Transferable idea:** history belongs where the user can see it, and secondary work belongs in sheets. Sirrak's
state-driven pages and six-door settings already avoid the worst of this; the lesson is the *back contract* —
sheet dismissal must be a first-class back target (check Sirrak's sheet back handling in 1.6 UI regression).

### 8.2 First run — the strongest and weakest part at once

Sequence: 4 intro steps with explicit progress → purpose picker (5 cards) → pal/model recommendation (mascot,
device facts, Quick/Balanced/Best tiers, one CTA that restates the choice and size) → download → auto-load →
chat. Copy is a narrative with a deliberate humility beat and then privacy. The recommendation screen is the
best screen in the app.

Defects: **Skip is a trap** — skipping the intro lands in an empty chat with "No Models Available", bypassing
personalisation and the recommendation with no way to resume setup (replayed intro reproduces it). The purpose
grid asks what the user wants *before* a model exists; a 1B model then cannot meet the promise. The
notification permission appears at download start with no rationale and no denied-path guidance. The sideloaded
build's IAP fails silently and the premium-pal CTA is a dead end.

**Transferable:** the tier framing (intent-named, MB-priced, device-anchored) and the CTA that restates the
decision; the honesty beat before the first answer. **Do not copy:** the skip dead-end, the purpose grid before
a model, the rationale-free permission prompt. G1 covers the fix; docs/56:148 already records the same prompt
on Sirrak's first download.

### 8.3 Chat and generation

Streaming works; send arrow becomes stop square; footer shows ms/token, tok/s and TTFT under every reply — the
best transparency in the app. The message sheet has only Regenerate / Regenerate with / Report Content; copy is
a separate icon; edit, delete and branch do not exist. Regenerate deletes the message and all later turns. Stop
leaves an empty assistant row with "0 ms/token, 0.00 tokens/sec" and no retry. After a cold relaunch the
transcript renders blank until the chat is reopened from the drawer — indistinguishable from data loss. Empty
chat is a blank canvas (no greeting, starter prompts or readiness cue). No token counter, context meter or
"context full" warning anywhere.

**Transferable:** the metrics footer (with native numbers and a method), and the vocabulary of stop-as-state.
**Sirrak already has:** stop marker, undo, edit-and-resend, library search, export/import. **Action:** G4 (M8)
and the 1.6 reliability loop.

### 8.4 Models, catalogue and download

Curated catalogue: 4 entries, name + size only; detail adds parameters, author, HF link — no licence, quant,
context length, RAM estimate or speed. HF browser shows author, capability chip, updated-ago, downloads, likes
and a "Requires Token" lock but no file size, and sort offers no size axis. Per-file "Memory tight" chip is a
good idea whose red reads as an error (red is also the delete colour). Warnings are specific and pre-download
(storage, memory-vs-model, multimodal spec). In-row download telemetry is excellent (MB, speed, ETA, Stop).
Loading is almost silent (a tiny spinner, faint dot; logcat init ≈ 983 ms) — no stages, no ETA. Model rows carry
five targets including a destructive red ✕ one finger-width from the primary action. No storage-usage screen.

**Transferable:** named loading stages, pre-download warnings, the size/fit column and filter. **Sirrak already
has:** fit verdicts, progress, resume, SHA-256, licence and gated consent; M5/M7 add the measured numbers and
make the card answer the buying questions.

### 8.5 Settings, appearance, RTL

Settings is one ~7-screen scroll with five collapsible groups: model initialisation, memory, model loading, app,
internet search, API settings, export. No search, no index; expert memory tuning (weight repacking) sits two
swipes above Dark Mode. Internet-search and local-API panels are the clearest engineering communication in the
app (named provider, named reader, keyless-exposure warning, config locked while running). Missing: storage
management, About/version (moved to App Info), privacy-policy link, licence list, diagnostics export, reset-all.

Dark theme is consistent and true-black, with one real contrast bug: the *selected* recommendation tier has
near-white text on a peach/amber fill — the selected state is the least legible. Light theme is calm but does
little signalling.

**RTL: translated, not mirrored.** With Arabic selected on an en-US system: strings are localised, text
right-aligns, switches move left, chevrons flip; but the drawer still opens from the left, chat bubbles keep LTR
alignment, composer +/send icons keep LTR positions, the app-bar hamburger stays left, and the metrics line
garbles into mixed-direction output ("0 ms/0.00 ,رمز tokens/sec"). Technical vocabulary stays English inside
Arabic sentences. This is the competitor's clearest Arabic defect and Sirrak's clearest structural advantage.

**Transferable:** settings search/index and an "Essentials vs Advanced" split; selected-state contrast tokens;
the trust gates for any network feature. **Do not copy:** the single mega-scroll, the missing privacy link, the
contrast failure.

### 8.6 Pals, benchmark, robustness

Pals is labelled "(experimental)" — an honest touch — with a marketplace grid whose cards carry 400–900
characters of marketing inside a ~220 px column, premium badges, and a CTA that dead-ends on sideloaded builds
because IAP cannot initialise. Benchmark is isolated: one Start Test, "cannot be interrupted once started", no
history, no comparison. Robustness observed: IAP init failure; UI unresponsive ~60 s after returning from the
background while the model auto-reloaded (looked like a freeze); blank transcript after relaunch; phantom row
after Stop. No crash or ANR from the app itself in logcat.

**Transferable:** the "(experimental)" label discipline, and the recognition that the return-from-background
path is a reliability surface — Sirrak should include background-return and cold-relaunch in the 1.6 reliability
loop.

### 8.7 What the walkthrough changes in the comparison

1. PocketPal's polish is real but uneven: onboarding and download telemetry are excellent; loading, stop,
   relaunch and settings are weak. Sirrak does not need to match the whole surface — it needs to avoid the same
   failures while keeping its own strengths.
2. The licence gap is visible in the running app, not only in source: a user can download Gemma/Qwen/LiquidAI
   weights without seeing a licence. Sirrak's model sheet already answers this; M7 only enriches it.
3. RTL is confirmed as a product-level differentiator, not a nice-to-have: the competitor's Arabic UI *looks*
   translated but behaves LTR.
4. The 3.0★ rating is explained by concrete defects (silent loading, phantom rows, blank transcripts, freeze on
   return) more than by missing features — which is why 1.6 is a reliability/evidence release.

---

## 9. Council record — Qiyas Mode C (merged deliberation)

**Mode:** C, merged (Qiyas + Closed Council). **Convened:** 2026-12-04. **Question:** what, if anything, should
Sirrak take from PocketPal 1.25.1 into 1.6 and 1.7, and in what order? **Constraints (hard):** 1.5.0 ships
2026-12-23 behind AC-17/AC-12 and is frozen; solo founder, 25–35 productive hours/week, one phone (A54-class)
pending; no new permission, endpoint or resident engine without a gate; Apache-2.0 app with a licence registry;
no accounts, no cloud, no telemetry; Arabic/RTL quality is the brand; the kill-date is 2026-12-30.

### 9.1 Seats and qiyas duties

| Seat | Mandate | Signature question | Qiyas duty | Red line |
|---|---|---|---|---|
| **The Expert** (product strategist, composite archetype) | Positioning, sequencing, what converts an install into a retained user | Why did the precedent really work, and what breaks in 6–24 months? | Takhrij al-manat | Will not accept a plan that spends the moat on parity |
| **The Engineer** | Feasibility, cost, licence, testability against the actual tree | What is the precedent, and what is the cause? | Al-far' | Will not accept a feature with no failing test and no gate |
| **The Adversary** (devil's advocate + policy/Arabic guardian) | Attacks every cause; protects the Arabic promise and the release date | Where does the cause break? | Al-qawadih | Will not accept a new engine, permission or absolute claim before the first-contact gate |
| **The Naive User** (Abu Zaid, materialised through the emulator captures) | Real first-contact behaviour; hates complexity | What is in it for me, and why would I bother? | Tahqiq al-manat | Will not read. Will not wait. Will tap the biggest button |
| **The Maestro** | Silent judge; rules what survives and owns the final scope | — | — | — |

Two dynamic roles were seated for this problem because they own dimensions that can kill the plan:
**Policy Guardian** (Play data-safety, AI-content policy, store risk) and **Licence Reviewer** (the
piper-phonemize/espeak question and model/voice terms). Both were folded into the Engineer's and Adversary's
memos; their objections are recorded below.

### 9.2 Qiyas cards for the five moves that decided the release

**Card 1 — Arabic read-aloud (M1).**
- *Al-far' (target):* ship read-aloud of a cited answer in Arabic on the phone.
- *Al-asl (precedent):* PocketPal's TTS stack (four engines, 40 voices, per-voice hashes, streamed playback) —
  a real product, shipped and used; and Sirrak's own H3 voice-roundtrip spike (Piper ar_JO + Whisper round trip).
- *Al-'illa (cause):* intelligible Arabic speech requires correct short vowels; the engine is not the hard part,
  the diacritizer is (27.4% WER with hand-written harakat vs 55.5% without).
- *Tanqih al-manat (strip the noise):* 40 voices, four engines, streamed playback, English catalogue — none of
  these produced the Arabic claim; they are breadth, not cause.
- *Conditions:* a licence-clean voice + diacritizer (DER ≤5% excluding case endings), 5-listener intelligibility
  ≥4.0 with no sentence <3, RTF ≤0.35 with the LLM resident, +25 MB APK ceiling, a phone to test on.
- *Verdict:* move survives as 1.7 gated; not 1.6.

**Card 2 — Evidence surfaces (M5+M6).**
- *Al-far':* a local benchmark and a published Arabic eval.
- *Al-asl:* PocketPal's ferret-bench page (frozen config hash, Wilson intervals, public transcripts, limitations)
  and its Glicko-2 leaderboard eligibility rules; internally, Sirrak's 24-case CI eval and site generator.
- *Al-'illa:* trust is produced by a checkable method plus stated limits, not by a number; the same method
  converts an existing CI asset into a public artefact in days.
- *Tanqih:* the backend, the 13k runs, the Glicko-2 rating and the device id are the leaderboard's incidental
  parts; they are not needed for the cause.
- *Conditions:* 40 frozen items, two raters on 20%, κ ≥0.6, per-item results, limitations; benchmark fixed at
  pp512/tg128 from native counters, three runs, spread reported, emulator labelled shape-only.
- *Verdict:* survives; 1.6's spine.

**Card 3 — One claim set (M9).**
- *Al-far':* every public surface generated from the endpoint registry.
- *Al-asl:* the competitor's failure (Play "zero telemetry" vs data-safety email/purchase vs launch-time CDN
  call) and Sirrak's own success pattern (site generator 225 checks, store validator 79 checks, NOTICE drift
  test, docs/56 §8 claim table).
- *Al-'illa:* divergence between surfaces is inevitable when each is written by hand; generation plus a
  divergence test is the only durable fix.
- *Tanqih:* their data-safety form is not the cause of failure; hand-maintained copies are.
- *Conditions:* one registry; generated audit page, site, About, store answers; test fails when a declared
  endpoint has no page entry.
- *Verdict:* survives; first item of 1.6.

**Card 4 — Play closed testing (M10).**
- *Al-far':* open a Play listing and closed test in January.
- *Al-asl:* PocketPal's 1M+ installs at 3.0★ — distribution without reliability; and Sirrak's Play AAB built and
  verified but no listing.
- *Al-'illa:* distribution converts a good product into a rating; a bad first-contact experience converts
  distribution into a bad rating.
- *Tanqih:* their install count and store rank are incidental; the causal lesson is order: reliability first,
  then distribution.
- *Conditions:* AC-17 stranger pass, 30 days of phone dogfood, crash-free ≥99.5%, ANR <0.5%, M9 data-safety
  answers live, support budget ≤5 h/week, 12+ testers including Arabic-only users.
- *Verdict:* preparation in 1.6; execution only after the gate.

**Card 5 — Marketplace/accounts (M15, negative precedent).**
- *Al-far':* a two-sided persona marketplace.
- *Al-asl:* PalsHub.
- *Al-'illa* (of failure): a two-sided market needs moderation, payments, tax, IP adjudication and support, and it
  forces accounts and data collection into a privacy product.
- *Tanqih:* the "portable persona record" idea is separable and lawful; the market is not.
- *Conditions (for any future variant):* no server, signed JSON import only; no payments; no ranking.
- *Verdict:* rejected, never.

### 9.3 Deliberation — four rounds

**Round 1 — What is the real gap?**
- *Expert:* 1M+ installs at 3.0★ means the install is not the problem; retention and trust are. The two spaces
  the competitor cannot occupy are document RAG and per-app RTL, both already ours. The one emotional job we do
  not serve is read-aloud (J6). Order: first-contact proof, then voice, then evidence.
- *Engineer:* the evidence loop is first by cost: every item reads an existing counter or artefact, ≈15 days, no
  new engine, no new permission. Voice is 21–24 days plus a licence and diacritizer decision, and the app has no
  audio output path at all.
- *Adversary:* voice is the most emotional *failure* mode. A wrong pronunciation at a family table is
  remembered longer than a missing feature; the German (mis)reading of «كم» as "kilometer" is the screenshot we
  cannot survive.
- *Naive user:* «إذا لم يُجب، فالباقي لا قيمة له» — if it does not answer, the rest is worth nothing. I want one
  answer and my PDF, not 40 voices.
- *Maestro framing:* the question is not "what do they have"; it is "what makes the install worth keeping before
  we ask strangers for it". Round 1 leaves TTS's timing open.

**Round 2 — Does TTS belong in 1.6?**
- *Expert:* a platform-voice tier-1 read-aloud is ~2–3 days and gives a reason to keep the app after the first
  answer; a gated neural tier can follow. 1.6 needs one visible reason, or measurement alone will not move a
  listing.
- *Engineer:* no. There is no AudioTrack/MediaPlayer/TextToSpeech/media3 path in the tree; playback, audio focus
  and a sentence queue are new ground (4 days), the diacritizer is unbuilt (5–8 days, the only unknown), the
  voice licence is unresolved, and TTS-A cannot be judged without a phone that is not here. 21–24 days against a
  15-day release is how the date slips.
- *Adversary:* the precedent proves the platform voice is parity, not differentiation — their Arabic path is
  already the system voice. A parity feature that arrives before the reliability evidence spends trust instead of
  earning it. Also: the platform voice is not bundled, so in airplane mode it is a dead button — the exact bus
  scenario the product is for.
- *Engineer:* and the licence first: piper-phonemize links espeak-ng (GPL-3.0-or-later); docs/05 says both AARs
  are Apache-2.0. That sentence is a claim defect before it is a build problem.
- *Adversary objection (material difference):* the strategist's tier-1 is cheap only in engineering days; it
  still needs a size/download policy, a licence line and a dead-button state, and it changes the release's only
  differentiation claim from "not yet" to "parity".
- *Resolution:* TTS moves to 1.7 and opens with TTS-A. 1.6 ships no new engine, permission, asset or licence.
  The Expert's dissent is recorded: if 1.6 lands early, platform-voice read-aloud may ship in 1.6.1 *without* the
  neural voice, but not in the 1.6 scope that gates the Play decision.

**Round 3 — When does Play start?**
- *Expert:* January, in parallel; the 12-tester/14-day rule is calendar time, not founder time, and a store
  listing is the only distribution lever that reaches the primary persona.
- *Adversary:* Play multiplies support and policy surface exactly when the founder is building voice; the 3.0★
  competitor shows what happens when expectation outruns reliability; and a solo founder answering reviews cannot
  also ship 1.7.
- *Policy Guardian (via Engineer):* a data-safety declaration that disagrees with the app is their wound; M9 must
  be live before any submission, and AI-content reporting must be present.
- *Resolution:* preparation in 1.6 (M9 preflight, listing assets, tester pool of Arabic-only users); execution
  opens only after D6/D7 gates. The Expert's calendar point is honoured by starting the tester recruitment
  during 1.6.

**Round 4 — What is cut?**
- *Engineer:* cut model-selected tools (7–9 days plus T5 risk), local API (8–10), MCP (9–12), NPU (18–25),
  personas beyond a record (3), hands-free (12–16).
- *Adversary:* cut M4, M11 and M2 from 1.7 as well; keep 1.7 to voice-or-fallback plus personas and Play.
- *Expert:* accept; the drop list is the deliverable. Keep the untrusted-text fence now because RAG citations are
  already untrusted input and tools will need it.
- *Naive user:* one more request — when the model downloads, tell me how long it will take and what it will cost
  me in data. (Adopted as a first-contact fix in 1.6.)

### 9.4 Objections raised and how the Maestro ruled

| Objection (tool) | Raised against | Ruling |
|---|---|---|
| **Naqd** — their TTS exists, so why would a voice be differentiation? | M1 as differentiation | Their TTS is breadth; their Arabic is the platform voice. The differentiation is a *measured* Arabic read-aloud of a cited answer, not a voice count. M1 survives, narrowed. |
| **Farq mu'aththir** — platform voice is cheap; why not 1.6? | M1 timing | The difference that matters is the diacritizer/phone/licence chain, not playback. 1.6 stays engine-free; Expert dissent recorded for 1.6.1. |
| **Naqd al-manat** — is "zero telemetry" a claim failure or a policy failure? | M9 scope | Both; the cause is hand-written duplicate surfaces. M9 is generated from the registry, with a divergence test. |
| **Sufficiency (qiyas al-'aks)** — is 40 items enough to publish? | M6 | Not for "best Arabic"; enough for a method with limits. Publish per-item results, two raters, κ ≥0.6; no ranking of other apps. |
| **Counter-case** — their eval is credible because of scale (13k runs), which we cannot match | M5/M6 value | Scale is incidental; method and limits are causal. Local benchmark, no upload, no device id. |
| **Policy** — Play AI policy may test persona/tool outputs | M3/M4 | Personas curated only, no user-created roleplay in 1.x; tools explicit buttons only, no model-decided loop before T5. |
| **Licence** — a GPL phonemizer in an Apache app | M1 precondition | A licence decision before code, with an explicit notices/source-offer plan, or no Piper path. Not an engineering day. |
| **Naive** — "I will not read the sheet" | M5/M7 design | Numbers go on the card, not in a document: licence chip, quant, RAM fit, tok/s range, one honest sentence. |

### 9.5 Where the council disagreed (recorded, not buried)

1. **TTS timing.** Expert: 1.6 (tier 1 + gated tier 2). Engineer and Adversary: 1.7. *Maestro:* 1.7, with a
   1.6.1 allowance only if 1.6 lands early and TTS-A is not yet possible; no neural voice before TTS-A.
2. **Play timing.** Expert: start in January in parallel. Adversary: defer execution until the gate; prepare in
   1.6. *Maestro:* prepare now, open after D6+D7; the tester clock starts only when the build and the data-safety
   answers are both ready.
3. **Eval scope.** Engineer: 60 items in four buckets. Adversary: 40 items, two raters, no ranking. *Maestro:*
   40 items for the public page, 60-item automated subset in CI; publish the automated subset if human resources
   are not there, and say so in the page.
4. **Benchmark module.** Engineer: a new small module (not a settings screen). Strategist: a screen inside the
   existing surfaces. *Maestro:* new module keyed to the existing counters; no new settings door.

---

## 10. Maestro verdict — what Sirrak does with this

### 10.1 Decision in one paragraph

Sirrak takes PocketPal's **method**, not its **breadth**: a generated claim set, measured model cards, a local
benchmark with a range, a published Arabic eval with limits, and a non-destructive retry with another model —
all in a 1.6 "evidence" release that adds no engine, permission, download or licence. Arabic read-aloud — the
only feature with emotional weight and a defensible Arabic claim — is the 1.7 release, opening with the TTS-A
licence/diacritizer/intelligibility gate; if the gate fails, 1.7 ships the fallback (personas-as-records and
explicit local tools) and the voice moves to a re-scoped 1.8. Play closed testing is prepared in 1.6 and opened
only after AC-17 plus 30 days of phone dogfood plus the data-safety answers generated by M9. The marketplace,
leaderboard upload, remote rules fetch, 16-language breadth, NPU chase and a paid gate on the conversation or
voice are rejected for 1.x. Two of our own documents said the app speaks Arabic and that both TTS AARs are
Apache-2.0; both statements were corrected in the same commit as this document (see §10.6), before any voice
work starts.

### 10.2 1.6 — "the evidence release"

Target **2027-01-28** (2027-01-21 only at 35 h/week with a worked December); **14 core product days (W1–W7 in docs/58 §4)** + conditional C1–C4 + 3 gate days. No new engine, permission, endpoint, download or licence. The row days below are superseded where docs/58 differs: E5 is 1 day, E6 splits into deterministic CI (1) and a device protocol (1.5, conditional), E3 folds into the model-card range with no new module, and E9 splits into A1/A2.

| Item | What ships | Acceptance | Days |
|---|---|---|---|
| **E1. Claim single-sourcing (M9)** | Endpoint registry is the single source; audit page, site, About and Play data-safety answers generated from it; divergence test | Zero mismatches in the preflight; test fails when a declared endpoint has no page entry; AI-content reporting present | 2.5 |
| **E2. Model cards (M7)** | Licence chip with source ("declared by publisher"), quant, RAM fit, context, measured tok/s range on this phone, Arabic note only when measured | Every catalogue and HF card renders the fields; unknown licence shows "unknown" and does not auto-download | 2 |
| **E3. Local benchmark (M5)** | pp512/tg128, native counters, three runs, median + spread, cold run separate, battery temperature recorded, "measured on this phone", emulator labelled shape-only and never published | Spread ≤15%; otherwise show a range and no single-number claim; page in *:feature:models*, **no new module**; the measured range lands on the model card first (W2), the screen is conditional (C3) | 3.5 (with E2) |
| **E4. Retry with another model (M8)** | Keep the current answer and its model; retry on a chosen fitting model; on load failure restore the original and explain | Old answer never deleted; refused models filtered by fit; failure path tested | 2.5 |
| **E5. Untrusted-text fence** | Fence retrieved document text and tool output (nonce-delimited, instructions to the model to treat as data) | Fence present on RAG citations; injection cases in tests; no behavioural regression; the untrusted-source instruction already exists (*RagPrompt.kt:23-28*) | 1 |
| **E6. Arabic eval honesty (split)** | E6a: grow the **deterministic retrieval/text** suite (model-free) from 24 to ≥40 cases; publish items, n and limits. E6b (conditional/1.7): device model-output protocol, 40 frozen prompts, two raters on 20% | No regression >2%; a test proves the suite never constructs an engine; the page labels retrieval vs model output; per-item JSON stored | 1 + 1.5 conditional |
| **E7. First-contact fixes** | Notification rationale + denied path that still shows progress; pre-download line naming size, time on this connection and expected first-token speed; fit-first audit with a stranger | AC-17 evidence with a stranger; the three fixes captured on the phone | 2 |
| **E8. Reliability loop** | 30-minute session loop: no silent model unload, no lost answer, stop is a state, background-return and cold-relaunch paths captured | Loop passes on the phone; screenshots/record committed; no phantom row | 1.5 |
| **E9. TTS-A research gate** | Licence decision (espeak-ng question), diacritizer route chosen and measured DER, phone intelligibility protocol ready | A1 desk decision by **2027-01-15**; A2 phone prototype by **2027-01-29**; no shipped code in 1.6 | 2–8 conditional |

Out of 1.6: TTS, personas, tools, local API, MCP, NPU, languages, marketplace, leaderboard upload, remote rules,
any new permission or service.

### 10.3 1.7 — "read-aloud, or the fallback"

Target **2027-03-15**, set on the TTS-A2 verdict (2027-01-29); 21–24.5 days + 3 gate days. The release opens with TTS-A1 (01-15) and A2 (01-29).

| Branch | Ships | Gate |
|---|---|---|
| **Pass** | Read-aloud bound to a cited answer (foreground-only in 1.7; no media service), voice download with size/licence/dead-button states, per-answer play/stop, Arabic eval page (M6), claims/copy updates | TTS-A: licence clean; DER ≤5% excluding case endings; 5 native listeners mean ≥4.0 and no sentence <3; RTF ≤0.35 with LLM resident; first audio ≤800 ms; voice ≤30 MB, APK delta ≤25 MB |
| **Fail** | Arabic eval page (M6), personas-as-records (M3, 3 days, five curated Arabic personas), explicit local tools (M4 buttons: calculator, date/time Hijri↔Gregorian, units; 3.5 days), benchmark variance polish | TTS-A decision recorded; no unvocalized Arabic voice ever |

Out of 1.7 either way: hands-free (1.9/never), model-selected tools (after T5), local API (1.8/1.9), MCP (1.9+),
NPU (1.8+), languages, marketplace, leaderboard upload, remote rules.

### 10.4 Play decision

- **Prepare in 1.6:** listing copy from the site source, screenshots from the phone build, data-safety answers
  generated by E1, AI-content reporting, tester pool of 12+ including Arabic-only users, support window defined.
- **Frozen build:** the closed test runs the **frozen 1.6 AAB from 2027-01-26 to 02-09**; the 1.7 build is not the
  tested artefact and no production rollout precedes 1.7.
- **Open only after:** AC-17 stranger pass; 30 days of phone dogfood; crash-free ≥99.5%; ANR <0.5%; ≥20 stranger
  installs in test; tester rating ≥4.0; support <5 requests/day; M9 answers live and matching the app.
- **If the gate fails:** do not open the listing. A 3.0★ first hundred is worse than no listing.

### 10.5 Step Zero gates (binding)

| Gate | Pass threshold | On failure |
|---|---|---|
| **S0-1 First contact (AC-17)** | One unassisted stranger reaches one complete answer and one saved document in 10 minutes from the GitHub APK on a phone | 1.6 narrows to the failed path: no new surface, no benchmark polish until fixed |
| **S0-2 Arabic on English phone** | App language Arabic on an en-US phone mirrors the whole app, no reversal in mixed Arabic/Latin strings, captured screenshot set | Withdraw the "Arabic on any phone" claim; make it a defect |
| **S0-3 TTS-A** | Licence clean; DER ≤5% excl. case endings; 5 native listeners ≥4.0/no sentence <3; RTF ≤0.35 with LLM resident; first audio ≤800 ms; voice ≤30 MB / APK delta ≤25 MB; phone | No neural voice in 1.7; 1.7 fallback; diacritizer becomes research |
| **S0-4 Diacritizer delta** | ≥10 percentage-point WER improvement over raw text and ≤30% overall; common-word list including «كم» and «سهلة» passes 18/20 | No neural voice; never ship unvocalized Arabic |
| **S0-5 Benchmark variance** | Three runs, spread ≤15% | Show a range, no single number; keep the per-turn meter |
| **S0-6 Eval publishability** | 40 items, two raters on 20%, κ ≥0.6, items frozen before results | Publish the method page with the automated subset and say so; no aggregate score |
| **S0-7 Play dry run** | Every data-safety answer "no collection/no sharing", matching audit page and policy; AI-content reporting present | Do not submit |
| **S0-8 Claim-C** | Endpoint registry vs audit page vs site vs About vs Play form: 0 mismatches, all generated | No 1.6 release; this is the spine |

### 10.6 What changes in our documents (corrections required)

| Document | Change | Status |
|---|---|---|
| *PRODUCT.md:23* | "speaks Arabic on the device" → "hears Arabic dictation on the device (answer read-aloud is planned for 1.7)" | **Done 2026-12-04** |
| *PRODUCT.md:27* | "Arabic typography and voice" → "Arabic typography and (from 1.7) an Arabic voice" | **Done 2026-12-04** |
| *docs/04-product-spec.md:20-22* | "speaks Arabic", stale "Nawa" agent name → "hears Arabic dictation (answer read-aloud is planned for 1.7)", "Sirrak" | **Done 2026-12-04** |
| *docs/04:33-34* | principle 3 "Arabic voices" → "Arabic voice (from 1.7; dictation today)" | **Done 2026-12-04** |
| *docs/04:52-53* | "PocketPal … weak Arabic voice" → "no document Q&A; its curated TTS voices are English-labelled, so Arabic read-aloud falls back to the system voice" | **Done 2026-12-04** |
| *docs/05:139-146* | "Both AARs are Apache-2.0" corrected 2026-12-04; **decision 2026-12-05: GPL espeak-ng route refused**, own Apache-2.0 G2P + CC0/CC-BY voice, fallback if the clean route fails (docs/59 §4) | **Done 2026-12-05** |
| *docs/06-roadmap.md:16-17,207-217,389-390* | P4/P5 relabelled to 1.6/1.7/1.8/1.9 with the docs/58 mapping; NPU/leaderboard removed from the phase gates | **Done 2026-12-05** |
| *docs/17-customization-council.md* | Dated supersede note added: TTS-A1 2027-01-15 / A2 2027-01-29 (no GPL), 1.7 2027-03-15, personas/tools 1.8, assistant role deferred, Play production founder-gated | **Done 2026-12-05** |
| *website/content*, *store/* | Checked 2026-12-04: no "speaks Arabic" / TTS claim; site says Arabic voice dictation only, store copy names no voice | Verified; no change needed for 1.5.0 |
| *website/content* docs note | "48 documents" must become 49 if this document is published with the site; 50 with docs/58 | Before final 1.5.0 site rebuild, if published |
| *docs/04-product-spec.md* SET-3/SET-6 | GPU/NPU now OUT for 1.x; leaderboard upload REFUSED; TTS/voice rows licence-clean and gated; J6–J10, screen inventory, AGT block and open questions relabelled; six pre-existing broken inline-code guillemets fixed | **Done 2026-12-05** |
| *docs/57 §10.2–10.4* | This section corrected 2026-12-05: 14 core days, eval split, TTS A1/A2, Play frozen AAB, date 2027-01-28 | **Done 2026-12-05** |
| *docs/58-pocketpal-parity-plan.md* | Binding plan: gap ledger 7 funded / 1 conditional / 6 refused; Part 0 inputs; 1.6 W1–W7; 1.7 pass/fallback; 1.8; §13 approval amendment; **§14 council round 3** (§14.3 rulings A–F, §14.4 revised release table, §14.7 six founder questions) | **Committed 2026-12-05** |
| *docs/59-decision-record-licence-and-refusals.md* | Approved record: six wins/five parity, deliberate non-copy rationale, licence posture (GPL refused), candidate additions, open founder inputs; **§8 round-3 addendum** (licence rule as code, voice four gates, four directions, dates, commercial posture) | **Committed 2026-12-05** |
| *docs/04-product-spec.md* SET-3/SET-9/AGT-2..6 | Round 3 revised 2026-12-05: GPU 2.0 conditional / NPU refused; assistant split (share+QS 1.8, ACTION_ASSIST 1.9, role 2.0); tool platform 1.8, loop 1.9 gated by T5; image gen 2.0 spike; J9 thermal, J10/J12, out-of-scope and 10.5/10.6 aligned | **Done 2026-12-05** |
| *docs/06-roadmap.md* | Round 3 revised 2026-12-05: P6 2.0 row, 1.9 target 2027-09-15, T4/T5/T6 re-scoped (T5 1.5 d, two models), H2/NPU plan items marked superseded, device matrix and budget reflect GPU 2.0/two devices | **Done 2026-12-05** |
| *docs/17-customization-council.md* | Supersede note extended 2026-12-05: tool platform 1.8, loop 1.9 gated, assistant split 1.8/1.9/2.0, background refused, GPU 2.0/NPU refused, image 2.0 spike | **Done 2026-12-05** |
| *PRODUCT.md* | Forward plan updated 2026-12-05: 1.6/1.7/1.8/1.9/2.0, GPU 2.0 conditional/NPU refused, tool platform, assistant split, image spike, refused background autonomy | **Done 2026-12-05** |

These are documentation corrections, not 1.5.0 code changes: the release itself is frozen and its gate is
unchanged. The corrections in the first six rows landed in the same commit as this document. The roadmap,
council-doc and spec updates were completed on 2026-12-05 in the Part 0 doc-truth pass, so the 1.5.0 release
record (docs/56) still records exactly what shipped. No public surface claimed read-aloud; the site copy says
Arabic voice *dictation*, which is true.

### 10.7 Founder decisions requested (with recommendations)

1. **Approve 1.6 as the evidence release (no new emotional feature).** *Recommended: yes.* It is the only scope
   that fits 14 core days and produces the numbers 1.7 needs. If January needs a visible win, the alternative
   is 1.6 = E1+E2+E4 (7 days) with TTS pulled forward at the cost of measuring before shipping — not recommended.
2. **Approve the TTS-A split (A1 desk 2027-01-15, A2 phone 2027-01-29) and the rule that failure means no
   neural voice in 1.7.** *Recommended: yes.* A voice that misreads short vowels is worse than no voice for this brand.
3. **Accept that the Arabic voice is a licence decision before it is an engineering one** (espeak-ng GPL,
   voice-model terms, diacritizer route). *Recommended: yes; the decision belongs to the founder, with the
   engineer's licence memo as input.*
4. **Play timing:** prepare in 1.6, open closed testing only after AC-17 + 30-day dogfood + D7. *Recommended: yes;
   recruit the 12 testers (including Arabic-only users) during 1.6.*
5. **Never-gate list (binding):** chat turns, model downloads, document import/RAG/citations, dictation,
   read-aloud, network audit, offline switch, export/delete, security updates. *Recommended: adopt as a written
   rule.* Paid candidates, if ever: local API, automation/batch export, supporter cosmetics — never voice or chat.
6. **Who is the stranger for AC-17 and the second rater for the eval?** A solo founder cannot be both judge and
   subject. *Recommended: name them before 1.7 scoping; the council cannot supply evidence it does not have.*
7. **Confirm the roadmap labels** (1.6/1.7 and the 2027 dates) and retire the 1.1/1.2 phase labels that now
   collide with shipped versions (docs/17 §F.6).

**The full must-have list is docs/58 §8.1, due 2026-12-19:** a device in hand by 2026-12-15; named stranger A,
five naive testers, five blind listeners and a second rater; the espeak-ng/GPL posture; support ≤5 h/week and an
APK ceiling (+25 MB for voice); December availability; the Play account/merchant/jurisdiction facts; approval of
the 1.6/1.7 scope and dates; and the doc-truth pass. Two of these block everything: **the phone** and **the
people**.

---

## 11. Legal and sharīʿah clearance — applied

The clearance memo (*clearance-memo.md*) classified every artefact before work began; the conclusions that bind
this document:

1. **Source code:** MIT permits use, copy, modify and distribution with the copyright and permission notice. The
   project policy is stricter: **facts and ideas only**, no code reuse — so no notice obligation arises from this
   review, and none of PocketPal's source, structure, naming or expression enters Sirrak.
2. **APK:** installed and driven as a black box; no decompilation, no class extraction, no Plus bypass, no
   gated-model bypass. Running a lawfully obtained app to observe behaviour is fact-finding.
3. **Public pages:** facts (numbers, claims, policies) may be cited with attribution; short quotes are limited to
   internal analysis and never enter shipped copy or marketing. The doc 57 quotes are ≤5 lines each and internal.
4. **Assets:** no PocketPal images, icons, fonts, voices, pal content, catalogue data or marketing copy are reused.
   The captures stay in the git-ignored research directory.
5. **Trademark/brand:** "PocketPal" is used nominatively for identification only; no logo, no brand asset, no
   implied affiliation. No public comparison without legal review (clearance memo:67).
6. **Sharīʿah:** the review itself is permissible (observation of a publicly distributed product, no deception,
   no harm); the prohibited acts would be copying expression without licence, bypassing payment, or using
   someone's voice/model outside its terms — none occur here.
7. **What would change the ruling:** decompiling the APK, extracting assets, mirroring the repo, reusing the
   marketplace content, or shipping any PocketPal-derived expression. None of those is planned.

---

## 12. Evidence index and retention

| Artefact | Path | Size / count | Status |
|---|---|---|---|
| Source clone (tag v1.25.1, f83a9095) | build/research/pocketpal/repo/ | 1,321 TS/TSX in src/ | git-ignored; not redistributed |
| Universal GitHub APK | build/research/pocketpal/app-prod-release.apk | 304,898,776 B; SHA-256 265315304782B39950FAE2ACBB6D2FE0545A976DA0D08BB7C763319D0E09BD3E | git-ignored; for verification only |
| Provenance | build/research/pocketpal/apk-provenance.txt | — | records source URL, date, signer, versionCode |
| Emulator captures | build/research/pocketpal/ux/ | 56 PNG + 54 XML + index.csv | git-ignored; black-box evidence |
| Public snapshots | build/research/pocketpal/snapshots/ | 14 files + INDEX.md | git-ignored; fetch time and URL per file |
| Findings A (repo) | build/research/pocketpal/findings-repo.md | 44,664 B | task complete |
| Findings B (UX) | build/research/pocketpal/findings-ux.md | 27,808 B | task complete |
| Findings C (ecosystem) | build/research/pocketpal/findings-ecosystem.md | 42,916 B | task complete |
| Clearance memo | build/research/pocketpal/clearance-memo.md | 9,739 B | binding |
| Council memos | build/research/pocketpal/council/{strategy,engineering,adversary}.md | 23–24 KB each | inputs to §9–10 |
| Sirrak baseline | build/research/pocketpal/sirrak-baseline.md | 6,186 B | used for the comparison |

**Retention rule:** the clone, APK, captures and snapshots stay in the git-ignored research directory and are
never committed, redistributed or attached to a release. This document is the only committed artefact; it
contains facts, analysis and our own wording. Re-verify every PocketPal fact before any public use, because the
app ships roughly weekly and its public pages change.

**What this document is not:** it is not a feature-parity mandate, not a legal opinion, not a store-copy source,
and not a claim that Sirrak should become PocketPal. It is the evidence base for one scope decision, and the
scope decision is in §10.


