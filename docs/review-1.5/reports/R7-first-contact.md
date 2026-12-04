# R7 — Naive first contact: Abu Zaid on Sirrak 1.4.0

- Reviewer role: R7, naive first-contact reviewer (docs/53 §3 roster).
- Persona: Abu Zaid, 38, Baghdad commuter. Arabic-first, 3 GB RAM phone, metered data, low patience, no jargon. Installed the APK from a link, expecting to chat within two minutes.
- Build: signed 1.4.0 (versionCode 20), libre release, commit 2e0f488. Emulator-5556, API 36, 1080x2400 @420 dpi, system locale en-US, app language Arabic unless stated.
- Evidence: `build/ux-audit/review-1.5/pilot/` only — 48 valid screenshots + matching uiautomator dumps + `manifest.csv`. No screen recording and no interaction log exist, so every tap count is estimated from the dumps and no second value is claimed. Invalid captures were excluded (04b, 05b, 12b, 08, 20, 24, 46b, 47, 48).
- Scope: read-only. I did not run adb/emulator/Gradle/git and did not edit app, docs, or evidence.
- Persona note: PRODUCT.md's primary user (doc 04 §2.1) is 27 with a 6 GB A54-class phone; the Lead's brief overrides that to 38 / 3 GB / metered data. This report follows the brief and claims no phone-level fact beyond what the emulator showed (2.47 GB).
- Severity definitions used here (docs/53 names P0–P3 but does not define them): P0 = first contact cannot proceed by any in-product path, or a trust-breaking false promise; P1 = a core first-contact task fails or needs a guess likely to cause abandonment for a meaningful share of naive users, or one screen promises what the next screen does not show; P2 = the task is completable but costs comprehension/trust or a wasted attempt, or the screen contradicts itself; P3 = cosmetic or wording polish with no behavioral cost.
- "Structural" = the fix changes information architecture, list order/aggregation, or the import/navigation flow, not copy alone (docs/53 §4.5: structural = search/import/aggregation).

---

## 1. First-look verdict (what Abu Zaid sees, and where he stops)

1. If he takes the one big button on onboarding step 3, the path is short and honest: two «التالي» taps and «تنزيل النموذج الموصى به» start a 229 MB download whose size, fit («يتناسب مع ذاكرة جهازك ومساحته») and limited Arabic quality are stated before the tap.
2. If he takes «لاحقًا — سأحتاج نموذجًا أولًا» instead, the next screen (chat) does not contain the button onboarding just named.
3. Onboarding says: «إن تخطّيت الآن، فزر «احصل على نموذج» في المحادثة يفتح المكتبة ← النماذج.» Chat first run shows no «احصل على نموذج» anywhere; its only model element is the header chip «لا يوجد نموذج» / «غير محمّل».
4. The composer looks ready (typing surface, microphone, suggestion cards), but «إرسال» is disabled and nothing on the screen explains why.
5. The first action that does work — tapping a suggestion card — sends a question, then shows a failed turn «لا يوجد نموذج محمّل بعد.» plus «افتح المكتبة واختر نموذجًا، ثم أعد المحاولة.» So a recovery exists, but the first interaction is an error, not the promised button.
6. **Exact stop point: chat first run, seconds after onboarding — he looks for «احصل على نموذج», does not find it, sees a disabled send button, and has no labelled action to get a model.**
7. If he instead opens the Library, the first catalogue card is «Qwen2.5 1.5B Instruct» with «لن يعمل» and a big «جرّب نموذجًا أصغر» button; the recommended LFM2.5 350M (229 MB) is the third catalogue card, below the fold. The recommended model is never labelled as recommended in the Library.
8. Verdict: the designed happy path probably works; the skip path — the one a low-patience commuter is most likely to take — loses the promised door and turns his first message into an error.

---

## 2. Task walkthroughs (taps estimated from dumps; no times quoted)

No interaction recording exists, so taps are inferred from which nodes are visible/clickable in the dumps. Time-to-chat is not measurable from this pack.

