# Piper Arabic TTS — listener rating sheet (H3)

20 WAVs (`h3-01.wav` … `h3-20.wav`, 22,050 Hz mono 16-bit, 2–6 s each) are Piper VITS
`ar_JO-kareem-medium-int8` synthesis of the doc-11 sentences, produced 18 Nov 2026 from **diacritized**
input (unvocalized input mispronounces — see doc 10 §3.7). They are the listening half of the H3 gate;
the WER half is already measured (synthetic: 27.4% overall / 15.0% MSA with whisper-small).

## Protocol (5 native Arabic listeners, blind to each other)

1. Listen once at normal volume (phone speaker or headphones, same for all listeners).
2. Rate **naturalness** (1 = robotic/unintelligible, 5 = human-like) and **intelligibility**
   (1 = cannot tell what was said, 5 = perfectly clear) per sentence.
3. Note the worst 3 sentences and any mispronounced word (that is a diacritization or phoneme bug).
4. Do not judge dialect authenticity here — this is MSA voice quality only; dialect text reads with
   MSA phonemes.
5. Record into `piper-rating-5-listeners.csv` (copy/append per listener).

**Gate (doc 03 H3):** mean score **≥ 4/5** would support shipping Piper as the v1 voice; below 3 means
voice is beta-labelled and system TTS is the fallback. Publish the mean honestly in the H3 report.

## Files

- `h3-XX.wav` — synthesized audio, numbered as in doc 11.
- `piper-rating-5-listeners.csv` — rating template.
- Sentences and translations: `E:/rea/android_agent_app/docs/11-h3-voice-recording-sheet.md`.
- Evidence/context: `E:/rea/android_agent_app/docs/10-step-zero-log.md` §3.7.