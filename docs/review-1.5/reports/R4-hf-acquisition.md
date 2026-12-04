# R4 — Hugging Face acquisition

**Sirrak UI/UX review 1.5.0 · reviewer R4 · 4 Dec 2026**

## Evidence base and scope note

- **Build:** signed **1.4.0** (versionCode 20), the build in the pack. The workspace is also `versionName = "1.4.0"` (`app/build.gradle.kts:27-28`), so screenshots, dumps and code belong to the same build. “1.5.0” is the review-cycle label, not an in-tree version.
- **Device:** `emulator-5556`, 1080x2400 @ 420 dpi (411 dp), Android 16 / API 36, Arabic RTL, Girih & Ink light, 100% text. No phone evidence, no TalkBack pass, no landscape/tablet.
- **HF states used:** `shots/09-hf-search-ar.png` (empty search), `21-hf-typing-ar.png` (typing), `21b-hf-results-ar.png` (results for `qwen`), `23-library-media-with-model-ar.png` (loaded repo page, initial viewport), with `02-library-models-catalogue-ar.png` and `03-library-models-bottom-ar.png` for the catalogue and HF door. Dumps: `dumps/09-hf-search-ar.xml`, `21-hf-typing-ar.xml`, `21b-hf-results-ar.xml`, `23-library-media-with-model-ar.xml`, `02-...xml`, `03-...xml`; the ad-hoc `dumps/hf-bottom.xml` is the same Library-bottom state with the HF door and the device’s `المتاح الآن نحو 784` line.
- **Repo-page evidence 23:** manifest row 31 names the file `23-library-media-with-model-ar.png`, page “Library / Hugging Face repo detail”, state “repo page (mislabeled)”, locale ar, RTL, 1080x2400, **valid yes**, notes “HF repo card + GGUF file list with estimates (rename to hf-repo-detail)”. The filename says “media” but the row and the capture are unambiguously the HF repo page, so it is used here for the repo-page finding (R4-07).
- **Scope/evidence mismatch:** the brief names shots **34, 36, 37, 38, 44** for HF. In this pack those rows are **Library first run (34)** and **Settings Appearance / Language / Advanced (36, 37, 38, 44)** — they contain no Hugging Face surface. R4 is therefore reviewed on the real HF states: **09, 21, 21b, 23** plus the door in **02/03**. The manifest rows confirm 34/36/37/38/44 are not HF; if the Lead meant another 1.5.0 pack, this report must be re-scoped.
- **Contract:** `DESIGN.md`, `PRODUCT.md`, `docs/31-ux-rework-council.md` (fixed rulings; not relitigated). `docs/50-1.4.0-scope-and-queue-decision.md` §4 is the later **approved** 1.4.0 HF enrichment; it is used to avoid criticising the approved hint wording or the 8-result prefetch cap as if they were accidents.
- **Read-only and evidence grade:** no adb, emulator, Gradle or git commands; no app edits. Every counted finding below has a screenshot and a dump. `R4-04` and `R4-05` are code/string-only, have no captured state, and are listed separately as **not counted**; they must not be read as observed renderings.

**Finding summary (counted)**

| id | severity | title | structural | needs-phone |
|---|---|---|---|---|
| R4-01 | **P1** | “May fit” on 27B repos comes from the smallest `.gguf`, not the model | yes | no |
| R4-02 | P2 | Result rows omit exact size and quant, the two numbers needed to choose | yes | no |
| R4-03 | P2 | The HF door is tappable but has no affordance; it reads as a footnote | no | no |
| R4-07 | P2 | Repo page: selecting a file only tints it; the next step is below the fold | yes | no |
| R4-06 | P3 | Empty state repeats the field label and hides the query example until focus | no | no |

Counts for counted findings: **P1 1 · P2 3 · P3 1 · structural 3 yes / 2 no · needs-phone 0 · outside-contract 3 yes / 2 no**.

**Code/string observations (not counted)**

| id | proposed severity | title | screenshot/dump |
|---|---|---|---|
| R4-04 | P2 | Probe copy promises an “unmetered connection” the app does not guarantee | none — state not captured |
| R4-05 | P3 | Rate-limit failure discards the known `Retry-After` and says “wait a little” | none — state not captured |

---

