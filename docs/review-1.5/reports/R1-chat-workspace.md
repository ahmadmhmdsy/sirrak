# R1 — Chat workspace (1.5.0 UI/UX review)

**Reviewer:** R1 (chat workspace) · **Build:** signed 1.4.0 (versionCode 20), `libre`, commit `2e0f488` · **Evidence:** `build\ux-audit\review-1.5\pilot` (emulator-5556, Pixel-class, 1080x2400 @420dpi, API 36, Arabic RTL, Girih & Ink light unless stated) · **Date:** 4 Dec 2026.

**Scope:** Chat empty/no-model, first run, streaming, answered, error, history, attach sheet, passport, 130% text, dark theme, plus `rec-chat.mp4`. Read-only: no adb, emulator, Gradle or git; no app edits.

**Method and limits:** screenshots and `uiautomator` dumps are the only rendered evidence; strings are quoted from the dumps verbatim (bidi isolate marks omitted). Rows marked `valid=no` in the manifest are used only where the pilot README explicitly names them as evidence (`49`/`49c` for the composer break, `50c`/`50d` for the replication), and are labelled as such. No phone, Play build or physical keyboard/gesture-nav run exists; every claim about device-only behaviour is marked `needs-phone`.

**Findings at a glance:** 8 total — **P0 ×1, P1 ×2, P2 ×4, P3 ×1**; structural ×5; needs-phone ×1; outside-contract ×6.

---

## R1-01 — A one-word prompt is refused as "too long", with three different context numbers on one screen

- **Severity:** P0
- **Page / state:** Chat → answered-with-error (model ready, 1-word prompt) and a fresh conversation that reproduces it.
- **Evidence:** `50-chat-streaming-ar.png` + `50-chat-streaming-ar.xml` (valid); `50c-chat-streaming-ar.png` + `50c-chat-streaming-ar.xml` (manifest `valid=no`, but the README names it as the replication after «محادثة جديدة»); `50d-chat-answer-ar.png/.xml`; corroborated by `54-chat-model-sheet-ar.png/.xml` and `49d-chat-after-ime-back-ar.xml`; recording `recordings/rec-chat.mp4`.
- **Exact strings:** «السؤال أو المرفق أطول من نافذة سياق هذا النموذج (نحو 2048 رمزًا).» · «اختصر السؤال أو المرفق ثم أعد المحاولة.» · «تعديل السؤال» · «إعادة المحاولة» · meter «157 / 1536 رمز تقديري» (50) and «141 / 1536 رمز تقديري» (50c) · passport «سياق التدريب» / «512» (54).
- **Code:** `feature/chat/src/main/res/values/strings.xml:119` (the "2048" is literal copy) · `feature/chat/src/main/java/app/sirrak/feature/chat/ChatStore.kt:606` and `:642-655` (pre-flight `promptFits`) · `engine/llamacpp/.../LlamaCppEngine.kt:417-428` (native status 1 → `PROMPT_TOO_LONG`).
- **Category:** trust / error-state truthfulness.
- **Consequence:** the turn is refused although its own meter says 157 of a 1536 budget (~10 %) and the prompt is "Hello". The refusal tells the user to shorten a word that cannot be shortened. «إعادة المحاولة» resends the identical prompt, so the only offered recovery loops. Because the copy says 2048 while the meter says 1536 and the passport says the model trained at 512, a user cannot tell which number is real — this is a state/trust failure, not a cosmetic one.
- **What the code path actually is:** the pre-flight at `ChatStore.kt:655` returns `estimated <= promptBudget`; with the meter's own figures (157 ≤ 1536) it should pass, so the captured refusal is emitted either by the native fit check (`llama_jni.cpp:343-349`, `nt + max_tokens > n_ctx` → status 1) or by a request `maxTokens` that makes `promptBudget` 0 while the meter was computed from a different value. The screen cannot distinguish these, and neither can the reviewer without logcat. **Mechanism unproven; the contradiction is proven.**
- **Proposed change:** *Simple* — make one number authoritative: render the limit from the same `TokenBudget` the meter uses (`meter_tokens` argument), and replace the hardcoded «2048» with that value; when the prompt is short, never use the trim copy. *Advanced* — resolve the budget from the **loaded** engine (`n_ctx` as reported by the engine), persist it with the turn, and have the native refusal carry its actual `prompt/max/n_ctx` into a diagnostic row rather than a user-facing trim instruction.
- **Effort:** S for the copy/limit; M for the single-source budget.
- **Confidence:** high on the contradiction; medium on the emitter.
- **Falsification test:** load Qwen2.5 0.5B, start a new conversation, send «Hello»; if it streams, the finding is refuted. Then check `adb logcat` for `conversation does not fit context: prompt=… max=… n_ctx=…` to identify which layer refused.
- **Structural:** yes. **Needs-phone:** no. **Outside contract:** yes — `PRODUCT.md:35` ("honest about its limits … rather than magical") and `DESIGN.md:374` (every failure typed and dismissible).

