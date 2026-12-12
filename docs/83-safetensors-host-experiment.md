# 83 — Safetensors foundation: host inventory of the Arabic checkpoints and a Kotlin reader

Status: **research only, not shipped** (2026-12-12, task-55). This record inventories the
safetensors checkpoints this project already points at, compares the 28M char-chat source against
the GGUF files the app actually runs, and adds a pure-JVM reader under `core/models`. It does not
add a production inference path, does not change the model catalogue, and commits no weights.

Owner: copy-claims-auditor (research teammate). Artefacts: `tools/safetensors/inspect.py`,
`tools/safetensors/compare_hourglass.py`, the two `Safetensors*.kt` files under `core/models`, and
this record. Weights stay in `build/tmp/safetensors/` and are **not** committed.

The constraint for this task was new files only: the reader, its test, `tools/safetensors/` and this
record. As a consequence `docs/README.md` was not edited and this document has no index row yet;
the Lead can add one.

## 1. What was asked, and what "done" means here

The repository's format decision is already recorded: the app loads GGUF through llama.cpp and does
not load safetensors (**[docs/29](29-small-models-council.md)** §5). The useful question is therefore
not "can the phone load safetensors" but:

1. Can the host read these checkpoints without PyTorch, and what exactly is in them?
2. Is the 28M char-chat safetensors the same model as the shipped `-f16`, `-q8_0` and
   `-q8_0-guard` GGUFs, tensor for tensor?
3. Can `core/models` parse the format safely enough that a future task can convert or inspect a
   local file without trusting a header?

This record answers those three and stops. A full inference engine in Kotlin, a tokenizer, and a
device path are explicitly out of scope.

## 2. Environment and sources

Host work ran on Windows with Python 3.13, `numpy 2.2.5`, `safetensors 0.5.3` and
`huggingface_hub 0.30.2`. The Kotlin tests ran with the repository's Gradle wrapper, JDK 21,
Android Gradle Plugin 8.8.0 and Kotlin 2.0.21.

All files were downloaded into `build/tmp/safetensors/` (a build directory, not committed) with
`huggingface_hub` from the founder-owned repositories:

| Repository | Licence on the card | What was taken |
|---|---|---|
| `ahmadsy/arabic-char-chat-28m` | Apache-2.0 | `model.safetensors`, config, vocab, verify, guard files and three GGUFs |
| `ahmadsy/tashkeel-nano-1p1m` | other: research-only, mixed upstream | `model.safetensors`, config, tokenizer, licence |
| `ahmadsy/tashkeel-nano-4p5m` | other: research-only, mixed upstream | `model.safetensors`, config, licence |
| `ahmadsy/arabic-ocr-nano` | code MIT; weights CC BY-SA 4.0 | `det.safetensors`, `rec.safetensors`, vocab, model code |

The tashkeel licences are the reason this record treats those checkpoints as research only: the
model card says the training data mixes corpora with heterogeneous upstream terms and explicitly
says **not for commercial use**. The OCR card is the opposite for weights (CC BY-SA 4.0) but its
`NOTICE.md` records Tashkeela (GPL-2) as training *text*; no corpus text is distributed with the
weights. These are the publishers' statements, not a legal review.

## 3. Reproduction

Download (this is the only network step; it writes under `build/tmp/` and can be deleted at any
time):

~~~python
from huggingface_hub import snapshot_download

snapshot_download("ahmadsy/arabic-char-chat-28m",
                  local_dir="build/tmp/safetensors/arabic-char-chat-28m")
snapshot_download("ahmadsy/tashkeel-nano-1p1m",
                  local_dir="build/tmp/safetensors/tashkeel-nano-1p1m")
snapshot_download("ahmadsy/tashkeel-nano-4p5m",
                  local_dir="build/tmp/safetensors/tashkeel-nano-4p5m")
