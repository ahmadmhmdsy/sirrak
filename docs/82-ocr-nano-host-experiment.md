# 82 — Arabic OCR Nano host experiment: ONNX pipeline, reference CER, and the Kotlin port contract

Status: **host experiment complete** (2026-12-12, task-54). This report is the host-side reference for
the Kotlin port: the founder's `ahmadsy/arabic-ocr-nano` v0.1.1 ONNX models, run end-to-end on
synthetic Arabic pages with onnxruntime, reproduced **exactly** against the reference Python package,
with CER, timings, file digests, golden fixtures and the tensor/decode contract the Android port must
follow. It is independent of the port's current code state (a parallel task is landing the Kotlin
side; the numbers and fixtures here are what that code must match).

Owner: journey-runner (research teammate). Artefacts: `tools/ocr-nano/experiment.py`,
`tools/ocr-nano/fixtures/`, `tools/ocr-nano/out/results.json`. Weights stay in
`build/tmp/ocr-nano/` and are **not** committed.

## 1. Identity and verdict

| Field | Value |
|---|---|
| Model repo | `ahmadsy/arabic-ocr-nano` on Hugging Face, model version `v0.1.1` (2026-12-12) |
| Part used | ONNX fp32 and ONNX dynamic-int8 only; no torch, no safetensors at runtime |
| Code licence | MIT (`LICENSE`, README:73,243) |
| Weights licence | CC BY-SA 4.0 (`LICENSE-WEIGHTS.md`, README:73,244) |
| Reference package | `arabic_ocr_nano/` v0.1.1 as published in that repo (pipeline, detector, recognizer, charset, lineseg, tashkeel_labels) |
| Host | Windows NT 10.0.26300, Intel Core i7-10850H (6C/12T, 2.70 GHz), CPU-only |
| Experiment date | 2026-12-12, Asia/Baghdad |

**Verdict.** The reference pipeline ports cleanly to plain onnxruntime + numpy + OpenCV; our
standalone re-implementation produced the **identical page text as the reference package on all 3
pages for both fp32 and int8** (`out/reference_check.json`, `all_equal: true`). On the three clean
synthetic pages fp32 and int8 also produced identical text, so the accuracy difference between the
two weight formats is *not* visible in clean input; it becomes visible only under a degraded probe
(§7.5). The detector, not the recogniser, dominates page time. There is no blocker for the Kotlin
port; the contract in §8 is complete enough to implement it without reading the Python at port time.

## 2. Numbers in one table

| Metric | fp32 (`det.onnx` + `rec.onnx`) | int8 (`det.int8.onnx` + `rec.int8.onnx`) |
|---|---|---|
| page1_single_column, raw CER | 2.70 % | 2.70 % |
| page2_digits_punctuation, raw CER | 0.71 % | 0.71 % |
| page3_mixed_latin, raw CER | 1.04 % | 1.04 % |
| **aggregate raw CER** (13 edits / 809 chars) | **1.61 %** | 1.61 % |
| **aggregate marks-removed CER** (6 edits / 802 chars) | **0.75 %** | 0.75 % |
| exact rendered lines recovered | 18 / 22 | 18 / 22 |
| page time, median of 7 (host CPU) | 0.54 – 0.66 s | 0.71 – 1.06 s |
| model bytes, both models | 7,456,531 B | 1,921,519 B |

"Raw" keeps every character, including the model's occasional inserted shadda; "marks-removed"
strips combining marks (U+064B–U+065F, U+0670, U+06D6–U+06ED), which is the model card's own metric
(README:40,50,60). These are 3 synthetic clean pages, **not** comparable to the card's real-scan
numbers (§3, §12).

## 3. Repo and licence facts that govern reuse

Citation convention in this report: `README.md:NN` is a line of the model repo's own README as downloaded in §4; `pipeline.py:NN`, `detector.py:NN`, `recognizer.py:NN`, `charset.py:NN`, `lineseg.py:NN` and `tashkeel_labels.py:NN` are lines of the reference package in `build/tmp/ocr-nano/arabic_ocr_nano/`. Both are the v0.1.1 files listed in §4.

- Size: **1.85 M parameters / 7.5 MB** total; detector 0.93 M, recogniser 0.92 M (README:63-67,77-80).
- Recogniser output: **642 tokens** — Arabic letters with 15 harakat classes, digits, punctuation,
  Latin (README:80) — on 32 px-high line crops (README:80,147).
- ONNX: opset 17, dynamic H/W/batch, the fastest CPU path; int8 is 4× smaller but on the author's
  laptop was *not* faster and added up to 0.5 CER points (README:129-145). Our numbers agree on
  speed (§7.3) and show the same direction on accuracy under degradation (§7.5).
- Training data: synthetic pages and lines only, rendered from Tashkeela + Arabic Wikipedia text with
  OFL fonts; **no real scans were used for training** (README:225-232). Limitations: reading order on
  complex layouts, small/degraded print, harakat less reliable; handwriting/manuscripts/scene text are
  explicitly out of scope (README:170-184,234-239).
- Licence: code MIT; weights CC BY-SA 4.0; commercial use allowed. Using the model in a product needs
  attribution where the model is described; sharing derived weights requires credit and CC BY-SA
  (README:241-247). Recognised text belongs to the user (README:247).
- The card's real-scan CER (marks removed): SARD 1.6 %, patsocr 6.9 %, synthesizear 10.5 %, hindawi
  11.5 %, isippt 12.5 %, misraj 24.0 % (README:193-202). Those are the numbers to compare shipping
  quality against later; our synthetic-page numbers only prove the port is faithful.

