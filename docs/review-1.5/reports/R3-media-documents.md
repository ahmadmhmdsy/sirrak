# R3 — Media & documents (1.5.0 UI/UX review)

**Scope:** Library → Media shelf, the three import doors, the system picker, the retention sheet, and the post-save outcome.
**Evidence:** `pilot/shots/55,56,57,58,71`, `pilot/dumps/55,56,57,58,71`, `pilot/recordings/rec-import.mp4` (48.6 s), signed 1.4.0 on emulator-5556 (API 36, 1080x2400 @420 dpi, font 100 %, RTL Arabic, Girih & Ink light).
**Read-only:** no adb, emulator, Gradle, git or app edits. Code read as the current workspace tree, which may be ahead of the 1.4.0 APK — flagged where it matters.

### Evidence hygiene (read this before the findings)

- `58b` and `58c` are marked `valid=no` ("invalid duplicate of 58") and `71` is `valid=no` ("invalid duplicate of 56"). I used them only as corroboration, never as the sole basis of a finding.
- `rec-import.mp4` does **not** reach the retention sheet. Sampled at 1 frame/3 s: 0–3 s chat, ~9 s Library/Models, ~12–15 s Media (`55`), ~18 s picker opening, ~21–48 s parked in the unpopulated-then-populated `Downloads` picker. The README's description ("…notes.txt preview → retention sheet") overstates it. The sheet journey rests on `57`/`58` alone.
- The pilot's reading that "space used unchanged" proves the save failed is **not sound** — see R3-01. The storage line cannot display a 58 B change.

---

## R3-01 — A saved document produces no acknowledgement anywhere on screen, and success is indistinguishable from "nothing happened"

- **Severity:** P1
- **Page / state:** Library → الوسائط, after choosing "احفظه ليقرأه المساعد" in the retention sheet (57 → 58)
- **Screenshots:** `58-doc-saved-ar.png` (also `55-library-media-ar.png` as the before-state; `58b`/`58c` invalid duplicates)
- **Dumps:** `55-library-media-ar.xml`, `58-doc-saved-ar.xml`
- **Exact UI strings:** the sheet's "احفظه ليقرأه المساعد" (57); after it, the page still reads "المساحة المستخدمة: 513 kB", "استيراد مستند", "استيراد صورة", "استيراد مقطع صوتي وتفريغه" — no confirmation, no new row, no error
- **Code:** `app/src/main/java/app/sirrak/MediaLibrarySection.kt:162-171` (the sheet closes — `pending = null` — *before* the import starts, and the returned `MediaImportResult` is discarded); `app/src/main/java/app/sirrak/media/MediaLibrary.kt:286-291` (a successful import ends as `MediaTaskState.Idle`); `MediaLibrarySection.kt:232-234` (only `MediaTaskState.Failed` renders a note); `app/src/main/java/app/sirrak/media/MediaText.kt:15-21` (`%.0f kB`)
- **Category:** feedback / trust (silent outcome)
- **Consequence:** The dialog disappears and nothing on the screen changes. The item, if it was stored, lives in the "المستندات" section below the fold, which the user has never seen (the viewport ends at "الاحتفاظ الافتراضي"). A user concludes the import failed and retries, producing duplicates; or concludes the feature is broken.
- **Verification I ran:** the text tree of `58` is byte-identical to `55` — same 21 text nodes, same bounds, same "513 kB". No snackbar/toast code exists in `MediaLibrarySection.kt` (grep: 0 hits), so there is no other channel.
- **Falsification / what the evidence does and does not prove:** a *failed* import sets `MediaTaskState.Failed` (`MediaLibrary.kt:396-399`), which renders a note above the fold — `58` has no such note, so the plausible reading is that the import **succeeded silently**, not that it failed. The pilot's "space used did not move" is a measurement artefact: 513 kB + 58 B still formats as "513 kB" at `%.0f`. **The capture that settles it:** after saving, scroll the Media tab to the "المستندات" section (or relaunch the app and open Media) and look for a `notes.txt` row; the recording does not contain that scroll.
- **Proposed change (simple):** keep the sheet open until the result returns, then show a one-line confirmation with destination and size, e.g. «proposed» "أُضيف «notes.txt» إلى المستندات · 58 B" and format storage with one decimal below 1 MB. **(advanced):** after success, auto-scroll to the new row and highlight it for ~2 s; reuse the existing, already-authored `media_working_copying` ("جارٍ نسخ «%1$s»…", `media_strings.xml:18`) as an inline progress line so the gap is filled on long files.
- **Effort:** S
- **Confidence:** high that the viewport gives zero feedback; medium-high that the file was actually stored (decided by the scroll capture above)
- **Structural:** yes
- **needs-phone:** no
- **Outside-contract:** no