## R4-01 — “May fit” on 27B repos is a file-floor claim presented as a device verdict

- **Severity:** **P1**
- **Page + state:** Library → Hugging Face search, results for `qwen`, loaded (`21b`). Same state as `21`.
- **Screenshots:** `shots/21b-hf-results-ar.png`; `shots/21-hf-typing-ar.png`
- **Dumps:** `dumps/21b-hf-results-ar.xml`, `dumps/21-hf-typing-ar.xml`
- **Exact UI strings:**
  - `قد يناسب — افتح المستودع للتحقق` — on `unsloth/Qwen3.8-27B-GGUF` and `unsloth/Qwen3.8-Flash-Next-GGUF`
  - `لا يناسب جهازك تقديرًا` — on `ISTA-DASLab/Qwen3.8-Flash-Next-GSQ-R…`
  - `8,653,791 تنزيل · 6,072 إعجاب`; `فتح ملفات النموذج`
  - The fourth 27B row (`huihui-ai/Huihui-Qwen3.8-27B-abliterated-GGUF`) shows no hint at all — so **two of the four** 27B rows say “may fit”.
- **Code:** `feature/models/src/main/java/app/sirrak/feature/models/HfBrowserEnrichment.kt:166-178` (`fitHint` uses `smallestFileBytes + overhead` only), `:304-324` (`estimate` takes `ggufFiles(...).map { sizeBytes }.minOrNull()`), `feature/models/src/main/java/app/sirrak/feature/models/HfBrowseLogic.kt:56-57` (every `.gguf`, sorted by path, no projector/auxiliary exclusion), `HfBrowseScreens.kt:291-309` (renders the hint as a repo-level `StatusPill`), `feature/models/src/main/res/values/hf_strings.xml:147-148` (the two hint strings).
- **Category:** fit-verdict trust / information integrity.
- **Consequence:** a novice sees **27B** in the repo name and “may fit” beside it on a device whose Library card reports `المتاح الآن نحو 784` (`hf-bottom.xml`; 03 reports `838` in the same state, so the exact figure moved between captures). No 27B quantization fits a 1 GB-class device. The hint is not about the 27B model: it is about the *smallest file in the repo*, which can be an `mmproj-*.gguf` projector, a split shard, or another auxiliary file. The 23 repo page shows what the user finds after that promise on a same-class 27B repo: three GGUF files of 12.12, 11.77 and 10.44 GB, every chip `لن يعمل`, and no download action in the initial viewport. The transfer risk is conditional — if the small file that drove the hint passes the pre-probe size check, that file can be downloaded unverified (`HfDownloadDecision.ALLOWED_UNVERIFIED`, `HfBrowseLogic.kt:108-112`); the 27B weights themselves are blocked — but the trust cost is unconditional: the search’s only positive signal is contradicted by the repo. The same screen showing “may fit” and “does not fit” for four 27B repos makes the verdict look arbitrary rather than measured.
- **Why this is not a relitigation of `docs/50`:** `docs/50` §4.2 explicitly approves the *wording* and describes the input as “weights + the fixed overhead estimate only.” An `mmproj` or a split shard is not the model’s weights. The approved hint assumed a model file; the implementation supplies any `.gguf`. Do not change the approved copy without Lead sign-off; fix the input.
- **Proposed change:**
  - **Simple (S):** before rendering a positive hint, reject files whose names identify them as auxiliary or partial (`mmproj`, `-00001-of-`, `split`, `projector`) and compute the hint from the smallest **complete model** file; if no complete file is identifiable, render no positive hint (the existing neutral silent state). Keep the negative hint: it is sound even from the smallest file.
  - **Advanced (M):** classify the tree into model / projector / shard, pick the recommended complete `Q4_K_M` file (the repo page already parses quant labels via `HfBrowseLogic.quantizationFromPath`), compute the hint from that file, and show the basis under the pill — e.g. `Q4_K_M · 16.1 GB` — so “may fit” is auditable. This also lays the data groundwork for R4-02.