snapshot_download("ahmadsy/arabic-ocr-nano",
                  local_dir="build/tmp/safetensors/arabic-ocr-nano")
~~~

Inventory (standard library only; no PyTorch, no numpy):

~~~powershell
python tools/safetensors/inspect.py build/tmp/safetensors --sha256 --json build/tmp/safetensors/inventory.json
~~~

Char-chat mapping and value comparison (needs `numpy` and `safetensors`):

~~~powershell
python tools/safetensors/compare_hourglass.py build/tmp/safetensors/arabic-char-chat-28m
~~~

Kotlin reader tests:

~~~powershell
& .\gradlew.bat :core:models:testDebugUnitTest --tests "*SafetensorsFileTest*"
~~~

The task text named `:core:models:testLibreDebugUnitTest`. `core/models` has no flavour: its
build file is a plain Android library with `testDebugUnitTest`, which is the task that ran. The
full JVM suite can include the same test without a filter.

## 4. Artifact inventory

Every safetensors row below was parsed and bounds-checked by `tools/safetensors/inspect.py`; every
GGUF row was parsed by the same tool's GGUF reader (v3, little-endian). Sizes are exact bytes,
digests are SHA-256 of the file as downloaded.

| Kind | File | Bytes | Header bytes | Tensors | Parameters / elements | Dtypes |
|---|---|---|---:|---:|---|---|
| safetensors | char-chat `model.safetensors` | 112,685,344 | 10,904 | 126 | 28,168,608 | F32 × 126 |
| GGUF | char-chat `-f16.gguf` | 56,373,952 | — | 126 | 28,168,608 | F16 × 76, F32 × 50 |
| GGUF | char-chat `-q8_0.gguf` | 29,977,216 | — | 126 | 28,168,608 | Q8_0 × 76, F32 × 50 |
| GGUF | char-chat `-q8_0-guard.gguf` | 35,755,328 | — | 127 | 28,168,608 + guard | Q8_0 × 76, F32 × 50, F16 × 1 |
| safetensors | tashkeel-nano-1p1m `model.safetensors` | 4,347,992 | 14,672 | 165 | 1,083,328 | F32 × 165 |
| safetensors | tashkeel-nano-4p5m `model.safetensors` | 17,962,752 | 10,104 | 111 | 4,488,160 | F32 × 111 |
| safetensors | OCR `det.safetensors` | 3,727,704 | 6,304 | 80 | 930,335 (930,322 F32 + 13 I64) | F32 × 67, I64 × 13 |
| safetensors | OCR `rec.safetensors` | 3,742,960 | 4,136 | 52 | 934,697 (934,690 F32 + 7 I64) | F32 × 45, I64 × 7 |

The parameter counts are element counts of the stored tensors, not a claim about useful weights: the
OCR I64 values are BatchNorm `num_batches_tracked` counters (scalar, 8 bytes each), not learned
parameters. For the char model the count matches the publisher's `verify.json` exactly:
28,168,608. Full per-tensor rows (name, dtype, shape, bytes and data offsets) for all five
safetensors files are in the generated `build/tmp/safetensors/inventory.json`; the command in §3
regenerates it, and it is not committed because it is a build artifact.

| File | SHA-256 |
|---|---|
| char `model.safetensors` | `3c4462b60128381ea5ff1aeac1d31f201d56f9418f18b02eebb9d2e5251a0826` |
| char `-f16.gguf` | `cc1a8020b320b53c220748dbeec274e6f12e02a411f225883a85bb4356a86090` |
| char `-q8_0.gguf` | `dfb1d40e141f6f2a80a96b2f55e9c15757ac64a7fc4420c59d7bd666e5de7f98` |
| char `-q8_0-guard.gguf` | `555ae299714383da157d6f7ccc02e1b5e47989283eeb0ae59273ddb0b5b43c36` |
| tashkeel 1.1M | `7db11bc326774213eb358174c8fed05b3bef115f3773d70a98adb96df457e2cf` |
| tashkeel 4.5M | `d400446f98c63d6aa0474eff284c42e06a021fc8a431b521c15fee6da7d77ae4` |
| OCR det | `9b151844d1b22b16076f8c081d4009c365051e611f0dac0ea636cd083af4aca4` |
| OCR rec | `01f682d4ef0cee7779e0c2b4a5a94b12aa74f59e9fec53b130e0e00e64a5fb52` |