---

## R1-02 — While typing, the composer and send control are painted under the system navigation bar

- **Severity:** P1
- **Page / state:** Chat → composing with the keyboard up (draft "Hello"), before and after ENTER.
- **Evidence:** `49-chat-streaming-ar.png/.xml`, `49b`, `49c-after-enter-ar.png/.xml` (all manifest `valid=no`, but the README records the state as "composer and send hidden behind system nav"); `49d-chat-after-ime-back-ar.png/.xml` (valid) shows the restored layout after BACK. Recording `rec-chat.mp4`.
- **Exact strings:** composer placeholder «اسأل عن أي شيء…»; send content-desc «إرسال»; ime action produced no visible change in 49c.
- **Code:** `feature/chat/src/main/java/app/sirrak/feature/chat/ChatScreen.kt:272` (`ReadingColumn(modifier = modifier.imePadding())`) and `:238`; `core/design/src/main/java/app/sirrak/core/design/Common.kt:67` (ReadingColumn applies `statusBarsPadding()` only — no navigation-bar inset of its own).
- **Category:** layout / reachability.
- **Consequence:** measured bounds in 49: EditText `[331,2227][875,2353]`, send `[58,2232][184,2358]`, while the three system nav buttons occupy roughly y 2232–2400. The bottom destinations («المحادثة/المكتبة/الإعدادات») are absent from the dump in 49/49c. The send disc is under the nav bar, so the primary action is not reliably tappable; ENTER changed nothing for ≥30 s (49c is 31 s after 49b), then the layout recovered only when BACK dismissed the IME (49d: composer `[331,1847][875,1985]`). This directly contradicts `DESIGN.md:179`: "composer pinned above the IME".
- **Proposed change:** *Simple* — apply `navigationBarsPadding()` to the composer row (or `windowInsetsPadding(WindowInsets.navigationBars)` on the reading column) in addition to `imePadding()`, so the two insets cannot cancel. *Advanced* — own all insets once in the shell (Scaffold content padding) and let the chat consume none, with a UI test that asserts the composer's bottom ≥ nav-bar top for ime=0 and ime>0.
- **Effort:** S.
- **Confidence:** medium — the frames are marked invalid, and the 3-button emulator nav is harsher than gesture nav.
- **Falsification test:** on a phone, focus the composer, type 5 characters and hold the keyboard open; capture a dump. If the send disc's bounds stay above the nav-bar inset, the finding is refuted. Repeat with gesture navigation.
- **Structural:** yes. **Needs-phone:** yes. **Outside contract:** yes — `DESIGN.md:179`.

---

## R1-03 — The token meter's denominator is an app-wide constant, shown even with no model and for a 512-context model

- **Severity:** P1
- **Page / state:** Chat → empty with no model (12), streaming (51), answered (51b), passport (54).
- **Evidence:** `12-chat-empty-ar.png/.xml` (valid: «لا يوجد نموذج · غير محمّل» and meter «151 / 1536 رمز تقديري»), `51`, `51b`, `54`, `66`.
- **Exact strings:** «151 / 1536 رمز تقديري» (12, no model) · «141 / 1536 رمز تقديري» (51) · «164 / 1536 رمز تقديري» (51b) · «جواز النموذج» / «سياق التدريب» / «512» (54) · «≈ 10 رمز/ث» (51b).
- **Code:** `core/runtime/src/main/java/app/sirrak/core/runtime/ChatBudget.kt:42` (`DEFAULT_CONTEXT_TOKENS = 2048`) and `:44-61` · `app/src/main/java/app/sirrak/AppComposition.kt:104` (`ContextWindowProvider { config.engine.contextTokens }`) · `feature/chat/.../ChatStore.kt:269` (initial budget computed before any model is loaded).
- **Category:** information honesty / model-state.
- **Consequence:** the meter presents 1536 as *this model's* window in every state. With no model loaded there is no window at all, yet a budget line is shown; with the 28M model the passport says its training context is 512, so 1536 is larger than the model was trained for. Users will size their questions (and judge the R1-01 error) against a number the app invented from `app.json`, not from the loaded model. The line is deliberately quiet and labelled «تقديري», but the denominator is not an estimate of anything.
- **Proposed change:** *Simple* — hide `PromptMeter` when `EngineStatus` is not Ready (12 currently shows it with no model) and label the source when it is shown ("نافذة التحميل" vs training context). *Advanced* — feed the meter from the engine's loaded `n_ctx` (the same value the native fit check uses), and show «512 سياق التدريب» as a separate, clearly-named row; if the two differ, say so once.
- **Effort:** S (hide) / M (single source of truth).
- **Confidence:** high for the visible numbers; medium for which value the engine actually uses.
- **Falsification test:** with no model selected, open Chat and read the meter: if no meter is present, the first half is refuted. Load the 28M model and open the passport: if the meter denominator changes to 512, the second half is refuted.
- **Structural:** yes. **Needs-phone:** no. **Outside contract:** yes — `PRODUCT.md:35`; `ChatMeter.kt:20-23` itself promises estimates "never as exact tokenizer output".

