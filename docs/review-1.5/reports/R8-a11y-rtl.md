# R8 — Accessibility & RTL

**Review:** Sirrak 1.5.0 UI/UX audit · reviewer R8 · read-only
**Evidence:** `build/ux-audit/review-1.5/pilot/shots/` + `.../pilot/dumps/` (uiautomator XML)
**Device basis:** Pixel-class emulator, 1080 × 2400 @ 420 dpi (density 2.625; 1 dp = 2.625 px; 48 dp = 126 px), Android 16 / API 36. 720 px captures (46, 46b) are 320 dpi and were excluded from dp arithmetic. System locale en-US, app locale Arabic (RTL) unless a shot is suffixed `-en`.
**Method:** labels, roles, checked state, clickable bounds and traversal order read from the XML; rendering read from the shots; contrast computed from the tokens in `DESIGN.md` with WCAG 2.x relative luminance. No live TalkBack session and no phone were available.

## Findings

| id | finding | sev | structural | needs-phone |
|---|---|---|---|---|
| R8-01 | Latin values flip around Arabic text: "kB 513", "MB 36", "%100" | P2 | yes | no |
| R8-02 | Model chip truncates the model name to "ara…" at 130 % | P2 | no | no |
| R8-03 | Disabled attachment reasons render at 4.0–4.2:1 | P2 | yes | no |
| R8-04 | Composer laid out under the system navigation bar during text entry | P2 | yes | yes |
| R8-05 | Arabic count noun is invariable: "2 رسالة" | P3 | no | no |

---

### R8-01 — Trailing Latin values reverse inside Arabic sentences

- **Severity:** P2
- **Page + state:** Media tab, storage line (55; 100 %); Library › Models, selected model row (64a at 130 %, 67 at 100 %); Settings door row "المظهر" (68; 100 %). All Arabic RTL.
- **Screenshots / dumps:** `55-library-media-ar.png` / `55-library-media-ar.xml`; `64a-library-models-130-ar.png` / `64a-library-models-130-ar.xml`; `67-library-dark-ar.png` / `67-library-dark-ar.xml`; `68-settings-dark-ar.png` / `68-settings-dark-ar.xml`. The two files named `-dark` are light-rendered Lapis Night, not night mode — see Evidence limits.
- **Exact strings (logical, from the dumps):**
  - `المساحة المستخدمة: 513 kB` → renders as **"kB 513"** before the Arabic ("kB 513 :المساحة المستخدمة").
  - `المحدد · 36 MB` → renders **"MB 36 ·"** (the unit leads the number).
  - `النظام · حجم النص 100%` → renders **"%100"** (the percent sign leads the number).
- **Code:**
  - `app/src/main/java/app/sirrak/MediaLibrarySection.kt:236` — `stringResource(R.string.media_storage, MediaText.bytes(...))`; the value comes from `media/MediaText.kt:15-20` as `"513 kB"`.
  - `app/src/main/java/app/sirrak/LibraryScreen.kt:1099` — `stringResource(R.string.engine_selected) + " · " + model.sizeLabel` (same concat in `Panels.kt:452`).
  - `feature/settings/src/main/java/app/sirrak/feature/settings/SettingsPlugin.kt:56-60` — door summary passes `percent` into `settings_door_appearance_value` (`feature/settings/src/main/res/values/strings.xml:22`, `%2$d%%`).
  - The fix already exists in the codebase: `core/design/src/main/java/app/sirrak/core/design/Accessibility.kt:53` (`bidiIsolated`, FSI…PDI) and `FontScale.kt:154-157` (percent laid out `TextDirection.Ltr`), which is why the same value reads "130%" correctly in 63 while the door summary reads "%100" in 68.