| Task | Proven path (screens / dumps) | Taps (estimated) | Result | Friction | Confidence |
|---|---|---|---|---|---|
| **T1** Get a working Arabic model from onboarding screen 1 | Onboarding 1 `30-onboarding-01-ar` → «التالي» → onboarding 2 `31-onboarding-02-ar` (العربية preselected) → «التالي» → onboarding 3 `32-onboarding-03-ar` → «تنزيل النموذج الموصى به». The recommended card shows «LFM2.5 350M Instruct», «229 MB», «يتناسب مع ذاكرة جهازك ومساحته», «نموذج صغير للتعلم والتجربة: سريع، لكن جودته في العربية محدودة وقد يخطئ.» | 3 to start the download (2 × «التالي» + 1 CTA). Anything after that is not in the pack. | Model recommendation is understandable by size, fit and quality. The download-consent question in the task is answered only for the *tight* model in the pack (`17`, Qwen2.5 0.5B): «يعمل بصعوبة على هذا الجهاز» + «هل تريد التنزيل؟» + «لا» / «نزّل مع العلم». No consent dialog is captured on the recommended LFM path. Whether the download starts, finishes, and opens chat is unproven: no onboarding progress/finish state was captured. | The promised alternative («احصل على نموذج» in chat) does not exist (R7-01). If he skips, Library fronts a blocked model (R7-02). | L for start-to-chat (end state not captured); M for "recommendation understandable". |
| **T2** Find how to import something (model file, PDF, image, audio) | Model: Library `34-library-first-run-no-model-ar`, models segment is default, row «استيراد ملف GGUF» → system picker `04-import-picker-ar`. Documents/images/audio: Library → «الوسائط» `27-library-media-ar`, rows «استيراد مستند» / «استيراد صورة» / «استيراد مقطع صوتي وتفريغه» (audio disabled: «غير متاح: لا يوجد نموذج تفريغ Whisper مُنزَّل.») → picker. | 2 for a model file; 3 for a document/image/audio (Library tab → الوسائط → import row); picker selection adds taps but is system territory. | Model import is findable on the first Library screen without being told. Media imports are one segment away; all three rows are verb-labelled. Privacy/destination is explained on the Media screen: «تُنسخ الملفات إلى مساحة التطبيق الخاصة على هذا الجهاز», «ولا يغادر الصوت الهاتف», limits «50 ميجابايت» / «10 دقائق», temporary items deleted on close. Formats are not named on the import rows (R7-04); the model picker is unfiltered and shows the .gguf as "BIN file" (R7-03); documents cannot be indexed until an embedding model is imported under Settings › «متقدم» (R7-05). | Import lives in two different segments (models vs media) and the document route depends on a hidden Settings prerequisite. The format question the task asks is unanswered where the user decides. | M. |
| **T3** Find one setting (interface/answer language, offline-only, text size) | Settings root `35-settings-first-run-ar` (tab «الإعدادات») → language `37-language-ar` (اللغة، لغة الرد: العربية / English / تلقائي — لغة رسالتك); text size under «المظهر» `44-appearance-text130-ar`; offline-only under «الخصوصية والبيانات» `39-settings-privacy-first-run-ar` («وضع عدم الاتصال فقط»). | 2 to reach any of the three settings' surface; 3 to change a value. | Settings is findable in one tap from any screen; doors carry live subtitles («النظام · حجم النص 100%», «العربية», «متصّل عند الطلب · سجل على الجهاز», «نقرة · لا يوجد نموذج», «البحث الدلالي غير مهيأ», «1.4.0»). Language is the second row, plain label, and the screen explains «تغيير اللغة يعيد تحميل الواجهة ويحفظ اختيارك.» | «متقدم» is the only door whose subtitle is a technical status, not a user outcome (R7-09); the page behind it is where document Q&A is unlocked (R7-05). | H for findability; M for «متقدم» comprehension. |

---

## 3. Surface scorecards (0–4)

Scale: 0 = unusable/absent; 1 = only with guessing or a wasted attempt; 2 = works with notable comprehension/trust cost; 3 = works with minor cost; 4 = clear and complete. No surface scored 4; this is not a compliment exercise, and missing states count against a score.

| Surface | Score | One-line justification |
|---|---|---|
| Onboarding | **2 / 4** | Three honest steps with real numbers and a clear primary download action, but the first screen never states the app's name or what it does, is dense with privacy implementation jargon, and promises a chat button that is not rendered. |
| Chat first run | **1 / 4** | Strong identity and four ready Arabic prompts, but with no model there is no labelled acquisition action, no explanation for the disabled send, and the first working interaction produces an error card. |
| Library first run (after skip) | **1 / 4** | Engine state and the GGUF import row are visible, but the first catalogue card is a blocked model, the recommended model is below the fold and unlabelled, and the fit verdicts contradict their own note. |
| Import findability | **2 / 4** | Two of the three import kinds are findable on the first Library screen; the model picker is a wall of files, media formats are unnamed, and documents depend on a prerequisite hidden under «متقدم». |
| Settings findability | **3 / 4** | Six plainly named doors with live values, language/text-size/offline-only reachable in two taps; only «متقدم» is opaque before the tap. |
| Arabic RTL readability | **3 / 4** | RTL order, Arabic shaping and line wrapping hold at 100% and 130%; no clipped glyphs found in dumps 44/45; at 130% one segmented-control option loses its outline (R7-08), and the 720 px pass shows less content but no truncation. |

---

## 4. Findings (9; ordered by severity)