---

## R1-04 — In the no-model state the offered retry must fail, and the only working door is an unlabelled chip

- **Severity:** P2
- **Page / state:** Chat → empty, no model (12); first run, no model (33).
- **Evidence:** `12-chat-empty-ar.png/.xml`, `33-chat-first-run-no-model-ar.png/.xml`.
- **Exact strings:** «لا يوجد نموذج · غير محمّل» · «سؤالك الأخير محفوظ دون إجابة. يمكنك توليد إجابة له الآن.» · «إعادة المحاولة» · first-run «مساعدك الخاص، يعمل على جهازك ولا يغادره.» · «لا حساب. لا سحابة. لا تتبّع.» · «جرّب أن تسأل».
- **Code:** `feature/chat/.../ChatStore.kt:592-598` (`EngineStatus.Unloaded -> items += failedTurn(NO_MODEL)`) and `:1736-1742` (`retryInterrupted` re-dispatches the same turn) · `app/src/main/java/app/sirrak/Panels.kt:89-95` (chip alone routes to Library when no model is selected).
- **Category:** state clarity / dead-end recovery.
- **Consequence:** in 12 the card's primary action «إعادة المحاولة» calls `retryInterrupted`, which dispatches into the same `Unloaded` branch and produces another «no model» failure — the button cannot succeed, and it looks like the way forward. The real path is the header pill, which says «لا يوجد نموذج · غير محمّل» with no verb, no chevron and no «فتح المكتبة», so it reads as a status label rather than the door the code makes it. First-run 33 adds four prominent suggestion cards with no statement that a model must be installed first; the header chip is again the only door.
- **Proposed change:** *Simple* — in the no-model state, replace the retry with a lapis «اختر نموذجًا» that routes to Library, and add a one-line banner above the suggestions: «نزّل نموذجًا أولًا لتجربة الأسئلة» (proposed). Keep «إعادة المحاولة» only when a model is ready. *Advanced* — make the chip's no-model variant a filled action ("أضف نموذجًا"), not a status pill.
- **Effort:** S.
- **Confidence:** high for the dead retry path (code + string); medium that a tap was actually attempted in 12 (not captured).
- **Falsification test:** with no model, tap «إعادة المحاولة» in 12; if the app opens Library or the composer instead of appending a no-model error, the finding is refuted.
- **Structural:** yes. **Needs-phone:** no. **Outside contract:** yes — `DESIGN.md:374` (typed failure with a remedy); a retry that must fail is not a remedy.

---

## R1-05 — The model chip ellipsises the model name at 100 % and collapses to "ara..." at 130 %

- **Severity:** P2
- **Page / state:** Chat → ready, various models; 130 % app text size; dark.
- **Evidence:** `50` («Qwen2.5...»), `53-chat-attach-sheet-ar.png` and `54-chat-model-sheet-ar.png` («arabic ch...»), `65a-chat-130-ar.png/.xml` («ara...»; dump bounds of the label `[721,199][817,260]`), `66`.
- **Exact strings:** chip «Qwen2.5... · جاهز على الجهاز» (50) · «arabic ch... · جاهز على الجهاز» (53/54) · «ara... · جاهز على الجهاز» (65a).
- **Code:** `core/design/src/main/java/app/sirrak/core/design/Chat.kt:489-498` (`maxLines = 1`, `TextOverflow.Ellipsis`, weighted label) · `feature/chat/.../ChatScreen.kt:279-286` (chip lives in a `weight(1f, fill = false)` box competing with the wordmark and three icon buttons).
- **Category:** typography / identity of state.
- **Consequence:** at the supported 130 % size the user cannot tell which of two installed models is answering — the only remaining identifier is the passport sheet, which is opened *by that chip*. The header keeps the wordmark at full size and squeezes the state that matters. `DESIGN.md:171` requires every screen to survive font scale 1.3.
- **Proposed change:** *Simple* — at 130 % drop the status suffix («· جاهز على الجهاز») first (it is repeated in the passport and in the sheet) and give the name the full pill; or show a short model alias. *Advanced* — let the header wrap to a second line at large font scales, or move the chip to its own row under the wordmark.
- **Effort:** S.
- **Confidence:** high.
- **Falsification test:** set app text to 130 %, open Chat with a long-named model; if the full display name is readable in the header, the finding is refuted.
- **Structural:** no. **Needs-phone:** no. **Outside contract:** yes — `DESIGN.md:171`, `PRODUCT.md:98` (dynamic type).

