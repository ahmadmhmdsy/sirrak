# Nawa "Step Zero" research archive — raw evidence

Read-only evidence copied from the source-machine archive `sirrak-complete-2026-11-26.zip`
(its `nawa-*/` projects) on 2026-11-26, before that archive was deleted on the same day (see
[docs/38](../../38-backup-integration.md) §6). The digest of what the numbers mean and which product decisions
they support is **[docs/39](../../39-nawa-step-zero-research-archive.md)**.

Everything here is a **verbatim copy** of the original files. The spikes were run on 18 November 2026 on
the `Nawa_Phone` emulator (Android 16 / API 36, x86_64, 6 GB RAM, 6 cores, software GPU). Timings are
shape-only historical evidence, not current product numbers. Paths inside the files (`D:\nawa-*`,
`E:/rea/...`, `E:\react_projects`) refer to the source machine; adapt them before re-running
anything.

## What is here

| folder | contents |
|---|---|
| [h1-native-pipeline/](h1-native-pipeline/README.md) | H1 llama.cpp JNI spike: README, result CSVs, run logs, the two Arabic prompts |
| [h2-litert-lm/](h2-litert-lm/README.md) | H2 LiteRT-LM spike + H3a EmbeddingGemma retrieval: README, run CSVs, per-query RAG result dump |
| [h3-voice-roundtrip/](h3-voice-roundtrip/README.md) | H3b voice round trip: README, WER result files, per-sentence CSV, rating sheet/template, `refs.tsv`, and [replay/](replay/) with the 20 synthesized test WAVs |
| [h3c-assist-loop/](h3c-assist-loop/README.md) | H3c one-process assistant loop: README, three stage-timing/RSS result dumps |
| [PORTING-NOTES.md](PORTING-NOTES.md) | the archive's own porting note, kept verbatim |

## What is deliberately not here

The full spike Gradle projects, their sources/APKs/build caches, the model files (about 5.5 GB),
the sherpa-onnx / piper-phonemize / LiteRT-LM AARs, the PocketPal 1.24.0 APK and UI dumps, the
`third_party/llama.cpp` trees, and a 143 MB `cmdline-tools.zip` helper. Those were inputs or
disposable builds, not evidence; each spike's README documents how it was built and which model
identity it loaded. The product's own engine, RAG, dictation and vision code supersedes the spike code.

## Note on `PORTING-NOTES.md`

That file describes the **whole 6 GB archive** (the 1.0.0-rc2 repository snapshot at commit `387419f`
plus all `nawa-*` projects), not this folder. The repository snapshot was older than this working tree
and was not copied; only the release signing material was taken from it (see
[docs/38](../../38-backup-integration.md)).

## Reusing the voice corpus

[`refs.tsv` in h3-voice-roundtrip/](h3-voice-roundtrip/refs.tsv) is the reference-transcript table for
`replay/h3-01.wav` … `h3-20.wav` (7 MSA, 7 Iraqi, 6 Gulf). When scoring human recordings, edit a row
to the actually spoken wording before running WER; the rating protocol is in
[h3-voice-roundtrip/RATING-SHEET.md](h3-voice-roundtrip/RATING-SHEET.md). The WAVs are Piper-synthesized
from diacritized input — an optimistic floor, as docs/39 explains.