## 4. Files downloaded, sizes and digests

Downloaded 2026-12-12 from
`https://huggingface.co/ahmadsy/arabic-ocr-nano/resolve/main/<path>` into
`build/tmp/ocr-nano/`. Official sizes and (for LFS files) sha256 come from
`https://huggingface.co/api/models/ahmadsy/arabic-ocr-nano/tree/main?recursive=true`; every local
size matches the tree and every ONNX sha256 matches the LFS oid.

| File | Bytes | sha256 (matches HF LFS oid) |
|---|---:|---|
| `arabic_ocr_nano/weights/det.onnx` | 3,719,869 | `3e94fd4676dfd9849d24218c6192a51cb5ddc0055899afea92c7bfcd7575a332` |
| `arabic_ocr_nano/weights/det.int8.onnx` | 961,773 | `d00b7007c2aad66b540df1993aca155d86d8205c996d1f66e9a833a7a80af458` |
| `arabic_ocr_nano/weights/rec.onnx` | 3,736,662 | `71117eb17bbd5a29ddf716b4aec1e9be3aa67d164a569b3c4e94aeeace5ed73f` |
| `arabic_ocr_nano/weights/rec.int8.onnx` | 959,746 | `8012e1a364d293f4f7b300ed0c1ced34fa7cea6d5e8bb6237a091406deff2e03` |
| `arabic_ocr_nano/weights/vocab.json` | 7,620 | `669a3c3a1126d72f4c51345946fd25f986ef1aa4781755c9aab0f17c6d5745fb` |

Reference code and docs were downloaded too (pipeline.py, detector.py, recognizer.py, charset.py,
lineseg.py, tashkeel_labels.py, __init__.py, example.py, README.md, README.ar.md, LICENSE,
LICENSE-WEIGHTS.md, NOTICE.md, CITATION.cff, pyproject.toml, fonts.txt). Their bytes and sha256 are
in `tools/ocr-nano/out/download_manifest.json`; non-LFS files are compared by size because the tree
API exposes a git blob sha1, not the content sha256. `det.safetensors` / `rec.safetensors` were not
downloaded: the onnxruntime path does not need torch or the state dicts.

Integrity is re-checked on every experiment run (the script prints `OK` per model and validates the
642-token vocabulary against `vocab.json`).

## 5. Environment

| Component | Value |
|---|---|
| OS | Microsoft Windows NT 10.0.26300.0, PowerShell 7.6.11 |
| CPU | Intel Core i7-10850H @ 2.70 GHz, 6 cores / 12 threads |
| Python | 3.13.7 |
| onnxruntime | 1.21.1, CPUExecutionProvider only (no CUDA provider on this host) |
| numpy / Pillow | 2.2.5 / 10.4.0 (Pillow Raqm 0.10.1 present → proper Arabic shaping via HarfBuzz) |
| OpenCV | 4.11.0 (used for the reference-style detector post-processing, `tighten` Otsu and the strip row-band count) |
| onnx (optional) | 1.23.2 — read only to record opset/IR metadata; the pipeline itself uses onnxruntime only |
| torch | not installed, not used |

## 6. Experiment design

### 6.1 Pages

Three deterministic grayscale pages, generated by `tools/ocr-nano/experiment.py --gen-only` with
Pillow + Raqm (`direction="rtl"`, `language="ar"`), word-wrapped to a fixed width. Ground truth is
the logical (not visual) string of every rendered line, NFC-normalised, with no harakat in the source
text.

| Page | Canvas | Font | Lines | Chars | Bytes (PNG) |
|---|---:|---|---:|---:|---:|
| page1_single_column | 1240×1754 | Tahoma 46 px | 9 | 334 | 45,600 |
| page2_digits_punctuation | 1240×1754 | Segoe UI 42 px | 7 | 283 | 39,320 |
| page3_mixed_latin | 1200×1600 | Tahoma 44 px | 6 | 192 | 32,625 |

Page 1 is five short Arabic paragraphs; page 2 mixes Arabic with ASCII digits, Arabic-Indic digits,
colons, parentheses, quotes and percent signs; page 3 embeds Latin product names (`Google Play`,
`App Store`, `ONNX`) and version numbers. All text is original prose written for the fixture.

### 6.2 Metric

