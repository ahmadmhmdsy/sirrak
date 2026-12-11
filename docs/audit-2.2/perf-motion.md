# Perceived performance, startup and motion — Sirrak 2.2.0

**Seat:** perf-motion-auditor (startup, streaming rhythm, Lab running states, lists/images, motion and motion accessibility)
**Audited tree:** branch `main`, 2.2.0 release commit `3de118e` (docs/71-2.2.0-release-record.md:126); versionCode 29.
**Date:** 11 Dec 2026. **This seat ran no device, no Gradle, no adb, no download.** Every timing quoted is from a committed document, named at the citation; no number below was produced by this review.

Evidence base:

- `docs/71-2.2.0-release-record.md` sections 4-5 measurement tables (emulator `emulator-5558`, debug instrumentation; upper bounds, not product promises — docs/71:84-90).
- `docs/audit-1.1.0/06-performance-motion.md` — the previous pass over this same seat at 1.1.0 (debug build, `emulator-5554`, 1.12 GB model installed). Used only as a historical baseline; the 1.5.0 pilot evidence is **not** used.
- The 2.2.0 source tree and its comments (the code marks its own prior fixes: `P0-6`, `P1-05`, `P1-19`, `C1-O1`, `C3-O1`).
- `DESIGN.md` (motion and reduced-motion truth), `docs/69` (what the Lab plan promised), `docs/27`, `docs/36`.

**There is no 2.2.0 startup or frame measurement anywhere in the repo**: grep of `docs/71` for startup/cold start/first frame returns nothing, and `docs/27`'s ordered gate has no startup, jank or animation-scale item. That absence is itself the first finding, not a claim that the app is slow.

---

## 1. How to read a finding

Each finding answers, in this order: **what the user sees**, **what the user thinks is happening** (including the worst interpretation: "broken / slow / empty / lying"), **is that good or bad**, **the smallest honest fix**. Severity: P0 blocks the user or looks broken; P1 confuses, slows or makes the app untrustworthy; P2 polish; P3 small, safe to defer. Every finding ends with a **Proposed disposition**: `fix-now`, `needs-design`, `defer`, `no-action`.

A separate statement applies to the whole report: this project is emulator-only (docs/60, docs/71:86). Nothing here claims phone, thermal, battery or real-camera behaviour.

---

## 2. Perceived-performance map

Phases in the order a user meets them. "Delay risk" is the user-visible wait or hitch, with the evidence that exists today; anything not measured says so.

