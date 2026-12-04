# R6 — Onboarding & shell (Sirrak 1.5.0 UI/UX review)

**Reviewer scope:** onboarding paths (privacy → language → model), the no-model first-run contradiction, back/exit truth, onboarding↔shell handoff, language switch mid-flow, bottom-nav consistency and sub-page back.
**Evidence basis:** pilot pack `build/ux-audit/review-1.5/pilot` — signed **1.4.0** (versionCode 20, commit `2e0f488`), Pixel-class AVD (1080×2400 @420 dpi), Android 16 / API 36, Arabic RTL, Girih & Ink light, 100% app text unless stated. **Emulator-only; no phone run.** The pack is 1.4.0, so every finding is a 1.4.0 observation offered against 1.5.0, not a 1.5.0 build claim.
**Method:** read `README.md` and all 73 `valid=yes` manifest rows; parsed the XML dumps for text, bounds and clickable/enabled state; opened the relevant shots; verified every code reference with grep/read. No adb, emulator, Gradle, git or app edits. No other report in `reports/` was opened.
**Definitions used below:** *structural* = the fix changes navigation/state ownership or a shared component, not only copy or a local label. *needs-phone* = the claim can only be settled on physical hardware.

**Findings:** 7 — P1 ×1, P2 ×3, P3 ×3. Structural ×4. needs-phone ×0.

| id | title | severity | structural | needs-phone |
|---|---|---|---|---|
| R6-01 | Onboarding names a chat button that never renders; the bare chip is the only door | P1 | no | no |
| R6-02 | System BACK finishes onboarding from steps 2–3, contradicting the visible «رجوع» | P2 | yes | no |
| R6-03 | No Library-tab download badge; a running transfer is invisible from Chat | P2 | yes | no |
| R6-04 | The interrupted-turn note promises "generate now" while no model is loaded | P2 | no | no |
| R6-05 | Model step is a one-option door: no import, no catalogue, no Library link | P3 | yes | no |
| R6-06 | Language chosen mid-flow is applied only after finish, with no sign | P3 | no | no |
| R6-07 | Onboarding can never be re-run; `skipped` is written but never read | P3 | yes | no |

---

## R6-01 — Onboarding names a chat button that never renders; the bare chip is the only door

- **Severity:** P1
- **Page + state:** Onboarding 3 of 3, fresh install → Chat first run, no model (the path the screen itself offers via «لاحقًا»).
- **Screenshots:** `32-onboarding-03-ar.png`, `33-chat-first-run-no-model-ar.png`
- **Dumps:** `32-onboarding-03-ar.xml`, `33-chat-first-run-no-model-ar.xml`
- **Exact UI strings:**
  - Onboarding: «المتطلب الحقيقي: نموذج مثبّت على الجهاز؛ لا يوجد بديل تجريبي بلا نموذج. إن تخطّيت الآن، فزر «احصل على نموذج» في المحادثة يفتح المكتبة ← النماذج.»
  - Chat header: «لا يوجد نموذج» + « · غير محمّل» (dump carries U+2068/U+2069 isolates around «غير محمّل»)
  - The promised control’s label exists only as `engine_download_cta` = «احصل على نموذج» (`app/src/main/res/values/strings.xml:372`).
- **Code:**
  - `feature/models/src/main/java/app/sirrak/feature/models/OnboardingScreen.kt:471` renders the promise verbatim.
  - `app/src/main/java/app/sirrak/Panels.kt:89-95`: with `Unloaded` and `selected == null`, tapping the chip calls `navigator.select("library")` directly; the sheet is never opened.
  - `app/src/main/java/app/sirrak/Panels.kt:246-257`: the only «احصل على نموذج» button lives in the `Unloaded && selected == null` sheet branch — unreachable from the chat chip because of the branch at 89-95. Dead UI.
- **Category:** copy ↔ affordance contradiction; first-run recovery.
- **Consequence:** every user who takes the offered "later" path is told to press a button that is not on the chat screen. The actual route is tapping a status chip (correct destination, unlabelled as an action, no visible CTA). The promise is false exactly where the user has no other guidance; the one-tap path works only if the user guesses that the chip is a door. `OnboardingStore.skipped` is persisted and never used to soften this screen (see R6-07).
- **Proposed change:**
  - Simple: reword the prerequisite to name the control that exists — «… اضغط شريحة «لا يوجد نموذج» أعلى المحادثة لفتح المكتبة ← النماذج.» (proposed), and give the chip a button role/content description in Compose semantics.
  - Advanced: render the existing frozen string «احصل على نموذج» as a one-time setup banner on Chat when `skipped && selected == null && progress == null`, wired to `navigator.select("library")`; that makes the frozen promise true without new copy and consumes `skipped`.