For each page, `CER = Levenshtein(reference_text, hypothesis_text) / len(reference_text)` where both
strings are the per-line texts joined with `\n` (the reference pipeline's own output shape). The
"marks-removed" variant strips combining marks from both sides first. "Exact lines" counts rendered
lines whose marks-removed text is identical to the recognised row.

### 6.3 Fidelity check (why these CERs describe the real model)

The experiment script does not import `arabic_ocr_nano` at run time: it re-implements the reference
preprocessing, detector post-processing, line grouping, cropping, CTC decode, bidi repair and page
assembly, citing the reference lines in comments. A separate mode runs the **actual downloaded
reference package** on the same pages and compares text. Result: `all_equal: true` — identical text
on 3/3 pages for fp32 and 3/3 for int8 (`out/reference_check.json`). Without that check a CER number
would only describe our re-implementation; with it, it describes the reference model.

### 6.4 Timing protocol

One warm-up page per variant (session creation excluded), then 7 measured page passes; the table
reports the median, and `detect_s` / `recognize_s` come from the last measured pass. The machine was shared while
measuring (variance across repeats is visible in `results.json`), so timings are indicative, not a
benchmark.

## 7. Results

### 7.1 CER per page

| Page | Variant | Raw CER | Marks-removed CER | Exact lines |
|---|---|---:|---:|---:|
| page1_single_column | fp32 | 2.70 % | 1.22 % | 7/9 |
| page1_single_column | int8 | 2.70 % | 1.22 % | 7/9 |
| page2_digits_punctuation | fp32 | 0.71 % | 0.71 % | 5/7 |
| page2_digits_punctuation | int8 | 0.71 % | 0.71 % | 5/7 |
| page3_mixed_latin | fp32 | 1.04 % | 0.00 % | 6/6 |
| page3_mixed_latin | int8 | 1.04 % | 0.00 % | 6/6 |
| **all pages** | **fp32** | **1.61 %** | **0.75 %** | **18/22** |
| **all pages** | **int8** | **1.61 %** | **0.75 %** | **18/22** |

Note that int8 is not "more accurate"; on clean synthetic pages its token argmax agrees with fp32 on
every frame of the tested first-line batch (`argmax_agreement: 1.0`, §7.4), so text is identical. The meaningful
int8 comparison is the degraded probe in §7.5.

### 7.2 What the errors are (raw-CER evidence)

Every page-level difference is the model's own behaviour, reproduced identically by the reference
package: occasional shadda insertion, lost shadda, and colon-vs-dot confusion on digits. Exact diff
ops are in `out/results.json` → `runs[].pages[].line_diffs`.

| Reference (GT) | Recognised | Diff |
|---|---|---|
| `سرّك` | `سرَّك` | inserted fatha after shadda (2 lines, both pages 1 and 3) |
| `يمكّنك` | `يمكنك` | dropped shadda |
| `جرّب تصوير صفحة واضحة` | `زب تصوير صفحة واحة` | `جرّ` → `ز` and lost `ض` in `واضحة` (a hard line for the model, not for the port) |
| `المسوّرة` | `المسؤرة` | `وّ` → `ؤ` |
| `مكوّن` | `مكون` | dropped shadda (page 3) |
| `09:30` | `09.30` | colon → dot |
| `17:00` | `17٠00` | colon → Arabic-Indic zero |

The harness port is not the cause: the reference package returns the same text.

### 7.3 Timings (host CPU, single process)

| Page | fp32 detect / recognize / page (s) | int8 detect / recognize / page (s) |
|---|---:|---:|
| page1_single_column | 0.34 / 0.22 / **0.66** | 0.70 / 0.23 / **0.94** |
| page2_digits_punctuation | 0.50 / 0.21 / **0.59** | 0.53 / 0.17 / **0.71** |
| page3_mixed_latin | 0.43 / 0.11 / **0.54** | 0.99 / 0.21 / **1.06** |

Observations: (a) detection is roughly 60–80 % of the engine time (`detect_s` / (`detect_s` + `recognize_s`)) on these pages; (b) int8 was **1.2–2.0× slower** on this CPU, matching the model card's "not faster on CPU" note (README:145) and reinforcing
that int8 is a size decision, not a speed one; (c) the fp32 page times are in the same band as the author's 0.56–0.68 s/page laptop figures
(README:136-143); the machine was shared while measuring, so the exact values move between runs. Model graph metadata (operator types, node counts, IO shapes) is in `out/results.json` → `model_io`.

### 7.4 fp32 vs int8 numerical delta (page 1)

| Measurement | Value |
|---|---|
| detector sigmoid map, mean absolute delta (channels 0+1) | 0.0088 |
| detector sigmoid map, max absolute delta | 0.2085 |
| changed detector boxes | 2 of 9; max coordinate delta **3 px**, mean 0.67 px |
| box count / row count | identical (9 boxes, 9 rows) |
| recogniser logits, mean absolute delta | 0.136 |
| recogniser logits, max absolute delta | 1.14 |
| recogniser argmax agreement (first line, 356 frames × 642 classes) | **1.000** |
| recognised line text | identical |

So int8 shifts the detector's probability map and a box edge by a few pixels; on clean input the
decode is unaffected. This matches the README's "adds up to 0.5 CER points" warning class rather than
a hard failure — but the port should not assume int8 text equality on real scans.

### 7.5 Degraded-input probe (the int8 difference becomes visible)

Page 1 with `GaussianBlur(k=3, sigma=0.8) + deterministic N(0, 4) grain (seed 0)`:

| Variant | CER (raw) | Text difference |
|---|---:|---|
| fp32 | 2.10 % | `جرّب تصوير صفحة واضحة` → `جزب تصوير صفحة واضحة` (drops `رّ`, keeps `ض`; same hard line as §7.2) |
| int8 | 2.40 % | additionally `واضحة` → `واحة` (lost `ض`) |

The two outputs differ; int8 is 0.30 CER points worse on this single probe. This is one page and one
noise recipe — a warning, not a population estimate — but it is exactly the kind of difference that
matters in the app's real use (camera photos), and it is why §13 recommends fp32 as the default.

## 8. Tensor contract for the Kotlin port

Everything below was read out of the downloaded reference package and verified against the actual
ONNX graphs with onnxruntime. Line references are to that package (not shipped in this repo; land in
`build/tmp/ocr-nano/arabic_ocr_nano/` when §11 is executed).

### 8.1 Detector graph

| Property | Value |
|---|---|
| Input name / dtype | `image`, `tensor(float)` |
| Input shape | `[1, 1, H, W]` — dynamic H/W; the pipeline feeds H=1024 and W = round(original_W × 1024/original_H), both padded up to multiples of 16 |
| Output name / dtype | `logits`, `tensor(float)` |
| Output shape | `[1, 2, H/2, W/2]` |
| Opset / IR | ai.onnx 17 / IR 8 (producer `pytorch 2.10.0`) |
| Graph semantics | **no softmax/sigmoid in the graph**; apply sigmoid to channel 0 (line core) and channel 1 (full line mask) |
| Value range | ink = 1: input is `(255 - gray) / 255` as float32; paper 0.0, ink 1.0. Right/bottom padding is gray 255 → 0.0 |

Preprocessing (reference `detector.py:83-98`, defaults `detector.py:36` `IN_H = 1024`):

1. Input is a grayscale page as `uint8`. Page-level inversion first: if `median(gray) < 128` then
   `gray = 255 - gray` (`pipeline.py:354-358`; `auto_invert: True`, `pipeline.py:80`).
2. Wide single-line strips only (width > 1.4 × height) get extra padding below to a page-like aspect
   with the page median (`detector.py:86-88`). A normal A4-ish page skips this.
3. `r = 1024 / H`; resize to `H=1024`, `W=max(16, round(W*r))` with `cv2.INTER_AREA`
   (`detector.py:89-91`).
4. Pad right/bottom with 255 to multiples of 16 (`detector.py:92`); the author's docstring says
   "padded to a multiple of 16".
5. Build the tensor as `((255 - x).float32 / 255)[None, None]` (`detector.py:94`): this is the ink
   encoding, paper 0, ink 1, padding 0.

Post-processing (`detector.py:114-170`), frozen defaults from `pipeline.py:51-88` and `detector.py:69`:
`thr = thr_full = 0.5`, `conf = 0.8`, `min_h = 0.5`, `min_w = 1.0`, `assign = "max"`, `reach = 1.0`,
`grow = 1.0`, `norm_h = 0.0` (scale normalisation off)

1. `P = sigmoid(logits)`; `s = 2 / r` maps output pixels back to original page pixels.
2. 8-connected components of the core mask `P[0] > 0.5` (`detector.py:119`).
3. Drop weak/small cores: mean core probability below `conf` (0.8), or component height below
   `min_h × median height of wide cores`, where "wide" means width > 4 × height; background label 0
   is never dropped (`detector.py:122-128`). With clean pages, median core height is computed over
   the line cores.
4. Full mask = `(P[1] > thr_full) | (lab > 0)` (`detector.py:129`).
5. Grow each core label into the full mask, one pixel per pass with a 3×3 max-filter, at most 64
   passes, ties resolved by the filter's max label (the frozen `assign="max"` path;
   `detector.py:143-151`). The alternative `nearest` path (distance transform, `detector.py:130-141`)
   is **not** the frozen default — the Kotlin port only needs `max` unless deliberately experimenting.
