# Fresh-install evidence record — Sirrak 2.2.0 on emulator-5558

- **Seat:** fresh-install device runner (the only seat allowed to use adb).
- **Date of run:** 2026-12-11, host clock Asia/Baghdad (+03:00). Capture timestamps below are host file times; the emulator status bar in the screenshots shows the same wall-clock hour.
- **Artifact:** `app/build/outputs/apk/libre/release/app-libre-release.apk` (163,209,418 B, mtime 2026-12-11 11:07:02) — **not reinstalled**; the already-installed package was verified as 2.2.0/29 and used as-is.
- **Device:** emulator serial `emulator-5558`, AVD `sirrak36`, 720×1280 physical, 320 dpi, API 36, x86_64.
- **Evidence class:** emulator observation only. No physical phone existed for this run; nothing here is a phone, thermal, battery or real-camera claim (docs/60-emulator-only-evidence.md:1-6).
- **Rule compliance:** no model downloaded, no network used, no camera/gallery/audio exercised, no app or source file edited, no git command that writes. Two `pm clear app.sirrak` calls were made (documented below), both against the app's own data, no other package touched.

## 0. Summary of what the device actually showed

1. The one-time onboarding is three steps, Arabic RTL, with «التالي» / «تخطّي الآن»; step 3's primary action («تنزيل النموذج الموصى به») is **below the first viewport** at 720×1280 and the top of step 3 shows no clickable control at all.
2. Skipping («تخطّي الآن» on step 1, or «لاحقًا — سأحتاج نموذجًا أولًا» on step 3) lands on the chat empty state, and **the chat now renders a visible primary button «احصل على نموذج»** — the 1.5.0 complaint that onboarding named a control the chat did not render is not reproducible in 2.2.0.
3. Tapping «احصل على نموذج» opens Library › Models. The first viewport of that screen shows the engine card, the GGUF import row, two empty-state lines, the «للتنزيل» header and a notification note — **no catalogue card is visible**; the first card appears only after a swipe.
4. In Library › Models the first catalogue card is «LFM2.5 350M Instruct» with «يعمل» and «مناسب لجهازك»; the second is «Qwen2.5 0.5B Instruct» with «يعمل»; a later card («SmolVLM 500M Instruct») shows «غير متحقَّق» with the "cannot judge" sentence.
5. The Lab is a fourth bottom tab with exactly two task cards («استخراج النص من صورة», «تحويل ملف صوتي إلى نص»), both marked «جاهز»; the audio card's limits line already says it needs a model from the Library.
6. **Defect observed:** on the audio task's missing-model page the only action is «فتح المكتبة»; tapping it does **not** open the Library — the device returns to the Lab task list within 700 ms and stays there. This is reproducible; exact steps, timing and code home are in §5 and §11.

---

## 1. Environment and release identity

Commands and their observed output:

| Check | Command | Observed |
|---|---|---|
| Device visible | `& $adb devices -l` | `emulator-5558  device product:sdk_phone64_x86_64 model:Android_SDK_built_for_x86_64 device:emu64x` |
| Package version | `& $adb -s emulator-5558 shell dumpsys package app.sirrak` | `versionName=2.2.0`, `versionCode=29 minSdk=28 targetSdk=36` |
| Install identity | same | `firstInstallTime=2026-12-11 11:33:51`, `lastUpdateTime=2026-12-11 11:33:51`, `installerPackageName=null` |
| Screen | `adb shell wm size` / `wm density` | `Physical size: 720x1280` / `Physical density: 320` |
| System locale | `settings get system system_locales` | `en-US` (the app UI is Arabic by its own default, not by system locale) |
| Screen capture method | `adb shell screencap -p /sdcard/<name>.png` then `adb pull` | binary-safe pull; no text redirection used |
| UI tree method | `adb shell uiautomator dump /sdcard/<name>.xml` then `adb pull` | parsed as XML for exact strings and bounds |

**Deviation from the mission premise:** when this seat started, `adb devices` listed no device and no emulator process was running. The emulator was therefore booted with the command this repository records for `sirrak36` (docs/60-emulator-only-evidence.md:24-28):

```
& 'C:\Android\Sdk\emulator\emulator.exe' -avd sirrak36 -port 5558 -no-window -no-audio -no-boot-anim -gpu host -no-snapshot-save
```

`adb -s emulator-5558 wait-for-device` completed, and `getprop sys.boot_completed` returned `1`; logcat shows the boot completing at 13:23:4x. Nothing was downloaded by this boot.

---

## 2. Exact command sequence used for captures

Every capture used the same pair, so the pattern is shown once:

```
$adb = 'C:\Android\Sdk\platform-tools\adb.exe'
$s   = 'emulator-5558'
$dir = 'E:\android_apps\sirrak\build\audit-2.2'

& $adb -s $s shell screencap -p /sdcard/rNN.png
& $adb -s $s pull /sdcard/rNN.png "$dir\<name>.png"
& $adb -s $s shell uiautomator dump /sdcard/rNN.xml
& $adb -s $s pull /sdcard/rNN.xml "$dir\<name>.xml"
```

The interactions, in order (all `input tap` coordinates are pixels in the 720×1280 frame and were taken from the preceding accessibility dump):

```
# run 1
& $adb -s $s shell pm clear app.sirrak
& $adb -s $s shell monkey -p app.sirrak -c android.intent.category.LAUNCHER 1
# onboarding step 1 -> 2 -> 3
& $adb -s $s shell input tap 360 884      # «التالي» on step 1 (button bounds 48,836-672,932)
& $adb -s $s shell input tap 360 682      # «التالي» on step 2
# step 3: no action in first viewport; scroll the page
& $adb -s $s shell input swipe 360 1100 360 300 400
# skip the model download ("لاحقًا — سأحتاج نموذجًا أولًا", button 48,1104-394,1200)
& $adb -s $s shell input tap 220 1150
# chat empty state -> the new «احصل على نموذج» button (40,188-680,284)
& $adb -s $s shell input tap 360 236
# Library: scroll to see the catalogue
& $adb -s $s shell input swipe 360 1000 360 400 400
& $adb -s $s shell input swipe 360 1000 360 300 400
# Settings tab (bottom bar item at x 0-168)
& $adb -s $s shell input tap 84 1150
# Lab tab (item 184-352), then first card, then second card
& $adb -s $s shell input tap 268 1150
& $adb -s $s shell input tap 360 430      # OCR card
& $adb -s $s shell input tap 664 104      # back from OCR page
& $adb -s $s shell input tap 360 742      # audio card
# missing-prerequisite action on the audio page (button 460,262-680,358)
& $adb -s $s shell input tap 570 310
# reproduction: reopen audio page, tap again, sample at 700 ms and 2500 ms
& $adb -s $s shell input tap 360 742
& $adb -s $s shell input tap 570 310

# run 2 (only to observe the other skip control)
& $adb -s $s shell pm clear app.sirrak
& $adb -s $s shell monkey -p app.sirrak -c android.intent.category.LAUNCHER 1
& $adb -s $s shell input tap 130 980      # «تخطّي الآن» on step 1 (48,940-211,1020)
# final state: Lab tab left open
& $adb -s $s shell input tap 268 1150
```

---

## 3. Capture inventory (host clock, +03:00)