- **Effort:** S (simple) / M (banner)
- **Confidence:** high (dump + code branch)
- **Falsification test:** fresh install → step 3 → «لاحقًا…» → dump Chat and grep every node for «احصل على نموذج»: zero hits; tap the chip → Library opens. If a build renders the CTA on Chat, the finding is false.
- **Structural:** no — the route exists; the promise/label is wrong.
- **Needs phone:** no
- **Outside contract:** no — PRODUCT.md:59 defines the no-model chip as the door that opens the Library; the contract is met by the chip, the onboarding sentence names a different control.

## R6-02 — System BACK finishes onboarding from steps 2–3, contradicting the visible «رجوع»

- **Severity:** P2
- **Page + state:** Onboarding 2 of 3 and 3 of 3 (any sub-state, including a running download).
- **Screenshots:** `31-onboarding-02-ar.png`, `32-onboarding-03-ar.png`
- **Dumps:** `31-onboarding-02-ar.xml`, `32-onboarding-03-ar.xml`
- **Exact UI strings:** «2 من 3», «3 من 3», «رجوع», «تخطّي الآن», «لاحقًا — سأحتاج نموذجًا أولًا»
- **Code:**
  - `app/src/main/java/app/sirrak/SirrakApp.kt:47`: the only app-level back handler is `BackHandler(enabled = navigator.canGoBack) { navigator.back() }`; during onboarding the shell does not exist and the page stack is empty, so the handler is disabled.
  - `feature/models/.../OnboardingScreen.kt:359-362` (and 328-331 for step 2): «رجوع» decrements `stepIndex`; no `BackHandler` is installed anywhere in the screen (grep finds none).
- **Category:** single truth for back/exit; onboarding state loss.
- **Consequence:** two back controls with different meanings on the same screen. The on-screen «رجوع» returns to the previous step; the system gesture/button finishes the Activity and drops the user to the launcher, losing the step position (relaunch starts at «1 من 3»), without confirmation. On step 3 this can also happen while a download is in flight; the transfer continues with only the system notification, and the next launch restarts onboarding. No data is lost, but the user is ejected mid-flow by the platform's most-used back affordance.
- **Proposed change:** install `BackHandler(enabled = stepIndex > 0) { stepIndex-- }` in `OnboardingScreen` so system back mirrors «رجوع» on steps 2–3; leave step 1 to the platform (exit). Optional: when `progress` is active on step 3, confirm the exit with the existing download wording instead of leaving silently.
- **Effort:** S
- **Confidence:** high (code; behaviour not captured)
- **Falsification test:** fresh install → step 2 → system back → app leaves to launcher; relaunch → «1 من 3». If a build stays on step 2, the finding is false.
- **Structural:** yes — it assigns back ownership to the flow, not to the shell.
- **Needs phone:** no (emulator gesture/3-button reproduces)
- **Outside contract:** no — DESIGN.md:403-405 makes step position explicit ("a progress bar and 'n of 3' label make position obvious"); the contract is silent on back, but Android's back is the second control on the same screen.

## R6-03 — No Library-tab download badge; a running transfer is invisible from Chat

- **Severity:** P2
- **Page + state:** Library / Models during an active download (29%), then Chat; nav on both.
- **Screenshots:** `19-library-models-downloading-ar.png`, `33-chat-first-run-no-model-ar.png`
- **Dumps:** `19-library-models-downloading-ar.xml`, `25-library-models-two-installed-ar.xml`, `33-chat-first-run-no-model-ar.xml`
- **Exact UI strings:** «قيد التنزيل: Qwen2.5 0.5B Instruct · 29%» (Library banner); nav labels «المحادثة», «المكتبة», «الإعدادات» — identical in every dump, with no count text; the shell carries no badge code.
- **Code:**
  - `core/design/src/main/java/app/sirrak/core/design/Shell.kt:86-108`: `NavigationBarItem` for each destination, with icon and label only — no badge, no download state, no service reference.
  - `app/src/main/java/app/sirrak/LibraryScreen.kt:406-417`: the only in-app face of a running transfer is a chip inside Library ("It stays here across all three segments"), so leaving Library removes the only persistent in-app signal.