6. Box of each grown label = bounding box of its pixels, scaled by `s`, clamped to the page; a
   component is dropped when `width < min_w × height` **and** its area is below `4·s²·9`
   (`detector.py:153-169`).
7. Group boxes into rows with `lineseg.rows_of` (`lineseg.py:16-24`): sort by vertical centre; a box
   joins the current row when its centre is above the row's running threshold
   (`b[3] - 0.3·(b[3]-b[1])`, raised by each member); each row is then sorted by **right edge
   descending**, i.e. right-to-left (`lineseg.py:24`).

Pipeline-level box work (`pipeline.py:360-374`): `grow_v(rows, gv)` with `gv = 0.0` (no-op default,
`pipeline.py:68`); `tighten` trims ink-free rows from every box using an Otsu threshold inside the
box and a per-row ink count threshold `max(2, 0.004 × box_width)` (`pipeline.py:303-321`,
`pipeline.py:67`); then column-aware `reading_order` with `columns = 1.0` and `min_gap = median box height` (`pipeline.py:370-374`, `pipeline.py:256-300`). For a single-column page the order equals the
detector rows (verified on our three pages); for multi-column input the recursive XY-cut reads the **right column first**
(`pipeline.py:281-285`). Boxes are cropped with `my = mx = 0` and a minimum 6×6 size
(`pipeline.py:324-335`).

### 8.2 Recogniser graph

| Property | Value |
|---|---|
| Input name / dtype | `lines`, `tensor(float)` |
| Input shape | `[batch, 1, 32, W]` — dynamic batch and W; W is the batch max line width rounded **up to a multiple of 4** |
| Output name / dtype | `logits`, `tensor(float)` |
| Output shape | `[batch, T, 642]` with `T = W / 2` frames (width is pooled by 2 in total; the height is pooled by 8 and then averaged out) |
| Opset / IR | ai.onnx 17 / IR 8 (producer `pytorch 2.10.0`) |
| Graph semantics | raw logits; blank is index 0; greedy CTC over frames |
| Value range | ink = 1: per crop `x = 255 - resized_gray` (uint8), then `float32 / 255`; padding is 0.0 (paper) |

Preprocessing (reference `recognizer.py:49-87`):

1. For each line crop, resize height to 32 and width to `max(8, round(w × 32 / h))` with **LANCZOS**
   (`recognizer.py:49-51`, `:80`). The optional contrast `stretch` is **off** by default (`recognizer.py:63`).
2. Batch width `W = max(ws) + (-max(ws)) % 4` — ceil to a multiple of 4 (`recognizer.py:81-82`).
3. Allocate zeros `uint8[batch, 1, 32, W]`; write `255 - resized` into each row's width, leaving the
   rest as 0 (`recognizer.py:83-85`). Feed `x.float32 / 255`: ink 1, padding 0
   (`recognizer.py:87`).