## 5. What each checkpoint contains

### 5.1 arabic-char-chat-28m

126 F32 tensors, 28,168,608 parameters, 112,674,432 data bytes. The architecture is the custom
`hourglass-char` decoder described in **[docs/37](37-arabic-char-chat-28m.md)**: `d_model` 416,
12 blocks split 2 pre / 8 mid / 2 post, 8 attention heads with head dimension 52 (no GQA), FFN
1120 (SwiGLU), vocab 162, context 512, sliding window 256 on pre/post blocks. The tensor names are
PyTorch-style (`pre.0.attn.qkv.weight`, `mid.3.w1.weight`), not GGUF-style.

The largest tensors are `pool.weight` `[416,1664]` (2,768,896 bytes) and each
`mid.{i}.attn.qkv.weight` `[1248,416]` (2,076,672 bytes); the embedding and output heads are
`[162,416]` each. The model alone contains no guard classifier. The guard is either separate
(`guard_rules.json`, `guard_clf/thresholds.json`, `js/guard_meta.json` in the model repo) or
inside the `-q8_0-guard.gguf`, which adds exactly one tensor:
`guard.clf.weight`, F16, `[11,262144]`, 5,767,168 bytes. The other 126 tensors are the same.

The publisher's `verify.json` reports the fp32 reference check at max absolute difference 0.0,
decoder check at `1.1444e-05`, guard checks 5,844/5,844 matched, and the two GGUF exports:
f16 KL `3.919e-08` nats/char with top-1 agreement 1.0; q8_0 KL `3.566e-05` with top-1
agreement `0.996633`. Those numbers are the publisher's; this record did not re-run the Python
reference forward pass.

### 5.2 tashkeel-nano 1.1M and 4.5M

Both are F32-only character-level bidirectional Transformer encoders with a 15-class diacritic head
and no model-side tokenizer tensors:

| | 1.1M | 4.5M |
|---|---|---|
| tensors / parameters | 165 / 1,083,328 | 111 / 4,488,160 |
| layers | 18 | 12 |
| hidden / FFN | 64 / 256 | 160 / 640 |
| heads / KV heads / head dim | 8 / 2 / 8 | 8 / 2 / 20 |
| context | 256 | 128 |
| vocab / classes | 171 / 15 | 171 / 15 |
| published DER (CE) | 3.78 | 9.91 |

The 1.1M checkpoint is both smaller and better on the publisher's benchmark, so the 4.5M is
superseded for any future experiment; the 4.5M row is inventoried only because it is the other
published checkpoint. Inference is not a matrix multiply away from the file: it also needs the
deterministic 171-entry character vocabulary (`tokenizer.json`), the 15-label schema, NFC
normalisation before encoding, the centred 256/128 window decoding, and re-insertion of marks and
passthrough characters. None of that is stored in `model.safetensors`.

### 5.3 arabic-ocr-nano det and rec

The detector is a small U-Net-style line detector: 67 F32 tensors plus 13 I64 BatchNorm counters,
930,322 float elements. The recogniser is a CRNN-CTC: convolutional trunk, one bidirectional LSTM,
then a linear CTC head; 45 F32 tensors plus 7 I64 counters, 934,690 float elements. The recogniser
head is `out.weight` `[642,256]`, so the output alphabet is 642 CTC classes (blank plus
characters with diacritic variants). The weights contain no preprocessing, line grouping, CTC
decoding or charset logic: the repository's `detector.py`, `recognizer.py`,
`charset.py` and `pipeline.py` are the reference implementation.