- **Category:** RTL / bidi.
- **Consequence:** the number and its unit are separated by a neutral space that resolves to the paragraph direction, so the unit is painted on the wrong side. Arabic-first readers get unit-first values on three surfaces, and at 130 % this is the *selected model* line — the one place that says which model is active. `settings_door_appearance_value` is the same class of defect already fixed for the model status (`Chat.kt:501-503`, I18N-04) and for source chips (`Chat.kt:366`), so the omission is inconsistent rather than deliberate.
- **Proposed change:** *Simple* — wrap the interpolated value at the three call sites: `bidiIsolated(MediaText.bytes(...))`, `bidiIsolated(model.sizeLabel)`, and isolate the percent (or format the summary as two spans with `TextDirection.Ltr` on the value). *Advanced* — make `SirrakFormat.bytes/percent` return direction-isolated strings, or add a lint/test that fails when a string resource with `%1$s`/`%d` is composed in Kotlin without isolation; extend `BidiIsolationTest`.
- **Effort:** S
- **Confidence:** high (logical text, rendered text and helper all verified).
- **Falsification test:** on the emulator, open Settings (door row), the Media tab and Library › Models with an installed model; if any of the three renders the number before the unit/percent at 100 %, this finding is wrong. Re-check at 130 %.
- **Structural:** yes — a string-format layer that does not isolate values; three occurrences found, more likely.
- **Needs-phone:** no — bidi layout is deterministic and reproduced in the emulator.
- **Outside-contract:** no — `DESIGN.md:246` requires Latin technical values (quantisation, versions, numbers) to be forced LTR inside RTL rows.

---

### R8-02 — Model chip truncates the model name to "ara…" at 130 %

- **Severity:** P2
- **Page + state:** Chat, answered conversation at 100 % (51b) and 130 % (65a); model chip in the header, app text size 130 %.
- **Screenshots / dumps:** `51b-chat-answered-ar.png` / `51b-chat-answered-ar.xml`; `65a-chat-130-ar.png` / `65a-chat-130-ar.xml`.
- **Exact strings:** name `arabic char chat 28m q8 0 guard`; status ` · ⁨جاهز على الجهاز⁩` (the dump shows the FSI/PDI from `bidiIsolated`). At 100 % the name box is 62 × 18 dp and shows "arabic char ch…"; at 130 % it is **37 × 23 dp** and shows **"ara…"**, while the status keeps **98 dp**.
- **Code:**
  - `core/design/src/main/java/app/sirrak/core/design/Chat.kt:495` — the label is `Modifier.weight(1f, fill = false)`, `maxLines = 1`, ellipsis.
  - `core/design/src/main/java/app/sirrak/core/design/Chat.kt:499-508` — the status is unweighted, so it is measured first and keeps its natural width (the comment says this is deliberate); the label absorbs the whole loss.
  - `app/src/main/java/app/sirrak/Panels.kt:83` — the engine contributes `EngineModelChip` → `ModelChip`.
- **Category:** 130 % / truncation.
- **Consequence:** at the app's maximum text size the only on-screen identifier of the loaded model collapses to four letters, while a three-word status keeps its full width. The full name survives in semantics, so TalkBack reads it, but the low-vision user who selected 130 % precisely to read it gets less of it than at 100 %. At 100 % the truncation is tolerable ("arabic char ch…"); at 130 % it is not identifiable.
- **Proposed change:** *Simple* — give the status a bounded weight (or shorten it to a compact form at large font scale, e.g. a ready dot + `جاهز`) and let the name keep `weight(1f)`; the chip has room (the row ends at x≈1027 and starts at x≈463). *Advanced* — move the status to `stateDescription`/tooltip and show only the name + tick in the pill, so the pill has one job at every scale.
- **Effort:** S
- **Confidence:** high.
- **Falsification test:** at 130 %, open a chat whose model name is long; if the chip shows enough of the name to distinguish it from other installed models (e.g. "arabic char…"), this is not a finding.
- **Structural:** no — one component's measure policy.
- **Needs-phone:** no.
- **Outside-contract:** no — `DESIGN.md:171` requires every screen to survive font scale 1.3; the screen survives, the label's information does not.

---

### R8-03 — Disabled attachment reasons render at 4.0–4.2:1