All files are under `E:\android_apps\sirrak\build\audit-2.2\`. A `.xml` next to a `.png` is the accessibility tree captured from the same state and is the source of the exact strings quoted in §4.

| File | Captured (host) | What it is |
|---|---|---|
| 01-onboarding-step1.png | 2026-12-11 13:24:36 | onboarding step 1 — first view |
| 01-onboarding-step1.xml | 2026-12-11 13:24:40 | step 1 accessibility tree |
| 02-onboarding-step2.png | 2026-12-11 13:25:02 | onboarding step 2 — language |
| 02-onboarding-step2.xml | 2026-12-11 13:25:05 | step 2 tree |
| 03-onboarding-step3.png | 2026-12-11 13:25:16 | onboarding step 3 — top of screen (no action visible) |
| 03-onboarding-step3.xml | 2026-12-11 13:25:18 | step 3 tree (top) |
| 03b-onboarding-step3-scrolled.png | 2026-12-11 13:25:41 | step 3 after one swipe — download/skip/back visible |
| 03b-onboarding-step3-scrolled.xml | 2026-12-11 13:25:44 | step 3 tree (scrolled) |
| 04-after-skip-home.png | 2026-12-11 13:25:58 | chat empty state after the model-step skip |
| 04-after-skip-home.xml | 2026-12-11 13:26:00 | chat empty tree |
| 05-library-models-empty.png | 2026-12-11 13:26:33 | Library › Models after pressing the chat CTA (first viewport) |
| 05-library-models-empty.xml | 2026-12-11 13:26:36 | Library models tree (first viewport) |
| 05b-library-models-scrolled.png | 2026-12-11 13:26:56 | Library models after one swipe — first catalogue card |
| 05b-library-models-scrolled.xml | 2026-12-11 13:26:59 | tree after one swipe |
| 05c-library-models-catalogue.png | 2026-12-11 13:27:21 | Library models after a second swipe — next cards |
| 05c-library-models-catalogue.xml | 2026-12-11 13:27:23 | tree after second swipe |
| 06-settings-root.png | 2026-12-11 13:27:25 | Settings root |
| 06-settings-root.xml | 2026-12-11 13:27:27 | Settings tree |
| 07-lab-task-list.png | 2026-12-11 13:27:46 | Lab task list (first entry) |
| 07-lab-task-list.xml | 2026-12-11 13:27:48 | Lab list tree |
| 08-lab-ocr-idle.png | 2026-12-11 13:28:04 | Lab › image-to-text idle |
| 08-lab-ocr-idle.xml | 2026-12-11 13:28:06 | OCR page tree |
| 09-lab-audio-idle.png | 2026-12-11 13:28:21 | Lab › audio-to-text idle, model missing |
| 09-lab-audio-idle.xml | 2026-12-11 13:28:24 | audio page tree |
| 10-audio-need-model-action-destination.png | 2026-12-11 13:28:39 | screen after tapping the audio page's Library button |
| 10-audio-need-model-action-destination.xml | 2026-12-11 13:28:41 | tree after the tap |
| 11a-audio-page-reopened.xml | 2026-12-11 13:29:03 | audio page reopened before reproduction |
| 11b-after-open-library-700ms.png | 2026-12-11 13:29:04 | reproduction: 700 ms after tapping the Library button |
| 11b-after-open-library-700ms.xml | 2026-12-11 13:29:07 | tree at 700 ms |
| 11c-after-open-library-2500ms.png | 2026-12-11 13:29:09 | reproduction: 2.5 s after the tap |
| 11c-after-open-library-2500ms.xml | 2026-12-11 13:29:12 | tree at 2.5 s |
| 12-library-models-top.png | 2026-12-11 13:31:11 | Library models at top after returning |
| 12-library-models-top.xml | 2026-12-11 13:33:43 | top-of-models tree (re-dumped after a stale first dump) |
| 12a-library-state.xml | 2026-12-11 13:31:01 | Library state check before re-dump |
| 12b-library-models-first-card.png | 2026-12-11 13:31:13 | Library models — first card fully visible |
| 12b-library-models-first-card.xml | 2026-12-11 13:31:16 | first-card tree |
| 12c-library-models-second-card.xml | 2026-12-11 13:31:36 | tree after another swipe (later cards) |
| 13a-onboarding-step1-before-skip.xml | 2026-12-11 13:31:44 | step 1 of the second fresh run, before skip |
| 13b-after-skip-now.png | 2026-12-11 13:31:47 | chat after tapping the step-1 skip |
| 13b-after-skip-now.xml | 2026-12-11 13:31:49 | chat tree after skip |
| 14-final-lab-task-list.png | 2026-12-11 13:33:44 | final device state: Lab task list |
| 14-final-lab-task-list.xml | 2026-12-11 13:33:47 | final state tree |

Note on provenance: `12-library-models-top.xml` was first dumped while a wrong tab was open and was re-dumped at 13:33:43 (file mtime) from the actual Library › Models state; the `.png` beside it was captured at 13:31:11 in that same top-of-list state, before any further taps, so the pair describes one state. The final state was re-captured after that correction, so `14-final-lab-task-list.*` is the current device state.

---

## 4. Step-by-step observations

For each state: what is on screen (strings quoted verbatim from the dump), the controls that exist, and what a first-time user could conclude. The conclusion lines are interpretations, not measurements.

### 4.1 Onboarding, step 1 — «خصوصيتك أولًا» (01-onboarding-step1)

Visible text (dump order): «1 من 3» · «خصوصيتك أولًا» · «سِرّك يبقى على جهازك: لا حساب، لا تتبّع، ولا تُرسل محادثاتك أو صوتك أو مستنداتك إلى أي خادم.» · «النماذج» · «تعمل النماذج على الجهاز وتُخزَّن في مساحة التطبيق الخاصة.» · «لا يتصل التطبيق بالشبكة في الخلفية إلا لتنزيل نموذج بدأته أنت؛ يستمر التنزيل بإشعار بعد مغادرة التطبيق. غير ذلك: لا اتصال إلا عند طلبك — بحث Hugging Face أو فحص ترويسة ملف.» · «لا تتبّع ولا إحصاءات استخدام.»

Controls: one primary button «التالي» (48,836-672,932) and one text button «تخطّي الآن» (48,940-211,1020). No back/close control on this step, and no app-name or purpose line other than the word «سِرّك» inside the first sentence.

**What the user could conclude here:** "This is a private AI app of some kind; it stores models on the device; I can skip this." The screen does not say what the app does for him or what the first action is; a low-patience user can reasonably tap «تخطّي الآن» to escape the privacy text.

### 4.2 Onboarding, step 2 — «لغة الواجهة» (02-onboarding-step2)

Visible text: «2 من 3» · «لغة الواجهة» · «اختر لغة الواجهة. يمكنك تغييرها لاحقًا من الإعدادات.» · option labels «English» (inactive container 80,462-359,558) and «العربية» (selected) · «التالي» · «رجوع» · «تخطّي الآن».

**What the user could conclude here:** "It wants my interface language; Arabic is already chosen. Fine." This is the clearest step of the three.

### 4.3 Onboarding, step 3 — «اختر نموذجك» (03, 03b)

Visible text at the top of the screen: «3 من 3» · «اختر نموذجك» · «نزّل نموذجًا ليعمل المساعد على جهازك. لا يمكن إرسال أي سؤال قبل تنزيل نموذج.» · «المتطلب الحقيقي: نموذج مثبّت على الجهاز؛ لا يوجد بديل تجريبي بلا نموذج. إن تخطّيت الآن، فزر «احصل على نموذج» في المحادثة يفتح المكتبة ← النماذج.» · «جهازك» · «ذاكرة الوصول العشوائي 2.47 GB» · «المساحة الحرة 2.68 GB» · «إصدار أندرويد API 36» · «النموذج الموصى به» · «LFM2.5 350M Instruct» · «229 MB» · «يتناسب مع ذاكرة جهازك ومساحته» · «نموذج صغير للتعلم والتجربة: سريع، لكن جودته في العربية محدودة وقد يخطئ. إن كانت ذاكرة جهازك تكفي فالأفضل Qwen2.5 1.5B.»

After one swipe (03b): «تنزيل النموذج الموصى به» (48,1008-672,1104), «لاحقًا — سأحتاج نموذجًا أولًا» (48,1104-394,1200), «رجوع» (556,1104-672,1200).

First viewport fact: the step-3 tree before scrolling contains only one `ScrollView` node and **no clickable node at all**; the primary, skip and back controls are below the fold. There is no top-bar back arrow on this step (the back arrow appears only on the two Lab task pages, per §4.8/§4.9 dumps).

**What the user could conclude here:** "It wants me to download a 229 MB model and says why, but I see no button — maybe this page is just information, or the button is missing. I could wait, scroll without knowing to, or use the system back gesture." A user who does not try to scroll may not find the only action on the onboarding's decisive step.

### 4.4 What a skip does (04, 13b)

- «تخطّي الآن» on step 1 (second fresh run, 13a/13b): lands on the chat empty state shown in §4.5, with «احصل على نموذج» visible.
- «لاحقًا — سأحتاج نموذجًا أولًا» on step 3 (first run, 04): lands on the same chat empty state.

**What the user could conclude here:** "Skipping is allowed and it takes me to chat, where a button offers the model. Nothing broke." Both skip paths are honest in 2.2.0; they create no dead end.

### 4.5 Chat empty state after skip (04-after-skip-home)

Visible text: wordmark «سِرِّك» · status chip «لا يوجد نموذج» + «· ⁨غير محمّل⁩» (the dump wraps غير محمّل in bidi isolates) · **primary button «احصل على نموذج»** spanning 40,188-680,284 · preset chips «معلّم» «باحث» «كاتب» «مترجم» «المزيد» · «مساعدك الخاص، يعمل على جهازك ولا يغادره.» · «لا حساب. لا سحابة. لا تتبّع.» · «جرّب أن تسأل» · «أسئلة عربية جاهزة؛ الإجابة تتبع لغة سؤالك.» · «اسأل مستنداتك» · composer «اسأل عن أي شيء…» with tools, dictation «بدء الإملاء», attach «إرفاق» and «إرسال» (disabled in the tree) · bottom navigation «المحادثة» «المكتبة» «المختبر» «الإعدادات».

**What the user could conclude here:** "The chat is ready but I need a model; the app puts a big 'get a model' button in front of me. That is what onboarding meant." This state is materially better than the 1.5.0 baseline recorded in earlier reviews: the promised control exists and is the most prominent element.

### 4.6 Library, models, empty (05, 05b, 05c, 12, 12b)

Reached by tapping «احصل على نموذج» (the button works and opens the Library on the النماذج segment).

First viewport (05, 12): «المكتبة» · segments «النماذج» (selected) «التنزيلات» «الوسائط» · «المحرّك» card with «لا يوجد نموذج» / «غير محمّل» · primary button «استيراد ملف GGUF» · «لا يوجد نموذج محمّل بعد. اختر نموذجًا من القائمة أو استورد ملف GGUF.» · «على الجهاز» · «لا نماذج محمّلة. نزّل نموذجًا من الأسفل أو استورد ملفًا.» · «للتنزيل» header at the bottom edge · a clipped notification note «قد يطلب أندرويد إذن الإشعارات ليظهر تقدّم تنزيل النموذج خارج التطبيق. إن رفضت، يبقى التقدّم ظاهرًا أعلى هذه الشاشة.». **No catalogue card is visible in the first viewport.**

After one swipe (05b): first card: «LFM2.5 350M Instruct» · «0.35B · Q4_K_M · 229 MB» · «التنزيل 229 MB · التشغيل نحو 582 م.ب» · «الرخصة: LFM Open License v1.0 · المصدر: LiquidAI/LFM2.5-350M-GGUF» · «السياق: 32,768 رمز · اللغات: ar · en» · «تقدير على اتصالك: نحو 2 د» · «أول رمز بعد التحميل: غير مقيس بعد» · fit pill «يعمل» + «مناسب لجهازك» · note «نموذج صغير — جودة العربية محدودة» · button «تنزيل» · footnote «الحالة محسوبة من الذاكرة المتاحة الآن.».

After further swipes: «Qwen2.5 0.5B Instruct» / «0.5B · Q4_K_M · 491 MB» with «يعمل»; «SmolVLM 500M Instruct» / «0.5B · Q8_0 · 437 MB» with «غير متحقَّق» and «لم يتحقّق التطبيق من بيانات هذا الملف بعد، فلا يمكن الحكم.».

**What the user could conclude here:** First viewport: "It says no model, and I see no list of models to download — only an import button and an empty-state line; maybe downloads are elsewhere, or there is nothing to download." After the swipe: "Ah, here they are; the first one is 229 MB, works on my device, and matches what onboarding recommended — but I had to guess that the list was below."

### 4.7 Settings root (06-settings-root)

Visible text: «الإعدادات» · «الأقسام» · doors with live values: «المظهر / النظام · حجم النص 100%» · «اللغة / العربية» · «الخصوصية والبيانات / متصّل عند الطلب · سجل على الجهاز» (wraps to two lines) · «الصوت / نقرة · لا يوجد نموذج» · «الأدوات / أزرار فقط» · «متقدم / البحث الدلالي غير مهيأ» · «عن سِرِّك / 2.2.0».

**What the user could conclude here:** "Settings are named plainly and tell me the current state; 'متقدم' is the only door whose second line is a technical status rather than an outcome." The version on this screen confirms 2.2.0 to the user.

### 4.8 Lab task list (07, 14)

Visible text: «المختبر» · «مهام تعمل على جهازك» · card 1: «جاهز» · «استخراج النص من صورة» · «اقرأ صفحة مطبوعة من صورة، وعدّل النص قبل نسخه.» · «صورة واحدة، دون ملفات PDF. النص نتيجة قابلة للتعديل، وليست نسخة كاملة من الصفحة.» · card 2: «جاهز» · «تحويل ملف صوتي إلى نص» · «حوّل تسجيلًا محفوظًا إلى نص قابل للتعديل، دون الحاجة إلى اتصال.» · «ملف واحد حتى ١٠ دقائق وبحجم ١٠٠ ميغابايت. تحويل الكلام يحتاج تنزيل نموذج من المكتبة أولًا.» · footer «نضيف مهمة جديدة فقط بعد أن تنجح في اختبارات التطبيق.» Each card has a «فتح المهمة» affordance (content-desc) and a back-arrow glyph.

**What the user could conclude here:** "Two tools are actually here; the audio one already warns me it needs a model. Nothing says 'coming soon'." The «جاهز» badge on the audio card sits beside a limits line that says the prerequisite is missing — the badge describes the task, not the device readiness; a user may read «جاهز» as "works now".

### 4.9 Lab, image to text, idle (08)

Visible text: «استخراج النص» · «اختر صورة لصفحة مطبوعة لاستخراج نصها.» · buttons «اختيار صورة» and «التقاط صورة» · back arrow with content-desc «رجوع». No model download is mentioned, consistent with the bundled reading model.

**What the user could conclude here:** "This one works without downloading anything; I choose a picture or take one." (The run did not exercise the camera or gallery: there is no camera app guarantee and the mission restricts the run to first-run states; see §9.)

### 4.10 Lab, audio to text, idle with model missing (09)

Visible text: «تحويل ملف صوتي إلى نص» · «تحويل الكلام يحتاج نموذجًا صوتيًا. نزّله من المكتبة أولًا.» · one primary button «فتح المكتبة» (460,262-680,358) · back arrow «رجوع». There is **no file picker, no disabled «تحويل إلى نص» and no other action** on the page; the run verified this twice (09 and 11a).

**What the user could conclude here:** "It is honest: I need a speech model first, and here is a button to go get it." The page is extremely sparse (one sentence and one button on an otherwise empty screen) but it does name the prerequisite instead of failing silently.

### 4.11 The missing-prerequisite action does not go where it says (10, 11a-11c, 12a)

Exact steps: Lab tab → audio card → tap «فتح المكتبة» (570,310).

Observed: within 700 ms the screen is the **Lab task list** («المختبر» / «مهام تعمل على جهازك» / both cards), and it is still the task list at 2.5 s. There is no spinner, no error message, no Library screen in either sample, and the bottom navigation still highlights «المختبر». The same result occurred on the first attempt (10, captured 2 s after the tap) and on the deliberate reproduction (11b/11c); the tap is inside the button bounds, not on the back arrow (back arrow is 616,56-712,152).

**What the user could conclude here:** "The app told me to open the Library, I pressed the button, and it threw me back to the list. The button is broken / the app is lying." This is the worst interpretation and it is available from the screen with no other explanation: the page has only that one action, so the user has no second route to the model.

The run also checked that no crash accompanied it: logcat shows no FATAL EXCEPTION or ANR for the run (§6). The cause is therefore in navigation, not a process failure.

### 4.12 What the screenshots do not show

No model was downloaded (rule), so the download path beyond the «تنزيل» button, download progress, notification-permission prompt, model load and first chat answer are **not observed** in this run. The OCR task was captured idle only, not run with an image. The audio task could not be run at all because its model is missing (and its guidance route is the defect in §4.11). These are honest nulls, not failures of the app.

---

## 5. The audio-task defect: exact reproduction and timing

Preconditions: fresh app data (or any state with no speech model installed); Lab tab open.

1. Tap the second Lab card «تحويل ملف صوتي إلى نص» (center ≈ 360,742). Result: page shows «تحويل الكلام يحتاج نموذجًا صوتيًا. نزّله من المكتبة أولًا.» + «فتح المكتبة».
2. Tap «فتح المكتبة» (center ≈ 570,310).
3. Sample at 700 ms: screen is the Lab task list. Sample at 2.5 s: Lab task list.
4. Repeat from step 1: same result (two independent taps).

Code home (read-only, not executed): `feature/lab/src/main/java/app/sirrak/feature/lab/LabPlugin.kt:67` wires the button to `navigator.push(PageIds.MODELS)`; `PageIds.MODELS = "library.models"` (`core/runtime/src/main/java/app/sirrak/core/runtime/Pages.kt:25`). `AppNavigator.push` only appends to the page stack of the current destination (`core/runtime/src/main/java/app/sirrak/core/runtime/Destinations.kt:62-68`); a top-level tab change is `select(id)`, which resets the stack (`Destinations.kt:57-60`). The chat surface uses `navigator.select("library")` for the same purpose (`feature/chat/src/main/java/app/sirrak/feature/chat/ChatPlugin.kt:137`). The likely defect is therefore that a Library page id is pushed while the Lab destination is selected; the observed effect is the Lab root re-rendering. **Diagnosis is a code-read hypothesis; the observation is the device behaviour in steps 1-4.**

A second, smaller observation on the same page: the button says «فتح المكتبة» (open the Library), so even if navigation is fixed the user lands wherever the Library keeps its models, not on a filtered "speech models" list. The speech-model location is not named on the Lab page.

---

## 6. Crash and ANR check

```
& $adb -s $s logcat -d | Select-String -Pattern 'FATAL EXCEPTION|ANR in|Force finishing activity'
```

Result: **NONE** over the device buffer for the whole run (boot through 13:32:2x). `adb shell pidof app.sirrak` returned `2983` at the final state; the app process stayed alive. No dialog of the form "Sirrak isn't responding" appeared in any capture. `dumpsys activity exit-info app.sirrak` printed no exit records.

---

## 7. State left on the device

- App data: cleared twice; the second run was then taken through onboarding via «تخطّي الآن» and left in the Lab.
- Final screen: **Lab task list** (`14-final-lab-task-list.png/.xml`, final capture). Bottom tab «المختبر» selected; app process alive; emulator still booted.
- App state: no model installed, no documents, no audio/video, no network configured. This is the clean first-run state the next seat can build on.

---

## 8. Candidate findings this evidence supports (for council ranking; not the full council list)

| # | Severity | Observation | Why it matters to a user | Evidence |
|---|---|---|---|---|
| C1 | **P0** | On the Lab audio page, «فتح المكتبة» returns to the Lab task list instead of opening the Library (reproducible twice, ≤700 ms) | The only route the app offers to satisfy the task's stated prerequisite does not work; the app looks broken and the task becomes a dead end | 09, 10, 11a-11c; code home §5 |
| C2 | **P1** | Onboarding step 3's primary action is below the first viewport at 720×1280; the top of the step has no clickable control and no back arrow | A user can read the decisive screen as informational and not find "download model" or even "skip" without an unprompted scroll | 03 (top) vs 03b (scrolled) |
| C3 | **P1** | Library › Models first viewport, reached from «احصل على نموذج», shows no catalogue card — only «للتنزيل» and a partly clipped notification note | The user who just pressed "get a model" may conclude there is nothing to download, because the first card needs a swipe | 05, 12 vs 05b/12b |
| C4 | **P2** | The audio Lab card is badged «جاهز» while its own limits line says a model must be downloaded first | "جاهز" reads as "works now"; the contradiction costs a tap to discover the real state | 07 |

Smallest honest fix for each candidate (for the council to accept, reshape or reject):

- **C1:** change the audio page's button to the same tab-switch the chat uses — `navigator.select("library")` (`ChatPlugin.kt:137`) — so the destination actually changes; if the models page should open inside it, push `PageIds.MODELS` only after the switch. Do not simply relabel the button.
- **C2:** make the step-3 action visible without scrolling at 720×1280 — pin «تنزيل النموذج الموصى به» (and the skip/back pair) at the bottom of the step, or compact the device/recommendation block so the CTA is in the first viewport. A scroll hint alone leaves the decisive action one guess away.
- **C3:** put the first catalogue card above the notification note in the no-model state (or collapse the engine/empty-state block), so the screen a user reaches from «احصل على نموذج» shows at least one downloadable model in the first viewport.
- **C4:** stop badging the audio task «جاهز» when its prerequisite is missing; use the state the page already knows (e.g. «يحتاج نموذجًا») and keep the limits line. If the badge is meant to describe the task's implementation, the label should say so rather than read as device readiness.

Nothing else in the observed states looked broken: skip paths land correctly, the chat CTA exists, Settings and the Lab list name their contents, and no crash occurred.

---

## 9. What this evidence cannot say (honest nulls)

- **No model download was exercised.** Download progress, notification-permission flow, pause/resume, model load, and the first answer are unobserved. The 229 MB figure and the "نحو 2 د" estimate are the app's own displayed text, not a measured time.
- **No real network.** The emulator reported "not connected" in the monkey launch stats; the app's catalogue is bundled, so the Library did render. Nothing here tests an actual download over a slow or metered link.
- **No phone.** All of this is emulator-5558; no thermal, battery, real-camera or real-touch-latency claim is made or implied.
- **No camera/gallery/audio fixtures.** The OCR task was not run on an image; the audio task was not run on a file. Only their idle states are evidenced.
- **No destructive or edge states.** No download cancellation, no storage-full, no import error, no long-audio refusal, no document screen; none was induced (and the mission restricts the run).
- **Single device configuration.** 720×1280 at 320 dpi only; no landscape, tablet, 130%/200% font-scale pass, no dark/Lapis Night pass. The screenshots show the light theme only.
- **Timing claims.** The only timing recorded is the 700 ms / 2.5 s sampling around the failed navigation (samples, not a measured latency distribution). No startup time or frame timing was measured; those require instrumentation, not screenshots.
- **"What the user thinks" is inference.** §4's conclusion lines are plausible interpretations from the visible state, not user-test data. No user was observed in this run.
- **Partial coverage of the catalogue.** The run observed the first card (LFM2.5 350M), the second (Qwen2.5 0.5B) and one later card (SmolVLM 500M); it did not enumerate the whole list, so no claim is made about the complete ordering or about cards the run never scrolled to.
- **Text data provenance.** Arabic strings quoted above are from the accessibility dumps of the captured states; the model names/sizes/licences on the cards are the app's displayed catalogue data, and this run did not re-read the bundled catalogue asset to verify them.

---

## 10. String resource homes for the captured text

| Captured text (Arabic) | Resource | Home |
|---|---|---|
| «خصوصيتك أولًا», privacy body and three notes | `onboarding_privacy_title/body/local/network/no_telemetry` | `feature/models/src/main/res/values/strings.xml:97-101` |
| «لغة الواجهة» and options | `onboarding_language_*` | same file, around `:103-105` |
| «اختر نموذجك», «المتطلب الحقيقي…», «تنزيل النموذج الموصى به», «لاحقًا — سأحتاج نموذجًا أولًا» | `onboarding_model_title/body/prerequisite/download/later` | same file, `:106-110` |
| «التالي», «تخطّي الآن» | `onboarding_next`, `onboarding_skip` | same file, `:113`, `:117` |
| «احصل على نموذج» (chat) | `engine_download_cta` | `app/src/main/res/values/strings.xml:372` |
| «لا يوجد نموذج» (chip) | `engine_no_model` | `app/src/main/res/values/strings.xml:50` |
| «استيراد ملف GGUF» | `library_import_gguf` | `app/src/main/res/values/strings.xml:281` |
| «يعمل», «مناسب لجهازك», «غير متحقَّق», «لم يتحقّق التطبيق…», «الحالة محسوبة…» | fit labels/notes | `app/src/main/res/values/strings.xml:317-330` (names `library_fit_*`) |
| «استيراد مستند/صورة/مقطع صوتي وتفريغه», limits note | `media_import_*`, `media_import_note` | `app/src/main/res/values/media_strings.xml:12-16` |
| «متقدم» / «البحث الدلالي غير مهيأ» | `settings_advanced_title`, `settings_advanced_door_semantic_missing` | `app/src/main/res/values/strings.xml:41-42` |
| Lab list strings (title, subtitle, ready, cards, footer) | `nav_lab`, `lab_title`, `lab_subtitle`, `lab_ready`, `lab_task_ocr_*`, `lab_task_audio_*`, `lab_footer` | `feature/lab/src/main/res/values/strings.xml:3-17` |
| audio page: «تحويل ملف صوتي إلى نص», «تحويل الكلام يحتاج نموذجًا صوتيًا…», «فتح المكتبة», limits | `lab_audio_title`, `lab_audio_need_model`, `lab_audio_open_library`, `lab_audio_limits` | `feature/lab/src/main/res/values/strings.xml:42-50` |
| OCR page: «استخراج النص», «اختر صورة…», buttons, «رجوع» | `lab_ocr_title`, `lab_ocr_empty`, `lab_ocr_pick_gallery/camera`, `lab_back` | `feature/lab/src/main/res/values/strings.xml:18-20`, `:14` |

---

## 11. Code home for the failed action (read-only inspection, not executed)

- `feature/lab/src/main/java/app/sirrak/feature/lab/LabPlugin.kt:67` — `onOpenModels = { navigator.push(PageIds.MODELS) }`
- `core/runtime/src/main/java/app/sirrak/core/runtime/Pages.kt:25` — `const val MODELS = "library.models"`
- `core/runtime/src/main/java/app/sirrak/core/runtime/Destinations.kt:62-68` — `push` appends a page route to the current destination's stack
- `core/runtime/src/main/java/app/sirrak/core/runtime/Destinations.kt:57-60` — `select` is the tab change and clears the page stack
- `feature/chat/src/main/java/app/sirrak/feature/chat/ChatPlugin.kt:137` — the chat surface uses `navigator.select("library")` for the same destination, a working pattern to compare against
- `core/runtime/src/test/java/app/sirrak/core/runtime/NavigationTest.kt:93` — the pack's own navigation test asserts a page id can be absent from a context's page registry

---

## 12. Deviations and provenance notes

1. The emulator was **not already booted** when this seat started (§1); this seat booted it with the recorded command and waited for `sys.boot_completed=1`.
2. The published APK was already installed (install time 11:33:51); this seat did not install, uninstall or replace anything. Version 2.2.0/29 was verified from the package manager, and the Settings «عن سِرِّك» row also shows «2.2.0» (06).
3. `pm clear app.sirrak` was issued twice: once to guarantee a true first run, and once to observe the other skip control («تخطّي الآن»). No other package data was touched.
4. One dump (`12-library-models-top.xml`) was initially taken on the wrong tab and was re-dumped in place; the inventory and §4.6 use the corrected file, and the final state was re-captured after it.
5. The screenshot of step 3 at the top of the page (03) and the scrolled view (03b) are the same state before and after one swipe; no other interaction happened in between.
6. No app code, test, asset or doc was modified by this run. The only files created are this record and the captures under `build/audit-2.2/`.

---

*End of fresh-install evidence record. Device left on the Lab task list; app process alive; version 2.2.0 (29).*