- **Category:** bottom-nav consistency; silent cross-tab state.
- **Consequence:** a 229 MB (recommended) or 491 MB transfer started in onboarding/Library is invisible from Chat. The user who tapped «لاحقًا» lands on a chat whose chip says «لا يوجد نموذج · غير محمّل» while a model is downloading; the only cue is the system notification. This makes the skip-mid-download path look like nothing happened, and hides failures until the user revisits Library.
- **Proposed change:** bind the Library `NavigationBarItem` to the downloader/queue state and render an `M3 Badge` (dot or percent) for ACTIVE/QUEUED/VERIFYING; keep the existing Library chip as the detailed surface. Advanced: the same state as a one-line strip in Chat («جارٍ تنزيل النموذج… 29%», proposed) linking to Library → التنزيلات.
- **Effort:** S
- **Confidence:** high (dumps + shell code)
- **Falsification test:** start a download, switch to Chat, dump the nav: no badge node exists; compare with docs/31:161. If any build shows a Library badge, the finding is false.
- **Structural:** yes — shared shell state is missing, not a local label.
- **Needs phone:** no
- **Outside contract:** no — docs/31:161 specifies "badge on the Library tab while active".

## R6-04 — The interrupted-turn note promises "generate now" while no model is loaded

- **Severity:** P2
- **Page + state:** Chat, empty/no-model with a restored transcript ending in an unanswered question (shot 12).
- **Screenshots:** `12-chat-empty-ar.png`
- **Dumps:** `12-chat-empty-ar.xml`
- **Exact UI strings:** «سؤالك الأخير محفوظ دون إجابة. يمكنك توليد إجابة له الآن.» / «إعادة المحاولة» / header «لا يوجد نموذج · غير محمّل» / «151 / 1536 رمز تقديري»
- **Code:**
  - `feature/chat/src/main/java/app/sirrak/feature/chat/ChatScreen.kt:668-687`: when `store.interruptedTurn`, the note and «إعادة المحاولة» are rendered unconditionally — no engine-status gate.
  - `feature/chat/.../ChatStore.kt:1736-1742`: `retryInterrupted` calls `dispatch(lastUser, …)`, and `ChatStore.kt:592-598` maps `EngineStatus.Unloaded` to `failedTurn(NO_MODEL)`. The retry cannot generate.
- **Category:** state legality / false recovery affirmative.
- **Consequence:** the app states as fact that the saved question can be answered now, offers the action, and the action can only append a failure card («لا يوجد نموذج محمّل بعد.»). In the exact state where the user most needs the model door, the UI spends their tap on a guaranteed failure instead of routing them; the saved question remains unanswerable. For a first-run user, this is a second false promise after R6-01.
- **Proposed change:** gate the note/action on `engine.status is Ready`; when unloaded, replace it with one line naming the real prerequisite and a Library action (reuse «احصل على نموذج» as the CTA), keeping the saved question. Simple version: hide «إعادة المحاولة» and show the chip/door copy. Effort S.
- **Effort:** S
- **Confidence:** high (deterministic state path; observed state 12)
- **Falsification test:** in state 12, tap «إعادة المحاولة» → the transcript gains the no-model failure card, no answer. If a build routes to Library or holds the retry until a model is ready, the finding is false.
- **Structural:** no — one status guard.
- **Needs phone:** no
- **Outside contract:** no — DESIGN.md:414-417 requires failure states to name the typed reason and a retry, "never a spinner that lies"; this is the inverse, a retry that cannot run. The state is outside the contract’s stated transitions.

## R6-05 — Model step is a one-option door: no import, no catalogue, no Library link

- **Severity:** P3
- **Page + state:** Onboarding 3 of 3, fresh install, no model (RAM 2.47 GB, free 5.36 GB, recommended LFM2.5 350M).
- **Screenshots:** `32-onboarding-03-ar.png`
- **Dumps:** `32-onboarding-03-ar.xml`
- **Exact UI strings:** «اختر نموذجك» / «تنزيل النموذج الموصى به» / «لاحقًا — سأحتاج نموذجًا أولًا» / «نموذج صغير للتعلم والتجربة: سريع، لكن جودته في العربية محدودة وقد يخطئ. إن كانت ذاكرة جهازك تكفي فالأفضل Qwen2.5 1.5B.»
- **Code:**
  - `feature/models/.../OnboardingScreen.kt:346-352`: the primary action is `onDownload` for `recommendation.entry`; there is no import, catalogue-browse or Library action.
  - `OnboardingScreen.kt:481-507`: only `recommendation.entry` is rendered; the screen has no list.