- **Severity:** P2
- **Page + state:** Chat › attach sheet (`إرفاق بالمحادثة`), with no embedding model loaded — document and image rows disabled (53).
- **Screenshots / dumps:** `53-chat-attach-sheet-ar.png` / `53-chat-attach-sheet-ar.xml`.
- **Exact strings:** disabled title `مستند`; reason `يتطلب نموذج التضمين أولًا؛ استورده من تبويب المكتبة ثم أضف مستنداتك.`; disabled title `صورة`; reason `النموذج المحمّل لا يرى الصور.`
- **Code:** `feature/chat/src/main/java/app/sirrak/feature/chat/AttachmentUi.kt:296-301` — disabled title colour is `onSurface.copy(alpha = 0.6f)`; `:325` — the row icon uses the same 0.6 alpha. The comment claims the result is "still above the disabled-text floor".
- **Computed contrast** (WCAG relative luminance, `#1B2430` at 60 % over the sheet):
  - over `surface` `#FDFAF3` → `#757A7E` = **4.16:1**
  - over `ground` `#F7F3EA` → `#73777A` = **4.08:1**
  - over `surface-low` `#F3EEE2` → `#717577` = **4.02:1**
  The reason is ~14 sp regular, so it needs 4.5:1.
- **Category:** contrast (light).
- **Consequence:** the explanation — the only thing that tells the user why the two rows are unavailable — is the faintest text on the sheet, and it is the text that carries the recovery step ("import from the Library tab"). WCAG's disabled-control exemption covers the control's label, not explanatory prose; the contract's floor is explicit.
- **Proposed change:** *Simple* — keep the disabled title at 0.6 alpha but paint the reason at full `onSurfaceVariant` (5.6:1) or at 0.75 alpha; the reason is content, not a disabled label. *Advanced* — add alpha-composited pairs to the `ThemePack.contrastPairs` gate so a 0.6 blend cannot pass as "above the floor" again.
- **Effort:** S
- **Confidence:** high (math from pinned tokens; no pixel sampling needed).
- **Falsification test:** compute the blend of `onSurface` at 0.6 over the sheet's actual background; if ≥ 4.5:1, the finding is wrong. Sampling the 53 crop's thick strokes should land near `#757A7E`.
- **Structural:** yes — a shared disabled-alpha constant applied to informational text.
- **Needs-phone:** no.
- **Outside-contract:** no — `DESIGN.md:119-120` requires body and placeholder ≥ 4.5:1; `DESIGN.md:146-150` describes the gate as the 20 painted pairs, and this composite is not among them.

---

### R8-04 — Composer laid out under the system navigation bar during text entry

- **Severity:** P2 (unproven; would be P1 if reproduced on a phone)
- **Page + state:** Chat with a draft in the composer; 49/49b/49c captured while the text-entry session was active (app bottom bar hidden), 49d after BACK.
- **Screenshots / dumps:** `49-chat-streaming-ar.png`, `49b-chat-answering-ar.png`, `49c-after-enter-ar.png` / `49-chat-streaming-ar.xml`, `49b-chat-answering-ar.xml`, `49c-after-enter-ar.xml`; `49d-chat-after-ime-back-ar.png` / `.xml`.
- **Exact strings:** draft `Hello`; composer actions `إرفاق`, `بدء الإملاء`, `إرسال`.
- **Bounds (dump, 1080 × 2400):** in 49 the field is `[331,2227][875,2353]`, send `[58,2232][184,2358]`, mic `[184,2232][310,2358]`, attach `[896,2232][1022,2358]`; the app's bottom bar is absent and the system's 3-button bar occupies the bottom strip. In 49d the field returns to `[331,1847][875,1985]` — **380 px (≈145 dp) higher** — with the same draft still present.
- **Code:**
  - `feature/chat/src/main/java/app/sirrak/feature/chat/ChatScreen.kt:272` — `ReadingColumn(modifier = modifier.imePadding())` is the only inset handling on the composer; `:238` does the same for the history sheet.
  - `core/design/src/main/java/app/sirrak/core/design/Shell.kt:72` — `contentWindowInsets = WindowInsets(0,0,0,0)`; `:79` hides the bottom bar when `WindowInsets.isImeVisible`, which means the scaffold stops reserving the bar but nothing reserves the system navigation bar.
  - `app/src/main/java/app/sirrak/MainActivity.kt:17` — `enableEdgeToEdge()`.