The app's OCR engine today is Tesseract4Android, not this model (**[docs/70](70-lab-2.2.0-step-zero-report.md)**);
task-54 owns the ONNX pipeline experiment. This record only establishes that the source weights
parse and what they contain.

## 6. The 28M safetensors is the same model as the shipped GGUFs

### 6.1 Name mapping

All 126 names map; neither side has a name the other lacks (before the guard tensor). The mapping is
regular:

| safetensors | GGUF / runtime | Count |
|---|---|---:|
| `emb.weight` | `token_embd.weight` | 1 |
| `head.weight` | `output.weight` | 1 |
| `norm.w` | `output_norm.weight` | 1 |
| `pool.weight` | `hg_pool.weight` | 1 |
| `up.weight` | `hg_up.weight` | 1 |
| `null` | `hg_null_chunk` | 1 |
| `{stage}.{i}.attn.qkv.weight` | `{stage}.{i}.attn_qkv.weight` | 12 |
| `{stage}.{i}.attn.o.weight` | `{stage}.{i}.attn_output.weight` | 12 |
| `{stage}.{i}.attn.gate.weight` | `{stage}.{i}.attn_gate.weight` | 12 |
| `{stage}.{i}.attn.qn.w` | `{stage}.{i}.attn_q_norm.weight` | 12 |
| `{stage}.{i}.attn.kn.w` | `{stage}.{i}.attn_k_norm.weight` | 12 |
| `{stage}.{i}.n1.w` | `{stage}.{i}.attn_norm.weight` | 12 |
| `{stage}.{i}.n2.w` | `{stage}.{i}.ffn_norm.weight` | 12 |
| `{stage}.{i}.w1.weight` | `{stage}.{i}.ffn_gate.weight` | 12 |
| `{stage}.{i}.w2.weight` | `{stage}.{i}.ffn_down.weight` | 12 |
| `{stage}.{i}.w3.weight` | `{stage}.{i}.ffn_up.weight` | 12 |

`{stage}` is `pre`, `mid` or `post`; `{i}` is 0–1, 0–7 or 0–1 respectively. The
mapping lives in `tools/safetensors/compare_hourglass.py` as a data table, so it can be audited
without reading tensor values.

### 6.2 Layout: GGUF prints dimensions reversed, the bytes are not transposed

The safetensors shapes are `[out, in]`. GGUF's `ne` field prints `[in, out]` because ggml
describes the fastest-moving dimension first. The comparison loads both as flat row-major arrays and
compares element by element with no transpose; all 126 tensors match. This is the same convention
**[docs/37](37-arabic-char-chat-28m.md)** describes for the Kotlin runtime. An implementation that
transposes because the printed shapes look reversed would be wrong.

### 6.3 Value comparison

`compare_hourglass.py` reports, over all 126 model tensors:

| Check | Result |
|---|---|
| f16 GGUF vs safetensors | 126 compared; **76/76 F16 tensors bit-identical** after rounding to binary16; 50/50 F32 tensors exact; max abs difference vs the fp32 source `9.570e-04`, mean of per-tensor mean abs `6.024e-06`; max excluding `output.weight` `2.230e-04` |
| q8_0 GGUF vs safetensors | 126 compared; max abs `1.1325e-02`, mean of per-tensor mean abs `1.937e-04`; max excluding `output.weight` `2.738e-03` |
| q8_0-guard GGUF, model part | 126 compared; same q8_0 profile; the only extra tensor is `guard.clf.weight` F16 `[11,262144]` |

The f16 row needs one interpretation: the max difference is the error of rounding a 32-bit source
value to 16 bits, not a mismatch between exporter and reader. The bit-level check proves the f16
GGUF stores exactly the nearest binary16 of the safetensors value; the residual `9.57e-04` is
expected half-precision quantisation, concentrated in `output.weight` (the largest residual).
The q8_0 residual is block quantisation, also concentrated in `output.weight`; the publisher's
end-to-end KL is a better quality summary than a max-abs outlier.