### R7-01 — Chat's first run has no labelled way to get the model that onboarding promised
- **Severity:** P1 (one screen promises a control the next screen does not render; the core acquisition task depends on guessing an unlabelled status chip)
- **Page / state / locale:** Chat / first run, no model / ar, RTL, light, text 100%
- **Screenshots:** `32-onboarding-03-ar.png` (promise), `33-chat-first-run-no-model-ar.png` (reality)
- **Dumps:** `32-onboarding-03-ar.xml`, `33-chat-first-run-no-model-ar.xml`
- **code_ref:** `app/src/main/java/app/sirrak/Panels.kt:86-95` (with no selected model the chip navigates to the Library and the doorway sheet — which contains the only CTA — is bypassed); `Panels.kt:246-257` (the CTA exists only inside that bypassed sheet); `app/src/main/res/values/strings.xml:372` (`engine_download_cta`), `:50` (`engine_no_model`); `feature/models/src/main/java/app/sirrak/feature/models/OnboardingScreen.kt:471` + `feature/models/src/main/res/values/strings.xml:109`; `feature/chat/src/main/java/app/sirrak/feature/chat/ChatScreen.kt:353-365` (suggestion cards send immediately); `feature/chat/src/main/java/app/sirrak/feature/chat/ChatStore.kt:592-598` (no-model turn becomes a failed turn); `ChatScreen.kt:1165-1170` + `feature/chat/src/main/res/values/strings.xml:18,133`
- **string_ref (dumps 32/33):** onboarding — «إن تخطّيت الآن، فزر «احصل على نموذج» في المحادثة يفتح المكتبة ← النماذج.» Chat — «لا يوجد نموذج» + «· ⁨غير محمّل⁩» (dump carries bidi isolates around غير محمّل), «مساعدك الخاص، يعمل على جهازك ولا يغادره.», «جرّب أن تسأل», «إرسال» (dump `enabled=false`), and no text node «احصل على نموذج» anywhere on the screen.
- **Category:** onboarding→chat hand-off / acquisition affordance / copy-to-UI mismatch
- **User consequence:** The one instruction he was given points to a button that is not on the screen. He types, cannot send, and sees no labelled action; the intended door is a status pill that reads as information, not a button. If he taps a suggestion card he gets a failed turn before discovering «فتح المكتبة» — a wasted first message and a first impression of an error.
- **Proposed change:** Add a visible primary button «احصل على نموذج» to the chat no-model empty state (same label as onboarding), plus one line «لا يمكن إرسال أي سؤال قبل تنزيل نموذج» (already written on onboarding step 3 but absent from chat). Keep the chip as a shortcut. Do not rely on the failure card as the first-run teaching moment.
- **Simple vs advanced:** Simple (first-run surface); no advanced counterpart.
- **Effort:** S
- **Confidence:** H that the promised control is absent; M on abandonment (tap/abandon behaviour is not in the pack).
- **Falsification test:** Fresh install → skip → hand the phone to a first-time Arabic user and ask "get a model to work". If they find the chip or the Library tab unaided within ~10 seconds, the "no visible door" part weakens to a copy-only mismatch; the missing «احصل على نموذج» label still fails.
- **Structural:** no (copy + one button; the chip already navigates).
- **Needs phone:** yes (tap behaviour, first-run abandonment, error-card rendering were not captured).

### R7-02 — After skipping, the Library fronts a blocked model and buries the recommended one; "try smaller" leads to a dialog whose only labelled button is «لا»
- **Severity:** P1 (skip-path acquisition depends on a guess; the recovery dialog reads as a refusal)
- **Page / state / locale:** Library › Models / first run with no model / ar, RTL, light, 100%
- **Screenshots:** `34-library-first-run-no-model-ar.png`, `16-smaller-models-dialog-ar.png`
- **Dumps:** `34-library-first-run-no-model-ar.xml`, `16-smaller-models-dialog-ar.xml`
- **code_ref:** `app/src/main/assets/catalog/models_catalogue.json:5-6` (Qwen2.5 1.5B is entry 1) vs `:59-60` (LFM2.5 350M is entry 3); `app/src/main/java/app/sirrak/LibraryScreen.kt:836-856` (renders catalogue in that order), `:609-627` (smaller-models dialog + onDownload), `:720-725` (each row is a SettingsRow whose click starts the download), `:745-750` (confirm button is `library_fit_cancel` = «لا»); `app/src/main/res/values/strings.xml:320` (`library_fit_ram_reason`), `:327` (`library_fit_try_smaller`), `:328` (`library_fit_smaller_title`), `:338` (`library_fit_cancel`)
- **string_ref (dumps 34/16):** first card — «Qwen2.5 1.5B Instruct», «لن يعمل», «يحتاج نحو 1,421 م.ب من الذاكرة، والمتاح الآن نحو 883؛ جرّب نموذجًا أصغر.», «جرّب نموذجًا أصغر». Dialog — «نماذج أخف تعمل هنا», «هذه النماذج تحتاج ذاكرة أقل من النموذج الذي لن يعمل. الأرقام تقديرية من الذاكرة المتاحة الآن.», rows «LFM2.5 350M Instruct» / «229 MB», «SmolVLM 500M Instruct» / «437 MB», «Qwen2.5 0.5B Instruct» / «491 MB», and the only button «لا».
- **Category:** catalogue aggregation/ordering + recovery affordance
- **User consequence:** He skipped the download, so the Library is his second chance. Its first card says the first model will not run and offers «جرّب نموذجًا أصغر»; that dialog lists lighter models with numbers but no visible action word — the rows are tappable (dump shows three clickable row containers), yet the only labelled button is «لا». A button-reading, low-patience user cancels and concludes nothing works, while the model he was recommended 30 seconds earlier is below the fold and never marked «موصى به».
- **Proposed change:** (a) In Library with no model installed, pin the recommended-for-this-device entry first with a plain «موصى به لجهازك» chip and its 229 MB/fit numbers; move blocked entries below. (b) In the smaller-models dialog, give each row a visible download action («تنزيل» / «تنزيل ‎229 MB‎») instead of an unlabelled row, and relabel the dismiss button from «لا» to «إغلاق» so the only button does not read as the answer to the offer.
- **Simple vs advanced:** Simple (recommendation + one-tap download); fit numbers and estimates stay as secondary detail.
- **Effort:** M
- **Confidence:** H for the layout/order and for the dialog's visible labels; M for whether users tap the rows (tap outcome not captured).
- **Falsification test:** Fresh install → «لاحقًا» → Library: if the recommended LFM card is visible in the first viewport (dump 34 shows only Qwen 1.5B and the top of Qwen 0.5B), or if the dialog row visibly reads as a download action in the capture (16 shows no such label), the finding weakens.
- **Structural:** yes (catalogue ordering/aggregation + recovery flow).
- **Needs phone:** yes (whether users tap the unlabelled rows).

