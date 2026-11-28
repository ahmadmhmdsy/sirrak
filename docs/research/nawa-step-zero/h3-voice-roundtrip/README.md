# nawa-voice — Step Zero H3b voice round-trip spike (disposable, not product code)

Arabic **voice** half of H3: Piper Arabic TTS → 16 kHz WAV → Whisper ASR → word-level WER, on the
Nawa_Phone emulator (Android 16/API 36, x86_64). Same pattern as `D:/nawa-litert`: prove the engine
path on the emulator, then take only the numbers and API lessons into the product.

## Status — round-trip complete, 18 Nov 2026

`VoiceActivity` synthesises the 20 doc-11 sentences
(`E:/rea/android_agent_app/docs/11-h3-voice-recording-sheet.md`)
with Piper `ar_JO-kareem-medium-int8` (22.05 kHz) → saves `h3-XX.wav` → resamples to 16 kHz →
transcribes with sherpa-onnx Whisper int8 → normalises Arabic + computes WER → writes
`files/voice_results.txt` and logs one `VOICE_STATS` line. A cold process run loads both engines,
starts from `am start`, and the PowerShell harness parses the logcat + pulls the results.

Four measured runs (20 sentences each: 7 MSA + 7 Iraqi + 6 Gulf; ASR and TTS in the same process):

| TTS input | ASR model | WER overall | MSA | Iraqi | Gulf | ASR RTF | Peak RSS |
|---|---|---|---|---|---|---|---|
| unvocalized | whisper-base int8 | 55.5% | 48.3% | 76.6% | 41.0% | 0.21 | 584 MB |
| unvocalized | whisper-small int8 | 52.7% | 50.0% | 63.8% | 43.6% | 0.72 | 1,018 MB |
| **vocalized** | whisper-base int8 | 46.6% | 38.3% | 66.0% | 35.9% | 0.25 | 545 MB |
| **vocalized** | whisper-small int8 | **27.4%** | **15.0%** | 46.8% | 23.1% | 0.82 | 977 MB |

TTS side (same in every run): load 3.4 s, 29.8 s to generate 88.6 s of audio → **RTF 0.34 (~2.9×
realtime)**. whisper-base: load 0.9 s, decode RTF 0.25 (~4× realtime); whisper-small: load 4.3 s,
RTF 0.82 (barely realtime). MSA sentences h3-01/h3-02/h3-06 are word-perfect at small.

**Recordings mode (phone-day path) is implemented and validated:** `--es wav_dir asr_in --es
refs_file asr_in/refs.tsv --ez skip_tts true` transcribes arbitrary 16 kHz WAVs listed in a
`id|group|reference` file. Replaying the 20 synthetic WAVs through the file path reproduces the
**identical WER** (46.6% / 38.3% MSA / 66.0% Iraqi / 35.9% Gulf), ASR load 1,708 ms, RTF 0.208,
peak RSS 537 MB. `recordings/refs.tsv` already holds the references, so the founder's WAVs only
need to be dropped in `recordings/` and scored with `-RecordingsDir`.

## Key findings (do not lose these)

1. **Arabic TTS must be diacritized.** espeak-ng (via piper-phonemize) does not infer short vowels
   from unvocalized Arabic: "سهلة" phonemized as `shlt`, "كم" as `kiːlˈuː mitˌar` (kilometer). A fully
   vocalized `spoken` string per sentence fixes the phonemes and cuts WER from 55.5% → 27.4%
   (small) / 52.7% → 46.6% (base). Any espeak/Piper Arabic TTS in the product needs a diacritizer.
2. **sherpa-onnx ≥ 2.0 removed bundled espeak-ng**, so `--vits-data-dir` / `data_dir` is accepted but
   **ignored** ("Deprecated. Ignored since v2.0.0"). Text must be pre-phonemized with the separate
   **piper-phonemize 1.5.9** AAR: `piperPhonemizeInitialize(context)` once, then
   `piperPhonemizeText(text, "ar")`, then `GenerationConfig(sid=0, speed=1f, phonemeCodepoints=...)`
   into `Tts.generateWithConfig("")`. `piperPhonemizeInitialize` returns **22050 on success**, not 0 —
   the official demo ignores it; do not treat non-zero as failure.
3. **Model size is the MSA accuracy lever:** base 38.3% → small 15.0% MSA on identical WAVs. But small
   is 3.3× slower and needs ~+430 MB RSS — measured trade-off, not a guess.
4. **Iraqi dialect is the weak spot** (46.8% synthetic; errors concentrate on dialect letters/words:
   گ→ت, شنو, شگد, بغداد→بعدات). Founder recordings + maybe an Iraqi fine-tune decide the voice bet.
5. **Synthetic audio is an optimistic floor** (no accent/noise/disfluency) — the honest gate is the 20
   human recordings from doc 11 on the phone with listener ratings.

## Layout