4. Run the session, `logits = sess.run(None, {"lines": x})[0]` (`recognizer.py:87`).
5. Inference is on the **unflipped** crop. The reference treats the line as scanned on a horizontally
   flipped image (`charset.py:1-9`), so the model emits tokens in visual right-to-left scan order and
   the decoder reverses the collapsed token sequence after CTC (`recognizer.py:103`, README:147).

Decode (reference `recognizer.py:91-105`):

1. `p = logits.argmax(-1)` per frame; optional confidence = top-1 softmax probability per frame
   (`recognizer.py:91-92`).
2. Per line, use only `frames = w // 2` for that line's resized width `w` — never the batch `T`
   (`recognizer.py:93-95`). Lines in one batch share `T = W/2` but narrow lines stop early.
3. Greedy CTC: walk frames left-to-right; append a token when `t != 0 and t != last`, collapse
   consecutive repeats, drop blank 0 (`recognizer.py:94-102`). When computing confidence, keep the
   max probability within a repeated run (`recognizer.py:100-101`).
4. Reverse the token sequence: `units = from_scan_order([VOCAB[t] for t in reversed(seq)])`
   (`recognizer.py:103`). This is the "read the frames right to left" rule of the model card
   (README:147).
5. Convert units to text with harakat, NFC-normalised (`recognizer.py:104`, `charset.py:215-219`).
6. Confidence per line = minimum per-character probability (0 for an empty line)
   (`recognizer.py:75-76,105`); it ranks errors, it is not calibrated (README:107).

### 8.3 Charset — the exact 642-token map

`charset.build_vocab` (`charset.py:80-90`) builds the vocabulary in this order. The shipped
`vocab.json` is `{"blank": 0, "tokens": [...642 entries...], "note": "..."}`: index 0 is the string
`"<blank>"`; every other entry is `[base, mark_class]` where `mark_class` is `null` for digits,
punctuation, space and Latin. The token list is identical to `build_vocab()` (verified token-by-token
by the script).

| Range | Content | Rule |
|---:|---|---|
| 0 | `<blank>` | CTC blank |
| 1–540 | 36 Arabic base letters × 15 mark classes, **letter-major** | `1 + 15 × sorted_index(letter) + mark_class` |
| 541–560 | digits `0123456789٠١٢٣٤٥٦٧٨٩` | 10 ASCII then 10 Arabic-Indic |
| 561–579 | punctuation ` .,:;!?()-«»"'،؛؟/% ` (space first) | index 561 is the space token |
| 580–631 | `A–Z` then `a–z` | Latin |
| 632–641 | `+`, `=`, `&`, at-sign, `*`, `#`, `[`, `]`, `_`, `$` (in this order) | second punctuation block |

The 36 sorted base letters (`sorted(ARABIC_BASE)`, codepoint order U+0621…U+064A) are:

`ءآأؤإئابةتثجحخدذرزسشصضطظعغفقكلمنهوىي`

Their position indexes 0–35 are exactly that string order. Example: `ء` is base 0, tokens 1–15;
`ا` is position 6, so its bare token is `1 + 6×15 = 91`; `ي` is position 35, bare token 526. The
15 mark classes, in order (`tashkeel_labels.py:13-23`):

| Class | Meaning | Class | Meaning | Class | Meaning |
|---:|---|---:|---|---:|---|
| 0 | bare | 1 | fatha | 2 | damma |
| 3 | kasra | 4 | sukun | 5 | fathatan |
| 6 | dammatan | 7 | kasratan | 8 | shadda |
| 9 | shadda+fatha | 10 | shadda+damma | 11 | shadda+kasra |
| 12 | shadda+fathatan | 13 | shadda+dammatan | 14 | shadda+kasratan |

Mark rendering is NFC-normalised by `marks_for_label`: the shadda classes emit the marks in Unicode
combining-class order (fatha before shadda) after NFC (`tashkeel_labels.py:68-89`). The space token is
index 561; there is **no tatweel (U+0640) token** in the decode alphabet, and `clusters()` rejects
characters outside the set (`charset.py:60-77`) — so a Kotlin text comparator should strip/normalise
tatweel on both sides and use NFC. Note that the model can also emit harakat that were not in the
source; that is why raw and marks-removed CER are reported separately.

### 8.4 Scan order and RTL (do not skip this)

The detector returns visually laid-out lines. Each crop is fed to the recogniser **without mirroring**;
the model emits the line in visual right-to-left scan order (the reference treats the line as scanned
on a horizontally flipped image, `charset.py:1-9`), so the precise token order must be inverted to
recover logical text. The reference converts back with two functions in `charset.py`:

- `to_scan_order(units)`: logical order → order met reading the flipped image left-to-right (= the
  original page right-to-left). Every left-to-right run (digits, Latin, EN/AN atoms) is reversed;
  Arabic letters stay in logical order (`charset.py:97-159`).
- `from_scan_order(units)`: exact inverse (`charset.py:169-212`). Fast path: if `to_scan_order` of the
  candidate returns the input, return it; otherwise split at Arabic letters, group LTR atoms, and try
  break masks from most-breaks-first until the forward map matches. It handles the ambiguity created
  by runs of digits/Latin squeezed between Arabic words.
- Direction resolution is the Unicode bidi algorithm subset: paragraph sos = R (RTL paragraph), rules
  W2–W7, N1–N2, I2 (`charset.py:103-145`). Spaces and other neutrals take direction from the
  surrounding strong characters (N1/N2), which is why a space token is decoded with the Arabic side.

