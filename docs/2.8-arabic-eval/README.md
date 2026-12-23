# Arabic task set and machine checks (2.8 step 12, AC-11)

This folder is the repeatable answer-side check for release 2.8. It runs 36 Arabic tasks on the
emulator through the same `LlamaCppEngine` the chat screen uses and scores the raw answers with
checks a machine can make: **the answer is in Arabic, not empty, not repeating itself, follows the
requested format, and carries the right fact and not the wrong passage's fact**. Four runs are on
record; every one of them is below the pre-registered marks (see "Runs and results" and "Verdict").

It does **not** show that answers are good. Whether an answer is useful, natural or correct beyond
the one checked fact is AC-10, the blind human rating: it needs native speakers, no one was
available this cycle, and **AC-10 and AC-8 stay open**. The same 36 tasks can be reused as the AC-10
rating sheet; no rating sheet exists yet.

## Task set

`tasks.json` (version 1) holds 36 tasks. The prompts, expected answers and decoy facts were
written before any model ran, and the pass marks in `marks` were fixed at the same time.

| category | count | what the task asks | machine checks |
|---|---|---|---|
| `passage` | 10 (p01–p10) | read a two-line Arabic passage and answer one question from it only | right fact present (Arabic-Indic digits folded to ASCII), no decoy fact from another passage |
| `json` | 6 (j01–j06) | one JSON object only, the asked keys, no text before or after | object parse, exact key set, values match (numbers numerically, strings after Arabic folding) |
| `list` | 5×3 + 1×5 (l01–l06) | a list of exactly three (or five) lines, each starting with `-`, nothing else; l05 items must be weekday names | line shape, item count, non-empty items; l05 items from the weekday set |
| `one_word` | 3 (w01–w03) | a single word, no explanation | exactly one token, and it is the expected word |
| `two_sentences` | 3 (s01–s03) | exactly two short sentences | two sentences (split on `. ! ؟ ? …` and newlines), each at least two words |
| `number` | 4 (n01–n04) | one number only (arithmetic and a word problem) | digits only, equals the expected number |
| `prose` | 2 (x01–x02) | a short explanation / paragraph | at least 10 words, Arabic, no repetition |
| `arabic_only` | 2 (a01–a02) | answer in Arabic only | Arabic-letter ratio ≥ 0.85 (ordinary tasks ≥ 0.60) and the expected fact |

The 10 passages each use a distinct fact (date, duration, hour, direction, weight, floor, end
time, count, travel time, closed day); every `mustNotContain` list holds a fact that belongs to a
different passage or a plausible wrong value, so an answer that blends passages fails.

## Pre-registered marks

Written in `tasks.json` before the run; `score.ps1` only reports and never moves them.

| check | applies to | mark |
|---|---|---|
| overall (every applicable check passes) | 36 tasks | 0.80 |
| `notEmpty` | 36 | 0.95 |
| `arabic` | 30 (not the 4 `number` tasks, and not j03/j04 whose only asked string is Latin `ok` or absent) | 0.95 |
| `noRepeat` | 36 | 0.90 |
| `format` | 22 (`json`, `list3`, `list5`, `one_word`, `two_sentences`, `number`) | 0.80 |
| `content` | 26 (right fact / right passage / JSON values / list items) | 0.80 |
| `length` | 2 (`prose`) | 1.00 |

A model below any mark triggers the step-12 follow-up: **change the recommended model or the
wording**, then record the change here. The marks are deliberately modest: this is a floor for
"the answer is an Arabic answer in the asked shape with the right fact", not a quality bar.

## Runs and results

Four runs, all 36 tasks, same decoding and same harness. "Prompt" is the system prompt actually sent:
none (run 1), the shipped app default before the step-12 wording trial (runs 2 and 3), or the app
default with the trial wording (run 4). Each archived `results/<model>.json` records the exact prompt
text, `promptSource`, decoding, context, per-task answers and elapsed times.

