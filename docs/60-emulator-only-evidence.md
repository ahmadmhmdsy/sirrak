# Emulator-only evidence (AC-17)

Status: **current** for the 1.6.0 line. This note is the written amendment the 1.6 plan calls AC-17: every
behaviour claim about the app in this release is evidenced on the Android emulator only. A physical phone is
not provided for this programme (founder decision, 2026-12-05); no phone claim is made anywhere in the docs,
the store copy or the site.

## Device under test

| Field | Value |
|---|---|
| AVD | `review36b` |
| Serial | `emulator-5556` |
| Android | API 36 |
| Screen | 720 x 1280, 420 dpi |
| Navigation | 3-button |
| Keyboard | ADBKeyboard IME (Arabic input via base64 broadcast) |
| Models | LFM2.5 350M Instruct (229 MB), Qwen2.5 0.5B Instruct Q4_K_M (491 MB) |

The same AVD, at the sizes above, is what every screenshot and log in the 1.6 evidence sets comes from. Any
number that depends on hardware (speed, memory, thermals, battery) is labelled *emulator* and is not a phone
measurement.

## What emulator evidence covers

- Installation and upgrade over an existing install (`adb install -r`), data preserved.
- The full chat path: import a GGUF, load it, ask in Arabic and English, stop mid-stream, background/return,
  cold relaunch, delete/undo, export Markdown.
- W2 measured model cards and fit-first catalogue behaviour.
- W3 non-destructive retry on another model: picker rows, the kept previous answer, model names on both
  attempts, restore on failure, and the model switch back.
- W4 nonce fence and W5 the public eval page (built and served locally; the page itself needs no device).
- W6 first-contact fixes and the notification rationale with a denied permission path.
- W7 the 30-minute scripted reliability loop (cold relaunch, stop, background, ordinary answers; no app crash
  or ANR allowed).

## What it does not cover

- Phone performance, thermals, battery, real keyboard behaviour, TalkBack and OEM share sheets.
- Play production rollout: still behind the founder's feature-completeness confirmation (docs/58 §12).
- Any hardware-specific GPU claim. GPU work stays a labelled A/B against the CPU baseline, measured on this
  emulator only.

## Evidence locations

Evidence is kept out of git (build/ux-audit, build/models) and referenced by name in the release record:

| Set | Path |
|---|---|
| W7 loop output | `build/ux-audit/review-1.6/w7/` |
| W7 smoke runs | `build/ux-audit/review-1.6/w7-smoke/` |
| First contact, 1.5.1/1.6 | `build/ux-audit/first-contact/` |
| Model measurements | `build/ux-audit/review-1.6/w2/` |
| Retry evidence | `build/ux-audit/review-1.6/w3/` |

The release record in docs/56 §14 names the files that back each W item. A reader can replay the loop with:

```powershell
pwsh -NoProfile -File scripts/reliability-loop.ps1 -Serial emulator-5556 -Minutes 30
```

## Limits

- One emulator configuration, one API level. A layout defect that only appears on a narrower phone would not
  be caught here; the responsive checks in the UI review run at 720 x 1280 and at a landscape rotation.
- The emulator's model speed is not representative of any phone; the W7 loop asserts stability and recovery,
  not tokens per second.
- Results are reproducible only with the same AVD image and ADBKeyboard installed.
