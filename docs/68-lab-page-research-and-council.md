# 68 — The Lab page: research, precedents and the Qiyas Council ruling

**Status:** research and council ruling, 2026-12-10. **No code, model or copy ships from this document.**
The decision it asks for is in §10; the first action after a go is the Step Zero spike in §7.2.
**Revision, later on 2026-12-10:** the founder accepted the recommended order but chose the Lab as a **fourth bottom
tab at launch**, with the tasks added one by one and the closely related ones combined in one step. §11 records that
decision; where §11 and §7 differ, §11 wins. The implementation plan is docs/69.
**Founder's request (2026-12-10, quoted):** "I would like to introduce the lab page that's will be the page for
any other AI like process or type or task... What I mean in this page that we can put any AI type or model type
or task that each model specify in it and not can be done in the chat, not general model. So we can put it on
that for a specific task. So we have a specific model on it and we can support it. So user can download and use
that on his phone. So he do not need to use a laptop or PC. Research the net about this idea and discuss with the
council and whether is there any other have done that so we can learn from them and inspire from them."

---

## 1. The request, restated

A phone-only user who does not own a laptop should be able to do a specific AI job — scan the text off a book
page or an image, translate a passage, later generate an image — by choosing the **job**, not a model file. The
app supplies the model that fits the job and the phone, downloads it once, shows its licence and size, and gives
the job a purpose-built screen. The page must be a home for future task types, not a one-off OCR menu.

The non-goal is equally explicit: this is not a second chat and not a general model picker. Chat already exists.
The page earns its place only where chat cannot deliver the job well: a camera/gallery pipeline with editable
text extraction, a dedicated translator with a small model, later an image generator. Each task carries the
model that the task itself specifies.

The questions this document answers: (1) has anyone done this, and what actually made it work; (2) which of the
three named tasks can Sirrak ship honestly, in what order, with which models and engines; (3) what the next
version should and should not contain.

## 2. Method and limits

The analysis uses the **Qiyas Council, merged mode** (a causal-analogy pass plus an adversarial council; the
seated roles are in §6). Facts describing the world were fetched and checked on **2026-12-10** from the sources in
§9; internal constraints come from this repository's own records (docs/04, docs/23, docs/59, docs/64, docs/66,
docs/67) and from the built artifact itself.

**What is grounded here:** software licences and file sizes from Hugging Face model cards and APIs; feature
descriptions and architecture from the public repositories; Android and ML Kit documentation; the shipped APK's
native libraries and the sherpa-onnx AAR contents; repository gates and decision records.

**What is not grounded here:** no user interviews were run; no physical phone was used (the standing decision is
emulator-only evidence); no model was benchmarked on Sirrak's own data yet — the accuracy figures quoted are the
model publishers' own, not ours, and every quality claim becomes a Step Zero test. Performance figures are
estimates until measured. Where a fact is a plan or an estimate it is marked as such, and no number is invented.

## 3. What Sirrak already has, and what is missing

**Already there and reusable.** 2.1.0 shipped a download pipeline built for exactly this problem: three user
sources (a file, a Hugging Face repository, a direct HTTPS link), validation before install, progress and
cancellation, result notifications that survive failure, and a retrofitted retry/resume that obeys Wi-Fi and
metered consent (docs/66, docs/67). The app also has a Hugging Face search with filters, a curated model
catalogue with licence and consent rows, atomic stores for speech and embedding models, and a plugin/page/slot
architecture where a feature contributes a page without the shell naming it (core/runtime Pages.kt,
Destinations.kt). The 2.1.0 record proves the download-feedback expectations that any Lab task model must meet.

**Chat already covers part of the ground, but not the job.** Chat supports image turns and an "extract visible
text" prompt shortcut, and it has a built-in translator prompt preset. docs/23 §8 is explicit that this is a
prompt, not an OCR engine, and that Arabic text extraction quality is model-bound and not promised. So the
precedents and the council must treat "chat can already do a bit of it" as a serious counter-case, not as a
marketing line to ignore.

**Engine inventory.** The signed 2.1.0 APK is 146,838,133 bytes; its native payload carries 59.5 MB of arm64
libraries (7 files) and 68.2 MB of x86_64 libraries for the emulator. Those include **libonnxruntime.so**
(21.2 MB arm64) because sherpa-onnx 2.0.1 ships ONNX Runtime for Whisper. The Java ONNX Runtime API is **not**
bundled (no ai.onnxruntime classes in the dex). That single fact changes the OCR cost estimate in §5.1: the
expensive runtime is already in the APK; only the Java/JNI binding and the models are missing.

**What is absent.** There is no task engine, no OCR pipeline, no task-model bundle format, no Lab page, and no
decision on OCR at all: docs/04 still records Arabic scanned-PDF OCR as "a 1.8 decision", docs/23 says the vision
path is not an OCR engine, docs/59 §4.4 forbids NonCommercial, NoDerivatives, ShareAlike and OpenRAIL assets for
anything Sirrak itself chooses to ship or fetch, and docs/64 §6 closed the 2.0 image-generation spike as negative
for lack of a licence-clean model path. The Lab is therefore a new product surface sitting on top of 2.1.0's
download machinery, not a rename of anything that exists.

## 4. What others have done

The direct precedent is Google's **AI Edge Gallery**. It is an Apache-2.0 Android app (25,685 GitHub stars and a
1.0.24 release on 2026-12-08 at the time of this research) that opens on a **grid of tasks** — AI Chat, Prompt
Lab, Ask Image, Audio Scribe, Decision Lab, Mobile Actions, Tiny Garden, Smart Album, Video Moment Finder, XR
Language Teacher and more — and, after a task is chosen, shows **the models compatible with that task**, with a
download button for any model not yet on the device and a "Try It" when it is. Its model allowlist carries a
**taskTypes** array per model (for example llm_chat, llm_prompt_lab, llm_ask_image), so compatibility is data,
not UI code. It downloads in the background and notifies when done, logs in to Hugging Face for gated models, and
shows per-response benchmark statistics. Its README calls itself an experimental Beta.