| # | Phase | What the user sees | What they may think (worst reading) | Delay risk / evidence | Verdict |
|---|---|---|---|---|---|
| 1 | Tap launcher -> first frame | Android system splash: launcher icon on the window background; nothing of the app is drawn; the icon stays while the graph is built | "It is frozen. My phone is slow. The app did not open." Taps and Back are swallowed | Whole graph + disk reads run on the main thread inside `SirrakApplication.onCreate` before `setContent` (`app/src/main/java/app/sirrak/SirrakApplication.kt:14-25`, `app/src/main/java/app/sirrak/AppComposition.kt:90-104,281-304,400-402`, `app/src/main/java/app/sirrak/MainActivity.kt:23-31`). At 1.1.0 this measured 6.119-7.458 s to first frame with a 1.12 GB model, 1.63-3.11 s inside the graph build (`docs/audit-1.1.0/06-performance-motion.md:19-33`). **2.2.0 unmeasured** | Bad first impression; unproven size |
| 1b | First frame: theme surface | The correct Compose theme at 100 %; onboarding or the four-tab shell (المحادثة / المكتبة / المختبر / الإعدادات, docs/71:114) | "It finally opened" — no skeleton or jump, because the data was already built before the frame | Synchronous build is what hides all post-launch pop-in; the trade-off is phase 1 | Healthy ordering, bad cost |
| 2 | Chat on open after process death | The conversation returns fully written, scrolled to the end; interrupted last answer is marked stopped (comment `ChatStore.kt:1393-1394`) | "It remembered everything" — no empty-then-fill flash | Restore happens before the first frame (`feature/chat/src/main/java/app/sirrak/feature/chat/ChatStore.kt:431-441`, `restoreOrCreateConversation` `:1332-1350`, library init `app/src/main/java/app/sirrak/FileConversationLibrary.kt:81-83,177-199`); correct ordering, but it is part of the phase-1 cost | Good ordering, cost folded into 1 |
| 3 | Send -> first token | Assistant bubble appears immediately; a labelled stage line «جارٍ تحميل النموذج…» / «أقرأ سؤالك…» / «أبحث في مستنداتك…» / «أكتب الإجابة…», an elapsed counter «%1$d ث», live speed «≈ %1$s رمز/ث» and an estimate «بقي ≈ %1$d ث» | "It is working, and here is how long it usually takes" | This is the biggest improvement since 1.1.0 (`feature/chat/src/main/java/app/sirrak/feature/chat/ChatScreen.kt:1206-1260`, `ChatStore.kt:1900-1909,2034-2081`; strings `feature/chat/src/main/res/values/strings.xml:158-165`). The absolute wait is still engine/device-bound and **not measured at 2.2.0** | Honest and legible; absolute wait unknown |
| 4 | Streaming cadence and auto-scroll | Text appears at the engine's pace; the view follows only while the reader is at the bottom; scrolling up stops the follow and shows a return chip | "It writes like a chat, and it does not yank me" | Follow guard `ChatScreen.kt:309-335,845-847`; markdown re-parse capped to one per 24 added chars `core/design/src/main/java/app/sirrak/core/design/Markdown.kt:498,521-530`; per-delta state update and O(items) token scan remain `ChatStore.kt:1897-1909`; **no frame trace exists at 2.2.0** | Good rhythm; frame cost unmeasured |
| 5 | Send an image | The photo chip is already there; after tapping send the composer freezes while bytes are read, decoded and compressed, then the answer starts | "It ignored my tap / it froze for a moment" | Read + prepare run in the store's `scope.launch` on `Dispatchers.Main.immediate` (`feature/chat/src/main/java/app/sirrak/feature/chat/ChatPlugin.kt:94`, `ChatStore.kt:1742-1757,1764-1779`; decode/compress `app/src/main/java/app/sirrak/AndroidImagePreparer.kt:25-67`), although the comment at `ChatStore.kt:1743` says off-main | Bad: the only main-thread pixel work left in the send path |
| 6 | Downloads | Row: bar, percent, bytes, measured speed and ETA; notification percent-throttled; queue writes coalesced | "A 1-4 GB download with a countdown — I can decide" | Library row `app/src/main/java/app/sirrak/LibraryScreen.kt:1590-1660,1729-1775`; formatter `app/src/main/java/app/sirrak/downloads/DownloadEta.kt:47-84`; notification key-throttle `app/src/main/java/app/sirrak/DownloadService.kt:100-151`; queue write coalescer `app/src/main/java/app/sirrak/downloads/DownloadBridge.kt:100-106,511,612-635` (1.1.0 PERF-15/16 fixed) | Healthy |
| 7 | Lab OCR task | Picked image preview, then a labelled spinner «جارٍ استخراج النص…» with the honest note «تعمل القراءة على جهازك. قد تستغرق الصفحة الكبيرة بضع ثوانٍ.» — no fake percentage | "Reading is working on-device; a few seconds is expected" | Measured 2,983 ms and 3,198 ms per page (`docs/71:55`); UI `feature/lab/src/main/java/app/sirrak/feature/lab/LabOcrScreen.kt:188-205`; state `LabOcrRunner.kt:13-59`; no cancel control during the run | Honest and short; two smaller gaps below |
| 8 | Lab audio task | «جارٍ فك ترميز الصوت…», then «جارٍ تحويل الكلام إلى نص…», then «الجزء %d من %d» + determinate bar; «إلغاء» available | "This is a long job — it says what it is doing" | Measured: 120 s file ≈ 50 s including model load; 531.7 s file 231.9 s (28 chunks, ≈ 8.3 s per chunk); a 709 s file refused after ≈ 16 s (`docs/71:65,68,71`). But the wait labels are wrong at two points and cancel is not prompt: findings P1-3 and P1-4 | Long but honest-looking; label and cancel defects |
| 9 | Tab switch | 240 ms cross-fade + 28 dp vertical slide between destinations; bottom bar visible | "Moved to another tab" | `core/design/src/main/java/app/sirrak/core/design/Shell.kt:126-141`; tokens `core/design/src/main/java/app/sirrak/core/design/Tokens.kt:24-29` | Good motion |
| 10 | Push a page (Lab task, model page, conversation settings) -> back | Content **cuts** in and out in one frame; the bottom bar disappears in the same frame | "Did it navigate or reload? Was that a screen change?" | Page branch has no animation: `Shell.kt:127-128`; no `AnimatedVisibility`/`animateContentSize` anywhere in `app/` (grep = 0) | Inconsistent with 9 (P2-1) |
| 11 | Theme switch | Colours and typography change instantly, no cross-fade | "It applied" | Intentional: `DESIGN.md:236-241`, settings note «يُطبَّق فورًا ويُحفظ.» (`feature/settings/src/main/res/values/strings.xml:11`), theme resolution `core/design/src/main/java/app/sirrak/core/design/Theme.kt:28-44` | By design; no action |
| 12 | Dark-mode cold start (manual ليلي on a light-system phone) | Pale `#F7F3EA` window then dark UI | "A white flash — did it forget my theme?" | `app/src/main/res/values/themes.xml:2-9` + `app/src/main/res/values/colors.xml:3`; night resources exist only for the *system* mode `app/src/main/res/values-night/themes.xml:3-9`; app mode is independent `Theme.kt:28-32`; no pre-`setContent` window fix in `MainActivity.kt:23-31` | Real flash (P2-3) |
| 13 | Reduced motion / "remove animations" | Tab change still animates on a normal system setting, but with animator scale 0 the streaming star keeps rotating: infinite transitions are not governed by the finite-animation scale | "I asked the phone to remove animations; this app ignores me" | Rotation `core/design/src/main/java/app/sirrak/core/design/Chat.kt:401-414`, shown while streaming `Chat.kt:240`; `grep MotionDurationScale|LocalMotionDurationScale` over the repo = 0 implementation hits (only prior-audit prose); deferred by `DESIGN.md:238-241` | Motion-accessibility defect (P2-2) |
| 14 | Model warm-up after launch | Nothing visible; the LLM loads quietly after the first frame | "Why is the phone warm/busy while I only opened the Library or the Lab?" | `app/src/main/java/app/sirrak/LlamaCppPlugin.kt:86-113,155-171`: `awaitFirstFrame()` then `store.selected.collect { engine.load(...) }` on every process start | Cost with no user need (P2-4) |

