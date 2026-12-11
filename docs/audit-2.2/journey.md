# Sirrak 2.2.0 - User Journey Audit (seat: USER JOURNEY ADVOCATE)

Audit date: 2026-12-11. Release under audit: 2.2.0 (published commit 3de118e, tag v2.2.0; release record docs/71-2.2.0-release-record.md). Repository state: main at the 2.2.0 release. Author: USER JOURNEY ADVOCATE seat, Qiyas Council audit.

**Method and evidence rules**

- Read-only audit of the shipped source, the Arabic string resources and the project docs. No file outside this report was written, no build was run, no Gradle task, no adb and no emulator (emulator-5558 is reserved for the fresh-install-runner; all device-level claims below are quoted from the release record, never observed by me).
- Every finding cites a source file and line, a string resource name, or a doc section. Where the repository cannot answer a question I write **not observable from repo** instead of guessing.
- This is an emulator-only release record. I make no phone, thermal, battery or real-camera claims. The release record itself says real phones remain unproven (docs/71-2.2.0-release-record.md section 7; context/docs/03-handoff.md, newest entry).
- "The user" below is one concrete persona: a first-time Arabic speaker on a mid-range Android phone who was promised a private assistant that works on the device and does not leave it. The journey is reconstructed in time order and judged by what he sees, taps, expects and concludes.
- Severity: **P0** = the user's trust or work is silently broken and no honest recovery is offered; fix before any new feature. **P1** = a normal path leads to a dead end, silent loss, or a state the screen misrepresents; fix in the next patch. **P2** = misleading copy, missing affordance or findability friction; schedule. Dispositions: fix-now / needs-design / defer / no-action.

**Evidence base read for this audit:** AGENTS.md, SOUL.md, context/docs/03-handoff.md (newest entry), docs/71-2.2.0-release-record.md, docs/40-issue-backlog-by-tier.md:69,77, docs/33-ux-audit-1.1.0.md:37,71,110, CHANGELOG.md (2.0.0-2.2.0), PRODUCT.md, DESIGN.md, docs/30-arabic-terminology.md, and the source and string files cited throughout.

---

## Executive verdict

