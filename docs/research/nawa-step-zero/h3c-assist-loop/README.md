# Nawa Assist spike (Step Zero H3c)

Integrated **offline Arabic voice-assistant loop** on Android, all in one process:

```
WAV question -> Whisper ASR -> keyword retrieval (8 Arabic docs) -> qwen2.5-1.5b-instruct
             (llama.cpp JNI) grounded answer -> Piper VITS TTS answer WAV
```

Deliberately plain `android.app.Activity` (no Compose/AndroidX): falsification-spike code, not the
product. It reuses the proven Step Zero engines: H1 `libnawa_llm.so` (llama.cpp v1.0.0), H3b
sherpa-onnx 2.0.1 + piper-phonemize 1.5.9 voice stack. The retriever is keyword overlap on purpose
(one native runtime in this APK); H3a already proved EmbeddingGemma-2 retrieval (20/20 top-1) as the
product path — swapping it in is Phase 1 work.

## Results (emulator Nawa_Phone, API 36 x86_64 CPU, shape only)

Three questions driven from the H3 replay WAVs, run twice (whisper-base then whisper-small):

| metric | whisper-base run | whisper-small run |
|---|---|---|
| ASR load / decode / RTF | 2,756 ms / 4,045 ms / 0.25-0.28 | 2,960 ms / 9,640 ms / 0.60-0.68 |
| transcripts | 3/3 imperfect; dialect question garbled | 2/3 perfect, 1 minor (`كمدت`) |
| retrieval (expected doc) | 2/3 (dialect question missed) | **3/3** |
| LLM load | 1,632 ms | 1,626 ms |
| LLM 3 turns | 149,089 ms | 145,806 ms |
| TTS load / synth / RTF | 2,098 ms / 10,370 ms / 0.29-0.34 | 1,444 ms / 9,915 ms / 0.26-0.28 |
| end-to-end 3 turns | 170,798 ms | 172,020 ms |
| per turn (incl. cold loads) | ~57 s | ~57 s |
| peak RSS | 1,386.7 MB | 1,387.9 MB |

Peak RSS is the LLM stage; after `nativeFree`/`release` the process holds ~220 MB, so sequential
engine load/release works (max, not sum). The loop fits the 1.4 GB native budget the phone plan
assumed (H1 measured 1,337 MB for the same model).

Per-question, whisper-small run (correct retrieval context each time):

| id | ASR transcript | doc | LLM answer |
|---|---|---|---|
| h3-01 (MSA weather) | ما هي درجات الحرارة المتوقعة في بغداد خلال فصل الشتاء؟ | الطقس في بغداد (HIT) | تتراوح درجات الحرارة بين خمس وعشر درجات مئوية في النهار، وقد تنخفض إلى الصفر أو أقل في الليل. |
| h3-03 (MSA passport) | كمدت إنجاز تجديد جواز السفر في الوقت الحالي؟ | تجديد جواز السفر (HIT) | تتراوح المدة الإنجاز بين أسبوعين إلى أربعة أسابيع، وقد تتأخر في مواسم الذروة. |
| h3-16 (Gulf dolma) | أبغى وصفة للدولمة العراقية بس أسهل | الدولمة العراقية (HIT) | الدولمة العراقية هي طبق تقليدي ... يُحشى الخليط بالأرز مع اللحم المفروم ... |

With whisper-base all three transcripts were imperfect: the two MSA answers stayed on-topic but
degraded (day/night temperature swapped), while the dialect question transcribed as `أبغى وصفت للدول
مت العراقي بس أسهل`, retrieval picked the dollar-exchange doc, and the model confidently answered
about the dinar. The ASR choice decides the whole chain — consistent with the H3b WER gap (46.6% base
vs 27.4% small).

## Findings that matter for the product

1. **Prefill, not decode, is the TTFT killer.** A grounded prompt is 250-330 tokens; measured prefill
   ~35-43 s (~7.5 tok/s) on this x86_64 emulator, decode 4-4.7 tok/s. Turns are ~57 s, of which the
   LLM is ~85%. The x86_64 build is shape-only (cross-compiled NDK kernels may be scalar; arm64 NEON
   is unmeasured) — but the design consequence is real: **cap the retrieved context** (top-1 chunk,
   ~80-120 tokens), stream tokens to the UI, and re-measure prefill on the arm64 phone before locking
   the prompt budget. This is a product risk item now, not a spike detail.