---

## 3. Findings

### P1-1 — Every launch builds the entire app graph and reads disk on the main thread before the first Compose frame, and 2.2.0 ships no startup measurement or budget

- **What the user sees.** They tap the icon. Android shows its own splash (launcher icon on `#F7F3EA`), and nothing app-authored appears until the whole composition graph, plugin manifest and several disk reads have finished on the main thread. There is no skeleton, no app splash, no progress line — the first frame is already the finished shell.
- **What the user thinks.** The worst reading is uncomplicated: "It hung." A still icon for multiple seconds is the single strongest signal that an app is broken; taps and Back are swallowed. On the first install the user also cannot tell the Lab tab exists because the shell is not drawn yet.
- **Good or bad.** Bad as a first impression, and structurally risky: the same blocking path produced a startup ANR on this device class in a previous run (`docs/audit-1.1.0/06-performance-motion.md:59-65`). The mitigating improvement is real: the model no longer loads before the first frame (`LlamaCppPlugin.kt:86-91`, comment C1-O1) and the conversation index is cached instead of fully rebuilt since 1.1.0 (`FileConversationLibrary.kt:182-192`, comment C1-O1). What remains on the critical path is still more than a first frame needs.
- **Evidence.** `SirrakApplication.kt:14-25` builds the container inside `Application.onCreate`; `AppComposition.build` is synchronous (`AppComposition.kt:90-104`): config asset parse and content assets in `AssetContentRepository`'s constructor (`app/src/main/java/app/sirrak/AssetContentRepository.kt:63-128`), licence registry `:255-259`, model catalogue `:190`, download queue load `:281-290` and installed-row reconcile `:304`, `FileModelStore` construction = directory scan + GGUF header read per installed model + selection restore (`app/src/main/java/app/sirrak/FileModelStore.kt:31,34,181-203`), `FileConversationLibrary` construction = index read/scan and an unconditional index rewrite on every launch (`FileConversationLibrary.kt:81-83,177-199,382-391`), chat store construction = newest-conversation restore and leftover pruning (`ChatStore.kt:431-441,1332-1350`), the single-copy migration (`AppComposition.kt:400-402`, comment "Runs before the UI reads the library"), then `MainActivity.onCreate` -> `setContent` (`MainActivity.kt:23-31`). Lab additions are cheap in themselves: `TesseractOcrEngine`'s constructor only stores paths (`engine/ocr/src/main/java/app/sirrak/engine/ocr/TesseractOcrEngine.kt:30-40`; the 1.4 MB traineddata install happens later on IO at `:60`), and `AndroidLabAudioService` receives lazy lambdas (`AppComposition.kt:426-440`) — so the 2.2.0 delta is a fourth plugin, not a new heavy bootstrap. **No 2.2.0 measurement exists**: `docs/71` has no startup number and `docs/27` has no startup gate (both greps empty). The historical 1.1.0 numbers are 6.119/7.458 s `Displayed` and 1.63-3.11 s graph-build, measured with a 1.12 GB model installed; they do not transfer to 2.2.0, they only prove the mechanism was expensive then.
- **Smallest honest fix.** Two steps, in this order: (1) **measure now** — 5 cold launches on `emulator-5558`, report `TotalTime` from `am start -W`, plus a screen recording, before changing any architecture; (2) if it is above roughly 2 s, split `build()` into a first-frame graph (config, theme/settings, navigation, destinations) and an after-first-frame graph (conversation library + chat restore, media, downloads, model warm) installed from a coroutine after `setContent`, with the system splash kept up (SplashScreen API) or one honest line on screen until the first destination composes. Do not move chat restore off the startup path without giving the Chat destination its own "restoring" state — otherwise the user gets an empty chat that fills later (a new defect).
- **Proposed disposition:** `needs-design` (M) — with `fix-now` measurement preceding it.
- **Cheapest verification:** `am start -W` cold start x5 with `am force-stop` between runs; screen recording of tap -> first usable screen. Owner: fresh-install-runner, `emulator-5558`.

### P1-2 — Sending a photo decodes and compresses bitmaps on the main dispatcher, despite the comment that says it does not

- **What the user sees.** The photo is attached and visible. They tap send; for a moment the composer and the streaming animation stop responding; then the answer starts. With several/large images the pause is longer and the first frame of the answer is late.
- **What the user thinks.** The worst reading is "the app ignored my send" or "it froze"; the user taps send again and starts a second turn (guard in the store prevents some of this, but the perception does not depend on the guard).
- **Good or bad.** Bad. This is the one place in the send path where pixel work still runs on the main thread, and the code's own comment claims otherwise: `ChatStore.kt:1743` says "Image bytes are read and prepared off the main thread", but the call sits inside `scope.launch` where `scope` is `Dispatchers.Main.immediate` (`ChatPlugin.kt:94`), and `prepareImageInputs` performs `store.open(...).readBytes()` and `preparer.prepare(...)` synchronously (`ChatStore.kt:1745,1764-1779`). `AndroidImagePreparer.prepare` decodes twice with `BitmapFactory` (bounds then full), applies EXIF rotation, scales and JPEG-compresses (`app/src/main/java/app/sirrak/AndroidImagePreparer.kt:25-67`). Cost scales with camera megapixels; no measurement exists at 2.2.0.
- **Smallest honest fix.** Wrap the read in `withContext(Dispatchers.IO)` and the prepare in `withContext(Dispatchers.Default)` (or move the whole call inside a suspend `ImagePreparer.prepare` that owns the dispatcher). One-line correctness fix that makes the comment true; the `Stage.PREPARING` label «أقرأ سؤالك…» already covers the wait honestly.
- **Proposed disposition:** `fix-now` (S).
- **Cheapest verification:** with the debug build, attach a 12 MP JPEG, tap send, record screen + `adb shell dumpsys gfxinfo app.sirrak framestats` around the send; the main-thread frame that contains `BitmapFactory` disappears after the fix.