Practical consequence for the Kotlin port: **CTC collapse and blank removal happen on frames
left-to-right, then the surviving token list is reversed, then `from_scan_order` is applied, then
marks are appended and the string NFC-normalised.** For pure-Arabic text both bidi functions are
near-identity; for `2026`, `12/12`, `Google Play` and mixed lines they are mandatory (our page 2/3
results depend on them).

### 8.5 Page assembly and reading order

- Page text = rows top-to-bottom, each row's line texts joined by a single space; rows joined by `\n`
  (`pipeline.py:376-386`). Each line record keeps `(row_index, (l,t,r,b), text)`.
- Reading order (`pipeline.py:256-300`): recursive XY-cut, right column first; verse and table
  heuristics are off/limited by default (`verse_ratio = 0.0`, `verse_w = 11.0`, `table_w = 8.0`,
  `table_pair = 0.7`); they only fire for short paired/verse-like lines. For Sirrak's first OCR
  version, single-column pages are the expected case and the detector's own row order is sufficient;
  keep the column seam in the design because pages with two columns will be wrong otherwise (the
  card lists complex layouts as a known limitation, README:176-177,236).
- Single-line images wider than `strip_aspect = 4.0` with at most one text band (`n_text_bands(gray) <= 1`)
  skip the detector and go straight to the recogniser after row-trimming (`pipeline.py:69-71,363-364`)
  — relevant if the app ever OCRs a cropped line instead of a page.
- `prep` inverts dark-background images by median < 128 (`pipeline.py:354-358`); the app's camera /
  document pipeline should still prefer dark text on light paper.

### 8.6 Confidence (optional but cheap)

Line confidence = minimum top-1 softmax probability among the line's characters, with the max kept
within repeated-frame runs; 0 for an empty line (`recognizer.py:92-105`). The reference reports that
it separates correct/incorrect lines with AUROC 0.87–0.91 on synthetic lines, but is not calibrated
(README:107). If the app surfaces low-confidence lines later, follow that definition so host and
Android agree.

## 9. Kotlin port checklist and pitfalls

1. **Ship fp32 by default.** It matches the reference exactly and is faster than int8 on this CPU;
   int8 is only a size decision (§7.4, §13).
2. **Read tensor names from the session** (`image`/`logits`, `lines`/`logits` for these files) rather
   than hardcoding; the int8 graphs have the same names but future conversions may not.
3. **Do not change the ink encoding.** Detector: `(255 - gray)/255` with gray unsigned, padding
   gray→0.0. Recogniser: `255 - resized` as uint8 then `/255`, padding 0.0. Feeding ImageNet means or
   normalising differently will silently degrade accuracy.
4. **Match the resamplers.** Detector uses OpenCV `INTER_AREA`; recogniser uses Pillow `LANCZOS` at
   32 px height. Android `Bitmap` scaling filters are not identical; validate against the fixture
   detector slice and expected page text (tolerance for logits, exact text for end-to-end).
5. **Dynamic shapes.** Detector H/W and recogniser batch/W are dynamic; ORT Java/Android accepts
   long[] shapes with -1. Keep a per-image session (not one global reused with incompatible shapes).
6. **CCL and max-filter growth are the risky part.** `connectedComponentsWithStats` (8-connectivity)
   has implementation-defined label numbering; the box result depends on the *set* of components,
   not their labels, but the 3×3 max-filter growth order can differ at ties. Port it as
   "dilate label map, assign only previously unlabeled pixels inside the full mask" and compare
   against `expected_boxes_rows` with a ±2 px tolerance.
7. **Otsu per box** for `tighten`: 256-bin Otsu inside the crop, row has ink when
   `count >= max(2, 0.004 × width)`. This changes box heights and therefore recogniser input; do not
   skip it (it improves the reference on dev, `pipeline.py:67`).
8. **Use each line's own `w//2` frames**, not the batch `T`; batching pads short lines with zeros and
   the extra frames are valid blanks — decoding them is harmless only because they are blank, but
   confidence and speed are wrong if you do not slice.
9. **CTC collapse before reversal.** Drop blank 0, collapse repeats, then reverse the token list,
   then bidi-repair, then append marks/NFC. Reversing before collapsing changes the result.
10. **Charset as data, not code.** Generate the 642-entry table from §8.3 (or read `vocab.json` at
    build time into an asset) and test every index against `fixtures/rec_logits_slice.json`'s
    `argmax_ids` and `vocab` summary. Space is a token (561); there is no tatweel token.
11. **Reading order seam.** Implement `rows_of` + right-to-left row order now, and keep
    `reading_order` (right column first, verse/table rules) behind an interface for the future;
    single-column pages are correct with the detector rows alone.
12. **Memory/CPU.** A 1240×1754 page becomes a 1024×736 detector tensor (~3 MB float) and up to
    `N_lines × 1 × 32 × ~700` recogniser tensor; the reference runs one page at a time. On Android,
    keep one ORT session per model and run detection/recognition on a background dispatcher; int8
    models are 0.96 MB each and fp32 3.7 MB each, which drives APK/asset size.
13. **Verify model files at first use** with the sha256 in §4; the app should refuse a corrupted or
    half-downloaded weight file rather than run it.

## 10. Golden fixtures for Kotlin tests

All under `tools/ocr-nano/fixtures/` (134 KiB / 137,362 B total, no weights):

