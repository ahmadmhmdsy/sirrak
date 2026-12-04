# R2 — Library & downloads

**Review:** Sirrak UI/UX review, evidence pack `review-1.5` (Sirrak 1.4.0 build) · **Reviewer:** R2 (Library & downloads lens) · **Date:** 2026-12-02 · **Mode:** read-only evidence review

**Build under review:** signed 1.4.0, `versionCode 20`, `libre` release, commit `2e0f488`. Evidence captured on `emulator-5556`, 1080×2400 @420 dpi, Arabic RTL default, Girih & Ink light theme.

**Scope:** Library › Models, Library › Downloads, Library › Media; model detail/control page; GGUF import entry and picker; Hugging Face secondary door (empty search, results, repo detail). First-run and lived-in, Arabic RTL and English LTR, light and Lapis Night, 130% text, 720×1280.

**Result:** 10 findings — 3 × P1, 5 × P2, 2 × P3; **2 structural** (R2-01, R2-02). Hypotheses from `docs/53` §4.4: (a) advanced Library search with fast chips + advanced sheet — **qualify** (§4.1); (b) one first-class import entry with a decision sheet naming formats — **support** (§4.2, R2-02); (c) simple vs advanced split per page — **qualify** (§4.3).

---

## 1. Evidence consulted

Read-only. No adb/emulator/Gradle/git commands were run for this report; every rendered claim below comes from the frozen screenshots and uiautomator dumps in the pack, and every implementation claim from the workspace source at the cited line.