---

## R1-06 — The passport sheet's primary action is "unload the model"; opening the Library is a text link

- **Severity:** P2
- **Page / state:** Chat → model passport bottom sheet (ready).
- **Evidence:** `54-chat-model-sheet-ar.png/.xml`; `53` (same sheet family).
- **Exact strings:** «جواز النموذج» · «هذه حقائق النموذج المحمّل من ملفه وترويسة GGUF، لا تقديرات.» · «صفحة النموذج» · «إلغاء تحميل النموذج» · «افتح المكتبة».
- **Code:** `app/src/main/java/app/sirrak/Panels.kt:183-188` (`Button(onUnload)` filled, then `TextButton(onOpenLibrary)`).
- **Category:** action hierarchy.
- **Consequence:** the sheet exists to *read* facts, yet its one filled lapis button unloads the model — the most disruptive action in the surface — while the benign navigation («افتح المكتبة») and the model page are low-emphasis text. A user who opens the passport to check the context size and taps the obvious button loses the loaded model (and, on a phone, pays the reload time). This inverts the hierarchy the rest of the app uses, where lapis marks the forward action.
- **Proposed change:** *Simple* — make «افتح المكتبة» the filled button and «إلغاء تحميل النموذج» a text button (or a madder-toned destructive row with confirmation). *Advanced* — split the sheet into "facts" (read-only, dismiss) and a small overflow menu for unload.
- **Effort:** S.
- **Confidence:** high (visible hierarchy).
- **Falsification test:** open the passport on a ready model; if the filled button navigates rather than unloads, the finding is refuted.
- **Structural:** no. **Needs-phone:** no. **Outside contract:** no — the contract fixes lapis as *the* action colour but does not rank sheet actions; this is a hierarchy judgement.

---

## R1-07 — The streaming stats contradict themselves: one label, two speed definitions, and an ETA that grows

- **Severity:** P2
- **Page / state:** Chat → streaming (28M model) and the answered state of the same turn.
- **Evidence:** `51-chat-streaming-ar.png/.xml` (screenshot at 0 s: «0 ث», «≈ 3.6 رمز/ث», «بقي ≈ 26 ث»; dump at 5 s: «5 ث», «≈ 2.7 رمز/ث», «بقي ≈ 30 ث»), `70-chat-tiny-answered-ar.png/.xml` (12 s: «≈ 1.5 رمز/ث», «بقي ≈ 40 ث»), `51b-chat-answered-ar.png/.xml` («≈ 10 رمز/ث», «164 / 1536»). `recordings/rec-chat.mp4`.
- **Exact strings:** «أكتب الإجابة…» · «5 ث» · «≈ 2.7 رمز/ث» · «بقي ≈ 30 ث» · «إيقاف» · answered «≈ 10 رمز/ث» · «164 / 1536 رمز تقديري».
- **Code:** `feature/chat/src/main/res/values/strings.xml:147` (`wait_eta`) · `feature/chat/.../ChatMeter.kt:53-58` (one «رمز/ث» label) · `core/runtime/.../ChatBudget.kt:69-75` (`GenerationSpeed`, text-length estimate over the measured duration).
- **Category:** progress / performance honesty.
- **Consequence:** the same turn reports 2.7, then 10 tokens/s. The meter's final figure is a *decode-only* estimate over the final text, while the streaming figure is the running rate since send (prefill included); both carry the same «≈ n رمز/ث» label, so the user sees a 3.7× jump with no explanation. «بقي ≈ 30 ث» at 5 s and 40 s at 12 s means the remaining time grows as the answer advances — it is an extrapolation that never converges, not progress. The rate is also printed twice (streaming header + meter line) on the same screen (51/70). The stop control is present and correctly labelled, which is the one part that holds up.
- **Proposed change:** *Simple* — show one rate (decide: end-to-end, including prefill) and one place; drop «بقي» unless a stable estimate exists (e.g. only after 20 tokens and with a floor). *Advanced* — separate «prefill» from «decode» in the stats row («تجهيز 2.1 ث · توليد 3.4 رمز/ث») and use the engine's real token counts rather than a char estimate.
- **Effort:** S–M.
- **Confidence:** high on the contradiction; medium on which number is "right".
- **Falsification test:** stream one answer, log the timestamps at 0/5/12 s and at completion, and compare the final rate with `(final tokens − tokens at 5 s) / 7 s`. If the displayed final rate matches that quotient under the same definition, the finding is refuted.
- **Structural:** yes. **Needs-phone:** no. **Outside contract:** yes — `PRODUCT.md:35` ("honest about its limits (speed …)").

