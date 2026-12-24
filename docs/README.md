# Sirrak docs — product and build records

These are the public build records for Sirrak (from the `1.1.0` UX rework through the `2.10.1`
release): what was built, how it was verified, what was rejected and which limits are still open. They
are shipped in the repository because a launch claim is only worth what its evidence is worth.

| Doc | Records |
|---|---|
| [04-product-spec.md](04-product-spec.md) | product scope, surfaces, user promises |
| [05-architecture.md](05-architecture.md) | current module map (2.10.x), Cordis-shaped composition, data, native engines, gates |
| [06-roadmap.md](06-roadmap.md) | milestone history and the evidence for each gate |
| [07-test-environment-emulator.md](07-test-environment-emulator.md) | historical 18 Nov 2026 host report (kept for the record; current guide is [91](91-emulator-and-device-testing.md)) |
| [13-sirrak-frontend.md](13-sirrak-frontend.md) | M1 frontend: design system, plugins, slots, RTL |
| [14-sirrak-m2-engine.md](14-sirrak-m2-engine.md) | M2 llama.cpp engine |
| [15-sirrak-m3-persistence.md](15-sirrak-m3-persistence.md) | M3.1 persistence + restore |
| [16-sirrak-m3-chat-actions.md](16-sirrak-m3-chat-actions.md) | M3.2 copy/regenerate/new chat |
| [17-customization-council.md](17-customization-council.md) | theme packs and model-control design council |
| [18-sirrak-m4-theme-packs.md](18-sirrak-m4-theme-packs.md) | M4 five curated packs + contrast gate |
| [19-sirrak-m5-model-control.md](19-sirrak-m5-model-control.md) | M5 sampler/template/prompt layers |
| [20-sirrak-m6-chat-library.md](20-sirrak-m6-chat-library.md) | M6 conversation library, Markdown, font scale |
| [21-sirrak-m7-attachments.md](21-sirrak-m7-attachments.md) | M7 attachment seam and composer gate |
| [22-sirrak-m8-document-rag.md](22-sirrak-m8-document-rag.md) | M8 document RAG, citations, prefill fix |
| [23-sirrak-m9-vision.md](23-sirrak-m9-vision.md) | M9 on-device vision path and honest limits |
| [24-sirrak-m10-dictation.md](24-sirrak-m10-dictation.md) | M10 sherpa-onnx Whisper dictation, WER/RTF gate |
| [25-sirrak-m11-model-manager.md](25-sirrak-m11-model-manager.md) | M11 onboarding, downloads, model manager |
| [26-sirrak-p3-polish-launch.md](26-sirrak-p3-polish-launch.md) | P3 privacy, a11y, signing, SBOM, graphics, validators |
| [27-sirrak-launch-checklist.md](27-sirrak-launch-checklist.md) | ordered pre-publish checklist and honest gaps |
| [28-public-launch-council.md](28-public-launch-council.md) | this repository/site/SEO launch council and decisions |
| [29-small-models-council.md](29-small-models-council.md) | compact model tiers, supported formats, verified candidates, safetensors→GGUF conversion |
| [30-arabic-terminology.md](30-arabic-terminology.md) | Arabic terminology council, dictionary evidence, and the glossary that governs model/prompt/projector copy |
| [31-ux-rework-council.md](31-ux-rework-council.md) | first hands-on UX review: model chip, library (models/media), settings IA, Hugging Face search, download manager; Qiyas council decisions and phased plan |
| [32-ux-rework-build-record.md](32-ux-rework-build-record.md) | P1–P6 build record of the rework: four-state model chip, three-segment Library with a durable queue, six-door Settings, in-app Hugging Face probe/acquisition, Media V1 and the gates |
| [33-ux-audit-1.1.0.md](33-ux-audit-1.1.0.md) | round-2 UX audit of 1.1.0: state of the app, 31 deduplicated P0/P1 defects (8 P0) ranked, the council's ten fixes in order, and the evidence pack — with the eight area reports and the adversarial verdict in [audit-1.1.0/](audit-1.1.0/README.md) |
| [34-sirrak-oversize-model-offload.md](34-sirrak-oversize-model-offload.md) | the founder's "run a model bigger than the phone" question: what Android permits (unified RAM, mmap page cache, LMK/thermal/UFS), the offload literature and projects, a qiyas-council ruling, and a default-off experimental MVP proposal — research only, nothing shipped |
| [35-ux-audit-1.1.0-fix-plan.md](35-ux-audit-1.1.0-fix-plan.md) | the fix plan for the round-2 UX audit: streams, file ownership, three waves (8 P0 / 23 P1 / mechanical P2 batch), gates and acceptance criteria |
| [36-ux-audit-1.1.0-fix-record.md](36-ux-audit-1.1.0-fix-record.md) | the build record of the fixes: gate log, per-finding status, evidence, deferred list and the final diff accounting |
| [37-arabic-char-chat-28m.md](37-arabic-char-chat-28m.md) | running the 28M char-level Arabic chat model (custom `hourglass-char` GGUF) through a pure-Kotlin runtime with its guard: patch files, verification, speed, release steps, user guide and honest limits |
| [38-backup-integration.md](38-backup-integration.md) | the 2026-11-26 backup handoff: extracting the release signing material (keystore + properties, certificate fingerprint) and the Nawa research/evidence; what was deliberately not copied; a signed minified release build verified on the emulator; the encrypted offline keystore backup (format, hash, restore steps) and the deletion of both archives |
| [39-nawa-step-zero-research-archive.md](39-nawa-step-zero-research-archive.md) | the preserved Nawa "Step Zero" research (llama.cpp JNI, LiteRT-LM, EmbeddingGemma RAG, Piper→Whisper voice round trip, one-process assistant loop, PocketPal baseline): the measured tables, what each result decided in the product, and what was dropped — raw files in [research/nawa-step-zero/](research/nawa-step-zero/README.md) |
| [40-issue-backlog-by-tier.md](40-issue-backlog-by-tier.md) | the issue backlog after 1.1.1/G3, grouped into tiers A–E |
| [41-tier-a-solutions-council.md](41-tier-a-solutions-council.md) | Tier-A Qiyas Council ruling (Mode C) |
| [42-tier-b-solutions-council.md](42-tier-b-solutions-council.md) | Tier-B Qiyas Council ruling (Mode C) |
| [43-tier-c-solutions-council.md](43-tier-c-solutions-council.md) | Tier-C Qiyas Council ruling (Mode C); its C3-O2 import/restore shipped in 1.3.0 and C5 is still open |
| [44-tier-d-e-solutions-council.md](44-tier-d-e-solutions-council.md) | Tier-D (model/ship) and Tier-E (verification gaps) Qiyas Council ruling (Mode C) |
| [45-combined-implementation-plan.md](45-combined-implementation-plan.md) | the approved combined implementation plan, milestone matrix and progress log |
| [46-1.2.0-release-record.md](46-1.2.0-release-record.md) | 1.2.0 release record: artifact, gates, emulator journey, open items |
| [47-1.3.0-release-record.md](47-1.3.0-release-record.md) | 1.3.0 release record: artifact, gates, seven-leg emulator journey, known issues, public release mechanics |
| [48-stale-model-card-council-and-decision-sheet.md](48-stale-model-card-council-and-decision-sheet.md) | the deleted-model stale-card defect explained, the Qiyas Council ruling on its fix, the 1.3.1 plan, and the full open-items/approvals decision sheet — approved 29 Nov 2026 and shipped in 1.3.1 |
| [49-1.3.1-release-record.md](49-1.3.1-release-record.md) | 1.3.1 release record: the stale-model-card fix, Step Zero red tests, shipped artifact and gates, in-place upgrade journey, public release and the `main` merge |
| [50-1.4.0-scope-and-queue-decision.md](50-1.4.0-scope-and-queue-decision.md) | 1.4.0 scope and queue decision sheet: the approved eight residuals, the one-at-a-time queue with automatic hand-off and metered consent, the Hugging Face browser enrichment, and the conditional media slice |
| [51-media-support-council.md](51-media-support-council.md) | media support Qiyas council: what Media V1 really promises, why the EXIF-correct image viewer is the only safe 1.4.0 slice, the 1.5.0 program and the Lead's D1–D4 decision record |
| [52-1.4.0-release-record.md](52-1.4.0-release-record.md) | 1.4.0 release record: scope, Step Zero and re-checks, artifact and gates, emulator journey, publication |
| [53-ui-ux-review-council.md](53-ui-ux-review-council.md) | the UI/UX review council for 1.5.0: the founder’s three asks, the four review methods on trial, the seated roles, the tight transcript, and the Maestro’s ruling — a two-gate evidence-first review with a nine-reviewer roster |
| [54-ui-ux-review-1.5.0-plan.md](54-ui-ux-review-1.5.0-plan.md) | the 1.5.0 review plan and its completed progress log: M0–M6, the evidence matrix, the reviewer schema, pilot acceptance, stop rules |
| [55-ui-ux-review-change-brief.md](55-ui-ux-review-change-brief.md) | the 1.5.0 change brief: 9 page scorecards, the 50-cause ledger, the review-room ruling, phases and 19 acceptance criteria, the 2026-12-30 kill-date and the exact Arabic/English copy table — approved by the founder on 4 Dec 2026 |
| [56-1.5.0-release-record.md](56-1.5.0-release-record.md) | the 1.5.0 release record: scope M2–M10 and the signed copy, candidate artifacts and digests, every local gate, the AC-16 emulator journey, the still-open physical-phone gate (AC-12/AC-17), the claim table and the publication/rollback plan |
| [57-pocketpal-gap-analysis.md](57-pocketpal-gap-analysis.md) | PocketPal AI 1.25.1: competitive, capability and gap analysis |
| [58-pocketpal-parity-plan.md](58-pocketpal-parity-plan.md) | PocketPal parity-and-beat plan: gaps, solutions, parts and gates |
| [59-decision-record-licence-and-refusals.md](59-decision-record-licence-and-refusals.md) | decision record: what we beat, what we refuse to copy, and the licence posture |
| [60-emulator-only-evidence.md](60-emulator-only-evidence.md) | the emulator-only evidence decision (AC-17) |
| [61-1.7.0-release-record.md](61-1.7.0-release-record.md) | 1.7.0 release record: system-voice read-aloud and the honest fallback |
| [62-1.8.0-release-record.md](62-1.8.0-release-record.md) | 1.8.0 release record: moat repair, personas, tools, and the T5 fail that changes 1.9 |
| [63-1.9.0-release-record.md](63-1.9.0-release-record.md) | 1.9.0 release record: the measured release, backup/restore and the assistant entry |
| [64-2.0.0-platform-amendment.md](64-2.0.0-platform-amendment.md) | amendment: the 2.0 platform release under the emulator-only decision |
| [65-2.0.0-release-record.md](65-2.0.0-release-record.md) | 2.0.0 release record: the platform release under the emulator-only decision |
| [66-2.1.0-download-feedback-and-model-sources.md](66-2.1.0-download-feedback-and-model-sources.md) | 2.1.0 plan: downloads you can see, and speech/embedding models you can actually get |
| [67-2.1.0-release-record.md](67-2.1.0-release-record.md) | 2.1.0 release record: artifact, gates, emulator journey, publication |
| [68-lab-page-research-and-council.md](68-lab-page-research-and-council.md) | the Lab page: research, precedents and the Qiyas Council ruling |
| [69-lab-2.2.0-plan.md](69-lab-2.2.0-plan.md) | Lab 2.2.0 implementation plan: the fourth tab, offline OCR and audio-file transcription |
| [70-lab-2.2.0-step-zero-report.md](70-lab-2.2.0-step-zero-report.md) | Lab 2.2.0 Step Zero report: OCR engine measurement, fallback decision, audio defect |
| [71-2.2.0-release-record.md](71-2.2.0-release-record.md) | 2.2.0 release record: the Lab, offline page reading, audio-file transcription and the 29.5 s fix |
| [72-audit-2.2-council.md](72-audit-2.2-council.md) | 2.2.0 audit ruling: Qiyas Council verdict, the user-lens per phase, and the ranked 2.2.2 program |
| [audit-2.2/](audit-2.2/) | Eight 2.2.0 audit reports: journey, screens and states, interaction, accessibility, performance and motion, copy and claims, state integrity, fresh install |
| [audit-2.6/](audit-2.6/) | Four 2.6.0 audit reports: screens, interaction and state, accessibility/Arabic/RTL, copy and public claims |
| [73-2.2.1-release-record.md](73-2.2.1-release-record.md) | 2.2.1 release record: the trust patch, gate log and publication |
| [74-2.2.2-release-record.md](74-2.2.2-release-record.md) | 2.2.2 release record: the open P0 and the two first-viewport fixes, gate log and publication |
| [75-2.2.3-release-record.md](75-2.2.3-release-record.md) | 2.2.3 release record: the first-run transfer in the queue and honest install failures, gate log and publication |
| [76-2.2.4-release-record.md](76-2.2.4-release-record.md) | 2.2.4 release record: the journaled restore and the free-space refusal, gate log and publication |
| [77-2.2.5-release-record.md](77-2.2.5-release-record.md) | 2.2.5 release record: app-scoped Lab runs and persisted drafts, gate log and publication |
| [78-2.2.6-release-record.md](78-2.2.6-release-record.md) | 2.2.6 release record: offline-only owns every transfer and queue bytes match the disk, gate log and publication |
| [79-2.2.7-release-record.md](79-2.2.7-release-record.md) | 2.2.7 release record: the Lab speaks its phases and stops its own OCR run, preview and availability recovery, gate log and publication |
| [80-2.2.8-release-record.md](80-2.2.8-release-record.md) | 2.2.8 release record: busy voice rows and a failed engine load recovered in place, picker cancel made silent, download notifications landing on Library › Downloads, gate log and publication |
| [81-2.2.9-release-record.md](81-2.2.9-release-record.md) | 2.2.9 release record: IME-safe OCR editor, Lab result direction on English, off-main-thread image decode, cold-start measurement, 1.3x/2.0x text-scale baselines, release-built store screenshots, gate log and publication |
| [82-ocr-nano-host-experiment.md](82-ocr-nano-host-experiment.md) | Arabic OCR Nano host experiment: weight digests, the full detector/recogniser contract, converter fixtures, measured CER on clean and degraded pages, and the int8-vs-fp32 verdict |
| [83-safetensors-host-experiment.md](83-safetensors-host-experiment.md) | Safetensors host experiment: a pure-JVM reader, inventories of the five founder checkpoints, the name and value mapping to the shipped char GGUF, and the research-only verdict |
| [84-2.3.0-release-record.md](84-2.3.0-release-record.md) | 2.3.0 release record: ONNX Runtime support, the optional Arabic OCR Nano package with its installer and fallback, the curated 28M experimental model, the release build, the gates and the limits |
| [85-2.4.0-release-record.md](85-2.4.0-release-record.md) | 2.4.0 release record: the optional out-of-Play update check, the fifth declared endpoint, the notification that opens the release page, the device walk, the gates and the limits |
| [86-2.5.0-release-record.md](86-2.5.0-release-record.md) | 2.5.0 release record: the two Lab text tasks (Arabic tashkeel and English→Arabic translation) on the existing chat model, the model-judgement framing, the prompt and cleanup findings from the device walk, the gates and the limits |
| [87-2.6.0-release-record.md](87-2.6.0-release-record.md) | 2.6.0 release record: the licence-class and bundled-asset evidence mechanism, the 33-row registry and catalogue-id check, the four 2.6.0 audits, the internal-only gates and the deferred 2.7.0 UI work |
| [88-2.7.0-release-record.md](88-2.7.0-release-record.md) | 2.7.0 release record: the first UI/UX audit slice — composer row, two-line model chip, wrapping persona row, Updates page and persistence, Lab run ownership and single-run guard, OCR live-region phases and 200% navigation, the recaptured store/site screenshots, the gates and the remaining P2/P3 list |
| [90-isolated-engine-protocol.md](90-isolated-engine-protocol.md) | the isolated-engine protocol contract: seamless ModelHost/in-process parity, Messenger transport, request ids and file-descriptor payloads, bounded previews, hold/recovery semantics, safety limits and what is not yet verified |
| [89-whole-app-plan.md](89-whole-app-plan.md) | the whole-app plan for releases 2.7.1–2.10: what is wrong, the fixes in order, the acceptance criteria (AC-1 to AC-14), the open phone/tester gates and the decision to ship 2.9 with the in-process engine selectable |
| [2.8-arabic-eval/](2.8-arabic-eval/README.md) | AC-11 Arabic task set (36 tasks), host-side machine checks with pre-registered marks, four saved emulator runs on Qwen2.5 0.5B and the recommended 1.5B (all below mark; the wording trial reverted) and their honest limits (machine checks only, not a quality rating; AC-10 stays open) |
| [91-emulator-and-device-testing.md](91-emulator-and-device-testing.md) | current cross-platform emulator/device runbook: doctor, SDK packages, AVD geometry, model staging table per suite, screenshot gate, instrumentation commands, honest limits |
| [92-adding-a-model.md](92-adding-a-model.md) | adding a catalogue model: exact GGUF facts, catalogue row, model licence entry, bilingual card copy, tests and refusal rules |
| [93-example-plugin.md](93-example-plugin.md) | one complete copyable plugin example (Settings door + page, slot strip, AR/EN copy, wiring, tests) |
| [95-2.10.1-release-record.md](95-2.10.1-release-record.md) | 2.10.1 release record: fixes found by reviewing 2.10.0 — the Arabic OCR package installs again from a pinned revision, late model loads and imports stay in their own chat, finished answers are no longer marked incomplete, the crash pause works on Android 9/10 and names a repeated crash, Retry works while a model is paused; the gates and the open items |
| [94-2.10.0-release-record.md](94-2.10.0-release-record.md) | 2.10.0 release record: the whole-app plan (2.7.1–2.10) in one cut — honest saves and recovery, the remaining 2.6.0 audit/a11y fixes and reduced motion, Arabic task-set machine checks, the isolated-engine path for chat and the auxiliary engines (off by default), the recaptured store/site screenshots and UI baselines, the gates and the open phone/tester items |
| [review-1.5/](review-1.5/README.md) | the committed source record of the 1.5.0 review: the nine reviewer reports, the dedupe, an independent plan audit and the five-role review-room session, ruling and transcript |

## What is not published here

The private working record (research notes, clearance memo, naming/trademark work and raw session logs) stays
out of the repository on purpose: publishing evidence is useful, publishing deliberation invites stale claims.
The published records are copied from that working record; [28](28-public-launch-council.md) documents the
boundary and the sync rule.