---

## R3-02 — The three import doors open an unfiltered picker, the kind comes from the door rather than the file, and no picked type is ever validated

- **Severity:** P1
- **Page / state:** Library → الوسائط → "استيراد مستند" / "استيراد صورة" (system picker), 56 and 71
- **Screenshots:** `56-doc-picker-ar.png` (valid), `71-doc-import-attempt2-ar.png` (invalid duplicate, same content)
- **Dumps:** `56-doc-picker-ar.xml`, `71-doc-import-attempt2-ar.xml`
- **Exact UI strings:** door labels "استيراد مستند", "استيراد صورة"; the picker then lists `import-useronly.json`, `import-stopped.json`, `arabic-char-chat-28m-q8_0-guard.gguf` (labelled "BIN file"), `with-audio.mp4`, `bundle.zip`, `notes.txt`, `uitest1.png`, `test.wav`, `law.pdf`, `notes.docx` — none of the app's own accepted formats are named on either the door or the sheet
- **Code:** `MediaLibrarySection.kt:191` launches `DocumentPicker.MIME_TYPES`; `feature/chat/src/main/java/app/sirrak/feature/chat/DocumentPicker.kt:24-31` (the allow-list: pdf/txt/md/epub/docx) — but `ActivityResultContracts.OpenDocument` sets the intent type to `*/*` plus `EXTRA_MIME_TYPES`, which DocumentsUI does not visibly enforce (56/71 show every type selectable); `DocumentPicker.kt:32-52` never checks the returned MIME; `media/MediaLibrary.kt:244-295` (`importFile`) never compares `source.mimeType` with `kind`
- **Category:** honesty / affordance (labels vs. what the door accepts)
- **Consequence:** Pick `with-audio.mp4` under "استيراد صورة" and it is stored as an image record, listed under "الصور", and its viewer fails with "تعذّر عرض الصورة…" (`media_strings.xml:46`); pick `bundle.zip` under "استيراد مستند" and it is stored as a document that can never be indexed ("غير مفهرس · لا يقرؤه المساعد"). The sheet then says only "النوع: مستند", which is the door's claim, not the file's type — the one place the user could catch the mistake reports the mistake back to them as a fact.
- **Falsification:** pick `test.wav` through "استيراد صورة"; if the sheet reads "النوع: صورة" and a row lands in "الصور", confirmed. (Not captured; `56` establishes selectability only.)
- **Proposed change (simple):** put the accepted formats under each door ("PDF · DOCX · TXT · MD · EPUB") and reject a mismatched pick before the sheet with the already-authored "صيغة الملف غير مدعومة للفهرسة." (`media_reason_unsupported_type`). **(advanced):** collapse to one "استيراد ملف" door that sniffs type and routes to document / image / audio, removing the door-guessing entirely — note this goes past docs/31:162, which fixes the shelf structure, so it is a product call, not a defect fix.
- **Effort:** M
- **Confidence:** high
- **Structural:** yes
- **needs-phone:** no
- **Outside-contract:** no (the simple fix is inside the contract; the single-door idea is flagged as beyond docs/31:162)

---

## R3-03 — The retention sheet reads as three paragraphs and two links: the second "button" is a 60-character sentence, the confirm/dismiss roles are inverted, and there is no cancel

- **Severity:** P2
- **Page / state:** retention sheet after picking `notes.txt` (57)
- **Screenshots:** `57-doc-import-result-ar.png`
- **Dumps:** `57-doc-import-result-ar.xml` — exactly **two** clickable nodes in the whole dialog, no cancel
- **Exact UI strings:** "أضف «notes.txt» إلى الوسائط" · "النوع: مستند · الحجم: 58 B" · "اختر ما يحدث لهذا الملف. كل شيء محلي: لا رفع إلى أي خدمة سحابية." · "الافتراضي المحفوظ: احفظ · مسموح" · "احفظه ليقرأه المساعد" · "مؤقت: يُحذف عند إغلاق التطبيق ولا يُفهرس"
- **Code:** `MediaLibrarySection.kt:388-397` — `confirmButton` = "احفظه ليقرأه المساعد", `dismissButton` = "مؤقت: يُحذف عند إغلاق التطبيق ولا يُفهرس"; `onDismissRequest` (`:365`) is the only cancel path (outside tap / Back)
- **Category:** clarity / semantics
- **Consequence:** Both choices are the same blue `TextButton` at the same weight; the "dismiss"-slot control *performs the destructive-ish import* ("once" deletes on app close) while the actual dismiss is invisible. A user who reads the long blue line as explanatory body text taps the short one; a user who taps the long one expects an explanation of the default and instead imports as temporary. Nothing labels either control as an action. At 130 % text the 60-character dismiss label wraps to three lines inside the dialog while "احفظه ليقرأه المساعد" stays one — the two controls stop looking like a pair (not captured; 57 is 100 % only).
- **Falsification:** none needed — the dump shows two clickable nodes and no "إلغاء".
- **Proposed change (simple):** matched verb labels «proposed» "احفظه في الوسائط" / "استخدمه مرة واحدة", move each consequence sentence *under* its label at body size, and add an explicit "إلغاء" as the dismiss action so the outside tap is no longer the only escape. **(advanced):** two radio cards (label + one-line consequence each) with a single "متابعة" button, matching the "السياسة الافتراضية" control language the page already uses.
- **Effort:** S (simple) / M (advanced)
- **Confidence:** high
- **Structural:** yes
- **needs-phone:** no
- **Outside-contract:** no