| # | Evidence | What it established |
|---|----------|---------------------|
| 1 | `docs/53-ui-ux-review-council.md` (method, §4.4 hypotheses, §4.5 frozen copy, lines 24–25) | Review method; the three hypotheses tested in §4; which 1.4.0 strings may not be changed silently |
| 2 | `docs/31-ux-rework-council.md` §3.2 line 160 (Models target order: engine → installed → downloads summary → available catalogue with fit badge, «البحث في Hugging Face», «استيراد GGUF»); line 161 (Downloads queue includes queued/active/paused/verifying/failed/**done**); line 338 ("any download visible in ≤1 tap … Library tab badge") | The 1.1.0 target picture used as contract for the acquisition layer, in place of a DESIGN.md spec |
| 3 | `docs/33-ux-audit-1.1.0.md` lines 17/62 | Severity definitions applied below (P0 breaks/actively misleads on the core promise; P1 cannot complete / does not discover the main path, or trust breaks; P2 friction, hesitation, extra work; P3 polish) |
| 4 | `PRODUCT.md` lines 15, 32 | Persona and constraints: Abu Zaid, mid-range phone, metered data, 6–8 GB RAM, 2–4 GB downloads on mobile data |
| 5 | `DESIGN.md` (Girih & Ink language, lapis as the only action colour, 4dp grid, 1.3 font scale; lines 209–212: documents import as one lapis import FAB opening SAF multi-select) | Design contract; **no DESIGN.md spec exists for the 1.1.0+ Library/HF surfaces**, so Library findings are marked "outside the DESIGN.md contract" and cite docs/31. The 209–212 row is the nearest design language for import, and it predates the rework |
| 6 | `build/ux-audit/review-1.5/pilot/README.md`, `manifest.csv` | What each capture is, which captures are invalid (04b, 05b, 08, 12b, 20, 24, 46b, 47, 48), and which states were not captured |
| 7 | `app/src/main/assets/catalog/models_catalogue.json` | Curated catalogue order and sizes: Qwen2.5 1.5B (1,117,320,736 B), Qwen2.5 0.5B (491,400,032 B), LFM2.5 350M (229,312,224 B), SmolVLM 500M (436,806,912 B), Llama 3.2 1B (807,000,000 B) — descending order, not device order |
| 8 | Screenshots viewed: `shots/01`, `03`, `04`, `16`, `18b`, `21b`, `23`, `26`; layout-only: `45` (130%), `46` (720×1280) | Rendered geometry, visible controls, RTL mirroring, text clipping |
| 9 | Dumps parsed (exact text + bounds): `01`, `03`, `04`, `05`, `09`, `14b`, `15b`, `16`, `17`, `18b`, `19`, `21b`, `23`, `26`, `34`, `43` | Exact UI strings and touch-target bounds per state |
| 10 | Source read: `app/src/main/java/app/sirrak/LibraryScreen.kt`, `MediaLibrarySection.kt`, `ModelDetailPage.kt`; `core/design/.../Settings.kt`; `core/runtime/.../Models.kt`; `core/models/.../ModelFit.kt`; `feature/models/.../HfBrowseScreens.kt`, `HfBrowserEnrichment.kt`, `HfBrowseLogic.kt`; `app/src/main/res/values/strings.xml`, `values-en/strings.xml`; `feature/models/src/main/res/values/hf_strings.xml` | Implementation behind each finding, including lines that produce the visible strings |

All evidence paths are relative to `build/ux-audit/review-1.5/pilot/` (shots and dumps) and to the repository root (source).

---

## 2. Per-surface scorecards

Scale: **0** unusable · **1** the surface's core task cannot be completed or discovered · **2** usable but with notable gaps · **3** solid, minor issues only · **4** no actionable defect found in the evidence.

| Surface | Score | One-line justification | Strongest evidence |
|---|---|---|---|
| **Library › Models** | **1** | The only path to a working assistant is a flat, unfiltered, unsorted list whose first visible entry is a model the device cannot run, and the import door for a user's own GGUF is a settings row inside «المحرّك». | shots 01/34; dumps 01/34; `LibraryScreen.kt:782-799`, `:826-857`; catalogue JSON order |
| **Library › Downloads** | **2** | The active transfer is legible (chip, %, speed/ETA, pause/cancel, one-at-a-time note), but completion leaves no queue record, a running transfer is invisible outside Library, and the segment re-renders installed models as dead clickable rows. | shots 18b/26; dumps 18b/26; `LibraryScreen.kt:896-898`, `:925-946` |
| **Library › Media** | **2** | Three import rows name their kinds and explain the missing speech model; but there is no single import entry, and the rows are the same plain settings rows as status fields (reviewed briefly here — depth belongs to R3). | shot 27; dump 06; `MediaLibrarySection.kt:183-223` |
| **Hugging Face search** | **1** | Results are readable but the search is free text only, rows show no file size/quant/language/installed state, and the fit hint can invert its verdict between same-class 27B repositories. | shots 09/21b/23; dumps 09/21b/23; `HfBrowseScreens.kt:109-127`, `:223-266`; `HfBrowserEnrichment.kt:166-178`, `:304-318` |
| **Model detail** | **2** | Engine/context/control sections are clearly separated and honest; but the page title and model identity are derived from the raw file name («arabic char chat 28m q8 0 guard»), with no rename and no user-facing identity. | shot 15b; dump 15b; `Models.kt:212-218`; `ModelDetailPage.kt:78` |

---

## 3. Findings

Ordered by severity. Each finding is confirmed against a screenshot **and** a dump **and** source `file:line` **and** the exact on-screen string; nothing is included on the strength of a code read alone.

---

### R2-01 — Library Models has no way to choose by criteria, and orders the catalogue against the device

- **Page / state / locale:** Library › Models, first run and lived-in (Arabic RTL); Hugging Face search empty and results (Arabic RTL). English equivalent in 43.
- **Screenshots:** `shots/34-library-first-run-no-model-ar.png`, `shots/01-library-models-top-ar.png`, `shots/03-library-models-bottom-ar.png`, `shots/09-hf-search-ar.png`, `shots/21b-hf-results-ar.png`, `shots/43-library-models-bottom-en.png`.
- **Dumps:** `dumps/34-library-first-run-no-model-ar.xml`, `dumps/01-library-models-top-ar.xml`, `dumps/03-library-models-bottom-ar.xml`, `dumps/09-hf-search-ar.xml`, `dumps/21b-hf-results-ar.xml`, `dumps/43-library-models-bottom-en.xml`.
- **What the user sees:** On first run the segment renders «المحرّك» (empty) and «على الجهاز» (empty), then under «للتنزيل» the first card is «Qwen2.5 1.5B Instruct» with «لن يعمل» and the sentence «يحتاج نحو 1,421 ميغابايت من الذاكرة، والمتاح الآن نحو 883؛ جرّب نموذجًا أصغر.» (34; 838 in 01, 795 in 14b, 793 in 19). The only controls on the segment are the three segment tabs and the cards themselves; there is no search field, no filter chip, no sort control. The 5-card curated catalogue is iterated in JSON order (largest first), so the first card that the device can run is the third entry (LFM2.5 350M, 229 MB) and is below the 1080×2400 viewport on first run. The Hugging Face door «مصادر أخرى» appears only after all five cards, at the bottom of the page (03). The HF search screen is one text field plus the note «يبحث تلقائيًا بعد توقّفك عن الكتابة.» (09); results rows show repo id, task/licence, downloads/likes, a fit hint and «فتح ملفات النموذج», with no size, quant, language or installed state (21b).
- **Code:** `app/src/main/java/app/sirrak/LibraryScreen.kt:826-830` builds the catalogue by filtering installed entries only; `:836-857` iterates that list in asset order; `LibraryScreen.kt:758-878` (the whole Models segment) contains no search/filter/sort control; `feature/models/src/main/java/app/sirrak/feature/models/HfBrowseScreens.kt:109-127` is the entire HF search header; `:168-199` renders the result page without any client-side filter. Grep for `FilterChip|AssistChip|SearchBar|OutlinedTextField|TextField` in `LibraryScreen.kt` returns 0 hits; in `HfBrowseScreens.kt` there is no chip at all. Catalogue order: `app/src/main/assets/catalog/models_catalogue.json`.
- **Strings:** `library_available_title` = «للتنزيل» (`app/src/main/res/values/strings.xml:279`); `library_fit_blocked` = «لن يعمل» (`:318`); `library_fit_try_smaller` = «جرّب نموذجًا أصغر» (`:327`); `library_web_title` = «مصادر أخرى» (`:339`); `library_fit_ram_reason` = «يحتاج نحو %1$s ميغابايت من الذاكرة، والمتاح الآن نحو %2$s؛ جرّب نموذجًا أصغر.» (`:320`).
- **Severity: P1** — docs/33:62 defines P1 as the user cannot complete or does not discover the main path, or trust breaks. Choosing a model is the only route to a working assistant, and the screen provides no way to choose by the criteria that decide it on this hardware (fit, size, task, language); the default order puts the most expensive blocked option first, which also contradicts the honesty the fit arithmetic otherwise shows.
- **Category:** information architecture / findability (structural).
- **User consequence:** Abu Zaid (PRODUCT.md:15, 32) opens Library on first run and the first offer is a 1.12 GB model labelled «لن يعمل»; the 229 MB model that would run is third and below the fold. To choose by size, language, task, licence or quant he must open each card or, on HF, open each repository — on metered data the information needed before downloading is not on the decision screen. The safe next step is a dialog behind a blocked card, not the list he starts on.
- **Proposed change:** **keep** the card anatomy and fit arithmetic; **add** a compact chip row above «للتنزيل»: «يناسب جهازي» (hides WONT_RUN), «حجم صغير», «جاهز الآن» (installed), plus an overflow «تصفية» opening a sheet with size, task, licence, language, quant, architecture; **change** default order to fit-first (RUNS → TIGHT → UNKNOWN → WONT_RUN, then file size) unless a filter is active; **add** the same fit/size information and chips to HF results once the existing per-repo estimate settles (current prefetch cap is 8), and show the estimated file size in the HF row. The advanced sheet is limited to locally known data (see §4.1) — it must not promise an indexed HF search.
- **Simple vs advanced placement:** chips + fit-first order = simple, visible by default; the property sheet = advanced, opened from «تصفية», never required.
- **Effort:** M for Library chips/order; L if HF filtering ships in the same change.
- **Confidence:** H that no criteria search/filter/sort exists (grep and dumps); M that these are the right criteria.
- **Falsification test:** in any capture, find a Library control that filters or sorts by fit, size, task, language, licence, quant, architecture or installed state; or find an HF result row that displays the model file size, quant or language. None exists in the pack (grep of the composables = 0 hits).
- **Structural:** yes.
- **Needs phone:** no.

---

### R2-02 — The GGUF import door is a settings row inside «المحرّك», and its picker accepts every file type

- **Page / state / locale:** Library › Models, first run (34) and lived-in (14b); system file picker after tapping the import row (04); Media segment rows for contrast. Arabic RTL.
- **Screenshots:** `shots/34-library-first-run-no-model-ar.png`, `shots/01-library-models-top-ar.png`, `shots/04-import-picker-ar.png`.
- **Dumps:** `dumps/34-library-first-run-no-model-ar.xml`, `dumps/01-library-models-top-ar.xml`, `dumps/04-import-picker-ar.xml`.
- **What the user sees:** «استيراد ملف GGUF» is a row inside the «المحرّك» card, between the status rows («لا يوجد نموذج», «غير محمّل») and the explanatory note. It uses the same `SettingsRow` component and geometry as the read-only status rows around it (row bounds in 01: 974×147 px, inside the engine card at y≈717–864), with no icon, no button and no action colour. Tapping it opens the system picker, which lists, in the capture, «exif6-valid.jpg… JPG image», «import-useronly.json… JSON document», «import-stopped.json… JSON document», «with-audio.mp4… MP4 video», «bundle.zip… ZIP archive» and «arabic-char-chat-28m-q8_0-guard.gguf — Nov 28, 35.76 MB, BIN file». The GGUF is the only item the app can use, it is labelled "BIN file" by the picker, and it is truncated among unrelated files. Choosing anything else ends after the fact with «تعذّر استيراد الملف: ليس ملف GGUF صالحًا.» There is no import decision sheet, no format list before the picker, and no in-app second door for documents/images/audio on this segment: those live in separate Media rows («استيراد مستند» etc.).
- **Code:** `LibraryScreen.kt:782-799` (engine `SettingsSection`; the import row is `SettingsRow(label = library_import_gguf, onClick = onImport)` at `:793`); `:511` — `onImport = { picker.launch(arrayOf("*/*")) }`, i.e. no MIME filter; `MediaLibrarySection.kt:183-223` shows the three Media pickers with `DocumentPicker.MIME_TYPES`, `image/*`, `audio/*`, each launched directly from its row; the dialogs in `LibraryScreen.kt:543-665` are delete/metered/tight only — no import decision sheet exists. `core/design/src/main/java/app/sirrak/core/design/Settings.kt:60-114` gives `SettingsRow` its row geometry, 56 dp minimum height and `Role.Button`.
- **Strings:** `library_import_gguf` = «استيراد ملف GGUF» (`strings.xml:281`); `library_import_failed` = «تعذّر استيراد الملف: ليس ملف GGUF صالحًا.» (`:282`); picker contents as quoted from dump 04.
- **Severity: P1** — the main path for a user who already owns a model file (the "bring your own" door, docs/53 §4.4) is not discoverable: it reads as a status line inside a read-only card; when attempted, the first screen after the tap asks the user to pick a GGUF out of a list that includes JSON, images, video and ZIP, with the model labelled "BIN file".
- **Category:** discoverability, affordance, error prevention (structural).
- **User consequence:** a user reads «المحرّك» as the engine's read-only status, does not recognise «استيراد ملف GGUF» as the door, or taps it and then cannot tell which file is the model; after a wrong pick the only copy is a generic failure, with no format guidance before the choice. The design language the pack does prescribe for import (DESIGN.md:209-212: one lapis import FAB opening SAF multi-select) has no counterpart on this surface; docs/31:160 lists «استيراد GGUF» as a first-class door beside the catalogue.
- **Proposed change:** **change** — move GGUF import out of «المحرّك» to a first-class entry at the top of the Models page (lapis action row/button, e.g. «إضافة نموذج» / «استيراد»), or to a Library-level add action; **add** one import decision sheet that names the accepted kinds (GGUF from the device; document; image; audio; and the HF source door) and routes to the existing per-kind pickers — this is the one entry docs/53 §4.4 asks for, and it matches the Media row semantics already shipped; **change** the GGUF picker to a GGUF MIME filter (`application/octet-stream`, plus a GGUF MIME if the picker exposes one) with `*/*` only as a documented fallback; **keep** the post-pick validation and its copy; **add** the format list inside the sheet so the failure copy is a fallback, not the first explanation.
- **Simple vs advanced placement:** the single import entry and the decision sheet are simple; format detail is a disclosure inside the sheet; nothing moves into Settings or a hidden advanced page.
- **Effort:** M (move entry + sheet + picker filter; Media routes reused).
- **Confidence:** H (visible geometry, dump contents, code at both the row and the picker).
- **Falsification test:** find a capture or code path where the GGUF import is reachable from the top of Library in ≤1 tap without opening «المحرّك», or where the Models picker filters types (04 lists `*/*` contents, so it does not). Any of these would void the finding.
- **Structural:** yes.
- **Needs phone:** no. (A device pass is useful only to confirm how DocumentsUI labels `.gguf`; the emulator already mislabels it "BIN file".)

---

### R2-03 — The Hugging Face fit hint can say «قد يناسب» for 27B repositories on a device whose budget is below 0.5 GB

- **Page / state / locale:** Library › Hugging Face search results (21b) and GGUF repo detail (23). Arabic RTL, light.
- **Screenshots:** `shots/21b-hf-results-ar.png`, `shots/23-library-media-with-model-ar.png` (pilot README labels 23 as a media state; the captured screen is the HF repo detail, see §6).
- **Dumps:** `dumps/21b-hf-results-ar.xml`, `dumps/23-library-media-with-model-ar.xml`.
- **What the user sees:** On the same device, three 27B-class repositories receive three different verdicts: `unsloth/Qwen3.8-27B-GGUF` → «قد يناسب — افتح المستودع للتحقق»; `unsloth/Qwen3.8-Flash-Next-GGUF` → «قد يناسب — افتح المستودع للتحقق»; `ISTA-DASLab/Qwen3.8-Flash-Next-GSQ-RCO-GGUF` → «لا يناسب جهازك تقديرًا»; `huihui-ai/Huihui-Qwen3.8-27B-abliterated-GGUF` → no hint. The same session's fit arithmetic for catalogue models shows ~795 MB usable RAM (16: «المتاح الآن نحو 795 م.ب»), where even the 491 MB Qwen2.5 0.5B is TIGHT («يعمل بصعوبة» consent, 17). Opening the huihui repository (23) lists three GGUF files of 10.44–12.12 GB, every one «لن يعمل», with «التقدير: 12.43 GB · تقديري» on the first.
- **Code:** `feature/models/src/main/java/app/sirrak/feature/models/HfBrowserEnrichment.kt:166-178` — `LIKELY_FIT` iff `(smallestFileBytes + DEFAULT_OVERHEAD_BYTES) / MB <= capacity.usableRamMb` (300 MB overhead, `ModelFit.kt:209-213`; usable = available − 2× threshold, `ModelFit.kt:23`). `HfBrowserEnrichment.kt:304-318` derives `smallestFileBytes` from `HfBrowseLogic.ggufFiles(...).map { it.sizeBytes }.filter { it > 0 }.minOrNull()`. `HfBrowseLogic.kt:56-57` selects **any** path ending in `.gguf` — split shards, mmproj/vision projectors, imatrix or other auxiliary files are not excluded. On a failed estimate the hint is silently dropped (`HfBrowserEnrichment.kt` failure branch → UNAVAILABLE), which is why the fourth row shows nothing.
- **Strings:** `hf_search_hint_likely_fit` = «قد يناسب — افتح المستودع للتحقق» (`feature/models/src/main/res/values/hf_strings.xml:148`); `hf_search_hint_wont_fit` = «لا يناسب جهازك تقديرًا» (`:147`); `hf_search_hint_estimating` = «جارٍ تقدير التوافق…» (`:146`).
- **Severity: P1** — docs/33:62: the fit verdict is the trust layer that lets a cautious, metered-data user act on HF at all (docs/31 Q3: convert opaque sizes into a device verdict). A "may fit" shown for a 27B repository on a device whose whole 0.5B download is TIGHT is not a hedge; it is a wrong verdict, and it is inconsistent with the same screen's other 27B rows. Once the user sees 10–12 GB files behind «قد يناسب», the verdict system loses credibility on every card, including the correct ones.
- **Category:** correctness/honesty of the fit verdict; trust.
- **User consequence:** the user taps through repositories that cannot work on his phone, spending metered data on repo pages and file lists; the same-family rows disagree, so the chip does not help him decide; the silent no-hint case makes the screen look arbitrary rather than unknown.
- **Proposed change:** **change** the estimate — restrict the candidate set to files that are actually runnable models (exclude auxiliary/split artefacts by GGUF metadata or filename policy), require the smallest candidate to be a model quant, and compute the hint from that; **change** fallback — when no runnable model file is found or estimation fails, render «غير متحقَّق» (the catalogue's honest `library_fit_unknown` semantics) instead of no chip at all; **add** the estimated file size to the HF row once available so the chip has a number behind it; **keep** the hedged wording only where the arithmetic is a true lower bound, and **keep** the repo-page disclosure «التقديرات محسوبة من حجم الملف وترويسة الملف المقروءة، وليست قياسًا للذاكرة.»
- **Simple vs advanced placement:** simple (the chip is already the simple layer); the repo page retains the detailed estimates.
- **Effort:** S–M (estimate predicate + fallback; row size if included).
- **Confidence:** M — the contradiction is proven on screen and the mechanism is proven in code, but the exact unsloth file list was not captured, so the specific offending file is inferred from `ggufFiles` + the failed/successful hints.
- **Falsification test:** open `unsloth/Qwen3.8-27B-GGUF` in the build and read its file list. If it contains a runnable model file whose size + 300 MB is ≤ the ~795 MB usable budget at capture time, the hint is arithmetically true and this finding falls (leaving only the auxiliary-file risk); if its only small files are auxiliary/split artefacts, or no small file exists, the hint is false. Then repeat with usable RAM held at the same value (16 vs 21b).
- **Structural:** no.
- **Needs phone:** no for the contradiction; yes to inspect the unsloth repository live (or a network trace of the tree call) for the falsification step.

---

### R2-04 — A completed download leaves no record in the Downloads segment

- **Page / state / locale:** Library › Downloads immediately after a successful download and adoption (26); active transfer (18b). Arabic RTL.
- **Screenshots:** `shots/26-downloads-completed-ar.png`, `shots/18b-downloads-active-ar.png`, `shots/05-library-downloads-ar.png`.
- **Dumps:** `dumps/26-downloads-completed-ar.xml`, `dumps/18b-downloads-active-ar.xml`, `dumps/05-library-downloads-ar.xml`.
- **What the user sees:** After the transfer reaches 100% and the model is adopted, the Downloads segment shows «التنزيل الحالي», then «لا تنزيلات جارية.», then the note «تنزيل واحد في كل مرة. تُتابع الملفات من حيث توقفت بعد عودة التطبيق.», then «على الجهاز» with the installed rows. The only trace of the completed transfer is the banner at the top, «أُضيف النموذج: Qwen2.5 0.5B Instruct» with a dismiss button «إغلاق». Nothing in the queue names the completed task, its size or that verification passed («تم التنزيل والتحقّق.» exists as a string); once the banner is dismissed or the app is reopened, Downloads looks as if no download ever happened.
- **Code:** `app/src/main/java/app/sirrak/LibraryScreen.kt:896-898` filters the queue list with `tasks.filter { it.phase != DownloadTaskPhase.INSTALLED }`, so the done phase is deliberately removed before rendering; the banner path is `:456-498`; the queue card `DownloadTaskCard` (`:1218-1257`) is only rendered for non-installed phases. docs/31:161 explicitly puts "done" in the Downloads queue target.
- **Strings:** `library_downloads_empty` = «لا تنزيلات جارية.» (`strings.xml:294`); `library_download_ready` = «تم التنزيل والتحقّق.» (`:291`); `library_adopted` = «أُضيف النموذج: %1$s» (`:351`).
- **Severity: P2** — friction and trust: the queue is the one place where the user expects an answer to "did it finish?", and it answers "nothing is downloading" while the model is installed. Recoverable by inference from «على الجهاز», so not P1.
- **Category:** state visibility / download trust.
- **User consequence:** after dismissing the banner (or returning later) the user cannot tell whether the download completed, failed silently or was cancelled and re-added; there is no «تم التنزيل والتحقّق.» record, and no way to find what the transfer cost in metered data.
- **Proposed change:** **add** a done row, kept for at least the session (or a compact «آخر التنزيلات» section capped at ~3) showing model, size and «تم التنزيل والتحقّق.» / installed state, tapping through to the model; **keep** the adoption banner but make it tappable to the installed model; **keep** the non-done filter for the active queue so the card list stays about work in progress.
- **Simple vs advanced placement:** simple.
- **Effort:** S.
- **Confidence:** H (dump and code agree; banner is the only trace).
- **Falsification test:** complete a download, dismiss the banner, leave and re-enter Library (or relaunch), and find any row that records that transfer; if one exists, the finding is wrong.
- **Structural:** no.
- **Needs phone:** no.

---

### R2-05 — A running download is visible only inside Library; the shell has no badge or progress indicator

- **Page / state / locale:** app shell (bottom navigation) while a download is active; Library › Models active state (18b, 19). Arabic RTL.
- **Screenshots:** `shots/18b-downloads-active-ar.png`, `shots/19-library-models-downloading-ar.png`.
- **Dumps:** `dumps/18b-downloads-active-ar.xml`, `dumps/19-library-models-downloading-ar.xml`.
- **What the user sees:** Inside Library, the chip at the top reads «قيد التنزيل: Qwen2.5 0.5B Instruct · 12%» with «1.4 م.ب/ث · ~6 د» in 18b (29% / 1.9 م.ب/ث in 19). The bottom navigation in the same frames shows the three destinations with no badge, dot or count on Library. The chip is composed inside the Library screen only; Chat and Settings screens have no progress state (the shell composes none).
- **Code:** `LibraryScreen.kt:406-418` composes `ActiveDownloadChip` inside the Library screen; the chip is not part of the app shell. Grep for `BadgedBox`/`Badge` across `app/src/main/java/app/sirrak` returns no navigation badge. docs/31:338 requires "Any download visible in ≤1 tap … Library tab badge".
- **Strings:** `library_download_active_chip` = «قيد التنزيل: %1$s · %2$s» (`strings.xml:302`), rendered in 18b as «قيد التنزيل: Qwen2.5 0.5B Instruct · 12%».
- **Severity: P2** — the transfer continues and Library is one tap away, so the main path is not blocked; but a metered, one-at-a-time 491 MB download can stall or fail while the user chats, and nothing in the app's own chrome says it is running.
- **Category:** state visibility / download trust.
- **User consequence:** after backgrounding the app or moving to Chat, the user has no in-app signal that a download is active or how far it got; if the transfer stalls, he discovers it only by opening Library. The OS notification (permission-dependent, not part of the app UI, not captured) is the only other channel.
- **Proposed change:** **add** a badge/progress dot on the Library destination in the shell whenever a task is ACTIVE, VERIFYING or QUEUED (a count for queued), with a content description naming the model; optionally mirror the chip's percentage in the badge semantics. Keep the chip and notification as they are.
- **Simple vs advanced placement:** simple.
- **Effort:** S.
- **Confidence:** H that no badge exists; M on how much it costs the user in practice (no capture of leaving Library during a transfer in the pack — see §5).
- **Falsification test:** start a download, navigate to Chat/Conversation, and find any badge or progress in the shell; or find a nav badge in any screenshot. The pack shows none and the code composes no shell badge.
- **Structural:** no.
- **Needs phone:** yes — to confirm on a real device with notifications denied/muted that no other channel surfaces the transfer (the absence of an in-app badge is already proven here).

---

### R2-06 — The Downloads segment re-renders installed models as clickable rows that do nothing, and its empty copy points below to nothing

- **Page / state / locale:** Library › Downloads with models installed (26, 25) and empty (05). Arabic RTL.
- **Screenshots:** `shots/26-downloads-completed-ar.png`, `shots/25`, `shots/05-library-downloads-ar.png` (25 is the two-installed state from the manifest).
- **Dumps:** `dumps/26-downloads-completed-ar.xml`, `dumps/05-library-downloads-ar.xml`.
- **What the user sees:** On the Downloads segment, below the queue note, «على الجهاز» lists the installed models — in 26 both are rendered as full rows with their size and a «حذف» action. Dump 26 marks both rows as clickable nodes (≈974×180 and ≈974×168 px), but tapping theirs bodies produces nothing: the same card on the Models segment opens the model detail, here it is a no-op with no pressed feedback. In 05 the empty Downloads segment shows «على الجهاز» with «لا نماذج محمّلة. نزّل نموذجًا من الأسفل أو استورد ملفًا.» — but on this segment there is nothing below: the catalogue and the import row are on the Models segment.
- **Code:** `LibraryScreen.kt:925-946` renders `InstalledModelCard(...)` with `selected = false` and `onOpen = {}`; `:1084-1107` makes the row's `SettingsRow(onClick = onOpen)` clickable and gates the «المحدد» badge on `selected`; `core/design/.../Settings.kt:60-114` attaches `Modifier.clickable(onClick, role = Role.Button)`, so the row consumes the tap even when the callback is empty. The empty copy string is reused from the Models segment (`library_on_device_empty`), where "below" is true.
- **Strings:** `library_on_device_title` = «على الجهاز» (`strings.xml:277`); `library_on_device_empty` = «لا نماذج محمّلة. نزّل نموذجًا من الأسفل أو استورد ملفًا.» (`:278`); delete action «حذف» (`:62`).
- **Severity: P2** — a clickable-looking row that silently does nothing is the classic affordance failure; the duplicate list also doubles the scroll and makes the Downloads segment ambiguous (queue vs library). The wrong empty instruction costs one wasted scroll/segment switch.
- **Category:** interaction correctness / IA duplication.
- **User consequence:** tapping a model in Downloads expecting its page yields nothing and no explanation; the user concludes the tap target is broken. When empty, the copy sends him to a catalogue that is not on this segment; he must guess to switch to «النماذج».
- **Proposed change:** either **change** the Downloads rows to behave exactly like Models (pass the real `onOpen`/selected state), or **remove** the installed list from Downloads and point to «النماذج» with a one-line row; **change** the empty copy per segment so Downloads says that downloads happen from the Models catalogue, and keep the model-empty copy only where the catalogue is below. The new Downloads-specific copy needs Arabic + English and should be checked against the frozen-copy list before shipping.
- **Simple vs advanced placement:** simple.
- **Effort:** S.
- **Confidence:** H (dump marked clickable, code passes an empty lambda).
- **Falsification test:** tap the body of an installed row on Downloads and observe the model detail; or find a Downloads branch that passes a real `onOpen`. Neither exists.
- **Structural:** no.
- **Needs phone:** no.

---

### R2-07 — First run offers a model that will not run as the first card, and the light model is third

- **Page / state / locale:** Library › Models, first run (34) and lived-in (01); smaller-models dialog (16). Arabic RTL.
- **Screenshots:** `shots/34-library-first-run-no-model-ar.png`, `shots/01-library-models-top-ar.png`, `shots/03-library-models-bottom-ar.png`, `shots/16-smaller-models-dialog-ar.png`.
- **Dumps:** `dumps/34-library-first-run-no-model-ar.xml`, `dumps/01-library-models-top-ar.xml`, `dumps/03-library-models-bottom-ar.xml`, `dumps/16-smaller-models-dialog-ar.xml`.
- **What the user sees:** On first run the top half of Models is two empty cards (engine empty, «على الجهاز» empty), then «للتنزيل» with «Qwen2.5 1.5B Instruct» (1.12 GB, «لن يعمل», CTA «جرّب نموذجًا أصغر»); the next card begins only at the viewport edge («Qwen2.5 0.5B Instruct»). The dialog that the blocked CTA opens (16) presents, in size order, LFM2.5 350M (229 MB, needs 518 MB), SmolVLM 500M (437 MB, needs 716 MB), Qwen2.5 0.5B (491 MB, needs 792 MB) — i.e. the 229 MB model that runs comfortably is offered only as a consolation dialog. In the catalogue JSON the 350M entry is third; the rendering has no sort of its own.
- **Code:** `LibraryScreen.kt:826-857` (filter installed, then iteration in asset order, no sort); `app/src/main/assets/catalog/models_catalogue.json` order; `LibraryScreen.kt:1189-1201` renders the WONT_RUN CTA «جرّب نموذجًا أصغر»; `LibraryScreen.kt:683-689` builds the dialog candidates (non-WONT_RUN, sorted by size).
- **Strings:** `library_fit_smaller_title` = «نماذج أخف تعمل هنا» (`strings.xml:328`); `library_fit_try_smaller` = «جرّب نموذجًا أصغر» (`:327`); `library_fit_blocked` = «لن يعمل» (`:318`).
- **Severity: P2** — the first decision screen offers no runnable model in the visible area and puts the most expensive wrong download first; the correct option exists but is hidden behind a consolation dialog. Not P1 because the card explains itself honestly and the CTA leads to the light models.
- **Category:** default ordering / first-run decision.
- **User consequence:** Abu Zaid may conclude the app cannot run on his phone (the first offer says «لن يعمل»), or tap the only visible action and land in a dialog instead of the catalogue; either way the first-run path costs extra reading and a scroll. On metered data the 1.12 GB card is the worst thing to lead with.
- **Proposed change:** **change** the rendered order to fit-first (RUNS → TIGHT → UNKNOWN → WONT_RUN, then size) for the default view, independent of the JSON authoring order; **add** a single recommended row above the catalogue on first run (e.g. the lightest RUNS entry, with fit pill and size, e.g. «مقترح لجهازك: LFM2.5 350M Instruct»); **keep** blocked cards and their reasons visible below; **keep** the smaller-models dialog as a shortcut from a blocked card.
- **Simple vs advanced placement:** simple.
- **Effort:** S.
- **Confidence:** H on ordering and first-visible card; M on the exact recommendation choice.
- **Falsification test:** clear app data, open Library, and check the first visible «للتنزيل» card and the order; if the first card is one the device can run, or the list is fit-sorted, the finding is wrong.
- **Structural:** no (a subset of the R2-01 ordering change; keep the two together).
- **Needs phone:** no.

---

### R2-08 — RAM numbers change units between screens, and the blocked-card sentence drops the unit after "available now"

- **Page / state / locale:** fit arithmetic on catalogue cards (01, 03, 34, 14b, 19), smaller-models dialog (16), tight-fit consent (17), English card (43). Arabic RTL and English LTR.
- **Screenshots:** `shots/01-library-models-top-ar.png`, `shots/34-library-first-run-no-model-ar.png`, `shots/16-smaller-models-dialog-ar.png`, `shots/17-download-consent-ar.png`, `shots/43-library-models-bottom-en.png`.
- **Dumps:** `dumps/01-library-models-top-ar.xml`, `dumps/03-library-models-bottom-ar.xml`, `dumps/34-library-first-run-no-model-ar.xml`, `dumps/14b-library-models-installed-ar.xml`, `dumps/19-library-models-downloading-ar.xml`, `dumps/16-smaller-models-dialog-ar.xml`, `dumps/17-download-consent-ar.xml`, `dumps/43-library-models-bottom-en.xml`.
- **What the user sees:** Blocked-card sentence in Arabic: «يحتاج نحو 1,421 ميغابايت من الذاكرة، والمتاح الآن نحو 838؛ جرّب نموذجًا أصغر.» (01; 883 in 34, 795 in 14b, 793 in 19) — the first number carries “ميغابايت”, the second carries nothing after «838». The smaller-models dialog (16) uses the same quantity twice with the abbreviation: «يحتاج نحو 792 م.ب من الذاكرة، والمتاح الآن نحو 795 م.ب.» The tight-fit consent (17) says «حجم التنزيل 491 MB، ويحتاج عند التشغيل إلى نحو 792 ميغابايت من الذاكرة…» — «MB» and «ميغابايت» in one sentence. The English card (43) reads "It needs about 1,133 MB of memory; about 808 is available now." — again no unit after the available figure. The footprint line is a third form: «التنزيل 1.12 GB · التشغيل نحو 1,421 م.ب» (GB for download, م.ب for RAM).
- **Code/strings:** `library_fit_ram_reason` (`strings.xml:320`) has no unit on `%2$s`; `library_fit_numbers` (`:330`) has «م.ب» on both; `library_model_footprint` (`:326`) mixes `entry.sizeLabel` (GB/MB) with م.ب; `library_fit_tight_confirm_body` (`:336`) says «ميغابايت»; `values-en/strings.xml:298` reproduces the missing unit. The formatter is `SirrakFormat.count` (used in `LibraryScreen.kt:710-711`, `:728-730`), which produces thousands-separated integers only.
- **Severity: P2** — the blocked card's sentence is the only explanation the user gets for a refusal, and its central quantity («والمتاح الآن نحو 838؛») has no unit; the same quantity is printed as «795 م.ب» two screens later and «792 ميغابايت» in a dialog, so numbers cannot be compared at a glance and the copy reads as unfinished.
- **Category:** copy/number formatting consistency; honesty of the estimate.
- **User consequence:** hesitation over whether 838 is MB, GB or a percentage; the "needs" and "available" figures look like different quantities; in English the bare "808" is ambiguous as bytes/MB. This is the screen whose job is to make the arithmetic trustworthy.
- **Proposed change (frozen-copy caution):** `library_fit_ram_reason` is 1.4.0 fit copy and belongs to the frozen set in docs/53 §4.5 — do **not** change silently. Propose to the founder: add the unit to `%2$s` in Arabic and English (e.g. «… والمتاح الآن نحو %2$s م.ب.» / "about %2$s MB is available now"), and use one unit family across `library_fit_ram_reason` / `library_fit_numbers` / `library_model_footprint` / `library_fit_tight_confirm_body` (either م.ب consistently for RAM and MB/GB for download sizes, labelled). Numbers themselves already look correct (usable = available − 2× threshold; footprint = file + 300 MB + KV); the defect is presentation, not arithmetic.
- **Simple vs advanced placement:** simple.
- **Effort:** S (strings + one formatting helper), with founder sign-off required.
- **Confidence:** H (dumps show the exact missing unit in both languages; strings show why).
- **Falsification test:** find a capture where the available-RAM figure in a card reason carries a unit, or where all four fit surfaces use one unit family. None in the pack.
- **Structural:** no.
- **Needs phone:** no.

---

### R2-09 — Imported models are named from their file name and cannot be renamed

- **Page / state / locale:** Library › Models engine/installed rows (14b, 25), model detail app bar (15b), Download banner (26). Arabic RTL.
- **Screenshots:** `shots/14b-library-models-installed-ar.png`, `shots/15b-model-detail-ar.png`, `shots/25`, `shots/26-downloads-completed-ar.png`.
- **Dumps:** `dumps/14b-library-models-installed-ar.xml`, `dumps/15b-model-detail-ar.xml`, `dumps/26-downloads-completed-ar.xml`.
- **What the user sees:** The model imported from `arabic-char-chat-28m-q8_0-guard.gguf` (file name visible in picker 04) appears as «arabic char chat 28m q8 0 guard» in the engine card, in the installed list, and as the app-bar title of its detail page. The quant token is split («q8 0»), all words are lower-case, and the raw name is the only identity the model has; the detail page offers engine status, disk, quant, context, sampling parameters and advanced settings, but no rename. With two similar imports the rows would be indistinguishable.
- **Code:** `core/runtime/src/main/java/app/sirrak/core/runtime/Models.kt:212-218` — `displayName(fileName)` strips `.gguf`, removes a quant token only when it is the last token, replaces `-`/`_` with spaces; `ModelDetailPage.kt:78` sets the app-bar title from `model.displayName`; `ModelDetailPage.kt:92-138` renders engine status/disk/quant/select-load-unload, no rename action; no rename string or endpoint exists for models (only conversations have one).
- **Strings:** no user-facing name string exists — the derived value is the title; `engine_selected_model` = «النموذج المحدد» (`strings.xml:51`) is the nearest label in the engine card.
- **Severity: P3** — nothing is blocked; the model works. The defect is identity and polish: a technical file name in the screen title, and no way to give the model a human name.
- **Category:** content/naming; polish.
- **User consequence:** the user cannot recognise his model at a glance or distinguish two imported variants; the detail page's only title looks like an internal identifier, which weakens the "your model on your phone" framing in a local-first assistant.
- **Proposed change:** **add** a rename action on the model detail page (advanced section or overflow) persisted with the model record, and show the original file name as a secondary technical row; **change** the default derivation: strip a quant token wherever it appears, canonicalise it («Q8_0»), collapse separators, and title-case words (e.g. «Arabic Char Chat 28M Q8_0 Guard»); **keep** the file name accessible where it matters (detail page technical row, delete dialog).
- **Simple vs advanced placement:** sanitized default name = simple; rename = advanced (model detail).
- **Effort:** M (record + UI + persistence) / S for the derivation alone.
- **Confidence:** H.
- **Falsification test:** find any rename affordance for models in the pack, or a downloaded/imported model whose title is canonical (keeps Q8_0 as a unit and correct casing) — neither exists.
- **Structural:** no.
- **Needs phone:** no.

---

### R2-10 — The smaller-models dialog's actual actions look like plain text rows; the only labelled control is «لا»

- **Page / state / locale:** Library › Models, «جرّب نموذجًا أصغر» from a blocked card; dialog «نماذج أخف تعمل هنا» (16). Arabic RTL.
- **Screenshots:** `shots/16-smaller-models-dialog-ar.png`.
- **Dumps:** `dumps/16-smaller-models-dialog-ar.xml`.
- **What the user sees:** The dialog lists three candidates as name + size (e.g. «LFM2.5 350M Instruct | 229 MB», «SmolVLM 500M Instruct | 437 MB», «Qwen2.5 0.5B Instruct | 491 MB»), each followed by a small arithmetic note («يحتاج نحو 518 م.ب من الذاكرة، والمتاح الآن نحو 795 م.ب.»), with the blocked model's numbers in red at the top. The only button is «لا» (152×126 px). The candidate rows are the download triggers, but nothing on them says «تنزيل» or shows an arrow/button; they look like informational list items. The dialog body is capped at 420 dp and scrolls (`heightIn(max = 420.dp).verticalScroll`); in capture 16 the conditional HF row is not present in the accessibility tree, so the visible dialog ends at the candidates and «لا».
- **Code:** `LibraryScreen.kt:672-751`; candidates `:683-689` (non-WONT_RUN, size-sorted); constrained scroll body `:694-697`; candidate rows `:720-734` — `SettingsRow(label = entry.displayName, value = entry.sizeLabel, onClick = { onDownload(entry) })` with no trailing action; blocked arithmetic in error colour `:707-715`; optional HF row `:736-741`; `confirmButton` at `:745-749` is only `TextButton(onDismiss) { Text(library_fit_cancel) }`; `SettingsRow`'s semantics give the whole row a button role (Settings.kt:60-114), so tapping the row starts the download immediately.
- **Strings:** `library_fit_smaller_title` = «نماذج أخف تعمل هنا» (`strings.xml:328`); `library_fit_smaller_body` = «هذه النماذج تحتاج ذاكرة أقل من النموذج الذي لن يعمل. الأرقام تقديرية من الذاكرة المتاحة الآن.» (`:329`); `library_fit_cancel` = «لا» (`:338`); `library_download` = «تنزيل» (`:285`, unused inside this dialog).
- **Severity: P3** — the dialog works and its arithmetic is honest, but the interaction is invisible and the only labelled control is a negation; a user can read it as an information panel, and a tap on what looks like a text row starts a download with no explicit label.
- **Category:** affordance / dialog action design.
- **User consequence:** hesitation ("what am I supposed to press?"); risk of starting a download by tapping a row that reads as non-interactive (on Wi-Fi it begins immediately; the metered case still asks, so the cost is bounded); the dismissal label «لا» reads as an answer to a question the dialog never asked.
- **Proposed change:** **change** candidate rows to show an explicit trailing action («تنزيل», existing string) or a button-styled row, and make the row's label the model name; **change** the dismiss label to a neutral close (needs a new string; «لا» is 1.4.0 copy — flag for founder sign-off rather than silently changing); **keep** the red blocked arithmetic and per-row estimates; **add** the fit pill per row so candidates are graded, not just numeric.
- **Simple vs advanced placement:** simple.
- **Effort:** S.
- **Confidence:** H (dump geometry + code confirm no visible action).
- **Falsification test:** open the dialog in the build and find a visible download affordance on a candidate row, or a labelled action other than «لا». In 16 there is none.
- **Structural:** no.
- **Needs phone:** no.

---

## 4. Structural findings summary

### 4.1 Count and pattern

**2 structural findings** (R2-01, R2-02) out of 10. They share one cause: the Library has no information architecture for acquisition. Models, the user's own file, and Hugging Face are three doors of unequal weight, all rendered as the same settings furniture — a card with rows. There is no search, no filtering, no ordering by device fit, no single import entry and no format sheet. Every local finding then follows: the catalogue opens on the wrong card (R2-07), import looks like status (R2-02), HF is a text box at the bottom of the page (R2-01), and the queue/history behaviour is split between a banner and a duplicated list (R2-04, R2-06). A single acquisition-entry design plus a criteria layer on Models would retire most of the P2 findings in this report.

**Checks that produced no finding (recorded so they are not re-reviewed):**
- Touch targets: every interactive node in the 1080 dumps is ≥126 px on both axes (= 48 dp at 2.625 density); at 720×1280 (46) the sampled rows are 96–112 px = 48–56 dp; no clipped or overlapping targets in the captured frames.
- The UNKNOWN verdict is honest and explained: «غير متحقَّق» + «لم يتحقّق التطبيق من بيانات هذا الملف بعد، فلا يمكن الحكم.» (03) — the card does not guess.
- Arabic copy inside the captured Library/HF surfaces is grammatical and consistent in register; no untranslated strings in the Arabic captures, and the English capture (43) matches the Arabic structure.
- RTL geometry mirrors correctly (engine card, cards, nav, dialog); nothing is clipped in the 45 (130%) and 46 (720×1280) frames.
- All tappable nodes in the dumps carry text labels; the icon-only bottom-navigation nodes expose their destination names as accessibility text. No unlabelled actionable node was found on the reviewed surfaces.
- Delete has a confirmation path and failure copy («تعذّر حذف النموذج» …); the dialog itself was not captured (see §5).

### 4.2 Hypothesis (a) — advanced Library search with fast chips and an advanced sheet: **qualify**

Feasibility on the 3 GB metered phone, by criterion:

| Criterion | Curated catalogue (5 entries) | Hugging Face |
|---|---|---|
| fit / RAM | yes, already computed per entry (ModelFit) | yes, but only a per-repo estimate from the smallest file (currently unreliable, R2-03) |
| size | yes, `sizeBytes` | requires one tree call per repo — the prefetcher already spends it (cap 8, 2 concurrent); beyond the page it does not exist locally |
| installed vs available | yes, local filter | n/a |
| task | needs adding to the catalogue JSON/curation (cards do not show it) | yes, `pipeline_tag` is on the result row |
| licence | needs adding to the catalogue JSON/curation | yes, on the row |
| language | needs adding to the catalogue JSON (HF shows it only on the repo detail, often «غير معلن») | only from the repo card, one metadata call per repo; frequently undeclared |
| quant | yes, catalogue meta («Q4_K_M», «Q8_0») | only after opening the file list |
| architecture | not shown on cards; known after probe/header | from the repo tag (23 shows «المعمارية من Hugging Face: qwen35»), not on the row |

Ruling: **qualify**. Fast chips over the curated catalogue («يناسب جهازي» / «حجم صغير» / «جاهز الآن») plus fit-first ordering are feasible now with data already present, and a filter sheet over the catalogue's own fields (task, licence, language after JSON/curation additions) is feasible with no new network cost. A full property search over all of Hugging Face is **not** feasible in-app under docs/31's HF rate budget (search + per-repo tree calls per window) without a server-side index or a cache; it must be scoped to the loaded/enriched page ("within these results") and never presented as an indexed search. The advanced sheet is therefore warranted for the catalogue and for the current HF page only; the chips are warranted everywhere.

### 4.3 Hypothesis (b) — one first-class import entry with a decision sheet naming formats: **support**

The pack reproduces the failure the hypothesis predicts: the GGUF entry is inside «المحرّك» (R2-02), the picker is `*/*` (04 lists JPG/JSON/MP4/ZIP and calls the GGUF "BIN file"), and there is no sheet naming formats before the choice. Media already demonstrates the target interaction quality at row level (one row per kind, disabled state explained) but scatters it; the model import is the only one that is buried. One entry at the top of the acquisition surface, opening a decision sheet that names the four/five kinds and routes to the existing per-kind pickers, is consistent with docs/53 §4.4 and with docs/31:160, and it does not require new storage or runtime work. Ruling: support.

### 4.4 Hypothesis (c) — simple vs advanced split per page: **qualify**

The app already uses the pattern where it matters (model detail has «الإعدادات المتقدمة» and «معاملات التوليد»; media has a policy section), and the review found no page where an advanced control is missing from the simple layer except the acquisition criteria. A dense permanent filter bar would be wrong for this surface; the right split is: chips + fit-first ordering + one import entry as the simple layer; the property sheet, rename and raw file name as the advanced layer. Import formats belong in the decision sheet, not in Settings. Ruling: qualify.

### 4.5 Contract note

There is no DESIGN.md spec for the 1.1.0+ Library, Downloads, Media or HF surfaces; the only DESIGN.md import spec (lines 209–212) predates the rework. Findings here are therefore marked "outside the DESIGN.md contract" and cite docs/31 §3.2 / §3.4 and docs/53 §4.4 as the contract. Three findings touch 1.4.0 copy that docs/53 §4.5 freezes (fit/estimate strings, «لا» dismissal): R2-08 and R2-10 are explicitly proposals requiring founder sign-off; nothing in this report should be shipped as a silent string change.

---

## 5. States not reviewed

Not captured in the pack, therefore not scored here (pilot README lists several of these as not captured):

- Paused download; resume-after-kill; download failure/offline mid-transfer; verification state; retry from failure; cancellation state. (47 is a failed pause attempt on a task that had already ended, so the paused state is not evidenced.)
- Queued second download behind an active one (one-at-a-time). The note exists, the state does not.
- Completed-download history beyond the single captured success (26); multiple sequential downloads; restore/interrupted-list state.
- In-app invalid GGUF import failure, import progress, import success other than the captured imported model. (48 is a third-party app, not Sirrak.)
- Model delete confirmation and delete failure.
- HF states: loading, blocked/rate-limited, failed search, zero results, load-more, gated repository badge, repository probe/file-header states, HF file download start.
- Model detail below «الحرارة» in 15b (advanced settings dialog, context ladder/suggested context, load/unload behaviour, rename — none exist).
- More than two installed models; long model lists with the HF door far below the fold beyond the captured 5-entry catalogue.
- 200% font scale, landscape, tablet widths; Lapis Night beyond the single captured frame (40) — not contrast-checked; 720×1280 beyond the top frames (46b invalid duplicate).
- Notification behaviour for downloads (permission prompt, denied state, notification content).
- Media import flow beyond the rows (document/image/audio picker results, retention decision sheet, indexing/transcription effects, media policy switches).

---

## 6. Evidence limitations

- **Rendered truth vs dump drift.** Screenshot 18b shows 9% with «1.6 م.ب/ث · ~5 د»; the dump of the same state says «قيد التنزيل: Qwen2.5 0.5B Instruct · 12%», «12% · 60 MB من 491 MB», «1.4 م.ب/ث · ~6 د». Progress/ETA claims were therefore taken as "the state renders progress, speed and ETA consistently", and no numeric equality is asserted across media. The manifest's own labels also differ from dump file names (01, 23, 24, 28).
- **Dump 23 is labelled `library-media` in the manifest but is the Hugging Face repo detail** (title «Huihui-Qwen3.8-27B-abliterated-GGUF», file list). It is used as the repo-detail evidence; the Media screenshot in the same pack is 27.
- **Working tree may be ahead of the reviewed APK.** Source is cited from the workspace at this commit; where the built APK could differ, the screenshot/dump is the primary claim and code is the explanation.
- **Snapshot RAM varies by capture** (838 in 01, 883 in 34, 795 in 14b/16, 793 in 19). All fit statements above are tied to the capture they cite; no single capacity is assumed across states.
- **Estimates are not measurements.** The fit engine's 300 MB overhead and 90% tight fraction (ModelFit.kt:209–213) are the app's own model; "false positive" in R2-03 means "contradicted by the repository's own file sizes", not "measured OOM".
- **External data.** HF results (21b, 23) are network data at capture time; repository names, sizes and hint outcomes can change. The R2-03 falsification step needs a live repo check.
- **No interaction evidence.** The pack has stills and dumps, not recordings; "nothing happens" claims (R2-06) rest on code (`onOpen = {}`) plus clickable node bounds, not on a captured tap. "Not discoverable" claims rest on composed semantics, not on eye-tracking.
- **Locale of system picker.** The import picker (04) is the emulator's English DocumentsUI; its "BIN file" label is the platform's, not Sirrak's. The finding's point is that Sirrak sends the user into an unfiltered picker; a device with a different DocumentsUI may label the file differently but will still show the unrelated files.
- **Accessibility.** Content descriptions were inferred from dump text/bounds; no TalkBack session, contrast measurement, or font-scale stress beyond 130% was performed. R2-08 is a copy/format finding, not a measurements finding.
- **Docs/54 plan** is not quoted in this report; scope was taken from the assignment message and docs/53/docs/31. If the plan contains additional acceptance criteria for these surfaces, they were not applied here.