The 2.2.0 shell is genuinely good at the moments it can see: first-run onboarding now shows inline download progress instead of a silent nothing (the founder's old complaint), the first answer shows a staged status line instead of a blank bubble, a long audio file reports "part i of n", downloads that go through the Library queue survive process death, and every failure sentence names a next step. The Lab tab is not a mock: OCR and audio are wired to real engines and the copy is honest about limits.

The journey breaks where the release cannot see itself:

1. **There are two download systems.** Onboarding starts a transfer directly on ModelDownloader, outside the persisted DownloadBridge queue. Skip onboarding while it runs and the transfer becomes a phantom: the Library says «لا تنزيلات جارية.» (LibraryScreen strings.xml:376) and the foreground notification's «إلغاء» action does nothing, because DownloadService cancels through the queue and there is no row (DownloadService.kt:53-60). This is documented as known/deferred (docs/40-issue-backlog-by-tier.md B4) but its user-facing descendants were never counted. It is **P0-1**.
2. **2.2.0's flagship task discards its own work on a normal gesture.** The Lab audio transcription is launched from the task screen's own composition scope (LabAudioScreen.kt:63,92) and the page has no BackHandler. System back or "return to Library" disposes the composition, cancels the run, and shows nothing - for a file that may legitimately take minutes (release record: 531.7 s audio took 231.9 s to transcribe, docs/71 section 5). There is no confirmation and no recoverable copy. This is **P0-2**.
3. **Silence still exists, one level down.** Onboarding duplicates the model-adoption import and swallows its failure (OnboardingScreen.kt:243-268 region), so a corrupt file or full disk leaves the download CTA back on screen with no reason; and a long in-flight job (media transcription, document indexing, backup) is owned by the screen that started it, so navigating away can abandon it with no cancel and no notice.

Nothing in the 2.2.0 record contradicts this: 12/12 gate PASS (docs/71 section 8) proves the declared paths, not the interrupted ones. 1,301 unit tests and a zero-distance five-screen baseline do not exercise system back on a running Lab task, scoring skip during a download, or a download cancelled by the offline-only switch.

Counts: **P0 = 2, P1 = 8, P2 = 13** (gap register at the end; top 10 by user harm after it).

---

## Phase 1 - First launch and onboarding (privacy, language, model, download, skip)

**Expected script the release writes.** Step 1 "خصوصيتك أولًا": no account, no telemetry, no upload; network only for downloads the user starts (feature/models strings.xml:97-101). Step 2: interface language. Step 3 "اختر نموذجك": one recommended model, size/quality/fit facts, a metered-data question, inline progress, verification, optional Arabic smoke test; skip is always available and explicitly leads to Library -> Models (strings.xml:106-133).

**What actually ships.**
- Three skippable steps as a launch gate outside the shell (SirrakApp.kt:63-80; OnboardingScreen.kt:86). Privacy step is four text notes: onboarding_privacy_body, onboarding_privacy_local, onboarding_privacy_network, onboarding_privacy_no_telemetry (OnboardingScreen.kt:433-438). There is no link to the privacy policy or the security disclosure on this step (grep of OnboardingScreen.kt for uri/policy/link returns only the string ids above).
- Step 3 starts the recommended download directly: downloader.start(entry, authorization, allowMetered) at OnboardingScreen.kt:173 and :217 - **not** DownloadBridge.enqueue. Onboard progress UI renders QUEUED/DOWNLOADING/VERIFYING/FAILED from the downloader alone; the metered dialog is onboarding_metered_title/body/confirm (strings.xml:114-116).
- On INSTALLED the screen imports the file itself: modelStore.importFile, select, refreshKey++, downloader.clear() (OnboardingScreen.kt:243-268 region). This duplicates ModelAdoptionCoordinator, and the import result is not rendered: the branch runs regardless of success.
- Skip exists on every step («تخطّي الآن», strings.xml:113; «لاحقًا — سأحتاج نموذجًا أولًا», strings.xml:110). finish(true) calls onboardingStore.complete(skipped = true) and recreates the Activity (OnboardingScreen.kt:161-162). **It does not stop or hand over the download** - no downloader.stop/cancel call exists in OnboardingScreen.kt. While the screen is foreground it does register a one-shot unmetered retry (tryAutoResume at OnboardingScreen.kt:198, called from the connectivity callback at :226-252); that is screen-local, not a queue contract, and disappears with the screen.
- After a successful download the optional smoke test runs only when a model is installed and the engine is Ready (OnboardingScreen.kt:122-133 strings, smoke copy at strings.xml:122-133).

**Moments.**

1. *Cold start, first screen.* He sees the wordmark and "خصوصيتك أولًا" with four calm paragraphs. **He thinks:** "Good - a reading app, not a signup." He taps «التالي». *(actual: text only, no policy link.)*
2. *Language.* Two choices, Arabic pre-selected, "يمكنك تغييرها لاحقًا من الإعدادات". No friction. He taps «التالي».
3. *Model step.* He sees "اختر نموذجك", a recommendation with size and a fit verdict, and the line "لا يمكن إرسال أي سؤال قبل تنزيل نموذج". **He thinks:** "This is the price of offline; fine." He taps «تنزيل النموذج الموصى به» (strings.xml:108).
4. *Download starts.* A progress bar and a percentage appear in place. This is the fix the founder asked for: the screen says something is happening. **He thinks:** "At least I can see it."
5. *He changes his mind about waiting.* The primary action is now nothing but «تخطّي الآن». There is no pause and no cancel for the transfer (no pause/cancel call on OnboardingScreen). Skipping is allowed at any moment (OnboardingScreen.kt:335-342, 366) and does not mention what happens to the running download. He taps «تخطّي الآن». The onboarding closes; the connectivity retry that could have resumed this transfer after a network hiccup lived in the onboarding composition and is gone with it (OnboardingScreen.kt:226-252).
6. *Chat opens.* The empty state shows «احصل على نموذج» (feature/chat strings.xml:153, rendered at ChatScreen.kt:428-435) because the engine status is Unloaded. The header chip says «لم يُحمَّل» (app strings.xml:464). **He thinks:** "I skipped it, so of course." The notification in the shade still says «تنزيل النموذج» with progress. He swipes down to cancel the transfer: the action is «إلغاء» (app strings.xml:277) attached at DownloadService.kt:144.
7. *He taps «إلغاء» on the notification.* For a queued Library download this calls bridge.cancel and cleans up; for this onboarding transfer bridge.active() is null, so the service only stops its own foreground state (DownloadService.kt:53-60). The transfer continues, now with no visible surface except a notification that no longer updates. **He thinks:** "I cancelled it. Why is storage still filling?"
8. *He checks Library -> Downloads anyway.* The segment says «لا تنزيلات جارية.» (app strings.xml:376) and «تنزيل واحد في كل مرة.» (strings.xml:377). **He concludes:** "The app is lying to me / the download is stuck / this app is bugged" - exactly the conclusion the founder described for the old silent download, one layer lower. If the process is later killed, no queue row exists to explain or resume the partial transfer (DownloadBridge.load repairs only rows it persisted, DownloadBridge.kt:181-195).

**Verdict.** The visible first-run narrative is strong and honest; the hand-off at skip is broken. This is a trust defect, not a cosmetic one: the two systems disagree about what is happening, and the one control the system notification offers does nothing.

**Gaps:** P0-1 (root: two download systems), P1-1 (duplicate/ignored adoption on onboarding), P2-6 (no policy link before the privacy promise), P2-7 (unqualified "continues with a notification" claim), P2-8 (no model choice in onboarding).

---

## Phase 2 - Model download lifecycle (queued, start, progress, Wi-Fi wait, metered consent, pause, failure, retry, resume, finish, notification vs in-app)

**Expected script.** One visible row per request; on Wi-Fi a queued download starts by itself; on mobile data it waits for an explicit consent; progress has speed/ETA where measurable; pause/resume continues from the same bytes; failure names a cause and offers retry/remove; closing the app never silently loses a transfer; the result is announced by notification if permission allows and by in-app state either way (app strings.xml:367-386, 419, 448-455; CHANGELOG 2.1.0).

**What actually ships.**
- The Library path is a real queue: DownloadBridge persists rows in download_queue.json, enqueues, pumps one transfer at a time, skips metered rows without consent, pauses/resumes, cancels with resume-point removal, retries failed, reconciles installed files against ModelStore (DownloadBridge.kt:39-41, 181-195, 213-236, 268-350, 370-378, 381-423, 431-467; AppComposition.kt:261-344).
- Process death: a persisted ACTIVE row is repaired to PAUSED with interrupted = true and the copy «توقّف بسبب إغلاق التطبيق؛ يمكنك المتابعة من حيث توقّف.» (DownloadBridge.kt:168-195; app strings.xml:448). QUEUED rows are pumped on an unmetered network at load (DownloadBridge.kt:191-194).
- UI states: QUEUED («في قائمة الانتظار» 368), ACTIVE/PAUSED (bar/percent or «الحجم غير معروف بعد» 447, speed/ETA), VERIFYING («التحقّق من الملف…» 372), INSTALLED («تم التنزيل والتحقّق.» 373), FAILED («تعذّر التنزيل: %1$s» 374 + reason map 386-397), CANCELLED («أُلغي» 452). Buttons: «بدء» 453, «إيقاف مؤقت» 369, «متابعة» 370, «إلغاء» 371, «إعادة المحاولة» 454, «إزالة» 455 (LibraryScreen.kt:1527-1682).
- Notifications: foreground progress on channel model_downloads (DownloadService.kt:110-144; app strings.xml:270-277) and a terminal result notification from queue transitions only (DownloadResultsNotifier.kt; strings.xml:281-294). If notifications are denied, the Library says «الإشعارات مغلقة؛ التقدّم يبقى ظاهرًا هنا.» (strings.xml:419) and the start note says «بدأ التنزيل. الإشعارات مغلقة، لذا يظهر التقدّم هنا فقط.» (301).
- The metered path: a queued row on mobile data waits; the start note/dialog offers «نزّل على أي حال» / «انتظر Wi-Fi» (strings.xml:424-427). Consent is dropped when the queue goes idle (DownloadBridge.kt:315-349).
- The onboarding path bypasses all of the above (phase 1) and therefore has no queue row, no pause, no cancel, no durable resume, no result notification (DownloadResultsNotifier only reacts to queue rows), and no entry in the Downloads segment. Its own screen retries a failed/unmetered transfer when Wi-Fi appears, but only while the onboarding screen is foreground (OnboardingScreen.kt:198, 226-252); leaving ends that. Notification cancel is a no-op for it (DownloadService.kt:53-60).

**Moments.**

1. *Library -> Downloads, empty.* «لا تنزيلات جارية.» plus the one-at-a-time/resume promise. Clear.
2. *He taps download on a model.* On Wi-Fi: «بدأ التنزيل على Wi-Fi.» (382) and a row with percent appears. On mobile: the dialog asks about his plan; «انتظر Wi-Fi» leaves the row waiting. **He thinks:** "It will start by itself later - the screen said so."
3. *He locks the phone.* The progress notification remains and updates; tapping it returns to the app. Good.
4. *He pauses to keep the phone cool.* «إيقاف مؤقت» freezes the bar; resume continues from the same byte count. The row says «متوقف مؤقتًا» (450).
5. *A server error.* The row says «تعذّر التنزيل: رفض الخادم الطلب (استجابة غير متوقعة).» (374, 389) with «إعادة المحاولة». Honest and actionable.
6. *App updated/process killed mid-download.* On restart the row is «متوقف مؤقتًا» with the interrupted sentence (448) and the app did not resume bytes without a tap. **He thinks:** "Okay, it told me the truth." This is good state design.
7. *He taps «إلغاء» on the notification of a queue-owned transfer.* bridge.cancel removes the row and its resume point and the next queued item starts (DownloadBridge.kt:408-423). Correct.
8. *The same tap on an onboarding-owned transfer.* Nothing (phase 1, moment 7). The same UI gesture has two different meanings depending on which screen started the transfer. **He concludes:** "The cancel button is broken."

**Verdict.** The queue lifecycle is the strongest engineering story of the release: durable, typed, honest copy, process-death aware. The journey is let down by the second, unqueued path and by two state-transition holes below (P1-2, P1-3).

**Gaps:** P0-1, P1-2 (offline-only toggle can leave a phantom ACTIVE row), P2-9 (no pause state while waiting for Wi-Fi beyond "queued"), no other gaps - this phase is the model to copy.

---

## Phase 3 - First chat (empty state, suggested questions, send, streaming, stop, regenerate, copy, error, save failure)

**Expected script.** An empty state that states the promise and the privacy line with Arabic starter questions that actually send; pressing send shows a staged, elapsed-aware status; stop leaves a visibly partial answer with continue/retry; regenerate replaces the newest answer and is undoable; copy confirms; every engine failure maps to one sentence plus one route; a failed save is never silent (feature/chat strings.xml:12-15, 27-30, 133-174; ChatScreen.kt:413-435, 677-817, 865-872).

**What actually ships.**
- Empty state: «مساعدك الخاص، يعمل على جهازك ولا يغادره.» + «لا حساب. لا سحابة. لا تتبّع.» + persona chips + «جرّب أن تسأل» deck whose cards send immediately (ChatScreen.kt:450-489; strings.xml:12-15, 24). Compact variant for short screens (ChatScreen.kt:418-425).
- On a fresh install with no loaded model, a full-width button «احصل على نموذج» opens Library -> Models (ChatScreen.kt:428-435; strings.xml:153). The same branch also runs when a model is installed and selected but the engine is merely Unloaded (engine_chip_unloaded_body «النموذج محدَّد لكنه غير محمّل. حمّله للبدء.», app strings.xml:462) - the CTA then tells the user to "get a model" when he already has one. P2-1.
- Send: composer «اسأل عن أي شيء…» (strings.xml:5), send icon action_send, stop action_stop (6-7). A send is allowed even when no model is loaded; it becomes a failed turn with «لا يوجد نموذج محمّل بعد.» (28) and an «افتح المكتبة» route (ChatScreen.kt:799-809). Sending resumes following the newest answer (ChatScreen.kt:953-963).
- Streaming: StreamStatusLine stages «جارٍ تحميل النموذج…» / «أبحث في مستنداتك…» / «أقرأ سؤالك…» / «أكتب الإجابة…» with elapsed seconds and, when known, speed/ETA (strings.xml:158-166; ChatScreen.kt:611-660 region). The answer text streams; once settled it becomes selectable; copy «نسخ الإجابة» confirms «تم النسخ» for 1.8 s (strings.xml:9-10; ChatScreen.kt:244-251, 596-657).
- Stop: the composer swaps send for stop; the partial answer keeps its text and says «توقّفت الإجابة هنا، فهي غير مكتملة.» (156) with «متابعة» / «إعادة المحاولة» and optional «استعادة الإجابة السابقة» (ChatScreen.kt:709-733). A stopped answer never shows finished-answer actions.
- Errors: one data-driven mapping (ChatScreen.kt:735-817) with per-reason remedy and route: prompt too long names the actual budget and offers «قصّر السؤال» / «محادثة جديدة» (746-791); no model offers Library; vision/lighter-model failures offer Library; retry is hidden where it would fail identically (792-798).
- Save failure: banner «لم تُحفظ المحادثة على هذا الجهاز. تحقّق من المساحة، ثم أعد المحاولة أو صدّرها.» with retry/export (strings.xml:166; ChatScreen.kt:865-872). An interrupted stored turn shows «سؤالك الأخير محفوظ دون إجابة. يمكنك توليد إجابة له الآن.» (174; ChatScreen.kt:821-841).
- Language mismatch: «يبدو أن الرد جاء بلغة مختلفة عن سؤالك.» with «أعد التوليد بالعربية» (strings.xml:168; ChatScreen.kt:677-691). Truncation says so and offers continue (692-708).

**Moments.**

1. *First real chat after a model is ready.* He reads "your private assistant, on your device". **He feels:** relief. The three starter questions are Arabic and look like real prompts, not marketing.
2. *He taps a card.* It sends immediately. The bubble appears, then «جارٍ تحميل النموذج…» followed by «أكتب الإجابة…» and elapsed seconds. **He thinks:** "It is doing something; I can wait."
3. *The tokens appear.* He reads along. The meter above the composer shows the context filling; when it nears the limit it says so before anything breaks (strings.xml:33-34).
4. *He taps stop mid-sentence.* The answer freezes and is labelled incomplete with continue/retry. **He thinks:** "Good, it did not pretend to finish."
5. *He taps regenerate.* The newest answer is replaced; the old one is recoverable. Copy confirms in place; share opens the system sheet.
6. *He asks something too long.* The error names the budget with numbers and offers to trim the question back into the composer. **He thinks:** "It knows what happened and gave me the fix." This is the best error journey in the app.
7. *Storage is full during a save.* The banner stays under the conversation with two exits. He exports instead of losing the thread.
8. *Restart after process death mid-turn.* He returns to a conversation whose last question is preserved with an offer to generate the answer - not a silent hole.

**Verdict.** Good, and materially better than 1.1.0. The remaining friction is the CTA label for an installed-but-unloaded model (P2-1) and the fact that no-model sends are only punished after the fact (accepted design; no new gap). No P0/P1 in this phase.

**Gaps:** P2-1 only.

---

## Phase 4 - Dictation (permission ask/deny, timer, missing model, failure, where the text lands)

**Expected script.** Mic in the composer; first tap explains the microphone and the on-device promise; deny -> a typed reason with a route to app settings; recording shows a timer and level; stop transcribes; text lands in the composer as an addition, not a replacement; a missing model names the path to add it (feature/voice strings.xml:65-87; VoicePlugin.kt:74-77; DictationControls.kt:101-199, 208-243).

**What actually ships.**
- Mic button in the composer trailing slot; permission rationale first (dictation_permission_title/message/allow/not_now, strings.xml:74-77), then the system request; denial -> failure strip with reason and «فتح الإعدادات» only for permission-class failures (DictationControls.kt:173-198, 232-241, 411-415).
- Recording strip: «يستمع…» + a timer + «إيقاف» + «إلغاء التسجيل» (strings.xml:67-70; DictationControls.kt:246-317). The level meter is decorative and hidden from TalkBack; the state is announced once (DictationControls.kt:262-341).
- Transcribing: «جارٍ التفريغ…» strip (DictationControls.kt:225-231). The transcript is emitted on a flow and appended to the composer with a space, never replacing the draft (VoicePlugin.kt:74-77; core/runtime ComposerText.kt:17-25; ChatScreen.kt:158-165).
- Failures: dictation_reason_no_model «استورد نموذج إملاء أولًا من الإعدادات.» (79), engine load (80), no permission (81), recorder unavailable (82), recording failed (83), too short (84), no speech (85), transcription failed (86). Modes are «نقرة» (tap) and «استمرار» (hold) (25-26).
- HOLD gesture: press starts, release stops; the accessibility click action is declared explicitly (DictationControls.kt:119-155).

**Moments.**

1. *He taps the mic.* A dialog explains the microphone and that audio stays on the device. He taps «السماح». Recording starts: red strip, timer 0:01, level bar moving. **He feels:** "It heard me start."
2. *He talks for a few seconds and taps «إيقاف».* «جارٍ التفريغ…» appears; a moment later the text appears in the composer after whatever he had already typed. **He thinks:** "It appended instead of wiping my half-sentence." Good.
3. *He tries again later and permission was revoked in the system.* The strip says «إذن الميكروفون مغلق...» with «فتح الإعدادات» and «إغلاق» (81; 411-418). He can recover without guessing. Good.
4. *He taps the mic on a fresh install with no speech model.* He records, stops, and only then learns: the strip shows «استورد نموذج إملاء أولًا من الإعدادات.» (79) and offers **only «إغلاق»** - the settings button is added only for permission failures (DictationControls.kt:232-241). **He thinks:** "Which settings? Where do I get a model?" The sentence names Settings but the strip gives him no door; the real path is Settings -> «الإملاء الصوتي» -> «إضافة نموذج إملاء» (feature/voice strings.xml:15), which he has never seen. P1-6.
5. *First use in HOLD mode.* He presses the mic, the rationale opens, he lifts his finger to tap «السماح»; on grant the launcher calls controller.start() directly (DictationControls.kt:94-99, 173-198), so recording starts with no finger holding the button and continues until he taps the mic. **He thinks:** "It is listening without me holding it." In tap mode this is correct; in hold mode it violates the mode he chose. P2-11.
6. *The transcript lands.* The strip disappears and the text is appended, but the field is not focused and the keyboard state does not change; on a short screen the appended text can be below the fold. **He thinks:** "Did it work?" He taps the field to check. P2-12.

**Verdict.** The state machine and copy are strong; the missing-model path is a dead end after he has already spoken, and the conversation between the two dictation modes and the permission flow has a real corner-case defect.

**Gaps:** P1-6, P2-11, P2-12, and the shared missing-model route inconsistency (P2-4).

---

## Phase 5 - Documents (empty shelf, import, indexing progress, ask, citations, refusal/error)

**Expected script.** Chat exposes grounding before the first import: a visible «اسأل عن مستند» door above the composer; the picker explains that embedding is required; import refuses unsupported/empty/encrypted/oversized docs with a sentence; indexing progress is visible; an answer grounded in documents shows numbered citation chips that open the exact excerpt; a genuinely ungrounded question gets a refusal, not an invented answer (RagUi.kt:82-175, 184-306, 362-438, 480-503; DocumentsLibrarySection.kt:63-152; feature/chat strings.xml:108).

**What actually ships.**
- Scope row above the composer is always present when RAG is composed; empty -> «اسأل عن مستند» (documents_ask), otherwise «إضافة مستند» (feature/chat strings.xml; RagUi.kt:82-175). The picker explains missing embedding, lists documents with status labels, disables non-READY rows, offers «تحديد الكل», and two import choices: keep in library / temporary for this chat (RagUi.kt:184-306, 308-353).
- Import from chat: the file sheet resolves a source and calls store.importDocument(source, scope, temporary); rejection goes through the same importRejectionLabel mapping (ChatScreen.kt:197-210; RagUi.kt:480-503). Library shelf: documents with status line, retry reindex, delete confirmation, import, pending count plural (DocumentsLibrarySection.kt:63-152; app strings.xml:218-249).
- Statuses: «جاهز للاستخدام», «بانتظار نموذج التضمين», «جارٍ الفهرسة…», «تعذّرت الفهرسة» (app strings.xml:237-240). The picker shows these per row; **the scope chip above the composer shows only the name** (RagUi.kt:96-137) - no status, no wait.
- Citations: numbered chips keyed to the [n] markers in the prose, each opens a read-only excerpt sheet; a restored turn without mappable numbers falls back to a plain chip rather than guessing (RagUi.kt:362-478; feature/chat strings.xml sources_label).
- Refusal/ungrounded: when retrieval finds nothing, the turn fails with «لم أجد في مستنداتك المحددة ما يجيب عن هذا السؤال. جرّب توسيع النطاق أو إعادة الصياغة.» (feature/chat strings.xml:108).

**Moments.**

1. *First chat, before any document.* Above the composer is a quiet chip «اسأل عن مستند». **He thinks:** "I can give it my files." He taps it; the sheet explains M8 and offers «استيراد مستند» / «استيراد مؤقت» (RagUi.kt:245-298).
2. *He picks a PDF.* The sheet shows an importing spinner and «جارٍ استيراد...»; the picker row appears with a status. If the embedding model is missing, the sheet says so up front instead of letting him select a document that will be ignored (RagUi.kt:225-234).
3. *The document is still indexing and he asks immediately.* The chip is already in scope (name only). The answer arrives ungrounded or as the "no sources" failure. **He thinks:** "The document is attached - why did it ignore it?" The app never told him indexing was still running at the moment he asked. There is no wait state and no disabled send while a scoped document is not READY. P1-5 / P2-10.
4. *Indexing finishes; he asks again.* The answer cites [1][2]; tapping a chip shows the exact snippet and page. **He feels:** trust - he can audit the claim.
5. *He opens Library -> Documents.* The shelf shows every document with its lifecycle sentence, a retry on failed inference, and a delete confirmation that says citations will be revoked everywhere (app strings.xml:231-239). Clear.
6. *He deletes a cited document.* Old answers keep their citation snapshots (by design; RagUi.kt:356-361 comment). The delete copy says the document's citation "permission" is removed, not that old excerpts vanish - technically accurate, but a careful user may read the old chips as still-live citations. No action needed (no-action).
7. *He imports a corrupt/encrypted PDF.* The sheet prints the specific sentence (document_error_corrupt / document_error_encrypted, RagUi.kt:481-491) and stays usable.

**Verdict.** Good foundation, one honest gap: the chat surface knows scoped documents by name only, so the most common real-world sequence (import, then ask) can produce a "no sources" refusal the user cannot explain.

**Gaps:** P1-5, P2-10, and shared missing-model/no-action nuance (no-action on delete copy).

---

## Phase 6 - Media Library (empty, add image/audio, long audio windowed, missing speech model, failures)

**Expected script.** Library -> الوسائط explains what it holds, names accepted formats before the picker, asks keep/temporary with the consequence, transcribes audio on the device, shows failure reasons in place, and never claims cloud processing (app strings media_strings.xml:8-36, 60-92; MediaLibrarySection.kt:100-410).

**What actually ships.**
- Header notes: intro (all on device), supported types, size/duration limits (media_strings.xml:9-17). Empty states per kind («لا مستندات بعد.» / «لا صور بعد.» / «لا مقاطع صوتية بعد.», 41-43). One-at-a-time working row plus disabled import rows while a task runs (MediaLibrarySection.kt:203-256).
- Import decision sheet: «احفظه ليقرأه المساعد» vs «مؤقت: يُحذف عند إغلاق التطبيق ولا يُفهرس» with the current default shown (media_strings.xml:78-88). Temporary items are never indexed and are purged at app close (media_strings.xml:60, 90; MediaLibrary.purgeOnce).
- Images are view-only in this release and say so; the access switch is disabled for them (media_strings.xml:44; MediaLibrarySection.kt:107-109).
- Audio: transcriber availability is checked before the picker; if missing, the row value says «غير متاح: لا يوجد نموذج تفريغ Whisper مُنزَّل.» (media_strings.xml:15, 104) and a note explains the exact Settings path: «افتح الإعدادات ← الصوت واستورد ملفات النموذج الثلاثة...» (91). But the note has **no button** to that path (MediaLibrarySection.kt:257-261); Lab audio has one (lab_audio_open_library). P2-4.
- During transcription: only a static phase sentence - «جارٍ تفريغ «X» نصيًا على الجهاز…» / copying / decoding / indexing (media_strings.xml:22-25; MediaLibrarySection.kt:254-256, 888-896). No percent, no elapsed, no ETA, **no cancel**. Rows are disabled while working (206-253). Duration limit 10 minutes; on-device windowed Whisper (2.2.0 fix) means a full 10-minute file legitimately takes minutes (release record: 531.7 s took 231.9 s, docs/71 section 5).
- Failure reasons are mapped one-to-one into sentences (media strings 95-111; MediaLibrarySection.kt:925-943) and a failed audio item keeps its row with a retry action (AudioRow onRetry).

**Moments.**

1. *Library -> الوسائط.* He reads that everything is local and what formats work. **He thinks:** "Good - it says what it takes before I open a picker."
2. *He imports an image.* The keep/temporary sheet explains that temporary is never indexed and dies with the app. He picks «احفظه» and gets a receipt with name and size. This is precise.
3. *He imports a 9-minute voice memo without a Whisper model.* The row is marked unavailable before the picker opens and the note names the Settings path. **He thinks:** "I need to install something; where exactly?" He must leave, navigate Settings, find «الإملاء الصوتي». It works, but the media surface that told him the path would not take him there. P2-4.
4. *He installs the model and imports the same memo with it.* The note becomes «جارٍ تفريغ «...» نصيًا على الجهاز…». He waits. **He thinks:** "Is it stuck? How long?" There is no percentage, no cancel, no way to leave and come back to a visible progress claim.
5. *He leaves Library to answer a message.* The import was launched from the Library screen's composition scope (MediaLibrarySection.kt:117, 173-188; MediaLibrary.kt:343-449). When the Library composition is disposed, the coroutine that owns the import can be cancelled mid-transcription; because the screen disables every import row while task is Working, the surface can return in a state that still says working for a job that no longer runs. **not observable from repo without running it** - the exact recovery depends on cancellation timing - but the design guarantees the user has no cancel and no "still running in background" contract. P1-3, P2-14 (no retry for a PENDING transcript).
6. *He asks the assistant about the finished transcript.* The audio row shows «النص جاهز» and the transcript opens in a dialog (media_strings.xml:69-76). Good.

**Verdict.** The shelf's decisions are well explained; the audio job is the weak point: 2.2.0 made long audio possible but did not give it a survival contract or a progress/cancel surface.

**Gaps:** P1-3, P1-4, P2-4 (the PENDING/no-retry nuance of an aborted import is folded into P1-3 evidence).

---

## Phase 7 - Lab: image task (pick/camera, running, empty OCR result, error, edit/copy/share) and audio task (missing model, decode, "part i of n", cancel, too long, failure, result)

**Expected script.** Lab lists only tasks that passed app tests (lab_footer, strings.xml:6); each card is «جاهز» and openable; OCR: pick from gallery/camera, extract on device, editable result with copy/share, honest empty/error copy; Audio: pick one file up to 10 min/100 MB, missing speech model routes to Library, decode then chunk progress «الجزء i من n», cancel, typed errors, editable transcript with copy/share (LabScreen.kt:1-130; LabOcrScreen.kt; LabAudioScreen.kt; lab strings 10-66).

**What actually ships.**
- Lab screen: title «المختبر», subtitle «مهام تعمل على جهازك», task cards from LabTasks.ordered filtered to implemented ids (OCR and AUDIO_TRANSCRIBE), each with StatusPill «جاهز» and a 48 dp arrow labelled «فتح المهمة»; no disabled/coming-soon cards; footer promises future tasks only after they pass tests (LabScreen.kt:1-130; feature/lab strings.xml:3-12).
- OCR: GetContent/TakePicture into cache + FileProvider; preview decode sampled <=1600 px off-main; states Idle -> «استخراج النص», Working -> spinner + «جارٍ استخراج النص…» + «تعمل القراءة على جهازك. قد تستغرق الصفحة الكبيرة بضع ثوانٍ.», Done -> editable «النص» + copy/share, empty result -> «لم نجد نصًا في هذه الصورة. جرّب صورة أوضح.», Failed -> message + «حاول مرة أخرى»; error map model/image/memory/engine (LabOcrScreen.kt; lab strings 18-40). Copy confirms «نُسخ النص» for 1.8 s; share is ACTION_SEND.
- OCR quirk: the «صورة أخرى» button is rendered in the Working state too; tapping it sets the image to null while the runner ignores reset during Working (LabOcrScreen.kt:73,93-99,240; LabOcrRunner.reset ignored while Working). The extraction finishes into a discarded result with no cancel control.
- Audio: availability checked once per composition (remember(service)); missing model -> «تحويل الكلام يحتاج نموذجًا صوتيًا. نزّله من المكتبة أولًا.» + «فتح المكتبة» (lab_audio_need_model/open_library, strings.xml:47-48). Ready -> picker audio/* via OpenDocument; selected file name; Idle -> «تحويل إلى نص»; Working -> DECODING shows «جارٍ فك ترميز الصوت…», then «الجزء i من n» + determinate bar + «إلغاء»; Done -> editable result + «صوت آخر» + copy/share; Failed -> message + retry/another; Cancelled -> «أُلغي التحويل. لم يُحفظ أي ملف.» + retry/another (LabAudioScreen.kt:63-296; lab strings 42-66).
- Run ownership: job = scope.launch { runner.transcribe(current) } where scope is the task screen's rememberCoroutineScope (LabAudioScreen.kt:63,92). There is no BackHandler and no DisposableEffect confirmation. The page is a pushed page; only the top page is composed (core/design Shell.kt:126-141). System back disposes the page, cancels the job, and nothing is shown - no cancellation message, no result.
- Results are editor state only: the OCR/audio result and edits live in the screen (LabResultField / runner Done state); nothing is persisted, no draft, no history. A page leave or process death loses them.
- Limits: 100 MiB by declared size, 10 minutes; oversize refused before decode from the declared size (core/lab LabAudio limits; AndroidLabAudioService.kt:1-137); too long detected after decode/duration check and mapped to «المقطع أطول من عشر دقائق. جرّب مقطعًا أقصر.» (string 62).
- No optical/real-camera claim is made here; camera availability copy «لا يوجد تطبيق كاميرا على هذا الجهاز.» exists (lab strings 28).

**Moments - OCR.**

1. *He opens «المختبر».* Four tabs now: المحادثة، المكتبة، المختبر، الإعدادات. The Lab card says «استخراج النص من صورة» with «جاهز». **He thinks:** "A real feature, not a teaser."
2. *He picks a printed page.* Preview appears; «استخراج النص» under it.
3. *Working.* Spinner and «جارٍ استخراج النص…»; a second button «صورة أخرى» sits next to it. He decides the photo is bad and taps «صورة أخرى». The preview disappears, but extraction keeps running and its result is thrown away; there is no «إلغاء» to stop it either. **He thinks:** "I cancelled that - or did I?" P2-2.
4. *Empty page.* «لم نجد نصًا في هذه الصورة. جرّب صورة أوضح.» He must re-open the picker even for the same image; only failures offer «حاول مرة أخرى» (empty result offers «صورة أخرى»). P2-3.
5. *Result.* The editor forces RTL for Arabic, hint «يمكنك تعديل النص قبل نسخه أو مشاركته.», copy confirms «نُسخ النص», share opens the system sheet. This is well made.
6. *He leaves the page to ask something in chat.* The edited text is gone; nothing warned him that it lives only on this screen. P1-8.

**Moments - audio.**

1. *He opens the audio task on a device without a Whisper model.* The screen states the need and offers «فتح المكتبة» - the best missing-model route in the app. He installs a model and comes back; the page was recreated and asks him to pick the file again. Minor.
2. *He picks a 9-minute memo.* Limits are stated before the picker. He taps «تحويل إلى نص».
3. *Decode, then «الجزء 1 من 28».* A determinate bar and «إلغاء» appear. **He feels:** in control for the first time in a long task.
4. *He taps «إلغاء».* «أُلغي التحويل. لم يُحفظ أي ملف.» with retry/another. Clean, explicit.
5. *Second attempt.* At «الجزء 12 من 28» he presses system back to check something in chat. The page closes instantly; the transcription job is cancelled with no message and no result. **He thinks:** "Did it save? Did it stop? I just lost ten minutes." P0-2.
6. *He wants the transcript later.* There is no history, no saved item, no "recent Lab results". The only copy is the OS share/clipboard he may have taken. P1-8.

**Verdict.** This is the most impressive and the most fragile surface in 2.2.0. The task design (limits, availability, chunk progress, cancel state, editable result) is thoughtful; the lifecycle contract (back, leave, process death) is absent, and 2.2.0's headline feature can delete its own work with one system gesture.

**Gaps:** P0-2, P1-8, P2-2, P2-3.

---

## Phase 8 - Settings (notifications, storage, offline-only, language, themes)

**Expected script.** Settings is the conventional home for notifications, storage and privacy switches; language and appearance are adjacent; every row explains its state (SettingsScreen.kt:39-83; SettingsPlugin.kt:25-95; PrivacySection.kt:43-89; app strings.xml:490-512 for backup).

**What actually ships.**
- Settings is a doors list in this order: appearance 0, language 5, privacy 10, voice 20, tools 30, advanced 30, about 40, diagnostics 45, backup 47 (SettingsPlugin.kt:47-93; VoicePlugin.kt:98-111; ToolsPlugin.kt:58-72; RagPlugin.kt:97-111; PrivacyPlugin.kt:54-72; DiagnosticsPlugin.kt:52-60; BackupPlugin.kt:67-75; AboutPlugin.kt:43-51). Appearance page: theme mode (فاتح/داكن/النظام), font scale, theme packs (feature/settings strings: theme/light/dark/system, حزمة الألوان, font scale; SettingsScreen.kt:89-142). Language expands in place and recreates the Activity because switching language is a process-level change (SettingsScreen.kt:148-194).
- Privacy page: offline-only switch with description «يمنع كل طلب شبكة جديد، ويوقف أي تنزيل جارٍ. التطبيق يعمل كاملاً دون إنترنت.», network audit with count, AI-output reports held on device, policy/security links or «غير منشورة بعد» (feature/privacy strings.xml:4-17; PrivacySection.kt:43-89).
- Notifications: there is **no notifications door in Settings**. The download-notification state is shown inside Library -> Downloads: «إشعارات التنزيل مغلقة» + explanation + «فتح إعدادات الإشعارات» (app strings.xml:298-300; LibraryScreen.kt:1782+), plus a rationale on the Library screen (418-419).
- Storage: there is **no storage door in Settings**. A storage manager exists inside Library -> Models: free space, models size, orphan cleanup, note (feature/models strings.xml:36-43, 92), and disk-fit reasons are shown per model (app strings.xml:404).
- Backup: one door, one local archive, explained exclusions, restore preview, and a "close the app now" step because stores load in constructors (BackupPlugin.kt:46-91, 104-224, 278-285; app strings.xml:490-512).

**Moments.**

1. *He wants to turn off download notifications.* He opens Settings and scans the doors. There is no "notifications" row. **He thinks:** "Maybe under Privacy?" It is not there either. He eventually finds the state card inside Library -> Downloads by accident. P2-5.
2. *He wants to know what Sirrak takes on disk and clear junk.* Same story: the storage manager is inside Library -> Models, not Settings. The privacy page counts requests, not bytes. P2-5.
3. *He switches offline-only while a download runs.* The description promised that a running download stops. The hook calls ModelDownloader.cancel() directly (AppComposition.kt:487-496). That deletes the partial file, kills the job and sets the downloader state to null - but the queue row remains ACTIVE because ModelDownloader emits no CANCELLED progress event and DownloadBridge only reacts to PAUSED/FAILED/VERIFYING/etc. (Downloads.kt:243-250; DownloadBridge.kt:500-547). On the Downloads screen he then sees «جارٍ التنزيل» with a frozen bar; the queue believes a transfer is running, so every later download waits (pump waits while queue.active() != null, DownloadBridge.kt:320-338). Only an explicit «إلغاء» on that row clears it. **He thinks:** "I turned off the network and it says it is still downloading." P1-2.
4. *He changes the language.* The Activity recreates and the whole UI flips; his place in Settings is the root, which is acceptable.
5. *He tries theme packs and text size.* Both apply immediately; the design strings and notes explain the packs (SettingsScreen.kt:119-140). Good.
6. *He opens Privacy and reads the audit log.* Declared endpoints, purposes, "only when you start it", and a clear button; AI reports stay local until he shares. This is the strongest claim-to-behaviour match in the app (feature/privacy strings.xml:19-67).

**Verdict.** Settings is clean but is not the user's mental map for notifications or storage; and the offline-only switch has a state bug on the exact action its own description advertises. Language/theming/backup are fine.

**Gaps:** P1-2, P2-5. No issue found with language, theme packs or font scale.

---

## Phase 9 - Privacy page and the claims vs visible behaviour

**Expected script and claims.** The user-facing promise is repeated in three places: empty chat «لا حساب. لا سحابة. لا تتبّع.» (feature/chat strings.xml:13); onboarding «يُبقى على جهازك... لا تُرسل محادثاتك أو صوتك أو مستنداتك إلى أي خادم» and «لا يتصل التطبيق بالشبكة في الخلفية إلا لتنزيل نموذج بدأته أنت» (feature/models strings.xml:98-99); Privacy page «لا قياسات ولا تحليلات ولا إعلانات... لا يتصل التطبيق بالشبكة إلا عندما تبدأ أنت أمرًا» with the declared endpoint registry and the on-device network audit (feature/privacy strings.xml:17-39; PrivacySection.kt:43-113). Backup copy says the archive stays on the device and whom it excludes (app strings.xml:501).

**What actually ships, checked claim by claim.**
1. "No account, no cloud, no tracking." There is no account/session surface anywhere in the app; no analytics dependency or endpoint in the declared registry (feature/privacy strings.xml:30-39; core privacy stores). Consistent.
2. "No background network except a download I started." AppComposition wires a network policy, an audit log and a connectivity callback used only to resume the download queue (AppComposition.kt:218-264; DownloadBridge.onNetworkAvailable). The onboarding copy qualifies this correctly. The Library copy explains the one exception to notification delivery (app strings.xml:418-419). Consistent - except that the onboarding sentence promises a notification ("يستمر التنزيل بإشعار") without saying what happens if the user denies notification permission; the Library copy is the honest version. P2-7.
3. "Offline-only stops every new request and any running download." The request blocking is real (network policy + audit). The running-download half visibly fails to keep the queue's state truthful (phase 8, P1-2). The promise in copy is stronger than the behaviour in the Downloads screen.
4. "Your text and audio never leave the device." Lab OCR uses bundled tessdata; Lab/media/voice transcription is the on-device Whisper engine; chat is the on-device engine. The only network users are model downloads, direct links, HF search and GGUF header probes, all listed with purposes and "only when..." text (feature/privacy strings.xml:30-39). Consistent.
5. "AI reports stay on device until you share." The queue is local; the share sheet is explicit; the report dialog says «لم يُرسل شيء» (feature/privacy strings.xml:42, 54). Consistent.
6. "Policy and security links." Rows exist, but they open whatever URL is configured; the repository still carries the old root PRIVACY.md (T-001: PRIVACY.md v2 vs hosted v4, docs/71-2.2.0-release-record.md section 10). That is a documentation/release-process gap, not an in-app lie - the app opens the hosted URL when configured, and shows «غير منشورة بعد» otherwise. **User-facing impact: not observable from repo** (the hosted policy content is outside this repository). No in-app gap; note only.

**Moments.**

1. *He opens Privacy for the first time after onboarding.* The door summary already says «متصّل عند الطلب · سجل على الجهاز». He turns the switch off and reads the description before flipping it. **He feels:** "This is the page that proves the promise." Good.
2. *He opens the network audit.* It lists the declared endpoints, why each exists and when it fires, and his own logged requests (or «لا توجد طلبات شبكة مسجلة.»). **He thinks:** "I can see every request this app has made." This is unusually honest and it matches the story.
3. *He sees the AI-report row and the two policy rows.* Reports say they are local. The policy row is «فتح»; he taps it and the hosted policy opens. If it were unset he would see «غير منشورة بعد». Fine.
4. *He turns offline-only on while a model download runs.* He expects the switch to stop it. The bytes stop, but the Downloads screen keeps claiming a live download (P1-2). The privacy page itself never shows him the download's state, so the contradiction is discovered only later in Library.

**Verdict.** The privacy behaviour is the release's strongest claim-to-code match: the audit registry, the on-device processing and the local reports all survive inspection. Two copy/state mismatches remain (unqualified notification promise; offline switch's queue-state lie), one of which is a P1.

**Gaps:** P1-2 (behaviour), P2-7 (copy). T-001 and the store-screenshot gap are release-process items, not in-app journey gaps (defer).

---

## Phase 10 - Backup/restore, app restart, process death, update

**Expected script.** One local ZIP the user chooses; create/restore with a preview of what the archive holds; nothing changes before confirmation; explicit exclusions; after restore the app says to reopen it; restarts and process death never silently lose declared work; an update does not break the promise (BackupPlugin.kt:46-91, 104-224; app strings.xml:490-512; DownloadBridge load semantics; ChatStore interrupted-turn semantics).

**What actually ships.**
- Backup: create to a user-picked document named sirrak-backup-YYYY-MM-DD.sirrakbak; restore inspects the manifest first and shows version/date/file count/size, then restores or cancels; typed failures each say «لم يتغيّر شيء» (BackupPlugin.kt:159-253, 259-271; app strings.xml:502-512). Exclusions are stated in one sentence: models, speech packs, diagnostics log are not included (app strings.xml:501). After restore, the page shows counts, "settings restored" when applicable, «أغلق سِرِّك وافتحه من جديد...» and a button «إغلاق سِرِّك الآن» that finishes and kills the process after 800 ms (BackupPlugin.kt:207-215, 278-285).
- No progress surface for create/restore: while busy, the page shows «جارٍ العمل…» and disables the two rows (BackupPlugin.kt:107-109, 186). The work is launched in the page's rememberCoroutineScope (111-157), so leaving Settings disposes the page and cancels the coroutine; there is no cancel button and no "it continues in the background" contract. A long backup (large chat DB) can be interrupted by navigation with a partial archive at the picked URI and no message. P1-7.
- Restart/process death: queued downloads are durable and repaired (phase 2); a stored conversation ending on an unanswered question shows «سؤالك الأخير محفوظ دون إجابة...» with retry (feature/chat strings.xml:174; ChatScreen.kt:821-841); dictation is memory-only, so a death mid-recording loses the take silently (short; no gap); Lab results and media work in flight are not persisted (P0-2, P1-8); temporary media items are purged at app close by design and the sheet said so (P2 no-action).
- Update: there is no in-app update check, no "what's new" and no migration notice. 2.2.0 shipped GitHub-only; the Play rollout waits on founder confirmation, and store screenshots are still the 2.1.0 three-tab set (T-007, docs/71 section 10; context/docs/03-handoff.md newest entry). On an APK update the app-private model files and chats survive; queued rows can be interrupted and repaired; an onboarding-owned transfer does not (P0-1). A Play visitor who sees three tabs in the screenshots and four in the app is a store-listing mismatch, not an in-app journey defect: defer to the release owner.

**Moments.**

1. *He taps «إنشاء نسخة احتياطية».* The system picker asks where; he picks a folder; «جارٍ العمل…» shows, then «تم إنشاء النسخة.» and file count/size. **He thinks:** "I know what is inside and where it is."
2. *He restores on a fresh install.* He picks the .sirrakbak; the dialog shows version/date/files; he confirms. The page says restored, settings restored, and tells him to close the app. He taps the button. Next launch: conversations, library, documents and settings are back. Models are not - by design and stated in advance.
3. *He lands in chat with no model.* The empty state's CTA «احصل على نموذج» is the only signpost; there is no single "finish setting up this restored phone" checklist covering chat model, speech model and embedding model. P2-9.
4. *He leaves Settings while a backup is writing.* The page is disposed; the job is cancelled; he returns to an idle page and a possibly truncated file. No warning, no resume. P1-7.
5. *A process death mid-conversation.* On relaunch the transcript ends on his question with «سؤالك الأخير محفوظ دون إجابة. يمكنك توليد إجابة له الآن.» He continues. This is honest and good.
6. *An update installs.* Nothing announces what changed; the Lab tab appears (for 2.2.0 users) without a note. He explores. No in-app defect, but no orientation either: defer.

**Verdict.** Backup/restore is carefully designed around "nothing changes without a preview", and process-death semantics are unusually honest. The missing piece is that the long backup belongs to the page, and restore leaves the user with excluded capabilities and no guided finish.

**Gaps:** P1-7, P2-9. Update/store items: no-action (release owner).

---

## Gap register (ranked)

| ID | Phase | Severity | Gap | Evidence | Disposition |
|---|---|---|---|---|---|
| P0-1 | 1-2, 10 | P0 | Onboarding starts the model download directly on ModelDownloader, outside the persisted queue: after «تخطّي الآن» the transfer is invisible (Library says «لا تنزيلات جارية.»), the notification's «إلغاء» is a no-op, and there is no pause/cancel/resume or queue row to explain a process death. Known/deferred as B4 but its user-facing descendants are trust-breaking. | OnboardingScreen.kt:161-174, 217, 335-342; DownloadService.kt:53-60; DownloadBridge.kt:181-195; LibraryScreen strings.xml:376; docs/40-issue-backlog-by-tier.md:69,77; docs/33-ux-audit-1.1.0.md:37,71,110 | fix-now + needs-design (unify onboarding onto DownloadBridge; make DownloadService cancel through the owning transfer) |
| P0-2 | 7 | P0 | Lab audio (2.2.0 flagship) launches transcription from the task page's composition scope with no BackHandler; system back or leaving the page silently cancels a run of up to ten minutes with no confirmation, no partial result and no recovery. | LabAudioScreen.kt:63,92; core/design Shell.kt:126-141; docs/71 section 5 (231.9 s for a 531.7 s file) | fix-now (confirm-on-leave + app-scoped job + draft/result persistence) |
| P1-1 | 1 | P1 | Two owners import the finished file: the host ModelAdoptionCoordinator and the onboarding screen both observe INSTALLED and both call FileModelStore.importFile. Onboarding's copy ignores onFailure (only onSuccess bumps refreshKey; clear() runs unconditionally) and only the coordinator's event is rendered, in Library, never on onboarding. So a real import failure on onboarding shows the CTA again with no reason; and when onboarding wins the file-move race the coordinator's import fails and emits Event.Failed, which can later surface in Library as the false banner «تعذّر إضافة X إلى قائمة النماذج، وحُذف الملف المنزّل.» for a model that is actually installed. | OnboardingScreen.kt:254-270; ModelAdoptionCoordinator.kt:42-75; AppComposition.kt:338-350; LibraryScreen.kt:592-595, 1818-1825; app strings.xml:444-445 | fix-now (delete the screen-local adoption; render the coordinator event where the user is) |
| P1-2 | 8-9 | P1 | Offline-only cancels the active transfer by calling ModelDownloader.cancel() directly; the downloader emits no terminal progress, so the queue row stays ACTIVE: Downloads shows «جارٍ التنزيل» with a frozen bar, and later downloads queue behind a transfer that no longer exists until the row is cancelled manually. | AppComposition.kt:487-496; Downloads.kt:243-250; DownloadBridge.kt:500-547, 320-338; feature/privacy strings.xml:8 | fix-now |
| P1-3 | 6 (and 5) | P1 | Media audio transcription (and document import/indexing) is launched from the Library screen's composition scope; the screen disables every import row while the task is Working. Navigating away can cancel the job mid-transcription, leaving the task state and record status stale with no cancel and no background contract. Exact recovery not observable from repo without running. | MediaLibrarySection.kt:117, 173-188, 206-253; MediaLibrary.kt:343-449; DocumentsLibrarySection.kt:63-77 | fix-now + needs-design (move long work to app scope; expose progress/cancel/background) |
| P1-4 | 6 | P1 | Media audio transcription has no progress, no elapsed, no ETA and no cancel: only a static phase sentence while all import rows are disabled, for a job that takes minutes at the 10-minute limit. | MediaLibrarySection.kt:254-256, 888-896; media_strings.xml:22-25 | fix-now |
| P1-5 | 5 | P1 | The scope chip above the composer shows only a document's name, not «جارٍ الفهرسة…»; asking right after import can produce a "no sources" refusal or an ungrounded answer with no explanation that indexing is still running. | RagUi.kt:96-137 vs 66-73; app strings.xml:237-240; feature/chat strings.xml:108 | fix-now |
| P1-6 | 4 | P1 | After recording with no speech model the strip gives a text-only remedy and only «إغلاق»; the settings route is added only for permission failures, so the user who just spoke has no door to Settings -> الصوت. | DictationControls.kt:232-241, 411-415; feature/voice strings.xml:79 | fix-now |
| P1-7 | 8, 10 | P1 | Backup create/restore runs in the page's composition scope with only «جارٍ العمل…» and no cancel; leaving Settings cancels it, potentially leaving a truncated user-picked archive with no message. | BackupPlugin.kt:107-157, 159-164, 186; app strings.xml:494 | needs-design + fix-now |
| P1-8 | 3, 7 | P1 | On-device results are screen state only: Lab OCR edits, Lab audio transcript and edits are never persisted; a page leave or process death loses them silently. | LabOcrScreen.kt:73,93-99 (runner state); LabAudioScreen.kt:63-92; LabResultField.kt (local editor state) | needs-design (drafts/history) |
| P2-1 | 3 | P2 | The empty-state CTA «احصل على نموذج» also appears when a model is installed and selected but merely Unloaded; the row tells the user to get a model he already has, and the Library action is «حمّل النموذج». | ChatScreen.kt:428-435; feature/chat strings.xml:153; app strings.xml:462,466 | fix-now (copy/state) |
| P2-2 | 7 | P2 | Lab OCR renders «صورة أخرى» during Working; tapping it clears the preview while extraction continues (reset ignored) and no cancel exists - a control that silently discards the run. | LabOcrScreen.kt:73,93-99,158,240; LabOcrRunner reset semantics | fix-now |
| P2-3 | 7 | P2 | OCR empty result offers only «صورة أخرى», not a retry of the same image («حاول مرة أخرى» exists only for failures). | LabOcrScreen.kt states; lab strings.xml:26,34 | fix-now |
| P2-4 | 4, 6 | P2 | Missing-speech-model routes are inconsistent: Lab offers «فتح المكتبة»; Media names Settings -> الصوت in a note with no button; Dictation names Settings with no button. | LabAudioScreen.kt (lab_audio_open_library); MediaLibrarySection.kt:257-261; DictationControls.kt:411-415 | needs-design |
| P2-5 | 8 | P2 | Notifications and storage have no Settings door; both live inside Library (Downloads state card and Models storage manager), so the conventional place does not explain them. | SettingsPlugin.kt:47-93; LibraryScreen.kt:1782+; feature/models strings.xml:36-43 | needs-design |
| P2-6 | 1 | P2 | The onboarding privacy step makes the core promise with no link to the privacy policy or security disclosure; the user must finish onboarding and find Settings -> الخصوصية والبيانات to read them. | OnboardingScreen.kt:433-438; PrivacySection.kt:67-88 | needs-design |
| P2-7 | 1, 9 | P2 | Onboarding says background downloads "continue with a notification" without the Library's qualification that a denied notification permission leaves progress in-app only. | feature/models strings.xml:99 vs app strings.xml:301,418-419 | fix-now (copy) |
| P2-8 | 1 | P2 | Onboarding offers only the recommended model; storage-tight/low-RAM users cannot choose a smaller model before downloading (they must skip and find Library). | OnboardingScreen.kt step 3; strings.xml:106-113; docs/33 1.1.0 ledger | defer (by design; revisit with 2.3) |
| P2-9 | 10 | P2 | After restore excludes models, speech packs and logs, success leaves the user in chat with a single CTA and no checklist of the capabilities that must be re-added. | BackupPlugin.kt:185-221; app strings.xml:497-501; ChatScreen.kt:428-435 | needs-design |
| P2-10 | 5 | P2 | Selected-but-not-ready documents are indistinguishable above the composer (name-only chip), so "no sources" reads as a bad document rather than a pending index. | RagUi.kt:96-137; app strings.xml:237-240 | fix-now (fold into P1-5) |
| P2-11 | 4 | P2 | In HOLD mode, first-use permission grant calls start() after the finger has lifted, so recording begins unheld and continues until the mic is tapped again. | DictationControls.kt:94-99, 119-131, 173-198 | fix-now |
| P2-12 | 4 | P2 | Dictated text is appended without focusing the composer or opening the keyboard; the strip disappears and, on short screens, the result can be off-screen. | VoicePlugin.kt:74-77; ChatScreen.kt:158-165, 946-988 | needs-design |
| P2-13 | 10 | P2 | No in-app update check or "what's new"; 2.2.0 is GitHub-only, Play rollout pending, store screenshots still the 2.1.0 three-tab set (T-007); root PRIVACY.md lags the hosted policy (T-001). | docs/71-2.2.0-release-record.md section 10; context/docs/03-handoff.md newest entry | defer / no-action (release owner) |

**Totals: P0 = 2, P1 = 8, P2 = 13 (23 gaps).**

## Top 10 by user harm

1. **P0-1** - He skips the onboarding download and the app turns a real transfer into a ghost: Downloads empty, notification cancel dead, no pause, no resume. This is the founder's original "the app is bugged" moment reproduced one level deeper.
2. **P0-2** - One system back on the Lab audio task silently throws away up to ten minutes of on-device transcription; the flagship 2.2.0 feature has no survival contract.
3. **P1-1** - Two owners adopt the downloaded file: a real install failure is swallowed on onboarding (button returns, no reason), and the race can also show a false "adoption failed, file deleted" banner in Library for a model that is installed.
4. **P1-2** - Turning on offline-only (the privacy promise) leaves a phantom «جارٍ التنزيل» row that blocks every future download until he cancels it manually.
5. **P1-4** - A ten-minute media transcription runs behind one static sentence with no percent, ETA or cancel.
6. **P1-3** - Leaving Library can abandon that transcription; the row may keep saying it is working for a job that no longer is.
7. **P1-5** - Import a PDF, ask immediately, get "no sources" - the app never says "the index is still running", so he concludes his document is useless.
8. **P1-6** - He records a memo, then learns he has no speech model; the strip tells him to go to Settings but offers no door.
9. **P1-8** - Every Lab result and edit is page-local; leaving the screen or a process death loses work he cannot recover.
10. **P1-7** - A backup can be cancelled by simply navigating away, leaving a truncated archive he chose and no warning.

## What would make the journey good (fix-now bundle, in order)

1. **One download system.** Route onboarding through DownloadBridge; make DownloadService's cancel resolve the owning transfer (queue row or direct downloader); add pause/cancel and the queue row to onboarding; render ModelAdoptionCoordinator's failure on onboarding. This closes P0-1 and P1-1 and makes P2-7's copy true.
2. **A survival contract for long work.** Move Lab transcription, media transcription and document indexing to an app-scoped owner; persist drafts/results; add confirm-on-back while running, cancel, and a "still running in background" state. This closes P0-2, P1-3, P1-4, P1-8.
3. **Make the offline switch queue-correct.** Call the bridge's pause/cancel path and mark the row as interrupted/failed with copy. Closes P1-2.
4. **Put the status where the question is asked.** Scope chips carry «جارٍ الفهرسة…» and the composer explains a pending scope instead of producing "no sources". Closes P1-5/P2-10.
5. **Give every remedy its door.** Missing speech model in Dictation and Media gets the same «فتح المكتبة/الإعدادات» button Lab already has. Closes P1-6/P2-4.
6. **Small copy/state repairs:** CTA label for installed-unloaded models; OCR Working control and same-image retry; backup progress; notification promise qualification. Closes P2-1, P2-2, P2-3, P2-7, part of P1-7.

## On the next pending feature

From this seat the answer is not "pick a feature" yet: **every model-dependent feature inherits the same download path and the same screen-scoped job pattern**. 2.3's deferred translation (docs/71-2.2.0-release-record.md section 10) will download another model and run another long on-device job; shipping it on top of P0-1/P0-2 and the P1 download/long-work gaps would multiply the exact defects this audit found (a translation model download would be invisible after skip; a translation run would die on back). Recommendation: ship a 2.2.1 reliability patch with the fix-now bundle first, then open 2.3 translation with "download continuity" and "task survives navigation" as its entry criteria. If the founder insists on a feature now, the Lab task history/persistence work is the smallest feature that pays for itself and makes 2.2.0's flagship honest.

## Known/deferred findings re-verified (not re-reported as new)

- **B4** (docs/40-issue-backlog-by-tier.md:69,77): onboarding uses ModelDownloader directly and is described as "the only download path without network auto-resume"; structural fix deferred to an architecture batch. **The structural point is still true in 2.2.0** and is now measured for user harm (P0-1). One wording correction: the onboarding screen does have a foreground-only, one-shot unmetered retry (OnboardingScreen.kt:198, 226-252), so "without auto-resume" is stale; the real defect is the absent durable queue row, not a total absence of retry. I count B4 as a live gap, not a new discovery.
- **1.1.0 P0-4** (docs/33-ux-audit-1.1.0.md:37,71,110): first-run download could never succeed on mobile data; queue/HF flow fixed in 1.1.x. Re-verified: metered consent and Wi-Fi pump work (phase 2); the descendant risk moved to the unqueued onboarding path.
- **T-001** (root PRIVACY.md v2 vs hosted v4) and **T-007** (store screenshots still 2.1.0 three-tab): release-process items, not in-app journey defects; recorded in docs/71 section 10 and context/docs/03-handoff.md. Disposition: defer / release owner.
- Emulator-only limits: this audit makes no claim about real phones, thermal throttling, battery, animation smoothness, notification appearance on a real device, system permission dialog wording, or actual elapsed times beyond the release record (docs/71 sections 4-7). All such questions are **not observable from repo**.

## Method limits and honest nulls

- I did not run the app, the emulator or any test. Interaction times, animation quality and keyboard overlap are **not observable from repo**.
- The exact cancellation recovery in P1-3 depends on coroutine timing inside MediaLibrary.importFile; the *design* guarantee (no cancel, no background contract, screen-scoped job) is observable, the *final stuck state* is not. Marked P1 with needs-verification wording.
- Notification behaviour when permission is denied is inferred from the queue/notification code (DownloadResultsNotifier only reacts to queue rows; DownloadService cancel uses bridge.active) and from the Library copy; a device-level confirmation via the fresh-install-runner is recommended for P0-1.
- Arabic copy quoted verbatim from the resource files at the cited lines; English translations in the monologues are mine.

*End of report.*