- **Effort:** S (simple) / M (advanced).
- **Confidence:** **high** in the mechanism (code is explicit); **medium** in the exact *unsloth* 27B file tree, which is still not captured. The visible contradiction is high-confidence, and 23 confirms the “all files far exceed RAM; all blocked” pattern on a different 27B repo.
- **Falsification test:** open `unsloth/Qwen3.8-27B-GGUF`, list its GGUF files, and check the smallest one. If the smallest is a complete 27B model file that fits the device’s usable RAM, R4-01 is false. If the smallest is an `mmproj`/shard while every complete model file exceeds usable RAM, it is confirmed. A second test: the same repo on a 2 GB device should still say `قد يناسب` if its smallest file is a projector.
- **Structural:** **yes** (file classification + hint input + row rendering).
- **Needs-phone:** **no** (emulator evidence; the defect is not a phone-only rendering claim).
- **Outside contract:** **no** — `docs/50` §4.2 governs the hint’s intent (“weights + fixed overhead”), and `docs/31` §3.4 (`186`) requires a fit badge on each row; the defect is the input, not the approved wording.

---

## R4-02 — Result rows omit exact size and quant; “may fit” is the only comparison axis

- **Severity:** P2
- **Page + state:** Library → Hugging Face search, results for `qwen`, loaded (`21b`).
- **Screenshots:** `shots/21b-hf-results-ar.png`; `shots/02-library-models-catalogue-ar.png` (the curated rows *do* carry `1.5B · Q4_K_M · 1.12 GB`)
- **Dumps:** `dumps/21b-hf-results-ar.xml`, `dumps/02-library-models-catalogue-ar.xml`
- **Exact UI strings:**
  - `unsloth/Qwen3.8-27B-GGUF`
  - `الرخصة: apache-2.0`
  - `8,653,791 تنزيل · 6,072 إعجاب`
  - `قد يناسب — افتح المستودع للتحقق`
  - The dump contains **no** `MB`/`GB` string and no quant label in any HF result row.
- **Code:** `HfBrowseScreens.kt:224-284` (row renders id, `EnrichedRowLine`, downloads/likes, gated badge, hint, “open” — no size; `EnrichedRowLine` only task + licence), `core/models/src/main/java/app/sirrak/core/models/HfClient.kt:200-215` (`HfModelSummary` has no size field), `HfBrowseScreens.kt:845-901` (size is shown only on the repo page’s file rows).
- **Category:** acquisition criteria / information sufficiency.
- **Consequence:** the two numbers that decide a 0.5–2 GB download on a phone — exact size and quantization — are absent until the user opens each repo. The screen offers **four** 27B repos with download/like counts as if popularity were relevance. Where a fit pill is present it is the only differentiator, and R4-01 shows it can be misleading. The curated catalogue on the Library screen (`02`, directly above the HF door) shows `1.5B · Q4_K_M · 1.12 GB`; the HF rows look less informative than the curated rows they are meant to supplement, which inverts the “secondary door” logic: the careful user must open every result, the careless user follows “may fit.”
- **Contract tension to record:** `docs/31` §3.4 (`186`) requires each search row to show “name, params/quant (glossed), exact size, likes/downloads, licence, gated badge, and a fit badge.” `docs/50` §4.1 (the later approved enrichment) adds task and licence but does not mention size/quant. If `docs/50` is read as the complete 1.4.0 row spec, record this as a **deliberate deferral**; the comparison gap is still real. This finding does **not** ask for filters or full browsing — both are explicitly dropped in `docs/31` Q3 (`221`) and must stay dropped.
- **Proposed change:**
  - **Simple (S):** the prefetcher already fetches each repo’s file tree for the hint. Render the smallest known size, labelled plainly as a file floor and not as the model size: `أصغر ملف في المستودع: 1.12 GB · Q4_K_M` (proposed). Rows without a prefetch result show `الحجم داخل المستودع` (proposed) instead of implying it is unknown. No new endpoint, no extra call.
  - **Advanced (M):** use the same tree to identify the recommended complete `Q4_K_M` file and render `1.5B · Q4_K_M · 1.12 GB` (proposed) on every first-page row, with a disk cache and the existing 8-call cap; fall back to the repo name for params only when it parses cleanly, never guessed.