### P1-3 — The Lab's longest wait is under-explained and mislabelled: the duration probe and the Whisper model load are both shown as «جارٍ فك ترميز الصوت…», and a multi-minute transcription has no elapsed or remaining time

- **What the user sees.** They pick an 8-9 minute recording and tap «تحويل إلى نص». The screen shows «جارٍ فك ترميز الصوت…». That includes the whole-file container duration probe and decode; for the over-limit fixture this state lasts about 16 s before the refusal. Then, for a valid file, «جارٍ تحويل الكلام إلى نص…» appears only after the Whisper model has been loaded (the load itself happens under the decoding label), then «الجزء 1 من 28» and a determinate bar, advancing roughly every 8 s. On the 709 s fixture: about 16 s of «جارٍ فك ترميز الصوت…», then «المقطع أطول من عشر دقائق. جرّب مقطعًا أقصر.». There is no elapsed counter and no estimate.
- **What the user thinks.** While decoding: "Decoding a file takes this long?" While waiting for the first part: "Is it stuck? The bar has not moved." After the refusal: "It spent 16 seconds decoding just to tell me a limit it could have checked first — the app is wasting my time." None of this is a lie the copy tells; it is the *labels and the missing clock* that mislead.
- **Good or bad.** Mixed, and the good parts must not be lost: the task is cancellable, progress never fakes a percentage, the pre-first-chunk state is deliberately indeterminate rather than "1 of 0" (`LabAudioScreen.kt:173-176` comment), and the limit messages are exact. Bad in two concrete ways: (a) the phase the UI names is not the phase that is running — the decode phase begins at `AndroidLabAudioService.kt:60`, the duration is read inside that same decode stage (`AudioTranscriber.kt:189-190`) and the service re-checks only after it returns (`AndroidLabAudioService.kt:66-68`), and the model is loaded *before* `onPhase(TRANSCRIBING)` at `:78-86`; (b) the same app shows elapsed time, live speed and a remaining estimate for a chat answer (`wait_elapsed` «%1$d ث», `wait_speed` «≈ %1$s رمز/ث», `wait_eta` «بقي ≈ %1$d ث», `feature/chat/src/main/res/values/strings.xml:158-165`) but not for a task that lasts minutes. The measured numbers (`docs/71:65,68,71`): 709 s file refused from the container header in about 16 s; 120 s file about 50 s including model load; 531.7 s file 231.9 s, 28 chunks. The plan promised the right shape — "processing state with cancel", background dispatcher, chunk progress (`docs/69-lab-2.2.0-plan.md:86,101`), "cancellation checked between chunks" (`docs/69:163`) — and it shipped; the label split and the clock did not.
- **Smallest honest fix.** (a) Move the model load behind a label that tells the truth: either call `onPhase(TRANSCRIBING)` before `engine.load` at `AndroidLabAudioService.kt:78`, or add a third phase/label «جارٍ تحضير النموذج…» and render it; (b) move the duration probe out of the DECODING phase: probe with `MediaMetadataRetriever` (or keep the current decode-side check but emit a distinct «أتحقّق من المقطع…» phase while it runs), so a 16 s wait is never called decoding and the refusal reads as a check, not as wasted work; (c) add elapsed seconds after ~3 s in both Lab working states, and once `total` is known, remaining ≈ `(total - done) x average chunk time` using the measured cadence (do not guess before the first chunk). (a) is a small code move; (b) and (c) need a string/design decision.
- **Proposed disposition:** `fix-now` (S) for (a); `needs-design` (S-M) for (b)+(c).
- **Cheapest verification:** run the 531.7 s fixture with the existing debug logs (`AndroidLabAudioService.kt:69-73,98-102`) and compare `LAB_AUDIO_DECODED` timestamp minus start with the first `onProgress` timestamp; screen-record to confirm the new labels appear in the right order.

### P1-4 — Cancel in the Lab is accepted but not prompt: during decoding the button does nothing visible until the blocking decode finishes