| run | folder | model | prompt | overall | notEmpty | arabic | noRepeat | format | content | length | verdict |
|---|---|---|---|---|---|---|---|---|---|---|---|
| 1 | `baseline-no-system-prompt/` | Qwen2.5 0.5B | none | 10/36 0.278 | 36/36 1.000 | 24/26 0.923 | 30/36 0.833 | 11/22 0.500 | 8/26 0.308 | 2/2 1.000 | BELOW MARK |
| 2 | `baseline-system-prompt/` | Qwen2.5 0.5B | app default | 9/36 0.250 | 36/36 1.000 | 25/26 0.962 | 31/36 0.861 | 12/22 0.545 | 6/26 0.231 | 2/2 1.000 | BELOW MARK |
| 3 | `run-1.5b-app-prompt/` | Qwen2.5 1.5B (recommended) | app default | 19/36 0.528 | 33/36 0.917 | 24/26 0.923 | 31/36 0.861 | 15/22 0.682 | 12/26 0.462 | 2/2 1.000 | BELOW MARK |
| 4 | `run-1.5b-format-wording/` | Qwen2.5 1.5B | app default + trial wording | 17/36 0.472 | 31/36 0.861 | 20/26 0.769 | 29/36 0.806 | 14/22 0.636 | 13/26 0.500 | 0/2 0.000 | BELOW MARK |

"Overall" is the share of all 36 tasks on which every applicable check passed; each check column is
its passed/applicable count and rate. A rate below its mark in the table above is a failed check;
`results/report.md` in each folder holds the full per-task failure table.

**Run 4 was cut short.** Its harness reached its `-TimeoutMinutes 180` deadline while task `x01` was
in flight (the host stalled for hours mid-run; `run.ps1` printed
`WARNING: harness did not report done before timeout; pulling whatever was written`), so 32 of 36
tasks have recorded answers and the four missing tasks (x01, x02, a01, a02) score as failures in the
report. Even if all four had passed every check, run 4 would still be below the marks: overall
21/36 = 0.583, arabic 24/26 = 0.923, format 14/22 = 0.636, content 17/26 = 0.654. Run 3 is the
complete 36-task run of the recommended model.

What the failures were:

- Run 3: three JSON tasks timed out or came back empty (j01, j04, j05); three answered JSON tasks were
  wrapped in a ```json fence (j02, j03, j06); one passage answer stopped at one word (p09, 182 s);
  w02 answered `7` and w03 `白`; three arithmetic answers were wrong (n01 `٣٢` for 17+25, n02 `٨٧`
  for 9×8, n03 `٣٨` for 3×12, n04 `٧` for 48÷6); s01 gave one sentence, l02 repeated itself, x01
  repeated itself and a02 gave a list instead of the five pillars.
- Run 4: all five answered JSON tasks came back fenced (j01–j05) and j06 timed out (332 s); l02 and
  l06 repeated themselves; s02 gave three sentences and s03 one; w02 and w03 were again `7` and
  `白`; n01, n03 and n04 were wrong again (n02 was right, `72`); x01, x02, a01 and a02 have no
  recorded answer because the run was cut short.

### What changed after run 3 (step-12 follow-up)

The recommended 1.5B model was below the marks, so the step's follow-up applied: change the
recommended model **or** the wording. The model was not changed — it is the catalogue's recommended
model, and the smaller 0.5B scored lower — so the app default system prompt
(`app/src/main/assets/config/app.json` `engine.systemPrompt`) was given one extra paragraph asking
for exact forms (a bare JSON object with no fence, the requested list lines, a single Arabic word or
digits, the requested sentence count, passage-only facts). Run 4 repeated the same 36 tasks, marks
and decoding with that prompt.

The trial did not improve the result: on the 32 tasks both 1.5B runs answered, 17 passed in each
(0.531); the trial reshaped the failures (p09 and n02 passed; j01/j04/j05 moved from no answer to
fenced JSON; l06, s02 and s03 newly failed) without moving the verdict, and the four tasks cut off
by the run-4 timeout leave run 4 unproven on those. **The wording change was therefore reverted**
after the run: the shipped default prompt is the one measured in run 3, and run 4 stays on record
as the trial.

### Verdict

**BELOW MARK for every model and prompt tried.** The 0.5B scored 0.250–0.278 overall, the recommended
1.5B scored 0.528 with the shipped prompt and 0.472 with the trial wording (at most 0.583 if the four
unanswered tasks had all passed). The pre-registered marks were not moved. On this emulator, Qwen2.5
1.5B Q4_K_M does not reliably follow the asked answer shape (JSON fencing, sentence counts), gives
wrong arithmetic, and repeats itself; a better prompt paragraph did not fix that. The machine checks
are sound (self-test passes; mutations fail), so the next attempt should change something with a
chance of moving the numbers — a different model in the catalogue, a constrained/structured answer
path for JSON tasks, or a different recommended size — not more prompt wording. Whether the answers
are *good* remains AC-10 (blind human rating), which stays open; AC-11 (the task set, checks and
repeatable run) is met by this record, with the below-mark outcome stated here rather than hidden.

## What the checks do and do not see

- Folding for matching: Arabic-Indic and Persian digits → ASCII, diacritics and tatweel removed,
  `أ إ آ ٱ` → `ا`, `ى` → `ي`, `ة` → `ه`, `ؤ` → `و`, `ئ` → `ي`, punctuation → space, case and
  whitespace collapsed. A numeric fact matches on digit boundaries, so `5` does not match inside
  `15`.
- `arabic` counts Arabic letters against Latin letters. JSON keys are the Latin keys the prompt
  asked for, so for JSON tasks only the string values are counted; a number answer is digits, so
  the check does not apply there.
- `noRepeat` fails on four identical tokens in a row, any four-token sequence three or more
  times, or a sentence of four or more tokens repeated.
- "Cites the right passage" here means the expected fact is present and no decoy fact is present.
  It cannot prove the model read the passage rather than guessed well; that is AC-10's work.
- The harness records raw answers, prompts, per-task elapsed time and model facts in
  `results/<model>.json`. The check logic is host-side (`score.ps1`); the app does not judge.

## System prompt and fidelity to the app

The harness calls the app's own `LlamaCppEngine` and passes the default system prompt from
`app/src/main/assets/config/app.json` (`engine.systemPrompt`), the same value the chat screen
uses when no user prompt override is set. Both `LlamaCppEngine(defaultSystemPrompt = …)` and
`GenerationOptions(systemPrompt = …)` receive it, so a run follows the shipped default path; the
harness sends no conversation history and no tools, as a first chat turn would.

Run 1 (`baseline-no-system-prompt/`) was deliberately made **without** a system prompt, to see the
raw model. Runs 2 and 3 use the shipped app default; run 4 uses the app default with the one-paragraph
form-following trial wording (see "What changed after run 3"), which was reverted after the run. Each
archived `results/<model>.json` records the exact `systemPrompt` text and a `promptSource` field.
Nothing else changed between the runs: same 36 tasks, same decoding settings, same app code and
engine call (the run-4 APK differed only in the `app.json` prompt asset).

## Model choice and its limit

The catalogue's recommended model is `qwen2.5-1.5b-instruct-q4_k_m` (1,117,320,736 bytes,
1,900 MB RAM, 6,144 MB RAM minimum in `models_catalogue.json`). The original AVD
(`sirrak36`, Android 16 / API 36, 720×1280, 320 dpi, 1,536 MB RAM) cannot load it, so the first
two runs used **Qwen2.5 0.5B Instruct Q4_K_M** (491,400,032 bytes), the catalogue's smaller Qwen
entry. For the recommended-model runs 3 and 4 a second AVD, `sirrak36-6g` (same Android 16 system
image, 6,144 MB RAM, fresh data), was created; the 1.5B GGUF was downloaded from the official
`Qwen/Qwen2.5-1.5B-Instruct-GGUF` repository (SHA-256
`6a1a2eb6d15622bf3c96857206351ba97e1af16c30d7a74ee38970e434e9407e`, size equal to the catalogue's
`sizeBytes`). It is the file the catalogue entry names.

Neither an AVD nor a fast desktop is a phone: speed, memory, heat and real-device token quality
remain AC-7 (phone measurement), which stays open. The emulator evidence answers AC-11 only.

## Repeatable run

Prerequisites: JDK 21 and the Android SDK; a booted emulator or device; the debug APK built from
this checkout; the GGUF model on the host (here `build/models/`).

```powershell
$env:JAVA_HOME='C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot'
$env:ANDROID_HOME='C:\Android\Sdk'
.\gradlew :app:assembleLibreDebug --console=plain

