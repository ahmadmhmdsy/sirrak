# nawa-spike — Step Zero (Day 1 + Day 2 closed 18 Nov 2026)

Disposable falsification build for Sirrak (internal codename: Nawa). It proves the native pipeline
before any product code: **Gradle + CMake + llama.cpp JNI, load a GGUF, generate tokens on device**,
with TTFT / prefill / decode / peak-RSS instrumentation and a repeatable H1 harness.

**Results:** hello-token with Qwen2.5-0.5B on Nawa_Phone, then a Qwen2.5-1.5B-Instruct Q4_K_M
functional run: TTFT 4.0-4.1 s, decode 6.06-6.34 tok/s, peak RSS ~1.34 GB (emulator shape numbers
only — never phone performance). An Arabic-instruction prompt pushed as UTF-8 renders correctly RTL
end-to-end. Full record: `E:/rea/android_agent_app/docs/10-step-zero-log.md`.

- Kotlin, plain Activity (no AndroidX/Compose yet - Phase 1 gets the real Compose shell)
- Engine: llama.cpp pinned at release tag **v1.0.0**, built static into `libnawa_llm.so`
- ABIs: x86_64 (runs on Nawa_Phone) + arm64-v8a (compiles/links; runs on the phone when it arrives)
- Models in `D:/nawa-models`: Qwen2.5-0.5B-Instruct Q4_K_M (pipeline) and Qwen2.5-1.5B-Instruct
  Q4_K_M (functional H1-shape numbers)

## Quick run

```
powershell -File D:\nawa-spike\run-spike.ps1        # single run, ~20 s on the emulator
powershell -File D:\nawa-spike\run-h1.ps1           # H1 harness: 3 runs, CSV + per-run logs in h1/
```

The harness force-stops the app before every run (otherwise a re-launch only delivers the intent to
the existing instance and autorun never fires), pushes the newest `D:/nawa-models/*.gguf` into the
app's storage, parses `MODEL_LOADED`/`STATS`/`OUTPUT` from logcat and writes a CSV. Add
`-Serial <device>` to point it at a real phone; `-Runs 5 -MaxTokens 64 -Prompt "..."` to vary.

## Prompts

Precedence: adb intent extra > `files/prompt.txt` (UTF-8; use this for Arabic) > built-in default.

```
adb push _tools/prompt-ar.txt /data/local/tmp/prompt.txt
adb shell "run-as app.sirrak.spike sh -c 'cp /data/local/tmp/prompt.txt files/prompt.txt'"
```

## PocketPal baseline (same emulator + same GGUF, 18 Nov 2026)

PocketPal AI v1.24.0 was installed on Nawa_Phone and the same 1.5B GGUF imported via "Add Local
Model"; its own message metadata reported 262 ms/token, 3.81 tokens/sec, 15,133 ms TTFT for the same
prompt our harness measured at ~160 ms/token, 6.06-6.34 tok/s, TTFT 4.0-4.1 s. Not a controlled A/B
(PocketPal defaults differ, TTFT definitions differ) — same-device/same-model baseline *method* proven
for phone day; see doc 10 section 3.4.

## Build notes (hard-won, see doc 10 section 4)

- SDK had no NDK/CMake: installed `ndk;27.2.12479018` + `cmake;3.22.1` via cmdline-tools.
- llama.cpp v1.0.0 defaults to shared libs; build everything static and append
  `-lc++_static -lc++abi` to `CMAKE_CXX_STANDARD_LIBRARIES` (the AGP/NDK wiring only passes the GNU
  `-static-libstdc++`, which leaves std:: symbols unresolved).
- `GGML_OPENMP` must be OFF (it otherwise links clang's libomp.so, which is not packaged).
- Push model to `/data/local/tmp` then `run-as` copy into the app's `files/` dir.
- Arabic prompts must not travel through `am start --es prompt` (console codepage mangles them).

## Emulator facts

Nawa_Phone: Android 16/API 36, x86_64, 6 GB RAM, 6 cores, software GPU, `ANDROID_AVD_HOME=D:\Android\avd`.
Emulator timing is noisy across sessions (0.5B measured 1.7 tok/s in the boot-storm session, 1.5B
measured ~6.2 tok/s in the settled session) — shape data only, the phone is the measurement gate.