- **Category:** insets / keyboard / touch reachability.
- **Consequence:** in these captures the field and all three actions sit inside the system navigation strip, so the user cannot see what they type and cannot reliably reach send/mic/attach; TalkBack focus order still includes them below the visible area. The app behaves as if the IME is visible (bar hidden, content shifted) while no IME window is in frame.
- **Proposed change:** *Simple* — add `navigationBarsPadding()` to the channel that owns the composer (or use `WindowInsets.safeDrawing` union IME) in addition to `imePadding()`, and keep the bar reserved when the IME inset is stale. *Advanced* — consume insets once at the shell (`Scaffold(contentWindowInsets = safeDrawing)`) and let the composer use `consumeWindowInsets`, so the bar/IME cannot double-count.
- **Effort:** S–M
- **Confidence:** medium-low. The pilot README marks 49/49b/49c invalid because the IME window is not in frame, and 49 shows a 3-button navigation bar while 49d shows gesture navigation — the mechanism (stale IME inset vs. animation frame vs. emulator nav-mode switch) is not proven. What *is* proven is the persistent 380 px displacement across three captures over ~50 s and the clean restore on BACK.
- **Falsification test:** on a phone, open Chat, focus the composer with a 3-button navigation bar and a third-party IME; if the composer sits fully above the navigation bar in every state (typing, IME dismissed, rotation), this finding is wrong. Repeat with gesture navigation.
- **Structural:** yes — inset policy is in the shell, not the screen.
- **Needs-phone:** yes — the emulator state is ambiguous and the pilot marked the captures invalid.
- **Outside-contract:** no — the contract puts 48 dp targets on every screen, and these targets are behind the system bar while typing.

---

### R8-05 — Arabic count noun is invariable ("2 رسالة")

- **Severity:** P3
- **Page + state:** Chat history list, rows with 1, 2 messages (52).
- **Screenshots / dumps:** `52-chat-history-ar.png` / `52-chat-history-ar.xml`.
- **Exact strings:** `2 رسالة` (five rows), `1 رسالة` (two rows).
- **Code:** `feature/chat/src/main/res/values/strings.xml:35` — `<string name="history_messages">%1$d رسالة</string>`; used at `feature/chat/src/main/java/app/sirrak/feature/chat/ChatHistory.kt:465`.
- **Category:** Arabic localisation / RTL copy.
- **Consequence:** Arabic distinguishes dual and plural: 2 → `رسالتان`, 3–10 → `رسائل`, 11+ → `رسالة`. The row reads "2 رسالة", which is ungrammatical in the product's primary language; the same template is wrong for every count from 3 to 10. It is the most repetitive string in the history list (five of seven visible rows in 52).
- **Proposed change:** *Simple* — use a `plurals` resource with the Arabic categories (`zero`, `one`, `two`, `few`, `many`, `other`) and a matching English resource. *Advanced* — same, plus a locale test that renders counts 0, 1, 2, 3, 11, 100 for each counted noun (messages, sources, tokens).
- **Effort:** S
- **Confidence:** high.
- **Falsification test:** open history with conversations of 2, 3 and 11 messages; if the Arabic reads acceptably for a native reviewer across those counts, drop the finding. (Copy is frozen — this is reported with proposed wording, not edited.)
- **Structural:** no — one string resource (a shared pattern if other counts exist).
- **Needs-phone:** no.
- **Outside-contract:** no — the product is Arabic-first (`PRODUCT.md`); no copy rule permits an ungrammatical count.

---

## Checks that produced no finding