| File | Bytes | Use |
|---|---:|---|
| `page1_single_column.png` | 45,600 | end-to-end page test page |
| `page2_digits_punctuation.png` | 39,320 | digits/punctuation/RTL runs |
| `page3_mixed_latin.png` | 32,625 | embedded Latin/version numbers |
| `ground_truth.json` | 3,805 | logical text per rendered line, font/size, page size |
| `det_logits_slice.json` | 3,105 | exact preprocessed detector input shape/encoding, raw logits 4×8 slices for both channels, sigmoid slice, expected rows/boxes |
| `rec_logits_slice.json` | 12,907 | batch of page-1 line crops (9 lines, W=712), full logits shape, first-line argmax over 356 frames, top-3 logits for 40 frames, expected page text |

How to use them:

- **Detector contract test:** reproduce `det_logits_slice.json`'s `preprocess` from
  `page1_single_column.png`, assert the input shape `[1,1,1024,736]`, compare the raw 4×8 slices
  (float tolerance ~1e-4 for the same weights; CCL numbering does not affect the graph output), then
  assert `expected_boxes_rows` within ±2 px.
- **Decoder test without ONNX:** feed `first_line.argmax_ids` through the Kotlin CTC + reverse +
  bidi-repair pipeline and assert the line text equals `first_line.text`; also check the charset map
  against the `vocab` summary (size, blank index, first/last tokens).
- **End-to-end test:** run det+rec on `page1_single_column.png` and assert
  `rec_logits_slice.json.expected_page_text` (fp32). This is the strongest single port check; it
  catches preprocessing, box extraction, cropping, batching, decode and bidi in one comparison.
- **Regenerate:** `python -X utf8 tools/ocr-nano/experiment.py --all --reps 3` (or delete the
  fixtures and run with `--fixtures`; the script rewrites all six files deterministically).

The fixtures are host-generated synthetic pages, not real scans. A Kotlin test that passes them
proves port fidelity, not OCR quality on user documents.

## 11. Reproduction commands

Prerequisites (host, once):

```powershell
python -X utf8 -m pip install "onnxruntime==1.21.1" "numpy==2.2.5" "pillow==10.4.0" "opencv-python-headless==4.11.0" onnx
```

Download the weights and reference code (not committed; ~9 MB including code):

```powershell
$base = 'https://huggingface.co/ahmadsy/arabic-ocr-nano/resolve/main/'
$dst  = 'E:\android_apps\sirrak\build\tmp\ocr-nano'
$files = @(
  'arabic_ocr_nano/weights/det.onnx', 'arabic_ocr_nano/weights/det.int8.onnx',
  'arabic_ocr_nano/weights/rec.onnx', 'arabic_ocr_nano/weights/rec.int8.onnx',
  'arabic_ocr_nano/weights/vocab.json',
  'arabic_ocr_nano/pipeline.py', 'arabic_ocr_nano/detector.py', 'arabic_ocr_nano/recognizer.py',
  'arabic_ocr_nano/charset.py', 'arabic_ocr_nano/lineseg.py', 'arabic_ocr_nano/tashkeel_labels.py',
  'arabic_ocr_nano/__init__.py', 'example.py', 'README.md', 'LICENSE', 'LICENSE-WEIGHTS.md'
)
foreach ($f in $files) {
  $out = Join-Path $dst ($f -replace '/', [IO.Path]::DirectorySeparatorChar)
  New-Item -ItemType Directory -Force (Split-Path $out) | Out-Null
  Invoke-WebRequest -Uri ($base + $f) -OutFile $out
}
```

Then from the repository root:

```powershell
python -X utf8 tools/ocr-nano/experiment.py --all --reps 7
```

Expected output (short form):

```text
weights:
  det.onnx           3719869 B  OK  ...
  ...
  vocab.json       OK  (642 tokens identical)
rendered page1_single_column ... 9 lines
run fp32 (det.onnx + rec.onnx)
  fp32   page1_single_column      CER   2.70% bare   1.22%  rows  9 boxes  9  0.658 s
  ...
reference fp32  page1_single_column      text_equal=True ref_time=...
fixtures written: 6 files, 134.1 KB total
```

Wall time is roughly 60–100 s on this host (four sessions loaded, three pages × two variants ×
(1 warm-up + 7 passes), plus the reference-package comparison and fixtures).

## 12. Limits — what these numbers do not say

- **Three synthetic pages only**, rendered with Tahoma/Segoe UI through Pillow+Raqm. No scan noise,
  rotation, skew, shadows, JPEG artefacts, bleed-through, phone-camera perspective, or real
  book/document typography. The model card's held-out page CERs (§3) are the only real-scan evidence,
  and they come from the author, not from us.
- **No harakat in the ground truth.** The model sometimes inserts them; raw CER therefore includes
  mark noise, and only the marks-removed column is comparable to the card's metric.
- **No degraded-print sweep.** §7.5 is one blur/grain probe, not a quality curve; int8's real cost on
  camera images is unknown.
- **Single host CPU**, no CUDA/NNAPI/XNNPACK, no phone timings, no thermal/battery behaviour, no
  Android memory-pressure behaviour. The page times are not a device benchmark.
- **Single-column pages only.** The multi-column/verse/table reading-order rules are implemented in
  the port script and were exercised implicitly (no gutter fired), but no multi-column page was
  measured; complex layouts remain the model's documented weak point (README:176-177,236).
- **Detector slice tolerance.** Component labelling and max-filter ties can shift box edges by a few
  pixels across implementations; API 36/ORT-Java may differ from OpenCV here. Tests must allow ±2 px
  on boxes while requiring exact page text on the fixture.
- **Not tested at all:** PDF rendering, camera capture, pre-processing filters the app may add,
  multi-page batches, tuning (e.g. det at 768 px), confidence thresholds in UI, and fine-tuning.
  Those are port/feature tasks, not host experiment tasks.