---

## R3-04 — "مؤقت" is a dead end in this release, and the sheet does not say so at the moment of choice

- **Severity:** P2
- **Page / state:** retention sheet (57) vs. the explanatory note on the shelf (55)
- **Screenshots:** `57-doc-import-result-ar.png`, `55-library-media-ar.png`
- **Dumps:** `57`, `55`
- **Exact UI strings:** sheet: "مؤقت: يُحذف عند إغلاق التطبيق ولا يُفهرس" · shelf note: "العناصر المؤقتة لا تُفهرس أبدًا، ويُحذف ملفها عند إغلاق التطبيق. لا يوجد ربط بالمحادثات في هذا الإصدار بعد، لذلك يُحذف المؤقت عند الإغلاق."
- **Code:** `media/MediaPolicy.kt:73-79` (`shouldIndex` returns false for `retention != KEEP`), `:82-83` (`canGrantAgentAccess` false for ONCE); no chat surface reads `MediaLibrary` (the only production import call sites are `MediaLibrarySection.kt:166-168`; chat imports go through `feature/chat/.../ChatStore.kt:521`)
- **Category:** clarity / expectation-setting
- **Consequence:** "Temporary" reads as "I can use it now and it goes away later". In 1.4.0/1.5.0 a temporary item can be read by nothing (no chat linkage, never indexed) and is deleted at close. The one sentence that closes this loop sits on the shelf page, which is *behind* the modal at decision time. Choosing it costs the user a file copy and leaves nothing to show; the next screen looks identical to before (R3-01).
- **Falsification:** import as temporary, return to the shelf, try to open/read the item anywhere in the app — it exists only as a row that nothing consumes, then vanishes on restart.
- **Proposed change (simple):** make the consequence explicit in the sheet: «proposed» "مؤقت: للعرض فقط في هذا الإصدار — لا يقرؤه المساعد، ويُحذف عند إغلاق التطبيق". **(advanced):** until media→chat lands, either hide the option or rename it to an action with visible expiry ("استخدمه الآن — يبقى حتى إغلاق التطبيق") and show a countdown badge on its row.
- **Effort:** S
- **Confidence:** high
- **Structural:** no (copy disclosure; the structural variant is optional)
- **needs-phone:** no
- **Outside-contract:** no — the V1 limit is deliberate (`PRODUCT.md:59`); this asks for disclosure, not for the feature

---

## R3-05 — "الاحتفاظ الافتراضي" is a policy control that cannot change any import, while the sheet quotes it as if it governs the current one