### R7-03 — "Import GGUF file" opens an unfiltered system file list where the model is labelled "BIN file", with no in-app guidance
- **Severity:** P1 (a naive user must identify a Latin-named "BIN file" among images/JSON/MP4/ZIP; a wrong pick can take him out of Sirrak)
- **Page / state / locale:** Library › Models › import → system picker / ar app, system en, RTL app, LTR picker
- **Screenshots:** `34-library-first-run-no-model-ar.png` (entry point), `04-import-picker-ar.png` (picker)
- **Dumps:** `34-library-first-run-no-model-ar.xml`, `04-import-picker-ar.xml`
- **code_ref:** `app/src/main/java/app/sirrak/LibraryScreen.kt:511` (`picker.launch(arrayOf("*/*"))`), `:252-264` (OpenDocument + import, no pre-check beyond the stream); `app/src/main/res/values/strings.xml:281` (`library_import_gguf`)
- **string_ref (dumps):** Library — «استيراد ملف GGUF». Picker (system UI, English) — «Files in Downloads», «exif6-valid.jpg … JPG image», «import-useronly.json … JSON document», «arabic-char-chat-28m-q8_0-guard.gguf … BIN file», «with-audio.mp4 … MP4 video», «bundle.zip … ZIP archive».
- **Category:** import flow / file identification
- **User consequence:** The app's own row promises a GGUF file; Android shows the GGUF as an unknown "BIN file" and offers everything else in the folder. Nothing in Arabic explains what to pick, where it is, or what happens if he picks wrong. The pack's README records that a wrong pick (JSON) was handed to a third-party converter app, i.e. the flow can leave Sirrak entirely (recorded as a navigation note, not a valid capture).
- **Proposed change:** Before launching the picker, show one short Arabic sheet inside Sirrak: the system browser will open; choose the file ending in `.gguf` (Android may label it "BIN file"); if unsure, cancel and download a model from the catalogue instead. After the pick, validate the extension/size in-app and keep failures inside Sirrak with a local message; never hand the URI to another app.
- **Simple vs advanced:** Simple (same flow, one explanatory sheet); advanced users keep the raw picker with no extra steps.
- **Effort:** M
- **Confidence:** H for the unfiltered picker and "BIN file" label (dump + code); M for the wrong-pick consequence (README note, invalid capture 48).
- **Falsification test:** Tap «استيراد ملف GGUF» on a device with mixed Downloads; if the picker shows only `.gguf` files (dump 04 disproves) or the app rejects a non-GGUF pick in-app without leaving the app (not captured), the claim weakens.
- **Structural:** yes (import acquisition flow).
- **Needs phone:** yes (touch picker, third-party hand-off).

### R7-04 — Import rows never name the formats; supported document formats appear only in a hidden empty state
- **Severity:** P2 (the import task is possible, but the decision "will my file work?" cannot be answered where it is made)
- **Page / state / locale:** Library › Media / import actions visible; Library › Models / no model; ar, RTL, light, 100%
- **Screenshots:** `27-library-media-ar.png`, `34-library-first-run-no-model-ar.png`
- **Dumps:** `27-library-media-ar.xml`, `34-library-first-run-no-model-ar.xml`
- **code_ref:** `app/src/main/java/app/sirrak/MediaLibrarySection.kt:183-223` (three rows + MIME launches at `:191`, `:204`, `:220`); `app/src/main/res/values/media_strings.xml:12-14` (row labels), `:16` (limits/storage note); model row `app/src/main/res/values/strings.xml:281`; document formats exist only in `app/src/main/res/values/strings.xml:187` and `feature/chat/src/main/res/values/strings.xml:82` (empty-state sentences)
- **string_ref (dumps 27/34):** «استيراد مستند», «استيراد صورة», «استيراد مقطع صوتي وتفريغه», «الحد الأقصى للملف 50 ميجابايت، وللمقطع الصوتي 10 دقائق. تُنسخ الملفات إلى مساحة التطبيق الخاصة على هذا الجهاز.», «استيراد ملف GGUF». The only screen in the pack that names PDF/Markdown/DOCX/EPUB is the chat document sheet's string (not captured); images and audio formats are never named anywhere.
- **Category:** import comprehension / format disclosure (docs/53 §4.4 hypothesis: one import decision sheet naming formats)
- **User consequence:** A commuter with a PDF on his phone cannot tell from «استيراد مستند» whether PDF, DOCX or EPUB is supported; a user with a voice note cannot tell which audio formats work. He tries, or he gives up, at the moment the app could answer in one line.
- **Proposed change:** Add one one-line format gloss under each import row (documents: PDF · Markdown · TXT · DOCX · EPUB; images: JPG · PNG · WebP; audio: the supported container formats plus "10 min / 50 MB"), or a single «ماذا يمكنني أن أستورد؟» sheet reached from the same rows. Keep it on the simple surface; advanced format/quant detail stays out.
- **Simple vs advanced:** Simple.
- **Effort:** S–M
- **Confidence:** H (absence at the point of action, verified by full dump text of 27 and 34).
- **Falsification test:** Search every first-contact screen state reachable without guessing for a format list next to the import action; if one appears on the media screen's expanded document section before the picker, the claim narrows to "not visible on the import row" but survives.
- **Structural:** yes (adds the import decision surface docs/53 §4.4 asks for).
- **Needs phone:** no.