- **Effort:** S / M.
- **Confidence:** **high** for the rendered absence (dump + row code); **medium** on whether the omission is an intentional `docs/50` narrowing — the report records both.
- **Falsification test:** search `qwen`, inspect every result row; if any row shows a byte size or a quant label (other than the repo-name substring “27B”), R4-02 is false. Also check whether `docs/50` §4.1 is treated as exhaustive by the Lead; if yes, downgrade to a recorded deferral rather than a contract violation.
- **Structural:** **yes** (row data/state, not copy).
- **Needs-phone:** **no**.
- **Outside contract:** **no** — `docs/31` §3.4 (`186`) governs row content; `docs/50` §4.1 is a later partial enrichment, not a repeal.

---

## R4-03 — The HF door is clickable but has no visual affordance

- **Severity:** P2
- **Page + state:** Library → Models, catalogue bottom, “Other sources” section (`03`).
- **Screenshots:** `shots/03-library-models-bottom-ar.png`; `shots/02-library-models-catalogue-ar.png` for the curated-card contrast
- **Dumps:** `dumps/03-library-models-bottom-ar.xml`, `dumps/02-library-models-catalogue-ar.xml`
- **Exact UI strings:**
  - `مصادر أخرى`
  - `Hugging Face`
  - `ابحث في المستودعات العامة، افحص ترويسة الملف، ثم قرّر وفق حكم التوافق قبل التنزيل.`
- **Code:** `app/src/main/java/app/sirrak/LibraryScreen.kt:858-877` (a `SettingsRow` with only a label + `SettingsNote`), `core/design/src/main/java/app/sirrak/core/design/Settings.kt:61-114` (`SettingsRow` has no default trailing chevron; `trailing = null` here). The dump confirms the parent row is `clickable="true"` and focusable with bounds `[53,1692][1027,1839]`; `SettingsRow` sets `role = Role.Button`, and the label itself is a non-clickable `TextView`.
- **Category:** discoverability / affordance.
- **Consequence:** after the entire curated catalogue, the only door to HF is a beige card that looks like the explanatory notes above it. It has **no chevron, no button, no `فتح`, no value**; the curated cards immediately above end in a full-width `تنزيل` button. A user who does not already know the row is tappable will read “Hugging Face” as a footnote and never reach the search page. The “secondary door” is correctly secondary in position (`docs/31` `263`), but a door without a handle is not clearly labelled; it is merely labelled.
- **Proposed change:**
  - **Simple (S):** give the row the shared disclosure affordance — a trailing chevron (RTL-mirrored) and a value such as `بحث` (proposed), or a `TextButton` `فتح البحث` (proposed) under the note. Keep the row below the curated catalogue; do not promote it.
  - **Advanced (M):** make “مصادر أخرى” a small source card with the HF mark, a one-line `مستودعات عامة غير مراجعة` (proposed) subtitle, and a clear `بحث في Hugging Face` (proposed) action. This also carries the secondary-door rationale into the section rather than only into the note.
- **Effort:** S / M.
- **Confidence:** **high** (screenshot and dump agree; the control is tappable but visually inert).
- **Falsification test:** screenshot the card at 100% and at 130%; if a chevron/button/underlined action is visible, R4-03 is false. A five-user “where would you search Hugging Face?” test is the usability check, not required for the structural claim.
- **Structural:** **no** (a trailing affordance/label within the existing row).
- **Needs-phone:** **no**.
- **Outside contract:** **yes — outside the contract.** `docs/31` `160` names the HF door and `263` calls it “the ‘more’ door, clearly labelled”; no rule specifies a chevron or CTA. The label exists; the affordance does not. This is a design-quality finding, not a violated fixed rule.

---

## R4-07 — Repo page: selecting a file only tints it; the next step is below the fold

- **Severity:** P2
- **Page + state:** Library → Hugging Face repo page, loaded `huihui-ai/Huihui-Qwen3.8-27B-abliterated-GGUF`, initial viewport with the third GGUF row visibly tinted (`23`; manifest row 31, valid yes).
- **Screenshots:** `shots/23-library-media-with-model-ar.png`
- **Dumps:** `dumps/23-library-media-with-model-ar.xml`
- **Exact UI strings:**
  - Title `Huihui-Qwen3.8-27B-abliterated-GGUF`; repo id `huihui-ai/Huihui-Qwen3.8-27B-abliterated-GGUF`
  - `ملفات GGUF`
  - Files: `12.12 GB` / `التقدير: 12.43 GB · تقديري` / `لن يعمل`; `11.77 GB` / `التقدير: 12.09 GB · تقديري` / `لن يعمل`; `10.44 GB` / `التقدير: 10.76 GB · تقديري` / `لن يعمل`
  - The dump contains **no** `تنزيل` / `تنزيل النموذج`, no `فتح`, no `متابعة`, no `اختر` and no selected-file summary in the visible tree. Every node reports `selected="false"`, so the blue tint is visual only and is not exposed as a selected state. The scroll viewport ends at y=2274 and the third row extends to y=2334 (clipped by the navigation bar).