- **What the user sees.** They start a long file, realise it is long, and tap «إلغاء». The same «جارٍ فك ترميز الصوت…» line and spinner stay for the rest of the decode; then the screen finally switches to cancelled. The same is true for leaving the OCR page mid-extraction, where the comment promises "cancellable by leaving the page" but the Tesseract call is blocking.
- **What the user thinks.** "Cancel is broken. The app does not listen." This is worse than no button: a control that appears to do nothing spends trust. Worst reading: "the app is hung and I have to kill it."
- **Good or bad.** Bad in promptness, good in honesty: cancellation exists, returns `Cancelled`, and keeps no transcript or files (`docs/71:69`; `LabAudioRunner.kt:63-65`). The gap is mechanical: `LabAudioScreen.kt:95-98` cancels the composition job; the service calls `withContext(Dispatchers.IO) { AudioFileDecoder.decodeToPcm(...) }` (`AndroidLabAudioService.kt:61`), and the decode loop in `app/src/main/java/app/sirrak/AudioTranscriber.kt:164-270` contains **no** `ensureActive()`/`isActive` check (grep = 0 hits in that file), so cancellation cannot preempt it — `withContext` only throws after the block returns. `core/speech`'s transcription loop does check between windows (`core/speech/src/main/java/app/sirrak/core/speech/LongAudio.kt:129`), so cancel becomes prompt *after* decoding — exactly not during the long, non-cancellable part. Whether the remaining wait is the probe (~16 s measured for the 709 s fixture, docs/71:65) or a full decode, it is long enough to read as broken.
- **Smallest honest fix.** Add `currentCoroutineContext().ensureActive()` inside the decode loop (per output buffer iteration, and once right after `setDataSource`/duration probe), so cancel lands within one buffer — a small change in `AudioTranscriber.decode`. For OCR, a blocking native call cannot be interrupted mid-call; either accept the ~3 s (`docs/71:55`) and say so in copy ("leaving the page stops it after the current page" would be honest but heavy), or leave as-is and drop the "cancellable by leaving" claim from the comment. Disposition for OCR: `defer`.
- **Proposed disposition:** `fix-now` (S) for the audio decode check; `defer` for OCR.
- **Cheapest verification:** start the 531.7 s fixture, tap «إلغاء» 1 s later, screen-record: the screen must return to cancelled within about one frame group (well under a second), not after the decode; `LAB_AUDIO_DECODED` not printed afterwards.

### P2-1 — Pushed pages still cut in with no transition while tabs animate, so navigation depth is invisible — and the new Lab pages inherit the cut

- **What the user sees.** Tapping «استخراج النص من صورة» or «تحويل ملف صوتي إلى نص» replaces the Lab list in a single frame; Back replaces the task page with the list in a single frame; the bottom bar appears/disappears in the same frame. Tab switches, by contrast, cross-fade and slide over 240 ms.
- **What the user thinks.** "Did that open? Did it reload? Am I inside the tab or somewhere else?" The motion vocabulary says "a tab slide means a destination change", so a page that does not move reads as a state swap rather than a deeper place — and Back "feels like a reload" because nothing returns.
- **Good or bad.** Polish, but the inconsistency is the problem: the app *has* a motion language (`DESIGN.md:236-241`) and applies it to one navigation kind only. The page branch is explicitly bypassed: `Shell.kt:127-128` renders `pageContent` in a plain `Box`, and `grep AnimatedContent` in the tree finds only the tab branch. No `AnimatedVisibility`/`animateContentSize` anywhere in `app/` (grep = 0).
- **Smallest honest fix.** Animate the page branch with the same tokens: a direction-aware shared-axis slide/fade (page in from `start`, out to `end`) over `tokens.motion.standard`, Back reversing it, bottom bar fading rather than popping; or, if design prefers less motion, remove the tab animation and keep one mechanism. Do not add a third vocabulary.
- **Proposed disposition:** `needs-design` (S).
- **Cheapest verification:** screen-record Lab list -> card -> Back, and model card -> model page -> Back; both directions must match the tab-switch feel.

### P2-2 — The streaming star ignores reduced motion and animator scale

- **What the user sees.** Every streaming answer shows a 12 dp girih mark rotating once every 2.6 s for the entire generation — minutes per session (`Chat.kt:401-414`, shown at `Chat.kt:228`). With the system "remove animations"/animator scale 0, the tab transition stops (finite Compose transitions follow the scale), but the star keeps turning.
- **What the user thinks.** Motion-sensitive users get a spinning decoration they explicitly asked to remove; everyone else pays a frame request per vsync during the exact moment the CPU is busiest generating tokens. Worst reading: "this app does not respect my accessibility settings."
- **Good or bad.** Bad for accessibility and wasteful on slow devices; not blocking. Note the honest state of the decision: reduced-motion handling was deferred in M1 and never implemented (`DESIGN.md:238-241` says so explicitly), and there is no `LocalMotionDurationScale` read anywhere (grep = 0 implementation hits). This is not new in 2.2.0, but 2.2.0 is the release that added a whole second long-running Lab task, so the "no motion control" position is now more visible.
- **Smallest honest fix.** In `InkingMark`, read `LocalMotionDurationScale.current.scaleFactor`; at 0 draw a static `GirihMark` (the phase line already carries the information), and optionally cap the animation rate instead of appending another decorative effect. This contradicts "do not add new decorative motion" only if you add motion; removing motion at scale 0 complies.
- **Proposed disposition:** `fix-now` (S).
- **Cheapest verification:** `adb shell settings put global animator_duration_scale 0`, send a prompt: no rotation, stage line and text still update; reset the setting afterwards.

### P2-3 — App-chosen «ليلي» on a light-system phone launches with a pale window before the dark UI

