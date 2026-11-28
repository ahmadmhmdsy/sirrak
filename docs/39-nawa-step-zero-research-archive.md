# 39 — Nawa "Step Zero" research archive (measurements and what they decided)

**Status (2026-11-26):** this is a preservation record, not a new experiment. It copies the measured
results of the six out-of-repo research projects ("Nawa" was the internal codename) that preceded
Sirrak, and says what each result decided in the product. The raw files are kept verbatim under
`docs/research/nawa-step-zero/`. The 6 GB source-machine archive they came from
(`sirrak-complete-2026-11-26.zip`) was deleted on 2026-11-26, after this record and the raw files were in
place — see [38](38-backup-integration.md) §6 for the extraction and deletion record.

**Read the numbers as historical.** Everything below was measured on the `Nawa_Phone` emulator
(Android 16 / API 36, x86_64, 6 GB RAM, 6 cores, software GPU) on 18 November 2026. Emulator timings are
shape-only: x86_64 kernels are not the arm64 phone's NEON kernels, and session noise on this emulator was
large (the same 0.5B model measured 1.7 tok/s in a boot-storm session). The product's own numbers live in
docs 14, 22, 23, 24 and 37; this document only records how the pipeline was falsified before any product
code existed.

---

## 1. What the six projects were

| project | question it falsified | files here |
|---|---|---|
| `nawa-spike` (H1) | Can a Gradle + CMake + llama.cpp JNI app load a GGUF and generate on Android at all? | [h1-native-pipeline/](research/nawa-step-zero/h1-native-pipeline/README.md) |
| `nawa-litert` (H2) | Is LiteRT-LM a working second engine (and a usable Arabic embedding engine, H3a)? | [h2-litert-lm/](research/nawa-step-zero/h2-litert-lm/README.md) |
| `nawa-voice` (H3b) | Piper Arabic TTS → Whisper ASR round trip: what WER, what breaks? | [h3-voice-roundtrip/](research/nawa-step-zero/h3-voice-roundtrip/README.md) |
| `nawa-assist` (H3c) | One-process voice-assistant loop: ASR → retrieval → LLM → TTS under a memory budget? | [h3c-assist-loop/](research/nawa-step-zero/h3c-assist-loop/README.md) |
| `nawa-baseline` | PocketPal AI 1.24.0 as the same-device/same-model comparison method | summarised in §6 (APK and UI dumps not copied) |
| `nawa-models` | the local model zoo the spikes loaded (Qwen2.5 0.5B/1.5B, Qwen3-0.6B LiteRT, EmbeddingGemma, SmolVLM 500M + mmproj) | listed in §8, binaries not copied |

The authored lab notebook for these spikes ("doc 10", `10-step-zero-log.md`) lived outside this
repository on the source machine and is not part of the archive; docs 14, 22, 23, 24 and 30 cite it.
Its measured facts are the ones preserved below.

---

## 2. H1 — the native pipeline (llama.cpp JNI)

**Setup:** plain Kotlin `Activity`, llama.cpp pinned at release tag **v1.0.0** built static into
`libnawa_llm.so` for `x86_64` + `arm64-v8a`, Qwen2.5-1.5B-Instruct Q4_K_M, 33-token prompt,
95 generated tokens, three cold runs.

| run | load ms | TTFT ms | prefill ms | generated | decode ms | tok/s | peak RSS MB |
|---|---|---|---|---|---|---|---|
| 1 | 1,254 | 3,996.6 | 3,995.5 | 95 | 15,178.6 | 6.26 | 1,337.3 |
| 2 | 439 | 4,103.0 | 4,101.8 | 95 | 15,687.3 | 6.06 | 1,336.6 |
| 3 | 417 | 4,078.5 | 4,077.4 | 95 | 14,993.3 | 6.34 | 1,336.5 |

The earlier hello-token run (Qwen2.5-0.5B pipeline check, 28-token prompt) measured TTFT 4,053.9 ms,
prefill 4,052.5 ms, 1,744.6 ms decode, 5.73 tok/s, peak RSS 1,335.9 MB. An Arabic instruction prompt
pushed as a UTF-8 file rendered correctly RTL end to end.

