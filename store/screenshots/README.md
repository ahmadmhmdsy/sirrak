# Listing screenshots (P3.5)

Captured on the API 36 emulator (`Nawa_Phone`, 1080×2400) from the **final signed `libre` release build 1.2.0**
(versionCode 17, `SHA-256 06F22124CDBCE4BB3E068D08BF0A170FC91C2C8273F4C26EFA38D4B57D21265A`) on 29 Nov 2026.
They are real emulator PNGs (`adb shell screencap -p`), not mockups; full portrait resolution 1080×2400, no
crops and no edits. The UI is Arabic RTL except `08`, which is English LTR captured after switching the in-app
language with the app's own picker (and switching it back afterwards). No test IME was used: the Arabic prompt
in `02` came from the app's own suggestion chip. No keyboard, snackbar, pointer or automation overlay is in
any frame.

Capture provenance and the exact screen of every file: `build/ux-audit/fix-verify/runs/1.2.0-listing-shots/notes.txt`.

| File | Screen | Use |
| --- | --- | --- |
| `01-home-ar.png` | Arabic RTL home / new chat: model chip (imported 28M guard model, "جاهز على الجهاز"), the on-device promise, the four «جرّب أن تسأل» suggestions | phone 1 |
| `02-chat-answer-ar.png` | Arabic RTL chat: the Arabic suggestion question answered on-device by the imported `arabic-char-chat-28m-q8_0-guard` model, answer actions and token meter | phone 2 |
| `03-model-manager-ar.png` | Library → Models: on-disk model card, the three installed models, and the Qwen2.5 1.5B «لن يعمل» verdict with its memory numbers | phone 3 |
| `04-background-download.png` | Library → Downloads (substitute for the foreground-service notification: no large download was started for this refresh — see notes); download policy copy and installed models with Latin-digit sizes | phone 4 |
| `05-privacy-ar.png` | Privacy & data: offline-only switch, on-device network log (2 requests), AI-output reports, policy links, and the note naming the user-started network features | phone 5 |
| `06-licences-ar.png` | Licences and credits sheet over About (version 1.2.0, F-Droid channel, 23 components, offline texts) | phone 6 |
| `07-dictation-ar.png` | Voice dictation screen (Settings → الصوت): status/model, import-Whisper row, dictation language and mode, on-device privacy note. The recording strip is unreachable without a Whisper model (substitute — see notes; a composer-with-mic alternative is kept in the run dir) | phone 7 |
| `08-settings-en.png` | English LTR settings root with the six doors and their live summaries | phone 8 |

For Play: upload phone screenshots in this order, Arabic locale first. The feature graphic and icon are
ready in `store/graphics/` (generated from `brand.json`, hashes in `manifest.json`, documented in
`store/graphics/README.md`).