- **What the user sees.** They set «الوضع» to «ليلي» in Settings, leave the app, and relaunch. The system splash and the first window are `#F7F3EA` (the light ground); the Compose UI paints dark a moment later. The mirror case exists too: a «نهاري» user on a dark-system phone gets a dark flash before the light UI.
- **What the user thinks.** "A white flash every launch — did it not remember my theme?" For a photo/reading app used in the dark, this is the most visible defect of the whole launch.
- **Good or bad.** Bad, and small in cause: the launch window colour is chosen by the *system* uiMode resource (`app/src/main/res/values/themes.xml:2-9`, ground `app/src/main/res/values/colors.xml:3`; night variant `app/src/main/res/values-night/themes.xml:3-9`), while the app's theme mode is an independent preference resolved in Compose (`Theme.kt:28-32`), read after the window is already drawn. The app has no SplashScreen API or pre-content window adjustment: `MainActivity.kt:23-31` goes straight to `enableEdgeToEdge()`/`setContent`.
- **Smallest honest fix.** In `MainActivity.onCreate`, before `setContent`, read the already-built `SettingsService.themeMode.value`/`themePackId.value` and set the window background drawable to the resolved pack's ground/night colour (the tokens live in `:core:design`; exposing one non-Compose `pack.background(dark)` is a small, data-only addition), or adopt `installSplashScreen()` with the same colour and keep-on-screen until the shell composes. The second option also gives P1-1 a place to put an honest first-frame state.
- **Proposed disposition:** `needs-design` (S).
- **Cheapest verification:** set «ليلي», force-stop, relaunch with `screenrecord --bugreport`; sample the first 20 frames — no light frame after the launcher; repeat with «نهاري» on a dark system.

### P2-4 — The chat model still warms on every process start, after the first frame, even when the user opens the Library or the new Lab

- **What the user sees.** Nothing directly — that is the problem. Opening the app and going to the Lab to OCR a page, or to the Library, silently starts a model load a few hundred ms after the first frame.
- **What the user thinks.** If they notice anything it is "the phone is warm/busy when I only opened the Lab", or "the first Lab task is slower than it should be". No on-screen state explains the activity, because the load is not attached to any user action.
- **Good or bad.** A deliberate trade-off that is now questionably placed: the load was moved after the first frame precisely so it cannot block startup (comment C1-O1, `LlamaCppPlugin.kt:155-167`), which is good. But it still runs before the user asks for an answer, and 2.2.0 adds two destinations that do not need the chat engine at all. The 1.1.0 measurement put the load at about 1.3 s CPU/IO plus resident memory (`docs/audit-1.1.0/06-performance-motion.md:43-49`); 2.2.0 has no number, and the model in use may differ, so the cost is unproven, not assumed.
- **Smallest honest fix.** Load on first Chat use (first send, or first visit to the Chat destination with the existing «جارٍ تحميل النموذج…» stage), instead of on every process start; keep the model warm for the process lifetime. If design wants the warm path kept for the first send, delay it until the Chat destination is first composed rather than immediately after the first frame — the Lab/Library-only session then never pays it.
- **Proposed disposition:** `needs-design` (M) — measurement first.
- **Cheapest verification:** launch to Settings/Lab, idle 20 s: capture `dumpsys cpuinfo` for the app and engine load logs if any; compare with a launch that opens Chat. Do not claim thermal or battery from this.

### P2-5 — Chat streaming still does per-token state and scroll work, and no 2.2.0 frame measurement exists to say whether it is visible

- **What the user sees.** On a long answer the text usually appears smoothly, but nothing in the committed evidence proves the stream is jank-free: there is no frame trace, no `gfxinfo` and no startup/streaming budget anywhere in `docs/71` or `docs/27`.
- **What the user thinks.** Worst reading: "the app stutters while writing", "my slow phone cannot follow the answer". Whether that happens is currently a guess in both directions.
- **Good or bad.** Mechanically, the heaviest 1.1.0 cost is mitigated: markdown re-parse is capped to one parse per 24 added characters (`Markdown.kt:498,521-530`), and the auto-follow guard means scrolling during a stream is possible (`ChatScreen.kt:309-335`). Remaining per-token work: `it.text + chunk.text` allocation and an O(items) scan to recompute `liveTokens` on every `Delta` (`ChatStore.kt:1897-1909`), plus the scroll effect keyed on `streamingLength`; no `derivedStateOf` exists in the feature (grep = 0), so it is plausible that a visible chunk of the screen recomposes per token. Plausible is not measured; this finding deliberately claims no user-visible defect yet.
- **Smallest honest fix.** Do not "optimize" blind. Measure one 512-token stream on the emulator: `dumpsys gfxinfo app.sirrak reset` -> send -> `dumpsys gfxinfo app.sirrak` (janky-frame count, 95th percentile), on a 50-message conversation. Only if frames miss: append with a `StringBuilder`/coalesce UI updates to ~10 Hz, hoist `isNewest`/`streaming` with `derivedStateOf`, and run one scroll effect per frame instead of per token.
- **Proposed disposition:** `needs-design` (M) after measurement; `defer` if the frame count is clean.
- **Cheapest verification:** as above; report device/build/model, since the emulator's GPU is not a phone's.