- **Code:** `HfBrowseScreens.kt:493-520` (file list), `:514-519` (`hf_repo_select_hint` below the list), `:525` (`ProbeSection`), `:526-529` (metadata), `:530-533` (verdict), `:535-541` (`DownloadSection`); `:845-901` (`HfFileRow` is `clickable { session.select(file) }` at 851-852; selection changes only the row tint); `:745-765` (`hf_download_action` is after every diagnostic).
- **Category:** acquisition completion / primary-action discoverability.
- **Consequence:** the user arrives from a “may fit” row, sees three 10–12 GB files all marked `لن يعمل`, taps one, and the only response is a blue tint. No button, selected-file summary, or “none of these fit” verdict is visible; the dump records no `selected=true` state either. The only next step is below the first viewport and after the probe, metadata and verdict sections. On this all-wont-run repo there is no useful action in the initial viewport, yet the page never says so at the top; a user can reasonably think the tap failed and back out. The page is contract-compliant in putting the verdict before download, but the selection feedback and the call to action are separated by more than a screen.
- **Proposed change:**
  - **Simple (S):** after a file is selected, show a sticky bottom bar with the selected file name, its fit chip, and the primary action (`تنزيل النموذج` or a disabled `لن يعمل على هذا الجهاز` plus the next step); or auto-scroll to the verdict/download section on selection. When every file is blocked, show `لا ملف يناسب هذا الجهاز` at the top of the list as well.
  - **Advanced (M):** turn the sticky footer into the selection surface: recommended file first, selected file + verdict + action always visible, and the full list scrolls beneath it. Keep the verdict card before the download action (`docs/31` `188-189`); do not add a second, competing verdict.
- **Effort:** S / M.
- **Confidence:** **high** for the rendered layout and the tint-only feedback (screenshot + dump + code); **medium** for how often a user taps a blocked file before scrolling, because no interaction recording exists.
- **Falsification test:** open 23 and tap each file; if any visible download/continue action, selected-file summary, or “no file fits” message appears in the initial viewport without scrolling, R4-07 is false. If the only change is the row tint and the action remains below the fold, confirmed.
- **Structural:** **yes** (selection state + layout/CTA).
- **Needs-phone:** **no** (emulator; not a phone-only claim).
- **Outside contract:** **yes — outside the contract.** `docs/31` `186-189` requires the file list, sizes/quant, licence/gated state and a verdict card before download; it does not prescribe selection feedback or a sticky action. This is a design-quality gap, not a violated fixed rule.

---

## R4-06 — Empty state repeats the field label and hides the query example until focus

- **Severity:** P3
- **Page + state:** Library → Hugging Face search, idle / empty (`09`).
- **Screenshots:** `shots/09-hf-search-ar.png`; `shots/21-hf-typing-ar.png` for the focused state
- **Dumps:** `dumps/09-hf-search-ar.xml`, `dumps/21-hf-typing-ar.xml`
- **Exact UI strings:**
  - Field label: `اسم النموذج أو المطوّر`
  - Empty-card title: `اسم النموذج أو المطوّر` (the same string, immediately below the field)
  - Empty-card body: `اكتب اسم نموذج أو مطوّر لعرض نماذج GGUF من Hugging Face.`
  - Helper: `يبحث تلقائيًا بعد توقّفك عن الكتابة.`
  - The defined placeholder `مثال: Qwen2.5-1.5B-GGUF` is **not present** in the 09 dump or screenshot.