- **Severity:** P2
- **Page / state:** Library → الوسائط → "السياسة الافتراضية" (55, clipped at the fold) and its echo in the sheet "الافتراضي المحفوظ: احفظ · مسموح" (57)
- **Screenshots:** `55-library-media-ar.png` (control half below the fold), `57-doc-import-result-ar.png`
- **Dumps:** `55` — "السياسة الافتراضية", "الاحتفاظ الافتراضي", "مؤقت", "احفظ"
- **Exact UI strings:** "السياسة الافتراضية" · "الاحتفاظ الافتراضي" · "احفظ" / "مؤقت" · "الافتراضي المحفوظ: احفظ · مسموح"
- **Code:** `MediaLibrarySection.kt:251` (retention control writes `policy.defaultRetention`), but both sheet buttons always pass an explicit retention (`:389`, `:394`), and `MediaLibrary.kt:253` → `MediaPolicy.kt:86-90` only falls back to the policy when the override is null. No production call site passes null (`MediaLibrarySection.kt:166-168` is the only one).
- **Category:** control that does nothing / honesty
- **Consequence:** A user sets the default to "مؤقت" to make imports temporary, then imports through the sheet, taps the default-looking line, and the import is kept. The only feedback is the sheet closing (R3-01). A dead control in a privacy/memory decision area costs more trust than a missing one — the access half of the same section *does* work (`accessOverride` is null), so the section is half-live and gives no hint which half.
- **Falsification:** set the default to "مؤقت", import `notes.txt` with "احفظه ليقرأه المساعد" and with an outside-tap cancel; the first is kept (explicit choice wins), the second imports nothing. The default is never consulted on this screen.
- **Proposed change (simple):** while every import is explicit, drop the retention choice from the policy section and keep only the access default, with a note that retention is asked per file. **(advanced):** make the policy reachable — a third sheet action "استخدم الافتراضي (احفظ · مسموح)" that calls `importDocument(source, null)`, so the setting has a path and the sheet's default line becomes actionable.
- **Effort:** S
- **Confidence:** high (code-level, no capture needed)
- **Structural:** yes
- **needs-phone:** no
- **Outside-contract:** no

---

## R3-06 — The audio door stays tappable while labelled "غير متاح", opens a picker, then answers with nothing

- **Severity:** P2
- **Page / state:** Library → الوسائط, audio import row, no Whisper model (55)
- **Screenshots:** `55-library-media-ar.png`
- **Dumps:** `55` — row clickable at `[53,1039][1027,1219]` while its value reads "غير متاح: …"
- **Exact UI strings:** "استيراد مقطع صوتي وتفريغه" · "غير متاح: لا يوجد نموذج تفريغ Whisper مُنزَّل."
- **Code:** `MediaLibrarySection.kt:209-223` — `onClick` is non-null unless a task is running, so "unavailable" does not disable the row; the availability check happens only *after* a file is picked (`:143-146`), setting `notice = MediaReasons.NO_SPEECH_MODEL`; `:232` then suppresses exactly that reason (`interrupted != MediaReasons.NO_SPEECH_MODEL`), so no new message is rendered
- **Category:** affordance / feedback
- **Consequence:** The user opens a full audio browser, chooses a ten-minute recording, and the picker closes back onto the same static paragraph — no snackbar, no dialog, no explanation of *this* attempt. Nothing distinguishes "I mis-tapped" from "the app hung" from "it worked".
- **Falsification:** tap the row with no Whisper model and choose any audio file; the screen after the picker is identical to before it. (Not in the pilot captures — this is the one finding whose live step is inferred from bounds + code.)
- **Proposed change (simple):** when `availability` is `Missing`, set `onClick = null` on the row (it already renders a "غير متاح" value), so the affordance matches the state. **(advanced):** keep the row enabled but route the tap to the missing-model dialog with "افتح الإعدادات ← الصوت" as its action, instead of opening a picker that cannot succeed.
- **Effort:** S
- **Confidence:** high (bounds + code); medium that a captured tap would show no visible change (the suppression at `:232` is explicit)
- **Structural:** yes
- **needs-phone:** no
- **Outside-contract:** no

---

## R3-07 — "المساحة المستخدمة: 513 kB" is ambiguous, reports bytes that belong to no visible item, and cannot display a small import

- **Severity:** P3
- **Page / state:** Library → الوسائط, empty shelf (55 / 58)
- **Screenshots:** `55-library-media-ar.png`, `58-doc-saved-ar.png`
- **Dumps:** `55`, `58` — both "المساحة المستخدمة: 513 kB"
- **Exact UI strings:** "المساحة المستخدمة: 513 kB"
- **Code:** `MediaLibrarySection.kt:235-237`; `media/MediaStore.kt:149-151` (sum of files in the media store dir); `media/MediaText.kt:15-21` (`>= 1_000L` → `%.0f kB`, so anything under 500 B is lost to rounding)
- **Category:** data display / honesty
- **Consequence:** With no item visible anywhere on the screen, the shelf still claims 513 kB used — the number points at orphaned or off-screen bytes and explains none of them; a user cannot tell whether it counts the 36 MB + 491 MB models or only media. And because of the rounding, the very number a user would check after an import (58 B) can never move, which is what led the pilot to read a successful-looking state as failure.
- **Falsification:** import a 58 B file twice and watch the line; it will read "513 kB" both times until ~500 B accumulate.
- **Proposed change (simple):** label it "مساحة الوسائط: …" and use one decimal below 10 MB (e.g. "513.1 kB"). **(advanced):** pair it with an inventory line ("2 مستندات · 1 صورة") so the number has a referent, and surface orphaned bytes ("ملفات غير مرتبطة: 513 kB") when records are empty but bytes are not.
- **Effort:** S
- **Confidence:** high
- **Structural:** no
- **needs-phone:** no
- **Outside-contract:** no