### R7-05 — Document Q&A needs a `.litertlm` embedding model imported under «متقدم», and the import path never says so
- **Severity:** P2 (import succeeds/attempts, then the "ask your documents" capability fails; recovery exists but is hidden and jargon-named)
- **Page / state / locale:** Library › Media (import rows), Chat empty state, Settings root, Settings › متقدم first run; ar, RTL, light, 100%
- **Screenshots:** `27-library-media-ar.png`, `33-chat-first-run-no-model-ar.png`, `35-settings-first-run-ar.png`, `38-settings-advanced-first-run-ar.png`
- **Dumps:** `27-library-media-ar.xml`, `33-chat-first-run-no-model-ar.xml`, `35-settings-first-run-ar.xml`, `38-settings-advanced-first-run-ar.xml`
- **code_ref:** `app/src/main/java/app/sirrak/RagPlugin.kt:59-77` (the «متقدم» door and its status summary), `:80-87` (page), `:138-204` (embedding section/import); `app/src/main/java/app/sirrak/MediaLibrarySection.kt:183-223` (media import rows, no embedding mention); `feature/chat/src/main/java/app/sirrak/feature/chat/ChatStore.kt:227` (`documentsAvailable` requires embedding ready), `core/rag/src/main/java/app/sirrak/core/rag/RagModels.kt:185`; `feature/chat/src/main/java/app/sirrak/feature/chat/RagUi.kt:224-229` (picker shows the missing-embedding sentence); strings `app/src/main/res/values/strings.xml:42` (`البحث الدلالي غير مهيأ`), `:165` (`استيراد نموذج تضمين (‎.litertlm‎)`), `feature/chat/src/main/res/values/strings.xml:81` (`لا يمكن فهرسة المستندات قبل استيراد نموذج التضمين من الإعدادات.`), `:88` (`بانتظار نموذج التضمين`)
- **string_ref (dumps):** Media — «استيراد مستند»، privacy/limits notes, no embedding mention. Chat — «اسأل مستنداتك». Settings root — «متقدم» / «البحث الدلالي غير مهيأ». Advanced — «حالة نموذج التضمين», «غير مستورد», «استيراد نموذج تضمين (‎.litertlm‎)», «المستندات المفهرسة», «لا مستندات جاهزة · 0 بانتظار الفهرسة».
- **Category:** import prerequisite placement / aggregation of document capability
- **User consequence:** He imports a PDF (the media rows invite exactly that), then finds that asking about it requires a second, different model file he must find and download himself, imported from a page whose root label is jargon. The prerequisite is not visible on the import screen, so the natural conclusion is that the import or the app failed. (The chat attachment string also points to «تبويب المكتبة» while the embedding import actually lives under Settings › متقدم — `feature/chat/src/main/res/values/strings.xml:62` vs `RagPlugin.kt:59-87`; that string is not visible in any captured screen, so it is code-derived only and is not counted as visual evidence.)
- **Proposed change:** On the Media screen, under «استيراد مستند», add one line: «لفهرسة المستندات والسؤال عنها: استورد نموذج التضمين من الإعدادات ← متقدم.» Rename the Settings root subtitle from the status «البحث الدلالي غير مهيأ» to the outcome it controls («فهرسة مستنداتك والسؤال عنها»). In chat, when documents are unavailable, say the same thing before the user picks files, not after. Fix the attachment copy to name Settings › متقدم.
- **Simple vs advanced:** Simple gets the one-line prerequisite; the embedding import, licence note and `.litertlm` jargon stay advanced.
- **Effort:** M
- **Confidence:** H for the strings/routes/screens; M for the exact failure state (no capture of a successful PDF import without embedding; README lists the import-error state as not captured).
- **Falsification test:** Fresh install → import a PDF from Media → ask about it in chat. If the app answers from the PDF without any embedding import (i.e. `documentsAvailable` is not actually required in this build), the finding is false. If the chat sheet shows the embedding sentence, the finding holds.
- **Structural:** yes (prerequisite placement + document aggregation).
- **Needs phone:** no.

