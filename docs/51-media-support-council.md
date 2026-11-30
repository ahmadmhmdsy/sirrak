# Sirrak — media support council and 1.4.0 decision draft

**Status:** approved by the Lead on 29 Nov 2026 (D1–D4; record in §13) · **D1 shipped in 1.4.0** on 30 Nov 2026 (§14) · **Branch:** feat/1.4.0 · **Date:** 29 Nov 2026
**Decision owner:** the Lead/founder. This file records the council evidence, the Lead's decision and the 1.4.0/1.5.0 schedule; §12 keeps the decision table as it was presented.

**One-line recommendation:** ship exactly one small media slice in 1.4.0 — an EXIF-correct full-screen image viewer in Library > Media, with the same orientation fix applied to the thumbnail — and move every new media capability (conversation-bound temporary media, attach-from-shelf, audio playback, OCR, image indexing) to a bounded 1.5.0 program. If the 1.4.0 gates slip, cut the viewer to 1.5.0; never cut the eight approved residuals.

---

## 1. The question, and what is being decided

The founder answered the 1.4.0 scope report on 29 Nov 2026 with: "also add support to media or plan/research/discuss with council for it". docs/50 §5 therefore routes media through a council rather than an untested feature grab, and says Media V1 limits stay true unless this document proves a small slice is safe.

This draft answers three separate questions that the one sentence can hide:

1. What does Media V1 actually promise today, and where does it fail to keep that promise?
2. What is the smallest honest 1.4.0 change, if any?
3. What is the next media capability worth building, and what must be decided before coding it?

The recommended 1.4.0 answer is deliberately not "more media formats" or "AI over images". It is the one change that makes an existing, shipped promise observable: **the user can finally see an image the app says it stored for viewing**. That is small enough to fit the release train; every larger media idea fails the size or evidence test for 1.4.0.

## 2. What is already shipped (the baseline the council must respect)

### 2.1 Media V1 contract

Sources: docs/32 §P5 lines 96–119; docs/31 §3.6 lines 196–204 and D10 line 303; docs/50 §5 lines 91–97.

| Kind | Shipped behaviour | Honest limit in the build | Evidence |
|---|---|---|---|
| Documents | Shelf copy plus the existing RAG index; per-item access switch; indexed text grounds chat answers. | Stored twice (shelf copy + retrieval copy); indexed text only; no in-app document reader. | docs/32 line 103; MediaLibrary.kt indexSource; MediaLibrarySection document row |
| Images | Original file kept in app-private media storage; 44 dp thumbnail decoded at a 96 px preview; per-item access switch disabled; never indexed. | View-only in name only: there is no full-screen viewer, no zoom, and the thumbnail does not apply EXIF orientation, so a camera image can show sideways. | docs/32 line 104; MediaLibrarySection.kt lines 503–532 (row), 535–568 (thumbnail), 715–726 (decoder) |
| Audio | Imported file is transcribed on the device by the existing Whisper engine; the transcript is the media item and can be indexed only when KEEP + access granted; audio never leaves the phone. | Requires a user-imported Whisper trio (encoder, decoder, tokens); no playback; import is the only way to reach the feature and the audio row opens the transcript, not a player. | docs/32 lines 105, 110; docs/24 lines 14–17; MediaLibrary.kt lines 144–158; MediaLibrarySection.kt audio row |
| Retention | KEEP versus ONCE; ONCE is never indexed; policy default applies to imports without an explicit choice. | ONCE is purged when the media library is constructed (app start), not when a conversation is deleted; there is no conversation binding. UI copy says this honestly. | docs/32 lines 107–108, 117–119; MediaPolicy ONCE state machine; MediaLibrary.kt lines 120–130 |
| Storage | filesDir/media/index.json plus files/; 50 MB import cap; 10-minute audio cap; atomic index writes; corrupt/orphan pruning. | The media shelf and chat attachments are two stores; attaching a shelf copy would duplicate bytes unless the ownership model changes. | docs/32 lines 112–119; MediaStore.kt; FileAttachmentStore.kt |

### 2.2 Chat's media surface today

The chat feature already has more media support than the Media segment suggests:

- Image attach from gallery or camera, gated by the loaded model's vision capability (ChatStore.attachImage, ChatStore.kt lines 403–420; AttachmentUi.kt image actions).
- Documents are handled as RAG grounding scope, not as per-turn attachments (ChatStore.importDocument and document scope; docs/21).
- Shared text is an attachment kind; AUDIO_TRANSCRIPT is listed but has no import action, so it appears as the unavailable line (AttachmentUi.kt lines 82–85 and 266).
- There is no "choose from the Media shelf" path in the chat attach sheet; the shelf is only reachable through Library.

So "media support" cannot mean "images in chat" without qualification: images already reach chat from the system picker or camera. What is missing is either (a) the shelf's own promise to view what it stores, or (b) reusing a shelf item in a chat with a truthful retention lifecycle.

### 2.3 The two-store reality

There are two independent local stores:

- FileAttachmentStore: files/attachments/<conversationId>/..., owned by the conversation, cascade-deleted by ChatStore.deleteConversation (ChatStore.kt lines 1037–1041; AppComposition.kt line 120).
- FileMediaStore: filesDir/media/index.json + files/, owned by the shelf; ONCE purged at construction; no conversation lifecycle hook (MediaLibrary.kt lines 120–130; docs/32 lines 117–119).

A media shelf image attached to chat would need to be copied into the attachment store (duplicate bytes) or referenced across stores (new ownership rules). Either path needs a data-ownership decision, tests for orphans, and a deletion hook. That is the main reason options C and D are not 1.4.0 material.

### 2.4 The ONCE gap is real, but its repair is not small

docs/31 line 200 promised that an upload chosen as "use it now only" is "stored only for that conversation, deleted when the conversation is deleted; never indexed". docs/31 D10 line 303 also records "conversation-scoped once-items" as the intended condition. The shipped build instead says ONCE is deleted when the app closes, and that is what the UI copy says (docs/32 lines 117–119; media_strings.xml media_once_note).

This is an honest current limit, not a lie. But it means:

- Fixing ONCE truthfully requires a conversation context at import time; the Library import path has none.
- A chat-side import path would have a conversation, but it would either write into the attachment store (not the shelf) or introduce the cross-store copy problem above.
- The deletion hook belongs where conversations are deleted (ChatStore.deleteConversation), while the media library is constructed inside LibraryPlugin; exposing it safely is a composition seam, not a one-line call.

That is a medium-sized design problem. It is worth doing, but not as an untested addition to a release that already carries eight residuals, the queue decision and the HF browser enrichment.

## 3. Method — Qiyas Council, merged mode C

### 3.1 Basis and grounding

- Method: qiyas-council, merged mode C: frame, seats, qiyas cards, adversarial objections, Maestro verdict.
- The repository was read at the files and line ranges cited below; no production code was touched.
- Current-world facts were fetched on 29 Nov 2026: Signal's disappearing-messages support page, Android's photo-picker documentation, and Google's ML Kit Text Recognition v2 documentation. The exact quotations are in §10.
- Product-behaviour precedents that are observable conventions rather than fetched documentation (messaging image viewers, voice-note playback, camera post-capture review) are labelled as analogies in the cards, not as measured facts.
- No invented numbers, competitor statistics, dates or effort estimates. Size and risk are qualitative and tied to named files and seams. The only numbers quoted are shipped constants (50 MB, 10 minutes, 2048 px, 44 dp, 96 px) and the proposed product choices marked as choices.

### 3.2 The seated roles

Core roles:

| Role | Qiyas duty | Signature question |
|---|---|---|
| The Expert (state and product integrity) | Takhrij al-manat: extract the true cause from precedents; forecast second-order effects | Why did this really work, and what breaks when it succeeds? |
| The Engineer | Al-Far': build the smallest solution with a real precedent and a stated cause | What is the precedent, and what is the cause? |
| The Devil's Advocate | Al-Qawadih: attack the cause, not the wording | Where does the cause break in Sirrak? |
| The Naive User | Tahqiq al-manat: does the cause exist in the actual end user? | What is in it for me, and why would I bother? |
| The Maestro / المايسترو | Silent judge; speaks only after the stop condition and rules what survived | — |

Dynamic roles (two seats, each owns a dimension that could kill the idea):

**Role: Privacy Guardian / حارس الخصوصية**
Mandate: privacy, offline honesty, permissions, and what the assistant can read.
Signature question: Does this add a permission, a network path, or a new assistant-readable surface?
Qiyas tool: Invalid premise and Reality check.
Red line: no cloud call, no new permission, and no image text entering RAG in 1.4.0.

**Role: Release Guardian / حارس الإصدار**
Mandate: 1.4.0 scope, release risk, and the cost of displacing approved work.
Signature question: What does this displace, and can it be cut without re-planning?
Qiyas tool: Second-order effect.
Red line: no new dependency, schema, model, or second release-critical screen in 1.4.0.

The Maestro spoke only after the stop condition in §6.4.

### 3.3 Global invariants stated by the Expert

These govern every option before any card is argued:

1. **Local only.** Media bytes are read from app-private storage; no network, no permission, no telemetry, no cloud OCR or indexing may be introduced by a media option.
2. **1.4.0 is a tightly scoped, approved-work release.** docs/50 §2–§4 already carries eight residuals, the queue hand-off and the HF browser enrichment. A 1.4.0 media slice may add at most one UI surface and must not add a dependency, schema change, model, migration or release-critical path.
3. **Image policy does not change by accident.** Images are never indexed and the access switch stays disabled in V1. A viewer may render the file; it may not make the assistant able to read it, and it may not imply OCR.
4. **ONCE stays honest.** Until conversation binding exists, ONCE remains "deleted when the app closes"; no copy may claim conversation-scoped deletion, and no hidden persistence may extend it.
5. **One copy per fact.** New flows must not casually duplicate media bytes. The existing document double-storage is a documented V1 trade-off; it is not a template for images and attachments.
6. **Emulator evidence only.** FD-16 stands: no phone performance, memory or WER claim is added by this work.

## 4. The options, ranked with evidence

Ranking is for 1.4.0, not for importance in the long run. User value, privacy/offline honesty and engineering size are all read against the invariants above.

| # | Option | User story | What exists today / exact seam | Size and risk | Privacy and offline honesty | Test or evidence strategy | What would be over-claiming |
|---|---|---|---|---|---|---|---|
| A | Full-screen, EXIF-correct image viewer (plus the same fix for the 44 dp thumbnail) | "I imported a photo. Let me tap it, see it correctly oriented, zoom, and close." | Original file is in MediaStore; MediaLibrarySection.ImageRow is not clickable; MediaThumbnail decodes only 96 px and ignores EXIF; AndroidImagePreparer already has the EXIF matrix code for vision. | Small, low: one app surface, one decoder helper, two string files; no store, schema, model or permission change. | Neutral-to-positive: local read of the user's own file; no network; no new assistant access; makes the existing "view-only" statement true. | Existing media suites unchanged; emulator journey with rotated and 12 MP images, corrupt file, BACK/close, memory/logcat; screenshots. | "Full resolution", "gallery", "share/export", "OCR", "indexed", "works with every image codec". |
| B | Inline audio playback in the transcript dialog | "I imported audio. Let me hear it next to its transcript." | Audio record and transcript exist; audio row opens TranscriptDialog; no player. | Small-to-medium: MediaPlayer lifecycle, progress, pause, back handling; no new dependency, but audio import is unreachable without a user-imported Whisper trio. | Neutral: local file, no network. | Unit-testable playback state with a fake player; emulator check only when a Whisper model is imported. | "Audio support works out of the box", "background playback", "speed control", "waveform". |
| C | Library-side "send to chat" / attach-from-shelf | "I want to use the image already in Media in this chat." | Chat has its own image picker and AttachmentStore.import; Media shelf has no conversation context; LibraryScreen has no ChatStore handle. | Medium: host bridge, conversation context, copy or link decision, duplicate bytes, typed failures; risk of orphan files. | Risk: a second copy of the same image, or a cross-store reference with unclear ownership; both weaken the "one copy per fact" invariant. | Would need lifecycle and orphan tests plus emulator evidence. | "Reuse without duplication", "temporary dies with the chat", "works from the Library". |
| D | Conversation-bound media: ONCE truly dies with its conversation; one media ownership model | "I chose Temporary for this chat; it should disappear when I delete the chat, not when the app closes." | MediaRecord has conversationId and MediaOnce has expireConversation, but no caller binds them; ChatStore.deleteConversation only calls the attachment cascade; LibraryPlugin constructs the media library internally. | Medium-to-large: ownership decision (one store vs linked vs copy), composition seam, import path with conversation context, deletion hook, startup reconciliation, migration or none. | Neutral if local and image policy is untouched; high honesty gain because it removes a shipped semantic gap. | Pure lifecycle tests, startup orphan test, attachment gate tests, emulator journey including deletion from history and restart. | "ONCE is conversation-scoped today" (false); "no duplicate bytes" unless the ownership decision says so; "images become readable" (false). |
| E | OCR for images | "Extract the Arabic text from this screenshot." | No OCR engine; ML Kit has no Arabic model in Text Recognition v2; the VIS-4 prompt shortcut exists and is explicitly not an OCR engine; SmolVLM is English-centric and misread "SIRRAK" as "SIRRAC" in the recorded test. | Large/model-bound: an Arabic-capable on-device engine, quality measurement, memory, licence and a new failure surface. | High risk if OCR text is indexed or sent to a model without explicit consent and a visible policy; the current image-never-indexed invariant would change. | Only after measured Arabic quality on an agreed sample and a privacy model; not now. | "OCR", "extracts Arabic text", "reasonable accuracy", "VIS-4 is OCR". |
| F | Image indexing, captions or semantic search | "Ask the assistant about my pictures." | Images are never indexed by design; no captioner; docs/23 records weak Arabic vision and one image per turn; no cloud allowed. | Large: vision model quality, caption/embedding pipeline, index storage, invalidation, user-visible consent and correction. | High risk: false captions become false assistant claims; indexes widen what the assistant can read; storage and privacy surfaces grow. | A research spike with measured quality, storage and consent; no release commitment. | "The assistant understands your photos", "search your images", "Arabic image search". |
| G | Audio file transcription once a Whisper model exists | "I want an audio file transcribed." | Already shipped: MediaLibrary.importAudio transcribes on device after checking availability; transcription fails with a typed reason when no model exists. | No new work for this release; the real friction is manual three-file model import and no playback. | Already local and honest; no cloud fallback. | Existing MediaLibrary test plus emulator path with an imported model; no-model path is typed. | "Ready out of the box", "no model needed". |
| H | Do nothing this release; document V1 limits | "Leave media alone until 1.5.0." | The limits are already stated in docs/32 and in the media copy. | Zero engineering, zero release risk. | Honest, but leaves the view-only promise unobservable. | None. | "Media is finished"; "images are viewable" remains false in practice. |

Ranked reading for 1.4.0: **A is the only option that is genuinely small and low-risk.** D is the most valuable next capability but needs a design decision; C is the wrong surface without D; B is low-reach because audio is gated by a manual model import; E and F are model-, quality- and privacy-bound; G is already shipped; H is safe but weaker than A.