What this establishes: the names, shapes and row-major layout are the same tensors, and f16 stores
exactly the nearest binary16 of the source value; q8_0 is the same tensors under block quantisation
with the residuals above. What it does not establish: that a Kotlin safetensors forward pass would
produce the same logits as the GGUF runtime. Only the values were compared; no forward pass was
written in this task.

## 7. The Kotlin reader

New files, both under `core/models`:

- `core/models/src/main/java/app/sirrak/core/models/SafetensorsFile.kt` — parser, tensor
  metadata, F32/F16/BF16 chunk reads, explicit failures.
- `core/models/src/test/java/app/sirrak/core/models/SafetensorsFileTest.kt` — 21 JVM tests
  against synthetic safetensors bytes.

No existing file, module, asset or Gradle file was edited.

### 7.1 API

| Member | What it does |
|---|---|
| `SafetensorsFile.open(Path)` | Opens read-only, reads the 8-byte little-endian header length, parses UTF-8 JSON, validates every tensor and returns the file |
| `headerLength`, `dataOffset`, `fileSize`, `path` | The parsed geometry; `dataOffset == 8 + headerLength` |
| `metadata` | `__metadata__` as `Map<String, String>` (empty when absent) |
| `tensors` / `tensor(name)` | Read-only name → `SafetensorsTensor` view; missing name is `SafetensorsTensorNotFoundException` |
| `SafetensorsTensor` | `name`, `dtype`, `shape: List<Long>`, `dataOffset`, `byteLength`, `elementCount`, `dataEnd` |
| `readFloats(name)` | Whole tensor as `FloatArray` (only when the element count fits an `Int`) |
| `readFloatChunk(name, fromElement, elementCount)` | Positional chunk read; no whole-file copy |
| `readRawBytes(name, fromByte, byteCount)` | Raw stored bytes for every validated dtype, including I64/F64 |
| `close()` | Closes the channel |

`SafetensorsDtype` names all 19 standard ids (F32, F16, BF16, F64, BOOL, U8/I8/U16/I16/I32/I64,
U32/U64, F8_E4M3/E5M2/E8M0, F4, F6_E2M3/E3M2) and records whether a dtype is byte-aligned or packed.
Only F32/F16/BF16 are convertible to floats; integer, F64 and packed tensors can still be described
and read raw.

### 7.2 Validation before a caller sees a tensor

`open` rejects, with a `SafetensorsFormatException` carrying a stable `reason`:

- files shorter than 8 bytes, header lengths below 2 or above `MAX_HEADER_BYTES` (64 MiB), or a
  header that points past end-of-file;
- invalid UTF-8, invalid JSON, or a root that is not a JSON object;
- `__metadata__` that is not an object of strings;
- a tensor that is not an object, a missing/non-string `dtype`, unknown dtype ids, a missing or
  non-integer `shape`, a negative dimension, or overflow while multiplying the shape;
- a missing or malformed `data_offsets` pair, negative offsets, end before start, or a declared
  byte length that differs from `elementCount × dtype size`;
- a span past the data section, a duplicated span, or a span overlapping an earlier one.

The last two checks are deliberately strict. Safetensors requires non-overlapping spans, and a
reader that silently accepts a shared range cannot tell which tensor is correct. A malicious or
truncated file therefore fails at `open`, not at the first read.

### 7.3 I/O and conversion details

Reads use `FileChannel.read(buffer, position)` in a loop, so a short read is retried and a
premature EOF is `truncated_data`, never a short array. F32 is decoded as little-endian floats;
F16 is decoded by integer exponent/mantissa arithmetic (normals, subnormals, infinities, NaN, signed
zero); BF16 is the high half of an IEEE-754 float. The 0.0 and −0.0 cases are tested by raw bits, not
by `==`, because Kotlin float equality treats them as equal.