### R7-06 — The fit chip and the explanation below it contradict each other on the same card
- **Severity:** P2 (the user cannot tell whether the model will run; the screen argues with itself on the decision surface)
- **Page / state / locale:** Library › Models / catalogue scrolled / ar, RTL, light, 100%
- **Screenshots:** `02-library-models-catalogue-ar.png`
- **Dumps:** `02-library-models-catalogue-ar.xml`
- **code_ref:** `app/src/main/java/app/sirrak/LibraryScreen.kt:1169` (status pill), `:1171-1177` (first reason rendered directly under the pill), `:1529-1542` (`fitReasonText` maps ARCHITECTURE_UNKNOWN to the "cannot judge" sentence); strings `app/src/main/res/values/strings.xml:317` (`يعمل بصعوبة`), `:325` (`لم يتحقّق التطبيق من بيانات هذا الملف بعد، فلا يمكن الحكم.`), `:321` (`الحالة محسوبة من الذاكرة المتاحة الآن.`), `:320` (`library_fit_ram_reason`)
- **string_ref (dump 02):** On **Qwen2.5 0.5B Instruct**: «يعمل بصعوبة» directly above «لم يتحقّق التطبيق من بيانات هذا الملف بعد، فلا يمكن الحكم.» On **LFM2.5 350M Instruct** and **SmolVLM 500M Instruct**: «غير متحقَّق» above the same sentence. All three also say «الحالة محسوبة من الذاكرة المتاحة الآن.»
- **Category:** state aggregation / trust in fit numbers
- **User consequence:** One card says the app has judged the model (works with difficulty) and immediately says it cannot judge it. Across three cards the same "cannot judge" sentence sits under two different verdicts. A naive user reads this as the app guessing; the memory numbers he is supposed to trust lose authority.
- **Proposed change:** Make the pill and the reason use the same axis. If the footprint estimate supports a verdict, show the RAM numbers and a caveat that the file itself was not inspected: e.g. «يعمل بصعوبة — التقدير من حجم الملف؛ لم يُفحص الملف بعد.» If the architecture is unknown and the verdict is therefore UNKNOWN, do not show a verdict pill for it. Never render "cannot judge" as the primary reason under a TIGHT/RUNS pill.
- **Simple vs advanced:** Simple (one sentence per card); advanced detail (estimate provenance) stays on the model detail page.
- **Effort:** S
- **Confidence:** H (visible in the captured card; same string constant at code line 1540).
- **Falsification test:** Re-open the Library on a full profile; if the Qwen 0.5B card no longer pairs a TIGHT pill with the ARCHITECTURE_UNKNOWN sentence (screenshot 02 shows it does), the finding is false.
- **Structural:** no (state-label mapping + copy).
- **Needs phone:** no.

### R7-07 — The first five seconds never say what the app is; step 1 is a privacy essay with implementation jargon
- **Severity:** P2 (identity and purpose are missing at the moment the user decides whether to trust and continue; the skip it invites leads to R7-01)
- **Page / state / locale:** Onboarding / step 1 of 3 / ar, RTL, light, 100%
- **Screenshots:** `30-onboarding-01-ar.png`
- **Dumps:** `30-onboarding-01-ar.xml`
- **code_ref:** `feature/models/src/main/java/app/sirrak/feature/models/OnboardingScreen.kt:431-440` (`PrivacyStep`: title + note + a "models" section with three notes); strings `feature/models/src/main/res/values/strings.xml:97-101` (copy), `:113` (`تخطّي الآن`); skip wired at `OnboardingScreen.kt:317-338`; the chat surface's identity line lives only in `feature/chat/src/main/res/values/strings.xml:12`
- **string_ref (dump 30):** «1 من 3», «خصوصيتك أولًا», «سِرّك يبقى على جهازك: لا حساب، لا تتبّع، ولا تُرسل محادثاتك أو صوتك أو مستنداتك إلى أي خادم.», «النماذج», «تعمل النماذج على الجهاز وتُخزَّن في مساحة التطبيق الخاصة.», «لا يتصل التطبيق بالشبكة في الخلفية إلا لتنزيل نموذج بدأته أنت؛ يستمر التنزيل بإشعار بعد مغادرة التطبيق. غير ذلك: لا اتصال إلا عند طلبك — بحث Hugging Face أو فحص ترويسة ملف.», «لا تتبّع ولا إحصاءات استخدام.», «التالي», «تخطّي الآن».
- **Category:** onboarding copy / first impression / identity
- **User consequence:** The screen answers "is it private?" before "what is it, and what do I do first?". There is no app name or logo and no sentence saying Sirrak is an Arabic chat/document/voice assistant; «سِرّك» appears only inside a sentence about the user's secret. A commuter with low patience and no context sees a long privacy lecture with «Hugging Face» and «فحص ترويسة ملف», and the visible «تخطّي الآن» is an easy exit that drops him into the no-model chat.
- **Proposed change:** Put identity first on step 1: brand line «سِرِّك — مساعد عربي يعمل دون إنترنت» plus one line naming what he can do («محادثة، مستندات، صوت — كل شيء على جهازك»). Keep the plain privacy promise; move the Hugging Face/GGUF-header exceptions to the Privacy & data page (they are already stated there in `39-settings-privacy-first-run-ar`: «لا يتصل التطبيق بالشبكة إلا عندما تبدأ أنت أمرًا: تنزيل نموذج، أو البحث في Hugging Face وفتح مستودع، أو فحص ترويسة GGUF.»), where a user who cares can read them. Keep the three-step arc.
- **Simple vs advanced:** Simple (identity line); advanced (technical exception detail lives in Settings › الخصوصية والبيانات).
- **Effort:** S
- **Confidence:** H that no app-name/purpose line exists on the captured screen; M on the 5-second interpretation (no user test).
- **Falsification test:** Show screenshot 30 to first-time Arabic users for 5 seconds and ask what the app does; if they answer "Arabic assistant that works on the device" from this screen alone, the identity claim weakens (the jargon point may remain).
- **Structural:** no (copy + order inside one step).
- **Needs phone:** yes (5-second comprehension test).