---

## R3-08 — The Whisper prerequisite is stated twice in a row, six lines of copy for one fact, between the door and the limits

- **Severity:** P3
- **Page / state:** Library → الوسائط, no Whisper model (55)
- **Screenshots:** `55-library-media-ar.png`
- **Dumps:** `55`
- **Exact UI strings:** row value "غير متاح: لا يوجد نموذج تفريغ Whisper مُنزَّل." immediately followed by "لا يوجد نموذج تفريغ Whisper مُنزَّل. افتح الإعدادات ← الصوت واستورد ملفات النموذج الثلاثة (المُرمِّز، ومُفكِّك الترميز، والرموز) ثم أعد المحاولة."
- **Code:** `MediaLibrarySection.kt:211-213` (row value) and `:227-228` (note), both derived from the same `availabilityReason`
- **Category:** copy / density
- **Consequence:** The same sentence appears twice within 60 dp, and the shelf's upper half turns into a wall of prose ("…ولا يغادر الصوت الهاتف." / Whisper ×2 / storage / limits / once-note) with the three doors buried in the middle. A first-time user has to read four paragraphs before the first useful tap is unambiguous.
- **Falsification:** count the occurrences of "لا يوجد نموذج تفريغ Whisper مُنزَّل" on 55: two.
- **Proposed change (simple):** keep the row value as the short state ("غير متاح: نموذج Whisper غير مُنزَّل") and let the paragraph carry the path only, starting at "افتح الإعدادات ← الصوت…". **(advanced):** move the limits and the temporary-semantics paragraphs behind a "كيف تعمل الوسائط؟" disclosure, leaving the doors plus one state line above the fold.
- **Effort:** S
- **Confidence:** high
- **Structural:** no
- **needs-phone:** no
- **Outside-contract:** no

---

## States not reviewed

1. **Media at 130 % text** — no capture exists (63/64/64a/65/65a cover Settings, Models, Chat only). The sheet's 60-character dismiss label and the three door rows are the likely break points; unverified.
2. **Media in Lapis Night** — 67 is the Models segment in dark; the Media shelf itself was never captured dark (policy control, divider hairlines, sheet container).
3. **A populated Media shelf** — no document, image or audio row exists in any capture. Every row-level element (access switch, delete, status pill "مفهرس · يقرؤه المساعد", image viewer, transcript dialog) is unreviewed, as is list overflow beyond one row.
4. **A successful save** — 58 shows the closed sheet only; whether a row appeared below the fold is unresolved (R3-01 capture request).
5. **The audio door in action** — picker launch, pick, and the no-model outcome were not captured (R3-06 is inferred).
6. **Image import** — no capture of the "image/*" picker, of an image row, or of the viewer's error state for a non-image file.
7. **Import failure states** — "الملف أكبر من 50 ميجابايت", "تعذّر تخزين الملف", "تعذّر استيراد الملف" were never rendered on screen; the 48 capture is a third-party app, not Sirrak.
8. **Delete confirmation, transcript dialog, image viewer** — not captured.
9. **Landscape / tablet widths** — the sheet and the three doors at a wide viewport are unmeasured.
10. **Phone hardware** — none of the above was seen on a physical device; everything here is emulator-only and needs no phone claim.

## Scope verdict

**The three doors are clear in name and unclear in behavior.** "استيراد مستند / استيراد صورة / استيراد مقطع صوتي وتفريغه" is a legible set, and placing them in one section with the retention policy and the honest limits is the right shape. What fails is everything after the tap: the picker shows the whole Downloads folder with no visible filter (56), the kind is decided by which door was used rather than by the file, no MIME is validated anywhere in `importFile`, the sheet offers two same-weight links with no cancel and an inverted dismiss role (57), and the outcome is silent in both directions — no confirmation on success, and for audio no message even on the one path designed to fail (55/58).

**Verdict: conditional pass for the shelf layout, fail for the import transaction.** The shelf itself (intro, doors, limits, policy, sectioned lists) is coherent, RTL-correct at 100 %, and honest about on-device processing and the Whisper prerequisite. The transaction it fronts cannot currently be trusted by the user: 2 × P1, 4 × P2, 2 × P3, 5 structural. Fix R3-01 and R3-06 first — they are S-sized state/affordance changes and they stop the two paths that make the app look broken. R3-02's simple form (name the accepted formats, reject the rest) is the next cheapest trust win; the single-door redesign should be treated as a product decision, not a defect fix.