- **Code:** `HfBrowseScreens.kt:109-127` (label + placeholder), `:129-134` (debounce note), `:137-141` (IDLE card title = `hf_search_field_label`, body = `hf_search_initial`), `values/hf_strings.xml:9-14`.
- **Category:** empty-state guidance / copy.
- **Consequence:** the first screen says the same sentence twice, once as the field label and once as the card title, and the one concrete example of query syntax is hidden. Compose shows this placeholder only while the label is floating (focused); in the unfocused empty state the user sees no example. The likely errors are an Arabic query or a full sentence, then a 400 ms auto-search and `لا نتائج مطابقة. جرّب كلمات أقل أو اكتب الاسم بالإنجليزية.` The correction arrives only after the failure, not before the attempt.
- **Proposed change:**
  - **Simple (S):** retitle the empty card to `ابحث عن نموذج` (proposed) and add one persistent line under the field: `مثال: Qwen2.5-1.5B-GGUF` (proposed), or merge it into the existing debounce note. Keep the body’s “GGUF only” sentence.
  - **Advanced (M):** add two or three example chips (`Qwen2.5-0.5B-GGUF`, `LFM2.5`, `Qwen3-4B-GGUF`) that fill the field without searching; this teaches syntax in one tap and costs no network call. Do not add filters or browse categories (fixed out by `docs/31` Q3).
- **Effort:** S / M.
- **Confidence:** **high** (rendered duplicate and missing placeholder; Compose behaviour corroborated by the dump).
- **Falsification test:** focus vs unfocus the field on 09; if the placeholder is visible while unfocused, or the empty card does not repeat the label, R4-06 is false. The duplicate title is directly in the dump either way.
- **Structural:** **no** (copy + one helper line).
- **Needs-phone:** **no**.
- **Outside contract:** **yes — outside the contract.** No fixed rule prescribes the empty-state composition; `DESIGN.md`’s empty-state principle (next action present) is already met. This is polish, not a violated ruling.

---

## Code/string observations — not counted

These two were found by reading shipped resources and code. The states were not captured in this pack; they are **not** counted in the finding totals and must not be treated as observed renderings. Both are still worth fixing.

### R4-04 (observation, proposed P2) — Probe copy promises an “unmetered connection” the app does not guarantee

- **Severity:** P2 (proposed, not counted).
- **Page + state:** Library → Hugging Face repo page, loaded repo, probe block. **State not captured**; evidence is the resource strings and the rendering code.
- **Screenshots:** none (state not captured).
- **Dumps:** none (state not captured).
- **Exact UI strings:**
  - `فحص الترويسة (حتى 12 ميغابايت)`
  - `الفحص يقرأ أول 12 ميغابايت من الملف عبر اتصال غير محدود، ويكشف المعمارية والسياق. يمكنك تخطّيه والتنزيل دون تحقّق.`
  - `فحص عبر بيانات الجوال؟`
  - `الفحص ينزّل حتى 12 ميغابايت عبر بيانات الجوال. يمكنك الانتظار حتى Wi-Fi أو المتابعة الآن.`
  - English: `The probe reads the first 12 MB of the file over an unmetered connection to learn its architecture and context. You can skip it and download unverified.`
- **Code:** `feature/models/src/main/res/values/hf_strings.xml:56-58`; `values-en/hf_strings.xml:56-58`; `HfBrowseScreens.kt:550-563` (renders `hf_probe_note` + action), `:905-945` (`HfMeteredDialog` asks before a probe/download when the link is metered), `app/src/main/java/app/sirrak/HfServices.kt:100-102` (`isUnmetered` / `confirmMetered`). `GgufProbe.kt:68-79, 184-186` and `HfServices.kt:160-173` show the 12 MB hard cap is real.
- **Category:** network honesty / consent copy.
- **Consequence:** the note asserts the probe runs “over an unmetered connection” (Arabic: “عبر اتصال غير محدود” — literally an unlimited connection). The app does **not** enforce that: on a metered link it can run after an explicit yes, and the very next string (`فحص عبر بيانات الجوال؟`) exists because the link may be metered. A user on mobile data reads two contradictory statements in the same block. The approved rule is **Wi-Fi only; on metered, ask** (`docs/31` §6 decision 3, line `404`); line `188` adds that the probe is Wi-Fi only and skippable when metered. It does not say “unmetered.”
- **Proposed change:**
  - **Simple (S):** replace the note with `الفحص يقرأ أول 12 ميغابايت من الملف عبر Wi-Fi، ويكشف المعمارية والسياق. على بيانات الجوال نسألك أولًا، ويمكنك تخطّيه والتنزيل دون تحقّق.` (proposed). English: `The probe reads the first 12 MB over Wi-Fi to learn its architecture and context. On mobile data we ask first; you can skip it and download unverified.` (proposed).
  - **Advanced (M):** render from the actual link state (`Wi-Fi`, `بيانات الجوال — نسألك أولًا`, `غير متاح دون اتصال`) via `isUnmetered()`.