**Findings kept:**
- ✅ The whole native stack works from Gradle: model load, prefill, streamed decode, Arabic text.
- ⚙️ llama.cpp v1.0.0 defaults to shared libs; the Android build works only when everything is static
  and `-lc++_static -lc++abi` is appended to `CMAKE_CXX_STANDARD_LIBRARIES` (the AGP/NDK wiring only
  passes GNU `-static-libstdc++`, leaving `std::` symbols unresolved). `GGML_OPENMP` must be OFF
  (it otherwise links clang's `libomp.so`, which is not packaged).
- ⚙️ Arabic prompts must not travel through `am start --es prompt` (console codepage mangles them):
  push a UTF-8 file and copy it in with `run-as`.
- 📉 TTFT ≈ 4 s and decode ≈ 6 tok/s on this emulator for a 1.5B Q4 model — shape only, and the reason
  the product later used a phone measurement gate instead of claiming emulator speed.

Raw files: the two result CSVs and the three run logs in
[h1-native-pipeline/](research/nawa-step-zero/h1-native-pipeline/), plus the two Arabic prompts.

---

## 3. H2 / H3a — LiteRT-LM (second engine, and Arabic embeddings)

**H2 setup:** Java-only app (deliberately, because the LiteRT-LM 0.19.1 AAR ships Java 21 v65 class
files), `com.google.ai.edge.litertlm:litertlm-android:0.19.1`, CPU backend with 4 threads,
Qwen3-0.6B.litertlm (585.3 MB, `litert-community/Qwen3-0.6B`).

| run | load ms | TTFT ms | chunks | decode ms | tok/s | peak RSS MB | output |
|---|---|---|---|---|---|---|---|
| thinking on · 1 | 7,187 | 10,096.0 | 62 | 21,815.0 | 2.84 | 1,947.6 | (empty) |
| thinking on · 2 | 2,834 | 6,809.0 | 62 | 16,832.0 | 3.68 | 1,806.3 | (empty) |
| thinking on · 3 | 3,211 | 6,216.0 | 62 | 17,617.0 | 3.52 | 1,792.4 | (empty) |
| thinking off · 1 | 3,770 | 2,918.0 | 4 | 791.0 | 5.06 | 1,974.5 | مرحبًا! |
| thinking off · 2 | 2,164 | 5,327.0 | 4 | 693.0 | 5.77 | 1,859.2 | مرحبًا! |
| thinking off · 3 | 2,147 | 5,363.0 | 4 | 754.0 | 5.31 | 1,859.0 | مرحبًا! |

**Findings kept:**
- ⚠️ Qwen3 is a hybrid-reasoning model: without `enable_thinking=false` in the per-message
  `extraContext`, every token goes to the `thought` channel, `contents` stays empty and the output
  budget is spent on hidden reasoning. The product's small-model council later rejected the same
  family for exactly this reason (docs/29).
- 📈 Peak RSS ~1.9 GB for a 585 MB int8 model is a real memory watch-item on 6 GB phones.
- 🔌 LiteRT-LM is a viable second engine seam (docs/14 "adding another engine"), but it was not the
  product text engine: llama.cpp had the wider model/format coverage.

**H3a setup:** `embeddinggemma-2-text-270m.litertlm` (157 MB, 768 dims) through the same AAR's
`EmbeddingEngine`, in-process cosine retrieval over 8 Arabic documents (3 gold + 5 adjacent-topic
distractors), 20 Arabic questions and 4 English→Arabic probes, in raw-text and documented prompt format.

| metric | value |
|---|---|
| model load | 1,542–1,636 ms |
| corpus embed (8 docs) | 3,257–3,501 ms |
| query embed | 136–213 ms/query |
| Arabic top-1 / top-3 | **20/20 / 20/20** (raw and prompt modes) |
| English→Arabic top-1 / top-3 | **4/4 / 4/4** (both modes) |
| peak RSS | 571.8–572.2 MB |
| full run | 15.7–17.2 s |

**Decision:** this is the engine and dims shipped in `:engine:embeddings` and docs/22. The eval is
saturated at 8 docs; real PDF extraction, chunking and a larger paraphrase eval remain product-phase
work (recorded in docs/22), not a claim from this spike.

Raw files: [h2-litert-lm/](research/nawa-step-zero/h2-litert-lm/) — six run CSVs and the
`rag-results-verified.txt` per-query dump.

---

## 4. H3b — voice round trip (Piper TTS → Whisper ASR)

**Setup:** Piper `ar_JO-kareem-medium-int8` (22.05 kHz) synthesises 20 sentences (7 MSA, 7 Iraqi,
6 Gulf) from a **diacritized** input variant; the WAVs are fed to sherpa-onnx Whisper int8
(base then small), Arabic text normalised, word-level Levenshtein WER. Four measured runs:

| TTS input | ASR model | WER overall | MSA | Iraqi | Gulf | ASR RTF | peak RSS |
|---|---|---|---|---|---|---|---|
| unvocalized | whisper-base int8 | 55.5% | 48.3% | 76.6% | 41.0% | 0.21 | 584 MB |
| unvocalized | whisper-small int8 | 52.7% | 50.0% | 63.8% | 43.6% | 0.72 | 1,018 MB |
| **vocalized** | whisper-base int8 | 46.6% | 38.3% | 66.0% | 35.9% | 0.25 | 545 MB |
| **vocalized** | whisper-small int8 | **27.4%** | **15.0%** | 46.8% | 23.1% | 0.82 | 977 MB |

TTS side: load 3.4 s, 29.8 s to generate 88.6 s of audio, **RTF 0.34 (~2.9× realtime)**. The
recordings mode (arbitrary 16 kHz WAVs + `refs.tsv`) reproduced the whisper-base numbers exactly
(46.6% / 38.3% / 66.0% / 35.9%; ASR load 1,708 ms; RTF 0.208; peak RSS 537 MB), so human recordings
can be scored with the same harness.

**Findings kept (these are product decisions, not spike trivia):**
1. **Arabic TTS must be diacritized.** espeak-ng (through piper-phonemize) does not infer short vowels
   from unvocalized Arabic: "سهلة" phonemized as `shlt`, "كم" as `kiːlˈuː mitˌar`. Vocalizing the
   input cut WER 55.5%→27.4% (small) and 52.7%→46.6% (base). Any shipped Arabic TTS needs a
   diacritizer first.
2. **sherpa-onnx ≥ 2.0 removed bundled espeak-ng.** `--vits-data-dir` / `data_dir` is accepted but
   ignored ("Deprecated. Ignored since v2.0.0"). Text must be pre-phonemized with the separate
   **piper-phonemize 1.5.9** AAR; `piperPhonemizeInitialize` returns **22050 on success**, not 0.
3. **Model size is the MSA accuracy lever, and it is expensive:** base 38.3% → small 15.0% MSA on
   identical WAVs, for 3.3× slower decode and ~+430 MB RSS. That trade-off is why the shipped default
   is Whisper small int8 with the speed/memory numbers in docs/24.
4. **Iraqi dialect is the weak spot** (46.8% synthetic; errors concentrate on dialect letters/words:
   گ→ت, شنو, شگد, بغداد→بعدات). The founder's human recordings and possibly an Iraqi fine-tune decide
   the voice bet; the corpus exists for that.
5. **Synthetic audio is an optimistic floor** (no accent, noise or disfluency). The honest gate is 20
   human recordings with listener ratings; the rating sheet and template are preserved here, and it was
   never filled in — that gate is still open.

Raw files: [h3-voice-roundtrip/](research/nawa-step-zero/h3-voice-roundtrip/) — four result text files,
the per-sentence CSV, the rating sheet/template, `refs.tsv`, and the 20 replay WAVs (4.0 MB total) used
by the WER gate.

---

## 5. H3c — one-process voice-assistant loop

**Setup:** WAV question → Whisper ASR → keyword retrieval over 8 Arabic docs → Qwen2.5-1.5B-Instruct
(JSON, no diacritizer) → Piper VITS answer WAV, all in one process on the same emulator, three questions,
run twice (base then small ASR).

| metric | whisper-base run | whisper-small run |
|---|---|---|
| ASR load / decode / RTF | 2,756 ms / 4,045 ms / 0.25–0.28 | 2,960 ms / 9,640 ms / 0.60–0.68 |
| transcripts | 3/3 imperfect; dialect question garbled | 2/3 perfect, 1 minor (`كمدت`) |
| retrieval (expected doc) | 2/3 | **3/3** |
| LLM load | 1,632 ms | 1,626 ms |
| LLM 3 turns | 149,089 ms | 145,806 ms |
| TTS load / synth / RTF | 2,098 ms / 10,370 ms / 0.29–0.34 | 1,444 ms / 9,915 ms / 0.26–0.28 |
| end-to-end 3 turns | 170,798 ms | 172,020 ms |
| per turn (incl. cold loads) | ~57 s | ~57 s |
| peak RSS | 1,386.7 MB | 1,387.9 MB |

**Findings kept:**
1. **Prefill, not decode, is the TTFT killer.** A grounded prompt is 250–330 tokens; measured prefill
   ~35–43 s (~7.5 tok/s) versus decode 4–4.7 tok/s on `x86_64`. The LLM stage is ~85% of a 57 s turn.
   Design consequence (now in the product): cap retrieved context (top-1 chunk, ~80–120 tokens), stream
   tokens to the UI, and re-measure prefill on arm64 before locking the prompt budget.
2. **Sequential engine load/release gives a 1.39 GB peak** for ASR + LLM + TTS in one process — inside
   the 6 GB phone budget — and the process returns to ~220 MB RSS after the stages are released.
3. **Grounding works only when retrieval is right.** With the correct document the 1.5B model quoted
   facts (5–10 °C, 2–4 weeks, dolma ingredients); with the wrong document it answered confidently about
   the dinar when asked for a dolma recipe. ASR + retrieval accuracy is the quality chain, not the LLM
   alone.
4. **TTS output needs a diacritizer** exactly as H3b found: the LLM answer is unvocalized, so Piper
   phonemisation is poor.

Raw files: [h3c-assist-loop/](research/nawa-step-zero/h3c-assist-loop/) — three `assist_results_*.txt`
stage-timing/RSS dumps (one per run).

---

## 6. PocketPal baseline (method, not a controlled A/B)

PocketPal AI **v1.24.0** was installed on the same emulator with the same 1.5B GGUF imported through
"Add Local Model". Its own message metadata reported **262 ms/token, 3.81 tok/s, 15,133 ms TTFT** for
the same prompt, against the H1 harness's ~160 ms/token, 6.06–6.34 tok/s, TTFT 4.0–4.1 s. This was not
a controlled A/B (PocketPal defaults, sampler and TTFT definition differ), but it proved the
same-device/same-model comparison *method* for phone day. The PocketPal APK and its UI dumps were not
copied — third-party binary/material, and the numbers are what mattered.

---

## 7. What this research decided in the product

| spike result | where it landed |
|---|---|
| llama.cpp JNI pipeline, static-build/NDK lessons, Arabic prompt staging | engine module and docs/14 (M2) |
| LiteRT-LM as second-engine seam; memory watch-item | docs/14 "another engine", docs/23 (vision) |
| EmbeddingGemma 768-dim retrieval (20/20 ar, 4/4 en→ar) | `:engine:embeddings` and docs/22 (M8) |
| Whisper small int8 default, WER/RTF gate, recordings mode | docs/24 (M10 dictation) |
| Qwen3 hybrid-reasoning trap (`enable_thinking=false`) | docs/29 small-model council (rejected tier) |
| context cap for prefill; stream; measure on arm64 | docs/22 prefill fix and the launch checklist (docs/27) |
| TTS needs a diacritizer + human rating gate | **not shipped** — the product has dictation (STT) only; TTS remains a future bet with this gate open |
| PocketPal same-device comparison method | docs/27 / launch evidence practice |

## 8. The model zoo the spikes loaded (identities only)

| file | size | role |
|---|---|---|
| Qwen2.5-0.5B-Instruct Q4_K_M GGUF | 468.6 MB | H1 pipeline check, baseline |
| Qwen2.5-1.5B-Instruct Q4_K_M GGUF | 1,065.6 MB | H1 functional runs, H3c assistant loop |
| Qwen3-0.6B.litertlm | 585.3 MB | H2 second-engine spike (thinking-mode gotcha) |
| embeddinggemma-2-text-270m.litertlm | 157.0 MB | H3a Arabic retrieval |
| SmolVLM-500M-Instruct Q8_0 GGUF + mmproj | 416.6 + 103.7 MB | vision path input (see docs/23) |
| Piper `ar_JO-kareem-medium-int8` voice + whisper base/small int8 ONNX | (in `nawa-voice/models`) | H3b/H3c voice round trip |

The binaries were **not** copied into the repository (2.8 GB + 2.7 GB in the source archive). They were
inputs, not deliverables: the product downloads models through the model manager, and the curated rows,
hashes and licensing live in the app assets and docs/29.

## 9. What was deliberately dropped

- the six Gradle projects' source trees (disposable spikes; the product code supersedes them),
- the 20 synthesized WAVs' *generator* (Piper model + piper-phonemize AARs), PocketPal APK, LiteRT /
  sherpa AARs, `third_party/llama.cpp` trees, and a 143 MB `cmdline-tools.zip` helper,
- the machine-local `local.properties` and Gradle caches.

If a spike needs to be re-run, its README (kept here) documents the build recipe and the model identity;
the numbers will differ from these because the emulator is not the phone.