- Timings were taken on a shared laptop; variance across repeats in `out/results.json` is real. Do
  not quote a single run as a benchmark.

## 13. Recommendation for Sirrak

1. **Port the fp32 pair first** (`det.onnx` + `rec.onnx`, 7.5 MB) and validate against the fixtures.
   It is exact and faster than int8 here.
2. **Offer int8 only as a size reduction** (1.9 MB) behind a feature flag, and only after testing on
   real document photos; on our degraded probe it lost `ض` in `واضحة` and cost 0.30 CER points on one
   page. The model card also warns int8 adds up to 0.5 points (README:145).
3. **Keep the reference pipeline as the oracle.** The host script is validated identical to the
   package; regenerate fixtures from it whenever the Kotlin preprocessing is in doubt.
4. **Attribution/licensing:** include the model repo, "code MIT / weights CC BY-SA 4.0", author
   `ahmadsy` and a link in the app's model/licence screen and `NOTICE`; if Sirrak ever shares
   derived weights, they must be CC BY-SA. Recognised text stays the user's (README:241-247).
5. **Implementation order:** (a) detector pre/post + rows, checked with `det_logits_slice.json` and
   `expected_boxes_rows`; (b) charset table + CTC + reverse + bidi, checked with `rec_logits_slice.json`;
   (c) end-to-end page text on all three fixtures; (d) app integration on the document/OCR screen.
   Only after (c) should anyone claim "the OCR port is done".
6. **Do not implement the nearest-assign detector path** or verse/table rules for the first version;
   they are non-default experiments in the reference. Keep them as future seams.
7. **Measure on a real device before UX decisions.** Page time on this host (0.54–0.66 s fp32) is a
   lower bound; Android CPU/ORT-Java overhead and camera pre-processing add to it. The Lab OCR path
   already exists (`engine:ocr`, Tesseract4Android 4.9.0; app version 2.2.9 at the time of writing),
   so benchmark the port against that flow rather than against host numbers.

## 14. Files and repo impact

Created (only these; no existing file edited, no build, no emulator, no commits):

| Path | Bytes | Purpose |
|---|---:|---|
| `tools/ocr-nano/experiment.py` | 51,776 B | reproducible experiment + contract capture |
| `tools/ocr-nano/out/results.json` | ~51 KB | all runs, CER, timings, model IO, int8 delta |
| `tools/ocr-nano/out/reference_check.json` | ~15 KB | reference-package text equality |
| `tools/ocr-nano/out/download_manifest.json` | ~6 KB | hashes/sizes of everything downloaded |
| `tools/ocr-nano/fixtures/` (6 files) | 137,362 B | golden pages, GT, detector/recogniser slices |
| `docs/82-ocr-nano-host-experiment.md` | this file | report |

No other path was touched by this task; unrelated modified/untracked files in the working tree belong
to parallel tasks. Downloads remain under `build/tmp/ocr-nano/` (git-ignored, not committed). The reference package
lives there only so `--compare-reference` and `--fixtures` can run; the main experiment needs only the
weights and `vocab.json`.

## 15. Android follow-up (2.3.0): fp32 is the shipped pair

The Kotlin port in `:engine:ocr` was measured on the API 36 emulator (sirrak36, x86_64, debug APK,
ONNX Runtime 1.28.2 through the sherpa-onnx AAR plus the project's JNI bridge) on the same shared
fixture, `app/src/androidTest/assets/tess/msa_clean.png` (2480×3508, 20 reference lines). Both
weight pairs went through the same `NanoOcrEngine`; the run used the app-private files directory and
`NanoOcrDeviceTest`.

| Variant | Package bytes | Lines | Raw CER | Marks-removed CER | Page time |
|---|---:|---:|---:|---:|---:|
| int8 (`det.int8.onnx` + `rec.int8.onnx` + `vocab.json`) | 1,929,139 | 20/20 | 0.49 % | 0.25 % | 8.21 s |
| fp32 (`det.onnx` + `rec.onnx` + `vocab.json`) | 7,464,151 | 20/20 | 0.49 % | 0.37 % | 3.36 s (2.86 s best) |

The raw CER is identical; the one-mark difference in the marks-removed figure is a single mark in a
line, not a robustness gap, and both are far inside the port's assertion ceilings (raw < 3 %,
marks-removed < 2 %). The meaningful difference is time: int8 was **2.4× slower** on this emulator
(8.21 s against 3.36 s), the same direction the host measured. So 2.3.0 ships the fp32 pair and the
installer advertises a 7,464,151-byte download. The int8 files remain the smaller choice if download
size ever matters more than page time; they use the same file names in the same loader and can be
swapped by publishing them under the same contract. The package is deliberately not committed (the
weights are CC BY-SA-4.0 and belong on Hugging Face); docs/84 records the push procedure and the
device evidence.

## Appendix — extended result data

- Full per-page recognised text, per-line texts and confidences, all 7 timings per run and the
  line-diff ops: `tools/ocr-nano/out/results.json` (keys `runs`, `int8_delta`,
  `int8_vs_fp32_text`, `reference_check`).
- Reference equality proof: `tools/ocr-nano/out/reference_check.json` (`all_equal: true`).
- Model IO dump (names/shapes/dtypes/opset/producer): `results.json` → `model_io`.
- Fixture decoding: `det_logits_slice.json` and `rec_logits_slice.json` include `note` fields that
  state exactly what the numbers are and how to regenerate them.
