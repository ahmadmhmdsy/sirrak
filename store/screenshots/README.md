# Listing screenshots (P3.5; 1.3.0/1.4.0-era set)

**Status (2026-12-11):** these frames predate 2.2.0. They show signed 1.3.0 and 1.4.0 builds, not
the current release, and none shows the Lab fourth tab or the five-screen 2.2.0 baseline. A 2.2.0
recapture is pending; do not present this set as the 2.2.0 shipping build.

Captured on the API 36 emulator `emulator-5556` (1080×2400 px, portrait, 420 dpi) from the
signed `libre` release builds on 29 Nov 2026 (Asia/Baghdad):

- `01`–`05` and `07` are from **signed 1.3.0** (versionCode 18,
  `SHA-256 3CAB5E6559B680E1A90E76F00B8A7F73ABA7FDD47488B2E641025D84D3BEB490`).
- `06` and `08` are **recaptured from signed 1.4.0** (versionCode 20,
  `SHA-256 8CAD4031D43D379B1B3FF058294B5FAA2FB7E52864EB870AF7820FBCB00A93FA`) on 30 Nov 2026,
  because those two frames carry the version number; everything else in them is unchanged.
  Current digests: `06-licences-ar.png` `0C1F762104F3AB408D79E2A1FE96287381E2770888B9BABD064269CC6414A640`
  (183,425 B) and `08-settings-en.png` `AEB79F61778863025206E8EA261E397AAE69632C3607350DBBB5CF2B9FF46417`
  (115,361 B).

Both are the same artifact path, `app/build/outputs/apk/libre/release/app-libre-release.apk`.
The frames are raw emulator PNGs (`adb shell screencap -p`), not mockups; full portrait
resolution 1080×2400, no crops and no edits. The UI is Arabic RTL except `08`, which is English
LTR captured after switching the in-app language with the app's own picker (and switching it back
afterwards). No test IME was used: the Arabic prompt in `02` came from the app's own suggestion
chip. No keyboard, snackbar, pointer or automation overlay is in any frame; the status bar and the
bottom navigation are the emulator's real ones. Numeric values are Latin digits, per the app's
digit policy.

Two frames need their acquisition stated (no number in them is fabricated):

- `04-background-download.png` — a **live transfer**, captured while it was running and advancing:
  SmolVLM 500M Instruct at 74% · 327 MB of 437 MB · 1.8 م.ب/ث · ~1 min left. To get a real
  transfer, the installed LFM2.5 350M Instruct model was deleted from Library and SmolVLM 500M was
  started from the catalogue; the frame is Library → Downloads while the file was actually
  downloading (pause/cancel controls present). The same transfer also ran its foreground-service
  notification; the in-app screen was shipped because it shows speed and ETA and stays Arabic.
- `07-dictation-ar.png` — no Whisper model is installed, so **no live dictation meter exists and
  none is shown**. The frame shows the app's microphone-permission rationale (title
  «إذن الميكروفون», body «يبقى الصوت على جهازك ولا يُرسل إلى أي خادم», buttons «ليس الآن» /
  «السماح») over the chat home. Dismissing it produces the honest denial strip with
  «فتح الإعدادات»; that strip is the fallback, not a faked recording state.

`06` keeps the About version visible: the licences sheet is open over About, where the
`1.4.0` version row and the F-Droid distribution channel remain in frame.

| File | Screen | Use |
| --- | --- | --- |
| `01-home-ar.png` | Arabic RTL home / new chat: the LFM2.5 350M Instruct model chip («جاهز على الجهاز»), the on-device promise, and the four «جرّب أن تسأل» suggestion chips | phone 1 |
| `02-chat-answer-ar.png` | Arabic RTL chat: the suggestion question «ما الفرق بين القياس والاستنباط في أصول الفقه؟» answered on-device by the 1.3.0 engine with LFM2.5 350M Instruct; answer actions, token meter (219 / 1536 رمز تقديري) and speed (≈ 8.6 رمز/ث). The answer text is the model's own output, shown as generated | phone 2 |
| `03-model-manager-ar.png` | Library → Models: the installed LFM2.5 350M Instruct card (229 MB on disk), the import-GGUF row, and the Qwen2.5 1.5B «لن يعمل» verdict with its memory numbers | phone 3 |
| `04-background-download.png` | Library → Downloads with a real running download (SmolVLM 500M Instruct, 74%, speed and ETA), pause/cancel actions, and the one-download-at-a-time policy copy — see the acquisition note above | phone 4 |
| `05-privacy-ar.png` | Privacy & data: offline-only switch, on-device network log (1 request), AI-output reports (0), the policy and security-disclosure links, and the note naming the user-started network features | phone 5 |
| `06-licences-ar.png` | Licences and credits sheet over About (signed 1.4.0): version 1.4.0, F-Droid channel, 23 components as captured (the 2.2.0 registry has 29 entries), bundled Apache-2.0 entries and offline licence texts | phone 6 |
| `07-dictation-ar.png` | The dictation microphone rationale on the chat home without a Whisper model (no meter, no fake recording) — see the acquisition note above | phone 7 |
| `08-settings-en.png` | English LTR settings root with the six doors and their live summaries (signed 1.4.0); About Sirrak reads 1.4.0 | phone 8 |

For Play: upload phone screenshots in this order, Arabic locale first. The feature graphic and icon
are ready in `store/graphics/` (generated from `brand.json`, hashes in `manifest.json`,
documented in `store/graphics/README.md`).

## Site copies

The public website publishes 720x1280 captures, not the 1080x2400 Play originals. Those copies are
committed under `website/assets/screenshots/` and regenerated from this directory with
`pwsh -File scripts/refresh-site-screenshots.ps1` (Windows, GDI+), then `scripts/build-site.ps1`
copies them verbatim. Refresh both folders together whenever a screenshot is replaced.