- **Effort:** S / M.
- **Confidence:** high for the contradiction (strings and code); medium for user impact because the state was not rendered.
- **Falsification test:** open any repo on Wi-Fi; read the note. Switch the emulator to metered mobile data and tap the probe; if the app asks `فحص عبر بيانات الجوال؟`, the “unmetered connection” claim is false and the observation is confirmed.
- **Structural:** no.
- **Needs-phone:** no.
- **Outside contract:** no — `docs/31` §3.4 line `188` and §6 decision 3 line `404` govern probe network consent.

### R4-05 (observation, proposed P3) — Rate-limit failure discards the known wait and says “wait a little”

- **Severity:** P3 (proposed, not counted).
- **Page + state:** Library → Hugging Face search, rate-limited failure (429). **State not captured**; evidence is code and the string.
- **Screenshots:** none (state not captured).
- **Dumps:** none (state not captured).
- **Exact UI strings:** `بلغنا حدّ الطلبات المجانية مؤقتًا. انتظر قليلًا ثم أعد المحاولة.`
- **Code:** `core/models/src/main/java/app/sirrak/core/models/HfClient.kt:155-159` (`HfResult.Failure.retryAfterSeconds` exists and is filled from `Retry-After` on `RATE_LIMITED`), `feature/models/src/main/java/app/sirrak/feature/models/HfBrowseSession.kt:163` (`failure = result.code` — the seconds are dropped), `HfBrowseScreens.kt:977-995` (`HfFailureCard` takes `code` + generic resource + optional retry, no seconds), `values/hf_strings.xml:28`.
- **Category:** failure recovery / honest feedback.
- **Consequence:** when the 429 carries `Retry-After`, the app knows how long the anonymous budget needs but tells the user “wait a little.” The retry stays enabled, so the likely next action is an immediate retry that produces another 429; the user concludes search is broken. On a 500 API-call/5-minute anonymous budget this is exactly the moment a precise wait matters. The cost is small but it is a self-inflicted “spinner that lies” in a flow whose design principle is “failure copy says what to do” (`docs/31` §3.7 `208`).
- **Proposed change:**
  - **Simple (S):** keep the failure object (or its `retryAfterSeconds`) in `HfSearchSession`; render `انتظر 45 ثانية ثم أعد المحاولة` (proposed; Latin digits per C5) and disable retry until the timestamp. If the header is absent, fall back to the current copy.
  - **Advanced (M):** count down in place and auto-retry once at expiry (cancelled by a query change, back, or offline); keep manual retry as fallback.
- **Effort:** S / M.
- **Confidence:** high for the dropped value (code is explicit); medium for frequency because the 429 state was not captured.
- **Falsification test:** mock or force a 429 with `Retry-After: 60`; if the UI shows any seconds/countdown or disables retry for 60 s, the observation is false. If it says only “انتظر قليلًا” and keeps retry active, confirmed.
- **Structural:** yes.
- **Needs-phone:** no.
- **Outside contract:** yes — outside the contract; no fixed ruling specifies retry-after copy, and `docs/31` §3.7 `208` is a principle, not a format.

---

## States not reviewed

The pack does not contain these HF states; they are out of R4’s rendered evidence and must not be inferred from code as if observed:

- **Repo page beyond 23’s initial viewport:** probe block, probe running, probe complete/partial, metered probe dialog, fit verdict card, download decision, tight-fit confirmation, metered download dialog, gated token card, probe failure/retry, 401/403 token recovery. 23 shows only the loaded header, metadata card, first three GGUF rows and a selected row.
- **Repo page ordering:** whether the recommended `Q4_K_M` file is first in a longer list; 23’s three files are all blocked and do not show the recommendation logic.
- **Search:** no-results, offline/blocked, generic failure, **rate-limited (429)**, load-more pagination, failure while paging, cached/back-restored results.
- **Entry points:** HF opened from the “smaller models” dialog (`LibraryScreen.kt:609-627`), not only from the bottom source card; gated result row with `يتطلب حساب Hugging Face`.
- **Variants:** HF search/repo in English, Lapis Night/dark, 130% text, 720p width, landscape/tablet; text sizes above 130% are not offered by the app.
- **Outcome:** an actual HF download through the queue, unverified download path, resume/failure, network-audit entries for `hf_search`/`hf_probe`.
- **Named shots 34/36/37/38/44:** inspected only enough to confirm they are Library first-run / Settings Appearance / Language / Advanced, with no HF surface. They are **not** R4 evidence; see the scope note.
- **Phone-only:** none claimed. All findings are emulator/rendered or code/string; no touch-target, TalkBack, thermal, or real-network claims.

## Falsification tests run

- Re-read `manifest.csv` and confirmed 34/36/37/38/44 are Library first-run / Settings, not HF; confirmed row 31 (`23`) is **valid yes**, page “Library / Hugging Face repo detail”, despite the misleading “media” filename.
- Parsed every cited dump and compared the quoted Arabic strings to the PNGs; no rendered string was invented. The 23 dump and screenshot agree on the title, metadata card, three files’ sizes/estimates/chips, and the selected third row.
- Counted the result rows in `21b`: four 27B repos, two `قد يناسب — افتح المستودع للتحقق`, one `لا يناسب جهازك تقديرًا`, one with no hint. This corrects the earlier “three” claim.
- Traced R4-01 from `fitHint()` through `estimate()` to `ggufFiles()`; confirmed the minimum is over every `.gguf` and there is no projector/auxiliary exclusion. Checked the 23 page: all three files are 10.44–12.12 GB and all `لن يعمل`, which is consistent with the defect but is a different repo from the `21b` rows.
- Checked `21b` for any size or quant label: none (R4-02). Checked `02` for the curated rows’ `1.5B · Q4_K_M · 1.12 GB` contrast.
- Inspected the `03` door dump: the `Hugging Face` parent is `clickable="true"`, focusable `View` inside a `Button` class node, with no trailing chevron/value (R4-03).
- Checked the `23` dump for `تنزيل`/`فتح`/`متابعة`/selected-file summary: none in the initial viewport; the scroll view ends at the third file row, and the download section is later in `HfLoadedRepo` (R4-07).
- Checked the `09` dump for the duplicate title and missing placeholder; both confirmed. The placeholder is defined and appears only when the label floats; it is absent while unfocused (R4-06).
- Verified R4-04’s strings and code path; verified the `docs/31` citations: line `188` says “Wi-Fi only … skippable when metered”, line `404` is §6 decision table **row 3** (“Auto on Wi-Fi; on metered, ask”), not “D4”. State not captured; observation only.
- Verified R4-05’s `retryAfterSeconds` path from `HfClient.kt` through `HfBrowseSession` to `HfFailureCard`; the seconds are dropped. State not captured; observation only.
- Did not run adb, the emulator, git or Gradle; no state was synthesized. The device-level falsification tests in each finding are proposed, not executed.

## Verdict

Hugging Face acquisition has the right skeleton — search → repo → probe → verdict → download — and it is careful where it counts: search is GGUF-only, gated rows are labelled, the probe is capped and auditable, and the 23 repo page proves the metadata card and per-file estimates render. It is not yet trustworthy as the *first* fit signal: R4-01 lets two of four 27B search rows say `قد يناسب` because the hint is computed from the smallest `.gguf` rather than a complete model file, and the same search shows a 27B row saying `لا يناسب`, so the verdict looks arbitrary; R4-02 withholds the size and quant that would let the user sanity-check it; R4-07 makes selection on the repo page look inert while the only next step sits below the fold; R4-03 hides the HF door behind a footnote-looking row; R4-06 repeats the empty-state label. Fix R4-01 and R4-07 first, then R4-02/R4-03, with R4-06 as polish; R4-04/R4-05 remain code/string observations until their states are captured, and the filter/full-browse boundary in `docs/31` Q3 stays fixed. This verdict covers only 09/21/21b/23 plus the door in 02/03; the probe, verdict/download and metered states are not observed, so no claim is made about them.
