# R5 — Settings & model configuration

**Reviewer scope:** Settings root and its panels (Appearance, Language, Privacy & data, Voice, Advanced, About), the per-model configuration surface, and the text-size theme interaction.
**Build:** signed 1.4.0 (versionCode 20), `libre`, commit `2e0f488`; Arabic RTL, Girih & Ink (light) unless stated.
**Evidence:** `build/ux-audit/review-1.5/pilot` — README, manifest rows, 59/60/61/62/63/13/35/36/37/38/39 (+15 for the model page), and `dumps/` parsed for exact strings and bounds. No adb, emulator, git or app edits were used; every rendered claim below comes from the captured PNG/XML.
**Code read:** `core/design/.../Settings.kt`, `core/design/.../FontScale.kt`, `feature/settings/.../SettingsScreen.kt`, `feature/privacy/.../PrivacySection.kt`, `app/.../RagPlugin.kt`, `app/.../VoicePlugin.kt`, `app/.../AboutPlugin.kt`, `app/.../ModelControlPanels.kt`, `app/.../ModelDetailPage.kt`, resources, and the fixed rulings in `docs/31-ux-rework-council.md`.

**Severity counts:** P0 0 · P1 0 · P2 6 · P3 1.
**Structural findings:** 4 (R5-01, R5-04, R5-05, R5-06). **Needs-phone:** 0. **Outside the contract:** 3 (R5-05, R5-06, R5-07).

---

## R5-01 — Settings rows that navigate look identical to rows that only report