### 7.4 Tests

Command and result:

~~~text
& .\gradlew.bat :core:models:testDebugUnitTest --tests "*SafetensorsFileTest*"
BUILD SUCCESSFUL
21 tests, 0 failures, 0 errors
~~~

The 21 cases cover: little-endian header length and data offset; metadata; F32 row-major read; scalar
`[]`; F16 and BF16 widening; a mid-tensor F32 slice; a half-precision slice on its two-byte
boundary; raw I64 bytes plus the unsupported-conversion failure; short file; header past EOF; root
not an object; unknown dtype named in the message; shape/byte-length mismatch; negative dimension;
duplicate range; overlapping ranges; span outside the data section; missing tensor; out-of-range
slice; binary16 normals/subnormal/specials; bfloat16 conversion.

The synthetic fixture builder writes the real format (8-byte LE length, UTF-8 JSON header, row-major
data) so these tests exercise the parser, not a mock. A temporary, uncommitted probe also opened the
five real downloaded checkpoints and asserted 126/80/52/165/111 tensors; it passed and was deleted
before this record. That probe is evidence that the parser accepts real headers; the 21 committed
tests are the regression gate.

The same task without the name filter ran the whole `:core:models` suite: **208 tests, 0 failures,
0 errors** (16 test classes, 2026-12-12), so the new test coexists with the module's existing tests.

### 7.5 Honest limits of the reader

- No memory mapping. A caller that reads a 112 MB F32 checkpoint in one `readFloats` call allocates
  112 MB; `readFloatChunk` is the intended path for large tensors.
- No quantised decode beyond dtype bounds checks. F4/F6 packed tensors can be described and read raw,
  not converted to floats; Q8_0/Q4_K/Q6_K are GGUF concepts, not safetensors dtypes, and are not
  handled here.
- No integer/F64 float conversion. `readRawBytes` exposes the bytes; a caller that needs I64 values
  must decode them itself.
- Duplicate JSON object keys are not detected: kotlinx.serialization resolves a repeated name to one
  entry. Duplicate and overlapping byte ranges are detected, which is the safety property that
  matters for data corruption. A duplicate key with the same name and different offsets is a
  theoretical malformed file this parser cannot name.
- A header larger than 64 MiB is refused rather than streamed; real model headers here are 4–15 KiB.
- The reader does not compute a checksum, does not validate the architecture, and does not know that
  a tensor is a weight rather than a counter.

## 8. Readiness by candidate

"Ready" below means the weights can be read and understood on the host; it does not mean the app can
run them.

| Candidate | Weights readable | Runtime path today | What is still missing | Recommendation |
|---|---|---|---|---|
| char-chat 28M | Yes, 126/126 tensors | Production runs `-q8_0-guard.gguf` through the pure-Kotlin `hourglass-char` runtime (**docs/37**) | Nothing for the current path. A safetensors runtime would need 112.7 MB F32 (or on-device quantisation), the guard files, and the hourglass kernels | Keep GGUF as delivery. Use the safetensors file as the source of truth for re-export and value checks, not as a phone format |
| tashkeel 1.1M | Yes, 165 F32 tensors | No production path | Character tokenizer, NFC, centred window decoding, 15-class mark insertion, and an encoder with GQA/RoPE/SwiGLU. The published ONNX export needs int64 `input_ids`; the existing ONNX JNI seam (see below) accepts float32 only | Research only because of the licence. If pursued, extend the ONNX seam for int64 input IDs and use the 4.8 MB fp32 / 1.9 MB int8 ONNX files rather than writing a new Kotlin transformer |
| tashkeel 4.5M | Yes, 111 F32 tensors | No production path | Same as 1.1M, plus larger weights | Do not pursue: the 1.1M is smaller and scores better (3.78 vs 9.91 DER) |
| OCR det/rec | Yes, 80 + 52 tensors | Tesseract4Android handles OCR (**docs/70**); task-54 owns the ONNX experiment | Conv + BatchNorm + LSTM kernels, charset/CTC decode, line grouping, image preprocessing, and an ONNX or Kotlin inference path | Use the safetensors as the source for ONNX conversion or validation; do not build a safetensors conv/LSTM runtime for this task |
| other safetensors LLMs | Reader is generic | The engine still loads GGUF only (**docs/29** §5) | An external conversion to GGUF, or a new runtime and architecture support | No change to the format decision: safetensors remains an external source, not an on-device format |