2. **Sequential engine load/release gives a 1.39 GB peak** for ASR+LLM+TTS in one process — inside the
   phone memory budget, with clean release (RSS 220 MB after all stages).
3. **Grounding works when retrieval is right**: answers quoted doc facts (5-10 °C, 2-4 weeks, dolma
   ingredients) with no invented facts in these three turns. Wrong context produced a confidently
   wrong answer, so ASR + retrieval accuracy is the quality chain, not the LLM alone.
4. **TTS output needs a diacritizer**: the LLM answer is unvocalized, so Piper phonemization is poor
   (same H3b finding). The loop proves wiring; voice-output *quality* needs a product diacritizer.

## Layout

- `app/src/main/java/app/sirrak/assist/AssistActivity.kt` — the loop (corpus, retrieval, prompt,
  stage timing/RSS logging, results file `files/assist_results.txt`).
- `app/src/main/java/app/sirrak/spike/MainActivity.kt` — JNI bridge; class name is fixed because
  `libnawa_llm.so` exports `Java_app_sirrak_spike_MainActivity_*` symbols.
- `app/src/main/jniLibs/{x86_64,arm64-v8a}/libnawa_llm.so` — H1 llama.cpp JNI build (stripped).
- `app/src/main/java/app/sirrak/voicespike/VoiceActivity.kt` — H3b voice harness (kept runnable).
- `libs/` — sherpa-onnx 2.0.1 AAR + piper-phonemize 1.5.9 AAR (same pins as the voice spike).
- `h3c/` — run logs, results, app screenshot, exported answer WAVs (`h3c/wavs/`).
- `run-assist.ps1` — staging + run harness (build, install, stage GGUF/WAVs, capture stats).

## Build and run

Build (JDK 21, same Gradle as the other spikes):

```
$env:GRADLE_USER_HOME = "D:\.gradle"; $env:JAVA_HOME = "C:\Program Files\Java\jdk-21"
E:\react_projects\chat_app\.gradle_dist\gradle-8.10.2\bin\gradle.bat --no-daemon -q assembleDebug
```

One-time staging on the device (`/data/local/tmp`, world-readable):

```
adb push D:\nawa-models\qwen2.5-1.5b-instruct-q4_k_m.gguf /data/local/tmp/model.gguf
# ASR/TTS dirs /data/local/tmp/asr, /data/local/tmp/asr_small, /data/local/tmp/tts are the H3b
# staging (whisper base/small int8 + Piper ar_JO-kareem); question WAVs -> /data/local/tmp/assist_in/<id>.wav
```

Run (harness stages WAVs, starts the activity, waits, captures stats):

```
powershell -File D:\nawa-assist\run-assist.ps1 -SkipBuild -AsrModel small
powershell -File D:\nawa-assist\run-assist.ps1 -SkipBuild -AsrModel base -Questions h3-01,h3-03,h3-16
```

The harness was validated end-to-end on 18 Nov 2026 (single question h3-01): `PASS ASSIST_DONE`,
e2e **56,342 ms** (ASR 3,412 / retrieval 26 / LLM 44,878 / TTS 2,281), peak RSS **1,407 MB**, same
grounded answer as the 3-question small run.

Raw `am start` for a single question:

```
adb shell am start -n app.sirrak.assist/.AssistActivity --ez autorun true \
  --es question_id h3-03 --ei max_tokens 80 --es asr_model small
```

Evidence: results `h3c/assist_results_*.txt`, logs `h3c/h3c-run*.logcat.txt`, screenshot
`h3c/assist-small.png`, answer audio `h3c/wavs/answer_*.wav`.

## What this is not

No microphone capture (questions are staged WAVs), no streaming/token UI, no VAD/barge-in, no
EmbeddingGemma retrieval in this APK (keyword v0), no diacritizer (TTS quality gap), no arm64/phone
run, no product UI. Those are Phase 1/2 work; this spike only proves the loop runs on one device and
produces the first end-to-end latency/memory numbers.
