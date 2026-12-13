# Listing screenshots (2.5.0 set)

**Status (2026-12-13):** all eight frames are from the **signed 2.5.0 libre release build**
(versionName 2.5.0, versionCode 41), captured on the API 36 emulator `emulator-5554` (1080×2400 px,
portrait, 420 dpi) on 13 Dec 2026 (Asia/Baghdad). None is a mockup. The artifact is
`app/build/outputs/apk/libre/release/app-libre-release.apk`,
SHA-256 `66CA171E5590FF4D5BFA13779D8D8363E9C036329634CC437A7FDB2DEB405348` (165,244,601 B).

Every frame is a raw emulator capture (`adb shell screencap -p`), full portrait resolution,
no crops and no edits. The UI is Arabic RTL except `08`, which is English LTR captured after
switching the in-app language with the app's own picker (and switching it back afterwards). No
test IME was used: the Arabic prompt in `02` came from the app's own suggestion chip. No
keyboard, snackbar, pointer or automation overlay is in any frame; the status bar and the
bottom navigation are the emulator's real ones. Numeric values are Latin digits, per the app's
digit policy.

The install was a fresh signed 2.5.0 APK with onboarding skipped. Both chat models were imported
through Library → «استيراد ملف GGUF» from files already in `/sdcard/Download`, not downloaded in
the app; `LFM2.5 350M` was selected for `01`/`02`.

Three frames need their acquisition stated (no number in them is fabricated):

- `04-background-download.png` — a **live transfer**, captured while it was running and
  advancing: SmolVLM 500M Instruct at 13% · 59 MB of 437 MB · 1.9 MB/s · ~4 min left, with
  pause/cancel controls, the one-download-at-a-time banner and the catalogue row's own progress
  bar. The transfer was started from the catalogue for the capture and **cancelled afterwards
  without completing**; the frame is Library → Downloads during the real download. The Android
  notification permission was requested by the first download and allowed, so the
  foreground-service notification ran; the status bar's download icon is the emulator's real one.
- `07-dictation-ar.png` — no Whisper model is installed, so **no live dictation meter exists and
  none is shown**. The frame shows the app's microphone-permission rationale (title
  «إذن الميكروفون», body «يبقى الصوت على جهازك ولا يُرسل إلى أي خادم», buttons «ليس الآن» /
  «السماح») over the chat home after the RECORD_AUDIO permission was revoked for the capture; the
  permission was granted again after it.
- `02-chat-answer-ar.png` — the answer text is the model's own output, shown as generated: the
  suggestion question «ما الفرق بين القياس والاستنباط في أصول الفقه؟» answered on-device by
  LFM2.5 350M Instruct, with the app's meter reading 72 tokens · 0.3 tok/s · prep 20.3 s. The
  header clips the model chip to «LFM2.5 3…» because the conversation view adds the history and
  new-chat actions; that is the shipped layout and the frame is unedited.

The frames that carry the version number show 2.5.0: `06` has About open behind the licences
sheet (version row 2.5.0, GitHub (APK) channel, 30 components). `03` shows the engine card and
the two installed models (LFM2.5 350M, 229 MB, selected, and qwen2.5 0.5b instruct, 491 MB) plus
the «للتنزيل» catalogue header; `08` is the English settings root with the Language section
expanded (English selected, and the answer-language selector) — it does not carry the version row.
`05` shows the on-device network log with the count this install had recorded at capture time
(1 record, from the cancelled transfer above), AI-output reports at 0, and the five-feature network
note. The set keeps the same eight frame slots as the 2.2.9 set, so the two new Lab text pages
(tashkeel and English→Arabic translation) are not among these frames.

| File | Screen | Use |
| --- | --- | --- |
| `01-home-ar.png` | Arabic RTL home / new chat: the LFM2.5 350M model chip («جاهز على الجهاز»), the on-device promise and the three suggestion chips plus «اسأل مستنداتك» | phone 1 |
| `02-chat-answer-ar.png` | Arabic RTL chat: an on-device answer from LFM2.5 350M, answer actions, token meter and speed — see the acquisition note above | phone 2 |
| `03-model-manager-ar.png` | Library → Models: the engine card (LFM2.5 350M, ready on device, 229 MB), the import-GGUF row, the two installed model cards and the «للتنزيل» catalogue header | phone 3 |
| `04-background-download.png` | Library → Downloads with a real running download (SmolVLM 500M Instruct, 13%, speed and ETA), pause/cancel actions and the queue policy — see the acquisition note above | phone 4 |
| `05-privacy-ar.png` | Privacy & data: offline-only switch, on-device network log (1 record), AI-output reports (0), the policy and security-disclosure links, and the note naming the five network features | phone 5 |
| `06-licences-ar.png` | Licences and credits sheet over About: version 2.5.0, GitHub (APK) channel, 30 components, bundled Apache-2.0 entries and offline licence texts | phone 6 |
| `07-dictation-ar.png` | The dictation microphone rationale on the chat home without a Whisper model (no meter, no fake recording) — see the acquisition note above | phone 7 |
| `08-settings-en.png` | English LTR settings root with the section list and live summaries and the Language section expanded (English selected, answer language) — see the note above | phone 8 |

Current digests of the store originals (1080×2400):

| File | Bytes | SHA-256 |
| --- | ---: | --- |
| `01-home-ar.png` | 224,982 | `51DF8FF2AA55F860762024541D3BCF2BCB94B87154165E57448B066C3DD64678` |
| `02-chat-answer-ar.png` | 219,350 | `8A216E5106067D825BCF1B8346F73060D03E971BBE6CFB3C132B61D5C7B4C664` |
| `03-model-manager-ar.png` | 211,886 | `156A68456371E8EDD51FE95F2CA178E763AB27BA6ACB0C5F05A71A0B91BDF6FC` |
| `04-background-download.png` | 254,333 | `25271C0367549B10A3A4C2A8827D24106C7F2C16A1EAF31564C37F86C46E3597` |
| `05-privacy-ar.png` | 158,894 | `49493C72506FA73A418BB85638A03CD6904ADACB99A1A1F842E2ACC79F0CB42A` |
| `06-licences-ar.png` | 204,023 | `018AB3B31255F3337A88920F013D8E3DC834C4A4DE421A99ABF17E28B4E95FAA` |
| `07-dictation-ar.png` | 193,973 | `935E81E1D39C3EBA0C9DA8908F7D31228783D2727E73D1F9318000E0D793AC68` |
| `08-settings-en.png` | 184,616 | `B285E646E51EC1200A82BBF5C7F9B982418C7D5F228FFCCDA6B27C6B846BFDE0` |

For Play: upload phone screenshots in this order, Arabic locale first. The feature graphic and icon
are ready in `store/graphics/` (generated from `brand.json`, hashes in `manifest.json`,
documented in `store/graphics/README.md`).

## Site copies

The public website publishes 720x1280 captures, not the 1080x2400 Play originals. Those copies are
committed under `website/assets/screenshots/` and regenerated from this directory with
`pwsh -File scripts/refresh-site-screenshots.ps1` (Windows, GDI+), then `scripts/build-site.ps1`
copies them verbatim. Refresh both folders together whenever a screenshot is replaced.