- **Category:** onboarding path coverage / choice honesty.
- **Consequence:** a screen titled «اختر نموذجك» offers exactly one model and no way to choose another, import an existing GGUF, or open the Library that owns both — even though the same screen says a better model exists (Qwen2.5 1.5B) and the app's model story is user-imported weights. An offline user, or one who already copied a GGUF to the device, must infer that «لاحقًا» completes onboarding and then find Library → Models themselves. It is a recoverable but unnecessary detour at the moment of setup, and the "better model" sentence names an action the screen does not provide.
- **Proposed change:**
  - Simple: add a secondary text button under the CTA — «اختر نموذجًا آخر» or «استيراد ملف GGUF» (proposed) — that calls `finish(true)` then `navigator.select("library")` (push Models), or reuse the existing «فتح المكتبة».
  - Advanced: render the curated catalogue list on step 3 (models segment without chrome) so the recommendation is a default, not the only option.
- **Effort:** S (door) / L (embedded catalogue)
- **Confidence:** high (dump + code)
- **Falsification test:** dump 32 — only one download CTA, «رجوع», «لاحقًا»; search the screen for an import/Library node: none. If a build has the extra door, the finding is false.
- **Structural:** yes — adds a route out of the step.
- **Needs phone:** no
- **Outside contract:** yes, in the narrow sense — DESIGN.md:403-410 and docs/31:321 model step 3 as recommendation → download; nothing promises an import door there. PRODUCT.md:85 makes user-imported models the model path, so the gap is a product-flow gap, not a violation.

## R6-06 — Language chosen mid-flow is applied only after finish, with no sign

- **Severity:** P3
- **Page + state:** Onboarding 2 of 3, choosing English (the only captured state is Arabic with both radios).
- **Screenshots:** `31-onboarding-02-ar.png`
- **Dumps:** `31-onboarding-02-ar.xml`
- **Exact UI strings:** «اختر لغة الواجهة. يمكنك تغييرها لاحقًا من الإعدادات.» / «English» / «العربية»; Settings equivalent note: «تغيير اللغة يعيد تحميل الواجهة ويحفظ اختيارك.»
- **Code:**
  - `feature/models/.../OnboardingScreen.kt:289-296`: `onSelect` calls `settings.setLanguage(...)` and nothing else — no `recreate()`.
  - `feature/settings/src/main/java/app/sirrak/feature/settings/SettingsScreen.kt:161-166`: the Settings panel calls the same setter and then `context.findActivity()?.recreate()`.
- **Category:** language switch mid-flow; control consistency.
- **Consequence:** tapping «English» moves the checked radio (state updates) but the screen stays Arabic through step 3, because resources are resolved from the Activity base context wrapped at `attachBaseContext` (MainActivity.kt:11-13); only `finish()` recreates the activity (OnboardingScreen.kt:161-164). The user who just chose English reads the rest of setup — including the step-3 consequence copy and the download decision — in the language they did not choose, with no note that the choice applies at the end. The Settings control does the opposite (instant reload), so the same radio behaves two ways in one app.
- **Proposed change:** call `activityContext.findActivity()?.recreate()` after `setLanguage` in onboarding (step index is `rememberSaveable` and survives), or, if the deferred apply is intended (DESIGN.md:405), add the existing Settings note to step 2 so the behaviour is stated rather than silent.
- **Effort:** S
- **Confidence:** high on code path; the English selection itself is **not captured** (the pilot only holds the Arabic state).
- **Falsification test:** fresh install → step 2 → tap English → without leaving the screen, check the step counter/title language. If the UI flips to English before finish, the finding is false.
- **Structural:** no
- **Needs phone:** no
- **Outside contract:** no — DESIGN.md:405 says finishing recreates the activity so a language change applies immediately; the deferral is designed, the silence is not. The Settings note already exists as frozen copy.

## R6-07 — Onboarding can never be re-run; `skipped` is written but never read

- **Severity:** P3
- **Page + state:** Settings root and Settings → Advanced, first run; store state after a skip.
- **Screenshots:** `35-settings-first-run-ar.png`, `38-settings-advanced-first-run-ar.png`
- **Dumps:** `35-settings-first-run-ar.xml`, `38-settings-advanced-first-run-ar.xml`
- **Exact UI strings:** root: «الإعدادات» / «الأقسام» / «متقدم» / «الصوت» / «عن سِرِّك»; Advanced: «متقدم», «مستنداتك ومحرك البحث الدلالي», «استيراد نموذج تضمين (‎.litertlm‎)» — no reset row.
- **Code:**
  - `app/src/main/java/app/sirrak/SharedPrefsModelManagerStores.kt:55-58`: "Reset exists for tests and for a future 'run onboarding again' action; it is not exposed in the UI yet."
  - `core/models/src/main/java/app/sirrak/core/models/Onboarding.kt:17-24`: `skipped` is persisted as "the user continued without a model"; grep shows no reader outside the store/tests.
