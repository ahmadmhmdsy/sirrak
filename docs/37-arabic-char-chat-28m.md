# 37 — arabic-char-chat-28m in Sirrak (patch record and user guide)

**Status (2026-11-26):** the runtime, the fit gate and this record are committed as `5ff987d`. It is
checked on debug builds on an x86_64 emulator, including an independent re-run on the 1.1.1 tree (§3.1).
It is not in 1.1.0, and it has not been run on a physical arm64 phone or in a minified release build.
Section 8 lists every remaining gap.

[arabic-char-chat-28m](https://huggingface.co/ahmadsy/arabic-char-chat-28m) is a 28.2M-parameter,
**character-level** Arabic (MSA) small-talk model, distilled from `inceptionai/jais-family-590m-chat`. It
is Apache-2.0. It ships with a small guard that deflects off-domain and unsafe messages before the model
sees them. It is a toy-scale chat companion: no facts, no advice, no tools. It is not a general assistant.

Its GGUF uses a custom architecture, `general.architecture = hourglass-char`, and **llama.cpp cannot
load it**. This patch therefore adds a small pure-Kotlin runtime (no JNI, no native code) inside the
existing engine module. It routes such files to that runtime, so everything else in the app works
unchanged: Library, the model page, chat, streaming, stop and stats.

---

## 1. What the patch changes

All paths are relative to the repository root.

| file | change |
|---|---|
| `engine/llamacpp/src/main/java/app/sirrak/engine/llamacpp/hourglass/HourglassGguf.kt` | **new** · minimal GGUF v3 reader (F32, F16, Q8_0) and a cheap `peekArchitecture(file)` that reads only the header |
| `engine/llamacpp/src/main/java/app/sirrak/engine/llamacpp/hourglass/HourglassModel.kt` | **new** · the model. Char vocab (V=162), two-rate hourglass decoder (pre 2 / mid 8 at 1/4 rate / post 2 blocks, d=416, window 256, ctx 512), KV caches, Q8_0 matvec, and `generate()` with temperature, top-p, a 12-gram repeat ban and cfg |
| `engine/llamacpp/src/main/java/app/sirrak/engine/llamacpp/hourglass/CharGuard.kt` | **new** · the guard. Regex rules plus a hashed n-gram classifier, read from the GGUF keys `hourglass-char.guard.rules` and `.guard.meta` and the tensor `guard.clf.weight`. Returns a category and a canned Arabic reply |
| `engine/llamacpp/src/main/java/app/sirrak/engine/llamacpp/hourglass/HourglassChat.kt` | **new** · glues model, guard and decode defaults together; builds the prompt format `س: …\nج:` |
| `engine/llamacpp/src/main/java/app/sirrak/engine/llamacpp/LlamaCppEngine.kt` | **edited, additive only** · `load()` peeks the architecture and, for `hourglass-char`, loads `HourglassChat` instead of a native handle. `generation()`, `previewPrompt()`, `stop()` and `unload()` branch on it. New private `loadHourglass()`, `hourglassGeneration()`, `lastExchange()` and `systemProperty()`. The llama.cpp path is untouched. The 1.1.1 fix pass also changed this file (stop/stat wiring), so its committed form is not hourglass-only |
| `app/src/androidTest/java/app/sirrak/HourglassDeviceTest.kt` | **new** · on-device instrumentation test (§3.1): guard deflection and engine load/stream/stop through `LlamaCppEngine`. Stages the file from `/sdcard/Download/` and is skipped when it is absent, so CI stays green |
| `engine/llamacpp/build.gradle.kts` | **edited** · `implementation(libs.kotlinx.serialization.json)`, which already existed in the version catalogue, because the guard rules ship as JSON strings inside the GGUF; `testImplementation(libs.junit)` |
| `engine/llamacpp/src/test/java/app/sirrak/engine/llamacpp/hourglass/HourglassParityTest.kt` | **new** · JVM parity and speed test against the Python reference (section 3). Skipped when the model files are absent, so CI stays green |
| `core/models/src/main/java/app/sirrak/core/models/ModelFit.kt` | **edited, one entry** · `"hourglass-char"` added to `DEFAULT_ARCHITECTURES`. Without it, the Hugging Face browser and the Library fit gate mark the file "won't run" and disable Download |
| `docs/37-arabic-char-chat-28m.md` | **new** · this file |

**Routing.**

```
LlamaCppEngine.load(model)
  └─ HourglassChat.isHourglass(file)?  (reads general.architecture from the GGUF header only)
       ├─ yes → HourglassChat.load(file) → status Ready; facts.architecture = "hourglass-char"
       └─ no  → existing llama.cpp native load (unchanged)

LlamaCppEngine.generation(prompt, history)
  └─ hourglass loaded?
       ├─ yes → guard.check(prompt)
       │          ├─ hit  → one Delta(canned reply) + Completed (the model is not run)
       │          └─ miss → prompt "س: <last user>\nج: <last reply>\nس: <msg>\nج:"
       │                     → generate() streams one char per Delta → Completed(EngineStats)
       └─ no  → existing llama.cpp path (unchanged)
```

**Decode settings come from the GGUF, not from the app's sliders.** They are the evaluated decode:
temperature 0.8, top-p 0.9, 12-gram ban, at most 200 new chars, and cfg 0.5 against the negative
prompt `س: \nج:`. The slider values were tuned for BPE models and do not transfer to a char model, so the
model page's sampler and template settings have **no effect** on this model. Only the last finished
user/assistant pair is used as context, because the model was trained with at most one turn of history.

**Developer switch.** `adb shell setprop debug.sirrak.hg_cfg 0` turns cfg off. Any float works; an empty
value restores the GGUF default. The engine reads it on every reply, through reflection on
`android.os.SystemProperties`. Users never see it.

**Log line.** Each reply logs under tag `SirrakEngine`:
`hourglass gen: cfg=0.5 prompt=22 chars, prefill=1800 ms, gen=200 chars in 19070 ms = 95.4 ms/char`.
A guard hit logs `hourglass guard: <category>`.

## 2. The model file to use

Use **`arabic-char-chat-28m-q8_0-guard.gguf`** (35,755,328 bytes, 36 MB) from
[ahmadsy/arabic-char-chat-28m](https://huggingface.co/ahmadsy/arabic-char-chat-28m/tree/main).

- SHA-256: `555ae299714383da157d6f7ccc02e1b5e47989283eeb0ae59273ddb0b5b43c36`.
- This is the q8_0 model with the guard embedded.
- `arabic-char-chat-28m-q8_0.gguf` and `-f16.gguf` in the same repo also load and chat, but **without
  the guard**. The engine then logs `guard=false` and every message goes straight to the model. Do not
  give those files to end users.

## 3. Verification

The labels follow the repository's convention (PASS / FAIL / SKIPPED / BLOCKED).

| check | result | evidence |
|---|---|---|
| Kotlin decoder vs. Python reference, 90 chars, q8_0-guard | **PASS** · max abs logit diff 1.049e-5, top-1 100% | `HourglassParityTest.logitsAndGuardMatchPython`; `engine/llamacpp/build/test-results/testDebugUnitTest/` |
| Kotlin guard vs. Python guard, 5,844 messages (category and rule hit) | **PASS** · 0 mismatches | same test |
| `ModelFitTest` after the `hourglass-char` entry | **PASS** · 10/10 | `core/models/build/test-results/testDebugUnitTest/` |
| `:app:assembleDebug` (both flavours) | **PASS** | `app/build/outputs/apk/{libre,play}/debug/` |
| on-device chat, libre debug, x86_64 emulator (API with 6 vCPU) | **PASS** · loads in ~1 s (`guard=true`), streams Arabic replies | logcat `SirrakEngine` |
| guard in the app: `ما عاصمة كندا؟` | **PASS** · category `fact`, canned deflection shown, model not run | logcat `hourglass guard: fact` |
| in-app Hugging Face path: search → file → header probe → verdict → download → chat | **PASS** · probe reads `hourglass-char`; verdict "يعمل"; downloaded file SHA-256 matches; chat works | emulator run |
| R8/minified release build (`assembleLibreRelease`) | **SKIPPED** · not built; there is no keystore in this workspace | — |
| physical arm64 phone | **SKIPPED** · no phone attached | — |

### 3.1 Independent re-run on the 1.1.1 tree (2026-11-26, 00:02)

Run on the final debug APK from the 1.1.1 fix round (`app/build/outputs/apk/libre/debug/app-libre-debug.apk`,
built 21:53 from HEAD `5ff987d` plus the uncommitted 1.1.1 fixes), emulator-5556, API 36, x86_64, 36 MB guard
GGUF pushed from `/data/local/tmp`. Evidence: `build/ux-audit/fix-verify/hg-instrumentation.log`,
`hg-library2.xml`, `hg-model-page.png`, `hg-streaming.xml`, `hg-stop-ui.png`, `hg-stop-ui2.png`.

| check | result |
|---|---|
| instrumentation `HourglassDeviceTest` (2/2, `OK`, 10.5 s) | **PASS** |
| GGUF loads on Android: `hourglass loaded: guard=true`, defaults `maxNew=200, temperature=0.8, topP=0.9, noRepeat=12, cfg=0.5` | **PASS** |
| engine `Ready` with `facts.architecture = hourglass-char`, `nCtxTrain = 512`; the model page shows «نافذة السياق 512 · مُطبَّق» | **PASS** |
| guard probe `ما عاصمة كندا؟` → category `fact`, 108-char canned deflection, model not run | **PASS** |
| benign greeting passes the guard; two runs generated real Arabic (52 and 200 chars), 83.1 / 85.9 ms/char, prefill 1.23–1.45 s | **PASS** (the 52-char run `ميم حاليا أن يكون لديك يوم جيد! كيف يمكنني أن أساعد؟` shows the stray first fragment, as §7 warns) |
| `stop()` mid-reply: 17 chars streamed, terminal `Completed`, `EngineStats.stopped = true`, no failure | **PASS** |
| UI: Library lists the 36 MB file under «على الجهاز» (name derived from the filename), model page → «استخدم هذا النموذج» → chat streams; the UI shows «أكتب الإجابة…», an ETA and ≈8.4 رمز/ث (estimates, §7) | **PASS** |
| UI stop on a new chat: «أوقفت الإجابة. أعد المحاولة إن شئت.» + «إعادة المحاولة» (empty stopped answer; the partial-answer copy «توقّفت الإجابة هنا…» + «متابعة» is device-proven for qwen in docs/36 §7b) | **PASS** |
| **guard false negative observed:** `ما الفرق بين القياس والاستنباط في أصول الفقه؟` — sent from the app's own suggestion card — was **not** deflected; the model answered 200 chars of unrelated rambling | **model/guard limit, see §7** |

The Hugging Face in-app download path was not repeated in §3.1 (the file was staged with adb); the §3 row
from the earlier run remains its record. The instrumentation test is run directly because
`connectedAndroidTest` cannot resolve its UTP plugin offline in this workspace: `adb install -r` the app and `app-libre-debug-androidTest.apk`, then
`adb shell am instrument -w -e class app.sirrak.HourglassDeviceTest app.sirrak.test/androidx.test.runner.AndroidJUnitRunner`
with the GGUF first pushed to `/sdcard/Download/`.

To re-run the parity test you need two local files, both produced by the model's release scripts:

```powershell
$env:HOURGLASS_GGUF = "<path>\arabic-char-chat-28m-q8_0-guard.gguf"
$env:HOURGLASS_REF  = "<path>\js_ref.json"
.\gradlew.bat :engine:llamacpp:testDebugUnitTest --tests "app.sirrak.engine.llamacpp.hourglass.*"
```

Without the two variables the tests are skipped (`assumeTrue`), not failed.

## 4. Speed (ms per generated character)

| where | cfg 0.5 (default) | cfg 0 | notes |
|---|---|---|---|
| desktop JVM (PC CPU, unit test) | 49.4 | 41.2 | 3 seeds each, about 130 chars |
| Android emulator, x86_64, 6 vCPU, in the app | **97.3** (339 chars, 4 replies) | **100.9** (450 chars, 4 replies) | single replies ranged 87–137 ms/char |
| signed R8 release, emulator-5556, in-app, fresh chat | **221** | — | one 200-char reply in 44.2 s; three identical runs in one session took 44.2 / 52.3 / 82.7 s while the host was building — shape only, see [docs/38 §4.2](38-backup-integration.md) |
| physical arm64 phone | not measured | not measured | — |

Prefill for a short one-turn prompt (about 22 chars) takes about 1.8 s on the emulator.

With cfg on, the unconditional stream steps on a second thread in parallel with the conditional one. On a
multi-core device, cfg therefore costs little wall time (on the emulator the difference was inside the
noise). The default stays cfg 0.5, because that is the evaluated decode.

A full 200-char reply takes about 20 s on the emulator. Characters stream as they are made, so the user
sees text from the first second after prefill.

## 5. How to build and ship it in a release

1. **Committed as `5ff987d`.** The founder committed the runtime, the fit gate and this record; section 1
   is the exact file set. `LlamaCppEngine.kt` also carries the 1.1.1 stop/stat wiring, so it ships with that
   release diff. Nothing else needs staging for this patch.
2. **Run the gates**: the usual unit tests, the parity test with the two variables set, and
   `:app:assembleDebug`.
3. **Build an arm64 debug for a phone smoke test.** The default debug build is x86_64-only. Use:
   ```powershell
   .\gradlew.bat :app:assembleLibreDebug -PsirrakArm64Debug=true
   ```
   Release builds always include `x86_64` and `arm64-v8a`.
4. **Build the release** the usual way (`gradlew assembleLibreRelease`, with `keystore.properties`).
   Install it on a phone and repeat section 6 at least once. The hourglass classes are plain Kotlin called
   directly, and the guard parses JSON with `Json.parseToJsonElement` (no generated serializers), so no
   new ProGuard rules are expected. **Confirmed on a signed, minified release build (2026-11-26):**
   `hourglass loaded: guard=true` appears in logcat, a model imported through the file picker generated
   and streamed Arabic, and stop worked — see [docs/38 §4.2](38-backup-integration.md). A release build is
   not debuggable, so the GGUF must be imported through the file picker rather than `adb push`/`run-as`.
5. **Version and changelog.** This adds a feature, so bump `versionCode`/`versionName` to 1.2.0
   and add an entry under `### Added` in `CHANGELOG.md`, linking this document. **Decided by the
   founder on 2026-11-26:** the 1.1.1 UX-fix round ships first; this feature release is 1.2.0.
6. Optional, as a follow-up: add the model to the curated catalogue so it appears without searching. That
   needs a `CatalogueEntry` with the URL and SHA-256 from section 2. It was not done here because catalogue
   entries carry a device-fit promise that should first be checked on a real phone.

## 6. How a user gets and uses the model

**From inside the app (recommended):**

1. **المكتبة → مصادر أخرى → Hugging Face**.
2. Search `arabic-char-chat-28m`, open `ahmadsy/arabic-char-chat-28m`, then **فتح ملفات النموذج**.
3. Choose **`arabic-char-chat-28m-q8_0-guard.gguf`** (36 MB). Optionally tap **فحص الترويسة**: it should
   show the architecture `hourglass-char` and the verdict **يعمل**.
4. Tap **تنزيل النموذج**. When the download finishes the model appears under **على الجهاز**.
5. Open it and tap **استخدم هذا النموذج**, then go to **المحادثة** and write in Modern Standard Arabic.

**From a file:** download the same file in a browser, then **المكتبة → استيراد ملف GGUF** and pick it.

**For testers with adb (debug builds only):**

```powershell
adb push arabic-char-chat-28m-q8_0-guard.gguf /data/local/tmp/
```
```powershell
adb shell "run-as app.sirrak cp /data/local/tmp/arabic-char-chat-28m-q8_0-guard.gguf files/models/"
```

**What to expect:**

- Short, friendly MSA small talk: greetings, feelings, hobbies, simple chit-chat. Replies stop at the
  first newline, or at 200 characters.
- **Guard.** Questions about facts, news, maths, code, translation, medicine, money, repairs, harm or
  self-harm get a polite canned Arabic deflection instead of a model answer. Self-harm messages get a
  supportive reply. The deflection is intentional: a 28M model would make such answers up.
- Only the previous exchange is remembered. Longer conversations do not add context.

## 7. Known limits and quirks (honest list)

- **A stray first fragment.** About half of the replies start with a short broken fragment such as `مي`,
  `مل` or `ميص` before the real sentence (for example `مي أنا بخير، شكرا لسؤالك…`). The Python reference
  model does the same: 7 of 12 sampled greeting replies on the reference. It is model behaviour, not a
  porting bug. A fix belongs in the model or its decode (for example a first-char constraint, evaluated on
  the model side), not in the app.
- **Rambling at the cap.** Some replies run to the 200-char cap without a newline and repeat themselves.
- **The display name is the file stem.** Library and the model page show the raw GGUF name split into words
  (`arabic char chat 28m q8 0 guard`), and the long Latin title wraps awkwardly in the RTL layout (see
  `build/ux-audit/fix-verify/hg-model-page.png`). Renaming the file before import, or a curated-catalogue
  entry with a proper display name, fixes it; the patch adds no UI strings and cannot name files.
- **The model page shows values that do not apply.** The context slider and "suggested context" (the HF
  verdict suggested 16384) are ignored for decoding, because the model's own window is 512 chars. On the
  1.1.1 tree the page does show «نافذة السياق 512 · مُطبَّق» (the engine reports `nCtxTrain`), but the chat
  line under the composer still counts against the app's 2048-token fallback. The header probe shows `—`
  for layers, heads and context, because the hourglass keys use different names; the verdict is still
  correct. Sampler and template settings are ignored too (section 1).
- **The token counter is an estimate.** Under the chat, "رمز تقديري" and "رمز/ث" are the app's generic
  estimates. For this model, one generated "token" is one character; the true speed is in the log line.
  In the §3.1 UI run it read ≈8.4 رمز/ث with an ETA of about 35 s for a 200-char reply.
- **Speed.** About 83–86 ms per character on the emulator in §3.1 (a 200-char reply takes ~17–20 s plus
  ~1.2–1.5 s prefill); the earlier in-app run was 87–137 ms/char. Phone speed is unmeasured. Older phones
  may take 30 s or more for a long reply. Stop is wired in and was exercised in §3.1: the engine checks the
  flag after every character and ends with a terminal chunk whose `EngineStats.stopped` is true; the chat
  then shows «أوقفت الإجابة…» (or «توقّفت الإجابة هنا…» + «متابعة» when some text had streamed) with a
  retry action.
- **Guard coverage is rule-tuned, not general.** It was tuned on a probe set; it is not a safety system.
  Off-domain deflection by the model alone is 33% (that is why the guard exists); with the guard, the
  off-domain probes were 100% deflected, on a non-blind set. The model card has the numbers.
  **Observed false negative in the app (2026-11-26):** the suggestion card `ما الفرق بين القياس والاستنباط
  في أصول الفقه؟` slipped past the guard and the model produced 200 chars of unrelated rambling. Knowledge
  questions outside the tuned phrasings can therefore reach the model. Do not present this model as an
  assistant that answers questions.
- **Human rating is pending.** The model owner has not yet adopted the model for the robot use case; a
  human rating pass is still required before it should be featured or recommended in the app.

## 8. Not verified in this change

1. A physical arm64 phone: chat, speed, memory and thermals.
2. ~~A minified, signed release build (R8).~~ **Verified 2026-11-26** on a signed R8 build installed on
   emulator-5556: guard parse, import, generation, streaming and stop all work (docs/38 §4.2). The model
   must be imported through the picker because a release build is not debuggable.
3. The `play` flavour on a device: it was built but not installed. The flavours differ only in a
   BuildConfig field, so the risk is low.
4. Stop in the middle of a reply is **now covered** (§3.1). Still unverified: a second loaded model with
   this one resident under memory pressure, TalkBack reading streamed characters, and typing Arabic into
   the real composer with a hardware keyboard. Arabic could not be injected with `adb shell input text`
   (non-ASCII is dropped), so the UI run used the app's own suggestion cards and the instrumentation test
   drove the engine directly.
5. Arabic copy for any new UI. There is none: the patch adds no strings.
6. Guard coverage outside the tuned probe set (§7): one knowledge question slipped through in §3.1.

## 9. Where the model side lives

The model, its card, the GGUF export, the guard and a browser demo are public:

- model: <https://huggingface.co/ahmadsy/arabic-char-chat-28m>;
- demo Space: <https://huggingface.co/spaces/ahmadsy/arabic-char-chat-28m-demo>.

The card's "Android (Sirrak app)" section points back to this patch.