### P3-1 — Picking an OCR image has a short unlabelled gap (buttons disabled, nothing says why)

- **What the user sees.** After choosing a photo, the two pick buttons go disabled (`accepting = true`) while the bytes are read on `Dispatchers.IO` (`LabOcrScreen.kt:96-120`); the preview appears only afterwards. For a normal photo the gap is short; for a large HEIC it is perceptible.
- **What the user thinks.** "Did I pick it? Nothing happened." Because the picker just closed, the user is watching for the preview.
- **Good or bad.** Minor; the read is correctly off the main thread, and the preview decode is also off-main (`LabOcrScreen.kt:138-148`). Only the absence of a visible state is the issue.
- **Smallest honest fix.** Show the existing spinner + a short line («جارٍ تجهيز الصورة…») while `accepting`, or keep the buttons and show the preview once it exists; no new flow.
- **Proposed disposition:** `defer` (S).

### P3-2 — Startup rewrites the conversation index on every launch and computes its file signature twice

- **What the user sees.** Nothing; it is invisible I/O on the startup path.
- **What the user thinks.** Nothing — unless the startup finding becomes visible, in which case this is part of the cost they feel.
- **Good or bad.** Small but avoidable: `ensureLoadedLocked` computes `transcriptSignatureLocked()` (`FileConversationLibrary.kt:186-192`) and then calls `persistIndexLocked()` unconditionally (`:198`), which recomputes the same signature (`:382-390`) and atomically rewrites the index file — on the main thread, on every cold start. The C1-O1 cache itself (only rebuilding the index when the signature disagrees) is a real 1.1.0 fix and should stay.
- **Smallest honest fix.** Write the index only when the DTO/signature/active id changed, and move the write off the caller thread (or after the first frame).
- **Proposed disposition:** `fix-now` (S) — cheap and safe.
- **Cheapest verification:** StrictMode disk-write report on a cold start before/after; the index write disappears on an unchanged launch.

### P3-3 — Download phase changes still cut (QUEUED -> ACTIVE -> VERIFYING -> INSTALLED) while the rest of the app animates

- **What the user sees.** The download row's text, bar and buttons replace each other in a single frame; a short VERIFYING phase can flash by unread (`app/src/main/java/app/sirrak/LibraryScreen.kt:1590-1660,1729-1775`).
- **What the user thinks.** "It jumped — did something finish or fail?" A phase change is the queue's whole value proposition and its least visible moment.
- **Good or bad.** Small polish; the status pill and bar are correct and honest, only the transition is abrupt. No `AnimatedVisibility`/`animateContentSize`/`animateItem` exists in `app/` (grep = 0).
- **Smallest honest fix.** `Modifier.animateContentSize(tween(motion.quick))` on the task row and a short crossfade on the phase text/pill; nothing else.
- **Proposed disposition:** `defer` (S).

---

## 4. Deliberate wins — do not re-open

These are why several classic startup/streaming defects from 1.1.0 are not in this list. Reporting them as defects would be wrong.

| Win | Where |
|---|---|
| First-answer wait is no longer silent: labelled stages, elapsed, live rate, ETA, TalkBack live regions | `ChatScreen.kt:1206-1260`; strings `feature/chat/src/main/res/values/strings.xml:158-165`; live speed `ChatStore.kt:2034-2081`; `statusLiveRegion` uses `ChatScreen.kt:686-834,1282` |
| Auto-follow yields to the reader and offers a return chip | `ChatScreen.kt:309-335,845-847` (1.1.0 PERF-09 fixed) |
| Markdown re-parse capped per 24 streamed characters | `Markdown.kt:498,521-530` (1.1.0 PERF-11 mitigated) |
| Conversation index cached by a transcript-count/newest-mtime signature instead of full rebuild | `FileConversationLibrary.kt:177-199` (1.1.0 PERF-03 fixed) |
| Model load happens after the first frame, never before | `LlamaCppPlugin.kt:86-91,155-171` (1.1.0 PERF-04 partly fixed) |
| Downloads show measured speed and ETA, never a guessed zero | `DownloadEta.kt:47-84`; used `LibraryScreen.kt:1729-1775`, `DownloadService.kt:169-204` (1.1.0 PERF-15 fixed) |
| Download queue writes are coalesced to a small cadence instead of rewriting per tick | `DownloadBridge.kt:100-106,511,612-635` (1.1.0 PERF-16 fixed) |
| Download notification is throttled per percent key | `DownloadService.kt:100-151` |
| No spinner without a label — every Lab/loading surface carries a sentence, and no fake percentages | `docs/71:39`; `LabOcrScreen.kt:191-205`; `LabAudioScreen.kt:170-190`; `HfBrowseScreens.kt:164,193,598,898` |
| Lab limits are honest and refusal strings name the rule; cancel is offered in every audio working phase | `feature/lab/src/main/res/values/strings.xml:62-66`; `LabAudioScreen.kt:191-193` |
| Reduced-motion is explicitly deferred, not silently forgotten | `DESIGN.md:238-241` |
| Theme switch is instant by design and says so | `feature/settings/src/main/res/values/strings.xml:11`; `DESIGN.md:236-241` |

---

## 5. Measurement plan for the unproven items

All of these are read-only observations for the **fresh-install-runner** on `emulator-5558`, using the debug build; no source edits are needed for M-1-M-4, M-6. None was run by this seat (adb/emulator are reserved and were off-limits).