### R7-08 — At 130% text size the segmented controls lose one segment's outline, so an option looks detached
- **Severity:** P3 (visual/affordance cost at the maximum supported text size; the segment is still tappable per the dump)
- **Page / state / locale:** Settings › المظهر (mode control) and Library › Models (segment control) / app text 130% / ar, RTL, light
- **Screenshots:** `44-appearance-text130-ar.png`, `45-library-models-text130-ar.png` (compare `36-appearance-ar.png`, `34-library-first-run-no-model-ar.png` at 100%)
- **Dumps:** `44-appearance-text130-ar.xml`, `45-library-models-text130-ar.xml`, `36-appearance-ar.xml`, `34-library-first-run-no-model-ar.xml`
- **code_ref:** `core/design/src/main/java/app/sirrak/core/design/Settings.kt:125-171` (`SettingsChoiceRow` → `SingleChoiceSegmentedButtonRow` + per-item `SegmentedButton` shapes), `app/src/main/java/app/sirrak/LibraryScreen.kt:419-444` (same row for the three Library segments); inactive segments are transparent with an `outline` border (`Settings.kt:152-157`)
- **string_ref (dumps 44/45, 36/34):** 130% Appearance — «الوضع», «نهاري», «ليلي», «النظام»; the pill around «النظام» and the box around «ليلي» are drawn, «نهاري» floats to their right with no outline and no container. 130% Library — «الوسائط», «التنزيلات», «النماذج»; «الوسائط» floats left of the boxed «التنزيلات», selected pill «النماذج» is at the right. At 100% (`36`, `34`) all three options sit inside one continuous pill.
- **Category:** text-scaling / component rendering
- **User consequence:** A low-vision user who chose the app's largest text size sees a primary navigation control (Library segments) and the theme-mode control rendered as a stray pill, one boxed option and one floating word. The floating option still taps (dump 44 shows its clickable container), but it looks unselectable, and the control looks broken on the screen where he is trying to make the UI bigger.
- **Proposed change:** Make the segmented control scale safely: fix the row/item height or let all segments share the same measured height, keep the outline/border on every segment including the outer one, and verify at 130% on both surfaces. This is a shared-component fix (`SettingsChoiceRow` and the Library segment row), not a per-screen patch.
- **Simple vs advanced:** Simple (shared component).
- **Effort:** S
- **Confidence:** H for the rendering difference (screenshots 44/45 vs 36/34); cause not proven from stills.
- **Falsification test:** Render both controls at 130% on the emulator; if the outer segment's outline is present (or the capture was taken mid-transition), the finding is false.
- **Structural:** no (component rendering).
- **Needs phone:** yes (verify on device at 130%, and at 200% for R8's pass).

### R7-09 — Settings' «متقدم» door is described by a jargon status, not by what it does
- **Severity:** P3 (the page is reachable and coherent once opened; the cost is that a naive user cannot predict or recognise it)
- **Page / state / locale:** Settings root `35-settings-first-run-ar`; Settings › متقدم `38-settings-advanced-first-run-ar`; ar, RTL, light, 100%
- **Screenshots:** `35-settings-first-run-ar.png`, `38-settings-advanced-first-run-ar.png`
- **Dumps:** `35-settings-first-run-ar.xml`, `38-settings-advanced-first-run-ar.xml`
- **code_ref:** `app/src/main/java/app/sirrak/RagPlugin.kt:59-77` (door label `settings_advanced_title`, summary `settings_advanced_door_semantic_missing`); strings `app/src/main/res/values/strings.xml:41` (`متقدم`), `:42` (`البحث الدلالي غير مهيأ`), `:156` (`مستنداتك ومحرك البحث الدلالي`), `:165` (`استيراد نموذج تضمين (‎.litertlm‎)`)
- **string_ref (dumps 35/38):** root — «متقدم» / «البحث الدلالي غير مهيأ»; page — «متقدم», «مستنداتك ومحرك البحث الدلالي», «حالة نموذج التضمين», «غير مستورد», «استيراد نموذج تضمين (‎.litertlm‎)», «المستندات المفهرسة», «لا مستندات جاهزة · 0 بانتظار الفهرسة».
- **Category:** settings IA / door summary copy
- **User consequence:** On the root, «متقدم» + a status sentence reads like an error ("semantic search not set up") or developer jargon, not like "the place where I make my documents answerable". The one capability it unlocks (T2's document Q&A) is therefore not discoverable from the summary. Once inside, the page is narrow and coherent, so this is not a junk drawer — the label is the problem.
- **Proposed change:** Replace the root summary with the user outcome: «فهرسة مستنداتك والسؤال عنها» (and when an embedding model is installed, keep the current model name as the live value). Leave the word «متقدم» as the door name (it is conventional) and keep the page content as is.
- **Simple vs advanced:** Advanced (the page), but the summary must speak simple Arabic.
- **Effort:** S
- **Confidence:** H (visible strings); M for whether the wording actually blocks discovery (covered structurally by R7-05).
- **Falsification test:** Ask first-time Arabic users what they expect behind «متقدم» from screenshot 35; if they say documents/semantic search without opening it, the wording cost is lower than claimed.
- **Structural:** no (copy).
- **Needs phone:** no.

---

## 5. Structural summary

Four findings are structural in the docs/53 §4.5 sense (search/import/aggregation), meeting the Gate 1 requirement of at least two:

1. **R7-02 — catalogue aggregation/order.** The one model the app recommends on onboarding is third in the catalogue (asset order: Qwen 1.5B, Qwen 0.5B, LFM 350M, SmolVLM 500M, Llama 1B), unlabelled as recommended, and the skip-path landing screen opens on a blocked card whose "try smaller" recovery hides its downloads behind unlabelled rows.
2. **R7-03 — model-import acquisition flow.** One visible entry, no filter, no in-app explanation of what a GGUF is or that Android shows it as "BIN file"; the flow can leave the app on a wrong pick.
3. **R7-04 — import decision surface.** Formats are never named where the import is chosen; docs/53 §4.4's "visible import naming the formats" exists only as scattered empty-state sentences.
4. **R7-05 — prerequisite placement/aggregation.** Document Q&A silently depends on a second model (`.litertlm` embedding) that lives under a jargon-named Settings door; the import path never discloses it.

Pattern behind them: the first-contact path assumes the user takes the onboarding download CTA. Every step that "explains later" — the chat door, the recommended model, the formats, the embedding prerequisite — is placed after the decision point it should inform. The visual identity and the fit numbers are strong; the acquisition chain is where a naive user is asked to infer.

Gate 1 evidence check: 9 findings, 4 structural, each with screenshot(s) + dump(s) + exact Arabic string(s) + `file:line`. T1 taps (3 to start the download) are reproducible from dumps 30–32; T2/T3 paths from dumps 34/27/35/37/39/44. Times cannot be reproduced because no recording or interaction log exists — the README says so and this report does not claim seconds.

---

## 6. What this evidence cannot tell you

- **No interaction log, no screen recording.** Tap counts are inferred from visible/clickable nodes in the dumps and are marked "estimated"; time-to-chat, time-to-first-token and download duration are not measured and not quoted. T1's end state (download starts, finishes, model loads, chat opens) cannot be proven from this pack.
- **The onboarding download aftermath is not captured.** There is no screenshot of progress/finish inside onboarding, nor of the licence-accept and metered-data dialogs the code puts before the transfer (`OnboardingScreen.kt:375-428`). The pack's download states (18, 18b, 19, 22–26) are the Library path for Qwen 2.5 0.5B, not the recommended LFM path.
- **The chat no-model interaction is not captured.** Tapping the chip, tapping a suggestion, the failed-turn card, and the disabled-send experience are code-derived (ChatStore/ChatScreen/Panels), not screenshots. R7-01's abandonment claim therefore carries M confidence.
- **The smaller-models dialog row tap is not captured.** The rows are clickable per dump 16 and wired to `onDownload` in code, but no screenshot shows the result; "rows look unlabelled" is visual, "tap starts download" is code-derived.
- **Picker labelling note conflicts with evidence.** `manifest.csv` calls 04 a "GGUF MIME filter", but the dump and the code (`arrayOf("*/*")`) show an unfiltered picker. I treated the dump + code as authoritative; if the manifest note is right for another build, R7-03 changes shape.
- **Document import end states are missing.** No capture of a successful PDF import without an embedding model, of «بانتظار نموذج التضمين» in the documents list, or of the import-error state inside Sirrak (invalid capture 48 is a navigation note, not usable evidence). R7-05 rests on captured screens (27, 33, 35, 38) plus strings and code.
- **Lapis Night was not judged.** 36b/40 were taken with mode = النظام while the emulator was in light mode, so the captured "Lapis Night" screens are pale, not dark. I cannot judge night readability or contrast from this pack; a dark-mode capture is missing.
- **130% is the maximum app text size captured.** 200% belongs to R8; nothing here covers it. The 720x1280 pass (46) shows only the top of the Library; 46b is invalid, so no small-screen scrolled/import flow was reviewed. No truncation was found in 46, but the catalogue starts below the fold.
- **No real phone.** Touch comfort, brightness, metered-data behaviour, notification-permission dialogs, TalkBack order and thermals are untested; findings that depend on them are flagged "needs phone". Emulator RAM reads 2.47 GB, not the brief's 3 GB; I make no claim about Abu Zaid's actual phone memory, only about what onboarding showed.
- **Memory numbers drift between states** (883 / 838 / 795 / 854 MB "available now"); this is consistent with live free-memory readings, not a defect, but it means no single number should be quoted as "the" device budget.
- **Not reviewed at all:** Downloads segment, model detail page, Hugging Face search/repo flow beyond the picker notes, English LTR states beyond a consistency glance, and the demo/offline-only dialogue for downloads. Those need other reviewers or new captures.

*Report path: `build/ux-audit/review-1.5/reports/R7-first-contact.md`. Findings: 9. Structural: 4. Stop point: chat first run, looking for the promised «احصل على نموذج» button that onboarding named and the chat screen does not render.*