---

## R1-08 — History rows give no sign that a conversation's last turn failed

- **Severity:** P3
- **Page / state:** Chat / history → conversation drawer with search.
- **Evidence:** `52-chat-history-ar.png/.xml` (valid). Rows: «Hello» / snippet «Hello» / «1 رسالة»; «ما الفرق بين القياس والاستنباط في أصول الفقه؟» / snippet «Hello» / «2 رسالة».
- **Exact strings:** «المحادثات» · «ابحث في محادثاتك…» · «رسالة» · «خيارات المحادثة» · dates «02‏/12‏/2026».
- **Code:** `feature/chat/src/main/java/app/sirrak/feature/chat/ChatHistory.kt:451-457` (row preview) and `ChatStore.kt:1207-1214` (`failedTurn` is an assistant item with empty text and no rendered marker in the row).
- **Category:** state visibility / history.
- **Consequence:** the two conversations created by the R1-01 failure — including the one whose first question was the «ما الفرق…» prompt and whose second turn errored — appear in history as ordinary rows. The row preview falls back to the user's own «Hello», and the count under-reports what happened. Reopening a row gives no cue that the answer is missing; the user must re-enter the conversation to discover the failure. The drawer itself is otherwise clear: search, active-row tint, per-row «خيارات المحادثة», and a close/back control at 48 dp all read well.
- **Proposed change:** *Simple* — add a small status token to the row when the last assistant turn is failed: «تعذّرت الإجابة» in madder (proposed wording), keeping the existing snippet. *Advanced* — a status field on the conversation summary so history can distinguish answered / failed / stopped / unsent without loading the transcript.
- **Effort:** S.
- **Confidence:** medium — inferred from the row previews and counts, not from a tap-through.
- **Falsification test:** create a conversation whose turn fails, open history: if that row shows a failure badge or a different count, the finding is refuted.
- **Structural:** no. **Needs-phone:** no. **Outside contract:** no — no rule governs history previews.

---

## States not reviewed

- Chat error after a **genuine** 8 000-character paste (the copy is a legitimate path per `docs/36`; only the false positive was tested here).
- Chat **stop mid-stream** and the partial-answer recovery strip («توقّفت الإجابة هنا…» / «متابعة»): not captured; `rec-chat.mp4` ends before a stop.
- Chat **no-model send** from a suggestion card (does it append a typed error, open the Library, or do nothing?).
- Chat **conversation options** sheet (rename / delete / export) and history **search results / no-results** state.
- Attach sheet **tapping a disabled kind** (مستند/صورة) and the «نص مشارك» paste dialog.
- **130 % + dark** together; **200 %** (not offered); landscape and tablet.
- Answered state with a **Qwen2.5 0.5B** model: blocked by R1-01, so all "answered" evidence is the 28M char model.

## Scope verdict

The chat workspace is strongest where it was designed most deliberately: the empty first-run promise and its ruled suggestion deck (33), the streaming stop control (51/70), the passport's fact rows (54), and the history drawer's search, active-row marking and row menu (52). Where it fails, it fails on **state truthfulness rather than decoration**: R1-01 is a P0 because the screen simultaneously asserts 2048, 1536 and 512, and refuses a one-word prompt while offering a retry that repeats the refusal; R1-02 is the only reachability failure in the surface; R1-03 makes every one of those numbers a config constant rather than the loaded model's window. R1-04 and R1-05 are the two places where the model state is unreadable or a dead end (the unlabelled chip door, the collapsed chip name). R1-06 and R1-07 are hierarchy/measurement problems that a user feels but can work around. R1-08 is minor. The chat surface does **not** need a redesign; it needs one authoritative budget number, an inset that cannot cancel, and a no-model CTA that can actually succeed. Nothing here should be fixed by new copy alone: R1-01 and R1-03 are the same defect seen twice, and fixing the copy without the budget will move the false error, not remove it.