- **Touch targets.** Every clickable node in the 420 dpi dumps is ≥ 48 dp in both axes once viewport-clipped rows are excluded: icon buttons 48 × 48, segmented tabs 122–125 × 48, navigation items 131.8 × 80, model rows 56 dp, text-size/theme rows 56–68 dp. The Arabic snackbar action (`إغلاق`, 26) is a 58 × 48 dp clickable parent with a 29 × 21 dp text child — the small box is the label, not the target. The English twin (`Dismiss`, 41) is 74 × 48 dp.
- **Labels.** Every icon-only action checked carries an Arabic `content-desc`: `فتح قائمة المحادثات`, `محادثة جديدة`, `خيارات المحادثة`, `نسخ الإجابة`, `إعادة التوليد`, `مشاركة الإجابة`, `الإبلاغ عن هذه الإجابة`, `بدء الإملاء`, `إرسال`, `إرفاق`, plus the sheet's `إغلاق`, `مقبض السحب`, `إغلاق الورقة`.
- **State exposure.** Segmented tabs expose `checkable=true` and `checked` on the selected tab (26, 55, 64a, 67); the text-size and theme rows expose the same and a check glyph, so selection is not colour-only. Disabled send exposes `stateDescription` (`Chat.kt:104`, `122-174`) — the disabled-send string `اكتب رسالة أولًا` is wired.
- **Disabled explanations.** The attachment sheet gives a reason for each disabled row (53) — the finding there is contrast, not missing explanation.
- **130 %.** Settings rows, segmented controls, composer, bubbles, source chips and the token meter all lay out without clipping at 130 % (63, 64a, 65a); only R8-02 clips.
- **Token contrast (computed).** `ink` 14.1:1, `ink-muted` 5.0–5.6:1, `lapis` on `lapis-container` 8.1:1, `turquoise` 5.35:1, `brass-text` 6.28:1, dark `ivory` 14.6:1, `ivory-muted` 8.5:1, `lapis-night` 9.1:1 — all pass their size class. `brass` 2.82:1 is geometry-only per the contract; no text usage of it was found in the inspected screens.
- **RTL mirroring.** Chat header order in the XML follows the visual RTL order (chip → history → new chat → menu: x = 432 → 306 → 180 → 54); back arrows and list leading/trailing slots mirror; no hard-coded left/right padding was seen in the inspected chat/settings screens.
- **English (LTR).** First-run, Library and Settings English captures (00, 03, 41–43) render LTR with translated strings; no Arabic UI string leaked into the English screens. Model names remain Latin content, not untranslated UI.

## Evidence limits

- **Dark mode was not captured.** 66, 67, 68 (and 36b, 40) are labelled "dark" in the manifest but render the **Lapis Night light** ground (`#EFF2F6`, dark text) — the pack changed, the mode did not. Dark contrast is therefore computed from `DESIGN.md` only, not observed; `66/67/68` should not be cited as dark-mode evidence.
- **200 % text was not captured.** The app exposes 85/100/115/130 %; 200 % is a PRODUCT.md claim (`P3`) and is not judged here.
- **No live TalkBack run.** Labels, roles and order are from uiautomator; announcement quality (verbosity, focus traps, merged-node text) needs a device pass.
- **No phone.** Any phone-only claim is marked needs-phone; only R8-04 is.
- **49/49b/49c are marked invalid by the pilot README.** I used them as a hypothesis, not as proof (see R8-04). The manifest's own state label for 49 is "typing with IME inset broken (composer behind nav bar)".
- **The manifest's `text_size` column reads "100%" even for the 130 % captures** (63, 64, 64a, 65, 65a). The filenames, the state notes and the measured text metrics show 130 %; I used the latter. Worth fixing in the pack before the next review.

## States not reviewed

Dark mode (not captured) · 200 % text (not exposed) · landscape and tablet widths · English Settings, Voice, About and error states · chat with a fully generated Qwen answer (only the demo/streaming states) · download paused, failed and storage-full · document import failure and OCR states · onboarding beyond the first two screens · physical device and TalkBack.

## Scope verdict

The mechanics the design contract pins are in good shape: 48 dp targets, Arabic labels on icon-only actions, checkable tab/row state, token contrast, RTL mirroring and 130 % layout all held in the inspected screens. The one systemic RTL gap is **bidi isolation of interpolated Latin values** (R8-01): the helper exists and is used for model status and source chips, but not for storage size, the selected-model meta or the Appearance door summary — three visible surfaces where the number and its unit trade places, including the `%100` that the same app renders as `130%` one screen away. R8-02 and R8-03 are contained component-level defects; R8-05 is a copy defect. R8-04 is the only potential blocker, and it cannot be settled from the pilot's invalid captures — it needs a phone run with 3-button navigation. **No P0/P1 was proven from rendered evidence.** Recommended order: R8-01 (fix the three call sites and the format layer), R8-03, R8-02, then confirm R8-04 on a device.