- `app/src/main/java/app/sirrak/voicespike/VoiceActivity.kt` — the whole harness: sentence table
  (with `text` for ASR reference and diacritized `spoken` for TTS), Piper load, phonemize + generate,
  WAV save, resample, whisper decode, Arabic normalisation + Levenshtein WER, per-sentence logging.
- `app/src/main/java/app/sirrak/voicespike/MainActivity.java` — launcher only.
- `app/libs/sherpa-onnx-2.0.1.aar`, `app/libs/piper-phonemize-1.5.9.aar` — pinned AARs (local files).
- `models/` — Piper TTS + whisper base + whisper small + (unused) Nabra-82M Kokoro Arabic.
- `api-src/` — extracted sherpa-onnx Kotlin sources used to pin the v2.0.1 API (no builders exist in
  the release AAR; Kotlin default/named args are required, which is why the spike uses a Kotlin
  activity despite the H2/litert spike being Java-only).
- `run-voice.ps1` — build/install/stage/run/parse harness: stages models with a device-side tar
  (`/data/local/tmp` is 0711 and cannot be listed by `run-as`), launches `VoiceActivity` with extras,
  waits for `VOICE_DONE`, pulls results + screenshot, appends `h3/voice-results.csv`.
- `h3/` — per-run logs, result files, screenshots, CSV; `h3/tts-wavs/` — the 20 synthesized WAVs
  exported for listener rating (rating sheet + CSV template included).
- `recordings/` — where the founder's 20 human WAVs go, next to the prepared `refs.tsv` (see its
  README); the harness stages this folder as `files/asr_in`.

## Build / run

```powershell
$env:GRADLE_USER_HOME = 'D:\.gradle'
cd D:\nawa-voice
& 'E:\react_projects\chat_app\.gradle_dist\gradle-8.10.2\bin\gradle.bat' ':app:assembleDebug'

# full round trip (both engines, 20 sentences, whisper-base)
powershell -File D:\nawa-voice\run-voice.ps1 -SkipBuild -MaxSentences 20 -AsrModel base
# ASR-only rerun on the WAVs already on the device (whisper-small)
powershell -File D:\nawa-voice\run-voice.ps1 -SkipBuild -SkipTts -AsrModel small
# real human recordings (after putting h3-XX.wav + refs.tsv into recordings/)
powershell -File D:\nawa-voice\run-voice.ps1 -SkipBuild -AsrModel small -RecordingsDir D:\nawa-voice\recordings
```

Extras: `-Serial <device>` (a phone works unchanged), `-MaxSentences N`, `-ForceCopy`, `-TimeoutSec`.
JDK 21 is required for the AGP/compile path (`org.gradle.java.home` in `gradle.properties`);
minSdk 28, compileSdk 34, ABI x86_64 + arm64-v8a are in the AAR (the APK still bundles all four AAR
ABIs — restrict with `abiFilters` in product code).

Models are not committed. Sources:

- AAR: https://github.com/k2-fsa/sherpa-onnx/releases/download/v2.0.1/sherpa-onnx-2.0.1.aar
- Phonemizer: https://github.com/k2-fsa/sherpa-onnx/releases/download/v1.5.9/piper-phonemize-1.5.9.aar
  (JitPack returns HTTP 500 for this artifact — use the GitHub release asset)
- TTS: https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-ar_JO-kareem-medium-int8.tar.bz2
- ASR base: https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-whisper-base.tar.bz2
- ASR small: https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-whisper-small.tar.bz2

## Evidence

- `h3/voice-results-base.txt`, `h3/voice-results-small-notts.txt` — per-sentence TTS/ASR lines,
  refs, hyps and WER (also copied to the dossier as `h3-voice-*.txt`).
- `h3/voice-results-base-recordings.txt` — recordings-mode replay of the same WAVs (identical WER;
  proves the phone-day path).
- `h3/voice-run-base-20261118-130348.log`, `h3/voice-run-small-notts-20261118-125941.log` — full
  logcat (`SENT_PHON` IPA lines included in the base run).
- `h3/voice-run-base.png`, `h3/voice-run-small-notts.png` — device screenshots.
- `h3/voice-results.csv` — aggregate rows (older format; the dossier copy `h3-voice-evidence.csv` is
  the clean 81-row sentence-level dataset).
- `h3/tts-wavs/` — the 20 synthesized WAVs pulled off the emulator (22,050 Hz mono, 16-bit, 3.9 MB),
  plus `RATING-SHEET.md` and `piper-rating-5-listeners.csv` for the 5-listener Piper rating.

## What it is not

No microphone capture, no streaming/partial ASR, no VAD/endpointing, no audio playback, no real
human recordings yet (the harness path is ready, see `recordings/`), no listener rating yet (rating
sheet + WAVs exported), no diacritizer model (the sentences carried hand-written harakat), no
English↔Arabic voice, no phone/arm64 run. Those are product (Phase 2/4) or phone-day work; this
spike only proves the engine wiring and produces the emulator-floor numbers.