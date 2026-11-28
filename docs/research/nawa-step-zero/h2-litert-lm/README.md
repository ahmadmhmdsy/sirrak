# nawa-litert — Step Zero H2 spike (disposable, not product code)

Proves the **second inference engine** (Google **LiteRT-LM**) with the same measurement discipline as
`D:/nawa-spike`: a plain `android.app.Activity`, a model pack, one prompt, TTFT / decode / RSS in
logcat and on screen. Built ahead of the test phone so only the device is missing on Day 3/4.

## What it is

- **App:** Java-only Android app (deliberately no Kotlin, no Compose). The LiteRT-LM AAR ships Java 21
  class files (v65) and Kotlin metadata 2.4.0; a Java app compiled by javac 21 avoids any Kotlin version
  coupling for the spike. Package `app.sirrak.litertspike`.
- **Engine:** `com.google.ai.edge.litertlm:litertlm-android:0.19.1` (Google Maven), CPU backend
  (`Backend.CPU(4, null)`), streamed `sendMessageAsync` with a `MessageCallback`.
- **Model:** `D:/nawa-models/Qwen3-0.6B.litertlm` (585.3 MB, `litert-community/Qwen3-0.6B` on Hugging
  Face). Model files are not committed.
- **Gotcha:** Qwen3 is a hybrid-reasoning model. Without `enable_thinking=false` in the per-message
  `extraContext`, every token goes to the `thought` channel, `contents` stays empty and the output
  budget is consumed by hidden reasoning. The app passes it and logs the channels.
- **Harness:** `run-litert.ps1` — builds (optional), installs, pushes the newest `*.litertlm` into app
  storage via `run-as`, runs N cold runs (force-stop + fresh start), writes CSV + per-run logcat to
  `h2/`.

## Build / run (as of 18 Nov 2026)

```powershell
# build + install + 3 cold runs on the emulator (model under D:\nawa-models)
powershell -File D:\nawa-litert\run-litert.ps1

# single manual run, no rebuild
powershell -File D:\nawa-litert\run-litert.ps1 -SkipBuild
```

Build prerequisites: same SDK/NDK/Gradle checkout as `D:/nawa-spike`; **JDK 21** is required for
javac to read the AAR's v65 class files — set `org.gradle.java.home` in `gradle.properties`.
No NDK/CMake needed (unlike the llama.cpp spike).

## Measured on Nawa_Phone (x86_64 emulator, CPU backend, 18 Nov 2026)

| run | load ms | TTFT ms | chunks | decode ms | tok/s | peak RSS MB | output |
|---|---|---|---|---|---|---|---|
| 1 | 3770 | 2918.0 | 4 | 791.0 | 5.06 | 1974.5 | مرحبًا! |
| 2 | 2164 | 5327.0 | 4 | 693.0 | 5.77 | 1859.2 | مرحبًا! |
| 3 | 2147 | 5363.0 | 4 | 754.0 | 5.31 | 1859.0 | مرحبًا! |

**Shape only.** Emulator x86_64 is not the phone: the 2B-class/Gemma 4 E2B pack, NPU backend, arm64
run and CPU-vs-NPU comparison are phone-day items (no vendor NPU on the emulator; 6 GB RAM; a 2.4 GB
E2B pack would not be representative). Peak RSS ~1.9 GB for a 585 MB int8 model is the memory
watch-item. Full numbers, raw logs and analysis: `E:/rea/android_agent_app/docs/10-step-zero-log.md`,
section 3.5.

## H3a: Arabic RAG retrieval (18 Nov 2026)

`RagActivity` (second entry point, same app) proves the retrieval half of the Arabic RAG track without
a phone: **`embeddinggemma-2-text-270m.litertlm`** (157 MB, 768 dims, litert-community) loaded through
the LiteRT-LM **`EmbeddingEngine`** (same 0.19.1 AAR — no extra native build), in-process cosine
retrieval over 8 Arabic documents (3 gold + 5 **adjacent-topic distractors**), 20 Arabic questions plus
4 English cross-lingual probes, in both raw-text and documented EmbeddingGemma prompt format.

Measured on Nawa_Phone (x86_64 CPU, 4 threads):

| metric | value |
|---|---|
| model load | 1542–1636 ms |
| corpus embed (8 docs) | 3257–3501 ms |
| query embed | 155–199 ms/query |
| Arabic top-1 / top-3 | **20/20 / 20/20** (raw and prompt modes) |
| English → Arabic top-1 | **4/4** both modes |
| peak RSS | 571.8–572.2 MB |
| full run | 15.7–17.2 s |

Harness: `powershell -File D:\nawa-litert\run-rag.ps1` (builds/installs, pushes the model into app
storage, runs `RagActivity`, saves log/CSV/screenshot under `h3/`). The eval is saturated at this
corpus size — real PDF extraction, chunking and a larger paraphrase eval are product-phase work.
Full analysis: `E:/rea/android_agent_app/docs/10-step-zero-log.md`, section 3.6.