- **Severity:** P2
- **Page + state:** Settings root (six doors), About, Privacy & data — Arabic, 100%, light; Settings root again at first run.
- **Screenshots:** `59-settings-top-ar.png`, `35-settings-first-run-ar.png`, `61-settings-about-ar.png`, `13-settings-privacy-ar.png`
- **Dumps:** `59-settings-top-ar.xml`, `35-settings-first-run-ar.xml`, `61-settings-about-ar.xml`, `13-settings-privacy-ar.xml`
- **Exact UI strings:** `الأقسام`; `المظهر` / `النظام · حجم النص 100%`; `اللغة` / `العربية`; `الخصوصية والبيانات` / `متصّل عند الطلب · سجل على الجهاز`; `الصوت` / `نقرة · لا يوجد نموذج`; `متقدم` / `البحث الدلالي غير مهيأ`; `عن سِرِّك` / `1.4.0`; on About `التراخيص والاعتمادات` / `23 مكوّنًا`; on Privacy `سجل الشبكة` / `41 طلب`, `بلاغات مخرجات الذكاء` / `0 بلاغ`, `سياسة الخصوصية` / `فتح`.
- **Code:** `core/design/src/main/java/app/sirrak/core/design/Settings.kt:61-114` — `SettingsRow` draws a label, an optional value and an optional `trailing` slot; there is no chevron, icon or other pressed-state cue for `onClick` (the clickable modifier is added at :71-77). `feature/settings/src/main/java/app/sirrak/feature/settings/SettingsScreen.kt:62-73` passes only `label` and `value` for every door. `feature/privacy/src/main/java/app/sirrak/feature/privacy/PrivacySection.kt:56-65` does the same for the audit and report rows, while :67-88 give the two link rows the word `فتح`. `app/src/main/java/app/sirrak/AboutPlugin.kt:86-94` makes the licence row tappable but labels its value with a count.
- **Category:** navigability / affordance; first-run wayfinding.
- **Consequence:** every settings surface is reachable from six rows that read as a read-only status card. A user cannot tell that `المظهر` or `عن سِرِّك` opens a page, and the two rows that most need opening — the 41-request network log and the licence list — are the two whose values are bare counts. The About note even says `نصوص تراخيص المكوّنات المضمّنة مرفقة داخل التطبيق، وتُفتح من هذه القائمة دون إنترنت.` ("opened from this list"), but nothing on the row suggests it opens. The Privacy note says `وكل ما تراه هنا مسجّل على جهازك ويمكنك مسحه.` ("you can clear it"), yet the clear action is only inside a sheet the user has no cue to open.
- **Proposed change — simple:** add a trailing chevron (RTL-mirrored) to `SettingsRow` whenever `onClick != null`; give the audit/report rows the value `فتح` or the same chevron. One shared primitive, so every page inherits it.
- **Proposed change — advanced:** introduce a distinct "drill-down" row variant (chevron + optional summary + 56 dp target) and a "stat" row variant for genuinely non-interactive counts, then forbid `onClick` on the stat variant. Add a "تظهر هنا كل الطلبات…" link line under the two audit rows.
- **Effort:** S
- **Confidence:** high (code is unambiguous; screenshots confirm no visual cue).
- **Falsification test:** show `59` to five Arabic-first testers for 10 s and ask "أين تفتح الإعدادات المتقدمة؟" — if fewer than 4 point at the `متقدم` row without tapping around, the affordance is the cause. Independently: re-render the root with `onClick = null` on every door and screenshot-diff against `59` — the two images must be pixel-identical today, which is exactly the defect.
- **Structural:** yes (shared row component / navigation model).
- **Needs-phone:** no.
- **Outside the contract:** no (docs/31:362 requires "no row without a live summary", which is met; it does not forbid the missing affordance, but the ruling's "tap = page" model at :168 assumes a visible door).

---

## R5-02 — About claims "F-Droid" for a build distributed as a GitHub APK

- **Severity:** P2
- **Page + state:** Settings → About, Arabic, 100%, light, lived-in.
- **Screenshots:** `61-settings-about-ar.png`
- **Dumps:** `61-settings-about-ar.xml` (`قناة التوزيع` → `F-Droid`)
- **Exact UI strings:** `قناة التوزيع` / `F-Droid`; `الإصدار` / `1.4.0`
- **Code:** `app/src/main/java/app/sirrak/AboutPlugin.kt:77-84` — `value = if (BuildConfig.STORE == "play") … about_channel_play else … about_channel_libre`; `app/src/main/res/values/strings.xml:229-231` defines `قناة التوزيع`, `F-Droid`, `Google Play`; `app/build.gradle.kts:66-70` sets `STORE = "libre"` for the shipped flavor. Every non-Play build therefore claims F-Droid, including a GitHub APK, a direct sideload and any CI artifact.
- **Category:** trust / copy accuracy; provenance.
- **Consequence:** the one screen that exists to answer "what am I running, and where did it come from?" gives a false answer. A user who wants updates will look for the F-Droid listing and not find this build there, and a reviewer comparing the artifact to the store metadata sees a contradiction. The claim is not cosmetic: it is the disambiguator for update path and signature trust.
- **Proposed change — simple:** change the value to the truth for this artifact — `GitHub` (or `إصدار مباشر`) — and add the commit hash next to the version, e.g. `1.4.0 · 2e0f488`. Keep a code comment that the channel string is set per distribution, not per flavor.
- **Proposed change — advanced:** add a `BUILD_CHANNEL` buildConfigField fed by the release script (`github`/`fdroid`/`play`), map each to a human name, and surface the F-Droid listing only in builds actually published there. Optionally add a "التحقق من التحديث" row that opens the correct source for the channel.
- **Effort:** S
- **Confidence:** high for the code path (any non-play build prints F-Droid); medium-high for the artifact itself — the brief states 1.4.0 ships as a GitHub APK, and the pilot pack cannot confirm distribution by itself.
- **Falsification test:** build the `libre` variant with `STORE="libre"` and install it from a file manager; About still prints `F-Droid`. If a posted F-Droid listing for this exact signature and version exists, the claim is true — check the repo's listing page and signature, not the build name.
- **Structural:** no.
- **Needs-phone:** no.
- **Outside the contract:** no specific rule; `docs/31:177` only asks for "about, licences, links". This is a correctness defect, not a contract deviation.

---

## R5-03 — Text size shows a multiplier, not the size you get, and the cap is invisible

- **Severity:** P2
- **Page + state:** Settings → Appearance at 100% and at 130%; same page reached after applying 130%.
- **Screenshots:** `62-settings-appearance-ar.png`, `63-settings-130-ar.png`, `44-appearance-text130-ar.png`
- **Dumps:** `62-settings-appearance-ar.xml`, `63-settings-130-ar.xml`, `44-appearance-text130-ar.xml`
- **Exact UI strings:** `حجم النص`; `صغير` / `85%`; `افتراضي` / `100%`; `كبير` / `115%`; `الأكبر` / `130%`; `يكبّر النص فقط، دون تغيير التخطيط. يُطبَّق فورًا ويُحفظ.`
- **Code:** `core/design/src/main/java/app/sirrak/core/design/FontScale.kt:55-71` — `factor = percent / 100` and `applyTo(platformFontScale) = (platformFontScale * factor).coerceAtMost(MAX_EFFECTIVE_SCALE)`, with `MAX_EFFECTIVE_SCALE = 2.0f`; `:112-123` applies that product to `LocalDensity.fontScale`. `feature/settings/src/main/java/app/sirrak/feature/settings/SettingsScreen.kt:119-130` renders the four presets with no reference to the system scale. `feature/settings/src/main/res/values/strings.xml:20` is the note quoted above.
- **Category:** accessibility / settings predictability; copy accuracy.
- **Consequence:** the number on the row is a multiplier of the OS scale, not the resulting text size, and the product is silently clamped at 200%. On a phone set to the Android accessibility maximum, `افتراضي 100%` already renders at 200% while the row says 100%; selecting `الأكبر 130%` changes nothing at all, so the control appears broken exactly for the users who need it most. The note's "text only, without changing the layout" is literally true of dp geometry, and that is the problem: the rows keep their 56 dp minimum while the words inside them grow, so at high combined scales the fixed-height, single-line labels are the ones that give way (the segmented options carry `maxLines = 1` + ellipsis at `Settings.kt:159-166`, a known P1-22 tradeoff). The user is told the layout is unaffected but is never told the labels can be cut. `130%` is also labelled `الأكبر` ("the largest"), an absolute claim that stops being true the moment the system scale exceeds ~154%.
- **Proposed change — simple:** relabel as a scaling choice relative to the system: note text e.g. `يكبّر نصوص التطبيق فوق حجم النظام؛ إذا كان حجم نظامك أكبر، يبقى الأكبر فعّالًا حتى 200%.` (proposed). Drop "الأكبر" for "130%" or rename to `أكبر +30%`. Keep the % digits but add `من حجم النظام` once, under the section title.
- **Proposed change — advanced:** show the *effective* size next to each preset (`130% → 200%` when the system is at 200%), and add a row "حجم خط النظام: 200%" with a shortcut to the system display settings when the system scale is above 100%. If the cap is a legitimate layout constraint (it is, per the code comment), state it where the choice is made, not only in code.
- **Effort:** S for copy; M for effective-size display.
- **Confidence:** high for the arithmetic and the clamp (code), high for the UI strings (dump); the 200% system state itself was not captured, so the "no visible change" is derived, not photographed.
- **Falsification test:** with `font_scale` 2.0 set for the device, open Appearance and switch between `افتراضي` and `الأكبر` — the dump bounds and text size must be identical while the selected chip changes; that is the bug. At `font_scale` 1.0, the same switch must change every `textSize` by exactly 1.3×.
- **Structural:** no.
- **Needs-phone:** no (emulator-settable; the evidence gap is the unrecorded 200% state).
- **Outside the contract:** no (docs/31:172 asks only for "font scale"; it does not define the semantics).

---

## R5-04 — The privacy log is reachable but not discoverable, and its count reads as a statistic

- **Severity:** P2
- **Page + state:** Settings → Privacy & data (lived-in with 41 requests; first run with 0).
- **Screenshots:** `13-settings-privacy-ar.png`, `39-settings-privacy-first-run-ar.png`
- **Dumps:** `13-settings-privacy-ar.xml`, `39-settings-privacy-first-run-ar.xml`
- **Exact UI strings:** `سجل الشبكة` / `41 طلب`; `بلاغات مخرجات الذكاء` / `0 بلاغ`; `سياسة الخصوصية` / `فتح`; `الإفصاح الأمني` / `فتح`; `وكل ما تراه هنا مسجّل على جهازك ويمكنك مسحه.`
- **Code:** `feature/privacy/src/main/java/app/sirrak/feature/privacy/PrivacySection.kt:56-65` — both rows are `SettingsRow(... onClick = { showAudit/showReports = true })` with a count as the value; `:67-88` use the same component with `فتح` for the two policy links, so the presence of the word is the only differentiator. The clear action exists only inside the sheets (`privacy_audit_clear` = `مسح السجل`, `privacy_reports_clear` = `مسح كل البلاغات`).
- **Category:** privacy trust / actionability; affordance (same root cause as R5-01).
- **Consequence:** a page whose job is to prove "we only talk to the network when you ask" hides the proof behind an unmarked row. The 41 is the strongest evidence in the app, and it looks like a counter that cannot be opened. The note's promise "you can clear it" has no visible control — a user who wants to wipe the log will long-press, swipe or leave, not guess that `41 طلب` is a button. On first run the same row reads `0 طلب`, which looks like a disabled stat.
- **Proposed change — simple:** give both rows the trailing chevron (R5-01) or the value `41 طلب · فتح` / `فتح السجل`; add a `مسح السجل` text button on the row itself next to the count.
- **Proposed change — advanced:** show the last request's relative time in the summary (`آخر طلب: أمس`), open the log sheet with the clear action pinned in its header, and add a one-line "لا شيء يُرسل تلقائيًا" confirmation after clearing. The row's own state should change when the log is empty (`لا توجد طلبات` instead of `0 طلب`).
- **Effort:** S
- **Confidence:** high (strings, clicks and sheet code all verified).
- **Falsification test:** ask a tester "امسح سجل الشبكة" with only this screen visible; success within 15 s and without exploratory taps refutes the finding. Also dump the row: a clickable container with no `content-desc` containing `فتح` confirms the cue is absent.
- **Structural:** yes (shares the row-affordance fix with R5-01).
- **Needs-phone:** no.
- **Outside the contract:** no.

---

## R5-05 — Voice is a dead end on first run: prerequisites are hidden behind jargon and controls stay live

- **Severity:** P2
- **Page + state:** Settings → Voice, no Whisper model (first run and lived-in are the same state); Settings root summary at the same state.
- **Screenshots:** `60-settings-voice-ar.png`, `59-settings-top-ar.png`, `35-settings-first-run-ar.png`
- **Dumps:** `60-settings-voice-ar.xml`, `59-settings-top-ar.xml`, `35-settings-first-run-ar.xml`
- **Exact UI strings:** door `الصوت` / `نقرة · لا يوجد نموذج`; page `الإملاء الصوتي`; `الحالة` / `غير محمّل`; `النموذج` / `لا يوجد نموذج`; `استيراد نموذج Whisper`; `لغة الإملاء` (`العربية`, `الإنجليزية`, `تلقائي`); `طريقة الإملاء` (`نقرة`, `استمرار`); note `يعمل التفريغ على جهازك: لا يُرسل الصوت أو النص إلى أي خادم. استورد ملفات النموذج الثلاثة من مدير الملفات — المُرمِّز (encoder)، ومُفكِّك الترميز (decoder)، والرموز (tokens) — وتبقى في مساحة التطبيق الخاصة. اللغتان العربية والإنجليزية مدعومتان، و«تلقائي» يترك الكشف للنموذج.`
- **Code:** `app/src/main/java/app/sirrak/VoicePlugin.kt:82-96` builds the door summary as `dictationModeLabel(mode)` + model label, so a never-configured user reads the interaction mode ("tap") as the status; `:69-72` always installs the composer mic button, with no model check — and the first-run chat dump confirms it renders (`content-desc="بدء الإملاء"`, bounds `[184,1893][310,2019]`, `33-chat-first-run-no-model-ar.xml`); `:97-106` renders the page with no model-present branch. `docs/31-ux-rework-council.md:175` rules the door as `الصوت والإملاء` with the summary `النموذج غير مثبّت`.
- **Category:** empty state / prerequisite communication; copy.
- **Consequence:** the row that should say "you need a model" says "tap · no model" — a mode and a missing dependency joined by a dot, with no verb. Inside, `غير محمّل` and `لا يوجد نموذج` repeat the same fact, the import row looks like a section heading (no value, no chevron), and both choice rows remain fully interactive while nothing can run. The only instruction is a five-line paragraph after the controls that asks the user to find three files by technical name (encoder/decoder/tokens) in a file manager — which no ordinary user can produce, and no link or hint says where they come from. The mic is still in the composer — `بدء الإملاء` is present in the very first chat before any model exists (`33-chat-first-run-no-model-ar.xml`) — so the first tap is the first failure.
- **Proposed change — simple:** on the Voice page, when no model is loaded, lead with an empty state: `لا يوجد نموذج إملاء بعد. استيراد نموذج Whisper (٣ ملفات) هو الخطوة الأولى.` (proposed) and a primary `استيراد` button; disable or hide language/mode until loaded, with `تُضبط بعد استيراد النموذج` (proposed). Door summary: `الإملاء غير جاهز · استورد نموذجًا` (proposed). Hide or disable the composer mic until a model exists.
- **Proposed change — advanced:** a three-step import sheet that names each file (`ملف المُرمِّز`, `ملف مُفكِّك الترميز`, `ملف الرموز`) with per-file status and a "أين أجدها؟" link to the documented source; keep the model name and size as the loaded state summary.
- **Effort:** M
- **Confidence:** high (all strings and branches read; the first-run state is the captured state).
- **Falsification test:** with no model, tap the composer mic — if it explains the missing model and offers an import action, the finding collapses to copy; today `DictationMicButton` is unconditional. Independently, ask a first-run tester "ماذا تحتاج لتشغيل الإملاء؟" — if they cannot answer from the root screen, the door summary fails.
- **Structural:** yes (empty state + enablement logic).
- **Needs-phone:** no.
- **Outside the contract:** yes — `docs/31-ux-rework-council.md:175` fixes the door name and summary (`الصوت والإملاء`, `النموذج غير مثبّت`); the build ships `الصوت` / `نقرة · لا يوجد نموذج`.

---

## R5-06 — "متقدم" is a junk drawer that no longer holds what the ruling says it holds

- **Severity:** P2
- **Page + state:** Settings root and Settings → Advanced, first run and lived-in (same state: no embedding model).
- **Screenshots:** `59-settings-top-ar.png`, `38-settings-advanced-first-run-ar.png`, `35-settings-first-run-ar.png`
- **Dumps:** `59-settings-top-ar.xml`, `38-settings-advanced-first-run-ar.xml`, `35-settings-first-run-ar.xml`
- **Exact UI strings:** door `متقدم` / `البحث الدلالي غير مهيأ`; page title `متقدم`; eyebrow `مستنداتك ومحرك البحث الدلالي`; `حالة نموذج التضمين` / `غير مستورد`; `استيراد نموذج تضمين (‎.litertlm‎)`; `المستندات المفهرسة` / `لا مستندات جاهزة · 0 بانتظار الفهرسة`; note `لا يمكن تضمين أوزان Gemma مع التطبيق وفق شروط الترخيص؛ استورد ملف ‎.litertlm‎ الذي حمّلته بنفسك. يُجرّب الملف فعليًا قبل اعتماده ويبقى على جهازك.`
- **Code:** `app/src/main/java/app/sirrak/RagPlugin.kt:59-77` contributes the door with `settings_advanced_title` and the summary `settings_advanced_door_semantic_missing`; `:79-88` maps the page to `EmbeddingModelSettingsSection`. The comment at :67-69 admits the label is the problem ("The door is named 'Advanced', so the bare status word … read as if the advanced section itself were missing") and fixes it by putting a second piece of jargon in the summary. `app/src/main/res/values/strings.xml:41-42`.
- **Category:** information architecture / findability; terminology.
- **Consequence:** "Advanced" promises engine-level controls and delivers a document-indexing setup. A user who wants the engine provider, API level, reset-onboarding or orphan cleanup — the contents the fixed ruling assigns to this door — will not find them here. A user who wants semantic search has to know that the feature is called `البحث الدلالي`, guess that it lives under "Advanced", and then supply a `.litertlm` file they must obtain themselves. The summary `البحث الدلالي غير مهيأ` reports a subsystem as "not set up" with no verb and no path, so the row reads as an error the user caused. The status sentence also wraps the value onto two lines in the card, which makes the row visibly taller than its siblings.
- **Proposed change — simple:** split the two concepts the way the ruling does. Rename this door to `المستندات والبحث` with the summary `غير مفعّل · استورد نموذج تضمين` (proposed) and move it to Library → Media next to the documents it governs; restore `متقدم` to the engine details named in `docs/31:176`. In the page, lead with the prerequisite sentence and the import action, not with a status row.
- **Proposed change — advanced:** make the door's summary state-driven in plain language — `جاهز: 12 مستندًا مفهرسًا` when loaded, `يحتاج نموذج تضمين` when not — and put the import under a "فعّل البحث في مستنداتك" card with the licence explanation collapsed behind "لماذا أستورد الملف بنفسي؟".
- **Effort:** M
- **Confidence:** high (door and page code; the strings are verbatim from the dump).
- **Falsification test:** ask a tester "أين أجد إعدادات المحرك أو إعادة ضبط التهيئة؟" with the app open on Settings; if they open `متقدم` and find documents, the label mispredicts. Also: does any string on the door or page contain the words `مستند` or `استيراد`? Today the door contains neither.
- **Structural:** yes (IA / placement).
- **Needs-phone:** no.
- **Outside the contract:** yes — `docs/31-ux-rework-council.md:176` fixes Advanced as "engine provider, API/ABI, reset onboarding, orphan cleanup", and `:180` explicitly removes embedding-model import from Settings ("moves to Media as the 'semantic search' prerequisite card"). This build does the opposite.

---

## R5-07 — The model page speaks engine: "الكود", bare context numbers, and a silent reload

- **Severity:** P3
- **Page + state:** Model detail page of the selected tiny model (`arabic char chat 28m q8 0 guard`), loaded; context window section; model control section.
- **Screenshots:** `15-model-detail-ar.png`
- **Dumps:** `15-model-detail-ar.xml`
- **Exact UI strings:** `نافذة السياق`; `سياق التدريب لهذا النموذج 512 رمزًا؛ القيم الأكبر تُقصّ عنده.`; row `512` / `مُطبَّق`; `التحكّم بالنموذج`; `مصدر القيم الافتراضية` / `الكود`; `الإعدادات المتقدمة` / `اعرض كل معاملات أخذ العيّنات والتحكّم الدقيق.`
- **Code:** `app/src/main/java/app/sirrak/ModelControlPanels.kt:107-110` prints `defaultSourceLabel(modelControl.defaultsSource())`, whose `DefaultSource.CODE` branch is `R.string.default_source_code` = `الكود` (`app/src/main/res/values/strings.xml:123`) — the only value in that family that is developer language; its siblings are `إعدادات التطبيق`, `بيانات النموذج`, `تعديلاتك`, `المحادثة` (:124-128). `app/src/main/java/app/sirrak/ModelDetailPage.kt:142-181` renders the context note, then rows whose entire label is `candidate.toString()`, and on click calls `modelControl.setContextTokens(candidate)` then `engine.load(...)` at :157-164 with no busy state and no confirmation.
- **Category:** terminology / control feedback; technical copy.
- **Consequence:** "the source of default values is the code" answers a question no user asked and tells them nothing they can act on; the meaningful alternatives ("app settings", "the model's own data") are already phrased for humans. In the context section the control is a list of bare integers with no unit at the point of choice — the unit appears only in the note above — and the one risky fact (changing the value reloads the model, and can fail or take time) is invisible. A tap changes the number and the engine reloads behind an inert screen; on a slow load the page looks frozen. The note also gives no memory consequence, although `docs/31:164` requires the context choice to be bounded by "the trained context and the RAM verdict".
- **Proposed change — simple:** `الكود` → `قيم مدمجة في التطبيق` (proposed); make each context row `512 رمزًا` and add the sentence `يُعاد تحميل النموذج عند التغيير.` (proposed) directly under the list.
- **Proposed change — advanced:** annotate each choice with its memory cost and the model's cap (`2048 · يحتاج نحو 1.4 غ.ب`), disable choices above the trained context with the reason inline, and show a "جارٍ إعادة التحميل…" state on the row while `engine.load` runs.
- **Effort:** S for copy; M for the reload/busy state and memory annotation.
- **Confidence:** high for the strings and the code path; medium for the "looks frozen" consequence (the captured model loaded fast, no screenshot of a slow reload exists).
- **Falsification test:** on a loaded model, tap a different context value and time the interval until the status row returns to `جاهز على الجهاز`; if there is no visible intermediate state and the row values do not change until the reload ends, the feedback defect is confirmed. For the copy: ask a tester what `الكود` means as a source of defaults — any answer other than "the app's built-in values" confirms it.
- **Structural:** no.
- **Needs-phone:** no (the load duration is device-dependent; the feedback gap is visible either way).
- **Outside the contract:** yes — `docs/31-ux-rework-council.md:164` requires the context choice to be bounded by the trained context **and** the RAM verdict; the shipped section shows the trained cap only.

---

## States not reviewed

- Settings, Voice and About in English (only `settings-root-en.xml` exists, and English is outside this scope's evidence set).
- Voice with a Whisper model loaded, and any dictation state (listening / transcribing / failed).
- Advanced with an embedding model installed, a replace, a removal, or indexed documents; the pending-reindex row.
- The licences sheet, the network-audit sheet and the AI-reports sheet themselves (the rows were reviewed, the sheets were not captured).
- Model page for a downloaded Qwen model, the 11 advanced sampling parameters, template picker/preview, seed and stop dialogs, and the "reset all" row.
- Dark theme on any settings page except `68-settings-dark-ar.png` (glanced, not analysed) and Lapis Night (`36b`, out of scope).
- 200% system font scale, landscape, tablet width, and English RTL mirroring — all absent from the pilot pack.
- First-run vs lived-in Settings were compared and are byte-similar; only the lived-in counts differ.

**Scope verdict.** Structurally, the ruled six-door drill-down exists and the live summaries are real (docs/31:362 satisfied), but the door primitive has no navigation affordance, so the model is invisible in practice; two of the six doors (`الصوت`, `متقدم`) are first-run dead ends, and the latter no longer holds what the ruling assigns to it. About ships a distribution claim that contradicts the artifact, Privacy hides its own proof behind an unmarked row, and the text-size control reports a multiplier instead of the size a user will actually get. These are fixable without redesign: one row primitive (chevron + action value), one honest channel field, one empty state, and one moved door. The underlying copy is disciplined and consistently dialect-free; the defects are in affordance and truthfulness, not in tone.

---

### Appendix — evidence index used

| Artefact | Rows/shots |
|---|---|
| Settings root | `59`, `35`, `68` (dark, unanalysed) |
| Appearance / text | `62`, `63`, `44`, `36`, `64` |
| Language | `37` |
| Privacy | `13`, `39` |
| Voice | `60` |
| Advanced | `38` |
| About | `61` |
| Model page | `15` |