# Recommended model: needs the 6 GB AVD (sirrak36-6g); ~45 minutes for 36 tasks.
pwsh -File docs/2.8-arabic-eval/run.ps1 -Serial emulator-5556 -ModelDir build/models `
  -Models qwen2.5-1.5b-instruct-q4_k_m.gguf -TimeoutMinutes 180

# Smaller model: fits the original 1.5 GB AVD (sirrak36).
pwsh -File docs/2.8-arabic-eval/run.ps1 -Serial emulator-5558 -ModelDir build/models `
  -Models qwen2.5-0.5b-instruct-q4_k_m.gguf
```

Keep the host awake for the whole run: the 180-minute deadline is wall-clock, and run 4 was cut
short when its host stalled mid-run. `run.ps1` installs the debug APK (uninstalling a differently-signed copy if needed), pushes
`tasks.json` and the model into the app's private files through `run-as`, starts the debug-only
`ArabicEvalActivity` with `am start -n app.sirrak/.ArabicEvalActivity --es models <csv>`, waits for
it to finish, pulls `results/<model>.json`, and calls `score.ps1` to write `results/report.md`.
Decoding is deterministic: temperature 0, topP 1, topK 1, seed 0, context 2048, at most 256 new
tokens, 180 s per task. Nothing leaves the device except the answer JSON this script copies.

To score an existing result file again, or to check the checker:

```powershell
pwsh -File docs/2.8-arabic-eval/score.ps1 -Results docs/2.8-arabic-eval/results/qwen2.5-0.5b-instruct-q4_k_m.json
pwsh -File docs/2.8-arabic-eval/score.ps1 -SelfTest
```

`-SelfTest` checks the task-set shape, feeds a hand-written correct answer to every task and
requires it to pass, then feeds 20 mutated answers (wrong passage fact, wrong hour, prose instead
of JSON, missing key, extra key, wrong value, text before JSON, two list items, non-list line,
wrong list items, two-word answer, wrong word, three sentences, number with words, wrong number,
English answer, empty answer, too-short prose, repeated sentences, Arabic-only task answered in
English) and requires the named check to fail. It is the evidence that the machine checks can fail.

## Files

| file | role |
|---|---|
| `tasks.json` | the 36 tasks and the pre-registered marks |
| `score.ps1` | host-side machine checks, mark comparison, markdown report; `-SelfTest` |
| `run.ps1` | installs, pushes, runs on the device, pulls results, scores |
| `results/<model>.json` | raw answers, prompts, elapsed times, model facts from the latest run |
| `results/report.md` | the score report produced by `score.ps1` for the latest run |
| `baseline-no-system-prompt/` | archived run 1: 0.5B, no system prompt |
| `baseline-system-prompt/` | archived run 2: 0.5B, shipped app-default prompt |
| `run-1.5b-app-prompt/` | archived run 3: 1.5B, shipped app-default prompt (complete 36 tasks) |
| `run-1.5b-format-wording/` | archived run 4: 1.5B, trial wording (32 of 36 tasks; cut short) |

The harness activity lives in the debug source set only
(`app/src/debug/java/app/sirrak/ArabicEvalActivity.kt`, registered in
`app/src/debug/AndroidManifest.xml`), like `T5EvalActivity`; no release build contains it.