The causal invariant is **not** "Google built a task grid". It is: **the task is the unit of choice, and
compatibility metadata removes the user's model-selection burden.** A person knows "scan this page"; the app
knows which file, licence and device fit. The task also justifies a purpose-built screen (image picker, camera,
editable text) that chat cannot provide, and one downloaded model can serve several tasks. What must **not** be
copied: the breadth (eleven task types require a permanent maintenance team), the Beta framing, the gated-login
friction, the benchmark-nerd statistics, the XR/game demos, and the assumption that Google's distribution will
carry discovery. The Gallery's own success is not evidence that a solo Arabic app can sustain ten tiles.

**ML Kit GenAI** is the second precedent and points the same way: Google exposes task-shaped APIs — summarization,
proofreading, rewriting, image description, speech recognition, speech translation, text-to-speech, embeddings,
decisions — rather than a model API. The mechanism is the same (a task interface hides model management), but it
runs on **Gemini Nano through AICore**, which is hardware-gated to supported devices. The lesson for Sirrak is
double: task-first is the direction the platform itself is taking, and a universal, offline, Arabic-first app
cannot outsource model delivery to a device that may not have AICore. Sirrak must carry the models itself.

**RTranslator** is the third precedent, and the most instructive failure to copy. It is a dedicated, offline,
real-time translator with a 10,783-star Apache-2.0 repository and a 2.1.5 release at the time of this research
(the repository's last push was 2026-12-09). Its README
describes a 1.2 GB first-launch model download (NLLB-600M for translation and Whisper-small for speech), and it
publishes its own optimisation table: NLLB int8 with KV cache, split parts, 1.3 GB RAM and about 2 seconds per
75 tokens. Two lessons: a single task done offline at good quality has real demand, and the **weights licence is
the trap** — RTranslator's own README says NLLB is "open-source, but only for non-commercial use". Sirrak's
licence posture forbids exactly that, so NLLB (and Seamless M4T, also CC-BY-NC-4.0) is refused before any debate
about quality.

**PocketPal AI** (MIT, 10,253 stars) is the model-first counter-case: its audience wants to choose the model, and
it has grown with chat, voices and tools. It shows that task-first is not the only viable product shape, and that
a dedicated Lab must earn adoption against a simpler chat app. **Edge Agent Lab** (MIT, 9 stars) is the naming
warning: a "lab" that is a developer validation platform for tool calling did not attract an audience. If Sirrak
calls the page a lab, the page must behave like a finished product hub, not an experiment shelf.

The market gap the council found is narrow but real: the Gallery has **no document-OCR task and no text
translation task** in the feature list studied (its Audio Scribe translates audio through a multimodal model);
ML Kit text recognition **does not list Arabic** among its documented scripts; and the strongest offline
translator precedent ships NonCommercial weights. An Arabic-first, licence-clean, on-device OCR — and later a
translator — is a differentiated first task, not a "me too" tile.

## 5. Technical evidence for the three named tasks

### 5.1 OCR: the strongest candidate, and the runtime surprise

Arabic OCR is the task the founder named first and the one chat cannot honestly do. Candidate engines:

| Candidate | Licence | Size / models | Accuracy evidence | Fit |
|---|---|---|---|---|
| ML Kit Text Recognition v2 | Closed-source Google SDK | No user model download | Not applicable: the documented language table we fetched lists Latin-script languages and adds Chinese, Devanagari, Japanese and Korean; **no Arabic entry appeared** | **Not viable** for an Arabic-first OCR; would ship a task that fails the main job |
| Tesseract4Android + tessdata_fast ara | Apache-2.0 (wrapper and the tessdata LICENSE) | Wrapper AAR; ara.traineddata 1,432,056 B in tessdata_fast | No independent Arabic benchmark run here; accuracy must be measured | Fallback if the ONNX path is blocked; smallest download; likely weaker Arabic accuracy |
| PaddleOCR PP-OCRv5 (det + Arabic rec) | Apache-2.0 (repo, and both official ONNX model repos) | Official ONNX det 4,826,518 B + official ONNX Arabic rec 7,998,947 B + inference.yml 5,292 B (an optional 0.59 MB angle classifier exists) | Model card claims **81.27%** line accuracy for the Arabic recogniser; "any character wrong makes the line wrong" | **Best licence-clean candidate**: Arabic-specific, small, official ONNX, no conversion needed |
| Vision model via chat (existing) | Depends on the user's model | No new download | docs/23 §8: prompt shortcut, not OCR; weak on Arabic | Comparison baseline only; needs a multi-GB model resident |

The runtime finding is decisive. The APK already contains **libonnxruntime.so 1.28.2** from the sherpa-onnx
AAR, so the OCR pipeline would not add the 20-30 MB ONNX Runtime library. The Java binding is a separate
artifact: the Android AAR contains a **121 KB classes.jar** and a **111,648-byte arm64 libonnxruntime4j_jni.so**
(plus the x86_64 copy), while also carrying its own 28.6 MB libonnxruntime.so. The risk is not size; it is the
**duplicate native library path and the version**: the sherpa build reports symbol version VERS_1.28.2, Maven
offers 1.28.0 and 1.29.0 but not 1.28.2, and a wrong pick could break Whisper dictation — a core feature. This
is why the council refuses to build UI before the Step Zero coexistence test in §7.2.

Estimated OCR engineering: an ONNX session wrapper, PP-OCR detection (DB post-process), recognition (CTC decode
from the official character dictionary), reading-order sorting, image downscaling, camera/gallery import,
editable result and copy/share, plus tests and emulator evidence — roughly **8-12 days** after the runtime spike.
The download is about **13 MB** of models, all from the already-declared huggingface.co host, with no login. The
honest caveat is the model card's own number: line-level exact accuracy of 81% means that about one line in five
contains at least one wrong character, so the product is "scan, then edit", never "perfect copy".

### 5.2 Translation: real, but the licence-clean options trade quality for size and engineering

| Candidate | Licence | Size | Quality evidence | Engineering |
|---|---|---|---|---|
| Chat model + translator prompt (already exists) | User's model | 0 new | Best likely quality for English→Arabic; needs a 1-4 GB model resident; slower | None new, but chat already does it, so a Lab wrapper is a UX duplicate |
| Qwen3-0.6B GGUF, Q8_0 | Apache-2.0 | 639,446,688 B | Not measured; must be gated | Reuses the existing llama.cpp engine and downloader; competes with the chat model for the single model slot/reload time |
| Qwen2.5-0.5B-Instruct GGUF, q4_k_m | Apache-2.0 | 491,400,032 B | Not measured | Same as above, smaller |
| OPUS-MT ar-en / en-ar, quantized ONNX | Apache-2.0 | About 117 MB per direction (encoder 51.8 MB + decoder 58.9 MB + tokenizer 6.7 MB) | Published Tatoeba BLEU **49.4** (ar→en) and **14.0** (en→ar); en→ar is weak | Needs a SentencePiece tokenizer and seq2seq greedy decode in Kotlin: roughly 2-3 weeks and a new quality risk |
| M2M100-418M ONNX | MIT | About 632 MB quantized | Multilingual; quality not measured here | ONNX seq2seq, similar effort to OPUS; larger |
| NLLB-200-600M | CC-BY-NC-4.0 | ~1.3 GB RAM in RTranslator's optimized form | Strong, and used by RTranslator | **Refused** by docs/59 §4.4 (NonCommercial); Seamless M4T is CC-BY-NC-4.0 too |

Translation therefore has no automatic answer. The smallest licence-clean *dedicated* model is weak on the
English→Arabic direction; the smallest *good* options are NonCommercial; a small general-purpose GGUF is
licence-clean and reuses the engine but its quality is unmeasured and it competes with the chat model for the
single llama.cpp slot. The council's provisional ruling is to suspend translation on a measured comparison, not
to ship a translator that is worse than the prompt preset already in chat.

### 5.3 Audio transcription: the cheap second task

If Whisper speech models are already installed (2.1.0 supports file, Hugging Face and direct-link acquisition),
transcribing an audio file is a task chat cannot do and needs no new engine and no new model. The work is a file
picker, length/format limits, chunking if a file is longer than the engine's comfortable window, and an editable
result — roughly 3-5 days. It is the natural second task when a second task is needed to justify promotion of the
page, and it reuses the 2.1.0 acquisition rather than adding a model.

### 5.4 Image generation: still no honest shipping path

docs/59 §3.10 and docs/64 §6 closed the 2.0 spike because every model that fitted the 6 GB target was OpenRAIL
or NonCommercial. New research changes the licence fact, not the shipping fact: **SANA 600M** is Apache-2.0 and
has ONNX exports published by the community. But the official diffusers repository's file list is about 16.5 GB
in total, of which the fp16 subset alone is about **7.7 GB** (a Gemma-2 text encoder of about 5.23 GB, a 1.18 GB
SANA transformer and a 1.25 GB VAE). The desktop engine already in the plan, stable-diffusion.cpp (MIT), does
not list Sana among its supported models in the README checked. A phone task cannot ship a 7.7 GB download plus
an unsupported runtime in this release. The refusal therefore stands for now, and §7.2 gives it a revisit
condition instead of a promise.

### 5.5 What the Lab needs from the model layer either way

- A **task model manifest** (not the chat catalogue): task id, model id, format, expected total size, per-file
  SHA-256, licence and licence URL, source host, minimum RAM, and the files that make up the bundle. The
  official PaddleOCR ONNX files are public, Apache-2.0, and on huggingface.co, so no new host or endpoint is
  needed; app.json's model_download endpoint purpose will be extended to say "task model you choose" and the
  claims/store copy regenerated.
- A **multi-file download** with aggregate progress, atomic install, rollback on failure, cancellation, and the
  same result notifications/retry rules proven in 2.1.0. A partial task model must never be left behind.
- **Licence before download** for every task model, plus a visible delete action and a clear "model is X MB"
  statement. Public Apache models need no Hugging Face login (unlike the Gallery's gated Gemma flow), which is a
  usability advantage worth keeping.
- **One engine at a time discipline.** The OCR model is small and separate; an LLM-based translator would need
  the single llama.cpp model slot and must reload the chat model afterwards. That cost belongs in the translation
  design, not in OCR.
- **A surface.** The Lab needs a page and a task card, but a page with one task is not automatically a fourth
  bottom tab. The council debated exactly this in §6.

## 6. The council

### 6.1 Seated roles

| Role | Qiyas duty and mandate | Signature question |
|---|---|---|
| **The Expert** — on-device AI product architect | Takhrij al-Manat: extract what really made the precedents work; forecast second-order effects | Why did this work *there*, and what breaks in 6-24 months? |
| **The Engineer** | Al-Far': build the smallest thing that passes; no proposal without a precedent and a cause | What is the precedent, and what is the cause? |
| **The Devil's Advocate** | Al-Qawadih: attack the cause with the objection catalog | Where does the cause break? |
| **The Naive User** — Arabic-first phone user, allergic to jargon | Tahqiq al-Manat: does the cause exist in the real user, on a real phone, with a real book? | What is in it for me, and why would I bother? |
| **The Policy Guardian** (dynamic) — licences, privacy, store claims | Invalid premise and material difference; red line: no NonCommercial, NoDerivatives, ShareAlike or OpenRAIL asset Sirrak chooses; no new endpoint; no unmeasured public claim | Is this allowed, and can we prove it? |
| **The Frugal Maintainer** (dynamic) — capacity, regression, support | Second-order effect; red line: no second native runtime without a smoke gate, no task without an owner, tests and a kill condition | Who maintains this in six months, and what does it break? |

### 6.2 Global invariants (Expert)

1. The task must need a surface or a model that chat cannot provide; otherwise it is a prompt preset, not a Lab.
2. Every task model must be **licence-clean and device-fit** before any UI is drawn.
3. Quality is measured before it is claimed; the model card's number is a hypothesis, not a promise.
4. Downloads are a first-class feature: 2.1.0's start/finish/error/retry behaviour is the floor, not a bonus.
5. Breadth is a liability. One task done well beats four tiles; a tile that exists but does not work is a lie.

### 6.3 Qiyas cards for the options

**Option A — the founder's full vision now:** a Lab bottom tab with OCR, translator and audio tasks, plus an
image-generation placeholder. Asl: AI Edge Gallery's home grid. Illa: task-first discovery and per-task
compatibility remove model-selection burden. Tanqih: Google's distribution, eleven-task breadth, Beta framing.
Conditions: a maintenance team, a curated per-task allowlist, a generic task scaffold, several working engines.

**Option B — Lab page plus OCR first:** a page (reached from the Library and later from the chat photo flow),
one OCR task, curated 13 MB Apache-2.0 PaddleOCR models, 2.1.0 download feedback reused; translation and audio
gated; image generation absent. Asl: the Gallery's task-to-model mechanism, reduced to its smallest working
slice; RTranslator's proof that one task can carry a product. Illa: one real task with a dedicated UI and a
licence-clean, small model delivers the founder's job today and creates the contract future tasks plug into.
Tanqih: the Gallery's breadth and Beta culture; RTranslator's NonCommercial weights. Conditions: OCR accuracy
gate passes, the ORT coexistence test passes, the download pipeline meets 2.1.0's bar.

**Option C — no page, only chat buttons:** add "scan text" and "translate" actions to the chat composer, reusing
the vision model and prompt presets. Asl: the existing prompt shortcuts and translator preset. Illa: zero new
surface, zero new engine, fastest path to "a button exists". Tanqih: a page and task models are not needed for a
one-shot text prompt. Conditions: the user has a capable vision model resident; accuracy and file handling are
accepted as model-bound.

**Option D — a curated task-model hub with OCR later:** build the manifest and download machinery now, ship the
page with no tasks and add tasks as they pass. Asl: the model-manager half of the Gallery. Illa: compatibility
metadata is the reusable core. Tanqih: an empty page is a promise, not a product. Conditions: a first task exists
at the same time; otherwise the page must not ship.

### 6.4 Transcript

**Round 1 — the full-vision proposal is attacked.**

**Engineer:** I propose Option A. It is the founder's actual ask, the Gallery proves the mechanism, and 2.1.0
already gives us three-source download feedback. Ship one tab, three task cards and the image-generation slot for
later. Precedent: Gallery. Cause: task-first plus compatibility filtering.

**Devil's Advocate:** Three cards means three products, three engines, three model families, three support
stories and three chances to fail the release gates. Your precedent is Google, whose distribution is the
incidental part you stripped out. And the word "later" is doing enormous work in that sentence: your image slot
is a promise the licence record forbids (docs/59, docs/64). This is not a task lab; it is a roadmap poster.

**Naive User:** I have a photo of a page. I want the text. I do not know what a "PP-OCRv5" is, I do not want to
choose between three files, and if one line in five is wrong I will retype it anyway. Why is the app asking me to
visit a lab? A lab sounds like something unfinished. And translation: my phone's keyboard already translates;
Google Translate works offline; why download 600 MB?

**Policy Guardian:** Your translation slide has a hole. NLLB and Seamless are the quality leaders and both are
NonCommercial; docs/59 §4.4 forbids them for anything Sirrak chooses. The image tile is worse: SANA is Apache-2.0
on paper, but the fp16 weights are about 7.7 GB and your engine does not support it; "Apache licence" does not
make it shippable. And a page that advertises a task before the model is proven is an unmeasured public claim.

**Frugal Maintainer:** The OCR plan needs a second native runtime path in the same APK that already ships
llama.cpp, LiteRT-LM, sherpa-onnx and ONNX Runtime for Whisper. If the duplicate libonnxruntime.so picks the
wrong copy, dictation breaks — the most-used non-chat feature. I will not accept an OCR UI before a smoke test
proves Whisper still works with the Java binding present. And who owns Arabic OCR accuracy after launch? A model
card number is not a support plan.

**Engineer (revision 1):** Then I drop Option A. I propose Option B: Lab page, OCR only, no bottom tab yet;
entry from the Library, with a chat photo shortcut after OCR proves itself. Translation moves to a measured
comparison and a later release; image generation is absent; audio transcription is the second-task candidate
because it reuses Whisper and needs no new engine.

**Round 2 — the revised plan is attacked on its own ground.**

**Devil's Advocate:** Your single-task page is still a shelf. If OCR fails its gate, you have a page with one
broken promise and no reason to exist. And why a page at all instead of Option C's chat button? The user's path
is already a photo in chat.

**Naive User:** Agreed — put a "read the text" button where my photo is. But the result has to be editable, not a
chat answer I copy from a bubble. And I need the camera, not just the gallery.

**Engineer (revision 2):** The page is not a shelf if its first task is real. OCR needs a task surface — image or
camera, processing state, editable multi-line result with copy/share, model status and delete. A chat bubble
cannot give that. After OCR ships, the chat photo sheet gets a "scan text" shortcut that deep-links into the same
task with the selected image. The page is the durable home; the shortcut is the discoverable door. If the accuracy
gate fails, the Lab does not ship at all — Option C remains the fallback, not the plan.

**Policy Guardian:** Then make the copy obey the gate. No "coming soon" tiles, no image generation mention, no
accuracy percentage in the UI; each card shows its model size, licence and a one-line limit. Camera permission is
requested only when the user chooses the camera. Images never leave the device and are never stored after the
task. And the download host must stay huggingface.co — no new endpoint, no new claim count.

**Frugal Maintainer:** And the download must not be a second pipeline. Reuse 2.1.0's service, notifications and
retry; a task bundle is several files, but the user must still see one job with one result. If a file fails, the
partial install is deleted and the error names the reason. That is the acceptance test I will sign.

**Round 3 — translation is separated from OCR, and the kill conditions are written.**

**Engineer:** For translation I propose a separate gate, not a UI promise. Three candidates: a small Apache GGUF
model through the existing llama.cpp engine (Qwen3-0.6B Q8 is 639 MB and needs no new engine; Qwen2.5-0.5B q4 is
491 MB), the small OPUS-MT ONNX pair (about 117 MB per direction, but en→ar is weak and needs a tokenizer),
and the existing chat model as the quality baseline. If a dedicated model does not match the chat baseline, we
ship nothing — chat's translator preset already exists, so the Lab should not make translation worse.

**Policy Guardian:** Mark the licensing outcome now: NLLB and Seamless are refused; OPUS-MT and the Qwen GGUFs
are allowed; PaddleOCR and ONNX Runtime are allowed; SANA is allowed by licence but blocked by size and runtime.
Put those in the record so a future session does not relitigate them from memory.

**Naive User:** Fine, but do not put a translator card in the Lab until it actually works. I would rather see an
empty space than a button that gives me worse Arabic than the chat.

**Expert:** The debate has changed the plan in three concrete ways. Option A fell. The bottom tab fell for now —
a one-task tab is a structural promise to users and a permanent slot cost, while a page under Library is a door
that can grow into a tab when a second task ships. And the pretense of "image generation later" fell: it is not
scheduled until a runtime and a model fit exist. What survived is the smallest honest slice: a real page, one
real task, a measured quality gate, and a download path that inherits 2.1.0's honesty.

**Devil's Advocate:** One last attack: define promotion and death. Otherwise the page lingers as an unfinished
shelf forever. Promotion to a bottom tab needs two shipped tasks and a founder acceptance run; death means the
OCR gate fails and the page does not ship, with Option C's chat shortcut as the fallback.

**Frugal Maintainer:** And a kill date for the translation gate, not an open-ended research budget.

### 6.5 What fell, what survived

Dropped: the three-task Lab tab now; an image-generation tile or placeholder; "coming soon" cards; a Hugging
Face model picker inside the Lab; the NLLB/Seamless translation route. Downgraded: bundling OCR models in the APK
(download first; bundling only as a measured fallback); translation via a small GGUF (suspended on quality, not
cancelled). Survived: the Lab page as a Library entry, the OCR-first slice, curated official PaddleOCR models,
the 2.1.0 download contract, the chat photo shortcut after OCR ships, and audio transcription as the second-task
candidate.

## 7. The Maestro's ruling

### 7.1 Verdict table

| Branch | Verdict | Asl | Illa transferred | Objection constraint |
|---|---|---|---|---|
| Lab page as a task surface | **Survived** | AI Edge Gallery home grid; RTranslator one-task product | Task, not model, is the unit of choice; compatibility metadata removes model choice | No "coming soon"; each task must be complete; page not a tab yet |
| OCR via PaddleOCR + ONNX | **Survived on test** | Gallery's Ask Image task; RTranslator's small-model offline work | Dedicated small model + dedicated surface beats chat prompting | E1 runtime coexistence; E2 accuracy gate; else no Lab |
| Audio-file transcription | **Survived as second task** | Dictation already ships Whisper; docs/66 acquisition | Reuse the installed speech model; no new engine | Length/format limits; no new download requirement |
| Full three-task tab now | **Dropped** | — | — | Scope, licence and maintenance objections |
| Translation with a dedicated model in 2.2 | **Suspended on test** | RTranslator shows demand; Gallery shows task framing | Dedicated task framing can help, but quality/weights decide | E3 must match chat baseline; NLLB/Seamless refused |
| Translation via existing chat model in Lab | **Dropped for now** | Chat's translator preset already exists | — | It is a prompt preset, not a Lab task |
| Image generation now | **Dropped** | SANA 600M is Apache-2.0 but ~7.7 GB fp16 and no Sana support in stable-diffusion.cpp's list | Licence alone is not a shipping path | Revisit only if §7.2 condition is met |
| Fourth bottom tab at launch | **Dropped** | Gallery's tab bar works because it has many tasks | The tab is a promise of breadth | Promote only after two tasks ship and pass founder testing |
| Curated model marketplace in Lab | **Dropped for v1** | Gallery's model list | Compatibility matters, but breadth is the maintenance trap | One curated model per task; HF advanced later |
| Bundling OCR models in the APK | **Downgraded** | — | — | Download first; bundle only if download UX fails in founder test |

### 7.2 Step Zero: the falsification tests

No UI is built before these results exist. They are cheap, measurable, and each has a kill branch.

**E1 — ONNX Runtime coexistence (1-2 days).** Add the ONNX Runtime Java binding at the version family already
inside the APK, resolve the duplicate libonnxruntime.so by the narrowest packaging rule, build the libre release,
and run the existing dictation smoke plus one tiny ONNX inference on emulator-5558. Decision: **if Whisper
dictation breaks or the merge cannot be made deterministic, stop** — try the fallback Tesseract4Android path for
one day; if Arabic accuracy there is unacceptable, OCR is not shippable in this version and the Lab does not
ship. No half-integration.

**E2 — Arabic OCR accuracy and speed (2-3 days).** A 40-line sample set with ground truth: a printed Arabic book
page, a phone-style photo with glare and page curvature, a screenshot with mixed Arabic/English and digits.
Measure CER, WER (after normalising diacritics, tatweel and presentation forms) and line-exact accuracy, plus
latency and peak memory on the emulator. Decision: ship OCR only if **printed-line CER ≤ 6%** and **photo-line
CER ≤ 15%**, with no systematic RTL/bidi corruption; 81% line exact on the publisher's test set is a hypothesis,
not a pass. If it fails, do not ship a task that makes users retype; record the numbers and revisit only with a
different model.

**E3 — translation quality (3-4 days).** 60 sentences (20 MSA, 20 Iraqi, 20 English) translated both directions
by: the existing chat model (baseline, if installed), Qwen3-0.6B Q8, Qwen2.5-0.5B q4, and OPUS-MT ONNX (if the
tokenizer spike is cheap). Score chrF/COMET plus a blind 1-5 human rating on 20 items. Decision: a dedicated
translator ships only if it is within roughly 3 COMET points of the chat baseline and at least 80% of its
sentences are rated usable; otherwise translation stays out of the Lab and the existing chat preset remains the
answer. Kill date: the end of the release cycle in which E3 runs.

**E4 — download and budget (1-2 days, parallel).** A bundle download through the 2.1.0 pipeline: start, finish,
failure, retry, cancel, metered refusal, offline refusal, partial-install cleanup, licence display, and one
result notification. Measure APK delta (target **≤ 10 MB**), peak RSS for OCR (target **≤ 250 MB**), and delete
behaviour. If the APK delta cannot be kept under the target, revisit the binding strategy before any OCR UI.

### 7.3 The solution: what 2.2.0 should contain if the gates pass

**Product surface.** A Lab page (page id "library.lab"), opened from a highlighted row at the top of the Library,
and after OCR ships, from the chat photo sheet's "scan text" action, which passes the selected image into the
same task. It is not a fourth bottom tab yet. The page shows exactly one real task card — no "coming soon", no
disabled future tiles — with three states: model absent (download button, size, licence), downloading (progress,
cancel, the same result notifications as 2.1.0), and ready. A footer line says, honestly, that a new task is added
only after it passes the app's tests; it names no future task.

**OCR task.** Choose an image from the picker or take a photo; the app downloads the ~13 MB model bundle once
(detection, Arabic recognition, dictionary), runs detection then recognition locally, and shows an editable
multi-line result with copy and share. Limits are stated in the task: one image at a time, no PDF yet, no
guarantee of perfect text; the result is "scan, then edit". Camera permission is requested only when the camera
is chosen; the image never leaves the device and is not stored after the task.

**Architecture.** A pure-JVM "core:lab" contract and manifest parser (task id, model files, sizes, SHA-256,
licence and URL, minimum RAM, source host), a "feature:lab" Compose page and task shell, an "engine:ocr" ONNX
pipeline (detection/DB post-process, recognition/CTC decode, reading order), and a Lab plugin in the app that
contributes the page and the model installer. The installer is a multi-file bundle on top of 2.1.0's download
service: aggregate progress, per-file checksum, atomic directory swap, rollback, deletion, and the existing
notification channels and retry semantics. All model URLs point at huggingface.co; no new endpoint is added, and
the app.json model_download purpose text is extended to cover a task model, with the claims/store/site copy
regenerated.

**Licence and privacy.** Every task model is Apache-2.0 or MIT, shown with its size and licence link before the
download button exists; no Hugging Face login is needed for these public models; no NonCommercial, NoDerivatives,
ShareAlike or OpenRAIL asset is fetched as a Sirrak choice; PaddleOCR and ONNX Runtime attributions are added to
the licence surfaces and the SBOM/NOTICE pipeline if the binding changes the shipped dependency list; no
telemetry, no new host, no image upload.

**Evidence and gates.** JVM tests for manifest validation, bundle planning, checksum/atomic install,
OCR post-processing and CTC decoding with recorded fixtures; emulator evidence for the model download states, the
four failure paths, offline and metered refusals, three OCR sample images, the editable result and deletion;
a fresh UI baseline with the new page; the full release-check gate set; and a docs/69-style Step Zero report that
records E1-E4 numbers and honest limits (no phone performance claims).

**Timeline (estimates, not promises).** Step Zero 4-6 working days; implementation 8-12 days; evidence, docs,
store/site copy and gates 4-5 days; total roughly 3 weeks to a 2.2.0 release after the founder's go. Translation
and audio-file transcription are 2.3 candidates: audio first (it reuses Whisper), translation only after E3.

### 7.4 Continue / kill metrics and dates

No telemetry exists, so the metrics are local and honest: the founder's acceptance run (scan a real book page
twice; if he retypes less than half the lines, the task is useful), the E2 CER numbers, the E1 dictation smoke,
and the download/notification acceptance test. Continue if all gates pass and the founder reports the task is
usable; kill OCR if E2 fails or if E1 breaks dictation; kill translation if E3 cannot match the chat baseline;
keep image generation out of every release until its revisit condition is met. Decision dates: E1/E2 within 5
working days, E3 within 8, 2.2.0 ship or abandon within 4 weeks of the go.

### 7.5 Risks and mitigations

| Risk | Why it survives the debate | Mitigation |
|---|---|---|
| Duplicate ONNX Runtime breaks speech | The AAR and the sherpa AAR both ship libonnxruntime.so, versions differ | E1 gate; packaging rule; fallback Tesseract; no UI before proof |
| Arabic OCR quality disappoints | Publisher line accuracy 81%; photos are harder | E2 CER gate; editable result; honest copy; no perfection claim; kill branch |
| Scope creep returns | Founder's vision is a multi-task lab; precedents are broad | One task, one page, no placeholders; promotion requires two tasks; explicit dropped list |
| Licence trap | The best translator models are NonCommercial | Policy Guardian recorded refusals; only Apache/MIT task models; licence shown before download |
| Translation consumes the model slot | A second LLM fights the chat model for RAM and reload time | OCR first (separate runtime); translation gated on E3 and a reload design |
| APK growth | Native runtimes already large; duplicate libs | E4 ≤10 MB target; measure after first integration; no duplicate libs |
| "Lab" reads as unfinished | Edge Agent Lab, Gallery Beta framing | Name stays founder-chosen, but copy describes real tools; no future-task claims; each card is complete |
| Empty page if OCR fails | Single-task page has no fallback content | Page ships only with a passing task; else Option C (chat scan shortcut) applies |
| User cannot find it | A Library page is less visible than a tab | Library row + chat photo shortcut after OCR; promote to tab when second task ships |

### 7.6 First action

Run E1 and E2 before writing UI: add the ONNX Runtime binding, prove dictation still works, then measure the
PaddleOCR Arabic pipeline on the 40-line sample set on emulator-5558. Report the numbers in a short Step Zero
record. If both pass, implement the 2.2.0 slice in §7.3. If either fails, the Lab does not ship in 2.2.0 and the
chat scan shortcut (Option C) is the fallback.

## 8. What this document does not claim

It does not claim that Arabic OCR will be accurate enough to ship; it does not claim that a translation model
will pass quality; it does not claim image generation is scheduled or possible on the target device; it does not
claim any phone performance, memory or battery result; it does not add a network feature or endpoint; and it
does not alter the 2.1.0 claims or the docs/59 refusal record. Those are Step Zero's job.

## 9. Sources (fetched 2026-12-10 unless stated)

1. Google AI Edge Gallery repository, licence and feature list — https://github.com/google-ai-edge/gallery
2. Gallery wiki, Overview — https://github.com/google-ai-edge/gallery/wiki/1.-Overview
3. Gallery wiki, Navigating the App — https://github.com/google-ai-edge/gallery/wiki/3.-Navigating-the-App
4. Gallery wiki, Model Management — https://github.com/google-ai-edge/gallery/wiki/5.-Model-Management
5. Gallery model allowlist with taskTypes — https://github.com/google-ai-edge/gallery/blob/main/model_allowlist.json
6. Gallery README (features, Beta status, Play/App Store/macOS) — https://github.com/google-ai-edge/gallery/blob/main/README.md
7. ML Kit GenAI overview (Gemini Nano via AICore, task APIs) — https://developers.google.com/ml-kit/genai
8. ML Kit Text Recognition v2 supported languages — https://developers.google.com/ml-kit/vision/text-recognition/v2/languages
9. RTranslator repository and README (NLLB NonCommercial, 1.2 GB download, optimisation table) — https://github.com/niedev/RTranslator
10. RTranslator releases — https://github.com/niedev/RTranslator/releases
11. PocketPal AI — https://github.com/a-ghorbani/pocketpal-ai
12. Edge Agent Lab — https://github.com/monday8am/edgelab
13. PaddleOCR repository (Apache-2.0, 100+ languages) — https://github.com/PaddlePaddle/PaddleOCR
14. Arabic PP-OCRv5 mobile recogniser card (81.27% line accuracy) — https://huggingface.co/PaddlePaddle/arabic_PP-OCRv5_mobile_rec
15. Arabic PP-OCRv5 ONNX model (7,998,947 B) — https://huggingface.co/PaddlePaddle/arabic_PP-OCRv5_mobile_rec_onnx
16. PP-OCRv5 mobile detection ONNX (4,826,518 B) — https://huggingface.co/PaddlePaddle/PP-OCRv5_mobile_det_onnx
17. PP-OCRv5 mobile detection (Paddle format 2,377,917 B) — https://huggingface.co/PaddlePaddle/PP-OCRv5_mobile_det
18. Tesseract4Android (Apache-2.0) — https://github.com/adaptech-cz/Tesseract4Android
19. tessdata_fast Arabic data (1,432,056 B) and Apache-2.0 LICENSE — https://github.com/tesseract-ocr/tessdata_fast
20. OPUS-MT ar→en card (Apache-2.0, Tatoeba BLEU 49.4) — https://huggingface.co/Helsinki-NLP/opus-mt-ar-en
21. OPUS-MT en→ar card (Apache-2.0, Tatoeba BLEU 14.0) — https://huggingface.co/Helsinki-NLP/opus-mt-en-ar
22. OPUS-MT ONNX quantised file sizes — https://huggingface.co/Xenova/opus-mt-ar-en/tree/main/onnx
23. Qwen3-0.6B GGUF (Apache-2.0, 639,446,688 B) — https://huggingface.co/Qwen/Qwen3-0.6B-GGUF
24. Qwen2.5-0.5B-Instruct GGUF (Apache-2.0, 491,400,032 B q4_k_m) — https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF
25. M2M100-418M (MIT) — https://huggingface.co/facebook/m2m100_418M
26. NLLB-200-distilled-600M (CC-BY-NC-4.0) — https://huggingface.co/facebook/nllb-200-distilled-600M
27. Seamless M4T v2 large (CC-BY-NC-4.0) — https://huggingface.co/facebook/seamless-m4t-v2-large
28. SANA 600M 1024px diffusers (Apache-2.0; file list totals ~16.5 GB, fp16 subset ~7.7 GB) — https://huggingface.co/Efficient-Large-Model/Sana_600M_1024px_diffusers
29. stable-diffusion.cpp (MIT; supported-model list checked 2026-12-10, Sana not listed) — https://github.com/leejet/stable-diffusion.cpp
30. ONNX Runtime (MIT; Maven metadata latest 1.32.0, updated 2026-11-13) — https://onnxruntime.ai and https://repo1.maven.org/maven2/com/microsoft/onnxruntime/onnxruntime-android/
31. GitHub REST API snapshot for star counts, latest releases and licence at 2026-12-10 (Gallery 25,685; PocketPal 10,253; RTranslator 10,783; Edge Agent Lab 9; Gallery latest 1.0.24 on 2026-12-08; RTranslator latest 2.1.5) — https://docs.github.com/en/rest
32. Internal records: docs/04 (OCR is a 1.8 decision), docs/23 §8 (vision is a prompt, not OCR; Arabic quality not promised), docs/59 §3.10 and §4.4 (licence/refusal posture), docs/64 §6 (image-generation spike closed negative), docs/66 and docs/67 (2.1.0 download feedback and release record).
33. Local build inspection, 2026-12-10: signed APK native libraries; sherpa-onnx 2.0.1 AAR jni entries; ORT 1.28.0 AAR entries; Maven metadata. These are measurements of the shipped artifact, not third-party claims.

## 10. Decision request

The council recommends **Option B, OCR-first**, with the gates in §7.2 and the scope in §7.3. The founder has
three real choices: (a) approve OCR-first 2.2.0 as recommended; (b) insist on the Lab as a fourth bottom tab at
launch (adds the audio-file task to justify it and ~1 week); (c) put translation first (slower, and quality/licence
risk remains). Image generation is not a choice for this release; docs/59 and docs/64 stand. On approval, the
next artifact is the Step Zero report with E1/E2 numbers, then the 2.2.0 implementation.

## 11. Founder decision and revision (2026-12-10, later the same day)

The founder answered the §10 request: proceed with the recommended order, but the Lab is a **fourth bottom tab from
its first release**. His reasoning, in his words: he wants to expand the app, add many features and support many
model types; not all at once — one by one, starting with the task most related to what Sirrak already ships, and
combining related tasks in a single step where possible.

This section supersedes §7.1 and §7.3 where they conflict. It does not delete their reasoning: the council's
objections still govern what must be true before each task appears.

### 11.1 The ruling as amended

| Decision | Amended ruling | Condition |
|---|---|---|
| Lab placement | **Fourth bottom tab at launch** (tab id "lab", between Library and Settings) | The tab must carry at least one real, tested task; no "coming soon" tile ever |
| First release task set | **OCR and audio-file transcription together** — both extract text from media, both reuse existing assets (ONNX Runtime already in the APK; Whisper already a shipped engine) | E1, E2, E4 pass; the audio task passes its own emulator acceptance |
| OCR | PaddleOCR PP-OCRv5 det+rec, ~13 MB download, editable result | E2 CER gate (printed ≤6%, photo ≤15%) |
| Audio-file transcription | Reuses the installed Whisper speech model; no new model family; no new engine | A file ≤10 min transcribes without OOM on emulator-5556/5558; honest limits shown |
| Translation | **2.3 candidate**, after E3 measured against the chat baseline; no translator tile in 2.2.0 | NLLB/Seamless remain refused (docs/59 §4.4); OPUS-MT or a small Apache GGUF only if E3 passes |
| Image generation | **Out**, unchanged from docs/59 §3.10 and docs/64 §6 | Revisit only if a licence-clean model ≤1.5 GB working set and a supported mobile runtime exist |
| Promotion of further tasks | One at a time; a task appears only after it passes its own Step Zero; related tasks may share a release | Two tasks in 2.2.0 satisfy the "tab has real content" condition |

### 11.2 What changes in the kill rules

- **E1 fails and the Tesseract fallback is unacceptable:** OCR does not ship. The tab may still ship with the audio
  task alone if E4 and the audio acceptance pass, because a real single task is honest; the founder is told OCR
  failed and why.
- **E2 fails:** same as above — no OCR tile, audio remains, and the failure numbers go into the Step Zero record.
- **Both E1/E2 and the audio path fail:** no Lab tab in 2.2.0. The chat photo "scan text" shortcut (Option C) is the
  fallback and the tab waits for a task that passes.
- **Audit rule unchanged:** a tab is a structural promise, so it never contains a disabled or "coming soon" card.

### 11.3 Consequences for the implementation plan

The combined launch set is recorded in docs/69, which owns the milestones, the UX contract, the architecture and the
gates. Because the tab ships first, docs/69 also owns the navigation change (a new NavIcon), the UI-baseline update for
all four destinations, and the store/site copy that describes the new tasks without adding a network endpoint.

## 12. Step Zero outcome and engine amendment (2026-12-10, late)

The Step Zero gates in §7.2 were run; docs/70 owns the record. Outcome in one paragraph:

- **E2 passed, but not with the planned engine.** Profiled on an 80-line sample set (four pages: clean and
  photo-simulated, Arabic-only and Arabic mixed with digits/dates/Latin), the PaddleOCR PP-OCRv5 det + Arabic rec
  route found every line (20/20 on photo pages) but failed the printed-line CER gate: **10.8 % printed (gate ≤6 %),
  17.1 % photo (gate ≤15 %), 0/80 line-exact**, because the recogniser dropped Western digits, dates and embedded
  Latin runs and emitted visual-order text. The documented **Tesseract fallback** (§7.2 risk row, §11.2) passed with
  **printed 1.85 %, photo 7.5 %** using the 1.43 MB Apache-2.0 `tessdata_fast` Arabic model and a grey illumination
  flattening step, **1.1 % / 6.3 % / 2.6 % / 8.7 %** across the four pages.
- **Decision:** the OCR engine is **Tesseract4Android 4.9.0** (Apache-2.0, Tesseract 5.5.1 + Leptonica 1.85.0) with
  the traineddata bundled in the APK. No ONNX Runtime binding, no multi-file model download, no new network feature;
  the app stays at four endpoints. The vendored AAR, its native dependencies and the traineddata enter the licence
  registry.
- **E1 as originally written is cancelled**: there is no second ONNX runtime to coexist with, so the gate becomes an
  app-build/launch/dictation smoke plus the on-device OCR device test. E4's per-device APK target is ~8.95 MB for
  arm64-v8a (universal sideload APK about +16.9 MB); M5 decides the release APK's ABI set.
- **The device test passed on the emulator** (`TessOcrDeviceTest`, 2/2, `sirrak36`): printed CER **1.39 %** (20 lines),
  photo CER **5.79 %** (19 lines), both inside the gates and within 0.5 pp of the host numbers, so the vendored 5.5.1
  engine and the Kotlin preprocessing reproduce the prototype. Emulator timing only (6.5 s printed, 2.9 s photo,
  including first-run asset copy and page decode), not a phone measurement; docs/70 §4 owns the record.
- **The kill rules in §11.2 were not triggered**: OCR ships on the fallback, the audio task remains as planned.
- **An audio defect found while spiking the second task is in scope:** the pinned sherpa-onnx AAR truncates every
  recogniser call at 29.5 s, so the shipped Media Library path silently keeps only the first 29.5 s of longer items.
  2.2.0 must fix it with chunked transcription and a regression test (`build/research/lab/audio-task.md`, docs/70 §5).

docs/69 revision 2 carries the amended plan (module responsibilities, milestones, gates); docs/70 carries the numbers.

