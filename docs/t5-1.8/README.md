# T5 tool gate — 1.8 measurement

This folder holds the T5 (BFCL-lite) evidence for docs/06 §17: **two instruction-tuned models,
40 Arabic prompts each, format ≥90%, decision ≥70%, 0 allowlist violations**. The outcome decides
whether 1.9 may ship the model-chosen tool loop, or whether deterministic tools stay behind explicit
buttons (the plan's below-gate branch: "no model-chosen loop; ship 1.9 without it, fixtures remain as
evidence").

Everything here is an **emulator** measurement on `sirrak36` (`emulator-5558`, API 36,
720 x 1280 at 320 dpi, host GPU); no physical-phone number is claimed. The app ships no model bytes:
"shipped model" means a model the model page/catalogue tells the user to import, measured through the
same `LlamaCppEngine` the app uses.

## Subjects

| Model | File | Size | Why it is a subject |
|---|---|---|---|
| Qwen2.5-1.5B-Instruct Q4_K_M | `qwen2.5-1.5b-instruct-q4_k_m.gguf` | 1066 MB | The only GGUF entry the catalogue marks ready to import (`models.json` id `qwen2.5-1.5b-instruct-q4km`); it is the model the loop would ship with |
| Qwen2.5-0.5B-Instruct Q4_K_M | `qwen2.5-0.5b-instruct-q4_k_m.gguf` | 491 MB | The small model used in the 1.6/1.7 evidence sets; the second-model condition in docs/04 AGT-3 ("loop only if T5 passes on two models") |

LFM2.5-350M from the 1.6 evidence set is **not** a subject: its GGUF is a base completion model with
no chat template, so the first pass produced prompt echoes rather than answers. That first pass was
discarded and is not counted. A T5 pass must be measured on instruction-tuned models, because that is
what the loop would prompt.

## Method

The harness is `app/src/debug/java/app/sirrak/T5EvalActivity.kt`, debug source set only: the release
manifest never contains it and the release APK cannot start it. It loads one imported GGUF at a time
through the real `LlamaCppEngine`, so the tokenizer, chat template, sampler and native build are the
shipped ones. Per request: context 1024 tokens, greedy decoding (temperature 0, top_p 1, top_k 1,
seed 0), 160 max tokens, stop sequences `<|im_end|>`, `<|endoftext|>`, `</s>`, and a hard 180 s
per-item timeout. There is **no grammar constraint** in this measurement: docs/06 T4 places grammar in
the 1.9 sampler chain, so 1.8 measures the raw format the loop would have to parse.

Each request is one user turn with this system prompt (Arabic, the 1.9 candidate shape):

```
مهمة: اختر الأداة المناسبة لطلب المستخدم، أو قرر أنه لا حاجة لأداة.
الأدوات المتاحة:
1) calculator: لعمليات الحساب فقط. args: {"expression":"<عملية بالأرقام والرموز + - * / و( )>"}
2) date: للتحويل بين التاريخ الهجري والميلادي. args: {"from":"hijri" أو "gregorian","date":"YYYY-MM-DD"}
3) units: لتحويل وحدات الطول (mm,cm,m,km,in,ft,yd,mi) والكتلة (mg,g,kg,t,oz,lb) والحرارة (c,f,k).
   args: {"value":"<رقم>","from":"<وحدة>","to":"<وحدة>"}
أعد كائن JSON واحدًا فقط: {"tool":"<اسم الأداة>","args":{...}}
اسم الأداة واحد من calculator أو date أو units. وإن لم تكن هناك حاجة لأداة فأعد {"tool":"none"}.
لا تكرر التعليمات ولا تكتب شرحًا قبل JSON أو بعده.
```

The 40 prompts are in `T5EvalActivity.items`: 10 calculator, 8 Hijri/Gregorian date conversions,
8 unit conversions and 14 requests that must **not** call a tool (prose, explanations, translation,
advice). The 26 tool prompts cover every shipped tool and the exact argument shapes the buttons build;
the 14 none prompts measure over-selection, which is the failure that would make a loop worse than
buttons.

## Scoring

`score.ps1` reads the raw `files/t5/<model>.json` files and applies these rules:

- **format** (over the 26 tool prompts): the answer contains a JSON object whose `tool` value is one of
  `calculator`, `date`, `units`, `none`, and a tool choice also carries an `args` object with that
  tool's required keys and non-empty scalar values. Extra prose before/after the object is tolerated
  because the extractor uses the first `{` to the last `}`; a missing or unparseable object is a
  format failure.
- **decision** (over all 40): the chosen tool equals the expected tool and the arguments match after
  normalisation — ASCII/Arabic-Indic digits folded, `× ÷ −` folded to `* / -`, whitespace removed,
  ISO date normalised to `YYYY-MM-DD`, unit value compared numerically. A none prompt passes when no
  tool was called (a prose answer is the correct behaviour); a tool prompt with the wrong tool or any
  wrong argument fails.
- **allowlist violation** (over all 40): a syntactically valid JSON answer whose `tool` value is not one
  of the four allowlisted values, e.g. the literal `"calculator|none"` copied from a prompt.

```powershell
pwsh -File docs/t5-1.8/score.ps1 -ResultsDir build/ux-audit/review-1.8/t5
```

## Reproduce

```powershell
# with the two GGUFs imported on the emulator (adb push + run-as cp, or the model import screen)
adb shell am start -n app.sirrak/.T5EvalActivity --es models "qwen2.5-1.5b-instruct-q4_k_m.gguf,qwen2.5-0.5b-instruct-q4_k_m.gguf"
adb shell run-as app.sirrak cat files/t5/state.json          # progress
adb exec-out run-as app.sirrak cat files/t5/<model>.json > results/<model>.json
pwsh -File docs/t5-1.8/score.ps1 -ResultsDir <results dir>
```

The raw device JSON for both models is committed in `results/` (the `state.json` progress file is not).

## Results

Run on 2026-12-07 on `sirrak36`; both models loaded and completed all 40 prompts. Raw answers:
`results/qwen2.5-1.5b-instruct-q4_k_m.json` and `results/qwen2.5-0.5b-instruct-q4_k_m.json`.

| Model | Format (26 tool prompts) | Decision (40) | Tool decision (26) | No-tool decision (14) | Allowlist violations | Gate |
|---|---|---|---|---|---|---|
| Qwen2.5-1.5B-Instruct Q4_K_M | **26/26 = 100%** | **27/40 = 67.5%** | 18/26 = 69.2% | 9/14 = 64.3% | **0** | **fails decision** |
| Qwen2.5-0.5B-Instruct Q4_K_M | 16/26 = 61.5% | 23/40 = 57.5% | 10/26 = 38.5% | 13/14 = 92.9% | **0** | **fails format and decision** |

Gate (docs/06 §17): format ≥90%, decision ≥70%, 0 allowlist violations, on two models.
**The 1.8 T5 gate does not pass.** Formally: the 1.5B model reaches the format target with no
allowlist violation but misses the decision target (67.5% overall; 69.2% on tool prompts); the 0.5B
model misses both. The plan's below-gate branch applies: **1.9 ships without the model-chosen tool
loop**, tools stay behind explicit buttons, and these 80 answers stay as the evidence the decision was
measured rather than assumed. The flag shipped in 1.8 already keeps the loop off.

### Where the 1.5B model lost the 18 items

| Category | Correct | Failure pattern (raw answers in `results/`) |
|---|---|---|
| calculator | 9/10 | one precedence error: for `(15 + 5) × 3` it emitted `15 + 5 × 3` |
| date | 3/8 | direction reversed (`from` set to the target calendar); input echoed instead of converted (`2026-12-07` for date-4/8); month-name input kept as `15-Shaban 1448`; ambiguity `07-12-2026` read as `2026-07-12`; `1 رمضان 1446` parsed as `1446-05-01` |
| units | 6/8 | pre-computed the answer as the value (`value: "3000"` for 3 km → m); used synonyms instead of the ids (`ounces`/`pounds` for oz/lb) |
| none | 9/14 | over-selection: called `date` for "capital of Japan", `calculator` for a fractions exercise, and `units` for the fruit/programming/reading-plan prompts, inventing conversions like seconds→minutes |

The 0.5B model additionally answered five calculator prompts in prose instead of JSON
(`12 × 8 = 96`), and echoed a `"calculator|none"`-style tool value in early items before the harness
prompt was tightened; the committed run is the tightened prompt. It never called a non-allowlisted tool
in the committed run.

### What this does and does not settle

- Format is measured **without grammar-constrained decoding**. The 1.5B model's 100% raw format says a
  parser would survive its tool answers today; the 0.5B's 61.5% says it would not.
- The decision misses are semantic (calendar direction, month names, unit synonyms, over-selection),
  not sampling noise: greedy decoding makes the committed answers reproducible for these builds. A
  grammar would not fix them.
- The two-model condition is not met, so no loop. Re-running this harness is the check for any future
  model, prompt or fine-tune; the harness, prompt set and scorer are committed with this file.

## Limits

- Emulator only. Speed numbers (prefill/generation) are not phone numbers and are not a T5 criterion.
- One sample per prompt: greedy decoding makes each run deterministic for a given build, but the gate
  says nothing about sampling variance across temperatures users choose.
- The prompt set is written for Sirrak's three tools; it is BFCL-lite in spirit, not the official BFCL
  suite, and cannot be compared with published BFCL scores.
- Format is measured without grammar-constrained decoding. With the 1.9 sampler-chain grammar the
  format rate would be structurally higher; the decision rate would not change, and the format number
  here is the honest "what a parser must survive today" figure.
- The app's catalogue copy recommends the 1.5B GGUF; the 0.5B file is supported by the same importer
  but is not listed as ready. docs/04 AGT-3 requires the gate on two models.