| Id | Question | Cheapest measurement | What to report |
|---|---|---|---|
| M-1 | 2.2.0 cold start: how long to first frame, and how long the still icon lasts? | 5x `adb shell am force-stop app.sirrak; adb shell am start -W -n app.sirrak/.MainActivity`; screen recording of one launch | Each `TotalTime`/`WaitTime`, first-frame timestamp, and the number of seconds with only the system splash |
| M-2 | Is streaming visibly janky on a long answer? | 50-message conversation, send a 512-token prompt; `adb shell dumpsys gfxinfo app.sirrak reset` before and `... app.sirrak` after; screen recording | janky-frame count, 95th percentile, max frame; note device/model |
| M-3 | Does the dark-mode flash reproduce? | Set «ليلي», force-stop, relaunch under `screenrecord --bugreport`; then «نهاري» on a dark system | Whether a light frame appears after the launcher, and for how many frames |
| M-4 | Does the image-send freeze show up in frames? | Attach a 12 MP photo, tap send, `dumpsys gfxinfo ... framestats` + screen recording | Longest main-thread frame around send; visible pause duration |
| M-5 | How long does Lab audio's decoding phase actually take, and is cancel prompt? | Same fixture as docs/71 section 5; screen-record, tap «إلغاء» 1 s in; read `LAB_AUDIO_DECODED`/`LAB_AUDIO_REJECTED` log timestamps (`AndroidLabAudioService.kt:56,69-73,98-102`) | decode ms, model-load ms (before first chunk), cancel-to-visible-Cancelled latency |
| M-6 | Does the model load happen if the user never opens Chat? | Launch -> go to Lab, idle 20 s; `dumpsys cpuinfo`/`dumpsys meminfo` samples; compare with a Chat-first launch | Whether a model load runs, when, and app CPU share while idle on Lab |
| M-7 | Is the tab-switch transition or its 240 ms recomposition visible? | `dumpsys gfxinfo` around Chat <-> Library <-> Lab switches; screen recording | dropped frames during the switch, especially first switch to a heavy destination |

Two notes for whoever runs these: (a) gfxinfo detail needs the debuggable build; the release build only gives summary counters; (b) record the exact build, model file and emulator RAM, because every existing number is emulator-only and model-dependent.

---

## 6. What this report cannot establish (not observable from repo)

- **Any 2.2.0 startup, frame, jank or latency number.** None is committed; the historical numbers belong to the 1.1.0 debug build with a 1.12 GB model on `emulator-5554` and are labelled as such.
- **Phone, thermal, battery, real-camera or real-audio behaviour.** Every existing measurement, including 745 MB RSS for the 9-minute audio run (`docs/71:72,87`), is an emulator/instrumentation upper bound; the E4 <=250 MB target is explicitly not demonstrated (`docs/71:87`), so a long Lab audio task on a low-RAM device may be killed — the repo cannot tell us.
- **Actual frame cost of the streaming path.** No `gfxinfo`, Perfetto trace or Macrobenchmark result is committed.
- **Whether a tab switch preserves scroll position and destination state today.** Shell uses one `AnimatedContent` and no shell-level `SaveableStateHolder` (grep = 0); whether AnimatedContent's own saveable holder retains each destination's list state must be checked on a device (Chat -> Library -> Chat, then Library segment), not asserted from code.
- **Whether the Night window flash is visible at the release build's launch speed** — the mechanism is certain from resources and code; its duration is not.
- **Whether the app's splash/launch icon matches DESIGN** (no SplashScreen API usage exists; the system default is what ships).

---

## 7. Summary

**Scope covered:** cold start and first frame; skeleton/blank/spinner choices; restore after process death; streaming rhythm and auto-scroll; download cadence; Lab OCR/transcription running states and progress cadence; long lists and image loading (media thumbnails are bounded, decoded off-main in `MediaLibrarySection.kt:617-694`, with no cross-row cache — not ranked, needs in-app scrolling observation); theme and tab-switch feel; reduced-motion respect; main-thread work visible from code.

**Counts:** **P0 0 · P1 4 · P2 5 · P3 3** (12 findings). No P0 is claimed because the two historical P0-class waits (first-answer silence and unprompted scrolling during streaming) now have labelled stages, elapsed/speed/ETA, live-region announcements and a follow guard; cold start is P1 only because 2.2.0 has no measurement and the model no longer blocks the first frame.

**Top 3, one line each:**

1. **P1-1 Cold start is still a whole-graph, main-thread build before the first Compose frame, and 2.2.0 ships no startup measurement or budget** — measure `am start -W` x5 on `emulator-5558` first, then split the graph if it is above roughly 2 s.
2. **P1-2 Sending an image decodes and compresses bitmaps on `Dispatchers.Main.immediate` even though its own comment claims otherwise** — wrap the read/prepare in `withContext` (S).
3. **P1-3/P1-4 The Lab's audio task mislabels its two longest non-transcription waits as «جارٍ فك ترميز الصوت…» (container probe ≈ 16 s, Whisper load), offers no elapsed/ETA for a 231.9 s measured task, and its «إلغاء» cannot interrupt the blocking decode** — relabel/reorder the phases, add a clock, and check `ensureActive()` inside the decode loop.