## 5. Qiyas cards

### 5.1 Card A — full-screen viewer

Al-Far': tapping an image row opens a full-screen, EXIF-correct viewer with bounded zoom, close and system BACK; the same orientation-aware decoder replaces the thumbnail's decoder.

Al-Asl: a thumbnail is an index, not the content. Android's camera post-capture review shows the frame at full size before the user keeps it, and mainstream messaging clients show a bounded thumbnail in a list and open the item in a full-screen viewer on tap. These are observable product conventions, used here as the precedent.

Al-'Illa: content confidence is established at the viewing boundary. A thumbnail proves that a file exists; it cannot prove that it is the right image, that it is upright, or that its details are legible. EXIF orientation makes the difference visible only in a real render. The expedient (tiny preview) is not the reading surface.

Tanqih: do not copy social galleries, swipe navigation, share/export sheets, editing, cloud backup, AI search, or full-resolution inspection. Do not add a permission or a second screen for a different task.

Conditions in Sirrak: the file is local and private; decode is bounded by the existing ImageSizing policy; ExifInterface is already an app dependency (used by AndroidImagePreparer); the access switch remains disabled and no indexing path is touched. All true.

Objection (Devil's Advocate, Non-causation): "The user only needs proof of storage; the thumbnail and file name already do that." The Expert's answer: docs/32 and the media copy say "stored for viewing only", and a 44 dp crop cannot verify orientation or content; camera photos can appear sideways because the thumbnail ignores EXIF. The objection forces the slice to include the thumbnail orientation fix and a corrupt-file failure path, not just a large bitmap.

Objection (Privacy Guardian, Second-order): "A viewer invites share, export, OCR and indexing." The revised card explicitly excludes all four; the row's access switch stays off; no new permission, no network, no new assistant-readable surface.

Objection (Release Guardian, Second-order): "A ninth item in an already loaded 1.4.0." The Maestro's constraint: one app module surface, one helper, two string files, implemented after the eight residuals; cut to 1.5.0 if the file-set rule or any gate fails.

Verdict: **Survived**, as a 1.4.0 slice with a cutline.

### 5.2 Card B — audio playback

Al-Far': play/pause and progress for an audio media item inside its transcript dialog.

Al-Asl: voice notes in messaging products play inline with a progress indicator; the transcript is an accessibility and search derivative, not the same artifact.

Al-'Illa: recorded audio is verified by hearing it. A transcript can be wrong (docs/24 records the open phone WER gate and the synthetic-audio replay), so playback is the only direct check of the file itself.

Tanqih: do not copy background playback, media notifications, audio focus for background use, speed controls, waveforms, or a second player screen. In-app playback only.

Conditions in Sirrak: audio items exist only when the user has imported a Whisper trio (docs/24 lines 14–17; MediaLibrary.kt lines 151–158). A user without the trio cannot create an audio item at all, and the transcript is the reason for the import. The cause (hear before trusting) is real but the reachable population is small, and MediaPlayer lifecycle is a new source of bugs for modest value.

Objection (Devil's Advocate, Material difference): the voice-note precedent assumes audio messages are common and cheap to produce; Sirrak's audio import is a manual model-setup feature. The cause transfers only to the few users who complete that setup. The card is downgraded, not killed: it is a sensible 1.5.0 optional item after the core lifecycle work, not a 1.4.0 claim.

Verdict: **Downgraded** — backlog for 1.5.0 after W1, no 1.4.0 promise.

### 5.3 Card C — Library-side "send to chat"

Al-Far': a row action in Library > Media sends the item into the active conversation.

Al-Asl: Android's photo picker gives the app access only to the images the user selects; public photo-picker documentation states that it grants access to only selected images and videos, not the entire library. In messaging products the picker is invoked at compose time, where the conversation context exists. Attachment is a compose-time choice from a dedicated chooser.

Al-'Illa: the compose boundary is where conversation context, capability gates and copy semantics live. A library is a management surface: it can describe ownership, but it has no conversation to attach to and no send state. Moving the send action into the library inverts the boundary.

Tanqih: do not copy the system picker UI, the one-time-permission semantics, cloud media providers, or the picker's ability to select from multiple apps.

Conditions in Sirrak: not met. LibraryScreen has no ChatStore or active conversation; ChatStore has no public "attach this local file" entry point except attachImage(AttachmentSource) inside a chat; a shelf item would be copied into AttachmentStore, duplicating bytes; ONCE has no conversation binding. The existing chat picker already covers gallery and camera.

Objection (Naive User, Reality check): "But I already imported it; why pick it again?" The honest answer: the file is still in the user's gallery, and re-picking is one step; reusing the shelf copy is only better once the app can do it without duplicating bytes or lying about retention. That is a design decision, not a button.

Verdict: **Dropped** as a Library-side control. If shelf reuse survives, it must be a chat-side picker inside the D program, after the ownership decision.

### 5.4 Card D — conversation-bound media and ONCE

Al-Far': a Temporary item belongs to the conversation it was imported for, survives app restarts while that conversation exists, and is deleted with the conversation; one ownership model replaces the current two-store ambiguity for new media.

Al-Asl: Signal's disappearing messages are tied to the chat's timer; its support page states that the message "will disappear from your devices after the timer has elapsed". The lifecycle is owned by the conversation, not by the app process.

Al-'Illa': ephemeral content must be owned by the container the user names. Users understand "this chat", not "this process". A retention rule that silently changes its container on restart is indistinguishable from a bug, however honest the copy is.

Tanqih: do not copy the timer settings, receiver-side behaviour, server sync, or the idea that every message must have a timer. Sirrak's decision is made at import/attach time, not at send time; the container is a local conversation.

Conditions in Sirrak: not met for 1.4.0. A media record needs a conversationId at import; Library import has no conversation; the deletion hook is in ChatStore.deleteConversation while the media library is constructed inside LibraryPlugin; attach requires a copy-or-link decision; old V1 records have no conversation binding; a startup reconciliation is needed for records whose conversation disappeared. The work is testable and worth doing, but it is a program, not a slice.

Objection (Devil's Advocate, Invalid premise): "Just call expireConversation from deleteConversation; MediaOnce already has it." The method exists, but no record carries a conversation id because no import path sets one. Wiring the call alone would delete nothing. The objection stands.

Objection (Privacy Guardian, Non-causation): "Binding media to conversations adds more metadata and more deletion paths; does it improve privacy, or only copy?" It improves the truth of the promise and removes retained temporary bytes; but only if the ownership model prevents duplicate copies and the startup path proves no orphan. That is why the 1.5.0 plan starts with a design decision, not a patch.

Verdict: **Survived as the 1.5.0 core program**, not a 1.4.0 slice.

### 5.5 Card E — OCR

Al-Far': extract Arabic or English text from an imported image and make it readable or indexable.

Al-Asl: ML Kit Text Recognition v2 is the obvious on-device OCR path on Android; its own documentation says it "recognizes text in Chinese, Devanagari, Japanese, Korean, and Latin scripts". Arabic is not in that list.

Al-'Illa': OCR quality is script coverage first. An Arabic-first product cannot take a Latin-shaped small path and call it OCR. The fallback already in the app is a vision prompt, not an engine: docs/23 §2.6 records that VIS-4 is a prompt shortcut, and the measured run misread "SIRRAK" as "SIRRAC".

Tanqih: do not copy cloud OCR, a PDF-OCR pipeline, layout reconstruction, or the word "OCR" as a label for a prompt. Do not promise Arabic accuracy from a model that was measured as English-centric (docs/23 lines 268–273).

Conditions in Sirrak: not met. There is no Arabic-capable on-device OCR engine in the project, no measured Arabic quality gate, and any indexing of OCR text would widen the assistant's readable surface beyond the V1 image policy. The product spec already defers scanned-PDF OCR to a later milestone (docs/04 line 340; VIS-4 is explicitly a shortcut at line 150).

Verdict: **Dropped from 1.4.0 and 1.5.0**; only a research spike may re-enter it.

### 5.6 Card F — image indexing, captions or search

Al-Far': describe or index image content so the assistant can answer "what is in my pictures" or retrieve an image by meaning.

Al-Asl: platform photo libraries such as Apple Photos offer on-device search over the user's own library; this is the public precedent shape for local semantic indexing, and it is used here as an observable convention rather than a measured quality claim. The precedent is admissible only as a shape: an index built from captions or embeddings, with quality and user control.

Al-'Illa': an image index is only as good as its captions or embeddings. False captions become false assistant claims, and the index widens what the assistant can read. The quality gate and the privacy boundary come before the feature, not after it.

Tanqih: do not copy cloud indexes, face recognition, auto-tagging UI, shared albums or cross-device sync. Do not copy a search box before there is something honest to search.

Conditions in Sirrak: not met. Images are never indexed by design (docs/32 line 104); the only available vision model is English-centric and weak in Arabic (docs/23 lines 14, 268–273); there is no captioner, no embedding path for images, no invalidation strategy and no user consent model for image descriptions. A spike could measure them; a release cannot promise them.

Verdict: **Suspended-on-test** — research only, no release commitment.

### 5.7 Card G — audio file transcription

Al-Far': import an audio file and get a transcript.

Al-Asl: the feature is already in the build: MediaLibrary.importAudio checks availability, transcribes on the device, indexes only the transcript when policy allows, and reports typed failures when the model is missing (MediaLibrary.kt lines 151–158; docs/32 lines 105, 110).

Al-'Illa': the transcription pipeline works; the remaining friction is model acquisition (three files imported manually) and the absence of playback, not the absence of transcription.

Verdict: **No new work**; do not present it as a new 1.5.0 capability. The honest statement is "audio import and on-device transcription exist, gated by the user's Whisper model".

### 5.8 Card H — do nothing

Al-Far': leave media untouched in 1.4.0 and carry the V1 limits to 1.5.0.

Al-Asl: Android's monthly security patches carry fixes, not new features; feature work waits for a platform release. The precedent shape is that a fix train avoids new surface and regression risk, not Google's cadence or version numbers.

Al-'Illa': doing nothing is safe, but it leaves a shipped sentence ("stored for viewing only") without a matching surface. The cost of the viewer is one app surface with no data model change; the cost of another release cycle is a user-visible gap that the founder explicitly asked about.

Tanqih: do not copy Google's cadence, version numbers, or the assumption that 1.4.0 is a pure patch train; it is a tightly scoped minor with approved work, not a security patch. Do not use release discipline as a reason to leave a shipped promise unobservable.

Conditions in Sirrak: partially met. The fix-train precedent transfers as a warning against unrelated surface, but 1.4.0 already carries approved scope, and the viewer is a one-surface repair of an existing promise. That is why H is the fallback, not the recommendation.

Verdict: **Rejected** as the final answer; retained as the fallback if the viewer fails Step Zero or the cutline.

## 6. Transcript

### 6.1 Round 1 — the proposals

**Expert.** The invariants are on the table. Whatever survives must be local, must fit the 1.4.0 train, must not change the image policy, and must not call a prompt or a thumbnail a capability it is not. The baseline is a Media V1 shelf that stores originals, a chat that already imports images from the system picker, and two stores with different owners.

**Engineer.** Proposal A: make the image row a tap target and add a full-screen viewer in the app module. Reuse ImageSizing.sampleSize for the decode bound, copy the EXIF matrix handling from AndroidImagePreparer into a small shared decoder, use the same decoder for the 44 dp thumbnail, and show a typed failure for a corrupt file. No new dependency, no schema, no model, no permission, no network. One screen.

**Engineer.** Proposal D, for later: bind a media record to a conversation at import or attach, call an expiry hook from ChatStore.deleteConversation, and reconcile on startup. The seam likely needs a host-owned bridge passed to both ChatPlugin and LibraryPlugin. This is the honest fix for ONCE, but it needs an ownership decision first.

**Engineer.** Proposal C: a row action in Library that sends to the active conversation. It looks small, but it needs the same bridge as D, a conversation context, and a copy-or-link decision; it duplicates bytes today and cannot set conversationId.

**Engineer.** Proposal B: inline audio playback in the transcript dialog; small, but audio import is gated by the Whisper trio.

**Privacy Guardian.** Before we design any of it: A is allowed if it reads the user's own local file and adds no permission, no network and no assistant-readable surface. D is allowed only if it does not copy images into RAG and does not add an index. E and F are not allowed in this release: OCR text and image captions widen what the assistant can read, and the current image policy is deliberately narrow. I also object to any copy that says "the assistant understands your images".

**Release Guardian.** The release has eight residuals, the queue hand-off and the HF browser enrichment. A is a ninth item. I will accept it only if it touches one app surface, ships after the approved work, and has a cutline that does not re-plan anything else. B, C and D are not 1.4.0.

**Naive User.** I imported a photo and I see a tiny square. I cannot tell whether it is the right one, and if the camera rotated it I look foolish. Let me tap it, see it big, close it. I do not want a gallery, a share sheet or OCR that cannot read Arabic. And do not tell me Temporary is for the chat when it deletes when the app closes — the copy already says app close, so say that until it is true.

### 6.2 Round 1 — the attacks

**Devil's Advocate (Non-causation, against A).** The claimed cause is "the user cannot verify content". But the thumbnail plus the name plus the size already prove storage; the user's real need may be only knowing the file was imported. Building a viewer from that premise may be cosmetic. That is the fatal flaw in the first draft unless the Expert can show a failure the current UI actually produces. The Expert answers with one: an upright image can look sideways in the 96 px thumbnail because EXIF is ignored, and the row cannot be tapped at all, so "viewing" is not an action. That is a real failure, not a cosmetic one. The card survives only if it fixes the orientation and the corrupt-file path, not by adding a big bitmap.

**Devil's Advocate (Material difference, against B).** The voice-note precedent assumes a user can produce audio easily; our audio import requires a manual Whisper trio and the transcript is the point of the import. The cause exists, but not at a reachable scale. Downgrade.

**Naive User (Reality check, against A's gesture design).** "So the fix for a photo I cannot open is ... gestures? If I have to pinch and double-tap to find the way out, I will get it wrong; a viewer I cannot close is worse than the tiny square. That is the fatal flaw: you built a puzzle, not a viewer. Give me one obvious close button and BACK." The condition the Maestro must impose: visible close control and system BACK are part of the slice; gestures are additive, never the only way out.

**Devil's Advocate (Material difference, against C).** The photo-picker precedent puts attachment at compose time. A Library-side send button is a different boundary: it has no conversation, no capability gate and no send state. Copying a shelf item into the attachment store duplicates bytes; referencing it creates an ownership problem. The precedent does not transfer.

**Devil's Advocate (Invalid premise, against D's cheapness).** "MediaOnce already has expireConversation" is true but irrelevant: no record has a conversation id because no import path sets one. The wiring is not a call, it is a new import surface and an ownership model. Therefore D is not 1.4.0.

**Devil's Advocate (Invalid premise, against E).** "Android has OCR, so OCR is small" is false in this app: the readily available on-device engine does not list Arabic, and the existing prompt shortcut was measured misreading a simple English test word. Arabic OCR is a model and quality program, not a small slice.

**Privacy Guardian (Reality check, against F).** The on-device photo-search precedent exists in other products, but the cause is caption quality and user control, not the existence of a search box. Sirrak has an English-centric vision model, no captioner, no consent surface and an explicit image-never-indexed policy. The conditions fail.

**Release Guardian (Second-order, against A).** If the viewer is accepted "because it is small", the next request will be share, export, OCR and indexing. The Maestro must write the non-goals into the same decision, or the slice becomes a door.

### 6.3 Round 2 — forced revisions

**Engineer (revises A).** Accepted: the slice is the viewer plus the shared EXIF-correct decoder for the thumbnail. It shows a loading state, a typed failure for undecodable files, a visible close control, system BACK, pinch zoom within a bounded range and a double-tap fit reset. It does not share, export, edit, swipe between images, OCR or index. Decode stays bounded by the existing ImageSizing policy; the viewer never promises full-resolution inspection.

**Engineer (revises C).** Dropped as a Library control. If reuse is wanted, the only admissible shape is a chat-side picker inside D, after the ownership decision.

**Engineer (revises D).** Accepted as the 1.5.0 core: a design decision first (one store vs linked records vs copy-on-attach), then conversation binding and the deletion/reconciliation path. It is not scheduled into 1.4.0.

**Engineer (revises B).** Parked behind D: the player is only worth its lifecycle cost once conversation media is coherent; even then it is optional.

**Privacy Guardian.** A now passes. D passes only with the image policy untouched and no new index. E and F remain out; a research spike may not be described as a release feature.

**Release Guardian.** A passes with the file-set rule and the cutline. The eight residuals remain the priority order.

**Naive User.** I accept the viewer if I can close it with one tap and it is not a puzzle of gestures. Do not make me learn a gallery. And keep the Temporary copy saying app close until the chat deletion is true.

### 6.4 Round 3 — stop condition

A full round brought no new objection. The only unresolved split was whether A belongs in 1.4.0 or should wait for 1.5.0. The Release Guardian wanted it out; the Naive User wanted it in; the Expert and Engineer showed it is one surface with no data model change. The Maestro rules in §7: include it conditionally, after the approved work, with a cutline that moves it to 1.5.0 if any gate or the file-set rule fails. No other media change enters 1.4.0.

## 7. Maestro verdict

### 7.1 Verdict table

| Branch | Verdict | Al-Asl and Al-'Illa | Constraint the objections imposed |
|---|---|---|---|
| A. Full-screen EXIF-correct viewer | **Survived** — the only 1.4.0 media slice, conditional on the cutline | Thumbnail is an index, full-screen is the content; orientation can only be judged in a real render. | One app surface; no dependency, permission, schema, model or network; bounded decode; no share/export/OCR/index; after the eight residuals; cut to 1.5.0 on failure. |
| B. Inline audio playback | **Downgraded** — 1.5.0 optional backlog | Voice notes are verified by hearing; the transcript is a derivative. | Audio import is gated by a manual Whisper trio; in-app only; no background service; no 1.4.0 claim. |
| C. Library-side attach | **Dropped** | Android photo picker attaches at compose time; a library is not a composer. | No conversation context; duplicate bytes; existing chat picker; if ever added, chat-side picker only after D. |
| D. Conversation-bound media and ONCE | **Survived as the 1.5.0 core program** | Signal's disappearing messages are owned by the conversation; the user names the chat, not the process. | Ownership decision first; conversationId binding; deletion hook; startup orphan test; no image indexing; no 1.4.0 schedule. |
| E. OCR | **Dropped from releases; research spike only** | ML Kit's supported scripts omit Arabic; VIS-4 is a prompt, not an engine; SmolVLM is English-centric and misread the test word. | No Arabic-capable engine, no measured quality, and any OCR index would widen the image policy. |
| F. Image indexing/captions | **Suspended-on-test** | On-device photo search exists, but its cause is caption quality and user control, not a search box. | Images are never indexed; no captioner; weak Arabic vision; no consent/invalidation model. |
| G. Audio transcription | **No new work** | The on-device transcription pipeline already exists and is gated by the user's Whisper model. | Do not present it as a new capability; model acquisition and playback are separate. |
| H. Do nothing | **Rejected as the final answer** | Release discipline is real, but the viewer gap is small and explicitly asked about. | Retained as the fallback if Step Zero or the cutline fails. |

**Maestro's ruling on the dynamic objections.** The Privacy Guardian objected that a viewer invites share, export, OCR and indexing; the ruling is that those four are named non-goals in §7.2 and §8, the access switch stays disabled, and the slice cannot add an assistant-readable surface (acceptance criteria 5 and 6). The Release Guardian objected that A is a ninth item; the ruling is conditional inclusion after the eight residuals and the queue/HF work, with a cutline that returns A to 1.5.0 and re-plans nothing else. The Naive User objected that gesture-only controls are unusable; the ruling is a visible close control plus system BACK, with gestures additive only. These conditions are binding, not advisory.

### 7.2 The 1.4.0 slice — exactly what would be built

**Name:** Media image viewer (view-only).

**User-visible behaviour**

1. In Library > Media, the whole image row is a clickable target. Its accessibility action label is the localised "View …" string; the access switch and delete button keep their current hit targets and behaviour.
2. Tapping opens a full-screen black-backed viewer over the current screen. The stored image is decoded off the main thread and shown upright using EXIF orientation; it is fitted to the screen with letterboxing.
3. The viewer supports pinch-to-zoom up to a bounded 4x, pan while zoomed, and double-tap to return to fit. There is no swipe navigation, share, export, edit, OCR, indexing or "open in another app".
4. A visible close control and system BACK close the viewer. Closing returns to the same Library position and does not change selection or policy.
5. A corrupt or undecodable file shows a localised failure message and remains deletable from the row; it never crashes the Library and never blocks other rows.
6. The 44 dp thumbnail uses the same orientation-aware decoder, so an EXIF-rotated camera image is no longer shown sideways.
7. Nothing else changes: no media record fields, no index.json schema, no retention/policy change, no RAG/attachment change, no permission, no network, no new model.

**Code footprint (the cutline is binding)**

- app/src/main/java/app/sirrak/MediaLibrarySection.kt: clickable image row, viewer state, full-screen dialog, use of the decoder, close/back/failure handling.
- A new app-module helper, for example app/src/main/java/app/sirrak/media/MediaImageDecoder.kt: bounds decode using core/runtime ImageSizing.sampleSize, EXIF orientation matrix, bounded max dimension of 2048 px (the same constant the vision path uses), null on failure. It may share the orientation code with AndroidImagePreparer, but the vision path's behaviour must not change. If the helper exposes a pure EXIF-orientation mapping (rotation degrees and flip flags before the Matrix is applied), add one JVM test for the normal/90/180/270 and flip cases; the bitmap render remains emulator evidence.
- app/src/main/res/values/media_strings.xml (Arabic source) and app/src/main/res/values-en/media_strings.xml (English): only the strings in §9.
- No changes to MediaLibrary, MediaPolicy, MediaStore, MediaModels, MediaLibraryTest, core/runtime, feature/chat, or AppComposition. No new dependency (ExifInterface is already used in the app), no permission, no schema.

**Test and evidence strategy**

- JVM: existing media suites stay green: MediaPolicyTest, MediaStoreTest, MediaLibraryTest, MediaPcmTest, MediaTextTest. The shared ImageSizing policy is already covered by core/runtime VisionTest; the bitmap render itself is not unit-testable, so the emulator evidence is the proof for bitmap behaviour. If the pure EXIF-orientation mapping is extracted, add its JVM test as above.
- Build/quality: the full release gates in docs/50 §6, including :app:testLibreDebugUnitTest, :app:lintLibreDebug with 0 errors, and copy lint AR/EN parity for the new strings.
- Emulator-5556 journey: import a JPEG with EXIF orientation 90 (and if practical 180/270), a 12 MP image, and a deliberately corrupt .jpg; verify thumbnail orientation, full-screen orientation, pinch/double-tap, BACK/close, corrupt-file message, delete still works, and no change to filesDir/media/index.json or the record list. Record logcat with 0 FATAL and 0 ANR for app.sirrak, and record PSS before/after opening the 12 MP image.
- Screenshots of the row and the viewer; the evidence is labelled emulator-only under FD-16.

**Acceptance criteria**

1. The user can open any stored image from Library > Media in a full-screen, upright viewer and close it with a visible control and system BACK.
2. EXIF orientation is correct in both the viewer and the 44 dp thumbnail; a camera photo no longer appears sideways.
3. A 12 MP image opens without OOM or ANR on the project emulator; the decoded bitmap is bounded by the ImageSizing policy and is not the full original.
4. A corrupt image shows the localised failure message; the app does not crash and the row remains deletable.
5. The access switch is still disabled for images and no image becomes indexed or readable by the assistant.
6. No new dependency, permission, model, schema, migration or network path is introduced; the file-set rule in §7.2 is respected.
7. Existing suites, lint and copy lint are green; logcat shows 0 FATAL and 0 ANR.
8. The release text states exactly the limits in §8 and claims no phone evidence.

**Cutline and rollback**

If the implementation needs a new dependency, permission, model, schema, a second UI surface, a change outside the file set above, or fails orientation/OOM/logcat gates, the viewer is removed from 1.4.0 and becomes the first item of 1.5.0. No residual, queue or HF work is re-planned to make room. The change is UI-only, so rollback is deleting the viewer state and strings; there is no data migration and no user data to repair.

### 7.3 Step Zero — the cheapest falsification

Run on the current 1.4.0 tree before writing production code:

1. Build the current debug app and launch it on emulator-5556.
2. Import into Library > Media: an EXIF-90-rotated JPEG (create one from an existing screenshot if needed), a 12 MP image, and a corrupt .jpg.
3. Record the current state: the thumbnail is 44 dp/96 px, the row has no click action, a rotated photo is expected to show sideways because decodeThumbnail ignores EXIF (confirm on screen), and a corrupt file lists with the placeholder icon. Capture a screenshot and note the files under filesDir/media/files and the index.json entries.
4. Run the existing media tests and record that they are green before any change.

Decision table:

| Observation | Decision |
|---|---|
| The row already opens a full-screen, upright viewer (not expected) | Close the slice; record that no work is needed. |
| Viewer fits the file-set rule; orientation, corrupt-file and 12 MP gates pass | Ship it in 1.4.0 after the eight residuals and the queue/HF work. |
| Thumbnail already rotates correctly but the row is not tappable | Keep the slice to viewer only; remove the thumbnail change from the footprint. |
| A new dependency, schema, model, second screen, OOM/ANR or policy change is required | Cut the slice to 1.5.0; 1.4.0 ships with no media change and the V1 limits stand. |

No production code is to be touched before this check and the Lead's approval.

### 7.4 The 1.5.0 bounded program

Entry conditions: 1.4.0 shipped and recorded; the Lead/founder confirms media is the next 1.5.0 priority; the ownership decision below is written and approved before any code.

**Phase 0 — one-page ownership decision (blocking).** Choose exactly one model for new media:

1. **One store with conversation scope:** the shelf and the conversation attachment are the same record with different scopes; one file per item; additive migration of existing records, or a clean separation for new records only.
2. **Linked store:** the shelf item remains the owner; a conversation attachment references it; reference counting or explicit ownership rules; deletion of the last reference decides whether the file goes.
3. **Copy-on-attach:** keep two stores; KEEP items may be copied with an explicit duplicate-storage warning; ONCE items are consumed from the shelf and live only in the conversation; no "no duplicate" promise.

The decision must state: where the bytes live, who deletes them, what happens on conversation delete, what happens on app start, what happens to existing V1 records, and how images remain unreadable by the assistant. No implementation while this is unresolved.

**W1 — conversation-bound temporary media (the core).**

- User story: "I import an image from a chat and choose Temporary. It stays with this conversation while the conversation exists, and when I delete the chat it is gone. If I choose Keep, it stays in Media and survives."
- Scope: a chat-side media path with conversation context; binding of media records to conversations; deletion on conversation delete; startup reconciliation for records whose conversation is gone; typed failures for no active conversation, streaming, or no vision model (when attaching an image to chat).
- Tests: lifecycle transitions and deletion cascade as pure tests; startup reconciliation with a missing conversation; attachment gate; no duplicate bytes for the chosen model; no image indexing.
- Acceptance: deleting the conversation removes its temporary media and leaves Keep items intact; an app restart before deletion keeps the temporary item; an app restart after deletion removes it; no orphan file remains; the assistant still cannot read images; no new permission or cloud path; the existing V1 shelf and attachments still load.
- Not in scope: OCR, captions, image indexing, background sync, cloud, multi-image turns.

**W2 — optional inline audio playback, only after W1.**

- User story: "I imported an audio file; I can play and pause it beside its transcript."
- Scope: in-app play/pause and progress in the transcript dialog; no background service, no notification, no speed or waveform; only for existing audio records.
- Acceptance: play/pause/stop on dialog close; no permission; no new dependency if Android's MediaPlayer is sufficient; emulator check with an imported Whisper model; typed failure if the file is missing; no claim that audio works without a model.

**R1 — research spikes, no release promise.**

- Arabic OCR: only if an on-device Arabic-capable engine exists under the app's size, memory and licence constraints; measure quality on an agreed Arabic sample and define the privacy/consent model before any UI.
- Image indexing/captioning: only after a measured Arabic caption/embedding quality gate, a consent surface, index invalidation and storage accounting; otherwise it stays out.
- A spike report may change the plan; it may not be announced as a feature.

**Explicit non-goals for 1.5.0:** no cloud media, no new permission, no image OCR claim, no image RAG, no background media service, no Play/F-Droid work, no phone claim.

### 7.5 Continue/kill metrics

| Decision | Continue when | Kill or defer when | Checkpoint |
|---|---|---|---|
| Viewer in 1.4.0 | Step Zero reproduces the gap; the file-set rule is respected; orientation, corrupt-file, 12 MP, logcat and full gates pass. | A new dependency, schema, model, second screen, policy change or OOM/ANR appears; any gate fails. | 1.4.0 code freeze; before release build. |
| W1 conversation-bound media in 1.5.0 | The one-page ownership decision is approved; lifecycle and startup tests are pure and green; no duplicate bytes for the chosen model; image policy unchanged. | The decision cannot be made without changing the image policy or a migration that risks V1 data; the acceptance tests cannot be written before code. | Before 1.5.0 implementation starts. |
| Audio playback | W1 is shipped or explicitly de-scoped and the user/founder asks for it; MediaPlayer meets the in-app requirement without a service. | Audio import remains gated by manual Whisper setup and the backlog has no owner; the player needs background playback or a new dependency. | 1.5.0 planning checkpoint. |
| Arabic OCR | An on-device Arabic-capable engine exists under budget; measured quality clears an agreed gate; privacy model is written. | No Arabic-capable engine; unclear licence; measured quality is below the existing prompt shortcut; any cloud dependency. | After the spike report. |
| Image indexing | Caption/embedding quality, consent, storage and invalidation are all measured and accepted. | Any one is missing; the assistant would read images without explicit user control. | After the spike report. |

No calendar dates are promised here; the Lead schedules the work. The metrics are testable conditions, not estimates.

### 7.6 Risks and mitigations

| Risk | Mitigation |
|---|---|
| OOM on a large camera image in the viewer. | Decode with ImageSizing.sampleSize and the 2048 px bound; scale only when needed; recycle bitmaps on close; 12 MP emulator test with PSS; never promise full-resolution inspection. |
| EXIF orientation regressions. | One shared decoder for viewer and thumbnail; test 90/180/270 on the emulator; keep the vision preparer's behaviour unchanged. |
| Corrupt or unsupported image crashes the viewer. | Null decode shows the localised failure message; row remains; never block other rows; emulator test with a corrupt file. |
| The viewer becomes a gallery/share/OCR surface. | The non-goals in §7.2 and §8 are part of the decision; file-set rule; no share/export/edit/index code; review against the list. |
| Accessibility: a gesture-only viewer cannot be closed or used. | Visible close control with a spoken label; system BACK; content description on the row action; focus restored to the row on close; double-tap reset; no required multi-finger gesture. |
| Viewer extends ONCE lifetime. | The viewer reads the file only while open; ONCE purge remains at construction; no cache, no persisted state, no new file. |
| Release displacement. | Implement only after the eight residuals and the queue/HF work; cutline moves the viewer to 1.5.0 without re-planning anything else. |
| Copy drift between Arabic and English. | Strings in both media_strings files; copy lint parity; no new claim words; reuse existing media_state_image_only rather than inventing a claim. |
| Emulator-only evidence misread as phone evidence. | Every result labelled emulator-5556 under FD-16; release notes carry the same limit; no phone memory or performance claim. |
| The new decoder changes the vision path. | Keep AndroidImagePreparer untouched; only extract or duplicate the orientation logic; vision tests stay green. |

### 7.7 First action

The Lead reviews §12. If D1 is approved, open one implementation task for the viewer with §7.3 as Step Zero; run Step Zero on the current tree, record the screenshots and red/green evidence, then implement within the §7.2 file set. If D1 is not approved, keep Media V1 as it is in 1.4.0 and carry the viewer into the 1.5.0 program as its first item; nothing else changes in docs/50.

## 8. Explicit non-claims

This draft, and the recommended 1.4.0 slice, do **not** claim any of the following:

- that images become readable, searchable, OCR'd, indexed or described for the assistant;
- that the assistant can see the image shelf in chat;
- that ONCE is conversation-scoped in 1.4.0 (it is still deleted at app close/restart, and the copy says so);
- that media shelf items can be sent to a chat;
- that OCR of Arabic or scanned PDFs works (VIS-4 remains a prompt shortcut with measured weaknesses);
- that audio playback exists, or that audio works without a user-imported Whisper trio;
- that the viewer shows full resolution, supports every codec, or can share/export images;
- that the SHARED_TEXT, document grounding or attachment behaviour changes;
- that the two-store trade-off, the 50 MB cap or the 10-minute audio cap changes;
- that any phone, performance, memory or WER evidence exists; all device evidence remains emulator-only (FD-16);
- that 1.4.0 ships any Play/F-Droid or phone-only work.

## 9. Exact UI copy required

All new copy must be added to both files: app/src/main/res/values/media_strings.xml (Arabic source) and app/src/main/res/values-en/media_strings.xml (English). Existing strings keep their current wording; this slice does not change the ONCE copy, the image no-index note or the access labels.

| String id | Arabic | English | Where and why |
|---|---|---|---|
| media_image_open | عرض «%1$s» | View “%1$s” | Clickable image row action and accessibility label; %1$s is the display name. |
| media_image_viewer_close | إغلاق الصورة | Close image | Content description of the visible close control in the viewer. |
| media_image_viewer_loading | جارٍ فتح الصورة… | Opening the image… | Progress text while the viewer decodes the local file. |
| media_image_viewer_failed | تعذّر عرض الصورة. قد يكون الملف تالفًا أو بصيغة غير مدعومة. | The image could not be opened. The file may be damaged or in an unsupported format. | Viewer failure state; the row remains and can be deleted. |
| media_image_viewer_hint | قرّب بإصبعين للتكبير، وانقر نقرًا مزدوجًا للعودة إلى الملاءمة. | Pinch to zoom; double-tap to fit. | One-line hint in the viewer; omit this string pair if the hint is not rendered. |

Reused existing copy, no new claim: media_state_image_only (stored image, not indexed), media_delete, media_access_toggle, and the ONCE note. The viewer title is the record's display name (user data), not a new string. Do not introduce the words OCR, indexed, search, full resolution or assistant-readable in this slice.

Copy review: after implementation, run the repository copy lint and confirm Arabic/English parity; the Arabic is a source string, not a translation of an English claim.

## 10. Evidence and sources

Repository evidence read for this draft (read-only; no code changed):

- docs/50-1.4.0-scope-and-queue-decision.md lines 10–20, 22–37, 43–66, 68–97, 99–123: approved scope, queue rule, HF enrichment, media routing, gates and non-claims.
- docs/32-ux-rework-build-record.md lines 96–119: Media V1 contract and the honest limits (no conversation lifecycle, images view-only/never indexed, no OCR, double document storage).
- docs/31-ux-rework-council.md lines 196–204 and 303: the intended media flow, policy, and the survived decision with conversation-scoped once-items.
- docs/48-stale-model-card-council-and-decision-sheet.md §7.3: the open-items list that docs/50 turned into the 1.4.0 scope; media is not one of the eight residuals.
- docs/23-sirrak-m9-vision.md lines 14, 207–243, 268–273: VIS-4 is a prompt, not OCR; SmolVLM is English-centric and weak in Arabic; the OCR-style test misread SIRRAK as SIRRAC.
- docs/24-sirrak-m10-dictation.md lines 14–17: the open phone WER gate and the emulator evidence limits.
- docs/04-product-spec.md lines 145–151, 340: VIS-4 is a prompt shortcut; scanned-PDF OCR is deferred.
- app/src/main/java/app/sirrak/media/MediaModels.kt, MediaPolicy.kt, MediaStore.kt, MediaLibrary.kt, MediaLibrarySection.kt: the shelf model, ONCE purge, limits, import paths, image row, thumbnail and decoder.
- app/src/main/java/app/sirrak/MediaLibrarySection.kt lines 503–532, 535–568, 715–726: image row, 44 dp/96 px thumbnail, no EXIF, no tap action.
- app/src/main/java/app/sirrak/AndroidImagePreparer.kt lines 25–103: existing bounded decode and EXIF matrix code; ImageSizing.kt lines 51–80: the pure sizing policy and its existing tests.
- feature/chat/src/main/java/app/sirrak/feature/chat/ChatStore.kt lines 403–420, 1019–1041: image attach and conversation-delete attachment cascade; no media shelf lifecycle.
- feature/chat/src/main/java/app/sirrak/feature/chat/AttachmentUi.kt lines 82–85, 266: sheet kinds and the unavailable AUDIO_TRANSCRIPT line.
- app/src/main/java/app/sirrak/AppComposition.kt lines 117–121, 280–306: FileAttachmentStore and ChatPlugin wiring; no media-to-chat bridge.
- app/src/main/res/values/media_strings.xml and values-en/media_strings.xml: existing Arabic/English media copy and the current honest ONCE note.

Current-world sources fetched on 29 Nov 2026:

- Signal Support, "Set and manage disappearing messages": https://support.signal.org/hc/en-us/articles/360007320771-Set-and-manage-disappearing-messages — the page states that a message "will disappear from your devices after the timer has elapsed"; used for the conversation-owned lifecycle precedent.
- Android Developers, "Photo picker": https://developer.android.com/training/data-storage/shared/photopicker — the page states that the picker provides "a safe, built-in way for users to grant your app access to only selected images and videos, instead of their entire media library"; used for the compose-time chooser precedent.
- Google ML Kit, "Text recognition v2": https://developers.google.com/ml-kit/vision/text-recognition/v2 — the page states that the API "recognizes text in Chinese, Devanagari, Japanese, Korean, and Latin scripts"; Arabic is not listed; used against the "OCR is small" premise.

Product-behaviour analogies (messaging image viewers, voice-note playback, camera post-capture review) are used as observable conventions, not as fetched documentation or measured claims. No statistics, durations, percentages or competitor benchmarks are asserted in this draft.

This task ran no implementation, no Gradle build and no test suite; it is a documentation/evidence task. No production code was touched. The only file it writes is this draft, docs/51-media-support-council.md.

## 11. Qiyas quality self-check

- [x] Current-world facts were researched (fetched 29 Nov 2026) or labelled as observable analogies; no invented numbers.
- [x] Every surviving proposal has a real precedent and a stated cause; the dropped/suspended ones are marked as such.
- [x] Every role spoke and raised at least one real objection; the dynamic roles stayed in character and the Maestro ruled on their objections.
- [x] Something fell: C dropped, E dropped from releases, F suspended, B downgraded; A was revised because of the attacks.
- [x] The plan visibly evolved: A was narrowed to viewer + thumbnail orientation; C moved out of the Library; D moved to 1.5.0 with a blocking ownership decision.
- [x] The Maestro's answer is actionable: file set, Step Zero, acceptance, cutline, metrics and copy are explicit.
- [x] One language throughout: English, with exact Arabic UI strings and Arabic role/term names only where needed.
- [x] The viewer is not inflated into "media support"; the larger options are honestly deferred.

## 12. Decisions requested from the Lead

| # | Decision | Recommendation | If the answer is no |
|---|---|---|---|
| D1 | Approve the viewer as the only 1.4.0 media slice, under §7.2 and the §7.3 Step Zero. | Approve conditionally: implement after the eight residuals and the queue/HF work; cut to 1.5.0 if the file-set rule or any gate fails. | 1.4.0 ships with no media change; the viewer becomes the first 1.5.0 item; Media V1 limits stand. |
| D2 | Approve the shape of the 1.5.0 media program: a blocking one-page ownership decision, then W1 conversation-bound media; W2 audio playback optional; OCR and image indexing research-only. | Approve the shape, not a date. Do not promise W2, OCR or indexing. | Defer the whole program; keep the V1 limits and revisit after 1.4.0. |
| D3 | Keep OCR and image indexing out of 1.4.0 and out of any 1.5.0 release promise until the spike conditions in §7.4 are met. | Approve. The Arabic OCR and caption-quality evidence does not exist yet. | Require a spike with measured Arabic evidence first; do not schedule a release claim. |
| D4 | Sign off the five new string pairs in §9 and the copy rules (Arabic source, English parity, no OCR/index claims). | Approve the strings as written; the hint pair is optional if the viewer does not render a hint. | Keep the viewer without the optional hint; the other four strings are required for a usable, accessible control. |

If D1 is approved, the first action is §7.3 Step Zero, not code. If D1 is rejected, this document still records the verdict and the 1.5.0 plan for the next planning cycle.

## 13. Lead decision record (29 Nov 2026)

The founder's instruction was "also add support to media or plan/research/discuss with council for
it", and the council's only 1.4.0 candidate is the viewer. The Lead decides as follows.

| # | Decision | Outcome |
|---|---|---|
| D1 | Viewer as the only 1.4.0 media slice, under §7.2 and the §7.3 Step Zero. | **Approved conditionally.** Implemented after the eight residuals, the queue hand-off and the HF enrichment, as shared task-46. The §7.2 file set and §7.3 Step Zero are binding. The cutline in §7.2 applies: any new dependency, permission, model, schema, second UI surface, change outside the file set, or orientation/OOM/ANR/logcat failure removes the slice from 1.4.0 and moves it to the 1.5.0 program; nothing else is re-planned. |
| D2 | Shape of the 1.5.0 program (ownership decision → W1; W2 optional; R1 research only). | **Approved as a shape, not a date.** No W2, OCR or indexing promise exists because this record approves a plan. W1 starts only after 1.4.0 ships and the one-page ownership decision in §7.4 is written and approved. |
| D3 | OCR and image indexing out of 1.4.0 and out of any 1.5.0 release promise until the spike conditions are met. | **Approved.** A spike report may change the plan; it may not be announced as a feature. |
| D4 | The five string pairs in §9 and the copy rules. | **Approved as written.** The hint pair is optional if the viewer renders no hint; the other four are required for a usable, accessible control. Arabic stays the source; English must match; no OCR/index/full-resolution claim. |

**Schedule.** 1.4.0 (`versionCode 20`): the eight residuals, the queue auto-advance and the HF browser
enrichment first; then the viewer only if its gates pass before code freeze. 1.5.0: W1 first after the
ownership decision, W2 optional afterwards, R1 research only. No calendar date is promised here.

**Non-claims that survive this approval.** Media V1 limits are unchanged unless §7.2 ships: ONCE is
still purged at app start, images remain unindexed and read-only to the assistant, there is no OCR, no
audio playback, no shelf-to-chat attach and no phone evidence (FD-16).

## 14. D1 as shipped (30 Nov 2026)

The conditional D1 slice passed its gates and shipped in 1.4.0 as commit `7404c84`, inside the §7.2 file
set and with no cutline trigger.

- **Code:** `app/src/main/java/app/sirrak/MediaLibrarySection.kt` (clickable image row with the localised
  action label, full-screen black dialog, fit/1–4× pinch/pan/double-tap reset, visible close control and system
  BACK, typed loading/failure states, hint only when ready), new
  `app/src/main/java/app/sirrak/media/MediaImageDecoder.kt` (bounded decode at `VIEWER_MAX_PX = 2048`, all
  eight EXIF orientations, shared by the 44 dp thumbnail, null on failure), new
  `app/src/test/java/app/sirrak/media/MediaImageDecoderTest.kt` (4 tests), and the five §9 string pairs
  written by the copy owner. No new dependency, permission, model, schema, migration or second surface.
- **Gates:** media decoder tests 4/4 and all media suites 54/54; copy lint PASS (7 modules, 1,984 declared
  resources, 986 references); full JVM/lint/build gates and the signed-build journey are recorded in
  [docs/52](52-1.4.0-release-record.md).
- **Step Zero (before code):** on the installed signed 1.3.1 baseline, whose media files are byte-identical to
  the 1.4.0 tree (empty diff for `MediaLibrarySection.kt` and `app/src/main/java/app/sirrak/media/` versus
  `v1.3.1`): the image row was not tappable, the EXIF-6 thumbnail was sideways, the 12 MP image could only be
  listed, and the corrupt file showed a placeholder with no crash (0 FATAL/0 ANR). Evidence:
  `build/ux-audit/fix-verify/runs/1.4.0/media-step-zero/`.
- **Still true after shipping:** Media V1 limits and the §8 non-claims are unchanged. The D2 1.5.0 program
  (ownership decision, then conversation-bound media) has not started; OCR and image indexing remain research
  only; there is no phone evidence (FD-16).