One repository fact worth recording for the tashkeel row: `engine/ocr` now contains a JNI bridge
(`engine/ocr/src/main/java/app/sirrak/engine/ocr/onnx/OnnxSession.kt` and
`engine/ocr/src/main/cpp/sirrak_onnx.cpp`) that loads the same `libonnxruntime.so` sherpa-onnx
packages. It is exercised by an Android device test, not by a production feature. Its public
`run` accepts one float32 input and returns one float32 output, so it fits an image model but not
the tashkeel ONNX signature (`input_ids` int64 → logits float). **[docs/70](70-lab-2.2.0-step-zero-report.md)**
still describes production OCR as Tesseract with no ONNX binding; the bridge does not change the
shipped OCR engine, but a future ONNX task should reconcile the document.

## 9. Evidence summary

| Check | Result |
|---|---|
| `inspect.py` over 8 artifacts | 0 format errors; every offset in bounds; no overlaps |
| char safetensors tensor count | 126; all F32; 28,168,608 elements; SHA-256 matches the table above |
| safetensors → GGUF name map | 126/126 mapped; no missing names on either side |
| f16 value check | 76/76 F16 bit-identical after binary16 rounding; 50/50 F32 exact |
| q8_0 value check | 126/126 compared; residuals consistent with block quantisation; publisher KL `3.566e-05`, top-1 `0.996633` |
| guard check | 127th tensor `guard.clf.weight` F16 `[11,262144]`; model part unchanged |
| Kotlin unit tests | 21 tests, 0 failures, 0 errors |
| Real-file Kotlin probe (temporary) | 5/5 checkpoints opened with expected tensor counts |
| Device / emulator | **not run**; no Android inference claim in this record |
| Commit | none; only new files, weights under `build/tmp/` only |

## 10. What this does not claim

- It does not claim the app can load safetensors. It cannot, and the format decision in docs/29 is
  unchanged.
- It does not claim a Kotlin inference path, tokenizer, guard or device integration exists.
- It does not claim f16 or q8_0 are lossless: the residuals above are measurements, and the
  publisher's KL/top-1 numbers are quoted, not re-derived.
- It does not claim the tashkeel or OCR checkpoints are shippable. Their licences and the missing
  runtime work are both open; the tashkeel card says research only.
- It does not claim an emulator or phone measurement. Host parsing and JVM tests only.
- It does not claim the downloaded weights are in the repository; `build/tmp/`" is a build
  directory and is not part of the deliverable.

## 11. Files added

| File | Purpose |
|---|---|
| `core/models/src/main/java/app/sirrak/core/models/SafetensorsFile.kt` | Pure-JVM safetensors reader, dtype metadata, chunked F32/F16/BF16 reads, explicit failures |
| `core/models/src/test/java/app/sirrak/core/models/SafetensorsFileTest.kt` | 21 synthetic-format unit tests |
| `tools/safetensors/inspect.py` | Standard-library safetensors/GGUF header inventory and validation; `--sha256`, `--json` |
| `tools/safetensors/compare_hourglass.py` | Name mapping, f16/q8_0 dequantisation and value comparison for the char-chat GGUF pairs |
| `docs/83-safetensors-host-experiment.md` | This record |

No existing file was edited. No commit was made.