- **Category:** lifecycle/re-entry; dead state.
- **Consequence:** setup is one-shot and one-tap-skippable: a user who skipped (or wants to revisit the privacy/language/model screens) has no way back. `skipped` records the choice, but no surface — chat, Library, Settings — reads it, so nothing in the UI distinguishes "configured" from "skipped" (exactly the state R6-01 and R6-04 mishandle). docs/31:176 lists "reset onboarding" in the Advanced page, so the ruling is not implemented.
- **Proposed change:** add the row docs/31:176 already specifies — «إعادة تشغيل الإعداد الأولي» (proposed) in Advanced, calling `OnboardingStore.reset()` + `findActivity()?.recreate()`, with a confirm dialog naming that chats/models are untouched. Use `skipped` for the R6-01 banner at the same time.
- **Effort:** S
- **Confidence:** high (dumps + code + docs)
- **Falsification test:** search Settings root/Advanced for a reset node: none in dumps 35/38; grep for `reset()` callers: only tests. If a build exposes it, the finding is false.
- **Structural:** yes — adds a lifecycle route and makes persisted state live.
- **Needs phone:** no
- **Outside contract:** no — docs/31:176 explicitly places "reset onboarding" in Advanced.

---

## Adjacent observation (not counted, unverified)

**Two adopters for one downloaded file.** `OnboardingScreen.kt:254-270` still imports a completed download into the model store, although the host now runs `app/src/main/java/app/sirrak/ModelAdoptionCoordinator.kt` for exactly this (its own doc, lines 18-20, says adoption must happen once and "regardless of which screen is open", naming defect G4). Both observe the same `downloader.progress` INSTALLED emission; `FileModelStore.importFile` moves the file, so the loser throws "downloaded file is missing" and the coordinator then emits `Event.Failed("import_failed")` and `bridge.markFailed`, which can surface as a spurious `library_adoption_failed` banner after a successful install and leave the Downloads row failed. This is a race, not observed in the pilot; it needs a repeat-download test on a device/emulator before being filed as a finding. Removing the onboarding effect (the coordinator owns it) is the likely fix.

## States not reviewed

- Onboarding in **English / LTR** and the result of selecting English mid-flow (shot 31 is Arabic only).
- Onboarding at **130%** app text, dark theme (Lapis Night), and 720×1280 / tablet / landscape — steps 30–32 exist only at 100%, light, 1080×2400.
- Onboarding **download progress, success, failure, pause, metered-consent and licence-consent** states — the pack has none; only the step-3 initial state. The "finish after install" state («تم تثبيت النموذج.» / «ابدأ المحادثة») and the Arabic smoke test are not captured.
- **System back** on onboarding (code-inferred only) and the **skip-mid-download** handoff to Chat.
- Chat first run **after** a skip with a transfer in flight (the R6-03 consequence) — not captured.
- Android **predictive back** animation and TalkBack reading order on the onboarding pager (no accessibility dump beyond text nodes).
- **Phone hardware**: no real-device run; all layout, performance and touch claims here are emulator-scoped and deliberately not asserted for phones.
- Recordings `recordings/rec-chat.mp4` and `rec-import.mp4`: per the manifest they cover Chat and Media import only; no onboarding or shell-transition state is described, so they add no R6 evidence. I did not extract frames.

## Scope verdict

The onboarding gate is structurally sound: three steps, explicit counters, a real downloader, no demo fallback, and the shell correctly does not exist until setup ends. The defects are at the seams, not in the flow's bones. **R6-01 is the one that matters for 1.5.0**: the only recovery sentence the skipping user is given names a control that is dead code in the current chat, so the first-run promise is false at the exact moment the user is unassisted; the chip route works but is unlabelled as an action. **R6-02** is the second structural gap — two back controls disagree, and the platform's one drops the user out of setup. R6-03/04 are honesty/state-legality defects: a transfer that is invisible from Chat, and a retry that cannot run. R6-05/06/07 are scope-polish: a one-option model step, a silent deferred language switch, and a setup that can never be revisited while its `skipped` flag is dead data.

No finding implies data loss or an unrecoverable state; none requires phone hardware to settle. Four of seven are structural (back ownership, shell badge state, a route out of step 3, onboarding lifecycle). The 1.4.0 evidence is strong enough for these seven; the English/LTR onboarding, download-failure and install-finished states are the gaps a 1.5.0 capture pass should close before sign-off.
